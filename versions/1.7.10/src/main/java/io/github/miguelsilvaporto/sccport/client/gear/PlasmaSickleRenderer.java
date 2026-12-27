package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Renders the Plasma Sickle as a glowing spinning blade copied from 1.7.3's plasma_sickle.png. */
@SideOnly(Side.CLIENT)
public class PlasmaSickleRenderer extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        "scc_unofficial",
        "textures/entity/plasma_sickle.png");

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        bindEntityTexture(entity);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glTranslatef((float) x, (float) y + 0.35F, (float) z);
        GL11.glRotatef((entity.ticksExisted + partialTicks) * 24.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(25.0F, 1.0F, 0.0F, 0.0F);
        Tessellator tessellator = Tessellator.instance;
        for (int pass = 0; pass < 2; pass++) {
            float angle = pass == 0 ? 0.0F : 90.0F;
            GL11.glPushMatrix();
            GL11.glRotatef(angle, 0.0F, 1.0F, 0.0F);
            float scale = 0.85F;
            tessellator.startDrawingQuads();
            tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 0.95F);
            tessellator.addVertexWithUV(-scale, -scale, 0.0D, 0.0D, 1.0D);
            tessellator.addVertexWithUV(scale, -scale, 0.0D, 1.0D, 1.0D);
            tessellator.addVertexWithUV(scale, scale, 0.0D, 1.0D, 0.0D);
            tessellator.addVertexWithUV(-scale, scale, 0.0D, 0.0D, 0.0D);
            tessellator.draw();
            GL11.glPopMatrix();
        }
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
