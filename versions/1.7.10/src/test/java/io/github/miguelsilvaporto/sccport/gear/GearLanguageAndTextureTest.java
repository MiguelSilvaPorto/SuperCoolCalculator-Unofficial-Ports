package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.LanguageRegistry;

class GearLanguageAndTextureTest {

    private static final String[] TIERED_TYPES = { "stellar_drill", "stellar_blade", "stellar_bow",
        "stellar_exo_helmet", "stellar_exo_chestplate", "stellar_exo_leggings", "stellar_exo_boots" };

    @Test
    void bothLanguagesHaveEveryItemNameAndTooltipKey() throws Exception {
        Map<String, String> en = readLang("en_US");
        Map<String, String> pt = readLang("pt_BR");
        List<String> itemKeys = new ArrayList<String>();
        itemKeys.add("item.stellar_drill.name");
        itemKeys.add("item.stellar_blade.name");
        itemKeys.add("item.stellar_bow.name");
        itemKeys.add("item.stellar_exo_helmet.name");
        itemKeys.add("item.stellar_exo_chestplate.name");
        itemKeys.add("item.stellar_exo_leggings.name");
        itemKeys.add("item.stellar_exo_boots.name");
        itemKeys.add("item.star_shield.name");
        for (StellarModule module : StellarModule.values()) {
            itemKeys.add("item.stellar_module_" + module.id + ".name");
        }
        for (String key : itemKeys) {
            assertHas(en, key);
            assertHas(pt, key);
            assertNotEquals(en.get(key), pt.get(key), "translated name differs: " + key);
            assertFalse(
                en.get(key)
                    .contains("%s"),
                key);
            assertFalse(
                pt.get(key)
                    .contains("%s"),
                key);
        }
        assertEquals("Netherite Base", en.get("scc.gear.tier.basic"));
        assertEquals("Stellar Drill", en.get("item.stellar_drill.name"));
        assertEquals("Broca Estelar", pt.get("item.stellar_drill.name"));
        assertEquals("Stellar Module: Clarity", en.get("item.stellar_module_clarity.name"));
        assertEquals("Módulo Estelar: Clareza", pt.get("item.stellar_module_clarity.name"));

        List<String> keys = new ArrayList<String>();
        for (String tier : StellarGear.LANG_TIER_IDS) {
            keys.add("scc.gear.tier." + tier);
        }
        for (GearEffect effect : GearEffect.values()) {
            keys.add("scc.gear.effect." + effect.id);
            keys.add("scc.gear.effect." + effect.id + ".desc");
        }
        for (StellarModule module : StellarModule.values()) {
            keys.add("scc.module." + module.id);
            keys.add("scc.module." + module.id + ".desc");
            keys.add("scc.module." + module.id + ".effect");
        }
        for (ModuleInfo.CostKind kind : ModuleInfo.CostKind.values()) {
            keys.add(
                "scc.module.cost." + kind.name()
                    .toLowerCase(java.util.Locale.ROOT));
        }
        for (String part : new String[] { "drill", "blade", "bow", "helmet", "chestplate", "leggings", "boots" }) {
            keys.add("scc.module.part." + part);
        }
        for (String id : GearDesign.DESIGN_IDS) {
            keys.add("scc.design." + id);
        }
        String[] fixed = { "scc.gear.tip.tier", "scc.gear.tip.energy", "scc.gear.tip.empty", "scc.gear.tip.locked",
            "scc.gear.tip.on", "scc.gear.tip.off", "scc.gear.tip.hull", "scc.gear.tip.resonance", "scc.gear.tip.shield",
            "scc.gear.tip.wings", "scc.gear.tip.wings.how", "scc.gear.tip.area", "scc.gear.tip.silk",
            "scc.gear.tip.fortune", "scc.gear.tip.omni", "scc.gear.tip.omni.how", "scc.gear.tip.design",
            "scc.gear.tip.shift", "scc.gear.tip.setbonus", "scc.gear.tip.use.drill", "scc.gear.tip.use.blade",
            "scc.gear.tip.use.bow", "scc.gear.tip.use.exo", "scc.gear.tip.use.shield", "scc.gear.ui.wings.creative",
            "scc.gear.ui.wings.elytra", "scc.gear.ui.wings.boost.0", "scc.gear.ui.wings.boost.1",
            "scc.gear.ui.wings.boost.2", "scc.gear.ui.wings.boost.3", "scc.module.tip.fits", "scc.module.tip.gear",
            "scc.module.tip.how", "scc.module.tip.max", "scc.module.tip.load", "scc.module.tip.stack",
            "scc.module.tip.upkeep", "scc.module.why.fits", "scc.module.why.slots", "scc.module.why.max",
            "scc.module.why.tier", "scc.module.msg.installed", "scc.module.msg.removed", "scc.module.msg.none",
            "itemGroup.scc_unofficial_gear", "scc.gear.ui.title", "scc.gear.ui.on", "scc.gear.ui.off",
            "scc.gear.ui.toggle.tip", "scc.gear.ui.size", "scc.gear.ui.size.tip", "scc.gear.ui.depth",
            "scc.gear.ui.depth.tip", "scc.gear.ui.depth.title", "scc.gear.ui.drops.tip", "scc.gear.ui.unlink",
            "scc.gear.ui.unlink.tip", "scc.gear.ui.linked", "scc.gear.ui.linked.tip", "scc.gear.ui.from",
            "scc.gear.ui.locked", "scc.gear.ui.click.next", "scc.gear.ui.bow.flight", "scc.gear.ui.bow.flight.tip",
            "scc.gear.ui.bow.straight", "scc.gear.ui.bow.arc", "scc.gear.ui.bow.targets", "scc.gear.ui.bow.targets.0",
            "scc.gear.ui.bow.targets.1", "scc.gear.ui.bow.targets.2", "scc.gear.ui.bow.targets.3",
            "scc.gear.ui.bow.targets.tip", "scc.gear.ui.silk", "scc.gear.ui.fortune", "scc.gear.msg.cooldown",
            "scc.module.ui.title", "scc.module.ui.available", "scc.module.ui.installed", "scc.module.ui.button",
            "scc.module.ui.button.tip", "scc.module.ui.load", "scc.module.ui.load.title", "scc.module.ui.load.tip",
            "scc.module.ui.load.bar", "scc.module.ui.load.free", "scc.module.ui.load.free.tip", "scc.module.ui.load.of",
            "scc.module.ui.slots", "scc.module.ui.cap", "scc.module.ui.next", "scc.module.ui.next.fits",
            "scc.module.ui.next.off", "scc.module.ui.none", "scc.module.ui.nothing", "scc.module.ui.click.inv",
            "scc.module.ui.toggle.on", "scc.module.ui.toggle.off", "scc.module.ui.remove", "scc.module.ui.remove.tip",
            "scc.module.ui.level", "scc.module.ui.level.click", "scc.module.ui.level.more",
            "scc.module.ui.level.budget", "scc.module.ui.state.on", "scc.module.ui.state.off",
            "scc.module.ui.socket.tip", "scc.module.ui.locked", "scc.module.ui.locked.tip", "scc.module.ui.upkeep",
            "scc.module.why.slots", "scc.module.why.tier", "scc.module.why.max", "scc.gear.msg.linked",
            "scc.gear.msg.nochronon", "scc.gear.msg.nopower", "scc.gear.msg.timestop", "scc.gear.msg.toggled",
            "scc.gear.tip.linked" };
        for (String key : fixed) {
            keys.add(key);
        }
        for (String key : keys) {
            assertHas(en, key);
            assertHas(pt, key);
        }
        GearLang.register();
        assertEquals(
            "Stellar Drill",
            LanguageRegistry.instance()
                .getStringLocalization("item.stellar_drill.name", "en_US"));
        assertEquals(
            "Broca Estelar",
            LanguageRegistry.instance()
                .getStringLocalization("item.stellar_drill.name", "pt_BR"));
        assertEquals(
            "Stellar Gear",
            LanguageRegistry.instance()
                .getStringLocalization("itemGroup.scc_unofficial_gear", "en_US"));
        assertEquals(
            "Equipamento Estelar",
            LanguageRegistry.instance()
                .getStringLocalization("itemGroup.scc_unofficial_gear", "pt_BR"));
    }

