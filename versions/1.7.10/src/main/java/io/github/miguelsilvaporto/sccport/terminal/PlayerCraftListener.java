/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Player-side crafting events, statistics and achievements follow Minecraft 1.7.10 SlotCrafting.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.stats.AchievementList;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;

import cpw.mods.fml.common.FMLCommonHandler;

/**
 * Bridges the grid logic to Forge's {@code ItemCraftedEvent}, vanilla statistics/achievements
 * and {@code PlayerDestroyItemEvent}, matching what {@code SlotCrafting.onPickupFromSlot} does
 * for a crafting table.
 */
public final class PlayerCraftListener implements CraftingGridLogic.CraftListener {

    private final EntityPlayer player;
    private final World world;

    public PlayerCraftListener(EntityPlayer player, World world) {
        this.player = player;
        this.world = world != null ? world : player == null ? null : player.worldObj;
    }

    @Override
    public void crafted(ItemStack result, IInventory matrix) {
        if (player == null || result == null || result.getItem() == null) {
            return;
        }
        if (matrix == null) {
            return;
        }
        FMLCommonHandler.instance().firePlayerCraftingEvent(player, result, matrix);
        if (world != null) {
            result.onCrafting(world, player, result.stackSize);
        }
        Item item = result.getItem();
        if (item == null) {
            return;
        }
        try {
            if (item == Item.getItemFromBlock(Blocks.crafting_table)) {
                player.addStat(AchievementList.buildWorkBench, 1);
            }
            if (item instanceof ItemPickaxe) {
                player.addStat(AchievementList.buildPickaxe, 1);
                if (((ItemPickaxe) item).func_150913_i() != Item.ToolMaterial.WOOD) {
                    player.addStat(AchievementList.buildBetterPickaxe, 1);
                }
            }
            if (item == Item.getItemFromBlock(Blocks.furnace)) {
                player.addStat(AchievementList.buildFurnace, 1);
            }
            if (item instanceof ItemHoe) {
                player.addStat(AchievementList.buildHoe, 1);
            }
            if (item == Items.bread) {
                player.addStat(AchievementList.makeBread, 1);
            }
            if (item == Items.cake) {
                player.addStat(AchievementList.bakeCake, 1);
            }
            if (item instanceof ItemSword) {
                player.addStat(AchievementList.buildSword, 1);
            }
            if (item == Item.getItemFromBlock(Blocks.enchanting_table)) {
                player.addStat(AchievementList.enchantments, 1);
            }
            if (item == Item.getItemFromBlock(Blocks.bookshelf)) {
                player.addStat(AchievementList.bookcase, 1);
            }
        } catch (RuntimeException ignored) {
            // A missing vanilla stat table in a minimal test harness must not lose the craft.
        }
    }

    @Override
    public void itemDestroyed(ItemStack stack) {
        if (player != null && stack != null) {
            MinecraftForge.EVENT_BUS.post(new PlayerDestroyItemEvent(player, stack));
        }
    }
}
