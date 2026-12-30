/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tunnel click raycast adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/WormholeClickClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.chunk.Chunk;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.ItemWormholeRemote;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeNetwork;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeRules;

@SideOnly(Side.CLIENT)
public final class WormholeClickClient {

    private static final double TUNNEL_RADIUS_SQ = 0.95D * 0.95D;

    @SubscribeEvent
    public void onMouseInput(InputEvent.MouseInputEvent event) {
        if (!Mouse.getEventButtonState() || Mouse.getEventButton() != 1) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null
            || minecraft.theWorld == null
            || minecraft.currentScreen != null) {
            return;
        }
        EntityPlayer player = minecraft.thePlayer;
        if (player.isSneaking()) {
            return;
        }
        if (player.getCurrentEquippedItem() != null && player.getCurrentEquippedItem()
            .getItem() instanceof ItemWormholeRemote) {
            return;
        }
        int[] aimed = aimedGate(minecraft);
        if (aimed != null) {
            WormholeNetwork.sendOpen(aimed[0], aimed[1], aimed[2]);
            player.swingItem();
        }
    }

    static int[] aimedGate(Minecraft minecraft) {
        if (minecraft == null || minecraft.thePlayer == null || minecraft.theWorld == null) {
            return null;
        }
        EntityPlayer player = minecraft.thePlayer;
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLookVec();
        if (look == null) {
            return null;
        }
        double length = Math.sqrt(look.xCoord * look.xCoord + look.yCoord * look.yCoord + look.zCoord * look.zCoord);
        if (length < 0.0001D) {
            return null;
        }
        double lx = look.xCoord / length;
        double ly = look.yCoord / length;
        double lz = look.zCoord / length;
        double reach = (minecraft.playerController == null ? 4.5D : minecraft.playerController.getBlockReachDistance())
            + 1.5D;
        double hitDistance = Double.MAX_VALUE;
        MovingObjectPosition hit = minecraft.objectMouseOver;
        if (hit != null && hit.typeOfHit != MovingObjectPosition.MovingObjectType.MISS && hit.hitVec != null) {
            hitDistance = hit.hitVec.distanceTo(eye);
        }
        int chunkX = MathHelper.floor_double(player.posX) >> 4;
        int chunkZ = MathHelper.floor_double(player.posZ) >> 4;
        int[] best = null;
        double bestT = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = chunkX + dx;
                int cz = chunkZ + dz;
                if (!minecraft.theWorld.getChunkProvider()
                    .chunkExists(cx, cz)) {
                    continue;
                }
                Chunk chunk = minecraft.theWorld.getChunkFromChunkCoords(cx, cz);
                if (chunk == null || chunk.chunkTileEntityMap == null) {
                    continue;
                }
                for (Object value : chunk.chunkTileEntityMap.values()) {
                    if (!(value instanceof TileEntityWormholeGate)) {
                        continue;
                    }
                    TileEntityWormholeGate gate = (TileEntityWormholeGate) value;
                    int gx = gate.xCoord;
                    int gy = gate.yCoord;
                    int gz = gate.zCoord;
                    if (!BlockWormholeGate.active(minecraft.theWorld.getBlockMetadata(gx, gy, gz))) {
                        continue;
                    }
                    Vec3 centre = Vec3.createVectorHelper(gx + 0.5D, gy + WormholeRules.TUNNEL_Y, gz + 0.5D);
                    double vx = centre.xCoord - eye.xCoord;
                    double vy = centre.yCoord - eye.yCoord;
                    double vz = centre.zCoord - eye.zCoord;
                    double t = vx * lx + vy * ly + vz * lz;
                    if (t <= 0.0D || t > reach) {
                        continue;
                    }
                    double perpendicular = vx * vx + vy * vy + vz * vz - t * t;
                    if (perpendicular > TUNNEL_RADIUS_SQ) {
                        continue;
                    }
                    if (hitDistance < t - 0.5D) {
                        continue;
                    }
                    if (t < bestT) {
                        bestT = t;
                        best = new int[] { gx, gy, gz };
                    }
                }
            }
        }
        return best;
    }
}
