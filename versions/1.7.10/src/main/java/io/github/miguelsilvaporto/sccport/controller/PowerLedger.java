/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Load shedding and power history, ported from SCC 1.7.3's PowerLedger.
 */
package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;

/** Tracks generation/use history and sheds low-priority groups when power runs short. */
public final class PowerLedger implements io.github.miguelsilvaporto.sccport.storage.NetworkView.PowerBook {

    public static final int HISTORY = 96;
    public static final int SAMPLE_TICKS = 250;
    private static final long LOW_TICKS = 1200L;
    private static final long RESTORE_TICKS = 6000L;
    private static final int SHED_WAIT = 5;
    private static final int RESTORE_WAIT = 10;
    private static final long BOUNCE_SECONDS = 120L;
    private static final long HOLD_FIRST = 30L;
    private static final long HOLD_MAX = 600L;

    private final Map<String, Long> fedNow = new HashMap<String, Long>();
    private final Map<String, Long> drawnNow = new HashMap<String, Long>();
    private Map<String, Long> fedRate = new LinkedHashMap<String, Long>();
    private Map<String, Long> drawnRate = new LinkedHashMap<String, Long>();
    private long storedBefore = -1L;
    private final long[] histGen = new long[HISTORY];
    private final long[] histUse = new long[HISTORY];
    private final int[] histFill = new int[HISTORY];
    private int histAt;
    private int histCount;
    private long sumGen;
    private long sumUse;
    private long sumFill;
    private int sumN;
    private long sampleStart = -1L;
    private boolean enabled = true;
    private final List<String> order = new ArrayList<String>(PowerGroups.defaultOrder());
    private final LinkedHashSet<String> shed = new LinkedHashSet<String>();
    private int shedWait;
    private int restoreWait;
    private final Map<String, Long> shedDraw = new HashMap<String, Long>();
    private long seconds;
    private String lastOn;
    private long lastOnAt;
    private final Map<String, Long> holdUntil = new HashMap<String, Long>();
    private final Map<String, Integer> bounces = new HashMap<String, Integer>();

    @Override
    public void fed(String source, long amount) {
        if (source == null || amount <= 0L) {
            return;
        }
        Long old = fedNow.get(source);
        fedNow.put(source, (old == null ? 0L : old.longValue()) + amount);
    }

    @Override
    public void drew(String group, long amount) {
        if (group == null || amount == 0L) {
            return;
        }
        Long old = drawnNow.get(group);
        drawnNow.put(group, (old == null ? 0L : old.longValue()) + amount);
    }

    public Map<String, Long> fedRate() {
        return fedRate;
    }

    public Map<String, Long> drawnRate() {
        return drawnRate;
    }

    public boolean enabled() {
        return enabled;
    }

    public List<String> order() {
        return order;
    }

    public Set<String> shed() {
        return shed;
    }

    public boolean isShed(String group) {
        return shed.contains(group);
    }

    public void setEnabled(boolean value) {
        this.enabled = value;
        if (!value) {
            this.shed.clear();
        }
    }

    public boolean move(String group, int delta) {
        int index = order.indexOf(group);
        int target = index + delta;
        if (index < 0 || target < 0 || target >= order.size()) {
            return false;
        }
        String moved = order.remove(index);
        order.add(target, moved);
        return true;
    }

    public void resetOrder() {
        order.clear();
        order.addAll(PowerGroups.defaultOrder());
    }

