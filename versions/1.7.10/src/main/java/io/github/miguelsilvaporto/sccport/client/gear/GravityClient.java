/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Walking on walls and ceilings, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/GravityBoots.java, gear/GravityFrame.java and client/gear/GravityClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import io.github.miguelsilvaporto.sccport.gear.gravity.GravityFrame;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityHolder;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityMessage;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityServer;
import io.github.miguelsilvaporto.sccport.gear.gravity.GravityWalk;

/** The camera and the drawn body of players who stand on walls and ceilings. */
public final class GravityClient implements GravityWalk.Hooks, GravityMessage.Receiver {

    private static final long SWING_MILLIS = 300L;

    /** False keeps the view upright, for everybody who gets dizzy. */
    public static boolean cameraFollows = true;

    private static double[] swing;
    private static Vec3 swingFrom;
    private static long swingStart;

    private GravityClient() {}

    public static void init() {
        GravityClient client = new GravityClient();
        GravityWalk.hooks = client;
        GravityServer.setClientReceiver(client);
    }

    @Override
    public boolean isLocal(EntityPlayer player) {
        return player == Minecraft.getMinecraft().thePlayer;
    }

    @Override
    public boolean busy(EntityPlayer player) {
        return player.capabilities.isFlying || player.isOnLadder();
    }

    @Override
    public boolean cameraFollows() {
        return cameraFollows;
    }

    @Override
    public void tellServer(int side, boolean worldLook, Vec3 feet) {
        Minecraft.getMinecraft()
            .getNetHandler()
            .addToSendQueue(GravityServer.turnPacket(side, worldLook, feet));
    }

    @Override
    public void switched(EntityPlayer player, ForgeDirection from, ForgeDirection to, double[] turn, Vec3 eyeBefore,
        Vec3 eyeAfter) {
        swing = turn;
        swingFrom = Vec3.createVectorHelper(
            eyeBefore.xCoord - eyeAfter.xCoord,
            eyeBefore.yCoord - eyeAfter.yCoord,
            eyeBefore.zCoord - eyeAfter.zCoord);
        swingStart = Minecraft.getSystemTime();
    }

    @Override
    public void received(final GravityMessage message) {
        final Minecraft game = Minecraft.getMinecraft();
        game.func_152344_a(new Runnable() {

            @Override
            public void run() {
                Entity entity = game.theWorld == null ? null : game.theWorld.getEntityByID(message.entity());
                if (entity == null || !(entity instanceof GravityHolder)) {
                    return;
                }
                if (entity == game.thePlayer) {
                    if (message.kind() == 1) {
                        GravityWalk.requestDrop();
                    } else if (message.kind() == 2) {
                        GravityWalk.hardReset(game.thePlayer);
                    }
                    return;
                }
                ((GravityHolder) entity).scc$setGravity(message.side(), message.worldLook());
                entity.setPosition(entity.posX, entity.posY, entity.posZ);
            }
        });
    }

    /** Called after the camera got its yaw and pitch: turns the world for a turned player, softly after a switch. */
    public static void turnCamera(Entity viewer) {
        if (GravityFrame.localLook(viewer)) {
            float[] turn = GravityFrame.turnToWorld(GravityFrame.gravity(viewer));
            GL11.glRotatef(-turn[0], turn[1], turn[2], turn[3]);
        }
        if (swing == null || viewer != Minecraft.getMinecraft().thePlayer) {
            return;
        }
        float done = (Minecraft.getSystemTime() - swingStart) / (float) SWING_MILLIS;
        if (done >= 1.0F || done < 0.0F) {
            swing = null;
            return;
        }
        float left = 1.0F - done * done * (3.0F - 2.0F * done);
        if (cameraFollows) {
            GL11.glRotatef((float) swing[0] * left, (float) swing[1], (float) swing[2], (float) swing[3]);
        }
        GL11.glTranslated(-swingFrom.xCoord * left, -swingFrom.yCoord * left, -swingFrom.zCoord * left);
    }

    /** Called after the body was moved to its place, still upright: puts its feet onto the surface. */
    public static void turnBody(Entity entity) {
        if (!GravityFrame.rotated(entity)) {
            return;
        }
        ForgeDirection down = GravityFrame.gravity(entity);
        double height = entity.yOffset;
        GL11.glTranslated(down.offsetX * height, down.offsetY * height + height, down.offsetZ * height);
        float[] turn = GravityFrame.turnToWorld(down);
        GL11.glRotatef(turn[0], turn[1], turn[2], turn[3]);
    }
}
