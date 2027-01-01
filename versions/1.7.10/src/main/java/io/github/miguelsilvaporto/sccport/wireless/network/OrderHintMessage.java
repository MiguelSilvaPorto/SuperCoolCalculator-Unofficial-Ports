package io.github.miguelsilvaporto.sccport.wireless.network;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** The terminal that opens now shows the order window of this item. */
public final class OrderHintMessage implements IMessage {

    private static volatile ItemStack wanted;

    private ItemStack item;

    public OrderHintMessage() {}

    public OrderHintMessage(ItemStack item) {
        this.item = item;
    }

    /** For the terminal window: the item, once. */
    public static ItemStack take() {
        ItemStack taken = wanted;
        wanted = null;
        return taken;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        item = ByteBufUtils.readItemStack(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeItemStack(buf, item);
    }

    public static final class Handler implements IMessageHandler<OrderHintMessage, IMessage> {

        @Override
        public IMessage onMessage(OrderHintMessage message, MessageContext ctx) {
            wanted = message.item;
            return null;
        }
    }
}
