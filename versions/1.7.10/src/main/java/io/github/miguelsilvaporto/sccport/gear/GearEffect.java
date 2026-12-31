package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.util.StatCollector;

/**
 * Fixed tier effects from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * GearEffect.java. Bits are stable because they are stored in item NBT.
 */
public enum GearEffect {

    EMBER(Kind.DRILL, 1, "ember", true),
    HAMMER(Kind.DRILL, 2, "hammer", true),
    SUNPOWER(Kind.DRILL, 2, "sunpower", true),
    WIDE(Kind.DRILL, 3, "wide", false),
    SILK_FORTUNE(Kind.DRILL, 3, "silk_fortune", true),
    PLASMA_CUTTER(Kind.DRILL, 3, "plasma_cutter", true),
    NETWORK(Kind.DRILL, 4, "network", true),
    BLACK_HOLE(Kind.DRILL, 5, "black_hole", true),
    RED_HARVEST(Kind.BLADE, 1, "red_harvest", true),
    SUN_FLASH(Kind.BLADE, 2, "sun_flash", true),
    PLASMA_ARC(Kind.BLADE, 3, "plasma_arc", true),
    GRAVITY(Kind.BLADE, 4, "gravity", true),
    TIME_STOP(Kind.BLADE, 5, "time_stop", true),
    CORE_HEAT(Kind.EXO_LEGS, 1, "core_heat", true),
    SOLAR_SKIN(Kind.EXO_HELMET, 2, "solar_skin", true),
    PLASMA_SHIELD(Kind.EXO_CHEST, 3, "plasma_shield", true),
    GRAVITY_BOOTS(Kind.EXO_BOOTS, 4, "gravity_boots", true),
    EVENT_HORIZON(Kind.EXO_CHEST, 5, "event_horizon", true),
    FLIGHT(Kind.EXO_CHEST, 5, "flight", true),
    STAR_MIRROR(Kind.SHIELD, 0, "star_mirror", true),
    EMBER_RIM(Kind.SHIELD, 1, "ember_rim", true),
    HOMING_MIRROR(Kind.SHIELD, 2, "homing_mirror", true),
    PLASMA_PUSH(Kind.SHIELD, 3, "plasma_push", true),
    DENSE_MIRROR(Kind.SHIELD, 4, "dense_mirror", true),
    NOVA_FLASH(Kind.SHIELD, 5, "nova_flash", true),
    EMBER_SHOT(Kind.BOW, 1, "ember_shot", true),
    SOLAR_VOLLEY(Kind.BOW, 2, "solar_volley", true),
    PLASMA_BOLT(Kind.BOW, 3, "plasma_bolt", true),
    GRAVITY_ARROW(Kind.BOW, 4, "gravity_arrow", true),
    SEEKING_STAR(Kind.BOW, 5, "seeking_star", true),
    NIGHT_VISION(Kind.EXO_HELMET, 1, "night_vision", true);

    public final Kind kind;
    public final int tier;
    public final String id;
    public final boolean toggleable;

    GearEffect(Kind kind, int tier, String id, boolean toggleable) {
        this.kind = kind;
        this.tier = tier;
        this.id = id;
        this.toggleable = toggleable;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String title() {
        return io.github.miguelsilvaporto.sccport.lang.TextFormat
            .unescapedPercent(StatCollector.translateToLocal("scc.gear.effect." + id));
    }

    public String description() {
        return io.github.miguelsilvaporto.sccport.lang.TextFormat
            .unescapedPercent(StatCollector.translateToLocal("scc.gear.effect." + id + ".desc"));
    }

    public static List<GearEffect> of(Kind kind) {
        List<GearEffect> list = new ArrayList<GearEffect>();
        for (GearEffect effect : values()) {
            if (effect.kind == kind) {
                list.add(effect);
            }
        }
        Collections.sort(list, new Comparator<GearEffect>() {

            @Override
            public int compare(GearEffect a, GearEffect b) {
                return Integer.compare(a.tier, b.tier);
            }
        });
        return list;
    }

    public static GearEffect byOrdinal(int ordinal) {
        GearEffect[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }

    public static GearEffect byId(String id) {
        if (id != null) {
            for (GearEffect effect : values()) {
                if (effect.id.equals(id)) {
                    return effect;
                }
            }
        }
        return null;
    }

    public enum Kind {

        DRILL,
        BLADE,
        EXO_HELMET,
        EXO_CHEST,
        EXO_LEGS,
        EXO_BOOTS,
        SHIELD,
        BOW;

        public boolean exo() {
            return this == EXO_HELMET || this == EXO_CHEST || this == EXO_LEGS || this == EXO_BOOTS;
        }

        public String key() {
            switch (this) {
                case DRILL:
                    return "drill";
                case BLADE:
                    return "blade";
                case EXO_HELMET:
                    return "helmet";
                case EXO_CHEST:
                    return "chestplate";
                case EXO_LEGS:
                    return "leggings";
                case EXO_BOOTS:
                    return "boots";
                case SHIELD:
                    return "shield";
                case BOW:
                    return "bow";
                default:
                    return "drill";
            }
        }
    }
}
