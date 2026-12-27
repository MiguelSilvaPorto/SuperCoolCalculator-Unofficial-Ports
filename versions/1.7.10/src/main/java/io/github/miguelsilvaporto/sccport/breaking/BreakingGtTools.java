/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional GregTech 5 tool bridge. It uses reflection and the GT.ToolStats NBT fallback so the
 * mod compiles and runs without GregTech or its optional mod interfaces; on GTNH the GT class is
 * available and its own MetaGeneratedTool.doDamage / IToolStats rules are used.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.lang.reflect.Method;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Uses GT's own tool damage rules when present; otherwise edits GT.ToolStats NBT directly. */
final class BreakingGtTools {

    private static final String GT_TOOL_CLASS = "gregtech.api.items.MetaGeneratedTool";

    private BreakingGtTools() {}

    static boolean isGtTool(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        Class<?> type = stack.getItem()
            .getClass();
        while (type != null) {
            if (GT_TOOL_CLASS.equals(type.getName())) {
                return true;
            }
            type = type.getSuperclass();
        }
        return false;
    }

    static void wear(ItemStack stack) {
        if (!isGtTool(stack) || stack.getItem() == null) {
            return;
        }
        if (wearWithGtClass(stack)) {
            return;
        }
        wearFromNbtFallback(stack);
    }

    private static boolean wearWithGtClass(ItemStack stack) {
        try {
            ClassLoader loader = stack.getItem()
                .getClass()
                .getClassLoader();
            Class<?> gtClass = Class.forName(GT_TOOL_CLASS, false, loader);
            Class<?> statsInterface = Class.forName("gregtech.api.interfaces.IToolStats", false, loader);
            Object tool = stack.getItem();
            int damage = 100;
            Method getStats = gtClass.getMethod("getToolStats", ItemStack.class);
            Object stats = getStats.invoke(tool, stack);
            if (stats != null) {
                Method perBlock = statsInterface.getMethod("getToolDamagePerBlockBreak");
                Object value = perBlock.invoke(stats);
                if (value instanceof Number) {
                    damage = Math.max(1, ((Number) value).intValue());
                }
            }
            Method doDamage = gtClass.getMethod("doDamage", ItemStack.class, long.class);
            doDamage.invoke(tool, stack, Long.valueOf(damage));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Direct GT.ToolStats NBT damage when GT's class cannot be resolved (e.g. optional APIs missing). */
    static void wearFromNbtFallback(ItemStack stack) {
        NBTTagCompound root = stack.getTagCompound();
        if (root == null || !root.hasKey("GT.ToolStats", 10)) {
            return;
        }
        NBTTagCompound stats = root.getCompoundTag("GT.ToolStats");
        long max = stats.getLong("MaxDamage");
        long damage = Math.max(0L, stats.getLong("Damage"));
        boolean electric = stats.getBoolean("Electric");
        if (electric) {
            // GT electric tools normally only take NBT damage with a 1/25 chance per use.
            if (java.util.concurrent.ThreadLocalRandom.current()
                .nextInt(25) == 0) {
                long step = Math.max(1L, 100L);
                damage += step;
                stats.setLong("Damage", damage);
            } else {
                return;
            }
        } else {
            long step = Math.max(1L, 100L);
            // Material tools store their own per-block damage in IToolStats; 100 is GT's base unit.
            if (stats.hasKey("ToolDamagePerBlockBreak", 99)) {
                step = Math.max(1L, stats.getLong("ToolDamagePerBlockBreak"));
            }
            damage += step;
            stats.setLong("Damage", damage);
        }
        if (max > 0L && damage >= max) {
            if (stack.stackSize > 0) {
                stack.stackSize--;
            }
            if (stack.stackSize <= 0) {
                stack.stackSize = 0;
            }
        }
    }

    /** Remaining NBT durability, or -1 for electric GT tools and malformed stacks. */
    static long remainingDurability(ItemStack stack) {
        if (!isGtTool(stack)) {
            return -1L;
        }
        try {
            NBTTagCompound root = stack.getTagCompound();
            if (root == null || !root.hasKey("GT.ToolStats", 10)) {
                return -1L;
            }
            NBTTagCompound stats = root.getCompoundTag("GT.ToolStats");
            if (stats.getBoolean("Electric")) {
                return -1L;
            }
            long max = stats.getLong("MaxDamage");
            if (max <= 0L) {
                return -1L;
            }
            long damage = stats.getLong("Damage");
            return Math.max(0L, max - damage);
        } catch (Throwable ignored) {
            return -1L;
        }
    }
}
