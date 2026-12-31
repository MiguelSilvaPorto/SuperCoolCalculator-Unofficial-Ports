package io.github.miguelsilvaporto.sccport.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.TileEntityJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.client.AcceleratorRenderer;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.client.RenderPass;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;

class FacadeRenderPassTest {

    private static final List<Field> ICON_FIELDS = new ArrayList<Field>();
    private static final List<IIcon> SAVED_ICONS = new ArrayList<IIcon>();

    private static void installIcons() {
        ICON_FIELDS.clear();
        SAVED_ICONS.clear();
        try {
            for (Field field : BlockIcons.class.getFields()) {
                if (field.getType() == IIcon.class && java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    ICON_FIELDS.add(field);
                    SAVED_ICONS.add((IIcon) field.get(null));
                    field.set(null, ICON);
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void restoreIcons() {
        try {
            for (int i = 0; i < ICON_FIELDS.size(); i++) {
                ICON_FIELDS.get(i)
                    .set(null, SAVED_ICONS.get(i));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final IIcon ICON = new IIcon() {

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
            return "pass_test";
        }
    };

    private static class FacadeBlock extends SecurityTestSupport.TestBlock {

        private final int pass;
        private final boolean bothPasses;

        FacadeBlock(Material material, int pass, boolean bothPasses) {
            super(material);
            this.pass = pass;
            this.bothPasses = bothPasses;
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
        public int getRenderBlockPass() {
            return pass;
        }

        @Override
        public boolean canRenderInPass(int pass) {
            return bothPasses || pass == this.pass;
        }

        @Override
        public IIcon getIcon(int side, int meta) {
            return ICON;
        }

        @Override
        public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
            return !world.getBlock(x, y, z)
                .isOpaqueCube();
        }
    }

    private static final class ThrowingWorld implements IBlockAccess {

        @Override
        public Block getBlock(int x, int y, int z) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public net.minecraft.tileentity.TileEntity getTileEntity(int x, int y, int z) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public int getLightBrightnessForSkyBlocks(int x, int y, int z, int minBlockLight) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public int isBlockProvidingPowerTo(int x, int y, int z, int directionIn) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public boolean isAirBlock(int x, int y, int z) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public net.minecraft.world.biome.BiomeGenBase getBiomeGenForCoords(int x, int z) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public int getHeight() {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public boolean extendedLevelsInChunkCache() {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }

        @Override
        public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean _default) {
            throw new AssertionError("uncovered cable must not read the world in pass 1");
        }
    }

    private BlockCable oldCable;
    private BlockCableCovered oldCovered;
    private BlockCableCovered oldClear;
    private FacadeItem oldFacade;
    private BlockCable cable;
    private BlockCableCovered covered;
    private BlockCableCovered clear;
    private FacadeBlock pass0;
    private FacadeBlock pass1;
    private FacadeBlock bothPasses;
    private int nextId = 42000;

    @BeforeEach
    void setUp() throws Exception {
        oldCable = SccPort.cable;
        oldCovered = SccPort.cableCovered;
        oldClear = SccPort.cableCoveredClear;
        oldFacade = SccPort.facade;
        cable = new BlockCable();
        covered = new BlockCableCovered();
        clear = new BlockCableCovered(false, 1);
        SccPort.cable = cable;
        SccPort.cableCovered = covered;
        SccPort.cableCoveredClear = clear;
        SccPort.facade = new FacadeItem();
        register(cable, "cable");
        register(covered, "covered");
        register(clear, "clear");
        pass0 = (FacadeBlock) register(new FacadeBlock(Material.glass, 0, false), "pass0");
        pass1 = (FacadeBlock) register(new FacadeBlock(Material.glass, 1, false), "pass1");
        bothPasses = (FacadeBlock) register(new FacadeBlock(Material.glass, 0, true), "both");
        installIcons();
        setForgePass(-1);
    }

    @AfterEach
    void tearDown() throws Exception {
        setForgePass(-1);
        resetTessellator();
        restoreIcons();
        SccPort.cable = oldCable;
        SccPort.cableCovered = oldCovered;
        SccPort.cableCoveredClear = oldClear;
        SccPort.facade = oldFacade;
    }

    private Block register(Block block, String name) {
        int id = nextId++;
        return SecurityTestSupport.registerBlock(block, "scc_pass_test:" + name + "_" + id, id);
    }

    private static void setForgePass(int pass) throws Exception {
        Field field = RenderPass.class.getDeclaredField("forced");
        field.setAccessible(true);
        field.setInt(null, pass);
    }

    private static FakeWorld worldWithFacade(Block facadeBlock, int meta, boolean opaqueVariant) {
        FakeWorld world = FakeWorld.create();
        TileEntityCable tile = new TileEntityCable(true);
        BlockCableCovered variant = opaqueVariant ? SccPort.cableCovered : SccPort.cableCoveredClear;
        world.put(0, 64, 0, variant, BlockCable.META_CABLE, tile);
        assertTrue(tile.setFacade(facadeBlock, meta));
        return world;
    }

    private static int[] render(FakeWorld world, Block block, int pass) throws Exception {
        setForgePass(pass);
        Tessellator tessellator = Tessellator.instance;
        resetTessellator();
        tessellator.startDrawingQuads();
        try {
            RenderBlocks renderer = new RenderBlocks(world);
            boolean drawn = new CableRenderer(0).renderWorldBlock(world, 0, 64, 0, block, 0, renderer);
            int vertices = vertexCount(tessellator);
            assertTrue(drawn || vertices == 0, "renderWorldBlock returned true without drawing");
            return new int[] { drawn ? 1 : 0, vertices };
        } finally {
            resetTessellator();
        }
    }

    private static int[] renderWithThrowingWorld(Block block, int pass) throws Exception {
        setForgePass(pass);
        Tessellator tessellator = Tessellator.instance;
        resetTessellator();
        tessellator.startDrawingQuads();
        try {
            ThrowingWorld world = new ThrowingWorld();
            RenderBlocks renderer = new RenderBlocks(world);
            boolean drawn = new CableRenderer(0).renderWorldBlock(world, 0, 64, 0, block, 0, renderer);
            int vertices = vertexCount(tessellator);
            assertTrue(drawn || vertices == 0, "renderWorldBlock returned true without drawing");
            return new int[] { drawn ? 1 : 0, vertices };
        } finally {
            resetTessellator();
        }
    }

    @Test
    void clearCoveredVariantEnablesPassOneAndOnlyOpaqueIsPassZero() {
        assertEquals(1, clear.getRenderBlockPass());
        assertTrue(clear.canRenderInPass(0));
        assertTrue(clear.canRenderInPass(1));
        assertFalse(clear.canRenderInPass(2));
        assertEquals(0, covered.getRenderBlockPass());
        assertTrue(covered.canRenderInPass(0));
        assertFalse(covered.canRenderInPass(1));
        assertEquals(0, cable.getRenderBlockPass());
    }

    @Test
    void passZeroFacadeDrawsInPassZeroAndPassOneDrawsNothing() throws Exception {
        FakeWorld world = worldWithFacade(pass0, 0, false);
        int[] zero = render(world, clear, 0);
        assertEquals(1, zero[0]);
        assertTrue(zero[1] > 0, "pass 0 glass facade must draw");
        int[] one = render(world, clear, 1);
        assertEquals(0, one[0], "nothing is drawn for a pass 0 facade in pass 1");
        assertEquals(0, one[1]);
    }

    @Test
    void passOneStainedGlassFacadeDrawsOnlyInPassOne() throws Exception {
        FakeWorld world = worldWithFacade(pass1, 0, false);
        int[] zero = render(world, clear, 0);
        assertEquals(0, zero[0], "a pass 1 facade leaves pass 0 empty when there are no plates or panels");
        assertEquals(0, zero[1]);
        int[] one = render(world, clear, 1);
        assertEquals(1, one[0]);
        assertTrue(one[1] >= 24, "the stained glass facade must draw its full cube in pass 1");
    }

    @Test
    void platesAndPanelsDrawOnlyInPassZeroAndTheFacadeUsesItsOwnCanRenderInPass() throws Exception {
        FakeWorld world = worldWithFacade(pass1, 0, false);
        TileEntityCable tile = (TileEntityCable) world.getTileEntity(0, 64, 0);
        tile.addPart(5, new ConnectorState());
        tile.addPanel(2, new TerminalPanelState(false));

        int[] zero = render(world, clear, 0);
        assertEquals(1, zero[0], "plates/panels make pass 0 non-empty for a pass 1 facade");
        assertTrue(zero[1] > 0);
        int[] one = render(world, clear, 1);
        assertEquals(1, one[0]);
        assertTrue(one[1] >= 24, "the facade cube must still draw in pass 1");
        assertTrue(zero[1] <= 48, "pass 0 draws only the small plates/panels, not the facade cube");

        FakeWorld bothWorld = worldWithFacade(bothPasses, 0, false);
        int[] bothZero = render(bothWorld, clear, 0);
        int[] bothOne = render(bothWorld, clear, 1);
        assertEquals(1, bothZero[0]);
        assertEquals(1, bothOne[0]);
        assertTrue(bothOne[1] >= 24, "a facade whose canRenderInPass(1) is true draws in pass 1");
    }

    @Test
    void unstainedPlatesStayInPassZeroWhenTheFacadeDrawsInPassOne() throws Exception {
        FakeWorld world = worldWithFacade(pass1, 0, false);
        TileEntityCable tile = (TileEntityCable) world.getTileEntity(0, 64, 0);
        tile.addPart(5, new ConnectorState());
        setForgePass(0);
        Tessellator tessellator = Tessellator.instance;
        resetTessellator();
        tessellator.startDrawingQuads();
        try {
            assertTrue(new CableRenderer(0).renderWorldBlock(world, 0, 64, 0, clear, 0, new RenderBlocks(world)));
            int vertices = vertexCount(tessellator);
            assertTrue(vertices > 0, "plates must draw in pass 0");
            int[] raw = rawBuffer(tessellator);
            for (int i = 0; i < vertices; i++) {
                float y = Float.intBitsToFloat(raw[i * 8 + 1]);
                assertTrue(y > 64.0F && y < 65.0F, "pass 0 must not draw the full facade cube, vertex y=" + y);
            }
        } finally {
            resetTessellator();
        }
    }

    @Test
    void uncoveredCablesAndConnectorsDoNotPayInPassOne() throws Exception {
        FakeWorld world = FakeWorld.create();
        world.put(0, 64, 0, cable, BlockCable.META_CABLE, new TileEntityCable(true));
        int[] result = render(world, cable, 1);
        assertEquals(0, result[0]);
        assertEquals(0, result[1]);
        int[] throwing = renderWithThrowingWorld(cable, 1);
        assertEquals(0, throwing[0]);
        assertEquals(0, throwing[1]);
        BlockStorageConnector connector = new BlockStorageConnector();
        int[] connectorResult = renderWithThrowingWorld(connector, 1);
        assertEquals(0, connectorResult[0]);
        assertEquals(0, connectorResult[1]);
    }

    private static ISimpleBlockRenderingHandler hostRenderer(Block host) throws Exception {
        if (host instanceof BlockJobAccelerator) {
            return new AcceleratorRenderer(0);
        }
        Class<?> type = Class.forName("io.github.miguelsilvaporto.sccport.wormhole.client.WormholeGateRenderer");
        return (ISimpleBlockRenderingHandler) type.getConstructor(int.class)
            .newInstance(Integer.valueOf(0));
    }

    private static int[] renderHost(FakeWorld world, Block block, int pass) throws Exception {
        setForgePass(pass);
        Tessellator tessellator = Tessellator.instance;
        resetTessellator();
        tessellator.startDrawingQuads();
        try {
            boolean drawn = hostRenderer(block).renderWorldBlock(world, 0, 64, 0, block, 0, new RenderBlocks(world));
            int vertices = vertexCount(tessellator);
            assertTrue(drawn || vertices == 0, "renderWorldBlock returned true without drawing");
            return new int[] { drawn ? 1 : 0, vertices };
        } finally {
            resetTessellator();
        }
    }

    @Test
    void hostFacadesRenderInTheirPassesAndUncoveredHostsDoNotPayInPassOne() throws Exception {
        IIconRegister iconRegister = new IIconRegister() {

            @Override
            public IIcon registerIcon(String name) {
                return ICON;
            }
        };
        for (int kind = 0; kind < 2; kind++) {
            Block host;
            TileEntity tile;
            if (kind == 0) {
                BlockJobAccelerator accelerator = (BlockJobAccelerator) register(new BlockJobAccelerator(), "job_host");
                accelerator.registerBlockIcons(iconRegister);
                host = accelerator;
                tile = new TileEntityJobAccelerator();
            } else {
                BlockWormholeGate gate = (BlockWormholeGate) register(new BlockWormholeGate(), "gate_host");
                gate.registerBlockIcons(iconRegister);
                host = gate;
                tile = new TileEntityWormholeGate();
            }
            assertEquals(1, host.getRenderBlockPass());
            assertTrue(host.canRenderInPass(0));
            assertTrue(host.canRenderInPass(1));
            assertFalse(host.canRenderInPass(2));

            FakeWorld plain = FakeWorld.create();
            plain.put(0, 64, 0, host, 0, tile);
            int[] plainZero = renderHost(plain, host, 0);
            assertEquals(1, plainZero[0], "body draws in pass 0 without a facade");
            assertTrue(plainZero[1] > 0);
            int[] plainOne = renderHost(plain, host, 1);
            assertEquals(0, plainOne[0], "no facade means nothing in pass 1");
            assertEquals(0, plainOne[1]);

            FakeWorld stained = FakeWorld.create();
            TileEntity stainedTile = kind == 0 ? new TileEntityJobAccelerator() : new TileEntityWormholeGate();
            stained.put(0, 64, 0, host, 0, stainedTile);
            assertTrue(((FacadeHost) stainedTile).setFacade(pass1, 0));
            int[] stainedZero = renderHost(stained, host, 0);
            assertEquals(0, stainedZero[0], "pass 1 facade draws nothing in pass 0");
            assertEquals(0, stainedZero[1]);
            int[] stainedOne = renderHost(stained, host, 1);
            assertEquals(1, stainedOne[0]);
            assertTrue(stainedOne[1] >= 24);

            FakeWorld glassWorld = FakeWorld.create();
            TileEntity glassTile = kind == 0 ? new TileEntityJobAccelerator() : new TileEntityWormholeGate();
            glassWorld.put(0, 64, 0, host, 0, glassTile);
            assertTrue(((FacadeHost) glassTile).setFacade(pass0, 0));
            int[] glassZero = renderHost(glassWorld, host, 0);
            assertEquals(1, glassZero[0]);
            assertTrue(glassZero[1] >= 24);
            int[] glassOne = renderHost(glassWorld, host, 1);
            assertEquals(0, glassOne[0]);
            assertEquals(0, glassOne[1]);
        }
    }

    @Test
    void passQueriesArePureAndSafeFromOtherThreads() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<Callable<Boolean>>();
            for (int i = 0; i < 16; i++) {
                tasks.add(new Callable<Boolean>() {

                    @Override
                    public Boolean call() {
                        for (int n = 0; n < 500; n++) {
                            if (clear.getRenderBlockPass() != 1 || !clear.canRenderInPass(0)
                                || !clear.canRenderInPass(1)
                                || clear.canRenderInPass(2)
                                || covered.getRenderBlockPass() != 0
                                || !covered.canRenderInPass(0)
                                || covered.canRenderInPass(1)
                                || pass0.canRenderInPass(1)
                                || !pass0.canRenderInPass(0)
                                || !pass1.canRenderInPass(1)
                                || pass1.canRenderInPass(0)) {
                                return Boolean.FALSE;
                            }
                        }
                        return Boolean.TRUE;
                    }
                });
            }
            for (Future<Boolean> future : pool.invokeAll(tasks)) {
                assertTrue(
                    future.get()
                        .booleanValue());
            }
        } finally {
            pool.shutdownNow();
        }
    }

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

    private static void resetTessellator() throws Exception {
        Field field = Tessellator.class.getDeclaredField("isDrawing");
        field.setAccessible(true);
        field.setBoolean(Tessellator.instance, false);
    }
}
