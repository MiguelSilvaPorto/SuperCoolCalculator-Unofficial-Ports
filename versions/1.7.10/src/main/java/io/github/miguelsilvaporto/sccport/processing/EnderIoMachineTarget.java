/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Safe EnderIO machine adapters: Alloy Smelter (3 input slots, output slot 3) and SAG Mill
 * (input slot 0, output slots 2..5; the grinding ball slot 1 is left untouched). Unsupported
 * EnderIO machines are never handed to the generic inventory fallback.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;

import net.minecraft.inventory.IInventory;

/** Inventory target for EnderIO Alloy Smelter and SAG Mill, using reflection only. */
public final class EnderIoMachineTarget extends InventoryMachineTarget {

    private static final String ALLOY_TILE = "crazypants.enderio.machine.alloy.TileAlloySmelter";
    private static final String CRUSHER_TILE = "crazypants.enderio.machine.crusher.TileCrusher";
    private static final String VAT_TILE = "crazypants.enderio.machine.vat.TileVat";

    private final Method isActiveMethod;
    private final Method currentTaskMethod;
    private final Method modeMethod;

    EnderIoMachineTarget(final Object tile, String id, String machineType, IInventory inventory, int[] inputs,
        int[] outputs, Method isActiveMethod, Method currentTaskMethod, Method modeMethod) {
        super(tile, id, machineType, inventory, inputs, new int[0], outputs);
        this.isActiveMethod = isActiveMethod;
        this.currentTaskMethod = currentTaskMethod;
        this.modeMethod = modeMethod;
        strictSlots(false);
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
     * Returns the safe target for an EnderIO Alloy Smelter or SAG Mill, or null for every other
     * EnderIO machine (including Vat, Enchanter, Slice'N'Splice and Soul Binder).
     */
    public static EnderIoMachineTarget wrap(Object tile, String id) {
        if (!(tile instanceof IInventory)) {
            return null;
        }
        String kind = tileKind(tile.getClass());
        if (kind == null) {
            return null;
        }
        if (ALLOY_TILE.equals(kind)) {
            return new EnderIoMachineTarget(
                tile,
                id,
                EnderIoRecipeReader.ALLOY_SMELTER,
                (IInventory) tile,
                new int[] { 0, 1, 2 },
                new int[] { 3 },
                method(tile.getClass(), "isActive"),
                method(tile.getClass(), "getCurrentTask"),
                method(tile.getClass(), "getMode"));
        }
        if (CRUSHER_TILE.equals(kind)) {
            return new EnderIoMachineTarget(
                tile,
                id,
                EnderIoRecipeReader.SAG_MILL,
                (IInventory) tile,
                new int[] { 0 },
                new int[] { 2, 3, 4, 5 },
                method(tile.getClass(), "isActive"),
                method(tile.getClass(), "getCurrentTask"),
                null);
        }
        return null;
    }

    private static String tileKind(Class<?> type) {
        Class<?> current = type;
        while (current != null) {
            String name = current.getName();
            if (ALLOY_TILE.equals(name) || CRUSHER_TILE.equals(name) || VAT_TILE.equals(name)) {
                return name;
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private boolean working() {
        if (currentTaskMethod != null) {
            try {
                if (currentTaskMethod.invoke(host) != null) {
                    return true;
                }
            } catch (Throwable ignored) {
                // fall through to isActive
            }
        }
        if (isActiveMethod != null) {
            try {
                return Boolean.TRUE.equals(isActiveMethod.invoke(host));
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (machineType == null || EnderIoRecipeReader.SAG_MILL.equals(machineType) || modeMethod == null) {
            return null;
        }
        try {
            Object mode = modeMethod.invoke(host);
            if (mode != null && "FURNACE".equals(String.valueOf(mode))) {
                return io.github.miguelsilvaporto.sccport.lang.Localized.key("scc_processing.refusal.enderio_mode");
            }
        } catch (Throwable ignored) {
            // no mode information
        }
        return null;
    }

    private static Method method(Class<?> type, String name) {
        try {
            Method found = type.getMethod(name);
            if (found.getParameterTypes().length == 0) {
                found.setAccessible(true);
                return found;
            }
        } catch (Throwable ignored) {
            // optional method
        }
        return null;
    }
}
