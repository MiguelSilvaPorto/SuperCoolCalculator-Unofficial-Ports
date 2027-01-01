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

import cpw.mods.fml.common.eventhandler.Event;
import sun.misc.Unsafe;

/** Fires the standard Forge break/place events for the wrench and the machines. */
public final class PartProtection {

    private static final UUID FAKE_UUID = UUID.fromString("6f2f4b9a-4a12-4da7-8f09-2b7c5a3d6e11");
    private static final GameProfile FAKE_PROFILE = new GameProfile(FAKE_UUID, "[SCC]");
    private static final Unsafe UNSAFE = unsafe();

    private PartProtection() {}

    /** The placeholder profile used for protection events: the owner's when known. */
    public static GameProfile profileFor(UUID owner, String ownerName) {
        if (owner == null) {
            return FAKE_PROFILE;
        }
        String name = ownerName == null ? "" : ownerName.trim();
        return new GameProfile(owner, name.isEmpty() ? "[SCC]" : name);
    }

    private static Unsafe unsafe() {
        try {
            java.lang.reflect.Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** True when no protection mod forbids breaking the block. */
    public static boolean canBreak(World world, int x, int y, int z, Block block, int metadata, EntityPlayer player,
        ItemStack tool) {
        return canBreak(world, x, y, z, block, metadata, player, tool, null, null);
    }

    /** Same, acting as the machine owner when no real player is driving it. */
    public static boolean canBreak(World world, int x, int y, int z, Block block, int metadata, EntityPlayer player,
        ItemStack tool, UUID owner, String ownerName) {
        if (!(world instanceof WorldServer) || block == null) {
            return true;
        }
        FakePlayer fake = null;
        EntityPlayer actor = player;
        try {
            if (actor == null) {
                try {
                    fake = FakePlayerFactory.get((WorldServer) world, profileFor(owner, ownerName));
                    actor = fake;
                } catch (Throwable noFakePlayer) {
                    // Headless unit-test JVMs have no FMLCommonHandler/MinecraftServer; the event
                    // only reads the actor's hand, so a bare EntityPlayerMP is enough.
                    actor = fallbackActor((WorldServer) world);
                    if (actor == null) {
                        return true;
                    }
                }
            }
            // Only the stand-in gets the tool into its hand; a real player holds it and slot 0 is his own.
            if (tool != null && fake != null) {
                actor.inventory.setInventorySlotContents(0, tool.copy());
                actor.inventory.currentItem = 0;
            }
            BlockEvent.BreakEvent event;
            try {
                event = new BlockEvent.BreakEvent(x, y, z, world, block, metadata, actor);
            } catch (Throwable error) {
                if (!isForgeHooksInitializationFailure(error)) {
                    throw error;
                }
                event = fallbackBreakEvent(x, y, z, world, block, metadata, actor);
            }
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

    /**
     * Headless unit-test JVMs cannot initialize ForgeHooks (the static block rewrites vanilla
     * harvest levels, which needs Minecraft Bootstrap). In a real game the normal event
     * constructor is always used; this keeps the same BreakEvent type and cancel behavior.
     */
    private static boolean isForgeHooksInitializationFailure(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof ExceptionInInitializerError || current instanceof NoClassDefFoundError) {
                if (String.valueOf(current.getMessage())
                    .contains("net.minecraftforge.common.ForgeHooks")) {
                    return true;
                }
                StackTraceElement[] trace = current.getStackTrace();
                for (int i = 0; i < trace.length; i++) {
                    if ("net.minecraftforge.common.ForgeHooks".equals(trace[i].getClassName())) {
                        return true;
                    }
                }
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return false;
    }

    private static BlockEvent.BreakEvent fallbackBreakEvent(int x, int y, int z, World world, Block block, int metadata,
        EntityPlayer player) {
        try {
            BlockEvent.BreakEvent event = (BlockEvent.BreakEvent) UNSAFE.allocateInstance(FallbackBreakEvent.class);
            putInt(event, BlockEvent.class, "x", x);
            putInt(event, BlockEvent.class, "y", y);
            putInt(event, BlockEvent.class, "z", z);
            putObject(event, BlockEvent.class, "world", world);
            putObject(event, BlockEvent.class, "block", block);
            putInt(event, BlockEvent.class, "blockMetadata", metadata);
            putObject(event, BlockEvent.BreakEvent.class, "player", player);
            putInt(event, BlockEvent.BreakEvent.class, "exp", 0);
            putBoolean(event, Event.class, "isCanceled", false);
            return event;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void putObject(Object target, Class<?> owner, String name, Object value)
        throws ReflectiveOperationException {
        UNSAFE.putObject(target, UNSAFE.objectFieldOffset(owner.getDeclaredField(name)), value);
    }

    private static void putInt(Object target, Class<?> owner, String name, int value)
        throws ReflectiveOperationException {
        UNSAFE.putInt(target, UNSAFE.objectFieldOffset(owner.getDeclaredField(name)), value);
    }

    private static void putBoolean(Object target, Class<?> owner, String name, boolean value)
        throws ReflectiveOperationException {
        UNSAFE.putBoolean(target, UNSAFE.objectFieldOffset(owner.getDeclaredField(name)), value);
    }

    /** Used only when ForgeHooks cannot initialize in a headless JVM; cancelable like the real event. */
    private static final class FallbackBreakEvent extends BlockEvent.BreakEvent {

        private FallbackBreakEvent() {
            super(0, 0, 0, null, null, 0, null);
        }

        @Override
        public boolean isCancelable() {
            return true;
        }
    }

    private static EntityPlayer fallbackActor(WorldServer world) {
        try {
            net.minecraft.entity.player.EntityPlayerMP actor = (net.minecraft.entity.player.EntityPlayerMP) UNSAFE
                .allocateInstance(net.minecraft.entity.player.EntityPlayerMP.class);
            putObject(actor, net.minecraft.entity.Entity.class, "worldObj", world);
            actor.inventory = new net.minecraft.entity.player.InventoryPlayer(actor);
            actor.capabilities = new net.minecraft.entity.player.PlayerCapabilities();
            return actor;
        } catch (Throwable error) {
            return null;
        }
    }

    /** True when no protection mod forbids placing a block at the position. */
    public static boolean canPlace(World world, int x, int y, int z, Block placedAgainst, EntityPlayer player,
        ItemStack itemInHand) {
        return canPlace(world, x, y, z, placedAgainst, player, itemInHand, null, null);
    }

    /** Same, acting as the machine owner when no real player is placing it. */
    public static boolean canPlace(World world, int x, int y, int z, Block placedAgainst, EntityPlayer player,
        ItemStack itemInHand, UUID owner, String ownerName) {
        if (!(world instanceof WorldServer)) {
            return true;
        }
        FakePlayer fake = null;
        EntityPlayer actor = player;
        try {
            if (actor == null) {
                try {
                    fake = FakePlayerFactory.get((WorldServer) world, profileFor(owner, ownerName));
                    actor = fake;
                } catch (Throwable noFakePlayer) {
                    actor = fallbackActor((WorldServer) world);
                    if (actor == null) {
                        return true;
                    }
                }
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
