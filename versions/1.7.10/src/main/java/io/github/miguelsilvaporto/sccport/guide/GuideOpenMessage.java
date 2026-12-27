/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server to client packet carrying the chapter and heading to open, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/GuideOpenPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server to client: chapter id and heading of the manual page to open (both max 64 chars). */
public class GuideOpenMessage implements IMessage {

    public static final int MAX_LENGTH = 64;

    private String chapter = "";
    private String head = "";

    public GuideOpenMessage() {}

    public GuideOpenMessage(String chapter, String head) {
        this.chapter = trim(chapter);
        this.head = trim(head);
    }

    public String chapter() {
        return chapter;
    }

    public String head() {
        return head;
    }

    private static String trim(String value) {
        if (value == null) {
            return "";
        }
        String clean = value.trim();
        return clean.length() > MAX_LENGTH ? clean.substring(0, MAX_LENGTH) : clean;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        chapter = readString(buf);
        head = readString(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        writeString(buf, chapter);
        writeString(buf, head);
    }

    private static String readString(ByteBuf buf) {
        int length = buf.readUnsignedByte();
        if (length > MAX_LENGTH || length > buf.readableBytes()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            builder.append((char) buf.readUnsignedByte());
        }
        String value = builder.toString();
        if (value.indexOf('\uFFFD') >= 0) {
            return "";
        }
        return value;
    }

    private static void writeString(ByteBuf buf, String value) {
        String clean = trim(value);
        int length = Math.min(MAX_LENGTH, clean.length());
        buf.writeByte(length);
        for (int i = 0; i < length; i++) {
            char c = clean.charAt(i);
            buf.writeByte(c > 0xFF ? '?' : c);
        }
    }

    public static final class Handler implements IMessageHandler<GuideOpenMessage, IMessage> {

        @Override
        public IMessage onMessage(GuideOpenMessage message, MessageContext ctx) {
            if (message != null && GuideMod.proxy != null) {
                GuideMod.proxy.openGuide(message.chapter(), message.head());
            }
            return null;
        }
    }
}
