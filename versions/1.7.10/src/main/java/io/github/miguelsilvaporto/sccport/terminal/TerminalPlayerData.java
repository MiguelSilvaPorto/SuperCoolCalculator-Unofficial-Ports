/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-player terminal size rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/TerminalMenu.java (rows/cols in the PlayerPersisted compound).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Stores the terminal's columns and rows in the player's persistent data, inside the compound
 * Forge copies across death and respawn ({@code PlayerPersisted}), like the original 1.7.3
 * menu. Old values saved at the top level by earlier port builds are read once and moved.
 */
public final class TerminalPlayerData {

    public static final String PERSISTED_TAG = "PlayerPersisted";
    public static final String KEY_COLUMNS = "scc_unofficial_terminal_cols";
    public static final String KEY_ROWS = "scc_unofficial_terminal_rows";
    public static final String CRAFTING_KEY_COLUMNS = "scc_unofficial_crafting_cols";
    public static final String CRAFTING_KEY_ROWS = "scc_unofficial_crafting_rows";

    private TerminalPlayerData() {}

    /** Reads both sizes into {columns, rows}, clamped to the terminal limits. */
    public static int[] readLayout(NBTTagCompound data) {
        return new int[] { TerminalLayout.clampColumns(readInt(data, KEY_COLUMNS, TerminalLayout.DEFAULT_COLUMNS)),
            TerminalLayout.clampRows(readInt(data, KEY_ROWS, TerminalLayout.DEFAULT_ROWS)) };
    }

    public static void writeLayout(NBTTagCompound data, int columns, int rows) {
        writeInt(data, KEY_COLUMNS, TerminalLayout.clampColumns(columns));
        writeInt(data, KEY_ROWS, TerminalLayout.clampRows(rows));
    }

    /** Crafting terminals have their own defaults (3 rows) and their own saved layout. */
    public static int[] readCraftingLayout(NBTTagCompound data) {
        return new int[] {
            TerminalLayout.clampColumns(readInt(data, CRAFTING_KEY_COLUMNS, TerminalLayout.DEFAULT_COLUMNS)),
            TerminalLayout.clampRows(readInt(data, CRAFTING_KEY_ROWS, CraftingTerminalLayout.DEFAULT_ROWS)) };
    }

    public static void writeCraftingLayout(NBTTagCompound data, int columns, int rows) {
        writeInt(data, CRAFTING_KEY_COLUMNS, TerminalLayout.clampColumns(columns));
        writeInt(data, CRAFTING_KEY_ROWS, TerminalLayout.clampRows(rows));
    }

    public static int readInt(NBTTagCompound data, String key, int fallback) {
        if (data == null || key == null || key.isEmpty()) {
            return fallback;
        }
        NBTTagCompound box = box(data, false);
        if (box != null && box.hasKey(key)) {
            return box.getInteger(key);
        }
        if (data.hasKey(key)) {
            return data.getInteger(key);
        }
        return fallback;
    }

    public static void writeInt(NBTTagCompound data, String key, int value) {
        if (data == null || key == null || key.isEmpty()) {
            return;
        }
        NBTTagCompound box = box(data, true);
        box.setInteger(key, value);
        if (data.hasKey(key)) {
            data.removeTag(key);
        }
    }

    private static NBTTagCompound box(NBTTagCompound data, boolean create) {
        if (data.getTag(PERSISTED_TAG) instanceof NBTTagCompound) {
            return (NBTTagCompound) data.getTag(PERSISTED_TAG);
        }
        if (!create) {
            return null;
        }
        NBTTagCompound box = new NBTTagCompound();
        data.setTag(PERSISTED_TAG, box);
        return box;
    }
}
