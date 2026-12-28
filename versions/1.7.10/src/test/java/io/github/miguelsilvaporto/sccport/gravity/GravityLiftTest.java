package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;

class GravityLiftTest {

    private GravityTestWorld world;

    @BeforeEach
    void start() {
        world = GravityTestWorld.create();
        ControllerConfig.setGlobal(new ControllerConfig());
        GravityLift.clear();
    }

    @AfterEach
    void stop() {
        ControllerConfig.setGlobal(new ControllerConfig());
        GravityLift.clear();
    }

    private static void charge(TileEntityGravityLift lift, int energy) {
        for (int left = energy; left > 0;) {
            left -= lift.receiveEnergy(ForgeDirection.UP, left, false);
        }
    }

    @Test
    void liftsFindEachOtherThroughAFreeShaftOnly() {
        world.lift(0, 10, 0);
        world.lift(0, 74, 0);
        assertEquals(64, GravityLift.findUp(world, 0, 10, 0));
        assertEquals(64, GravityLift.findDown(world, 0, 74, 0));
        world.set(0, 40, 0, GravityTestWorld.STONE);
        assertEquals(0, GravityLift.findUp(world, 0, 10, 0));
        assertEquals(0, GravityLift.findDown(world, 0, 74, 0));
        world.lift(5, 10, 5);
        world.lift(5, 75, 5);
        assertEquals(0, GravityLift.findUp(world, 5, 10, 5), "65 blocks are too far");
        world.lift(40, 10, 0);
        world.lift(40, 20, 0);
        world.unloaded.add("2/0");
        assertEquals(0, GravityLift.findUp(world, 40, 10, 0), "never asks an unloaded chunk");
    }

    @Test
    void aRideCostsFiftyAndFivePerBlockFromTheBuffer() {
        TileEntityGravityLift low = world.lift(0, 10, 0);
        world.lift(0, 30, 0);
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        charge(low, 149);
        assertFalse(GravityLift.start(player, 0, 10, 0, true));
        assertEquals(149, low.energy(), "a refused ride costs nothing");
        charge(low, 2);
        assertTrue(GravityLift.start(player, 0, 10, 0, true));
        assertEquals(1, low.energy());
        assertEquals(31.0D, GravityLift.rideOf(player.id).targetY);
    }

    @Test
    void theTargetPaysWhenTheStartIsEmptyAndPowerOffIsFree() {
        world.lift(0, 10, 0);
        TileEntityGravityLift high = world.lift(0, 30, 0);
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        charge(high, 150);
        assertTrue(GravityLift.start(player, 0, 10, 0, true));
        assertEquals(0, high.energy());
        GravityLift.clear();
        assertFalse(GravityLift.start(player, 0, 10, 0, true));
        ControllerConfig.get()
            .setPower(false);
        assertTrue(GravityLift.start(player, 0, 10, 0, true));
    }

    @Test
    void whoStandsElsewhereOrHasNoHeadroomStays() {
        ControllerConfig.get()
            .setPower(false);
        world.lift(0, 10, 0);
        world.lift(0, 30, 0);
        assertFalse(GravityLift.start(world.player("Far", 2.6D, 11.0D, 0.5D), 0, 10, 0, true));
        assertFalse(GravityLift.start(world.player("Below", 0.5D, 9.0D, 0.5D), 0, 10, 0, true));
        assertFalse(GravityLift.start(world.player("NoLift", 5.5D, 11.0D, 0.5D), 5, 10, 0, true));
        GravityTestWorld.Player dead = world.player("Dead", 0.5D, 11.0D, 0.5D);
        dead.alive = false;
        assertFalse(GravityLift.start(dead, 0, 10, 0, true));
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        assertFalse(GravityLift.start(player, 0, 10, 0, false), "nothing below");
        world.set(0, 32, 0, GravityTestWorld.STONE);
        assertFalse(GravityLift.start(player, 0, 10, 0, true), "one free block is too low for a player");
        world.setBlockToAir(0, 32, 0);
        assertTrue(GravityLift.start(player, 0, 10, 0, true));
        assertFalse(GravityLift.start(player, 0, 10, 0, true), "one ride at a time");
    }

