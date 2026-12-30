/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client star bolt trail (the bolt itself is drawn by its particles),
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarBoltEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit.client;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;

@SideOnly(Side.CLIENT)
final class StarBoltRenderer extends Render {

    StarBoltRenderer() {
        shadowSize = 0.0F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        if (entity == null || entity.worldObj == null) {
            return;
        }
        SparkClient.spawn(
            entity.worldObj,
            SparkKind.END_ROD,
            entity.posX,
            entity.posY,
            entity.posZ,
            0.0D,
            0.0D,
            0.0D,
            0xFFFFFF,
            0.2F);
        SparkClient.spawn(
            entity.worldObj,
            SparkKind.WAX_ON,
            entity.posX - entity.motionX * 0.5D,
            entity.posY - entity.motionY * 0.5D,
            entity.posZ - entity.motionZ * 0.5D,
            0.0D,
            0.0D,
            0.0D,
            0xFFFFFF,
            0.2F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }
}
