/*
 * Part of Super Cool Calculator (Unofficial Port).
 * NBT codecs for item keys, taught recipes and small item maps used by jobs and engines.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** NBT codecs shared by processing jobs and engines; no world or client classes. */
public final class RecipeNbt {

    private RecipeNbt() {}

    public static NBTTagCompound writeKey(ItemKey key) {
        NBTTagCompound tag = new NBTTagCompound();
        if (key == null) {
            return tag;
        }
        try {
            ItemStack stack = key.toStack(1);
            stack.stackSize = 1;
            stack.writeToNBT(tag);
            String name = Item.itemRegistry.getNameForObject(key.getItem());
            if (name != null) {
                tag.setString("sccName", name);
            }
        } catch (Throwable ignored) {
            // fallback fields below still allow recovery
        }
        return tag;
    }

    public static ItemKey readKey(NBTTagCompound tag) {
        if (tag == null || tag.hasNoTags()) {
            return null;
        }
        try {
            ItemStack stack = ItemStack.loadItemStackFromNBT(tag);
            if (stack != null && stack.getItem() != null) {
                stack.stackSize = 1;
                return ItemKey.of(stack);
            }
        } catch (Throwable ignored) {
            // fall through
        }
        if (tag.hasKey("sccName", 8)) {
            Object object = Item.itemRegistry.getObject(tag.getString("sccName"));
            if (object instanceof Item) {
                int damage = Math.max(0, tag.getShort("Damage"));
                return ItemKey.of(new ItemStack((Item) object, 1, damage));
            }
        }
        return null;
    }

    public static NBTTagCompound writeMap(Map<ItemKey, Long> map) {
        NBTTagCompound tag = new NBTTagCompound();
        if (map != null) {
            NBTTagList list = new NBTTagList();
            for (Map.Entry<ItemKey, Long> entry : map.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                NBTTagCompound one = new NBTTagCompound();
                one.setTag("key", writeKey(entry.getKey()));
                one.setLong(
                    "count",
                    entry.getValue()
                        .longValue());
                list.appendTag(one);
            }
            tag.setTag("list", list);
        }
        return tag;
    }

    public static Map<ItemKey, Long> readMap(NBTTagCompound tag) {
        Map<ItemKey, Long> map = new LinkedHashMap<ItemKey, Long>();
        if (tag == null) {
            return map;
        }
        NBTTagList list = tag.getTagList("list", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey key = readKey(one.getCompoundTag("key"));
            long count = one.getLong("count");
            if (key != null && count > 0L) {
                Long current = map.get(key);
                map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + count));
            }
        }
        return map;
    }

    public static NBTTagCompound writeRecipe(TaughtRecipe recipe) {
        NBTTagCompound tag = new NBTTagCompound();
        if (recipe == null) {
            return tag;
        }
        tag.setString("id", recipe.id());
        tag.setString("machine", recipe.machineType());
        tag.setInteger("outCount", recipe.outputCount());
        tag.setTag("output", writeKey(recipe.output()));
        NBTTagList inputs = new NBTTagList();
        for (RecipeIngredient ingredient : recipe.ingredients()) {
            NBTTagCompound one = new NBTTagCompound();
            one.setTag("item", writeKey(ingredient.item()));
            one.setInteger("count", ingredient.count());
            one.setBoolean("tool", ingredient.isTool());
            inputs.appendTag(one);
        }
        tag.setTag("inputs", inputs);
        return tag;
    }

    public static TaughtRecipe readRecipe(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("id", 8) || !tag.hasKey("machine", 8)) {
            return null;
        }
        ItemKey output = readKey(tag.getCompoundTag("output"));
        int outCount = tag.getInteger("outCount");
        if (output == null || outCount <= 0) {
            return null;
        }
        List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
        NBTTagList inputs = tag.getTagList("inputs", 10);
        for (int i = 0; i < inputs.tagCount() && i < 256; i++) {
            NBTTagCompound one = inputs.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey key = readKey(one.getCompoundTag("item"));
            int count = one.getInteger("count");
            boolean tool = one.getBoolean("tool");
            if (key == null || count <= 0) {
                continue;
            }
            ingredients.add(new RecipeIngredient(key, count, tool));
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        try {
            return new TaughtRecipe(tag.getString("id"), tag.getString("machine"), output, outCount, ingredients);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
