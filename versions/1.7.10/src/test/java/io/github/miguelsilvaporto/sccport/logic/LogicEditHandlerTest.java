package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

/** Exercises the server-side editor packet validation without a running server. */
class LogicEditHandlerTest {

    private static final UUID OWNER = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID OTHER = UUID.fromString("66666666-6666-6666-6666-666666666666");
    private static Method receive;
    private static Unsafe unsafe;

    private LogicTestWorld world;
    private TileEntityLogicCalculator tile;
    private EntityPlayerMP owner;
    private EntityPlayerMP other;

    @BeforeAll
    static void init() throws Exception {
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        unsafe = (Unsafe) unsafeField.get(null);
        receive = LogicEditHandler.class.getDeclaredMethod(
            "receive",
            EntityPlayerMP.class,
            int.class,
            int.class,
            int.class,
            int.class,
            int.class,
            int.class,
            int.class,
            String.class);
        receive.setAccessible(true);
    }

    @BeforeEach
    void setUp() {
        LogicEditHandler.resetForTests();
        LogicOrders.shutdown();
        world = LogicTestWorld.create();
        tile = new TileEntityLogicCalculator();
        world.putTile(0, 64, 0, LogicBlocks.block(), 2, tile);
        owner = player(OWNER, world);
        other = player(OTHER, world);
    }

    @AfterEach
    void tearDown() {
        LogicEditHandler.resetForTests();
        LogicOrders.shutdown();
    }

