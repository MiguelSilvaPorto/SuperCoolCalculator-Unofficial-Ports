/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Short messages above the hotbar of the orbit package,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), displayClientMessage calls.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Key and arguments travel; the player's own game translates them. */
public final class OrbitNotices implements IMessage {

    private String colour;
    private String key;
    private String[] arguments;

    public OrbitNotices() {}

    OrbitNotices(EnumChatFormatting colour, String key, Object... arguments) {
        this.colour = (colour == null ? EnumChatFormatting.WHITE : colour).toString();
        this.key = key == null ? "" : key;
        int count = Math.min(8, arguments == null ? 0 : arguments.length);
        this.arguments = new String[count];
        for (int i = 0; i < count; i++) {
            this.arguments[i] = String.valueOf(arguments[i]);
        }
    }

    static boolean send(EntityPlayer player, EnumChatFormatting colour, String key, Object... arguments) {
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        return OrbitNetwork.sendNotice((EntityPlayerMP) player, new OrbitNotices(colour, key, arguments));
    }

    public String colour() {
        return colour;
    }

    public String key() {
        return key;
    }

    public String[] arguments() {
        return arguments == null ? new String[0] : arguments.clone();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        colour = ByteBufUtils.readUTF8String(buf);
        key = ByteBufUtils.readUTF8String(buf);
        arguments = new String[buf.readUnsignedByte()];
        for (int i = 0; i < arguments.length; i++) {
            arguments[i] = ByteBufUtils.readUTF8String(buf);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, colour == null ? "" : colour);
        ByteBufUtils.writeUTF8String(buf, key == null ? "" : key);
        String[] values = arguments == null ? new String[0] : arguments;
        buf.writeByte(values.length);
        for (String each : values) {
            ByteBufUtils.writeUTF8String(buf, each == null ? "" : each);
        }
    }

    public static final class Handler implements IMessageHandler<OrbitNotices, IMessage> {

        @Override
        public IMessage onMessage(OrbitNotices message, MessageContext context) {
            if (OrbitMod.proxy != null) {
                OrbitMod.proxy.notice(message);
            }
            return null;
        }
    }
}
