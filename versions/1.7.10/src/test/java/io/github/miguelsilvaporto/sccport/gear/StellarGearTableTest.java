package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Reads the original 1.7.3 value table from src/test/resources/stellar-gear-table.tsv and
 * compares it with every table in the port. Editing a constant without updating the
 * table (or the other way round) fails this test.
 */
class StellarGearTableTest {

    @Test
    void fixedScalarAndTierTablesMatchTheOriginalTable() throws Exception {
        Map<String, String[]> rows = readRows();
        Map<String, double[]> actual = new LinkedHashMap<String, double[]>();
        actual.put("MAX_TIER", d(StellarGear.MAX_TIER));
        actual.put("FE_BLOCK", d(StellarGear.FE_BLOCK));
        actual.put("FE_SMELT", d(StellarGear.FE_SMELT));
        actual.put("FE_NETWORK", d(StellarGear.FE_NETWORK));
        actual.put("FE_VEIN", d(StellarGear.FE_VEIN));
        actual.put("VEIN_MAX", d(StellarGear.VEIN_MAX));
        actual.put("FE_HIT", d(StellarGear.FE_HIT));
        actual.put("FE_FLASH", d(StellarGear.FE_FLASH));
        actual.put("FE_SICKLE", d(StellarGear.FE_SICKLE));
        actual.put("FE_GRAVITY", d(StellarGear.FE_GRAVITY));
        actual.put("FE_TIMESTOP", d(StellarGear.FE_TIMESTOP));
        actual.put("CD_FLASH", d(StellarGear.CD_FLASH));
        actual.put("CD_SICKLE", d(StellarGear.CD_SICKLE));
        actual.put("CD_GRAVITY", d(StellarGear.CD_GRAVITY));
        actual.put("CD_TIMESTOP", d(StellarGear.CD_TIMESTOP));
        actual.put("TIMESTOP_TICKS", d(StellarGear.TIMESTOP_TICKS));
        actual.put("TIMESTOP_CHARGE", d(StellarGear.TIMESTOP_CHARGE));
        actual.put("FE_ARROW", d(StellarGear.FE_ARROW));
        actual.put("FE_EMBER_SHOT", d(StellarGear.FE_EMBER_SHOT));
        actual.put("FE_VOLLEY", d(StellarGear.FE_VOLLEY));
        actual.put("FE_BOLT", d(StellarGear.FE_BOLT));
        actual.put("FE_GRAVITY_ARROW", d(StellarGear.FE_GRAVITY_ARROW));
        actual.put("FE_SEEK", d(StellarGear.FE_SEEK));
        actual.put("CD_GRAVITY_ARROW", d(StellarGear.CD_GRAVITY_ARROW));
        actual.put("EXO_KNOCKBACK", d(StellarGear.EXO_KNOCKBACK));
        actual.put("HEAT_FIRE_FACTOR", d(StellarGear.HEAT_FIRE_FACTOR));
        actual.put("FE_HEAT", d(StellarGear.FE_HEAT));
        actual.put("SHIELD_MAX", d(StellarGear.SHIELD_MAX));
        actual.put("SHIELD_RECHARGE", d(StellarGear.SHIELD_RECHARGE));
        actual.put("FE_SHIELD", d(StellarGear.FE_SHIELD));
        actual.put("FE_CLING", d(StellarGear.FE_CLING));
        actual.put("FE_FALL", d(StellarGear.FE_FALL));
        actual.put("HORIZON_RANGE", d(StellarGear.HORIZON_RANGE));
        actual.put("FE_HORIZON", d(StellarGear.FE_HORIZON));
        actual.put("FE_FLIGHT", d(StellarGear.FE_FLIGHT));
        actual.put("FE_WINGS_GLIDE", d(StellarGear.FE_WINGS_GLIDE));
        actual.put("MODE_WIDE", d(StellarGear.MODE_WIDE));
        actual.put("MODE_DEEP", d(StellarGear.MODE_DEEP));
        actual.put("MODE_FORTUNE", d(StellarGear.MODE_FORTUNE));
        actual.put("MODE_HUGE", d(StellarGear.MODE_HUGE));
        actual.put("MODE_BOW_ARC", d(StellarGear.MODE_BOW_ARC));
        actual.put("MODE_BOW_TARGET_SHIFT", d(StellarGear.MODE_BOW_TARGET_SHIFT));
        actual.put("MODE_BOW_TARGET_MASK", d(StellarGear.MODE_BOW_TARGET_MASK));
        actual.put("TARGET_HOSTILE", d(StellarGear.TARGET_HOSTILE));
        actual.put("TARGET_PASSIVE", d(StellarGear.TARGET_PASSIVE));
        actual.put("TARGET_ALL", d(StellarGear.TARGET_ALL));
        actual.put("TARGET_OFF", d(StellarGear.TARGET_OFF));
        actual.put("MODE_WINGS", d(StellarGear.MODE_WINGS));
        actual.put("MODE_WINGS_ELYTRA", d(StellarGear.MODE_WINGS_ELYTRA));
        actual.put("MODE_WINGS_BOOST_SHIFT", d(StellarGear.MODE_WINGS_BOOST_SHIFT));
        actual.put("MODE_WINGS_BOOST_MASK", d(StellarGear.MODE_WINGS_BOOST_MASK));
        actual.put("MODE_OMNI", d(StellarGear.MODE_OMNI));
        actual.put("RESONANCE_DAMAGE", d(StellarGear.RESONANCE_DAMAGE));
        actual.put("BUDGET", array(GearModules.BUDGET));
        actual.put("CAPACITY", array(StellarGear.CAPACITY));
        actual.put("CHARGE_RATE", array(StellarGear.CHARGE_RATE));
        actual.put("DRILL_SPEED", array(StellarGear.DRILL_SPEED));
        actual.put("BLADE_DAMAGE", array(StellarGear.BLADE_DAMAGE));
        actual.put("HULL", array(StellarGear.HULL));
        actual.put("FE_HULL", array(StellarGear.FE_HULL));
        actual.put("BOW_DRAW", array(StellarGear.BOW_DRAW));
        actual.put("BOW_DAMAGE", array(StellarGear.BOW_DAMAGE));
        actual.put("EXO_DEFENSE", array(StellarGear.EXO_DEFENSE));
        actual.put("EXO_TOUGHNESS", array(StellarGear.EXO_TOUGHNESS));
        actual.put("SOLAR_RATE", array(StellarGear.SOLAR_RATE));
        actual.put("FE_WINGS_BOOST", array(StellarGear.FE_WINGS_BOOST));
        actual.put("WINGS_BOOST_SPEED", array(StellarGear.WINGS_BOOST_SPEED));
        actual.put("WINGS_BOOST_PULL", array(StellarGear.WINGS_BOOST_PULL));
        actual.put("STAR_SIGHT_RANGE", array(GearModules.STAR_SIGHT_RANGE));
        actual.put("VITALITY_HP", d(GearModules.VITALITY_HP));
        actual.put("SPEED_BONUS", d(GearModules.SPEED_BONUS));
        actual.put("JUMP_BONUS", d(GearModules.JUMP_BONUS));
        actual.put("STEP_BONUS", d(GearModules.STEP_BONUS));
        actual.put("SHARP_DAMAGE", d(GearModules.SHARP_DAMAGE));
        actual.put("ARMOR_BREAK", d(GearModules.ARMOR_BREAK));
        actual.put("CRIT_CHANCE", d(GearModules.CRIT_CHANCE));
        actual.put("POWER_BONUS", d(GearModules.POWER_BONUS));
        actual.put("QUICK_DRAW_TICKS", d(GearModules.QUICK_DRAW_TICKS));
        actual.put("FE_CLARITY", d(GearModules.FE_CLARITY));
        actual.put("FE_DETOX", d(GearModules.FE_DETOX));
        actual.put("FE_BREATH", d(GearModules.FE_BREATH));
        actual.put("FE_STAR_SIGHT", d(GearModules.FE_STAR_SIGHT));
        actual.put("FE_VITALITY", d(GearModules.FE_VITALITY));
        actual.put("FE_REGEN", d(GearModules.FE_REGEN));
        actual.put("FE_SPEED", d(GearModules.FE_SPEED));
        actual.put("FE_JUMP", d(GearModules.FE_JUMP));
        actual.put("FE_STEP", d(GearModules.FE_STEP));
        actual.put("FE_WATER_WALK", d(GearModules.FE_WATER_WALK));
        actual.put("FE_SHARP", d(GearModules.FE_SHARP));
        actual.put("FE_ARMOR_BREAK", d(GearModules.FE_ARMOR_BREAK));
        actual.put("FE_CRIT", d(GearModules.FE_CRIT));
        actual.put("FE_EFFICIENCY", d(GearModules.FE_EFFICIENCY));
        actual.put("FE_LIGHT", d(GearModules.FE_LIGHT));
        actual.put("FE_POWER", d(GearModules.FE_POWER));

        int checked = 0;
        for (Map.Entry<String, String[]> row : rows.entrySet()) {
            if (!row.getKey()
                .startsWith("SCALAR:")) {
                continue;
            }
            String key = row.getKey()
                .substring("SCALAR:".length());
            if ("TIER_IDS".equals(key)) {
                assertArrayEquals(StellarGear.TIER_IDS, row.getValue());
                checked++;
                continue;
            }
            if ("LANG_TIER_IDS".equals(key)) {
                assertArrayEquals(StellarGear.LANG_TIER_IDS, row.getValue());
                checked++;
                continue;
            }
            double[] expected = new double[row.getValue().length];
            for (int i = 0; i < expected.length; i++) {
                expected[i] = Double.parseDouble(row.getValue()[i]);
            }
            double[] got = actual.get(key);
            assertNotNull(got, "No port constant registered for table key " + key);
            assertEquals(expected.length, got.length, key + " length");
            for (int i = 0; i < expected.length; i++) {
                assertEquals(expected[i], got[i], 1.0E-6D * Math.max(1.0D, Math.abs(expected[i])), key + "[" + i + "]");
            }
            checked++;
        }
        assertEquals(actual.size() + 2, checked, "every port scalar and both tier id rows must be in the table");
    }

