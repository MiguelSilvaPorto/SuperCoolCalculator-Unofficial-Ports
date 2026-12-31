/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Hatchless multiblocks: GregTech bricked blast furnace, GregTech coke oven and Railcraft
 * coke oven / blast furnace. Items go into the controller's own input slots and results come
 * from its own output slots and tank, with roles taken from their code.
 * Uses reflection so neither GregTech nor Railcraft is a compile dependency.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** {@link MachineTarget} for a multiblock whose items live in the main block slots. */
public final class HatchlessMultiblockTarget implements StructuredTarget {

    enum Kind {
        BRICKED_BLAST_FURNACE,
        GT_COKE_OVEN,
        RAILCRAFT_COKE_OVEN,
        RAILCRAFT_BLAST_FURNACE
    }

    private final Object touchedTile;
    private final Object host;
    private final Kind kind;
    private final String id;
    private final String machineType;
    private final Object recipeMap;
    private final int[] inputSlots;
    private final int[] outputSlots;
    private final int fuelSlot;
    private Object activeHost;
    private final Object claimKey;
    private String typeOverride;

    private HatchlessMultiblockTarget(Object touchedTile, Object host, Kind kind, String id, String machineType,
        Object recipeMap, int[] inputSlots, int[] outputSlots, int fuelSlot, Object claimKey) {
        this.touchedTile = touchedTile;
        this.host = host;
        this.kind = kind;
        this.id = id == null ? "" : id;
        this.machineType = machineType == null ? "" : machineType;
        this.recipeMap = recipeMap;
        this.inputSlots = inputSlots;
        this.outputSlots = outputSlots;
        this.fuelSlot = fuelSlot;
        this.claimKey = claimKey;
        this.activeHost = host;
    }

    /** Returns null when the tile is not one of the hatchless machines. */
    public static HatchlessMultiblockTarget wrap(Object tile, String id) {
        if (tile == null) {
            return null;
        }
        String tileClass = tile.getClass()
            .getName()
            .toLowerCase(Locale.ROOT);
        Object meta = GregTechRecipes.invoke(tile, "getMetaTileEntity");
        Object host = meta != null ? meta : tile;
        String hostClass = host.getClass()
            .getName()
            .toLowerCase(Locale.ROOT);
        String combined = tileClass + " " + hostClass;
        if (combined.contains("mtebrickedblastfurnace")) {
            Object map = GregTechRecipes.invoke(host, "getRecipeMap");
            String type = map == null ? "gregtech:gt.recipe.blastfurnace" : GregTechRecipes.machineType(map);
            return new HatchlessMultiblockTarget(
                tile,
                host,
                Kind.BRICKED_BLAST_FURNACE,
                id,
                type,
                map,
                new int[] { 0, 1, 2 },
                new int[] { 3, 4, 5 },
                -1,
                host);
        }
        if (combined.contains("mtecokeoven")) {
            Object map = GregTechRecipes.invoke(host, "getRecipeMap");
            String type = map == null ? "gregtech:gt.recipe.cokeoven" : GregTechRecipes.machineType(map);
            return new HatchlessMultiblockTarget(
                tile,
                host,
                Kind.GT_COKE_OVEN,
                id,
                type,
                map,
                new int[] { 0 },
                new int[] { 1 },
                -1,
                host);
        }
        if (combined.contains("tilecokeoven")) {
            Object master = masterOf(tile);
            Object target = master != null ? master : tile;
            return new HatchlessMultiblockTarget(
                tile,
                target,
                Kind.RAILCRAFT_COKE_OVEN,
                id,
                "railcraft:coke_oven",
                null,
                new int[] { 0 },
                new int[] { 1 },
                -1,
                target);
        }
        if (combined.contains("tileblastfurnace")) {
            Object master = masterOf(tile);
            Object target = master != null ? master : tile;
            return new HatchlessMultiblockTarget(
                tile,
                target,
                Kind.RAILCRAFT_BLAST_FURNACE,
                id,
                "railcraft:blast_furnace",
                null,
                new int[] { 0 },
                new int[] { 2 },
                1,
                target);
        }
        return null;
    }

    private static Object masterOf(Object tile) {
        Object master = GregTechRecipes.invoke(tile, "getMasterBlock");
        if (master != null) {
            return master;
        }
        Object isMaster = GregTechRecipes.invoke(tile, "isMaster");
        if (isMaster instanceof Boolean && ((Boolean) isMaster).booleanValue()) {
            return tile;
        }
        return null;
    }

    private Object currentHost() {
        if (kind == Kind.RAILCRAFT_COKE_OVEN || kind == Kind.RAILCRAFT_BLAST_FURNACE) {
            Object master = masterOf(touchedTile);
            return master != null ? master : host;
        }
        return host;
    }

