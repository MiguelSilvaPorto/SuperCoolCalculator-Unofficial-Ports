package io.github.miguelsilvaporto.sccport.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class NoticeMessageTest {

    @Test
    void noticeJsonSurvivesTheNetworkBuffer() {
        ChatComponentTranslation original = new ChatComponentTranslation("scc.msg.wrench.facade");
        original.getChatStyle()
            .setColor(EnumChatFormatting.GOLD);
        String json = IChatComponent.Serializer.func_150696_a(original);
        NoticeMessage sent = new NoticeMessage(json);
        ByteBuf buffer = Unpooled.buffer();
        try {
            sent.toBytes(buffer);
            NoticeMessage received = new NoticeMessage();
            received.fromBytes(buffer);
            assertEquals(json, received.json());
            IChatComponent decoded = IChatComponent.Serializer.func_150699_a(received.json());
            assertTrue(decoded instanceof ChatComponentTranslation);
            ChatComponentTranslation translation = (ChatComponentTranslation) decoded;
            assertEquals("scc.msg.wrench.facade", translation.getKey());
            assertEquals(
                EnumChatFormatting.GOLD,
                translation.getChatStyle()
                    .getColor());
        } finally {
            buffer.release();
        }
    }

    @Test
    void actionBarGoesToTheReceiverAndNeverToChat() {
        FakePlayer receiver = FakePlayer
            .create(FakeWorld.create(), "Receiver", "00000000-0000-0000-0000-000000000055", false);
        SccNotices.actionBar(receiver, EnumChatFormatting.RED, "scc.msg.facade.noblock");
        assertEquals(1, receiver.actionBars.size());
        assertEquals("scc.msg.facade.noblock", receiver.actionBars.get(0));
        assertTrue(receiver.messages.isEmpty(), "action bar messages must not go into chat");
    }
}
