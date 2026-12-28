package io.github.miguelsilvaporto.sccport.client.gear;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/**
 * Worn 3D Exo armour model adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/ExoArmorModel.java and ExoModelClient.java. The original JSON part files are read from
 * assets/scc_unofficial/exo3d/&lt;tier&gt;.json and mapped to 1.7.10 ModelRenderers.
 */
@SideOnly(Side.CLIENT)
public final class ExoArmorModel extends ModelBiped {

    private static final Logger LOG = LogManager.getLogger("scc_unofficial");
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0D);
    private static final float RAD_TO_DEG = (float) (180.0D / Math.PI);
    private static final float FULL_BRIGHT = 240.0F;
    private static final String[] SLOT_NAMES = { "head", "chest", "legs", "feet" };
    private static final int PHASE_SOLID = 0;
    private static final int PHASE_GLOW = 1;
    private static final int PHASE_ALL = 2;
    private static final ExoArmorModel[][] CACHE = new ExoArmorModel[6][4];
    private static final boolean[][] FAILED = new boolean[6][4];
    private static final FloatBuffer GL_COLOR = ByteBuffer.allocateDirect(64)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer();

    final List<ExoPart> parts = new ArrayList<ExoPart>();
    final List<ExoPart> glowParts = new ArrayList<ExoPart>();
    final List<ExoPart> solidParts = new ArrayList<ExoPart>();
    private final List<ExoPart> animated = new ArrayList<ExoPart>();
    final float pulseMin;
    final float pulseSpeed;
    private final int tier;
    private final int piece;
    private final ResourceLocation baseTexture;
    private final ResourceLocation designTexture;
    int designColor = -1;
    boolean hasDesign;
    float age;
    private int renderPhase = PHASE_SOLID;
    private float savedColorR = 1.0F;
    private float savedColorG = 1.0F;
    private float savedColorB = 1.0F;
    private float savedColorA = 1.0F;
    private float savedLightX;
    private float savedLightY;
    private boolean lightSaved;

    private ExoArmorModel(int textureWidth, int textureHeight, float pulseMin, float pulseSpeed, int tier, int piece) {
        super(0.0F, 0.0F, textureWidth, textureHeight);
        this.pulseMin = pulseMin;
        this.pulseSpeed = pulseSpeed;
        this.tier = tier;
        this.piece = piece;
        this.baseTexture = new ResourceLocation(StellarGear.MODID, StellarExoItem.texturePath(tier, false));
        this.designTexture = new ResourceLocation(StellarGear.MODID, StellarExoItem.texturePath(tier, true));
        clearVanillaBoxes();
    }

    public static ExoArmorModel get(int tier, int piece) {
        int clamped = Math.max(0, Math.min(StellarGear.MAX_TIER, tier));
        if (piece < 0 || piece >= SLOT_NAMES.length) {
            return null;
        }
        ExoArmorModel model = CACHE[clamped][piece];
        if (model == null && !FAILED[clamped][piece]) {
            try {
                model = load(clamped, piece);
            } catch (Exception error) {
                LOG.error("[scc] Exo model {} not readable", StellarGear.tierId(clamped), error);
                FAILED[clamped][piece] = true;
                return null;
            }
            CACHE[clamped][piece] = model;
        }
        return model;
    }

    public static void clearCache() {
        for (int tier = 0; tier < CACHE.length; tier++) {
            for (int piece = 0; piece < CACHE[tier].length; piece++) {
                CACHE[tier][piece] = null;
                FAILED[tier][piece] = false;
            }
        }
    }

    public void setDesignColor(int rgb) {
        this.designColor = rgb;
        this.hasDesign = rgb >= 0;
    }

    private void clearVanillaBoxes() {
        bipedHead.cubeList.clear();
        bipedHeadwear.cubeList.clear();
        bipedHeadwear.showModel = false;
        bipedBody.cubeList.clear();
        bipedRightArm.cubeList.clear();
        bipedLeftArm.cubeList.clear();
        bipedRightLeg.cubeList.clear();
        bipedLeftLeg.cubeList.clear();
        bipedEars.cubeList.clear();
        bipedEars.showModel = false;
        bipedCloak.cubeList.clear();
        bipedCloak.showModel = false;
    }

    private static ExoArmorModel load(int tier, int piece) throws IOException {
        String tierId = StellarGear.tierId(tier);
        String resource = "/assets/scc_unofficial/exo3d/" + tierId + ".json";
        JsonObject root;
        InputStream stream = ExoArmorModel.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IOException("Missing resource " + resource);
        }
        try (Reader reader = new InputStreamReader(stream, Charset.forName("UTF-8"))) {
            root = new JsonParser().parse(reader)
                .getAsJsonObject();
        }
        JsonArray textureArray = root.getAsJsonArray("texture");
        int textureWidth = textureArray.get(0)
            .getAsInt();
        int textureHeight = textureArray.get(1)
            .getAsInt();
        JsonArray pulseArray = root.getAsJsonArray("pulse");
        float pulseMin = pulseArray.get(0)
            .getAsFloat();
        float pulseSpeed = pulseArray.get(1)
            .getAsFloat();
        ExoArmorModel model = new ExoArmorModel(textureWidth, textureHeight, pulseMin, pulseSpeed, tier, piece);
        Map<String, ModelRenderer> parents = new HashMap<String, ModelRenderer>();
        parents.put("head", model.bipedHead);
        parents.put("body", model.bipedBody);
        parents.put("right_arm", model.bipedRightArm);
        parents.put("left_arm", model.bipedLeftArm);
        parents.put("right_leg", model.bipedRightLeg);
        parents.put("left_leg", model.bipedLeftLeg);
        String visibleSlot = SLOT_NAMES[piece];
        JsonArray partArray = root.getAsJsonArray("parts");
        List<ExoPart> created = new ArrayList<ExoPart>();
        for (JsonElement element : partArray) {
            JsonObject object = element.getAsJsonObject();
            String name = object.get("name")
                .getAsString();
            String parent = object.get("parent")
                .getAsString();
            String slot = object.get("slot")
                .getAsString();
            boolean glow = object.has("glow") && object.get("glow")
                .getAsBoolean();
            float[] pivot = floats(object.getAsJsonArray("pivot"));
            float[] rot = floats(object.getAsJsonArray("rot"));
            ExoPart part = new ExoPart(model, name, parent, slot, glow);
            part.setTextureSize(textureWidth, textureHeight);
            part.pivotDegX = pivot[0];
            part.pivotDegY = pivot[1];
            part.pivotDegZ = pivot[2];
            part.rotDegX = rot[0];
            part.rotDegY = rot[1];
            part.rotDegZ = rot[2];
            part.basePivotX = pivot[0];
            part.basePivotY = pivot[1];
            part.basePivotZ = pivot[2];
            part.baseRotX = rot[0] * DEG_TO_RAD;
            part.baseRotY = rot[1] * DEG_TO_RAD;
            part.baseRotZ = rot[2] * DEG_TO_RAD;
            part.rotationPointX = part.basePivotX;
            part.rotationPointY = part.basePivotY;
            part.rotationPointZ = part.basePivotZ;
            part.rotateAngleX = part.baseRotX;
            part.rotateAngleY = part.baseRotY;
            part.rotateAngleZ = part.baseRotZ;
            if (object.has("spin")) {
                part.spin = floats(object.getAsJsonArray("spin"));
            }
            if (object.has("bob")) {
                part.bob = floats(object.getAsJsonArray("bob"));
            }
            if (object.has("sway")) {
                part.sway = floats(object.getAsJsonArray("sway"));
            }
            JsonArray boxes = object.getAsJsonArray("boxes");
            if (boxes != null) {
                for (JsonElement boxElement : boxes) {
                    JsonArray box = boxElement.getAsJsonArray();
                    part.boxes.add(
                        new ExoBox(
                            part,
                            Math.round(f(box, 0)),
                            Math.round(f(box, 1)),
                            f(box, 2),
                            f(box, 3),
                            f(box, 4),
                            f(box, 5),
                            f(box, 6),
                            f(box, 7),
                            f(box, 8),
                            f(box, 9),
                            f(box, 10)));
                }
            }
            part.showModel = visibleSlot.equals(slot);
            created.add(part);
            parents.put(name, part);
            model.parts.add(part);
            if (part.showModel) {
                if (glow) {
                    model.glowParts.add(part);
                } else if (!part.boxes.isEmpty()) {
                    model.solidParts.add(part);
                }
                if (part.spin != null || part.bob != null || part.sway != null) {
                    model.animated.add(part);
                }
            }
        }
        for (ExoPart part : created) {
            ModelRenderer parent = parents.get(part.parentName);
            if (parent == null) {
                throw new IOException("Missing parent " + part.parentName + " of " + part.name);
            }
            parent.addChild(part);
        }
        return model;
    }

    private static float f(JsonArray array, int index) {
        return array.get(index)
            .getAsFloat();
    }

    private static float[] floats(JsonArray array) {
        float[] result = new float[array.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = array.get(i)
                .getAsFloat();
        }
        return result;
    }

    @Override
    public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
        float headPitch, float scale, Entity entity) {
        this.age = ageInTicks;
        copyPoseFields(entity);
        super.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
        animate();
    }

    private void copyPoseFields(Entity entity) {
        this.isSneak = entity != null && entity.isSneaking();
        this.isRiding = entity != null && entity.isRiding();
        this.heldItemLeft = 0;
        this.heldItemRight = 0;
        this.aimedBow = false;
        if (entity instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) entity;
            this.isChild = living.isChild();
            if (living.getHeldItem() != null) {
                this.heldItemRight = 1;
            }
            if (living instanceof EntityPlayer) {
                EntityPlayer player = (EntityPlayer) living;
                if (player.getItemInUseCount() > 0) {
                    ItemStack using = living.getHeldItem();
                    if (using != null) {
                        EnumAction action = using.getItemUseAction();
                        if (action == EnumAction.bow) {
                            this.aimedBow = true;
                        } else if (action == EnumAction.block) {
                            this.heldItemRight = 3;
                        }
                    }
                }
            }
        }
    }

    private void animate() {
        float currentAge = this.age;
        for (ExoPart part : animated) {
            part.rotationPointX = part.basePivotX;
            part.rotationPointY = part.basePivotY;
            part.rotationPointZ = part.basePivotZ;
            part.rotateAngleX = part.baseRotX;
            part.rotateAngleY = part.baseRotY;
            part.rotateAngleZ = part.baseRotZ;
            if (part.spin != null) {
                part.rotateAngleX += part.spin[0] * currentAge * DEG_TO_RAD;
                part.rotateAngleY += part.spin[1] * currentAge * DEG_TO_RAD;
                part.rotateAngleZ += part.spin[2] * currentAge * DEG_TO_RAD;
            }
            if (part.bob != null) {
                part.rotationPointY += part.bob[0] * MathHelper.sin(currentAge * part.bob[1] + part.bob[2]);
            }
            if (part.sway != null) {
                float swayValue = MathHelper.sin(currentAge * part.sway[3] + part.sway[4]) * DEG_TO_RAD;
                part.rotateAngleX += part.sway[0] * swayValue;
                part.rotateAngleY += part.sway[1] * swayValue;
                part.rotateAngleZ += part.sway[2] * swayValue;
            }
        }
    }

    float pulseFactor() {
        return pulseMin + (1.0F - pulseMin) * (0.5F + 0.5F * MathHelper.sin(this.age * pulseSpeed));
    }

    /**
     * Original GearHologram.resetPose: reset the seven biped roots to their default pivots and
     * zero rotations, show them, reset every Exo part to its stored pose and apply the age
     * animation. Visibility of the Exo parts stays as loaded for this piece (only this slot is
     * shown), which matches the 1.21 model where resetPose only touches the humanoid roots.
     */
    public void resetHologramPose(float ageInTicks) {
        resetRoot(bipedHead, 0.0F, 0.0F, 0.0F);
        resetRoot(bipedHeadwear, 0.0F, 0.0F, 0.0F);
        resetRoot(bipedBody, 0.0F, 0.0F, 0.0F);
        resetRoot(bipedRightArm, -5.0F, 2.0F, 0.0F);
        resetRoot(bipedLeftArm, 5.0F, 2.0F, 0.0F);
        resetRoot(bipedRightLeg, -1.9F, 12.0F, 0.0F);
        resetRoot(bipedLeftLeg, 1.9F, 12.0F, 0.0F);
        this.isChild = false;
        this.isSneak = false;
        this.isRiding = false;
        for (int i = 0; i < parts.size(); i++) {
            ExoPart part = parts.get(i);
            part.rotationPointX = part.basePivotX;
            part.rotationPointY = part.basePivotY;
            part.rotationPointZ = part.basePivotZ;
            part.rotateAngleX = part.baseRotX;
            part.rotateAngleY = part.baseRotY;
            part.rotateAngleZ = part.baseRotZ;
            part.offsetX = 0.0F;
            part.offsetY = 0.0F;
            part.offsetZ = 0.0F;
        }
        this.age = ageInTicks;
        animate();
    }

    private static void resetRoot(ModelRenderer root, float x, float y, float z) {
        root.rotationPointX = x;
        root.rotationPointY = y;
        root.rotationPointZ = z;
        root.rotateAngleX = 0.0F;
        root.rotateAngleY = 0.0F;
        root.rotateAngleZ = 0.0F;
        root.showModel = true;
        root.isHidden = false;
    }

    /** Draws every part of this piece (solid and glow) with the caller's texture and colour. */
    public void renderHologram(float scale) {
        this.renderPhase = PHASE_ALL;
        try {
            renderRoots(scale);
        } finally {
            this.renderPhase = PHASE_SOLID;
        }
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
        float headPitch, float scale) {
        this.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            this.renderPhase = PHASE_ALL;
            renderRoots(scale);
            this.renderPhase = PHASE_SOLID;
            return;
        }
        TextureManager textures = minecraft.getTextureManager();
        ITextureObject baseObject = textures.getTexture(baseTexture);
        int baseId = baseObject == null ? 0 : baseObject.getGlTextureId();
        boolean textureEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (!textureEnabled || baseId == 0 || bound != baseId) {
            // Hurt flash, enchantment glint or another renderer's texture: render with the caller's state.
            this.renderPhase = PHASE_ALL;
            renderRoots(scale);
            this.renderPhase = PHASE_SOLID;
            return;
        }
        saveColor();
        saveLight();
        try {
            this.renderPhase = PHASE_SOLID;
            renderRoots(scale);
            float pulse = pulseFactor();
            if (!glowParts.isEmpty()) {
                this.renderPhase = PHASE_GLOW;
                setFullBright();
                GL11.glColor4f(savedColorR * pulse, savedColorG * pulse, savedColorB * pulse, savedColorA);
                renderRoots(scale);
                restoreLight();
                restoreColor();
            }
            if (hasDesign) {
                textures.bindTexture(designTexture);
                float r = ((designColor >> 16) & 255) / 255.0F;
                float g = ((designColor >> 8) & 255) / 255.0F;
                float b = (designColor & 255) / 255.0F;
                GL11.glColor4f(r, g, b, 1.0F);
                this.renderPhase = PHASE_SOLID;
                renderRoots(scale);
                if (!glowParts.isEmpty()) {
                    this.renderPhase = PHASE_GLOW;
                    setFullBright();
                    GL11.glColor4f(r * pulse, g * pulse, b * pulse, 1.0F);
                    renderRoots(scale);
                    restoreLight();
                }
                restoreColor();
                textures.bindTexture(baseTexture);
            }
        } finally {
            this.renderPhase = PHASE_SOLID;
            restoreColor();
            restoreLight();
            lightSaved = false;
        }
    }

    private void renderRoots(float scale) {
        if (this.isChild) {
            float f = 2.0F;
            GL11.glPushMatrix();
            GL11.glScalef(1.5F / f, 1.5F / f, 1.5F / f);
            GL11.glTranslatef(0.0F, 16.0F * scale, 0.0F);
            this.bipedHead.render(scale);
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glScalef(1.0F / f, 1.0F / f, 1.0F / f);
            GL11.glTranslatef(0.0F, 24.0F * scale, 0.0F);
            this.bipedBody.render(scale);
            this.bipedRightArm.render(scale);
            this.bipedLeftArm.render(scale);
            this.bipedRightLeg.render(scale);
            this.bipedLeftLeg.render(scale);
            GL11.glPopMatrix();
        } else {
            this.bipedHead.render(scale);
            this.bipedBody.render(scale);
            this.bipedRightArm.render(scale);
            this.bipedLeftArm.render(scale);
            this.bipedRightLeg.render(scale);
            this.bipedLeftLeg.render(scale);
        }
    }

    boolean drawsCubes(ExoPart part) {
        if (renderPhase == PHASE_ALL) {
            return true;
        }
        return renderPhase == PHASE_GLOW ? part.glow : !part.glow;
    }

    private void saveColor() {
        GL_COLOR.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, GL_COLOR);
        savedColorR = GL_COLOR.get(0);
        savedColorG = GL_COLOR.get(1);
        savedColorB = GL_COLOR.get(2);
        savedColorA = GL_COLOR.get(3);
    }

    private void restoreColor() {
        GL11.glColor4f(savedColorR, savedColorG, savedColorB, savedColorA);
    }

    private void saveLight() {
        savedLightX = OpenGlHelper.lastBrightnessX;
        savedLightY = OpenGlHelper.lastBrightnessY;
        lightSaved = true;
    }

    private void setFullBright() {
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, FULL_BRIGHT, FULL_BRIGHT);
    }

    private void restoreLight() {
        if (lightSaved) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, savedLightX, savedLightY);
        }
    }

    int piece() {
        return piece;
    }

    int tier() {
        return tier;
    }

    ResourceLocation baseTexture() {
        return baseTexture;
    }

    ResourceLocation designTexture() {
        return designTexture;
    }

    static final class ExoPart extends ModelRenderer {

        final ExoArmorModel owner;
        final String name;
        final String parentName;
        final String slot;
        final boolean glow;
        final List<ExoBox> boxes = new ArrayList<ExoBox>();
        float basePivotX;
        float basePivotY;
        float basePivotZ;
        float baseRotX;
        float baseRotY;
        float baseRotZ;
        float pivotDegX;
        float pivotDegY;
        float pivotDegZ;
        float rotDegX;
        float rotDegY;
        float rotDegZ;
        float[] spin;
        float[] bob;
        float[] sway;
        private boolean compiled;
        private int displayList;

        ExoPart(ExoArmorModel owner, String name, String parentName, String slot, boolean glow) {
            super(owner);
            this.owner = owner;
            this.name = name;
            this.parentName = parentName;
            this.slot = slot;
            this.glow = glow;
        }

        float rotationDegX() {
            return rotateAngleX * RAD_TO_DEG;
        }

        float rotationDegY() {
            return rotateAngleY * RAD_TO_DEG;
        }

        float rotationDegZ() {
            return rotateAngleZ * RAD_TO_DEG;
        }

        @Override
        public void render(float scale) {
            if (this.isHidden || !this.showModel) {
                return;
            }
            if (!compiled) {
                compile(scale);
            }
            boolean hasOffset = offsetX != 0.0F || offsetY != 0.0F || offsetZ != 0.0F;
            if (hasOffset) {
                GL11.glTranslatef(offsetX, offsetY, offsetZ);
            }
            boolean rotated = rotateAngleX != 0.0F || rotateAngleY != 0.0F || rotateAngleZ != 0.0F;
            boolean moved = rotationPointX != 0.0F || rotationPointY != 0.0F || rotationPointZ != 0.0F;
            if (!rotated && !moved) {
                draw(scale);
            } else if (!rotated) {
                GL11.glTranslatef(rotationPointX * scale, rotationPointY * scale, rotationPointZ * scale);
                draw(scale);
                GL11.glTranslatef(-rotationPointX * scale, -rotationPointY * scale, -rotationPointZ * scale);
            } else {
                GL11.glPushMatrix();
                GL11.glTranslatef(rotationPointX * scale, rotationPointY * scale, rotationPointZ * scale);
                if (rotateAngleZ != 0.0F) {
                    GL11.glRotatef(rotateAngleZ * 57.295776F, 0.0F, 0.0F, 1.0F);
                }
                if (rotateAngleY != 0.0F) {
                    GL11.glRotatef(rotateAngleY * 57.295776F, 0.0F, 1.0F, 0.0F);
                }
                if (rotateAngleX != 0.0F) {
                    GL11.glRotatef(rotateAngleX * 57.295776F, 1.0F, 0.0F, 0.0F);
                }
                draw(scale);
                GL11.glPopMatrix();
            }
            if (hasOffset) {
                GL11.glTranslatef(-offsetX, -offsetY, -offsetZ);
            }
        }

        private void draw(float scale) {
            if (owner.drawsCubes(this) && displayList != 0) {
                GL11.glCallList(displayList);
            }
            if (childModels != null) {
                for (int i = 0; i < childModels.size(); i++) {
                    childModels.get(i)
                        .render(scale);
                }
            }
        }

        private void compile(float scale) {
            compiled = true;
            if (boxes.isEmpty()) {
                displayList = 0;
                return;
            }
            displayList = GLAllocation.generateDisplayLists(1);
            GL11.glNewList(displayList, GL11.GL_COMPILE);
            Tessellator tessellator = Tessellator.instance;
            for (ExoBox box : boxes) {
                box.render(tessellator, scale);
            }
            GL11.glEndList();
        }
    }

    static final class ExoBox {

        final int u;
        final int v;
        final float x;
        final float y;
        final float z;
        final float w;
        final float h;
        final float d;
        final float growX;
        final float growY;
        final float growZ;
        final boolean mirror;
        private final TexturedQuad[] quads = new TexturedQuad[6];

        ExoBox(ModelRenderer part, int u, int v, float x, float y, float z, float w, float h, float d, float growX,
            float growY, float growZ) {
            this.u = u;
            this.v = v;
            this.x = x;
            this.y = y;
            this.z = z;
            this.w = w;
            this.h = h;
            this.d = d;
            this.growX = growX;
            this.growY = growY;
            this.growZ = growZ;
            this.mirror = part.mirror;
            buildQuads(part, this.mirror);
        }

        private void buildQuads(ModelRenderer part, boolean mirror) {
            float x1 = x - growX;
            float y1 = y - growY;
            float z1 = z - growZ;
            float x2 = x + w + growX;
            float y2 = y + h + growY;
            float z2 = z + d + growZ;
            if (mirror) {
                float swap = x1;
                x1 = x2;
                x2 = swap;
            }
            PositionTextureVertex v0 = new PositionTextureVertex(x1, y1, z1, 0.0F, 0.0F);
            PositionTextureVertex v1 = new PositionTextureVertex(x2, y1, z1, 0.0F, 8.0F);
            PositionTextureVertex v2 = new PositionTextureVertex(x2, y2, z1, 8.0F, 8.0F);
            PositionTextureVertex v3 = new PositionTextureVertex(x1, y2, z1, 8.0F, 0.0F);
            PositionTextureVertex v4 = new PositionTextureVertex(x1, y1, z2, 0.0F, 0.0F);
            PositionTextureVertex v5 = new PositionTextureVertex(x2, y1, z2, 0.0F, 8.0F);
            PositionTextureVertex v6 = new PositionTextureVertex(x2, y2, z2, 8.0F, 8.0F);
            PositionTextureVertex v7 = new PositionTextureVertex(x1, y2, z2, 8.0F, 0.0F);
            int wi = Math.round(w);
            int hi = Math.round(h);
            int di = Math.round(d);
            float texW = part.textureWidth;
            float texH = part.textureHeight;
            quads[0] = new TexturedQuad(
                new PositionTextureVertex[] { v5, v1, v2, v6 },
                u + di + wi,
                v + di,
                u + di + wi + di,
                v + di + hi,
                texW,
                texH);
            quads[1] = new TexturedQuad(
                new PositionTextureVertex[] { v0, v4, v7, v3 },
                u,
                v + di,
                u + di,
                v + di + hi,
                texW,
                texH);
            quads[2] = new TexturedQuad(
                new PositionTextureVertex[] { v5, v4, v0, v1 },
                u + di,
                v,
                u + di + wi,
                v + di,
                texW,
                texH);
            quads[3] = new TexturedQuad(
                new PositionTextureVertex[] { v2, v3, v7, v6 },
                u + di + wi,
                v + di,
                u + di + wi + wi,
                v,
                texW,
                texH);
            quads[4] = new TexturedQuad(
                new PositionTextureVertex[] { v1, v0, v3, v2 },
                u + di,
                v + di,
                u + di + wi,
                v + di + hi,
                texW,
                texH);
            quads[5] = new TexturedQuad(
                new PositionTextureVertex[] { v4, v5, v6, v7 },
                u + di + wi + di,
                v + di,
                u + di + wi + di + wi,
                v + di + hi,
                texW,
                texH);
            if (mirror) {
                for (int i = 0; i < quads.length; i++) {
                    quads[i].flipFace();
                }
            }
        }

        void render(Tessellator tessellator, float scale) {
            for (int i = 0; i < quads.length; i++) {
                quads[i].draw(tessellator, scale);
            }
        }
    }
}
