/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Monitor panel placement adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/PanelPlacement.java and StorageMonitorBlock.java useItemOn.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Item of a Storage Monitor or Crafting Monitor; places it on a cable side or a wall. */
public class ItemMonitor extends ItemBlock {

    public ItemMonitor(Block block) {
        super(block);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        BlockMonitor block = field_150939_a instanceof BlockMonitor ? (BlockMonitor) field_150939_a : null;
        if (block == null || stack == null || stack.stackSize <= 0 || player == null || world == null) {
            return false;
        }
        if (side < 0 || side > 5) {
            return false;
        }
        ForgeDirection direction = ForgeDirection.getOrientation(side);
        Block clicked = world.getBlock(x, y, z);
        boolean clickedCable = clicked instanceof BlockCable;
        if (clickedCable && !player.isSneaking()) {
            TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
            if (cable != null && cable.getPart(side) == null && cable.getPanel(side) == null) {
                if (world.isRemote) {
                    return true;
                }
                TerminalPanelState state = new TerminalPanelState(
                    block.monitorKind()
                        .panelKind());
                cable.addPanel(side, state);
                cable.markPartChanged();
                world.playSoundAtEntity(player, block.stepSound.func_150496_b(), 1.0F, 1.0F);
                if (!player.capabilities.isCreativeMode) {
                    stack.stackSize--;
                    if (stack.stackSize <= 0) {
                        player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                    }
                    player.inventory.markDirty();
                    if (player instanceof net.minecraft.entity.player.EntityPlayerMP
                        && ((net.minecraft.entity.player.EntityPlayerMP) player).playerNetServerHandler != null) {
                        ((net.minecraft.entity.player.EntityPlayerMP) player).updateHeldItem();
                    }
                }
                return true;
            }
        }
        int placeX = x + direction.offsetX;
        int placeY = y + direction.offsetY;
        int placeZ = z + direction.offsetZ;
        int facing = side;
        if (!world.blockExists(placeX, placeY, placeZ)) {
            return false;
        }
        Block existing = world.getBlock(placeX, placeY, placeZ);
        if (!existing.isAir(world, placeX, placeY, placeZ) && !existing.isReplaceable(world, placeX, placeY, placeZ)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!world.setBlock(placeX, placeY, placeZ, block, facing, 3)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(placeX, placeY, placeZ);
        if (!(tile instanceof TileEntityMonitor)) {
            tile = new TileEntityMonitor(block.monitorKind());
            tile.setWorldObj(world);
            tile.xCoord = placeX;
            tile.yCoord = placeY;
            tile.zCoord = placeZ;
            world.setTileEntity(placeX, placeY, placeZ, tile);
        }
        world.playSoundAtEntity(player, block.stepSound.func_150496_b(), 1.0F, 1.0F);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            if (stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            player.inventory.markDirty();
            if (player instanceof net.minecraft.entity.player.EntityPlayerMP
                && ((net.minecraft.entity.player.EntityPlayerMP) player).playerNetServerHandler != null) {
                ((net.minecraft.entity.player.EntityPlayerMP) player).updateHeldItem();
            }
        }
        NetworkCache.invalidate(world);
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        MonitorKind kind = field_150939_a instanceof BlockMonitor ? ((BlockMonitor) field_150939_a).monitorKind()
            : MonitorKind.STORAGE;
        String key = kind == MonitorKind.CRAFTING ? "scc.tip.crafting_monitor"
            : kind == MonitorKind.CALCULATOR ? "scc.tip.calculator_monitor" : "scc.tip.storage_monitor";
        TooltipLines.add(tooltip, StatCollector.translateToLocal(key));
    }
}
