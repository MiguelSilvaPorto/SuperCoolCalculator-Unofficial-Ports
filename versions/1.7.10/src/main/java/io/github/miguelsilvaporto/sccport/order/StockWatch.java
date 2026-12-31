/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Farm watch adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/StockWatch.java.
 * The port keeps the 32 watched items, the one-hour and one-day histories, the inflow rule and
 * the stop/low messages; 1.7.10 has no toast, so the message is sent to the chat.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Server side histories and alerts of watched farm outputs of one network. */
public final class StockWatch {

    public static final int MAX = 32;
    public static final int FINE = 60;
    public static final int COARSE = 96;
    public static final int COARSE_EVERY = 15;
    public static final int TICKS_PER_MINUTE = 1200;
    public static final int STALL_DEFAULT = 10;
    public static final long UNKNOWN = Long.MIN_VALUE;
    public static final int[] STALL_STEPS = new int[] { 5, 10, 20, 30, 60 };
    private static final int CHECK_DIVISOR = 12;

    /** One watched item and its bounded history. */
    public static final class Entry {

        private final String key;
        private transient ItemKey stack;
        private UUID watcher;
        private boolean alarm = true;
        private long threshold;
        private int stallMinutes = STALL_DEFAULT;
        private final long[] fine = filled(FINE);
        private final long[] inflow = filled(FINE);
        private final long[] coarse = filled(COARSE);
        private long lastSample = -1L;
        private long lastInflow;
        private long lastCount = -1L;
        private long pendingInflow;
        private int minutes;
        private boolean flowing;
        private boolean stalledSent;
        private boolean lowSent;

        Entry(String key) {
            this.key = key == null ? "" : key;
        }

        public String key() {
            return key;
        }

        public ItemKey stack() {
            if (stack == null) {
                stack = TerminalItemCodec.decodeKey(key);
            }
            return stack;
        }

        public UUID watcher() {
            return watcher;
        }

        public boolean alarm() {
            return alarm;
        }

        public long threshold() {
            return threshold;
        }

        public int stallMinutes() {
            return stallMinutes;
        }

        public long lastCount() {
            return lastCount;
        }

        public long pendingInflow() {
            return pendingInflow;
        }

        public boolean flowing() {
            return flowing;
        }

        public boolean stalled() {
            return stalledSent;
        }

        public boolean low() {
            return lowSent;
        }

        public long lastInflow() {
            return lastInflow;
        }

        public long[] fine() {
            return fine.clone();
        }

        public long[] inflow() {
            return inflow.clone();
        }

        public long[] coarse() {
            return coarse.clone();
        }
    }

    private final List<Entry> entries = new ArrayList<Entry>();
    private long lastCheck = Long.MIN_VALUE;

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public void clear() {
        entries.clear();
        lastCheck = Long.MIN_VALUE;
    }

    public Entry byKey(String key) {
        if (key == null) {
            return null;
        }
        for (Entry entry : entries) {
            if (entry.key.equals(key)) {
                return entry;
            }
        }
        return null;
    }

    private static long[] filled(int length) {
        long[] values = new long[length];
        Arrays.fill(values, UNKNOWN);
        return values;
    }

    private static void push(long[] values, long value) {
        if (values.length == 0) {
            return;
        }
        System.arraycopy(values, 1, values, 0, values.length - 1);
        values[values.length - 1] = value;
    }

    /**
     * Adds, removes or keeps a watched key. Returns a language key on refusal ("scc.msg.watch.full"
     * or "scc.msg.watch.bad") or null on success.
     */
    public String watch(String key, boolean on, UUID player, long gameTime, long count) {
        if (key == null || key.isEmpty()) {
            return on ? "scc.msg.watch.bad" : null;
        }
        Entry existing = byKey(key);
        if (!on) {
            if (existing != null) {
                entries.remove(existing);
            }
            return null;
        }
        if (existing != null) {
            existing.watcher = player;
            return null;
        }
        if (entries.size() >= MAX) {
            return "scc.msg.watch.full";
        }
        if (TerminalItemCodec.decodeKey(key) == null) {
            return "scc.msg.watch.bad";
        }
        Entry entry = new Entry(key);
        entry.watcher = player;
        entry.lastInflow = gameTime;
        entry.lastCount = Math.max(0L, count);
        entry.lastSample = gameTime;
        entry.minutes = 1;
        push(entry.fine, entry.lastCount);
        push(entry.inflow, 0L);
        entry.coarse[COARSE - 1] = entry.lastCount;
        entries.add(entry);
        return null;
    }

    /** Changes alarm, minimum and stall time of a watched key; false when it is not watched. */
    public boolean configure(String key, boolean alarm, long threshold, int stallMinutes, UUID player) {
        Entry entry = byKey(key);
        if (entry == null) {
            return false;
        }
        entry.alarm = alarm;
        entry.threshold = Math.max(0L, Math.min(1000000000L, threshold));
        entry.stallMinutes = Math.max(1, Math.min(1440, stallMinutes));
        if (player != null) {
            entry.watcher = player;
        }
        if (entry.threshold <= 0L) {
            entry.lowSent = false;
        }
        return true;
    }

