package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarBowItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import sun.misc.Unsafe;

class WornArmourTest {

    private static final String[] TIER_IDS = { "base", "red_dwarf", "yellow_star", "blue_giant", "neutron_star",
        "singularity" };
    private static final String[] SLOT_NAMES = { "head", "chest", "legs", "feet" };
    private static final float TOLERANCE = 1.0E-4F;
    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @BeforeEach
    void clearModels() {
        ExoArmorModel.clearCache();
    }

    @Test
    void partTableMatchesOriginalDataFile() throws Exception {
        Map<String, TierData> tiers = readTierData();
        assertEquals(TIER_IDS.length, tiers.size());
        for (int tier = 0; tier < TIER_IDS.length; tier++) {
            TierData expected = tiers.get(TIER_IDS[tier]);
            ExoArmorModel model = ExoArmorModel.get(tier, 0);
            assertNotNull(model, "model for " + TIER_IDS[tier]);
            assertEquals(expected.textureWidth, model.textureWidth);
            assertEquals(expected.textureHeight, model.textureHeight);
            assertEquals(expected.pulseMin, model.pulseMin, TOLERANCE);
            assertEquals(expected.pulseSpeed, model.pulseSpeed, TOLERANCE);
            assertEquals(expected.parts.size(), model.parts.size(), "part count of " + TIER_IDS[tier]);
            for (int i = 0; i < expected.parts.size(); i++) {
                PartData part = expected.parts.get(i);
                ExoArmorModel.ExoPart actual = model.parts.get(i);
                String where = TIER_IDS[tier] + " part " + part.name;
                assertEquals(part.name, actual.name, where);
                assertEquals(part.parent, actual.parentName, where);
                assertEquals(part.slot, actual.slot, where);
                assertEquals(part.glow, actual.glow, where);
                assertEquals(part.pivot[0], actual.pivotDegX, TOLERANCE, where + " pivotX");
                assertEquals(part.pivot[1], actual.pivotDegY, TOLERANCE, where + " pivotY");
                assertEquals(part.pivot[2], actual.pivotDegZ, TOLERANCE, where + " pivotZ");
                assertEquals(part.rot[0], actual.rotDegX, TOLERANCE, where + " rotX");
                assertEquals(part.rot[1], actual.rotDegY, TOLERANCE, where + " rotY");
                assertEquals(part.rot[2], actual.rotDegZ, TOLERANCE, where + " rotZ");
                assertEquals(part.pivot[0], actual.basePivotX, TOLERANCE, where);
                assertEquals(part.pivot[1], actual.basePivotY, TOLERANCE, where);
                assertEquals(part.pivot[2], actual.basePivotZ, TOLERANCE, where);
                assertEquals(Math.toRadians(part.rot[0]), actual.baseRotX, TOLERANCE, where);
                assertEquals(Math.toRadians(part.rot[1]), actual.baseRotY, TOLERANCE, where);
                assertEquals(Math.toRadians(part.rot[2]), actual.baseRotZ, TOLERANCE, where);
                assertArray(part.spin, actual.spin, where + " spin");
                assertArray(part.bob, actual.bob, where + " bob");
                assertArray(part.sway, actual.sway, where + " sway");
                assertEquals(part.boxes.size(), actual.boxes.size(), where + " boxes");
                for (int b = 0; b < part.boxes.size(); b++) {
                    BoxData box = part.boxes.get(b);
                    ExoArmorModel.ExoBox actualBox = actual.boxes.get(b);
                    String boxWhere = where + " box " + b;
                    assertEquals(box.u, actualBox.u, boxWhere + " u");
                    assertEquals(box.v, actualBox.v, boxWhere + " v");
                    assertEquals(box.x, actualBox.x, TOLERANCE, boxWhere + " x");
                    assertEquals(box.y, actualBox.y, TOLERANCE, boxWhere + " y");
                    assertEquals(box.z, actualBox.z, TOLERANCE, boxWhere + " z");
                    assertEquals(box.w, actualBox.w, TOLERANCE, boxWhere + " w");
                    assertEquals(box.h, actualBox.h, TOLERANCE, boxWhere + " h");
                    assertEquals(box.d, actualBox.d, TOLERANCE, boxWhere + " d");
                    assertEquals(box.growX, actualBox.growX, TOLERANCE, boxWhere + " growX");
                    assertEquals(box.growY, actualBox.growY, TOLERANCE, boxWhere + " growY");
                    assertEquals(box.growZ, actualBox.growZ, TOLERANCE, boxWhere + " growZ");
                }
            }
        }
    }

