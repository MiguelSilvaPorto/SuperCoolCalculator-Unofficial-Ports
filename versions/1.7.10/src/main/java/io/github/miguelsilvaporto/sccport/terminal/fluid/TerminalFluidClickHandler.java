package io.github.miguelsilvaporto.sccport.terminal.fluid;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSounds;

/** Server side fluid click handler. Everything is validated again on the server. */
public final class TerminalFluidClickHandler implements IMessageHandler<TerminalFluidClickMessage, IMessage> {

    @Override
    public IMessage onMessage(TerminalFluidClickMessage message, MessageContext ctx) {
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
            if (!container.allowRequest() || !container.canInteractWith(player)) {
                return null;
            }
            if (!message.isWellFormed(TerminalFluidCodec.REGISTRY)) {
                return null;
            }
            TerminalFluidKey fluid = message.getFluidKey(TerminalFluidCodec.REGISTRY);
            if (message.getMode() == TerminalFluidClickMessage.MODE_ROW && fluid == null) {
                return null;
            }
            World world = container.getWorld();
            if (world == null || world.isRemote) {
                return null;
            }
            ItemStack cursor = player.inventory.getItemStack();
            SccSecurity.Right right = SccSecurity.Right.TAKE;
            if (message.getMode() == TerminalFluidClickMessage.MODE_CARRIED) {
                right = SccSecurity.Right.PUT;
            } else if (cursor != null && !message.isShift()) {
                FluidContainerAccess.ItemFluid in = ForgeFluidContainerAccess.INSTANCE.fluidOf(cursor);
                if (in == null || (in.getAmount() > 0L && fluid != null && !fluid.equals(in.getKey()))) {
                    right = SccSecurity.Right.PUT;
                }
            }
            if (!SccSecurity.check(player, world, container.getX(), container.getY(), container.getZ(), right)) {
                return null;
            }
            if (message.getMode() == TerminalFluidClickMessage.MODE_CARRIED && fluid != null) {
                FluidContainerAccess.ItemFluid inCursor = ForgeFluidContainerAccess.INSTANCE.fluidOf(cursor);
                if (inCursor == null || !inCursor.getKey()
                    .equals(fluid)) {
                    return null;
                }
            }
            NetworkView network = NetworkCache.view(world, container.getX(), container.getY(), container.getZ());
            TerminalFluids fluids = new NetworkFluids(network);
            TerminalFluidClicks.Result outcome;
            if (message.getMode() == TerminalFluidClickMessage.MODE_ROW) {
                outcome = TerminalFluidClicks.applyRow(
                    network,
                    container.getPlayerMainInventory(),
                    cursor,
                    fluids,
                    fluid,
                    message.getButton(),
                    message.isShift(),
                    message.isCtrl(),
                    ForgeFluidContainerAccess.INSTANCE);
            } else {
                outcome = TerminalFluidClicks.applyCarried(
                    network,
                    container.getPlayerMainInventory(),
                    cursor,
                    fluids,
                    fluid,
                    message.getButton(),
                    message.isShift(),
                    message.isCtrl(),
                    ForgeFluidContainerAccess.INSTANCE);
            }
            player.inventory.setItemStack(outcome.getCursor());
            if (outcome.getMessageKey() != null) {
                SccNotices.actionBar(player, new ChatComponentTranslation(outcome.getMessageKey()));
            }
            if (outcome.getSound() == TerminalFluidClicks.Sound.STORED) {
                TerminalSounds.itemStored(player);
            } else if (outcome.getSound() == TerminalFluidClicks.Sound.TAKEN) {
                TerminalSounds.itemTaken(player);
            }
            if (outcome.isChanged()) {
                container.networkTouched();
            }
            player.updateHeldItem();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid terminal fluid click", e);
        }
        return null;
    }
}
