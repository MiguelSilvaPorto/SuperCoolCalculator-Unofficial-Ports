/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wrench rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), WrenchItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.MonitorWalls;

/** Turning and dismantling rules of the Wrench. */
public final class PartWrenchLogic {

    private PartWrenchLogic() {}

    public static boolean isPartBlock(Block block) {
        return isOwnBlock(block);
    }

    /** True for every block registered by the SCC mods (and their unregistered test instances). */
    public static boolean isOwnBlock(Block block) {
        if (block == null) {
            return false;
        }
        try {
            Object name = Block.blockRegistry.getNameForObject(block);
            if (name != null) {
                String id = String.valueOf(name);
                int colon = id.indexOf(':');
                String namespace = colon < 0 ? id : id.substring(0, colon);
                return namespace.equals("scc") || namespace.startsWith("scc_");
            }
        } catch (Throwable ignored) {
            // Fall through to the class check for test/pre-registration instances.
        }
        String className = block.getClass()
            .getName();
        return className.startsWith("io.github.miguelsilvaporto.sccport.") && className.indexOf('$') < 0;
    }

    public static boolean canTurn(Block block) {
        if (block == null) {
            return false;
        }
        return block instanceof BlockInterface || block instanceof BlockRequester
            || block instanceof BlockStorageTerminal
            || block instanceof BlockBreakingCalculator
            || block instanceof BlockStarQuarry
            || block instanceof BlockStarAnvil
            || block instanceof BlockStorageConnector
            || block instanceof BlockWallRedstoneEmitter
            || block instanceof BlockMonitor
            || block instanceof BlockTerminalPanel
            || block instanceof BlockSecurityTerminal
            || block instanceof BlockProcessingCalculator
            || block instanceof BlockTransferCalculator
            || block instanceof BlockConstructor
            || block instanceof BlockDestructor;
    }

    /** Returns the rotated metadata, or -1 when the block cannot be turned. */
    public static int turnedMeta(Block block, int metadata) {
        if (block == null) {
            return -1;
        }
        if (block instanceof BlockInterface || block instanceof BlockRequester) {
            return turnHorizontal(metadata, BlockInterface.facingOf(metadata));
        }
        if (block instanceof BlockStorageTerminal) {
            return turnHorizontal(metadata, BlockStorageTerminal.facingOf(metadata));
        }
        if (block instanceof BlockBreakingCalculator) {
            return turnHorizontal(metadata, BlockBreakingCalculator.facingOf(metadata));
        }
        if (block instanceof BlockStorageConnector) {
            return turnSix(metadata, ConnectorState.normalizeFacing(metadata));
        }
        if (block instanceof BlockWallRedstoneEmitter) {
            return turnSix(metadata, BlockWallRedstoneEmitter.facingOf(metadata));
        }
        if (block instanceof BlockMonitor) {
            return turnSix(metadata, BlockMonitor.facingOf(metadata));
        }
        if (block instanceof BlockTerminalPanel) {
            return turnSix(metadata, BlockTerminalPanel.facingOf(metadata));
        }
        if (block instanceof BlockSecurityTerminal) {
            return turnSix(metadata, BlockSecurityTerminal.facingOf(metadata));
        }
        if (block instanceof BlockProcessingCalculator) {
            return turnSix(metadata, BlockProcessingCalculator.facingOf(metadata));
        }
        if (block instanceof BlockTransferCalculator) {
            return turnSix(metadata, BlockTransferCalculator.facingOf(metadata));
        }
        if (block instanceof BlockConstructor || block instanceof BlockDestructor) {
            return turnSix(metadata, PartFrontTurn.facingOf(metadata));
        }
        if (block instanceof BlockStarQuarry) {
            int facing = metadata & 3;
            int next;
            switch (facing) {
                case 0:
                    next = 2;
                    break;
                case 2:
                    next = 3;
                    break;
                case 3:
                    next = 1;
                    break;
                default:
                    next = 0;
                    break;
            }
            return (metadata & ~3) | next;
        }
        if (block instanceof BlockStarAnvil) {
            int facing = metadata & 3;
            int next;
            switch (facing) {
                case 0:
                    next = 1;
                    break;
                case 1:
                    next = 3;
                    break;
                case 2:
                    next = 0;
                    break;
                default:
                    next = 2;
                    break;
            }
            return (metadata & ~3) | next;
        }
        return -1;
    }

    private static int turnHorizontal(int metadata, int facing) {
        int next = 2 + ((facing - 2 + 1) % 4);
        return (metadata & ~7) | next;
    }

    private static int turnSix(int metadata, int facing) {
        int next = (facing + 1) % 6;
        return (metadata & ~7) | next;
    }

