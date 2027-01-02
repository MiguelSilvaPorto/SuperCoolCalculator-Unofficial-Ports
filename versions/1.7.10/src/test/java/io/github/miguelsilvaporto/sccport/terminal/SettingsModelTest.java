package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsModelTest {

    private static SettingsModel.Row row(List<SettingsModel.Row> rows, String id) {
        for (SettingsModel.Row row : rows) {
            if (id.equals(row.id)) {
                return row;
            }
        }
        throw new AssertionError("missing row " + id);
    }

    private static List<SettingsModel.Row> build(TerminalPreferences prefs) {
        return SettingsModel.build(prefs, new SettingsModel.Op() {

            @Override
            public void run() {}
        });
    }

    @Test
    void rowsCoverSectionsTogglesChoicesAndTheHiddenItemsAction() {
        TerminalPreferences prefs = new TerminalPreferences();
        final int[] opened = new int[1];
        List<SettingsModel.Row> rows = SettingsModel.build(prefs, new SettingsModel.Op() {

            @Override
            public void run() {
                opened[0]++;
            }
        });
        int sections = 0;
        int toggles = 0;
        int choices = 0;
        for (SettingsModel.Row row : rows) {
            if (row.kind == SettingsModel.SECTION) {
                sections++;
            } else if (row.kind == SettingsModel.TOGGLE) {
                toggles++;
            } else if (row.kind == SettingsModel.CHOICE) {
                choices++;
            }
        }
        assertEquals(3, sections);
        assertEquals(4, choices);
        assertTrue(toggles >= 15);
        SettingsModel.Row hidden = row(rows, "hiddenItems");
        assertEquals(SettingsModel.ACTION, hidden.kind);
        hidden.action.run();
        assertEquals(1, opened[0]);
        prefs.toggleHiddenCraftable("minecraft:stone");
        assertEquals("1", row(build(prefs), "hiddenItems").labelArgs[0]);
    }

    @Test
    void everyToggleFlipsItsPreference() {
        TerminalPreferences prefs = new TerminalPreferences();
        List<SettingsModel.Row> rows = build(prefs);

        SettingsModel.toggle(row(rows, "starAnimations"), prefs);
        assertFalse(prefs.isStarAnimations());
        SettingsModel.toggle(row(rows, "windowFade"), prefs);
        assertFalse(prefs.isWindowFade());
        SettingsModel.toggle(row(rows, "rememberSearch"), prefs);
        assertTrue(prefs.isRememberSearch());
        SettingsModel.toggle(row(rows, "neiSync"), prefs);
        assertTrue(prefs.isNeiSync());
        SettingsModel.toggle(row(rows, "showCraftable"), prefs);
        assertFalse(prefs.isShowCraftable());
        SettingsModel.toggle(row(rows, "onlyAvailable"), prefs);
        assertFalse(prefs.isOnlyAvailableCraftable());
        SettingsModel.toggle(row(rows, "recentRow"), prefs);
        assertFalse(prefs.isRecentRow());
        SettingsModel.toggle(row(rows, "gearChargeWarning"), prefs);
        assertFalse(prefs.isGearChargeWarning());
        SettingsModel.toggle(row(rows, "moduleFx"), prefs);
        assertFalse(prefs.isModuleFx());
        SettingsModel.toggle(row(rows, "starSounds"), prefs);
        assertFalse(prefs.isStarSounds());
        SettingsModel.toggle(row(rows, "jobSound"), prefs);
        assertFalse(prefs.isJobSound());
        SettingsModel.toggle(row(rows, "sounds"), prefs);
        assertFalse(prefs.isSounds());
        SettingsModel.toggle(row(rows, "sounds"), prefs);
        assertTrue(prefs.isSounds());
    }

    @Test
    void choicesCycleAroundAndClampToAllowedValues() {
        TerminalPreferences prefs = new TerminalPreferences();
        List<SettingsModel.Row> rows = build(prefs);
        SettingsModel.Row particles = row(rows, "upgradeParticles");
        assertEquals("reduced", SettingsModel.currentChoice(particles, prefs));
        assertEquals("scc.settings.upgradeParticles.reduced", SettingsModel.choiceKey(particles, prefs));
        SettingsModel.cycle(particles, prefs);
        assertEquals("off", prefs.getUpgradeParticles());
        SettingsModel.cycle(particles, prefs);
        assertEquals("full", prefs.getUpgradeParticles());
        SettingsModel.cycle(particles, prefs);
        assertEquals("reduced", prefs.getUpgradeParticles());

        SettingsModel.Row pos = row(rows, "moduleHudPos");
        assertEquals("bottom_right", prefs.getModuleHudPos());
        SettingsModel.cycle(pos, prefs);
        assertEquals("top_left", prefs.getModuleHudPos());
        SettingsModel.cycle(pos, prefs);
        assertEquals("top_right", prefs.getModuleHudPos());
        SettingsModel.cycle(pos, prefs);
        assertEquals("bottom_left", prefs.getModuleHudPos());
        SettingsModel.cycle(pos, prefs);
        assertEquals("bottom_right", prefs.getModuleHudPos());

        SettingsModel.Row volume = row(rows, "jobSoundVolume");
        assertEquals(0.6F, prefs.getJobSoundVolume(), 1.0E-6F);
        SettingsModel.cycle(volume, prefs);
        assertEquals(0.8F, prefs.getJobSoundVolume(), 1.0E-6F);
        SettingsModel.cycle(volume, prefs);
        assertEquals(1.0F, prefs.getJobSoundVolume(), 1.0E-6F);
        SettingsModel.cycle(volume, prefs);
        assertEquals(0.2F, prefs.getJobSoundVolume(), 1.0E-6F);
    }

    @Test
    void moduleBarPositionOnlyActiveWhileTheModuleBarIsOn() {
        TerminalPreferences prefs = new TerminalPreferences();
        List<SettingsModel.Row> rows = build(prefs);
        SettingsModel.Row hud = row(rows, "moduleHud");
        SettingsModel.Row pos = row(rows, "moduleHudPos");
        assertTrue(SettingsModel.isActive(pos, prefs));
        SettingsModel.toggle(hud, prefs);
        assertFalse(prefs.isModuleHud());
        assertFalse(SettingsModel.isActive(pos, prefs));
        assertEquals("bottom_right", prefs.getModuleHudPos());
    }

    @Test
    void soundsOffDisablesSoundRowsAndGroups() {
        TerminalPreferences prefs = new TerminalPreferences();
        List<SettingsModel.Row> rows = build(prefs);
        prefs.setSounds(false);
        assertFalse(SettingsModel.isActive(row(rows, "sound:terminal_open"), prefs));
        assertFalse(SettingsModel.isActive(row(rows, "group:terminal"), prefs));
        assertFalse(SettingsModel.isActive(row(rows, "starSounds"), prefs));
        assertTrue(SettingsModel.isActive(row(rows, "jobSound"), prefs));
    }

    @Test
    void soundGroupsToggleEveryMemberAndForgTouchesStarSounds() {
        TerminalPreferences prefs = new TerminalPreferences();
        List<SettingsModel.Row> rows = build(prefs);
        SettingsModel.Row network = row(rows, "group:network");
        assertFalse(SettingsModel.isOn(network, prefs));
        SettingsModel.toggle(network, prefs);
        assertTrue(prefs.isNetworkHum());
        assertFalse(prefs.isMuted("network_hum"));
        assertTrue(SettingsModel.isOn(network, prefs));
        SettingsModel.toggle(network, prefs);
        assertFalse(prefs.isNetworkHum());
        assertTrue(prefs.isMuted("network_hum"));

        prefs.setStarSounds(false);
        SettingsModel.Row forge = row(rows, "group:forge");
        assertFalse(SettingsModel.isOn(forge, prefs));
        SettingsModel.toggle(forge, prefs);
        assertTrue(prefs.isStarSounds());
        assertFalse(prefs.isMuted("forge_laser"));
        assertFalse(prefs.isMuted("forge_supernova"));
        assertTrue(SettingsModel.isActive(row(rows, "sound:forge_laser"), prefs));
        SettingsModel.toggle(forge, prefs);
        assertTrue(prefs.isMuted("forge_laser"));
        assertTrue(prefs.isMuted("forge_supernova"));
        assertFalse(SettingsModel.isOn(forge, prefs));
        SettingsModel.toggle(row(rows, "sound:forge_laser"), prefs);
        assertFalse(prefs.isMuted("forge_laser"));
        assertTrue(SettingsModel.isOn(forge, prefs));

        SettingsModel.Row terminal = row(rows, "group:terminal");
        SettingsModel.toggle(terminal, prefs);
        for (String sound : new String[] { "terminal_open", "terminal_close", "ui_click", "item_stored", "item_taken",
            "wireless_link" }) {
            assertTrue(prefs.isMuted(sound), sound);
        }
        SettingsModel.toggle(row(rows, "sound:item_taken"), prefs);
        assertFalse(prefs.isMuted("item_taken"));
        assertTrue(SettingsModel.isOn(terminal, prefs));
    }

    @Test
    void choosingVolumeStoresAFloatAndReloads(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences prefs = new TerminalPreferences();
        List<SettingsModel.Row> rows = build(prefs);
        SettingsModel.toggle(row(rows, "recentRow"), prefs);
        SettingsModel.cycle(row(rows, "upgradeParticles"), prefs);
        SettingsModel.toggle(row(rows, "group:orders"), prefs);
        assertTrue(prefs.save(file));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertFalse(loaded.isRecentRow());
        assertEquals("off", loaded.getUpgradeParticles());
        assertTrue(loaded.isMuted("order_placed"));
        assertTrue(loaded.isMuted("job_done"));
        assertTrue(loaded.isMuted("job_stuck"));
    }

    @Test
    void everyLabelChoiceAndSoundKeyExistsInBothLanguages() throws Exception {
        TerminalPreferences prefs = new TerminalPreferences();
        List<SettingsModel.Row> rows = build(prefs);
        List<String> required = new ArrayList<String>();
        for (SettingsModel.Row row : rows) {
            required.add(row.labelKey);
            if (row.kind == SettingsModel.CHOICE) {
                if ("upgradeParticles".equals(row.id)) {
                    for (String value : new String[] { "full", "reduced", "off" }) {
                        required.add("scc.settings.upgradeParticles." + value);
                    }
                } else if ("moduleHudPos".equals(row.id)) {
                    for (String value : new String[] { "top_left", "top_right", "bottom_left", "bottom_right" }) {
                        required.add("scc.settings.corner." + value);
                    }
                } else if ("jobSoundVolume".equals(row.id)) {
                    for (String value : new String[] { "0.2", "0.4", "0.6", "0.8", "1.0" }) {
                        required.add("scc.settings.jobSoundVolume." + value);
                    }
                }
            }
        }
        required.add("scc.settings.on");
        required.add("scc.settings.off");
        required.add("scc.settings.hint");
        finishedLanguageCheck(required);
    }

    private static void finishedLanguageCheck(List<String> required) throws Exception {
        Map<String, String> en = new HashMap<String, String>();
        Map<String, String> pt = new HashMap<String, String>();
        for (String path : Arrays.asList(
            "assets/scc_terminals/lang/en_US.lang",
            "assets/scc_unofficial/lang/en_US.lang",
            "assets/scc_unofficial/gear_lang/en_US.lang",
            "assets/scc_forge/lang/en_US.lang",
            "assets/scc_sky/lang/en_US.lang")) {
            load(path, en);
        }
        for (String path : Arrays.asList(
            "assets/scc_terminals/lang/pt_BR.lang",
            "assets/scc_unofficial/lang/pt_BR.lang",
            "assets/scc_unofficial/gear_lang/pt_BR.lang",
            "assets/scc_forge/lang/pt_BR.lang",
            "assets/scc_sky/lang/pt_BR.lang")) {
            load(path, pt);
        }
        for (String key : required) {
            assertNotNull(en.get(key), "missing English " + key);
            assertNotNull(pt.get(key), "missing Portuguese " + key);
            assertFalse(
                en.get(key)
                    .trim()
                    .isEmpty(),
                key);
            assertFalse(
                pt.get(key)
                    .trim()
                    .isEmpty(),
                key);
        }
    }

    private static void load(String resource, Map<String, String> into) throws Exception {
        InputStream stream = SettingsModelTest.class.getClassLoader()
            .getResourceAsStream(resource);
        assertNotNull(stream, "missing resource " + resource);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            for (String line : new String(out.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n")
                .split("\n")) {
                if (line.startsWith("#") || line.trim()
                    .isEmpty()) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq > 0) {
                    into.put(line.substring(0, eq), line.substring(eq + 1));
                }
            }
        } finally {
            stream.close();
        }
    }
}
