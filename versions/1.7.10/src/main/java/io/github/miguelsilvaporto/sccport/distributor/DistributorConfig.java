/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server settings and pack/player classification rules of the Stellar Distributor, adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) SccServerConfig and BlockTags.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraftforge.common.config.Configuration;

import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Distributor balance values and the per block / per mod / per type classification rules. */
public final class DistributorConfig {

    public static final String CATEGORY_DISTRIBUTOR = "distributor";
    public static final String CATEGORY_CLASSIFY = "classify";
    public static final String RULES_KEY = "rules";

    private static final int[] DEFAULT_RATES = { 2000, 8000, 32000, 128000, 512000, 0 };
    private static final int[] DEFAULT_TARGETS = { 16, 32, 64, 128, 256, 1024 };

    private static int[] rates = DEFAULT_RATES.clone();
    private static int[] targets = DEFAULT_TARGETS.clone();
    private static int baseCost = 400;
    private static int targetCost = 10;
    private static int lossFree = 16;
    private static int lossStep = 16;
    private static int lossMax = 10;
    private static int infiniteLoss = 15;
    private static int dimensionalLoss = 25;

    private static final EnergyPolicy POLICY = new EnergyPolicy();
    private static Configuration configFile;

    private DistributorConfig() {}

    public static EnergyPolicy policy() {
        return POLICY;
    }

    /** Loads the config file; also accepts null, keeping defaults (tests, missing file). */
    public static void load(File file) {
        if (file == null) {
            resetValues();
            return;
        }
        try {
            Configuration config = new Configuration(file);
            config.load();
            install(config);
            if (config.hasChanged()) {
                config.save();
            }
        } catch (Throwable ignored) {
            resetValues();
        }
    }

    /** Loads from an already opened Configuration (used by tests and by {@link #load(File)}). */
    public static void install(Configuration config) {
        resetValues();
        configFile = config;
        if (config == null) {
            return;
        }
        config.setCategoryComment(CATEGORY_DISTRIBUTOR, "Stellar Distributor balance values (FE per tick).");
        for (SccTier tier : SccTier.values()) {
            String suffix = camel(tier);
            int rate = config.getInt(
                "distRate" + suffix,
                CATEGORY_DISTRIBUTOR,
                DEFAULT_RATES[tier.ordinal()],
                0,
                Integer.MAX_VALUE,
                "FE/t throughput of the " + tier.id() + " distributor; 0 = unlimited.");
            int limit = config.getInt(
                "distTargets" + suffix,
                CATEGORY_DISTRIBUTOR,
                DEFAULT_TARGETS[tier.ordinal()],
                1,
                1024,
                "Maximum blocks supplied by the " + tier.id() + " distributor.");
            rates[tier.ordinal()] = Math.max(0, rate);
            targets[tier.ordinal()] = Math.max(1, Math.min(1024, limit));
        }
        baseCost = config.getInt(
            "distBaseCost",
            CATEGORY_DISTRIBUTOR,
            400,
            0,
            Integer.MAX_VALUE,
            "Base cost in hundredths of FE per tick (400 = 4 FE/t).");
        targetCost = config.getInt(
            "distTargetCost",
            CATEGORY_DISTRIBUTOR,
            10,
            0,
            Integer.MAX_VALUE,
            "Cost per supplied block in hundredths of FE per tick (10 = 0.1 FE/t).");
        lossFree = config
            .getInt("distLossFree", CATEGORY_DISTRIBUTOR, 16, 0, 10000, "Free distance in blocks (no loss).");
        lossStep = config.getInt(
            "distLossStep",
            CATEGORY_DISTRIBUTOR,
            16,
            1,
            10000,
            "Every this many blocks beyond distLossFree adds 1% loss.");
        lossMax = clampPercent(
            config.getInt(
                "distLossMax",
                CATEGORY_DISTRIBUTOR,
                10,
                0,
                90,
                "Maximum distance loss inside a dimension (%)."));
        infiniteLoss = clampPercent(
            config.getInt(
                "distInfiniteLoss",
                CATEGORY_DISTRIBUTOR,
                15,
                0,
                90,
                "Loss beyond 256 blocks with Infinite or Dimensional range (%)."));
        dimensionalLoss = clampPercent(
            config.getInt(
                "distDimensionalLoss",
                CATEGORY_DISTRIBUTOR,
                25,
                0,
                90,
                "Loss when supplying another dimension (%)."));

        config.setCategoryComment(
            CATEGORY_CLASSIFY,
            "Classification rules: mod:<modid>=always machine|always battery|never, "
                + "block:<modid>:<registry>[:meta]=always machine|always battery|never.");
        String[] lines = config.getStringList(
            RULES_KEY,
            CATEGORY_CLASSIFY,
            new String[0],
            "One rule per line, e.g. mod:gregtech=always battery or block:gregtech:gt.blockmachines:5=always machine. "
                + "blank or auto clears a rule.");
        applyRuleLines(lines);
    }

