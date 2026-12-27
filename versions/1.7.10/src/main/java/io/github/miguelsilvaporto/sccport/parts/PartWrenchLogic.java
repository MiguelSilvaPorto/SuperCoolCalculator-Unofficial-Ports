/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wrench rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), WrenchItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Turning and dismantling rules of the Wrench. */
public final class PartWrenchLogic {

    private PartWrenchLogic() {}

    public static boolean isPartBlock(Block block) {
        return block instanceof BlockInterface || block instanceof BlockRequester
            || block instanceof BlockRedstoneEmitter
            || block instanceof BlockToggleBus
            || block instanceof BlockItemCollector
            || block instanceof BlockConstructor
            || block instanceof BlockDestructor;
    }

    public static boolean canTurn(Block block) {
        return block instanceof BlockInterface || block instanceof BlockRequester
            || block instanceof BlockWallRedstoneEmitter
            || block instanceof BlockConstructor
            || block instanceof BlockDestructor;
    }

    /** Returns the rotated metadata, or -1 when the block cannot be turned. */
    public static int turnedMeta(Block block, int metadata) {
        if (block instanceof BlockInterface || block instanceof BlockRequester) {
            int facing = BlockInterface.facingOf(metadata);
            int next = 2 + (((facing - 2) + 1) % 4);
            return (metadata & ~7) | next;
        }
        if (block instanceof BlockWallRedstoneEmitter) {
            int facing = BlockWallRedstoneEmitter.facingOf(metadata);
            int next = (facing + 1) % 6;
            return (metadata & ~7) | next;
        }
        if (block instanceof BlockConstructor || block instanceof BlockDestructor) {
            return (metadata & ~7) | PartFrontTurn.next(metadata, false);
        }
        return -1;
    }

    public static int facingOf(Block block, int metadata) {
        if (block instanceof BlockInterface || block instanceof BlockRequester) {
            return BlockInterface.facingOf(metadata);
        }
        if (block instanceof BlockWallRedstoneEmitter) {
            return BlockWallRedstoneEmitter.facingOf(metadata);
        }
        if (block instanceof BlockConstructor || block instanceof BlockDestructor) {
            return PartFrontTurn.facingOf(metadata);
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
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation(key, args));
        }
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
        world.setBlockMetadataWithNotify(x, y, z, turned, 3);
        NetworkCache.invalidate(world);
        int facing = facingOf(block, turned);
        if (player != null) {
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.msg.wrench.turned",
                    new ChatComponentTranslation(sideName(facing))));
        }
        return true;
    }

    public static boolean dismantle(World world, int x, int y, int z, EntityPlayer player) {
        if (world == null || player == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!isPartBlock(block)) {
            if (!world.isRemote) {
                say(player, "scc.msg.wrench.nothing");
            }
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        int metadata = world.getBlockMetadata(x, y, z);
        if (!PartProtection.canBreak(world, x, y, z, block, metadata, player, player.getCurrentEquippedItem())) {
            return false;
        }
        TileEntity tile = null;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
            tile = null;
        }
        ItemStack drop = PartBlockData.withTile(block, tile);
        // Remove the tile first so breakBlock cannot also drop its contents; the item carries them.
        world.removeTileEntity(x, y, z);
        world.setBlockToAir(x, y, z);
        NetworkCache.invalidate(world);
        boolean added = false;
        try {
            added = player.inventory.addItemStackToInventory(drop);
        } catch (Throwable ignored) {
            added = false;
        }
        if (!added) {
            EntityItem entity = new EntityItem(world, player.posX, player.posY, player.posZ, drop);
            entity.delayBeforeCanPickup = 0;
            world.spawnEntityInWorld(entity);
        }
        world.playSoundAtEntity(player, "random.pop", 0.3F, 1.0F);
        return true;
    }
}
