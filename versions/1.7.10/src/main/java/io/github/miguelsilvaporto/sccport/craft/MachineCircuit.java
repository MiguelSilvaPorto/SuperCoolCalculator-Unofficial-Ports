package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * GregTech machines choose a programmed integrated circuit in their ghost circuit slot; it is
 * never a real kept item the player has to craft or store. Only the real GregTech integrated
 * circuit counts (fake items named "programmed_circuit" in old tests stay ordinary kept tools).
 */
public final class MachineCircuit {

    private static final String REGISTRY_NAME = "gregtech:gt.integrated_circuit";
    private static final String ITEM_CLASS = "gregtech.common.items.ItemIntegratedCircuit";

    private MachineCircuit() {}

    public static boolean isFreeInMachine(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        Item item = stack.getItem();
        try {
            if (REGISTRY_NAME.equals(Item.itemRegistry.getNameForObject(item))) {
                return true;
            }
        } catch (RuntimeException ignored) {
            // fall through to the class check
        }
        Class<?> type = item.getClass();
        while (type != null && type != Object.class) {
            if (ITEM_CLASS.equals(type.getName())) {
                return true;
            }
            type = type.getSuperclass();
        }
        return false;
    }

    public static boolean isFreeInMachine(Ingredient tool) {
        if (tool == null) {
            return false;
        }
        boolean any = false;
        for (ItemStack accepted : tool.accepted()) {
            any = true;
            if (!isFreeInMachine(accepted)) {
                return false;
            }
        }
        return any;
    }
}
