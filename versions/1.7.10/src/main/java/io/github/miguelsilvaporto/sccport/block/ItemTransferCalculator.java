/*
 * Block item of the Transfer Calculator. Placement faces the clicked block like the connector,
 * and the settings travel in the item's NBT when the block is picked up.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;

/** Item form of the six Transfer Calculator blocks. */
public class ItemTransferCalculator extends ItemBlock {

    public ItemTransferCalculator(Block block) {
        super(block);
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        if (!SccSecurity.checkJoin(player, world, x, y, z)) {
            return false;
        }
        ForgeDirection clicked = ForgeDirection.getOrientation(side);
        int facing = (clicked == ForgeDirection.UNKNOWN ? ForgeDirection.NORTH : clicked.getOpposite()).ordinal();
        return super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, facing);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        TooltipLines.add(tooltip, StatCollector.translateToLocal("scc.tip.transfer_calculator"));
    }

    /** Creates the item of a calculator with all its settings; a default calculator has no NBT. */
    public static ItemStack stackFor(Item item, TransferSettings settings) {
        ItemStack stack = new ItemStack(item, 1, 0);
        if (settings == null) {
            return stack;
        }
        NBTTagCompound tag = new NBTTagCompound();
        settings.writeToNBT(tag);
        NBTTagCompound defaults = new TransferSettings().writeToNBT();
        if (!tag.equals(defaults)) {
            stack.setTagCompound(tag);
        }
        return stack;
    }

    /** Copies the settings from a dropped item stack into the tile entity's settings object. */
    public static void readSettings(ItemStack stack, TransferSettings settings) {
        if (settings == null) {
            return;
        }
        if (stack == null || !stack.hasTagCompound()) {
            settings.readFromNBT(null);
            return;
        }
        settings.readFromNBT(stack.getTagCompound());
    }
}