    private static String camel(SccTier tier) {
        StringBuilder out = new StringBuilder();
        for (String part : tier.id()
            .split("_")) {
            if (!part.isEmpty()) {
                out.append(Character.toUpperCase(part.charAt(0)))
                    .append(part.substring(1));
            }
        }
        return out.toString();
    }

    public static void resetValues() {
        rates = DEFAULT_RATES.clone();
        targets = DEFAULT_TARGETS.clone();
        baseCost = 400;
        targetCost = 10;
        lossFree = 16;
        lossStep = 16;
        lossMax = 10;
        infiniteLoss = 15;
        dimensionalLoss = 25;
    }

    /** Test hook: back to the built-in defaults with no rules or config file. */
    public static void resetForTests() {
        resetValues();
        POLICY.clearClassRules();
        configFile = null;
    }

    private static int clampPercent(int value) {
        return Math.max(0, Math.min(90, value));
    }

    /** Applies config lines to the shared policy. */
    public static void applyRuleLines(String[] lines) {
        POLICY.clearClassRules();
        if (lines == null) {
            return;
        }
        for (String line : lines) {
            parseRule(line);
        }
    }

    private static void parseRule(String line) {
        if (line == null) {
            return;
        }
        int split = line.indexOf('=');
        if (split <= 0) {
            return;
        }
        String key = line.substring(0, split)
            .trim();
        EnergyPolicy.ClassRule rule = parseRuleValue(line.substring(split + 1));
        if (key.isEmpty()) {
            return;
        }
        key = key.toLowerCase(Locale.ROOT);
        if (key.startsWith("mod:")) {
            String mod = key.substring(4)
                .trim();
            if (!mod.isEmpty()) {
                POLICY.setClassRuleForMod(mod, rule);
            }
        } else if (key.startsWith("block:")) {
            POLICY.setClassRuleForBlock(key, rule);
        } else if (key.startsWith("type:")) {
            POLICY.setClassRuleForType(key, rule);
        } else {
            POLICY.setClassRuleForBlock("block:" + key, rule);
        }
    }

    public static EnergyPolicy.ClassRule parseRuleValue(String text) {
        String value = text == null ? ""
            : text.trim()
                .toLowerCase(Locale.ROOT)
                .replace('_', ' ')
                .replaceAll("\\s+", " ");
        if (value.isEmpty() || value.equals("auto") || value.equals("off") || value.equals("default")) {
            return EnergyPolicy.ClassRule.AUTO;
        }
        if (value.equals("always machine") || value.equals("machine") || value.equals("consumer")) {
            return EnergyPolicy.ClassRule.MACHINE;
        }
        if (value.equals("always battery") || value.equals("battery") || value.equals("source")) {
            return EnergyPolicy.ClassRule.BATTERY;
        }
        if (value.equals("never") || value.equals("always never")
            || value.equals("ignore")
            || value.equals("ignored")) {
            return EnergyPolicy.ClassRule.NEVER;
        }
        return EnergyPolicy.ClassRule.AUTO;
    }

    public static String ruleText(EnergyPolicy.ClassRule rule) {
        if (rule == EnergyPolicy.ClassRule.MACHINE) {
            return "always machine";
        }
        if (rule == EnergyPolicy.ClassRule.BATTERY) {
            return "always battery";
        }
        if (rule == EnergyPolicy.ClassRule.NEVER) {
            return "never";
        }
        return "auto";
    }

    public static EnergyPolicy.ClassRule nextRule(EnergyPolicy.ClassRule rule) {
        if (rule == EnergyPolicy.ClassRule.AUTO) {
            return EnergyPolicy.ClassRule.MACHINE;
        }
        if (rule == EnergyPolicy.ClassRule.MACHINE) {
            return EnergyPolicy.ClassRule.BATTERY;
        }
        if (rule == EnergyPolicy.ClassRule.BATTERY) {
            return EnergyPolicy.ClassRule.NEVER;
        }
        return EnergyPolicy.ClassRule.AUTO;
    }

