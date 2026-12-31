/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One place where the mod writes down what went wrong: levels fault, warning and note, one
 * bounded queue, one daemon writer thread and its own file under logs/scc.
 */
package io.github.miguelsilvaporto.sccport.diagnostics;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.Tags;

/**
 * Diagnostics log of the mod. Callers only state what happened; the entry is formatted on the
 * thread that saw the failure (faults are rare), put in a bounded queue and written by one daemon
 * thread. When nothing fails no thread is started and no file is touched.
 */
public final class SccLog {

    public enum Level {
        FAULT,
        WARNING,
        NOTE
    }

    /** Part of the mod an entry belongs to. */
    public enum Part {

        NETWORK("network"),
        STORAGE("storage"),
        ORDER("order"),
        PROCESSING("processing"),
        VAULT("vault"),
        TERMINAL("terminal"),
        LOGIC("logic"),
        GEAR("gear"),
        SKY("sky"),
        GRAVITY("gravity"),
        SECURITY("security"),
        COMPAT("compat"),
        WORLD("world"),
        DIAGNOSTICS("diagnostics");

        private final String id;

        Part(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    /** Extra facts about where a failure happened; all fields are optional. */
    public static final class Context {

        int dimension = Integer.MIN_VALUE;
        int x;
        int y;
        int z;
        boolean position;
        String block;
        String item;
        String player;
        Object network;
        World world;

        public static Context at(World world, int x, int y, int z) {
            Context context = new Context();
            context.setPosition(world, x, y, z);
            return context;
        }

        public static Context at(int x, int y, int z) {
            Context context = new Context();
            context.x = x;
            context.y = y;
            context.z = z;
            context.position = true;
            return context;
        }

        public static Context at(int dimension, int x, int y, int z) {
            Context context = new Context();
            context.dimension = dimension;
            context.x = x;
            context.y = y;
            context.z = z;
            context.position = true;
            return context;
        }

        public Context setPosition(World world, int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.position = true;
            this.world = world;
            if (world != null) {
                try {
                    this.dimension = world.provider == null ? 0 : world.provider.dimensionId;
                } catch (Throwable ignored) {
                    this.dimension = Integer.MIN_VALUE;
                }
            }
            return this;
        }

        public Context dimension(int dimension) {
            this.dimension = dimension;
            return this;
        }

        public Context block(String block) {
            this.block = block;
            return this;
        }

        public Context item(String item) {
            this.item = item;
            return this;
        }

        public Context player(String player) {
            this.player = player;
            return this;
        }

        public Context network(Object network) {
            this.network = network;
            return this;
        }
    }

    /** What the report shows of a different fault. */
    public static final class FaultInfo {

        private final Level level;
        private final Part part;
        private final String place;
        private final String message;
        private final String errorClass;
        private final int dimension;
        private final int x;
        private final int y;
        private final int z;
        private final long total;
        private final long firstMillis;
        private final long lastMillis;

        FaultInfo(Flood flood) {
            this.level = flood.level;
            this.part = flood.part;
            this.place = flood.place;
            this.message = flood.message;
            this.errorClass = flood.errorClass;
            this.dimension = flood.dimension;
            this.x = flood.x;
            this.y = flood.y;
            this.z = flood.z;
            this.total = flood.total;
            this.firstMillis = flood.firstMillis;
            this.lastMillis = flood.lastMillis;
        }

        public Level level() {
            return level;
        }

        public Part part() {
            return part;
        }

        public String place() {
            return place;
        }

        public String message() {
            return message;
        }

        public String errorClass() {
            return errorClass;
        }

        public int dimension() {
            return dimension;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        public long total() {
            return total;
        }

        public long firstMillis() {
            return firstMillis;
        }

        public long lastMillis() {
            return lastMillis;
        }
    }

    public static final int DEFAULT_QUEUE_CAPACITY = 2048;
    public static final int DEFAULT_MAX_OLD_FILES = 5;
    public static final int DEFAULT_MAX_FILE_BYTES = 5 * 1024 * 1024;
    public static final long SUMMARY_INTERVAL_MILLIS = 60_000L;
    public static final long FAULT_CHAT_INTERVAL_MILLIS = 10 * 60_000L;
    public static final String FILE_NAME = "scc-latest.log";
    private static final int MAX_FLOOD_KEYS = 8192;
    private static final int MAX_RECENT_FAULTS = 256;
    private static final int TICK_SAMPLES = 1200;
    private static final String PLACE_UNKNOWN = "unknown";

    private static final Logger NORMAL_LOG = LogManager.getLogger("scc_unofficial");

    private static final Object STATE_LOCK = new Object();
    private static final Object FLOOD_LOCK = new Object();
    private static final Object CHAT_LOCK = new Object();

    private static final LongSupplier SYSTEM_CLOCK = new LongSupplier() {

        @Override
        public long getAsLong() {
            return System.currentTimeMillis();
        }
    };

    private static volatile LongSupplier clock = SYSTEM_CLOCK;
    private static volatile String sideOverride;
    private static volatile String versionOverride;
    private static volatile boolean faultMessageOverrideSet;
    private static volatile boolean faultMessageOverride;

    private static volatile File directory = new File(
        System.getProperty("user.dir", "."),
        "logs" + File.separator + "scc");
    private static volatile int maxFileBytes = DEFAULT_MAX_FILE_BYTES;
    private static volatile int maxOldFiles = DEFAULT_MAX_OLD_FILES;
    private static volatile int queueCapacity = DEFAULT_QUEUE_CAPACITY;

    private static ArrayBlockingQueue<Object> queue = new ArrayBlockingQueue<Object>(DEFAULT_QUEUE_CAPACITY);
    private static volatile Writer writer;
    private static volatile Thread writerThread;
    private static volatile boolean paused;
    private static final Object PAUSE_LOCK = new Object();
    private static final AtomicLong dropped = new AtomicLong();
    private static final AtomicLong droppedTotal = new AtomicLong();
    private static final AtomicLong flushedCount = new AtomicLong();
    private static final AtomicLong writtenEntries = new AtomicLong();
    private static final AtomicLong serverTick = new AtomicLong();
    private static final AtomicLong faultOccurrences = new AtomicLong();
    private static final Object FLUSH_LOCK = new Object();
    private static volatile long flushDone;

    private static final Map<FloodKey, Flood> FLOOD = new LinkedHashMap<FloodKey, Flood>(64, 0.75f, true) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<FloodKey, Flood> eldest) {
            return size() > MAX_FLOOD_KEYS;
        }
    };
    private static final Map<FloodKey, Flood> RECENT = new LinkedHashMap<FloodKey, Flood>(64, 0.75f, false) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<FloodKey, Flood> eldest) {
            return size() > MAX_RECENT_FAULTS;
        }
    };

    private static boolean pendingFaultChat;
    private static long nextFaultChatAt = Long.MIN_VALUE;
    private static volatile long suppressedPending;
    private static volatile long nextSuppressedCheck;

    private static final long[] tickNanos = new long[TICK_SAMPLES];
    private static int tickCount;
    private static int tickAt;
    private static long lastTickNanos;

    private SccLog() {}

    /** One fault key: part + code place + exception class + position, exactly as the flood rule asks. */
    private static final class FloodKey {

        final Part part;
        final String place;
        final String errorClass;
        final int dimension;
        final int x;
        final int y;
        final int z;

        FloodKey(Part part, String place, String errorClass, int dimension, int x, int y, int z) {
            this.part = part;
            this.place = place;
            this.errorClass = errorClass;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof FloodKey)) {
                return false;
            }
            FloodKey key = (FloodKey) other;
            return part == key.part && dimension == key.dimension
                && x == key.x
                && y == key.y
                && z == key.z
                && place.equals(key.place)
                && errorClass.equals(key.errorClass);
        }

        @Override
        public int hashCode() {
            int result = part.ordinal();
            result = 31 * result + place.hashCode();
            result = 31 * result + errorClass.hashCode();
            result = 31 * result + dimension;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }
    }

    private static final class Flood {

        final Level level;
        final Part part;
        final String place;
        final String errorClass;
        final int dimension;
        final int x;
        final int y;
        final int z;
        String message;
        final long firstMillis;
        long lastMillis;
        long total;
        long reported;
        long lastSummaryMillis;

        Flood(FloodKey key, Level level, String message, long now) {
            this.level = level;
            this.part = key.part;
            this.place = key.place;
            this.errorClass = key.errorClass;
            this.dimension = key.dimension;
            this.x = key.x;
            this.y = key.y;
            this.z = key.z;
            this.message = message;
            this.firstMillis = now;
            this.lastMillis = now;
            this.lastSummaryMillis = now;
        }
    }

    private static final Object FLUSH_MARK = new Object();
    private static final Object STOP_MARK = new Object();

    // ---------------------------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------------------------

    public static void fault(Part part, String message, Throwable error) {
        log(Level.FAULT, part, null, message, error, null);
    }

    public static void fault(Part part, String message, Throwable error, Context context) {
        log(Level.FAULT, part, null, message, error, context);
    }

    public static void fault(Part part, String place, String message, Throwable error) {
        log(Level.FAULT, part, place, message, error, null);
    }

    public static void fault(Part part, String place, String message, Throwable error, Context context) {
        log(Level.FAULT, part, place, message, error, context);
    }

    public static void warning(Part part, String message, Throwable error) {
        log(Level.WARNING, part, null, message, error, null);
    }

    public static void warning(Part part, String message, Throwable error, Context context) {
        log(Level.WARNING, part, null, message, error, context);
    }

    public static void warning(Part part, String place, String message, Throwable error) {
        log(Level.WARNING, part, place, message, error, null);
    }

    public static void warning(Part part, String place, String message, Throwable error, Context context) {
        log(Level.WARNING, part, place, message, error, context);
    }

    public static void note(Part part, String message) {
        log(Level.NOTE, part, null, message, null, null);
    }

    public static void note(Part part, String message, Context context) {
        log(Level.NOTE, part, null, message, null, context);
    }

    /** Called on every server tick with the duration of that tick in nanoseconds. */
    public static void tick(long nanos) {
        serverTick.incrementAndGet();
        synchronized (STATE_LOCK) {
            lastTickNanos = Math.max(0L, nanos);
            tickNanos[tickAt] = lastTickNanos;
            tickAt = (tickAt + 1) % TICK_SAMPLES;
            if (tickCount < TICK_SAMPLES) {
                tickCount++;
            }
        }
        writeDueSummaries();
    }

    /** Writes the one-minute sums even when the fault stopped happening in between. */
    private static void writeDueSummaries() {
        if (suppressedPending <= 0L) {
            return;
        }
        long now = now();
        if (now < nextSuppressedCheck) {
            return;
        }
        synchronized (FLOOD_LOCK) {
            if (suppressedPending <= 0L) {
                return;
            }
            nextSuppressedCheck = now + 1_000L;
            for (Flood flood : FLOOD.values()) {
                long unreported = flood.total - flood.reported;
                if (unreported <= 0L || now - flood.lastSummaryMillis < SUMMARY_INTERVAL_MILLIS) {
                    continue;
                }
                String line = formatSummary(flood.level, flood, unreported, now);
                flood.reported = flood.total;
                flood.lastSummaryMillis = now;
                suppressedPending -= unreported;
                enqueue(line);
            }
            if (suppressedPending < 0L) {
                suppressedPending = 0L;
            }
        }
    }

    /** Tick statistics for the report: {samples, lastNs, averageNs, maxNs}. */
    public static long[] tickStats() {
        synchronized (STATE_LOCK) {
            long max = 0L;
            long sum = 0L;
            for (int i = 0; i < tickCount; i++) {
                long value = tickNanos[i];
                sum += value;
                if (value > max) {
                    max = value;
                }
            }
            long average = tickCount == 0 ? 0L : sum / tickCount;
            return new long[] { tickCount, lastTickNanos, average, max };
        }
    }

    public static long currentTick() {
        return serverTick.get();
    }

    public static long now() {
        try {
            return clock.getAsLong();
        } catch (Throwable error) {
            return System.currentTimeMillis();
        }
    }

    public static String formatTime(long millis) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date(millis));
        } catch (Throwable error) {
            return String.valueOf(millis);
        }
    }

    public static File file() {
        return new File(directory, FILE_NAME);
    }

    public static File directory() {
        return directory;
    }

    public static String modVersion() {
        String override = versionOverride;
        if (override != null && !override.isEmpty()) {
            return override;
        }
        try {
            return Tags.VERSION;
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    public static String currentSide() {
        String override = sideOverride;
        if (override != null) {
            return override;
        }
        try {
            Side side = FMLCommonHandler.instance()
                .getEffectiveSide();
            if (side != null) {
                return side.name();
            }
        } catch (Throwable ignored) {
            // outside the game there is no side; fall through to the thread name
        }
        String thread = Thread.currentThread()
            .getName();
        if (thread != null && thread.toLowerCase(Locale.ROOT)
            .contains("server")) {
            return "SERVER";
        }
        return "UNKNOWN";
    }

    public static long droppedCount() {
        return droppedTotal.get();
    }

    public static long faultCount() {
        return faultOccurrences.get();
    }

    /** The last different faults, newest first. */
    public static List<FaultInfo> recentFaults(int max) {
        synchronized (FLOOD_LOCK) {
            List<Flood> list = new ArrayList<Flood>(RECENT.values());
            Collections.reverse(list);
            int limit = Math.min(Math.max(0, max), list.size());
            List<FaultInfo> result = new ArrayList<FaultInfo>(limit);
            for (int i = 0; i < limit; i++) {
                result.add(new FaultInfo(list.get(i)));
            }
            return result;
        }
    }

    // ---------------------------------------------------------------------------------------
    // Configuration and lifecycle
    // ---------------------------------------------------------------------------------------

    /** Sets the folder (game or server folder plus logs/scc); called once during preInit. */
    public static void configure(File folder) {
        if (folder == null) {
            return;
        }
        synchronized (STATE_LOCK) {
            directory = folder;
        }
    }

    public static void configureVersion(String version) {
        versionOverride = version;
    }

    /** Starts the writer thread again after a stop (not needed in a normal game run). */
    public static void start() {
        synchronized (STATE_LOCK) {
            if (writerThread != null && writerThread.isAlive()) {
                return;
            }
            writer = new Writer(queue);
            writerThread = new Thread(writer, "scc-diagnostics-writer");
            writerThread.setDaemon(true);
            writerThread.start();
        }
    }

    /** Normal stop: writes what is left, the pending flood sums and closes the file. */
    public static void stop() {
        flushPendingSummaries();
        requestFlushAndStop(2000L);
    }

    /** Crash report callable: flushes as much as fits in the time and describes the log file. */
    public static String crashSummary() {
        flushPendingSummaries();
        requestFlushAndStop(1000L);
        File log = file();
        long left = queue == null ? 0L : queue.size();
        StringBuilder text = new StringBuilder();
        text.append("diagnostics: ")
            .append(log.getAbsolutePath())
            .append(" (written=")
            .append(writtenEntries.get())
            .append(", dropped=")
            .append(droppedTotal.get())
            .append(", queued=")
            .append(left)
            .append(')');
        List<FaultInfo> recent = recentFaults(1);
        if (recent.isEmpty()) {
            text.append("; no fault recorded");
        } else {
            FaultInfo last = recent.get(0);
            text.append("; last fault: ")
                .append(
                    last.part()
                        .id())
                .append(' ')
                .append(last.place())
                .append(" x")
                .append(last.total())
                .append(": ")
                .append(last.message());
        }
        return text.toString();
    }

    private static void requestFlushAndStop(long timeoutMillis) {
        synchronized (PAUSE_LOCK) {
            paused = false;
            PAUSE_LOCK.notifyAll();
        }
        Thread thread = writerThread;
        if (thread == null || !thread.isAlive()) {
            drainQueueToFileSynchronously();
            return;
        }
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            try {
                if (queue.offer(STOP_MARK, 20L, TimeUnit.MILLISECONDS)) {
                    break;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread()
                    .interrupt();
                break;
            }
        }
        try {
            thread.join(Math.max(1L, deadline - System.currentTimeMillis()));
        } catch (InterruptedException interrupted) {
            Thread.currentThread()
                .interrupt();
        }
        synchronized (STATE_LOCK) {
            if (writerThread == thread) {
                writerThread = null;
                writer = null;
            }
        }
    }

    /** Waits until everything enqueued before this call is on disk (or the timeout runs out). */
    public static boolean flush(long timeoutMillis) {
        Thread thread = writerThread;
        if (thread == null || !thread.isAlive()) {
            if (queue.isEmpty()) {
                return true;
            }
            drainQueueToFileSynchronously();
            return true;
        }
        long done;
        synchronized (FLUSH_LOCK) {
            done = ++flushDone;
        }
        long deadline = System.currentTimeMillis() + timeoutMillis;
        boolean offered = false;
        while (System.currentTimeMillis() < deadline) {
            try {
                if (queue.offer(FLUSH_MARK, 10L, TimeUnit.MILLISECONDS)) {
                    offered = true;
                    break;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread()
                    .interrupt();
                return false;
            }
        }
        if (!offered) {
            return false;
        }
        synchronized (FLUSH_LOCK) {
            while (flushedCount.get() < done) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0L) {
                    return false;
                }
                try {
                    FLUSH_LOCK.wait(Math.min(left, 50L));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread()
                        .interrupt();
                    return false;
                }
            }
        }
        return true;
    }

    private static void drainQueueToFileSynchronously() {
        Object item;
        Writer direct = new Writer(queue);
        while ((item = queue.poll()) != null) {
            if (item instanceof String) {
                direct.writeLine((String) item);
            }
        }
        long lost = dropped.getAndSet(0L);
        if (lost > 0L) {
            direct.writeLine(droppedLine(lost));
        }
        direct.close();
    }

    /** Closes what was written and lets a test start with clean queues, files and counters. */
    public static void resetForTests() {
        synchronized (PAUSE_LOCK) {
            paused = false;
            PAUSE_LOCK.notifyAll();
        }
        stop();
        synchronized (STATE_LOCK) {
            directory = new File(System.getProperty("user.dir", "."), "logs" + File.separator + "scc");
            maxFileBytes = DEFAULT_MAX_FILE_BYTES;
            maxOldFiles = DEFAULT_MAX_OLD_FILES;
            queueCapacity = DEFAULT_QUEUE_CAPACITY;
            queue = new ArrayBlockingQueue<Object>(queueCapacity);
            writer = null;
            writerThread = null;
            paused = false;
            dropped.set(0L);
            droppedTotal.set(0L);
            flushedCount.set(0L);
            writtenEntries.set(0L);
            serverTick.set(0L);
            faultOccurrences.set(0L);
            flushDone = 0L;
            tickCount = 0;
            tickAt = 0;
            lastTickNanos = 0L;
            for (int i = 0; i < tickNanos.length; i++) {
                tickNanos[i] = 0L;
            }
            clock = SYSTEM_CLOCK;
            sideOverride = null;
            versionOverride = null;
            faultMessageOverrideSet = false;
        }
        synchronized (FLOOD_LOCK) {
            FLOOD.clear();
            RECENT.clear();
            suppressedPending = 0L;
            nextSuppressedCheck = 0L;
        }
        synchronized (CHAT_LOCK) {
            pendingFaultChat = false;
            nextFaultChatAt = Long.MIN_VALUE;
        }
        SccStory.clearForTests();
    }

    /** Test hook: folder, file size, number of older files and queue capacity in one call. */
    public static void configureForTests(File folder, int maxBytes, int oldFiles, int capacity) {
        synchronized (PAUSE_LOCK) {
            paused = false;
            PAUSE_LOCK.notifyAll();
        }
        stop();
        synchronized (STATE_LOCK) {
            queueCapacity = capacity;
            queue = new ArrayBlockingQueue<Object>(queueCapacity);
            directory = folder;
            maxFileBytes = Math.max(1, maxBytes);
            maxOldFiles = Math.max(0, oldFiles);
            writer = null;
            writerThread = null;
            paused = false;
            dropped.set(0L);
            droppedTotal.set(0L);
            flushedCount.set(0L);
            writtenEntries.set(0L);
            flushDone = 0L;
        }
    }

    public static void pauseWriterForTests(boolean value) {
        synchronized (PAUSE_LOCK) {
            paused = value;
            if (!value) {
                PAUSE_LOCK.notifyAll();
            }
        }
    }

    public static void setClockForTests(LongSupplier custom) {
        clock = custom == null ? SYSTEM_CLOCK : custom;
    }

    public static void setSideForTests(String side) {
        sideOverride = side;
    }

    public static void setTickForTests(long tick) {
        serverTick.set(tick);
    }

    public static void flushForTests(long timeoutMillis) {
        flush(timeoutMillis);
    }

    public static void setFaultMessageOverrideForTests(Boolean value) {
        if (value == null) {
            faultMessageOverrideSet = false;
        } else {
            faultMessageOverrideSet = true;
            faultMessageOverride = value.booleanValue();
        }
    }

    public static boolean faultMessageEnabled() {
        if (faultMessageOverrideSet) {
            return faultMessageOverride;
        }
        return DiagnosticsConfig.faultMessage();
    }

    public static Thread writerThreadForTests() {
        return writerThread;
    }

    public static int queueSizeForTests() {
        return queue.size();
    }

    // ---------------------------------------------------------------------------------------
    // Recording
    // ---------------------------------------------------------------------------------------

    private static void log(Level level, Part part, String explicitPlace, String message, Throwable error,
        Context context) {
        try {
            Part safePart = part == null ? Part.DIAGNOSTICS : part;
            String text = clean(message);
            String place = explicitPlace == null || explicitPlace.isEmpty() ? placeOf(error) : explicitPlace;
            String errorClass = error == null ? "none"
                : error.getClass()
                    .getName();
            int dimension = context == null || context.dimension == Integer.MIN_VALUE ? Integer.MIN_VALUE
                : context.dimension;
            int x = context == null ? 0 : context.x;
            int y = context == null ? 0 : context.y;
            int z = context == null ? 0 : context.z;
            boolean position = context != null && context.position;

            if (level == Level.NOTE) {
                enqueue(formatEntry(level, safePart, place, text, error, context, now()));
                return;
            }

            FloodKey key = new FloodKey(safePart, place, errorClass, dimension, x, y, z);
            long now = now();
            String fullEntry = null;
            String summary = null;
            synchronized (FLOOD_LOCK) {
                Flood flood = FLOOD.get(key);
                if (flood == null) {
                    flood = new Flood(key, level, text, now);
                    FLOOD.put(key, flood);
                    RECENT.put(key, flood);
                    flood.total = 1L;
                    flood.reported = 1L;
                    fullEntry = formatEntry(level, safePart, place, text, error, context, now);
                    if (level == Level.FAULT) {
                        faultOccurrences.incrementAndGet();
                    }
                } else {
                    flood.total++;
                    flood.lastMillis = now;
                    flood.message = text;
                    suppressedPending++;
                    if (level == Level.FAULT) {
                        faultOccurrences.incrementAndGet();
                        synchronized (CHAT_LOCK) {
                            pendingFaultChat = true;
                        }
                    }
                    if (now - flood.lastSummaryMillis >= SUMMARY_INTERVAL_MILLIS) {
                        long suppressed = flood.total - flood.reported;
                        if (suppressed > 0L) {
                            summary = formatSummary(level, flood, suppressed, now);
                            flood.reported = flood.total;
                            flood.lastSummaryMillis = now;
                            suppressedPending = Math.max(0L, suppressedPending - suppressed);
                        }
                    }
                }
            }
            if (fullEntry != null) {
                enqueue(fullEntry);
                logNormal(level, safePart.id() + " " + place + ": " + text, error);
                if (level == Level.FAULT) {
                    synchronized (CHAT_LOCK) {
                        pendingFaultChat = true;
                    }
                }
            } else if (summary != null) {
                enqueue(summary);
                logNormal(
                    Level.NOTE,
                    safePart.id() + " " + place + ": " + text + " (repeated " + summaryCount(summary) + " more times)",
                    null);
            }
        } catch (Throwable loggerFailure) {
            // Logging must never change what the game or an order does.
            try {
                NORMAL_LOG.warn("SCC diagnostics could not write an entry", loggerFailure);
            } catch (Throwable ignored) {
                // nothing left to do
            }
        }
    }

    private static long summaryCount(String summary) {
        int marker = summary.indexOf("[repeated ");
        if (marker < 0) {
            return 0L;
        }
        int end = summary.indexOf(" times", marker + 10);
        if (end < 0) {
            return 0L;
        }
        try {
            return Long.parseLong(summary.substring(marker + 10, end));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static String placeOf(Throwable error) {
        try {
            StackTraceElement[] trace = error == null ? Thread.currentThread()
                .getStackTrace() : error.getStackTrace();
            if (trace != null) {
                for (StackTraceElement frame : trace) {
                    String className = frame.getClassName();
                    if (className.startsWith("io.github.miguelsilvaporto.sccport.")
                        && !className.startsWith("io.github.miguelsilvaporto.sccport.diagnostics.SccLog")
                        && !className.startsWith("io.github.miguelsilvaporto.sccport.diagnostics.SccStory")) {
                        return shortClassName(className) + "." + frame.getMethodName() + ":" + frame.getLineNumber();
                    }
                }
                if (trace.length > 0) {
                    StackTraceElement first = trace[0];
                    return shortClassName(first.getClassName()) + "."
                        + first.getMethodName()
                        + ":"
                        + first.getLineNumber();
                }
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return PLACE_UNKNOWN;
    }

    private static String shortClassName(String className) {
        int dot = className.lastIndexOf('.');
        return dot < 0 ? className : className.substring(dot + 1);
    }

    /** Keeps every entry on its lines even when a mod sends broken or unreadable names. */
    static String clean(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        int length = value.length();
        StringBuilder clean = null;
        for (int i = 0; i < length; i++) {
            char c = value.charAt(i);
            boolean bad = c == '\r' || c == '\n' || c == '\t' || c < 0x20 || c == 0x7f;
            if (bad && clean == null) {
                clean = new StringBuilder(length);
                clean.append(value, 0, i);
            }
            if (clean != null) {
                clean.append(bad ? ' ' : c);
            }
        }
        return clean == null ? value : clean.toString();
    }

    private static String formatEntry(Level level, Part part, String place, String message, Throwable error,
        Context context, long now) {
        StringBuilder text = new StringBuilder(256);
        text.append(formatTime(now))
            .append(' ')
            .append(level.name())
            .append(" mod=")
            .append(modVersion())
            .append(" side=")
            .append(currentSide())
            .append(" thread=")
            .append(
                Thread.currentThread()
                    .getName())
            .append(" tick=")
            .append(currentTick())
            .append(" part=")
            .append(part.id())
            .append(" place=")
            .append(clean(place));
        text.append(" dim=")
            .append(
                context != null && context.dimension != Integer.MIN_VALUE ? String.valueOf(context.dimension) : "-");
        text.append(" pos=");
        if (context != null && context.position) {
            text.append(context.x)
                .append(',')
                .append(context.y)
                .append(',')
                .append(context.z);
        } else {
            text.append('-');
        }
        text.append(" block=")
            .append(context != null && context.block != null && !context.block.isEmpty() ? clean(context.block) : "-");
        text.append(" item=")
            .append(context != null && context.item != null && !context.item.isEmpty() ? clean(context.item) : "-");
        text.append(" player=")
            .append(
                context != null && context.player != null && !context.player.isEmpty() ? clean(context.player) : "-");
        text.append('\n')
            .append(clean(message));
        if (error != null) {
            text.append('\n')
                .append("exception: ")
                .append(
                    error.getClass()
                        .getName());
            String detail = error.getMessage();
            if (detail != null && !detail.isEmpty()) {
                text.append(": ")
                    .append(clean(detail));
            }
            appendStack(text, error);
        }
        Object storyNetwork = context != null ? context.network : null;
        if (storyNetwork == null && context != null && context.world != null && context.position) {
            try {
                storyNetwork = io.github.miguelsilvaporto.sccport.storage.NetworkCache
                    .peek(context.world, context.x, context.y, context.z);
            } catch (Throwable ignored) {
                storyNetwork = null;
            }
        }
        if (storyNetwork != null) {
            List<String> story = SccStory.lines(storyNetwork);
            if (!story.isEmpty()) {
                text.append("\nstory ")
                    .append(SccStory.nameOf(storyNetwork))
                    .append(" (last ")
                    .append(story.size())
                    .append("):");
                for (String line : story) {
                    text.append("\n  ")
                        .append(line);
                }
            }
        }
        return text.toString();
    }

    private static void appendStack(StringBuilder text, Throwable error) {
        try {
            StringWriter buffer = new StringWriter();
            PrintWriter printer = new PrintWriter(buffer);
            error.printStackTrace(printer);
            printer.flush();
            String[] lines = buffer.toString()
                .split("\\r?\\n");
            for (int i = 1; i < lines.length; i++) {
                text.append('\n')
                    .append("    ")
                    .append(lines[i]);
            }
        } catch (Throwable ignored) {
            // the exception class and message are already there
        }
    }

    private static String formatSummary(Level level, Flood flood, long repeated, long now) {
        StringBuilder text = new StringBuilder(192);
        text.append(formatTime(now))
            .append(' ')
            .append(level.name())
            .append(" mod=")
            .append(modVersion())
            .append(" side=")
            .append(currentSide())
            .append(" thread=")
            .append(
                Thread.currentThread()
                    .getName())
            .append(" tick=")
            .append(currentTick())
            .append(" part=")
            .append(flood.part.id())
            .append(" place=")
            .append(clean(flood.place))
            .append(" repeated=")
            .append(repeated)
            .append(" total=")
            .append(flood.total);
        if (flood.dimension != Integer.MIN_VALUE) {
            text.append(" dim=")
                .append(flood.dimension);
        }
        text.append(" pos=")
            .append(flood.x)
            .append(',')
            .append(flood.y)
            .append(',')
            .append(flood.z)
            .append('\n')
            .append("[repeated ")
            .append(repeated)
            .append(" times] ")
            .append(clean(flood.message));
        return text.toString();
    }

    private static void logNormal(Level level, String text, Throwable error) {
        try {
            if (level == Level.WARNING) {
                NORMAL_LOG.warn(text, error);
            } else if (level == Level.FAULT) {
                NORMAL_LOG.error(text, error);
            } else {
                NORMAL_LOG.debug(text);
            }
        } catch (Throwable ignored) {
            // the game log must not break the game either
        }
    }

    private static void enqueue(String line) {
        if (line == null || line.isEmpty()) {
            return;
        }
        try {
            Writer current;
            synchronized (STATE_LOCK) {
                if (writerThread == null || !writerThread.isAlive()) {
                    writer = new Writer(queue);
                    writerThread = new Thread(writer, "scc-diagnostics-writer");
                    writerThread.setDaemon(true);
                    writerThread.start();
                }
                current = writer;
            }
            if (current == null) {
                return;
            }
            if (!queue.offer(line)) {
                dropped.incrementAndGet();
                droppedTotal.incrementAndGet();
            }
        } catch (Throwable ignored) {
            // never throw from logging
        }
    }

    private static String droppedLine(long count) {
        return formatTime(now()) + " NOTICE mod="
            + modVersion()
            + " side="
            + currentSide()
            + " tick="
            + currentTick()
            + " queue full: dropped "
            + count
            + " entries (total dropped "
            + droppedTotal.get()
            + ")";
    }

    private static void flushPendingSummaries() {
        synchronized (FLOOD_LOCK) {
            long now = now();
            for (Flood flood : FLOOD.values()) {
                long unreported = flood.total - flood.reported;
                if (unreported > 0L) {
                    String line = formatSummary(flood.level, flood, unreported, Math.max(now, flood.lastMillis));
                    flood.reported = flood.total;
                    flood.lastSummaryMillis = now;
                    enqueue(line);
                }
            }
            suppressedPending = 0L;
        }
    }

    // ---------------------------------------------------------------------------------------
    // Operator chat line
    // ---------------------------------------------------------------------------------------

    /** At most one short line to the operators every ten minutes when a fault was written. */
    public static void notifyOperators() {
        long now = now();
        if (!takeFaultChat(now)) {
            return;
        }
        try {
            net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
            if (server == null || server.getConfigurationManager() == null
                || server.getConfigurationManager().playerEntityList == null) {
                return;
            }
            net.minecraft.util.ChatComponentTranslation message = new net.minecraft.util.ChatComponentTranslation(
                "scc.diag.fault.chat");
            List<?> players = server.getConfigurationManager().playerEntityList;
            for (Object each : new ArrayList<Object>(players)) {
                if (each instanceof net.minecraft.entity.player.EntityPlayerMP) {
                    net.minecraft.entity.player.EntityPlayerMP player = (net.minecraft.entity.player.EntityPlayerMP) each;
                    if (player.canCommandSenderUseCommand(2, "scc")) {
                        player.addChatMessage(message);
                    }
                }
            }
        } catch (Throwable ignored) {
            // a chat line must never trouble a tick
        }
    }

    /** Package visible so the throttle can be tested without a Minecraft server. */
    static boolean takeFaultChat(long now) {
        synchronized (CHAT_LOCK) {
            if (!pendingFaultChat || !faultMessageEnabled()) {
                return false;
            }
            if (nextFaultChatAt != Long.MIN_VALUE && now >= 0L && now < nextFaultChatAt) {
                return false;
            }
            pendingFaultChat = false;
            nextFaultChatAt = now + FAULT_CHAT_INTERVAL_MILLIS;
            return true;
        }
    }

    public static boolean faultChatDueForTests(long now) {
        return takeFaultChat(now);
    }

    // ---------------------------------------------------------------------------------------
    // Writer thread
    // ---------------------------------------------------------------------------------------

    private static final class Writer implements Runnable {

        private final ArrayBlockingQueue<Object> myQueue;
        private final File folder;
        private final int maxBytes;
        private final int oldFiles;
        private FileOutputStream out;
        private File currentFile;
        private long currentBytes;
        private boolean closed;
        private boolean unwritable;
        private boolean toldUnwritable;

        Writer(ArrayBlockingQueue<Object> queue) {
            this.myQueue = queue;
            this.folder = directory;
            this.maxBytes = maxFileBytes;
            this.oldFiles = maxOldFiles;
        }

        @Override
        public void run() {
            try {
                while (true) {
                    awaitPause();
                    Object item = myQueue.poll(100L, TimeUnit.MILLISECONDS);
                    if (item == null) {
                        writeDroppedNotice();
                        continue;
                    }
                    if (item == STOP_MARK) {
                        // FIFO: everything enqueued before the stop mark has been handled.
                        writeDroppedNotice();
                        close();
                        return;
                    }
                    if (item == FLUSH_MARK) {
                        writeDroppedNotice();
                        synchronized (FLUSH_LOCK) {
                            flushedCount.incrementAndGet();
                            FLUSH_LOCK.notifyAll();
                        }
                        continue;
                    }
                    if (item instanceof String) {
                        writeLine((String) item);
                        writeDroppedNotice();
                    }
                }
            } catch (Throwable failure) {
                markUnwritable(failure);
                close();
            }
        }

        private void awaitPause() {
            synchronized (PAUSE_LOCK) {
                while (paused && !closed) {
                    try {
                        PAUSE_LOCK.wait(50L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread()
                            .interrupt();
                        closed = true;
                        return;
                    }
                }
            }
        }

        private void writeDroppedNotice() {
            long lost = dropped.getAndSet(0L);
            if (lost > 0L) {
                writeLine(droppedLine(lost));
            }
        }

        void writeLine(String line) {
            if (closed || unwritable) {
                return;
            }
            try {
                byte[] bytes = (line.endsWith("\n") ? line : line + "\n").getBytes(StandardCharsets.UTF_8);
                ensureOpen();
                if (out == null) {
                    return;
                }
                if (currentBytes > 0L && currentBytes + bytes.length > maxBytes) {
                    rotate();
                    ensureOpen();
                    if (out == null) {
                        return;
                    }
                }
                out.write(bytes);
                currentBytes += bytes.length;
                writtenEntries.incrementAndGet();
            } catch (Throwable failure) {
                markUnwritable(failure);
            }
        }

        private void ensureOpen() throws IOException {
            if (out != null) {
                return;
            }
            if (folder == null) {
                throw new IOException("no diagnostics folder");
            }
            if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
                throw new IOException("cannot create " + folder);
            }
            File target = new File(folder, FILE_NAME);
            long existing = target.isFile() ? target.length() : 0L;
            if (existing >= maxBytes) {
                rotateExisting(folder, target);
                existing = 0L;
            }
            out = new FileOutputStream(target, true);
            currentFile = target;
            currentBytes = existing;
        }

        private void rotate() {
            try {
                if (out != null) {
                    out.flush();
                    out.close();
                    out = null;
                }
            } catch (IOException ignored) {
                out = null;
            }
            rotateExisting(folder, currentFile == null ? new File(folder, FILE_NAME) : currentFile);
            currentBytes = 0L;
            currentFile = null;
        }

        private void rotateExisting(File targetFolder, File latest) {
            if (latest == null || !latest.isFile()) {
                return;
            }
            int keep = oldFiles;
            for (int index = keep; index >= 1; index--) {
                File from = index == 1 ? latest : oldFile(targetFolder, index - 1);
                File to = oldFile(targetFolder, index);
                if (!from.isFile()) {
                    continue;
                }
                if (to.exists() && !to.delete()) {
                    // Another program holds the oldest file; give the space up rather than lose new logs.
                    continue;
                }
                if (!from.renameTo(to)) {
                    // On Windows a rename can fail when the target exists; copy and delete as a fallback.
                    try {
                        copyThenDelete(from, to);
                    } catch (IOException ignored) {
                        // keep trying the younger files; losing an old file is better than stopping logging
                    }
                }
            }
            if (latest.isFile() && keep == 0) {
                latest.delete();
            }
        }

        private File oldFile(File targetFolder, int index) {
            return new File(targetFolder, "scc-" + index + ".log");
        }

        private void copyThenDelete(File from, File to) throws IOException {
            byte[] buffer = new byte[8192];
            try (java.io.FileInputStream in = new java.io.FileInputStream(from);
                FileOutputStream copy = new FileOutputStream(to)) {
                int read;
                while ((read = in.read(buffer)) > 0) {
                    copy.write(buffer, 0, read);
                }
            }
            from.delete();
        }

        private void markUnwritable(Throwable failure) {
            unwritable = true;
            try {
                if (!toldUnwritable) {
                    toldUnwritable = true;
                    NORMAL_LOG.warn("SCC diagnostics file cannot be written; the game goes on: {}", failure.toString());
                }
            } catch (Throwable ignored) {
                // nothing left
            }
            close();
        }

        void close() {
            closed = true;
            if (out != null) {
                try {
                    out.flush();
                    out.close();
                } catch (IOException ignored) {
                    // nothing left
                }
                out = null;
            }
        }
    }
}
