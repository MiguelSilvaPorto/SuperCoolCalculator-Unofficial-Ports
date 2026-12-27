package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import sun.misc.Unsafe;

/** Offline players must not use a stale terminal window after logout. */
class OrderOfflineValidationTest {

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
            return new TileEntityStorageTerminal();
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

    @Test
    void offlinePlayerWithStaleTerminalWindowIsRejected() throws Exception {
        StubWorld world = StubWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.posX = 0.5D;
        player.posY = 64.5D;
        player.posZ = 0.5D;
        player.inventory = new InventoryPlayer(null);

        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        player.openContainer = container;

        NetHandlerPlayServer net = (NetHandlerPlayServer) UNSAFE.allocateInstance(NetHandlerPlayServer.class);
        player.playerNetServerHandler = net;
        assertSame(container, OrderValidation.openTerminal(player, 0, 64, 0));

        player.playerNetServerHandler = null;
        assertNull(
            OrderValidation.openTerminal(player, 0, 64, 0),
            "a player who logged out must not pass terminal validation");
    }
}
