package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.InputStream;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

class StarWingsTest {

    private static final float TOLERANCE = 1.0E-5F;

    @Test
    void geometryMatchesTheElytraModelOf1211AndTheTexturesFit() throws Exception {
        StarWingsModel model = new StarWingsModel();
        assertEquals(64, model.textureWidth);
        assertEquals(32, model.textureHeight);
        assertEquals(1, model.leftWing.boxes.size());
        assertEquals(1, model.rightWing.boxes.size());
        ExoArmorModel.ExoBox left = model.leftWing.boxes.get(0);
        assertEquals(22, left.u);
        assertEquals(0, left.v);
        assertEquals(-10.0F, left.x, TOLERANCE);
        assertEquals(0.0F, left.y, TOLERANCE);
        assertEquals(0.0F, left.z, TOLERANCE);
        assertEquals(10.0F, left.w, TOLERANCE);
        assertEquals(20.0F, left.h, TOLERANCE);
        assertEquals(2.0F, left.d, TOLERANCE);
        assertEquals(1.0F, left.growX, TOLERANCE);
        assertEquals(1.0F, left.growY, TOLERANCE);
        assertEquals(1.0F, left.growZ, TOLERANCE);
        assertFalse(left.mirror);
        ExoArmorModel.ExoBox right = model.rightWing.boxes.get(0);
        assertEquals(22, right.u);
        assertEquals(0, right.v);
        assertEquals(0.0F, right.x, TOLERANCE);
        assertEquals(0.0F, right.y, TOLERANCE);
        assertEquals(0.0F, right.z, TOLERANCE);
        assertEquals(10.0F, right.w, TOLERANCE);
        assertEquals(20.0F, right.h, TOLERANCE);
        assertEquals(2.0F, right.d, TOLERANCE);
        assertEquals(1.0F, right.growX, TOLERANCE);
        assertEquals(1.0F, right.growY, TOLERANCE);
        assertEquals(1.0F, right.growZ, TOLERANCE);
        assertTrue(right.mirror);
        assertEquals(5.0F, model.leftWing.rotationPointX, TOLERANCE);
        assertEquals(0.0F, model.leftWing.rotationPointY, TOLERANCE);
        assertEquals(-5.0F, model.rightWing.rotationPointX, TOLERANCE);
        assertEquals(0.0F, model.rightWing.rotationPointY, TOLERANCE);
        assertEquals(0.2617994F, model.leftWing.rotateAngleX, TOLERANCE);
        assertEquals(0.0F, model.leftWing.rotateAngleY, TOLERANCE);
        assertEquals(-0.2617994F, model.leftWing.rotateAngleZ, TOLERANCE);
        assertEquals(0.2617994F, model.rightWing.rotateAngleX, TOLERANCE);
        assertEquals(0.0F, model.rightWing.rotateAngleY, TOLERANCE);
        assertEquals(0.2617994F, model.rightWing.rotateAngleZ, TOLERANCE);
        assertTrue(left.u >= 0 && left.v >= 0);
        assertTrue(left.u + 2 * (10 + 2) <= 64);
        assertTrue(left.v + 2 + 20 <= 32);
        assertTrue(right.u + 2 * (10 + 2) <= 64);
        assertTrue(right.v + 2 + 20 <= 32);
        int[] wings = pngSize("assets/scc_unofficial/textures/entity/star_wings.png");
        int[] glow = pngSize("assets/scc_unofficial/textures/entity/star_wings_glow.png");
        assertEquals(64, wings[0]);
        assertEquals(32, wings[1]);
        assertEquals(64, glow[0]);
        assertEquals(32, glow[1]);
        assertEquals("scc_unofficial:textures/entity/star_wings.png", StarWingsRenderer.TEXTURE.toString());
        assertEquals("scc_unofficial:textures/entity/star_wings_glow.png", StarWingsRenderer.GLOW.toString());
    }

