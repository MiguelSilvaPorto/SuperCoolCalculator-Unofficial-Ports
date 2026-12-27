package io.github.miguelsilvaporto.sccport.sparks;

/** Particle kinds used by the original 1.7.3 effects, with stable wire ids. */
public enum SparkKind {

    END_ROD(0, "end_rod", true),
    ELECTRIC_SPARK(1, "electric_spark", true),
    REVERSE_PORTAL(2, "reverse_portal", true),
    FLASH(3, "flash", true),
    DUST(4, "dust", true),
    EXPLOSION(5, "explosion", false),
    LARGE_SMOKE(6, "large_smoke", false),
    SQUID_INK(7, "squid_ink", false),
    FLAME(8, "flame", false),
    SOUL_FIRE_FLAME(9, "soul_fire_flame", false),
    ENCHANT(10, "enchant", false),
    CRIT(11, "crit", false),
    PORTAL(12, "portal", false),
    GLOW(13, "glow", false),
    WAX_ON(14, "wax_on", false),
    BUBBLE(15, "bubble", false);

    public final int id;
    public final String name;
    /** True when the 1.7.10 port has to provide its own client particle class. */
    public final boolean custom;

    SparkKind(int id, String name, boolean custom) {
        this.id = id;
        this.name = name;
        this.custom = custom;
    }

    public static SparkKind byId(int id) {
        for (SparkKind kind : values()) {
            if (kind.id == id) {
                return kind;
            }
        }
        return null;
    }

    public static SparkKind byName(String name) {
        if (name == null) {
            return null;
        }
        for (SparkKind kind : values()) {
            if (kind.name.equals(name)) {
                return kind;
            }
        }
        return null;
    }
}
