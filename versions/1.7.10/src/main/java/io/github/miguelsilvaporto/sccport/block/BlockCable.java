package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.cricketcraft.chisel.api.IFacade;

import cpw.mods.fml.common.Optional;
import io.github.miguelsilvaporto.sccport.GuiHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlockAccess;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.CraftingDrops;
import io.github.miguelsilvaporto.sccport.terminal.MonitorActions;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

/**
 * Network Cable block. It carries the cable and/or up to six Storage Connector parts in one
 * tile entity, as the original's cable bus does. Code and shapes adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX): CableBlock, CableBusBlock, StorageConnectorBlock,
 * PanelPlacement, SccParts, WallPanel.
 */
@Optional.Interface(iface = "com.cricketcraft.chisel.api.IFacade", modid = "chisel")
public class BlockCable extends SettingsBlockContainer implements IFacade {

    public static final int META_CABLE = 1;

    public BlockCable() {
        super(Material.iron);
        setHardness(1.0F);
        setResistance(3.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("cable");
        setBlockTextureName(SccPort.MODID + ":cable");
    }

    public static boolean hasCable(int metadata) {
        return (metadata & META_CABLE) != 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityCable(hasCable(metadata));
    }

    public static TileEntityCable cableAt(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityCable ? (TileEntityCable) tile : null;
    }

    @Override
    public int getRenderType() {
        return CableRendererIds.cable;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public int getRenderBlockPass() {
        return 0;
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void registerBlockIcons(net.minecraft.client.renderer.texture.IIconRegister register) {
        BlockIcons.register(register);
        blockIcon = BlockIcons.cable;
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        return BlockIcons.cable;
    }

    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        TileEntityCable cable = FacadeBlockAccess.cableAt(world, x, y, z);
        if (cable != null && cable.hasFacade()) {
            Block facade = cable.facadeBlock();
            int meta = cable.facadeMeta();
            try {
                IIcon icon = facade.getIcon(FacadeBlockAccess.of(world), x, y, z, side);
                if (icon != null) {
                    return icon;
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Fall through to the metadata-only icon and then the cable texture.
            }
            try {
                IIcon icon = facade.getIcon(side, meta);
                if (icon != null) {
                    return icon;
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Fall through to the cable texture.
            }
        }
        return BlockIcons.cable;
    }

    @Override
    public Block getFacade(IBlockAccess world, int x, int y, int z, int side) {
        TileEntityCable cable = FacadeBlockAccess.cableAt(world, x, y, z);
        if (cable != null && cable.hasFacade()) {
            return cable.facadeBlock();
        }
        return this;
    }

    @Override
    public int getFacadeMetadata(IBlockAccess world, int x, int y, int z, int side) {
        TileEntityCable cable = FacadeBlockAccess.cableAt(world, x, y, z);
        if (cable != null && cable.hasFacade()) {
            return cable.facadeMeta();
        }
        return world == null ? 0 : world.getBlockMetadata(x, y, z);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        TileEntityCable cable = cableAt(world, x, y, z);
        if (cable != null && world.blockExists(x, y, z)) {
            cable.setHasCable(hasCable(world.getBlockMetadata(x, y, z)));
        }
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborChange(IBlockAccess world, int x, int y, int z, int tileX, int tileY, int tileZ) {
        if (world instanceof World) {
            NetworkCache.noticeChanged((World) world, x, y, z, tileX, tileY, tileZ);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world.isRemote) {
            world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
        } else {
            NetworkCache.neighborChanged(world, x, y, z, neighbour);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        // A facade swaps the block between plain and covered cable: keep the tile entity and all
        // parts/panels. The chunk has already written the replacement block at this position.
        Block replacement = world.getBlock(x, y, z);
        if (replacement instanceof BlockCable && replacement != block) {
            if (!world.isRemote) {
                NetworkCache.invalidate(world);
            }
            return;
        }
        if (!world.isRemote) {
            TileEntityCable cable = cableAt(world, x, y, z);
            if (cable != null) {
                for (int side = 0; side < 6; side++) {
                    TerminalPanelState state = cable.getPanel(side);
                    if (state != null && state.crafting() && state.gridState() != null) {
                        CraftingDrops.drop(
                            world,
                            x,
                            y,
                            z,
                            state.gridState()
                                .drainAndForgetPatterns());
                    }
                }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    /** Swaps the plain cable block and the covered variant matching the facade, keeping the tile entity. */
    public static boolean applyCovered(World world, int x, int y, int z, boolean covered) {
        if (world == null || world.isRemote) {
            return false;
        }
        Block current = world.getBlock(x, y, z);
        if (!(current instanceof BlockCable)) {
            return false;
        }
        TileEntityCable cable = cableAt(world, x, y, z);
        Block target = covered ? coveredVariant(cable) : SccPort.cable;
        if (target == null) {
            return false;
        }
        if (current == target) {
            return true;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (!world.setBlock(x, y, z, target, meta, 3)) {
            return false;
        }
        TileEntityCable after = cableAt(world, x, y, z);
        if (after != null) {
            after.markPartChanged();
        }
        NetworkCache.invalidate(world);
        refreshLight(world, x, y, z);
        markAreaForRenderUpdate(world, x, y, z);
        world.notifyBlocksOfNeighborChange(x, y, z, target);
        return true;
    }

    /** Updates the covered block variant and redraws the neighbours when a facade changes in place. */
    public static void refreshCovered(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        TileEntityCable cable = cableAt(world, x, y, z);
        if (cable == null) {
            return;
        }
        Block current = world.getBlock(x, y, z);
        if (!(current instanceof BlockCableCovered)) {
            return;
        }
        Block target = coveredVariant(cable);
        if (target != null && current != target) {
            int meta = world.getBlockMetadata(x, y, z);
            if (!world.setBlock(x, y, z, target, meta, 3)) {
                return;
            }
            cable = cableAt(world, x, y, z);
        }
        if (cable != null) {
            cable.markPartChanged();
        }
        NetworkCache.invalidate(world);
        refreshLight(world, x, y, z);
        markAreaForRenderUpdate(world, x, y, z);
        world.notifyBlocksOfNeighborChange(x, y, z, world.getBlock(x, y, z));
    }

    private static Block coveredVariant(TileEntityCable cable) {
        Block facade = cable == null ? null : cable.facadeBlock();
        if (facade == null) {
            return SccPort.cableCovered;
        }
        boolean opaque;
        try {
            opaque = facade.isOpaqueCube() && facade.getMaterial()
                .isOpaque();
        } catch (RuntimeException | LinkageError ignored) {
            opaque = true;
        }
        if (opaque) {
            return SccPort.cableCovered;
        }
        Block clear = SccPort.cableCoveredClear;
        return clear != null ? clear : new BlockCableCovered(false, 0);
    }

    public static void refreshLight(World world, int x, int y, int z) {
        if (world == null) {
            return;
        }
        try {
            world.func_147451_t(x, y, z);
        } catch (RuntimeException ignored) {
            // A headless test world may not have a light engine at all.
        }
    }

    private static void markAreaForRenderUpdate(World world, int x, int y, int z) {
        if (world == null) {
            return;
        }
        try {
            world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
        } catch (RuntimeException ignored) {
            // Server world access lists and headless test worlds can be empty.
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        if (hasCable(metadata)) {
            drops.add(new ItemStack(SccPort.cable, 1, 0));
        }
        TileEntityCable cable = cableAt(world, x, y, z);
        if (cable != null) {
            for (int side = 0; side < 6; side++) {
                ConnectorState state = cable.getPart(side);
                if (state != null) {
                    drops.add(ItemStorageConnector.createStack(state));
                }
                TerminalPanelState panel = cable.getPanel(side);
                if (panel != null) {
                    drops.add(panelItem(panel));
                }
            }
            if (cable.hasFacade()) {
                drops.add(FacadeItem.of(cable.facadeBlock(), cable.facadeMeta()));
            }
        }
        return drops;
    }

    private static ItemStack panelItem(TerminalPanelState panel) {
        if (panel == null) {
            return null;
        }
        ItemStack stack;
        switch (panel.kind()) {
            case TerminalPanelState.KIND_CRAFTING:
                stack = new ItemStack(TerminalMod.wallCraftingTerminal, 1, 0);
                break;
            case TerminalPanelState.KIND_STORAGE_MONITOR:
                stack = new ItemStack(TerminalMod.storageMonitor, 1, 0);
                break;
            case TerminalPanelState.KIND_CRAFTING_MONITOR:
                stack = new ItemStack(TerminalMod.craftingMonitor, 1, 0);
                break;
            case TerminalPanelState.KIND_CALCULATOR_MONITOR:
                stack = new ItemStack(TerminalMod.calculatorMonitor, 1, 0);
                break;
            case TerminalPanelState.KIND_SECURITY:
                stack = new ItemStack(SccPort.securityTerminal, 1, 0);
                break;
            default:
                stack = new ItemStack(TerminalMod.wallTerminal, 1, 0);
                break;
        }
        if (panel.monitor()) {
            io.github.miguelsilvaporto.sccport.settings.BlockSettings.putSettings(stack, panel.captureSettings());
        }
        return stack;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        TileEntityCable cable = cableAt(world, x, y, z);
        if (cable != null && target != null && target.hitVec != null) {
            int part = hitPartLocal(
                cable,
                hasCable(world.getBlockMetadata(x, y, z)),
                target.sideHit,
                target.hitVec.xCoord - x,
                target.hitVec.yCoord - y,
                target.hitVec.zCoord - z);
            if (part >= 0 && cable.getPart(part) != null) {
                return ItemStorageConnector.createStack(cable.getPart(part));
            }
            if (part >= 0 && cable.getPanel(part) != null) {
                return panelItem(cable.getPanel(part));
            }
        }
        if (hasCable(world.getBlockMetadata(x, y, z))) {
            return new ItemStack(SccPort.cable, 1, 0);
        }
        if (cable != null) {
            int[] sides = cable.partSides();
            if (sides.length > 0) {
                return ItemStorageConnector.createStack(cable.getPart(sides[0]));
            }
            int[] panelSides = cable.panelSides();
            if (panelSides.length > 0) {
                return panelItem(cable.getPanel(panelSides[0]));
            }
        }
        return null;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        TileEntityCable cable = cableAt(world, x, y, z);
        if (cable == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        int part = hitPartLocal(cable, hasCable(world.getBlockMetadata(x, y, z)), side, hitX, hitY, hitZ);
        if (part < 0) {
            return false;
        }
        if (!world.isRemote && player != null) {
            if (cable.getPart(part) != null) {
                player.openGui(SccPort.instance, GuiHandler.BASE + part, world, x, y, z);
            } else if (cable.getPanel(part) != null) {
                TerminalPanelState panel = cable.getPanel(part);
                if (panel.security()) {
                    player.openGui(SccPort.instance, SccPort.GUI_SECURITY_BASE + part, world, x, y, z);
                } else if (panel.storageMonitor()) {
                    MonitorActions.useStorage(world, player, x, y, z, part, MonitorKind.STORAGE);
                } else if (panel.calculatorMonitor()) {
                    MonitorActions.useCalculator(world, player, x, y, z, part);
                } else if (panel.craftingMonitor()) {
                    MonitorActions.report(world, player, x, y, z);
                } else if (panel.crafting()) {
                    player.openGui(
                        TerminalMod.instance,
                        TerminalMod.GUI_WALL_CRAFTING_TERMINAL_BASE + part,
                        world,
                        x,
                        y,
                        z);
                } else {
                    player.openGui(TerminalMod.instance, TerminalMod.GUI_WALL_TERMINAL_BASE + part, world, x, y, z);
                }
            } else {
                return false;
            }
        }
        return true;
    }

    public static int hitPartLocal(TileEntityCable cable, boolean hasCable, int clickedSide, double hitX, double hitY,
        double hitZ) {
        if (cable == null) {
            return -1;
        }
        for (int part = 0; part < 6; part++) {
            boolean connector = cable.getPart(part) != null;
            boolean panel = cable.getPanel(part) != null;
            if (!connector && !panel) {
                continue;
            }
            boolean monitor = panel && cable.getPanel(part)
                .monitor();
            List<double[]> boxes = connector ? CableBoxes.connectorPartBoxes(part, hasCable, true)
                : CableBoxes.panelPartBoxes(part, hasCable, true, monitor);
            for (double[] box : boxes) {
                if (CableBoxes.contains(box, (float) hitX, (float) hitY, (float) hitZ, 0.02D)) {
                    return part;
                }
            }
        }
        return clickedSide >= 0 && clickedSide < 6
            && (cable.getPart(clickedSide) != null || cable.getPanel(clickedSide) != null) ? clickedSide : -1;
    }

    /** Which connector part (if any) a player's look ray hits on this cable block. */
    public static int hitPartByRay(World world, int x, int y, int z, EntityPlayer player) {
        TileEntityCable cable = cableAt(world, x, y, z);
        if (cable == null || player == null) {
            return -1;
        }
        Vec3 start = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLookVec();
        Vec3 end = start.addVector(look.xCoord * 6.0D, look.yCoord * 6.0D, look.zCoord * 6.0D);
        boolean hasCable = hasCable(world.getBlockMetadata(x, y, z));
        double best = Double.MAX_VALUE;
        int bestPart = -1;
        for (int part = 0; part < 6; part++) {
            boolean connector = cable.getPart(part) != null;
            boolean panel = cable.getPanel(part) != null;
            if (!connector && !panel) {
                continue;
            }
            boolean monitor = panel && cable.getPanel(part)
                .monitor();
            List<double[]> boxes = connector ? CableBoxes.connectorPartBoxes(part, hasCable, true)
                : CableBoxes.panelPartBoxes(part, hasCable, true, monitor);
            for (double[] box : boxes) {
                AxisAlignedBB worldBox = CableBoxes.worldBox(box, x, y, z);
                MovingObjectPosition hit = worldBox.calculateIntercept(start, end);
                if (hit != null && hit.hitVec != null) {
                    double dx = hit.hitVec.xCoord - start.xCoord;
                    double dy = hit.hitVec.yCoord - start.yCoord;
                    double dz = hit.hitVec.zCoord - start.zCoord;
                    double distance = dx * dx + dy * dy + dz * dz;
                    if (distance < best) {
                        best = distance;
                        bestPart = part;
                    }
                }
            }
        }
        if (bestPart >= 0 && hasCable) {
            // The cable itself may be in front of the connector: then the player aims at the cable.
            int mask = CableWiring.armMaskForRender(world, x, y, z);
            for (double[] box : CableBoxes.cableBlockBoxes(true, mask, null, true)) {
                MovingObjectPosition hit = CableBoxes.worldBox(box, x, y, z)
                    .calculateIntercept(start, end);
                if (hit != null && hit.hitVec != null && hit.hitVec.squareDistanceTo(start) < best) {
                    return -1;
                }
            }
        }
        return bestPart;
    }

    /**
     * Removes only the hit part, or only the cable when the core/arm was hit while parts remain.
     * Returns false when the whole block should break normally.
     */
    public boolean breakHit(World world, int x, int y, int z, int partSide, EntityPlayer player) {
        boolean drop = player == null || player.capabilities == null || !player.capabilities.isCreativeMode;
        return takePart(world, x, y, z, partSide, player, drop);
    }

    /**
     * Removes one part or one panel. With drop true its item and any crafting grid go to the
     * normal drop path; the Wrench collects those items instead while it is dismantling.
     */
    public boolean takePart(World world, int x, int y, int z, int partSide, EntityPlayer player, boolean drop) {
        TileEntityCable cable = cableAt(world, x, y, z);
        if (cable == null) {
            return false;
        }
        if (partSide >= 0 && partSide < 6 && cable.getPanel(partSide) != null) {
            TerminalPanelState removed = cable.removePanel(partSide);
            if (!world.isRemote) {
                if (drop && removed != null) {
                    dropStack(world, x, y, z, panelItem(removed));
                }
                if (drop && removed != null && removed.crafting() && removed.gridState() != null) {
                    CraftingDrops.drop(
                        world,
                        x,
                        y,
                        z,
                        removed.gridState()
                            .drainAndForgetPatterns());
                } else if (!drop && removed != null && removed.crafting() && removed.gridState() != null) {
                    removed.gridState()
                        .drainAndForgetPatterns();
                }
                if (!cable.hasCable() && cable.partCount() == 0) {
                    dropOrphanFacade(world, x, y, z, cable, drop);
                    world.setBlockToAir(x, y, z);
                } else {
                    cable.markPartChanged();
                    world.notifyBlocksOfNeighborChange(x, y, z, this);
                }
            }
            if (world.isRemote) {
                world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
            }
            return true;
        }
        if (partSide >= 0 && partSide < 6 && cable.getPart(partSide) != null) {
            ConnectorState removed = cable.removePart(partSide);
            if (!world.isRemote) {
                if (drop && removed != null) {
                    dropStack(world, x, y, z, ItemStorageConnector.createStack(removed));
                }
                if (!cable.hasCable() && cable.partCount() == 0) {
                    dropOrphanFacade(world, x, y, z, cable, drop);
                    world.setBlockToAir(x, y, z);
                } else {
                    cable.markPartChanged();
                    world.notifyBlocksOfNeighborChange(x, y, z, this);
                }
            }
            if (world.isRemote) {
                world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
            }
            return true;
        }
        if (cable.hasCable() && cable.partCount() > 0) {
            cable.setHasCable(false);
            if (!world.isRemote) {
                if (drop) {
                    dropStack(world, x, y, z, new ItemStack(SccPort.cable, 1, 0));
                }
                world.setBlockMetadataWithNotify(x, y, z, 0, 2);
                cable.markPartChanged();
                world.notifyBlocksOfNeighborChange(x, y, z, this);
                NetworkCache.invalidate(world);
            }
            return true;
        }
        return false;
    }

    private static void dropOrphanFacade(World world, int x, int y, int z, TileEntityCable cable, boolean drop) {
        if (cable == null || !cable.hasFacade()) {
            return;
        }
        if (drop) {
            dropStack(world, x, y, z, FacadeItem.of(cable.facadeBlock(), cable.facadeMeta()));
        }
        cable.clearFacade();
    }

    private static void dropStack(World world, int x, int y, int z, ItemStack stack) {
        if (stack == null || world.isRemote) {
            return;
        }
        if (WrenchDrops.record(stack)) {
            return;
        }
        EntityItem item = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, stack);
        item.delayBeforeCanPickup = 10;
        world.spawnEntityInWorld(item);
    }

    private List<double[]> boxes(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        boolean hasCable = hasCable(meta);
        int mask = hasCable ? CableWiring.armMaskForRender(world, x, y, z) : 0;
        TileEntityCable cable = cableAt(world, x, y, z);
        ConnectorState[] parts = cable == null ? null : cable.parts();
        List<double[]> boxes = CableBoxes.cableBlockBoxes(hasCable, mask, parts, true);
        if (cable != null && cable.panelCount() > 0) {
            CableBoxes.withPanelBoxes(boxes, hasCable, cable.panels(), true);
        }
        return boxes;
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity collider) {
        for (double[] box : boxes(world, x, y, z)) {
            AxisAlignedBB worldBox = CableBoxes.worldBox(box, x, y, z);
            if (mask.intersectsWith(worldBox)) {
                list.add(worldBox);
            }
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        AxisAlignedBB union = CableBoxes.union(boxes(world, x, y, z), x, y, z);
        if (union != null) {
            return union;
        }
        return AxisAlignedBB.getBoundingBox(x + 0.375D, y + 0.375D, z + 0.375D, x + 0.625D, y + 0.625D, z + 0.625D);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        List<double[]> boxes = boxes(world, x, y, z);
        if (boxes.isEmpty()) {
            setBlockBounds(0.375F, 0.375F, 0.375F, 0.625F, 0.625F, 0.625F);
            return;
        }
        double minX = 1.0D;
        double minY = 1.0D;
        double minZ = 1.0D;
        double maxX = 0.0D;
        double maxY = 0.0D;
        double maxZ = 0.0D;
        for (double[] box : boxes) {
            minX = Math.min(minX, box[0]);
            minY = Math.min(minY, box[1]);
            minZ = Math.min(minZ, box[2]);
            maxX = Math.max(maxX, box[3]);
            maxY = Math.max(maxY, box[4]);
            maxZ = Math.max(maxZ, box[5]);
        }
        setBlockBounds((float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.375F, 0.375F, 1.0F, 0.625F, 0.625F);
    }
}
