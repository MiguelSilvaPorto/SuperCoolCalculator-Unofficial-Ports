package io.github.miguelsilvaporto.sccport.gear;

import java.util.Locale;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

/** Module numbers and text from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), ModuleInfo.java. */
public final class ModuleInfo {

    private ModuleInfo() {}

    public static String effect(StellarModule module, int level, ItemStack stack) {
        if (level <= 0) {
            return "";
        }
        String key = "scc.module." + module.id + ".effect";
        int tier = stack == null ? 5 : StellarGear.tier(stack);
        switch (module) {
            case VITALITY:
                return StatCollector.translateToLocalFormatted(key, num(level * 4.0F / 2.0F));
            case REGENERATION:
                return StatCollector.translateToLocalFormatted(key, StellarModule.roman(Math.min(4, level)));
            case SPEED:
                return StatCollector.translateToLocalFormatted(key, pct(level * 0.15));
            case JUMP:
                return StatCollector.translateToLocalFormatted(key, num(jumpHeight(0.42D + level * 0.1D)));
            case STAR_SIGHT:
                return StatCollector.translateToLocalFormatted(
                    key,
                    GearModules.STAR_SIGHT_RANGE[Math.min(level, GearModules.STAR_SIGHT_RANGE.length - 1)]);
            case SHARPNESS:
                return StatCollector.translateToLocalFormatted(key, num(level * 2.5F));
            case ARMOR_BREAKER:
                return StatCollector.translateToLocalFormatted(key, pct(Math.min(1.0F, level * 0.25F)));
            case CRITICAL:
                return StatCollector.translateToLocalFormatted(key, pct(Math.min(1.0F, level * 0.15F)));
            case LOOTING:
            case FORTUNE:
                return StatCollector.translateToLocalFormatted(key, StellarModule.roman(level));
            case EFFICIENCY:
                return StatCollector.translateToLocalFormatted(
                    key,
                    StellarModule.roman(level),
                    pct((level * level + 1) / StellarGear.DRILL_SPEED[Math.max(0, Math.min(5, tier))]));
            case POWER:
                return StatCollector.translateToLocalFormatted(key, pct(level * 0.2F));
            case QUICK_DRAW: {
                int base = StellarGear.BOW_DRAW[Math.max(0, Math.min(5, tier))];
                int draw = Math.max(5, base - level * 3);
                return StatCollector.translateToLocalFormatted(key, num(draw / 20.0D), num(base / 20.0D));
            }
            default:
                return StatCollector.translateToLocal(key);
        }
    }

    public static CostKind costKind(StellarModule module) {
        switch (module) {
            case VITALITY:
            case SPEED:
            case STAR_SIGHT:
            case STEP_ASSIST:
                return CostKind.SEC;
            case REGENERATION:
                return CostKind.HEAL;
            case JUMP:
                return CostKind.JUMP;
            case SHARPNESS:
            case ARMOR_BREAKER:
                return CostKind.HIT;
            case CRITICAL:
                return CostKind.CRIT;
            case EFFICIENCY:
                return CostKind.BLOCK;
            case POWER:
                return CostKind.ARROW;
            case CLARITY:
            case DETOX:
                return CostKind.CURE;
            case WATER_WALK:
                return CostKind.WATER;
            case WATER_BREATHING:
                return CostKind.BREATH;
            case LIGHT:
                return CostKind.LIGHT;
            default:
                return CostKind.FREE;
        }
    }

    public static int cost(StellarModule module, int level) {
        if (level <= 0) {
            return 0;
        }
        switch (module) {
            case VITALITY:
                return 20 * level;
            case REGENERATION:
                return 60 * Math.min(4, level);
            case SPEED:
                return 10 * level;
            case JUMP:
                return 20 * level;
            case STAR_SIGHT:
                return 20 * level;
            case SHARPNESS:
                return 25 * level;
            case ARMOR_BREAKER:
                return 50;
            case CRITICAL:
                return 50;
            case EFFICIENCY:
                return 10 * level;
            case POWER:
                return 20 * level;
            case STEP_ASSIST:
                return 5;
            case CLARITY:
                return 100;
            case DETOX:
                return 150;
            case WATER_WALK:
                return 40;
            case WATER_BREATHING:
                return 40;
            case LIGHT:
                return 200;
            default:
                return 0;
        }
    }

    public static String costText(StellarModule module, int level) {
        CostKind kind = costKind(module);
        if (kind != CostKind.FREE && level > 0) {
            return StatCollector.translateToLocalFormatted(
                "scc.module.cost." + kind.name()
                    .toLowerCase(Locale.ROOT),
                StellarGear.fe(cost(module, level)));
        }
        return StatCollector.translateToLocal("scc.module.cost.free");
    }

    public static int upkeep(ItemStack stack) {
        int total = 0;
        for (StellarModule module : GearModules.installed(stack)) {
            if (GearModules.on(stack, module)) {
                CostKind kind = costKind(module);
                if (kind == CostKind.SEC || kind == CostKind.HEAL) {
                    total += cost(module, GearModules.setting(stack, module));
                }
            }
        }
        return total;
    }

    public static double jumpHeight(double initial) {
        double y = 0.0D;
        double max = 0.0D;
        double velocity = initial;
        for (int i = 0; i < 40 && velocity > 0.0D; i++) {
            y += velocity;
            max = Math.max(max, y);
            velocity = (velocity - 0.08D) * 0.98D;
        }
        return max;
    }

    private static String num(double value) {
        String s = String.format(Locale.ROOT, "%.1f", value);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private static String pct(double value) {
        return Math.round(value * 100.0D) + "";
    }

    public enum CostKind {
        SEC,
        HEAL,
        HIT,
        CRIT,
        JUMP,
        BLOCK,
        ARROW,
        CURE,
        WATER,
        BREATH,
        LIGHT,
        FREE;
    }
}