    private static void assertHas(Map<String, String> lang, String key) {
        String value = lang.get(key);
        assertNotNull(value, "missing translation " + key);
        assertFalse(
            value.trim()
                .isEmpty(),
            "empty translation " + key);
        assertNotEquals(key, value, "untranslated key " + key);
    }

    @Test
    void everyReferencedTextureExistsAndHasExpectedDimensions() throws Exception {
        Set<String> paths = new HashSet<String>();
        for (String type : TIERED_TYPES) {
            for (String tier : StellarGear.TIER_IDS) {
                paths.add("assets/scc_unofficial/textures/items/" + type + "_" + tier + ".png");
                paths.add("assets/scc_unofficial/textures/items/design/" + type + "_" + tier + ".png");
                if ("stellar_bow".equals(type)) {
                    for (int pull = 0; pull < 3; pull++) {
                        paths.add(
                            "assets/scc_unofficial/textures/items/stellar_bow_" + tier + "_pulling_" + pull + ".png");
                        paths.add(
                            "assets/scc_unofficial/textures/items/design/stellar_bow_" + tier
                                + "_pulling_"
                                + pull
                                + ".png");
                    }
                }
            }
        }
        for (StellarModule module : StellarModule.values()) {
            paths.add("assets/scc_unofficial/textures/items/stellar_module_" + module.id + ".png");
        }
        paths.add("assets/scc_unofficial/textures/items/star_shield.png");
        for (String tier : StellarGear.TIER_IDS) {
            paths.add("assets/scc_unofficial/textures/models/armor/stellar_exo_" + tier + "_layer_1.png");
            paths.add("assets/scc_unofficial/textures/models/armor/stellar_exo_" + tier + "_layer_2.png");
            paths.add("assets/scc_unofficial/textures/models/armor/stellar_exo_" + tier + "_design_layer_1.png");
            paths.add("assets/scc_unofficial/textures/models/armor/stellar_exo_" + tier + "_design_layer_2.png");
            paths.add("assets/scc_unofficial/textures/entity/star_arrow_" + tier + ".png");
        }
        assertEquals(171, paths.size());
        for (String path : paths) {
            int[] dimensions = readPngDimensions(path);
            if (path.contains("/models/armor/")) {
                assertEquals(64, dimensions[0], "width of " + path);
                assertEquals(32, dimensions[1], "height of " + path);
            } else if (path.contains("/textures/entity/")) {
                assertEquals(32, dimensions[0], "width of " + path);
                assertEquals(32, dimensions[1], "height of " + path);
            } else {
                assertEquals(16, dimensions[0], "width of " + path);
                assertEquals(16, dimensions[1], "height of " + path);
            }
        }
    }

