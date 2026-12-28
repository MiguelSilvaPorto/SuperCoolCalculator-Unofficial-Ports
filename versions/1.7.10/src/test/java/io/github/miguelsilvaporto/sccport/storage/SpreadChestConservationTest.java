package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.Test;

/**
 * 2,000 random worlds with 4 ordinary chests. Between any two network operations other players
 * change slots, fill or empty chests, break chests, unload and load chunks, and place new chests.
 * The network must never take more than is there and never lose or double an item.
 */
class SpreadChestConservationTest {

    private static final int SEEDS = 2000;
    private static final int STEPS = 12;
    private static final int CHEST_COUNT = 4;
    private static final int SLOT_COUNT = 27;

    private static final Item[] ITEMS = { new Item().setMaxStackSize(64), new Item().setMaxStackSize(64),
        new Item().setMaxStackSize(64) };
    private static final ItemKey[] KEYS;
    private static final ItemStack[] ONE;

    static {
        List<ItemKey> keys = new ArrayList<ItemKey>();
        List<ItemStack> one = new ArrayList<ItemStack>();
        add(keys, one, new ItemStack(ITEMS[0], 1, 0));
        add(keys, one, new ItemStack(ITEMS[0], 1, 1));
        add(keys, one, new ItemStack(ITEMS[1], 1, 0));
        add(keys, one, new ItemStack(ITEMS[1], 1, 1));
        ItemStack tagged = new ItemStack(ITEMS[2], 1, 0);
        tagged.stackTagCompound = new NBTTagCompound();
        tagged.stackTagCompound.setString("kind", "a");
        add(keys, one, tagged);
        ItemStack taggedOther = new ItemStack(ITEMS[2], 1, 0);
        taggedOther.stackTagCompound = new NBTTagCompound();
        taggedOther.stackTagCompound.setInteger("kind", 2);
        add(keys, one, taggedOther);
        KEYS = keys.toArray(new ItemKey[keys.size()]);
        ONE = one.toArray(new ItemStack[one.size()]);
    }

    private static void add(List<ItemKey> keys, List<ItemStack> one, ItemStack stack) {
        keys.add(ItemKey.of(stack));
        one.add(stack);
    }

    private static final class Site {

        final int x;
        final int y;
        final int z;
        final int chestType;
        final TileEntityChest chest = new TileEntityChest();
        boolean present = true;
        boolean loaded = true;

