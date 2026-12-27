package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.netty.buffer.Unpooled;
import sun.misc.Unsafe;

/** Anvil actions must be validated against the live block and container and handled safely. */
class ForgeActionMessageTest {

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

        Block block;
        TileEntity tile;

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
        public Block getBlock(int x, int y, int z) {
            return block;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tile;
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return true;
        }

        @Override
        public void playSoundEffect(double x, double y, double z, String sound, float volume, float pitch) {}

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

    private static MessageContext context(EntityPlayerMP player) throws Exception {
        NetHandlerPlayServer net = (NetHandlerPlayServer) UNSAFE.allocateInstance(NetHandlerPlayServer.class);
        net.playerEntity = player;
        Constructor<MessageContext> ctor = MessageContext.class
            .getDeclaredConstructor(net.minecraft.network.INetHandler.class, Side.class);
        ctor.setAccessible(true);
        return ctor.newInstance(net, Side.SERVER);
    }

    private static EntityPlayerMP playerAt(World world) throws Exception {
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.posX = 0.5D;
        player.posY = 64.5D;
        player.posZ = 0.5D;
        return player;
    }

    @Test
    void truncatedPacketsDoNotThrow() {
        assertDoesNotThrow(
            () -> new ForgeActionMessage().fromBytes(
                Unpooled.buffer()
                    .writeInt(0)));
    }

    @Test
    void staleAnvilWindowCannotApplyActions() throws Exception {
        Block oldAnvil = ForgeBlocks.STAR_ANVIL;
        ForgeBlocks.STAR_ANVIL = new BlockStarAnvil();
        try {
            StubWorld world = StubWorld.create();
            world.block = ForgeBlocks.STAR_ANVIL;
            world.tile = new TileEntityStarAnvil();

            TileEntityStarAnvil staleTile = new TileEntityStarAnvil();
            ItemStack tool = new ItemStack(new StellarDrillItem(), 1, 0);
            StellarGear.setTier(tool, 1);
            staleTile.setInventorySlotContents(0, tool);
            staleTile.setInventorySlotContents(1, new ItemStack(ForgeMaterials.STAR_CORE_YELLOW_STAR, 1, 0));
            ContainerStarAnvil container = new ContainerStarAnvil(
                new InventoryPlayer(null),
                staleTile,
                world,
                0,
                64,
                0);

            EntityPlayerMP player = playerAt(world);
            player.openContainer = container;
            MessageContext ctx = context(player);
            ForgeActionMessage action = new ForgeActionMessage(0, 64, 0, ContainerStarAnvil.BUTTON_UPGRADE, 0);

            new ForgeActionMessage.Handler().onMessage(action, ctx);
            assertEquals(1, StellarGear.tier(tool), "stale tile must not be upgraded");
            assertEquals(1, staleTile.getStackInSlot(1).stackSize);

            world.tile = staleTile;
            new ForgeActionMessage.Handler().onMessage(action, ctx);
            assertEquals(2, StellarGear.tier(tool), "valid anvil window still upgrades");
            assertEquals(0, staleTile.getStackInSlot(1) == null ? 0 : staleTile.getStackInSlot(1).stackSize);
        } finally {
            ForgeBlocks.STAR_ANVIL = oldAnvil;
        }
    }
}
