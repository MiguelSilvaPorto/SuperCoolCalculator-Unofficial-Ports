package io.github.miguelsilvaporto.sccport.tag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class TagTravelTest {

    /** Words that do not compress, so that the message is really long. */
    private static NetworkTags longList(int tagCount, int entryCount) {
        Random random = new Random(7L);
        NetworkTags tags = new NetworkTags();
        for (int i = 0; i < tagCount; i++) {
            NetworkTag tag = new NetworkTag("tag " + i, null, i, TagRule.keepItems(i));
            for (int j = 0; j < entryCount; j++) {
                FoundItems.Builder found = new FoundItems.Builder();
                found.add("mod:" + Long.toHexString(random.nextLong()), j);
                tag.addEntry(TagEntry.search(j % 2 == 0, Long.toHexString(random.nextLong()), found.build()));
            }
            tags.add(tag);
        }
        return tags;
    }

    /** As the game does it: every part becomes bytes of its own. */
    private static ByteBuf travel(List<TagParts.Part> parts) {
        TagParts receiver = new TagParts();
        ByteBuf whole = null;
        for (TagParts.Part part : parts) {
            ByteBuf wire = Unpooled.buffer();
            part.toBytes(wire);
            assertTrue(wire.readableBytes() < 32767, "a longer packet closes the connection");
            TagParts.Part arrived = new TagParts.ToServer();
            arrived.fromBytes(wire);
            assertNull(whole);
            whole = receiver.take(arrived);
        }
        return whole;
    }

    @Test
    void aLongListArrivesWholeInShortPackets() {
        NetworkTags tags = longList(100, 80);
        List<TagParts.Part> parts = TagParts.cut(TagActionMessage.setAll(1, 2, 3, tags, 9), true);
        assertTrue(parts.size() > 3, "the list must be longer than one packet: " + parts.size());
        TagActionMessage arrived = new TagActionMessage();
        arrived.fromBytes(travel(parts));
        assertTrue(arrived.isValid());
        assertEquals(9, arrived.expectedVersion());
        assertEquals(
            tags.toExportText(),
            arrived.tags()
                .toExportText());
        assertEquals(
            tags.write()
                .getTagList("tags", 10),
            arrived.tags()
                .write()
                .getTagList("tags", 10));
    }

    @Test
    void theAnswerKeepsWhetherTheChangeWasRefused() {
        TagViewMessage arrived = new TagViewMessage();
        arrived.fromBytes(travel(TagParts.cut(new TagViewMessage(4, 5, 6, longList(2, 2), true), true)));
        assertTrue(arrived.isValid());
        assertTrue(arrived.refused());
        assertEquals(
            2,
            arrived.tags()
                .size());
    }

    @Test
    void askingNeedsOnePartAndCarriesNoTags() {
        List<TagParts.Part> parts = TagParts.cut(TagActionMessage.refresh(1, 2, 3), true);
        assertEquals(1, parts.size());
        TagActionMessage arrived = new TagActionMessage();
        arrived.fromBytes(travel(parts));
        assertTrue(arrived.isValid());
        assertNull(arrived.tags());
    }

    @Test
    void missingAndStrangePartsAreDropped() {
        List<TagParts.Part> parts = TagParts.cut(TagActionMessage.setAll(1, 2, 3, longList(100, 80), 9), true);
        TagParts receiver = new TagParts();
        assertNull(receiver.take(parts.get(1)));
        assertNull(receiver.take(parts.get(0)));
        assertNull(receiver.take(parts.get(2)));
        ByteBuf whole = null;
        for (TagParts.Part part : parts) {
            whole = receiver.take(part);
        }
        assertNotNull(whole, "a new start must work after a broken one");
        TagActionMessage broken = new TagActionMessage();
        broken.fromBytes(Unpooled.wrappedBuffer(new byte[] { 1, 2, 3 }));
        assertFalse(broken.isValid());
        ByteBuf lies = Unpooled.buffer();
        lies.writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeInt(0)
            .writeBoolean(true);
        lies.writeInt(Integer.MAX_VALUE);
        broken = new TagActionMessage();
        broken.fromBytes(lies);
        assertFalse(broken.isValid());
    }

    @Test
    void wordsAreFoundWithoutAccentsAndOnlyAtTheStartOfAWord() {
        assertEquals("minerio de ferro", FoundItems.fold(" \u00a76Min\u00e9rio de Ferro "));
        assertTrue(FoundItems.hasWord("minerio de ferro", FoundItems.fold("FERRO")));
        assertTrue(FoundItems.hasWord("minerio de ferro", FoundItems.fold("Min\u00e9rio de")));
        assertFalse(FoundItems.hasWord("storage chest", "ore"));
        assertTrue(FoundItems.hasWord("store tile.ore", "ore"));
        assertFalse(FoundItems.hasWord("anything", ""));
    }

    @Test
    void tooManyFoundItemsAreCutOff() {
        FoundItems.Builder found = new FoundItems.Builder();
        for (int i = 0; i < FoundItems.MAX + 50; i++) {
            found.add("mod:item" + i % 7, i);
        }
        FoundItems built = found.build();
        assertEquals(FoundItems.MAX, built.size());
        assertEquals(
            FoundItems.MAX,
            FoundItems.read(built.write())
                .size());
    }
}
