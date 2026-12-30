/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chat numbers stay raw on the wire and the client writes them in the game language.
 */
package io.github.miguelsilvaporto.sccport.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

class ChatNumbersTest {

    @Test
    void groupedNumbersUseTheLanguageSeparators() {
        assertEquals("1.400", ChatNumbers.grouped(1400L, "pt_BR"));
        assertEquals("1,400", ChatNumbers.grouped(1400L, "en_US"));
    }

    @Test
    void numberMarkerBecomesTheClientText() {
        IChatComponent marker = ChatNumbers.number(1400L);
        assertEquals(
            "1.400",
            ChatNumbers.localize(marker, "pt_BR")
                .getUnformattedText());
        assertEquals(
            "1,400",
            ChatNumbers.localize(marker, "en_US")
                .getUnformattedText());
    }

    @Test
    void oneDecimalMarkerUsesTheClientDecimalSeparator() {
        IChatComponent marker = ChatNumbers.oneDecimal(15L);
        assertEquals(
            "1,5",
            ChatNumbers.localize(marker, "pt_BR")
                .getUnformattedText());
        assertEquals(
            "1.5",
            ChatNumbers.localize(marker, "en_US")
                .getUnformattedText());
    }

    @Test
    void nestedArgumentsAndStyleSurviveLocalization() {
        ChatComponentTranslation outer = new ChatComponentTranslation(
            "scc.cmd.status.lists",
            ChatNumbers.args(1400L, 7));
        outer.getChatStyle()
            .setColor(EnumChatFormatting.GOLD);
        IChatComponent localized = ChatNumbers.localize(outer, "pt_BR");
        assertEquals(
            EnumChatFormatting.GOLD,
            localized.getChatStyle()
                .getColor());
        ChatComponentTranslation converted = (ChatComponentTranslation) localized;
        assertEquals("1.400", ((IChatComponent) converted.getFormatArgs()[0]).getUnformattedText());
        assertEquals("7", ((IChatComponent) converted.getFormatArgs()[1]).getUnformattedText());
    }

    @Test
    void argsWrapOnlyNumbers() {
        IChatComponent name = new ChatComponentText("Iron");
        Object[] wrapped = ChatNumbers.args(Integer.valueOf(42), name, "plain");
        assertTrue(wrapped[0] instanceof ChatComponentTranslation);
        ChatComponentTranslation marker = (ChatComponentTranslation) wrapped[0];
        assertEquals(ChatNumbers.KEY, marker.getKey());
        assertEquals("42", marker.getFormatArgs()[0]);
        assertEquals(name, wrapped[1]);
        assertEquals("plain", wrapped[2]);
    }
}
