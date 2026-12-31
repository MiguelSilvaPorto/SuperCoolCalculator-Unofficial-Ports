package io.github.miguelsilvaporto.sccport.client;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.CableWiring;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlockAccess;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

/**
 * ISBRH of the Network Cable and Storage Connector. Draws the cable core and arms and the
 * connector plates/necks with the original textures (Super Cool Calculator 1.7.3, MIT, XxRonaldxX;
 * models cable_core, cable_arm, storage_connector and part_neck_3).
 */
public class CableRenderer implements ISimpleBlockRenderingHandler {

    private static final Set<Block> BROKEN = Collections.newSetFromMap(new ConcurrentHashMap<Block, Boolean>());
    private final int renderId;

    public CableRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        int pass = RenderPass.current();
        // A plain cable or connector only exists in pass 0. Do not even touch the world in pass 1.
        if (pass != 0 && !(block instanceof BlockCableCovered)) {
            return false;
        }
        if (block instanceof BlockCableCovered && !block.canRenderInPass(pass)) {
            return false;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            if (block instanceof BlockCable) {
                return renderCableWorld(world, x, y, z, block, renderer, pass);
            }
            if (block instanceof BlockStorageConnector) {
                int facing = BlockStorageConnector.facingAt(world, x, y, z);
                drawModel(x, y, z, PLATE_BOX, PLATE_UV, plateIcons(), facing, true);
                renderConnectorWires(world, x, y, z, facing);
                return true;
            }
            return false;
        } finally {
            renderer.enableAO = savedAO;
        }
    }

    /**
     * The original counts these arms to the outline of a lone connector but draws only the plate, so it seems to hang
     * loose beside its cable; here the wires are drawn.
     */
    private void renderConnectorWires(IBlockAccess world, int x, int y, int z, int facing) {
        int mask = CableWiring.wiresBehind(CableWiring.armMaskForRender(world, x, y, z), facing);
        if (mask == 0) {
            return;
        }
        IIcon[] icons = cableIcons();
        drawModel(x, y, z, CORE_BOX, CORE_UV, icons, 2, true);
        drawModel(x, y, z, NECK_BOX, NECK_UV, icons, facing, true);
        for (int side = 0; side < 6; side++) {
            if ((mask & (1 << side)) != 0) {
                drawModel(x, y, z, ARM_BOX, ARM_UV, icons, side, true);
            }
        }
    }

    /** Sky light is kept in the upper half of the number, block light in the lower one. */
    static int brighter(int a, int b) {
        return Math.max(a & 0xFFFF0000, b & 0xFFFF0000) | Math.max(a & 0xFFFF, b & 0xFFFF);
    }

    private boolean renderCableWorld(IBlockAccess world, int x, int y, int z, Block block, RenderBlocks renderer,
        int pass) {
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        boolean hasFacade = cable != null && cable.hasFacade() && !FacadeXray.hidesFacade();
        Block facade = hasFacade ? cable.facadeBlock() : null;
        if (facade != null && !BROKEN.contains(facade)) {
            if (facadeCanRender(facade, pass)) {
                if (pass == 0) {
                    if (renderFacadeBlock(world, x, y, z, facade, renderer)) {
                        drawFacadeParts(world, x, y, z, block, cable);
                        return true;
                    }
                } else if (pass == 1) {
                    return renderFacadeBlock(world, x, y, z, facade, renderer);
                }
            } else {
                if (pass == 1) {
                    return false;
                }
                // The facade draws in another pass (stained glass is pass 1): in pass 0 only
                // the plates and panels lifted above the facade are drawn.
                return drawFacadeParts(world, x, y, z, block, cable);
            }
        }
        if (pass != 0) {
            return false;
        }
        boolean hasCable = BlockCable.hasCable(world.getBlockMetadata(x, y, z));
        int mask = hasCable ? CableWiring.armMaskForRender(world, x, y, z) : 0;
        if (cable != null && cable.hasFacade()) {
            // Inside the facade it is dark; the cable seen through it takes the light from outside.
            int light = 0;
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                light = brighter(
                    light,
                    block.getMixedBrightnessForBlock(world, x + side.offsetX, y + side.offsetY, z + side.offsetZ));
            }
            Tessellator.instance.setBrightness(light);
        }
        IIcon[] cableIcons = cableIcons();
        boolean drew = false;
        if (hasCable) {
            drawModel(x, y, z, CORE_BOX, CORE_UV, cableIcons, 2, true);
            for (int side = 0; side < 6; side++) {
                if ((mask & (1 << side)) != 0) {
                    drawModel(x, y, z, ARM_BOX, ARM_UV, cableIcons, side, true);
                }
            }
            drew = true;
        }
        if (cable == null) {
            return drew;
        }
        ConnectorState[] parts = cable.parts();
        for (int side = 0; side < 6; side++) {
            if (parts[side] == null) {
                continue;
            }
            drawModel(x, y, z, PLATE_BOX, PLATE_UV, plateIcons(), side, true);
            if (hasCable) {
                drawModel(x, y, z, NECK_BOX, NECK_UV, cableIcons, side, true);
            }
            drew = true;
        }
        TerminalPanelState[] panels = cable.panels();
        for (int side = 0; side < 6; side++) {
            if (panels == null || side >= panels.length || panels[side] == null) {
                continue;
            }
            TerminalPanelState panel = panels[side];
            if (panel.monitor()) {
                drawModel(x, y, z, MONITOR_PLATE_BOX, MONITOR_PLATE_UV, monitorIcons(panel.monitorKind()), side, true);
                if (hasCable) {
                    drawModel(x, y, z, MONITOR_NECK_BOX, MONITOR_NECK_UV, cableIcons, side, true);
                }
            } else if (panel.security()) {
                drawModel(x, y, z, PANEL_PLATE_BOX, PANEL_PLATE_UV, securityPanelIcons(), side, true);
                if (hasCable) {
                    drawModel(x, y, z, PANEL_NECK_BOX, PANEL_NECK_UV, cableIcons, side, true);
                }
            } else {
                drawModel(x, y, z, PANEL_PLATE_BOX, PANEL_PLATE_UV, panelIcons(panel.crafting()), side, true);
                if (hasCable) {
                    drawModel(x, y, z, PANEL_NECK_BOX, PANEL_NECK_UV, cableIcons, side, true);
                }
            }
            drew = true;
        }
        return drew;
    }

    private static boolean facadeCanRender(Block facade, int pass) {
        try {
            return facade.canRenderInPass(pass);
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    /**
     * Draws the facade with the vanilla block renderer so its render type, bounds, colour
     * multiplier, smooth lighting and per-side neighbour light match a real block. The view
     * makes every adjacent covered cable appear as its own facade. Renderer state is
     * local to this call, and the facade block bounds are restored afterwards.
     */
    public static boolean renderFacadeBlock(IBlockAccess world, int x, int y, int z, Block facade,
        RenderBlocks renderer) {
        synchronized (facade) {
            IBlockAccess view = FacadeBlockAccess.of(world);
            IBlockAccess savedAccess = renderer.blockAccess;
            boolean savedAO = renderer.enableAO;
            boolean savedAllFaces = renderer.renderAllFaces;
            boolean savedFlip = renderer.flipTexture;
            boolean savedInside = renderer.renderFromInside;
            boolean savedPartial = renderer.partialRenderBounds;
            boolean savedLock = renderer.lockBlockBounds;
            IIcon savedOverride = renderer.overrideBlockTexture;
            int savedUvEast = renderer.uvRotateEast;
            int savedUvWest = renderer.uvRotateWest;
            int savedUvSouth = renderer.uvRotateSouth;
            int savedUvNorth = renderer.uvRotateNorth;
            int savedUvTop = renderer.uvRotateTop;
            int savedUvBottom = renderer.uvRotateBottom;
            double savedMinX = renderer.renderMinX;
            double savedMinY = renderer.renderMinY;
            double savedMinZ = renderer.renderMinZ;
            double savedMaxX = renderer.renderMaxX;
            double savedMaxY = renderer.renderMaxY;
            double savedMaxZ = renderer.renderMaxZ;
            double minX = facade.getBlockBoundsMinX();
            double minY = facade.getBlockBoundsMinY();
            double minZ = facade.getBlockBoundsMinZ();
            double maxX = facade.getBlockBoundsMaxX();
            double maxY = facade.getBlockBoundsMaxY();
            double maxZ = facade.getBlockBoundsMaxZ();
            try {
                renderer.blockAccess = view;
                renderer.enableAO = false;
                try {
                    facade.setBlockBoundsBasedOnState(view, x, y, z);
                } catch (RuntimeException | LinkageError ignored) {
                    // Keep the recorded full bounds when a broken block cannot compute them.
                }
                double boundMinX = facade.getBlockBoundsMinX();
                double boundMinY = facade.getBlockBoundsMinY();
                double boundMinZ = facade.getBlockBoundsMinZ();
                double boundMaxX = facade.getBlockBoundsMaxX();
                double boundMaxY = facade.getBlockBoundsMaxY();
                double boundMaxZ = facade.getBlockBoundsMaxZ();
                renderer.renderMinX = boundMinX;
                renderer.renderMinY = boundMinY;
                renderer.renderMinZ = boundMinZ;
                renderer.renderMaxX = boundMaxX;
                renderer.renderMaxY = boundMaxY;
                renderer.renderMaxZ = boundMaxZ;
                renderer.lockBlockBounds = true;
                boolean partial = boundMinX > 0.0D || boundMinY > 0.0D
                    || boundMinZ > 0.0D
                    || boundMaxX < 1.0D
                    || boundMaxY < 1.0D
                    || boundMaxZ < 1.0D;
                boolean fancyAO = false;
                try {
                    net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getMinecraft();
                    fancyAO = minecraft != null && minecraft.gameSettings != null
                        && minecraft.gameSettings.ambientOcclusion >= 2;
                } catch (RuntimeException | LinkageError ignored) {
                    // Headless tests have no client settings.
                }
                renderer.partialRenderBounds = fancyAO && partial;
                boolean rendered = renderer.renderBlockByRenderType(facade, x, y, z);
                if (!rendered) {
                    rendered = renderer.renderStandardBlock(facade, x, y, z);
                }
                return rendered;
            } catch (RuntimeException | LinkageError error) {
                BROKEN.add(facade);
                return false;
            } finally {
                facade
                    .setBlockBounds((float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ);
                renderer.blockAccess = savedAccess;
                renderer.enableAO = savedAO;
                renderer.renderAllFaces = savedAllFaces;
                renderer.flipTexture = savedFlip;
                renderer.renderFromInside = savedInside;
                renderer.partialRenderBounds = savedPartial;
                renderer.lockBlockBounds = savedLock;
                renderer.overrideBlockTexture = savedOverride;
                renderer.uvRotateEast = savedUvEast;
                renderer.uvRotateWest = savedUvWest;
                renderer.uvRotateSouth = savedUvSouth;
                renderer.uvRotateNorth = savedUvNorth;
                renderer.uvRotateTop = savedUvTop;
                renderer.uvRotateBottom = savedUvBottom;
                renderer.renderMinX = savedMinX;
                renderer.renderMinY = savedMinY;
                renderer.renderMinZ = savedMinZ;
                renderer.renderMaxX = savedMaxX;
                renderer.renderMaxY = savedMaxY;
                renderer.renderMaxZ = savedMaxZ;
            }
        }
    }

    /** Connectors/panels on a facade are lifted slightly above it, as in the original. */
    private static boolean drawFacadeParts(IBlockAccess world, int x, int y, int z, Block block,
        TileEntityCable cable) {
        float lift = 0.03125F;
        float shrink = 1.0F - 2.0F * 0.009375F;
        boolean drew = false;
        ConnectorState[] parts = cable.parts();
        for (int side = 0; side < 6; side++) {
            if (parts[side] != null) {
                setSideBrightness(world, block, x, y, z, side);
                drawModel(x, y, z, PLATE_BOX, PLATE_UV, plateIcons(), side, true, lift, shrink);
                drew = true;
            }
        }
        TerminalPanelState[] panels = cable.panels();
        for (int side = 0; side < 6; side++) {
            if (panels == null || side >= panels.length || panels[side] == null) {
                continue;
            }
            setSideBrightness(world, block, x, y, z, side);
            TerminalPanelState panel = panels[side];
            if (panel.monitor()) {
                drawModel(
                    x,
                    y,
                    z,
                    MONITOR_PLATE_BOX,
                    MONITOR_PLATE_UV,
                    monitorIcons(panel.monitorKind()),
                    side,
                    true,
                    lift,
                    shrink);
            } else if (panel.security()) {
                drawModel(x, y, z, PANEL_PLATE_BOX, PANEL_PLATE_UV, securityPanelIcons(), side, true, lift, shrink);
            } else {
                drawModel(
                    x,
                    y,
                    z,
                    PANEL_PLATE_BOX,
                    PANEL_PLATE_UV,
                    panelIcons(panel.crafting()),
                    side,
                    true,
                    lift,
                    shrink);
            }
            drew = true;
        }
        return drew;
    }

    private static void setSideBrightness(IBlockAccess world, Block block, int x, int y, int z, int side) {
        ForgeDirection direction = ForgeDirection.getOrientation(side);
        Tessellator.instance.setBrightness(
            block.getMixedBrightnessForBlock(
                world,
                x + direction.offsetX,
                y + direction.offsetY,
                z + direction.offsetZ));
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            if (block instanceof BlockCable) {
                IIcon[] cableIcons = cableIcons();
                drawModel(0.0D, 0.0D, 0.0D, CORE_BOX, CORE_UV, cableIcons, 2, false);
                drawModel(0.0D, 0.0D, 0.0D, ARM_BOX, ARM_UV, cableIcons, 4, false);
                drawModel(0.0D, 0.0D, 0.0D, ARM_BOX, ARM_UV, cableIcons, 5, false);
            } else if (block instanceof BlockStorageConnector) {
                drawModel(0.0D, 0.0D, 0.0D, PLATE_BOX, PLATE_UV, plateIcons(), 2, false);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    // Models of the original, drawn for the north side and turned like its blockstates do. UV per face in texture
    // pixels, order down, up, north, south, west, east; null means no face.
    private static final double[] CORE_BOX = { 6, 6, 6, 10, 10, 10 };
    private static final double[][] CORE_UV = { { 6, 6, 10, 10 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 },
        { 6, 6, 10, 10 }, { 6, 6, 10, 10 } };
    private static final double[] ARM_BOX = { 6, 6, 0, 10, 10, 6 };
    private static final double[][] ARM_UV = { { 0, 4, 4, 10 }, { 0, 4, 4, 10 }, { 6, 6, 10, 10 }, null, { 0, 0, 6, 4 },
        { 0, 0, 6, 4 } };
    private static final double[] PLATE_BOX = { 1, 1, 0, 15, 15, 3 };
    private static final double[][] PLATE_UV = { { 1, 13, 15, 16 }, { 1, 0, 15, 3 }, { 1, 1, 15, 15 }, { 1, 1, 15, 15 },
        { 13, 1, 16, 15 }, { 0, 1, 3, 15 } };
    private static final double[] NECK_BOX = { 6, 6, 3, 10, 10, 6 };
    private static final double[][] NECK_UV = { { 6, 10, 10, 13 }, { 6, 3, 10, 6 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 },
        { 3, 6, 6, 10 }, { 10, 6, 13, 10 } };
    private static final double[] MONITOR_PLATE_BOX = { 0, 0, 0, 16, 16, 3 };
    private static final double[][] MONITOR_PLATE_UV = { { 0, 0, 16, 3 }, { 0, 0, 16, 3 }, { 0, 0, 16, 16 },
        { 0, 0, 16, 16 }, { 13, 0, 16, 16 }, { 0, 0, 3, 16 } };
    private static final double[] MONITOR_NECK_BOX = { 5, 5, 3, 11, 11, 11 };
    private static final double[][] MONITOR_NECK_UV = { { 0, 0, 16, 16 }, { 0, 0, 16, 16 }, { 0, 0, 16, 16 },
        { 0, 0, 16, 16 }, { 0, 0, 16, 16 }, { 0, 0, 16, 16 } };
    private static final double[] PANEL_PLATE_BOX = { 2, 2, 0, 14, 14, 2 };
    private static final double[][] PANEL_PLATE_UV = { { 2, 14, 14, 16 }, { 2, 0, 14, 2 }, { 0, 0, 16, 16 },
        { 0, 0, 16, 16 }, { 0, 2, 2, 14 }, { 14, 2, 16, 14 } };
    private static final double[] PANEL_NECK_BOX = { 6, 6, 2, 10, 10, 6 };
    private static final double[][] PANEL_NECK_UV = { { 6, 10, 10, 14 }, { 6, 2, 10, 6 }, { 6, 6, 10, 10 },
        { 6, 6, 10, 10 }, { 2, 6, 6, 10 }, { 10, 6, 14, 10 } };
    private static final float[] SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

    private static IIcon[] cableIcons() {
        IIcon icon = BlockIcons.cable;
        return new IIcon[] { icon, icon, icon, icon, icon, icon };
    }

    private static IIcon[] plateIcons() {
        return new IIcon[] { BlockIcons.connectorTop, BlockIcons.connectorTop, BlockIcons.connectorFront,
            BlockIcons.connectorBack, BlockIcons.connectorSide, BlockIcons.connectorSide };
    }

    private static IIcon[] securityPanelIcons() {
        return new IIcon[] { BlockIcons.securityTerminalBottom, BlockIcons.securityTerminalTop,
            BlockIcons.securityTerminalFront, BlockIcons.securityTerminalBack, BlockIcons.securityTerminalSideL,
            BlockIcons.securityTerminalSideR };
    }

    private static IIcon[] panelIcons(boolean crafting) {
        if (crafting) {
            return new IIcon[] { BlockIcons.craftingTerminalBottom, BlockIcons.craftingTerminalTop,
                BlockIcons.craftingTerminalFront, BlockIcons.craftingTerminalBack, BlockIcons.craftingTerminalSideL,
                BlockIcons.craftingTerminalSideR };
        }
        return new IIcon[] { BlockIcons.terminalBottom, BlockIcons.terminalTop, BlockIcons.terminalFront,
            BlockIcons.terminalBack, BlockIcons.terminalSideL, BlockIcons.terminalSideR };
    }

    private static volatile IIcon[] storageMonitorIcons;
    private static volatile IIcon[] craftingMonitorIcons;
    private static volatile IIcon[] calculatorMonitorIcons;

    private static IIcon[] monitorIcons(MonitorKind kind) {
        if (kind == MonitorKind.CRAFTING) {
            IIcon[] cached = craftingMonitorIcons;
            if (cached == null || cached[2] != BlockIcons.craftingMonitorFront) {
                cached = new IIcon[] { BlockIcons.craftingMonitorBack, BlockIcons.craftingMonitorTop,
                    BlockIcons.craftingMonitorFront, BlockIcons.craftingMonitorBack, BlockIcons.craftingMonitorSide,
                    BlockIcons.craftingMonitorSide };
                craftingMonitorIcons = cached;
            }
            return cached;
        }
        if (kind == MonitorKind.CALCULATOR) {
            IIcon[] cached = calculatorMonitorIcons;
            if (cached == null || cached[2] != BlockIcons.calculatorMonitorFront) {
                cached = new IIcon[] { BlockIcons.calculatorMonitorBack, BlockIcons.calculatorMonitorTop,
                    BlockIcons.calculatorMonitorFront, BlockIcons.calculatorMonitorBack,
                    BlockIcons.calculatorMonitorSide, BlockIcons.calculatorMonitorSide };
                calculatorMonitorIcons = cached;
            }
            return cached;
        }
        IIcon[] cached = storageMonitorIcons;
        if (cached == null || cached[2] != BlockIcons.storageMonitorFront) {
            cached = new IIcon[] { BlockIcons.storageMonitorBack, BlockIcons.storageMonitorTop,
                BlockIcons.storageMonitorFront, BlockIcons.storageMonitorBack, BlockIcons.storageMonitorSide,
                BlockIcons.storageMonitorSide };
            storageMonitorIcons = cached;
        }
        return cached;
    }

    /** Draws one model box made for the north side, turned to {@code facing}. The tessellator must be drawing. */
    private static void drawModel(double x, double y, double z, double[] box, double[][] uv, IIcon[] icons, int facing,
        boolean shaded) {
        drawModel(x, y, z, box, uv, icons, facing, shaded, 0.0F, 1.0F);
    }

    private static void drawModel(double x, double y, double z, double[] box, double[][] uv, IIcon[] icons, int facing,
        boolean shaded, float lift, float shrink) {
        double x1 = box[0] / 16.0D;
        double y1 = box[1] / 16.0D;
        double z1 = box[2] / 16.0D;
        double x2 = box[3] / 16.0D;
        double y2 = box[4] / 16.0D;
        double z2 = box[5] / 16.0D;
        // Corners of each face as seen from outside: top left, bottom left, bottom right, top right.
        double[][][] faces = { { { x1, y1, z2 }, { x1, y1, z1 }, { x2, y1, z1 }, { x2, y1, z2 } },
            { { x1, y2, z1 }, { x1, y2, z2 }, { x2, y2, z2 }, { x2, y2, z1 } },
            { { x2, y2, z1 }, { x2, y1, z1 }, { x1, y1, z1 }, { x1, y2, z1 } },
            { { x1, y2, z2 }, { x1, y1, z2 }, { x2, y1, z2 }, { x2, y2, z2 } },
            { { x1, y2, z1 }, { x1, y1, z1 }, { x1, y1, z2 }, { x1, y2, z2 } },
            { { x2, y2, z2 }, { x2, y1, z2 }, { x2, y1, z1 }, { x2, y2, z1 } } };
        Tessellator tessellator = Tessellator.instance;
        for (int side = 0; side < 6; side++) {
            if (uv[side] == null || icons[side] == null) {
                continue;
            }
            ForgeDirection normal = turned(ForgeDirection.getOrientation(side), facing);
            tessellator.setNormal(normal.offsetX, normal.offsetY, normal.offsetZ);
            float shade = shaded ? SHADE[normal.ordinal()] : 1.0F;
            tessellator.setColorOpaque_F(shade, shade, shade);
            double[] cornerU = { uv[side][0], uv[side][0], uv[side][2], uv[side][2] };
            double[] cornerV = { uv[side][1], uv[side][3], uv[side][3], uv[side][1] };
            for (int corner = 0; corner < 4; corner++) {
                double[] point = liftShrink(turn(faces[side][corner], facing), facing, lift, shrink);
                tessellator.addVertexWithUV(
                    x + point[0],
                    y + point[1],
                    z + point[2],
                    icons[side].getInterpolatedU(cornerU[corner]),
                    icons[side].getInterpolatedV(cornerV[corner]));
            }
        }
    }

    private static double[] liftShrink(double[] p, int facing, float lift, float shrink) {
        if (lift == 0.0F && shrink == 1.0F) {
            return p;
        }
        ForgeDirection normal = ForgeDirection.getOrientation(facing);
        double x = 0.5D + (p[0] - 0.5D) * (normal.offsetX == 0 ? shrink : 1.0F);
        double y = 0.5D + (p[1] - 0.5D) * (normal.offsetY == 0 ? shrink : 1.0F);
        double z = 0.5D + (p[2] - 0.5D) * (normal.offsetZ == 0 ? shrink : 1.0F);
        return new double[] { x + normal.offsetX * lift, y + normal.offsetY * lift, z + normal.offsetZ * lift };
    }

    private static double[] turn(double[] p, int facing) {
        switch (facing) {
            case 0:
                return new double[] { p[0], p[2], 1.0D - p[1] };
            case 1:
                return new double[] { p[0], 1.0D - p[2], p[1] };
            case 3:
                return new double[] { 1.0D - p[0], p[1], 1.0D - p[2] };
            case 4:
                return new double[] { p[2], p[1], 1.0D - p[0] };
            case 5:
                return new double[] { 1.0D - p[2], p[1], p[0] };
            default:
                return p;
        }
    }

    private static ForgeDirection turned(ForgeDirection direction, int facing) {
        double[] tip = turn(
            new double[] { 0.5D + direction.offsetX * 0.5D, 0.5D + direction.offsetY * 0.5D,
                0.5D + direction.offsetZ * 0.5D },
            facing);
        for (ForgeDirection candidate : ForgeDirection.VALID_DIRECTIONS) {
            if (candidate.offsetX == (int) Math.round(tip[0] * 2.0D - 1.0D)
                && candidate.offsetY == (int) Math.round(tip[1] * 2.0D - 1.0D)
                && candidate.offsetZ == (int) Math.round(tip[2] * 2.0D - 1.0D)) {
                return candidate;
            }
        }
        return direction;
    }
}
