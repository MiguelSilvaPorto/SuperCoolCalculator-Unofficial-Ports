/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pinned job slot gesture adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/MonitorSlotGesture.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;

/** Sneak + right-click on a Calculator/Crafting Monitor cycles slot Auto, 1..9. */
public final class MonitorSlotGesture {

    private MonitorSlotGesture() {}

    public static int next(int current) {
        int safe = Math.max(0, Math.min(MonitorSlots.MAX_SLOT, current));
        return (safe + 1) % (MonitorSlots.MAX_SLOT + 1);
    }

    public static void cycle(MonitorSlots.Slotted monitor, World world, int x, int y, int z, EntityPlayer player) {
        if (monitor == null) {
            return;
        }
        int next = next(monitor.slot());
        monitor.setSlot(next);
        if (world != null && player != null) {
            world.playSoundAtEntity(player, SccPort.MODID + ":ui_click", 0.45F, next == 0 ? 1.0F : 1.3F);
        }
        if (player != null) {
            SccNotices.actionBar(
                player,
                next == 0 ? new ChatComponentTranslation("scc.msg.monitor.slot.auto")
                    : new ChatComponentTranslation("scc.msg.monitor.slot", Integer.valueOf(next)));
        }
    }
}
