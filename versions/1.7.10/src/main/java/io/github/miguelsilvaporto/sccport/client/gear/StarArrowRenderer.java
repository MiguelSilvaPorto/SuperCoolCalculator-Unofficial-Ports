package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.renderer.entity.RenderArrow;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.ResourceLocation;

import io.github.miguelsilvaporto.sccport.gear.StarArrowEntity;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** Chooses the star arrow texture by the tier stored in the entity. */
public class StarArrowRenderer extends RenderArrow {

    @Override
    protected ResourceLocation getEntityTexture(EntityArrow entity) {
        int tier = entity instanceof StarArrowEntity ? ((StarArrowEntity) entity).tier() : 0;
        return new ResourceLocation(
            "scc_unofficial",
            "textures/entity/star_arrow_" + StellarGear.tierId(tier) + ".png");
    }
}
