/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wrench mode selection packet, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WrenchModePayload.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.nio.charset.StandardCharsets;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client -> server: set the selected wrench mode on the held SCC wrench. */
public class WrenchModeMessage implements IMessage {

    private String item;

    public WrenchModeMessage() {
        this.item = "";
    }

    public WrenchModeMessage(String item) {
        this.item = item == null ? "" : item;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int len = buf.readUnsignedShort();
        if (len > 256) {
            len = 256;
        }
        byte[] bytes = new byte[len];
        buf.readBytes(bytes);
        this.item = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        byte[] bytes = (item == null ? "" : item).getBytes(StandardCharsets.UTF_8);
        int len = Math.min(bytes.length, 256);
        buf.writeShort(len);
        buf.writeBytes(bytes, 0, len);
    }

    public String item() {
        return item == null ? "" : item;
    }

    public static class Handler implements IMessageHandler<WrenchModeMessage, IMessage> {

        @Override
        public IMessage onMessage(WrenchModeMessage message, MessageContext ctx) {
            if (message == null || ctx == null || ctx.getServerHandler() == null) {
                return null;
            }
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) {
                return null;
            }
            ItemStack held = player.getCurrentEquippedItem();
            if (held == null || !(held.getItem() instanceof ItemWrench)) {
                return null;
            }
            String mode = normalize(message.item());
            if (!isAllowed(mode)) {
                return null;
            }
            ItemWrench.setMode(held, mode);
            player.inventory.markDirty();
            player.inventoryContainer.detectAndSendChanges();
            return null;
        }
    }

    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.length() > 256) {
            value = value.substring(0, 256);
        }
        return value;
    }

    static boolean isAllowed(String mode) {
        if (mode == null || mode.isEmpty()) {
            return true;
        }
        Object obj = Item.itemRegistry.getObject(mode);
        if (!(obj instanceof Item)) {
            return false;
        }
        Item item = (Item) obj;
        if (item instanceof ItemWrench) {
            return true;
        }
        String name = mode.toLowerCase();
        return name.contains("wrench") || name.contains("wrenchmode");
    }
}
