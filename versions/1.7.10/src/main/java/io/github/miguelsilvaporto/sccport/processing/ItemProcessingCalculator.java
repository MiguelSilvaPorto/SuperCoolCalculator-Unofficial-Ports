/*
 * Item form of the Processing Calculator: placement faces the clicked block and the taught
 * recipes/settings travel in the item's NBT. Adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/ProcessingCalculatorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** Item of the six Processing Calculator blocks. */
public class ItemProcessingCalculator extends ItemBlock {

    public ItemProcessingCalculator(Block block) {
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
        TooltipLines.add(tooltip, StatCollector.translateToLocal(BlockProcessingCalculator.tooltipKey()));
    }

    @Override
    public IIcon getIconFromDamage(int metadata) {
        Block block = Block.getBlockFromItem(this);
        if (block instanceof BlockProcessingCalculator) {
            return block.getIcon(ForgeDirection.NORTH.ordinal(), metadata);
        }
        return super.getIconFromDamage(metadata);
    }

    /** Creates an item stack carrying every setting and taught recipe of a calculator. */
    public static ItemStack stackFor(Item item, NBTTagCompound state) {
        ItemStack stack = new ItemStack(item, 1, 0);
        if (item == null || state == null || state.hasNoTags() || isDefaultState(state)) {
            return stack;
        }
        stack.setTagCompound((NBTTagCompound) state.copy());
        return stack;
    }

    private static boolean isDefaultState(NBTTagCompound state) {
        for (Object keyObject : state.func_150296_c()) {
            String key = String.valueOf(keyObject);
            if (!"settings".equals(key) && !"recipes".equals(key) && !"activeSlot".equals(key)) {
                return false;
            }
        }
        if (state.hasKey("recipes", 9) && state.getTagList("recipes", 10)
            .tagCount() > 0) {
            return false;
        }
        if (state.hasKey("activeSlot") && state.getInteger("activeSlot") >= 0) {
            return false;
        }
        if (state.hasKey("settings", 10)) {
            return ProcessingSettings.ofNewCalculator()
                .writeToNBT()
                .equals(state.getCompoundTag("settings"));
        }
        return true;
    }

    public static ItemStack stackFor(Item item, ProcessingSettings settings, RecipeBook book) {
        NBTTagCompound state = new NBTTagCompound();
        if (settings != null) {
            NBTTagCompound settingsTag = new NBTTagCompound();
            settings.writeToNBT(settingsTag);
            state.setTag("settings", settingsTag);
        }
        if (book != null) {
            book.writeToNBT(state);
        }
        return stackFor(item, state);
    }
}
