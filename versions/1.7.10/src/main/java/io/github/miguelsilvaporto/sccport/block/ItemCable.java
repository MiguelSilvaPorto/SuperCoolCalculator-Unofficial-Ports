package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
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
            if (!world.isRemote && addCableToStandalone(world, x, y, z)) {
                playPlaceSound(world, x, y, z);
                consume(player, stack);
            }
            return true;
        }
        if (clicked instanceof BlockCable && !BlockCable.hasCable(world.getBlockMetadata(x, y, z))) {
            if (!world.isRemote && addCableToHost(world, x, y, z)) {
                playPlaceSound(world, x, y, z);
                consume(player, stack);
            }
            return true;
        }
        return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    private static boolean addCableToHost(World world, int x, int y, int z) {
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null || cable.hasCable()) {
            return false;
        }
        cable.setHasCable(true);
        world.setBlockMetadataWithNotify(x, y, z, BlockCable.META_CABLE, 2);
        cable.markPartChanged();
        world.notifyBlocksOfNeighborChange(x, y, z, SccPort.cable);
        NetworkCache.invalidate(world);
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
        world.notifyBlocksOfNeighborChange(x, y, z, SccPort.cable);
        NetworkCache.invalidate(world);
        return true;
    }

    private static void playPlaceSound(World world, int x, int y, int z) {
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, SccPort.cable.stepSound.getBreakSound(), 1.0F, 1.0F);
    }

    private static void consume(EntityPlayer player, ItemStack stack) {
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        tooltip.add(StatCollector.translateToLocal("scc.tip.cable"));
    }
}
