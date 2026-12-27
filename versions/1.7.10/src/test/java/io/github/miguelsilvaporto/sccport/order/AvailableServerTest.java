package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import sun.misc.Unsafe;

/** Server side availability state is shared per network and cancelled when stale or unwatched. */
class AvailableServerTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class StubWorld extends World {

        private StubWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static StubWorld create() {
            try {
                return (StubWorld) UNSAFE.allocateInstance(StubWorld.class);
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return true;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return null;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> map(String fieldName) throws Exception {
        Field field = AvailableServer.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    void oneStatePerNetworkThatFinishesWhileTheStockChangesAndEndsWithTheLastWindow() throws Exception {
        AvailableServer.reset();
        try {
            StubWorld world = StubWorld.create();
            EntityPlayerMP first = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            EntityPlayerMP second = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            first.setEntityId(1);
            second.setEntityId(2);
            NetworkView network = (NetworkView) UNSAFE.allocateInstance(NetworkView.class);
            AvailableServer.playerOpenedTerminal(first, world, 1, 2, 3);
            AvailableServer.playerOpenedTerminal(second, world, 4, 5, 6);
            ItemKey key = ItemKey.of(new ItemStack(new Item(), 1));
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            stock.put(key, Long.valueOf(3L));
            AvailableServer.terminalPolled(first, world, 1, 2, 3, network, 1L, stock);
            AvailableServer.terminalPolled(second, world, 4, 5, 6, network, 1L, stock);
            Map<Object, Object> networks = map("NETWORKS");
            assertEquals(1, networks.size(), "two players on one network share one computation state");
            Object state = networks.get(network);
            assertNotNull(state);
            Set<?> sessions = (Set<?>) field(state, "sessions");
            assertEquals(2, sessions.size(), "two players on one network share one state");

            // A pass is under way for the stock of version 1.
            AvailableServer.ComputeToken token = new AvailableServer.ComputeToken();
            setField(state, "runningToken", token);
            setField(state, "dirty", Boolean.FALSE);
            AvailableServer.terminalPolled(first, world, 1, 2, 3, network, 1L, stock);
            assertEquals(Boolean.FALSE, field(state, "dirty"), "nothing changed");
            stock.put(key, Long.valueOf(4L));
            AvailableServer.terminalPolled(first, world, 1, 2, 3, network, 2L, stock);
            assertFalse(token.isCancelled(), "a stock that changes all the time must not stop every pass");
            assertSame(token, field(state, "runningToken"));
            assertEquals(Boolean.TRUE, field(state, "dirty"), "but another pass follows");
            setField(state, "runningToken", null);

            AvailableServer.ComputeToken closeToken = new AvailableServer.ComputeToken();
            setField(state, "runningToken", closeToken);
            AvailableServer.playerClosedTerminal(first, world, 1, 2, 3);
            assertFalse(closeToken.isCancelled(), "another terminal still watches this network");
            assertEquals(1, sessions.size());
            AvailableServer.playerClosedTerminal(second, world, 4, 5, 6);
            assertTrue(closeToken.isCancelled(), "closing the last terminal cancels its pass");
            assertTrue(networks.isEmpty(), "the network state is dropped when nobody watches");
            assertTrue(map("SESSIONS").isEmpty());
        } finally {
            AvailableServer.reset();
        }
    }

}
