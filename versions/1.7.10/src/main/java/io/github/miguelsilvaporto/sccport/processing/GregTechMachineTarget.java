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

import net.minecraft.inventory.IInventory;

/** {@link MachineTarget} for a GregTech single block machine (Extruder, Forming Press, ...). */
public final class GregTechMachineTarget extends InventoryMachineTarget {

    private final Field progressTime;
    private final Field maxProgressTime;
    private final Field outputBlocked;
    private final Object metaObject;

    private GregTechMachineTarget(Object tile, String id, String machineType, IInventory inventory, int[] inputs,
        int[] tools, int[] outputs, Object meta) {
        super(tile, id, machineType, inventory, inputs, tools, outputs);
        this.metaObject = meta;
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

    private boolean working() {
        return read(progressTime) > 0 || read(maxProgressTime) > 0 || read(outputBlocked) > 0;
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
        int[] tools = new int[] { special, circuit };
        if (!validSlots(size, inputs) || !validSlots(size, outputs) || !validSlots(size, tools)) {
            return null;
        }
        String type = GregTechRecipes.machineType(map);
        if (type.isEmpty()) {
            return null;
        }
        return new GregTechMachineTarget(tile, id, type, inventory, inputs, tools, outputs, meta);
    }

    private static boolean validSlots(int size, int[] slots) {
        for (int slot : slots) {
            if (slot < 0 || slot >= size) {
                return false;
            }
        }
        return true;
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
