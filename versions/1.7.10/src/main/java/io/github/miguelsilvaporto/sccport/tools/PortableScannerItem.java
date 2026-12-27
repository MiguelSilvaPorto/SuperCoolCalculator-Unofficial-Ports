/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Portable Scanner item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/PortableScannerItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

/** Right-click block scanner; read-only, opens the scanner window on found storage. */
public final class PortableScannerItem extends Item {

    public PortableScannerItem() {
        setMaxStackSize(1);
        setUnlocalizedName("portable_scanner");
        setTextureName(ToolsMod.MODID + ":portable_scanner");
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (!world.isRemote && world.canMineBlock(player, x, y, z)) {
            int part = -1;
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityCable) {
                part = BlockCable
                    .hitPartLocal((TileEntityCable) tile, ((TileEntityCable) tile).hasCable(), side, hitX, hitY, hitZ);
            }
            if (!ScannerServer.send(player, world, x, y, z, part, side, true)) {
                StellarPocket.message(player, EnumChatFormatting.WHITE, "scc.msg.scanner.nothing");
            }
        }
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip != null) {
            tooltip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip.portable_scanner"));
        }
    }
}
