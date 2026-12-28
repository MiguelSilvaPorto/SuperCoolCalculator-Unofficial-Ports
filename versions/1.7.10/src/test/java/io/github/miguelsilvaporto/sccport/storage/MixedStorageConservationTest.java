package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;

/**
 * 5,000 random worlds with 4 storages, two that announce changes and two silent. For 30 steps
 * the world mixes hand changes made in place without a notice, slot changes, chunk unloads and
 * loads, broken and placed storages, open and closed terminal windows, takes, puts, counts and
 * orders. Nothing may be lost or doubled, taking must still read the live storage, and no wait
 * may promise stock for ever.
 */
class MixedStorageConservationTest {

    private static final int SEEDS = 5000;
    private static final int STEPS = 30;
    private static final int SLOT_COUNT = 27;

    private static final Item[] ITEMS = { new Item().setMaxStackSize(64), new Item().setMaxStackSize(64),
        new Item().setMaxStackSize(64) };
    private static final ItemKey[] KEYS;

    static {
        List<ItemKey> keys = new ArrayList<ItemKey>();
        keys.add(ItemKey.of(new ItemStack(ITEMS[0], 1, 0)));
        keys.add(ItemKey.of(new ItemStack(ITEMS[0], 1, 1)));
        keys.add(ItemKey.of(new ItemStack(ITEMS[1], 1, 0)));
        keys.add(ItemKey.of(new ItemStack(ITEMS[1], 1, 1)));
        ItemStack tagged = new ItemStack(ITEMS[2], 1, 0);
        tagged.stackTagCompound = new NBTTagCompound();
        tagged.stackTagCompound.setString("kind", "a");
        keys.add(ItemKey.of(tagged));
        ItemStack taggedOther = new ItemStack(ITEMS[2], 1, 0);
        taggedOther.stackTagCompound = new NBTTagCompound();
        taggedOther.stackTagCompound.setInteger("kind", 2);
        keys.add(ItemKey.of(taggedOther));
        KEYS = keys.toArray(new ItemKey[keys.size()]);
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

    private static long total(Map<ItemKey, Long> map, ItemKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static Map<ItemKey, Long> single(ItemKey key, long amount) {
        Map<ItemKey, Long> map = new LinkedHashMap<ItemKey, Long>();
        map.put(key, Long.valueOf(amount));
        return Collections.unmodifiableMap(map);
    }

    private static final class Site {

        final int x;
        final int z;
        final boolean telling;
        final int chestType;
        TileEntityChest chest;
        SilentStorageScheduleTest.SilentTile silent;
        boolean present = true;
        boolean loaded = true;

        Site(int x, int z, boolean telling, int chestType) {
            this.x = x;
            this.z = z;
            this.telling = telling;
            this.chestType = chestType;
            resetTile();
        }

        void resetTile() {
            if (telling) {
                chest = new SpreadChestFixture.CountingChest();
                silent = null;
            } else {
                silent = new SilentStorageScheduleTest.SilentTile(SLOT_COUNT);
                chest = null;
            }
        }

        int size() {
            return telling ? (chest == null ? 0 : chest.getSizeInventory())
                : (silent == null ? 0 : silent.slots.length);
        }

        ItemStack get(int slot) {
            if (telling) {
                return chest == null ? null : chest.getStackInSlot(slot);
            }
            if (silent == null || slot < 0 || slot >= silent.slots.length) {
                return null;
            }
            silent.reads++;
            return silent.slots[slot];
        }

        ItemStack raw(int slot) {
            if (telling) {
                return chest == null ? null : chest.getStackInSlot(slot);
            }
            return silent == null || slot < 0 || slot >= silent.slots.length ? null : silent.slots[slot];
        }

        void set(int slot, ItemStack stack) {
            if (telling) {
                if (chest != null) {
                    chest.setInventorySlotContents(slot, stack);
                }
            } else if (silent != null && slot >= 0 && slot < silent.slots.length) {
                silent.slots[slot] = stack;
            }
        }

        long reads() {
            if (telling) {
                return chest instanceof SpreadChestFixture.CountingChest
                    ? ((SpreadChestFixture.CountingChest) chest).ownReads
                    : 0L;
            }
            return silent == null ? 0L : silent.reads;
        }
    }

    private static final class World {

        final Random random;
        final FakeStorageWorld storageWorld = new FakeStorageWorld();
        final List<Site> sites = new ArrayList<Site>();
        final Map<ItemKey, Long> pool = new LinkedHashMap<ItemKey, Long>();
        final Map<ItemKey, Long> held = new LinkedHashMap<ItemKey, Long>();
        final Map<ItemKey, Long> initial;
        final NetworkView view;
        final Object windowOwner = new Object();
        final Object orderOwner = new Object();
        boolean windowOpen;
        long time;

        World(long seed) {
            random = new Random(seed * 0x9E3779B97F4A7C15L + 0x5DEECE66DL);
            storageWorld.cable(0, 0, 0);
            storageWorld.putConnector(1, 0, 0, 5);
            storageWorld.putConnector(-1, 0, 0, 4);
            storageWorld.putConnector(0, 0, 1, 3);
            storageWorld.putConnector(0, 0, -1, 2);
            sites.add(new Site(2, 0, true, 0));
            sites.add(new Site(-2, 0, false, 1));
            sites.add(new Site(0, 2, true, 2));
            sites.add(new Site(0, -2, false, 3));
            for (Site site : sites) {
                register(site);
                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    if (random.nextInt(3) == 0) {
                        ItemKey key = KEYS[random.nextInt(KEYS.length)];
                        site.set(slot, key.toStack(1 + random.nextInt(32)));
                    }
                }
            }
            for (ItemKey key : KEYS) {
                add(held, key, random.nextInt(120));
                add(pool, key, random.nextInt(200));
            }
            view = NetworkScanner.scan(storageWorld, 0, 0, 0);
            assertEquals(
                4,
                view.storages()
                    .size());
            initial = totalsAll();
            assertEquals(visible(), view.list(), "the initial stock");
            tick();
        }

        void register(Site site) {
            if (site.telling) {
                storageWorld.chest(site.x, 0, site.z, site.chestType, site.chest);
            } else {
                storageWorld.tile(site.x, 0, site.z, site.silent);
            }
        }

        void tick() {
            time++;
            view.advanceRefresh(time);
        }

        Map<ItemKey, Long> visible() {
            Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
            for (Site site : sites) {
                if (!site.present || !site.loaded) {
                    continue;
                }
                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    ItemStack stack = site.get(slot);
                    if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                        add(totals, ItemKey.of(stack), stack.stackSize);
                    }
                }
            }
            return totals;
        }

