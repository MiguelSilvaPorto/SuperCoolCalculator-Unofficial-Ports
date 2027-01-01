/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Configurable list of modded furnaces (report 278): blocks that smelt like a vanilla furnace
 * but are not TileEntityFurnace, together with their input, fuel and output slot indices.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraftforge.common.config.Configuration;

/** Reads the {@code processing/extraFurnaces} forge configuration list. */
public final class FurnaceConfig {

    public static final String CATEGORY = "processing";
    public static final String KEY = "extraFurnaces";
    private static final String COMMENT = "Modded furnace blocks to treat like minecraft:furnace. "
        + "One entry per block: modid:block|input|fuel|output, or modid:*|input|fuel|output for every block of a mod. "
        + "Slot indices default to 0,1,2 when omitted; use -1 for fuel when the machine has no fuel slot. "
        + "Example: ironfurnaces:allthemodium_furnace|0|1|2";

    private static final List<Rule> RULES = new ArrayList<Rule>();

    private FurnaceConfig() {}

    /** One configured block pattern and its slot layout. */
    public static final class Rule {

        public final String pattern;
        public final int input;
        public final int fuel;
        public final int output;

        Rule(String pattern, int input, int fuel, int output) {
            this.pattern = pattern;
            this.input = input;
            this.fuel = fuel;
            this.output = output;
        }
    }

    /** Loads the config file; a missing or broken file leaves an empty list. */
    public static synchronized void load(File file) {
        clear();
        if (file == null) {
            return;
        }
        try {
            Configuration config = new Configuration(file);
            config.load();
            String[] values = config.getStringList(KEY, CATEGORY, new String[0], COMMENT);
            parse(values);
            if (config.hasChanged()) {
                config.save();
            }
        } catch (Throwable ignored) {
            clear();
        }
    }

    /** Replaces the rules; public for tests and reloads. */
    public static synchronized void setEntries(String[] entries) {
        clear();
        parse(entries);
    }

    public static synchronized void clear() {
        RULES.clear();
    }

    /** Current setting for the diagnostics report. */
    public static synchronized List<String> reportSettings() {
        List<String> lines = new ArrayList<String>();
        for (Rule rule : RULES) {
            lines.add(
                "processing.extraFurnaces = " + rule.pattern + "|" + rule.input + "|" + rule.fuel + "|" + rule.output);
        }
        if (lines.isEmpty()) {
            lines.add("processing.extraFurnaces = (default vanilla furnace only)");
        }
        return lines;
    }

    public static synchronized List<Rule> rules() {
        return Collections.unmodifiableList(new ArrayList<Rule>(RULES));
    }

    /** Returns the configured slot layout for {@code blockName}, or null when it is not a furnace. */
    public static synchronized Rule match(String blockName) {
        if (blockName == null || blockName.trim()
            .isEmpty()) {
            return null;
        }
        String name = blockName.trim();
        for (Rule rule : RULES) {
            if (rule.pattern.endsWith("*")) {
                String prefix = rule.pattern.substring(0, rule.pattern.length() - 1);
                if (name.startsWith(prefix)) {
                    return rule;
                }
            } else if (rule.pattern.equals(name)) {
                return rule;
            }
        }
        return null;
    }

    private static void parse(String[] entries) {
        if (entries == null) {
            return;
        }
        for (String entry : entries) {
            Rule rule = parseRule(entry);
            if (rule != null) {
                RULES.add(rule);
            }
        }
    }

    private static Rule parseRule(String raw) {
        if (raw == null) {
            return null;
        }
        String entry = raw.trim();
        if (entry.isEmpty() || entry.startsWith("#")) {
            return null;
        }
        String[] parts = entry.split("\\|", -1);
        String pattern = parts[0].trim();
        if (pattern.isEmpty() || !pattern.contains(":") || pattern.endsWith("*") && !pattern.endsWith(":*")) {
            return null;
        }
        int input = 0;
        int fuel = 1;
        int output = 2;
        if (parts.length >= 4) {
            try {
                input = Integer.parseInt(parts[1].trim());
                fuel = Integer.parseInt(parts[2].trim());
                output = Integer.parseInt(parts[3].trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
            if (input < 0 || output < 0
                || fuel < -1
                || input == output
                || fuel == input && fuel >= 0
                || fuel == output && fuel >= 0) {
                return null;
            }
        } else if (parts.length != 1) {
            return null;
        }
        return new Rule(pattern, input, fuel, output);
    }
}
