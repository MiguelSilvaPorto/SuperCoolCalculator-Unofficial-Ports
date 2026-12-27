package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage;

/**
 * The one list of blocks that belong to a cable network. The server scans and the client draws
 * through {@link #isNetworkBlock(Block)}, so a new kind of network block only has to be added
 * here and both sides follow the same rule.
 */
public final class NetworkBlocks {

    private NetworkBlocks() {}

    /** With a cable or a connector in the hand a click places it, as in the original, and opens no window. */
    public static boolean placesPart(EntityPlayer player) {
        ItemStack held = player == null ? null : player.getCurrentEquippedItem();
        return held != null && (held.getItem() instanceof ItemCable || held.getItem() instanceof ItemStorageConnector);
    }

    public static boolean isNetworkBlock(Block block) {
        return block instanceof BlockCable || block instanceof BlockStorageConnector
            || block instanceof BlockStorageTerminal
            || block instanceof BlockTransferCalculator
            || block instanceof BlockCalculatorController
            || block instanceof BlockVaultStorage
            || block instanceof BlockSkyHarvester
            || block instanceof BlockStarQuarry;
    }
}
