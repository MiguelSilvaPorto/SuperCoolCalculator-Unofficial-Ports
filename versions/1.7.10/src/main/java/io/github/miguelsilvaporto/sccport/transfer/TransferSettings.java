/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * Settings of the Transfer Calculator, independent of the world. NBT keys follow SCC 1.7.3
 * {@code TransferCalculatorBlockEntity.saveAdditional()/loadAdditional()} where they still make
 * sense on 1.7.10; the filter stack is saved with ItemStack NBT (item, damage and NBT). Missing,
 * wrongly typed or unknown values read back as the default.
 */
public final class TransferSettings {

    private TransferMode mode = TransferMode.IMPORT;
    private RedstoneMode redstone = RedstoneMode.IGNORE;
    private boolean importBlacklist;
    /** Version 1: an entry means every damage of its item. Version 2: only its own, unless it says otherwise. */
    private static final int FILTER_VERSION = 2;

    private final FilterList importList = new FilterList();
    private final FilterList exportList = new FilterList();
    private final SideModes sides = new SideModes();
    private boolean craftExports;
    private boolean orderLoud;
    private boolean energyMode;

    public TransferSettings() {}

    public TransferMode mode() {
        return mode;
    }

    /**
     * Sets the mode. Like the original, switching to Export copies a non-empty import whitelist
     * into an empty export list, and switching to Import copies a non-empty export list into an
     * empty import whitelist.
     */
    public void setMode(TransferMode newMode) {
        if (newMode == null) {
            return;
        }
        TransferMode old = mode;
        mode = newMode;
        if (old == newMode) {
            return;
        }
        if (newMode == TransferMode.EXPORT && exportList.isEmpty() && !importList.isEmpty() && !importBlacklist) {
            exportList.copyFrom(importList);
        } else if (newMode == TransferMode.IMPORT && importList.isEmpty() && !exportList.isEmpty()) {
            importList.copyFrom(exportList);
            importBlacklist = false;
        }
    }

    public TransferMode cycleMode() {
        setMode(mode.next());
        return mode;
    }

    public RedstoneMode redstone() {
        return redstone;
    }

    public void setRedstone(RedstoneMode redstone) {
        this.redstone = redstone == null ? RedstoneMode.IGNORE : redstone;
    }

    public RedstoneMode cycleRedstone() {
        setRedstone(redstone.next());
        return redstone;
    }

    public boolean importBlacklist() {
        return importBlacklist;
    }

    public void setImportBlacklist(boolean importBlacklist) {
        this.importBlacklist = importBlacklist;
    }

    public FilterList importList() {
        return importList;
    }

    public FilterList exportList() {
        return exportList;
    }

    public SideModes sides() {
        return sides;
    }

    public boolean craftExports() {
        return craftExports;
    }

    public void setCraftExports(boolean craftExports) {
        this.craftExports = craftExports;
    }

    /** The original defaults orderLoud (the opposite of quiet) to false, i.e. muted. */
    public boolean quiet() {
        return !orderLoud;
    }

    public void setQuiet(boolean quiet) {
        this.orderLoud = !quiet;
    }

    public boolean orderLoud() {
        return orderLoud;
    }

    public void setOrderLoud(boolean orderLoud) {
        this.orderLoud = orderLoud;
    }

    public boolean energyMode() {
        return energyMode;
    }

    public void setEnergyMode(boolean energyMode) {
        this.energyMode = energyMode;
    }

    public void reset() {
        mode = TransferMode.IMPORT;
        redstone = RedstoneMode.IGNORE;
        importBlacklist = false;
        importList.clear();
        exportList.clear();
        sides.reset(SideModes.ITEMS);
        sides.reset(SideModes.FLUIDS);
        sides.reset(SideModes.CHEMICALS);
        craftExports = false;
        orderLoud = false;
        energyMode = false;
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return tag;
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setInteger("mode", mode.id());
        sides.writeToNBT(tag, "sides");
        tag.setInteger("redstone", redstone.id());
        tag.setBoolean("blacklist", importBlacklist);
        tag.setBoolean("craftExports", craftExports);
        if (orderLoud) {
            tag.setBoolean("orderLoud", true);
        } else {
            tag.removeTag("orderLoud");
        }
        tag.setBoolean("energy", energyMode);
        NBTTagList list = new NBTTagList();
        writeFilters(list, 0, importList);
        writeFilters(list, 1, exportList);
        tag.setTag("filters", list);
        tag.setInteger("filterVersion", FILTER_VERSION);
    }

