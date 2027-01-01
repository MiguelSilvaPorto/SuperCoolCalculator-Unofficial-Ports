package io.github.miguelsilvaporto.sccport.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cricketcraft.chisel.api.IFacade;

import cpw.mods.fml.common.Optional;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.parts.ItemWrench;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;

class FacadeWorldTest {

    private BlockCable oldCable;
    private BlockCableCovered oldCovered;
    private BlockCableCovered oldCoveredClear;
    private FacadeItem oldFacade;
    private BlockCable cable;
    private BlockCableCovered covered;
    private FacadeItem facade;
    private int nextId = 41000;

    private static IIcon icon(final String name) {
        return new IIcon() {

            @Override
            public int getIconWidth() {
                return 16;
            }

            @Override
            public int getIconHeight() {
                return 16;
            }

            @Override
            public float getMinU() {
                return 0.0F;
            }

            @Override
            public float getMaxU() {
                return 1.0F;
            }

            @Override
            public float getInterpolatedU(double value) {
                return (float) value / 16.0F;
            }

            @Override
            public float getMinV() {
                return 0.0F;
            }

            @Override
            public float getMaxV() {
                return 1.0F;
            }

            @Override
            public float getInterpolatedV(double value) {
                return (float) value / 16.0F;
            }

            @Override
            public String getIconName() {
                return name;
            }
        };
    }

    private static final IIcon SINGLE = icon("single");
    private static final IIcon CONNECTED = icon("connected");

    private static final class NeighbourIconBlock extends SecurityTestSupport.TestBlock {

        private final int connectMeta;

        NeighbourIconBlock(int connectMeta) {
            super(Material.rock);
            this.connectMeta = connectMeta;
            withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public IIcon getIcon(int side, int meta) {
            return SINGLE;
        }

        @Override
        public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            int nx = x + direction.offsetX;
            int ny = y + direction.offsetY;
            int nz = z + direction.offsetZ;
            Block neighbour = world.getBlock(nx, ny, nz);
            return neighbour == this && world.getBlockMetadata(nx, ny, nz) == connectMeta ? CONNECTED : SINGLE;
        }

