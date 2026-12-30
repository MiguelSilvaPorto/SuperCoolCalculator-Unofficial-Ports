/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity notices carry numeric arguments raw and the client groups them in its language.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.EnumChatFormatting;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class GravityNoticeNumbersTest {

    @Test
    void numericFlagsTravelAndTheClientFormatsThem() {
        ByteBuf buf = Unpooled.buffer();
        new GravityNotices(EnumChatFormatting.RED, "scc.lift.nopower", Long.valueOf(55L), Long.valueOf(1234L))
            .toBytes(buf);
        GravityNotices back = new GravityNotices();
        back.fromBytes(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals("55", back.arguments()[0]);
        assertTrue(back.numeric(0));
        assertTrue(back.numeric(1));
        assertEquals("1.234", back.localizedArguments("pt_BR")[1]);
        assertEquals("1,234", back.localizedArguments("en_US")[1]);
    }
}
