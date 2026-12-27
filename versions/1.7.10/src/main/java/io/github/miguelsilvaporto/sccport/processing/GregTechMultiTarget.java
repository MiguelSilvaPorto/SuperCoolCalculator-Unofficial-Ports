/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GregTech multiblock adapter: feeds input buses and input hatches, keeps programmed circuits
 * and other tools, waits for progress, and collects only output buses and output hatches.
 * Structural problems are reported as refusals before any ingredient is consumed.
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) docs/research/machine-crafting.md
 * (GT5U MTEMultiBlockBase, MTEHatchInputBus, MTEHatchInput, MTEHatchOutput).
 * Uses reflection so GregTech stays optional at compile time.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** {@link MachineTarget} for a formed GregTech multiblock controller. */
public class GregTechMultiTarget implements MachineTarget {

    private final Object tile;
    private final Object meta;
    private final String id;
    private final String machineType;
    private final Object recipeMap;
    private Object activeBus;

    protected GregTechMultiTarget(Object tile, Object meta, String id, String machineType, Object recipeMap) {
        this.tile = tile;
        this.meta = meta;
        this.id = id == null ? "" : id;
        this.machineType = machineType == null ? "" : machineType;
        this.recipeMap = recipeMap;
    }

    /** Returns null when the tile is not a recipe-driven GregTech multiblock controller. */
    public static GregTechMultiTarget wrap(Object tile, String id) {
        if (tile == null) {
            return null;
        }
        Object meta = GregTechRecipes.invoke(tile, "getMetaTileEntity");
        if (meta == null || !isMultiBlock(meta)) {
            return null;
        }
        Object map = GregTechRecipes.invoke(meta, "getRecipeMap");
        if (map == null) {
            map = GregTechRecipes.field(meta, "mRecipes");
        }
        if (map == null) {
            return null;
        }
        String type = GregTechRecipes.machineType(map);
        if (type == null || type.isEmpty()) {
            return null;
        }
        return new GregTechMultiTarget(tile, meta, id, type, map);
    }

    static boolean isMultiBlock(Object meta) {
        if (meta == null) {
            return false;
        }
        return hasField(meta, "mMachine") && hasField(meta, "mInputBusses")
            && hasField(meta, "mOutputBusses")
            && hasField(meta, "mInputHatches")
            && hasField(meta, "mOutputHatches");
    }

