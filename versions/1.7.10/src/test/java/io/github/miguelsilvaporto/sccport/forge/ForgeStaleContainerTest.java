package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

/** Replacing a machine block must not leave an old window writing into its detached tile. */
class ForgeStaleContainerTest {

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

    private static EntityPlayerMP playerAt(World world) {
        EntityPlayerMP player;
        try {
            player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
        player.worldObj = world;
        player.posX = 0.5D;
        player.posY = 64.5D;
        player.posZ = 0.5D;
        return player;
    }

    @Test
    void replacingTheTileClosesTheOldContainer() {
        Block oldAnvil = ForgeBlocks.STAR_ANVIL;
        Block oldForge = ForgeBlocks.STAR_FORGE;
        ForgeBlocks.STAR_ANVIL = new BlockStarAnvil();
        ForgeBlocks.STAR_FORGE = new BlockStarForge();
        try {
            StubWorld world = StubWorld.create();
            EntityPlayerMP player = playerAt(world);

            TileEntityStarAnvil anvil = new TileEntityStarAnvil();
            anvil.xCoord = 0;
            anvil.yCoord = 64;
            anvil.zCoord = 0;
            world.block = ForgeBlocks.STAR_ANVIL;
            world.tile = anvil;
            ContainerStarAnvil anvilContainer = new ContainerStarAnvil(
                new InventoryPlayer(null),
                anvil,
                world,
                0,
                64,
                0);
            assertTrue(anvilContainer.canInteractWith(player));
            world.tile = new TileEntityStarAnvil();
            assertFalse(
                anvilContainer.canInteractWith(player),
                "old anvil window must close when its tile is replaced");

            TileEntityStarForge forge = new TileEntityStarForge();
            forge.xCoord = 0;
            forge.yCoord = 64;
            forge.zCoord = 0;
            forge.setWorldObj(world);
            world.block = ForgeBlocks.STAR_FORGE;
            world.tile = forge;
            ContainerStarForge forgeContainer = new ContainerStarForge(
                new InventoryPlayer(null),
                forge,
                world,
                0,
                64,
                0);
            assertTrue(forgeContainer.canInteractWith(player));
            assertTrue(forge.isUseableByPlayer(player));
            world.tile = new TileEntityStarForge();
            assertFalse(
                forgeContainer.canInteractWith(player),
                "old forge window must close when its tile is replaced");
            assertFalse(forge.isUseableByPlayer(player), "detached forge tile is no longer usable");
        } finally {
            ForgeBlocks.STAR_ANVIL = oldAnvil;
            ForgeBlocks.STAR_FORGE = oldForge;
        }
    }

    private static final class CountingAnvil extends TileEntityStarAnvil {

        int dirty;

        @Override
        public void markDirty() {
            dirty++;
            super.markDirty();
        }
    }

    private static final class CountingForge extends TileEntityStarForge {

        int dirty;

        @Override
        public void markDirty() {
            dirty++;
            super.markDirty();
        }
    }

    @Test
    void removingAStackOnCloseMarksTheTileForSaving() {
        Item item = new Item();
        CountingAnvil anvil = new CountingAnvil();
        anvil.setInventorySlotContents(0, new ItemStack(item, 1, 0));
        anvil.dirty = 0;
        assertNotNull(anvil.getStackInSlotOnClosing(0));
        assertTrue(anvil.dirty > 0, "closing-removal must mark the anvil dirty");

        CountingForge forge = new CountingForge();
        forge.setInventorySlotContents(0, new ItemStack(item, 1, 0));
        forge.dirty = 0;
        assertNotNull(forge.getStackInSlotOnClosing(0));
        assertTrue(forge.dirty > 0, "closing-removal must mark the forge dirty");
    }
}
