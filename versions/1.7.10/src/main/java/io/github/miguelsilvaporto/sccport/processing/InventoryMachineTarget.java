/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Slot-role machine adapter (input slots, tool slots, output slots only) adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/ProcessingCalculatorBlockEntity.java
 * and api/SccMachines.java (sccHeldTools).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * {@link MachineTarget} over an {@link IInventory} with explicit slot roles. Input slots only
 * receive consumed ingredients, tool slots only tools, output slots are the only place a result
 * is ever taken from. Optional callbacks report busy/running and tools the machine itself
 * reports through an {@code sccHeldTools()} method.
 */
public class InventoryMachineTarget implements MachineTarget {

    public interface BusyCheck {

        boolean busy();
    }

    public interface RunningCheck {

        boolean running();
    }

    public interface ToolsCheck {

        List<ItemKey> heldTools();
    }

    private static final Map<Class<?>, Method> HELD_TOOL_METHODS = new ConcurrentHashMap<Class<?>, Method>();
    private static final Method NONE = null;

    protected final Object host;
    protected final String id;
    protected final String machineType;
    private String typeOverride;
    protected final IInventory inventory;
    protected int[] inputSlots;
    protected int[] toolSlots;
    protected int[] outputSlots;
    protected boolean checkSlotValidity = true;
    private BusyCheck busyCheck;
    private RunningCheck runningCheck;
    private ToolsCheck toolsCheck;
    protected final ForgeDirection fluidSide;
    protected long machineVoltage = 32L;
    protected boolean machinePowered = true;
    private int fuelSlot = -1;
    private boolean recognised = true;
    private ISidedInventory sidedInventory;
    private int[] inputFaces;
    private int[] outputFaces;
    private int[] fuelFaces;
    private int[] fluidInputFaces;
    private int[] fluidOutputFaces;

    public InventoryMachineTarget(Object host, String id, String machineType, IInventory inventory, int[] inputSlots,
        int[] toolSlots, int[] outputSlots) {
        this(host, id, machineType, inventory, inputSlots, toolSlots, outputSlots, ForgeDirection.UNKNOWN);
    }

    public InventoryMachineTarget(Object host, String id, String machineType, IInventory inventory, int[] inputSlots,
        int[] toolSlots, int[] outputSlots, ForgeDirection fluidSide) {
        if (inventory == null) {
            throw new IllegalArgumentException("inventory");
        }
        this.host = host == null ? inventory : host;
        this.fluidSide = fluidSide == null ? ForgeDirection.UNKNOWN : fluidSide;
        this.id = id == null ? "" : id;
        this.machineType = machineType == null ? TaughtRecipe.ANY_MACHINE : machineType;
        this.inventory = inventory;
        this.inputSlots = inputSlots == null ? new int[0] : inputSlots.clone();
        this.toolSlots = toolSlots == null ? new int[0] : toolSlots.clone();
        this.outputSlots = outputSlots == null ? new int[0] : outputSlots.clone();
        this.toolsCheck = reflectionHeldTools(this.host);
    }

    public InventoryMachineTarget busy(BusyCheck check) {
        this.busyCheck = check;
        return this;
    }

    public InventoryMachineTarget running(RunningCheck check) {
        this.runningCheck = check;
        return this;
    }

    public InventoryMachineTarget tools(ToolsCheck check) {
        this.toolsCheck = check;
        return this;
    }

    public InventoryMachineTarget strictSlots(boolean value) {
        this.checkSlotValidity = value;
        return this;
    }

    /** Marks a chest or a machine this mod knows nothing about. */
    public InventoryMachineTarget unrecognised() {
        this.recognised = false;
        return this;
    }

    @Override
    public boolean recognised() {
        return recognised;
    }

    public InventoryMachineTarget fuelSlot(int slot) {
        this.fuelSlot = slot;
        return this;
    }

    /** Sets the machine voltage for planning; default is GregTech LV (32 EU/t). */
    public InventoryMachineTarget voltage(long value) {
        this.machineVoltage = Math.max(1L, value);
        return this;
    }

