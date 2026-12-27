/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Railcraft Coke Oven and Blast Furnace targets. Both are multiblocks that only accept work
 * while formed and only on the master block; their inventory methods redirect to the master
 * anyway, but the target refuses to act unless this tile is the formed master. Input/output
 * slots are the machine's fixed slots (container slots 2/3 of the coke oven stay untouched).
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;

import net.minecraft.inventory.IInventory;

import io.github.miguelsilvaporto.sccport.lang.Localized;

/** Machine target for the formed master block of a Railcraft Coke Oven or Blast Furnace. */
public final class RailcraftMachineTarget extends InventoryMachineTarget {

    private static final String COKE_TILE = "mods.railcraft.common.blocks.machine.alpha.TileCokeOven";
    private static final String BLAST_TILE = "mods.railcraft.common.blocks.machine.alpha.TileBlastFurnace";

    private final Method structureValidMethod;
    private final Method masterMethod;
    private final Method cookingMethod;
    private final Method cookTimeMethod;

    private RailcraftMachineTarget(final Object tile, String id, String machineType, IInventory inventory, int[] inputs,
        int[] outputs, int fuelSlot, Method structureValidMethod, Method masterMethod, Method cookingMethod,
        Method cookTimeMethod) {
        super(tile, id, machineType, inventory, inputs, new int[0], outputs);
        this.structureValidMethod = structureValidMethod;
        this.masterMethod = masterMethod;
        this.cookingMethod = cookingMethod;
        this.cookTimeMethod = cookTimeMethod;
        strictSlots(true);
        if (fuelSlot >= 0) {
            fuelSlot(fuelSlot);
        }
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

    public static RailcraftMachineTarget wrap(Object tile, String id) {
        if (!(tile instanceof IInventory)) {
            return null;
        }
        String kind = tileKind(tile.getClass());
        if (COKE_TILE.equals(kind)) {
            return new RailcraftMachineTarget(
                tile,
                id,
                RailcraftRecipeReader.COKE_OVEN,
                (IInventory) tile,
                new int[] { 0 },
                new int[] { 1 },
                -1,
                method(tile.getClass(), "isStructureValid"),
                method(tile.getClass(), "isMaster"),
                method(tile.getClass(), "isCooking"),
                method(tile.getClass(), "getCookTime"));
        }
        if (BLAST_TILE.equals(kind)) {
            return new RailcraftMachineTarget(
                tile,
                id,
                RailcraftRecipeReader.BLAST_FURNACE,
                (IInventory) tile,
                new int[] { 0 },
                new int[] { 2 },
                1,
                method(tile.getClass(), "isStructureValid"),
                method(tile.getClass(), "isMaster"),
                method(tile.getClass(), "isCooking"),
                method(tile.getClass(), "getCookTime"));
        }
        return null;
    }

    private static String tileKind(Class<?> type) {
        Class<?> current = type;
        while (current != null) {
            String name = current.getName();
            if (COKE_TILE.equals(name) || BLAST_TILE.equals(name)) {
                return name;
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private boolean formedMaster() {
        if (structureValidMethod == null || masterMethod == null) {
            return false;
        }
        try {
            Object valid = structureValidMethod.invoke(host);
            Object master = masterMethod.invoke(host);
            return Boolean.TRUE.equals(valid) && Boolean.TRUE.equals(master);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean available() {
        return super.available() && formedMaster();
    }

    private boolean working() {
        if (cookingMethod != null) {
            try {
                Object value = cookingMethod.invoke(host);
                if (value instanceof Boolean && ((Boolean) value).booleanValue()) {
                    return true;
                }
            } catch (Throwable ignored) {
                // fall through to cook time
            }
        }
        if (cookTimeMethod != null) {
            try {
                Object value = cookTimeMethod.invoke(host);
                return value instanceof Number && ((Number) value).intValue() > 0;
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (!formedMaster()) {
            return Localized.key("scc_processing.refusal.railcraft_not_formed");
        }
        if (recipe != null && !recipe.matchesMachine(machineType)) {
            return Localized.key("scc_processing.refusal.machine_type");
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
