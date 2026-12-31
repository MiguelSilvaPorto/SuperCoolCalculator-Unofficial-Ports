package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.Event.Result;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.IEventListener;
import cpw.mods.fml.common.eventhandler.ListenerList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;

/**
 * Magnet pickup through the real EntityItem.onCollideWithPlayer order: the event fires first,
 * the handler changes the entity stack, then vanilla checks the event and adds the remainder
 * to the player inventory. Every case conserves items; everything taken cancels the event.
 */
class MagnetPickupTest {

    private static final Unsafe UNSAFE = unsafe();
    private static final Item LOOT = TerminalTestSupport.registeredItem(64);
    private static final Item FILLER = TerminalTestSupport.registeredItem(64);

    static {
        installHeadlessLoader();
    }

    private static Unsafe unsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** Plain JUnit has no LaunchClassLoader, so Loader cannot be constructed; FML needs its instance. */
    private static void installHeadlessLoader() {
        try {
            Class<?> loader = Class.forName("cpw.mods.fml.common.Loader", true, MagnetPickupTest.class.getClassLoader());
            Field instance = loader.getDeclaredField("instance");
            instance.setAccessible(true);
            if (instance.get(null) == null) {
                instance.set(null, UNSAFE.allocateInstance(loader));
                try {
                    FMLCommonHandler.instance();
                } finally {
                    // FMLCommonHandler keeps its own event bus; leave Loader as the suite found it.
                    instance.set(null, null);
                }
            }
        } catch (Throwable ignored) {
            // Leave FML untouched; tests that need it report the original failure.
        }
    }

    private static void withMagnet(MagnetPickup magnet, Runnable action) throws Exception {
        Field busIdField = EventBus.class.getDeclaredField("busID");
        busIdField.setAccessible(true);
        int busId = busIdField.getInt(MinecraftForge.EVENT_BUS);
        ListenerList listeners = new EntityItemPickupEvent(null, null).getListenerList();
        IEventListener listener = new IEventListener() {

            @Override
            public void invoke(Event event) {
                if (event instanceof EntityItemPickupEvent) {
                    magnet.onPickup((EntityItemPickupEvent) event);
                }
            }
        };
        listeners.register(busId, EventPriority.NORMAL, listener);
        try {
            action.run();
        } finally {
            listeners.unregister(busId, listener);
        }
    }

    private static final class Fixture {

        final FakeWorld world;
        final FakePlayer player;
        final TileEntityChest chest;
        final long initialLoot;

        Fixture(int roomForLoot, boolean fullPlayerInventory) {
            world = FakeWorld.create();
            installProvider(world);
            TileEntityNetworkAntenna antenna = new TileEntityNetworkAntenna();
            world.put(0, 64, 0, new BlockNetworkAntenna(), 0, antenna);
            world.put(
                1,
                64,
                0,
                new BlockStorageConnector(),
                0,
                new TileEntityStorageConnector(ForgeDirection.EAST.ordinal()));
            chest = new TileEntityChest();
            world.put(2, 64, 0, new SecurityTestSupport.TestBlock(Material.iron), 0, chest);
            for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
                chest.setInventorySlotContents(slot, new ItemStack(FILLER, 64, 0));
            }
            int space = Math.min(64, Math.max(0, roomForLoot));
            if (space >= 64) {
                chest.setInventorySlotContents(0, null);
            } else if (space > 0) {
                chest.setInventorySlotContents(0, new ItemStack(LOOT, 64 - space, 0));
            }
            initialLoot = lootInChest();
            player = FakePlayer.create(
                world,
                "Tester",
                UUID.randomUUID()
                    .toString(),
                false);
            ItemStack terminal = new ItemStack(WirelessItems.WIRELESS_TERMINAL, 1, 0);
            WirelessLink.write(terminal, 0, 64, 0, 0);
            new RestockConfig(
                Collections.<RestockConfig.Entry>emptyList(),
                false,
                false,
                false,
                false,
                true,
                false,
                Collections.<String>emptyList()).saveTo(terminal);
            player.inventory.setInventorySlotContents(0, terminal);
            if (fullPlayerInventory) {
                for (int slot = 1; slot < player.inventory.mainInventory.length; slot++) {
                    player.inventory.mainInventory[slot] = new ItemStack(FILLER, 64, 0);
                }
            }
        }

        EntityItem drop(int count) {
            return new EntityItem(world, 0.5D, 65.0D, 0.5D, new ItemStack(LOOT, count, 0));
        }