    @Test
    void eachPieceShowsExactlyItsPartsAndSharesInstances() throws Exception {
        Map<String, TierData> tiers = readTierData();
        Set<ExoArmorModel> distinct = new HashSet<ExoArmorModel>();
        for (int tier = 0; tier < TIER_IDS.length; tier++) {
            TierData data = tiers.get(TIER_IDS[tier]);
            for (int piece = 0; piece < SLOT_NAMES.length; piece++) {
                ExoArmorModel model = ExoArmorModel.get(tier, piece);
                assertNotNull(model);
                assertSame(model, ExoArmorModel.get(tier, piece), "cache returns the shared model");
                assertTrue(distinct.add(model), "one model per tier and piece");
                assertEquals(tier, model.tier());
                assertEquals(piece, model.piece());
                String slot = SLOT_NAMES[piece];
                List<String> expectedVisible = new ArrayList<String>();
                List<String> expectedHidden = new ArrayList<String>();
                List<String> expectedGlow = new ArrayList<String>();
                List<String> expectedSolid = new ArrayList<String>();
                for (PartData part : data.parts) {
                    if (slot.equals(part.slot)) {
                        expectedVisible.add(part.name);
                        if (part.glow) {
                            expectedGlow.add(part.name);
                        } else if (!part.boxes.isEmpty()) {
                            expectedSolid.add(part.name);
                        }
                    } else {
                        expectedHidden.add(part.name);
                    }
                }
                List<String> actualVisible = new ArrayList<String>();
                List<String> actualHidden = new ArrayList<String>();
                for (ExoArmorModel.ExoPart part : model.parts) {
                    if (part.showModel) {
                        actualVisible.add(part.name);
                    } else {
                        actualHidden.add(part.name);
                    }
                }
                assertEquals(expectedVisible, actualVisible, "visible parts for " + TIER_IDS[tier] + " " + slot);
                assertEquals(expectedHidden, actualHidden, "hidden parts for " + TIER_IDS[tier] + " " + slot);
                assertEquals(expectedGlow, names(model.glowParts), "glow parts " + TIER_IDS[tier] + " " + slot);
                assertEquals(expectedSolid, names(model.solidParts), "solid parts " + TIER_IDS[tier] + " " + slot);
            }
        }
        assertEquals(6 * 4, distinct.size());
        assertNotSame(ExoArmorModel.get(0, 0), ExoArmorModel.get(0, 1));
        assertNotSame(ExoArmorModel.get(0, 0), ExoArmorModel.get(1, 0));
    }

