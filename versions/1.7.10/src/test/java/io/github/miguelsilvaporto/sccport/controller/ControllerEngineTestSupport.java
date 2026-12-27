package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Invented storage/world/crafting pieces for the controller engine tests. */
final class ControllerEngineTestSupport {

    private ControllerEngineTestSupport() {}

    static Item item() {
        return new Item();
    }

    static ItemKey key(Item item) {
        return ItemKey.of(new ItemStack(item, 1, 0));
    }

    static ItemCodec codec() {
        return new ItemCodec() {

            private final Map<ItemKey, String> byKey = new HashMap<ItemKey, String>();
            private final Map<String, ItemKey> byName = new HashMap<String, ItemKey>();
            private int next;

            private String register(ItemKey key) {
                if (key == null) {
                    return "";
                }
                String name = byKey.get(key);
                if (name == null) {
                    name = "test:item" + (next++);
                    byKey.put(key, name);
                    byName.put(name, key);
                }
                return name;
            }

            {
                // Pre-register the items the tests build by keeping the codec per test through
                // decode/encode: encode always registers first.
            }

            @Override
            public String encode(ItemKey key) {
                return register(key);
            }

            @Override
            public ItemKey decode(String encoded) {
                return encoded == null || encoded.isEmpty() ? null : byName.get(encoded);
            }
        };
    }

    static final class Stones implements TierStones {

        private final Map<ControllerTier, ItemKey> stones = new LinkedHashMap<ControllerTier, ItemKey>();

        Stones put(ControllerTier step, ItemKey stone) {
            stones.put(step, stone);
            return this;
        }

        @Override
        public ItemKey stoneFor(ControllerTier stepTier) {
            return stones.get(stepTier);
        }
    }

    static final class Storage implements ControllerStorage {

        final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        int takeCalls;
        int giveCalls;
        int snapshotCalls;
        boolean refuseGive;

        Storage put(ItemKey key, long amount) {
            items.put(key, Long.valueOf(amount));
            return this;
        }

        @Override
        public Map<ItemKey, Long> snapshot() {
            snapshotCalls++;
            return new LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public boolean take(ItemKey key, long amount) {
            takeCalls++;
            long have = count(key);
            if (amount <= 0L || have < amount) {
                return false;
            }
            items.put(key, Long.valueOf(have - amount));
            return true;
        }

        @Override
        public boolean give(ItemKey key, long amount) {
            giveCalls++;
            if (refuseGive || amount <= 0L) {
                return false;
            }
            items.put(key, Long.valueOf(count(key) + amount));
            return true;
        }
    }

    static final class World implements UpgradeWorld {

        static final class SiteData {

            Presence presence = Presence.PRESENT;
            ControllerTier tier;
            SwapResult nextSwap = SwapResult.CHANGED;
            boolean vanishOnSwap;
            boolean refuseOnSwap;

            SiteData(ControllerTier tier) {
                this.tier = tier;
            }
        }

        final Map<String, SiteData> sites = new LinkedHashMap<String, SiteData>();
        int probeCalls;
        int upgradeCalls;
        final Map<String, Integer> upgradeCallsBySite = new LinkedHashMap<String, Integer>();

        World add(UpgradeSite site) {
            sites.put(site.key(), new SiteData(site.from()));
            return this;
        }

        void setTier(UpgradeSite site, ControllerTier tier) {
            data(site).tier = tier;
        }

        void setPresence(UpgradeSite site, Presence presence) {
            data(site).presence = presence;
        }

        void vanishOnSwap(UpgradeSite site) {
            data(site).vanishOnSwap = true;
        }

        void refuseOnSwap(UpgradeSite site) {
            data(site).refuseOnSwap = true;
        }

        private SiteData data(UpgradeSite site) {
            SiteData data = sites.get(site.key());
            if (data == null) {
                data = new SiteData(site.from());
                sites.put(site.key(), data);
            }
            return data;
        }

        @Override
        public SiteState probe(UpgradeSite site) {
            probeCalls++;
            SiteData data = sites.get(site.key());
            if (data == null || data.presence == Presence.MISSING) {
                return SiteState.missing();
            }
            if (data.presence == Presence.UNLOADED) {
                return SiteState.unloaded();
            }
            return SiteState.present(data.tier);
        }

        @Override
        public SwapResult tryUpgrade(UpgradeSite site, ControllerTier to) {
            upgradeCalls++;
            Integer previous = upgradeCallsBySite.get(site.key());
            upgradeCallsBySite.put(site.key(), Integer.valueOf(previous == null ? 1 : previous + 1));
            SiteData data = sites.get(site.key());
            if (data == null || data.presence == Presence.MISSING || data.vanishOnSwap) {
                data = data == null ? new SiteData(site.from()) : data;
                data.presence = Presence.MISSING;
                return SwapResult.VANISHED;
            }
            if (data.presence == Presence.UNLOADED) {
                return SwapResult.UNLOADED;
            }
            if (data.refuseOnSwap
                || data.tier != site.from() && data.tier != null && data.tier.ordinal() != to.ordinal() - 1) {
                return SwapResult.REFUSED;
            }
            if (data.tier == null || data.tier.ordinal() >= to.ordinal()) {
                return SwapResult.REFUSED;
            }
            data.tier = to;
            return SwapResult.CHANGED;
        }
    }