    /**
     * One billing second: record rates, sample history and decide shedding.
     *
     * @param groupCost  base cost per group (hundredths of FE per tick)
     * @param drawnFe    total FE drawn from the network this second
     * @param stored     total FE stored now
     * @param capacity   total FE capacity now
     * @param overloaded true when base costs could not be paid
     * @param gameTime   world time in ticks
     * @param powered    true when power billing is active
     */
    public void second(Map<String, Long> groupCost, long drawnFe, long stored, long capacity, boolean overloaded,
        long gameTime, boolean powered) {
        long fedTotal = 0L;
        for (Long value : fedNow.values()) {
            fedTotal += value == null ? 0L : value.longValue();
        }
        long drawnTotal = 0L;
        for (Long value : drawnNow.values()) {
            drawnTotal += value == null ? 0L : value.longValue();
        }
        boolean capacityKnown = capacity > 0L && capacity < 2305843009213693951L && stored < 2305843009213693951L;
        boolean storedKnown = capacity > 0L && stored >= 0L && stored < 2305843009213693951L;
        if (storedKnown && storedBefore >= 0L) {
            long other = stored - storedBefore + drawnFe + drawnTotal - fedTotal;
            if (other > 0L) {
                Long old = fedNow.get("other");
                fedNow.put("other", (old == null ? 0L : old.longValue()) + other);
            }
        }
        storedBefore = storedKnown ? stored : -1L;

        LinkedHashMap<String, Long> nextFed = new LinkedHashMap<String, Long>();
        for (Map.Entry<String, Long> entry : fedNow.entrySet()) {
            long value = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (value > 0L) {
                nextFed.put(entry.getKey(), value * 5L);
            }
        }
        LinkedHashMap<String, Long> nextDrawn = new LinkedHashMap<String, Long>();
        for (Map.Entry<String, Long> entry : drawnNow.entrySet()) {
            long value = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (value > 0L) {
                nextDrawn.put(entry.getKey(), value * 5L);
            }
        }
        fedRate = nextFed;
        drawnRate = nextDrawn;
        fedNow.clear();
        drawnNow.clear();

        long gen = 0L;
        for (Long value : nextFed.values()) {
            gen += value == null ? 0L : value.longValue();
        }
        long use = 0L;
        for (Map.Entry<String, Long> entry : groupCost.entrySet()) {
            if (!shed.contains(entry.getKey())) {
                use += entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
            }
        }
        for (Long value : nextDrawn.values()) {
            use += value == null ? 0L : value.longValue();
        }

        int fill = capacity <= 0L ? 0
            : (!capacityKnown ? (stored > 0L ? 1000 : 0) : (int) Math.min(1000L, (long) (1000.0D * stored / capacity)));
        sample(gameTime, gen, use, fill);
        if (powered && enabled) {
            decide(groupCost, nextDrawn, fill, stored, gen, use, overloaded);
        } else {
            shed.clear();
        }
    }

    private static long lasts(long stored, long gen, long use) {
        long deficit = use - gen;
        if (deficit <= 0L) {
            return Long.MAX_VALUE;
        }
        if (stored >= 46116860184273879L) {
            return Long.MAX_VALUE;
        }
        return Math.max(0L, stored) * 100L / deficit;
    }

    private void decide(Map<String, Long> groupCost, Map<String, Long> drawn, int fill, long stored, long gen, long use,
        boolean overloaded) {
        seconds++;
        if (shedWait > 0) {
            shedWait--;
        }
        if (lastOn != null && seconds - lastOnAt > BOUNCE_SECONDS) {
            bounces.remove(lastOn);
            lastOn = null;
        }
        boolean shortage = overloaded || (fill < 900 && lasts(stored, gen, use) < LOW_TICKS);
        if (shortage) {
            restoreWait = RESTORE_WAIT;
            if (shedWait <= 0 || overloaded) {
                long lastOnDraw = lastOn == null ? 0L : valueOf(groupCost, lastOn) + valueOf(drawn, lastOn);
                if (lastOn != null && !shed.contains(lastOn) && lastOnDraw > 0L && use - gen <= lastOnDraw) {
                    String group = lastOn;
                    Integer oldBounces = bounces.get(group);
                    int nextBounces = (oldBounces == null ? 0 : oldBounces.intValue()) + 1;
                    bounces.put(group, Integer.valueOf(nextBounces));
                    long hold = Math.min(HOLD_MAX, HOLD_FIRST << Math.min(5, nextBounces - 1));
                    holdUntil.put(group, Long.valueOf(seconds + hold));
                    lastOn = null;
                    switchOff(
                        group,
                        lastOnDraw,
                        stored,
                        overloaded,
                        " (the shortage came right after it was switched back on - kept off for " + hold + " s)");
                } else {
                    for (int i = 0; i < order.size(); i++) {
                        String group = order.get(i);
                        if (shed.contains(group)) {
                            continue;
                        }
                        long draw = valueOf(groupCost, group) + valueOf(drawn, group);
                        if (draw > 0L) {
                            switchOff(group, draw, stored, overloaded, "");
                            return;
                        }
                    }
                }
            }
        } else if (!shed.isEmpty()) {
            ArrayList<String> restore = new ArrayList<String>(shed);
            Collections.reverse(restore);
            String candidate = null;
            for (int i = 0; i < restore.size(); i++) {
                String group = restore.get(i);
                long held = holdUntil.containsKey(group) ? holdUntil.get(group)
                    .longValue() : 0L;
                if (held <= seconds) {
                    long draw = Math.max(valueOf(groupCost, group), valueOf(shedDraw, group));
                    if (fill >= 900 || lasts(stored, gen, use + draw) >= RESTORE_TICKS) {
                        candidate = group;
                        break;
                    }
                }
            }
            if (candidate == null) {
                restoreWait = RESTORE_WAIT;
            } else {
                restoreWait--;
                if (restoreWait <= 0) {
                    restoreWait = RESTORE_WAIT;
                    shed.remove(candidate);
                    shedDraw.remove(candidate);
                    lastOn = candidate;
                    lastOnAt = seconds;
                    SccLog.note(SccLog.Part.NETWORK, "power: enough power again - switched on: " + candidate);
                }
            }
        }
    }

