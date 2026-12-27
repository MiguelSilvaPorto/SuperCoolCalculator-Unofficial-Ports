package io.github.miguelsilvaporto.sccport.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Every SCC sound named in code exists in sounds.json with its ogg file, and the other way round. */
class SoundAssetsTest {

    private static final String[] NAMESPACES = { "scc_unofficial", "scc_sky", "scc_fx" };
    private static final Set<String> VANILLA_1_7_10 = new LinkedHashSet<String>(
        Arrays.asList(
            "random.orb",
            "random.levelup",
            "random.successful_hit",
            "random.break",
            "random.fizz",
            "random.bow",
            "random.bowhit",
            "random.anvil_use",
            "portal.trigger",
            "mob.endermen.portal",
            "mob.enderdragon.wings",
            "mob.irongolem.hit",
            "mob.horse.armor",
            "note.bass",
            "fireworks.twinkle",
            "fireworks.launch"));

    @Test
    void everyEventInEveryModSoundsJsonHasItsOggFileAndIsInTheCodeCatalog() throws Exception {
        Set<String> jsonEvents = new LinkedHashSet<String>();
        ClassLoader loader = SoundAssetsTest.class.getClassLoader();
        for (String namespace : NAMESPACES) {
            JsonObject json = readJson(loader, "assets/" + namespace + "/sounds.json");
            assertNotNull(json, namespace + "/sounds.json");
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                String key = entry.getKey();
                String full = namespace + ":" + key;
                jsonEvents.add(full);
                JsonObject event = entry.getValue()
                    .getAsJsonObject();
                JsonArray sounds = event.getAsJsonArray("sounds");
                assertNotNull(sounds, full + " sounds");
                assertFalse(sounds.size() == 0, full + " has no sound");
                for (JsonElement sound : sounds) {
                    String name;
                    if (sound.isJsonPrimitive()) {
                        name = sound.getAsString();
                    } else {
                        name = sound.getAsJsonObject()
                            .get("name")
                            .getAsString();
                    }
                    String domain = namespace;
                    String path = name;
                    int colon = name.indexOf(':');
                    if (colon > 0) {
                        domain = name.substring(0, colon);
                        path = name.substring(colon + 1);
                    }
                    String resource = "assets/" + domain + "/sounds/" + path + ".ogg";
                    assertTrue(hasOgg(loader, resource), "missing ogg for " + full + ": " + resource);
                }
            }
        }
        assertEquals(
            new LinkedHashSet<String>(SccSoundEvents.ALL_PLAYED_EVENTS),
            jsonEvents,
            "SccSoundEvents catalog and the mod sounds.json files must list the same events");

