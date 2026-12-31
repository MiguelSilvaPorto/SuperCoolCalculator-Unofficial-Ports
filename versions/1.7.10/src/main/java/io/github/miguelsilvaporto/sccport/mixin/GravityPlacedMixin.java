package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityWalk;

/** A place given by the server is meant for an upright player. */
@Mixin(NetHandlerPlayClient.class)
public abstract class GravityPlacedMixin {

    @Inject(method = "handlePlayerPosLook", at = @At("HEAD"))
    private void scc$standUpright(S08PacketPlayerPosLook packet, CallbackInfo info) {
        if (Minecraft.getMinecraft().thePlayer != null) {
            GravityWalk.hardReset(Minecraft.getMinecraft().thePlayer);
        }
    }
}