    private static EntityPlayerMP player(UUID id, LogicTestWorld world) {
        EntityPlayerMP player;
        try {
            player = (EntityPlayerMP) unsafe.allocateInstance(EntityPlayerMP.class);
        } catch (InstantiationException e) {
            throw new AssertionError(e);
        }
        player.worldObj = world;
        player.posX = 3.5D;
        player.posY = 64.5D;
        player.posZ = 0.5D;
        try {
            Field unique = net.minecraft.entity.Entity.class.getDeclaredField("entityUniqueID");
            unique.setAccessible(true);
            unique.set(player, id);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return player;
    }

    private static String planWithValue(int value) {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node node = new LogicPlan.Node(1, "const", 0, 0);
        node.params.put("value", Integer.toString(value));
        plan.nodes.add(node);
        return plan.encode();
    }

    private void send(EntityPlayerMP player, int x, int y, int z, int mode, String text, int id) {
        List<LogicEditPayload> chunks = LogicEditPayload.createChunks(x, y, z, mode, text, id);
        for (LogicEditPayload chunk : chunks) {
            try {
                receive.invoke(null, player, x, y, z, mode, id, chunk.part(), chunk.parts(), chunk.data());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    /** Sends the raw packet shape without the client helper's size limit, like a forged client. */
    private void sendRawOversized(EntityPlayerMP player, int x, int y, int z, int mode, String text, int id) {
        byte[] body = LogicPayload.serializeBody(text, "");
        String encoded = java.util.Base64.getEncoder()
            .encodeToString(body);
        int parts = Math.max(1, (encoded.length() + 7999) / 8000);
        if (parts > 64) {
            throw new AssertionError("test body needs too many chunks: " + parts);
        }
        for (int part = 0; part < parts; part++) {
            int start = part * 8000;
            int end = Math.min(encoded.length(), start + 8000);
            try {
                receive.invoke(null, player, x, y, z, mode, id, part, parts, encoded.substring(start, end));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    @Test
    void saveValidatesChunksReachSizeAndThrottlesPerPlayerAndTick() {
        world.time = 100;
        String first = planWithValue(11);
        send(owner, 0, 64, 0, LogicEditPayload.SAVE, first, 1);
        assertEquals(first, tile.planText());
        tile.evaluateForTests(100, true);
        assertEquals(11, tile.valueOf(1));

        // Same tick/time from the same player is throttled.
        String second = planWithValue(22);
        send(owner, 0, 64, 0, LogicEditPayload.SAVE, second, 2);
        assertEquals(first, tile.planText());
        world.time = 104;
        send(owner, 0, 64, 0, LogicEditPayload.SAVE, second, 3);
        assertEquals(first, tile.planText());
        world.time = 105;
        send(owner, 0, 64, 0, LogicEditPayload.SAVE, second, 4);
        assertEquals(second, tile.planText());

        // A different player is throttled independently.
        LogicEditHandler.resetForTests();
        tile.setOwner(null);
        world.time = 200;
        String third = planWithValue(33);
        send(other, 0, 64, 0, LogicEditPayload.SAVE, third, 5);
        assertEquals(third, tile.planText());

        // Tagged chunk headers must match or the partial assembly is dropped.
        LogicEditHandler.resetForTests();
        try {
            receive.invoke(null, owner, 0, 64, 0, LogicEditPayload.SAVE, 77, 0, 2, "AAAA");
            receive.invoke(null, owner, 0, 64, 0, LogicEditPayload.PING, 77, 1, 2, "BBBB");
            receive.invoke(null, owner, 0, 64, 0, LogicEditPayload.SAVE, 77, 0, 2, "AAAA");
            receive.invoke(null, owner, 0, 64, 0, LogicEditPayload.SAVE, 77, 1, 2, "BBBB");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        LogicEditHandler.resetForTests();
        tile.setOwner(null);
        world.time = 300;
        send(owner, 0, 64, 0, LogicEditPayload.SAVE, first, 78);
        assertEquals(first, tile.planText());

        // Out of reach, unloaded position and wrong block are all ignored.
        LogicEditHandler.resetForTests();
        String fourth = planWithValue(44);
        owner.posX = 1000.0D;
        send(owner, 0, 64, 0, LogicEditPayload.SAVE, fourth, 79);
        owner.posX = 3.5D;
        send(owner, 100, 64, 100, LogicEditPayload.SAVE, fourth, 80);
        send(owner, 0, 70, 0, LogicEditPayload.SAVE, fourth, 81);
        assertEquals(first, tile.planText());

        // Oversized text is rejected before apply.
        LogicEditHandler.resetForTests();
        world.time = 310;
        sendRawOversized(owner, 0, 64, 0, LogicEditPayload.SAVE, new String(new char[LogicPlan.MAX_TEXT + 1]), 82);
        assertEquals(first, tile.planText());
        // Invalid plan body returns an error through applyFromEditor and leaves the plan unchanged.
        LogicEditHandler.resetForTests();
        world.time = 320;
        send(owner, 0, 64, 0, LogicEditPayload.SAVE, "garbage plan", 83);
        assertEquals(first, tile.planText());
    }

    @Test
    void permissionsAndWatchLifecycleAreServerChecked() {
        tile.setOwner(OWNER);
        // The owner can PING and be watched, CLOSE removes the viewer.
        send(owner, 0, 64, 0, LogicEditPayload.PING, "", 1);
        assertEquals(Boolean.TRUE, Boolean.valueOf(viewers().containsKey(OWNER)));
        send(owner, 0, 64, 0, LogicEditPayload.CLOSE, "", 2);
        assertFalse(viewers().containsKey(OWNER));

        // Another non-op player cannot edit or watch.
        world.time = 100;
        String denied = planWithValue(55);
        send(other, 0, 64, 0, LogicEditPayload.SAVE, denied, 3);
        assertEquals(LogicPlan.HEADER + "\n", tile.planText());
        send(other, 0, 64, 0, LogicEditPayload.PING, "", 4);
        assertFalse(viewers().containsKey(OTHER));

        // Clearing the owner allows edits again.
        tile.setOwner(null);
        LogicEditHandler.resetForTests();
        world.time = 101;
        send(other, 0, 64, 0, LogicEditPayload.SAVE, denied, 5);
        assertEquals(denied, tile.planText());
        // CLOSE on a missing/unloaded position is harmless.
        send(other, 100, 64, 100, LogicEditPayload.CLOSE, "", 6);
        send(other, 0, 64, 0, 99, "x", 7);
    }

    @Test
    void routeRecipeRequestsValidateLengthReachAndTile() {
        send(owner, 0, 64, 0, LogicEditPayload.ROUTE_RECIPES, new String(new char[257]), 1);
        send(owner, 0, 64, 0, LogicEditPayload.ROUTE_RECIPES, "logic_test:ruby", 2);
        owner.posX = 1000.0D;
        send(owner, 0, 64, 0, LogicEditPayload.ROUTE_RECIPES, "logic_test:ruby", 3);
        owner.posX = 3.5D;
        send(owner, 0, 70, 0, LogicEditPayload.ROUTE_RECIPES, "logic_test:ruby", 4);
        // None of these should create a plan or throw.
        assertEquals(LogicPlan.HEADER + "\n", tile.planText());
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, Long> viewers() {
        try {
            Field field = TileEntityLogicCalculator.class.getDeclaredField("viewers");
            field.setAccessible(true);
            Map<UUID, Long> viewers = (Map<UUID, Long>) field.get(tile);
            assertNotNull(viewers);
            return viewers;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
