package io.github.miguelsilvaporto.sccport.gravity.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gravity.GravityTestWorld;
import io.github.miguelsilvaporto.sccport.gravity.LiftRide;
import sun.misc.Unsafe;

class LiftClientTest {

    private static final Unsafe UNSAFE = unsafe();

    private static Unsafe unsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static void put(Class<?> type, String name, Object target, Object value) {
        try {
            UNSAFE.putObject(target, UNSAFE.objectFieldOffset(type.getDeclaredField(name)), value);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class RidePlayer extends EntityPlayer {

        private RidePlayer() {
            super(null, null);
        }

        @Override
        public String getCommandSenderName() {
            return "Rider";
        }

        @Override
        public float getEyeHeight() {
            return 1.62F;
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return null;
        }

        @Override
        public void addChatMessage(IChatComponent component) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates();
        }

        @Override
        protected void fall(float distance) {}
    }

    private static RidePlayer ridePlayer(GravityTestWorld world, double feet) {
        RidePlayer player;
        try {
            player = (RidePlayer) UNSAFE.allocateInstance(RidePlayer.class);
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
        player.worldObj = world;
        put(Entity.class, "boundingBox", player, AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0));
        player.width = 0.6F;
        player.height = 1.8F;
        player.yOffset = 0.0F;
        player.ySize = 0.0F;
        player.setPosition(0.5D, feet, 0.5D);
        return player;
    }

    private static LiftRide expiredRide() {
        return new LiftRide(0, 0, 11, 30, 21.0D, true, 999L);
    }

    private static void tick(LiftClient client, EntityPlayer player, int dimensionId) {
        client.tick(player, dimensionId, false, false, true);
    }

    @Test
    void aRideStopsWhenTheWorldChanges() {
        GravityTestWorld first = GravityTestWorld.create();
        GravityTestWorld other = GravityTestWorld.create();
        RidePlayer player = ridePlayer(first, 20.5D);
        LiftClient client = new LiftClient();
        client.start(expiredRide(), player, first.provider.dimensionId);
        RidePlayer moved = ridePlayer(other, 20.5D);
        tick(client, moved, other.provider.dimensionId);
        assertEquals(20.5D, moved.posY, 0.001D, "no snap into the old target");
        assertEquals(0.0D, moved.motionY, 0.001D, "no residual motion");
        assertEquals(0.0D, moved.motionX, 0.001D);
    }

    @Test
    void aRideStopsWhenTheDimensionChanges() {
        GravityTestWorld world = GravityTestWorld.create();
        RidePlayer player = ridePlayer(world, 20.5D);
        LiftClient client = new LiftClient();
        client.start(expiredRide(), player, world.provider.dimensionId);
        tick(client, player, -1);
        assertEquals(20.5D, player.posY, 0.001D, "no snap into the old target");
        assertEquals(0.0D, player.motionY, 0.001D, "no residual motion");
    }

    @Test
    void aRideStopsOnRespawn() {
        GravityTestWorld world = GravityTestWorld.create();
        RidePlayer player = ridePlayer(world, 20.5D);
        LiftClient client = new LiftClient();
        client.start(expiredRide(), player, world.provider.dimensionId);
        RidePlayer respawned = ridePlayer(world, 20.5D);
        tick(client, respawned, world.provider.dimensionId);
        assertEquals(20.5D, respawned.posY, 0.001D, "no snap into the old target");
        assertEquals(0.0D, respawned.motionY, 0.001D, "no residual motion");
    }

    @Test
    void aRideThatTimesOutBelowTheTargetDoesNotSnap() {
        GravityTestWorld world = GravityTestWorld.create();
        RidePlayer player = ridePlayer(world, 20.5D);
        LiftClient client = new LiftClient();
        client.start(expiredRide(), player, world.provider.dimensionId);
        tick(client, player, world.provider.dimensionId);
        assertEquals(20.5D, player.posY, 0.001D, "a timeout is not reaching the target");
    }

    @Test
    void aRideNearTheTargetStillSnaps() {
        GravityTestWorld world = GravityTestWorld.create();
        RidePlayer player = ridePlayer(world, 20.97D);
        LiftClient client = new LiftClient();
        client.start(expiredRide(), player, world.provider.dimensionId);
        tick(client, player, world.provider.dimensionId);
        assertEquals(21.0D, player.posY, 0.001D);
    }
}
