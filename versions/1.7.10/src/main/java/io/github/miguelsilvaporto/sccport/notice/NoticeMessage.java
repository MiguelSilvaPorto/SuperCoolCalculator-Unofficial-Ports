/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.notice;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** Carries one JSON chat component to be shown above the hotbar. */
public final class NoticeMessage implements IMessage {

    private String json = "";

    public NoticeMessage() {}

    public NoticeMessage(String json) {
        this.json = json == null ? "" : json;
    }

    public String json() {
        return json;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        json = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, json == null ? "" : json);
    }

    public static final class Handler implements IMessageHandler<NoticeMessage, IMessage> {

        @Override
        public IMessage onMessage(NoticeMessage message, MessageContext context) {
            if (message != null) {
                SccPort.proxy.handleNotice(message.json());
            }
            return null;
        }
    }
}
