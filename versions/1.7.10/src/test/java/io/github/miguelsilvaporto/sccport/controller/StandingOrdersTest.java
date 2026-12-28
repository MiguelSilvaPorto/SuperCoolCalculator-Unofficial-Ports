package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;

/** Standing order ops, validation, loop protection, limits and wire format. */
class StandingOrdersTest {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(40000);

    private static Item registeredItem() {
        Item item = new Item();
        int id = NEXT_ID.getAndIncrement();
        String name = "scc_standing_test:item" + id;
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register standing order test item", e);
        }
    }

    private static String entry(Item item) {
        return "i:" + Item.itemRegistry.getNameForObject(item);
    }

    private static String body(String input, String output, int mode, long threshold, int maxJobs) {
        return input + "\t" + output + "\t" + mode + "\t" + threshold + "\t" + maxJobs;
    }

    @Test
    void opsValidateInputOutputLoopAndLimits() {
        Item a = registeredItem();
        Item b = registeredItem();
        Item c = registeredItem();
        String entryA = entry(a);
        String entryB = entry(b);
        String entryC = entry(c);
        StandingOrders orders = new StandingOrders();
        assertEquals("bad", orders.apply(null));
        assertEquals("bad", orders.apply(""));
        assertEquals("bad", orders.apply("x"));
        assertEquals("bad", orders.apply("!missing"));
        assertNull(orders.apply("-missing"), "deleting an unknown rule is a no-op as in the original");
        assertEquals("bad", orders.apply("+too-few\tfields"));
        assertEquals("input", orders.apply("+" + "i:missing_item" + "\t" + entryB + "\t0\t1000\t2"));
        assertEquals("output", orders.apply("+" + entryA + "\t" + "i:missing_item" + "\t0\t1000\t2"));
        assertEquals("bad", orders.apply("+" + entryA + "\t" + entryB + "\tnot-a-number\t1000\t2"));
        assertEquals("input", orders.apply("+" + "t:" + "   " + "\t" + entryB + "\t0\t1000\t2"));

        assertNull(orders.apply("+" + body(entryA, entryB, 0, 1000, 2)));
        StandingOrders.Rule rule = orders.rules()
            .get(0);
        assertEquals(
            4,
            rule.id()
                .length());
        assertTrue(rule.enabled());
        assertEquals(StandingOrders.MODE_INFLOW, rule.mode());
        assertEquals(1000L, rule.threshold());
        assertEquals(2, rule.maxJobs());
        assertEquals(entryA, rule.input());
        assertEquals(entryB, rule.output());

        // Edit clamps numbers.
        assertNull(orders.apply("=" + rule.id() + "\t" + body(entryA, entryC, 1, 9999999999L, 99)));
        assertEquals(StandingOrders.MODE_OVERFLOW, rule.mode());
        assertEquals(1000000000L, rule.threshold());
        assertEquals(StandingOrders.MAX_JOBS, rule.maxJobs());
        assertEquals(entryC, rule.output());

        // Editing the same rule does not conflict with itself; a reverse rule loops.
        assertNull(orders.apply("=" + rule.id() + "\t" + body(entryA, entryC, 1, 10, 1)));
        assertEquals("loop", orders.apply("+" + body(entryC, entryA, 0, 1000, 2)));
        assertEquals("bad", orders.apply("=missing\t" + body(entryA, entryC, 0, 1000, 2)));

        // Toggle and delete.
        assertNull(orders.apply("!" + rule.id()));
        assertFalse(rule.enabled());
        assertNull(orders.apply("!" + rule.id()));
        assertTrue(rule.enabled());
        assertNull(orders.apply("-" + rule.id()));
        assertTrue(orders.isEmpty());

        // 16 rules maximum.
        StandingOrders many = new StandingOrders();
        for (int i = 0; i < StandingOrders.MAX_RULES; i++) {
            assertNull(many.apply("+" + body(entryA, entryB, 0, i, 2)));
        }
        assertEquals("full", many.apply("+" + body(entryA, entryB, 0, 100, 2)));
        assertEquals(
            StandingOrders.MAX_RULES,
            many.rules()
                .size());
    }

    @Test
    void encodeDecodePreservesEveryFieldAndIgnoresDamagedLines() {
        Item a = registeredItem();
        Item b = registeredItem();
        StandingOrders orders = new StandingOrders();
        String entryA = entry(a);
        String entryB = entry(b);
        String ops = "+" + body(entryA, entryB, 1, 4096, 4);
        assertNull(orders.apply(ops));
        StandingOrders.Rule rule = orders.rules()
            .get(0);
        assertNull(orders.apply("!" + rule.id()));
        String encoded = orders.encode();
        assertTrue(encoded.contains("\t4096\t4\t0\t"));
        StandingOrders loaded = new StandingOrders();
        loaded.loadEncoded(encoded);
        assertEquals(encoded, loaded.encode());
        StandingOrders.Rule copy = loaded.rules()
            .get(0);
        assertEquals(rule.id(), copy.id());
        assertEquals(entryA, copy.input());
        assertEquals(entryB, copy.output());
        assertEquals(StandingOrders.MODE_OVERFLOW, copy.mode());
        assertEquals(4096L, copy.threshold());
        assertEquals(4, copy.maxJobs());
        assertFalse(copy.enabled());

        List<StandingOrders.Rule> decoded = StandingOrders
            .decode("broken line\n" + encoded + "\nnot\tnumber\tline\t0\t0\t1\t1\tdamaged");
        assertEquals(1, decoded.size());
        assertEquals(
            rule.id(),
            decoded.get(0)
                .id());
        assertTrue(
            StandingOrders.decode(null)
                .isEmpty());
        assertTrue(
            StandingOrders.decode("")
                .isEmpty());
        assertNotEquals(null, encoded);
    }

    @Test
    void inputEntriesOutputEntriesAndDisplayNamesWork() {
        Item a = registeredItem();
        Item b = registeredItem();
        String nameA = Item.itemRegistry.getNameForObject(a);
        String entryA = entry(a);
        assertEquals(entryA, StandingOrders.inputEntry(nameA));
        assertEquals("t:notAnItem", StandingOrders.inputEntry("#notAnItem"));
        assertEquals("t:*ore*", StandingOrders.inputEntry("*ore*"));
        assertNull(StandingOrders.inputEntry("  "));
        assertEquals(entry(b), StandingOrders.outputEntry(new ItemStack(b)));
        assertNull(StandingOrders.outputEntry(null));
        assertTrue(StandingOrders.validInput(entryA));
        assertTrue(StandingOrders.validInput("t:ingot*"));
        assertFalse(StandingOrders.validInput("i:missing_item"));
        assertFalse(StandingOrders.validInput("t:"));
        assertFalse(StandingOrders.validInput("x:bad"));
        assertTrue(StandingOrders.validOutput(StandingOrders.SMELT));
        assertTrue(StandingOrders.validOutput(entry(b)));
        assertFalse(StandingOrders.validOutput("i:missing_item"));
        assertNotNull(StandingOrders.iconForInput(entryA));
        assertNotNull(StandingOrders.entryDisplayName(entryA));
        assertEquals("Furnace result", StandingOrders.entryDisplayName(StandingOrders.SMELT));
        assertEquals("#ingotIron", StandingOrders.entryDisplayName("t:ingotIron"));
        assertEquals("", StandingOrders.entryDisplayName(null));
        assertEquals("", StandingOrders.describe(null));
    }
}
