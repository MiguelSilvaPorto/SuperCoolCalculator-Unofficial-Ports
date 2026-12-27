package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class ForgeMaterialsTest {

    private static final String[] ANIMATED = { "blue_plasma", "dark_matter", "neutronium", "red_dwarf_ember",
        "sun_core", "solar_prism", "plasma_prism", "pulsar_prism", "horizon_prism", "chronon" };

    @Test
    void materialsMatchTheOriginalNamesStacksAndRarities() {
        Map<String, Integer> stacks = new LinkedHashMap<String, Integer>();
        stacks.put("stellar_steel_ingot", 64);
        stacks.put("star_shard", 64);
        stacks.put("red_dwarf_ember", 64);
        stacks.put("sun_core", 64);
        stacks.put("blue_plasma", 64);
        stacks.put("neutronium", 64);
        stacks.put("dark_matter", 64);
        stacks.put("chronon", 64);
        stacks.put("protostar_shell", 16);
        stacks.put("red_dwarf_seed", 16);
        stacks.put("yellow_star_seed", 16);
        stacks.put("blue_giant_seed", 16);
        stacks.put("star_core_red_dwarf", 16);
        stacks.put("star_core_yellow_star", 16);
        stacks.put("star_core_blue_giant", 16);
        stacks.put("star_core_neutron_star", 16);
        stacks.put("star_core_singularity", 16);
        stacks.put("solar_prism", 64);
        stacks.put("plasma_prism", 64);
        stacks.put("pulsar_prism", 64);
        stacks.put("horizon_prism", 64);
        stacks.put("forge_overclock", 64);
        stacks.put("forge_regulator", 64);
        assertEquals(
            23,
            ForgeMaterials.all()
                .size());
        assertEquals(
            stacks.keySet(),
            ForgeMaterials.byName()
                .keySet());
        for (Map.Entry<String, Integer> entry : stacks.entrySet()) {
            Item item = ForgeMaterials.byName()
                .get(entry.getKey());
            assertNotNull(item, entry.getKey());
            assertEquals("item." + entry.getKey(), item.getUnlocalizedName());
            assertEquals(
                entry.getValue()
                    .intValue(),
                item.getItemStackLimit(),
                entry.getKey());
            assertEquals(
                entry.getValue()
                    .intValue(),
                new ItemStack(item).getMaxStackSize(),
                entry.getKey());
            assertEquals(entry.getKey(), ForgeMaterials.name(item));
            assertFalse(item.getHasSubtypes(), entry.getKey());
        }
        assertRarity(ForgeMaterials.RED_DWARF_EMBER, EnumRarity.uncommon);
        assertRarity(ForgeMaterials.SUN_CORE, EnumRarity.uncommon);
        assertRarity(ForgeMaterials.BLUE_PLASMA, EnumRarity.uncommon);
        assertRarity(ForgeMaterials.NEUTRONIUM, EnumRarity.rare);
        assertRarity(ForgeMaterials.DARK_MATTER, EnumRarity.epic);
        assertRarity(ForgeMaterials.CHRONON, EnumRarity.epic);
        assertRarity(ForgeMaterials.SOLAR_PRISM, EnumRarity.uncommon);
        assertRarity(ForgeMaterials.PLASMA_PRISM, EnumRarity.uncommon);
        assertRarity(ForgeMaterials.PULSAR_PRISM, EnumRarity.rare);
        assertRarity(ForgeMaterials.HORIZON_PRISM, EnumRarity.epic);
        assertRarity(ForgeMaterials.STELLAR_STEEL_INGOT, EnumRarity.uncommon);
    }

    @Test
    void starCoresFollowTierRarityAndSingularityFoil() {
        SccTier[] tiers = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        StarCoreItem[] cores = { ForgeMaterials.STAR_CORE_RED_DWARF, ForgeMaterials.STAR_CORE_YELLOW_STAR,
            ForgeMaterials.STAR_CORE_BLUE_GIANT, ForgeMaterials.STAR_CORE_NEUTRON_STAR,
            ForgeMaterials.STAR_CORE_SINGULARITY };
        EnumRarity[] rarities = { EnumRarity.uncommon, EnumRarity.uncommon, EnumRarity.uncommon, EnumRarity.rare,
            EnumRarity.epic };
        for (int i = 0; i < cores.length; i++) {
            assertEquals(tiers[i], cores[i].tier());
            assertEquals("item.star_core_" + tiers[i].id(), cores[i].getUnlocalizedName());
            assertEquals(rarities[i], cores[i].getRarity(new ItemStack(cores[i])));
            assertEquals(tiers[i] == SccTier.SINGULARITY, cores[i].hasEffect(new ItemStack(cores[i])));
            List<String> lines = new ArrayList<String>();
            cores[i].addInformation(new ItemStack(cores[i]), null, lines, false);
            assertFalse(lines.isEmpty(), cores[i].getUnlocalizedName());
            assertTrue(
                lines.get(0)
                    .contains("Bigorna Estelar")
                    || lines.get(0)
                        .contains("Star Anvil"),
                "core tooltip starts with the tier step: " + lines.get(0));
        }
    }

    @Test
    void starMaterialsAreNotInTheOreDictionary() {
        assertTrue(
            ForgeMaterials.oreDictionaryNames()
                .isEmpty());
        Set<String> forbidden = new HashSet<String>(ForgeCompatibility.FORBIDDEN_ORE_NAMES);
        assertTrue(forbidden.contains("ingotNeutronium"));
        assertTrue(forbidden.contains("dustNeutronium"));
        for (String name : ForgeMaterials.oreDictionaryNames()) {
            assertFalse(forbidden.contains(name), "GregTech ore dictionary clash: " + name);
        }
    }

    @Test
    void everyMaterialTextureExistsWithTheRightShapeAndAnimation() throws IOException {
        Set<String> animated = new HashSet<String>(Arrays.asList(ANIMATED));
        for (String id : ForgeMaterials.byName()
            .keySet()) {
            String path = "assets/scc_unofficial/textures/items/" + id + ".png";
            InputStream stream = getClass().getClassLoader()
                .getResourceAsStream(path);
            assertNotNull(stream, "missing texture " + path);
            BufferedImage image;
            try {
                image = ImageIO.read(stream);
            } finally {
                stream.close();
            }
            assertNotNull(image, "bad PNG " + path);
            assertEquals(16, image.getWidth(), path);
            assertTrue(image.getHeight() >= 16 && image.getHeight() % 16 == 0, path + " height " + image.getHeight());
            String metaPath = "assets/scc_unofficial/textures/items/" + id + ".png.mcmeta";
            InputStream meta = getClass().getClassLoader()
                .getResourceAsStream(metaPath);
            if (animated.contains(id)) {
                assertNotNull(meta, "missing animation " + metaPath);
                try {
                    JsonObject json = new JsonParser().parse(new InputStreamReader(meta, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                    assertTrue(json.has("animation"), metaPath);
                    assertTrue(
                        json.getAsJsonObject("animation")
                            .has("frametime"),
                        metaPath);
                } finally {
                    meta.close();
                }
                assertTrue(image.getHeight() > 16, path + " should be an animated strip");
            } else if (meta != null) {
                meta.close();
            }
        }
    }

    @Test
    void englishAndPortugueseForgeTextsMatch() throws IOException {
        Map<String, String> en = lang("assets/scc_forge/lang/en_US.lang");
        Map<String, String> pt = lang("assets/scc_forge/lang/pt_BR.lang");
        assertEquals(en.keySet(), pt.keySet());
        for (String key : en.keySet()) {
            assertFalse(
                en.get(key)
                    .trim()
                    .isEmpty(),
                "empty en " + key);
            assertFalse(
                pt.get(key)
                    .trim()
                    .isEmpty(),
                "empty pt " + key);
            assertEquals(placeholders(en.get(key)), placeholders(pt.get(key)), "placeholders differ: " + key);
        }
        for (String id : ForgeMaterials.byName()
            .keySet()) {
            assertHas(en, pt, "item." + id + ".name");
        }
        for (String block : new String[] { "star_forge", "star_forge_frame", "focus_pylon", "star_anvil" }) {
            assertHas(en, pt, "tile." + block + ".name");
        }
        String[] required = { "scc.star_shard.tip", "scc.tip.red_dwarf_ember", "scc.tip.sun_core",
            "scc.tip.blue_plasma", "scc.tip.neutronium", "scc.tip.dark_matter", "scc.tip.chronon",
            "scc.tip.protostar_shell", "scc.tip.red_dwarf_seed", "scc.tip.yellow_star_seed", "scc.tip.blue_giant_seed",
            "scc.tip.solar_prism", "scc.tip.plasma_prism", "scc.tip.pulsar_prism", "scc.tip.horizon_prism",
            "scc.tip.forge_overclock", "scc.tip.forge_regulator", "scc.tip.star_forge", "scc.tip.star_forge_frame",
            "scc.tip.focus_pylon", "itemGroup.scc_unofficial_forge", "scc.gear.core.tip", "scc.gear.core.blade",
            "scc.gear.core.drill", "scc.gear.core.helmet", "scc.gear.core.chestplate", "scc.gear.core.leggings",
            "scc.gear.core.boots", "scc.gear.core.bow", "scc.gear.core.shield", "scc.gear.anvil.upgrade",
            "scc.gear.anvil.resonance.button", "scc.gear.anvil.resonance.need", "scc.gear.anvil.wrongcore",
            "scc.gear.anvil.module.title", "scc.gui.forge.title", "scc.gui.forge.state.idle",
            "scc.gui.forge.state.charging", "scc.gui.forge.slot.work", "subtitles.scc.forge_laser" };
        for (String key : required) {
            assertHas(en, pt, key);
        }
    }

    private static void assertRarity(Item item, EnumRarity rarity) {
        assertEquals(rarity, item.getRarity(new ItemStack(item)));
    }

    private static void assertHas(Map<String, String> en, Map<String, String> pt, String key) {
        assertNotNull(en.get(key), "missing en " + key);
        assertNotNull(pt.get(key), "missing pt " + key);
    }

    private static int placeholders(String text) {
        int count = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) == '%' && (text.charAt(i + 1) == 's' || text.charAt(i + 1) == '%')) {
                count++;
                i++;
            }
        }
        return count;
    }

    private static Map<String, String> lang(String resource) throws IOException {
        Map<String, String> map = new LinkedHashMap<String, String>();
        InputStream stream = ForgeMaterialsTest.class.getClassLoader()
            .getResourceAsStream(resource);
        assertNotNull(stream, "missing " + resource);
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int split = trimmed.indexOf('=');
                assertTrue(split > 0, "malformed line in " + resource + ": " + line);
                map.put(trimmed.substring(0, split), trimmed.substring(split + 1));
            }
        } finally {
            reader.close();
        }
        return map;
    }
}