    @Test
    void onlyTheRiderFallsThroughAndNeverPastHisTarget() {
        ControllerConfig.get()
            .setPower(false);
        world.lift(0, 10, 0);
        world.lift(0, 30, 0);
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        GravityTestWorld.Player other = world.player("Rui", 0.5D, 11.0D, 0.5D);
        assertTrue(GravityLift.start(player, 0, 10, 0, true));
        assertFalse(solid(player, 30));
        assertTrue(solid(other, 30));
        assertTrue(solid(player, 10), "the lift he came from");
        player.setPosition(0.5D, 31.0D, 0.5D);
        assertTrue(solid(player, 30), "arrived, he stands on it");
    }

    private boolean solid(GravityTestWorld.Player player, int y) {
        List<Object> boxes = new ArrayList<Object>();
        GravityTestWorld.LIFT.addCollisionBoxesToList(
            world,
            0,
            y,
            0,
            AxisAlignedBB.getBoundingBox(-1, y - 1, -1, 2, y + 2, 2),
            boxes,
            player);
        return !boxes.isEmpty();
    }

    /** Plays the ride as the player's game does it, with the real collision code of the game. */
    private int ride(GravityTestWorld.Player player, LiftRide ride) {
        for (int ticks = 1; ticks <= LiftDrive.MAX_TICKS; ticks++) {
            double feet = GravityLift.feet(player);
            if (LiftDrive.ended(ride, ticks, player.posX, feet, player.posZ, player.onGround, world.time)) {
                return ticks;
            }
            player.motionY = LiftDrive.speed(ride, ticks, feet);
            assertTrue(Math.abs(player.motionY) <= LiftDrive.MAX_SPEED);
            world.time++;
            player.moveEntity(0.0D, player.motionY, 0.0D);
        }
        return LiftDrive.MAX_TICKS + 1;
    }

    @Test
    void everyDistanceArrivesUpAndDownBeforeTheTimeIsOver() {
        ControllerConfig.get()
            .setPower(false);
        for (int distance = 3; distance <= 64; distance++) {
            world = GravityTestWorld.create();
            GravityLift.clear();
            world.lift(0, 10, 0);
            world.lift(0, 10 + distance, 0);
            GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
            assertTrue(GravityLift.start(player, 0, 10, 0, true));
            LiftRide up = GravityLift.rideOf(player.id);
            int ticks = ride(player, up);
            assertTrue(world.time <= up.until, distance + " up took " + ticks);
            assertTrue(GravityLift.feet(player) >= up.targetY - 0.05D, distance + " ended at " + player.posY);
            assertTrue(ticks < 80, "longer than the server lets a player float: " + ticks);
            GravityLift.tick(player);
            assertNull(GravityLift.rideOf(player.id));
            player.setPosition(0.5D, 11.0D + distance, 0.5D);

            assertTrue(GravityLift.start(player, 0, 10 + distance, 0, false), "down " + distance);
            LiftRide down = GravityLift.rideOf(player.id);
            ride(player, down);
            assertEquals(11.0D, GravityLift.feet(player), 0.001D, distance + " down");
            assertTrue(world.time <= down.until);
            GravityLift.tick(player);
            assertNull(GravityLift.rideOf(player.id));
        }
    }

    @Test
    void jumpStopsAtTheNextLiftAndGoesOnFromThere() {
        ControllerConfig.get()
            .setPower(false);
        world.lift(0, 10, 0);
        world.lift(0, 20, 0);
        world.lift(0, 30, 0);
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        assertTrue(GravityLift.start(player, 0, 10, 0, true));
        assertEquals(21.0D, GravityLift.rideOf(player.id).targetY);
        player.setPosition(0.5D, 21.0D, 0.5D);
        assertTrue(GravityLift.start(player, 0, 20, 0, true));
        assertEquals(31.0D, GravityLift.rideOf(player.id).targetY);
    }