    private static Map<String, String> readLang(String lang) throws Exception {
        String path = "assets/scc_unofficial/gear_lang/" + lang + ".lang";
        InputStream stream = GearLanguageAndTextureTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(stream, "missing lang resource " + path);
        Map<String, String> map = new LinkedHashMap<String, String>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int split = line.indexOf('=');
                assertTrue(split > 0, "bad lang line in " + lang + ": " + line);
                String key = line.substring(0, split);
                assertFalse(map.containsKey(key), "duplicate lang key " + key + " in " + lang);
                map.put(key, line.substring(split + 1));
            }
        }
        assertFalse(map.isEmpty());
        return map;
    }

    private static int[] readPngDimensions(String path) throws Exception {
        InputStream stream = GearLanguageAndTextureTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(stream, "missing texture " + path);
        DataInputStream data = new DataInputStream(stream);
        try {
            byte[] signature = new byte[8];
            data.readFully(signature);
            byte[] expected = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };
            for (int i = 0; i < expected.length; i++) {
                assertEquals(expected[i], signature[i], "PNG signature of " + path);
            }
            int length = data.readInt();
            assertEquals(13, length, "IHDR length of " + path);
            byte[] type = new byte[4];
            data.readFully(type);
            assertEquals('I', type[0]);
            assertEquals('H', type[1]);
            assertEquals('D', type[2]);
            assertEquals('R', type[3]);
            int width = data.readInt();
            int height = data.readInt();
            return new int[] { width, height };
        } finally {
            data.close();
        }
    }
}
