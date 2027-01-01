package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

class OrderBookTest {

    @org.junit.jupiter.api.BeforeAll
    static void registerTheController() {
        try {
            net.minecraft.tileentity.TileEntity.addMapping(
                io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController.class,
                "scc_test_order_book_controller");
        } catch (IllegalArgumentException | IllegalStateException e) {
            // Another test class registered it first.
        }
    }


    private static ItemKey key(int id) {
        Item item = OrderTestSupport.registeredItem();
        return ItemKey.of(OrderTestSupport.stack(item, 1, id));
    }

    private static NBTTagCompound listTag(String id, String name, boolean topUp, NBTTagCompound... lines) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", id);
        tag.setString("name", name);
        tag.setBoolean("topup", topUp);
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound line : lines) {
            list.appendTag(line);
        }
        tag.setTag("lines", list);
        return tag;
    }

    private static NBTTagCompound lineTag(String encoded, long amount) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", encoded);
        tag.setLong("n", amount);
        return tag;
    }

    @Test
    void readEnforcesNameLineAmountAndDuplicateRules() {
        ItemKey a = key(0);
        ItemKey b = key(1);
        String encodedA = TerminalItemCodec.encodeKey(a);
        String encodedB = TerminalItemCodec.encodeKey(b);
        assertNotNull(encodedA);
        assertNotNull(encodedB);
        String longName = "  " + "0123456789012345678901234567890123456789  ";
        NBTTagCompound raw = listTag(
            "L7",
            longName,
            true,
            lineTag(encodedA, 0L),
            lineTag(encodedA, OrderBook.MAX_AMOUNT + 500L),
            lineTag(encodedB, 42L),
            lineTag("not-a-key", 5L),
            lineTag("", 5L));

        OrderBook.OrderList list = OrderBook.OrderList.read(raw);
        assertEquals("L7", list.id());
        assertEquals(
            32,
            list.name()
                .length());
        assertEquals("01234567890123456789012345678901", list.name());
        assertTrue(list.topUp());
        assertEquals(
            2,
            list.lines()
                .size());
        assertEquals(
            a,
            list.lines()
                .get(0)
                .key());
        assertEquals(
            OrderBook.MAX_AMOUNT,
            list.lines()
                .get(0)
                .amount(),
            "duplicates merge and are capped");
        assertEquals(
            42L,
            list.lines()
                .get(1)
                .amount());

        OrderBook.OrderList over = OrderBook.OrderList.read(listTag("", "  ", false, lineTag(encodedA, 0L)));
        assertEquals("", over.name());
        assertEquals(
            1,
            over.lines()
                .size());
        assertEquals(
            1L,
            over.lines()
                .get(0)
                .amount(),
            "zero clamps to one");
    }

    @Test
    void readStopsAtMaximumLines() {
        String encoded = TerminalItemCodec.encodeKey(key(0));
        assertNotNull(encoded);
        NBTTagCompound[] lines = new NBTTagCompound[OrderBook.MAX_LINES + 10];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = lineTag(encoded, 1L);
        }
        OrderBook.OrderList list = OrderBook.OrderList.read(listTag("", "Many", true, lines));
        assertEquals(
            1,
            list.lines()
                .size(),
            "same item merges into one line");
        assertEquals(
            OrderBook.MAX_LINES + 10,
            list.lines()
                .get(0)
                .amount(),
            "duplicates merge their amounts");

        NBTTagCompound[] distinct = new NBTTagCompound[OrderBook.MAX_LINES + 10];
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int i = 0; i < distinct.length; i++) {
            ItemKey key = key(i);
            keys.add(key);
            distinct[i] = lineTag(TerminalItemCodec.encodeKey(key), 1L);
        }
        OrderBook.OrderList many = OrderBook.OrderList.read(listTag("", "Many", true, distinct));
        assertEquals(
            OrderBook.MAX_LINES,
            many.lines()
                .size());
        assertEquals(
            keys.get(0),
            many.lines()
                .get(0)
                .key());
    }

    @Test
    void putAssignsIdsKeepsNamesOnUpdateAndEnforcesListLimit() {
        OrderBook book = new OrderBook();
        assertEquals(
            "L1",
            book.put(new OrderBook.OrderList("", "First", true, Collections.<OrderBook.Line>emptyList())));
        assertEquals(
            "L2",
            book.put(new OrderBook.OrderList("", "Second", false, Collections.<OrderBook.Line>emptyList())));
        assertEquals(
            "First",
            book.byId("L1")
                .name());
        assertEquals(
            "Second",
            book.byId("L2")
                .name());

        assertEquals(
            "L1",
            book.put(new OrderBook.OrderList("L1", "  ", false, Collections.<OrderBook.Line>emptyList())));
        assertEquals(
            "First",
            book.byId("L1")
                .name(),
            "empty name keeps the old one");
        assertFalse(
            book.byId("L1")
                .topUp());

        assertEquals(
            "L1",
            book.put(new OrderBook.OrderList("L1", "Renamed", true, Collections.<OrderBook.Line>emptyList())));
        assertEquals(
            "Renamed",
            book.byId("L1")
                .name());

        String unknownId = book
            .put(new OrderBook.OrderList("L99", "Other", true, Collections.<OrderBook.Line>emptyList()));
        assertEquals("L3", unknownId, "unknown ids are assigned a fresh id");

        for (int i = 3; i < OrderBook.MAX_LISTS; i++) {
            assertNotNull(
                book.put(new OrderBook.OrderList("", "List " + i, true, Collections.<OrderBook.Line>emptyList())));
        }
        assertEquals(
            OrderBook.MAX_LISTS,
            book.lists()
                .size());
        assertNull(book.put(new OrderBook.OrderList("", "Too many", true, Collections.<OrderBook.Line>emptyList())));
        assertTrue(
            book.put(new OrderBook.OrderList("L5", "Still fits", true, Collections.<OrderBook.Line>emptyList()))
                != null);
        assertTrue(book.remove("L5"));
        assertFalse(book.remove("L5"));
        assertNull(book.byId(null));
    }

    @Test
    void saveLoadRoundTripsListsCounterAndEmptyBook() {
        OrderBook book = new OrderBook();
        ItemKey a = key(2);
        ItemKey b = key(3);
        String id = book.put(
            new OrderBook.OrderList(
                "",
                "Kit",
                true,
                Arrays.asList(new OrderBook.Line(a, 64L), new OrderBook.Line(b, 1000000L))));
        assertNotNull(id);

        NBTTagCompound tag = new NBTTagCompound();
        book.save(tag);
        assertTrue(tag.hasKey("orderlists"));
        assertEquals(2, tag.getInteger("orderlistnext"));

        OrderBook loaded = new OrderBook();
        loaded.load(tag);
        assertEquals(
            1,
            loaded.lists()
                .size());
        OrderBook.OrderList list = loaded.byId(id);
        assertNotNull(list);
        assertEquals("Kit", list.name());
        assertTrue(list.topUp());
        assertEquals(
            a,
            list.lines()
                .get(0)
                .key());
        assertEquals(
            64L,
            list.lines()
                .get(0)
                .amount());
        assertEquals(
            b,
            list.lines()
                .get(1)
                .key());
        assertEquals(
            1000000L,
            list.lines()
                .get(1)
                .amount());
        assertEquals(
            "L2",
            loaded.put(new OrderBook.OrderList("", "Next", true, Collections.<OrderBook.Line>emptyList())));

        loaded.load(new NBTTagCompound());
        assertTrue(loaded.isEmpty(), "loading a tag without lists clears the book");
        assertEquals(
            "L1",
            loaded.put(new OrderBook.OrderList("", "Again", true, Collections.<OrderBook.Line>emptyList())),
            "the counter resets after a clear");

        // Bounded load: corrupt entries, duplicate ids, more than 24 lists.
        NBTTagCompound bad = new NBTTagCompound();
        NBTTagList lists = new NBTTagList();
        for (int i = 0; i < OrderBook.MAX_LISTS + 5; i++) {
            lists.appendTag(listTag("L" + (i + 1), "N" + i, true));
        }
        lists.appendTag(listTag("", "No id", true));
        bad.setTag("orderlists", lists);
        bad.setInteger("orderlistnext", 3);
        OrderBook bounded = new OrderBook();
        bounded.load(bad);
        assertEquals(
            OrderBook.MAX_LISTS,
            bounded.lists()
                .size());
        assertNull(
            bounded.put(new OrderBook.OrderList("", "Next", true, Collections.<OrderBook.Line>emptyList())),
            "a full book rejects another list");
        assertTrue(bounded.remove("L1"));
        assertEquals(
            "L25",
            bounded.put(new OrderBook.OrderList("", "Next", true, Collections.<OrderBook.Line>emptyList())),
            "counter follows the highest L number");
    }

    @Test
    void controllerPersistsAndCopiesListsWithSettings() {
        TileEntityCalculatorController source = new TileEntityCalculatorController();
        String id = source.orderBook()
            .put(
                new OrderBook.OrderList(
                    "",
                    "Base kit",
                    true,
                    Collections.singletonList(new OrderBook.Line(key(4), 16L))));
        assertNotNull(id);

        NBTTagCompound saved = new NBTTagCompound();
        source.writeToNBT(saved);
        TileEntityCalculatorController reloaded = new TileEntityCalculatorController();
        reloaded.readFromNBT(saved);
        assertNotNull(
            reloaded.orderBook()
                .byId(id));
        assertEquals(
            16L,
            reloaded.orderBook()
                .byId(id)
                .lines()
                .get(0)
                .amount());

        NBTTagCompound settings = source.captureSettings();
        assertNotNull(settings);
        assertTrue(settings.hasKey("orderlists"));
        TileEntityCalculatorController target = new TileEntityCalculatorController();
        target.orderBook()
            .put(new OrderBook.OrderList("", "Old", true, Collections.<OrderBook.Line>emptyList()));
        target.applySettings(settings);
        assertNotNull(
            target.orderBook()
                .byId(id));
        assertEquals(
            "Base kit",
            target.orderBook()
                .byId(id)
                .name());

        TileEntityCalculatorController cleared = new TileEntityCalculatorController();
        cleared.orderBook()
            .put(new OrderBook.OrderList("", "Old", true, Collections.<OrderBook.Line>emptyList()));
        cleared.applySettings(new NBTTagCompound());
        assertTrue(
            cleared.orderBook()
                .isEmpty(),
            "pasting settings without lists clears old lists");
    }
}
