/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server entry point of the extra terminal bar requests. Everything is validated again here:
 * the open container, its position, distance, rights of the Security Terminal and the packet.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.HoleService;
import io.github.miguelsilvaporto.sccport.terminal.MachineOverview;
import io.github.miguelsilvaporto.sccport.terminal.NetCheck;
import io.github.miguelsilvaporto.sccport.terminal.TerminalInventoryStore;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTool;
import io.github.miguelsilvaporto.sccport.terminal.TerminalToolThrottle;

/** Server handler of store inventory, network check, machine overview and black hole requests. */
public final class TerminalToolHandler implements IMessageHandler<TerminalToolMessage, IMessage> {

    private static final int SLOT_NET_CHECK = 0;
    private static final int SLOT_MACHINES = 1;
    private static final TerminalToolThrottle THROTTLE = new TerminalToolThrottle(20L, 10L);

    @Override
    public IMessage onMessage(TerminalToolMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || !(player.openContainer instanceof ContainerTerminal)) {
                return null;
            }
            ContainerTerminal container = (ContainerTerminal) player.openContainer;
            if (!container.isServerSide() || !container.canInteractWith(player)) {
                return null;
            }
            if (container.getX() != message.getX() || container.getY() != message.getY()
                || container.getZ() != message.getZ()) {
                return null;
            }
            if (!container.allowRequest()) {
                return null;
            }
            World world = container.getWorld();
            if (world == null || world.isRemote) {
                return null;
            }
            int op = message.getOp();
            if (op == TerminalTool.OP_STORE_INVENTORY) {
                if (!SccSecurity
                    .check(player, world, message.getX(), message.getY(), message.getZ(), SccSecurity.Right.PUT)) {
                    return null;
                }
                NetworkView view = NetworkCache.view(world, message.getX(), message.getY(), message.getZ());
                if (view == null) {
                    player.addChatMessage(new ChatComponentTranslation("scc.netcheck.nonet"));
                    return null;
                }
                TerminalInventoryStore.storeAndTell(player, view);
                container.networkTouched();
                return null;
            }
            if (op == TerminalTool.OP_NET_CHECK) {
                if (!SccSecurity
                    .check(player, world, message.getX(), message.getY(), message.getZ(), SccSecurity.Right.TAKE)) {
                    return null;
                }
                if (!THROTTLE.allow(player.getUniqueID(), SLOT_NET_CHECK, world.getTotalWorldTime())) {
                    return null;
                }
                NetworkView view = NetworkCache.view(world, message.getX(), message.getY(), message.getZ());
                List<NetCheck.Entry> entries = view == null ? Collections.<NetCheck.Entry>emptyList()
                    : NetCheck.collect(NetCheck.fromWorld(world, view));
                SccPort.network.sendTo(
                    NetCheckReplyMessage.of(
                        message.getX(),
                        message.getY(),
                        message.getZ(),
                        view == null ? -1 : view.nodeCount(),
                        entries),
                    player);
                return null;
            }
            if (op == TerminalTool.OP_MACHINE_OVERVIEW) {
                if (!SccSecurity
                    .check(player, world, message.getX(), message.getY(), message.getZ(), SccSecurity.Right.TAKE)) {
                    return null;
                }
                if (!THROTTLE.allow(player.getUniqueID(), SLOT_MACHINES, world.getTotalWorldTime())) {
                    return null;
                }
                NetworkView view = NetworkCache.view(world, message.getX(), message.getY(), message.getZ());
                List<MachineOverview.Row> rows = view == null ? Collections.<MachineOverview.Row>emptyList()
                    : MachineOverview.collect(world, view);
                boolean truncated = view != null && view.truncated();
                SccPort.network.sendTo(
                    MachineOverviewReplyMessage
                        .of(message.getX(), message.getY(), message.getZ(), view != null, truncated, rows),
                    player);
                return null;
            }
            if (op == TerminalTool.OP_HOLE_ASK || op == TerminalTool.OP_HOLE_DUMP) {
                HoleService.serve(player, container, message);
                return null;
            }
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid terminal tool request", e);
        }
        return null;
    }
}
