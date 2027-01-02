/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Rows and rules of the SCC settings window, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/SccSettingsScreen.java (only the settings that exist in this port).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure list of settings rows with their toggles and choices. The screen only draws the rows and
 * calls {@link #toggle} or {@link #cycle}; all rules live here and are tested headless.
 */
public final class SettingsModel {

    public static final int SECTION = 0;
    public static final int TOGGLE = 1;
    public static final int CHOICE = 2;
    public static final int ACTION = 3;

    public interface Op {

        void run();
    }

    public static final class Row {

        public final int kind;
        public final String id;
        public final String labelKey;
        public final String[] labelArgs;
        public final String choicePrefix;
        public final String[] choices;
        public final String sound;
        public final boolean star;
        public final String group;
        public final Op action;

        Row(int kind, String id, String labelKey, String[] labelArgs, String choicePrefix, String[] choices,
            String sound, boolean star, String group, Op action) {
            this.kind = kind;
            this.id = id;
            this.labelKey = labelKey;
            this.labelArgs = labelArgs == null ? new String[0] : labelArgs;
            this.choicePrefix = choicePrefix;
            this.choices = choices == null ? new String[0] : choices;
            this.sound = sound;
            this.star = star;
            this.group = group;
            this.action = action;
        }
    }

    private static final String[] UPGRADE_PARTICLES = { "full", "reduced", "off" };
    private static final String[] CORNERS = { "top_left", "top_right", "bottom_left", "bottom_right" };
    private static final String[] JOB_VOLUMES = { "0.2", "0.4", "0.6", "0.8", "1.0" };

    private static final String[] LANGUAGES = { "game", "pt_BR", "en_US" };

    /** Sound groups match the SCC sounds that exist in the 1.7.10 port. */
    public static final String[][] GROUPS = { { "network", "network_hum" },
        { "orders", "order_placed", "job_done", "job_stuck" },
        { "terminal", "terminal_open", "terminal_close", "ui_click", "item_stored", "item_taken", "wireless_link" },
        { "forge", "forge_charge", "forge_laser", "forge_complete", "forge_supernova", "forge_collapse" },
        { "gear", "drill_whir" } };

    public static final String GROUP_FORGE = "forge";

    private SettingsModel() {}

    public static boolean isStarSound(String sound) {
        return sound != null
            && (sound.startsWith("forge_") || sound.startsWith("harvester_") || "lens_insert".equals(sound));
    }

    public static List<Row> build(TerminalPreferences prefs, Op openHidden) {
        List<Row> rows = new ArrayList<Row>();
        rows.add(section("section:display", "scc.settings.section.display"));
        rows.add(choice("sccLanguage", "scc.settings.sccLanguage", LANGUAGES, "scc.settings.sccLanguage."));
        rows.add(toggle("starAnimations", "scc.settings.starAnimations"));
        rows.add(
            choice(
                "upgradeParticles",
                "scc.settings.upgradeParticles",
                UPGRADE_PARTICLES,
                "scc.settings.upgradeParticles."));
        rows.add(toggle("windowFade", "scc.settings.windowFade"));

        rows.add(section("section:terminal", "scc.settings.section.terminal"));
        rows.add(
            new Row(
                ACTION,
                "hiddenItems",
                "scc.settings.hiddenItems",
                new String[] { Integer.toString(prefs == null ? 0 : prefs.hiddenCraftableCount()) },
                null,
                null,
                null,
                false,
                null,
                openHidden));
        rows.add(toggle("rememberSearch", "scc.settings.rememberSearch"));
        rows.add(toggle("neiSync", "scc.settings.neiSearchSync"));
        rows.add(toggle("showCraftable", "scc.settings.showCraftable"));
        rows.add(toggle("onlyAvailable", "scc.settings.onlyAvailable"));
        rows.add(toggle("recentRow", "scc.settings.recentRow"));
        rows.add(toggle("wirelessStoreAir", "scc.settings.wirelessStoreAir"));
        rows.add(toggle("pickKeepTools", "scc.settings.pickKeepTools"));

        rows.add(section("section:gear", "scc.settings.section.gear"));
        rows.add(toggle("gearChargeWarning", "scc.settings.gearChargeWarning"));
        rows.add(toggle("moduleHud", "scc.settings.moduleHud"));
        rows.add(choice("moduleHudPos", "scc.settings.moduleHudPos", CORNERS, "scc.settings.corner."));
        rows.add(toggle("moduleFx", "scc.settings.moduleFx"));

        rows.add(toggle("sounds", "scc.settings.sounds"));
        rows.add(toggle("starSounds", "scc.settings.starSounds"));
        rows.add(toggle("jobSound", "scc.settings.jobSound"));
        rows.add(choice("jobSoundVolume", "scc.settings.jobSoundVolume", JOB_VOLUMES, "scc.settings.jobSoundVolume."));

        for (String[] group : GROUPS) {
            String groupId = group[0];
            String[] sounds = Arrays.copyOfRange(group, 1, group.length);
            rows.add(
                new Row(
                    TOGGLE,
                    "group:" + groupId,
                    "scc.settings.group." + groupId,
                    null,
                    null,
                    null,
                    null,
                    false,
                    groupId,
                    null));
            for (String sound : sounds) {
                boolean star = isStarSound(sound);
                rows.add(
                    new Row(
                        TOGGLE,
                        "sound:" + sound,
                        "subtitles.scc." + sound,
                        null,
                        null,
                        null,
                        sound,
                        star,
                        groupId,
                        null));
            }
        }
        return rows;
    }

    private static Row section(String id, String labelKey) {
        return new Row(SECTION, id, labelKey, null, null, null, null, false, null, null);
    }

    private static Row toggle(String id, String labelKey) {
        return new Row(TOGGLE, id, labelKey, null, null, null, null, false, null, null);
    }

    private static Row choice(String id, String labelKey, String[] choices, String prefix) {
        return new Row(CHOICE, id, labelKey, null, prefix, choices, null, false, null, null);
    }

    private static String[] choicesOf(Row row) {
        if (row == null) {
            return new String[0];
        }
        if ("sccLanguage".equals(row.id)) {
            return LANGUAGES;
        }
        if ("upgradeParticles".equals(row.id)) {
            return UPGRADE_PARTICLES;
        }
        if ("moduleHudPos".equals(row.id)) {
            return CORNERS;
        }
        if ("jobSoundVolume".equals(row.id)) {
            return JOB_VOLUMES;
        }
        return row.choices.length > 0 ? row.choices : new String[0];
    }

    public static String currentChoice(Row row, TerminalPreferences prefs) {
        if (row == null || prefs == null) {
            return "";
        }
        if ("sccLanguage".equals(row.id)) {
            return prefs.getSccLanguage();
        }
        if ("upgradeParticles".equals(row.id)) {
            return prefs.getUpgradeParticles();
        }
        if ("moduleHudPos".equals(row.id)) {
            return prefs.getModuleHudPos();
        }
        if ("jobSoundVolume".equals(row.id)) {
            return Float.toString(prefs.getJobSoundVolume());
        }
        return "";
    }

    public static boolean isActive(Row row, TerminalPreferences prefs) {
        if (row == null || prefs == null) {
            return false;
        }
        if (row.kind == SECTION || row.kind == CHOICE || row.kind == ACTION) {
            if ("moduleHudPos".equals(row.id)) {
                return prefs.isModuleHud();
            }
            return true;
        }
        if (row.kind != TOGGLE) {
            return true;
        }
        if (row.sound != null) {
            return prefs.isSounds() && (!row.star || prefs.isStarSounds());
        }
        if (row.group != null) {
            return prefs.isSounds();
        }
        if ("starSounds".equals(row.id)) {
            return prefs.isSounds();
        }
        return true;
    }

    public static boolean soundOn(TerminalPreferences prefs, String sound) {
        if (prefs == null || sound == null) {
            return false;
        }
        if ("network_hum".equals(sound)) {
            return prefs.isNetworkHum() && !prefs.isMuted(sound);
        }
        if (isStarSound(sound)) {
            return prefs.isStarSounds() && !prefs.isMuted(sound);
        }
        return !prefs.isMuted(sound);
    }

    public static void setSound(TerminalPreferences prefs, String sound, boolean on) {
        if (prefs == null || sound == null) {
            return;
        }
        if ("network_hum".equals(sound)) {
            prefs.setNetworkHum(on);
        }
        prefs.setMuted(sound, !on);
    }

    public static boolean groupOn(Row row, TerminalPreferences prefs) {
        if (row == null || prefs == null || row.group == null) {
            return false;
        }
        for (String[] group : GROUPS) {
            if (!group[0].equals(row.group)) {
                continue;
            }
            for (int i = 1; i < group.length; i++) {
                if (soundOn(prefs, group[i])) {
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    public static boolean isOn(Row row, TerminalPreferences prefs) {
        if (row == null || prefs == null) {
            return false;
        }
        if (row.kind == TOGGLE) {
            if (row.sound != null) {
                return soundOn(prefs, row.sound);
            }
            if (row.group != null) {
                return groupOn(row, prefs);
            }
            return flag(row.id, prefs);
        }
        if (row.kind == CHOICE) {
            return true;
        }
        return false;
    }

    private static boolean flag(String id, TerminalPreferences prefs) {
        if ("starAnimations".equals(id)) {
            return prefs.isStarAnimations();
        }
        if ("windowFade".equals(id)) {
            return prefs.isWindowFade();
        }
        if ("rememberSearch".equals(id)) {
            return prefs.isRememberSearch();
        }
        if ("neiSync".equals(id)) {
            return prefs.isNeiSync();
        }
        if ("showCraftable".equals(id)) {
            return prefs.isShowCraftable();
        }
        if ("onlyAvailable".equals(id)) {
            return prefs.isOnlyAvailableCraftable();
        }
        if ("recentRow".equals(id)) {
            return prefs.isRecentRow();
        }
        if ("wirelessStoreAir".equals(id)) {
            return prefs.isWirelessStoreAir();
        }
        if ("pickKeepTools".equals(id)) {
            return prefs.isPickKeepTools();
        }
        if ("gearChargeWarning".equals(id)) {
            return prefs.isGearChargeWarning();
        }
        if ("moduleHud".equals(id)) {
            return prefs.isModuleHud();
        }
        if ("moduleFx".equals(id)) {
            return prefs.isModuleFx();
        }
        if ("sounds".equals(id)) {
            return prefs.isSounds();
        }
        if ("starSounds".equals(id)) {
            return prefs.isStarSounds();
        }
        if ("jobSound".equals(id)) {
            return prefs.isJobSound();
        }
        return false;
    }

    private static void setFlag(String id, TerminalPreferences prefs, boolean value) {
        if ("starAnimations".equals(id)) {
            prefs.setStarAnimations(value);
        } else if ("windowFade".equals(id)) {
            prefs.setWindowFade(value);
        } else if ("rememberSearch".equals(id)) {
            prefs.setRememberSearch(value);
        } else if ("neiSync".equals(id)) {
            prefs.setNeiSync(value);
        } else if ("showCraftable".equals(id)) {
            prefs.setShowCraftable(value);
        } else if ("onlyAvailable".equals(id)) {
            prefs.setOnlyAvailableCraftable(value);
        } else if ("recentRow".equals(id)) {
            prefs.setRecentRow(value);
        } else if ("wirelessStoreAir".equals(id)) {
            prefs.setWirelessStoreAir(value);
        } else if ("pickKeepTools".equals(id)) {
            prefs.setPickKeepTools(value);
        } else if ("gearChargeWarning".equals(id)) {
            prefs.setGearChargeWarning(value);
        } else if ("moduleHud".equals(id)) {
            prefs.setModuleHud(value);
        } else if ("moduleFx".equals(id)) {
            prefs.setModuleFx(value);
        } else if ("sounds".equals(id)) {
            prefs.setSounds(value);
        } else if ("starSounds".equals(id)) {
            prefs.setStarSounds(value);
        } else if ("jobSound".equals(id)) {
            prefs.setJobSound(value);
        }
    }

    /** Flips a toggle, sound or sound group; also raises starSounds when a star group turns on. */
    public static void toggle(Row row, TerminalPreferences prefs) {
        if (row == null || prefs == null || row.kind != TOGGLE) {
            return;
        }
        if (row.sound != null) {
            setSound(prefs, row.sound, !soundOn(prefs, row.sound));
            return;
        }
        if (row.group != null) {
            boolean next = !groupOn(row, prefs);
            if (next && GROUP_FORGE.equals(row.group)) {
                prefs.setStarSounds(true);
            }
            for (String[] group : GROUPS) {
                if (!group[0].equals(row.group)) {
                    continue;
                }
                for (int i = 1; i < group.length; i++) {
                    setSound(prefs, group[i], next);
                }
                return;
            }
            return;
        }
        setFlag(row.id, prefs, !flag(row.id, prefs));
    }

    /** Advances a choice row to its next value, wrapping around. */
    public static void cycle(Row row, TerminalPreferences prefs) {
        if (row == null || prefs == null || row.kind != CHOICE) {
            return;
        }
        String[] values = choicesOf(row);
        if (values.length == 0) {
            return;
        }
        String current = currentChoice(row, prefs);
        int at = -1;
        for (int i = 0; i < values.length; i++) {
            if (valueMatches(row.id, values[i], current)) {
                at = i;
                break;
            }
        }
        String next = values[(at + 1) % values.length];
        if ("sccLanguage".equals(row.id)) {
            prefs.setSccLanguage(next);
        } else if ("upgradeParticles".equals(row.id)) {
            prefs.setUpgradeParticles(next);
        } else if ("moduleHudPos".equals(row.id)) {
            prefs.setModuleHudPos(next);
        } else if ("jobSoundVolume".equals(row.id)) {
            try {
                prefs.setJobSoundVolume(Float.parseFloat(next));
            } catch (NumberFormatException ignored) {
                // the fixed list always parses
            }
        }
    }

    private static boolean valueMatches(String id, String value, String current) {
        if ("jobSoundVolume".equals(id)) {
            try {
                return Math.abs(Float.parseFloat(value) - Float.parseFloat(current)) < 0.001F;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        return value.equals(current);
    }

    /** Current value text of a choice row (language key). */
    public static String choiceKey(Row row, TerminalPreferences prefs) {
        if (row == null || prefs == null || row.kind != CHOICE) {
            return "";
        }
        String current = currentChoice(row, prefs);
        if ("jobSoundVolume".equals(row.id)) {
            float volume = prefs.getJobSoundVolume();
            String match = JOB_VOLUMES[0];
            for (String value : JOB_VOLUMES) {
                if (Math.abs(Float.parseFloat(value) - volume) < 0.001F) {
                    match = value;
                }
            }
            return row.choicePrefix + match;
        }
        return row.choicePrefix + current;
    }
}