    /** Cycles the block rule for {@code blockKey} (e.g. block:gregtech:gt.blockmachines:5). */
    public static EnergyPolicy.ClassRule cycleBlockRule(String blockKey) {
        if (blockKey == null || blockKey.isEmpty()) {
            return EnergyPolicy.ClassRule.AUTO;
        }
        String key = blockKey.startsWith("block:") ? blockKey : "block:" + blockKey;
        EnergyPolicy.ClassRule current = POLICY.blockClassRules()
            .get(key);
        EnergyPolicy.ClassRule next = nextRule(current == null ? EnergyPolicy.ClassRule.AUTO : current);
        POLICY.setClassRuleForBlock(key, next);
        saveRules();
        return next;
    }

    /** Cycles the mod rule for a raw mod id (e.g. gregtech). */
    public static EnergyPolicy.ClassRule cycleModRule(String mod) {
        if (mod == null || mod.trim()
            .isEmpty()) {
            return EnergyPolicy.ClassRule.AUTO;
        }
        String key = mod.trim()
            .toLowerCase(Locale.ROOT);
        if (key.startsWith("mod:")) {
            key = key.substring(4);
        }
        EnergyPolicy.ClassRule current = POLICY.modClassRules()
            .get(key);
        EnergyPolicy.ClassRule next = nextRule(current == null ? EnergyPolicy.ClassRule.AUTO : current);
        POLICY.setClassRuleForMod(key, next);
        saveRules();
        return next;
    }

    public static String currentBlockRuleText(String blockKey) {
        String key = blockKey != null && blockKey.startsWith("block:") ? blockKey : "block:" + blockKey;
        EnergyPolicy.ClassRule rule = POLICY.blockClassRules()
            .get(key);
        return ruleText(rule == null ? EnergyPolicy.ClassRule.AUTO : rule);
    }

    public static String currentModRuleText(String mod) {
        String key = mod == null ? ""
            : mod.trim()
                .toLowerCase(Locale.ROOT);
        if (key.startsWith("mod:")) {
            key = key.substring(4);
        }
        EnergyPolicy.ClassRule rule = POLICY.modClassRules()
            .get(key);
        return ruleText(rule == null ? EnergyPolicy.ClassRule.AUTO : rule);
    }

    /** Writes the current block and mod rules back into the config file. */
    public static void saveRules() {
        Configuration config = configFile;
        if (config == null) {
            return;
        }
        try {
            List<String> lines = new ArrayList<String>();
            Map<String, EnergyPolicy.ClassRule> blocks = POLICY.blockClassRules();
            for (Map.Entry<String, EnergyPolicy.ClassRule> entry : blocks.entrySet()) {
                lines.add(entry.getKey() + "=" + ruleText(entry.getValue()));
            }
            Map<String, EnergyPolicy.ClassRule> mods = POLICY.modClassRules();
            for (Map.Entry<String, EnergyPolicy.ClassRule> entry : mods.entrySet()) {
                lines.add("mod:" + entry.getKey() + "=" + ruleText(entry.getValue()));
            }
            config.get(CATEGORY_CLASSIFY, RULES_KEY, new String[0])
                .set(lines.toArray(new String[0]));
            config.save();
        } catch (Throwable ignored) {
            // A broken config file must not break a window action.
        }
    }

    public static long rate(SccTier tier) {
        if (tier == null) {
            return DEFAULT_RATES[0];
        }
        int index = Math.max(0, Math.min(rates.length - 1, tier.ordinal()));
        return Math.max(0L, rates[index]);
    }

    public static int maxTargets(SccTier tier) {
        if (tier == null) {
            return DEFAULT_TARGETS[0];
        }
        int index = Math.max(0, Math.min(targets.length - 1, tier.ordinal()));
        return Math.max(1, Math.min(1024, targets[index]));
    }

    public static int baseCost() {
        return baseCost;
    }

    public static int targetCost() {
        return targetCost;
    }

    public static int lossFree() {
        return lossFree;
    }

    public static int lossStep() {
        return Math.max(1, lossStep);
    }

    public static int lossMax() {
        return lossMax;
    }

    public static int infiniteLoss() {
        return infiniteLoss;
    }

    public static int dimensionalLoss() {
        return dimensionalLoss;
    }

    /** Visible for tests: current rule map in config line form. */
    public static Map<String, String> exportedRules() {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (Map.Entry<String, EnergyPolicy.ClassRule> entry : POLICY.blockClassRules()
            .entrySet()) {
            out.put(entry.getKey(), ruleText(entry.getValue()));
        }
        for (Map.Entry<String, EnergyPolicy.ClassRule> entry : POLICY.modClassRules()
            .entrySet()) {
            out.put("mod:" + entry.getKey(), ruleText(entry.getValue()));
        }
        return out;
    }
}
