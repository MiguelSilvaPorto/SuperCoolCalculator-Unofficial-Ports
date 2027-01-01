package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;

class RestockConfigTest {

    private static ItemKey key(Item item) {
        return ItemKey.of(new ItemStack(item, 1, 0));
    }

    @Test
    void everyFieldAndFilterSurvivesEncodingAndTheItemTag() {
        Item a = TerminalTestSupport.registeredItem(64);
        Item b = TerminalTestSupport.registeredItem(16);
        ItemKey keyA = key(a);
        ItemKey keyB = key(b);
        List<RestockConfig.Entry> entries = Arrays
            .asList(new RestockConfig.Entry(keyA, 12), new RestockConfig.Entry(keyB, 9999));
        RestockConfig config = new RestockConfig(
            entries,
            true,
            true,
            true,
            true,
            true,
            true,
            Arrays.asList(ItemFilter.itemEntry(a), ItemFilter.flip(ItemFilter.tagEntry("ore*", null))),
            true,
            true,
            Arrays.asList(ItemFilter.itemEntry(b), ItemFilter.tagEntry("ingot*", null)),
            4);
        String encoded = config.encode();
        RestockConfig decoded = RestockConfig.parse(encoded);
        assertNotNull(decoded);
        assertEquals(
            2,
            decoded.items()
                .size());
        assertEquals(
            keyA,
            decoded.items()
                .get(0)
                .key());
        assertEquals(
            12,
            decoded.items()
                .get(0)
                .want());
        assertEquals(
            keyB,
            decoded.items()
                .get(1)
                .key());
        assertEquals(
            9999,
            decoded.items()
                .get(1)
                .want());
        assertTrue(decoded.fluids());
        assertTrue(decoded.energy());
        assertTrue(decoded.quests());
        assertTrue(decoded.repair());
        assertTrue(decoded.magnet());
        assertTrue(decoded.magnetBlacklist());
        assertEquals(
            2,
            decoded.magnetFilter()
                .size());
        assertEquals(
            ItemFilter.itemEntry(a),
            decoded.magnetFilter()
                .get(0));
        assertTrue(
            decoded.magnetFilter()
                .get(1)
                .startsWith("!"));
        assertTrue(decoded.feed());
        assertTrue(decoded.feedBlacklist());
        assertEquals(
            2,
            decoded.feedFilter()
                .size());
        assertEquals(4, decoded.feedMode());
        assertEquals(4, decoded.feedWaste());
        assertFalse(decoded.feedWhenHurt());
        assertTrue(decoded.restocks());
        assertTrue(decoded.active());

        ItemStack stack = new ItemStack(a, 1, 0);
        NBTTagCompound other = new NBTTagCompound();
        other.setString("keep", "me");
        stack.stackTagCompound = other;
        config.saveTo(stack);
        RestockConfig loaded = RestockConfig.of(stack);
        assertEquals(
            2,
            loaded.items()
                .size());
        assertTrue(loaded.magnet());
        assertEquals(4, loaded.feedMode());
        assertEquals("me", stack.stackTagCompound.getString("keep"), "other item tags must survive");

        config.withMagnet(false, false, new ArrayList<String>())
            .saveTo(stack);
        assertFalse(
            RestockConfig.of(stack)
                .magnet());
        config.withFeedMode(1)
            .saveTo(stack);
        RestockConfig hurt = RestockConfig.of(stack);
        assertTrue(hurt.feedWhenHurt());
        assertEquals(0, hurt.feedWaste());
    }

    @Test
    void emptyConfigRemovesItsTagAndTurnsEverythingOff() {
        Item item = TerminalTestSupport.registeredItem(64);
        ItemStack stack = new ItemStack(item, 1, 0);
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setString("scc_antenna", "link");
        RestockConfig.EMPTY.saveTo(stack);
        assertFalse(stack.stackTagCompound.hasKey("scc_restock"));
        assertEquals("link", stack.stackTagCompound.getString("scc_antenna"));
        assertFalse(RestockConfig.EMPTY.active());
        assertFalse(RestockConfig.EMPTY.restocks());
        RestockConfig magnetOnly = RestockConfig.EMPTY.withMagnet(true, false, null);
        assertTrue(magnetOnly.active());
        assertFalse(magnetOnly.restocks(), "a magnet alone does not use the restock pass");
        RestockConfig feedModeOnly = RestockConfig.EMPTY.withFeedMode(2);
        assertTrue(feedModeOnly.active());
        assertFalse(feedModeOnly.restocks());
        assertEquals(1, feedModeOnly.feedWaste());
    }