    /** Front direction as a ForgeDirection ordinal (0..5); -1 when the block has no front. */
    public static int facingOf(Block block, int metadata) {
        if (block == null) {
            return -1;
        }
        if (block instanceof BlockInterface || block instanceof BlockRequester) {
            return BlockInterface.facingOf(metadata);
        }
        if (block instanceof BlockStorageTerminal) {
            return BlockStorageTerminal.facingOf(metadata);
        }
        if (block instanceof BlockBreakingCalculator) {
            return BlockBreakingCalculator.facingOf(metadata);
        }
        if (block instanceof BlockStorageConnector) {
            return ConnectorState.normalizeFacing(metadata);
        }
        if (block instanceof BlockWallRedstoneEmitter) {
            return BlockWallRedstoneEmitter.facingOf(metadata);
        }
        if (block instanceof BlockMonitor) {
            return BlockMonitor.facingOf(metadata);
        }
        if (block instanceof BlockTerminalPanel) {
            return BlockTerminalPanel.facingOf(metadata);
        }
        if (block instanceof BlockSecurityTerminal) {
            return BlockSecurityTerminal.facingOf(metadata);
        }
        if (block instanceof BlockProcessingCalculator) {
            return BlockProcessingCalculator.facingOf(metadata);
        }
        if (block instanceof BlockTransferCalculator) {
            return BlockTransferCalculator.facingOf(metadata);
        }
        if (block instanceof BlockConstructor || block instanceof BlockDestructor) {
            return PartFrontTurn.facingOf(metadata);
        }
        if (block instanceof BlockStarQuarry) {
            return BlockStarQuarry.facingSide(metadata & 3);
        }
        if (block instanceof BlockStarAnvil) {
            switch (metadata & 3) {
                case 0:
                    return 3; // south
                case 1:
                    return 4; // west
                case 2:
                    return 2; // north
                default:
                    return 5; // east
            }
        }
        return -1;
    }

    public static String sideName(int facing) {
        switch (facing) {
            case 0:
                return "scc.side.down";
            case 1:
                return "scc.side.up";
            case 3:
                return "scc.side.south";
            case 4:
                return "scc.side.west";
            case 5:
                return "scc.side.east";
            default:
                return "scc.side.north";
        }
    }

    private static void say(EntityPlayer player, String key, Object... args) {
        SccNotices.actionBar(player, key, args);
    }

