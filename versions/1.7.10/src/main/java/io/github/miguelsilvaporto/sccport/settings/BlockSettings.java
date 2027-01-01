/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item-carried block settings and legacy tile-data restore.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.settings;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.parts.PartBlockData;
import io.github.miguelsilvaporto.sccport.processing.ProcessingSettings;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;

/** Shared item format for block settings: {@code BlockEntityTag.settings}. */
public final class BlockSettings {

    public static final String BLOCK_ENTITY_TAG = "BlockEntityTag";
    public static final String SETTINGS = "settings";

    private BlockSettings() {}

    /** Reads {@code BlockEntityTag.settings}; null when the item carries no saved settings. */
    public static NBTTagCompound settingsOfItem(ItemStack stack) {
        NBTTagCompound blockTag = blockEntityTagOf(stack);
        if (blockTag == null || !blockTag.hasKey(SETTINGS, 10)) {
            return null;
        }
        NBTTagCompound settings = blockTag.getCompoundTag(SETTINGS);
        return settings == null || settings.hasNoTags() ? null : (NBTTagCompound) settings.copy();
    }

    /** Returns a copy of the stack's {@code BlockEntityTag}, or null when it has none. */
    public static NBTTagCompound blockEntityTagOf(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root == null || !root.hasKey(BLOCK_ENTITY_TAG, 10)) {
            return null;
        }
        return (NBTTagCompound) root.getCompoundTag(BLOCK_ENTITY_TAG)
            .copy();
    }

    /** Replaces {@code BlockEntityTag} on the item, keeping the rest of the root tag. */
    public static void putBlockEntityTag(ItemStack stack, NBTTagCompound blockTag) {
        if (stack == null) {
            return;
        }
        NBTTagCompound root = stack.hasTagCompound() ? (NBTTagCompound) stack.getTagCompound()
            .copy() : new NBTTagCompound();
        if (blockTag == null || blockTag.hasNoTags()) {
            root.removeTag(BLOCK_ENTITY_TAG);
        } else {
            root.setTag(BLOCK_ENTITY_TAG, (NBTTagCompound) blockTag.copy());
        }
        if (root.hasNoTags()) {
            stack.setTagCompound(null);
        } else {
            stack.setTagCompound(root);
        }
    }

    /** Adds or replaces {@code BlockEntityTag.settings}, keeping store/energy/name tags intact. */
    public static void putSettings(ItemStack stack, NBTTagCompound settings) {
        if (stack == null) {
            return;
        }
        NBTTagCompound blockTag = blockEntityTagOf(stack);
        if (blockTag == null) {
            blockTag = new NBTTagCompound();
        }
        if (settings == null || settings.hasNoTags()) {
            blockTag.removeTag(SETTINGS);
        } else {
            blockTag.setTag(SETTINGS, (NBTTagCompound) settings.copy());
        }
        putBlockEntityTag(stack, blockTag);
    }

    /** Creates the block's plain item and attaches the tile's settings when non-default. */
    public static ItemStack stackFor(Block block, TileEntity tile) {
        ItemStack stack = new ItemStack(block, 1, 0);
        attach(tile, stack);
        return stack;
    }

    /** Writes the tile's settings into an existing item stack (no contents are touched). */
    public static ItemStack attach(TileEntity tile, ItemStack stack) {
        if (stack != null && tile instanceof BlockSettingsHost) {
            ((BlockSettingsHost) tile).writeSettingsToItem(stack);
        }
        return stack;
    }

    /**
     * Restores a placed block's settings from its item. Legacy {@code scc_parts:be} items come
     * first and restore the whole tile once; new/root formats then call the tile's host.
     */
    public static boolean restore(TileEntity tile, ItemStack stack) {
        if (tile == null || stack == null) {
            return false;
        }
        NBTTagCompound legacy = PartBlockData.tagOf(stack);
        if (legacy != null) {
            boolean restored = PartBlockData.restore(tile, legacy);
            if (restored) {
                markChanged(tile);
            }
            return restored;
        }
        if (!(tile instanceof BlockSettingsHost)) {
            return false;
        }
        BlockSettingsHost host = (BlockSettingsHost) tile;
        NBTTagCompound settings = host.settingsFromItem(stack);
        if (settings == null || settings.hasNoTags()) {
            return false;
        }
        host.applySettings(settings);
        markChanged(tile);
        return true;
    }

    private static void markChanged(TileEntity tile) {
        tile.markDirty();
        if (tile.getWorldObj() != null && !tile.getWorldObj().isRemote) {
            tile.getWorldObj()
                .markBlockForUpdate(tile.xCoord, tile.yCoord, tile.zCoord);
        }
    }

    /**
     * True when the item carries real saved settings, including legacy and existing root formats.
     * Vault store-only items, block items carrying only energy and plain renamed items do not count.
     */
    public static boolean hasSavedSettings(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (PartBlockData.tagOf(stack) != null) {
            return true;
        }
        if (settingsOfItem(stack) != null) {
            return true;
        }
        if (!stack.hasTagCompound()) {
            return false;
        }
        NBTTagCompound root = (NBTTagCompound) stack.getTagCompound()
            .copy();
        root.removeTag("display");
        if (root.hasNoTags()) {
            return false;
        }
        if (root.hasKey(BLOCK_ENTITY_TAG, 10)) {
            NBTTagCompound blockTag = (NBTTagCompound) root.getCompoundTag(BLOCK_ENTITY_TAG)
                .copy();
            blockTag.removeTag("store");
            blockTag.removeTag("energy");
            blockTag.removeTag("upgradeRun");
            if (blockTag.hasNoTags()) {
                root.removeTag(BLOCK_ENTITY_TAG);
            } else {
                return true;
            }
        }
        if (root.hasNoTags()) {
            return false;
        }
        // Wireless Receiver link.
        if (root.hasKey("scc_link") || root.hasKey("scc_link_dim")) {
            return true;
        }
        // Processing Calculator root state.
        if (root.hasKey("settings", 10) || root.hasKey("recipes", 9)
            || root.hasKey("activeSlot")
            || root.hasKey("keptFluids", 10)) {
            ProcessingSettings defaults = ProcessingSettings.ofNewCalculator();
            boolean defaultSettings = !root.hasKey("settings", 10) || defaults.writeToNBT()
                .equals(root.getCompoundTag("settings"));
            boolean emptyRecipes = !root.hasKey("recipes", 9) || root.getTagList("recipes", 10)
                .tagCount() == 0;
            int activeSlot = root.hasKey("activeSlot") ? root.getInteger("activeSlot") : -1;
            if (!defaultSettings || !emptyRecipes || activeSlot >= 0 || root.hasKey("keptFluids", 10)) {
                return true;
            }
            root.removeTag("settings");
            root.removeTag("recipes");
            root.removeTag("activeSlot");
            if (root.hasNoTags()) {
                return false;
            }
        }
        // Breaking Calculator root state (tier alone and default fields are not settings).
        if (root.hasKey("tier") || root.hasKey("state")
            || root.hasKey("refusal")
            || root.hasKey("redstone")
            || root.hasKey("keepTool")
            || root.hasKey("filterEntries")
            || root.hasKey("overdrive")
            || root.hasKey("odStep")
            || root.hasKey("odCredit")
            || root.hasKey("odStarved")) {
            boolean nonDefault = Math.floorMod(root.getInteger("redstone"), 3) != 0
                || root.hasKey("keepTool") && !root.getBoolean("keepTool")
                || root.getBoolean("overdrive")
                || root.getInteger("odStep") > 0
                || root.getInteger("odCredit") > 0
                || root.getBoolean("odStarved")
                || !root.getString("state")
                    .isEmpty()
                || !root.getString("refusal")
                    .isEmpty();
            NBTTagList filters = root.getTagList("filterEntries", 8);
            for (int i = 0; !nonDefault && i < filters.tagCount(); i++) {
                if (!filters.getStringTagAt(i)
                    .isEmpty()) {
                    nonDefault = true;
                }
            }
            if (nonDefault) {
                return true;
            }
            root.removeTag("tier");
            root.removeTag("state");
            root.removeTag("refusal");
            root.removeTag("redstone");
            root.removeTag("keepTool");
            root.removeTag("filterEntries");
            root.removeTag("overdrive");
            root.removeTag("odStep");
            root.removeTag("odCredit");
            root.removeTag("odStarved");
            if (root.hasNoTags()) {
                return false;
            }
        }
        // Transfer Calculator root settings (all keys are written, defaults included).
        NBTTagCompound transferDefaults = new TransferSettings().writeToNBT();
        if (root.equals(transferDefaults)) {
            return false;
        }
        if (root.hasKey("mode") || root.hasKey("sides")
            || root.hasKey("redstone")
            || root.hasKey("blacklist")
            || root.hasKey("craftExports")
            || root.hasKey("orderLoud")
            || root.hasKey("energy")
            || root.hasKey("filters")) {
            return true;
        }
        // Storage Connector root settings.
        return root.hasKey("flow") || root.hasKey("priority")
            || root.hasKey("prioOut")
            || root.hasKey("filterReads")
            || root.hasKey("filter")
            || root.hasKey("filterBlacklist");
    }
}
