package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityHolder;

/** Every player knows which side is down for them. */
@Mixin(EntityPlayer.class)
public abstract class GravityPlayerMixin implements GravityHolder {

    @Unique
    private int scc$down;
    @Unique
    private boolean scc$upright;

    @Override
    public int scc$gravity() {
        return scc$down;
    }

    @Override
    public boolean scc$worldLook() {
        return scc$upright;
    }

    @Override
    public void scc$setGravity(int side, boolean worldLook) {
        scc$down = side < 0 || side > 5 ? 0 : side;
        scc$upright = worldLook;
    }
}
