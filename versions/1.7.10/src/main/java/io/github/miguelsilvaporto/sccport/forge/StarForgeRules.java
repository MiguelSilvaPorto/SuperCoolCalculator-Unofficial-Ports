package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;

/**
 * Pure formulas and structure helpers of the Star Forge, mirroring Super Cool Calculator 1.7.3
 * {@code star/StarForgeBlockEntity.java} and {@code star/StarForgingRecipe.java}.
 */
public final class StarForgeRules {

    public static final int SLOT_WORK = 0;
    public static final int SLOT_MATTER = 1;
    public static final int SLOT_OUTPUT = 2;
    public static final int SLOT_OVERCLOCK = 3;
    public static final int SLOT_REGULATOR = 4;
    public static final int INVENTORY_SIZE = 5;

    public static final int GATHER_TICKS = 6;
    public static final long CHARGE_PER_PYLON = 250000L;
    public static final int MAX_SETS = 64;
    public static final int MAX_UPGRADES = 4;
    public static final int[][] CORNERS = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };

    private StarForgeRules() {}

    public static int energyPercent(int overclock, int regulator) {
        int oc = clamp(overclock);
        int reg = clamp(regulator);
        return Math.max(50, 100 + 12 * oc - 7 * reg);
    }

    public static int chargePercent(int overclock) {
        return 100 + 50 * clamp(overclock);
    }

    public static int durationPercent(int overclock) {
        return Math.max(28, 100 - 18 * clamp(overclock));
    }

    public static int clamp(int upgrades) {
        return Math.max(0, Math.min(MAX_UPGRADES, upgrades));
    }

    public static long energyNeeded(long recipeEnergy, int forgeEnergy, int sets, int overclock, int regulator,
        boolean powerEnabled) {
        if (!powerEnabled) {
            return 0L;
        }
        long base = recipeEnergy * Math.max(0, forgeEnergy) / 100L;
        return base * Math.max(0, sets) * energyPercent(overclock, regulator) / 100L;
    }

    public static int minDuration(ForgeRecipe.Event event, boolean quick) {
        if (event == ForgeRecipe.Event.SUPERNOVA || event == ForgeRecipe.Event.COLLAPSE) {
            return quick ? 44 : 72;
        }
        return quick ? 24 : 40;
    }

    public static int duration(ForgeRecipe.Event event, boolean quick, int overclock) {
        return Math.max(8, minDuration(event, quick) * durationPercent(overclock) / 100);
    }

    public static long chargePerTick(int pylonCount, int overclock) {
        if (pylonCount <= 0) {
            return 0L;
        }
        return CHARGE_PER_PYLON * pylonCount * chargePercent(overclock) / 100L;
    }

    public static int permille(long energyHave, long energyNeeded, long elapsed, int duration) {
        if (duration <= 0) {
            return 0;
        }
        long value;
        if (energyNeeded <= 0L) {
            value = elapsed * 1000L / duration;
        } else {
            value = energyHave * 1000L / energyNeeded;
        }
        return (int) Math.max(0L, Math.min(1000L, value));
    }

    /** Room for full reaction sets in the output slot, per the original {@code outputRoom}. */
    public static int outputRoom(ItemStack output, ItemStack result) {
        if (result == null || result.getItem() == null) {
            return 0;
        }
        int perSet = Math.max(1, result.stackSize);
        if (output == null || output.getItem() == null || output.stackSize <= 0) {
            return result.getMaxStackSize() / perSet;
        }
        if (!sameStack(output, result)) {
            return 0;
        }
        return Math.max(0, (output.getMaxStackSize() - output.stackSize) / perSet);
    }

    public static boolean sameStack(ItemStack a, ItemStack b) {
        return a == b || a != null && b != null
            && a.getItem() == b.getItem()
            && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }

    public static boolean ringComplete(Block[] ring) {
        if (ring == null || ring.length != 8) {
            return false;
        }
        for (Block block : ring) {
            if (!StructurePartKind.STAR_FORGE_FRAME.matches(block)) {
                return false;
            }
        }
        return true;
    }

    public static int pylonMask(Block[] corners) {
        if (corners == null || corners.length != 4) {
            return 0;
        }
        int mask = 0;
        for (int i = 0; i < 4; i++) {
            if (StructurePartKind.FOCUS_PYLON.matches(corners[i])) {
                mask |= 1 << i;
            }
        }
        return mask;
    }
}
