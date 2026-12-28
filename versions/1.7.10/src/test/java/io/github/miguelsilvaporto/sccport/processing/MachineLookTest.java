package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderHost.MachineLook;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import sun.misc.Unsafe;

/** The real host looks for a machine whose calculator is gone: a furnace at 20 64 1, the calculator was at 20 64 0. */
class MachineLookTest {

    private static final int SOUTH = ForgeDirection.SOUTH.ordinal();
    private static final int NORTH = ForgeDirection.NORTH.ordinal();

    @Test
    void theHostTellsAStandingMachineFromAnUnloadedAndABrokenOne() throws Exception {
        NetworkCache.clear();
        SmallWorld world = SmallWorld.create();
        TileEntityFurnace furnace = new TileEntityFurnace();
        world.machine = furnace;
        TileEntityProcessingCalculator calculator = new TileEntityProcessingCalculator();
        calculator.setWorldObj(world);
        calculator.xCoord = 20;
        calculator.yCoord = 64;
        calculator.zCoord = 0;
        world.calculator = calculator;
        world.facing = SOUTH;
        String id = calculator.machineInFront()
            .id();

        assertSame(furnace, look(world, id).target.machineIdentity(), "the calculator stands there without a cable");
        world.facing = NORTH;
        assertSame(furnace, look(world, id).target.machineIdentity(), "it was turned away");
        world.calculator = null;
        MachineLook look = look(world, id);
        assertEquals(MachineLook.Place.STANDING, look.place, "it was broken");
        assertSame(furnace, look.target.machineIdentity());
        assertEquals(id, look.target.id());

        assertEquals(MachineLook.Place.GONE, look(world, id + "_other").place, "another machine stands there");
        world.machine = null;
        assertEquals(MachineLook.Place.GONE, look(world, id).place);
        world.loaded = false;
        assertEquals(MachineLook.Place.UNLOADED, look(world, id).place);
        NetworkCache.clear();
    }

    private static MachineLook look(SmallWorld world, String id) {
        return new WorldOrderHost(world, 100, 64, 100).lookForMachine(id, 20, 64, 0, 20, 64, 1);
    }

    private static final class SmallWorld extends World {

        private static final Block AIR = new Block(Material.air) {};
        private static final Block STONE = new Block(Material.rock) {};

        TileEntity machine;
        TileEntity calculator;
        int facing;
        boolean loaded;

        private SmallWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static SmallWorld create() throws Exception {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            SmallWorld world = (SmallWorld) ((Unsafe) field.get(null)).allocateInstance(SmallWorld.class);
            world.loaded = true;
            return world;
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return loaded || x > 32;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return x != 20 ? null : z == 1 ? machine : z == 0 ? calculator : null;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return getTileEntity(x, y, z) == null ? AIR : STONE;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return facing;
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
}
