/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Panel placement on a cable or wall adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/PanelPlacement.java and WallPanel.java.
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

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.ItemStorageConnector;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Item of a Terminal Panel; right-click a cable side to put it into the cable, or a wall. */
public class ItemTerminalPanel extends ItemBlock {

    public ItemTerminalPanel(Block block) {
        super(block);
    }

    private BlockTerminalPanel panelBlock() {
        return field_150939_a instanceof BlockTerminalPanel ? (BlockTerminalPanel) field_150939_a : null;
    }

    private boolean crafting() {
        BlockTerminalPanel panel = panelBlock();
        return panel != null && panel.crafting();
    }

    /** The game asks for room beside the clicked block; a part goes into the block itself. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean func_150936_a(World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack) {
        return NetworkBlocks.takesPart(world, x, y, z, side)
            || super.func_150936_a(world, x, y, z, side, player, stack);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        BlockTerminalPanel block = panelBlock();
        if (block == null || stack == null || stack.stackSize <= 0 || player == null || world == null) {
            return false;
        }
        if (side < 0 || side > 5) {
            return false;
        }
        ForgeDirection direction = ForgeDirection.getOrientation(side);
        ItemStorageConnector.makeRoom(player, world, x, y, z, side);
        Block clickedBlock = world.getBlock(x, y, z);
        boolean clickedCable = clickedBlock instanceof BlockCable;
        if (clickedCable && !player.isSneaking()) {
            TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
            if (cable != null && cable.getPart(side) == null && cable.getPanel(side) == null) {
                if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                    return true;
                }
                if (world.isRemote) {
                    return true;
                }
                TerminalPanelState state = new TerminalPanelState(crafting());
                cable.addPanel(side, state);
                cable.markPartChanged();
                world.playSoundAtEntity(player, block.stepSound.func_150496_b(), 1.0F, 1.0F);
                if (!player.capabilities.isCreativeMode) {
                    stack.stackSize--;
                    if (stack.stackSize <= 0) {
                        player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                    }
                    PlayerItems.changed(player);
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
        if (clickedCable) {
            // The clicked cable side is already occupied: place a standalone panel in front of
            // it, its back towards the cable.
            facing = direction.getOpposite()
                .ordinal();
        }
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
        if (!(tile instanceof TileEntityTerminalPanel)) {
            tile = new TileEntityTerminalPanel(block.crafting());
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
            PlayerItems.changed(player);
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
        TooltipLines.add(
            tooltip,
            StatCollector.translateToLocal(crafting() ? "scc.tip.wall_crafting_terminal" : "scc.tip.wall_terminal"));
    }
}