    private void switchOff(String group, long draw, long stored, boolean overloaded, String reason) {
        shed.add(group);
        shedDraw.put(group, Long.valueOf(draw));
        shedWait = SHED_WAIT;
        SccLog.note(
            SccLog.Part.NETWORK,
            "power: shortage (" + stored
                + " FE stored"
                + (overloaded ? ", base costs unpaid" : "")
                + ") - switched off: "
                + group
                + reason);
    }

    private void sample(long gameTime, long gen, long use, int fill) {
        if (sampleStart < 0L || gameTime < sampleStart) {
            sampleStart = gameTime;
        }
        sumGen += gen;
        sumUse += use;
        sumFill += fill;
        sumN++;
        if (gameTime - sampleStart >= SAMPLE_TICKS) {
            histGen[histAt] = sumGen / Math.max(1, sumN);
            histUse[histAt] = sumUse / Math.max(1, sumN);
            histFill[histAt] = (int) (sumFill / Math.max(1, sumN));
            histAt = (histAt + 1) % HISTORY;
            histCount = Math.min(HISTORY, histCount + 1);
            sumGen = sumUse = sumFill = 0L;
            sumN = 0;
            sampleStart = gameTime;
        }
    }

    public void writeView(NBTTagCompound tag, Map<String, Long> groupCost, Map<String, Integer> groupCount) {
        StringBuilder src = new StringBuilder();
        for (Map.Entry<String, Long> entry : fedRate.entrySet()) {
            if (src.length() > 0) {
                src.append(';');
            }
            src.append(entry.getKey())
                .append('=')
                .append(entry.getValue());
        }
        tag.setString("pw_src", src.toString());

        LinkedHashSet<String> groups = new LinkedHashSet<String>(groupCost.keySet());
        groups.addAll(drawnRate.keySet());
        StringBuilder use = new StringBuilder();
        for (String group : groups) {
            if (use.length() > 0) {
                use.append(';');
            }
            use.append(group)
                .append('=')
                .append(valueOf(groupCost, group))
                .append(',')
                .append(valueOf(drawnRate, group))
                .append(',')
                .append(groupCount == null ? 0 : countOf(groupCount, group));
        }
        tag.setString("pw_use", use.toString());
        tag.setString("pw_order", join(order));
        tag.setString("pw_shed", join(new ArrayList<String>(shed)));
        tag.setBoolean("pw_on", enabled);

        long[] gen = new long[histCount];
        long[] useHist = new long[histCount];
        int[] fill = new int[histCount];
        int start = (histAt - histCount + HISTORY) % HISTORY;
        for (int i = 0; i < histCount; i++) {
            int index = (start + i) % HISTORY;
            gen[i] = histGen[index];
            useHist[i] = histUse[index];
            fill[i] = histFill[index];
        }
        putLongArray(tag, "pw_hg", gen);
        putLongArray(tag, "pw_hu", useHist);
        tag.setIntArray("pw_hf", fill);
    }

    public String signature() {
        return fedRate + "|" + drawnRate + "|" + order + "|" + shed + "|" + enabled + "|" + histAt + "/" + histCount;
    }

    /** Only what the player chose, for the dropped item and for copied settings; nothing at the default. */
    public void saveSettings(NBTTagCompound tag) {
        boolean ownOrder = !order.equals(PowerGroups.defaultOrder());
        if (enabled && !ownOrder) {
            return;
        }
        NBTTagCompound book = new NBTTagCompound();
        book.setBoolean("on", enabled);
        book.setString("order", join(order));
        tag.setTag("powerorder", book);
    }

