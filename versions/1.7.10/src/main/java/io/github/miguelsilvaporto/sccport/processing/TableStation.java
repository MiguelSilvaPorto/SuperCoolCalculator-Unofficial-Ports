/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Settings and status of the enchanting table / anvil station in front of a Processing
 * Calculator, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/TableStation.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.block.Block;
import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockEnchantmentTable;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Pure station settings, clamped and persisted like the original TableStation. */
public final class TableStation {

    public static final int NONE = 0;
    public static final int ENCHANT = 1;
    public static final int ANVIL = 2;
    public static final int SLOT_BEST = 0;
    public static final int MAX_LEVELS = 39;
    public static final int MAX_KEEP = 9999;

    private ItemKey item;
    private ItemKey extra;
    private int keep = 1;
    private int maxLevels = MAX_LEVELS;
    private int slotMode = SLOT_BEST;
    private boolean anvilLost;
    private int anvilFacing = 2;
    private String statusKey = "";
    private int statusLevel;
    private int statusArg;

    public static int kindOf(Block block) {
        if (block == null) {
            return NONE;
        }
        if (block instanceof BlockEnchantmentTable) {
            return ENCHANT;
        }
        return block instanceof BlockAnvil ? ANVIL : NONE;
    }

    public ItemKey item() {
        return item;
    }

    public ItemKey extra() {
        return extra;
    }

    public int keep() {
        return keep;
    }

    public int maxLevels() {
        return maxLevels;
    }

    public int slotMode() {
        return slotMode;
    }

    public boolean anvilLost() {
        return anvilLost;
    }

    public int anvilFacing() {
        return anvilFacing;
    }

    public String statusKey() {
        return statusKey == null ? "" : statusKey;
    }

    public int statusLevel() {
        return statusLevel;
    }

    public int statusArg() {
        return statusArg;
    }

    public void setItem(int field, ItemKey key) {
        if (field == 0) {
            item = key;
        } else {
            extra = key;
        }
        say("scc_processing.station.ready", 1, 0);
    }

    public void setLocal(ItemKey newItem, ItemKey newExtra, int newKeep, int newLevels, int newSlot) {
        item = newItem;
        extra = newExtra;
        keep = clamp(newKeep, 0, MAX_KEEP);
        maxLevels = clamp(newLevels, 1, MAX_LEVELS);
        slotMode = Math.floorMod(newSlot, 4);
    }

    public void adjust(int direction, boolean shift, boolean ctrl) {
        // anvil station uses maxLevels, enchanting table keeps the count
        if (maxLevels < MAX_LEVELS + 1) {
            // kind is resolved by the caller before calling adjustKind
        }
        adjustKind(statusKey != null && statusKey.startsWith("scc_processing.station.anvil"), direction, shift, ctrl);
    }

    public void adjustKind(boolean anvil, int direction, boolean shift, boolean ctrl) {
        int step = ctrl ? 64 : (shift ? 8 : 1);
        if (anvil) {
            maxLevels = clamp(maxLevels + direction * step, 1, MAX_LEVELS);
        } else {
            keep = clamp(keep + direction * step, 0, MAX_KEEP);
        }
    }

    public void cycleSlot() {
        slotMode = (slotMode + 1) % 4;
    }

    public void say(String key, int level, int arg) {
        statusKey = key == null ? "" : key;
        statusLevel = level;
        statusArg = arg;
    }

    public void setAnvilLost(boolean value) {
        anvilLost = value;
    }

    public void setAnvilFacing(int value) {
        anvilFacing = value;
    }

    public void resetStatus() {
        statusKey = "";
        statusLevel = 0;
        statusArg = 0;
    }

    public boolean isEmpty() {
        return item == null && extra == null
            && !anvilLost
            && keep == 1
            && maxLevels == MAX_LEVELS
            && slotMode == 0
            && statusKey.isEmpty();
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        if (item != null) {
            tag.setTag("item", RecipeNbt.writeKey(item));
        }
        if (extra != null) {
            tag.setTag("extra", RecipeNbt.writeKey(extra));
        }
        tag.setInteger("keep", keep);
        tag.setInteger("maxLevels", maxLevels);
        tag.setInteger("slot", slotMode);
        tag.setBoolean("lost", anvilLost);
        tag.setInteger("facing", anvilFacing);
        tag.setString("status", statusKey);
        tag.setInteger("statusLevel", statusLevel);
        tag.setInteger("statusArg", statusArg);
        return tag;
    }

    public static TableStation readFromNBT(NBTTagCompound tag) {
        TableStation station = new TableStation();
        if (tag == null) {
            return station;
        }
        station.item = tag.hasKey("item", 10) ? RecipeNbt.readKey(tag.getCompoundTag("item")) : null;
        station.extra = tag.hasKey("extra", 10) ? RecipeNbt.readKey(tag.getCompoundTag("extra")) : null;
        station.keep = clamp(tag.getInteger("keep"), 0, MAX_KEEP);
        station.maxLevels = clamp(tag.getInteger("maxLevels"), 1, MAX_LEVELS);
        station.slotMode = Math.floorMod(tag.getInteger("slot"), 4);
        station.anvilLost = tag.getBoolean("lost");
        station.anvilFacing = clamp(tag.getInteger("facing"), 0, 5);
        station.statusKey = tag.getString("status");
        station.statusLevel = clamp(tag.getInteger("statusLevel"), 0, 2);
        station.statusArg = tag.getInteger("statusArg");
        return station;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