        Map<ItemKey, Long> totalsAll() {
            Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
            for (Site site : sites) {
                if (!site.present || site.size() == 0) {
                    continue;
                }
                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    ItemStack stack = site.raw(slot);
                    if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                        add(totals, ItemKey.of(stack), stack.stackSize);
                    }
                }
            }
            addAll(totals, pool);
            addAll(totals, held);
            return totals;
        }

        void assertConserved(String message) {
            assertEquals(initial, totalsAll(), message);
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
            return active.isEmpty() ? null : active.get(random.nextInt(active.size()));
        }

        private ItemKey randomPoolKey() {
            for (int tries = 0; tries < 64; tries++) {
                ItemKey key = KEYS[random.nextInt(KEYS.length)];
                if (total(pool, key) > 0L) {
                    return key;
                }
            }
            return null;
        }

        private ItemKey randomHeldKey() {
            for (int tries = 0; tries < 64; tries++) {
                ItemKey key = KEYS[random.nextInt(KEYS.length)];
                if (total(held, key) > 0L) {
                    return key;
                }
            }
            return null;
        }

        private void notifyIfTelling(Site site) {
            if (site.telling && random.nextBoolean()) {
                view.noticeAt(site.x, 0, site.z);
            }
        }

        void toggleWindow() {
            if (windowOpen) {
                view.windowClosed(windowOwner);
                windowOpen = false;
            } else {
                view.windowOpened(windowOwner);
                windowOpen = true;
            }
        }

        void changeSlot() {
            Site site = randomActive();
            if (site == null) {
                return;
            }
            int slot = random.nextInt(SLOT_COUNT);
            ItemStack old = site.get(slot);
            if (old != null && old.stackSize > 0 && old.getItem() != null) {
                add(pool, ItemKey.of(old), old.stackSize);
                site.set(slot, null);
            }
            if (random.nextInt(5) != 0) {
                ItemKey key = randomPoolKey();
                if (key != null) {
                    int amount = 1 + random.nextInt((int) Math.min(64L, total(pool, key)));
                    site.set(slot, key.toStack(amount));
                    add(pool, key, -amount);
                }
            }
            notifyIfTelling(site);
        }

        void inPlaceChange() {
            Site site = randomActive();
            if (site == null) {
                return;
            }
            int kind = random.nextInt(3);
            if (kind == 0) {
                int start = random.nextInt(SLOT_COUNT);
                for (int i = 0; i < SLOT_COUNT; i++) {
                    int slot = (start + i) % SLOT_COUNT;
                    ItemStack stack = site.raw(slot);
                    if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                        continue;
                    }
                    int taken = 1 + random.nextInt(Math.min(5, stack.stackSize));
                    ItemKey key = ItemKey.of(stack);
                    stack.stackSize -= taken;
                    if (stack.stackSize <= 0) {
                        site.set(slot, null);
                    }
                    add(pool, key, taken);
                    notifyIfTelling(site);
                    return;
                }
            } else if (kind == 1) {
                ItemKey key = randomPoolKey();
                if (key == null) {
                    return;
                }
                int slot = random.nextInt(SLOT_COUNT);
                ItemStack stack = site.raw(slot);
                if (stack == null) {
                    int amount = 1 + random.nextInt((int) Math.min(32L, total(pool, key)));
                    site.set(slot, key.toStack(amount));
                    add(pool, key, -amount);
                    notifyIfTelling(site);
                } else if (ItemKey.of(stack)
                    .equals(key) && stack.stackSize < 64) {
                        int room = 64 - stack.stackSize;
                        int amount = 1 + random.nextInt((int) Math.min(room, total(pool, key)));
                        stack.stackSize += amount;
                        add(pool, key, -amount);
                        notifyIfTelling(site);
                    }
            } else {
                List<Integer> occupied = new ArrayList<Integer>();
                List<Integer> empty = new ArrayList<Integer>();
                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    if (site.raw(slot) != null) {
                        occupied.add(Integer.valueOf(slot));
                    } else {
                        empty.add(Integer.valueOf(slot));
                    }
                }
                if (!occupied.isEmpty() && !empty.isEmpty()) {
                    int from = occupied.get(random.nextInt(occupied.size()))
                        .intValue();
                    int to = empty.get(random.nextInt(empty.size()))
                        .intValue();
                    ItemStack stack = site.raw(from);
                    site.set(from, null);
                    site.set(to, stack);
                    notifyIfTelling(site);
                }
            }
        }

        void emptyChest() {
            Site site = randomActive();
            if (site == null) {
                return;
            }
            for (int slot = 0; slot < SLOT_COUNT; slot++) {
                ItemStack stack = site.get(slot);
                if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                    add(pool, ItemKey.of(stack), stack.stackSize);
                    site.set(slot, null);
                }
            }
            notifyIfTelling(site);
        }

        void fillChest() {
            Site site = randomActive();
            if (site == null) {
                return;
            }
            int attempts = 1 + random.nextInt(8);
            for (int i = 0; i < attempts; i++) {
                int slot = random.nextInt(SLOT_COUNT);
                if (site.get(slot) != null) {
                    continue;
                }
                ItemKey key = randomPoolKey();
                if (key == null) {
                    continue;
                }
                int amount = 1 + random.nextInt((int) Math.min(64L, total(pool, key)));
                site.set(slot, key.toStack(amount));
                add(pool, key, -amount);
            }
            notifyIfTelling(site);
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
            storageWorld.unload(site.x, 0, site.z);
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
            register(site);
            site.loaded = true;
        }

        void breakChest() {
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
            for (int slot = 0; slot < SLOT_COUNT; slot++) {
                ItemStack stack = site.get(slot);
                if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                    add(pool, ItemKey.of(stack), stack.stackSize);
                    site.set(slot, null);
                }
            }
            storageWorld.remove(site.x, 0, site.z);
            storageWorld.unload(site.x, 0, site.z);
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
            site.resetTile();
            register(site);
            site.present = true;
            site.loaded = true;
        }

        void externalStep() {
            int choice = random.nextInt(10);
            if (choice < 3) {
                inPlaceChange();
            } else if (choice < 5) {
                changeSlot();
            } else if (choice == 5) {
                emptyChest();
            } else if (choice == 6) {
                fillChest();
            } else if (choice == 7) {
                if (random.nextBoolean()) {
                    unload();
                } else {
                    load();
                }
            } else if (choice == 8) {
                if (random.nextBoolean()) {
                    breakChest();
                } else {
                    placeChest();
                }
            } else {
                toggleWindow();
            }
        }

        void extract(ItemKey key, int amount) {
            assertConserved("before extract");
            Map<ItemKey, Long> before = visible();
            long readsBefore = 0L;
            for (Site site : sites) {
                readsBefore += site.reads();
            }
            ItemStack got = view.extract(key, amount, false);
            long readsAfter = 0L;
            for (Site site : sites) {
                readsAfter += site.reads();
            }
            Map<ItemKey, Long> after = visible();
            int taken = got == null ? 0 : got.stackSize;
            assertTrue(taken >= 0 && taken <= amount, "took more than asked");
            assertTrue(taken <= total(before, key), "took more than was there: " + taken + " > " + total(before, key));
            assertVisibleChange(before, after, key, -taken, "extract");
            if (taken > 0) {
                assertTrue(readsAfter > readsBefore, "taking must ask the live storage, not only its cached count");
            }
            add(held, key, taken);
            assertConserved("after extract");
        }

        void insert(ItemKey key, int amount) {
            long have = total(held, key);
            if (have <= 0L) {
                return;
            }
            int adding = (int) Math.min(amount, have);
            assertConserved("before insert");
            Map<ItemKey, Long> before = visible();
            ItemStack left = view.insert(key.toStack(adding), false);
            int remainder = left == null ? 0 : left.stackSize;
            int accepted = adding - remainder;
            assertTrue(accepted >= 0 && accepted <= adding, "accepted " + accepted);
            Map<ItemKey, Long> after = visible();
            assertVisibleChange(before, after, key, accepted, "insert");
            add(held, key, -accepted);
            assertConserved("after insert");
        }

        void simulateExtract(ItemKey key, int amount) {
            assertConserved("before simulated extract");
            Map<ItemKey, Long> before = visible();
            ItemStack got = view.extract(key, amount, true);
            Map<ItemKey, Long> after = visible();
            assertEquals(before, after, "simulated extract changed the world");
            int simulated = got == null ? 0 : got.stackSize;
            assertTrue(simulated >= 0 && simulated <= amount, "simulated more than asked");
            assertTrue(simulated <= total(before, key), "simulated more than was there");
            assertConserved("after simulated extract");
        }

        void simulateInsert(ItemKey key, int amount) {
            assertConserved("before simulated insert");
            Map<ItemKey, Long> before = visible();
            ItemStack left = view.insert(key.toStack(amount), true);
            Map<ItemKey, Long> after = visible();
            assertEquals(before, after, "simulated insert changed the world");
            assertTrue(left == null || left.stackSize <= amount, "simulated insert returned more than given");
            assertConserved("after simulated insert");
        }

        void order(ItemKey key, int amount) {
            assertConserved("before order");
            view.keepFresh(orderOwner);
            CraftPlan plan = CraftPlan.deltas(
                key,
                amount,
                single(key, amount),
                single(key, amount),
                Collections.<io.github.miguelsilvaporto.sccport.craft.FluidKey, Long>emptyMap());
            ExecutionResult result = CraftExecutor.execute(plan, view, FluidStore.empty());
            assertNotNull(result, "the order has a result");
            for (Map.Entry<ItemKey, Long> entry : result.getHomeless()
                .entrySet()) {
                add(
                    held,
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
            assertConserved("after order");
            settle("after order in seed " + random);
        }

        void count(ItemKey key) {
            settle("before count");
            assertEquals(total(visible(), key), view.count(key), "count of " + key);
            assertConserved("after count");
        }

        void assertVisibleNow(String message) {
            settle(message);
        }

        private void settle(String message) {
            Map<ItemKey, Long> want = visible();
            for (int tick = 0; tick < 120; tick++) {
                if (!view.isDiscovering() && want.equals(view.list())) {
                    return;
                }
                tick();
            }
            assertEquals(want, view.list(), message);
        }

        private void assertVisibleChange(Map<ItemKey, Long> before, Map<ItemKey, Long> after, ItemKey changed,
            long delta, String message) {
            for (ItemKey key : KEYS) {
                long was = total(before, key);
                long now = total(after, key);
                long expected = key.equals(changed) ? was + delta : was;
                assertEquals(expected, now, message + " key " + key);
            }
        }
    }

    @Test
    void fiveThousandSeedsOfMixedStoragesAndChangesConserveEveryItem() {
        for (int seed = 0; seed < SEEDS; seed++) {
            World world = new World(seed);
            for (int step = 0; step < STEPS; step++) {
                world.tick();
                int choice = world.random.nextInt(100);
                ItemKey key = KEYS[world.random.nextInt(KEYS.length)];
                if (choice < 20) {
                    world.extract(key, 1 + world.random.nextInt(220));
                } else if (choice < 36) {
                    ItemKey chosen = world.randomHeldKey();
                    if (chosen != null) {
                        world.insert(chosen, 1 + world.random.nextInt(64));
                    }
                } else if (choice < 44) {
                    world.simulateExtract(key, 1 + world.random.nextInt(220));
                } else if (choice < 50) {
                    world.simulateInsert(key, 1 + world.random.nextInt(64));
                } else if (choice < 58) {
                    world.order(key, 1 + world.random.nextInt(16));
                } else if (choice < 65) {
                    world.count(key);
                } else if (choice < 73) {
                    world.toggleWindow();
                } else if (choice < 90) {
                    world.externalStep();
                    world.assertConserved("after external step in seed " + seed + " step " + step);
                } else {
                    world.assertVisibleNow("periodic listing in seed " + seed + " step " + step);
                }
            }
            world.assertVisibleNow("before final listing in seed " + seed);
            Map<ItemKey, Long> visible = world.visible();
            for (Map.Entry<ItemKey, Long> entry : new LinkedHashMap<ItemKey, Long>(visible).entrySet()) {
                long amount = entry.getValue()
                    .longValue();
                ItemStack got = world.view.extract(entry.getKey(), (int) Math.min(Integer.MAX_VALUE, amount), false);
                assertNotNull(got, "visible " + entry.getKey() + " was not extractable in seed " + seed);
                assertEquals((int) amount, got.stackSize, "partial extract in seed " + seed);
                add(world.held, entry.getKey(), got.stackSize);
                world.assertConserved("after final extract in seed " + seed);
            }
            assertTrue(
                world.visible()
                    .isEmpty(),
                "loaded storages still hold items in seed " + seed);
            world.assertVisibleNow("final listing in seed " + seed);
            world.assertConserved("end of seed " + seed);
        }
    }
}
