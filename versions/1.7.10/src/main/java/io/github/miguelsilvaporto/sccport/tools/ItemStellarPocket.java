/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Pocket item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/StellarPocketItem.java and gear/StellarPocket.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

/** The Stellar Pocket item: one stack, opens the paper-doll container and shows contents. */
public final class ItemStellarPocket extends Item {

    public ItemStellarPocket() {
        setMaxStackSize(1);
        setUnlocalizedName("stellar_pocket");
        setTextureName(ToolsMod.MODID + ":stellar_pocket");
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    @Override
    public boolean hasCustomEntity(ItemStack stack) {
        return true;
    }

    @Override
    public Entity createEntity(World world, Entity location, ItemStack stack) {
        return new EntityStellarPocket(world, location, stack);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player != null && world != null && !world.isRemote && StellarPocket.isPocket(stack)) {
            StellarPocket.open(player, stack);
        }
        return stack;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null || !StellarPocket.isPocket(stack)) {
            return;
        }
        ItemStack[] contents = StellarPocket.contents(stack);
        int used = 0;
        for (ItemStack entry : contents) {
            if (entry != null && entry.stackSize > 0) {
                used++;
            }
        }
        tooltip.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                "scc.pocket.tip.slots",
                Integer.valueOf(used),
                Integer.valueOf(contents.length)));
        int shown = 0;
        for (ItemStack entry : contents) {
            if (entry == null || entry.stackSize <= 0) {
                continue;
            }
            if (shown >= 6) {
                tooltip.add(
                    EnumChatFormatting.DARK_GRAY
                        + StatCollector.translateToLocalFormatted("scc.pocket.tip.more", Integer.valueOf(used - 6)));
                break;
            }
            tooltip.add(EnumChatFormatting.DARK_GRAY + " - " + safeName(entry));
            shown++;
        }
        tooltip.add(
            EnumChatFormatting.DARK_AQUA
                + StatCollector.translateToLocalFormatted("scc.pocket.tip.key", ToolsClientHooks.pocketKeyName()));
        if (contents.length < StellarPocket.MAX_SLOTS) {
            tooltip.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.pocket.tip.upgrade"));
        }
    }

    private static String safeName(ItemStack stack) {
        try {
            return stack.getDisplayName();
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