    public void readFromNBT(NBTTagCompound tag) {
        reset();
        if (tag == null) {
            return;
        }
        if (isNumeric(tag, "mode")) {
            TransferMode parsed = TransferMode.fromId(tag.getInteger("mode"));
            if (parsed != null) {
                mode = parsed;
            }
        }
        if (isNumeric(tag, "redstone")) {
            RedstoneMode parsed = RedstoneMode.fromId(tag.getInteger("redstone"));
            if (parsed != null) {
                redstone = parsed;
            }
        }
        if (isNumeric(tag, "blacklist")) {
            importBlacklist = tag.getBoolean("blacklist");
        }
        if (isNumeric(tag, "craftExports")) {
            craftExports = tag.getBoolean("craftExports");
        }
        if (isNumeric(tag, "orderLoud")) {
            orderLoud = tag.getBoolean("orderLoud");
        }
        if (isNumeric(tag, "energy")) {
            energyMode = tag.getBoolean("energy");
        }
        sides.readFromNBT(tag, "sides");
        if (!tag.hasKey("filters", 9)) {
            return;
        }
        boolean old = tag.getInteger("filterVersion") < FILTER_VERSION;
        NBTTagList entries = tag.getTagList("filters", 10);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            if (entry == null || !isNumeric(entry, "list") || !isNumeric(entry, "slot")) {
                continue;
            }
            int listId = entry.getInteger("list");
            int slot = entry.getInteger("slot");
            if (listId < 0 || listId > 1 || slot < 0 || slot >= FilterList.SLOTS) {
                continue;
            }
            ItemStack stack = readFilterStack(entry);
            if (stack == null) {
                continue;
            }
            String filterTag = entry.hasKey("tag", 8) ? entry.getString("tag") : null;
            boolean isExact = isNumeric(entry, "exact") && entry.getBoolean("exact");
            boolean isDeny = isNumeric(entry, "deny") && entry.getBoolean("deny");
            boolean isFluid = isNumeric(entry, "fluid") && entry.getBoolean("fluid");
            int keep = isNumeric(entry, "keep") ? entry.getInteger("keep") : 0;
            FilterList target = listId == 0 ? importList : exportList;
            target.loadEntry(slot, stack, filterTag, isExact, isDeny, keep, isFluid);
            target.setAnyDamage(slot, old || entry.getBoolean("anyDamage"));
        }
        importList.recountDeny();
        exportList.recountDeny();
    }

    public static TransferSettings fromNBT(NBTTagCompound tag) {
        TransferSettings settings = new TransferSettings();
        settings.readFromNBT(tag);
        return settings;
    }

    private static void writeFilters(NBTTagList out, int listId, FilterList list) {
        for (int slot = 0; slot < FilterList.SLOTS; slot++) {
            ItemStack stack = list.rawFilter(slot);
            if (stack == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("list", listId);
            entry.setInteger("slot", slot);
            String id = null;
            try {
                id = Item.itemRegistry.getNameForObject(stack.getItem());
            } catch (Throwable ignored) {
                id = null;
            }
            if (id != null) {
                entry.setString("id", id);
            }
            entry.setInteger("damage", stack.getItemDamage());
            try {
                NBTTagCompound stackTag = new NBTTagCompound();
                stack.copy()
                    .writeToNBT(stackTag);
                entry.setTag("stack", stackTag);
            } catch (Throwable ignored) {
                // The readable id/damage pair still lets the entry survive when ItemStack NBT fails.
            }
            if (list.isFluid(slot)) {
                entry.setBoolean("fluid", true);
            }
            if (list.matchesAnyDamage(slot)) {
                entry.setBoolean("anyDamage", true);
            }
            if (list.isExact(slot)) {
                entry.setBoolean("exact", true);
            }
            String tag = list.getTag(slot);
            if (tag != null) {
                entry.setString("tag", tag);
            }
            if (list.isDenied(slot)) {
                entry.setBoolean("deny", true);
            }
            int keep = list.getKeep(slot);
            if (keep > 0) {
                entry.setInteger("keep", keep);
            }
            out.appendTag(entry);
        }
    }

    private static ItemStack readFilterStack(NBTTagCompound entry) {
        ItemStack stack = null;
        if (entry.hasKey("stack", 10)) {
            try {
                ItemStack loaded = ItemStack.loadItemStackFromNBT(entry.getCompoundTag("stack"));
                if (loaded != null && loaded.getItem() != null && loaded.stackSize > 0) {
                    stack = loaded.copy();
                    stack.stackSize = 1;
                }
            } catch (Throwable ignored) {
                stack = null;
            }
        }
        if (stack == null && entry.hasKey("id", 8)) {
            String id = entry.getString("id");
            if (!id.isEmpty()) {
                try {
                    Object object = Item.itemRegistry.getObject(id);
                    if (object instanceof Item) {
                        int damage = isNumeric(entry, "damage") ? Math.max(0, entry.getInteger("damage")) : 0;
                        stack = new ItemStack((Item) object, 1, damage);
                    }
                } catch (Throwable ignored) {
                    stack = null;
                }
            }
        }
        if (stack == null && isNumeric(entry, "itemId")) {
            try {
                Item item = Item.getItemById(entry.getInteger("itemId"));
                if (item != null) {
                    int damage = isNumeric(entry, "damage") ? Math.max(0, entry.getInteger("damage")) : 0;
                    stack = new ItemStack(item, 1, damage);
                }
            } catch (Throwable ignored) {
                stack = null;
            }
        }
        return stack;
    }

    private static boolean isNumeric(NBTTagCompound tag, String key) {
        return tag.hasKey(key, 99);
    }
}