    private static boolean hasField(Object target, String name) {
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                type.getDeclaredField(name);
                return true;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Identity, state and claiming
    // ---------------------------------------------------------------------------------------------

    @Override
    public String id() {
        return id;
    }

    @Override
    public String machineType() {
        return machineType;
    }

    @Override
    public long voltage() {
        try {
            long value = EuMachine.Reflective.wrap(tile)
                .maxVoltage();
            return value > 0L ? value : 32L;
        } catch (Throwable ignored) {
            return 32L;
        }
    }

    @Override
    public boolean powered() {
        try {
            EuMachine machine = EuMachine.Reflective.wrap(tile);
            long capacity = machine.capacityEu();
            if (capacity <= 0L) {
                return true;
            }
            return machine.storedEu() > 0L;
        } catch (Throwable ignored) {
            return true;
        }
    }

    @Override
    public boolean available() {
        return controllerPresent() && formed();
    }

    @Override
    public boolean salvageAfterGone() {
        if (tile instanceof TileEntity) {
            try {
                return !((TileEntity) tile).isInvalid();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean busy() {
        return running();
    }

    @Override
    public boolean running() {
        if (!controllerPresent()) {
            return false;
        }
        return progress() > 0 || maxProgress() > 0;
    }

    @Override
    public Object owner() {
        return MachineClaims.owner(tile);
    }

    @Override
    public boolean claim(Object owner) {
        return MachineClaims.claim(tile, owner);
    }

    @Override
    public void release(Object owner) {
        MachineClaims.release(tile, owner);
    }

    private boolean controllerPresent() {
        Object current = GregTechRecipes.invoke(tile, "getMetaTileEntity");
        if (current != meta) {
            return false;
        }
        if (tile instanceof TileEntity) {
            try {
                if (((TileEntity) tile).isInvalid()) {
                    return false;
                }
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    private boolean formed() {
        return GregTechRecipes.boolField(meta, "mMachine");
    }

    @Override
    public int progress() {
        int value = GregTechRecipes.intField(meta, "mProgresstime", Integer.MIN_VALUE);
        return value != Integer.MIN_VALUE ? Math.max(0, value) : Math.max(0, invokeInt(meta, "getProgresstime", 0));
    }

    @Override
    public int maxProgress() {
        int value = GregTechRecipes.intField(meta, "mMaxProgresstime", Integer.MIN_VALUE);
        return value != Integer.MIN_VALUE ? Math.max(0, value) : Math.max(0, invokeInt(meta, "maxProgresstime", 0));
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        if (!controllerPresent()) {
            return "GregTech multiblock controller is missing";
        }
        if (!formed()) {
            return "GregTech multiblock is not formed";
        }
        if (!allowedToWork()) {
            return "GregTech multiblock is disabled";
        }
        if (maintenanceIncomplete()) {
            return "GregTech multiblock maintenance is incomplete";
        }
        if (energyHatches().isEmpty()) {
            return "GregTech multiblock has no energy hatch";
        }
        if (recipe != null) {
            if (recipe.gtEut() > 0) {
                long max = maxPower();
                if (max > 0 && recipe.gtEut() > max) {
                    return "Recipe needs more voltage than this GregTech multiblock";
                }
            }
            if (!hasRoomForOutput(recipe.output(), recipe.outputCount())) {
                return "GregTech multiblock output bus is full";
            }
            if (!hasRoomForOutputFluids(recipe)) {
                return "GregTech multiblock output hatch is full";
            }
        }
        long stored = storedEnergy();
        if (stored == 0 && (progress() > 0 || maxProgress() > 0)) {
            return "GregTech multiblock has no power";
        }
        return null;
    }

    private long storedEnergy() {
        Object stored = GregTechRecipes.field(meta, "storedEu");
        if (stored instanceof Number) {
            return ((Number) stored).longValue();
        }
        long total = -1L;
        for (Object hatch : energyHatches()) {
            long value = methodLong(hatch, "getStoredEU");
            if (value < 0) {
                value = methodLong(hatch, "getEUVar");
            }
            if (value < 0) {
                value = methodLong(hatch, "getEnergyStored");
            }
            Object base = GregTechRecipes.invoke(hatch, "getBaseMetaTileEntity");
            if (value < 0 && base != null) {
                value = methodLong(base, "getStoredEU");
                if (value < 0) {
                    value = methodLong(base, "getEUVar");
                }
                if (value < 0) {
                    value = methodLong(base, "getEnergyStored");
                }
            }
            if (value < 0) {
                Object field = GregTechRecipes.field(hatch, "storedEu");
                if (!(field instanceof Number)) {
                    field = GregTechRecipes.field(hatch, "mEUStore");
                }
                if (field instanceof Number) {
                    value = ((Number) field).longValue();
                }
            }
            if (value >= 0) {
                total = total < 0 ? value : total + value;
            }
        }
        return total;
    }

    @Override
    public Map<ItemKey, Integer> storedItemContents() {
        return inputContents();
    }

    // ---------------------------------------------------------------------------------------------
    // Refusal before an impossible order is accepted
    // ---------------------------------------------------------------------------------------------

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (recipe == null) {
            return Localized.key("scc_processing.refusal.no_recipe");
        }
        if (!controllerPresent()) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        if (!formed()) {
            return Localized.key("scc_processing.refusal.not_formed");
        }
        if (!allowedToWork()) {
            return Localized.key("scc_processing.refusal.disabled");
        }
        if (maintenanceIncomplete()) {
            return Localized.key("scc_processing.refusal.maintenance");
        }
        boolean needsItems = !recipe.consumedPerRun()
            .isEmpty()
            || !recipe.toolKeys()
                .isEmpty()
            || recipe.circuit() != null
            || recipe.specialItem() != null;
        if (needsItems && usableInputBusses().isEmpty()) {
            return Localized.key("scc_processing.refusal.no_input_bus");
        }
        if (!recipe.fluidIngredients()
            .isEmpty() && inputHatches().isEmpty()) {
            return Localized.key("scc_processing.refusal.no_input_hatch");
        }
        if (outputBusses().isEmpty()) {
            return Localized.key("scc_processing.refusal.no_output_bus");
        }
        if (!recipe.fluidOutputs()
            .isEmpty() && outputHatches().isEmpty()) {
            return Localized.key("scc_processing.refusal.no_output_hatch");
        }
        if (energyHatches().isEmpty()) {
            return Localized.key("scc_processing.refusal.no_energy_hatch");
        }
        if (!hasRoomForOutput(recipe.output(), recipe.outputCount())) {
            return Localized.key("scc_processing.refusal.output_bus_full");
        }
        if (!hasRoomForOutputFluids(recipe)) {
            return Localized.key("scc_processing.refusal.output_hatch_full");
        }
        boolean ghost = recipe.circuitGhostable() && recipe.circuit() != null && anySelectableBus();
        return GregTechValidation.validate(recipeMap, recipe, queryVoltage(), maxPower(), ghost, true);
    }

    private boolean anySelectableBus() {
        if (activeBus != null) {
            return busSelectableCircuit(activeBus);
        }
        for (Object bus : usableInputBusses()) {
            if (busSelectableCircuit(bus)) {
                return true;
            }
        }
        return false;
    }

    private long queryVoltage() {
        long value = methodLong(meta, "getMaxInputVoltage");
        if (value > 0) {
            return value;
        }
        value = methodLong(meta, "getAverageInputVoltage");
        if (value > 0) {
            return value;
        }
        value = methodLong(meta, "getInputVoltage");
        return value > 0 ? value : -1;
    }

    private long maxPower() {
        long value = methodLong(meta, "getMaxInputEu");
        if (value > 0) {
            return value;
        }
        long voltage = queryVoltage();
        if (voltage <= 0) {
            return -1;
        }
        long amps = methodLong(meta, "getMaxInputAmps");
        if (amps <= 0) {
            amps = 1;
        }
        if (voltage > Long.MAX_VALUE / amps) {
            return Long.MAX_VALUE;
        }
        return voltage * amps;
    }

    private static long methodLong(Object target, String name) {
        if (target == null) {
            return -1;
        }
        try {
            Object value = GregTechRecipes.invoke(target, name);
            return value instanceof Number ? ((Number) value).longValue() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private boolean allowedToWork() {
        try {
            Object value = GregTechRecipes.invoke(meta, "isAllowedToWork");
            return !(value instanceof Boolean) || ((Boolean) value).booleanValue();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private boolean maintenanceIncomplete() {
        Object checks = GregTechRecipes.field(meta, "hasMaintenanceChecks");
        if (!(checks instanceof Boolean) || !((Boolean) checks).booleanValue()) {
            return false;
        }
        int have = invokeInt(meta, "getRepairStatus", 0);
        int ideal = invokeInt(meta, "getIdealStatus", 6);
        return have < ideal;
    }

    private boolean hasRoomForOutput(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return true;
        }
        int maxStack = maxStack(key);
        long room = 0L;
        for (Object bus : outputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int limit = Math.min(stackLimit(inventory), maxStack);
            for (int slot = 0; slot < size(inventory); slot++) {
                ItemStack stack = stack(inventory, slot);
                if (!valid(stack)) {
                    room += limit;
                } else if (key.matches(stack)) {
                    room += Math.max(0, limit - stack.stackSize);
                }
                if (room >= count) {
                    return true;
                }
            }
        }
        return room >= count;
    }

    private boolean hasRoomForOutputFluids(TaughtRecipe recipe) {
        if (recipe.fluidOutputs()
            .isEmpty()) {
            return true;
        }
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            if (fluid == null) {
                continue;
            }
            long room = 0L;
            for (Object hatch : outputHatches()) {
                IFluidHandler handler = fluidHandler(hatch);
                if (handler == null) {
                    continue;
                }
                try {
                    FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                    if (tanks == null) {
                        continue;
                    }
                    for (FluidTankInfo tank : tanks) {
                        if (tank == null) {
                            continue;
                        }
                        if (tank.fluid == null || sameFluid(tank.fluid, fluid.fluid())) {
                            int used = tank.fluid == null ? 0 : Math.max(0, tank.fluid.amount);
                            room += Math.max(0, tank.capacity - used);
                        }
                    }
                } catch (Throwable ignored) {
                    // foreign tank
                }
            }
            if (room < fluid.amount()) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Item buses, tools and circuit slots
    // ---------------------------------------------------------------------------------------------

    private List<?> inputBusses() {
        return listField("mInputBusses");
    }

    private List<Object> usableInputBusses() {
        List<Object> result = new ArrayList<Object>();
        for (Object bus : inputBusses()) {
            if (usableBus(bus)) {
                result.add(bus);
            }
        }
        return result;
    }

    private boolean usableBus(Object bus) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return false;
        }
        String name = bus.getClass()
            .getName()
            .toLowerCase(Locale.ROOT);
        if (name.contains("craftinginput") || name.contains("inputbusme") || name.contains("inputbuscompressed")) {
            return false;
        }
        if (size(inventory) <= 0) {
            return false;
        }
        return normalSlotCount(bus) > 0;
    }

    private int normalSlotCount(Object bus) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return 0;
        }
        int slots = size(inventory);
        int circuit = circuitSlot(bus);
        return circuit >= 0 ? Math.max(0, slots - 1) : slots;
    }

    private List<?> outputBusses() {
        return listField("mOutputBusses");
    }

    private List<?> inputHatches() {
        return listField("mInputHatches");
    }

    private List<?> outputHatches() {
        return listField("mOutputHatches");
    }

    private List<?> energyHatches() {
        return listField("mEnergyHatches");
    }

    private List<?> listField(String name) {
        Object value = GregTechRecipes.field(meta, name);
        if (value instanceof List) {
            return (List<?>) value;
        }
        if (value instanceof Collection) {
            return new ArrayList<Object>((Collection<?>) value);
        }
        return Collections.emptyList();
    }

    private static IInventory inventory(Object object) {
        return object instanceof IInventory ? (IInventory) object : null;
    }

    private static int size(IInventory inventory) {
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

    private static int stackLimit(IInventory inventory) {
        try {
            int limit = inventory.getInventoryStackLimit();
            return limit > 0 ? Math.min(limit, 64) : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    private static int maxStack(ItemKey key) {
        try {
            int limit = key.toStack(1)
                .getMaxStackSize();
            return limit > 0 ? limit : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    private static boolean matches(ItemKey key, ItemStack stack) {
        return key != null && valid(stack) && key.matches(stack);
    }

    private int circuitSlot(Object bus) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return -1;
        }
        Object allow = GregTechRecipes.invoke(bus, "allowSelectCircuit");
        if (!(allow instanceof Boolean) || !((Boolean) allow).booleanValue()) {
            return -1;
        }
        int slot = invokeInt(bus, "getCircuitSlot", -1);
        return slot >= 0 && slot < size(inventory) ? slot : -1;
    }

    private boolean busSelectableCircuit(Object bus) {
        return circuitSlot(bus) >= 0;
    }

    private Object ghostBus() {
        if (activeBus != null && busSelectableCircuit(activeBus)) {
            return activeBus;
        }
        for (Object bus : usableInputBusses()) {
            if (busSelectableCircuit(bus) && circuitStack(bus) != null) {
                return bus;
            }
        }
        for (Object bus : usableInputBusses()) {
            if (busSelectableCircuit(bus)) {
                return bus;
            }
        }
        return null;
    }

    private ItemStack circuitStack(Object bus) {
        int slot = circuitSlot(bus);
        if (slot < 0) {
            return null;
        }
        ItemStack stack = stack(inventory(bus), slot);
        return stack == null || stack.getItem() == null ? null : stack;
    }

    private int controllerSlot() {
        if (!(meta instanceof IInventory)) {
            return -1;
        }
        int index = invokeInt(meta, "getControllerSlotIndex", 1);
        return index >= 0 && index < size((IInventory) meta) ? index : -1;
    }

    @Override
    public List<ItemKey> heldTools() {
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
        for (Object bus : usableInputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int circuit = circuitSlot(bus);
            for (int slot = 0; slot < size(inventory); slot++) {
                if (slot == circuit) {
                    continue;
                }
                ItemStack stack = stack(inventory, slot);
                if (valid(stack)) {
                    ItemKey key = ItemKey.of(stack);
                    if (key != null) {
                        keys.add(key);
                    }
                }
            }
        }
        int controller = controllerSlot();
        if (controller >= 0 && meta instanceof IInventory) {
            ItemStack stack = stack((IInventory) meta, controller);
            if (valid(stack)) {
                ItemKey key = ItemKey.of(stack);
                if (key != null) {
                    keys.add(key);
                }
            }
        }
        return new ArrayList<ItemKey>(keys);
    }

    @Override
    public int countTool(ItemKey key) {
        return countInInputs(key, true);
    }

    private int countInInputs(ItemKey key, boolean includeController) {
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (Object bus : usableInputBusses()) {
            count += countInBus(bus, key);
        }
        if (includeController) {
            int controller = controllerSlot();
            if (controller >= 0 && meta instanceof IInventory) {
                ItemStack stack = stack((IInventory) meta, controller);
                if (matches(key, stack)) {
                    count += stack.stackSize;
                }
            }
        }
        return count;
    }

    private int countInBus(Object bus, ItemKey key) {
        if (bus == null || key == null) {
            return 0;
        }
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return 0;
        }
        int circuit = circuitSlot(bus);
        int count = 0;
        for (int slot = 0; slot < size(inventory); slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack stack = stack(inventory, slot);
            if (matches(key, stack)) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    @Override
    public int insertTool(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        if (activeBus != null) {
            return insertIntoBus(activeBus, key, count);
        }
        for (Object bus : usableInputBusses()) {
            int got = insertIntoBus(bus, key, count);
            if (got > 0) {
                return got;
            }
        }
        return 0;
    }

    @Override
    public int takeTool(ItemKey key, int count) {
        return takeFromInputs(key, count, true);
    }

    private int takeFromInputs(ItemKey key, int count, boolean includeController) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (Object bus : usableInputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int circuit = circuitSlot(bus);
            for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
                if (slot == circuit) {
                    continue;
                }
                int took = takeFromSlot(inventory, slot, key, remaining);
                removed += took;
                remaining -= took;
            }
            if (remaining <= 0) {
                break;
            }
        }
        if (remaining > 0 && includeController && controllerSlot() >= 0 && meta instanceof IInventory) {
            removed += takeFromSlot((IInventory) meta, controllerSlot(), key, remaining);
        }
        return removed;
    }

    @Override
    public int countIngredient(ItemKey key) {
        return countInInputs(key, true);
    }

    @Override
    public int insertIngredient(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        if (activeBus != null) {
            return insertIntoBus(activeBus, key, count);
        }
        int remaining = count;
        int accepted = 0;
        for (Object bus : usableInputBusses()) {
            int got = insertIntoBus(bus, key, remaining);
            accepted += got;
            remaining -= got;
            if (remaining <= 0) {
                break;
            }
        }
        return accepted;
    }

    private int insertIntoBus(Object bus, ItemKey key, int count) {
        IInventory inventory = inventory(bus);
        if (inventory == null || key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int accepted = 0;
        int circuit = circuitSlot(bus);
        int limit = Math.min(stackLimit(inventory), maxStack(key));
        for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current) && !key.matches(current)) {
                continue;
            }
            int have = valid(current) ? current.stackSize : 0;
            int room = limit - have;
            if (room <= 0) {
                continue;
            }
            int put = Math.min(remaining, room);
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
        return takeFromInputs(key, count, true);
    }

    @Override
    public Map<ItemKey, Integer> inputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        for (ItemKey key : heldTools()) {
            result.put(key, Integer.valueOf(countTool(key)));
        }
        return result;
    }

    @Override
    public boolean clearsLeftovers() {
        return true;
    }

    @Override
    public boolean clearsInputFluids() {
        return true;
    }

    @Override
    public String beginRecipe(TaughtRecipe recipe) {
        activeBus = null;
        if (recipe == null) {
            return "No recipe selected";
        }
        List<Object> buses = usableInputBusses();
        if (buses.isEmpty()) {
            boolean needsItems = !recipe.consumedPerRun()
                .isEmpty()
                || !recipe.toolKeys()
                    .isEmpty()
                || recipe.circuit() != null
                || recipe.specialItem() != null;
            return needsItems ? "GregTech multiblock has no input bus" : null;
        }
        boolean hasSelectable = false;
        for (Object bus : buses) {
            if (busSelectableCircuit(bus)) {
                hasSelectable = true;
                break;
            }
        }
        boolean needSelectable = recipe.circuit() != null && recipe.circuitGhostable() && hasSelectable;
        Object best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Object bus : buses) {
            boolean selectable = busSelectableCircuit(bus);
            if (needSelectable && !selectable) {
                continue;
            }
            Set<ItemKey> required = requiredToolsFor(recipe, selectable);
            int missing = 0;
            int existing = 0;
            for (ItemKey key : required) {
                if (countInBus(bus, key) > 0) {
                    existing++;
                } else {
                    missing++;
                }
            }
            int free = freeNormalSlots(bus);
            int consumed = consumedSlotNeed(recipe, bus);
            if (free < missing + consumed) {
                continue;
            }
            int score = (selectable ? 100 : 0) + (circuitStack(bus) != null ? 20 : 0)
                + existing * 5
                + Math.min(4, free);
            if (score > bestScore) {
                bestScore = score;
                best = bus;
            }
        }
        if (best == null) {
            return "GregTech multiblock input bus has no room for the whole recipe";
        }
        activeBus = best;
        Set<ItemKey> required = requiredToolsFor(recipe, busSelectableCircuit(best));
        for (ItemKey key : required) {
            if (countInBus(best, key) > 0) {
                continue;
            }
            if (!moveOneFromOther(key, best)) {
                continue;
            }
        }
        return null;
    }

    private Set<ItemKey> requiredToolsFor(TaughtRecipe recipe, boolean selectable) {
        Set<ItemKey> required = new LinkedHashSet<ItemKey>(recipe.toolKeys());
        if (recipe.specialItem() != null) {
            required.add(recipe.specialItem());
        }
        if (recipe.circuit() != null && !(recipe.circuitGhostable() && selectable)) {
            required.add(recipe.circuit());
        }
        return required;
    }

    private int freeNormalSlots(Object bus) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return 0;
        }
        int circuit = circuitSlot(bus);
        int free = 0;
        for (int slot = 0; slot < size(inventory); slot++) {
            if (slot == circuit) {
                continue;
            }
            if (!valid(stack(inventory, slot))) {
                free++;
            }
        }
        return free;
    }

    private int consumedSlotNeed(TaughtRecipe recipe, Object bus) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return 0;
        }
        int limitBase = stackLimit(inventory);
        int slots = 0;
        for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
            .entrySet()) {
            long count = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (count <= 0L) {
                continue;
            }
            int limit = Math.min(limitBase, maxStack(entry.getKey()));
            if (limit <= 0) {
                limit = 1;
            }
            slots += (int) Math.min(Integer.MAX_VALUE, (count + limit - 1L) / limit);
        }
        return slots;
    }

