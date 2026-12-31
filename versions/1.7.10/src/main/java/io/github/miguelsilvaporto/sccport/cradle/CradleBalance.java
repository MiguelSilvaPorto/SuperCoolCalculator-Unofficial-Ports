/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Balance constants and item lookup adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files data/SccBalance.java, data/scc/scc_balance/star_class/*.json and
 * star/StellarCradleBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

/** Balance numbers of the Stellar Cradle; every value is the original 1.7.3 default. */
public final class CradleBalance {

    public static final int RED_IGNITE_FE = 20000;
    public static final long RED_FE_PER_TICK = 80L;
    public static final int RED_LIFETIME_MINUTES = 1440;

    public static final int YELLOW_IGNITE_FE = 200000;
    public static final long YELLOW_FE_PER_TICK = 500L;
    public static final int YELLOW_LIFETIME_MINUTES = 600;
    public static final double YELLOW_DAY_BONUS = 1.25D;
    public static final int YELLOW_FUEL_MINUTES = 30;

    public static final int BLUE_IGNITE_FE = 1000000;
    public static final long BLUE_FE_PER_TICK = 2500L;
    public static final int BLUE_LIFETIME_MINUTES = 180;
    public static final long BLUE_BARRIER_FE = 2000000L;
    public static final int SUPERNOVA_YIELD = 2;
    public static final int BLUE_FUEL_MINUTES = 30;

    public static final long PULSAR_FE_PER_TICK = 10000L;
    public static final int PULSAR_SPIN_DOWN_MINUTES = 360;
    public static final double PULSAR_FULL_MOON_BONUS = 1.25D;
    public static final int PULSAR_FUEL_MINUTES = 20;
    public static final int PULSAR_COLLAPSE_COUNT = 4;

    public static final long HOLE_FE_PER_ITEM = 20000L;
    public static final long HOLE_FE_PER_BUCKET = 20000L;
    public static final long HOLE_MAX_FE_PER_TICK = 40000L;
    public static final int HOLE_HAWKING_MINUTES = 30;
    public static final double HOLE_NEW_MOON_BONUS = 1.25D;

    private CradleBalance() {}

    public static int igniteFe(Stage stage) {
        if (stage == Stage.YELLOW_STAR) {
            return YELLOW_IGNITE_FE;
        }
        if (stage == Stage.BLUE_GIANT) {
            return BLUE_IGNITE_FE;
        }
        return RED_IGNITE_FE;
    }

    public static long fePerTick(Stage stage) {
        if (stage == Stage.YELLOW_STAR) {
            return YELLOW_FE_PER_TICK;
        }
        if (stage == Stage.BLUE_GIANT) {
            return BLUE_FE_PER_TICK;
        }
        return RED_FE_PER_TICK;
    }

    public static int lifetimeMinutes(Stage stage) {
        if (stage == Stage.YELLOW_STAR) {
            return YELLOW_LIFETIME_MINUTES;
        }
        if (stage == Stage.BLUE_GIANT) {
            return BLUE_LIFETIME_MINUTES;
        }
        return RED_LIFETIME_MINUTES;
    }

    public static long holeValue(Item item) {
        if (item == null) {
            return 0L;
        }
        return HOLE_FE_PER_ITEM;
    }

    public static Item seedOf(Stage stage) {
        if (stage == Stage.YELLOW_STAR) {
            return ForgeMaterials.YELLOW_STAR_SEED;
        }
        if (stage == Stage.BLUE_GIANT) {
            return ForgeMaterials.BLUE_GIANT_SEED;
        }
        return ForgeMaterials.RED_DWARF_SEED;
    }

    public static Stage seedStage(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        Item item = stack.getItem();
        if (item == ForgeMaterials.RED_DWARF_SEED) {
            return Stage.RED_DWARF;
        }
        if (item == ForgeMaterials.YELLOW_STAR_SEED) {
            return Stage.YELLOW_STAR;
        }
        if (item == ForgeMaterials.BLUE_GIANT_SEED) {
            return Stage.BLUE_GIANT;
        }
        return null;
    }

    public static boolean isSunCore(ItemStack stack) {
        return stack != null && stack.getItem() == ForgeMaterials.SUN_CORE;
    }

    public static boolean isNeutronium(ItemStack stack) {
        return stack != null && stack.getItem() == ForgeMaterials.NEUTRONIUM;
    }

    public static boolean isDarkMatter(ItemStack stack) {
        return stack != null && stack.getItem() == ForgeMaterials.DARK_MATTER;
    }

    public static boolean isFuel(ItemStack stack) {
        return isSunCore(stack) || isNeutronium(stack) || isDarkMatter(stack);
    }

    /** The matter accepted for the current stage, as in the original {@code wanted}. */
    public static boolean wanted(Stage stage, ItemStack stack) {
        if (stage == null || stack == null) {
            return false;
        }
        switch (stage) {
            case EMPTY:
            case IGNITING:
            case YELLOW_STAR:
                return isSunCore(stack);
            case BLUE_GIANT:
                return isNeutronium(stack);
            case PULSAR:
                return isNeutronium(stack) || isDarkMatter(stack);
            default:
                return false;
        }
    }
}