        Site(int x, int y, int z, int chestType) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.chestType = chestType;
        }
    }

    private static void add(Map<ItemKey, Long> map, ItemKey key, long delta) {
        if (key == null || delta == 0L) {
            return;
        }
        Long old = map.get(key);
        long next = (old == null ? 0L : old.longValue()) + delta;
        if (next < 0L) {
            throw new AssertionError("negative count for " + key + ": " + next);
        }
        if (next == 0L) {
            map.remove(key);
        } else {
            map.put(key, Long.valueOf(next));
        }
    }

    private static void addAll(Map<ItemKey, Long> target, Map<ItemKey, Long> source) {
        for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
            add(
                target,
                entry.getKey(),
                entry.getValue()
                    .longValue());
        }
    }

    private static Map<ItemKey, Long> copy(Map<ItemKey, Long> source) {
        Map<ItemKey, Long> copy = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        return copy;
    }

    private static final class World {

        final Random random;
        final FakeStorageWorld storageWorld = new FakeStorageWorld();
        final List<Site> sites = new ArrayList<Site>();
        final Map<ItemKey, Long> pool = new LinkedHashMap<ItemKey, Long>();
        final Map<ItemKey, Long> held = new LinkedHashMap<ItemKey, Long>();
        final Map<ItemKey, Long> initial;
        final NetworkView view;

        World(long seed) {
            random = new Random(seed * 0x9E3779B97F4A7C15L + 0x1234567L);
            storageWorld.cable(0, 0, 0);
            storageWorld.putConnector(1, 0, 0, 5);
            storageWorld.putConnector(-1, 0, 0, 4);
            storageWorld.putConnector(0, 0, 1, 3);
            storageWorld.putConnector(0, 0, -1, 2);
            sites.add(new Site(2, 0, 0, 0));
            sites.add(new Site(-2, 0, 0, 1));
            sites.add(new Site(0, 0, 2, 2));
            sites.add(new Site(0, 0, -2, 3));
            for (Site site : sites) {
                storageWorld.chest(site.x, site.y, site.z, site.chestType, site.chest);
                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    if (random.nextInt(3) == 0) {
                        ItemKey key = KEYS[random.nextInt(KEYS.length)];
                        site.chest.setInventorySlotContents(slot, key.toStack(1 + random.nextInt(32)));
                    }
                }
            }
            for (ItemKey key : KEYS) {
                add(held, key, random.nextInt(120));
                add(pool, key, random.nextInt(200));
            }
            view = NetworkScanner.scan(storageWorld, 0, 0, 0);
            assertEquals(
                CHEST_COUNT,
                view.storages()
                    .size());
            initial = totalsAll();
            assertEquals(visible(), view.list(), "the initial stock");
        }

        Map<ItemKey, Long> chestTotals(boolean visibleOnly) {
            Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
            for (Site site : sites) {
                if (visibleOnly && (!site.present || !site.loaded)) {
                    continue;
                }
                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    ItemStack stack = site.chest.getStackInSlot(slot);
                    if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                        continue;
                    }
                    add(totals, ItemKey.of(stack), stack.stackSize);
                }
            }
            return totals;
        }

        Map<ItemKey, Long> visible() {
            return chestTotals(true);
        }

        Map<ItemKey, Long> totalsAll() {
            Map<ItemKey, Long> totals = chestTotals(false);
            addAll(totals, pool);
            addAll(totals, held);
            return totals;
        }

        void assertConserved(String message) {
            assertEquals(initial, totalsAll(), message);
        }

        void assertVisible(String message) {
            assertEquals(visible(), view.list(), message);
        }

        private List<Site> active() {
            List<Site> result = new ArrayList<Site>();
            for (Site site : sites) {
                if (site.present && site.loaded) {
                    result.add(site);
                }
            }
            return result;
        }

        private Site randomActive() {
            List<Site> active = active();
            if (active.isEmpty()) {
                return null;
            }
            return active.get(random.nextInt(active.size()));
        }

        private ItemKey randomPoolKey() {
            for (int tries = 0; tries < 64; tries++) {
                ItemKey key = KEYS[random.nextInt(KEYS.length)];
                Long count = pool.get(key);
                if (count != null && count.longValue() > 0L) {
                    return key;
                }
            }
            return null;
        }

        private ItemKey randomHeldKey() {
            for (int tries = 0; tries < 64; tries++) {
                ItemKey key = KEYS[random.nextInt(KEYS.length)];
                Long count = held.get(key);
                if (count != null && count.longValue() > 0L) {
                    return key;
                }
            }
            return null;
        }

        private Map<ItemKey, Long> beforeStep(String message) {
            assertConserved(message);
            return visible();
        }

        private void assertVisibleChange(Map<ItemKey, Long> before, Map<ItemKey, Long> after, ItemKey changed,
            long delta, String message) {
            for (ItemKey key : KEYS) {
                long was = before.containsKey(key) ? before.get(key)
                    .longValue() : 0L;
                long now = after.containsKey(key) ? after.get(key)
                    .longValue() : 0L;
                long expected = key.equals(changed) ? was + delta : was;
                assertEquals(expected, now, message + " key " + key);
            }
        }

        void changeSlot() {
            Site site = randomActive();
            if (site == null) {
                return;
            }
            int slot = random.nextInt(SLOT_COUNT);
            ItemStack old = site.chest.getStackInSlot(slot);
            if (old != null && old.stackSize > 0 && old.getItem() != null) {
                add(pool, ItemKey.of(old), old.stackSize);
                site.chest.setInventorySlotContents(slot, null);
            }
            if (random.nextInt(5) != 0) {
                ItemKey key = randomPoolKey();
                if (key != null) {
                    long available = pool.get(key)
                        .longValue();
                    int amount = 1 + random.nextInt((int) Math.min(64L, available));
                    site.chest.setInventorySlotContents(slot, key.toStack(amount));
                    add(pool, key, -amount);
                }
            }
        }

        void emptyChest() {
            Site site = randomActive();
            if (site == null) {
                return;
            }
            for (int slot = 0; slot < SLOT_COUNT; slot++) {
                ItemStack stack = site.chest.getStackInSlot(slot);
                if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                    add(pool, ItemKey.of(stack), stack.stackSize);
                    site.chest.setInventorySlotContents(slot, null);
                }
            }
        }

        void fillChest() {
            Site site = randomActive();
            if (site == null) {
                return;
            }
            int attempts = 1 + random.nextInt(8);
            for (int i = 0; i < attempts; i++) {
                int slot = random.nextInt(SLOT_COUNT);
                if (site.chest.getStackInSlot(slot) != null) {
                    continue;
                }
                ItemKey key = randomPoolKey();
                if (key == null) {
                    continue;
                }
                long available = pool.get(key)
                    .longValue();
                int amount = 1 + random.nextInt((int) Math.min(64L, available));
                site.chest.setInventorySlotContents(slot, key.toStack(amount));
                add(pool, key, -amount);
            }
        }

        void unload() {
            List<Site> candidates = new ArrayList<Site>();
            for (Site site : sites) {
                if (site.present && site.loaded) {
                    candidates.add(site);
                }
            }
            if (candidates.isEmpty()) {
                return;
            }
            Site site = candidates.get(random.nextInt(candidates.size()));
            storageWorld.unload(site.x, site.y, site.z);
            site.loaded = false;
        }

        void load() {
            List<Site> candidates = new ArrayList<Site>();
            for (Site site : sites) {
                if (site.present && !site.loaded) {
                    candidates.add(site);
                }
            }
            if (candidates.isEmpty()) {
                return;
            }
            Site site = candidates.get(random.nextInt(candidates.size()));
            storageWorld.chest(site.x, site.y, site.z, site.chestType, site.chest);
            site.loaded = true;
        }

        void breakChest() {
            List<Site> candidates = new ArrayList<Site>();
            for (Site site : sites) {
                if (site.present) {
                    candidates.add(site);
                }
            }
            if (candidates.isEmpty()) {
                return;
            }
            Site site = candidates.get(random.nextInt(candidates.size()));
            for (int slot = 0; slot < SLOT_COUNT; slot++) {
                ItemStack stack = site.chest.getStackInSlot(slot);
                if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                    add(pool, ItemKey.of(stack), stack.stackSize);
                    site.chest.setInventorySlotContents(slot, null);
                }
            }
            storageWorld.remove(site.x, site.y, site.z);
            storageWorld.unload(site.x, site.y, site.z);
            site.present = false;
            site.loaded = false;
        }

        void placeChest() {
            List<Site> candidates = new ArrayList<Site>();
            for (Site site : sites) {
                if (!site.present) {
                    candidates.add(site);
                }
            }
            if (candidates.isEmpty()) {
                return;
            }
            Site site = candidates.get(random.nextInt(candidates.size()));
            storageWorld.chest(site.x, site.y, site.z, site.chestType, site.chest);
            site.present = true;
            site.loaded = true;
        }

        void externalStep() {
            int choice = random.nextInt(8);
            if (choice < 3) {
                changeSlot();
            } else if (choice == 3) {
                emptyChest();
            } else if (choice == 4) {
                fillChest();
            } else if (choice == 5) {
                if (random.nextBoolean()) {
                    unload();
                } else {
                    load();
                }
            } else if (choice == 6) {
                if (random.nextBoolean()) {
                    breakChest();
                } else {
                    placeChest();
                }
            } else {
                changeSlot();
                if (random.nextBoolean()) {
                    changeSlot();
                }
            }
        }

        void extract(ItemKey key, int amount) {
            Map<ItemKey, Long> before = beforeStep("before extract");
            ItemStack got = view.extract(key, amount, false);
            Map<ItemKey, Long> after = visible();
            int taken = got == null ? 0 : got.stackSize;
            long available = before.containsKey(key) ? before.get(key)
                .longValue() : 0L;
            assertTrue(taken <= amount, "took more than asked");
            assertTrue(taken <= available, "took more than was there: " + taken + " > " + available);
            assertVisibleChange(before, after, key, -taken, "extract");
            add(held, key, taken);
            assertConserved("after extract");
            assertVisible("after extract");
        }

        boolean insert(ItemKey key, int amount) {
            long have = held.containsKey(key) ? held.get(key)
                .longValue() : 0L;
            if (have <= 0L) {
                return false;
            }
            int adding = (int) Math.min(amount, have);
            Map<ItemKey, Long> before = beforeStep("before insert");
            ItemStack left = view.insert(key.toStack(adding), false);
            int remainder = left == null ? 0 : left.stackSize;
            int accepted = adding - remainder;
            assertTrue(accepted >= 0 && accepted <= adding, "accepted " + accepted);
            Map<ItemKey, Long> after = visible();
            assertVisibleChange(before, after, key, accepted, "insert");
            add(held, key, -accepted);
            assertConserved("after insert");
            assertVisible("after insert");
            return true;
        }

        void simulateExtract(ItemKey key, int amount) {
            Map<ItemKey, Long> before = beforeStep("before simulated extract");
            ItemStack got = view.extract(key, amount, true);
            Map<ItemKey, Long> after = visible();
            assertEquals(before, after, "simulated extract changed the world");
            int simulated = got == null ? 0 : got.stackSize;
            long available = before.containsKey(key) ? before.get(key)
                .longValue() : 0L;
            assertTrue(simulated <= amount, "simulated more than asked");
            assertTrue(simulated <= available, "simulated more than was there");
            assertConserved("after simulated extract");
        }

        void simulateInsert(ItemKey key, int amount) {
            Map<ItemKey, Long> before = beforeStep("before simulated insert");
            ItemStack left = view.insert(key.toStack(amount), true);
            Map<ItemKey, Long> after = visible();
            assertEquals(before, after, "simulated insert changed the world");
            assertTrue(left == null || left.stackSize <= amount, "simulated insert returned more than given");
            assertConserved("after simulated insert");
        }

        void count(ItemKey key) {
            long want = visible().containsKey(key) ? visible().get(key)
                .longValue() : 0L;
            assertEquals(want, view.count(key), "count of " + key);
            assertVisible("after count");
        }

        int randomKeyIndex() {
            return random.nextInt(KEYS.length);
        }
    }

    @Test
    void twoThousandSeedsOfExternalChestChangesConserveEveryItem() {
        for (int seed = 0; seed < SEEDS; seed++) {
            World world = new World(seed);
            for (int step = 0; step < STEPS; step++) {
                int choice = world.random.nextInt(100);
                ItemKey key = KEYS[world.randomKeyIndex()];
                if (choice < 24) {
                    world.extract(key, 1 + world.random.nextInt(220));
                } else if (choice < 43) {
                    ItemKey chosen = world.randomHeldKey();
                    if (chosen == null) {
                        world.simulateInsert(key, 1 + world.random.nextInt(64));
                    } else {
                        world.insert(chosen, 1 + world.random.nextInt(64));
                    }
                } else if (choice < 53) {
                    world.simulateExtract(key, 1 + world.random.nextInt(220));
                } else if (choice < 58) {
                    world.simulateInsert(key, 1 + world.random.nextInt(64));
                } else if (choice < 68) {
                    world.count(key);
                } else if (choice < 78) {
                    world.assertVisible("periodic listing in seed " + seed + " step " + step);
                } else {
                    world.externalStep();
                    world.assertConserved("after external step in seed " + seed + " step " + step);
                }
            }
            world.assertVisible("before final listing in seed " + seed);
            // Drain what is visible now. A fresh snapshot must let one extract take exactly the
            // visible amount of every kind, and nothing may be left in the chests afterwards.
            Map<ItemKey, Long> visible = world.visible();
            for (Map.Entry<ItemKey, Long> entry : new LinkedHashMap<ItemKey, Long>(visible).entrySet()) {
                long count = entry.getValue()
                    .longValue();
                ItemStack got = world.view.extract(entry.getKey(), (int) Math.min(Integer.MAX_VALUE, count), false);
                assertNotNull(got, "visible " + entry.getKey() + " was not extractable in seed " + seed);
                assertEquals((int) count, got.stackSize, "partial extract in seed " + seed);
                add(world.held, entry.getKey(), got.stackSize);
                world.assertConserved("after final extract in seed " + seed);
            }
            assertTrue(
                world.visible()
                    .isEmpty(),
                "chests still hold visible items in seed " + seed);
            assertEquals(java.util.Collections.emptyMap(), world.view.list(), "final listing in seed " + seed);
            world.assertConserved("end of seed " + seed);
        }
    }
}
