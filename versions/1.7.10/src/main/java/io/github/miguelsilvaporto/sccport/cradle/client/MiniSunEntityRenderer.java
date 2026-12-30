/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Thrown Mini Sun renderer, matching the original ThrownItemRenderer(1.2F, true) that renders
 * the Mini Sun item fullbright while it flies.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cradle.Cradle;
import io.github.miguelsilvaporto.sccport.cradle.MiniSunEntity;
import io.github.miguelsilvaporto.sccport.cradle.MiniSunFx;

/** The thrown Mini Sun in flight: the item icon, fullbright and camera-facing like the original. */
@SideOnly(Side.CLIENT)
public final class MiniSunEntityRenderer extends Render {

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        ItemStack stack = entity instanceof MiniSunEntity ? ((MiniSunEntity) entity).getItem() : null;
        Item item = stack != null && stack.getItem() != null ? stack.getItem() : Cradle.MINI_SUN_ITEM;
        if (item == null) {
            return;
        }
        int damage = stack != null ? stack.getItemDamage() : 0;
        IIcon icon = item.getIconFromDamage(damage);
        if (icon == null) {
            return;
        }
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int shade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glTranslated(x, y, z);
            GL11.glScalef(MiniSunFx.entityScale(), MiniSunFx.entityScale(), MiniSunFx.entityScale());
            GL11.glRotatef(180.0F - renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
            bindTexture(TextureMap.locationItemsTexture);
            float minU = icon.getMinU();
            float maxU = icon.getMaxU();
            float minV = icon.getMinV();
            float maxV = icon.getMaxV();
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            tessellator.setBrightness(MiniSunFx.fullBright());
            tessellator.setNormal(0.0F, 1.0F, 0.0F);
            tessellator.addVertexWithUV(-0.5D, -0.25D, 0.0D, minU, maxV);
            tessellator.addVertexWithUV(0.5D, -0.25D, 0.0D, maxU, maxV);
            tessellator.addVertexWithUV(0.5D, 0.75D, 0.0D, maxU, minV);
            tessellator.addVertexWithUV(-0.5D, 0.75D, 0.0D, minU, minV);
            tessellator.draw();
        } finally {
            GL11.glShadeModel(shade);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationItemsTexture;
    }
}