    static final class Crafting implements Autocrafting {

        static final class Recipe {

            final long capacity;
            final Map<ItemKey, Long> perUnit;

            Recipe(long capacity, Map<ItemKey, Long> perUnit) {
                this.capacity = capacity;
                this.perUnit = perUnit;
            }
        }

        final Map<ItemKey, Recipe> recipes = new LinkedHashMap<ItemKey, Recipe>();
        final Map<ItemKey, OrderState> states = new LinkedHashMap<ItemKey, OrderState>();
        boolean planner = true;
        boolean orderAccepted = true;
        int planCalls;
        int orderCalls;
        final Map<ItemKey, Integer> orderCallsByItem = new LinkedHashMap<ItemKey, Integer>();

        Crafting recipe(ItemKey output, long capacity, Map<ItemKey, Long> perUnit) {
            recipes.put(output, new Recipe(capacity, perUnit));
            return this;
        }

        Crafting state(ItemKey item, OrderState state) {
            states.put(item, state);
            return this;
        }

        @Override
        public boolean hasPlanner() {
            return planner;
        }

        @Override
        public CraftProbe plan(ItemKey item, long amount, Map<ItemKey, Long> stock) {
            planCalls++;
            Recipe recipe = recipes.get(item);
            if (recipe == null) {
                return CraftProbe.cannot("no recipe for " + item);
            }
            long units = Math.min(amount, recipe.capacity);
            Map<ItemKey, Long> consumed = new LinkedHashMap<ItemKey, Long>();
            Map<ItemKey, Long> missing = new LinkedHashMap<ItemKey, Long>();
            if (recipe.perUnit.isEmpty()) {
                if (units <= 0L) {
                    return CraftProbe.cannot("limit reached");
                }
                return CraftProbe.of(units, consumed, missing);
            }
            for (Map.Entry<ItemKey, Long> entry : recipe.perUnit.entrySet()) {
                long have = stock.getOrDefault(entry.getKey(), Long.valueOf(0L))
                    .longValue();
                long needPerUnit = entry.getValue()
                    .longValue();
                long possible = have / needPerUnit;
                units = Math.min(units, possible);
            }
            if (units <= 0L) {
                for (Map.Entry<ItemKey, Long> entry : recipe.perUnit.entrySet()) {
                    long have = stock.getOrDefault(entry.getKey(), Long.valueOf(0L))
                        .longValue();
                    long shortfall = entry.getValue()
                        .longValue() - have;
                    if (shortfall > 0L) {
                        missing.put(entry.getKey(), Long.valueOf(shortfall));
                    }
                }
                return CraftProbe.unable("missing materials", missing);
            }
            for (Map.Entry<ItemKey, Long> entry : recipe.perUnit.entrySet()) {
                long total = entry.getValue()
                    .longValue() * units;
                if (total > 0L) {
                    consumed.put(entry.getKey(), Long.valueOf(total));
                }
            }
            for (Map.Entry<ItemKey, Long> entry : recipe.perUnit.entrySet()) {
                long have = stock.getOrDefault(entry.getKey(), Long.valueOf(0L))
                    .longValue();
                long needAll = entry.getValue()
                    .longValue() * amount;
                long shortfall = needAll - have;
                if (shortfall > 0L) {
                    missing.put(entry.getKey(), Long.valueOf(shortfall));
                }
            }
            return CraftProbe.partial(units, consumed, missing, units < amount ? "only part craftable" : "");
        }

        @Override
        public boolean order(ItemKey item, long amount) {
            orderCalls++;
            Integer previous = orderCallsByItem.get(item);
            orderCallsByItem.put(item, Integer.valueOf(previous == null ? 1 : previous + 1));
            if (!orderAccepted || !planner) {
                return false;
            }
            states.put(item, OrderState.QUEUED);
            return true;
        }

        @Override
        public OrderState state(ItemKey item) {
            OrderState state = states.get(item);
            return state == null ? OrderState.NONE : state;
        }
    }

    static List<UpgradeSite> list(UpgradeSite... sites) {
        List<UpgradeSite> result = new ArrayList<UpgradeSite>();
        Collections.addAll(result, sites);
        return result;
    }

    static Set<String> keys(String... keys) {
        Set<String> result = new LinkedHashSet<String>();
        Collections.addAll(result, keys);
        return result;
    }
}
