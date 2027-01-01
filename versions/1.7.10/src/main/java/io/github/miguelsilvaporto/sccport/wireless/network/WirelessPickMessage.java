package io.github.miguelsilvaporto.sccport.wireless.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.wireless.WirelessPick;
import io.netty.buffer.ByteBuf;

/** Middle click with a wireless terminal: an item to take, or none to store what is in the hand. */
public final class WirelessPickMessage implements IMessage {

    private int item;
    private int damage;
    private boolean order;
    private int locked;
    private boolean keepTools;

    public WirelessPickMessage() {}

    /** @param wanted null to store the held stack */
    public WirelessPickMessage(ItemStack wanted, boolean order, int locked, boolean keepTools) {
        this.item = wanted == null ? -1 : Item.getIdFromItem(wanted.getItem());
        this.damage = wanted == null ? 0 : wanted.getItemDamage();
        this.order = order;
        this.locked = locked;
        this.keepTools = keepTools;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        item = buf.readInt();
        damage = buf.readInt();
        order = buf.readBoolean();
        locked = buf.readInt();
        keepTools = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(item);
        buf.writeInt(damage);
        buf.writeBoolean(order);
        buf.writeInt(locked);
        buf.writeBoolean(keepTools);
    }

    public static final class Handler implements IMessageHandler<WirelessPickMessage, IMessage> {

        @Override
        public IMessage onMessage(WirelessPickMessage message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || player.isDead || player.openContainer != player.inventoryContainer) {
                return null;
            }
            if (message.item < 0) {
                WirelessPick.storeHeld(player);
                return null;
            }
            Item item = Item.getItemById(message.item);
            if (item != null && message.damage >= 0 && message.damage < Short.MAX_VALUE) {
                WirelessPick.pick(
                    player,
                    new ItemStack(item, 1, message.damage),
                    message.order,
                    message.locked,
                    message.keepTools);
            }
            return null;
        }
    }
}