    public static boolean turn(World world, int x, int y, int z, EntityPlayer player) {
        if (world == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        int metadata = world.getBlockMetadata(x, y, z);
        int turned = turnedMeta(block, metadata);
        if (turned < 0 || turned == metadata) {
            if (!world.isRemote) {
                say(player, "scc.msg.wrench.noturn");
            }
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!SccSecurity.checkNear(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return true;
        }
        world.setBlockMetadataWithNotify(x, y, z, turned, 3);
        NetworkCache.invalidate(world);
        afterTurn(world, x, y, z, block, turned);
        int facing = facingOf(block, turned);
        if (player != null) {
            SccNotices.actionBar(player, "scc.msg.wrench.turned", new ChatComponentTranslation(sideName(facing)));
        }
        return true;
    }

    private static void afterTurn(World world, int x, int y, int z, Block block, int metadata) {
        TileEntity tile;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
            tile = null;
        }
        if (block instanceof BlockStorageConnector && tile instanceof TileEntityStorageConnector) {
            TileEntityStorageConnector connector = (TileEntityStorageConnector) tile;
            connector.setFacing(ConnectorState.normalizeFacing(metadata));
            connector.markChanged();
        } else if (block instanceof BlockStarQuarry && tile instanceof TileEntityStarQuarry) {
            TileEntityStarQuarry quarry = (TileEntityStarQuarry) tile;
            quarry.core()
                .setFacing(BlockStarQuarry.facingOf(metadata));
            quarry.syncNow();
        } else if (block instanceof BlockProcessingCalculator && tile instanceof TileEntityProcessingCalculator) {
            ((TileEntityProcessingCalculator) tile).wake();
        } else if (block instanceof BlockTransferCalculator && tile instanceof TileEntityTransferCalculator) {
            ((TileEntityTransferCalculator) tile).wake();
        } else if (block instanceof BlockBreakingCalculator && tile instanceof TileEntityBreakingCalculator) {
            ((TileEntityBreakingCalculator) tile).wake();
        }
        if (block instanceof BlockMonitor) {
            MonitorWalls.changed();
        }
    }

    public static boolean dismantle(World world, int x, int y, int z, EntityPlayer player) {
        return dismantle(world, x, y, z, player, -1, 0.5F, 0.5F, 0.5F);
    }

    public static boolean dismantle(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!isOwnBlock(block)) {
            if (!world.isRemote) {
                say(player, "scc.msg.wrench.nothing");
            }
            return false;
        }
        if (block.getBlockHardness(world, x, y, z) < 0.0F) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!SccSecurity.checkBreak(player, world, x, y, z, world.getTileEntity(x, y, z))) {
            return true;
        }
        int metadata = world.getBlockMetadata(x, y, z);
        ItemStack tool = player.getCurrentEquippedItem();
        if (!(block instanceof BlockCable)) {
            TileEntity hostTile = null;
            try {
                if (world.blockExists(x, y, z)) {
                    hostTile = world.getTileEntity(x, y, z);
                }
            } catch (Throwable ignored) {
                SccLog.warning(
                    SccLog.Part.NETWORK,
                    "PartWrenchLogic.dismantle",
                    "Could not read the block tile entity before dismantling its facade",
                    ignored);
                hostTile = null;
            }
            if (hostTile instanceof FacadeHost && ((FacadeHost) hostTile).hasFacade()) {
                if (!PartProtection.canBreak(world, x, y, z, block, metadata, player, tool)) {
                    return false;
                }
                FacadeHost host = (FacadeHost) hostTile;
                Block facadeBlock = host.facadeBlock();
                int facadeMeta = host.facadeMeta();
                host.clearFacade();
                if (facadeBlock != null) {
                    PlayerItems.give(player, FacadeItem.of(facadeBlock, facadeMeta));
                }
                world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 0.8F, 1.0F);
                say(player, "scc.msg.wrench.facade");
                return true;
            }
        }
        if (block instanceof BlockCable) {
            TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
            if (cable != null && cable.hasFacade()) {
                if (!PartProtection.canBreak(world, x, y, z, block, metadata, player, tool)) {
                    return false;
                }
                Block facadeBlock = cable.facadeBlock();
                int facadeMeta = cable.facadeMeta();
                if (!BlockCable.applyCovered(world, x, y, z, false)) {
                    return false;
                }
                TileEntityCable after = BlockCable.cableAt(world, x, y, z);
                if (after != null) {
                    after.clearFacade();
                    after.markPartChanged();
                }
                PlayerItems.give(player, FacadeItem.of(facadeBlock, facadeMeta));
                SccStory.recordAt(world, x, y, z, SccStory.Kind.WRENCH_DISMANTLED, x, y, z, "facade");
                world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 0.8F, 1.0F);
                say(player, "scc.msg.wrench.facade");
                return true;
            }
            if (cable != null && side >= 0 && side < 6) {
                int part = BlockCable.hitPartLocal(cable, BlockCable.hasCable(metadata), side, hitX, hitY, hitZ);
                if (part >= 0 && (cable.getPart(part) != null || cable.getPanel(part) != null)) {
                    if (!PartProtection.canBreak(world, x, y, z, block, metadata, player, tool)) {
                        return false;
                    }
                    List<ItemStack> direct = WrenchDrops.begin();
                    boolean taken;
                    try {
                        taken = ((BlockCable) block).takePart(world, x, y, z, part, player, true);
                    } finally {
                        WrenchDrops.end();
                    }
                    if (!taken) {
                        return false;
                    }
                    giveAll(player, direct);
                    SccStory.recordAt(world, x, y, z, SccStory.Kind.WRENCH_DISMANTLED, x, y, z, String.valueOf(block));
                    playBreakSound(world, x, y, z, block);
                    return true;
                }
            }
        }
        if (!PartProtection.canBreak(world, x, y, z, block, metadata, player, tool)) {
            return false;
        }
        List<ItemStack> direct = WrenchDrops.begin();
        List<ItemStack> collected = new ArrayList<ItemStack>();
        boolean removed;
        try {
            block.onBlockHarvested(world, x, y, z, metadata, player);
            collect(collected, block.getDrops(world, x, y, z, metadata, 0));
            removed = world.setBlockToAir(x, y, z);
        } finally {
            WrenchDrops.end();
        }
        if (!removed) {
            return false;
        }
        collect(collected, direct);
        SccStory.recordAt(world, x, y, z, SccStory.Kind.WRENCH_DISMANTLED, x, y, z, String.valueOf(block));
        NetworkCache.invalidate(world);
        playBreakSound(world, x, y, z, block);
        giveAll(player, collected);
        return true;
    }

    private static void collect(List<ItemStack> out, List<ItemStack> stacks) {
        if (stacks == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                out.add(stack.copy());
            }
        }
    }

    private static void giveAll(EntityPlayer player, List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            PlayerItems.give(player, stack);
        }
    }

    private static void playBreakSound(World world, int x, int y, int z, Block block) {
        String sound = "dig.stone";
        if (block.stepSound != null) {
            sound = block.stepSound.getBreakSound();
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, sound, 0.9F, 1.0F);
    }
}
