/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GregTech single block machine slots (5 helper slots, input slots from 5, output slots after,
 * special slot 3 for shapes/moulds and circuit slot 4). Adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX) docs/research/machine-crafting.md and GT5U MTEBasicMachine.
 * Uses reflection so GregTech stays optional at compile time.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** {@link MachineTarget} for a GregTech single block machine (Extruder, Forming Press, ...). */
public final class GregTechMachineTarget extends InventoryMachineTarget {

    private final Field progressTime;
    private final Field maxProgressTime;
    private final Field outputBlocked;
    private final Object metaObject;
    private final Object mapObject;
    private final int specialSlot;
    private final int circuitSlot;
    private final boolean selectableCircuit;
    private final Method inputTankGetter;
    private final Method inputTankSetter;
    private final Method inputFillMethod;
    private final Method outputTankGetter;
    private final Method outputTankSetter;

    private GregTechMachineTarget(Object tile, String id, String machineType, IInventory inventory, int[] inputs,
        int[] tools, int[] outputs, Object meta, Object map, int specialSlot, int circuitSlot,
        boolean selectableCircuit) {
        super(tile, id, machineType, inventory, inputs, tools, outputs);
        this.metaObject = meta;
        this.mapObject = map;
        this.specialSlot = specialSlot;
        this.circuitSlot = circuitSlot;
        this.selectableCircuit = selectableCircuit;
        this.inputTankGetter = findMethod(meta, "getFillableStack");
        this.inputTankSetter = findMethod(meta, "setFillableStack", FluidStack.class);
        this.inputFillMethod = findMethod(meta, "fill", FluidStack.class, Boolean.TYPE);
        this.outputTankGetter = findMethod(meta, "getDrainableStack");
        this.outputTankSetter = findMethod(meta, "setDrainableStack", FluidStack.class);
        strictSlots(false);
        progressTime = findField(meta, "mProgresstime");
        maxProgressTime = findField(meta, "mMaxProgresstime");
        outputBlocked = findField(meta, "mOutputBlocked");
        busy(new BusyCheck() {

            @Override
            public boolean busy() {
                return working();
            }
        });
        running(new RunningCheck() {

            @Override
            public boolean running() {
                return working();
            }
        });
    }

    /**
     * mOutputBlocked is no work: MTEBasicMachine counts it up from the moment checkRecipe or canOutput finds no
     * room for the next result until the output is empty (onPostTick), and starts nothing meanwhile.
     */
    private boolean working() {
        return read(progressTime) > 0 || read(maxProgressTime) > 0;
    }

