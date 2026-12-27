package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;
import io.github.miguelsilvaporto.sccport.structure.StructureRequirement;
import sun.misc.Unsafe;

/** The Star Forge server survey uses the same shared structure definition as the ghosts. */
class ForgeStructureSurveyTest {

    private static final class MapWorld extends World {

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

        Map<Long, Block> blocks;
        Map<Long, Integer> metadata;
        Set<Long> unloaded;

        private MapWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static MapWorld create() {
            try {
                MapWorld world = (MapWorld) UNSAFE.allocateInstance(MapWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.unloaded = new HashSet<Long>();
                world.isRemote = false;
                world.rand = new Random(1L);
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }

        void put(int x, int y, int z, Block block) {
            long at = key(x, y, z);
            unloaded.remove(Long.valueOf(at));
            if (block == null) {
                blocks.remove(Long.valueOf(at));
                metadata.remove(Long.valueOf(at));
            } else {
                blocks.put(Long.valueOf(at), block);
                metadata.put(Long.valueOf(at), Integer.valueOf(0));
            }
        }

        void unload(int x, int y, int z) {
            unloaded.add(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return !unloaded.contains(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            Block block = blocks.get(Long.valueOf(key(x, y, z)));
            return block == null ? Blocks.air : block;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            Integer meta = metadata.get(Long.valueOf(key(x, y, z)));
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
            long at = key(x, y, z);
            if (!blocks.containsKey(Long.valueOf(at))) {
                return false;
            }
            metadata.put(Long.valueOf(at), Integer.valueOf(meta));
            return true;
        }

        @Override
        public void markBlockForUpdate(int x, int y, int z) {}

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public void playSoundEffect(double x, double y, double z, String sound, float volume, float pitch) {}

        @Override
        public long getTotalWorldTime() {
            return 0L;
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
    void serverSurveyUsesTheSharedDefinitionForEveryOrientation() {
        for (int orientation = 0; orientation < 4; orientation++) {
            MapWorld world = MapWorld.create();
            java.util.List<StructureRequirement> requirements = StructureKind.STAR_FORGE
                .requirements(0, orientation);
            Block frame = new BlockStarForgeFrame();
            Block pylon = new BlockFocusPylon();
            for (StructureRequirement requirement : requirements) {
                world.put(
                    requirement.dx(),
                    64 + requirement.dy(),
                    requirement.dz(),
                    requirement.kind() == StructurePartKind.STAR_FORGE_FRAME ? frame : pylon);
            }
            TileEntityStarForge tile = new TileEntityStarForge();
            tile.xCoord = 0;
            tile.yCoord = 64;
            tile.zCoord = 0;
            tile.setWorldObj(world);
            tile.survey();
            assertTrue(tile.isFormed(), "orientation " + orientation);
            assertEquals(4, tile.pylonCount());

            StructureRequirement pylonReq = requirements.stream()
                .filter(r -> r.kind() == StructurePartKind.FOCUS_PYLON)
                .findFirst()
                .get();
            world.put(pylonReq.dx(), 64 + pylonReq.dy(), pylonReq.dz(), null);
            tile.survey();
            assertTrue(tile.isFormed(), "pylons are optional for the formed bit");
            assertEquals(3, tile.pylonCount());

            StructureRequirement frameReq = requirements.stream()
                .filter(r -> r.kind() == StructurePartKind.STAR_FORGE_FRAME)
                .findFirst()
                .get();
            world.put(frameReq.dx(), 64 + frameReq.dy(), frameReq.dz(), null);
            tile.survey();
            assertFalse(tile.isFormed(), "one missing frame unforms the forge");
        }

        // Frames alone are enough for formation; a missing frame in an unloaded chunk is absent too.
        MapWorld world = MapWorld.create();
        java.util.List<StructureRequirement> requirements = StructureKind.STAR_FORGE.requirements(0, 0);
        Block frame = new BlockStarForgeFrame();
        for (StructureRequirement requirement : requirements) {
            if (requirement.kind() == StructurePartKind.STAR_FORGE_FRAME) {
                world.put(requirement.dx(), 64, requirement.dz(), frame);
            }
        }
        TileEntityStarForge tile = new TileEntityStarForge();
        tile.xCoord = 0;
        tile.yCoord = 64;
        tile.zCoord = 0;
        tile.setWorldObj(world);
        tile.survey();
        assertTrue(tile.isFormed());
        assertEquals(0, tile.pylonCount());
        StructureRequirement anyFrame = requirements.stream()
            .filter(r -> r.kind() == StructurePartKind.STAR_FORGE_FRAME)
            .findFirst()
            .get();
        world.unload(anyFrame.dx(), 64, anyFrame.dz());
        tile.survey();
        assertFalse(tile.isFormed());
    }
}
