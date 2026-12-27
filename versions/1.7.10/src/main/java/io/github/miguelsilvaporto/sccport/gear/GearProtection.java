package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

/**
 * Pure Exo armour mathematics adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), ExoEvents.java (hull, shieldable, core heat) and the
 * 1.21 armour toughness formula used by StellarExoItem.
 */
public final class GearProtection {

    private GearProtection() {}

    public static final float CANCEL_THRESHOLD = 0.001F;

    /** 1.21 armour/toughness damage reduction as a 0..0.8 absorption ratio. */
    public static double exoRatio(double defense, double toughness, double damage) {
        if (!(defense > 0.0D) || !(damage > 0.0D) || Double.isNaN(toughness) || Double.isInfinite(toughness)) {
            return 0.0D;
        }
        double factor = 2.0D + toughness / 4.0D;
        if (!(factor > 0.0D)) {
            return 0.0D;
        }
        double reduced = defense - damage / factor;
        double min = defense * 0.2D;
        double max = 20.0D;
        if (reduced < min) {
            reduced = min;
        }
        if (reduced > max) {
            reduced = max;
        }
        return Math.max(0.0D, Math.min(0.8D, reduced / 25.0D));
    }

    /**
     * Share of one worn piece in the whole suit's ratio. Forge asks every piece and adds the answers up, so a piece
     * that
     * answers for the whole suit would make the player immune.
     */
    public static double pieceRatio(double suitRatio, double pieceDefense, double suitDefense) {
        if (!(suitDefense > 0.0D) || !(pieceDefense > 0.0D)) {
            return 0.0D;
        }
        return Math.max(0.0D, Math.min(0.8D, suitRatio)) * Math.min(1.0D, pieceDefense / suitDefense);
    }

    public static double exoDefense(ItemStack[] armor) {
        if (armor == null) {
            return 0.0D;
        }
        double total = 0.0D;
        for (ItemStack stack : armor) {
            if (isExo(stack)) {
                total += StellarGear.EXO_DEFENSE[((StellarExoItem) stack.getItem()).armorType];
            }
        }
        return total;
    }

    public static double exoToughness(ItemStack[] armor) {
        if (armor == null) {
            return 0.0D;
        }
        double total = 0.0D;
        for (ItemStack stack : armor) {
            if (isExo(stack)) {
                total += StellarGear.EXO_TOUGHNESS[StellarGear.tier(stack)];
            }
        }
        return total;
    }

    public static boolean isExo(ItemStack stack) {
        return stack != null && stack.getItem() instanceof StellarExoItem;
    }

    public static boolean fullSingularitySet(ItemStack[] armor) {
        if (armor == null || armor.length < 4) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            if (!isExo(armor[i]) || StellarGear.tier(armor[i]) < 5) {
                return false;
            }
        }
        return true;
    }

    /** Effective FE after Unbreaking, identical to StellarGear.feCost. */
    public static int effectiveCost(int cost, int unbreaking) {
        if (cost <= 0) {
            return cost;
        }
        return unbreaking > 0 ? (cost + unbreaking) / (unbreaking + 1) : cost;
    }

    public static boolean shieldable(DamageSource source) {
        if (source == null) {
            return false;
        }
        if (source == DamageSource.outOfWorld || source.canHarmInCreative() || source.isUnblockable()) {
            return false;
        }
        if (source.isExplosion()) {
            return true;
        }
        Entity direct = source.getEntity();
        Entity causing = source.getSourceOfDamage();
        return direct != null || causing != null;
    }

    /** Core Heat: fire damage is multiplied by 0.25 while the legs are active and can pay 40 FE. */
    public static float coreHeatFactor(boolean active, boolean fire, boolean canPay) {
        return active && fire && canPay ? StellarGear.HEAT_FIRE_FACTOR : 1.0F;
    }

    public static final class HullResult {

        public final float original;
        public final float absorbed;
        public final float remaining;
        public final boolean fullyBlocked;
        public final boolean[] used;
        public final float[] pieceAbsorbed;
        public final int[] rawCost;
        public final int[] effectiveCost;

        HullResult(float original, float absorbed, float remaining, boolean fullyBlocked, boolean[] used,
            float[] pieceAbsorbed, int[] rawCost, int[] effectiveCost) {
            this.original = original;
            this.absorbed = absorbed;
            this.remaining = remaining;
            this.fullyBlocked = fullyBlocked;
            this.used = used;
            this.pieceAbsorbed = pieceAbsorbed;
            this.rawCost = rawCost;
            this.effectiveCost = effectiveCost;
        }
    }

    /** Pure hull plan over raw tiers/energy/unbreaking; item stacks are never mutated. */
    public static HullResult planHull(float amount, int[] tiers, int[] energy, int[] unbreaking, boolean blockable,
        boolean creative) {
        float[] absorbedPer = new float[4];
        int[] raw = new int[4];
        int[] eff = new int[4];
        boolean[] used = new boolean[4];
        if (!(amount > 0.0F) || Float.isNaN(amount) || Float.isInfinite(amount)) {
            return new HullResult(
                amount > 0.0F ? amount : 0.0F,
                0.0F,
                amount > 0.0F ? amount : 0.0F,
                false,
                used,
                absorbedPer,
                raw,
                eff);
        }
        if (!blockable || tiers == null || energy == null) {
            return new HullResult(amount, 0.0F, amount, false, used, absorbedPer, raw, eff);
        }
        float absorbed = 0.0F;
        int count = Math.min(4, tiers.length);
        for (int i = 0; i < count; i++) {
            int tier = tiers[i];
            if (tier < 0 || tier > StellarGear.MAX_TIER) {
                continue;
            }
            int stored = i < energy.length ? energy[i] : 0;
            if (stored <= 0) {
                continue;
            }
            float share = amount * StellarGear.HULL[tier] / 100.0F / 4.0F;
            int cost = (int) Math.ceil(share * StellarGear.FE_HULL[tier]);
            if (cost < 1) {
                cost = 1;
            }
            int unb = unbreaking != null && i < unbreaking.length ? Math.max(0, unbreaking[i]) : 0;
            int costEffective = effectiveCost(cost, unb);
            raw[i] = cost;
            eff[i] = costEffective;
            if (creative ? true : stored >= costEffective) {
                used[i] = true;
                absorbedPer[i] = share;
                absorbed += share;
            }
        }
        if (absorbed < 0.0F) {
            absorbed = 0.0F;
        }
        if (absorbed > amount) {
            absorbed = amount;
        }
        float remaining = amount - absorbed;
        if (remaining < 0.0F) {
            remaining = 0.0F;
        }
        boolean blocked = remaining <= CANCEL_THRESHOLD;
        if (blocked) {
            remaining = 0.0F;
            absorbed = amount;
        }
        return new HullResult(amount, absorbed, remaining, blocked, used, absorbedPer, raw, eff);
    }

    /** Runtime wrapper reading worn Exo items and their NBT. */
    public static HullResult planHull(float amount, ItemStack[] armor, boolean blockable, boolean creative) {
        int[] tiers = { -1, -1, -1, -1 };
        int[] energy = new int[4];
        int[] unbreaking = new int[4];
        if (armor != null) {
            for (int i = 0; i < Math.min(4, armor.length); i++) {
                ItemStack stack = armor[i];
                if (isExo(stack)) {
                    tiers[i] = StellarGear.tier(stack);
                    energy[i] = StellarGear.energy(stack);
                    unbreaking[i] = StellarGear.enchantLevel(stack, Enchantment.unbreaking);
                }
            }
        }
        return planHull(amount, tiers, energy, unbreaking, blockable, creative);
    }
}
