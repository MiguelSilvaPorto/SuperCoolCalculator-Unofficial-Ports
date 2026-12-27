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
import java.util.LinkedHashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class StarForgeAssetsTest {

    /** Films beside the original showed ports between all frames; there they are only where a cable arrives. */
    @Test
    void formedFrameShowsPortsOnlyTowardCablesAndNetworkParts() {
        assertTrue(
            BlockStarForgeFrame.hasPortTo(new io.github.miguelsilvaporto.sccport.block.BlockCable()),
            "a cable gets its port");
        assertFalse(BlockStarForgeFrame.hasPortTo(null));
        for (Block own : new Block[] { new BlockStarForgeFrame(), new BlockFocusPylon(), new BlockStarForge(),
            new io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMirror(),
            new io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMast() }) {
            assertFalse(
                BlockStarForgeFrame.hasPortTo(own),
                own.getClass()
                    .getSimpleName() + " belongs to the structure itself");
        }
    }

    @Test
    void blockPropertiesMatchTheOriginalStarForge() {
        BlockStarForge core = new BlockStarForge();
        assertEquals(2.0F, core.getBlockHardness(null, 0, 0, 0), 0.0001F);
        assertEquals(6.0F, core.getExplosionResistance(null), 0.0001F);
        assertEquals(8, core.getLightValue());
        assertEquals(ForgeRendererIds.RENDER, core.getRenderType());
        assertFalse(core.renderAsNormalBlock());
        assertFalse(core.isOpaqueCube());
        assertTrue(core.createNewTileEntity(null, 0) instanceof TileEntityStarForge);
        assertTrue(BlockStarForge.isFormed(BlockStarForge.META_FORMED));
        assertFalse(BlockStarForge.isFormed(0));
        assertTrue(BlockStarForge.isLit(BlockStarForge.META_LIT));
        assertTrue(BlockStarForge.isLit(BlockStarForge.META_FORMED | BlockStarForge.META_LIT));
        assertFalse(BlockStarForge.isLit(BlockStarForge.META_FORMED));

        BlockStarForgeFrame frame = new BlockStarForgeFrame();
        assertEquals(2.0F, frame.getBlockHardness(null, 0, 0, 0), 0.0001F);
        assertEquals(6.0F, frame.getExplosionResistance(null), 0.0001F);
        assertEquals(ForgeRendererIds.RENDER, frame.getRenderType());
        assertFalse(frame.renderAsNormalBlock());
        assertFalse(frame.isOpaqueCube());
        assertTrue(BlockStarForgeFrame.isFormed(BlockStarForgeFrame.META_FORMED));
        assertFalse(BlockStarForgeFrame.isFormed(0));

        BlockFocusPylon pylon = new BlockFocusPylon();
        assertEquals(2.0F, pylon.getBlockHardness(null, 0, 0, 0), 0.0001F);
        assertEquals(6.0F, pylon.getExplosionResistance(null), 0.0001F);
        assertEquals(5, pylon.getLightValue());
        assertEquals(ForgeRendererIds.RENDER, pylon.getRenderType());
        assertFalse(pylon.renderAsNormalBlock());
        assertFalse(pylon.isOpaqueCube());
        assertTrue(BlockFocusPylon.isFormed(BlockFocusPylon.META_FORMED));
        assertFalse(BlockFocusPylon.isFormed(0));

        ItemForgeBlock item = new ItemForgeBlock(core);
        assertNotNull(item);
        ItemStack stack = new ItemStack(item, 1);
        assertEquals(item, stack.getItem());
        Block[] corners = { pylon, pylon, pylon, pylon };
        assertEquals(0b1111, StarForgeRules.pylonMask(corners));
    }

    @Test
    void forgeBlockTexturesExistAt32Pixels() throws IOException {
        String[] forgeNames = { "conduit", "core", "core_c", "crucible", "crucible_c", "crystal", "crystal_c", "hazard",
            "joint", "mirror", "mirror_c", "pipe", "plate", "ring", "steel", "tread", "trim", "vent", "vent_c" };
        for (String name : forgeNames) {
            String path = "assets/scc_unofficial/textures/blocks/star_forge/" + name + ".png";
            InputStream stream = getClass().getClassLoader()
                .getResourceAsStream(path);
            assertNotNull(stream, "missing " + path);
            try {
                BufferedImage image = ImageIO.read(stream);
                assertNotNull(image, "bad PNG " + path);
                assertEquals(32, image.getWidth(), path);
                assertEquals(32, image.getHeight(), path);
            } finally {
                stream.close();
            }
        }
    }

    @Test
    void forgeSoundsAndSoundJsonAreComplete() throws IOException {
        String[] keys = { "forge_laser", "forge_charge", "forge_complete", "forge_supernova", "forge_collapse" };
        InputStream stream = getClass().getClassLoader()
            .getResourceAsStream("assets/scc_unofficial/sounds.json");
        assertNotNull(stream);
        JsonObject json;
        try {
            json = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonObject();
        } finally {
            stream.close();
        }
        for (String key : keys) {
            assertTrue(json.has(key), "missing sound event " + key);
            JsonObject event = json.getAsJsonObject(key);
            assertEquals(
                "subtitles.scc." + key,
                event.get("subtitle")
                    .getAsString());
            JsonArray sounds = event.getAsJsonArray("sounds");
            assertEquals(1, sounds.size());
            assertEquals(
                "scc_unofficial:" + key,
                sounds.get(0)
                    .getAsString());
            String path = "assets/scc_unofficial/sounds/" + key + ".ogg";
            InputStream ogg = getClass().getClassLoader()
                .getResourceAsStream(path);
            assertNotNull(ogg, "missing " + path);
            try {
                byte[] header = new byte[4];
                assertEquals(4, ogg.read(header));
                assertEquals('O', header[0]);
                assertEquals('g', header[1]);
                assertEquals('g', header[2]);
                assertEquals('S', header[3]);
            } finally {
                ogg.close();
            }
        }
    }

    @Test
    void forgeGuiAndSubtitleTextsExistInBothLanguages() throws IOException {
        Map<String, String> en = lang("assets/scc_forge/lang/en_US.lang");
        Map<String, String> pt = lang("assets/scc_forge/lang/pt_BR.lang");
        String[] required = { "tile.star_forge.name", "tile.star_forge_frame.name", "tile.focus_pylon.name",
            "tile.star_anvil.name", "scc.tip.star_forge", "scc.tip.star_forge_frame", "scc.tip.focus_pylon",
            "scc.gui.forge.title", "scc.gui.forge.core", "scc.gui.forge.forging", "scc.gui.forge.charge",
            "scc.gui.forge.pylons", "scc.gui.forge.pylons.tip", "scc.gui.forge.upgrades",
            "scc.gui.forge.event.supernova", "scc.gui.forge.event.collapse", "scc.gui.forge.slot.work",
            "scc.gui.forge.slot.work.tip", "scc.gui.forge.slot.matter", "scc.gui.forge.slot.matter.tip",
            "scc.gui.forge.slot.output", "scc.gui.forge.slot.output.tip", "scc.gui.forge.slot.overclock",
            "scc.gui.forge.slot.overclock.tip", "scc.gui.forge.slot.regulator", "scc.gui.forge.slot.regulator.tip",
            "scc.gui.forge.state.idle", "scc.gui.forge.state.charging", "scc.gui.forge.state.incomplete",
            "scc.gui.forge.state.nopylon", "scc.gui.forge.state.blocked", "scc.gui.forge.state.nomatter",
            "scc.gui.forge.state.full", "scc.gui.forge.state.nonetwork", "scc.gui.forge.state.nopower",
            "subtitles.scc.forge_laser", "subtitles.scc.forge_charge", "subtitles.scc.forge_complete",
            "subtitles.scc.forge_supernova", "subtitles.scc.forge_collapse" };
        for (String key : required) {
            assertNotNull(en.get(key), "missing en " + key);
            assertNotNull(pt.get(key), "missing pt " + key);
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
        }
        assertEquals(en.keySet(), pt.keySet());
    }

    private static Map<String, String> lang(String resource) throws IOException {
        Map<String, String> map = new LinkedHashMap<String, String>();
        InputStream stream = StarForgeAssetsTest.class.getClassLoader()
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
                assertTrue(split > 0, "malformed " + resource + ": " + line);
                map.put(trimmed.substring(0, split), trimmed.substring(split + 1));
            }
        } finally {
            reader.close();
        }
        return map;
    }
}