    /**
     * Samples the stock at most once per tenth of a minute, keeps the histories and sends the
     * stop, resume and minimum alerts. Returns true when anything changed and needs saving.
     */
    public boolean tick(World world, NetworkView network) {
        if (entries.isEmpty() || world == null || network == null) {
            return false;
        }
        return tick(world, network.list());
    }

    /** Same sampling over an already read stock map; kept separate for tests and callers with a snapshot. */
    public boolean tick(World world, Map<ItemKey, Long> stock) {
        if (entries.isEmpty() || world == null || stock == null) {
            return false;
        }
        long now = world.getTotalWorldTime();
        int ticksPerMinute = Math.max(1, TICKS_PER_MINUTE);
        long step = Math.max(1L, ticksPerMinute / CHECK_DIVISOR);
        if (lastCheck != Long.MIN_VALUE && now - lastCheck < step && now >= lastCheck) {
            return false;
        }
        lastCheck = now;
        boolean changed = false;
        for (Entry entry : entries) {
            ItemKey key = entry.stack();
            if (key == null) {
                continue;
            }
            Long stored = stock.get(key);
            long count = stored == null ? 0L : stored.longValue();
            long previousCount = entry.lastCount;
            if (previousCount >= 0L && count > previousCount) {
                entry.pendingInflow += count - previousCount;
                entry.lastInflow = now;
                if (entry.stalledSent) {
                    entry.stalledSent = false;
                    tell(world, entry, name(entry, "scc.msg.watch.resumed", false), true);
                }
                entry.flowing = true;
            }
            entry.lastCount = count;
            if (count != previousCount || entry.pendingInflow != 0L) {
                changed = true;
            }
            if (entry.lastSample < 0L || now - entry.lastSample >= ticksPerMinute || now < entry.lastSample) {
                if (entry.lastSample >= 0L && now > entry.lastSample) {
                    long missed = Math.min(60L, (now - entry.lastSample) / ticksPerMinute - 1L);
                    for (long i = 0L; i < missed; i++) {
                        push(entry.fine, UNKNOWN);
                        push(entry.inflow, UNKNOWN);
                    }
                }
                push(entry.fine, count);
                push(entry.inflow, entry.pendingInflow);
                entry.pendingInflow = 0L;
                entry.lastSample = now;
                if (++entry.minutes % COARSE_EVERY == 0 || entry.minutes == 1) {
                    if (entry.minutes == 1) {
                        entry.coarse[COARSE - 1] = count;
                    } else {
                        push(entry.coarse, count);
                    }
                }
                changed = true;
            }
            if (entry.alarm && entry.flowing
                && !entry.stalledSent
                && now - entry.lastInflow >= (long) entry.stallMinutes * ticksPerMinute) {
                entry.stalledSent = true;
                entry.flowing = false;
                tell(
                    world,
                    entry,
                    name(entry, "scc.msg.watch.stopped", false, Integer.valueOf(entry.stallMinutes)),
                    false);
                changed = true;
            }
            if (entry.threshold > 0L) {
                if (count < entry.threshold && !entry.lowSent) {
                    entry.lowSent = true;
                    if (entry.alarm) {
                        tell(
                            world,
                            entry,
                            name(entry, "scc.msg.watch.low", false, Long.valueOf(entry.threshold), Long.valueOf(count)),
                            false);
                    }
                    changed = true;
                } else if (count >= entry.threshold && entry.lowSent) {
                    entry.lowSent = false;
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** Builds the chat line: the item name is reused as often as the format asks. */
    private static IChatComponent name(Entry entry, String key, boolean unused, Object... extra) {
        ItemKey stack = entry.stack();
        IChatComponent label = stack == null ? new ChatComponentText(entry.key)
            : stack.toStack(1)
                .func_151000_E();
        Object[] args = new Object[extra.length + 1];
        args[0] = label;
        System.arraycopy(extra, 0, args, 1, extra.length);
        return new ChatComponentTranslation(key, args);
    }

    private static void tell(World world, Entry entry, IChatComponent message, boolean good) {
        if (entry.watcher == null || world == null) {
            return;
        }
        EntityPlayer player = null;
        try {
            player = world.func_152378_a(entry.watcher);
        } catch (Throwable ignored) {
            player = null;
        }
        if (player == null) {
            return;
        }
        IChatComponent line = new ChatComponentTranslation("scc.msg.watch.prefix");
        line.getChatStyle()
            .setColor(EnumChatFormatting.DARK_AQUA);
        line.appendSibling(new ChatComponentText(" "));
        IChatComponent body = message;
        body.getChatStyle()
            .setColor(good ? EnumChatFormatting.GREEN : EnumChatFormatting.GOLD);
        line.appendSibling(body);
        player.addChatMessage(line);
    }

    private static NBTTagCompound writeTag(Entry entry, boolean forClient, long now) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", entry.key);
        if (entry.watcher != null && !forClient) {
            tag.setString("who", entry.watcher.toString());
        }
        tag.setBoolean("alarm", entry.alarm);
        tag.setLong("min", entry.threshold);
        tag.setInteger("stall", entry.stallMinutes);
        tag.setTag("fine", longArray(entry.fine));
        tag.setTag("in", longArray(entry.inflow));
        tag.setTag("coarse", longArray(entry.coarse));
        tag.setBoolean("flowing", entry.flowing);
        tag.setBoolean("stalled", entry.stalledSent);
        tag.setBoolean("low", entry.lowSent);
        if (forClient) {
            tag.setLong("sinceIn", entry.lastSample < 0L ? -1L : Math.max(0L, now - entry.lastInflow));
            tag.setLong("count", Math.max(0L, entry.lastCount));
        } else {
            tag.setInteger("minutes", entry.minutes);
            tag.setLong("lastSample", entry.lastSample);
            tag.setLong("lastIn", entry.lastInflow);
            tag.setLong("lastCount", entry.lastCount);
            tag.setLong("pending", entry.pendingInflow);
        }
        return tag;
    }

    private static Entry readTag(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("k", 8)) {
            return null;
        }
        Entry entry = new Entry(tag.getString("k"));
        if (entry.key.isEmpty()) {
            return null;
        }
        if (tag.hasKey("who", 8)) {
            try {
                entry.watcher = UUID.fromString(tag.getString("who"));
            } catch (IllegalArgumentException ignored) {
                entry.watcher = null;
            }
        }
        entry.alarm = !tag.hasKey("alarm") || tag.getBoolean("alarm");
        entry.threshold = Math.max(0L, Math.min(1000000000L, tag.getLong("min")));
        entry.stallMinutes = tag.hasKey("stall") ? Math.max(1, Math.min(1440, tag.getInteger("stall"))) : STALL_DEFAULT;
        copyInto(readLongs(tag, "fine"), entry.fine);
        copyInto(readLongs(tag, "in"), entry.inflow);
        copyInto(readLongs(tag, "coarse"), entry.coarse);
        entry.minutes = Math.max(0, tag.getInteger("minutes"));
        entry.flowing = tag.getBoolean("flowing");
        entry.stalledSent = tag.getBoolean("stalled");
        entry.lowSent = tag.getBoolean("low");
        entry.lastSample = tag.hasKey("lastSample") ? tag.getLong("lastSample") : -1L;
        entry.lastInflow = tag.getLong("lastIn");
        entry.lastCount = tag.hasKey("lastCount") ? tag.getLong("lastCount") : -1L;
        entry.pendingInflow = tag.getLong("pending");
        return entry;
    }

    private static void copyInto(long[] source, long[] target) {
        if (source == null || source.length == 0 || target.length == 0) {
            return;
        }
        int count = Math.min(source.length, target.length);
        System.arraycopy(source, source.length - count, target, target.length - count, count);
    }

    private static NBTTagByteArray longArray(long[] values) {
        byte[] bytes = new byte[values.length * 8];
        for (int i = 0; i < values.length; i++) {
            long value = values[i];
            for (int j = 0; j < 8; j++) {
                bytes[i * 8 + j] = (byte) (value >>> (56 - j * 8));
            }
        }
        return new NBTTagByteArray(bytes);
    }

    private static long[] readLongs(NBTTagCompound tag, String key) {
        if (tag == null || !tag.hasKey(key, 7)) {
            return new long[0];
        }
        byte[] bytes = ((NBTTagByteArray) tag.getTag(key)).func_150292_c();
        int count = bytes.length / 8;
        long[] values = new long[count];
        for (int i = 0; i < count; i++) {
            long value = 0L;
            for (int j = 0; j < 8; j++) {
                value = value << 8 | bytes[i * 8 + j] & 0xFFL;
            }
            values[i] = value;
        }
        return values;
    }

    /** Reads one of the history arrays sent to the client, padded with UNKNOWN to {@code expected}. */
    public static long[] decodeLongs(NBTTagCompound tag, String key, int expected) {
        long[] target = filled(Math.max(0, expected));
        copyInto(readLongs(tag, key), target);
        return target;
    }

    /** Saves all watched entries into the controller tag under stockwatch. */
    public void save(NBTTagCompound tag) {
        if (tag == null || entries.isEmpty()) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (Entry entry : entries) {
            list.appendTag(writeTag(entry, false, 0L));
        }
        tag.setTag("stockwatch", list);
    }

    /** Loads the watched entries; missing key clears them. */
    public void load(NBTTagCompound tag) {
        entries.clear();
        lastCheck = Long.MIN_VALUE;
        if (tag == null || !tag.hasKey("stockwatch", 9)) {
            return;
        }
        NBTTagList list = tag.getTagList("stockwatch", 10);
        for (int i = 0; i < list.tagCount() && entries.size() < MAX; i++) {
            Entry entry = readTag(list.getCompoundTagAt(i));
            if (entry != null && byKey(entry.key) == null) {
                entries.add(entry);
            }
        }
    }

    /** The list of watched items sent to the order list window of one player. */
    public NBTTagList writeForClient(long now) {
        NBTTagList list = new NBTTagList();
        for (Entry entry : entries) {
            list.appendTag(writeTag(entry, true, now));
        }
        return list;
    }

    public static String num(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
