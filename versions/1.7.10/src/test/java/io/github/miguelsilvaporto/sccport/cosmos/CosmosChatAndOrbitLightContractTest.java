package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.orbit.OrbitLightBlock;
import io.github.miguelsilvaporto.sccport.orbit.OrbitLightSupport;

/** Chat numbers travel as translation arguments; shared Orbit Light keeper contract. */
class CosmosChatAndOrbitLightContractTest {

    @AfterEach
    void reset() {
        Meteors.clear();
        MeteorShowers.clear();
        TileEntityChronoDial.clearLeaders();
        ControllerConfig.get()
            .setMeteorsAvoidClaims(true);
    }

    private static ChatComponentTranslation findTranslation(CosmosTestWorld.TestPlayerMP player, String key) {
        if (player.messages == null) {
            return null;
        }
        for (IChatComponent component : player.messages) {
            if (component instanceof ChatComponentTranslation
                && key.equals(((ChatComponentTranslation) component).getKey())) {
                return (ChatComponentTranslation) component;
            }
        }
        return null;
    }

    @Test
    void meteorCommandImpactAndChronoChatUseTranslationKeysWithRawNumbers() {
        ControllerConfig.get()
            .setMeteorsAvoidClaims(false);
        CosmosTestWorld world = CosmosTestWorld.create();
        for (int x = -10; x <= 20; x++) {
            for (int z = -10; z <= 20; z++) {
                world.putBlock(x, 64, z, net.minecraft.init.Blocks.stone, 0);
            }
        }
        CosmosTestWorld.TestPlayerMP player = world.playerMP("Chat", 10.5D, 65.0D, 10.5D);
        Boolean handled = CosmosCommands.handle(player, new String[] { "meteor", "10", "64", "10" }, true);
        assertEquals(Boolean.TRUE, handled);
        ChatComponentTranslation launched = findTranslation(player, "scc.meteor.command.launched");
        assertNotNull(launched);
        assertEquals(1, launched.getFormatArgs().length);
        assertTrue(launched.getFormatArgs()[0] instanceof ChatComponentTranslation);
        ChatComponentTranslation mode = (ChatComponentTranslation) launched.getFormatArgs()[0];
        assertEquals("scc.meteor.command.mode.impact", mode.getKey());
        assertFalse(world.spawned.isEmpty());
        MeteorEntity meteor = null;
        for (Object spawned : world.spawned) {
            if (spawned instanceof MeteorEntity) {
                meteor = (MeteorEntity) spawned;
            }
        }
        assertNotNull(meteor);
        meteor.onArrive.run();
        ChatComponentTranslation where = findTranslation(player, "scc.meteor.impact.where");
        assertNotNull(where);
        assertEquals(2, where.getFormatArgs().length);
        assertTrue(where.getFormatArgs()[0] instanceof Integer, "distance must be a raw number for the client");
        assertTrue(where.getFormatArgs()[1] instanceof ChatComponentTranslation);
        assertEquals("scc.compass.e", ((ChatComponentTranslation) where.getFormatArgs()[1]).getKey());
        assertNotNull(findTranslation(player, "scc.meteor.impact"));

        // Second dial placement message passes the leader coordinates as raw integers.
        CosmosTestWorld dialWorld = CosmosTestWorld.create();
        dialWorld.setWorldTime(4L * 24000L + 15000L);
        TileEntityChronoDial leader = dialWorld.placeChronoDial(0, 64, 0);
        leader.setOwner(java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"), "Leader");
        leader.setTimeMode(TileEntityChronoDial.TIME_DAY);
        dialWorld.connectDialToChest(0, 64, 0, new ItemStack(ForgeMaterials.CHRONON, 5));
        leader.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, leader.status());
        CosmosTestWorld.TestPlayerMP placer = dialWorld.playerMP("Placer", 10.5D, 65.0D, 10.5D);
        TileEntityChronoDial second = dialWorld.placeChronoDial(10, 64, 0);
        second.setOwner(placer.getUniqueID(), "Placer");
        CosmosContent.CHRONO_DIAL.onBlockPlacedBy(dialWorld, 10, 64, 0, placer, new ItemStack(CosmosContent.CHRONO_DIAL));
        ChatComponentTranslation other = findTranslation(placer, "scc.chrono.other.placed");
        assertNotNull(other);
        Object[] args = other.getFormatArgs();
        assertEquals(4, args.length);
        assertEquals("Leader", args[0]);
        assertEquals(Integer.valueOf(0), args[1]);
        assertEquals(Integer.valueOf(64), args[2]);
        assertEquals(Integer.valueOf(0), args[3]);

        // Report returns a translation component, never a preformatted string.
        IChatComponent report = MeteorShowers.report();
        assertTrue(report instanceof ChatComponentTranslation);
        assertEquals("scc.msg.meteor_shower.off", ((ChatComponentTranslation) report).getKey());
    }

    @Test
    void orbitLightBlockIsSharedThroughKeeperApi() {
        assertEquals(12, OrbitLightBlock.light(0));
        assertEquals(5, OrbitLightBlock.light(5));
        assertEquals(15, OrbitLightBlock.light(15));
        CosmosTestWorld world = CosmosTestWorld.create();
        OrbitLightBlock block = new OrbitLightBlock();
        world.putBlock(4, 65, 6, block, 10);
        assertEquals(10, block.getLightValue(world, 4, 65, 6));
        assertEquals(0, block.quantityDropped(new Random(1L)));
        assertEquals(null, block.getItemDropped(10, new Random(1L), 0));
        assertTrue(block.isReplaceable(world, 4, 65, 6));
        assertEquals(null, block.getCollisionBoundingBoxFromPool(world, 4, 65, 6));

        final int[] calls = { 0 };
        OrbitLightSupport.LightKeeper keeper = new OrbitLightSupport.LightKeeper() {

            @Override
            public boolean lightsHere(World w, int x, int y, int z) {
                calls[0]++;
                return w == world && x == 4 && y == 65 && z == 6;
            }
        };
        OrbitLightSupport.registerKeeper(keeper);
        try {
            assertTrue(OrbitLightSupport.lightsHere(world, 4, 65, 6));
            assertTrue(calls[0] > 0);
            block.updateTick(world, 4, 65, 6, new Random(2L));
            assertSame(block, world.getBlock(4, 65, 6), "a keeper keeps the shared Orbit Light alive");
            assertFalse(world.scheduled.isEmpty(), "living lights reschedule their 20-tick check");
        } finally {
            assertTrue(OrbitLightSupport.unregisterKeeper(keeper));
        }
        assertFalse(OrbitLightSupport.lightsHere(world, 4, 65, 6));
        block.updateTick(world, 4, 65, 6, new Random(3L));
        assertSame(net.minecraft.init.Blocks.air, world.getBlock(4, 65, 6));

        // A throwing keeper is ignored instead of breaking the check.
        OrbitLightSupport.LightKeeper broken = new OrbitLightSupport.LightKeeper() {

            @Override
            public boolean lightsHere(World w, int x, int y, int z) {
                throw new IllegalStateException("broken keeper");
            }
        };
        OrbitLightSupport.registerKeeper(broken);
        try {
            assertFalse(OrbitLightSupport.lightsHere(world, 4, 65, 6));
        } finally {
            OrbitLightSupport.unregisterKeeper(broken);
        }
        assertFalse(OrbitLightSupport.lightsHere(null, 0, 0, 0));
        assertFalse(OrbitLightSupport.unregisterKeeper(null));
        OrbitLightSupport.registerKeeper(null);
    }
}
