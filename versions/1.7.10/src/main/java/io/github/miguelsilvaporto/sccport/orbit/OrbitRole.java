/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Numbers and roles of the orbit satellites,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitRole.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.List;

import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

/** The eight satellite roles and every rule that turns a ring into its effects. */
public enum OrbitRole {

    COLLECT("collect", 6019178),
    SHOOT("shoot", 15753290),
    HEAL("heal", 16095944),
    LIGHT("light", 16767334),
    SHIELD("shield", 6200319),
    REPAIR("repair", 16751164),
    COMET("comet", 15266047),
    MAGIC("magic", 12160255);

    public final String id;
    public final int color;

    OrbitRole(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public String title() {
        return StatCollector.translateToLocal("scc.orbit.role." + id);
    }

    public String description() {
        return StatCollector.translateToLocal("scc.orbit.role." + id + ".desc");
    }

    public static OrbitRole byId(int id) {
        OrbitRole[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }

    /** Strength of every role in a ring: one each, +35 % per same neighbour, x1.2 for a full formation. */
    public static float[] power(List<Integer> ring) {
        float[] power = new float[values().length];
        if (ring == null) {
            return power;
        }
        int size = ring.size();
        for (int i = 0; i < size; i++) {
            Integer value = ring.get(i);
            int role = value == null ? -1 : value.intValue();
            if (byId(role) != null) {
                int neighbours = 0;
                if (size > 1 && sameInt(ring.get((i + 1) % size), role)) {
                    neighbours++;
                }
                if (size > 2 && sameInt(ring.get((i + size - 1) % size), role)) {
                    neighbours++;
                }
                power[role] += 1.0F + neighbours * 0.35F;
            }
        }
        if (fullFormation(ring)) {
            for (int i = 0; i < power.length; i++) {
                power[i] *= 1.2F;
            }
        }
        return power;
    }

    private static boolean sameInt(Integer value, int role) {
        return value != null && value.intValue() == role;
    }

    /** At least four different roles and no role twice. */
    public static boolean fullFormation(List<Integer> ring) {
        if (ring == null) {
            return false;
        }
        int count = 0;
        boolean[] seen = new boolean[values().length];
        for (Integer value : ring) {
            int role = value == null ? -1 : value.intValue();
            if (byId(role) == null) {
                continue;
            }
            if (seen[role]) {
                return false;
            }
            seen[role] = true;
            count++;
        }
        return count >= 4;
    }

    public static int sameNeighbours(List<Integer> ring, int index) {
        if (ring == null || index < 0 || index >= ring.size()) {
            return 0;
        }
        int size = ring.size();
        int role = ring.get(index) == null ? -1
            : ring.get(index)
                .intValue();
        if (byId(role) == null || size < 2) {
            return 0;
        }
        int same = sameInt(ring.get((index + 1) % size), role) ? 1 : 0;
        if (size > 2 && sameInt(ring.get((index + size - 1) % size), role)) {
            same++;
        }
        return same;
    }

    public static OrbitRole partner(OrbitRole role) {
        if (role == null) {
            return null;
        }
        switch (role) {
            case SHOOT:
                return LIGHT;
            case HEAL:
                return SHIELD;
            case LIGHT:
                return SHOOT;
            case SHIELD:
                return HEAL;
            default:
                return null;
        }
    }

    /** True when the two roles are next to each other somewhere in the ring (wrapping around). */
    public static boolean combo(List<Integer> ring, OrbitRole first, OrbitRole second) {
        if (ring == null || first == null || second == null) {
            return false;
        }
        int size = ring.size();
        if (size < 2) {
            return false;
        }
        for (int i = 0; i < size; i++) {
            int a = ring.get(i) == null ? -1
                : ring.get(i)
                    .intValue();
            int b = ring.get((i + 1) % size) == null ? -1
                : ring.get((i + 1) % size)
                    .intValue();
            if (a == first.ordinal() && b == second.ordinal() || a == second.ordinal() && b == first.ordinal()) {
                return true;
            }
        }
        return false;
    }

    public static boolean inCombo(List<Integer> ring, int index) {
        if (ring == null || index < 0 || index >= ring.size()) {
            return false;
        }
        int size = ring.size();
        int raw = ring.get(index) == null ? -1
            : ring.get(index)
                .intValue();
        OrbitRole partner = partner(byId(raw));
        if (partner == null || size < 2) {
            return false;
        }
        return sameInt(ring.get((index + 1) % size), partner.ordinal())
            || sameInt(ring.get((index + size - 1) % size), partner.ordinal());
    }

    public static double collectRadius(float power) {
        return Math.min(16.0D, 4.0D + 2.0D * power);
    }

    public static int shootInterval(float power) {
        return Math.max(8, Math.round(30.0F / power));
    }

    public static double shootRange(float power) {
        return Math.min(16.0D, 8.0D + power);
    }

    public static int shootTargets(float power) {
        return power >= 2.0F ? 2 : 1;
    }

    public static int healInterval(float power) {
        return Math.max(20, Math.round(60.0F / power));
    }

    public static boolean healCleanses(float power) {
        return power >= 2.0F;
    }

    public static boolean healAbsorbs(float power) {
        return power >= 3.0F;
    }

    public static int lightLevel(float power) {
        return Math.min(15, 10 + Math.round(power));
    }

    public static double glowRadius(float power) {
        return Math.min(27.0D, 1.5D * (6.0D + 2.0D * power));
    }

    public static double spawnRadius(float power) {
        return Math.min(32.0D, 2.0D * glowRadius(power));
    }

    public static int shieldCooldown(float power, boolean combo) {
        float ticks = 160.0F / power;
        if (combo) {
            ticks *= 0.6F;
        }
        return Math.max(20, Math.round(ticks));
    }

    public static boolean shieldAbsorbs(float power) {
        return power >= 2.0F;
    }

    public static int repairInterval(float power) {
        return Math.max(5, Math.round(40.0F / power));
    }

    public static double cometSpeed(float power) {
        return Math.min(0.4D, 0.08D * power);
    }

    public static double cometStep(float power) {
        return power > 0.0F ? 0.5D : 0.0D;
    }

    public static float magicResist(float power) {
        ControllerConfig config = ControllerConfig.get();
        return Math.max(
            0.0F,
            Math.min((float) config.orbitMagicResistCap(), (float) config.orbitMagicResistPerStrength() * power));
    }

    /** Detail line of one role for the pedestal and the Planetarium, or empty when absent. */
    public static String detail(List<Integer> ring, OrbitRole role) {
        if (role == null) {
            return "";
        }
        float strength = power(ring)[role.ordinal()];
        if (strength <= 0.0F) {
            return "";
        }
        String value = OrbitText.fmt(strength);
        switch (role) {
            case COLLECT:
                return OrbitText
                    .tr("scc.orbit.detail.collect", value, OrbitText.fmt((float) collectRadius(strength)));
            case SHOOT:
                return OrbitText.tr(
                    "scc.orbit.detail.shoot",
                    value,
                    OrbitText.fmt(shootInterval(strength) / 20.0F),
                    OrbitText.fmt((float) shootRange(strength)))
                    + (shootTargets(strength) > 1 ? OrbitText.tr("scc.orbit.detail.pierce") : "");
            case HEAL:
                return OrbitText.tr("scc.orbit.detail.heal", value, OrbitText.fmt(healInterval(strength) / 20.0F))
                    + (healCleanses(strength) ? OrbitText.tr("scc.orbit.detail.cleanse") : "")
                    + (healAbsorbs(strength) ? OrbitText.tr("scc.orbit.detail.absorb") : "");
            case LIGHT:
                return OrbitText.tr(
                    "scc.orbit.detail.light",
                    value,
                    Integer.valueOf(lightLevel(strength)),
                    OrbitText.fmt((float) glowRadius(strength)),
                    OrbitText.fmt((float) spawnRadius(strength)));
            case SHIELD:
                return OrbitText.tr(
                    "scc.orbit.detail.shield",
                    value,
                    OrbitText.fmt(shieldCooldown(strength, combo(ring, HEAL, SHIELD)) / 20.0F))
                    + (shieldAbsorbs(strength) ? OrbitText.tr("scc.orbit.detail.absorb") : "");
            case REPAIR:
                return OrbitText.tr("scc.orbit.detail.repair", value, OrbitText.fmt(repairInterval(strength) / 20.0F));
            case COMET:
                return OrbitText.tr(
                    "scc.orbit.detail.comet",
                    value,
                    Integer.valueOf((int) Math.round(cometSpeed(strength) * 100.0D)));
            case MAGIC:
                return OrbitText.tr("scc.orbit.detail.magic", value, OrbitText.fmt(magicResist(strength)));
            default:
                return "";
        }
    }
}
