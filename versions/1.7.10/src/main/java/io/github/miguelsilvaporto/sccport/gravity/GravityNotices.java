/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Short messages above the hotbar,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), the displayClientMessage calls of gear/ and cosmos/.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.netty.buffer.ByteBuf;

/** Key and arguments travel; the player's own game translates them. */
public final class GravityNotices implements IMessage {

    private String colour;
    private String key;
    private String[] arguments;
    private boolean[] numeric;

    public GravityNotices() {}

    GravityNotices(EnumChatFormatting colour, String key, Object... arguments) {
        this.colour = colour.toString();
        this.key = key;
        this.arguments = new String[arguments.length];
        this.numeric = new boolean[arguments.length];
        for (int i = 0; i < arguments.length; i++) {
            this.arguments[i] = String.valueOf(arguments[i]);
            this.numeric[i] = arguments[i] instanceof Number;
        }
    }

    static void info(EntityPlayer player, String key, Object... arguments) {
        send(player, EnumChatFormatting.WHITE, key, arguments);
    }

    static void refuse(EntityPlayer player, String key, Object... arguments) {
        send(player, EnumChatFormatting.RED, key, arguments);
    }

    static void send(EntityPlayer player, EnumChatFormatting colour, String key, Object... arguments) {
        if (player instanceof EntityPlayerMP) {
            GravityNetwork.sendNotice((EntityPlayerMP) player, new GravityNotices(colour, key, arguments));
        }
    }

    public String colour() {
        return colour;
    }

    public String key() {
        return key;
    }

    public Object[] arguments() {
        return arguments == null ? new Object[0] : arguments.clone();
    }

    public boolean numeric(int index) {
        return numeric != null && index >= 0 && index < numeric.length && numeric[index];
    }

    /** Arguments as the client shows them: numbers grouped in the client language. */
    public Object[] localizedArguments(String languageCode) {
        String[] args = arguments == null ? new String[0] : arguments;
        Object[] result = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            if (numeric(i)) {
                try {
                    result[i] = ChatNumbers.grouped(Long.parseLong(args[i]), languageCode);
                    continue;
                } catch (NumberFormatException ignored) {
                    // keep the raw text
                }
            }
            result[i] = args[i];
        }
        return result;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        colour = ByteBufUtils.readUTF8String(buf);
        key = ByteBufUtils.readUTF8String(buf);
        arguments = new String[buf.readUnsignedByte()];
        numeric = new boolean[arguments.length];
        for (int i = 0; i < arguments.length; i++) {
            numeric[i] = buf.readBoolean();
            arguments[i] = ByteBufUtils.readUTF8String(buf);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, colour);
        ByteBufUtils.writeUTF8String(buf, key);
        String[] args = arguments == null ? new String[0] : arguments;
        buf.writeByte(args.length);
        for (int i = 0; i < args.length; i++) {
            buf.writeBoolean(numeric(i));
            ByteBufUtils.writeUTF8String(buf, args[i]);
        }
    }

    public static final class Handler implements IMessageHandler<GravityNotices, IMessage> {

        @Override
        public IMessage onMessage(GravityNotices message, MessageContext context) {
            GravityMod.proxy.notice(message);
            return null;
        }
    }
}
