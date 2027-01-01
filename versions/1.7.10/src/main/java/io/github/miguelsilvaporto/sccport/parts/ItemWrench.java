/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wrench item, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), WrenchItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

public class ItemWrench extends Item {

    /** Client world time of the last use; the item renderer plays the spin frames around it. */
    public static long spinTick = Long.MIN_VALUE;

    public static final String TAG_MODE = "SccWrenchMode";

    public ItemWrench() {
        setMaxStackSize(1);
        setUnlocalizedName("wrench");
        setTextureName(SccPort.MODID + ":wrench");
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            spinTick = world.getTotalWorldTime();
            return false;
        }
        handleUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        return true;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            spinTick = world.getTotalWorldTime();
        }
        return handleUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    private boolean handleUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player.isSneaking()) {
            return PartWrenchLogic.dismantle(world, x, y, z, player, side, hitX, hitY, hitZ);
        }
        return PartWrenchLogic.turn(world, x, y, z, player);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String line = StatCollector.translateToLocal("scc.tip.wrench");
        if (line != null && !line.isEmpty() && !line.equals("scc.tip.wrench")) {
            TooltipLines.add(tooltip, line);
        }
        String mode = modeName(stack);
        if (mode != null && !mode.isEmpty()) {
            TooltipLines.add(tooltip, StatCollector.translateToLocalFormatted("scc.tip.wrench.mode", mode));
        }
    }

    public static String mode(ItemStack stack) {
        if (stack == null || stack.stackTagCompound == null || !stack.stackTagCompound.hasKey(TAG_MODE, 8)) {
            return "";
        }
        String value = stack.stackTagCompound.getString(TAG_MODE);
        return value == null ? "" : value;
    }

    public static void setMode(ItemStack stack, String mode) {
        if (stack == null) {
            return;
        }
        String value = mode == null ? "" : mode.trim();
        if (value.isEmpty()) {
            if (stack.stackTagCompound != null) {
                stack.stackTagCompound.removeTag(TAG_MODE);
                if (stack.stackTagCompound.hasNoTags()) {
                    stack.stackTagCompound = null;
                }
            }
            return;
        }
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        stack.stackTagCompound.setString(TAG_MODE, value);
    }

    public static String modeName(ItemStack stack) {
        String id = mode(stack);
        if (id.isEmpty()) {
            return "";
        }
        Object obj = Item.itemRegistry.getObject(id);
        if (obj instanceof Item) {
            ItemStack fake = new ItemStack((Item) obj, 1, 0);
            String name = fake.getDisplayName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return id;
    }
}
