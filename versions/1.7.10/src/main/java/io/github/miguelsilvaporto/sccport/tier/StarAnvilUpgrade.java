package io.github.miguelsilvaporto.sccport.tier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Data-only catalogue of the Star Anvil operations from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), {@code de/scc/calculator/gear/StarAnvilMenu.java}, {@code StellarGear.java},
 * {@code GearEffect.java} and the {@code star_anvil} recipe JSON files.
 *
 * The Star Anvil block, Stellar Gear items and Star Cores are not part of this port yet. Keeping
 * the table here makes the future Star Anvil task a matter of wiring items to this data, and lets
 * the gate test prove none of these outputs are reachable through the crafting table meanwhile.
 *
 * There are 42 waypoints in this table: 8 gear items x 5 tier steps (40), Star Wings (chestplate
 * tier 5 + elytra -> same chestplate with wings) and Omni Mining (Stellar Drill + Omni Mining
 * Upgrade -> same drill with omni mining). Chronon resonance is not an item transformation; it is
 * the blade's n-th stat operation costing n Chronon with a default cap of 50.
 */
public final class StarAnvilUpgrade {

    public static final String STATION_ID = "scc:star_anvil";
    public static final String STELLAR_STEEL_ID = "scc:stellar_steel_ingot";
    public static final String ELYTRA_ID = "minecraft:elytra";
    public static final String OMNI_MINING_UPGRADE_ID = "scc:omni_mining_upgrade";
    public static final String CHRONON_ID = "scc:chronon";
    public static final String STELLAR_DRILL_ID = "scc:stellar_drill";
    public static final String STELLAR_BLADE_ID = "scc:stellar_blade";
    public static final String STELLAR_CHESTPLATE_ID = "scc:stellar_exo_chestplate";

    /** Server default {@code chrononResonanceMax}; 0 disables resonance, negative means no cap. */
    public static final int DEFAULT_RESONANCE_CAP = 50;

    public static final String[] GEAR_IDS = { "scc:stellar_drill", "scc:stellar_blade", "scc:stellar_bow",
        "scc:stellar_exo_helmet", "scc:stellar_exo_chestplate", "scc:stellar_exo_leggings", "scc:stellar_exo_boots",
        "scc:star_shield" };

    public static final String[] STAR_CORE_IDS = { "scc:star_core_red_dwarf", "scc:star_core_yellow_star",
        "scc:star_core_blue_giant", "scc:star_core_neutron_star", "scc:star_core_singularity" };

    public enum Kind {
        /** Gear item + matching next-tier Star Core -> same gear at the next tier. */
        TIER_UPGRADE,
        /** Tier 5 Stellar Exo Chestplate + minecraft:elytra -> same chestplate with Star Wings. */
        STAR_WINGS,
        /** Stellar Drill + Omni Mining Upgrade -> same drill with Omni Mining. */
        OMNI_MINING
    }

    public static final class Entry {

        private final String id;
        private final Kind kind;
        private final String inputItemId;
        private final int inputTier;
        private final String catalystItemId;
        private final int outputTier;
        private final String outputItemId;

        private Entry(String id, Kind kind, String inputItemId, int inputTier, String catalystItemId, int outputTier,
            String outputItemId) {
            this.id = id;
            this.kind = kind;
            this.inputItemId = inputItemId;
            this.inputTier = inputTier;
            this.catalystItemId = catalystItemId;
            this.outputTier = outputTier;
            this.outputItemId = outputItemId;
        }

        public String id() {
            return id;
        }

        public Kind kind() {
            return kind;
        }

        public String inputItemId() {
            return inputItemId;
        }

        /** Tier before the operation (0..5); 0 for gear items that start unupgraded. */
        public int inputTier() {
            return inputTier;
        }

        public String catalystItemId() {
            return catalystItemId;
        }

        public int outputTier() {
            return outputTier;
        }

        public String outputItemId() {
            return outputItemId;
        }

        public SccTier inputSccTier() {
            return inputTier > 0 ? SccTier.values()[inputTier] : null;
        }

        public SccTier outputSccTier() {
            return outputTier > 0 ? SccTier.values()[outputTier] : null;
        }
    }

    private static final List<Entry> ENTRIES;
    private static final Set<String> OUTPUT_IDS;

    static {
        List<Entry> entries = new ArrayList<Entry>();
        for (String gearId : GEAR_IDS) {
            for (int tier = 1; tier <= SccTier.values().length - 1; tier++) {
                String coreId = STAR_CORE_IDS[tier - 1];
                entries.add(
                    new Entry(gearId + "_tier_" + tier, Kind.TIER_UPGRADE, gearId, tier - 1, coreId, tier, gearId));
            }
        }
        entries.add(
            new Entry(
                STELLAR_CHESTPLATE_ID + "_wings",
                Kind.STAR_WINGS,
                STELLAR_CHESTPLATE_ID,
                5,
                ELYTRA_ID,
                5,
                STELLAR_CHESTPLATE_ID));
        entries.add(
            new Entry(
                STELLAR_DRILL_ID + "_omni_mining",
                Kind.OMNI_MINING,
                STELLAR_DRILL_ID,
                0,
                OMNI_MINING_UPGRADE_ID,
                0,
                STELLAR_DRILL_ID));
        ENTRIES = Collections.unmodifiableList(entries);
        Set<String> outputs = new LinkedHashSet<String>();
        for (Entry entry : entries) {
            outputs.add(entry.outputItemId);
        }
        // Star Cores are only consumed here and are not crafting-table outputs of this port either.
        outputs.addAll(java.util.Arrays.asList(STAR_CORE_IDS));
        outputs.add(STELLAR_STEEL_ID);
        OUTPUT_IDS = Collections.unmodifiableSet(outputs);
    }

    private StarAnvilUpgrade() {}

    public static List<Entry> all() {
        return ENTRIES;
    }

    /**
     * Item ids that the original gates behind the Star Anvil / Star Forge (gear, Star Cores,
     * Stellar Steel). No crafting-table recipe in {@link SccRecipes} may output one of these.
     */
    public static Set<String> starGatedItemIds() {
        return OUTPUT_IDS;
    }

    /** Gear ids alone, in catalogue order. */
    public static List<String> gearIds() {
        return Collections.unmodifiableList(java.util.Arrays.asList(GEAR_IDS));
    }

    public static String resonanceCatalystId() {
        return CHRONON_ID;
    }

    public static boolean canResonate(int currentResonance, int cap) {
        if (cap == 0 || currentResonance < 0) {
            return false;
        }
        return cap < 0 || currentResonance < cap;
    }

    /** Cost to go from {@code currentResonance} to {@code currentResonance + 1}. */
    public static int resonanceCost(int currentResonance) {
        return Math.max(0, currentResonance) + 1;
    }
}