    private IInventory inventory() {
        Object current = currentHost();
        if (current instanceof IInventory) {
            return (IInventory) current;
        }
        Object entity = GregTechRecipes.field(current, "entity");
        return entity instanceof IInventory ? (IInventory) entity : null;
    }

    private static int size(IInventory inventory) {
        if (inventory == null) {
            return 0;
        }
        try {
            return Math.max(0, inventory.getSizeInventory());
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static ItemStack stack(IInventory inventory, int slot) {
        if (inventory == null || slot < 0 || slot >= size(inventory)) {
            return null;
        }
        try {
            return inventory.getStackInSlot(slot);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean set(IInventory inventory, int slot, ItemStack stack) {
        if (inventory == null || slot < 0 || slot >= size(inventory)) {
            return false;
        }
        try {
            inventory.setInventorySlotContents(slot, stack);
            inventory.markDirty();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean valid(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }

    private static int limit(IInventory inventory) {
        if (inventory == null) {
            return 64;
        }
        try {
            int value = inventory.getInventoryStackLimit();
            return value > 0 ? Math.min(64, value) : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    private static int maxStack(ItemKey key) {
        if (key == null) {
            return 64;
        }
        try {
            int value = key.toStack(1)
                .getMaxStackSize();
            return value > 0 ? Math.min(64, value) : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Machine state
    // ---------------------------------------------------------------------------------------------

    @Override
    public String id() {
        return id;
    }

    @Override
    public Object machineIdentity() {
        return claimKey;
    }

    @Override
    public String machineType() {
        return machineType;
    }

    @Override
    public String typeOverride() {
        return typeOverride;
    }

    @Override
    public void setTypeOverride(String value) {
        typeOverride = value == null || value.trim()
            .isEmpty() ? null : value.trim();
    }

    /** The tile entity in the world: the master block, or the one that carries the GregTech meta tile. */
    private Object hostTile() {
        Object current = currentHost();
        return current instanceof TileEntity ? current : touchedTile;
    }

    private boolean chunkUnloaded() {
        return !LiveTiles.chunkLoaded(hostTile()) || !LiveTiles.chunkLoaded(touchedTile);
    }

    @Override
    public boolean available() {
        Object tile = hostTile();
        if (tile == null || inventory() == null) {
            return false;
        }
        return chunkUnloaded() || LiveTiles.current(tile);
    }

    @Override
    public boolean replaced() {
        Object tile = hostTile();
        if (chunkUnloaded() || LiveTiles.current(tile)) {
            return false;
        }
        HatchlessMultiblockTarget now = wrap(LiveTiles.inWorld(tile), id);
        return now != null && now.kind == kind;
    }

    @Override
    public boolean fullyLoaded() {
        return !chunkUnloaded();
    }

    @Override
    public boolean chunkLoadedAt(int x, int y, int z) {
        World world = LiveTiles.worldOf(hostTile());
        return world == null || world.blockExists(x, y, z);
    }

    @Override
    public List<String> machineTypes() {
        return Collections.singletonList(machineType);
    }

    @Override
    public Presence ledgerPresence(LedgerEntry entry) {
        if (chunkUnloaded()) {
            return Presence.UNKNOWN;
        }
        return LiveTiles.current(hostTile()) ? Presence.HERE : Presence.GONE;
    }

    @Override
    public boolean salvageAfterGone() {
        return LiveTiles.current(hostTile());
    }

    @Override
    public boolean busy() {
        return running();
    }

    @Override
    public boolean running() {
        if (kind == Kind.RAILCRAFT_COKE_OVEN || kind == Kind.RAILCRAFT_BLAST_FURNACE) {
            // getTotalCookTime() of an idle oven is not zero (3600 or 1), so it says nothing.
            return progress() > 0 || Boolean.TRUE.equals(GregTechRecipes.invoke(currentHost(), "isCooking"));
        }
        return progress() > 0 || maxProgress() > 0;
    }

    @Override
    public int progress() {
        Object current = currentHost();
        if (current == null) {
            return -1;
        }
        int value = GregTechRecipes.intField(current, "mProgresstime", Integer.MIN_VALUE);
        if (value != Integer.MIN_VALUE) {
            return Math.max(0, value);
        }
        Object cook = GregTechRecipes.invoke(current, "getCookTime");
        if (!(cook instanceof Number) && (kind == Kind.RAILCRAFT_COKE_OVEN || kind == Kind.RAILCRAFT_BLAST_FURNACE)) {
            Object field = GregTechRecipes.field(current, "cookTime");
            if (field instanceof Number) {
                cook = field;
            }
        }
        return cook instanceof Number ? Math.max(0, ((Number) cook).intValue()) : -1;
    }

    @Override
    public int maxProgress() {
        Object current = currentHost();
        if (current == null) {
            return -1;
        }
        int value = GregTechRecipes.intField(current, "mMaxProgresstime", Integer.MIN_VALUE);
        if (value != Integer.MIN_VALUE) {
            return Math.max(0, value);
        }
        Object total = GregTechRecipes.invoke(current, "getTotalCookTime");
        return total instanceof Number ? Math.max(0, ((Number) total).intValue()) : -1;
    }

    private boolean structureValid() {
        Object current = currentHost();
        if (current == null) {
            return false;
        }
        if (kind == Kind.BRICKED_BLAST_FURNACE || kind == Kind.GT_COKE_OVEN) {
            Object machine = GregTechRecipes.field(current, "mMachine");
            if (machine instanceof Boolean) {
                return ((Boolean) machine).booleanValue();
            }
            Object method = GregTechRecipes.invoke(current, "isAllowedToWork");
            return !(method instanceof Boolean) || ((Boolean) method).booleanValue();
        }
        Object valid = GregTechRecipes.invoke(current, "isStructureValid");
        if (valid instanceof Boolean) {
            if (!((Boolean) valid).booleanValue()) {
                return false;
            }
        }
        if (kind == Kind.RAILCRAFT_COKE_OVEN || kind == Kind.RAILCRAFT_BLAST_FURNACE) {
            Object master = GregTechRecipes.invoke(touchedTile, "getMasterBlock");
            if (master == null && !(GregTechRecipes.invoke(touchedTile, "isMaster") instanceof Boolean
                && ((Boolean) GregTechRecipes.invoke(touchedTile, "isMaster")).booleanValue())) {
                return false;
            }
            Object isMaster = GregTechRecipes.invoke(current, "isMaster");
            if (isMaster instanceof Boolean && !((Boolean) isMaster).booleanValue()) {
                return false;
            }
        }
        return true;
    }

    private boolean allowedToWork() {
        Object current = currentHost();
        Object value = GregTechRecipes.invoke(current, "isAllowedToWork");
        return !(value instanceof Boolean) || ((Boolean) value).booleanValue();
    }

    private boolean maintenanceIncomplete() {
        Object current = currentHost();
        Object checks = GregTechRecipes.field(current, "hasMaintenanceChecks");
        if (!(checks instanceof Boolean) || !((Boolean) checks).booleanValue()) {
            return false;
        }
        int have = intInvoke(current, "getRepairStatus", 0);
        int ideal = intInvoke(current, "getIdealStatus", 6);
        return have < ideal;
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        if (!available()) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        Object current = currentHost();
        if (chunkUnloaded()) {
            return Localized.key("scc_processing.refusal.chunk_unloaded");
        }
        if (!structureValid()) {
            return Localized.key("scc_processing.refusal.not_formed");
        }
        if (!allowedToWork()) {
            return Localized.key("scc_processing.refusal.disabled");
        }
        if (maintenanceIncomplete()) {
            return Localized.key("scc_processing.refusal.maintenance");
        }
        if (recipe != null) {
            String pre = stallPrecheck(recipe);
            if (pre != null) {
                return pre;
            }
        }
        return null;
    }

    private String stallPrecheck(TaughtRecipe recipe) {
        if (!outputItemFits(recipe, 1)) {
            return Localized.key("scc_processing.refusal.output_bus_full_for", describeItem(recipe.output()));
        }
        if (!outputFluidFits(recipe, 1)) {
            FluidKey key = recipe.fluidOutputs()
                .isEmpty() ? null
                    : recipe.fluidOutputs()
                        .get(0)
                        .fluid();
            return Localized.key("scc_processing.refusal.output_hatch_full_for", describeFluid(key));
        }
        return null;
    }

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (recipe == null) {
            return Localized.key("scc_processing.refusal.no_recipe");
        }
        if (!available()) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        Object current = currentHost();
        if (chunkUnloaded()) {
            return null;
        }
        if (!structureValid()) {
            return Localized.key("scc_processing.refusal.not_formed");
        }
        if (!allowedToWork()) {
            return Localized.key("scc_processing.refusal.disabled");
        }
        if (maintenanceIncomplete()) {
            return Localized.key("scc_processing.refusal.maintenance");
        }
        return precheck(recipe, 1);
    }

    private String precheck(TaughtRecipe recipe, int runs) {
        for (ItemKey tool : recipe.toolKeys()) {
            if (tool != null) {
                return Localized.key("scc_processing.refusal.hatchless_tools", GregTechValidation.describe(tool));
            }
        }
        if (recipe.circuit() != null || recipe.specialItem() != null) {
            return Localized.key("scc_processing.refusal.hatchless_tools", "");
        }
        if (!recipe.fluidIngredients()
            .isEmpty()) {
            return Localized.key(
                "scc_processing.refusal.no_input_hatch_for",
                describeFluid(
                    recipe.fluidIngredients()
                        .get(0)
                        .fluid()));
        }
        IInventory inventory = inventory();
        if (inventory == null) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        Map<ItemKey, Integer> items = requiredItems(recipe, runs);
        if (!inputFits(items)) {
            return Localized.key(
                "scc_processing.refusal.input_bus_full_for",
                describeItem(
                    items.isEmpty() ? null
                        : items.keySet()
                            .iterator()
                            .next()));
        }
        if (!outputItemFits(recipe, runs)) {
            return Localized.key("scc_processing.refusal.output_bus_full_for", describeItem(recipe.output()));
        }
        if (!outputFluidFits(recipe, runs)) {
            FluidKey key = recipe.fluidOutputs()
                .isEmpty() ? null
                    : recipe.fluidOutputs()
                        .get(0)
                        .fluid();
            return Localized.key("scc_processing.refusal.output_hatch_full_for", describeFluid(key));
        }
        return null;
    }

    private Map<ItemKey, Integer> requiredItems(TaughtRecipe recipe, int runs) {
        Map<ItemKey, Integer> needed = new LinkedHashMap<ItemKey, Integer>();
        for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
            .entrySet()) {
            ItemKey key = entry.getKey();
            long count = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (key == null || count <= 0L) {
                continue;
            }
            Integer current = needed.get(key);
            long total = (current == null ? 0L : current.longValue()) + count * Math.max(1, runs);
            needed.put(key, Integer.valueOf((int) Math.min(Integer.MAX_VALUE, total)));
        }
        return needed;
    }

    private boolean inputFits(Map<ItemKey, Integer> items) {
        IInventory inventory = inventory();
        if (inventory == null) {
            return false;
        }
        Object[] slots = new Object[inputSlots.length];
        for (int i = 0; i < inputSlots.length; i++) {
            ItemStack existing = stack(inventory, inputSlots[i]);
            slots[i] = valid(existing) ? existing.copy() : null;
        }
        for (Map.Entry<ItemKey, Integer> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            int remaining = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            int max = Math.min(limit(inventory), maxStack(key));
            for (int i = 0; i < inputSlots.length && remaining > 0; i++) {
                ItemStack current = (ItemStack) slots[i];
                if (valid(current) && !key.matches(current)) {
                    continue;
                }
                if (!acceptsInputSlot(inventory, inputSlots[i], key.toStack(1))) {
                    continue;
                }
                int have = valid(current) ? current.stackSize : 0;
                int put = Math.min(remaining, Math.max(0, max - have));
                if (put <= 0) {
                    continue;
                }
                if (have == 0) {
                    slots[i] = key.toStack(put);
                } else {
                    current.stackSize = have + put;
                }
                remaining -= put;
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    private boolean acceptsInputSlot(IInventory inventory, int slot, ItemStack stack) {
        try {
            return inventory.isItemValidForSlot(slot, stack);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private boolean outputItemFits(TaughtRecipe recipe, int runs) {
        IInventory inventory = inventory();
        if (inventory == null) {
            return false;
        }
        Map<ItemKey, Integer> outputs = new LinkedHashMap<ItemKey, Integer>();
        addCount(outputs, recipe.output(), multiply(recipe.outputCount(), runs));
        for (RecipeByproduct byproduct : recipe.byproducts()) {
            if (byproduct != null) {
                addCount(outputs, byproduct.item(), multiply(byproduct.count(), runs));
            }
        }
        Object[] slots = new Object[outputSlots.length];
        for (int i = 0; i < outputSlots.length; i++) {
            ItemStack existing = stack(inventory, outputSlots[i]);
            slots[i] = valid(existing) ? existing.copy() : null;
        }
        for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
            ItemKey key = entry.getKey();
            int remaining = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            int max = Math.min(limit(inventory), maxStack(key));
            for (int i = 0; i < outputSlots.length && remaining > 0; i++) {
                ItemStack current = (ItemStack) slots[i];
                if (valid(current) && !key.matches(current)) {
                    continue;
                }
                int have = valid(current) ? current.stackSize : 0;
                int put = Math.min(remaining, Math.max(0, max - have));
                if (put <= 0) {
                    continue;
                }
                if (have == 0) {
                    slots[i] = key.toStack(put);
                } else {
                    current.stackSize = have + put;
                }
                remaining -= put;
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    private boolean hasFluidOutput() {
        return kind == Kind.GT_COKE_OVEN || kind == Kind.RAILCRAFT_COKE_OVEN;
    }

    private boolean outputFluidFits(TaughtRecipe recipe, int runs) {
        if (recipe.fluidOutputs()
            .isEmpty()) {
            return true;
        }
        if (!hasFluidOutput()) {
            return false;
        }
        Object current = currentHost();
        int capacity = fluidCapacity(current);
        if (capacity <= 0) {
            return false;
        }
        long total = 0L;
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            total += (long) fluid.amount() * Math.max(1, runs);
        }
        if (total > capacity) {
            return false;
        }
        FluidKey key = recipe.fluidOutputs()
            .get(0)
            .fluid();
        long existingAmount = 0L;
        Map<FluidKey, Integer> existing = outputFluids();
        for (Map.Entry<FluidKey, Integer> entry : existing.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .intValue() <= 0) {
                continue;
            }
            if (!entry.getKey()
                .equals(key)) {
                return false;
            }
            existingAmount += entry.getValue()
                .intValue();
        }
        return existingAmount + total <= capacity;
    }

    private static FluidStack outputFluidStack(Object current) {
        Object direct = GregTechRecipes.invoke(current, "getFluid");
        if (direct instanceof FluidStack) {
            return (FluidStack) direct;
        }
        Object field = GregTechRecipes.field(current, "fluid");
        return field instanceof FluidStack ? (FluidStack) field : null;
    }

    private int fluidCapacity(Object current) {
        Object method = GregTechRecipes.invoke(current, "getCapacity");
        if (method instanceof Number) {
            return ((Number) method).intValue();
        }
        Object field = GregTechRecipes.field(current, "capacity");
        if (field instanceof Number) {
            return ((Number) field).intValue();
        }
        if (current instanceof IFluidHandler) {
            try {
                FluidTankInfo[] tanks = ((IFluidHandler) current).getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks != null && tanks.length > 0 && tanks[0] != null) {
                    return tanks[0].capacity;
                }
            } catch (Throwable ignored) {
                // no tank info
            }
        }
        return 0;
    }

    private static boolean sameFluid(FluidStack stack, FluidKey key) {
        return stack != null && stack.getFluid() != null
            && key != null
            && stack.getFluid() == key.getFluid()
            && java.util.Objects.equals(stack.tag, key.getTag());
    }

    private static int multiply(int count, int runs) {
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, (long) count * Math.max(1, runs)));
    }

    private static void addCount(Map<ItemKey, Integer> map, ItemKey key, int count) {
        if (key == null || count <= 0) {
            return;
        }
        Integer current = map.get(key);
        map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + count));
    }

    // ---------------------------------------------------------------------------------------------
    // MachineTarget item/fluid views
    // ---------------------------------------------------------------------------------------------

    @Override
    public List<ItemKey> heldTools() {
        return Collections.emptyList();
    }

    @Override
    public int countTool(ItemKey key) {
        return 0;
    }

    @Override
    public int insertTool(ItemKey key, int count) {
        return 0;
    }

    @Override
    public int takeTool(ItemKey key, int count) {
        return 0;
    }

    @Override
    public int countIngredient(ItemKey key) {
        return countInSlots(inputSlots, key);
    }

    @Override
    public int insertIngredient(ItemKey key, int count) {
        IInventory inventory = inventory();
        if (inventory == null || key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int accepted = 0;
        int max = Math.min(limit(inventory), maxStack(key));
        for (int slot : inputSlots) {
            if (remaining <= 0) {
                break;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current) && !key.matches(current)) {
                continue;
            }
            if (!acceptsInputSlot(inventory, slot, key.toStack(1))) {
                continue;
            }
            int have = valid(current) ? current.stackSize : 0;
            int put = Math.min(remaining, Math.max(0, max - have));
            if (put <= 0) {
                continue;
            }
            ItemStack offered = valid(current) ? current.copy() : key.toStack(put);
            if (valid(current)) {
                offered.stackSize = have + put;
            }
            if (set(inventory, slot, offered)) {
                accepted += put;
                remaining -= put;
            }
        }
        return accepted;
    }

    @Override
    public int takeIngredient(ItemKey key, int count) {
        return takeFromSlots(inputSlots, key, count);
    }

    private int countInSlots(int[] slots, ItemKey key) {
        if (key == null) {
            return 0;
        }
        IInventory inventory = inventory();
        int count = 0;
        for (int slot : slots) {
            ItemStack current = stack(inventory, slot);
            if (valid(current) && key.matches(current)) {
                count += current.stackSize;
            }
        }
        return count;
    }

    private int takeFromSlots(int[] slots, ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        IInventory inventory = inventory();
        if (inventory == null) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (int slot : slots) {
            if (remaining <= 0) {
                break;
            }
            ItemStack current = stack(inventory, slot);
            if (!valid(current) || !key.matches(current)) {
                continue;
            }
            int take = Math.min(remaining, current.stackSize);
            if (take >= current.stackSize) {
                if (set(inventory, slot, null)) {
                    removed += take;
                    remaining -= take;
                }
            } else {
                ItemStack left = current.copy();
                left.stackSize = current.stackSize - take;
                if (set(inventory, slot, left)) {
                    removed += take;
                    remaining -= take;
                }
            }
        }
        return removed;
    }

    @Override
    public Map<ItemKey, Integer> inputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        IInventory inventory = inventory();
        if (inventory == null) {
            return result;
        }
        for (int slot : inputSlots) {
            ItemStack current = stack(inventory, slot);
            if (!valid(current)) {
                continue;
            }
            ItemKey key = ItemKey.of(current);
            if (key != null) {
                MachineTarget.addContent(result, key, current.stackSize);
            }
        }
        return result;
    }

    @Override
    public Map<ItemKey, Integer> storedItemContents() {
        return inputContents();
    }

    @Override
    public boolean hasStoredItemContents() {
        IInventory inventory = inventory();
        for (int slot : inputSlots) {
            if (valid(stack(inventory, slot))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Map<ItemKey, Integer> outputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        IInventory inventory = inventory();
        if (inventory == null) {
            return result;
        }
        for (int slot : outputSlots) {
            ItemStack current = stack(inventory, slot);
            if (!valid(current)) {
                continue;
            }
            ItemKey key = ItemKey.of(current);
            if (key != null) {
                MachineTarget.addContent(result, key, current.stackSize);
            }
        }
        return result;
    }

    @Override
    public boolean hasOutputItemContents() {
        IInventory inventory = inventory();
        for (int slot : outputSlots) {
            if (valid(stack(inventory, slot))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int takeOutput(ItemKey key, int count) {
        return takeFromSlots(outputSlots, key, count);
    }

    @Override
    public boolean acceptsFluids() {
        return false;
    }

    @Override
    public Map<FluidKey, Integer> outputFluids() {
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        if (!hasFluidOutput()) {
            return result;
        }
        Object current = currentHost();
        if (current instanceof IFluidHandler) {
            try {
                FluidTankInfo[] tanks = ((IFluidHandler) current).getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks != null) {
                    for (FluidTankInfo tank : tanks) {
                        if (tank == null || tank.fluid == null
                            || tank.fluid.getFluid() == null
                            || tank.fluid.amount <= 0) {
                            continue;
                        }
                        FluidKey key = FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
                        if (key != null) {
                            MachineTarget.addContentFluid(result, key, Math.max(0, tank.fluid.amount));
                        }
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        FluidStack stack = outputFluidStack(current);
        if (stack != null && stack.getFluid() != null && stack.amount > 0) {
            FluidKey key = FluidKey.of(stack.getFluid(), stack.tag);
            if (key != null && !result.containsKey(key)) {
                result.put(key, Integer.valueOf(stack.amount));
            }
        }
        return result;
    }

    @Override
    public boolean hasOutputFluidContents() {
        return !outputFluids().isEmpty();
    }

    @Override
    public int takeOutputFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0 || !hasFluidOutput()) {
            return 0;
        }
        Object current = currentHost();
        if (kind == Kind.GT_COKE_OVEN) {
            FluidStack present = outputFluidStack(current);
            if (!sameFluid(present, key)) {
                return 0;
            }
            Object drain = null;
            try {
                java.lang.reflect.Method method = current.getClass()
                    .getMethod("drain", ForgeDirection.class, Integer.TYPE, Boolean.TYPE);
                drain = method.invoke(current, ForgeDirection.UNKNOWN, Integer.valueOf(amount), Boolean.TRUE);
            } catch (Throwable ignored) {
                drain = null;
            }
            if (drain instanceof FluidStack && sameFluid((FluidStack) drain, key)) {
                return Math.max(0, Math.min(amount, ((FluidStack) drain).amount));
            }
        }
        if (current instanceof IFluidHandler) {
            try {
                FluidStack drained = ((IFluidHandler) current)
                    .drain(ForgeDirection.UNKNOWN, FluidStacks.create(key, amount), true);
                if (drained != null) {
                    return Math.max(0, Math.min(amount, drained.amount));
                }
            } catch (Throwable ignored) {
                return 0;
            }
        }
        return 0;
    }

    @Override
    public boolean hasFuelSlot() {
        return fuelSlot >= 0;
    }

    @Override
    public int countFuelItems() {
        if (!hasFuelSlot()) {
            return 0;
        }
        IInventory inventory = inventory();
        ItemStack current = stack(inventory, fuelSlot);
        return valid(current) ? current.stackSize : 0;
    }

    @Override
    public boolean acceptsFuelItem(ItemKey key) {
        if (!hasFuelSlot() || key == null) {
            return false;
        }
        IInventory inventory = inventory();
        if (inventory == null) {
            return false;
        }
        return acceptsInputSlot(inventory, fuelSlot, key.toStack(1));
    }

    @Override
    public int insertFuelItem(ItemKey key, int count) {
        if (!hasFuelSlot() || key == null || count <= 0 || !acceptsFuelItem(key)) {
            return 0;
        }
        IInventory inventory = inventory();
        ItemStack current = stack(inventory, fuelSlot);
        if (valid(current) && !key.matches(current)) {
            return 0;
        }
        int max = Math.min(limit(inventory), maxStack(key));
        int have = valid(current) ? current.stackSize : 0;
        int put = Math.min(count, Math.max(0, max - have));
        if (put <= 0) {
            return 0;
        }
        ItemStack offered = valid(current) ? current.copy() : key.toStack(put);
        if (valid(current)) {
            offered.stackSize = have + put;
        }
        return set(inventory, fuelSlot, offered) ? put : 0;
    }

    @Override
    public Object owner() {
        return MachineClaims.owner(claimKey);
    }

    @Override
    public boolean claim(Object owner) {
        return MachineClaims.claim(claimKey, owner);
    }

    @Override
    public void release(Object owner) {
        MachineClaims.release(claimKey, owner);
    }

    @Override
    public boolean clearsLeftovers() {
        return true;
    }

    @Override
    public boolean clearsInputFluids() {
        return false;
    }

    @Override
    public String beginRecipe(TaughtRecipe recipe) {
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // Structured placement, ledger and modes
    // ---------------------------------------------------------------------------------------------

    @Override
    public int structuredParallel(TaughtRecipe recipe) {
        return 1;
    }

    @Override
    public RoundPlan planStructured(TaughtRecipe recipe, int requestedRuns, boolean ghostCircuit,
        Set<ItemKey> requiredTools) {
        if (recipe == null) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.no_recipe"), true);
        }
        if (!available()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.no_controller"), true);
        }
        Object current = currentHost();
        if (chunkUnloaded()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.chunk_unloaded"), false);
        }
        if (!structureValid()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.not_formed"), true);
        }
        if (!allowedToWork()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.disabled"), true);
        }
        if (maintenanceIncomplete()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.maintenance"), true);
        }
        int runs = 1;
        String pre = precheck(recipe, runs);
        if (pre != null) {
            return RoundPlan.refused(pre, true);
        }
        Map<ItemKey, Integer> needed = requiredItems(recipe, runs);
        List<ItemRequest> requests = new ArrayList<ItemRequest>();
        PartRef ref = new PartRef(
            MultiblockStructure.Role.CONTROLLER,
            1,
            coordinates(current, 0),
            coordinates(current, 1),
            coordinates(current, 2),
            current);
        for (Map.Entry<ItemKey, Integer> entry : needed.entrySet()) {
            ItemKey key = entry.getKey();
            int count = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            if (key == null || count <= 0) {
                continue;
            }
            List<ItemKey> acceptable = Collections.singletonList(key);
            Map<ItemKey, Integer> perRun = new LinkedHashMap<ItemKey, Integer>();
            perRun.put(key, Integer.valueOf(count));
            requests.add(new ItemRequest(ref, false, false, acceptable, perRun));
        }
        return new RoundPlan(runs, null, false, false, false, -1, requests, Collections.<FluidRequest>emptyList());
    }

    private static int coordinates(Object host, int axis) {
        if (host instanceof TileEntity) {
            TileEntity entity = (TileEntity) host;
            return axis == 0 ? entity.xCoord : axis == 1 ? entity.yCoord : entity.zCoord;
        }
        return -1;
    }

    @Override
    public String placeStructured(RoundPlan plan, List<ItemPlacement> items, List<FluidPlacement> fluids,
        StructuredLedger ledger) {
        if (plan == null || ledger == null) {
            return Localized.key("scc_processing.refusal.no_recipe");
        }
        List<LedgerEntry> placed = new ArrayList<LedgerEntry>();
        if (items != null) {
            for (ItemPlacement placement : items) {
                if (placement == null || placement.key == null || placement.amount <= 0) {
                    continue;
                }
                int accepted = insertIngredient(placement.key, placement.amount);
                if (accepted < placement.amount) {
                    placed.add(entry(placement.key, accepted));
                    rollback(placed, ledger);
                    return Localized.key("scc_processing.refusal.input_bus_full_for", describeItem(placement.key));
                }
                placed.add(entry(placement.key, accepted));
            }
        }
        ledger.entries.addAll(placed);
        return null;
    }

    private LedgerEntry entry(ItemKey key, int amount) {
        Object tile = hostTile();
        return new LedgerEntry(
            MultiblockStructure.Role.CONTROLLER,
            1,
            coordinates(tile, 0),
            coordinates(tile, 1),
            coordinates(tile, 2),
            key,
            null,
            false,
            amount);
    }

    private void rollback(List<LedgerEntry> placed, StructuredLedger ledger) {
        for (LedgerEntry entry : placed) {
            entry.amount -= takeLedgerItem(entry, (int) entry.amount);
            if (entry.amount > 0) {
                ledger.entries.add(entry);
            }
        }
    }

    @Override
    public int ledgerItemPresent(LedgerEntry entry) {
        if (entry == null || entry.item == null) {
            return 0;
        }
        int count = countInSlots(inputSlots, entry.item);
        return (int) Math.min(Integer.MAX_VALUE, Math.min(count, entry.amount));
    }

    @Override
    public int ledgerFluidPresent(LedgerEntry entry) {
        return 0;
    }

    @Override
    public int takeLedgerItem(LedgerEntry entry, int max) {
        if (entry == null || entry.item == null || max <= 0) {
            return 0;
        }
        int want = (int) Math.min(Integer.MAX_VALUE, Math.min(entry.amount, max));
        return takeFromSlots(inputSlots, entry.item, want);
    }

    @Override
    public int takeLedgerFluid(LedgerEntry entry, int max) {
        return 0;
    }

    @Override
    public int currentMachineMode() {
        return 0;
    }

    @Override
    public int requiredMachineMode(TaughtRecipe recipe) {
        return -1;
    }

    @Override
    public boolean supportsMachineModeSwitch() {
        return false;
    }

    @Override
    public boolean applyMachineMode(int mode) {
        return false;
    }

    @Override
    public String machineModeName(int mode) {
        return "mode " + mode;
    }

    @Override
    public boolean orderedInputs() {
        return false;
    }

    public Object controllerTile() {
        return hostTile();
    }

    public boolean formed() {
        return available() && structureValid();
    }

    @Override
    public String structureBlockName() {
        Object current = hostTile();
        if (current instanceof TileEntity) {
            TileEntity tile = (TileEntity) current;
            if (tile.getWorldObj() != null) {
                try {
                    net.minecraft.block.Block block = tile.getWorldObj()
                        .getBlock(tile.xCoord, tile.yCoord, tile.zCoord);
                    if (block != null) {
                        String name = net.minecraft.block.Block.blockRegistry.getNameForObject(block);
                        if (name != null) {
                            return name;
                        }
                    }
                } catch (Throwable ignored) {
                    // fall through
                }
            }
        }
        return "";
    }

    @Override
    public String structureStateKey() {
        if (!available()) {
            return "scc_processing.refusal.no_controller";
        }
        Object current = currentHost();
        if (chunkUnloaded()) {
            return "scc_processing.refusal.chunk_unloaded";
        }
        if (!structureValid()) {
            return "scc_processing.refusal.not_formed";
        }
        if (!allowedToWork()) {
            return "scc_processing.refusal.disabled";
        }
        if (maintenanceIncomplete()) {
            return "scc_processing.refusal.maintenance";
        }
        return "scc_processing.structure.formed";
    }

    @Override
    public List<StructureLine> structureLines() {
        List<StructureLine> result = new ArrayList<StructureLine>();
        Object current = hostTile();
        if (!(current instanceof TileEntity)) {
            return result;
        }
        TileEntity tile = (TileEntity) current;
        result.add(
            new StructureLine(
                MultiblockStructure.Role.CONTROLLER,
                1,
                tile.xCoord,
                tile.yCoord,
                tile.zCoord,
                available() && structureValid(),
                false,
                false,
                false));
        return result;
    }

    private static String describeItem(ItemKey key) {
        return GregTechValidation.describe(key);
    }

    private static String describeFluid(FluidKey key) {
        return key == null ? Localized.key("scc_processing.msg.unknown_fluid") : key.getName();
    }

    private static int intInvoke(Object target, String name, int fallback) {
        Object value = GregTechRecipes.invoke(target, name);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }
}