    private boolean moveOneFromOther(ItemKey key, Object destinationBus) {
        if (key == null || destinationBus == null) {
            return false;
        }
        IInventory dest = inventory(destinationBus);
        if (dest == null) {
            return false;
        }
        int destCircuit = circuitSlot(destinationBus);
        int destSlot = -1;
        for (int slot = 0; slot < size(dest); slot++) {
            if (slot == destCircuit) {
                continue;
            }
            if (!valid(stack(dest, slot))) {
                destSlot = slot;
                break;
            }
        }
        if (destSlot < 0) {
            return false;
        }
        for (Object bus : usableInputBusses()) {
            if (bus == destinationBus) {
                continue;
            }
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int circuit = circuitSlot(bus);
            for (int slot = 0; slot < size(inventory); slot++) {
                if (slot == circuit) {
                    continue;
                }
                ItemStack current = stack(inventory, slot);
                if (matches(key, current)) {
                    if (moveOne(inventory, slot, current, dest, destSlot, key)) {
                        return true;
                    }
                    return false;
                }
            }
        }
        int controller = controllerSlot();
        if (controller >= 0 && meta instanceof IInventory) {
            IInventory controllerInventory = (IInventory) meta;
            ItemStack current = stack(controllerInventory, controller);
            if (matches(key, current)) {
                return moveOne(controllerInventory, controller, current, dest, destSlot, key);
            }
        }
        return false;
    }

