/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Whole restock configuration of one wireless terminal, sent to the server.
 */
package io.github.miguelsilvaporto.sccport.wireless.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.wireless.MagnetPickup;
import io.github.miguelsilvaporto.sccport.wireless.RestockConfig;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.netty.buffer.ByteBuf;

/** Client-to-server restock configuration; bounded to {@link RestockConfig#MAX_ENCODED_CHARS}. */
public final class RestockMessage implements IMessage {

    public static final int MAX_ENCODED_BYTES = 32760;

    private String config = "";
    private boolean valid;

    public RestockMessage() {}

    public RestockMessage(String config) {
        this.config = config == null ? "" : config;
        this.valid = this.config.length() <= RestockConfig.MAX_ENCODED_CHARS;
    }

    public String config() {
        return config;
    }

    public boolean isValid() {
        return valid && config != null && config.length() <= RestockConfig.MAX_ENCODED_CHARS;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        valid = false;
        try {
            if (buf == null || !buf.isReadable()) {
                return;
            }
            int length = 0;
            int shift = 0;
            while (true) {
                if (!buf.isReadable() || shift > 21) {
                    return;
                }
                int next = buf.readUnsignedByte();
                length |= (next & 0x7F) << shift;
                if ((next & 0x80) == 0) {
                    break;
                }
                shift += 7;
            }
            if (length <= 0 || length > MAX_ENCODED_BYTES || buf.readableBytes() != length) {
                return;
            }
            String text = buf.toString(buf.readerIndex(), length, java.nio.charset.StandardCharsets.UTF_8);
            buf.skipBytes(length);
            if (text.length() > RestockConfig.MAX_ENCODED_CHARS) {
                return;
            }
            config = text;
            valid = true;
        } catch (RuntimeException error) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        String text = config == null ? "" : config;
        if (text.length() > RestockConfig.MAX_ENCODED_CHARS) {
            text = "";
        }
        ByteBufUtils.writeUTF8String(buf, text);
    }

    public static final class Handler implements IMessageHandler<RestockMessage, IMessage> {

        @Override
        public IMessage onMessage(RestockMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
                return null;
            }
            EntityPlayer generic = ctx.getServerHandler() == null ? null : ctx.getServerHandler().playerEntity;
            if (!(generic instanceof EntityPlayerMP)) {
                return null;
            }
            EntityPlayerMP player = (EntityPlayerMP) generic;
            if (player.worldObj == null || player.worldObj.isRemote) {
                return null;
            }
            RestockConfig parsed = RestockConfig.parse(message.config());
            if (parsed == null) {
                return null;
            }
            ItemStack terminal = WirelessAccess.findAny(player);
            if (terminal == null) {
                return null;
            }
            parsed.saveTo(terminal);
            MagnetPickup.forget(player);
            PlayerItems.changed(player);
            return null;
        }
    }
}
