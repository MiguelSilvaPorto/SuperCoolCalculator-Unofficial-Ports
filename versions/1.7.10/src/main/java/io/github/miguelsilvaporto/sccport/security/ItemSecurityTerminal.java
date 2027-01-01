/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Placement of the Security Terminal panel adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/PanelPlacement.java, SecurityTerminalBlock.java and WallPanel.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.ItemStorageConnector;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

/** Item of the Security Terminal; right-click a cable side to put it in, or place it on a wall. */
public class ItemSecurityTerminal extends ItemBlock {

    public ItemSecurityTerminal(Block block) {
        super(block);
    }

    private BlockSecurityTerminal terminalBlock() {
        return field_150939_a instanceof BlockSecurityTerminal ? (BlockSecurityTerminal) field_150939_a : null;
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
        BlockSecurityTerminal block = terminalBlock();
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
                cable.addPanel(side, new TerminalPanelState(TerminalPanelState.KIND_SECURITY));
                cable.markPartChanged();
                world.playSoundAtEntity(player, block.stepSound.func_150496_b(), 1.0F, 1.0F);
                consume(stack, player);
                return true;
            }
        }
        int placeX = x + direction.offsetX;
        int placeY = y + direction.offsetY;
        int placeZ = z + direction.offsetZ;
        int facing = side;
        if (clickedCable) {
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
        if (!SccSecurity.mayJoin(player, world, placeX, placeY, placeZ)) {
            SccNotices.actionBar(player, "scc.msg.security.denied", new ChatComponentTranslation("scc.right.build"));
            return true;
        }
        if (!world.setBlock(placeX, placeY, placeZ, block, facing, 3)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(placeX, placeY, placeZ);
        if (!(tile instanceof TileEntitySecurityTerminal)) {
            tile = new TileEntitySecurityTerminal();
            tile.setWorldObj(world);
            tile.xCoord = placeX;
            tile.yCoord = placeY;
            tile.zCoord = placeZ;
            world.setTileEntity(placeX, placeY, placeZ, tile);
        }
        world.playSoundAtEntity(player, block.stepSound.func_150496_b(), 1.0F, 1.0F);
        consume(stack, player);
        NetworkCache.invalidate(world);
        return true;
    }

    private static void consume(ItemStack stack, EntityPlayer player) {
        if (player.capabilities != null && player.capabilities.isCreativeMode) {
            return;
        }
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

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        tooltip.add(StatCollector.translateToLocal("scc.tip.security_terminal"));
    }
}