    private static boolean moveOne(IInventory source, int sourceSlot, ItemStack current, IInventory dest, int destSlot,
        ItemKey key) {
        if (!set(dest, destSlot, key.toStack(1))) {
            return false;
        }
        if (current.stackSize <= 1) {
            if (set(source, sourceSlot, null)) {
                return true;
            }
        } else {
            ItemStack rest = current.copy();
            rest.stackSize = current.stackSize - 1;
            if (set(source, sourceSlot, rest)) {
                return true;
            }
        }
        // Roll back the destination copy when the source could not be reduced.
        set(dest, destSlot, null);
        return false;
    }

    @Override
    public boolean selectableCircuit() {
        if (activeBus != null) {
            return busSelectableCircuit(activeBus);
        }
        for (Object bus : usableInputBusses()) {
            if (busSelectableCircuit(bus)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemKey selectedCircuit() {
        Object bus = ghostBus();
        if (bus == null) {
            return null;
        }
        ItemStack stack = circuitStack(bus);
        return stack == null ? null : ItemKey.of(stack);
    }

    @Override
    public boolean acceptsGhostCircuit(ItemKey key) {
        return key != null && GregTechRecipes.isGhostCircuitKey(key) && ghostBus() != null;
    }

    @Override
    public boolean selectGhostCircuit(ItemKey key) {
        Object bus = ghostBus();
        if (bus == null) {
            return false;
        }
        IInventory inventory = inventory(bus);
        int slot = circuitSlot(bus);
        if (inventory == null || slot < 0) {
            return false;
        }
        if (key == null) {
            return set(inventory, slot, null);
        }
        if (!GregTechRecipes.isGhostCircuitKey(key)) {
            return false;
        }
        return set(inventory, slot, key.toStack(0));
    }

    private static int takeFromSlot(IInventory inventory, int slot, ItemKey key, int count) {
        ItemStack current = stack(inventory, slot);
        if (!matches(key, current) || count <= 0) {
            return 0;
        }
        int take = Math.min(count, current.stackSize);
        if (take >= current.stackSize) {
            return set(inventory, slot, null) ? take : 0;
        }
        ItemStack left = current.copy();
        left.stackSize = current.stackSize - take;
        return set(inventory, slot, left) ? take : 0;
    }

    @Override
    public Map<ItemKey, Integer> outputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        for (Object bus : outputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < size(inventory); slot++) {
                ItemStack stack = stack(inventory, slot);
                if (!valid(stack)) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                if (key == null) {
                    continue;
                }
                Integer current = result.get(key);
                result.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + stack.stackSize));
            }
        }
        return result;
    }

    @Override
    public int takeOutput(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (Object bus : outputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
                int took = takeFromSlot(inventory, slot, key, remaining);
                removed += took;
                remaining -= took;
            }
        }
        return removed;
    }

    // ---------------------------------------------------------------------------------------------
    // Fluid hatches
    // ---------------------------------------------------------------------------------------------

    private static IFluidHandler fluidHandler(Object object) {
        return object instanceof IFluidHandler ? (IFluidHandler) object : null;
    }

    protected FluidStack fluidStack(FluidKey key, int amount) {
        return FluidStacks.create(key, amount);
    }

    private static boolean sameFluid(FluidStack stack, FluidKey key) {
        if (stack == null || stack.getFluid() == null || key == null) {
            return false;
        }
        return stack.getFluid() == key.getFluid() && Objects.equals(stack.tag, key.getTag());
    }

    @Override
    public boolean acceptsFluids() {
        return !inputHatches().isEmpty();
    }

    @Override
    public Map<FluidKey, Integer> inputFluids() {
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        for (Object hatch : inputHatches()) {
            IFluidHandler handler = fluidHandler(hatch);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank == null || tank.fluid == null || tank.fluid.getFluid() == null || tank.fluid.amount <= 0) {
                        continue;
                    }
                    FluidKey key = FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
                    if (key == null) {
                        continue;
                    }
                    Integer current = result.get(key);
                    result.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + tank.fluid.amount));
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return result;
    }

    @Override
    public int countFluid(FluidKey key) {
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (Object hatch : inputHatches()) {
            IFluidHandler handler = fluidHandler(hatch);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank != null && tank.fluid != null && sameFluid(tank.fluid, key)) {
                        count += Math.max(0, tank.fluid.amount);
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return count;
    }

    @Override
    public int insertFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        int accepted = 0;
        for (Object hatch : inputHatches()) {
            if (remaining <= 0) {
                break;
            }
            IFluidHandler handler = fluidHandler(hatch);
            if (handler == null) {
                continue;
            }
            try {
                int got = handler.fill(ForgeDirection.UNKNOWN, fluidStack(key, remaining), true);
                int took = Math.max(0, Math.min(remaining, got));
                accepted += took;
                remaining -= took;
            } catch (Throwable ignored) {
                // try the next hatch
            }
        }
        return Math.min(amount, accepted);
    }

    @Override
    public int takeFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        int removed = 0;
        for (Object hatch : inputHatches()) {
            if (remaining <= 0) {
                break;
            }
            IFluidHandler handler = fluidHandler(hatch);
            if (handler == null) {
                continue;
            }
            try {
                FluidStack drained = handler.drain(ForgeDirection.UNKNOWN, fluidStack(key, remaining), true);
                if (drained != null) {
                    int took = Math.max(0, Math.min(remaining, drained.amount));
                    removed += took;
                    remaining -= took;
                }
            } catch (Throwable ignored) {
                // try the next hatch
            }
        }
        return Math.min(amount, removed);
    }

    @Override
    public Map<FluidKey, Integer> outputFluids() {
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        for (Object hatch : outputHatches()) {
            IFluidHandler handler = fluidHandler(hatch);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank == null || tank.fluid == null || tank.fluid.getFluid() == null || tank.fluid.amount <= 0) {
                        continue;
                    }
                    FluidKey key = FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
                    if (key == null) {
                        continue;
                    }
                    Integer current = result.get(key);
                    result.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + tank.fluid.amount));
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return result;
    }

    @Override
    public int takeOutputFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        int removed = 0;
        for (Object hatch : outputHatches()) {
            if (remaining <= 0) {
                break;
            }
            IFluidHandler handler = fluidHandler(hatch);
            if (handler == null) {
                continue;
            }
            try {
                FluidStack drained = handler.drain(ForgeDirection.UNKNOWN, fluidStack(key, remaining), true);
                if (drained != null) {
                    int took = Math.max(0, Math.min(remaining, drained.amount));
                    removed += took;
                    remaining -= took;
                }
            } catch (Throwable ignored) {
                // try the next hatch
            }
        }
        return Math.min(amount, removed);
    }

    private static int invokeInt(Object target, String name, int fallback) {
        Object value = GregTechRecipes.invoke(target, name);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }
}
