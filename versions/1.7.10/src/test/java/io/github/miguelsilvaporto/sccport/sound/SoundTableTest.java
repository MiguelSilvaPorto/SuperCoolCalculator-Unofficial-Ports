package io.github.miguelsilvaporto.sccport.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Volume/pitch table against the original 1.7.3 calls, plus the dynamic pitch formulas. */
class SoundTableTest {

    @Test
    void fixedCuesMatchTheOriginalVolumeAndPitchTable() throws Exception {
        Map<String, String[]> rows = readRows();
        int checked = 0;
        for (Map.Entry<String, String[]> row : rows.entrySet()) {
            String[] cells = row.getValue();
            SoundCue cue = SoundCues.byId(row.getKey());
            assertNotNull(cue, "No cue registered for " + row.getKey());
            assertEquals(cells[0], cue.original, row.getKey() + " original");
            assertEquals(cells[1], cue.target, row.getKey() + " target");
            assertEquals(Float.parseFloat(cells[2]), cue.volume, 1.0E-6F, row.getKey() + " volume");
            assertEquals(Float.parseFloat(cells[3]), cue.pitch, 1.0E-6F, row.getKey() + " pitch");
            checked++;
        }
        assertEquals(
            SoundCues.all()
                .size(),
            checked,
            "every SoundCues constant must be in the table");
    }

    @Test
    void dynamicPitchFormulasMatchTheOriginal() {
        for (int bounces = 0; bounces <= 8; bounces++) {
            SoundCue hit = SoundCues.sickleHit(bounces);
            assertEquals(SccSoundEvents.AMETHYST_CLUSTER_BREAK, hit.target);
            assertEquals(1.0F, hit.volume, 1.0E-6F);
            assertEquals(Math.min(2.0F, 1.0F + 0.18F * bounces), hit.pitch, 1.0E-6F);
        }
        for (float uniform : new float[] { 0.0F, 0.25F, 0.5F, 0.99F }) {
            SoundCue ground = SoundCues.starArrowGroundHit(uniform);
            assertEquals(SccSoundEvents.AMETHYST_HIT, ground.target);
            assertEquals(1.0F, ground.volume, 1.0E-6F);
            assertEquals(1.2F / (uniform * 0.2F + 0.9F), ground.pitch, 1.0E-6F);
            SoundCue entity = SoundCues.starArrowEntityHit(uniform);
            assertEquals(SccSoundEvents.AMETHYST_HIT, entity.target);
            assertEquals(1.0F, entity.volume, 1.0E-6F);
            assertEquals(1.2F / (uniform * 0.2F + 0.9F), entity.pitch, 1.0E-6F);
            SoundCue bow = SoundCues.bowShoot(uniform, 0.75F);
            assertEquals(SccSoundEvents.VANILLA_BOW, bow.target);
            assertEquals(1.0F, bow.volume, 1.0E-6F);
            assertEquals(1.0F / (uniform * 0.4F + 1.2F) + 0.75F * 0.5F, bow.pitch, 1.0E-6F);
        }
        for (int tier = 1; tier <= 5; tier++) {
            SoundCue cue = SoundCues.starAnvilTier(tier);
            assertEquals(SccSoundEvents.BEACON_SELECT, cue.target);
            assertEquals(0.8F, cue.volume, 1.0E-6F);
            assertEquals(0.8F + tier * 0.1F, cue.pitch, 1.0E-6F);
        }
        for (int level = 1; level <= 3; level++) {
            SoundCue cue = SoundCues.wingsBoost(level);
            assertEquals(SccSoundEvents.VANILLA_FIREWORKS_LAUNCH, cue.target);
            assertEquals(0.6F, cue.volume, 1.0E-6F);
            assertEquals(0.7F + level * 0.15F, cue.pitch, 1.0E-6F);
        }
        assertEquals(0.9F + 0.4F * 0.5F, SoundCues.upgradeLevel(0.4F).pitch, 1.0E-6F);
        assertEquals(1.2F + 0.4F * 0.6F, SoundCues.upgradeChime(0.4F).pitch, 1.0E-6F);
        assertEquals(0.55F, SoundCues.upgradeLevel(0.0F).volume, 1.0E-6F);
        assertEquals(0.5F, SoundCues.upgradeChime(0.0F).volume, 1.0E-6F);
    }