    /** Sets whether the machine currently has power. */
    public InventoryMachineTarget powered(boolean value) {
        this.machinePowered = value;
        return this;
    }

    @Override
    public long voltage() {
        return machineVoltage;
    }

    @Override
    public boolean powered() {
        return machinePowered;
    }

    /** Restricts item input/output slots by the routing module side modes. */
    public InventoryMachineTarget routeItems(ISidedInventory sided, int[] inputs, int[] outputs, int[] fuels) {
        this.sidedInventory = sided;
        this.inputFaces = inputs == null ? null : inputs.clone();
        this.outputFaces = outputs == null ? null : outputs.clone();
        this.fuelFaces = fuels == null ? null : fuels.clone();
        if (this.inputFaces != null) {
            this.inputSlots = filterAccessible(this.inputSlots, this.inputFaces);
        }
        if (this.outputFaces != null) {
            this.outputSlots = filterAccessible(this.outputSlots, this.outputFaces);
        }
        return this;
    }

    /** Restricts fluid fill/drain to the routing module's fluid faces. */
    public InventoryMachineTarget routeFluids(int[] inputs, int[] outputs) {
        this.fluidInputFaces = inputs == null ? null : inputs.clone();
        this.fluidOutputFaces = outputs == null ? null : outputs.clone();
        return this;
    }

    private int[] filterAccessible(int[] slots, int[] faces) {
        if (faces == null) {
            return slots;
        }
        if (sidedInventory == null) {
            return faces.length == 0 ? new int[0] : slots;
        }
        List<Integer> kept = new ArrayList<Integer>();
        for (int slot : slots) {
            if (accessibleFrom(slot, faces)) {
                kept.add(Integer.valueOf(slot));
            }
        }
        int[] result = new int[kept.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = kept.get(i)
                .intValue();
        }
        return result;
    }