    @Test
    void texturesExistFitBoxesAndDesignLayerIsSelected() throws Exception {
        Map<String, TierData> tiers = readTierData();
        StellarExoItem[] items = { new StellarExoItem(GearEffect.Kind.EXO_HELMET),
            new StellarExoItem(GearEffect.Kind.EXO_CHEST), new StellarExoItem(GearEffect.Kind.EXO_LEGS),
            new StellarExoItem(GearEffect.Kind.EXO_BOOTS) };
        for (int tier = 0; tier < TIER_IDS.length; tier++) {
            TierData data = tiers.get(TIER_IDS[tier]);
            String basePath = "assets/scc_unofficial/" + StellarExoItem.texturePath(tier, false);
            String designPath = "assets/scc_unofficial/" + StellarExoItem.texturePath(tier, true);
            int[] baseSize = readPngDimensions(basePath);
            int[] designSize = readPngDimensions(designPath);
            assertEquals(data.textureWidth, baseSize[0], basePath + " width");
            assertEquals(data.textureHeight, baseSize[1], basePath + " height");
            assertEquals(data.textureWidth, designSize[0], designPath + " width");
            assertEquals(data.textureHeight, designSize[1], designPath + " height");
            for (PartData part : data.parts) {
                for (BoxData box : part.boxes) {
                    int w = Math.round(box.w);
                    int h = Math.round(box.h);
                    int d = Math.round(box.d);
                    String where = TIER_IDS[tier] + " " + part.name + " box";
                    assertTrue(box.u >= 0 && box.v >= 0, where + " offset");
                    assertTrue(box.u + 2 * w + 2 * d <= data.textureWidth, where + " max u");
                    assertTrue(box.v + d + h <= data.textureHeight, where + " max v");
                }
            }
            ItemStack stack = new ItemStack(items[0], 1, tier);
            StellarGear.setTier(stack, tier);
            String base = StellarGear.MODID + ":" + StellarExoItem.texturePath(tier, false);
            String design = StellarGear.MODID + ":" + StellarExoItem.texturePath(tier, true);
            for (int slot = 0; slot < 4; slot++) {
                assertEquals(base, items[slot].getArmorTexture(stack, null, slot, null));
                assertEquals(base, items[slot].getArmorTexture(stack, null, slot, ""));
                assertEquals(design, items[slot].getArmorTexture(stack, null, slot, "overlay"));
            }
            GearDesign.apply(stack, "signal_red");
            assertEquals(base, items[0].getArmorTexture(stack, null, 0, null));
            assertEquals(design, items[0].getArmorTexture(stack, null, 0, "overlay"));
            for (String designId : GearDesign.DESIGN_IDS) {
                GearDesign.apply(stack, designId);
                assertEquals(design, items[0].getArmorTexture(stack, null, 0, "overlay"), designId);
            }
            ExoArmorModel model = ExoArmorModel.get(tier, 0);
            assertEquals(
                new ResourceLocation(StellarGear.MODID, StellarExoItem.texturePath(tier, false)),
                model.baseTexture());
            assertEquals(
                new ResourceLocation(StellarGear.MODID, StellarExoItem.texturePath(tier, true)),
                model.designTexture());
        }
        int[] wings = readPngDimensions("assets/scc_unofficial/textures/entity/star_wings.png");
        int[] wingsGlow = readPngDimensions("assets/scc_unofficial/textures/entity/star_wings_glow.png");
        assertEquals(64, wings[0]);
        assertEquals(32, wings[1]);
        assertEquals(64, wingsGlow[0]);
        assertEquals(32, wingsGlow[1]);
    }

    @Test
    void armourModelCarriesStackDesignAndIsReturnedByItem() {
        StellarExoItem[] items = { new StellarExoItem(GearEffect.Kind.EXO_HELMET),
            new StellarExoItem(GearEffect.Kind.EXO_CHEST), new StellarExoItem(GearEffect.Kind.EXO_LEGS),
            new StellarExoItem(GearEffect.Kind.EXO_BOOTS) };
        for (int piece = 0; piece < items.length; piece++) {
            for (int tier = 0; tier < TIER_IDS.length; tier++) {
                ItemStack stack = new ItemStack(items[piece], 1, tier);
                StellarGear.setTier(stack, tier);
                assertNull(ExoArmorModel.get(tier, -1));
                assertNull(ExoArmorModel.get(tier, 4));
                ExoArmorModel model = ExoArmorModel.get(tier, piece);
                assertSame(model, items[piece].getArmorModel(null, stack, piece));
                assertFalse(model.hasDesign);
                assertEquals(-1, model.designColor);
                assertTrue(GearDesign.apply(stack, "signal_red"));
                assertSame(model, items[piece].getArmorModel(null, stack, piece));
                assertTrue(model.hasDesign);
                assertEquals(
                    GearDesign.COLORS.get("signal_red")
                        .intValue(),
                    model.designColor);
                assertTrue(GearDesign.apply(stack, null));
                assertSame(model, items[piece].getArmorModel(null, stack, piece));
                assertFalse(model.hasDesign);
                assertEquals(-1, model.designColor);
            }
        }
        assertNull(new StellarExoItem(GearEffect.Kind.EXO_HELMET).getArmorModel(null, null, 0));
    }

    @Test
    void poseFieldsAreCopiedFromEveryEntityAndReachEveryVisiblePart() {
        ExoArmorModel model = ExoArmorModel.get(5, 1);
        assertNotNull(model);
        FakeLiving neutral = FakeLiving.create();
        model.onGround = 0.0F;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, neutral);
        Map<ModelRenderer, ModelRenderer> parents = parentMap(model);
        Map<ExoArmorModel.ExoPart, float[]> neutralMatrices = new HashMap<ExoArmorModel.ExoPart, float[]>();
        List<ExoArmorModel.ExoPart> visible = new ArrayList<ExoArmorModel.ExoPart>();
        for (ExoArmorModel.ExoPart part : model.parts) {
            if (!part.showModel) {
                continue;
            }
            visible.add(part);
            neutralMatrices.put(part, worldMatrix(part, parents));
        }
        assertFalse(visible.isEmpty());
        assertFalse(model.isSneak);
        assertFalse(model.isRiding);
        assertFalse(model.aimedBow);
        assertEquals(0, model.heldItemRight);