    @Test
    void foldedCrouchGlideAndFlyingPosesMatchTheVanillaFormulas() {
        float[] out = new float[4];
        StarWingsModel.computeAngles(false, false, false, 0.0D, 0.0D, 0.0D, out);
        assertEquals(0.2617994F, out[0], TOLERANCE);
        assertEquals(0.0F, out[1], TOLERANCE);
        assertEquals(-0.2617994F, out[2], TOLERANCE);
        assertEquals(0.0F, out[3], TOLERANCE);

        StarWingsModel.computeAngles(false, false, true, 0.0D, 0.0D, 0.0D, out);
        assertEquals(0.6981317F, out[0], TOLERANCE);
        assertEquals(0.08726646F, out[1], TOLERANCE);
        assertEquals(-0.7853982F, out[2], TOLERANCE);
        assertEquals(3.0F, out[3], TOLERANCE);

        StarWingsModel.computeAngles(true, false, false, 0.0D, 0.0D, 0.0D, out);
        assertEquals(0.34906584F, out[0], TOLERANCE);
        assertEquals(0.0F, out[1], TOLERANCE);
        assertEquals(-(float) Math.PI / 2.0F, out[2], TOLERANCE);
        assertEquals(0.0F, out[3], TOLERANCE);

        StarWingsModel.computeAngles(false, true, false, 0.0D, 0.0D, 0.0D, out);
        assertEquals(0.34906584F, out[0], TOLERANCE);
        assertEquals(-(float) Math.PI / 2.0F, out[2], TOLERANCE);
        StarWingsModel.computeAngles(false, true, true, 0.0D, 0.0D, 0.0D, out);
        assertEquals(0.34906584F, out[0], TOLERANCE);
        assertEquals(0.0F, out[3], TOLERANCE);

        double fx = 1.0D;
        double fy = -1.0D;
        float f4 = 1.0F - (float) Math.pow(1.0D / Math.sqrt(2.0D), 1.5D);
        float expectedX = f4 * 0.34906584F + (1.0F - f4) * 0.2617994F;
        float expectedZ = f4 * (-(float) Math.PI / 2.0F) + (1.0F - f4) * (-0.2617994F);
        StarWingsModel.computeAngles(true, false, false, fx, fy, 0.0D, out);
        assertEquals(expectedX, out[0], TOLERANCE);
        assertEquals(expectedZ, out[2], TOLERANCE);
        StarWingsModel.computeAngles(true, false, false, 0.0D, -1.0D, 0.0D, out);
        assertEquals(0.2617994F, out[0], TOLERANCE);
        assertEquals(-0.2617994F, out[2], TOLERANCE);

        StarWingsModel model = new StarWingsModel();
        model.setAngles(0.3F, 0.2F, -0.1F, 2.0F);
        assertEquals(0.3F, model.leftWing.rotateAngleX, TOLERANCE);
        assertEquals(0.2F, model.leftWing.rotateAngleY, TOLERANCE);
        assertEquals(-0.1F, model.leftWing.rotateAngleZ, TOLERANCE);
        assertEquals(2.0F, model.leftWing.rotationPointY, TOLERANCE);
        assertEquals(0.3F, model.rightWing.rotateAngleX, TOLERANCE);
        assertEquals(-0.2F, model.rightWing.rotateAngleY, TOLERANCE);
        assertEquals(0.1F, model.rightWing.rotateAngleZ, TOLERANCE);
        assertEquals(2.0F, model.rightWing.rotationPointY, TOLERANCE);

        assertEquals(0.1F, StarWingsModel.smooth(0.0F, 1.0F), TOLERANCE);
        assertEquals(0.19F, StarWingsModel.smooth(0.1F, 1.0F), TOLERANCE);
    }

    @Test
    void wingsNeedInstalledWingsAndUseTheDesignColour() {
        StellarExoItem chestItem = new StellarExoItem(GearEffect.Kind.EXO_CHEST);
        StellarExoItem helmetItem = new StellarExoItem(GearEffect.Kind.EXO_HELMET);
        ItemStack chest = new ItemStack(chestItem, 1, 5);
        StellarGear.setTier(chest, 5);
        assertFalse(StarWingsRenderer.shouldRender(null));
        assertFalse(StarWingsRenderer.shouldRender(chest));
        StellarGear.setMode(chest, StellarGear.MODE_WINGS);
        assertFalse(StarWingsRenderer.shouldRender(chest));
        StellarGear.setMode(chest, StellarGear.MODE_WINGS | StellarGear.MODE_WINGS_ELYTRA);
        assertTrue(StarWingsRenderer.shouldRender(chest));
        ItemStack helmet = new ItemStack(helmetItem, 1, 5);
        StellarGear.setMode(helmet, StellarGear.MODE_WINGS | StellarGear.MODE_WINGS_ELYTRA);
        assertFalse(StarWingsRenderer.shouldRender(helmet));
        assertFalse(StarWingsRenderer.shouldRender(new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_CHEST))));

        assertEquals(-1, StarWingsRenderer.tintColor(chest));
        assertTrue(GearDesign.apply(chest, "signal_red"));
        assertEquals(
            GearDesign.COLORS.get("signal_red")
                .intValue(),
            StarWingsRenderer.tintColor(chest));
        assertTrue(GearDesign.apply(chest, "lapis"));
        assertEquals(
            GearDesign.COLORS.get("lapis")
                .intValue(),
            StarWingsRenderer.tintColor(chest));

        assertFalse(StarWingsRenderer.glidingState(true, false));
        assertTrue(StarWingsRenderer.glidingState(false, false));
        assertFalse(StarWingsRenderer.glidingState(false, true));
        assertFalse(StarWingsRenderer.glidingState(true, true));
    }

    private static int[] pngSize(String path) throws Exception {
        InputStream stream = StarWingsTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(stream, path);
        DataInputStream data = new DataInputStream(stream);
        try {
            byte[] signature = new byte[8];
            data.readFully(signature);
            assertEquals(13, data.readInt());
            byte[] type = new byte[4];
            data.readFully(type);
            int width = data.readInt();
            int height = data.readInt();
            return new int[] { width, height };
        } finally {
            data.close();
        }
    }
}
