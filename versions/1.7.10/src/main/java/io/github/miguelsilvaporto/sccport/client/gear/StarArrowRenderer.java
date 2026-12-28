/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star arrow tier textures and full-bright rendering adapted from Super Cool Calculator 1.7.3
 * by XxRonaldxX (MIT), client/gear/StarArrowRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.renderer.entity.RenderArrow;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.ResourceLocation;

import io.github.miguelsilvaporto.sccport.gear.StarArrowEntity;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** Chooses the star arrow texture by the tier stored in the entity. */
public class StarArrowRenderer extends RenderArrow {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[StellarGear.TIER_IDS.length];
    static {
        for (int tier = 0; tier < TEXTURES.length; tier++) {
            TEXTURES[tier] = new ResourceLocation(
                StellarGear.MODID,
                "textures/entity/star_arrow_" + StellarGear.TIER_IDS[tier] + ".png");
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityArrow entity) {
        int tier = entity instanceof StarArrowEntity ? ((StarArrowEntity) entity).tier() : 0;
        return TEXTURES[Math.max(0, Math.min(TEXTURES.length - 1, tier))];
    }
}
