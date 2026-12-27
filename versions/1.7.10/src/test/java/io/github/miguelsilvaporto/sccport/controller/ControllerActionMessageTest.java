package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import sun.misc.Unsafe;

/** Crafted controller actions must be checked for reach before touching a world position. */
class ControllerActionMessageTest {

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

    /** World that records whether its chunk/tile lookup was touched. */
    private static final class RecordingWorld extends World {

        boolean loaded = true;
        boolean tileEntityAsked;

        private RecordingWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static RecordingWorld create() {
            try {
                return (RecordingWorld) UNSAFE.allocateInstance(RecordingWorld.class);
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return loaded;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            tileEntityAsked = true;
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

    private static EntityPlayerMP playerAt(World world, double x, double y, double z) throws Exception {
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.posX = x;
        player.posY = y;
        player.posZ = z;
        return player;
    }

    private static MessageContext context(EntityPlayerMP player) throws Exception {
        NetHandlerPlayServer net = (NetHandlerPlayServer) UNSAFE.allocateInstance(NetHandlerPlayServer.class);
        net.playerEntity = player;
        Constructor<MessageContext> ctor = MessageContext.class.getDeclaredConstructor(
            net.minecraft.network.INetHandler.class,
            Side.class);
        ctor.setAccessible(true);
        return ctor.newInstance(net, Side.SERVER);
    }

    @Test
    void farOrUnloadedActionsNeverAskForATileEntity() throws Exception {
        for (boolean loaded : new boolean[] { false, true }) {
            RecordingWorld world = RecordingWorld.create();
            world.loaded = loaded;
            EntityPlayerMP player = playerAt(world, 100.0D, 64.0D, 100.0D);
            ControllerActionMessage message = new ControllerActionMessage(0, 64, 0, "?red_dwarf");
            new ControllerActionMessage.Handler().onMessage(message, context(player));
            assertFalse(
                world.tileEntityAsked,
                "action at (0,64,0) from (100,64,100), loaded=" + loaded + ", must not call getTileEntity");
        }
    }
}
