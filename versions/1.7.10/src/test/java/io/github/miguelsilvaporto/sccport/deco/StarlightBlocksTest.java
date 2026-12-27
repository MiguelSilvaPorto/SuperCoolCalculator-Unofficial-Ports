package io.github.miguelsilvaporto.sccport.deco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.imageio.ImageIO;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBreakable;
import net.minecraft.block.BlockSlab;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class StarlightBlocksTest {

    @Test
    void everyStarColourHasFiveBlocksWithOriginalProperties() {
        assertEquals(5, Starlight.TIERS.size());
        for (SccTier tier : Starlight.TIERS) {
            BlockStarlightLamp lamp = DecoBlocks.lamp(tier);
            BlockStarlightGlass glass = DecoBlocks.glass(tier);
            BlockStarlightPath path = DecoBlocks.path(tier);
            BlockStarlightPath doublePath = DecoBlocks.pathDouble(tier);
            assertNotNull(lamp, tier.id());
            assertNotNull(glass, tier.id());
            assertNotNull(path, tier.id());
            assertNotNull(doublePath, tier.id());

            assertEquals("tile.starlight_lamp_" + tier.id(), lamp.getUnlocalizedName());
            assertEquals("tile.starlight_glass_" + tier.id(), glass.getUnlocalizedName());
            assertEquals("tile.starlight_path_" + tier.id(), path.getUnlocalizedName());
            assertEquals(15, lamp.getLightValue(), tier.id());
            assertEquals(15, glass.getLightValue(), tier.id());
            assertEquals(15, path.getLightValue(), tier.id());
            assertEquals(15, doublePath.getLightValue(), tier.id());
            assertEquals(0.6F, lamp.getBlockHardness(null, 0, 0, 0), 0.0001F);
            assertEquals(0.6F, lamp.getExplosionResistance(null), 0.0001F);
            assertEquals(0.4F, glass.getBlockHardness(null, 0, 0, 0), 0.0001F);
            assertEquals(0.4F, glass.getExplosionResistance(null), 0.0001F);
            assertEquals(1.5F, path.getBlockHardness(null, 0, 0, 0), 0.0001F);
            assertEquals(6.0F, path.getExplosionResistance(null), 0.0001F);
            assertEquals(Block.soundTypeGlass, lamp.stepSound);
            assertEquals(Block.soundTypeGlass, glass.stepSound);
            assertEquals(Block.soundTypeStone, path.stepSound);
            assertTrue(lamp.isOpaqueCube());
            assertTrue(lamp.renderAsNormalBlock());
            assertFalse(glass.isOpaqueCube());
            assertFalse(glass.renderAsNormalBlock());
            assertTrue(glass instanceof BlockBreakable);
            assertEquals(0, glass.getLightOpacity());
            assertEquals(1, glass.getRenderBlockPass());
            assertTrue(path instanceof BlockSlab);
            assertFalse(path.isDoublePath());
            assertTrue(doublePath.isDoublePath());
            assertEquals("tile.starlight_path_" + tier.id(), path.func_150002_b(0));
            assertEquals("tile.starlight_path_" + tier.id(), doublePath.func_150002_b(0));
            assertEquals(1, path.quantityDropped(null));
            assertEquals(2, doublePath.quantityDropped(null));
            assertEquals(0, path.damageDropped(8));
            assertEquals(0, doublePath.damageDropped(0));
            assertEquals(lamp.tier(), tier);
            assertEquals(glass.tier(), tier);
            assertEquals(path.tier(), tier);
            assertEquals(doublePath.tier(), tier);
            assertEquals(DecoBlocks.pathDouble(tier), path.doubleBlock());
            assertEquals(DecoBlocks.path(tier), doublePath.halfBlock());
        }
    }

    @Test
    void starlightTexturesAndAnimationsExistForAllFifteenBlocks() throws Exception {
        for (SccTier tier : Starlight.TIERS) {
            assertTexture("starlight_lamp_" + tier.id(), 16);
            assertTexture("starlight_glass_" + tier.id(), 16);
            assertTexture("starlight_path_" + tier.id(), 16);
            assertTexture("starlight_path_" + tier.id() + "_side", 16);
            assertMcmeta("starlight_lamp_" + tier.id());
            assertMcmeta("starlight_glass_" + tier.id());
            assertMcmeta("starlight_path_" + tier.id());
            assertMcmeta("starlight_path_" + tier.id() + "_side");
        }
    }

    private static void assertTexture(String name, int width) throws Exception {
        InputStream in = StarlightBlocksTest.class
            .getResourceAsStream("/assets/scc_unofficial/textures/blocks/" + name + ".png");
        assertNotNull(in, "missing texture " + name);
        try {
            BufferedImage image = ImageIO.read(in);
            assertNotNull(image, name);
            assertEquals(width, image.getWidth(), name);
            assertTrue(image.getHeight() >= width && image.getHeight() % width == 0, name);
        } finally {
            in.close();
        }
    }

    private static void assertMcmeta(String name) throws Exception {
        InputStream in = StarlightBlocksTest.class
            .getResourceAsStream("/assets/scc_unofficial/textures/blocks/" + name + ".png.mcmeta");
        assertNotNull(in, "missing animation metadata " + name);
        try {
            byte[] buffer = new byte[512];
            int read = in.read(buffer);
            String text = new String(buffer, 0, Math.max(0, read), "UTF-8");
            assertTrue(text.contains("\"frametime\""), name);
            assertTrue(text.contains("\"interpolate\": true") || text.contains("\"interpolate\":true"), name);
        } finally {
            in.close();
        }
    }

    @Test
    void tooltipHasTheOriginalTwoLines() {
        List<String> tooltip = new ArrayList<String>();
        Starlight.addTooltip(SccTier.RED_DWARF, tooltip);
        assertEquals(2, tooltip.size());
        assertTrue(
            tooltip.get(0)
                .startsWith(
                    Starlight.chatColor(SccTier.RED_DWARF)
                        .toString()));
        assertTrue(
            tooltip.get(1)
                .contains("scc.starlight.tip2"));
        tooltip.clear();
        Starlight.addTooltip(SccTier.SINGULARITY, tooltip);
        assertTrue(
            tooltip.get(0)
                .startsWith(
                    Starlight.chatColor(SccTier.SINGULARITY)
                        .toString()));
    }

    @Test
    void everyBlockNameHasATranslationInBothLanguages() throws Exception {
        for (String lang : new String[] { "en_US", "pt_BR" }) {
            InputStream in = StarlightBlocksTest.class.getResourceAsStream("/assets/scc_deco/lang/" + lang + ".lang");
            assertNotNull(in, lang);
            Set<String> keys = new HashSet<String>();
            try {
                java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(in, "UTF-8"));
                String line;
                while ((line = reader.readLine()) != null) {
                    int split = line.indexOf('=');
                    if (split > 0) {
                        keys.add(line.substring(0, split));
                        assertTrue(
                            line.substring(split + 1)
                                .trim()
                                .length() > 0,
                            line);
                    }
                }
            } finally {
                in.close();
            }
            for (SccTier tier : Starlight.TIERS) {
                assertTrue(keys.contains("tile." + Starlight.lampName(tier) + ".name"), lang + " lamp " + tier.id());
                assertTrue(keys.contains("tile." + Starlight.glassName(tier) + ".name"), lang + " glass " + tier.id());
                assertTrue(keys.contains("tile." + Starlight.pathName(tier) + ".name"), lang + " path " + tier.id());
            }
            assertTrue(keys.contains(Starlight.TIP), lang);
            assertTrue(keys.contains(Starlight.TIP_DYE), lang);
        }
    }
}
