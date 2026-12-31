/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wireless Transmitter and Wireless Receiver blocks adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/WirelessTransmitterBlock.java and WirelessReceiverBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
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
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.wireless.TransmitterPanel;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessReceivers;

/** Wireless Transmitter: sends the network by radio to bound Wireless Receivers. */
public class BlockWirelessTransmitter extends SettingsBlockContainer {

    public static int renderId = 0;

    public BlockWirelessTransmitter() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("wireless_transmitter");
        setBlockTextureName(SccPort.MODID + ":wireless_transmitter");
    }

    public static boolean isActive(int metadata) {
        return (metadata & 1) != 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityWirelessTransmitter();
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
        blockIcon = BlockIcons.transmitterSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        if (side == 1) {
            return BlockIcons.transmitterTop;
        }
        if (side == 0) {
            return BlockIcons.transmitterBottom;
        }
        return isActive(meta) ? BlockIcons.transmitterActive : BlockIcons.transmitterSide;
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
        boolean receiverItem = held != null && Block.getBlockFromItem(held.getItem()) == TerminalMod.wirelessReceiver;
        int upgrade = WirelessUpgradeUse.upgradeKind(held);
        boolean take = player.isSneaking() && held == null;
        if (!receiverItem && upgrade < 0 && !take && held != null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityWirelessTransmitter)) {
            return false;
        }
        TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
        if (receiverItem && player.isSneaking()) {
            WirelessReceivers.toggle(player, transmitter);
            return true;
        }
        if (receiverItem) {
            ItemStack bound;
            if (held.stackSize <= 1) {
                bound = held.copy();
                held.stackSize = 0;
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            } else {
                held.stackSize--;
                bound = held.copy();
                bound.stackSize = 1;
            }
            WirelessLink.writeReceiver(bound, x, y, z, world.provider.dimensionId);
            PlayerItems.give(player, bound);
            player.addChatMessage(new ChatComponentTranslation("scc.msg.transmitter.bound", x, y, z));
            PlayerItems.changed(player);
            if (player instanceof net.minecraft.entity.player.EntityPlayerMP
                && ((net.minecraft.entity.player.EntityPlayerMP) player).playerNetServerHandler != null) {
                ((net.minecraft.entity.player.EntityPlayerMP) player).updateHeldItem();
            }
            return true;
        }
        if (upgrade >= 0) {
            WirelessUpgradeUse.applyUpgrade(player, held, upgrade, transmitter.rangeState(), new Runnable() {

                @Override
                public void run() {
                    transmitter.rangeChanged();
                }
            });
            WirelessUpgradeUse.tellTransmitterStatus(player, transmitter.rangeState(), transmitter.receiverCount());
            return true;
        }
        if (take) {
            WirelessUpgradeUse.takeAll(player, transmitter.rangeState(), new Runnable() {

                @Override
                public void run() {
                    transmitter.rangeChanged();
                }
            });
            WirelessUpgradeUse.tellTransmitterStatus(player, transmitter.rangeState(), transmitter.receiverCount());
            return true;
        }
        if (held == null && !player.isSneaking() && player instanceof net.minecraft.entity.player.EntityPlayerMP) {
            TransmitterPanel.send((net.minecraft.entity.player.EntityPlayerMP) player, transmitter, null);
            return true;
        }
        WirelessUpgradeUse.tellTransmitterStatus(player, transmitter.rangeState(), transmitter.receiverCount());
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
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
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
        if (tile instanceof TileEntityWirelessTransmitter) {
            TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
            if (transmitter.rangeUpgrades() > 0) {
                drops.add(new ItemStack(TierItems.RANGE_UPGRADE, transmitter.rangeUpgrades(), 0));
            }
            if (transmitter.infinite()) {
                drops.add(new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1, 0));
            }
            if (transmitter.dimensional()) {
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
        WirelessBoxes.addCollision(WirelessBoxes.TRANSMITTER, world, x, y, z, mask, list, collider);
        io.github.miguelsilvaporto.sccport.block.CableWires
            .addWireBoxes(list, mask, this, world == null ? 0 : world.getBlockMetadata(x, y, z), world, x, y, z);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.block.CableWires.includeWires(
            WirelessBoxes.union(WirelessBoxes.TRANSMITTER, x, y, z),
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
        List<double[]> boxes = WirelessBoxes.fractionBoxes(WirelessBoxes.TRANSMITTER);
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
        setBlockBounds(5.0F / 16.0F, 0.0F, 5.0F / 16.0F, 11.0F / 16.0F, 11.0F / 16.0F, 11.0F / 16.0F);
    }
}