    private boolean accessibleFrom(int slot, int[] faces) {
        if (faces == null) {
            return true;
        }
        if (faces.length == 0) {
            return false;
        }
        if (sidedInventory == null) {
            return true;
        }
        try {
            for (int face : faces) {
                int[] accessible = sidedInventory.getAccessibleSlotsFromSide(face);
                if (accessible == null) {
                    continue;
                }
                for (int candidate : accessible) {
                    if (candidate == slot) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    private boolean canInsertOnFaces(int slot, ItemStack stack, int[] faces) {
        if (faces == null) {
            return true;
        }
        if (faces.length == 0) {
            return false;
        }
        if (sidedInventory == null) {
            return true;
        }
        try {
            for (int face : faces) {
                if (sidedInventory.canInsertItem(slot, stack, face) && accessibleFrom(slot, new int[] { face })) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    private boolean canExtractOnFaces(int slot, ItemStack stack) {
        if (outputFaces == null) {
            return true;
        }
        if (outputFaces.length == 0) {
            return false;
        }
        if (sidedInventory == null) {
            return true;
        }
        try {
            for (int face : outputFaces) {
                if (sidedInventory.canExtractItem(slot, stack, face) && accessibleFrom(slot, new int[] { face })) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    protected IInventory inventory() {
        return inventory;
    }

    /** Whether something in one of the input slots is shown as content of the machine. */
    protected boolean isContent(int slot, ItemStack stack) {
        return true;
    }

    /** Whether the machine takes this item in this input slot; only that may be taken back out of it. */
    protected boolean isInput(int slot, ItemStack stack) {
        return true;
    }

    /** Whether what lies in one of the output slots may be taken as a result. */
    protected boolean isOutput(int slot, ItemStack stack) {
        return true;
    }

    /** Whether the machine takes these items in this input slot. */
    protected boolean acceptsInput(int slot, ItemKey key, int count) {
        return true;
    }

    /** Called after items were put into an input slot. */
    protected void putIn(int slot, ItemKey key) {}

    @Override
    public String id() {
        return id;
    }

    @Override
    public Object machineIdentity() {
        return host == null ? inventory : host;
    }

    @Override
    public String machineType() {
        return typeOverride == null || typeOverride.trim()
            .isEmpty() ? machineType : typeOverride;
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

    @Override
    public boolean available() {
        if (inventory == null) {
            return false;
        }
        if (host instanceof TileEntity) {
            try {
                return !((TileEntity) host).isInvalid();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean salvageAfterGone() {
        if (host instanceof TileEntity) {
            try {
                return !((TileEntity) host).isInvalid();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean busy() {
        if (busyCheck != null) {
            try {
                return busyCheck.busy();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    @Override
    public boolean running() {
        if (runningCheck != null) {
            try {
                return runningCheck.running();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    @Override
    public List<ItemKey> heldTools() {
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int slot : toolSlots) {
            ItemStack stack = stack(slot);
            if (valid(stack)) {
                ItemKey key = ItemKey.of(stack);
                if (key != null) {
                    keys.add(key);
                }
            }
        }
        if (toolsCheck != null) {
            try {
                List<ItemKey> reported = toolsCheck.heldTools();
                if (reported != null) {
                    for (ItemKey key : reported) {
                        if (key != null && !keys.contains(key)) {
                            keys.add(key);
                        }
                    }
                }
            } catch (Throwable ignored) {
                // reported tools are optional
            }
        }
        return keys;
    }

    @Override
    public int countTool(ItemKey key) {
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (int slot : toolSlots) {
            ItemStack stack = stack(slot);
            if (valid(stack) && key.matches(stack)) {
                count += stack.stackSize;
            }
        }
        if (count == 0 && toolsCheck != null) {
            try {
                List<ItemKey> reported = toolsCheck.heldTools();
                if (reported != null) {
                    for (ItemKey held : reported) {
                        if (key.equals(held)) {
                            return 1;
                        }
                    }
                }
            } catch (Throwable ignored) {
                // reported tools are optional
            }
        }
        return count;
    }

    @Override
    public int insertTool(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        if (countTool(key) > 0) {
            return 0;
        }
        for (int slot : toolSlots) {
            ItemStack current = stack(slot);
            if (valid(current)) {
                continue;
            }
            int slotLimit = slotLimit(slot);
            if (slotLimit < 1) {
                continue;
            }
            ItemStack offered = key.toStack(1);
            if (checkSlotValidity && !validSlot(slot, offered)) {
                continue;
            }
            if (!canInsertOnFaces(slot, offered, inputFaces)) {
                continue;
            }
            set(slot, offered);
            return 1;
        }
        return 0;
    }

    @Override
    public int takeTool(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (int slot : toolSlots) {
            if (remaining <= 0) {
                break;
            }
            ItemStack current = stack(slot);
            if (!valid(current) || !key.matches(current)) {
                continue;
            }
            int take = Math.min(remaining, current.stackSize);
            ItemStack taken = decr(slot, take);
            int got = taken == null ? 0 : Math.min(take, Math.max(0, taken.stackSize));
            if (got > 0) {
                removed += got;
                remaining -= got;
            }
        }
        return removed;
    }

    @Override
    public int countIngredient(ItemKey key) {
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (int slot : inputSlots) {
            ItemStack stack = stack(slot);
            if (valid(stack) && key.matches(stack) && isContent(slot, stack)) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    @Override
    public int insertIngredient(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int accepted = 0;
        for (int slot : inputSlots) {
            if (remaining <= 0) {
                break;
            }
            ItemStack current = stack(slot);
            boolean empty = !valid(current);
            if (!empty && !key.matches(current)) {
                continue;
            }
            int limit = Math.min(slotLimit(slot), maxStack(key));
            if (limit <= 0) {
                continue;
            }
            int have = empty ? 0 : current.stackSize;
            int room = limit - have;
            if (room <= 0) {
                continue;
            }
            int put = Math.min(remaining, room);
            ItemStack offered;
            if (empty) {
                offered = key.toStack(put);
                if (checkSlotValidity && !validSlot(slot, offered)) {
                    continue;
                }
            } else {
                offered = current.copy();
                offered.stackSize = have + put;
            }
            if (!canInsertOnFaces(slot, offered, inputFaces) || !acceptsInput(slot, key, put)) {
                continue;
            }
            if (!set(slot, offered)) {
                continue;
            }
            putIn(slot, key);
            accepted += put;
            remaining -= put;
        }
        return accepted;
    }

    @Override
    public int insertIngredientAt(int slot, ItemKey key, int count) {
        if (key == null || count <= 0 || slot < 0) {
            return 0;
        }
        boolean allowed = false;
        for (int at : inputSlots) {
            if (at == slot) {
                allowed = true;
                break;
            }
        }
        if (!allowed) {
            return 0;
        }
        ItemStack current = stack(slot);
        boolean empty = !valid(current);
        if (!empty && !key.matches(current)) {
            return 0;
        }
        int limit = Math.min(slotLimit(slot), maxStack(key));
        if (limit <= 0) {
            return 0;
        }
        int have = empty ? 0 : current.stackSize;
        int put = Math.min(count, limit - have);
        if (put <= 0) {
            return 0;
        }
        ItemStack offered;
        if (empty) {
            offered = key.toStack(put);
            if (checkSlotValidity && !validSlot(slot, offered)) {
                return 0;
            }
        } else {
            offered = current.copy();
            offered.stackSize = have + put;
        }
        if (!canInsertOnFaces(slot, offered, inputFaces) || !acceptsInput(slot, key, put)) {
            return 0;
        }
        if (!set(slot, offered)) {
            return 0;
        }
        putIn(slot, key);
        return put;
    }

    @Override
    public int takeIngredient(ItemKey key, int count) {
        return takeFrom(inputSlots, key, count);
    }

    @Override
    public Map<ItemKey, Integer> inputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        for (int slot : inputSlots) {
            ItemStack stack = stack(slot);
            if (valid(stack) && isContent(slot, stack)) {
                addSlotContent(result, stack);
            }
        }
        return result;
    }

    @Override
    public Map<ItemKey, Integer> storedItemContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        Set<Integer> seen = new java.util.HashSet<Integer>();
        for (int slot : inputSlots) {
            ItemStack stack = stack(slot);
            if (seen.add(Integer.valueOf(slot)) && valid(stack) && isInput(slot, stack)) {
                addSlotContent(result, stack);
            }
        }
        for (int slot : toolSlots) {
            ItemStack stack = stack(slot);
            if (seen.add(Integer.valueOf(slot)) && valid(stack) && isInput(slot, stack)) {
                addSlotContent(result, stack);
            }
        }
        return result;
    }

    private static void addSlotContent(Map<ItemKey, Integer> result, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return;
        }
        Integer current = result.get(key);
        result.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + stack.stackSize));
    }

    @Override
    public boolean hasStoredItemContents() {
        for (int slot : inputSlots) {
            ItemStack stack = stack(slot);
            if (valid(stack) && ItemKey.of(stack) != null) {
                return true;
            }
        }
        for (int slot : toolSlots) {
            ItemStack stack = stack(slot);
            if (valid(stack) && ItemKey.of(stack) != null) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasOutputItemContents() {
        for (int slot : outputSlots) {
            ItemStack stack = stack(slot);
            if (valid(stack) && accessibleFrom(slot, outputFaces)
                && canExtractOnFaces(slot, stack)
                && ItemKey.of(stack) != null) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Map<ItemKey, Integer> outputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        for (int slot : outputSlots) {
            ItemStack stack = stack(slot);
            if (!valid(stack) || !accessibleFrom(slot, outputFaces)
                || !canExtractOnFaces(slot, stack)
                || !isOutput(slot, stack)) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                continue;
            }
            Integer current = result.get(key);
            result.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + stack.stackSize));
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
        for (int slot : outputSlots) {
            if (remaining <= 0) {
                break;
            }
            ItemStack current = stack(slot);
            if (!valid(current) || !key.matches(current)
                || !accessibleFrom(slot, outputFaces)
                || !canExtractOnFaces(slot, current)
                || !isOutput(slot, current)) {
                continue;
            }
            int take = Math.min(remaining, current.stackSize);
            ItemStack taken = decr(slot, take);
            int got = taken == null ? 0 : Math.min(take, Math.max(0, taken.stackSize));
            if (got > 0) {
                removed += got;
                remaining -= got;
            }
        }
        return removed;
    }

    private int takeFrom(int[] slots, ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (int slot : slots) {
            if (remaining <= 0) {
                break;
            }
            ItemStack current = stack(slot);
            if (!valid(current) || !key.matches(current) || !isInput(slot, current)) {
                continue;
            }
            int take = Math.min(remaining, current.stackSize);
            ItemStack taken = decr(slot, take);
            int got = taken == null ? 0 : Math.min(take, Math.max(0, taken.stackSize));
            if (got > 0) {
                removed += got;
                remaining -= got;
            }
        }
        return removed;
    }

    protected IFluidHandler fluidHandler() {
        return host instanceof IFluidHandler ? (IFluidHandler) host : null;
    }

    private int[] fluidFaces(boolean input) {
        int[] configured = input ? fluidInputFaces : fluidOutputFaces;
        if (configured != null) {
            return configured;
        }
        return new int[] { fluidSide.ordinal() };
    }

    @Override
    public boolean acceptsFluids() {
        return fluidHandler() != null && (fluidInputFaces == null || fluidInputFaces.length > 0);
    }

    @Override
    public int countFluid(FluidKey key) {
        if (key == null) {
            return 0;
        }
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return 0;
        }
        int count = 0;
        for (int face : fluidFaces(true)) {
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.getOrientation(face));
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank == null || tank.fluid == null || tank.fluid.getFluid() == null) {
                        continue;
                    }
                    if (tank.fluid.getFluid() == key.getFluid() && sameTag(tank.fluid, key)) {
                        count = Math.max(count, Math.max(0, tank.fluid.amount));
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return count;
    }

    @Override
    public boolean hasInputFluidContents() {
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return false;
        }
        for (int face : fluidFaces(true)) {
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.getOrientation(face));
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank != null && tank.fluid != null && tank.fluid.getFluid() != null && tank.fluid.amount > 0) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return false;
    }

    @Override
    public Map<FluidKey, Integer> inputFluids() {
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return result;
        }
        for (int face : fluidFaces(true)) {
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.getOrientation(face));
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
    public int insertFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0 || fluidInputFaces != null && fluidInputFaces.length == 0) {
            return 0;
        }
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return 0;
        }
        int remaining = amount;
        int accepted = 0;
        for (int face : fluidFaces(true)) {
            if (remaining <= 0) {
                break;
            }
            try {
                int got = handler.fill(ForgeDirection.getOrientation(face), fluidStack(key, remaining), true);
                int took = Math.max(0, Math.min(remaining, got));
                accepted += took;
                remaining -= took;
            } catch (Throwable ignored) {
                // try the next face
            }
        }
        return Math.min(amount, accepted);
    }

    @Override
    public int takeFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return 0;
        }
        int remaining = amount;
        int removed = 0;
        for (int face : fluidFaces(true)) {
            if (remaining <= 0) {
                break;
            }
            try {
                FluidStack drained = handler
                    .drain(ForgeDirection.getOrientation(face), fluidStack(key, remaining), true);
                if (drained != null) {
                    int took = Math.max(0, Math.min(remaining, drained.amount));
                    removed += took;
                    remaining -= took;
                }
            } catch (Throwable ignored) {
                // try the next face
            }
        }
        return Math.min(amount, removed);
    }

    @Override
    public boolean hasOutputFluidContents() {
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return false;
        }
        for (int face : fluidFaces(false)) {
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.getOrientation(face));
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank != null && tank.fluid != null && tank.fluid.getFluid() != null && tank.fluid.amount > 0) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return false;
    }

    @Override
    public Map<FluidKey, Integer> outputFluids() {
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return result;
        }
        for (int face : fluidFaces(false)) {
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.getOrientation(face));
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank == null || tank.fluid == null || tank.fluid.getFluid() == null || tank.fluid.amount <= 0) {
                        continue;
                    }
                    FluidKey key = FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
                    if (key != null) {
                        result.put(key, Integer.valueOf(tank.fluid.amount));
                    }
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
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return 0;
        }
        int remaining = amount;
        int removed = 0;
        for (int face : fluidFaces(false)) {
            if (remaining <= 0) {
                break;
            }
            try {
                FluidStack drained = handler
                    .drain(ForgeDirection.getOrientation(face), fluidStack(key, remaining), true);
                if (drained != null) {
                    int took = Math.max(0, Math.min(remaining, drained.amount));
                    removed += took;
                    remaining -= took;
                }
            } catch (Throwable ignored) {
                // try the next face
            }
        }
        return Math.min(amount, removed);
    }

    @Override
    public boolean hasFuelSlot() {
        return fuelSlot >= 0 && fuelSlot < inventory.getSizeInventory();
    }

    @Override
    public int countFuelItems() {
        if (!hasFuelSlot()) {
            return 0;
        }
        ItemStack current = stack(fuelSlot);
        return valid(current) ? current.stackSize : 0;
    }

    @Override
    public boolean acceptsFuelItem(ItemKey key) {
        if (key == null || !hasFuelSlot()) {
            return false;
        }
        ItemStack current = stack(fuelSlot);
        if (valid(current) && !key.matches(current)) {
            return false;
        }
        ItemStack offered = key.toStack(1);
        if (checkSlotValidity && !validSlot(fuelSlot, offered)) {
            return false;
        }
        if (fuelFaces != null) {
            if (fuelFaces.length == 0) {
                return false;
            }
            if (sidedInventory != null && !canInsertOnFaces(fuelSlot, offered, fuelFaces)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack takeEmptyFuel(ItemKey fuel) {
        if (fuel == null || !hasFuelSlot()) {
            return null;
        }
        ItemStack current = stack(fuelSlot);
        ItemStack full = fuel.toStack(1);
        if (!valid(current) || !full.getItem()
            .hasContainerItem(full)) {
            return null;
        }
        ItemStack empty = full.getItem()
            .getContainerItem(full);
        if (empty == null || fuel.matches(current) || !empty.isItemEqual(current)) {
            return null;
        }
        ItemStack taken = current.copy();
        return set(fuelSlot, null) ? taken : null;
    }

    @Override
    public void dropFuel(ItemStack stack) {
        if (inventory instanceof TileEntity && ((TileEntity) inventory).getWorldObj() != null) {
            TileEntity tile = (TileEntity) inventory;
            tile.getWorldObj()
                .spawnEntityInWorld(
                    new EntityItem(
                        tile.getWorldObj(),
                        tile.xCoord + 0.5D,
                        tile.yCoord + 1.2D,
                        tile.zCoord + 0.5D,
                        stack));
        }
    }

    @Override
    public int insertFuelItem(ItemKey key, int count) {
        if (key == null || count <= 0 || !acceptsFuelItem(key)) {
            return 0;
        }
        ItemStack current = stack(fuelSlot);
        boolean empty = !valid(current);
        int limit = Math.min(slotLimit(fuelSlot), maxStack(key));
        int have = empty ? 0 : current.stackSize;
        int room = limit - have;
        if (room <= 0) {
            return 0;
        }
        int put = Math.min(count, room);
        ItemStack offered = empty ? key.toStack(put) : current.copy();
        if (!empty) {
            offered.stackSize = have + put;
        }
        if (fuelFaces != null && sidedInventory != null && !canInsertOnFaces(fuelSlot, offered, fuelFaces)) {
            return 0;
        }
        if (!set(fuelSlot, offered)) {
            return 0;
        }
        return put;
    }

    protected FluidStack fluidStack(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return null;
        }
        return FluidStacks.create(key, amount);
    }

    private static boolean sameTag(FluidStack stack, FluidKey key) {
        if (key.getTag() == null) {
            return stack.tag == null;
        }
        return key.getTag()
            .equals(stack.tag);
    }

    @Override
    public Object machineObject() {
        return host;
    }

    @Override
    public Object owner() {
        return MachineClaims.owner(host);
    }

    @Override
    public Object sharedClaim() {
        return host;
    }

    @Override
    public boolean claim(Object owner) {
        return MachineClaims.claim(host, owner);
    }

    @Override
    public void release(Object owner) {
        MachineClaims.release(host, owner);
    }

    protected ItemStack stack(int slot) {
        if (slot < 0 || slot >= inventory.getSizeInventory()) {
            return null;
        }
        try {
            return inventory.getStackInSlot(slot);
        } catch (Throwable ignored) {
            return null;
        }
    }

    protected boolean set(int slot, ItemStack stack) {
        if (slot < 0 || slot >= inventory.getSizeInventory()) {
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

    protected ItemStack decr(int slot, int amount) {
        if (slot < 0 || slot >= inventory.getSizeInventory() || amount <= 0) {
            return null;
        }
        try {
            ItemStack taken = inventory.decrStackSize(slot, amount);
            inventory.markDirty();
            return taken;
        } catch (Throwable ignored) {
            ItemStack current = stack(slot);
            if (!valid(current)) {
                return null;
            }
            int take = Math.min(amount, current.stackSize);
            ItemStack removed = current.copy();
            removed.stackSize = take;
            int left = current.stackSize - take;
            if (left <= 0) {
                set(slot, null);
            } else {
                ItemStack remainder = current.copy();
                remainder.stackSize = left;
                set(slot, remainder);
            }
            return removed;
        }
    }

    protected int slotLimit(int slot) {
        try {
            int limit = inventory.getInventoryStackLimit();
            return limit > 0 ? Math.min(limit, 64) : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    protected boolean validSlot(int slot, ItemStack stack) {
        try {
            return inventory.isItemValidForSlot(slot, stack);
        } catch (Throwable ignored) {
            return true;
        }
    }

    protected static boolean valid(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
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

    /** Reads a machine's optional {@code sccHeldTools()} from any tile entity by reflection. */
    public static ToolsCheck reflectionHeldTools(final Object tile) {
        if (tile == null) {
            return null;
        }
        Method method = heldToolsMethod(tile.getClass());
        if (method == null) {
            return null;
        }
        return new ToolsCheck() {

            @Override
            public List<ItemKey> heldTools() {
                try {
                    Object value = method.invoke(tile);
                    List<ItemKey> keys = new ArrayList<ItemKey>();
                    if (value instanceof Iterable) {
                        for (Object each : (Iterable<?>) value) {
                            if (each instanceof ItemStack) {
                                ItemKey key = ItemKey.of((ItemStack) each);
                                if (key != null) {
                                    keys.add(key);
                                }
                            }
                        }
                    } else if (value instanceof ItemStack[]) {
                        for (ItemStack each : (ItemStack[]) value) {
                            ItemKey key = ItemKey.of(each);
                            if (key != null) {
                                keys.add(key);
                            }
                        }
                    }
                    return keys;
                } catch (Throwable ignored) {
                    return null;
                }
            }
        };
    }

    private static Method heldToolsMethod(Class<?> type) {
        Method cached = HELD_TOOL_METHODS.get(type);
        if (cached == NONE) {
            return null;
        }
        if (cached != null) {
            return cached;
        }
        Method found = null;
        for (String name : new String[] { "sccHeldTools", "sccHeldTools" }) {
            try {
                Method method = type.getMethod(name);
                if (method.getParameterTypes().length == 0) {
                    method.setAccessible(true);
                    found = method;
                    break;
                }
            } catch (Throwable ignored) {
                // not provided
            }
        }
        HELD_TOOL_METHODS.put(type, found == null ? NONE : found);
        return found;
    }
}
