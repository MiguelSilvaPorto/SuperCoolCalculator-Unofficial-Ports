package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.GuiHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/**
 * Standalone Storage Connector panel: a 3 pixel plate facing the container in front of it. When
 * placed on a cable the connector becomes a part of that cable's tile entity instead, and when a
 * cable is added to this block the connector is moved into the cable tile entity with it. Adapted
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorBlock and StorageConnectorBlockEntity.
 */
public class BlockStorageConnector extends SettingsBlockContainer {

    public static final int STANDALONE_GUI_SIDE = 6;

    public BlockStorageConnector() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("storage_connector");
        setBlockTextureName(SccPort.MODID + ":storage_connector_front");
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStorageConnector(ConnectorState.normalizeFacing(metadata));
    }

    public static TileEntityStorageConnector connectorAt(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityStorageConnector ? (TileEntityStorageConnector) tile : null;
    }

    public static int facingAt(IBlockAccess world, int x, int y, int z) {
        TileEntityStorageConnector connector = connectorAt(world, x, y, z);
        if (connector != null) {
            return connector.facing();
        }
        return ConnectorState.normalizeFacing(world.getBlockMetadata(x, y, z));
    }

    @Override
    public int getRenderType() {
        return CableRendererIds.connector;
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
    public boolean isCollidable() {
        return true;
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void registerBlockIcons(net.minecraft.client.renderer.texture.IIconRegister register) {
        BlockIcons.register(register);
        blockIcon = BlockIcons.connectorFront;
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        return BlockIcons.connectorFront;
    }

    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return BlockIcons.connectorFront;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        TileEntityStorageConnector connector = connectorAt(world, x, y, z);
        if (connector != null && world.blockExists(x, y, z)) {
            connector.setFacing(ConnectorState.normalizeFacing(world.getBlockMetadata(x, y, z)));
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
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        TileEntityStorageConnector connector = connectorAt(world, x, y, z);
        if (connector == null || NetworkBlocks.placesPart(player) || NetworkBlocks.holdsPart(player)) {
            return false;
        }
        if (!world.isRemote && player != null) {
            player.openGui(SccPort.instance, GuiHandler.BASE + STANDALONE_GUI_SIDE, world, x, y, z);
        }
        return true;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        TileEntityStorageConnector connector = connectorAt(world, x, y, z);
        if (connector != null) {
            drops.add(ItemStorageConnector.createStack(connector.state()));
        } else {
            drops.add(new ItemStack(SccPort.storageConnector, 1, 0));
        }
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        TileEntityStorageConnector connector = connectorAt(world, x, y, z);
        return connector != null ? ItemStorageConnector.createStack(connector.state())
            : new ItemStack(SccPort.storageConnector, 1, 0);
    }

    public static void setFacing(World world, int x, int y, int z, int facing) {
        int normalized = ConnectorState.normalizeFacing(facing);
        TileEntityStorageConnector connector = connectorAt(world, x, y, z);
        if (connector != null) {
            connector.setFacing(normalized);
        }
        if (!world.isRemote) {
            world.setBlockMetadataWithNotify(x, y, z, normalized, 2);
            if (connector != null) {
                connector.markChanged();
            }
            NetworkCache.invalidate(world);
        }
    }

    private List<double[]> boxes(IBlockAccess world, int x, int y, int z) {
        List<double[]> boxes = CableBoxes.connectorBlockBoxes(facingAt(world, x, y, z));
        return CableWires.withPlan(boxes, this, world == null ? 0 : world.getBlockMetadata(x, y, z), world, x, y, z);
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
        return CableBoxes.union(boxes(world, x, y, z), x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        List<double[]> boxes = boxes(world, x, y, z);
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
        setBlockBounds(1.0F / 16.0F, 1.0F / 16.0F, 0.0F, 15.0F / 16.0F, 15.0F / 16.0F, 3.0F / 16.0F);
    }
}
