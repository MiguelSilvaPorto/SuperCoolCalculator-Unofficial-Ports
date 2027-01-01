/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wireless Receiver block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WirelessReceiverBlock.java and WirelessReceiverBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessReceivers;

/** Wireless Receiver: continues a network at the place it is bound to a Wireless Transmitter. */
public class BlockWirelessReceiver extends SettingsBlockContainer {

    public static int renderId = 0;

    public BlockWirelessReceiver() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("wireless_receiver");
        setBlockTextureName(SccPort.MODID + ":wireless_receiver");
    }

    public static boolean isActive(int metadata) {
        return (metadata & 1) != 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityWirelessReceiver();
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
        blockIcon = BlockIcons.receiverSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        if (side == 1) {
            return BlockIcons.receiverTop;
        }
        if (side == 0) {
            return BlockIcons.receiverBottom;
        }
        return isActive(meta) ? BlockIcons.receiverActive : BlockIcons.receiverSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote) {
            return;
        }
        NetworkCache.invalidate(world);
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityWirelessReceiver)) {
            return;
        }
        TileEntityWirelessReceiver receiver = (TileEntityWirelessReceiver) world.getTileEntity(x, y, z);
        if (placer instanceof EntityPlayer) {
            receiver.setOwner(((EntityPlayer) placer).getUniqueID());
        }
        receiver.copyLinkFromItem(stack);
        if (receiver.linked() && placer instanceof EntityPlayer) {
            TileEntityWirelessTransmitter transmitter = receiver.transmitter(world);
            if (transmitter != null && !SccSecurity.check(
                (EntityPlayer) placer,
                transmitter.getWorldObj(),
                transmitter.xCoord,
                transmitter.yCoord,
                transmitter.zCoord,
                SccSecurity.Right.BUILD)) {
                receiver.unlink();
            }
        }
        if (!receiver.linked() && placer instanceof EntityPlayer) {
            WirelessReceivers.linkNew((EntityPlayer) placer, receiver);
        }
        if (receiver.linked() && placer instanceof EntityPlayer) {
            io.github.miguelsilvaporto.sccport.achievement.SccAchievements.awardBridge((EntityPlayer) placer);
            io.github.miguelsilvaporto.sccport.cosmos.StarLog.award((EntityPlayer) placer, "bridge");
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityWirelessReceiver)) {
            return false;
        }
        TileEntityWirelessReceiver receiver = (TileEntityWirelessReceiver) tile;
        ItemStack held = player.getCurrentEquippedItem();
        boolean receiverItem = held != null && Block.getBlockFromItem(held.getItem()) == this;
        if (receiverItem && WirelessLink.readReceiver(held) != null) {
            if (wirelessReceiverClearance(world, held, player)) {
                receiver.copyLinkFromItem(held);
                if (receiver.owner() == null) {
                    receiver.setOwner(player.getUniqueID());
                }
                SccNotices.actionBar(player, "scc.msg.receiver.relinked");
            }
            return true;
        }
        if (player.isSneaking() && held == null) {
            if (receiver.linked()) {
                receiver.unlink();
                SccNotices.actionBar(player, "scc.msg.receiver.cleared");
            } else {
                SccNotices.actionBar(player, "scc.msg.receiver.unlinked");
            }
            return true;
        }
        tellStatus(player, receiver);
        return true;
    }

    private static boolean wirelessReceiverClearance(World world, ItemStack held, EntityPlayer player) {
        WirelessLink link = WirelessLink.readReceiver(held);
        if (link == null) {
            return true;
        }
        World target = link.dimension() == world.provider.dimensionId ? world
            : DimensionManager.getWorld(link.dimension());
        if (target != null && target.blockExists(link.x(), link.y(), link.z())) {
            TileEntity tile = target.getTileEntity(link.x(), link.y(), link.z());
            if (tile instanceof TileEntityWirelessTransmitter) {
                return SccSecurity.check(player, target, link.x(), link.y(), link.z(), SccSecurity.Right.BUILD);
            }
        }
        return true;
    }

    private static void tellStatus(EntityPlayer player, TileEntityWirelessReceiver receiver) {
        WirelessLink link = receiver.link();
        if (link == null) {
            SccNotices.actionBar(player, "scc.msg.receiver.unlinked");
            return;
        }
        String stateKey;
        World world = receiver.getWorldObj();
        if (world == null) {
            SccNotices.actionBar(player, "scc.msg.receiver.unlinked");
            return;
        }
        TileEntityWirelessTransmitter transmitter = receiver.transmitter(world);
        if (transmitter != null) {
            stateKey = "scc.msg.receiver.state.linked";
        } else {
            World target = link.dimension() == world.provider.dimensionId ? world
                : DimensionManager.getWorld(link.dimension());
            if (target == null || !target.blockExists(link.x(), link.y(), link.z())) {
                stateKey = "scc.msg.receiver.state.asleep";
            } else {
                TileEntity tile = target.getTileEntity(link.x(), link.y(), link.z());
                if (!(tile instanceof TileEntityWirelessTransmitter)) {
                    stateKey = "scc.msg.receiver.state.gone";
                } else if (!((TileEntityWirelessTransmitter) tile).reaches(
                    world.provider.dimensionId,
                    receiver.xCoord + 0.5D,
                    receiver.yCoord + 0.5D,
                    receiver.zCoord + 0.5D)) {
                        stateKey = "scc.msg.receiver.state.out_of_range";
                    } else {
                        stateKey = "scc.msg.receiver.state.asleep";
                    }
            }
        }
        SccNotices.actionBar(
            player,
            new ChatComponentTranslation(
                "scc.msg.receiver.info",
                link.x() + " / " + link.y() + " / " + link.z(),
                new ChatComponentTranslation("scc.msg.dimension", link.dimension()),
                new ChatComponentTranslation(stateKey)));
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
            WirelessReceivers.forget(world, x, y, z);
        }
    }

    private ItemStack receiverStack(World world, int x, int y, int z) {
        ItemStack stack = new ItemStack(this, 1, 0);
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityWirelessReceiver) {
            WirelessLink link = ((TileEntityWirelessReceiver) tile).link();
            if (link != null) {
                WirelessLink.writeReceiver(stack, link.x(), link.y(), link.z(), link.dimension());
            }
        }
        return stack;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(receiverStack(world, x, y, z));
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return receiverStack(world, x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity collider) {
        WirelessBoxes.addCollision(WirelessBoxes.RECEIVER, world, x, y, z, mask, list, collider);
        io.github.miguelsilvaporto.sccport.block.CableWires
            .addWireBoxes(list, mask, this, world == null ? 0 : world.getBlockMetadata(x, y, z), world, x, y, z);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.block.CableWires.includeWires(
            WirelessBoxes.union(WirelessBoxes.RECEIVER, x, y, z),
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
        List<double[]> boxes = WirelessBoxes.fractionBoxes(WirelessBoxes.RECEIVER);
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