    @Test
    void malformedAndOversizedWireStringsAreRejectedAndBadLinesSkipped() {
        assertNull(RestockConfig.parse(null));
        assertNull(RestockConfig.parse(""));
        assertNull(RestockConfig.parse("000000000" + repeat('a', RestockConfig.MAX_ENCODED_CHARS)));
        assertNull(RestockConfig.parse("2a0000000"));
        String tooManyLines = "000000000" + repeat('\n', 40);
        assertNull(RestockConfig.parse(tooManyLines));

        Item item = TerminalTestSupport.registeredItem(64);
        String key = RestockConfig.encodeKey(ItemKey.of(new ItemStack(item, 1, 0)));
        assertNotNull(key);
        String text = "000000000" + "\n"
            + key
            + " 5"
            + "\n"
            + key
            + " nope"
            + "\n"
            + key
            + " 0"
            + "\n"
            + "rubbish line"
            + "\n\u0001bad"
            + "\n\u0002"
            + ItemFilter.itemEntry(item)
            + "\n"
            + key
            + " 10000";
        RestockConfig config = RestockConfig.parse(text);
        assertNotNull(config);
        assertEquals(
            2,
            config.items()
                .size(),
            "bad want values and malformed lines are skipped");
        assertEquals(
            5,
            config.items()
                .get(0)
                .want());
        assertEquals(
            9999,
            config.items()
                .get(1)
                .want());
        assertTrue(
            config.magnetFilter()
                .isEmpty(),
            "a filter that is not an item or tag entry is rejected");
        assertEquals(
            1,
            config.feedFilter()
                .size());
        // decode() of invalid data is EMPTY, never a half config.
        assertFalse(
            RestockConfig.decode("000000000" + repeat('\n', 40))
                .active());
    }

    @Test
    void keysWithAndWithoutNbtRoundTripAndOversizedNbtIsRefused() {
        Item item = TerminalTestSupport.registeredItem(64);
        ItemStack tagged = new ItemStack(item, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("name", "special");
        tagged.stackTagCompound = tag;
        ItemKey key = ItemKey.of(tagged);
        String encoded = RestockConfig.encodeKey(key);
        assertNotNull(encoded);
        ItemKey decoded = RestockConfig.decodeKey(encoded);
        assertNotNull(decoded);
        assertTrue(key.equals(decoded));
        assertEquals(
            "special",
            decoded.getTag()
                .getString("name"));
        assertNull(RestockConfig.decodeKey("not-a-key"));
        assertNull(RestockConfig.decodeKey("k1:missing_item|0"));
        assertNull(RestockConfig.decodeKey("k1:" + repeat('x', 300) + "|0"));

        ItemStack huge = new ItemStack(item, 1, 0);
        NBTTagCompound blob = new NBTTagCompound();
        byte[] bytes = new byte[200000];
        new java.util.Random(1L).nextBytes(bytes);
        blob.setByteArray("Blob", bytes);
        huge.stackTagCompound = blob;
        assertNull(
            RestockConfig.encodeKey(ItemKey.of(huge)),
            "a key that cannot travel in the bounded config must not be encoded");
    }

    @Test
    void itemTagWithMalformedRowsLoadsWhatIsValid() {
        Item item = TerminalTestSupport.registeredItem(64);
        ItemStack stack = new ItemStack(item, 1, 0);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("r", "garbage\n" + RestockConfig.encodeKey(ItemKey.of(new ItemStack(item, 1, 0))) + " 7");
        tag.setString("mf", "not-an-entry\n" + ItemFilter.itemEntry(item));
        tag.setInteger("fdm", 99);
        tag.setBoolean("m", true);
        root.setTag("scc_restock", tag);
        stack.stackTagCompound = root;
        RestockConfig config = RestockConfig.of(stack);
        assertEquals(
            1,
            config.items()
                .size());
        assertEquals(
            7,
            config.items()
                .get(0)
                .want());
        assertEquals(
            1,
            config.magnetFilter()
                .size());
        assertEquals(99 % RestockConfig.FEED_MODES.length, config.feedMode());
    }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, c);
        return new String(chars);
    }
}
