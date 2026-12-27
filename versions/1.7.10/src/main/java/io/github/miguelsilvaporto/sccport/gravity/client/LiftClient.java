/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Keys, movement and particles of a Gravity Lift ride,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/cosmos/LiftClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.gravity.BlockGravityLift;
import io.github.miguelsilvaporto.sccport.gravity.GravityLift;
import io.github.miguelsilvaporto.sccport.gravity.GravityNetwork;
import io.github.miguelsilvaporto.sccport.gravity.LiftDrive;
import io.github.miguelsilvaporto.sccport.gravity.LiftRide;
import io.github.miguelsilvaporto.sccport.gravity.TileEntityGravityLift;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;

@SideOnly(Side.CLIENT)
public final class LiftClient implements GravityLift.ClientPass {

    private LiftRide ride;
    private int rideTicks;
    private boolean lastJump;
    private boolean lastSneak;
    private int cooldown;

    void start(LiftRide next) {
        ride = next;
        rideTicks = 0;
    }

    @Override
    public boolean passes(Entity entity, int x, int y, int z) {
        // In single player the server thread has its own list; this one is about the player of this game.
        LiftRide now = ride;
        return now != null && entity == Minecraft.getMinecraft().thePlayer
            && now.passes(x, y, z, GravityLift.feet(entity));
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft.thePlayer;
        if (player == null || minecraft.theWorld == null || !player.isEntityAlive()) {
            ride = null;
            return;
        }
        if (minecraft.isGamePaused()) {
            return;
        }
        if (cooldown > 0) {
            cooldown--;
        }
        boolean jump = player.movementInput.jump;
        boolean sneak = player.movementInput.sneak;
        boolean jumped = jump && !lastJump;
        boolean sneaked = sneak && !lastSneak;
        lastJump = jump;
        lastSneak = sneak;
        if (ride != null) {
            drive(player);
        } else if ((jumped || sneaked) && cooldown <= 0 && minecraft.currentScreen == null) {
            int[] lift = liftFor(player);
            if (lift != null) {
                cooldown = 6;
                GravityNetwork.requestRide(lift[0], lift[1], lift[2], jumped);
            }
        }
    }

    private void drive(EntityPlayerSP player) {
        LiftRide now = ride;
        World world = player.worldObj;
        double feet = GravityLift.feet(player);
        rideTicks++;
        if (LiftDrive
            .ended(now, rideTicks, player.posX, feet, player.posZ, player.onGround, world.getTotalWorldTime())) {
            if (now.up && feet < now.targetY && feet > now.targetY - 1.0D) {
                player.setPosition(player.posX, now.targetY + player.yOffset - player.ySize, player.posZ);
            }
            player.motionX *= 0.3D;
            player.motionZ *= 0.3D;
            if (now.up) {
                player.motionY = 0.05D;
            }
            ride = null;
            return;
        }
        player.motionX = (now.x + 0.5D - player.posX) * 0.35D;
        player.motionY = LiftDrive.speed(now, rideTicks, feet);
        player.motionZ = (now.z + 0.5D - player.posZ) * 0.35D;
        player.fallDistance = 0.0F;
        if (rideTicks % 2 == 0) {
            SparkClient.spawnBurst(
                world,
                SparkKind.END_ROD,
                player.posX + (world.rand.nextDouble() - 0.5D) * 0.8D,
                feet + world.rand.nextDouble() * 1.8D,
                player.posZ + (world.rand.nextDouble() - 0.5D) * 0.8D,
                0,
                0.0D,
                now.up ? -0.05D : 0.05D,
                0.0D,
                1.0D,
                0xFFFFFF,
                1.0F,
                false);
        }
    }

    /** The lift under the feet, or the one at the foot of the beam the player floats in. */
    static int[] liftFor(EntityPlayerSP player) {
        World world = player.worldObj;
        double feet = GravityLift.feet(player);
        int x = MathHelper.floor_double(player.posX);
        int y = MathHelper.floor_double(feet - 0.05D);
        int z = MathHelper.floor_double(player.posZ);
        if (isLift(world, x, y, z)) {
            return new int[] { x, y, z };
        }
        double half = player.width / 2.0D - 0.01D;
        for (int corner = 0; corner < 4; corner++) {
            int cx = MathHelper.floor_double(player.posX + ((corner & 1) == 0 ? -half : half));
            int cz = MathHelper.floor_double(player.posZ + ((corner & 2) == 0 ? -half : half));
            if (isLift(world, cx, y, cz)) {
                return new int[] { cx, y, cz };
            }
        }
        for (int down = 0; down <= GravityLift.MAX_DISTANCE + 1 && y - down >= 0; down++) {
            int at = y - down;
            TileEntity tile = world.getTileEntity(x, at, z);
            if (tile instanceof TileEntityGravityLift) {
                int up = ((TileEntityGravityLift) tile).up();
                return up > 0 && at + up + 1 > feet ? new int[] { x, at, z } : null;
            }
            Block block = world.getBlock(x, at, z);
            if (block.getCollisionBoundingBoxFromPool(world, x, at, z) != null) {
                return null;
            }
        }
        return null;
    }

    private static boolean isLift(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) instanceof BlockGravityLift;
    }
}