    @Test
    void effectTableMatchesOrdinalKindTierAndToggle() throws Exception {
        Map<String, String[]> rows = readRows();
        GearEffect[] values = GearEffect.values();
        int checked = 0;
        for (Map.Entry<String, String[]> row : rows.entrySet()) {
            if (!row.getKey()
                .startsWith("EFFECT:")) {
                continue;
            }
            String[] cells = row.getValue();
            int ordinal = Integer.parseInt(cells[0]);
            GearEffect effect = GearEffect.byOrdinal(ordinal);
            assertNotNull(effect, "ordinal " + ordinal);
            assertEquals(cells[1], effect.id);
            assertEquals(GearEffect.Kind.valueOf(cells[2]), effect.kind);
            assertEquals(Integer.parseInt(cells[3]), effect.tier);
            assertEquals(Boolean.parseBoolean(cells[4]), effect.toggleable);
            assertEquals(1 << ordinal, effect.bit());
            assertEquals(effect, GearEffect.byId(effect.id));
            checked++;
        }
        assertEquals(values.length, checked, "effect table covers every enum constant");
        for (GearEffect.Kind kind : GearEffect.Kind.values()) {
            List<GearEffect> list = GearEffect.of(kind);
            for (int i = 1; i < list.size(); i++) {
                assertTrue(list.get(i - 1).tier <= list.get(i).tier, "sorted by tier for " + kind);
            }
        }
    }

