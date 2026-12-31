/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.achievement;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import io.github.miguelsilvaporto.sccport.tools.BlockDesigns;

/** Awards SCC achievements from common gameplay events. */
public final class SccAchievementEvents {

    @SubscribeEvent
    public void onPlace(BlockEvent.PlaceEvent event) {
        if (event == null || event.player == null || event.placedBlock == null) {
            return;
        }
        Block block = event.placedBlock;
        if (!BlockDesigns.paintable(block)) {
            return;
        }
        EntityPlayer player = event.player;
        SccAchievements.awardRoot(player);
        String name = String.valueOf(Block.blockRegistry.getNameForObject(block));
        if (name.endsWith("calculator_controller") || name.contains("calculator_controller")) {
            SccAchievements.awardController(player);
        }
        if (name.contains("storage_terminal")) {
            SccAchievements.awardTerminal(player);
        }
        if (name.contains("processing_calculator")) {
            SccAchievements.awardProcessing(player);
        }
        if (name.contains("calculation_crafter") || name.contains("great_crafter")) {
            SccAchievements.awardCrafter(player);
        }
        if (name.contains("star_forge")) {
            SccAchievements.awardStarForge(player);
        }
        if (name.contains("sky_harvester")) {
            SccAchievements.awardSkyHarvester(player);
        }
        if (name.contains("great_harvester") || name.contains("huge_harvester")) {
            SccAchievements.awardGreatHarvester(player);
        }
        if (name.contains("stellar_distributor")) {
            SccAchievements.awardDistributor(player);
        }
        if (name.contains("stellar_cradle")) {
            SccAchievements.awardCradle(player);
        }
        if (name.contains("wireless_transmitter") || name.contains("network_antenna")) {
            SccAchievements.awardWireless(player);
        }
        if (name.contains("wormhole")) {
            SccAchievements.awardWormhole(player);
        }
        if (name.contains("vault") || name.contains("storage")) {
            SccAchievements.awardStorageBlock(player);
        }
    }

    @SubscribeEvent
    public void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (event == null || event.player == null || event.crafting == null) {
            return;
        }
        ItemStack stack = event.crafting;
        if (stack.getItem() instanceof ItemBlock) {
            Block block = ((ItemBlock) stack.getItem()).field_150939_a;
            if (BlockDesigns.paintable(block)) {
                SccAchievements.awardRoot(event.player);
            }
        }
    }
}