    @Test
    void theRiderIsProtectedInTheShaftAndOnlyForAWhile() {
        ControllerConfig.get()
            .setPower(false);
        world.lift(0, 10, 0);
        world.lift(0, 30, 0);
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        assertFalse(GravityLift.guarded(player));
        player.fallDistance = 30.0F;
        assertTrue(GravityLift.start(player, 0, 10, 0, true));
        assertEquals(0.0F, player.fallDistance);
        assertTrue(GravityLift.guarded(player));
        player.setPosition(0.5D, 31.0D, 0.5D);
        GravityLift.tick(player);
        assertTrue(GravityLift.guarded(player));
        player.setPosition(4.0D, 31.0D, 0.5D);
        assertFalse(GravityLift.guarded(player), "beside the shaft");
        player.setPosition(0.5D, 31.0D, 0.5D);
        world.time += 41;
        assertFalse(GravityLift.guarded(player));
        GravityLift.tick(player);
    }

    @Test
    void aWholeFallInOneTickEndsSoftlyOnALiftWithABeam() {
        TileEntityGravityLift low = world.lift(0, 10, 0);
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        assertFalse(GravityLift.landsInBeam(player), "no partner, no beam");
        world.lift(0, 30, 0);
        for (int i = 0; i < 10; i++) {
            low.updateEntity();
        }
        assertEquals(20, low.up());
        assertTrue(GravityLift.landsInBeam(player));
        player.fallDistance = 12.0F;
        player.setPosition(0.5D, 20.0D, 0.5D);
        low.updateEntity();
        assertEquals(0.0F, player.fallDistance);
        player.fallDistance = 12.0F;
        player.setPosition(3.0D, 20.0D, 0.5D);
        low.updateEntity();
        assertEquals(12.0F, player.fallDistance);
    }

    @Test
    void theBufferTakesOneThousandPerCallAndSurvivesTheRestart() {
        TileEntityGravityLift lift = world.lift(0, 10, 0);
        assertEquals(1000, lift.receiveEnergy(ForgeDirection.UP, 5000, true));
        assertEquals(0, lift.energy());
        charge(lift, 3500);
        assertEquals(500, lift.receiveEnergy(ForgeDirection.UP, 5000, false));
        assertEquals(0, lift.receiveEnergy(ForgeDirection.UP, 5000, false));
        assertEquals(0, lift.receiveEnergy(ForgeDirection.UP, -5, false));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("LiftUp", 12);
        tag.setInteger("LiftFE", 3999);
        TileEntityGravityLift read = new TileEntityGravityLift();
        read.readFromNBT(tag);
        assertEquals(3999, read.energy());
        assertEquals(12, read.up());
        tag.setInteger("LiftFE", 999999);
        read.readFromNBT(tag);
        assertEquals(TileEntityGravityLift.BUFFER, read.energy());
    }

    @Test
    void energyIsNeverCreatedByRandomRides() {
        Random random = new Random(42L);
        TileEntityGravityLift low = world.lift(0, 10, 0);
        TileEntityGravityLift high = world.lift(0, 25, 0);
        GravityTestWorld.Player player = world.player("Ana", 0.5D, 11.0D, 0.5D);
        long fed = 0L;
        long paid = 0L;
        for (int i = 0; i < 2000; i++) {
            fed += (random.nextBoolean() ? low : high).receiveEnergy(ForgeDirection.UP, random.nextInt(200), false);
            boolean up = random.nextBoolean();
            player.setPosition(0.5D, up ? 11.0D : 26.0D, 0.5D);
            if (GravityLift.start(player, 0, up ? 10 : 25, 0, up)) {
                paid += GravityLift.cost(15);
            }
            GravityLift.clear();
        }
        assertTrue(paid > 0L);
        assertEquals(fed, paid + low.energy() + high.energy());
    }

    @Test
    void theMessageCarriesTheWholeRide() {
        ByteBuf buf = Unpooled.buffer();
        new LiftRideMessage(new LiftRide(-3, 9, 12, 40, 41.0D, true, 123456789012L)).toBytes(buf);
        LiftRideMessage read = new LiftRideMessage();
        read.fromBytes(buf);
        assertEquals(0, buf.readableBytes());
        LiftRide ride = read.ride();
        assertEquals(-3, ride.x);
        assertEquals(9, ride.z);
        assertEquals(12, ride.passMin);
        assertEquals(40, ride.passMax);
        assertEquals(41.0D, ride.targetY);
        assertTrue(ride.up);
        assertEquals(123456789012L, ride.until);
        ByteBuf notice = Unpooled.buffer();
        new GravityNotices(net.minecraft.util.EnumChatFormatting.RED, "scc.lift.nopower", 55L).toBytes(notice);
        GravityNotices back = new GravityNotices();
        back.fromBytes(notice);
        assertEquals("scc.lift.nopower", back.key());
        assertEquals("55", back.arguments()[0]);
    }

