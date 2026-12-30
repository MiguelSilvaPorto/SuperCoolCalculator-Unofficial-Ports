package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.CraftingDrops;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;

/** Server side handler for a NEI recipe transfer into the shared crafting grid. */
public final class CraftingTransferHandler implements IMessageHandler<CraftingTransferMessage, IMessage> {

    @Override
    public IMessage onMessage(CraftingTransferMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || !(player.openContainer instanceof ContainerCraftingTerminal)) {
                return null;
            }
            ContainerCraftingTerminal container = (ContainerCraftingTerminal) player.openContainer;
            if (!container.isServerSide() || !container.matches(message.getX(), message.getY(), message.getZ())) {
                return null;
            }
            if (!container.allowRequest() || !container.canInteractWith(player)) {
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
            boolean gridOccupied = false;
            CraftingGridState state = container.gridState();
            if (state != null) {
                for (ItemStack stack : state.snapshotGrid()) {
                    if (stack != null) {
                        gridOccupied = true;
                        break;
                    }
                }
            }
            if (gridOccupied && !SccSecurity.check(
                player,
                container.getWorld(),
                container.getX(),
                container.getY(),
                container.getZ(),
                SccSecurity.Right.PUT)) {
                return null;
            }
            List<ItemStack> dropped = container.handleRecipeTransfer(message.getTargets());
            for (ItemStack stack : dropped) {
                CraftingDrops.giveOrDrop(player, stack);
            }
            PlayerItems.changed(player);
            container.detectAndSendChanges();
            player.updateHeldItem();
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL, "Ignoring invalid recipe transfer request", e);
        }
        return null;
    }
}
