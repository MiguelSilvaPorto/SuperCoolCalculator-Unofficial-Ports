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
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.inventory.IInventory;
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
    protected final IInventory inventory;
    protected final int[] inputSlots;
    protected final int[] toolSlots;
    protected final int[] outputSlots;
    protected boolean checkSlotValidity = true;
    private BusyCheck busyCheck;
    private RunningCheck runningCheck;
    private ToolsCheck toolsCheck;
    protected final ForgeDirection fluidSide;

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

    protected IInventory inventory() {
        return inventory;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String machineType() {
        return machineType;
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
            if (valid(stack) && key.matches(stack)) {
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
            if (!set(slot, offered)) {
                continue;
            }
            accepted += put;
            remaining -= put;
        }
        return accepted;
    }

    @Override
    public int takeIngredient(ItemKey key, int count) {
        return takeFrom(inputSlots, key, count);
    }

    @Override
    public Map<ItemKey, Integer> outputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        for (int slot : outputSlots) {
            ItemStack stack = stack(slot);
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
        return result;
    }

    @Override
    public int takeOutput(ItemKey key, int count) {
        return takeFrom(outputSlots, key, count);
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

    protected IFluidHandler fluidHandler() {
        return host instanceof IFluidHandler ? (IFluidHandler) host : null;
    }

    @Override
    public boolean acceptsFluids() {
        return fluidHandler() != null;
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
        try {
            FluidTankInfo[] tanks = handler.getTankInfo(fluidSide);
            if (tanks == null) {
                return 0;
            }
            int count = 0;
            for (FluidTankInfo tank : tanks) {
                if (tank == null || tank.fluid == null || tank.fluid.getFluid() == null) {
                    continue;
                }
                if (tank.fluid.getFluid() == key.getFluid()
                    && sameTag(tank.fluid, key)) {
                    count += Math.max(0, tank.fluid.amount);
                }
            }
            return count;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @Override
    public int insertFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        IFluidHandler handler = fluidHandler();
        if (handler == null) {
            return 0;
        }
        try {
            int accepted = handler.fill(fluidSide, key.toFluidStack(amount), true);
            return Math.max(0, Math.min(amount, accepted));
        } catch (Throwable ignored) {
            return 0;
        }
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
        try {
            FluidStack drained = handler.drain(fluidSide, key.toFluidStack(amount), true);
            return drained == null ? 0 : Math.max(0, Math.min(amount, drained.amount));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static boolean sameTag(FluidStack stack, FluidKey key) {
        if (key.getTag() == null) {
            return stack.tag == null;
        }
        return key.getTag()
            .equals(stack.tag);
    }

    @Override
    public Object owner() {
        return MachineClaims.owner(host);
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
