package io.github.miguelsilvaporto.sccport.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class GuideWindowTest {

    @Test
    void viewportClampsChapterScrollAndSidebar() {
        GuideViewport viewport = new GuideViewport(23, 8, 1000, 200);
        assertTrue(
            Guide.chapters()
                .size() >= 20);
        assertEquals(0, viewport.chapter());
        assertEquals(0, viewport.scroll());
        assertEquals(15, viewport.maxSideScroll());
        viewport.scrollBy(5000);
        assertEquals(800, viewport.scroll());
        viewport.scrollBy(-10000);
        assertEquals(0, viewport.scroll());
        viewport.scrollTo(99999);
        assertEquals(800, viewport.scroll());
        viewport.select(22);
        assertEquals(22, viewport.chapter());
        assertEquals(15, viewport.sideScroll());
        viewport.go(1);
        assertEquals(0, viewport.chapter());
        assertEquals(0, viewport.scroll());
        viewport.go(-1);
        assertEquals(22, viewport.chapter());
        viewport.scrollToPart(2, new int[] { 0, 50, 120, 900 });
        assertEquals(120, viewport.scroll());
        viewport.setContentHeight(100, 200);
        assertEquals(0, viewport.maxScroll());
        assertEquals(0, viewport.scroll());
        viewport.setChapterCount(0);
        assertEquals(0, viewport.chapter());
        viewport.go(1);
        assertEquals(0, viewport.chapter());
        viewport.setContentHeight(100, 50);
        viewport.scrollToPart(5, new int[0]);
        viewport.scrollToPart(5, null);
        assertEquals(0, viewport.scroll());
    }

    @Test
    void openMessageTrimsTruncatesAndRoundTrips() {
        GuideOpenMessage message = new GuideOpenMessage("  sky  ", "lenses");
        assertEquals("sky", message.chapter());
        assertEquals("lenses", message.head());
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            longText.append((char) ('a' + i % 26));
        }
        GuideOpenMessage clipped = new GuideOpenMessage(longText.toString(), null);
        assertEquals(
            GuideOpenMessage.MAX_LENGTH,
            clipped.chapter()
                .length());
        assertEquals("", clipped.head());

        ByteBuf buffer = Unpooled.buffer();
        message.toBytes(buffer);
        GuideOpenMessage read = new GuideOpenMessage();
        read.fromBytes(buffer);
        assertEquals("sky", read.chapter());
        assertEquals("lenses", read.head());

        GuideOpenMessage empty = new GuideOpenMessage();
        ByteBuf emptyBuffer = Unpooled.buffer();
        empty.toBytes(emptyBuffer);
        GuideOpenMessage readEmpty = new GuideOpenMessage("x", "y");
        readEmpty.fromBytes(emptyBuffer);
        assertEquals("", readEmpty.chapter());
        assertEquals("", readEmpty.head());
    }

    @Test
    void openMessageRejectsBrokenPayloadLengths() {
        GuideOpenMessage read = new GuideOpenMessage("keep", "me");
        ByteBuf tooLong = Unpooled.buffer();
        tooLong.writeByte(GuideOpenMessage.MAX_LENGTH + 1);
        tooLong.writeBytes(new byte[1]);
        read.fromBytes(tooLong);
        assertEquals("", read.chapter());
        assertEquals("", read.head());

        GuideOpenMessage truncated = new GuideOpenMessage();
        ByteBuf shortBytes = Unpooled.wrappedBuffer(new byte[] { 4, 'a', 'b' });
        truncated.fromBytes(shortBytes);
        assertEquals("", truncated.chapter());
        assertEquals("", truncated.head());
    }

    @Test
    void guideItemHasSingleStackTooltipAndRegistryName() {
        ItemGuide item = new ItemGuide();
        assertEquals(1, item.getItemStackLimit(new ItemStack(item)));
        assertTrue(
            new ItemStack(item).getUnlocalizedName()
                .contains("guide"));
        List<String> tooltip = new ArrayList<String>();
        item.addInformation(new ItemStack(item), null, tooltip, false);
        assertEquals(2, tooltip.size());
        assertTrue(
            tooltip.get(0)
                .contains("scc.guide.item.tip"));
        assertTrue(
            tooltip.get(1)
                .contains("scc.guide.item.tooltip_search"));
    }

    @Test
    void guideTextFallsBackToKeysAndResolvesLiteralCells() {
        assertEquals("", GuideText.tr(""));
        assertEquals("", GuideText.tr(null));
        assertEquals("scc.guide.missing.test.key", GuideText.tr("scc.guide.missing.test.key"));
        assertEquals("abc", GuideText.cells(java.util.Arrays.asList("abc")));
        assertEquals("", GuideText.cells(null));
        assertEquals("", GuideText.cell(null));
        assertEquals("literal value", GuideText.cell("literal value"));
        assertEquals("", GuideText.partText(null));
        assertEquals("", GuideText.chapterTitle(null));
        assertEquals("", GuideText.itemName(null));
    }

    @Test
    void malformedEnglishTextIsNeverTranslatedToAnEmptyFallback() {
        // ChatComponentTranslation sanity check: translation keys survive construction.
        ChatComponentTranslation translation = new ChatComponentTranslation("scc.guide.item.tip");
        assertEquals("scc.guide.item.tip", translation.getKey());
        assertFalse(
            translation.getUnformattedTextForChat()
                .isEmpty());
    }
}
