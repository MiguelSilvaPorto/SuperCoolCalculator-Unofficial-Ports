/*
 * Part of Super Cool Calculator (Unofficial Port).
 * 3D Star Shield model (vanilla ShieldModel handle and plate) adapted from Super Cool
 * Calculator 1.7.3 by XxRonaldxX (MIT), client/gear/StarShieldRenderer.java. The inventory
 * keeps the flat item icon, as the original GUI model is a generated icon.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.Gear;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelNode;

/**
 * Renders the Star Shield as the original ShieldModel: a handle box (2x6x6) and a 12x22x1
 * plate with the entity texture, using the display transforms of star_shield.json and
 * star_shield_blocking.json. It only handles hand, first person and ground/frame; the
 * inventory keeps the copied flat icon. Every GL state touched here is restored.
 */
@SideOnly(Side.CLIENT)
public final class StarShieldRenderer implements IItemRenderer {

    public static final ResourceLocation TEXTURE = new ResourceLocation(
        "scc_unofficial",
        "textures/entity/star_shield.png");
    private static final ResourceLocation GLINT_TEXTURE = new ResourceLocation(
        "textures/misc/enchanted_item_glint.png");
    private static final float MODEL_SCALE = 0.0625F;
    private static final int PUSH_ATTRIB_BITS = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
        | GL11.GL_CURRENT_BIT
        | GL11.GL_TEXTURE_BIT
        | GL11.GL_LIGHTING_BIT
        | GL11.GL_TRANSFORM_BIT
        | GL11.GL_POLYGON_BIT
        | GL11.GL_DEPTH_BUFFER_BIT;
    private static final FloatBuffer MATRIX_BUFFER = ByteBuffer.allocateDirect(64)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer();

    private static final List<ExoArmorModel.ExoBox> BOXES = new ArrayList<ExoArmorModel.ExoBox>();
    private static StarShieldRenderer instance;

    // Vanilla 1.21.1 ShieldModel.createLayer(): handle texOffs(26,0) box (-1,-3,-1) 2x6x6,
    // plate texOffs(0,0) box (-6,-11,-2) 12x22x1, texture 64x64.
    static {
        ModelBase holder = new ModelBase() {

            @Override
            public void render(net.minecraft.entity.Entity entity, float limbSwing, float limbSwingAmount,
                float ageInTicks, float netHeadYaw, float headPitch, float scale) {}
        };
        ModelRenderer part = new ModelRenderer(holder);
        part.textureWidth = 64.0F;
        part.textureHeight = 64.0F;
        part.mirror = false;
        BOXES.add(new ExoArmorModel.ExoBox(part, 26, 0, -1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        BOXES.add(new ExoArmorModel.ExoBox(part, 0, 0, -6.0F, -11.0F, -2.0F, 12.0F, 22.0F, 1.0F, 0.0F, 0.0F, 0.0F));
    }

    private StarShieldRenderer() {}

    static int boxCount() {
        return BOXES.size();
    }

    static ExoArmorModel.ExoBox box(int index) {
        return BOXES.get(index);
    }

    public static void init() {
        if (instance == null) {
            instance = new StarShieldRenderer();
            MinecraftForgeClient.registerItemRenderer(Gear.SHIELD, instance);
        }
    }

    /** Original scc:blocking item property: the holder is using this exact stack. */
    public static boolean blocking(EntityLivingBase entity, ItemStack stack) {
        if (!(entity instanceof EntityPlayer) || stack == null) {
            return false;
        }
        EntityPlayer player = (EntityPlayer) entity;
        return player.getItemInUseCount() > 0 && player.getItemInUse() == stack;
    }

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON
            || type == ItemRenderType.ENTITY;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        switch (helper) {
            case ENTITY_ROTATION:
                return true;
            case ENTITY_BOBBING:
                return !(type == ItemRenderType.ENTITY && RenderItem.renderInFrame);
            case BLOCK_3D:
                return !(type == ItemRenderType.ENTITY && RenderItem.renderInFrame);
            case EQUIPPED_BLOCK:
                return type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON;
            case INVENTORY_BLOCK:
            default:
                return false;
        }
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        if (item == null || item.getItem() == null) {
            return;
        }
        int context;
        if (type == ItemRenderType.EQUIPPED) {
            context = ModelNode.CONTEXT_EQUIPPED;
        } else if (type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
            context = ModelNode.CONTEXT_FIRST_PERSON;
        } else if (type == ItemRenderType.ENTITY) {
            context = RenderItem.renderInFrame ? ModelNode.CONTEXT_FRAME : ModelNode.CONTEXT_GROUND;
        } else {
            return;
        }
        EntityLivingBase holder = null;
        if (data != null && data.length > 1 && data[1] instanceof EntityLivingBase) {
            holder = (EntityLivingBase) data[1];
        }
        boolean isBlocking = blocking(holder, item);
        if (type == ItemRenderType.EQUIPPED_FIRST_PERSON && holder instanceof EntityPlayer) {
            // The same question vanilla asks before it turns the hand, or both poses would mix.
            isBlocking = ((EntityPlayer) holder).getItemInUseCount() > 0;
        }
        float[] matrix = StarShieldTransform.matrix(context, isBlocking);
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return;
        }
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        float oldLightX = OpenGlHelper.lastBrightnessX;
        float oldLightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(PUSH_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            MATRIX_BUFFER.clear();
            MATRIX_BUFFER.put(matrix);
            MATRIX_BUFFER.flip();
            GL11.glMultMatrix(MATRIX_BUFFER);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            minecraft.getTextureManager()
                .bindTexture(TEXTURE);
            drawBoxes(MODEL_SCALE);
            if (item.hasEffect()) {
                drawGlint(minecraft);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    private static void drawBoxes(float scale) {
        net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.instance;
        for (int i = 0; i < BOXES.size(); i++) {
            BOXES.get(i)
                .render(tessellator, scale);
        }
    }

    /** Enchantment glint over the same boxes, using the 1.7.10 glint texture matrix. */
    private static void drawGlint(Minecraft minecraft) {
        GL11.glDepthFunc(GL11.GL_EQUAL);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE, 1, 0);
        minecraft.getTextureManager()
            .bindTexture(GLINT_TEXTURE);
        GL11.glColor4f(0.5F * 0.76F, 0.25F * 0.76F, 0.8F * 0.76F, 1.0F);
        long now = System.currentTimeMillis();
        for (int pass = 0; pass < 2; pass++) {
            float period = pass == 0 ? 3000.0F : 4873.0F;
            float shift = (now % (long) period) / period * 8.0F;
            float translate = pass == 0 ? shift : -shift;
            float angle = pass == 0 ? -50.0F : 10.0F;
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPushMatrix();
            GL11.glLoadIdentity();
            GL11.glScalef(0.125F, 0.125F, 0.125F);
            GL11.glTranslatef(translate, 0.0F, 0.0F);
            GL11.glRotatef(angle, 0.0F, 0.0F, 1.0F);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            drawBoxes(MODEL_SCALE);
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
        }
    }
}
