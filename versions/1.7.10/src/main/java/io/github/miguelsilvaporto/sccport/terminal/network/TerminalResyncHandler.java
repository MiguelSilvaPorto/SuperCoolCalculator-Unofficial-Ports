package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/** Server side resync handler: sends the compressed full list again. */
public final class TerminalResyncHandler implements IMessageHandler<TerminalResyncMessage, IMessage> {

    @Override
    public IMessage onMessage(TerminalResyncMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) {
                return null;
            }
            if (!(player.openContainer instanceof ContainerTerminal)) {
                return null;
            }
            ContainerTerminal container = (ContainerTerminal) player.openContainer;
            if (!container.isServerSide()) {
                return null;
            }
            if (container.getX() != message.getX() || container.getY() != message.getY()
                || container.getZ() != message.getZ()) {
                return null;
            }
            if (!container.canInteractWith(player)) {
                return null;
            }
            if (!SccSecurity.check(
                player,
                container.getWorld(),
                container.getX(),
                container.getY(),
                container.getZ(),
                SccSecurity.Right.TAKE)) {
                return null;
            }
            container.sendFullList();
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL, "Ignoring invalid terminal resync request", e);
        }
        return null;
    }
}
