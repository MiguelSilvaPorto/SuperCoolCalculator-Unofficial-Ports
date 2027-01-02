package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.ItemMonitor;
import io.github.miguelsilvaporto.sccport.terminal.ItemTerminalPanel;
import io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage;

/**
 * The one list of blocks that belong to a cable network. The server scans and the client draws
 * through {@link #isNetworkBlock(Block)}, so a new kind of network block only has to be added
 * here and both sides follow the same rule.
 */
public final class NetworkBlocks {

    private NetworkBlocks() {}

    /** True while a part for a cable block is in the hand: with it a click on a cable or connector builds. */
    public static boolean holdsPart(EntityPlayer player) {
        ItemStack held = player == null ? null : player.getCurrentEquippedItem();
        return held != null && (held.getItem() instanceof ItemCable || held.getItem() instanceof ItemStorageConnector
            || held.getItem() instanceof ItemTerminalPanel
            || held.getItem() instanceof ItemMonitor
            || held.getItem() instanceof io.github.miguelsilvaporto.sccport.security.ItemSecurityTerminal);
    }

    /** True when the clicked block or the one before its side can take a part into itself. */
    public static boolean takesPart(World world, int x, int y, int z, int side) {
        ForgeDirection direction = ForgeDirection.getOrientation(side);
        return hostsParts(world.getBlock(x, y, z))
            || hostsParts(world.getBlock(x + direction.offsetX, y + direction.offsetY, z + direction.offsetZ));
    }

    private static boolean hostsParts(Block block) {
        return block instanceof BlockCable || block instanceof BlockStorageConnector;
    }

    /**
     * A click opens the window of a machine whatever is in the hand; a cable or connector goes onto it with Shift. The
     * empty side of a cable has no window, so there it is placed without Shift too.
     */
    public static boolean placesPart(EntityPlayer player) {
        ItemStack held = player == null ? null : player.getCurrentEquippedItem();
        return held != null && player.isSneaking()
            && (held.getItem() instanceof ItemCable || held.getItem() instanceof ItemStorageConnector
                || held.getItem() instanceof ItemTerminalPanel
                || held.getItem() instanceof ItemMonitor
                || held.getItem() instanceof io.github.miguelsilvaporto.sccport.facade.FacadeItem
                || held.getItem() instanceof io.github.miguelsilvaporto.sccport.security.ItemSecurityTerminal);
    }

    /** True for a tool of this mod that does its work on the clicked block, which then keeps its window shut. */
    public static boolean isUsedOnBlocks(ItemStack held) {
        if (held == null) {
            return false;
        }
        net.minecraft.item.Item item = held.getItem();
        return item instanceof io.github.miguelsilvaporto.sccport.tier.TierUpgradeItem
            || item instanceof io.github.miguelsilvaporto.sccport.parts.ItemWrench
            || item instanceof io.github.miguelsilvaporto.sccport.parts.ItemSettingsCard
            || item instanceof io.github.miguelsilvaporto.sccport.parts.ItemNetworkTool;
    }

    /**
     * True for a block a cable joins and the network runs through: every network block, the cores of the forge and the
     * cradle, and the floor of a formed structure, whose parts stand for their core as in the original.
     */
    public static boolean isNode(Block block, int metadata) {
        if (block instanceof BlockCrafterLattice || block instanceof BlockCrafterSpire) {
            return io.github.miguelsilvaporto.sccport.crafter.CrafterMeta.formed(metadata);
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame) {
            return io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame.isFormed(metadata);
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMirror) {
            return io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMirror.isFormed(metadata);
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.cradle.BlockCradleDeck) {
            return io.github.miguelsilvaporto.sccport.cradle.BlockCradleDeck.isFormed(metadata);
        }
        return isNetworkBlock(block) || block instanceof io.github.miguelsilvaporto.sccport.forge.BlockStarForge
            || block instanceof io.github.miguelsilvaporto.sccport.cradle.BlockStellarCradle;
    }

    public static boolean isNetworkBlock(Block block) {
        return block instanceof BlockCable || block instanceof BlockStorageConnector
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockInterface
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockRequester
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockItemCollector
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockConstructor
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockDestructor
            || block instanceof BlockStorageTerminal
            || block instanceof BlockCraftingTerminal
            || block instanceof BlockTerminalPanel
            || block instanceof io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal
            || block instanceof BlockTransferCalculator
            || block instanceof BlockProcessingCalculator
            || block instanceof BlockBreakingCalculator
            || block instanceof BlockCalculatorController
            || block instanceof BlockVaultStorage
            || block instanceof BlockNetworkAntenna
            || block instanceof BlockWirelessTransmitter
            || block instanceof BlockWirelessReceiver
            || block instanceof io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate
            || block instanceof BlockMonitor
            || block instanceof BlockCalculationCrafter
            || block instanceof BlockCrafterLattice
            || block instanceof BlockCrafterSpire
            || block instanceof BlockSkyHarvester
            || block instanceof BlockStarQuarry
            || block instanceof BlockStellarDistributor
            || block instanceof io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket
            || block instanceof io.github.miguelsilvaporto.sccport.gravity.BlockGravityLift
            || block instanceof io.github.miguelsilvaporto.sccport.cradle.BlockMiniSun
            || block instanceof BlockLogicCalculator
            || block instanceof BlockJobAccelerator
            || block instanceof io.github.miguelsilvaporto.sccport.growth.BlockGrowthCalculator
            || block instanceof io.github.miguelsilvaporto.sccport.cosmos.BlockChronoDial
            || block instanceof io.github.miguelsilvaporto.sccport.cosmos.BlockObservatory;
    }
}