    @Test
    void moduleTableMatchesMaxLoadForgeTierAndKinds() throws Exception {
        Map<String, String[]> rows = readRows();
        int checked = 0;
        for (Map.Entry<String, String[]> row : rows.entrySet()) {
            if (!row.getKey()
                .startsWith("MODULE:")) {
                continue;
            }
            String[] cells = row.getValue();
            StellarModule module = StellarModule.valueOf(cells[0]);
            assertEquals(module.name(), cells[0]);
            assertEquals(
                module.name()
                    .toLowerCase(Locale.ROOT),
                module.id);
            assertEquals(Integer.parseInt(cells[1]), module.max(), module.id + " max");
            assertEquals(Integer.parseInt(cells[2]), module.load, module.id + " load");
            assertEquals(Integer.parseInt(cells[3]), module.forgeTier, module.id + " forge tier");
            Set<GearEffect.Kind> expected = EnumSet.noneOf(GearEffect.Kind.class);
            for (String kind : cells[4].split(",")) {
                expected.add(GearEffect.Kind.valueOf(kind));
            }
            assertEquals(expected, module.kinds(), module.id + " kinds");
            assertEquals(module, StellarModule.byId(module.id));
            for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
                int max = module.max();
                int expectedCap = Math.max(1, Math.min(max, (max * (tier + 1) + 5) / 6));
                assertEquals(expectedCap, module.cap(tier), module.id + " cap at tier " + tier);
            }
            checked++;
        }
        assertEquals(StellarModule.values().length, checked, "module table covers every enum constant");
        assertEquals(3, StellarModule.LOOTING.max());
        assertEquals(3, StellarModule.FORTUNE.max());
        for (StellarModule module : StellarModule.values()) {
            for (GearEffect.Kind kind : GearEffect.Kind.values()) {
                assertEquals(
                    module.kinds()
                        .contains(kind),
                    StellarModule.of(kind)
                        .contains(module),
                    module.id + " fits " + kind);
            }
        }
    }

    @Test
    void moduleBudgetAndTierSlotsMatchOriginal() {
        assertArrayEquals(new int[] { 4, 8, 12, 16, 20, 26 }, GearModules.BUDGET);
        assertEquals(StellarGear.MAX_TIER + 1, StellarGear.CAPACITY.length);
        assertEquals(StellarGear.MAX_TIER + 1, StellarGear.TIER_IDS.length);
        assertEquals(StellarGear.MAX_TIER + 1, GearModules.BUDGET.length);
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            if (tier < StellarGear.MAX_TIER) {
                assertTrue(GearModules.BUDGET[tier] < GearModules.BUDGET[tier + 1]);
            }
            assertNotNull(StellarGear.TIER_IDS[tier]);
            assertTrue(StellarGear.CAPACITY[tier] > 0);
        }
        assertFalse(StellarGear.CAPACITY[0] > StellarGear.CAPACITY[5]);
    }

    private static double[] d(double value) {
        return new double[] { value };
    }

    private static double[] array(int[] values) {
        double[] result = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = values[i];
        }
        return result;
    }

    private static double[] array(float[] values) {
        double[] result = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = values[i];
        }
        return result;
    }

    private static double[] array(double[] values) {
        return values.clone();
    }

    private static Map<String, String[]> readRows() throws Exception {
        Map<String, String[]> shaped = new LinkedHashMap<String, String[]>();
        InputStream stream = StellarGearTableTest.class.getResourceAsStream("/stellar-gear-table.tsv");
        assertNotNull(stream, "stellar-gear-table.tsv on test classpath");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t", -1);
                if ("SCALAR".equals(parts[0])) {
                    String[] v = new String[parts.length - 2];
                    System.arraycopy(parts, 2, v, 0, v.length);
                    shaped.put("SCALAR:" + parts[1], v);
                } else {
                    String[] v = new String[parts.length - 1];
                    System.arraycopy(parts, 1, v, 0, v.length);
                    shaped.put(parts[0] + ":" + parts[1] + ":" + shaped.size(), v);
                }
            }
        }
        return shaped;
    }
}
