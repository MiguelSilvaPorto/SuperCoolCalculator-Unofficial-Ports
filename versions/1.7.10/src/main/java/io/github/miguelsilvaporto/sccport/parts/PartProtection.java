/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Protection events for breaking and placing blocks, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/DestructorCatch.java and WrenchItem protection checks.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.world.BlockEvent;

import com.mojang.authlib.GameProfile;

/** Fires the standard Forge break/place events for the wrench and the machines. */
public final class PartProtection {

    private static final UUID FAKE_UUID = UUID.fromString("6f2f4b9a-4a12-4da7-8f09-2b7c5a3d6e11");
    private static final GameProfile FAKE_PROFILE = new GameProfile(FAKE_UUID, "[SCC]");

    private PartProtection() {}

    /** True when no protection mod forbids breaking the block. */
    public static boolean canBreak(World world, int x, int y, int z, Block block, int metadata, EntityPlayer player,
        ItemStack tool) {
        if (!(world instanceof WorldServer) || block == null) {
            return true;
        }
        FakePlayer fake = null;
        EntityPlayer actor = player;
        try {
            if (actor == null) {
                fake = FakePlayerFactory.get((WorldServer) world, FAKE_PROFILE);
                actor = fake;
            }
            // Only the stand-in gets the tool into its hand; a real player holds it and slot 0 is his own.
            if (tool != null && fake != null) {
                actor.inventory.setInventorySlotContents(0, tool.copy());
                actor.inventory.currentItem = 0;
            }
            BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(x, y, z, world, block, metadata, actor);
            MinecraftForge.EVENT_BUS.post(event);
            return !event.isCanceled();
        } catch (Throwable ignored) {
            return true;
        } finally {
            if (fake != null) {
                try {
                    fake.inventory.setInventorySlotContents(0, null);
                    fake.inventory.currentItem = 0;
                } catch (Throwable ignored) {
                    // Best effort cleanup of the shared fake player.
                }
            }
        }
    }

    /** True when no protection mod forbids placing a block at the position. */
    public static boolean canPlace(World world, int x, int y, int z, Block placedAgainst, EntityPlayer player,
        ItemStack itemInHand) {
        if (!(world instanceof WorldServer)) {
            return true;
        }
        FakePlayer fake = null;
        EntityPlayer actor = player;
        try {
            if (actor == null) {
                fake = FakePlayerFactory.get((WorldServer) world, FAKE_PROFILE);
                actor = fake;
            }
            if (itemInHand != null && fake != null) {
                actor.inventory.setInventorySlotContents(0, itemInHand.copy());
                actor.inventory.currentItem = 0;
            }
            BlockSnapshot snapshot = BlockSnapshot.getBlockSnapshot(world, x, y, z);
            BlockEvent.PlaceEvent event = new BlockEvent.PlaceEvent(snapshot, placedAgainst, actor);
            MinecraftForge.EVENT_BUS.post(event);
            return !event.isCanceled();
        } catch (Throwable ignored) {
            return true;
        } finally {
            if (fake != null) {
                try {
                    fake.inventory.setInventorySlotContents(0, null);
                    fake.inventory.currentItem = 0;
                } catch (Throwable ignored) {
                    // Best effort cleanup.
                }
            }
        }
    }
}