    @Test
    void jobAndSettingsDefaultsMatchTheOriginal() {
        assertEquals(0.6F, SoundCues.JOB_VOLUME_DEFAULT, 1.0E-6F);
        assertEquals(SoundCues.JOB_VOLUME_DEFAULT, SoundCues.JOB_DONE.volume, 1.0E-6F);
        assertEquals(1.0F, SoundCues.JOB_DONE.pitch, 1.0E-6F);
        assertEquals(SccSoundEvents.JOB_DONE, SoundCues.JOB_DONE.target);
        assertEquals(SccSoundEvents.JOB_STUCK, SoundCues.JOB_STUCK.target);
        assertTrue(SoundRules.jobShouldSound(true, "done"));
        assertTrue(SoundRules.jobShouldSound(false, "failed"));
        assertFalse(SoundRules.jobShouldSound(false, "cancelled"));
        assertEquals(0.5F, SoundRules.jobVolume(0.5F), 1.0E-6F);
        assertEquals(1.0F, SoundRules.jobVolume(3.0F), 1.0E-6F);
        assertEquals(0.0F, SoundRules.jobVolume(-2.0F), 1.0E-6F);
        assertTrue(SoundRules.jobGateAllows(true, true, false, 0.6F, -1L, 1000L));
        assertTrue(SoundRules.jobGateAllows(true, true, false, 0.6F, 1000L, 1500L));
        assertFalse(SoundRules.jobGateAllows(true, true, false, 0.6F, 1000L, 1499L));
        assertFalse(SoundRules.jobGateAllows(false, true, false, 0.6F, -1L, 1000L));
        assertFalse(SoundRules.jobGateAllows(true, false, false, 0.6F, -1L, 1000L));
        assertFalse(SoundRules.jobGateAllows(true, true, true, 0.6F, -1L, 1000L));
        assertFalse(SoundRules.jobGateAllows(true, true, false, 0.0F, -1L, 1000L));
    }

    @Test
    void soundGateRulesFollowTheOriginalSettings() {
        assertFalse(SoundRules.shouldSilence(true, false, true, false, "terminal_open"));
        assertTrue(SoundRules.shouldSilence(false, false, true, false, "terminal_open"));
        assertTrue(SoundRules.shouldSilence(true, true, true, false, "terminal_open"));
        assertTrue(SoundRules.shouldSilence(true, false, false, false, "forge_charge"));
        assertTrue(SoundRules.shouldSilence(true, false, false, false, "harvester_pulse"));
        assertTrue(SoundRules.shouldSilence(true, false, false, false, "lens_insert"));
        assertFalse(SoundRules.shouldSilence(true, false, false, false, "terminal_open"));
        assertTrue(SoundRules.shouldSilence(true, false, true, false, "network_hum"));
        assertFalse(SoundRules.shouldSilence(true, false, true, true, "network_hum"));
        assertFalse(SoundRules.shouldSilence(true, false, true, false, null));
        assertTrue(SoundRules.isStar("harvester_beam"));
        assertFalse(SoundRules.isStar("drill_whir"));
    }

    private static Map<String, String[]> readRows() throws Exception {
        InputStream stream = SoundTableTest.class.getClassLoader()
            .getResourceAsStream("sound-table.tsv");
        assertNotNull(stream, "missing sound-table.tsv");
        Map<String, String[]> rows = new LinkedHashMap<String, String[]>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim()
                    .isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t");
                assertEquals(5, parts.length, "bad sound table row: " + line);
                assertFalse(rows.containsKey(parts[0]), "duplicate cue " + parts[0]);
                rows.put(parts[0], new String[] { parts[1], parts[2], parts[3], parts[4] });
            }
        }
        assertFalse(rows.isEmpty());
        return rows;
    }
}
