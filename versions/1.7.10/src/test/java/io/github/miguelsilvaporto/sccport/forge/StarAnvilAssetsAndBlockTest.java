package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class StarAnvilAssetsAndBlockTest {

    @Test
    void facingIsClockwiseFromThePlayerAndAxisMatchesTheShape() {
        assertEquals(1, BlockStarAnvil.facingFromYaw(0.0F));
        assertEquals(2, BlockStarAnvil.facingFromYaw(90.0F));
        assertEquals(3, BlockStarAnvil.facingFromYaw(180.0F));
        assertEquals(0, BlockStarAnvil.facingFromYaw(270.0F));
        assertEquals(1, BlockStarAnvil.facingFromYaw(-360.0F));
        assertEquals(1, BlockStarAnvil.facingFromYaw(359.0F));
        assertTrue(BlockStarAnvil.isXAxis(1));
        assertTrue(BlockStarAnvil.isXAxis(3));
        assertFalse(BlockStarAnvil.isXAxis(0));
        assertFalse(BlockStarAnvil.isXAxis(2));
        assertFalse(BlockStarAnvil.isXAxis(4 | 0));
        assertTrue(BlockStarAnvil.isXAxis(4 | 1));
    }

    @Test
    void blockPropertiesAndItemFollowTheOriginalAnvil() {
        BlockStarAnvil block = new BlockStarAnvil();
        assertEquals(5.0F, block.getBlockHardness(null, 0, 0, 0), 0.0001F);
        assertEquals(1200.0F, block.getExplosionResistance(null), 0.0001F);
        assertEquals(4, block.getLightValue());
        assertFalse(block.renderAsNormalBlock());
        assertFalse(block.isOpaqueCube());
        assertEquals(ForgeRendererIds.RENDER, block.getRenderType());
        assertNotNull(block.createNewTileEntity(null, 0));
        assertTrue(block.createNewTileEntity(null, 0) instanceof TileEntityStarAnvil);
        ItemForgeBlock item = new ItemForgeBlock(block);
        assertEquals(block, item.field_150939_a);
    }

    @Test
    void anvilTexturesAndAnimationExist() throws IOException {
        String[] names = { "star_anvil_base", "star_anvil_bottom", "star_anvil_core_lit", "star_anvil_end",
            "star_anvil_side", "star_anvil_top" };
        for (String name : names) {
            String path = "assets/scc_unofficial/textures/blocks/" + name + ".png";
            InputStream stream = getClass().getClassLoader()
                .getResourceAsStream(path);
            assertNotNull(stream, "missing " + path);
            try {
                BufferedImage image = ImageIO.read(stream);
                assertNotNull(image, "bad PNG " + path);
                assertEquals(16, image.getWidth(), path);
                assertTrue(
                    image.getHeight() >= 16 && image.getHeight() % 16 == 0,
                    path + " should be square or an animation strip");
            } finally {
                stream.close();
            }
        }
        InputStream meta = getClass().getClassLoader()
            .getResourceAsStream("assets/scc_unofficial/textures/blocks/star_anvil_core_lit.png.mcmeta");
        assertNotNull(meta);
        try {
            JsonObject json = new JsonParser().parse(new InputStreamReader(meta, StandardCharsets.UTF_8))
                .getAsJsonObject();
            assertTrue(json.has("animation"));
            assertTrue(
                json.getAsJsonObject("animation")
                    .has("frametime"));
        } finally {
            meta.close();
        }
    }

}
