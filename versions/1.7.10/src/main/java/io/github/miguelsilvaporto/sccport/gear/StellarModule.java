package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import net.minecraft.util.StatCollector;

/**
 * Stellar Module definitions from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * StellarModule.java. Vanilla 1.7.10 has no Apothic Enchanting, so Looting and
 * Fortune cap at the vanilla III.
 */
public enum StellarModule {

    CLARITY("clarity", 1, 2, 2, kinds(GearEffect.Kind.EXO_HELMET)),
    DETOX("detox", 1, 2, 1, kinds(GearEffect.Kind.EXO_HELMET)),
    WATER_BREATHING("water_breathing", 1, 1, 1, kinds(GearEffect.Kind.EXO_HELMET)),
    STAR_SIGHT("star_sight", 3, 2, 3, kinds(GearEffect.Kind.EXO_HELMET)),
    VITALITY("vitality", 5, 3, 1, kinds(GearEffect.Kind.EXO_CHEST)),
    REGENERATION("regeneration", 4, 3, 2, kinds(GearEffect.Kind.EXO_CHEST)),
    SPEED("speed", 4, 2, 1, kinds(GearEffect.Kind.EXO_LEGS)),
    JUMP("jump", 3, 2, 1, kinds(GearEffect.Kind.EXO_LEGS)),
    STEP_ASSIST("step_assist", 1, 1, 1, kinds(GearEffect.Kind.EXO_BOOTS)),
    WATER_WALK("water_walk", 1, 1, 2, kinds(GearEffect.Kind.EXO_BOOTS)),
    SHARPNESS("sharpness", 5, 2, 1, kinds(GearEffect.Kind.BLADE)),
    ARMOR_BREAKER("armor_breaker", 3, 2, 3, kinds(GearEffect.Kind.BLADE)),
    CRITICAL("critical", 3, 2, 2, kinds(GearEffect.Kind.BLADE)),
    LOOTING("looting", -1, 2, 2, kinds(GearEffect.Kind.BLADE, GearEffect.Kind.BOW)),
    FORTUNE("fortune", -1, 2, 3, kinds(GearEffect.Kind.DRILL)),
    EFFICIENCY("efficiency", 5, 1, 1, kinds(GearEffect.Kind.DRILL)),
    TRASH_FILTER("trash_filter", 1, 1, 1, kinds(GearEffect.Kind.DRILL)),
    LIGHT("light", 1, 1, 1, kinds(GearEffect.Kind.DRILL)),
    POWER("power", 5, 2, 1, kinds(GearEffect.Kind.BOW)),
    QUICK_DRAW("quick_draw", 3, 2, 2, kinds(GearEffect.Kind.BOW));

    public final String id;
    private final int max;
    public final int load;
    public final int forgeTier;
    private final Set<GearEffect.Kind> kinds;

    StellarModule(String id, int max, int load, int forgeTier, Set<GearEffect.Kind> kinds) {
        this.id = id;
        this.max = max;
        this.load = load;
        this.forgeTier = forgeTier;
        this.kinds = kinds;
    }

    private static Set<GearEffect.Kind> kinds(GearEffect.Kind first, GearEffect.Kind... rest) {
        return EnumSet.of(first, rest);
    }

    public boolean fits(GearEffect.Kind kind) {
        return kinds.contains(kind);
    }

    public Set<GearEffect.Kind> kinds() {
        return kinds;
    }

    public int max() {
        return max > 0 ? max : 3;
    }

    public int cap(int tier) {
        int maxValue = max();
        int steps = Math.max(0, Math.min(5, tier)) + 1;
        return Math.max(1, Math.min(maxValue, (maxValue * steps + 5) / 6));
    }

    public String title() {
        return io.github.miguelsilvaporto.sccport.lang.TextFormat
            .unescapedPercent(StatCollector.translateToLocal("scc.module." + id));
    }

    public String description() {
        return io.github.miguelsilvaporto.sccport.lang.TextFormat
            .unescapedPercent(StatCollector.translateToLocal("scc.module." + id + ".desc"));
    }

    public int color() {
        return StellarGear.tierColor(forgeTier);
    }

    public static List<StellarModule> of(GearEffect.Kind kind) {
        List<StellarModule> list = new ArrayList<StellarModule>();
        for (StellarModule module : values()) {
            if (module.fits(kind)) {
                list.add(module);
            }
        }
        return list;
    }

    public static StellarModule byId(String id) {
        if (id != null) {
            for (StellarModule module : values()) {
                if (module.id.equals(id)) {
                    return module;
                }
            }
        }
        return null;
    }

    public static StellarModule byOrdinal(int ordinal) {
        StellarModule[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }

    public static String roman(int value) {
        String[] roman = { "0", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X" };
        return value >= 0 && value < roman.length ? roman[value] : Integer.toString(value);
    }
}
