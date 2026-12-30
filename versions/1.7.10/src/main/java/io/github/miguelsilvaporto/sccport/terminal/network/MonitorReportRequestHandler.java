/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server handler of the Calculator Monitor "Network report" button.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCalculatorMonitor;
import io.github.miguelsilvaporto.sccport.terminal.MonitorActions;

public final class MonitorReportRequestHandler implements IMessageHandler<MonitorReportRequestMessage, IMessage> {

    private static final long REPORT_COOLDOWN_TICKS = 20L;
    private static final Map<EntityPlayerMP, Long> LAST_REPORT = Collections
        .synchronizedMap(new WeakHashMap<EntityPlayerMP, Long>());

    @Override
    public IMessage onMessage(MonitorReportRequestMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.worldObj == null || player.worldObj.isRemote) {
                return null;
            }
            Container open = player.openContainer;
            if (!(open instanceof ContainerCalculatorMonitor)) {
                return null;
            }
            ContainerCalculatorMonitor monitor = (ContainerCalculatorMonitor) open;
            if (monitor.getWorld() != player.worldObj || monitor.getX() != message.getX()
                || monitor.getY() != message.getY()
                || monitor.getZ() != message.getZ()
                || monitor.getSide() != message.getSide()
                || !monitor.canInteractWith(player)) {
                return null;
            }
            if (!SccSecurity.check(
                player,
                player.worldObj,
                message.getX(),
                message.getY(),
                message.getZ(),
                SccSecurity.Right.TAKE)) {
                return null;
            }
            if (!allowed(player, player.worldObj.getTotalWorldTime())) {
                return null;
            }
            MonitorActions.reportCalculator(
                player.worldObj,
                player,
                message.getX(),
                message.getY(),
                message.getZ(),
                message.getSide());
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL, "Ignoring invalid monitor report request", e);
        }
        return null;
    }

    private static boolean allowed(EntityPlayerMP player, long now) {
        synchronized (LAST_REPORT) {
            Long last = LAST_REPORT.get(player);
            if (last != null && now >= last.longValue() && now - last.longValue() < REPORT_COOLDOWN_TICKS) {
                return false;
            }
            LAST_REPORT.put(player, Long.valueOf(now));
            return true;
        }
    }
}