        private long lootInChest() {
            long total = 0L;
            for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
                ItemStack stack = chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == LOOT) {
                    total += stack.stackSize;
                }
            }
            return total;
        }

        long inNetwork() {
            return lootInChest() - initialLoot;
        }

        long inPlayer() {
            long total = 0L;
            for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
                ItemStack stack = player.inventory.getStackInSlot(slot);
                if (stack != null && stack.getItem() == LOOT) {
                    total += stack.stackSize;
                }
            }
            return total;
        }
    }

    private static void installProvider(FakeWorld world) {
        try {
            WorldProvider provider = new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "MagnetTest";
                }
            };
            provider.setDimension(0);
            Field field = World.class.getDeclaredField("provider");
            field.setAccessible(true);
            UNSAFE.putObject(world, UNSAFE.objectFieldOffset(field), provider);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterEach
    void clearCaches() {
        MagnetPickup.clear();
        NetworkCache.clear();
    }

    @Test
    void entityItemPickupEventIsCancelableInForge1710Sources() {
        assertTrue(
            EntityItemPickupEvent.class.isAnnotationPresent(Cancelable.class),
            "EntityItemPickupEvent is @Cancelable in Forge 1.7.10");
    }

    @Test
    void takingEverythingCancelsTheEventAndLeavesNothingBehind() {
        for (int count : new int[] { 1, 5, 16, 64 }) {
            Fixture fixture = new Fixture(64, false);
            EntityItem item = fixture.drop(count);
            EntityItemPickupEvent event = new EntityItemPickupEvent(fixture.player, item);
            new MagnetPickup().onPickup(event);
            assertTrue(event.isCanceled(), "everything taken must cancel the event, count " + count);
            assertTrue(item.isDead, "entity must be dead after everything is taken");
            assertEquals(0, item.getEntityItem().stackSize, "entity stack must be empty");
            assertEquals(count, fixture.inNetwork(), "network receives the whole stack");
            assertEquals(0, fixture.inPlayer(), "nothing goes to the player inventory");
        }
    }

    @Test
    void partialTakeLeavesTheRemainderForVanillaPickupWithoutLossOrDoubling() {
        for (int count : new int[] { 1, 2, 5, 11, 32 }) {
            for (int room : new int[] { 0, 1, 3, count, count + 5 }) {
                Fixture fixture = new Fixture(room, false);
                EntityItem item = fixture.drop(count);
                EntityItemPickupEvent event = new EntityItemPickupEvent(fixture.player, item);
                new MagnetPickup().onPickup(event);
                int expectedNetwork = Math.min(count, room);
                assertEquals(
                    expectedNetwork == count,
                    event.isCanceled(),
                    "canceled only when the network took everything (count " + count + ", room " + room + ")");
                // The order in EntityItem.onCollideWithPlayer: the event is posted first, then
                // the remaining stack is read and vanilla adds it to the player inventory.
                long network = fixture.inNetwork();
                if (!event.isCanceled()) {
                    ItemStack remaining = item.getEntityItem();
                    if (event.getResult() == Result.ALLOW || remaining.stackSize <= 0
                        || fixture.player.inventory.addItemStackToInventory(remaining)) {
                        if (remaining.stackSize <= 0) {
                            item.setDead();
                        }
                    }
                }
                assertEquals(expectedNetwork, network, "network took what fits");
                assertEquals(count - expectedNetwork, fixture.inPlayer(), "vanilla took the remainder");
                assertEquals(count, fixture.inNetwork() + fixture.inPlayer(), "nothing lost or doubled");
                assertTrue(item.isDead, "the whole stack was picked up");
            }
        }
    }

    @Test
    void realCollideWithPlayerConservesPartialPickupsWhenTheInventoryHasRoom() throws Exception {
        for (int count : new int[] { 1, 2, 5, 11, 32 }) {
            for (int room : new int[] { 0, 1, 3, count, count + 5 }) {
                Fixture fixture = new Fixture(room, false);
                EntityItem item = fixture.drop(count);
                MagnetPickup magnet = new MagnetPickup();
                withMagnet(magnet, new Runnable() {

                    @Override
                    public void run() {
                        item.onCollideWithPlayer(fixture.player);
                    }
                });
                int expectedNetwork = Math.min(count, room);
                assertEquals(expectedNetwork, fixture.inNetwork(), "network took what fits");
                assertEquals(count - expectedNetwork, fixture.inPlayer(), "player took the remainder");
                assertEquals(count, fixture.inNetwork() + fixture.inPlayer(), "nothing lost or doubled");
                assertTrue(item.isDead, "the whole stack was picked up");
            }
        }
    }

    @Test
    void partialPickupWithFullPlayerInventoryStaysOnTheGroundConserved() throws Exception {
        Fixture fixture = new Fixture(5, true);
        EntityItem item = fixture.drop(10);
        MagnetPickup magnet = new MagnetPickup();
        withMagnet(magnet, new Runnable() {

            @Override
            public void run() {
                item.onCollideWithPlayer(fixture.player);
            }
        });
        assertEquals(5, fixture.inNetwork(), "network took its part");
        assertEquals(0, fixture.inPlayer(), "full inventory takes nothing");
        assertFalse(item.isDead, "the remainder stays on the ground");
        assertEquals(5, item.getEntityItem().stackSize, "the remainder stays in the entity");
        assertEquals(10, fixture.inNetwork() + fixture.inPlayer() + item.getEntityItem().stackSize);
        // A second collision must not lose or duplicate it either.
        withMagnet(magnet, new Runnable() {

            @Override
            public void run() {
                item.onCollideWithPlayer(fixture.player);
            }
        });
        assertEquals(10, fixture.inNetwork() + fixture.inPlayer() + item.getEntityItem().stackSize);
        assertEquals(5, fixture.inNetwork(), "no room left in the network either");
        assertEquals(5, item.getEntityItem().stackSize, "five still on the ground");
    }

    /**
     * Mirrors the exact order of EntityItem.onCollideWithPlayer after the event: it reads the
     * entity stack again, so a handler must leave the remainder there and must not cancel.
     */
    @Test
    void manyCountsAndRoomsNeverLoseOrDoubleThroughTheRealCollideOrder() throws Exception {
        for (int count = 1; count <= 64; count += 7) {
            for (int room = 0; room <= count; room += 3) {
                Fixture fixture = new Fixture(room, false);
                EntityItem item = fixture.drop(count);
                MagnetPickup magnet = new MagnetPickup();
                withMagnet(magnet, new Runnable() {

                    @Override
                    public void run() {
                        item.onCollideWithPlayer(fixture.player);
                    }
                });
                assertEquals(
                    count,
                    fixture.inNetwork() + fixture.inPlayer() + (item.isDead ? 0L : item.getEntityItem().stackSize),
                    "conservation for count " + count + " room " + room);
                assertTrue(fixture.inNetwork() <= count);
                assertTrue(fixture.inPlayer() <= count);
                assertTrue(item.isDead, "the player inventory has room for the remainder");
            }
        }
    }
}
