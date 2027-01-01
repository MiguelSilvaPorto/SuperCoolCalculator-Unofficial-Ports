package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityServer;

/** Steps of a turned player are checked along their own surface. */
@Mixin(NetHandlerPlayServer.class)
public abstract class GravityServerMixin {

    @Shadow
    public EntityPlayerMP playerEntity;
    @Shadow
    @Final
    private MinecraftServer serverController;
    @Shadow
    private boolean field_147366_g;
    @Shadow
    private int floatingTickCount;
    @Shadow
    private double lastPosX;
    @Shadow
    private double lastPosY;
    @Shadow
    private double lastPosZ;
    @Shadow
    private boolean hasMoved;

    @Inject(method = "processPlayer", at = @At("HEAD"), cancellable = true)
    private void scc$stepAlongTheSurface(C03PacketPlayer packet, CallbackInfo info) {
        EntityPlayerMP player = playerEntity;
        if (!GravityFrame.rotated(player) || !hasMoved
            || player.playerConqueredTheEnd
            || player.ridingEntity != null
            || player.isPlayerSleeping()) {
            return;
        }
        info.cancel();
        field_147366_g = true;
        double x = player.posX;
        double y = player.posY;
        double z = player.posZ;
        player.onUpdateEntity();
        if (!hasMoved || !GravityFrame.rotated(player)) {
            return;
        }
        player.setPosition(x, y, z);
        if (packet.func_149466_j()) {
            GravityServer.step(player, packet.func_149464_c(), packet.func_149467_d(), packet.func_149472_e());
        }
        if (packet.func_149463_k()) {
            player.rotationYaw = packet.func_149462_g() % 360.0F;
            player.rotationPitch = packet.func_149470_h() % 360.0F;
        }
        player.onGround = packet.func_149465_i();
        player.fallDistance = 0.0F;
        floatingTickCount = 0;
        lastPosX = player.posX;
        lastPosY = player.posY;
        lastPosZ = player.posZ;
        serverController.getConfigurationManager()
            .updatePlayerPertinentChunks(player);
    }

    @Inject(method = "processVanilla250Packet", at = @At("HEAD"), cancellable = true)
    private void scc$turnBeforeTheNextStep(C17PacketCustomPayload packet, CallbackInfo info) {
        if (GravityServer.TURN_CHANNEL.equals(packet.func_149559_c())) {
            GravityServer.turned(playerEntity, packet.func_149558_e());
            info.cancel();
        }
    }

    @Inject(method = "setPlayerLocation", at = @At("HEAD"))
    private void scc$placedUpright(double x, double y, double z, float yaw, float pitch, CallbackInfo info) {
        GravityServer.placed(playerEntity);
    }
}