    public void loadSettings(NBTTagCompound tag) {
        NBTTagCompound book = tag == null ? new NBTTagCompound() : tag.getCompoundTag("powerorder");
        setEnabled(!book.hasKey("on") || book.getBoolean("on"));
        readOrder(book.getString("order"));
    }

    private void readOrder(String text) {
        List<String> loaded = new ArrayList<String>();
        for (String part : split(text, ',')) {
            if (PowerGroups.isSheddable(part) && !loaded.contains(part)) {
                loaded.add(part);
            }
        }
        for (String part : PowerGroups.defaultOrder()) {
            if (!loaded.contains(part)) {
                loaded.add(part);
            }
        }
        order.clear();
        order.addAll(loaded);
    }

    public void save(NBTTagCompound tag) {
        NBTTagCompound book = new NBTTagCompound();
        book.setBoolean("on", enabled);
        book.setString("order", join(order));
        book.setString("shed", join(new ArrayList<String>(shed)));
        putLongArray(book, "hg", histGen.clone());
        putLongArray(book, "hu", histUse.clone());
        book.setIntArray("hf", histFill.clone());
        book.setInteger("hat", histAt);
        book.setInteger("hn", histCount);
        tag.setTag("powerbook", book);
    }

    public void load(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("powerbook")) {
            return;
        }
        NBTTagCompound book = tag.getCompoundTag("powerbook");
        enabled = !book.hasKey("on") || book.getBoolean("on");
        Set<String> known = new HashSet<String>(PowerGroups.defaultOrder());
        readOrder(book.getString("order"));
        shed.clear();
        for (String part : split(book.getString("shed"), ',')) {
            if (known.contains(part)) {
                shed.add(part);
            }
        }
        long[] gen = getLongArray(book, "hg", HISTORY);
        long[] use = getLongArray(book, "hu", HISTORY);
        int[] fill = book.getIntArray("hf");
        for (int i = 0; i < HISTORY; i++) {
            histGen[i] = i < gen.length ? gen[i] : 0L;
            histUse[i] = i < use.length ? use[i] : 0L;
            histFill[i] = fill != null && i < fill.length ? fill[i] : 0;
        }
        histAt = Math.floorMod(book.getInteger("hat"), HISTORY);
        histCount = Math.max(0, Math.min(HISTORY, book.getInteger("hn")));
    }

    private static long valueOf(Map<String, Long> map, String key) {
        if (map == null || key == null) {
            return 0L;
        }
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static int countOf(Map<String, Integer> map, String key) {
        if (map == null || key == null) {
            return 0;
        }
        Integer value = map.get(key);
        return value == null ? 0 : value.intValue();
    }

    private static String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(values.get(i));
        }
        return out.toString();
    }

    private static List<String> split(String text, char separator) {
        List<String> out = new ArrayList<String>();
        if (text == null || text.trim()
            .isEmpty()) {
            return out;
        }
        int start = 0;
        for (int i = 0; i <= text.length(); i++) {
            if (i == text.length() || text.charAt(i) == separator) {
                String part = text.substring(start, i)
                    .trim();
                if (!part.isEmpty()) {
                    out.add(part);
                }
                start = i + 1;
            }
        }
        return out;
    }

    private static void putLongArray(NBTTagCompound tag, String key, long[] values) {
        byte[] bytes = new byte[values.length * 8];
        for (int i = 0; i < values.length; i++) {
            long value = values[i];
            int offset = i * 8;
            bytes[offset] = (byte) (value >>> 56);
            bytes[offset + 1] = (byte) (value >>> 48);
            bytes[offset + 2] = (byte) (value >>> 40);
            bytes[offset + 3] = (byte) (value >>> 32);
            bytes[offset + 4] = (byte) (value >>> 24);
            bytes[offset + 5] = (byte) (value >>> 16);
            bytes[offset + 6] = (byte) (value >>> 8);
            bytes[offset + 7] = (byte) value;
        }
        tag.setByteArray(key, bytes);
    }

    private static long[] getLongArray(NBTTagCompound tag, String key, int expected) {
        if (tag == null || !tag.hasKey(key)) {
            return new long[0];
        }
        byte[] bytes = tag.getByteArray(key);
        if (bytes == null || bytes.length < 8) {
            return new long[0];
        }
        int count = bytes.length / 8;
        long[] out = new long[count];
        for (int i = 0; i < count; i++) {
            int offset = i * 8;
            out[i] = ((long) bytes[offset] & 0xFFL) << 56 | ((long) bytes[offset + 1] & 0xFFL) << 48
                | ((long) bytes[offset + 2] & 0xFFL) << 40
                | ((long) bytes[offset + 3] & 0xFFL) << 32
                | ((long) bytes[offset + 4] & 0xFFL) << 24
                | ((long) bytes[offset + 5] & 0xFFL) << 16
                | ((long) bytes[offset + 6] & 0xFFL) << 8
                | ((long) bytes[offset + 7] & 0xFFL);
        }
        return out;
    }

    /** Client-side snapshot of the power view, read from the sync tag. */
    public static final class View {

        public static final View EMPTY = new View(
            Collections.<String, Long>emptyMap(),
            Collections.<String, long[]>emptyMap(),
            Collections.<String>emptyList(),
            Collections.<String>emptySet(),
            true,
            new long[0],
            new long[0],
            new int[0]);

        private final Map<String, Long> sources;
        private final Map<String, long[]> groups;
        private final List<String> order;
        private final Set<String> shed;
        private final boolean enabled;
        private final long[] histGen;
        private final long[] histUse;
        private final int[] histFill;

        public View(Map<String, Long> sources, Map<String, long[]> groups, List<String> order, Set<String> shed,
            boolean enabled, long[] histGen, long[] histUse, int[] histFill) {
            this.sources = sources;
            this.groups = groups;
            this.order = order;
            this.shed = shed;
            this.enabled = enabled;
            this.histGen = histGen;
            this.histUse = histUse;
            this.histFill = histFill;
        }

        public Map<String, Long> sources() {
            return sources;
        }

        public Map<String, long[]> groups() {
            return groups;
        }

        public List<String> order() {
            return order;
        }

        public Set<String> shed() {
            return shed;
        }

        public boolean enabled() {
            return enabled;
        }

        public long[] histGen() {
            return histGen;
        }

        public long[] histUse() {
            return histUse;
        }

        public int[] histFill() {
            return histFill;
        }

        public long generation() {
            long total = 0L;
            for (Long value : sources.values()) {
                total += value == null ? 0L : value.longValue();
            }
            return total;
        }

        public long consumption() {
            long total = 0L;
            for (Map.Entry<String, long[]> entry : groups.entrySet()) {
                long[] row = entry.getValue();
                if (row == null) {
                    continue;
                }
                if (!shed.contains(entry.getKey())) {
                    total += row.length > 0 ? row[0] : 0L;
                }
                total += row.length > 1 ? row[1] : 0L;
            }
            return total;
        }

        public static View read(NBTTagCompound tag) {
            if (tag == null || !tag.hasKey("pw_use")) {
                return EMPTY;
            }
            LinkedHashMap<String, Long> sources = new LinkedHashMap<String, Long>();
            for (String part : split(tag.getString("pw_src"), ';')) {
                int eq = part.indexOf('=');
                if (eq > 0) {
                    try {
                        sources.put(part.substring(0, eq), Long.parseLong(part.substring(eq + 1)));
                    } catch (NumberFormatException ignored) {
                        // ignore broken entry
                    }
                }
            }
            LinkedHashMap<String, long[]> groups = new LinkedHashMap<String, long[]>();
            for (String part : split(tag.getString("pw_use"), ';')) {
                int eq = part.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String[] fields = part.substring(eq + 1)
                    .split(",");
                if (fields.length < 3) {
                    continue;
                }
                try {
                    groups.put(
                        part.substring(0, eq),
                        new long[] { Long.parseLong(fields[0].trim()), Long.parseLong(fields[1].trim()),
                            Long.parseLong(fields[2].trim()) });
                } catch (NumberFormatException ignored) {
                    // ignore broken entry
                }
            }
            ArrayList<String> order = new ArrayList<String>();
            for (String part : split(tag.getString("pw_order"), ',')) {
                order.add(part);
            }
            LinkedHashSet<String> shed = new LinkedHashSet<String>();
            for (String part : split(tag.getString("pw_shed"), ',')) {
                shed.add(part);
            }
            long[] histGen = getLongArray(tag, "pw_hg", 0);
            long[] histUse = getLongArray(tag, "pw_hu", 0);
            int[] histFill = tag.getIntArray("pw_hf");
            return new View(
                sources,
                groups,
                order,
                shed,
                !tag.hasKey("pw_on") || tag.getBoolean("pw_on"),
                histGen == null ? new long[0] : histGen,
                histUse == null ? new long[0] : histUse,
                histFill == null ? new int[0] : histFill);
        }
    }
}
