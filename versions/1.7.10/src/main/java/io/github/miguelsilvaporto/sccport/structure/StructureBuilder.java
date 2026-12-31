package io.github.miguelsilvaporto.sccport.structure;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Builds a multiblock from its core: a right click on the core with a part in the hand puts that part where the next
 * one is missing, and the game repeats the click while the button is held. Nobody has to climb for the tower.
 * An idea of this port; the original only shows where the parts belong.
 */
public final class StructureBuilder {

    /** The game repeats a held button every 4 ticks. */
    private static final long HELD = 8L;

    /** Tries to put the part at an offset from the core. */
    interface Placer {

        boolean place(int dx, int dy, int dz);
    }

    private static final class Last {

        int x;
        int y;
        int z;
        long time;
    }

    private final Map<EntityPlayer, Last> last = new WeakHashMap<EntityPlayer, Last>();

    /** @return the part that was placed, or null when none of this kind is missing or no free place takes it */
    static StructureRequirement placeNext(StructureSurvey survey, StructurePartKind part, Placer placer) {
        for (StructureRequirement missing : survey.missing()) {
            if (missing.kind() == part && survey.supports(missing)
                && placer.place(missing.dx(), missing.dy(), missing.dz())) {
                return missing;
            }
        }
        return null;
    }

    /** @return the kind of part this item is in a structure of this size, or null */
    public static StructurePartKind part(StructureKind kind, int size, Item held) {
        if (held != null) {
            for (StructureRequirement each : kind.requirements(size)) {
                if (each.kind()
                    .item() == held) {
                    return each.kind();
                }
            }
        }
        return null;
    }

    /** Late, so that a mod that protects the core has already said no. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onClick(PlayerInteractEvent event) {
        final EntityPlayer player = event.entityPlayer;
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || player == null
            || player.worldObj == null
            || player.worldObj.isRemote
            || player.isSneaking()
            || event.useBlock == Event.Result.DENY) {
            return;
        }
        final World world = player.worldObj;
        final int x = event.x;
        final int y = event.y;
        final int z = event.z;
        Block core = world.getBlock(x, y, z);
        StructureKind kind = StructureKind.ofCore(core);
        if (kind == null) {
            return;
        }
        int size = kind.sizeOf(core);
        ItemStack held = player.getCurrentEquippedItem();
        StructurePartKind part = held == null ? null : part(kind, size, held.getItem());
        boolean placed = part != null
            && placeNext(kind.survey(StructureWorld.of(world), x, y, z, size, 0), part, new Placer() {

                @Override
                public boolean place(int dx, int dy, int dz) {
                    return put(player, world, x + dx, y + dy, z + dz);
                }
            }) != null;
        long now = world.getTotalWorldTime();
        Last before = last.get(player);
        // The button is still held after the last part: that must not open the window of the finished machine.
        boolean still = before != null && before.x == x
            && before.y == y
            && before.z == z
            && now - before.time >= 0L
            && now - before.time <= HELD;
        if (!placed && !still) {
            return;
        }
        if (before == null) {
            before = new Last();
            last.put(player, before);
        }
        before.x = x;
        before.y = y;
        before.z = z;
        before.time = now;
        event.setCanceled(true);
    }

    /** Exactly as if the player had placed it there, with everything other mods have to say about it. */
    private static boolean put(EntityPlayer player, World world, int x, int y, int z) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.stackSize <= 0
            || y < 0
            || y >= world.getHeight()
            || !world.blockExists(x, y, z)
            || !world.getBlock(x, y, z)
                .isReplaceable(world, x, y, z)) {
            return false;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null && server.isBlockProtected(world, x, y, z, player)) {
            return false;
        }
        int count = held.stackSize;
        boolean placed = ForgeHooks.onPlaceItemIntoWorld(held, player, world, x, y, z, 1, 0.5F, 0.5F, 0.5F);
        if (player.capabilities.isCreativeMode) {
            held.stackSize = count;
        }
        return placed;
    }
}
