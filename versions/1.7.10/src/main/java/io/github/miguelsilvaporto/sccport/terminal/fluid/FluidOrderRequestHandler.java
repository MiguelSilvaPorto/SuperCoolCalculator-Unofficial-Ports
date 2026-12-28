package io.github.miguelsilvaporto.sccport.terminal.fluid;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.order.OrderServer;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/** Server handler of a fluid order from the terminal fluid view. */
public final class FluidOrderRequestHandler implements IMessageHandler<FluidOrderRequestMessage, IMessage> {

    @Override
    public IMessage onMessage(FluidOrderRequestMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || !(player.openContainer instanceof ContainerTerminal)) {
                return null;
            }
            ContainerTerminal container = (ContainerTerminal) player.openContainer;
            if (!container.isServerSide() || container.getX() != message.getX() || container.getY() != message.getY()
                || container.getZ() != message.getZ() || !container.canInteractWith(player)) {
                return null;
            }
            if (!message.isWellFormed(TerminalFluidCodec.REGISTRY)) {
                return null;
            }
            TerminalFluidKey key = message.getFluidKey(TerminalFluidCodec.REGISTRY);
            if (key == null || key.getFluid() == null) {
                return null;
            }
            World world = container.getWorld();
            if (world == null || world.isRemote) {
                return null;
            }
            FluidKey fluid = FluidKey.of(key.getFluid(), key.getTag());
            boolean started = OrderServer.startFluidOrder(
                world,
                message.getX(),
                message.getY(),
                message.getZ(),
                player,
                fluid,
                message.getAmount());
            if (started) {
                player.addChatMessage(
                    new ChatComponentTranslation(
                        "scc.msg.fluid.ordered",
                        Integer.valueOf(message.getAmount())));
            } else {
                player.addChatMessage(new ChatComponentTranslation("scc.msg.fluid.failed"));
            }
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid terminal fluid order", e);
        }
        return null;
    }
}