        FakeLiving sneaking = FakeLiving.create();
        sneaking.sneaking = true;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, sneaking);
        assertTrue(model.isSneak, "sneak field copied");
        assertTrue(model.bipedBody.rotateAngleX > 0.4F, "body pose changed");
        assertTrue(model.bipedHead.rotationPointY > 0.5F, "head pose changed");
        assertTrue(model.bipedRightLeg.rotationPointY < 11.0F, "leg pose changed");
        for (ExoArmorModel.ExoPart part : visible) {
            float[] posed = worldMatrix(part, parents);
            assertFalse(matricesEqual(neutralMatrices.get(part), posed), "pose must change part " + part.name);
        }
        // Every visible piece part has a root among the six biped roots.
        for (ExoArmorModel.ExoPart part : visible) {
            ModelRenderer root = part;
            while (parents.get(root) != null) {
                root = parents.get(root);
            }
            assertTrue(
                root == model.bipedHead || root == model.bipedBody
                    || root == model.bipedRightArm
                    || root == model.bipedLeftArm
                    || root == model.bipedRightLeg
                    || root == model.bipedLeftLeg,
                "part " + part.name + " is attached to a biped root");
        }

        FakeLiving holding = FakeLiving.create();
        holding.held = new ItemStack(new StellarDrillItem());
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, holding);
        assertEquals(1, model.heldItemRight, "held item raises the right arm");
        assertFalse(model.aimedBow);

        FakeLiving riding = FakeLiving.create();
        riding.riding = true;
        riding.child = true;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, riding);
        assertTrue(model.isRiding, "riding field copied");
        assertTrue(model.isChild, "child field copied");
        assertTrue(model.bipedRightLeg.rotateAngleX < -1.0F, "riding pose reaches the legs");

        FakePlayer player = FakePlayer.create();
        player.held = new ItemStack(new StellarBowItem());
        player.useItem = new ItemStack(new StellarBowItem());
        player.useCount = 12;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, player);
        assertTrue(model.aimedBow, "bow use field copied");
        assertEquals(1, model.heldItemRight);
        assertTrue(model.bipedRightArm.rotateAngleX < -1.0F, "bow pose reaches both arms");
        assertTrue(model.bipedLeftArm.rotateAngleX < -1.0F, "bow pose reaches the left arm");

        net.minecraft.item.Item blockSword = new net.minecraft.item.Item() {

            @Override
            public EnumAction getItemUseAction(ItemStack stack) {
                return EnumAction.block;
            }
        };
        player.held = new ItemStack(blockSword);
        player.useItem = new ItemStack(blockSword);
        player.useCount = 8;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, player);
        assertEquals(3, model.heldItemRight, "blocking item field copied");
        assertFalse(model.aimedBow);

        model.onGround = 1.0F;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, neutral);
        assertEquals(1.0F, model.onGround, TOLERANCE, "swing progress is left to the renderer");
    }

    private static List<String> names(List<ExoArmorModel.ExoPart> parts) {
        List<String> names = new ArrayList<String>();
        for (ExoArmorModel.ExoPart part : parts) {
            names.add(part.name);
        }
        return names;
    }

    private static void assertArray(float[] expected, float[] actual, String message) {
        if (expected == null) {
            assertNull(actual, message);
            return;
        }
        assertNotNull(actual, message);
        assertEquals(expected.length, actual.length, message + " length");
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], TOLERANCE, message + "[" + i + "]");
        }
    }

    private static Map<ModelRenderer, ModelRenderer> parentMap(ExoArmorModel model) {
        Map<ModelRenderer, ModelRenderer> parents = new HashMap<ModelRenderer, ModelRenderer>();
        parents.put(model.bipedHead, null);
        parents.put(model.bipedBody, null);
        parents.put(model.bipedRightArm, null);
        parents.put(model.bipedLeftArm, null);
        parents.put(model.bipedRightLeg, null);
        parents.put(model.bipedLeftLeg, null);
        Map<String, ModelRenderer> byName = new HashMap<String, ModelRenderer>();
        for (ExoArmorModel.ExoPart part : model.parts) {
            byName.put(part.name, part);
        }
        for (ExoArmorModel.ExoPart part : model.parts) {
            ModelRenderer parent = byName.get(part.parentName);
            if (parent == null) {
                if ("head".equals(part.parentName)) {
                    parent = model.bipedHead;
                } else if ("body".equals(part.parentName)) {
                    parent = model.bipedBody;
                } else if ("right_arm".equals(part.parentName)) {
                    parent = model.bipedRightArm;
                } else if ("left_arm".equals(part.parentName)) {
                    parent = model.bipedLeftArm;
                } else if ("right_leg".equals(part.parentName)) {
                    parent = model.bipedRightLeg;
                } else if ("left_leg".equals(part.parentName)) {
                    parent = model.bipedLeftLeg;
                }
            }
            assertNotNull(parent, "parent of " + part.name);
            parents.put(part, parent);
        }
        return parents;
    }

    private static float[] worldMatrix(ModelRenderer part, Map<ModelRenderer, ModelRenderer> parents) {
        List<ModelRenderer> chain = new ArrayList<ModelRenderer>();
        ModelRenderer current = part;
        while (current != null) {
            chain.add(current);
            current = parents.get(current);
        }
        float[] matrix = identity();
        for (int i = chain.size() - 1; i >= 0; i--) {
            ModelRenderer node = chain.get(i);
            float[] local = localMatrix(node);
            matrix = multiply(matrix, local);
        }
        return matrix;
    }

    private static float[] localMatrix(ModelRenderer node) {
        float[] matrix = identity();
        matrix = multiply(matrix, translation(node.rotationPointX, node.rotationPointY, node.rotationPointZ));
        if (node.rotateAngleZ != 0.0F) {
            matrix = multiply(matrix, rotationZ(node.rotateAngleZ));
        }
        if (node.rotateAngleY != 0.0F) {
            matrix = multiply(matrix, rotationY(node.rotateAngleY));
        }
        if (node.rotateAngleX != 0.0F) {
            matrix = multiply(matrix, rotationX(node.rotateAngleX));
        }
        return matrix;
    }

    private static float[] identity() {
        return new float[] { 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1 };
    }

    private static float[] translation(float x, float y, float z) {
        return new float[] { 1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1 };
    }

    private static float[] rotationX(float angle) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        return new float[] { 1, 0, 0, 0, 0, c, -s, 0, 0, s, c, 0, 0, 0, 0, 1 };
    }

    private static float[] rotationY(float angle) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        return new float[] { c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0, 0, 0, 0, 1 };
    }

    private static float[] rotationZ(float angle) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        return new float[] { c, -s, 0, 0, s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1 };
    }

    private static float[] multiply(float[] a, float[] b) {
        float[] result = new float[16];
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                float sum = 0.0F;
                for (int k = 0; k < 4; k++) {
                    sum += a[k * 4 + row] * b[column * 4 + k];
                }
                result[column * 4 + row] = sum;
            }
        }
        return result;
    }

    private static boolean matricesEqual(float[] a, float[] b) {
        for (int i = 0; i < 16; i++) {
            if (Math.abs(a[i] - b[i]) > TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, TierData> readTierData() throws Exception {
        InputStream stream = WornArmourTest.class.getClassLoader()
            .getResourceAsStream("worn-armour-parts.tsv");
        assertNotNull(stream, "worn-armour-parts.tsv resource");
        Map<String, TierData> tiers = new LinkedHashMap<String, TierData>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] columns = line.split("\t", -1);
                if ("TIER".equals(columns[0])) {
                    TierData data = new TierData();
                    data.textureWidth = Integer.parseInt(columns[2]);
                    data.textureHeight = Integer.parseInt(columns[3]);
                    data.pulseMin = Float.parseFloat(columns[4]);
                    data.pulseSpeed = Float.parseFloat(columns[5]);
                    tiers.put(columns[1], data);
                } else if ("PART".equals(columns[0])) {
                    TierData data = tiers.get(columns[1]);
                    assertNotNull(data, "tier for " + line);
                    PartData part = new PartData();
                    part.name = columns[2];
                    part.parent = columns[3];
                    part.slot = columns[4];
                    part.glow = "1".equals(columns[5]);
                    part.pivot = floats(columns[6], columns[7], columns[8]);
                    part.rot = floats(columns[9], columns[10], columns[11]);
                    part.spin = list(columns[12]);
                    part.bob = list(columns[13]);
                    part.sway = list(columns[14]);
                    data.parts.add(part);
                    if (!"-".equals(columns[15])) {
                        for (String boxText : columns[15].split(";")) {
                            String[] values = boxText.split(",");
                            assertEquals(11, values.length);
                            BoxData box = new BoxData();
                            box.u = Integer.parseInt(values[0]);
                            box.v = Integer.parseInt(values[1]);
                            box.x = Float.parseFloat(values[2]);
                            box.y = Float.parseFloat(values[3]);
                            box.z = Float.parseFloat(values[4]);
                            box.w = Float.parseFloat(values[5]);
                            box.h = Float.parseFloat(values[6]);
                            box.d = Float.parseFloat(values[7]);
                            box.growX = Float.parseFloat(values[8]);
                            box.growY = Float.parseFloat(values[9]);
                            box.growZ = Float.parseFloat(values[10]);
                            part.boxes.add(box);
                        }
                    }
                } else {
                    throw new AssertionError("bad line: " + line);
                }
            }
        }
        return tiers;
    }

    private static float[] floats(String... values) {
        float[] result = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = Float.parseFloat(values[i]);
        }
        return result;
    }

    private static float[] list(String value) {
        if ("-".equals(value)) {
            return null;
        }
        String[] parts = value.split(",");
        return floats(parts);
    }

    private static int[] readPngDimensions(String path) throws Exception {
        InputStream stream = WornArmourTest.class.getClassLoader()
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
            assertEquals(13, data.readInt(), "IHDR length of " + path);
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

    private static final class TierData {

        int textureWidth;
        int textureHeight;
        float pulseMin;
        float pulseSpeed;
        final List<PartData> parts = new ArrayList<PartData>();
    }

    private static final class PartData {

        String name;
        String parent;
        String slot;
        boolean glow;
        float[] pivot;
        float[] rot;
        float[] spin;
        float[] bob;
        float[] sway;
        final List<BoxData> boxes = new ArrayList<BoxData>();
    }

    private static final class BoxData {

        int u;
        int v;
        float x;
        float y;
        float z;
        float w;
        float h;
        float d;
        float growX;
        float growY;
        float growZ;
    }

    private static class FakeLiving extends EntityLivingBase {

        ItemStack held;
        boolean sneaking;
        boolean riding;
        boolean child;

        private FakeLiving() {
            super(null);
        }

        static FakeLiving create() {
            try {
                return (FakeLiving) UNSAFE.allocateInstance(FakeLiving.class);
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean isSneaking() {
            return sneaking;
        }

        @Override
        public ItemStack getHeldItem() {
            return held;
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return slot == 0 ? held : null;
        }

        @Override
        public void setCurrentItemOrArmor(int slot, ItemStack stack) {
            if (slot == 0) {
                held = stack;
            }
        }

        @Override
        public ItemStack[] getLastActiveItems() {
            return new ItemStack[5];
        }

        @Override
        public boolean isRiding() {
            return riding;
        }

        @Override
        public boolean isChild() {
            return child;
        }
    }

    private static final class FakePlayer extends EntityPlayer {

        ItemStack held;
        ItemStack useItem;
        int useCount;

        private FakePlayer() {
            super(null, null);
        }

        @Override
        public net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
            return new net.minecraft.util.ChunkCoordinates(0, 64, 0);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return false;
        }

        @Override
        public void addChatMessage(net.minecraft.util.IChatComponent message) {}

        static FakePlayer create() {
            try {
                return (FakePlayer) UNSAFE.allocateInstance(FakePlayer.class);
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public ItemStack getHeldItem() {
            return held;
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return slot == 0 ? held : null;
        }

        @Override
        public void setCurrentItemOrArmor(int slot, ItemStack stack) {
            if (slot == 0) {
                held = stack;
            }
        }

        @Override
        public ItemStack[] getLastActiveItems() {
            return new ItemStack[5];
        }

        @Override
        public ItemStack getItemInUse() {
            return useItem;
        }

        @Override
        public int getItemInUseCount() {
            return useCount;
        }

        @Override
        public boolean isSneaking() {
            return false;
        }

        @Override
        public boolean isRiding() {
            return false;
        }

        @Override
        public boolean isChild() {
            return false;
        }
    }
}
