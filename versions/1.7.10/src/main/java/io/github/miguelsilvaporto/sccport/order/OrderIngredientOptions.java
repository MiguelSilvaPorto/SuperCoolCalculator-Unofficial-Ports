package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Sorted accepted options of one ingredient slot with stock counts, reused by recipes and options. */
final class OrderIngredientOptions {

    private OrderIngredientOptions() {}

    static List<OrderIngredientData.Option> build(Ingredient ingredient, RecipeChoices.IngredientChoice fixed,
        Map<ItemKey, Long> stock, int max, int[] totalOut) {
        Map<ItemKey, Long> haveByKey = new LinkedHashMap<ItemKey, Long>();
        if (ingredient != null) {
            for (ItemStack accepted : ingredient.getAccepted()) {
                ItemKey key = ItemKey.of(accepted);
                if (key != null && !haveByKey.containsKey(key)) {
                    Long have = stock == null ? null : stock.get(key);
                    haveByKey.put(key, Long.valueOf(have == null ? 0L : Math.max(0L, have.longValue())));
                }
            }
        }
        if (totalOut != null && totalOut.length > 0) {
            totalOut[0] = haveByKey.size();
        }
        List<OrderIngredientData.Option> options = new ArrayList<OrderIngredientData.Option>();
        for (Map.Entry<ItemKey, Long> entry : haveByKey.entrySet()) {
            options.add(
                new OrderIngredientData.Option(
                    entry.getKey(),
                    entry.getValue()
                        .longValue()));
        }
        final ItemKey fixedKey = fixed != null && fixed.isItem() ? fixed.getItem() : null;
        Collections.sort(options, new Comparator<OrderIngredientData.Option>() {

            @Override
            public int compare(OrderIngredientData.Option first, OrderIngredientData.Option second) {
                if (fixedKey != null) {
                    boolean firstFixed = fixedKey.equals(first.getItem());
                    boolean secondFixed = fixedKey.equals(second.getItem());
                    if (firstFixed != secondFixed) {
                        return firstFixed ? -1 : 1;
                    }
                }
                int byHave = Long.compare(second.getHave(), first.getHave());
                if (byHave != 0) {
                    return byHave;
                }
                int byName = name(first.getItem()).compareTo(name(second.getItem()));
                if (byName != 0) {
                    return byName;
                }
                return Long.compare(first.getHave(), second.getHave());
            }
        });
        int limit = Math.max(0, max);
        if (options.size() > limit) {
            options = new ArrayList<OrderIngredientData.Option>(options.subList(0, limit));
        }
        return options;
    }

    static String name(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return "";
        }
        Item item = key.getItem();
        String name = null;
        try {
            name = Item.itemRegistry.getNameForObject(item);
        } catch (RuntimeException ignored) {
            // fall back to the unlocalized name
        }
        if (name == null) {
            try {
                name = item.getUnlocalizedName();
            } catch (RuntimeException ignored) {
                name = item.getClass()
                    .getName();
            }
        }
        return name + ":" + key.getDamage();
    }
}
