package io.github.miguelsilvaporto.sccport.iface;

import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.assertStackEquals;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.countOf;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.counts;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.interfaces;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.tagged;
import static io.github.miguelsilvaporto.sccport.iface.IfaceTestSupport.totalItems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class InterfaceEngineTest {

    @Test
    void refillsToAmountAndGivesBackExcessAndUnwanted() {
        Item a = IfaceTestSupport.stackable();
        Item b = IfaceTestSupport.stackable();
        IfaceTestInventory net = new IfaceTestInventory(4);
        net.put(0, stack(a, 50));
        net.put(1, stack(b, 10));
        List<IInventory> network = interfaces(net);

        InterfaceEngine engine = new InterfaceEngine();
        assertTrue(engine.setTemplateItem(0, stack(a, 1)));
        engine.setAmount(0, 20);
        assertEquals(TemplateKind.ITEM, engine.templateKind(0));
        assertEquals(1, engine.templateIcon(0).stackSize);
        assertEquals(20, engine.targetAmount(0));

        InterfaceStepResult first = engine.step(network);
        assertEquals(20, first.getRefilled());
        assertEquals(0, first.getReturned());
        assertFalse(first.hasError());
        assertEquals(20, engine.held(0));
        assertTrue(engine.templateMatches(0, stack(a, 7, 3)));
        assertFalse(engine.templateMatches(0, stack(b, 1)));
        assertEquals(Long.valueOf(30L), counts(net).get(ItemKey.of(stack(a, 1))));

        engine.setAmount(0, 10);
        InterfaceStepResult excess = engine.step(network);
        assertEquals(10, excess.getReturned());
        assertEquals(10, engine.held(0));
        assertEquals(Long.valueOf(40L), counts(net).get(ItemKey.of(stack(a, 1))));

        engine.setTemplateItem(0, stack(b, 1));
        InterfaceStepResult mismatch = engine.step(network);
        assertEquals(10, mismatch.getReturned());
        assertEquals(0, engine.held(0));
        assertEquals(Long.valueOf(50L), counts(net).get(ItemKey.of(stack(a, 1))));
        assertEquals(Long.valueOf(10L), counts(net).get(ItemKey.of(stack(b, 1))));

        InterfaceStepResult fillB = engine.step(network);
        assertEquals(10, fillB.getRefilled());
        assertEquals(10, engine.held(0));
        assertEquals(
            b,
            engine.heldPrototype(0)
                .getItem());
        assertEquals(0L, countOf(counts(net), stack(b, 1)));

        engine.clearTemplate(0);
        InterfaceStepResult cleared = engine.step(network);
        assertEquals(10, cleared.getReturned());
        assertEquals(0, engine.held(0));
        assertNull(engine.heldPrototype(0));
        assertEquals(Long.valueOf(10L), counts(net).get(ItemKey.of(stack(b, 1))));
        assertEquals(Long.valueOf(50L), counts(net).get(ItemKey.of(stack(a, 1))));
    }

    @Test
    void exactAndOreDictionaryRules() {
        Item a = IfaceTestSupport.stackable();
        Item b = IfaceTestSupport.stackable();
        ItemStack exact = tagged(stack(a, 1, 0), "kind", "one");
        ItemStack otherTag = tagged(stack(a, 9, 0), "kind", "two");
        ItemStack damaged = stack(a, 7, 3);
        IfaceTestInventory net = new IfaceTestInventory(5);
        net.put(0, exact.copy());
        net.put(1, otherTag.copy());
        net.put(2, damaged.copy());
        net.put(3, stack(b, 6));

        InterfaceEngine engine = new InterfaceEngine();
        assertTrue(engine.setTemplateExact(0, exact));
        engine.setAmount(0, 1);
        assertEquals(TemplateKind.EXACT, engine.templateKind(0));
        assertTrue(engine.templateMatches(0, exact));
        assertFalse(engine.templateMatches(0, otherTag));
        assertFalse(engine.templateMatches(0, damaged));
        assertFalse(engine.templateMatches(0, stack(a, 1)));
        InterfaceStepResult result = engine.step(interfaces(net));
        assertEquals(1, result.getRefilled());
        assertEquals(1, engine.held(0));
        assertEquals(ItemKey.of(exact), ItemKey.of(engine.heldPrototype(0)));
        assertEquals(0L, countOf(counts(net), exact));
        assertEquals(Long.valueOf(9L), counts(net).get(ItemKey.of(otherTag)));
        assertEquals(Long.valueOf(7L), counts(net).get(ItemKey.of(damaged)));

        // A loose item template matches every damage/NBT variant and picks a real matching key.
        InterfaceEngine loose = new InterfaceEngine();
        loose.setTemplateItem(0, stack(a, 1));
        loose.setAmount(0, 5);
        InterfaceStepResult looseResult = loose.step(interfaces(net));
        assertEquals(5, looseResult.getRefilled());
        assertEquals(5, loose.held(0));
        assertEquals(
            a,
            loose.heldPrototype(0)
                .getItem());
        assertTrue(loose.templateMatches(0, loose.heldPrototype(0)));
        assertEquals(11L, countOf(counts(net), otherTag) + countOf(counts(net), damaged));

        // Ore Dictionary name and glob, injected because Forge's OreDictionary needs the game boot.
        final String oreName = "sccTestInterfaceIngot";
        final String oreSpecial = "sccTestInterfaceIngotSpecial";
        final Item ingot = IfaceTestSupport.stackable();
        final Item special = IfaceTestSupport.stackable();
        OreLookup lookup = new OreLookup() {

            @Override
            public List<String> namesOf(ItemStack stack) {
                if (stack.getItem() == ingot) {
                    return Arrays.asList(oreName);
                }
                if (stack.getItem() == special) {
                    return Arrays.asList(oreSpecial);
                }
                return Arrays.asList();
            }
        };
        IfaceTestInventory ores = new IfaceTestInventory(4);
        ores.put(0, stack(ingot, 4));
        ores.put(1, stack(special, 6));

        InterfaceEngine exactOre = new InterfaceEngine();
        exactOre.setOreLookup(lookup);
        assertTrue(exactOre.setTemplateOre(0, oreName, stack(ingot, 1)));
        exactOre.setAmount(0, 5);
        assertEquals(TemplateKind.ORE_DICT, exactOre.templateKind(0));
        assertEquals(oreName, exactOre.templateOrePattern(0));
        assertTrue(exactOre.templateMatches(0, stack(ingot, 1, 7)));
        assertFalse(exactOre.templateMatches(0, stack(special, 1)));
        InterfaceStepResult oreResult = exactOre.step(interfaces(ores));
        assertEquals(4, oreResult.getRefilled());
        assertEquals(4, exactOre.held(0));
        assertEquals(
            ingot,
            exactOre.heldPrototype(0)
                .getItem());
        assertEquals(0L, countOf(counts(ores), stack(ingot, 1)));
        assertEquals(Long.valueOf(6L), counts(ores).get(ItemKey.of(stack(special, 1))));

        InterfaceEngine globOre = new InterfaceEngine();
        globOre.setOreLookup(lookup);
        assertTrue(globOre.setTemplateOre(0, "scctestinterfaceingot*", stack(ingot, 1)));
        globOre.setAmount(0, 5);
        assertTrue(globOre.templateMatches(0, stack(special, 1)));
        InterfaceStepResult globResult = globOre.step(interfaces(ores));
        assertEquals(5, globResult.getRefilled());
        assertEquals(5, globOre.held(0));
        assertTrue(globOre.templateMatches(0, globOre.heldPrototype(0)));
        assertEquals(10L, totalItems(counts(ores)) + exactOre.held(0) + globOre.held(0));
    }

    @Test
    void outsideInsertGoesToNetworkAndSimulationAgrees() {
        Item a = IfaceTestSupport.stackable();
        Item b = IfaceTestSupport.stackable();
        Item c = IfaceTestSupport.stackable();
        IfaceTestInventory net = new IfaceTestInventory(2, 64);
        net.put(0, stack(a, 50));
        InterfaceEngine engine = new InterfaceEngine();
        engine.setNetwork(interfaces(net));

        Map<ItemKey, Long> before = counts(net);
        net.resetCounters();
        ItemStack simulated = engine.insertExternal(stack(a, 20), true);
        assertNull(simulated);
        assertEquals(before, counts(net));
        assertEquals(0, net.writes);
        assertTrue(net.reads > 0);

        ItemStack real = engine.insertExternal(stack(a, 20), false);
        assertNull(real);
        assertEquals(Long.valueOf(70L), counts(net).get(ItemKey.of(stack(a, 1))));
        assertTrue(net.writes > 0);
        assertEquals(70L, totalItems(counts(net)));

        // Full network refuses the whole stack; the pipe keeps it.
        IfaceTestInventory full = new IfaceTestInventory(2, 64);
        full.put(0, stack(a, 64));
        full.put(1, stack(b, 64));
        engine.setNetwork(interfaces(full));
        full.resetCounters();
        Map<ItemKey, Long> fullBefore = counts(full);
        simulated = engine.insertExternal(stack(c, 5), true);
        assertNotNull(simulated);
        assertEquals(5, simulated.stackSize);
        assertEquals(fullBefore, counts(full));
        assertEquals(0, full.writes);
        real = engine.insertExternal(stack(c, 5), false);
        assertNotNull(real);
        assertEquals(5, real.stackSize);
        assertEquals(fullBefore, counts(full));
        assertEquals(0, full.writes);

        // A partial fit inserts what fits and returns the remainder.
        IfaceTestInventory limited = new IfaceTestInventory(2, 5);
        limited.put(0, stack(a, 3));
        engine.setNetwork(interfaces(limited));
        Map<ItemKey, Long> limitedBefore = counts(limited);
        simulated = engine.insertExternal(stack(a, 10), true);
        assertNotNull(simulated);
        assertEquals(3, simulated.stackSize);
        assertEquals(limitedBefore, counts(limited));
        assertEquals(0, limited.writes);
        real = engine.insertExternal(stack(a, 10), false);
        assertNotNull(real);
        assertEquals(3, real.stackSize);
        assertEquals(10L, totalItems(counts(limited)));

        // The caller's stack is never mutated.
        IfaceTestInventory room = new IfaceTestInventory(2, 64);
        engine.setNetwork(interfaces(room));
        ItemStack input = stack(b, 12);
        assertNull(engine.insertExternal(input, false));
        assertEquals(12, input.stackSize);
        assertEquals(0, input.getItemDamage());
    }

    @Test
    void itemViewNeverOffersMoreThanBuffered() {
        Item a = IfaceTestSupport.stackable();
        IfaceTestInventory net = new IfaceTestInventory(2, 64);
        net.put(0, stack(a, 100));
        InterfaceEngine engine = new InterfaceEngine();
        engine.setTemplateItem(0, stack(a, 1));
        engine.setAmount(0, 100);
        engine.step(interfaces(net));
        assertEquals(100, engine.held(0));

        InterfaceItemView view = engine.itemView();
        assertEquals(9, view.getSizeInventory());
        assertEquals(64, view.getInventoryStackLimit());
        assertEquals(9, view.getAccessibleSlotsFromSide(2).length);
        ItemStack offered = view.getStackInSlot(0);
        assertNotNull(offered);
        assertEquals(64, offered.stackSize);
        assertEquals(ItemKey.of(stack(a, 1)), ItemKey.of(offered));

        ItemStack taken = view.decrStackSize(0, 64);
        assertNotNull(taken);
        assertEquals(64, taken.stackSize);
        assertEquals(36, engine.held(0));
        assertEquals(36, view.getStackInSlot(0).stackSize);
        assertTrue(view.canExtractItem(0, stack(a, 1), 0));

        ItemStack rest = view.decrStackSize(0, 100);
        assertNotNull(rest);
        assertEquals(36, rest.stackSize);
        assertEquals(0, engine.held(0));
        assertNull(view.getStackInSlot(0));
        assertNull(view.decrStackSize(0, 1));
        assertFalse(view.canExtractItem(0, stack(a, 1), 0));

        // A full network refuses a pipe insert; a slot in a roomy network accepts it to the network.
        IfaceTestInventory full = new IfaceTestInventory(1, 64);
        full.put(0, stack(a, 64));
        engine.setNetwork(interfaces(full));
        view = engine.itemView();
        assertFalse(view.isItemValidForSlot(0, stack(a, 1)));
        assertFalse(view.canInsertItem(0, stack(a, 1), 0));
        full.resetCounters();
        view.setInventorySlotContents(0, stack(a, 1));
        assertEquals(0, full.writes);

        IfaceTestInventory room = new IfaceTestInventory(1, 64);
        engine.setNetwork(interfaces(room));
        assertTrue(view.isItemValidForSlot(0, stack(a, 3)));
        assertTrue(view.canInsertItem(0, stack(a, 3), 5));
        view.setInventorySlotContents(0, stack(a, 3));
        assertEquals(Long.valueOf(3L), counts(room).get(ItemKey.of(stack(a, 1))));
        assertEquals(0, engine.held(0));
        assertFalse(view.canInsertItem(99, stack(a, 1), 0));
        assertFalse(view.isItemValidForSlot(0, null));
    }

    @Test
    void stepReadsAreBoundedAndGrowWithTemplates() {
        Item a = IfaceTestSupport.stackable();
        Item b = IfaceTestSupport.stackable();
        IfaceTestInventory big = new IfaceTestInventory(1000);
        big.put(999, stack(b, 4));

        InterfaceEngine one = new InterfaceEngine();
        one.setTemplateItem(0, stack(a, 1));
        InterfaceStepResult single = one.step(interfaces(big));
        assertTrue(single.getSlotReads() <= InterfaceEngine.SLOT_WINDOW, "one template reads " + single.getSlotReads());
        assertEquals(single.getSlotReads(), big.reads);
        assertEquals(0, one.held(0));

        big.resetCounters();
        InterfaceEngine nine = new InterfaceEngine();
        for (int slot = 0; slot < InterfaceEngine.SLOTS; slot++) {
            Item missing = IfaceTestSupport.stackable();
            assertTrue(nine.setTemplateItem(slot, stack(missing, 1)));
        }
        InterfaceStepResult all = nine.step(interfaces(big));
        assertTrue(
            all.getSlotReads() <= InterfaceEngine.SLOTS * InterfaceEngine.SLOT_WINDOW,
            "nine templates read " + all.getSlotReads());
        assertTrue(all.getSlotReads() < 1000 * InterfaceEngine.SLOTS / 2);
        assertTrue(all.getSlotReads() >= InterfaceEngine.SLOT_WINDOW);
        assertTrue(big.reads <= InterfaceEngine.SLOTS * InterfaceEngine.SLOT_WINDOW);
        assertEquals(all.getSlotReads(), big.reads);

        // The rolling window keeps going across calls and finds the item at slot 999.
        IfaceTestInventory big2 = new IfaceTestInventory(1000);
        big2.put(999, stack(b, 2));
        InterfaceEngine finder = new InterfaceEngine();
        finder.setTemplateItem(0, stack(b, 1));
        finder.setAmount(0, 2);
        boolean found = false;
        for (int call = 0; call < 40 && !found; call++) {
            big2.resetCounters();
            InterfaceStepResult result = finder.step(interfaces(big2));
            assertTrue(result.getSlotReads() <= InterfaceEngine.SLOT_WINDOW);
            assertTrue(big2.reads <= InterfaceEngine.SLOT_WINDOW);
            if (finder.held(0) == 2) {
                found = true;
            }
        }
        assertTrue(found, "rolling window never reached slot 999");
        assertEquals(0L, countOf(counts(big2), stack(b, 1)));
    }

    @Test
    void giveBackKeepsOverflowWhenNetworkIsFull() {
        Item a = IfaceTestSupport.stackable();
        Item filler = IfaceTestSupport.stackable();
        IfaceTestInventory net = new IfaceTestInventory(2, 64);
        net.put(0, stack(a, 5));
        net.put(1, stack(filler, 64));
        InterfaceEngine engine = new InterfaceEngine();
        engine.setTemplateItem(0, stack(a, 1));
        engine.setAmount(0, 5);
        engine.step(interfaces(net));
        assertEquals(5, engine.held(0));
        assertNull(net.snapshot()[0]);
        net.put(0, stack(filler, 64));

        engine.clearTemplate(0);
        InterfaceStepResult full = engine.step(interfaces(net));
        assertEquals(0, full.getReturned());
        assertEquals(5, engine.held(0));
        assertNotNull(engine.heldPrototype(0));
        assertEquals(Long.valueOf(128L), counts(net).get(ItemKey.of(stack(filler, 1))));
        assertEquals(0L, countOf(counts(net), stack(a, 1)));

        net.put(0, null);
        InterfaceStepResult freed = engine.step(interfaces(net));
        assertEquals(5, freed.getReturned());
        assertEquals(0, engine.held(0));
        assertEquals(Long.valueOf(5L), counts(net).get(ItemKey.of(stack(a, 1))));
        assertEquals(Long.valueOf(64L), counts(net).get(ItemKey.of(stack(filler, 1))));
    }

    @Test
    void throwingInventoryDoesNotLoseOrDouble() {
        Item a = IfaceTestSupport.stackable();
        IfaceTestInventory first = new IfaceTestInventory(2, 64);
        first.put(0, stack(a, 6));
        IfaceTestInventory badRead = new IfaceTestInventory(2, 64);
        badRead.put(0, stack(a, 4));
        badRead.throwReadAt = 1;
        IfaceTestInventory third = new IfaceTestInventory(2, 64);
        third.put(0, stack(a, 3));
        List<IfaceTestInventory> nets = Arrays.asList(first, badRead, third);
        InterfaceEngine engine = new InterfaceEngine();
        engine.setTemplateItem(0, stack(a, 1));
        engine.setAmount(0, 10);
        Map<ItemKey, Long> before = counts(nets, engine);
        InterfaceStepResult readResult = engine.step(interfaces(first, badRead, third));
        assertFalse(readResult.hasError());
        Map<ItemKey, Long> after = counts(nets, engine);
        assertEquals(before, after);
        assertEquals(9, engine.held(0));
        assertEquals(Long.valueOf(4L), counts(badRead).get(ItemKey.of(stack(a, 1))));

        Item b = IfaceTestSupport.stackable();
        IfaceTestInventory src1 = new IfaceTestInventory(1, 64);
        src1.put(0, stack(b, 4));
        IfaceTestInventory badWrite = new IfaceTestInventory(1, 64);
        badWrite.put(0, stack(b, 4));
        badWrite.throwWriteAt = 1;
        List<IfaceTestInventory> nets2 = Arrays.asList(src1, badWrite);
        InterfaceEngine engine2 = new InterfaceEngine();
        engine2.setTemplateItem(0, stack(b, 1));
        engine2.setAmount(0, 8);
        Map<ItemKey, Long> before2 = counts(nets2, engine2);
        InterfaceStepResult writeResult = engine2.step(interfaces(src1, badWrite));
        assertTrue(writeResult.hasError());
        assertEquals(before2, counts(nets2, engine2));
        assertEquals(0, engine2.held(0));

        Item c = IfaceTestSupport.stackable();
        IfaceTestInventory target1 = new IfaceTestInventory(1, 1);
        IfaceTestInventory badTarget = new IfaceTestInventory(1, 64);
        badTarget.throwWriteAt = 1;
        InterfaceEngine engine3 = new InterfaceEngine();
        engine3.setNetwork(interfaces(target1, badTarget));
        Map<ItemKey, Long> before3 = counts(target1, badTarget);
        ItemStack remainder = engine3.insertExternal(stack(c, 3), false);
        assertNotNull(remainder);
        assertEquals(3, remainder.stackSize);
        assertEquals(before3, counts(target1, badTarget));

        // An inventory whose getSizeInventory throws is skipped; another that throws on validity
        // is skipped for insert; items already in it stay untouched.
        Item d = IfaceTestSupport.stackable();
        IfaceTestInventory good = new IfaceTestInventory(1, 64);
        good.put(0, stack(d, 3));
        IfaceTestInventory badSize = new IfaceTestInventory(1, 64);
        badSize.put(0, stack(d, 5));
        badSize.throwSize = true;
        InterfaceEngine sizeEngine = new InterfaceEngine();
        sizeEngine.setTemplateItem(0, stack(d, 1));
        sizeEngine.setAmount(0, 5);
        Map<ItemKey, Long> beforeSize = counts(Arrays.asList(good, badSize), sizeEngine);
        sizeEngine.step(interfaces(good, badSize));
        assertEquals(beforeSize, counts(Arrays.asList(good, badSize), sizeEngine));
        assertEquals(3, sizeEngine.held(0));

        IfaceTestInventory goodTarget = new IfaceTestInventory(1, 1);
        IfaceTestInventory badValidity = new IfaceTestInventory(1, 64);
        badValidity.throwValidityAt = 1;
        InterfaceEngine validityEngine = new InterfaceEngine();
        validityEngine.setNetwork(interfaces(goodTarget, badValidity));
        ItemStack validityRemainder = validityEngine.insertExternal(stack(c, 3), false);
        assertNotNull(validityRemainder);
        assertEquals(2, validityRemainder.stackSize);
        assertEquals(1L, totalItems(counts(goodTarget)));
        assertEquals(0L, totalItems(counts(badValidity)));
    }

    @Test
    void emptyBufferSplitsStacksForDrop() {
        Item a = IfaceTestSupport.stackable();
        IfaceTestInventory net = new IfaceTestInventory(2, 64);
        net.put(0, stack(a, 100));
        InterfaceEngine engine = new InterfaceEngine();
        engine.setTemplateItem(0, stack(a, 1));
        engine.setAmount(0, 100);
        engine.step(interfaces(net));
        assertEquals(100, engine.held(0));
        List<ItemStack> drops = engine.emptyBuffer();
        assertEquals(2, drops.size());
        assertEquals(64, drops.get(0).stackSize);
        assertEquals(36, drops.get(1).stackSize);
        assertEquals(0, engine.held(0));
        assertNull(engine.heldPrototype(0));
        assertTrue(
            engine.emptyBuffer()
                .isEmpty());
    }

    @Test
    void nbtRoundTripAndBrokenFallbacks() {
        Item a = IfaceTestSupport.stackable();
        Item b = IfaceTestSupport.stackable();
        IfaceTestInventory net = new IfaceTestInventory(4);
        net.put(0, stack(a, 30));
        ItemStack exact = tagged(stack(a, 10, 0), "kind", "x");
        net.put(1, exact.copy());
        net.put(2, stack(b, 5));
        final OreLookup oreLookup = new OreLookup() {

            @Override
            public List<String> namesOf(ItemStack stack) {
                return stack.getItem() == b ? Arrays.asList("sccNbtOreName") : Arrays.asList();
            }
        };
        InterfaceEngine engine = new InterfaceEngine();
        engine.setOreLookup(oreLookup);
        engine.setTemplateItem(0, stack(a, 1));
        engine.setAmount(0, 20);
        engine.setTemplateExact(1, tagged(stack(a, 1, 0), "kind", "x"));
        engine.setAmount(1, 0);
        engine.setTemplateOre(2, "sccNbtOre*", stack(b, 1));
        engine.setAmount(2, 3);
        engine.step(interfaces(net));
        assertEquals(20, engine.held(0));
        assertEquals(10, engine.held(1));
        assertEquals(3, engine.held(2));

        NBTTagCompound saved = engine.writeToNBT();
        InterfaceEngine loaded = new InterfaceEngine();
        loaded.setOreLookup(oreLookup);
        loaded.readFromNBT(saved);
        assertRoundTrip(engine, loaded);
        assertEquals(20, loaded.amount(0));
        assertEquals(0, loaded.amount(1));
        assertEquals(3, loaded.amount(2));
        assertEquals(TemplateKind.ITEM, loaded.templateKind(0));
        assertEquals(TemplateKind.EXACT, loaded.templateKind(1));
        assertEquals(TemplateKind.ORE_DICT, loaded.templateKind(2));
        assertEquals("sccNbtOre*", loaded.templateOrePattern(2));
        assertEquals(ItemKey.of(tagged(stack(a, 1, 0), "kind", "x")), ItemKey.of(loaded.templateIcon(1)));
        assertTrue(loaded.templateMatches(0, stack(a, 4, 2)));
        assertFalse(loaded.templateMatches(1, stack(a, 1, 0)));
        assertTrue(loaded.templateMatches(1, tagged(stack(a, 1, 0), "kind", "x")));
        assertTrue(loaded.templateMatches(2, stack(b, 1)));

        NBTTagCompound savedAgain = loaded.writeToNBT();
        InterfaceEngine loadedAgain = new InterfaceEngine();
        loadedAgain.readFromNBT(savedAgain);
        assertRoundTrip(loaded, loadedAgain);

        // Wrong types fall back to empty/default state without throwing.
        NBTTagCompound broken = new NBTTagCompound();
        broken.setInteger("filter", 5);
        broken.setString("amounts", "no");
        broken.setTag("buffer", new NBTTagString("no"));
        InterfaceEngine brokenEngine = new InterfaceEngine();
        brokenEngine.readFromNBT(broken);
        for (int slot = 0; slot < InterfaceEngine.SLOTS; slot++) {
            assertEquals(TemplateKind.EMPTY, brokenEngine.templateKind(slot));
            assertEquals(0, brokenEngine.amount(slot));
            assertEquals(0, brokenEngine.held(slot));
            assertNull(brokenEngine.heldPrototype(slot));
        }
        brokenEngine.readFromNBT(null);
        assertEquals(0, brokenEngine.held(0));

        // Corrupt entries and out-of-range values are skipped or clamped.
        NBTTagCompound corrupt = engine.writeToNBT();
        NBTTagList filter = new NBTTagList();
        filter.appendTag(new NBTTagString("bad"));
        filter.appendTag(new NBTTagString("i:missing:item"));
        filter.appendTag(new NBTTagString("x:missing:item|2"));
        filter.appendTag(new NBTTagString("t:"));
        filter.appendTag(new NBTTagString("!i:something"));
        corrupt.setTag("filter", filter);
        corrupt.setTag("amounts", new NBTTagIntArray(new int[] { -5, 999999, 42 }));
        NBTTagList items = new NBTTagList();
        NBTTagCompound slot0 = stack(a, 1).writeToNBT(new NBTTagCompound());
        slot0.setInteger("slot", 0);
        slot0.setInteger("n", -10);
        items.appendTag(slot0);
        NBTTagCompound slot1 = stack(b, 1).writeToNBT(new NBTTagCompound());
        slot1.setInteger("slot", 1);
        slot1.setInteger("n", 500000);
        items.appendTag(slot1);
        NBTTagCompound slot2 = stack(a, 1).writeToNBT(new NBTTagCompound());
        slot2.setInteger("slot", 2);
        slot2.setInteger("n", 0);
        items.appendTag(slot2);
        NBTTagCompound badSlot = stack(a, 1).writeToNBT(new NBTTagCompound());
        badSlot.setInteger("slot", 99);
        items.appendTag(badSlot);
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("id", "missing:item");
        unknown.setInteger("slot", 3);
        items.appendTag(unknown);
        NBTTagCompound buffer = new NBTTagCompound();
        buffer.setTag("Items", items);
        corrupt.setTag("buffer", buffer);
        InterfaceEngine corruptEngine = new InterfaceEngine();
        corruptEngine.readFromNBT(corrupt);
        for (int slot = 0; slot < InterfaceEngine.SLOTS; slot++) {
            assertEquals(TemplateKind.EMPTY, corruptEngine.templateKind(slot));
        }
        assertEquals(0, corruptEngine.amount(0));
        assertEquals(99999, corruptEngine.amount(1));
        assertEquals(42, corruptEngine.amount(2));
        assertEquals(1, corruptEngine.held(0));
        assertEquals(99999, corruptEngine.held(1));
        assertEquals(1, corruptEngine.held(2));
        assertEquals(0, corruptEngine.held(3));

        // A broken amount type also leaves amounts at zero.
        corrupt.setTag("amounts", new NBTTagList());
        InterfaceEngine corruptAmounts = new InterfaceEngine();
        corruptAmounts.readFromNBT(corrupt);
        assertEquals(0, corruptAmounts.amount(1));
    }

    private static void assertRoundTrip(InterfaceEngine expected, InterfaceEngine actual) {
        for (int slot = 0; slot < InterfaceEngine.SLOTS; slot++) {
            assertEquals(expected.templateKind(slot), actual.templateKind(slot));
            assertEquals(expected.templateOrePattern(slot), actual.templateOrePattern(slot));
            assertEquals(expected.amount(slot), actual.amount(slot));
            assertEquals(expected.targetAmount(slot), actual.targetAmount(slot));
            assertEquals(expected.held(slot), actual.held(slot));
            ItemStack expectedIcon = expected.templateIcon(slot);
            ItemStack actualIcon = actual.templateIcon(slot);
            if (expectedIcon == null) {
                assertNull(actualIcon);
            } else {
                assertNotNull(actualIcon);
                assertEquals(1, actualIcon.stackSize);
                assertStackEquals(expectedIcon, actualIcon);
            }
            ItemStack expectedHeld = expected.heldPrototype(slot);
            ItemStack actualHeld = actual.heldPrototype(slot);
            if (expectedHeld == null) {
                assertNull(actualHeld);
            } else {
                assertNotNull(actualHeld);
                assertEquals(1, actualHeld.stackSize);
                assertStackEquals(expectedHeld, actualHeld);
            }
        }
    }
}
