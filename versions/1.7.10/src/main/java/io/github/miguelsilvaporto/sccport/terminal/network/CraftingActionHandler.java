package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSounds;

/** Server side handler for crafting grid clicks; all fields are validated again here. */
public final class CraftingActionHandler implements IMessageHandler<CraftingActionMessage, IMessage> {

    @Override
    public IMessage onMessage(CraftingActionMessage message, MessageContext ctx) {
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
            if (!container.canInteractWith(player)) {
                return null;
            }
            int action = message.getAction();
            if (action != CraftingActionMessage.ACTION_GRID && action != CraftingActionMessage.ACTION_RESULT
                && action != CraftingActionMessage.ACTION_CLEAR) {
                return null;
            }
            int button = message.getButton();
            if (button != 0 && button != 1) {
                return null;
            }
            int slot = message.getSlot();
            if (action == CraftingActionMessage.ACTION_GRID && (slot < 0 || slot >= 9)) {
                return null;
            }
            SccSecurity.Right right = action == CraftingActionMessage.ACTION_CLEAR ? SccSecurity.Right.PUT
                : SccSecurity.Right.TAKE;
            if (!SccSecurity
                .check(player, container.getWorld(), container.getX(), container.getY(), container.getZ(), right)) {
                return null;
            }
            List<ItemStack> dropped = container.handleCraftingAction(action, slot, button, message.isShift());
            drop(player, dropped);
            player.updateHeldItem();
            if (action == CraftingActionMessage.ACTION_RESULT) {
                TerminalSounds.itemTaken(player);
            } else if (action == CraftingActionMessage.ACTION_GRID) {
                TerminalSounds.itemStored(player);
            }
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid crafting grid action", e);
        }
        return null;
    }

    private static void drop(EntityPlayerMP player, List<ItemStack> stacks) {
        if (player == null || stacks == null || stacks.isEmpty()) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                if (!player.inventory.addItemStackToInventory(stack.copy())) {
                    player.dropPlayerItemWithRandomChoice(stack.copy(), false);
                }
            }
        }
    }
}
