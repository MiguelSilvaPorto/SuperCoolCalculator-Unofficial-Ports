package io.github.miguelsilvaporto.sccport.wireless;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

/**
 * What a player thinks of a food. Spice of Life remembers what was eaten and makes repeated food worth less, and
 * AppleCore knows how much a food fills today. Both are optional; without them every food is as good as it says.
 */
class FoodMemory {

    /** Worth at which a food counts as tiresome; the full value is 1. */
    private static final float FULL_WORTH = 0.99F;

    private static FoodMemory instance = new FoodMemory();

    private static final Method HISTORY = method(
        "squeek.spiceoflife.foodtracker.FoodHistory",
        "get",
        EntityPlayer.class);
    private static final Method EVER_EATEN = method(
        "squeek.spiceoflife.foodtracker.FoodHistory",
        "hasEverEaten",
        ItemStack.class);
    private static final Method WORTH = method(
        "squeek.spiceoflife.foodtracker.FoodModifier",
        "getFoodModifier",
        EntityPlayer.class,
        ItemStack.class);
    private static final Method VALUES = method(
        "squeek.applecore.api.food.FoodValues",
        "get",
        ItemStack.class,
        EntityPlayer.class);
    private static final Field HUNGER = field("squeek.applecore.api.food.FoodValues", "hunger");
    private static final Method SATURATION = method("squeek.applecore.api.food.FoodValues", "getSaturationIncrement");

    static FoodMemory get() {
        return instance;
    }

    /** For tests; null brings the real one back. */
    static void replace(FoodMemory other) {
        instance = other == null ? new FoodMemory() : other;
    }

    private static Method method(String owner, String name, Class<?>... parameters) {
        try {
            return Class.forName(owner)
                .getMethod(name, parameters);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field field(String owner, String name) {
        try {
            return Class.forName(owner)
                .getField(name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** True when Spice of Life is there and this player has never eaten it: such food can give extra hearts. */
    boolean neverEaten(EntityPlayer player, ItemStack food) {
        if (HISTORY == null || EVER_EATEN == null) {
            return false;
        }
        try {
            Object history = HISTORY.invoke(null, player);
            return history != null && Boolean.FALSE.equals(EVER_EATEN.invoke(history, food));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** True when the player has had so much of it lately that it is worth less. */
    boolean tiredOf(EntityPlayer player, ItemStack food) {
        if (WORTH == null) {
            return false;
        }
        try {
            return ((Number) WORTH.invoke(null, player, food)).floatValue() < FULL_WORTH;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Hunger points and saturation that this player gets out of it now. */
    float[] values(EntityPlayer player, ItemStack stack) {
        if (VALUES != null && HUNGER != null && SATURATION != null) {
            try {
                Object values = VALUES.invoke(null, stack, player);
                if (values != null) {
                    return new float[] { HUNGER.getInt(values), ((Number) SATURATION.invoke(values)).floatValue() };
                }
            } catch (Throwable ignored) {
                // The food's own numbers follow.
            }
        }
        ItemFood food = (ItemFood) stack.getItem();
        int hunger = food.func_150905_g(stack);
        return new float[] { hunger, food.func_150906_h(stack) * hunger * 2.0F };
    }

    /** 2 for something new, 1 for something the player still likes, 0 for what the player is tired of. */
    final int rank(EntityPlayer player, ItemStack stack) {
        return neverEaten(player, stack) ? 2 : tiredOf(player, stack) ? 0 : 1;
    }

    /** Places food with a bad effect: a new one before what is known already, a known one behind everything. */
    final int rank(EntityPlayer player, ItemStack stack, boolean bad) {
        int plain = rank(player, stack);
        return bad ? plain == 2 ? 3 : 0 : plain == 2 ? 4 : plain + 1;
    }
}
