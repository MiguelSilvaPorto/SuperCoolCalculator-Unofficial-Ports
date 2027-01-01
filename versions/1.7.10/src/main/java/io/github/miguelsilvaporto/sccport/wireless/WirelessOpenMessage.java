/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Key-open for wireless terminals, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WirelessOpenPayload.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client -> server: open a linked wireless terminal from the player's inventory. */
public class WirelessOpenMessage implements IMessage {

    private boolean crafting;

    public WirelessOpenMessage() {
        this.crafting = false;
    }

    public WirelessOpenMessage(boolean crafting) {
        this.crafting = crafting;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.crafting = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.crafting);
    }

    public boolean crafting() {
        return crafting;
    }

    public static class Handler implements IMessageHandler<WirelessOpenMessage, IMessage> {

        @Override
        public IMessage onMessage(WirelessOpenMessage message, MessageContext ctx) {
            if (message == null || ctx == null || ctx.getServerHandler() == null) {
                return null;
            }
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) {
                return null;
            }
            open(player, message.crafting());
            return null;
        }
    }

    static void open(EntityPlayerMP player, boolean crafting) {
        if (player == null) {
            return;
        }
        ItemStack found = null;
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack stack = player.inventory.getStackInSlot(i);
            if (stack == null || !(stack.getItem() instanceof WirelessTerminalItem)) {
                continue;
            }
            WirelessTerminalItem item = (WirelessTerminalItem) stack.getItem();
            if (item.crafting() == crafting) {
                found = stack;
                break;
            }
            if (found == null) {
                found = stack;
            }
        }
        if (found == null) {
            return;
        }
        WirelessTerminalItem item = (WirelessTerminalItem) found.getItem();
        WirelessAccess.open(player, found, item.crafting());
    }
}
