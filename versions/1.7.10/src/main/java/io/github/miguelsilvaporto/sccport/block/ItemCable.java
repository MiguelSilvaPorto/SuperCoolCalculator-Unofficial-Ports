package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/**
 * Item of the Network Cable: places cables and inserts a cable into a panel host or connector.
 * Placement rule adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), PanelPlacement.
 */
public class ItemCable extends ItemBlock {

    public ItemCable(Block block) {
        super(block);
    }

    @Override
    public int getMetadata(int damage) {
        return BlockCable.META_CABLE;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null) {
            return false;
        }
        Block clicked = world.getBlock(x, y, z);
        if (clicked instanceof BlockStorageConnector) {
            if (world.isRemote) {
                showCable(world, x, y, z);
            } else if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                return true;
            } else if (addCableToStandalone(world, x, y, z)) {
                playPlaceSound(world, x, y, z);
                consume(player, stack);
            }
            return true;
        }
        if (clicked instanceof BlockCable && !BlockCable.hasCable(world.getBlockMetadata(x, y, z))) {
            if (world.isRemote) {
                showCable(world, x, y, z);
            } else if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                return true;
            } else if (addCableToHost(world, x, y, z)) {
                playPlaceSound(world, x, y, z);
                consume(player, stack);
            }
            return true;
        }
        return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    /** Shows the cable on the client at once; {@link PlacementGuess} restores the old block if the server refuses. */
    private static void showCable(final World world, final int x, final int y, final int z) {
        final Block oldBlock = world.getBlock(x, y, z);
        final int oldMeta = world.getBlockMetadata(x, y, z);
        TileEntity old = world.getTileEntity(x, y, z);
        if (old == null) {
            return;
        }
        final NBTTagCompound oldData = new NBTTagCompound();
        old.writeToNBT(oldData);
        boolean shown = oldBlock instanceof BlockStorageConnector ? addCableToStandalone(world, x, y, z)
            : addCableToHost(world, x, y, z);
        if (!shown) {
            return;
        }
        PlacementGuess.add(world, x, y, z, System.currentTimeMillis(), new Runnable() {

            @Override
            public void run() {
                world.setBlock(x, y, z, oldBlock, oldMeta, 3);
                TileEntity restored = world.getTileEntity(x, y, z);
                if (restored != null) {
                    restored.readFromNBT(oldData);
                }
                world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
            }
        });
    }

    private static boolean addCableToHost(World world, int x, int y, int z) {
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null || cable.hasCable()) {
            return false;
        }
        cable.setHasCable(true);
        world.setBlockMetadataWithNotify(x, y, z, BlockCable.META_CABLE, 2);
        cable.markPartChanged();
        if (!world.isRemote) {
            world.notifyBlocksOfNeighborChange(x, y, z, SccPort.cable);
            NetworkCache.invalidate(world);
        }
        return true;
    }

    private static boolean addCableToStandalone(World world, int x, int y, int z) {
        TileEntityStorageConnector standalone = BlockStorageConnector.connectorAt(world, x, y, z);
        if (standalone == null) {
            return false;
        }
        int facing = standalone.facing();
        ConnectorState state = standalone.state()
            .copy();
        world.setBlock(x, y, z, SccPort.cable, BlockCable.META_CABLE, 3);
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null) {
            cable = new TileEntityCable(true);
            cable.setWorldObj(world);
            cable.xCoord = x;
            cable.yCoord = y;
            cable.zCoord = z;
            world.setTileEntity(x, y, z, cable);
        }
        cable.setHasCable(true);
        cable.addPart(facing, state);
        cable.markPartChanged();
        if (!world.isRemote) {
            world.notifyBlocksOfNeighborChange(x, y, z, SccPort.cable);
            NetworkCache.invalidate(world);
        }
        return true;
    }

    private static void playPlaceSound(World world, int x, int y, int z) {
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, SccPort.cable.stepSound.getBreakSound(), 1.0F, 1.0F);
    }

    private static void consume(EntityPlayer player, ItemStack stack) {
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            PlayerItems.changed(player);
        }
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        TooltipLines.add(tooltip, StatCollector.translateToLocal("scc.tip.cable"));
    }
}