        String source = javaSource();
        for (String full : jsonEvents) {
            int colon = full.indexOf(':');
            String domain = full.substring(0, colon);
            String path = full.substring(colon + 1);
            assertTrue(
                source.contains("\"" + path + "\"") || source.contains("\"" + full + "\"")
                    || source.contains("\":" + path + "\""),
                "sound event " + full + " is in sounds.json but not named in the Java code");
        }
    }

    @Test
    void everyMappedSoundIsAValidOnePointSevenTenOrModEvent() {
        Set<String> modEvents = new LinkedHashSet<String>(SccSoundEvents.ALL_PLAYED_EVENTS);
        for (Map.Entry<String, String> entry : SccSoundEvents.MAPPING.entrySet()) {
            String target = entry.getValue();
            assertNotNull(target, entry.getKey());
            if (target.startsWith("scc_unofficial:") || target.startsWith("scc_sky:") || target.startsWith("scc_fx:")) {
                assertTrue(modEvents.contains(target), entry.getKey() + " maps to unknown event " + target);
            } else {
                assertTrue(VANILLA_1_7_10.contains(target), entry.getKey() + " maps to unknown 1.7.10 sound " + target);
            }
        }
        for (String original : Arrays.asList(
            "AMETHYST_BLOCK_CHIME",
            "AMETHYST_BLOCK_RESONATE",
            "AMETHYST_BLOCK_HIT",
            "AMETHYST_CLUSTER_BREAK",
            "BEACON_POWER_SELECT",
            "BEACON_ACTIVATE",
            "BEACON_DEACTIVATE",
            "BELL_RESONATE",
            "NOTE_BLOCK_CHIME",
            "NOTE_BLOCK_BASS",
            "MACE_SMASH_GROUND_HEAVY",
            "RESPAWN_ANCHOR_DEPLETE",
            "TRIDENT_HIT",
            "ARMOR_EQUIP_NETHERITE",
            "SHIELD_BLOCK",
            "PLAYER_ATTACK_SWEEP",
            "PLAYER_ATTACK_CRIT",
            "SMITHING_TABLE_USE",
            "ARMOR_EQUIP_ELYTRA",
            "FIREWORK_ROCKET_TWINKLE",
            "FIREWORK_ROCKET_LAUNCH",
            "ENDERMAN_TELEPORT",
            "FIRE_EXTINGUISH",
            "ARROW_SHOOT",
            "ARROW_HIT")) {
            assertTrue(SccSoundEvents.MAPPING.containsKey(original), "missing mapping for " + original);
        }
    }

    @Test
    void everySubtitleKeyExistsInBothLanguages() throws Exception {
        Path assets = moduleRoot().resolve("src/main/resources/assets");
        Map<String, String> en = new LinkedHashMap<String, String>();
        Map<String, String> pt = new LinkedHashMap<String, String>();
        try (Stream<Path> walk = Files.walk(assets)) {
            List<Path> files = new ArrayList<Path>();
            walk.filter(Files::isRegularFile)
                .forEach(files::add);
            Collections.sort(files);
            for (Path file : files) {
                String normalized = file.toString()
                    .replace('\\', '/');
                if (normalized.endsWith("/en_US.lang")) {
                    en.putAll(readLang(file));
                } else if (normalized.endsWith("/pt_BR.lang")) {
                    pt.putAll(readLang(file));
                }
            }
        }
        ClassLoader loader = SoundAssetsTest.class.getClassLoader();
        for (String namespace : NAMESPACES) {
            JsonObject json = readJson(loader, "assets/" + namespace + "/sounds.json");
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                JsonObject event = entry.getValue()
                    .getAsJsonObject();
                if (!event.has("subtitle")) {
                    continue;
                }
                String subtitle = event.get("subtitle")
                    .getAsString();
                assertTrue(en.containsKey(subtitle), "missing en subtitle " + subtitle);
                assertTrue(pt.containsKey(subtitle), "missing pt subtitle " + subtitle);
            }
        }
    }

    private static JsonObject readJson(ClassLoader loader, String path) throws IOException {
        InputStream stream = loader.getResourceAsStream(path);
        if (stream == null) {
            return null;
        }
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader)
                .getAsJsonObject();
        }
    }

    private static boolean hasOgg(ClassLoader loader, String path) throws IOException {
        InputStream stream = loader.getResourceAsStream(path);
        if (stream == null) {
            return false;
        }
        try {
            byte[] header = new byte[4];
            if (stream.read(header) != 4) {
                return false;
            }
            return header[0] == 'O' && header[1] == 'g' && header[2] == 'g' && header[3] == 'S';
        } finally {
            stream.close();
        }
    }

    private static Map<String, String> readLang(Path file) throws IOException {
        Map<String, String> map = new LinkedHashMap<String, String>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int split = line.indexOf('=');
                if (split > 0) {
                    map.put(
                        line.substring(0, split)
                            .trim(),
                        line.substring(split + 1));
                }
            }
        }
        return map;
    }

    private static String javaSource() throws IOException {
        Path root = moduleRoot().resolve("src/main/java");
        StringBuilder out = new StringBuilder();
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> files = new ArrayList<Path>();
            walk.filter(
                path -> path.toString()
                    .endsWith(".java"))
                .forEach(files::add);
            Collections.sort(files);
            for (Path file : files) {
                out.append(new String(Files.readAllBytes(file), StandardCharsets.UTF_8))
                    .append('\n');
            }
        }
        return out.toString();
    }

    private static Path moduleRoot() {
        Path direct = Paths.get("")
            .toAbsolutePath();
        if (Files.isDirectory(direct.resolve("src/main/resources/assets"))) {
            return direct;
        }
        Path nested = direct.resolve("versions/1.7.10");
        if (Files.isDirectory(nested.resolve("src/main/resources/assets"))) {
            return nested;
        }
        throw new IllegalStateException("Cannot find module root from " + direct);
    }
}
