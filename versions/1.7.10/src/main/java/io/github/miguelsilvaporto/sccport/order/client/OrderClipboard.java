/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Status of the clipboard import answer of the order list window; pure translation input so
 * the wording can be tested without the Minecraft client classes.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.order.OrderBook;

/** Maps the server's clipboard answer to the status line the player sees. */
public final class OrderClipboard {

    /** Formats one translation key; the screen wraps {@code I18n.format} around it. */
    public interface Translator {

        String format(String key, Object... args);
    }

    public static final class Notice {

        private final String key;
        private final Object[] args;
        private final int unknown;
        private final boolean good;

        private Notice(String key, Object[] args, int unknown, boolean good) {
            this.key = key;
            this.args = args;
            this.unknown = unknown;
            this.good = good;
        }

        public String key() {
            return key;
        }

        public Object[] args() {
            return args == null ? new Object[0] : args.clone();
        }

        public int unknown() {
            return unknown;
        }

        public boolean good() {
            return good;
        }

        /** Full status text including the count of lines that were not understood. */
        public String text(Translator translator) {
            String result = translator.format(key, args);
            if (unknown > 0) {
                result = translator.format("scc.gui.orderlist.clipboard.unknown", Integer.valueOf(unknown)) + " "
                    + result;
            }
            return result;
        }
    }

    private OrderClipboard() {}

    public static Notice read(NBTTagCompound clip) {
        if (clip == null) {
            return null;
        }
        String result = clip.getString("r");
        int lines = clip.getInteger("n");
        int dropped = clip.getInteger("dropped");
        int unknown = Math.max(0, clip.getInteger("unknown"));
        if ("none".equals(result)) {
            return new Notice("scc.gui.orderlist.clipboard.none", new Object[0], unknown, false);
        }
        if ("done".equals(result)) {
            return new Notice(
                "scc.gui.orderlist.clipboard.imported",
                new Object[] { Integer.valueOf(lines), Integer.valueOf(0) },
                unknown,
                true);
        }
        if ("cut".equals(result)) {
            return new Notice(
                "scc.gui.orderlist.clipboard.cut",
                new Object[] { Integer.valueOf(lines), Integer.valueOf(dropped) },
                unknown,
                false);
        }
        if ("full".equals(result)) {
            return new Notice(
                "scc.msg.orderlist.full",
                new Object[] { Integer.valueOf(OrderBook.MAX_LISTS) },
                unknown,
                false);
        }
        if ("imported".equals(result)) {
            return new Notice(
                "scc.gui.orderlist.clipboard.imported",
                new Object[] { Integer.valueOf(lines), Integer.valueOf(0) },
                unknown,
                true);
        }
        return null;
    }
}
