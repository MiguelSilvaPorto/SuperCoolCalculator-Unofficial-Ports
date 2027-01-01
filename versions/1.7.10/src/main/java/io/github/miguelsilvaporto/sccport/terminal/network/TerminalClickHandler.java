package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ContainerWirelessTerminal;
import io.github.miguelsilvaporto.sccport.terminal.PlayerMainInventory;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClicks;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSounds;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem;

/** Server side click handler. Everything is validated again on the server. */
public final class TerminalClickHandler implements IMessageHandler<TerminalClickMessage, IMessage> {

    @Override
    public IMessage onMessage(TerminalClickMessage message, MessageContext ctx) {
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
            int area = message.getArea();
            int button = message.getButton();
            if (area != TerminalClick.AREA_STORAGE && area != TerminalClick.AREA_PLAYER) {
                return null;
            }
            if (button != TerminalClick.BUTTON_LEFT && button != TerminalClick.BUTTON_RIGHT) {
                return null;
            }
            if (area == TerminalClick.AREA_PLAYER) {
                int slot = message.getSlot();
                if (slot < 0 || slot >= PlayerMainInventory.SIZE) {
                    return null;
                }
            }
            ItemKey target = null;
            if (area == TerminalClick.AREA_STORAGE) {
                ItemStack targetStack = message.getTargetStack();
                if (targetStack != null) {
                    target = ItemKey.of(targetStack);
                }
            }
            TerminalClick click = area == TerminalClick.AREA_STORAGE
                ? TerminalClick.storage(button, message.isShift(), target)
                : TerminalClick.player(message.getSlot(), button, message.isShift());
            World world = container.getWorld();
            if (world == null || world.isRemote) {
                return null;
            }
            ItemStack cursor = player.inventory.getItemStack();
            SccSecurity.Right right = null;
            if (area == TerminalClick.AREA_STORAGE) {
                right = cursor != null ? SccSecurity.Right.PUT : SccSecurity.Right.TAKE;
            } else if (message.isShift()) {
                right = SccSecurity.Right.PUT;
            }
            if (right != null
                && !SccSecurity.check(player, world, container.getX(), container.getY(), container.getZ(), right)) {
                return null;
            }
            NetworkView network = NetworkCache.view(world, container.getX(), container.getY(), container.getZ());
            ItemStack protectedStack = protectedStack(container, player, click, cursor);
            long before = carried(player);
            TerminalClicks.Result outcome = TerminalClicks
                .applyWithSound(network, container.getPlayerMainInventory(), cursor, click, protectedStack);
            player.inventory.setItemStack(outcome.getCursor());
            if (outcome.getSound() == TerminalClicks.Sound.STORED) {
                TerminalSounds.itemStored(player);
                io.github.miguelsilvaporto.sccport.cosmos.StarStats.stored(player, before - carried(player));
            } else if (outcome.getSound() == TerminalClicks.Sound.TAKEN) {
                TerminalSounds.itemTaken(player);
            }
            container.networkTouched();
            player.updateHeldItem();
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                "Ignoring invalid terminal click",
                e);
        }
        return null;
    }

    /** All items the player has with them. */
    private static long carried(EntityPlayerMP player) {
        long count = player.inventory.getItemStack() == null ? 0L : player.inventory.getItemStack().stackSize;
        for (ItemStack stack : player.inventory.mainInventory) {
            count += stack == null ? 0L : stack.stackSize;
        }
        return count;
    }

    private static ItemStack protectedStack(ContainerTerminal container, EntityPlayerMP player, TerminalClick click,
        ItemStack cursor) {
        boolean crafting;
        if (container instanceof ContainerWirelessTerminal) {
            crafting = ((ContainerWirelessTerminal) container).crafting();
        } else if (container instanceof ContainerCraftingTerminal
            && ((ContainerCraftingTerminal) container).wirelessCrafting()) {
                crafting = true;
            } else {
                return null;
            }
        ItemStack candidate = null;
        if (click.getArea() == TerminalClick.AREA_STORAGE && cursor != null) {
            candidate = cursor;
        } else if (click.getArea() == TerminalClick.AREA_PLAYER && click.isShift()) {
            IInventory main = container.getPlayerMainInventory();
            int slot = click.getSlot();
            candidate = slot >= 0 && slot < main.getSizeInventory() ? main.getStackInSlot(slot) : null;
        }
        if (candidate == null || !(candidate.getItem() instanceof WirelessTerminalItem)
            || ((WirelessTerminalItem) candidate.getItem()).crafting() != crafting) {
            return null;
        }
        if (!WirelessAccess
            .keepsWindowOpen(player, candidate, container.getX(), container.getY(), container.getZ(), crafting)) {
            return null;
        }
        SccNotices.actionBar(player, "scc.msg.wireless.inuse");
        return candidate;
    }
}