        @Override
        public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
            return world.getBlock(x, y, z) != this;
        }
    }

    private static final class ClearGlassBlock extends SecurityTestSupport.TestBlock {

        ClearGlassBlock() {
            super(Material.glass);
            withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public boolean renderAsNormalBlock() {
            return false;
        }

        @Override
        public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            Block neighbour = world.getBlock(x, y, z);
            if (neighbour == this) {
                int here = world.getBlockMetadata(x, y, z);
                int self = world.getBlockMetadata(x - direction.offsetX, y - direction.offsetY, z - direction.offsetZ);
                if (here == self) {
                    return false;
                }
            }
            return !neighbour.isOpaqueCube();
        }
    }

    private static final class PlainIconBlock extends SecurityTestSupport.TestBlock {

        PlainIconBlock() {
            super(Material.rock);
            withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public IIcon getIcon(int side, int meta) {
            return SINGLE;
        }

        @Override
        public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
            return CONNECTED;
        }
    }

    @BeforeEach
    void setUp() {
        oldCable = SccPort.cable;
        oldCovered = SccPort.cableCovered;
        oldCoveredClear = SccPort.cableCoveredClear;
        oldFacade = SccPort.facade;
        cable = new BlockCable();
        covered = new BlockCableCovered();
        facade = new FacadeItem();
        SccPort.cable = cable;
        SccPort.cableCovered = covered;
        SccPort.cableCoveredClear = new BlockCableCovered(false, 0);
        SccPort.facade = facade;
        int base = nextId;
        nextId += 20;
        SecurityTestSupport.registerBlock(cable, "scc_facade_world_test:cable_" + base, base);
        SecurityTestSupport.registerBlock(covered, "scc_facade_world_test:covered_" + base, base + 1);
    }

    @AfterEach
    void tearDown() {
        SccPort.cable = oldCable;
        SccPort.cableCovered = oldCovered;
        SccPort.cableCoveredClear = oldCoveredClear;
        SccPort.facade = oldFacade;
    }

    private Block registerFull(String name, Block block) {
        int id = nextId++;
        SecurityTestSupport.registerBlock(block, "scc_facade_world_test:" + name + "_" + id, id);
        return block;
    }

    private FakeWorld worldWithCovered(int x, int y, int z, Block facadeBlock, int facadeMeta) {
        FakeWorld world = FakeWorld.create();
        TileEntityCable tile = new TileEntityCable(true);
        world.put(x, y, z, covered, BlockCable.META_CABLE, tile);
        assertTrue(tile.setFacade(facadeBlock, facadeMeta));
        return world;
    }

    @Test
    void facadeViewShowsFacadeBlockMetadataAndNoTileEntity() {
        NeighbourIconBlock look = (NeighbourIconBlock) registerFull("view_look", new NeighbourIconBlock(4));
        FakeWorld world = worldWithCovered(0, 64, 0, look, 4);
        world.light.put(Long.valueOf(SecurityTestSupport.key(0, 65, 0)), Integer.valueOf(7 << 20));
        IBlockAccess view = FacadeBlockAccess.of(world);
        assertNotSame(view, FacadeBlockAccess.of(world), "each lookup gets its own view");
        assertTrue(view.getBlock(0, 64, 0) == look);
        assertEquals(4, view.getBlockMetadata(0, 64, 0));
        assertTrue(view.getTileEntity(0, 64, 0) == null, "covered cables expose no cable tile entity");
        assertFalse(view.isAirBlock(0, 64, 0));
        assertEquals(7, (view.getLightBrightnessForSkyBlocks(0, 65, 0, 0) >> 20) & 0xF);
        assertTrue(view.getBlock(15, 64, 15) == world.air);
        world.put(16, 64, 15, covered, BlockCable.META_CABLE, new TileEntityCable(true));
        assertTrue(view.getBlock(16, 64, 15) == covered);
        assertTrue(FacadeBlockAccess.cableAt(FacadeBlockAccess.of(world), 0, 64, 0) != null);
    }

    @Test
    void facadeIconsComeFromTheWrappedNeighbourView() {
        NeighbourIconBlock look = (NeighbourIconBlock) registerFull("neighbour_icon", new NeighbourIconBlock(2));
        FakeWorld world = worldWithCovered(0, 64, 0, look, 2);

        assertTrue(covered.getIcon(world, 0, 64, 0, 5) == SINGLE, "no neighbour must show the single icon");

        world.put(1, 64, 0, look, 2);
        assertTrue(
            covered.getIcon(world, 0, 64, 0, 5) == CONNECTED,
            "a facade beside the real block must see that block");

        FakeWorld second = FakeWorld.create();
        TileEntityCable tile = new TileEntityCable(true);
        assertTrue(tile.setFacade(look, 2));
        second.put(0, 64, 0, covered, BlockCable.META_CABLE, tile);
        second.put(1, 64, 0, covered, BlockCable.META_CABLE, new TileEntityCable(true));
        TileEntityCable neighbour = (TileEntityCable) second.getTileEntity(1, 64, 0);
        assertTrue(neighbour.setFacade(look, 2));
        assertTrue(
            covered.getIcon(second, 0, 64, 0, 5) == CONNECTED,
            "a facade beside a facade of the same block must connect");
    }

    @Test
    void shouldSideBeRenderedUsesTheSameFacadeView() {
        NeighbourIconBlock look = (NeighbourIconBlock) registerFull("render_side", new NeighbourIconBlock(2));
        FakeWorld world = worldWithCovered(0, 64, 0, look, 2);
        assertTrue(covered.shouldSideBeRendered(world, 1, 64, 0, 5));

        world.put(1, 64, 0, look, 2);
        assertFalse(
            covered.shouldSideBeRendered(world, 1, 64, 0, 5),
            "the facade block must see the real neighbour through the view");
    }

    @Test
    void optionalChiselFacadeInterfaceOffersTheFacadeFromBothCableBlocks() {
        Optional.Interface optional = BlockCable.class.getAnnotation(Optional.Interface.class);
        assertNotNull(optional, "the Chisel interface must be optional so the mod starts without Chisel");
        assertEquals("com.cricketcraft.chisel.api.IFacade", optional.iface());
        assertEquals("chisel", optional.modid());
        assertTrue(cable instanceof IFacade, "BlockCable must offer Chisel's optional IFacade");
        assertTrue(covered instanceof IFacade, "covered cable must offer the same optional IFacade");
        NeighbourIconBlock look = (NeighbourIconBlock) registerFull("ifacade_look", new NeighbourIconBlock(0));
        FakeWorld world = worldWithCovered(0, 64, 0, look, 3);
        FakeWorld plain = FakeWorld.create();
        TileEntityCable plainTile = new TileEntityCable(true);
        plain.put(0, 64, 0, cable, BlockCable.META_CABLE, plainTile);

        IFacade plainFacade = (IFacade) cable;
        assertTrue(plainFacade.getFacade(plain, 0, 64, 0, 1) == cable);
        assertEquals(BlockCable.META_CABLE, plainFacade.getFacadeMetadata(plain, 0, 64, 0, 1));

        IFacade facade = (IFacade) covered;
        assertTrue(facade.getFacade(world, 0, 64, 0, 1) == look);
        assertEquals(3, facade.getFacadeMetadata(world, 0, 64, 0, 1));
    }

    @Test
    void facadeBrightnessIsChosenFromTheBlockInFrontOfEachSide() throws Exception {
        PlainIconBlock look = (PlainIconBlock) registerFull("brightness", new PlainIconBlock());
        FakeWorld world = worldWithCovered(0, 64, 0, look, 0);
        world.light.put(Long.valueOf(SecurityTestSupport.key(0, 64, 0)), Integer.valueOf(0));
        int[][] sky = { { 0, 63, 0, 1 }, { 0, 65, 0, 15 }, { 0, 64, -1, 2 }, { 0, 64, 1, 3 }, { -1, 64, 0, 4 },
            { 1, 64, 0, 5 } };
        for (int[] entry : sky) {
            world.light.put(
                Long.valueOf(SecurityTestSupport.key(entry[0], entry[1], entry[2])),
                Integer.valueOf(entry[3] << 20));
        }

        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        try {
            RenderBlocks renderer = new RenderBlocks(world);
            CableRenderer cableRenderer = new CableRenderer(0);
            cableRenderer.renderWorldBlock(world, 0, 64, 0, covered, 0, renderer);
            int[] raw = rawBuffer(tessellator);
            int vertices = vertexCount(tessellator);
            assertTrue(vertices >= 24, "the facade must draw its faces, got " + vertices + " vertices");
            int[] faceSky = new int[6];
            for (int i = 0; i + 3 < vertices; i += 4) {
                boolean minX = true;
                boolean maxX = true;
                boolean minY = true;
                boolean maxY = true;
                boolean minZ = true;
                boolean maxZ = true;
                for (int vertex = 0; vertex < 4; vertex++) {
                    int base = (i + vertex) * 8;
                    float x = Float.intBitsToFloat(raw[base]);
                    float y = Float.intBitsToFloat(raw[base + 1]);
                    float z = Float.intBitsToFloat(raw[base + 2]);
                    minX &= x == 0.0F;
                    maxX &= x == 1.0F;
                    minY &= y == 64.0F;
                    maxY &= y == 65.0F;
                    minZ &= z == 0.0F;
                    maxZ &= z == 1.0F;
                }
                int face;
                if (minY) {
                    face = 0;
                } else if (maxY) {
                    face = 1;
                } else if (minZ) {
                    face = 2;
                } else if (maxZ) {
                    face = 3;
                } else if (minX) {
                    face = 4;
                } else if (maxX) {
                    face = 5;
                } else {
                    continue;
                }
                faceSky[face] = (raw[i * 8 + 7] >> 20) & 0xF;
            }
            for (int side = 0; side < 6; side++) {
                assertEquals(sky[side][3], faceSky[side], "face " + side + " must use its own neighbour light");
            }
        } finally {
            resetTessellator(tessellator);
        }
    }

    @SuppressWarnings("unchecked")
    private static int[] rawBuffer(Tessellator tessellator) throws Exception {
        Field field = Tessellator.class.getDeclaredField("rawBuffer");
        field.setAccessible(true);
        return (int[]) field.get(tessellator);
    }

    private static int vertexCount(Tessellator tessellator) throws Exception {
        Field field = Tessellator.class.getDeclaredField("vertexCount");
        field.setAccessible(true);
        return field.getInt(tessellator);
    }

    private static void resetTessellator(Tessellator tessellator) throws Exception {
        Field field = Tessellator.class.getDeclaredField("isDrawing");
        field.setAccessible(true);
        field.setBoolean(tessellator, false);
    }

    @Test
    void glassFacadeIsClearAndOpaqueFacadeIsSolidForNeighbours() {
        NeighbourIconBlock stone = (NeighbourIconBlock) registerFull("stone_look", new NeighbourIconBlock(0));
        Block solid = new SecurityTestSupport.TestBlock(Material.rock).withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);

        FakeWorld opaqueWorld = worldWithCovered(0, 64, 0, stone, 0);
        assertTrue(BlockCable.applyCovered(opaqueWorld, 0, 64, 0, true));
        Block opaqueCovered = opaqueWorld.getBlock(0, 64, 0);
        assertEquals(15, opaqueCovered.getLightOpacity());
        assertEquals(15, opaqueCovered.getLightOpacity(opaqueWorld, 0, 64, 0));
        assertTrue(opaqueCovered.isOpaqueCube());
        assertTrue(opaqueCovered.isSideSolid(opaqueWorld, 0, 64, 0, ForgeDirection.UP));
        assertEquals(0.2F, opaqueCovered.getAmbientOcclusionLightValue(), 0.0001F);
        assertFalse(
            solid.shouldSideBeRendered(opaqueWorld, 0, 64, 0, 1),
            "a real block face behind an opaque facade is hidden");
        assertEquals(0, cable.getLightOpacity());

        ClearGlassBlock glass = (ClearGlassBlock) registerFull("clear_glass", new ClearGlassBlock());
        FakeWorld glassWorld = worldWithCovered(0, 64, 0, glass, 0);
        assertTrue(BlockCable.applyCovered(glassWorld, 0, 64, 0, true));
        Block glassCovered = glassWorld.getBlock(0, 64, 0);
        assertNotSame(opaqueCovered, glassCovered, "glass needs a clear covered block, not the opaque one");
        assertFalse(glassCovered.isOpaqueCube());
        assertEquals(0, glassCovered.getLightOpacity());
        assertEquals(0, glassCovered.getLightOpacity(glassWorld, 0, 64, 0));
        assertTrue(glassCovered.isSideSolid(glassWorld, 0, 64, 0, ForgeDirection.UP));
        assertEquals(1.0F, glassCovered.getAmbientOcclusionLightValue(), 0.0001F);
        assertTrue(
            solid.shouldSideBeRendered(glassWorld, 0, 64, 0, 1),
            "a real block face behind glass is not left out");
        assertTrue(glassCovered.shouldSideBeRendered(glassWorld, 1, 64, 0, 5));

        TileEntityCable neighbourTile = new TileEntityCable(true);
        glassWorld.put(1, 64, 0, covered, BlockCable.META_CABLE, neighbourTile);
        assertTrue(neighbourTile.setFacade(glass, 0));
        assertTrue(BlockCable.applyCovered(glassWorld, 1, 64, 0, true));
        Block secondGlass = glassWorld.getBlock(1, 64, 0);
        assertFalse(glassCovered.shouldSideBeRendered(glassWorld, 1, 64, 0, 5));
        assertFalse(secondGlass.shouldSideBeRendered(glassWorld, 0, 64, 0, 4));
    }

    @Test
    void snowAndTorchesCanSitOnACoveredCable() {
        NeighbourIconBlock stone = (NeighbourIconBlock) registerFull("snow_look", new NeighbourIconBlock(0));
        FakeWorld world = worldWithCovered(0, 64, 0, stone, 0);
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        assertTrue(world.isSideSolid(0, 64, 0, ForgeDirection.UP, false));
        assertTrue(snowCanSitOnTop(world, 0, 64, 0));
        assertTrue(torchCanSitOnTop(world, 0, 64, 0));

        ClearGlassBlock glass = (ClearGlassBlock) registerFull("snow_glass", new ClearGlassBlock());
        FakeWorld glassWorld = worldWithCovered(0, 64, 0, glass, 0);
        assertTrue(BlockCable.applyCovered(glassWorld, 0, 64, 0, true));
        assertTrue(glassWorld.isSideSolid(0, 64, 0, ForgeDirection.UP, false));
        assertTrue(torchCanSitOnTop(glassWorld, 0, 64, 0));
    }

    @Test
    void applyingRemovingAndChangingFacadesRefreshesLightAndNeighbours() {
        NeighbourIconBlock stone = (NeighbourIconBlock) registerFull("refresh_stone", new NeighbourIconBlock(0));
        FakeWorld world = FakeWorld.create();
        TileEntityCable tile = new TileEntityCable(true);
        world.put(0, 64, 0, cable, BlockCable.META_CABLE, tile);
        assertTrue(tile.setFacade(stone, 0));
        world.lightChecks.clear();
        world.renderUpdates.clear();
        world.blockUpdates.clear();

        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        assertTrue(world.lightChecks.contains(Long.valueOf(SecurityTestSupport.key(0, 64, 0))));
        assertTrue(hasRange(world.renderUpdates, -1, 63, -1, 1, 65, 1));
        assertTrue(world.blockUpdates.contains(Long.valueOf(SecurityTestSupport.key(0, 64, 0))));

        world.lightChecks.clear();
        world.renderUpdates.clear();
        world.blockUpdates.clear();
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, false));
        assertTrue(world.lightChecks.contains(Long.valueOf(SecurityTestSupport.key(0, 64, 0))));
        assertTrue(hasRange(world.renderUpdates, -1, 63, -1, 1, 65, 1));

        // Changing the facade on an already covered cable swaps the block variant and redraws the neighbours.
        assertTrue(tile.setFacade(stone, 0));
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        world.lightChecks.clear();
        world.renderUpdates.clear();
        world.blockUpdates.clear();
        ClearGlassBlock glass = (ClearGlassBlock) registerFull("refresh_glass", new ClearGlassBlock());
        assertTrue(tile.setFacade(glass, 0));
        assertFalse(
            world.getBlock(0, 64, 0)
                .isOpaqueCube(),
            "changing to glass must swap to the clear block");
        assertTrue(world.lightChecks.contains(Long.valueOf(SecurityTestSupport.key(0, 64, 0))));
        assertTrue(world.blockUpdates.contains(Long.valueOf(SecurityTestSupport.key(0, 64, 0))));
        assertTrue(hasRange(world.renderUpdates, -1, 63, -1, 1, 65, 1));

        // The client packet recalculates light too and marks the three by three area dirty.
        FakeWorld client = FakeWorld.create();
        client.isRemote = true;
        TileEntityCable clientTile = new TileEntityCable(true);
        client.put(0, 64, 0, covered, BlockCable.META_CABLE, clientTile);
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeState(tag);
        client.lightChecks.clear();
        client.renderUpdates.clear();
        clientTile.onDataPacket(null, new S35PacketUpdateTileEntity(0, 64, 0, 1, tag));
        assertTrue(client.lightChecks.contains(Long.valueOf(SecurityTestSupport.key(0, 64, 0))));
        assertTrue(hasRange(client.renderUpdates, -1, 63, -1, 1, 65, 1));
    }

    @Test
    void wrenchClickRulesMatchTheOriginalForAFacade() {
        NeighbourIconBlock stone = (NeighbourIconBlock) registerFull("wrench_stone", new NeighbourIconBlock(0));
        FakeWorld world = worldWithCovered(0, 64, 0, stone, 0);
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        TileEntityCable tile = (TileEntityCable) world.getTileEntity(0, 64, 0);
        ItemWrench wrench = new ItemWrench();
        FakePlayer player = FakePlayer.create(world, "Builder", "00000000-0000-0000-0000-000000000021", false);
        ItemStack tool = new ItemStack(wrench);
        player.inventory.mainInventory[0] = tool;
        player.inventory.currentItem = 0;

        player.setSneaking(false);
        assertTrue(
            wrench.onItemUseFirst(tool, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F),
            "plain wrench use is consumed with the cannot-turn answer");
        assertTrue(tile.hasFacade(), "right-click without sneaking must not take the facade off");
        assertTrue(world.getBlock(0, 64, 0) instanceof BlockCableCovered);
        assertTrue(player.actionBars.contains("scc.msg.wrench.noturn"));
        assertEquals(0, countFacades(player));

        player.actionBars.clear();
        player.setSneaking(true);
        assertTrue(wrench.onItemUseFirst(tool, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(tile.hasFacade(), "shift-right-click takes the facade off");
        assertTrue(world.getBlock(0, 64, 0) instanceof BlockCable);
        assertFalse(world.getBlock(0, 64, 0) instanceof BlockCableCovered);
        assertNotNull(world.getTileEntity(0, 64, 0), "the cable tile stays");
        assertTrue(player.actionBars.contains("scc.msg.wrench.facade"));
        assertEquals(1, countFacades(player), "the facade comes back exactly once");
        assertTrue(player.messages.isEmpty());
    }

    private static boolean snowCanSitOnTop(FakeWorld world, int x, int y, int z) {
        Block below = world.getBlock(x, y, z);
        return below.isOpaqueCube() && below.getMaterial()
            .blocksMovement();
    }

    private static boolean torchCanSitOnTop(FakeWorld world, int x, int y, int z) {
        return world.isSideSolid(x, y, z, ForgeDirection.UP, true);
    }

    private static int countFacades(FakePlayer player) {
        int count = 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof FacadeItem) {
                count += stack.stackSize;
            }
        }
        for (ItemStack stack : player.dropped) {
            if (stack != null && stack.getItem() instanceof FacadeItem) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static boolean hasRange(List<int[]> ranges, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int[] range : ranges) {
            if (range[0] <= x1 && range[1] <= y1
                && range[2] <= z1
                && range[3] >= x2
                && range[4] >= y2
                && range[5] >= z2) {
                return true;
            }
        }
        return false;
    }
}
