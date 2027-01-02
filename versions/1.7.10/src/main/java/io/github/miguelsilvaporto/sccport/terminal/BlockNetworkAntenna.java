/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network Antenna block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetworkAntennaBlock.java and NetworkAntennaBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;
import io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem;

/** Network Antenna: links wireless terminals to its network and gives them their range. */
public class BlockNetworkAntenna extends SettingsBlockContainer {

    public static int renderId = 0;

    public BlockNetworkAntenna() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("network_antenna");
        setBlockTextureName(SccPort.MODID + ":network_antenna");
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return TileEntityNetworkAntenna.create();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        TileEntity tile = world.isRemote ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityNetworkAntenna && placer instanceof EntityPlayer) {
            ((TileEntityNetworkAntenna) tile).setPlacer((EntityPlayer) placer);
        }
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
    public int getRenderType() {
        return renderId;
    }

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        BlockIcons.register(register);
        blockIcon = BlockIcons.antennaSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        if (side == 1) {
            return BlockIcons.antennaTop;
        }
        if (side == 0) {
            return BlockIcons.antennaBottom;
        }
        return BlockIcons.antennaSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        boolean terminal = held != null && held.getItem() instanceof WirelessTerminalItem;
        int upgrade = WirelessUpgradeUse.upgradeKind(held);
        boolean take = player.isSneaking() && held == null;
        if (!terminal && upgrade < 0 && !take && NetworkBlocks.isUsedOnBlocks(held)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityNetworkAntenna)) {
            return false;
        }
        TileEntityNetworkAntenna antenna = (TileEntityNetworkAntenna) tile;
        if (terminal) {
            WirelessLink.write(held, x, y, z, world.provider.dimensionId);
            PlayerItems.changed(player);
            io.github.miguelsilvaporto.sccport.achievement.SccAchievements.award(player, "wireless");
            io.github.miguelsilvaporto.sccport.sound.ServerSounds.playAt(
                world,
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                io.github.miguelsilvaporto.sccport.sound.SoundCues.WIRELESS_LINK);
            SccNotices.actionBar(player, "scc.msg.wireless.linked", x, y, z);
            return true;
        }
        if (upgrade >= 0) {
            WirelessUpgradeUse.applyUpgrade(player, held, upgrade, antenna.rangeState(), new Runnable() {

                @Override
                public void run() {
                    antenna.markRangeChanged();
                    NetworkCache.invalidate(world);
                }
            });
            WirelessUpgradeUse.tellAntennaStatus(player, antenna.rangeState());
            return true;
        }
        if (take) {
            WirelessUpgradeUse.takeAll(player, antenna.rangeState(), new Runnable() {

                @Override
                public void run() {
                    antenna.markRangeChanged();
                    NetworkCache.invalidate(world);
                }
            });
            WirelessUpgradeUse.tellAntennaStatus(player, antenna.rangeState());
            return true;
        }
        if (!player.isSneaking() && player instanceof net.minecraft.entity.player.EntityPlayerMP) {
            player.openGui(TerminalMod.instance, TerminalGuiHandler.GUI_NETWORK_ANTENNA, world, x, y, z);
            return true;
        }
        WirelessUpgradeUse.tellAntennaStatus(player, antenna.rangeState());
        return true;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(new ItemStack(this, 1, 0));
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityNetworkAntenna) {
            WirelessRange range = ((TileEntityNetworkAntenna) tile).rangeState();
            if (range.rangeUpgrades() > 0) {
                drops.add(new ItemStack(TierItems.RANGE_UPGRADE, range.rangeUpgrades(), 0));
            }
            if (range.infinite()) {
                drops.add(new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1, 0));
            }
            if (range.dimensional()) {
                drops.add(new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1, 0));
            }
        }
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return new ItemStack(this, 1, 0);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity collider) {
        WirelessBoxes.addCollision(WirelessBoxes.ANTENNA, world, x, y, z, mask, list, collider);
        io.github.miguelsilvaporto.sccport.block.CableWires
            .addWireBoxes(list, mask, this, world == null ? 0 : world.getBlockMetadata(x, y, z), world, x, y, z);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.block.CableWires.includeWires(
            WirelessBoxes.union(WirelessBoxes.ANTENNA, x, y, z),
            this,
            world == null ? 0 : world.getBlockMetadata(x, y, z),
            world,
            x,
            y,
            z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        List<double[]> boxes = WirelessBoxes.fractionBoxes(WirelessBoxes.ANTENNA);
        io.github.miguelsilvaporto.sccport.block.CableWires
            .withPlan(boxes, this, world == null ? 0 : world.getBlockMetadata(x, y, z), world, x, y, z);
        AxisAlignedBB box = io.github.miguelsilvaporto.sccport.block.CableBoxes.union(boxes, 0, 0, 0);
        setBlockBounds(
            (float) box.minX,
            (float) box.minY,
            (float) box.minZ,
            (float) box.maxX,
            (float) box.maxY,
            (float) box.maxZ);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(3.0F / 16.0F, 0.0F, 3.0F / 16.0F, 13.0F / 16.0F, 1.0F, 13.0F / 16.0F);
    }
}
