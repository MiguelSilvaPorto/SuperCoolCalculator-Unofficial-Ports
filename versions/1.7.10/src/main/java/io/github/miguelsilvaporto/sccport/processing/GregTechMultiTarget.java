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
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** {@link MachineTarget} for a formed GregTech multiblock controller. */
public class GregTechMultiTarget implements MachineTarget {

    private final Object tile;
    private final Object meta;
    private final String id;
    private final String machineType;
    private final Object recipeMap;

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

    private int progress() {
        int value = GregTechRecipes.intField(meta, "mProgresstime", Integer.MIN_VALUE);
        return value != Integer.MIN_VALUE ? value : invokeInt(meta, "getProgresstime", 0);
    }

    private int maxProgress() {
        int value = GregTechRecipes.intField(meta, "mMaxProgresstime", Integer.MIN_VALUE);
        return value != Integer.MIN_VALUE ? value : invokeInt(meta, "maxProgresstime", 0);
    }

    // ---------------------------------------------------------------------------------------------
    // Refusal before an impossible order is accepted
    // ---------------------------------------------------------------------------------------------

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (recipe == null) {
            return "No recipe selected";
        }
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
        boolean needsItems = !recipe.consumedPerRun()
            .isEmpty()
            || !recipe.toolKeys()
                .isEmpty();
        if (needsItems && inputBusses().isEmpty()) {
            return "GregTech multiblock has no input bus";
        }
        if (!recipe.fluidIngredients()
            .isEmpty() && inputHatches().isEmpty()) {
            return "GregTech multiblock has no input hatch";
        }
        if (outputBusses().isEmpty()) {
            return "GregTech multiblock has no output bus";
        }
        if (!recipe.fluidOutputs()
            .isEmpty() && outputHatches().isEmpty()) {
            return "GregTech multiblock has no output hatch";
        }
        if (energyHatches().isEmpty()) {
            return "GregTech multiblock has no energy hatch";
        }
        if (!hasRoomForOutput(recipe.output(), recipe.outputCount())) {
            return "GregTech multiblock output bus is full";
        }
        if (!hasRoomForOutputFluids(recipe)) {
            return "GregTech multiblock output hatch is full";
        }
        return null;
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
        int slot = invokeInt(bus, "getCircuitSlot", -1);
        return slot >= 0 && slot < size(inventory) ? slot : -1;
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
        for (Object bus : inputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < size(inventory); slot++) {
                ItemStack stack = stack(inventory, slot);
                if (valid(stack) && GregTechRecipes.isToolStack(stack)) {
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
            if (valid(stack) && GregTechRecipes.isToolStack(stack)) {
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
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (Object bus : inputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < size(inventory); slot++) {
                ItemStack stack = stack(inventory, slot);
                if (matches(key, stack)) {
                    count += stack.stackSize;
                }
            }
        }
        int controller = controllerSlot();
        if (controller >= 0 && meta instanceof IInventory) {
            ItemStack stack = stack((IInventory) meta, controller);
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
        ItemStack sample = key.toStack(1);
        if (GregTechRecipes.isIntegratedCircuit(sample)) {
            for (Object bus : inputBusses()) {
                IInventory inventory = inventory(bus);
                int slot = circuitSlot(bus);
                if (inventory == null || slot < 0) {
                    continue;
                }
                ItemStack current = stack(inventory, slot);
                if (!valid(current)) {
                    return set(inventory, slot, sample.copy()) ? 1 : 0;
                }
                if (key.matches(current)) {
                    return 0;
                }
            }
            int controller = controllerSlot();
            if (controller >= 0 && meta instanceof IInventory) {
                ItemStack current = stack((IInventory) meta, controller);
                if (!valid(current)) {
                    return set((IInventory) meta, controller, sample.copy()) ? 1 : 0;
                }
            }
            return 0;
        }
        return insertIntoNormalSlots(key, count);
    }

    @Override
    public int takeTool(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (Object bus : inputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
                remaining -= takeFromSlot(inventory, slot, key, remaining);
                removed = count - remaining;
            }
        }
        if (remaining > 0 && controllerSlot() >= 0 && meta instanceof IInventory) {
            int took = takeFromSlot((IInventory) meta, controllerSlot(), key, remaining);
            removed += took;
        }
        return removed;
    }

    @Override
    public int countIngredient(ItemKey key) {
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (Object bus : inputBusses()) {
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
                if (matches(key, stack)) {
                    count += stack.stackSize;
                }
            }
        }
        return count;
    }

    @Override
    public int insertIngredient(ItemKey key, int count) {
        return insertIntoNormalSlots(key, count);
    }

    private int insertIntoNormalSlots(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int accepted = 0;
        int maxStack = maxStack(key);
        for (Object bus : inputBusses()) {
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int circuit = circuitSlot(bus);
            int limit = Math.min(stackLimit(inventory), maxStack);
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
            if (remaining <= 0) {
                break;
            }
        }
        return accepted;
    }

    @Override
    public int takeIngredient(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (Object bus : inputBusses()) {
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
        }
        return removed;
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
        return key.toFluidStack(amount);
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
                    result.put(
                        key,
                        Integer.valueOf(Math.max(current == null ? 0 : current.intValue(), tank.fluid.amount)));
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
