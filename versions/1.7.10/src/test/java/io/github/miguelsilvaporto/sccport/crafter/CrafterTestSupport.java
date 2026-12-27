package io.github.miguelsilvaporto.sccport.crafter;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Shared items, map-backed stores and plans for the crafter tests. */
final class CrafterTestSupport {

    private static final AtomicInteger NEXT_ITEM_ID = new AtomicInteger(32000);
    private static final AtomicInteger NEXT_NAME = new AtomicInteger();

    static {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityCalculationCrafter.class, "scc_test_calculation_crafter");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test registered the mapping
        }
        try {
            net.minecraft.tileentity.TileEntity.addMapping(TileEntityGreatCrafter.class, "scc_test_great_crafter");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test registered the mapping
        }
    }

    private CrafterTestSupport() {}

    static Item registeredItem() {
        return register(new Item(), "scc_crafter_test:item_" + NEXT_NAME.incrementAndGet());
    }

    static Item register(Item item, String name) {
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
            idMap.func_148746_a(item, NEXT_ITEM_ID.getAndIncrement());
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item " + name, e);
        }
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemKey key(Item item) {
        return ItemKey.of(stack(item, 1));
    }

    static Map<ItemKey, Long> stock(Item item, long count) {
        Map<ItemKey, Long> map = new LinkedHashMap<ItemKey, Long>();
        map.put(key(item), Long.valueOf(count));
        return map;
    }

    /** A one-step plan producing {@code count} of output from the same count of input. */
    static CraftPlan plan(Item input, Item output, int count) {
        final ItemKey outputKey = key(output);
        final CraftRecipe recipe = CraftRecipe.of(stack(output, 1), Ingredient.of(stack(input, 1)));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                return outputKey.equals(key) ? Collections.singletonList(recipe) : Collections.<CraftRecipe>emptyList();
            }
        };
        CraftPlan plan = CraftPlanner.plan(stack(output, 1), count, stock(input, count), source);
        if (!plan.isPossible()) {
            throw new IllegalStateException("test plan impossible: " + plan.getProblem());
        }
        return plan;
    }

    /** In-memory ItemStore with exact counts, optional refusal of one key and call counters. */
    static final class Store implements ItemStore {

        final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        ItemKey refused;
        int extractCalls;
        int insertCalls;

        Store put(Item item, long count) {
            Long old = items.get(key(item));
            long next = (old == null ? 0L : old.longValue()) + count;
            if (next <= 0L) {
                items.remove(key(item));
            } else {
                items.put(key(item), Long.valueOf(next));
            }
            return this;
        }

        long count(Item item) {
            Long value = items.get(key(item));
            return value == null ? 0L : value.longValue();
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            insertCalls++;
            if (input == null) {
                return null;
            }
            ItemKey k = ItemKey.of(input);
            if (k == null) {
                return input.copy();
            }
            if (k.equals(refused)) {
                return input.copy();
            }
            if (!simulate) {
                Long old = items.get(k);
                items.put(k, Long.valueOf((old == null ? 0L : old.longValue()) + input.stackSize));
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            extractCalls++;
            if (key == null || amount <= 0) {
                return null;
            }
            long have = count(key);
            int take = (int) Math.min(amount, have);
            if (take <= 0) {
                return null;
            }
            if (!simulate) {
                long left = have - take;
                if (left <= 0L) {
                    items.remove(key);
                } else {
                    items.put(key, Long.valueOf(left));
                }
            }
            return key.toStack(take);
        }
    }

    /** In-memory fluid store for the job fluid-rollback/restart tests. */
    static final class FluidTank implements FluidStore {

        final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();
        int drainCalls;
        int fillCalls;

        FluidTank put(FluidKey key, long amount) {
            amounts.put(key, Long.valueOf(amount));
            return this;
        }

        long amount(FluidKey key) {
            Long value = amounts.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public long getAmount(FluidKey fluid) {
            return amount(fluid);
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            drainCalls++;
            long current = amount(fluid);
            long actual = Math.min(current, Math.max(0L, amount));
            if (!simulate && actual > 0L) {
                long left = current - actual;
                if (left <= 0L) {
                    amounts.remove(fluid);
                } else {
                    amounts.put(fluid, Long.valueOf(left));
                }
            }
            return actual;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            fillCalls++;
            if (amount <= 0L) {
                return 0L;
            }
            long current = amount(fluid);
            if (!simulate) {
                amounts.put(fluid, Long.valueOf(current + amount));
            }
            return amount;
        }
    }

    static List<Long> list(long... values) {
        List<Long> out = new ArrayList<Long>();
        for (long value : values) {
            out.add(Long.valueOf(value));
        }
        return out;
    }
}