    @Test
    void theFlightCounterOfTheServerHasTheNameWeReset() throws Exception {
        Field counter = NetHandlerPlayServer.class.getDeclaredField("floatingTickCount");
        assertEquals(int.class, counter.getType());
        assertNotNull(counter);
    }

    /** Mirrors the vanilla check: one increment per C03 packet, kicked above eighty. */
    private static final class FlightCheck extends NetHandlerPlayServer {

        private static final Field COUNTER = counter();
        boolean kicked;

        FlightCheck(NetworkManager manager, GravityTestWorld.PlayerMP player) {
            super(null, manager, player);
        }

        private static Field counter() {
            try {
                Field field = NetHandlerPlayServer.class.getDeclaredField("floatingTickCount");
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        @Override
        public void processPlayer(C03PacketPlayer packet) {
            try {
                int count = COUNTER.getInt(this) + 1;
                COUNTER.setInt(this, count);
                if (count > 80) {
                    kicked = true;
                }
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
    }

    private EmbeddedChannel channel;
    private GravityTestWorld.PlayerMP rider;
    private FlightCheck flight;

    private void connectRider() throws Exception {
        world.lift(0, 10, 0);
        world.lift(0, 30, 0);
        final ChannelInboundHandlerAdapter sink = new ChannelInboundHandlerAdapter();
        channel = new EmbeddedChannel(sink);
        String sinkName = channel.pipeline()
            .context(sink)
            .name();
        channel.pipeline()
            .addBefore(sinkName, "packet_handler", new ChannelInboundHandlerAdapter());
        NetworkManager manager = new NetworkManager(false);
        Field field = NetworkManager.class.getDeclaredField("channel");
        field.setAccessible(true);
        field.set(manager, channel);
        rider = world.playerMP("Ana", 0.5D, 11.0D, 0.5D);
        flight = new FlightCheck(manager, rider);
    }

    private void deliver(int packets) {
        for (int i = 0; i < packets; i++) {
            assertTrue(channel.writeInbound(new C03PacketPlayer()));
            Packet queued = (Packet) channel.readInbound();
            assertNotNull(queued);
            queued.processPacket(flight);
        }
    }

    @Test
    void aStalledConnectionDoesNotKickARider() throws Exception {
        ControllerConfig.get()
            .setPower(false);
        connectRider();
        assertTrue(GravityLift.start(rider, 0, 10, 0, true));
        deliver(81);
        assertFalse(flight.kicked, "81 C03 packets in one server tick must not kick a rider");
        GravityLift.tick(rider);
    }

    @Test
    void theFlightCheckOfAThrowingPlayerStaysAsItWas() throws Exception {
        ControllerConfig.get()
            .setPower(false);
        connectRider();
        deliver(81);
        assertTrue(flight.kicked, "a player who does not ride is checked as before");
    }

    @Test
    void thePacketGuardIsPutBackOnRideEndAndAfterAnException() throws Exception {
        ControllerConfig.get()
            .setPower(false);
        connectRider();
        assertTrue(GravityLift.start(rider, 0, 10, 0, true));
        assertNotNull(
            channel.pipeline()
                .get("scc_gravity:flight_guard"));
        GravityLift.clear();
        assertNull(
            channel.pipeline()
                .get("scc_gravity:flight_guard"));
        assertTrue(GravityLift.start(rider, 0, 10, 0, true));
        assertNotNull(
            channel.pipeline()
                .get("scc_gravity:flight_guard"));
        rider.failAlive = true;
        try {
            GravityLift.tick(rider);
            org.junit.jupiter.api.Assertions.fail("the test failure must reach the caller");
        } catch (IllegalStateException expected) {
            // expected: the ride must still be put back
        }
        assertNull(
            channel.pipeline()
                .get("scc_gravity:flight_guard"));
        assertNull(GravityLift.rideOf(rider.id));
    }
}
