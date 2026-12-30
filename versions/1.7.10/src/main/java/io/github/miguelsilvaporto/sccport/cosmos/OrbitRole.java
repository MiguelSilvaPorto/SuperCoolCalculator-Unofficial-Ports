/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Orbit satellite roles and formulas adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/OrbitRole.java. Pure static formulas so every number can be tested without a world.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.Locale;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

/** The eight satellite roles, their colours and the documented power formulas. */
public enum OrbitRole {

    COLLECT(6019178),
    SHOOT(15753290),
    HEAL(16095944),
    LIGHT(16767334),
    SHIELD(6200319),
    REPAIR(16751164),
    COMET(15266047),
    MAGIC(12160255);

    public final int color;

    OrbitRole(int color) {
        this.color = color;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String titleKey() {
        return "scc.orbit.role." + id();
    }

    public String descKey() {
        return "scc.orbit.role." + id() + ".desc";
    }

    public static OrbitRole byOrdinal(int ordinal) {
        OrbitRole[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }

    public static boolean has(int[] ring, OrbitRole role) {
        return power(ring, role) > 0.0D;
    }

    /** Number of circular neighbours with the same role (0, 1 or 2). */
    public static int sameNeighbours(int[] ring, int index) {
        if (ring == null || index < 0 || index >= ring.length || ring[index] < 0) {
            return 0;
        }
        int n = ring.length;
        int count = 0;
        if (n > 1 && ring[(index + n - 1) % n] == ring[index]) {
            count++;
        }
        if (n > 1 && ring[(index + 1) % n] == ring[index]) {
            count++;
        }
        return count;
    }

    /** At least four satellites and no role twice. */
    public static boolean full(int[] ring) {
        if (ring == null || ring.length < 4) {
            return false;
        }
        int seen = 0;
        int count = 0;
        for (int value : ring) {
            if (value < 0 || value >= values().length) {
                continue;
            }
            int bit = 1 << value;
            if ((seen & bit) != 0) {
                return false;
            }
            seen |= bit;
            count++;
        }
        return count >= 4;
    }

    public static boolean adjacent(int[] ring, int firstIndex, int secondIndex) {
        if (ring == null || ring.length < 2) {
            return false;
        }
        int n = ring.length;
        int a = Math.floorMod(firstIndex, n);
        int b = Math.floorMod(secondIndex, n);
        return a != b && ((a + 1) % n == b || (b + 1) % n == a);
    }

    public static boolean combo(int[] ring, OrbitRole a, OrbitRole b) {
        if (ring == null || a == null || b == null) {
            return false;
        }
        for (int i = 0; i < ring.length; i++) {
            if (ring[i] != a.ordinal()) {
                continue;
            }
            for (int j = 0; j < ring.length; j++) {
                if (ring[j] == b.ordinal() && adjacent(ring, i, j)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean inCombo(int[] ring, int index) {
        if (ring == null || index < 0 || index >= ring.length) {
            return false;
        }
        OrbitRole role = byOrdinal(ring[index]);
        if (role == null) {
            return false;
        }
        if (role == SHOOT) {
            return combo(ring, SHOOT, LIGHT);
        }
        if (role == LIGHT) {
            return combo(ring, SHOOT, LIGHT);
        }
        if (role == HEAL) {
            return combo(ring, HEAL, SHIELD);
        }
        if (role == SHIELD) {
            return combo(ring, HEAL, SHIELD);
        }
        return false;
    }

    /** Sum of each satellite of that role: 1 + 0.35 per same neighbour; full formation ×1.2. */
    public static double power(int[] ring, OrbitRole role) {
        if (ring == null || role == null) {
            return 0.0D;
        }
        double total = 0.0D;
        for (int i = 0; i < ring.length; i++) {
            if (ring[i] == role.ordinal()) {
                total += 1.0D + 0.35D * sameNeighbours(ring, i);
            }
        }
        if (total > 0.0D && full(ring)) {
            total *= 1.2D;
        }
        return total;
    }

    public static double powerAt(int[] ring, int index) {
        if (ring == null || index < 0 || index >= ring.length || ring[index] < 0) {
            return 0.0D;
        }
        double value = 1.0D + 0.35D * sameNeighbours(ring, index);
        return full(ring) ? value * 1.2D : value;
    }

    // ---- Formulas -----------------------------------------------------------------------

    public static double collectRadius(double p) {
        return Math.min(16.0D, 4.0D + 2.0D * p);
    }

    public static int shootInterval(double p) {
        return Math.max(8, (int) Math.round(30.0D / Math.max(0.0001D, p)));
    }

    public static double shootRange(double p) {
        return Math.min(16.0D, 8.0D + p);
    }

    public static int shootTargets(double p) {
        return p >= 2.0D ? 2 : 1;
    }

    public static int healInterval(double p) {
        return Math.max(20, (int) Math.round(60.0D / Math.max(0.0001D, p)));
    }

    public static boolean healCleanses(double p) {
        return p >= 2.0D;
    }

    public static boolean healAbsorbs(double p) {
        return p >= 3.0D;
    }

    public static int lightLevel(double p) {
        return (int) Math.min(15.0D, 10.0D + Math.round(p));
    }

    public static double glowRadius(double p) {
        return Math.min(27.0D, 1.5D * (6.0D + 2.0D * p));
    }

    public static double spawnRadius(double p) {
        return Math.min(32.0D, 2.0D * glowRadius(p));
    }

    public static int shieldCooldown(double p, boolean comboHealShield) {
        return Math.max(20, (int) Math.round(160.0D / Math.max(0.0001D, p) * (comboHealShield ? 0.6D : 1.0D)));
    }

    public static boolean shieldAbsorbs(double p) {
        return p >= 2.0D;
    }

    public static int repairInterval(double p) {
        return Math.max(5, (int) Math.round(40.0D / Math.max(0.0001D, p)));
    }

    public static double cometSpeed(double p) {
        return Math.min(0.4D, 0.08D * p);
    }

    public static double cometStep(double p) {
        return p > 0.0D ? 0.5D : 0.0D;
    }

    public static double magicResist(double p) {
        ControllerConfig config = ControllerConfig.get();
        double resist = config.orbitMagicResistPerStrength() * p;
        return Math.max(0.0D, Math.min((double) config.orbitMagicResistCap(), resist));
    }

    /** Two decimals without trailing zeros, matching the original detail lines. */
    public static String fmt(double value) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        if (text.endsWith("00")) {
            return text.substring(0, text.length() - 3);
        }
        if (text.endsWith("0")) {
            return text.substring(0, text.length() - 2);
        }
        return text;
    }

    /** Detail line shown on the pedestal and planetarium for one role present in the ring. */
    public static String detail(int[] ring, OrbitRole role) {
        double p = power(ring, role);
        if (p <= 0.0D) {
            return "";
        }
        String text;
        switch (role) {
            case COLLECT:
                text = CosmosText.trf(
                    "scc.orbit.detail.collect",
                    "Collector x%s: items and XP within %s blocks",
                    fmt(p),
                    fmt(collectRadius(p)));
                break;
            case SHOOT:
                text = CosmosText.trf(
                    "scc.orbit.detail.shoot",
                    "Gunner x%s: a star bolt (2 hearts) every %s s, range %s",
                    fmt(p),
                    fmt(shootInterval(p) / 20.0D),
                    fmt(shootRange(p)));
                if (shootTargets(p) >= 2) {
                    text += CosmosText.tr("scc.orbit.detail.pierce", ", pierces a second target");
                }
                break;
            case HEAL:
                text = CosmosText.trf(
                    "scc.orbit.detail.heal",
                    "Healer x%s: half a heart every %s s",
                    fmt(p),
                    fmt(healInterval(p) / 20.0D));
                if (healCleanses(p)) {
                    text += CosmosText.tr("scc.orbit.detail.cleanse", ", removes a harmful effect every 30 s");
                }
                if (healAbsorbs(p)) {
                    text += CosmosText.tr("scc.orbit.detail.absorb", ", 2 hearts of absorption");
                }
                break;
            case LIGHT:
                text = CosmosText.trf(
                    "scc.orbit.detail.light",
                    "Lantern x%s: light level %s, enemies glow within %s blocks, no monster spawns within %s",
                    fmt(p),
                    Integer.valueOf(lightLevel(p)),
                    fmt(glowRadius(p)),
                    fmt(spawnRadius(p)));
                break;
            case SHIELD:
                text = CosmosText.trf(
                    "scc.orbit.detail.shield",
                    "Shield x%s: catches a projectile every %s s",
                    fmt(p),
                    fmt(shieldCooldown(p, combo(ring, HEAL, SHIELD)) / 20.0D));
                if (shieldAbsorbs(p)) {
                    text += CosmosText.tr("scc.orbit.detail.absorb", ", 2 hearts of absorption");
                }
                break;
            case REPAIR:
                text = CosmosText.trf(
                    "scc.orbit.detail.repair",
                    "Repair x%s: 1 durability every %s s on each worn and held item",
                    fmt(p),
                    fmt(repairInterval(p) / 20.0D));
                break;
            case COMET:
                text = CosmosText.trf(
                    "scc.orbit.detail.comet",
                    "Comet x%s: +%s%% speed, step assist",
                    fmt(p),
                    fmt(cometSpeed(p) * 100.0D));
                break;
            case MAGIC:
                text = CosmosText.trf(
                    "scc.orbit.detail.magic",
                    "Magic Ward x%s: %s%% less magic damage",
                    fmt(p),
                    fmt(magicResist(p)));
                break;
            default:
                text = "";
        }
        return text;
    }
}