    private int read(Field field) {
        if (field == null) {
            return 0;
        }
        try {
            return field.getInt(metaObject);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @Override
    public long voltage() {
        try {
            long value = EuMachine.Reflective.wrap(host)
                .maxVoltage();
            return value > 0L ? value : 32L;
        } catch (Throwable ignored) {
            return 32L;
        }
    }

    @Override
    public boolean powered() {
        try {
            EuMachine machine = EuMachine.Reflective.wrap(host);
            long capacity = machine.capacityEu();
            if (capacity <= 0L) {
                return true;
            }
            return machine.storedEu() > 0L;
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** Returns null when the tile entity is not a recipe-driven GregTech single block machine. */
    public static GregTechMachineTarget wrap(Object tile, String id) {
        if (tile == null) {
            return null;
        }
        Object meta = GregTechRecipes.invoke(tile, "getMetaTileEntity");
        if (!(meta instanceof IInventory)) {
            return null;
        }
        Object map = GregTechRecipes.invoke(meta, "getRecipeMap");
        if (map == null) {
            map = GregTechRecipes.field(meta, "mRecipes");
        }
        if (map == null) {
            return null;
        }
        int inputStart = invokeInt(meta, "getInputSlot", -1);
        int outputStart = invokeInt(meta, "getOutputSlot", -1);
        int inputCount = GregTechRecipes.intField(meta, "mInputSlotCount", -1);
        Object outputItems = GregTechRecipes.field(meta, "mOutputItems");
        int outputCount = outputItems != null && outputItems.getClass()
            .isArray() ? Array.getLength(outputItems) : 0;
        if (inputStart < 0 || outputStart < 0 || inputCount <= 0 || outputCount <= 0) {
            return null;
        }
        int special = invokeInt(meta, "getSpecialSlotIndex", 3);
        int circuit = invokeInt(meta, "getCircuitSlot", 4);
        boolean allowSelectCircuit = invokeBoolean(meta, "allowSelectCircuit", false);
        IInventory inventory = (IInventory) meta;
        int size;
        try {
            size = inventory.getSizeInventory();
        } catch (Throwable ignored) {
            return null;
        }
        int[] inputs = new int[inputCount];
        for (int i = 0; i < inputCount; i++) {
            inputs[i] = inputStart + i;
        }
        int[] outputs = new int[outputCount];
        for (int i = 0; i < outputCount; i++) {
            outputs[i] = outputStart + i;
        }
        if (!validSlots(size, inputs) || !validSlots(size, outputs)) {
            return null;
        }
        if (special >= 0 && (special >= size || contains(inputs, special) || contains(outputs, special))) {
            special = -1;
        }
        boolean selectable = allowSelectCircuit && circuit >= 0
            && circuit < size
            && circuit != special
            && !contains(inputs, circuit)
            && !contains(outputs, circuit);
        if (!selectable) {
            circuit = -1;
        }
        int[] tools = inputs.clone();
        String type = GregTechRecipes.machineType(map);
        if (type.isEmpty()) {
            return null;
        }
        return new GregTechMachineTarget(
            tile,
            id,
            type,
            inventory,
            inputs,
            tools,
            outputs,
            meta,
            map,
            special,
            circuit,
            selectable);
    }

    private static boolean contains(int[] slots, int slot) {
        for (int value : slots) {
            if (value == slot) {
                return true;
            }
        }
        return false;
    }

    private static boolean invokeBoolean(Object target, String name, boolean fallback) {
        try {
            Method method = target.getClass()
                .getMethod(name);
            if (method.getParameterTypes().length != 0) {
                return fallback;
            }
            method.setAccessible(true);
            Object value = method.invoke(target);
            return value instanceof Boolean ? ((Boolean) value).booleanValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static boolean validSlots(int size, int[] slots) {
        for (int slot : slots) {
            if (slot < 0 || slot >= size) {
                return false;
            }
        }
        return true;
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
    public boolean acceptsFluids() {
        return inputTankGetter != null && (inputFillMethod != null || inputTankSetter != null);
    }

    @Override
    public Map<FluidKey, Integer> inputFluids() {
        FluidStack stack = callGetter(inputTankGetter);
        if (stack == null || stack.getFluid() == null || stack.amount <= 0) {
            return Collections.emptyMap();
        }
        FluidKey key = FluidKey.of(stack.getFluid(), stack.tag);
        if (key == null) {
            return Collections.emptyMap();
        }
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        result.put(key, Integer.valueOf(stack.amount));
        return result;
    }

    @Override
    public int countFluid(FluidKey key) {
        if (key == null) {
            return 0;
        }
        FluidStack stack = callGetter(inputTankGetter);
        if (stack == null || stack.getFluid() == null || stack.amount <= 0) {
            return 0;
        }
        if (stack.getFluid() != key.getFluid()) {
            return 0;
        }
        FluidKey current = FluidKey.of(stack.getFluid(), stack.tag);
        return key.equals(current) ? stack.amount : 0;
    }

    @Override
    public int insertFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0 || !acceptsFluids()) {
            return 0;
        }
        if (inputFillMethod != null) {
            try {
                Object filled = inputFillMethod.invoke(metaObject, FluidStacks.create(key, amount), Boolean.TRUE);
                if (filled instanceof Number) {
                    return Math.max(0, Math.min(amount, ((Number) filled).intValue()));
                }
            } catch (Throwable ignored) {
                return 0;
            }
        }
        FluidStack current = callGetter(inputTankGetter);
        if (current != null && current.getFluid() != null) {
            FluidKey existing = FluidKey.of(current.getFluid(), current.tag);
            if (!key.equals(existing)) {
                return 0;
            }
        }
        int have = current == null ? 0 : Math.max(0, current.amount);
        if (!callSetter(inputTankSetter, FluidStacks.create(key, (long) have + amount))) {
            return 0;
        }
        return amount;
    }

    @Override
    public int takeFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0 || inputTankGetter == null || inputTankSetter == null) {
            return 0;
        }
        FluidStack current = callGetter(inputTankGetter);
        if (current == null || current.getFluid() == null || current.amount <= 0) {
            return 0;
        }
        FluidKey existing = FluidKey.of(current.getFluid(), current.tag);
        if (!key.equals(existing)) {
            return 0;
        }
        int take = Math.min(amount, current.amount);
        int left = current.amount - take;
        FluidStack replacement = left > 0 ? FluidStacks.create(key, left) : null;
        return callSetter(inputTankSetter, replacement) ? take : 0;
    }

    @Override
    public Map<FluidKey, Integer> outputFluids() {
        FluidStack stack = callGetter(outputTankGetter);
        if (stack == null || stack.getFluid() == null || stack.amount <= 0) {
            return Collections.emptyMap();
        }
        FluidKey key = FluidKey.of(stack.getFluid(), stack.tag);
        if (key == null) {
            return Collections.emptyMap();
        }
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        result.put(key, Integer.valueOf(stack.amount));
        return result;
    }

    @Override
    public int takeOutputFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0 || outputTankGetter == null || outputTankSetter == null) {
            return 0;
        }
        FluidStack current = callGetter(outputTankGetter);
        if (current == null || current.getFluid() == null || current.amount <= 0) {
            return 0;
        }
        FluidKey existing = FluidKey.of(current.getFluid(), current.tag);
        if (!key.equals(existing)) {
            return 0;
        }
        int take = Math.min(amount, current.amount);
        int left = current.amount - take;
        FluidStack replacement = left > 0 ? FluidStacks.create(key, left) : null;
        return callSetter(outputTankSetter, replacement) ? take : 0;
    }

    private FluidStack callGetter(Method method) {
        if (method == null) {
            return null;
        }
        try {
            Object value = method.invoke(metaObject);
            return value instanceof FluidStack ? (FluidStack) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean callSetter(Method method, FluidStack stack) {
        if (method == null) {
            return false;
        }
        try {
            method.invoke(metaObject, stack);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Method findMethod(Object target, String name, Class<?>... parameterTypes) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass()
                .getMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public Map<ItemKey, Integer> storedItemContents() {
        // For GT single blocks inputSlots and toolSlots are the same input range; inputContents
        // already walks it once, so do not add heldTools a second time.
        return inputContents();
    }

    @Override
    public int progress() {
        return Math.max(0, read(progressTime));
    }

    @Override
    public int maxProgress() {
        return Math.max(0, read(maxProgressTime));
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        if (read(outputBlocked) > 0) {
            return "GregTech machine output is full";
        }
        if (recipe != null && recipe.gtEut() > 0) {
            long max = maxPower();
            if (max > 0 && recipe.gtEut() > max) {
                return "Recipe needs more voltage than this GregTech machine";
            }
        }
        int max = read(maxProgressTime);
        if (max > 0 && read(progressTime) <= 0) {
            return storedEnergy() == 0 ? "GregTech machine has no power" : "GregTech machine is waiting for power";
        }
        if (max > 0 && storedEnergy() == 0) {
            return "GregTech machine has no power";
        }
        return null;
    }

    private long storedEnergy() {
        Object base = GregTechRecipes.invoke(metaObject, "getBaseMetaTileEntity");
        long value = methodLong(base, "getStoredEU");
        if (value < 0) {
            value = methodLong(base, "getEUVar");
        }
        if (value < 0) {
            value = methodLong(base, "getEnergyStored");
        }
        if (value < 0) {
            value = methodLong(metaObject, "getStoredEU");
        }
        if (value < 0) {
            Object stored = GregTechRecipes.field(metaObject, "storedEu");
            if (!(stored instanceof Number)) {
                stored = GregTechRecipes.field(metaObject, "mEUStore");
            }
            if (stored instanceof Number) {
                value = ((Number) stored).longValue();
            }
        }
        return value;
    }

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (recipe == null) {
            return "No recipe";
        }
        boolean ghost = selectableCircuit() && recipe.circuitGhostable() && acceptsGhostCircuit(recipe.circuit());
        return GregTechValidation.validate(mapObject, recipe, queryVoltage(), maxPower(), ghost, !hasSpecialSlot());
    }

    @Override
    public boolean selectableCircuit() {
        return selectableCircuit && circuitSlot >= 0 && circuitSlot < inventorySize();
    }

    @Override
    public ItemKey selectedCircuit() {
        if (!selectableCircuit()) {
            return null;
        }
        ItemStack stack = stack(circuitSlot);
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        return ItemKey.of(stack);
    }

    @Override
    public boolean acceptsGhostCircuit(ItemKey key) {
        return selectableCircuit() && key != null && GregTechRecipes.isGhostCircuitKey(key);
    }

    @Override
    public boolean selectGhostCircuit(ItemKey key) {
        if (!selectableCircuit()) {
            return false;
        }
        if (key == null) {
            return set(circuitSlot, null);
        }
        if (!acceptsGhostCircuit(key)) {
            return false;
        }
        ItemStack stack = key.toStack(0);
        return set(circuitSlot, stack);
    }

    @Override
    public boolean hasSpecialSlot() {
        return specialSlot >= 0 && specialSlot < inventorySize();
    }

    @Override
    public java.util.List<ItemKey> plannerTools() {
        java.util.List<ItemKey> tools = new java.util.ArrayList<ItemKey>(super.heldTools());
        ItemKey special = specialSlotItem();
        if (special != null && !tools.contains(special)) {
            tools.add(special);
        }
        return tools;
    }

    @Override
    public ItemKey specialSlotItem() {
        if (!hasSpecialSlot()) {
            return null;
        }
        ItemStack stack = stack(specialSlot);
        if (!valid(stack)) {
            return null;
        }
        return ItemKey.of(stack);
    }

    @Override
    public int insertSpecialItem(ItemKey key, int count) {
        if (!hasSpecialSlot() || key == null || count <= 0) {
            return 0;
        }
        ItemStack current = stack(specialSlot);
        int have = 0;
        if (valid(current)) {
            if (!key.matches(current)) {
                return 0;
            }
            have = current.stackSize;
        }
        int limit = Math.min(
            slotLimit(specialSlot),
            key.toStack(1)
                .getMaxStackSize());
        int put = Math.min(count, limit - have);
        if (put <= 0) {
            return 0;
        }
        return set(specialSlot, key.toStack(have + put)) ? put : 0;
    }

    @Override
    public int takeSpecialItem(ItemKey key, int count) {
        if (!hasSpecialSlot() || key == null || count <= 0) {
            return 0;
        }
        ItemStack current = stack(specialSlot);
        if (!valid(current) || !key.matches(current)) {
            return 0;
        }
        int take = Math.min(count, current.stackSize);
        if (take <= 0) {
            return 0;
        }
        if (take >= current.stackSize) {
            return set(specialSlot, null) ? take : 0;
        }
        ItemStack rest = current.copy();
        rest.stackSize -= take;
        return set(specialSlot, rest) ? take : 0;
    }

    private int inventorySize() {
        try {
            return inventory.getSizeInventory();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private long queryVoltage() {
        long value = methodLong(metaObject, "getValidationVoltage");
        if (value > 0) {
            return value;
        }
        value = methodLong(metaObject, "maxEUInput");
        if (value > 0) {
            return value;
        }
        value = methodLong(metaObject, "getMaxInputVoltage");
        if (value > 0) {
            return value;
        }
        value = methodLong(metaObject, "getInputVoltage");
        if (value > 0) {
            return value;
        }
        Object base = GregTechRecipes.invoke(metaObject, "getBaseMetaTileEntity");
        value = methodLong(base, "getInputVoltage");
        if (value > 0) {
            return value;
        }
        int tier = GregTechRecipes.intField(metaObject, "mTier", Integer.MIN_VALUE);
        if (tier >= 0) {
            try {
                Class<?> values = Class.forName("gregtech.api.enums.GTValues");
                Object volts = values.getField("V")
                    .get(null);
                if (volts instanceof long[] && tier < ((long[]) volts).length) {
                    long voltage = ((long[]) volts)[tier];
                    if (voltage > 0) {
                        return voltage;
                    }
                }
            } catch (Throwable ignored) {
                // optional GT tier table
            }
        }
        return -1;
    }

    private long maxPower() {
        long voltage = queryVoltage();
        if (voltage <= 0) {
            return -1;
        }
        int amps = 1;
        try {
            Object value = GregTechRecipes.invoke(mapObject, "getAmperage");
            if (value instanceof Number) {
                amps = Math.max(1, ((Number) value).intValue());
            }
        } catch (Throwable ignored) {
            // single amp maps are the norm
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
            Method method = target.getClass()
                .getMethod(name);
            if (method.getParameterTypes().length != 0) {
                return -1;
            }
            method.setAccessible(true);
            Object value = method.invoke(target);
            if (value instanceof Number) {
                return ((Number) value).longValue();
            }
            return -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static int invokeInt(Object target, String name, int fallback) {
        try {
            Method method = target.getClass()
                .getMethod(name);
            if (method.getParameterTypes().length != 0) {
                return fallback;
            }
            method.setAccessible(true);
            Object value = method.invoke(target);
            return value instanceof Number ? ((Number) value).intValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static Field findField(Object target, String name) {
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }
}
