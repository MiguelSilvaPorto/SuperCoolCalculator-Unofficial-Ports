/*
 * Part of Super Cool Calculator (Unofficial Port).
 * IC2 electric tool support by reflection: IC2 is not a compile dependency of the port.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/** Detects IC2 electric tools and lets the tool's own onBlockDestroyed drain EU. */
final class BreakingIc2Tools {

    private BreakingIc2Tools() {}

    static boolean isElectricTool(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        // Every GregTech tool, also a plain steel pickaxe, has the interface; its own data says whether it takes power.
        if (stack.hasTagCompound() && stack.getTagCompound()
            .hasKey("GT.ToolStats", 10)) {
            return stack.getTagCompound()
                .getCompoundTag("GT.ToolStats")
                .getBoolean("Electric");
        }
        try {
            Class<?> type = stack.getItem()
                .getClass();
            while (type != null) {
                for (Class<?> iface : type.getInterfaces()) {
                    if (implementsIc2Electric(iface)) {
                        return true;
                    }
                }
                type = type.getSuperclass();
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    private static boolean implementsIc2Electric(Class<?> iface) {
        if (iface == null) {
            return false;
        }
        if ("ic2.api.item.IElectricItem".equals(iface.getName())) {
            return true;
        }
        for (Class<?> parent : iface.getInterfaces()) {
            if (implementsIc2Electric(parent)) {
                return true;
            }
        }
        return false;
    }

    static double operationCost(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return 100.0D;
        }
        try {
            Field field = stack.getItem()
                .getClass()
                .getField("operationEnergyCost");
            return field.getDouble(stack.getItem());
        } catch (Throwable ignored) {
            return 100.0D;
        }
    }

    /** EU currently in the stack; NaN when the tool exposes no readable charge. */
    static double chargeOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Double.NaN;
        }
        try {
            Method method = stack.getItem()
                .getClass()
                .getMethod("getCharge", ItemStack.class);
            if (method.getReturnType() == double.class || method.getReturnType() == Double.class) {
                Object value = method.invoke(stack.getItem(), stack);
                if (value instanceof Number) {
                    return ((Number) value).doubleValue();
                }
            }
        } catch (Throwable ignored) {
            // Older IC2 API variants only expose the charge through NBT.
        }
        try {
            NBTTagCompound tag = stack.getTagCompound();
            if (tag != null && tag.hasKey("charge", 99)) {
                return tag.getDouble("charge");
            }
        } catch (Throwable ignored) {
            // No NBT charge.
        }
        return Double.NaN;
    }

    static boolean hasEnergy(ItemStack stack) {
        double charge = chargeOf(stack);
        return Double.isNaN(charge) || charge > 0.0D;
    }

    static void wear(ItemStack stack, World fakeWorld, Block block, EntityPlayer player) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        Item item = stack.getItem();
        double before = chargeOf(stack);
        boolean called = false;
        if (fakeWorld != null && block != null) {
            try {
                item.onBlockDestroyed(stack, fakeWorld, block, 0, BreakingDropWorld.ORIGIN_Y, 0, player);
                called = true;
            } catch (Throwable ignored) {
                called = false;
            }
        }
        double after = chargeOf(stack);
        if (called && (Double.isNaN(before) || Double.isNaN(after) || Double.compare(before, after) != 0)) {
            return;
        }
        double cost = operationCost(stack);
        if (cost <= 0.0D) {
            return;
        }
        try {
            NBTTagCompound tag = stack.getTagCompound();
            if (tag != null && tag.hasKey("charge", 99)) {
                double charge = tag.getDouble("charge");
                tag.setDouble("charge", Math.max(0.0D, charge - cost));
            }
        } catch (Throwable ignored) {
            // Nothing else we can safely drain without an IC2 API.
        }
    }
}
