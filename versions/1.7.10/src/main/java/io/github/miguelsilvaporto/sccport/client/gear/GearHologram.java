/*
 * Part of Super Cool Calculator (Unofficial Port).
 * 3D item and armour hologram of the Stellar Module window adapted from Super Cool Calculator
 * 1.7.3 by XxRonaldxX (MIT), client/gear/GearHologram.java. Armour uses the ported ExoArmorModel
 * with its original display transforms; other gear uses the registered IItemRenderer in the
 * fixed display context (RenderItem.renderInFrame) and falls back to the flat icon.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.client.StarFx;
import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/**
 * Draws the rotating gadget in the centre of the module window stage and the tier-coloured
 * scanlines over it. Every GL state it touches (matrix, attribs, lightmap, bound texture) is
 * restored; a broken model is logged once and falls back to the flat icon.
 */
@SideOnly(Side.CLIENT)
public final class GearHologram {

    private static final Logger LOG = LogManager.getLogger("scc_unofficial");
    private static final float MODEL_SCALE = 0.0625F;
    private static final float FULL_BRIGHT = 240.0F;
    private static final int PUSH_ATTRIB_BITS = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
        | GL11.GL_CURRENT_BIT
        | GL11.GL_TEXTURE_BIT
        | GL11.GL_LIGHTING_BIT
        | GL11.GL_DEPTH_BUFFER_BIT
        | GL11.GL_POLYGON_BIT
        | GL11.GL_TRANSFORM_BIT
        | GL11.GL_LINE_BIT;
    private static boolean failed;

    private GearHologram() {}

    public static void render(ItemStack stack, int cx, int cy, float radius, float yaw) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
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
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, FULL_BRIGHT, FULL_BRIGHT);
            inventoryLight();
            if (stack.getItem() instanceof StellarExoItem) {
                armor(minecraft, stack, cx, cy, radius, yaw);
            } else {
                item(minecraft, stack, cx, cy, radius, yaw);
            }
        } catch (Throwable error) {
            if (!failed) {
                LOG.warn("[scc] module window hologram failed", error);
            }
            failed = true;
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            fallbackIcon(minecraft, stack, cx, cy);
        } finally {
            RenderHelper.disableStandardItemLighting();
            // The sockets, icons and texts drawn next must not vanish behind the model.
            GL11.glDepthMask(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    /** The light of a player in the inventory window (original Lighting.setupForEntityInInventory). */
    private static void inventoryLight() {
        GL11.glPushMatrix();
        GL11.glScalef(-1.0F, 1.0F, 1.0F);
        GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(135.0F, 0.0F, 1.0F, 0.0F);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
        GL11.glEnable(GL11.GL_NORMALIZE);
    }

    private static void armor(Minecraft minecraft, ItemStack stack, int cx, int cy, float radius, float yaw) {
        int piece = pieceOf(stack);
        int tier = StellarGear.tier(stack);
        ExoArmorModel model = ExoArmorModel.get(tier, piece);
        if (model == null) {
            fallbackIcon(minecraft, stack, cx, cy);
            return;
        }
        model.setDesignColor(GearDesign.color(stack));
        float scale = GearHologramRules.armorScale(radius, piece);
        float offset = GearHologramRules.armorOffsetBlocks(piece);
        model.resetHologramPose(StarFx.time());
        GL11.glTranslatef(cx, cy, GearHologramRules.HOLOGRAM_Z);
        GL11.glScalef(scale, scale, scale);
        GL11.glRotatef(GearHologramRules.ARMOR_TILT_DEGREES, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(0.0F, -offset, 0.0F);
        GL11.glScalef(-1.0F, 1.0F, -1.0F);
        TextureManager textures = minecraft.getTextureManager();
        textures.bindTexture(model.baseTexture());
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, FULL_BRIGHT, FULL_BRIGHT);
        model.renderHologram(MODEL_SCALE);
        if (model.hasDesign) {
            int design = model.designColor;
            textures.bindTexture(model.designTexture());
            GL11.glColor4f(
                ((design >> 16) & 255) / 255.0F,
                ((design >> 8) & 255) / 255.0F,
                (design & 255) / 255.0F,
                1.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, FULL_BRIGHT, FULL_BRIGHT);
            model.renderHologram(MODEL_SCALE);
        }
    }

    private static int pieceOf(ItemStack stack) {
        GearEffect.Kind kind = ((StellarExoItem) stack.getItem()).kind();
        switch (kind) {
            case EXO_HELMET:
                return 0;
            case EXO_CHEST:
                return 1;
            case EXO_LEGS:
                return 2;
            case EXO_BOOTS:
            default:
                return 3;
        }
    }

    private static void item(Minecraft minecraft, ItemStack stack, int cx, int cy, float radius, float yaw) {
        IItemRenderer renderer = MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.ENTITY);
        if (renderer == null) {
            fallbackIcon(minecraft, stack, cx, cy);
            return;
        }
        GL11.glTranslatef(cx, cy, GearHologramRules.HOLOGRAM_Z);
        float scale = GearHologramRules.itemScale(radius);
        GL11.glScalef(scale, -scale, scale);
        GL11.glRotatef(GearHologramRules.ITEM_TILT_DEGREES, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
        boolean previousFrame = RenderItem.renderInFrame;
        RenderItem.renderInFrame = true;
        try {
            renderer.renderItem(IItemRenderer.ItemRenderType.ENTITY, stack);
        } finally {
            RenderItem.renderInFrame = previousFrame;
        }
    }

    private static void fallbackIcon(Minecraft minecraft, ItemStack stack, int cx, int cy) {
        if (minecraft.fontRenderer == null) {
            return;
        }
        RenderItem.getInstance()
            .renderItemIntoGUI(minecraft.fontRenderer, minecraft.getTextureManager(), stack, cx - 8, cy - 8);
    }

    /** Original GearHologram.scanlines: cone gradient, 3-pixel stripes and a moving 6-pixel band. */
    public static void scanlines(int x1, int y1, int x2, int y2, int floorY, int rgb) {
        int oldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            float time = StarFx.time();
            int centerX = (x1 + x2) / 2;
            int half = (x2 - x1) / 2;
            for (int y = y1; y < floorY; y++) {
                int width = GearHologramRules.coneHalfWidth(half, y, y1, floorY);
                float alpha = GearHologramRules.coneAlpha(y, y1, floorY);
                SccGui.rect(centerX - width, y, centerX + width, y + 1, StarFx.argb(rgb, alpha));
            }
            for (int y = GearHologramRules.stripeStart(y1, time); y < y2; y += 3) {
                SccGui.rect(x1, y, x2, y + 1, StarFx.argb(rgb, GearHologramRules.SCAN_STRIPE_ALPHA));
            }
            int band = GearHologramRules.bandStart(y1, y2, time);
            for (int i = 0; i < GearHologramRules.SCAN_BAND_BARS; i++) {
                int y = band - i;
                if (y >= y1 && y < y2) {
                    SccGui.rect(x1, y, x2, y + 1, StarFx.argb(16777215, GearHologramRules.bandAlpha(i)));
                }
            }
        } finally {
            GL11.glPopAttrib();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTexture);
        }
    }
}
