package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.assertStackEquals;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TransferSettingsTest {

    @Test
    void nbtRoundTripKeepsEverySettingAndFilterField() {
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.setRedstone(RedstoneMode.LOW);
        settings.setImportBlacklist(true);
        settings.setCraftExports(true);
        settings.setOrderLoud(true);
        settings.setEnergyMode(true);
        settings.sides()
            .set(SideModes.ITEMS, 0, SideModes.IN);
        settings.sides()
            .set(SideModes.ITEMS, 2, SideModes.BOTH);
        settings.sides()
            .set(SideModes.ITEMS, 5, SideModes.OFF);
        settings.sides()
            .set(SideModes.FLUIDS, 1, SideModes.OUT);
        settings.sides()
            .set(SideModes.CHEMICALS, 3, SideModes.FUEL);

        Item iron = stackable();
        Item diamond = stackable();
        Item gold = stackable();
        ItemStack exact = tagged(stack(iron, 1, 3), "owner", "steve");
        settings.importList()
            .setFilter(0, exact);
        settings.importList()
            .setExact(0, true);
        settings.importList()
            .setKeep(0, 17);
        settings.importList()
            .setFilter(5, stack(diamond, 1));
        settings.importList()
            .setTag(5, "ingot*");
        settings.importList()
            .setDeny(5, true);
        settings.importList()
            .setKeep(5, 2);
        settings.importList()
            .setFilter(26, stack(gold, 1));
        settings.importList()
            .setKeep(26, 9999);
        settings.exportList()
            .setFilter(3, stack(iron, 1));
        settings.exportList()
            .setKeep(3, 12);
        settings.exportList()
            .setFilter(7, stack(gold, 1, 2));
        settings.exportList()
            .setExact(7, true);

        NBTTagCompound saved = settings.writeToNBT();
        TransferSettings loaded = new TransferSettings();
        loaded.readFromNBT(saved);

        assertEquals(TransferMode.BOTH, loaded.mode());
        assertEquals(RedstoneMode.LOW, loaded.redstone());
        assertTrue(loaded.importBlacklist());
        assertTrue(loaded.craftExports());
        assertTrue(loaded.orderLoud());
        assertFalse(loaded.quiet());
        assertTrue(loaded.energyMode());
        for (int kind = 0; kind < SideModes.TYPES; kind++) {
            for (int face = 0; face < SideModes.FACES; face++) {
                assertEquals(
                    settings.sides()
                        .get(kind, face),
                    loaded.sides()
                        .get(kind, face),
                    "side " + kind + "." + face);
            }
        }
        assertFilterEquals(settings.importList(), loaded.importList());
        assertFilterEquals(settings.exportList(), loaded.exportList());
        assertEquals(
            ItemKey.of(tagged(stack(iron, 1, 3), "owner", "steve")),
            ItemKey.of(
                loaded.importList()
                    .getFilter(0)));
        assertEquals(
            1,
            loaded.importList()
                .getFilter(0).stackSize);
        assertEquals(
            "ingot*",
            loaded.importList()
                .getTag(5));
        assertTrue(
            loaded.importList()
                .isDenied(5));
        assertEquals(
            2,
            loaded.importList()
                .getKeep(5));
        assertEquals(
            9999,
            loaded.importList()
                .getKeep(26));
        assertEquals(
            12,
            loaded.exportList()
                .getKeep(3));
        assertTrue(
            loaded.exportList()
                .isExact(7));

        // Writing the loaded settings again produces the same data.
        NBTTagCompound again = loaded.writeToNBT();
        assertEquals(saved, again);
    }

    private static void assertFilterEquals(FilterList expected, FilterList actual) {
        for (int slot = 0; slot < FilterList.SLOTS; slot++) {
            ItemStack expectedStack = expected.getFilter(slot);
            ItemStack actualStack = actual.getFilter(slot);
            if (expectedStack == null) {
                assertNull(actualStack, "slot " + slot);
            } else {
                assertNotNull(actualStack, "slot " + slot);
                assertEquals(ItemKey.of(expectedStack), ItemKey.of(actualStack), "slot " + slot);
                assertEquals(1, actualStack.stackSize, "slot " + slot);
            }
            assertEquals(expected.getTag(slot), actual.getTag(slot), "tag " + slot);
            assertEquals(expected.isExact(slot), actual.isExact(slot), "exact " + slot);
            assertEquals(expected.isDenied(slot), actual.isDenied(slot), "deny " + slot);
            assertEquals(expected.getKeep(slot), actual.getKeep(slot), "keep " + slot);
        }
    }

    @Test
    void brokenAndUnknownNbtFallsBackToDefaults() {
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.BOTH);
        settings.setRedstone(RedstoneMode.HIGH);
        settings.importList()
            .setFilter(0, stack(stackable(), 1));

        // Wrong types and unknown values are ignored, not accepted or crashed on.
        NBTTagCompound broken = new NBTTagCompound();
        broken.setString("mode", "export");
        broken.setInteger("redstone", 99);
        broken.setString("blacklist", "yes");
        broken.setString("craftExports", "yes");
        broken.setInteger("energy", 2);
        broken.setString("sides", "not bytes");
        broken.setString("filters", "not a list");
        settings.readFromNBT(broken);
        assertEquals(TransferMode.IMPORT, settings.mode());
        assertEquals(RedstoneMode.IGNORE, settings.redstone());
        assertFalse(settings.importBlacklist());
        assertFalse(settings.craftExports());
        assertTrue(settings.energyMode());
        assertTrue(
            settings.importList()
                .isEmpty());
        assertTrue(
            settings.exportList()
                .isEmpty());
        for (int kind = 0; kind < SideModes.TYPES; kind++) {
            assertFalse(
                settings.sides()
                    .manual(kind));
        }

        // Wrong side array length resets all sides; bad bytes in a full array become AUTO.
        NBTTagCompound sidesBroken = new NBTTagCompound();
        sidesBroken.setInteger("mode", 2);
        sidesBroken.setInteger("redstone", 2);
        sidesBroken.setByteArray("sides", new byte[17]);
        settings.readFromNBT(sidesBroken);
        assertEquals(TransferMode.BOTH, settings.mode());
        assertEquals(RedstoneMode.LOW, settings.redstone());
        assertFalse(
            settings.sides()
                .manual(SideModes.ITEMS));

        byte[] bytes = new byte[18];
        bytes[0] = (byte) SideModes.IN;
        bytes[1] = (byte) 99;
        bytes[2] = (byte) -1;
        bytes[3] = (byte) SideModes.BOTH;
        NBTTagCompound sidesPartial = new NBTTagCompound();
        sidesPartial.setByteArray("sides", bytes);
        settings.readFromNBT(sidesPartial);
        assertEquals(
            SideModes.IN,
            settings.sides()
                .get(SideModes.ITEMS, 0));
        assertEquals(
            SideModes.AUTO,
            settings.sides()
                .get(SideModes.ITEMS, 1));
        assertEquals(
            SideModes.AUTO,
            settings.sides()
                .get(SideModes.ITEMS, 2));
        assertEquals(
            SideModes.BOTH,
            settings.sides()
                .get(SideModes.ITEMS, 3));
        assertEquals(
            SideModes.AUTO,
            settings.sides()
                .get(SideModes.FLUIDS, 0));

        // Filter list with invalid entries: skip bad entries, keep valid ones, sanitize fields.
        Item iron = stackable();
        Item diamond = stackable();
        Item gold = stackable();
        NBTTagCompound filters = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        NBTTagCompound valid = new NBTTagCompound();
        valid.setInteger("list", 0);
        valid.setInteger("slot", 4);
        valid.setTag("stack", stack(iron, 1, 1).writeToNBT(new NBTTagCompound()));
        valid.setInteger("keep", 100000);
        valid.setBoolean("exact", true);
        valid.setBoolean("deny", true);
        valid.setInteger("tag", 12);
        list.appendTag(valid);

        NBTTagCompound fallbackStack = new NBTTagCompound();
        fallbackStack.setInteger("list", 1);
        fallbackStack.setInteger("slot", 9);
        fallbackStack.setString("id", Item.itemRegistry.getNameForObject(diamond));
        fallbackStack.setInteger("damage", 2);
        fallbackStack.setString("keep", "lots");
        list.appendTag(fallbackStack);

        NBTTagCompound invalidSlot = new NBTTagCompound();
        invalidSlot.setInteger("list", 0);
        invalidSlot.setInteger("slot", 27);
        invalidSlot.setTag("stack", stack(gold, 1).writeToNBT(new NBTTagCompound()));
        list.appendTag(invalidSlot);

        NBTTagCompound invalidList = new NBTTagCompound();
        invalidList.setInteger("list", 2);
        invalidList.setInteger("slot", 1);
        invalidList.setTag("stack", stack(gold, 1).writeToNBT(new NBTTagCompound()));
        list.appendTag(invalidList);

        NBTTagCompound unknownItem = new NBTTagCompound();
        unknownItem.setInteger("list", 0);
        unknownItem.setInteger("slot", 6);
        unknownItem.setString("id", "no_such_item");
        list.appendTag(unknownItem);

        NBTTagCompound badTypes = new NBTTagCompound();
        badTypes.setString("list", "zero");
        badTypes.setString("slot", "zero");
        list.appendTag(badTypes);

        NBTTagCompound blankTag = new NBTTagCompound();
        blankTag.setInteger("list", 0);
        blankTag.setInteger("slot", 8);
        blankTag.setTag("stack", stack(iron, 1).writeToNBT(new NBTTagCompound()));
        blankTag.setString("tag", "   ");
        list.appendTag(blankTag);

        filters.setTag("filters", list);
        settings.readFromNBT(filters);
        assertNotNull(
            settings.importList()
                .getFilter(4));
        assertStackEquals(
            stack(iron, 1, 1),
            settings.importList()
                .getFilter(4));
        assertEquals(
            FilterList.KEEP_MAX,
            settings.importList()
                .getKeep(4));
        assertTrue(
            settings.importList()
                .isExact(4));
        assertTrue(
            settings.importList()
                .isDenied(4));
        assertNull(
            settings.importList()
                .getTag(4));
        assertNotNull(
            settings.exportList()
                .getFilter(9));
        assertStackEquals(
            stack(diamond, 1, 2),
            settings.exportList()
                .getFilter(9));
        assertEquals(
            0,
            settings.exportList()
                .getKeep(9));
        assertNull(
            settings.importList()
                .getFilter(27));
        assertNull(
            settings.importList()
                .getFilter(6));
        assertNotNull(
            settings.importList()
                .getFilter(8));
        assertNull(
            settings.importList()
                .getTag(8));

        // Missing keys and null tags fall back to defaults without throwing.
        TransferSettings fresh = new TransferSettings();
        fresh.setMode(TransferMode.BOTH);
        fresh.readFromNBT(new NBTTagCompound());
        assertEquals(TransferMode.IMPORT, fresh.mode());
        fresh.readFromNBT(null);
        assertEquals(TransferMode.IMPORT, fresh.mode());

        // Invalid modes/redstone ids from valid numeric tags fall back to defaults.
        NBTTagCompound unknownIds = new NBTTagCompound();
        unknownIds.setInteger("mode", 42);
        unknownIds.setInteger("redstone", -3);
        fresh.readFromNBT(unknownIds);
        assertEquals(TransferMode.IMPORT, fresh.mode());
        assertEquals(RedstoneMode.IGNORE, fresh.redstone());
    }

    @Test
    void filterListRulesAndSettersBehaveLikeTheOriginal() {
        Item item = stackable();
        FilterList list = new FilterList();
        assertTrue(list.isEmpty());
        assertFalse(list.hasPositive());
        assertTrue(list.accepts(stack(item, 5), false));
        assertTrue(list.accepts(stack(item, 5), true));
        assertFalse(list.matchesAny(stack(item, 5)));

        assertTrue(list.setFilter(0, stack(item, 5, 1)));
        assertFalse(list.setFilter(1, stack(item, 3, 1)), "duplicate entries are refused");
        assertEquals(1, list.getFilter(0).stackSize);
        list.setKeep(0, 20000);
        assertEquals(9999, list.getKeep(0));
        list.setKeep(0, -5);
        assertEquals(0, list.getKeep(0));
        list.setKeep(0, 7);
        assertTrue(list.setTag(0, "ingot*"));
        assertFalse(list.setExact(0, true), "tag entries cannot be exact");
        assertTrue(list.toggleDeny(0));
        assertTrue(list.isDenied(0));
        assertFalse(list.matchesSlot(0, stack(item, 1, 1)));

        // Clearing a slot clears every piece of its state.
        assertTrue(list.setFilter(0, null));
        assertNull(list.getFilter(0));
        assertNull(list.getTag(0));
        assertFalse(list.isDenied(0));
        assertEquals(0, list.getKeep(0));

        // A returned filter is a copy.
        list.setFilter(2, stack(item, 1, 4));
        ItemStack returned = list.getFilter(2);
        returned.stackSize = 10;
        assertEquals(1, list.getFilter(2).stackSize);

        // copyFrom copies everything.
        list.setKeep(2, 9);
        FilterList copy = new FilterList();
        copy.copyFrom(list);
        assertNotNull(copy.getFilter(2));
        assertEquals(9, copy.getKeep(2));
        copy.clear();
        assertTrue(copy.isEmpty());
        assertNotNull(list.getFilter(2));
    }

    @Test
    void tierNumbersAndIdlePacingMatchTheOriginal() {
        assertTier(TransferTier.BASIC, 40, 1, 1000L, 32);
        assertTier(TransferTier.RED_DWARF, 20, 2, 8000L, 64);
        assertTier(TransferTier.YELLOW_STAR, 10, 4, 64000L, 128);
        assertTier(TransferTier.BLUE_GIANT, 5, 8, 512000L, 256);
        assertTier(TransferTier.NEUTRON_STAR, 2, 16, TransferTier.UNLIMITED_ENERGY, 512);
        assertTier(TransferTier.SINGULARITY, 1, 64, TransferTier.UNLIMITED_ENERGY, 16384);
        assertEquals(128, TransferTier.SINGULARITY.itemsPerPass(128));
        assertEquals(32, TransferTier.SINGULARITY.itemsPerPass(5));
        assertEquals(64, TransferTier.RED_DWARF.itemsPerPass(1));

        assertEquals(1, TransferPacing.nextIdleRuns(0, false));
        assertEquals(8, TransferPacing.nextIdleRuns(8, false));
        assertEquals(0, TransferPacing.nextIdleRuns(5, true));
        assertEquals(1, TransferPacing.nextIdleRuns(-3, false));
        assertTrue(TransferPacing.pacedRest(4));
        assertFalse(TransferPacing.pacedRest(3));
        assertEquals(0, TransferPacing.wakeIdleRuns());

        for (TransferTier tier : TransferTier.values()) {
            assertEquals(tier.ticksPerOperation(), TransferPacing.nextCooldown(tier, true, 7));
        }
        assertPacing(TransferTier.BASIC, new int[] { 40, 40, 40, 40, 40, 40, 40, 40 });
        assertPacing(TransferTier.RED_DWARF, new int[] { 20, 20, 20, 20, 20, 20, 20, 20 });
        assertPacing(TransferTier.YELLOW_STAR, new int[] { 20, 20, 20, 20, 20, 20, 20, 20 });
        assertPacing(TransferTier.BLUE_GIANT, new int[] { 10, 20, 20, 20, 20, 20, 20, 20 });
        assertPacing(TransferTier.NEUTRON_STAR, new int[] { 4, 8, 16, 20, 20, 20, 20, 20 });
        assertPacing(TransferTier.SINGULARITY, new int[] { 2, 4, 8, 16, 20, 20, 20, 20 });
    }

    private static void assertTier(TransferTier tier, int ticks, int parallel, long energy, int items) {
        assertEquals(ticks, tier.ticksPerOperation());
        assertEquals(parallel, tier.parallelJobs());
        assertEquals(energy, tier.energyPerTick());
        assertEquals(items, tier.itemsPerPass());
    }

    private static void assertPacing(TransferTier tier, int[] expected) {
        for (int idleRuns = 1; idleRuns <= expected.length; idleRuns++) {
            assertEquals(
                expected[idleRuns - 1],
                TransferPacing.nextCooldown(tier, false, idleRuns),
                tier.id() + " idleRuns " + idleRuns);
        }
    }

    @Test
    void modeRedstoneAndSideEnumsFallBackToDefaults() {
        assertEquals(0, TransferMode.IMPORT.id());
        assertEquals(1, TransferMode.EXPORT.id());
        assertEquals(2, TransferMode.BOTH.id());
        assertEquals(TransferMode.EXPORT, TransferMode.IMPORT.next());
        assertEquals(TransferMode.IMPORT, TransferMode.fromIdOrDefault(99));
        assertNull(TransferMode.fromId(99));
        assertTrue(TransferMode.IMPORT.imports());
        assertFalse(TransferMode.IMPORT.exports());
        assertTrue(TransferMode.BOTH.imports() && TransferMode.BOTH.exports());

        assertTrue(RedstoneMode.IGNORE.allows(true));
        assertTrue(RedstoneMode.IGNORE.allows(false));
        assertTrue(RedstoneMode.HIGH.allows(true));
        assertFalse(RedstoneMode.HIGH.allows(false));
        assertFalse(RedstoneMode.LOW.allows(true));
        assertTrue(RedstoneMode.LOW.allows(false));
        assertEquals(RedstoneMode.IGNORE, RedstoneMode.fromIdOrDefault(12));
        assertEquals(RedstoneMode.LOW, RedstoneMode.HIGH.next());
        assertEquals(
            RedstoneMode.IGNORE,
            RedstoneMode.HIGH.next()
                .next());

        SideModes modes = new SideModes();
        assertFalse(modes.manual(SideModes.ITEMS));
        assertEquals(TransferMode.EXPORT, modes.effectiveMode(TransferMode.EXPORT, SideModes.ITEMS, 0));
        modes.allOff(SideModes.ITEMS);
        assertTrue(modes.manual(SideModes.ITEMS));
        assertNull(modes.effectiveMode(TransferMode.EXPORT, SideModes.ITEMS, 0));
        modes.reset(SideModes.ITEMS);
        assertFalse(modes.manual(SideModes.ITEMS));
        modes.set(SideModes.ITEMS, 0, SideModes.IN);
        assertEquals(SideModes.OFF, modes.get(SideModes.ITEMS, 1));
        assertEquals(SideModes.IN, modes.get(SideModes.ITEMS, 0));
        modes.cycleAll(SideModes.ITEMS, false);
        assertEquals(SideModes.OUT, modes.get(SideModes.ITEMS, 0));
        assertEquals(SideModes.IN, modes.get(SideModes.ITEMS, 1));

        NBTTagCompound tag = new NBTTagCompound();
        modes.writeToNBT(tag, "sides");
        SideModes loaded = new SideModes();
        loaded.readFromNBT(tag, "sides");
        for (int kind = 0; kind < SideModes.TYPES; kind++) {
            for (int face = 0; face < SideModes.FACES; face++) {
                assertEquals(modes.get(kind, face), loaded.get(kind, face));
            }
        }
        tag = new NBTTagCompound();
        new SideModes().writeToNBT(tag, "sides");
        assertFalse(tag.hasKey("sides"));
    }

    /** An entry once meant every damage of its item; a saved one has to keep that meaning. */
    @Test
    void oldFilterEntriesKeepMatchingEveryDamage() {
        Item kinds = stackable();
        kinds.setHasSubtypes(true);
        Item other = stackable();
        TransferSettings settings = new TransferSettings();
        settings.importList()
            .setFilter(0, stack(kinds, 1, 2));
        settings.exportList()
            .setFilter(0, stack(other, 1));
        settings.exportList()
            .setFilter(1, stack(kinds, 1, 2));
        settings.exportList()
            .setDeny(1, true);

        // The released version wrote neither a version nor anything about the damage.
        NBTTagCompound old = settings.writeToNBT();
        old.removeTag("filterVersion");
        TransferSettings loaded = TransferSettings.fromNBT(old);
        for (int restart = 0; restart < 3; restart++) {
            assertTrue(
                loaded.importList()
                    .accepts(stack(kinds, 1, 7), false),
                "restart " + restart);
            assertTrue(
                loaded.exportList()
                    .vetoed(stack(kinds, 1, 7)),
                "a denied item stays denied in every kind, restart " + restart);
            loaded = TransferSettings.fromNBT(loaded.writeToNBT());
        }

        // Set again it means the one kind, like every new entry.
        loaded.importList()
            .setFilter(0, null);
        loaded.importList()
            .setFilter(0, stack(kinds, 1, 2));
        loaded = TransferSettings.fromNBT(loaded.writeToNBT());
        assertFalse(
            loaded.importList()
                .accepts(stack(kinds, 1, 7), false));
        assertTrue(
            loaded.importList()
                .accepts(stack(kinds, 1, 2), false));
        assertFalse(
            TransferSettings.fromNBT(settings.writeToNBT())
                .exportList()
                .vetoed(stack(kinds, 1, 7)));
    }
}
