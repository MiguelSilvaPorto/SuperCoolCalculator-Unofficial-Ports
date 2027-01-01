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
import net.minecraftforge.fluids.Fluid;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.ToolKind;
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
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Recipe tag could not be read or written",
                ignored);
            // fallback fields below still allow recovery
        }
        return tag;
    }

    public static ItemKey readKey(NBTTagCompound tag) {
        if (tag == null || tag.hasNoTags()) {
            return null;
        }
        // The name decides: the number of a removed item can belong to another item later.
        if (tag.hasKey("sccName", 8)) {
            Object named = Item.itemRegistry.getObject(tag.getString("sccName"));
            if (!(named instanceof Item)) {
                return null;
            }
            int id = Item.getIdFromItem((Item) named);
            if (id >= 0 && id != tag.getShort("id")) {
                tag = (NBTTagCompound) tag.copy();
                tag.setShort("id", (short) id);
            }
        }
        try {
            ItemStack stack = ItemStack.loadItemStackFromNBT(tag);
            if (stack != null && stack.getItem() != null) {
                stack.stackSize = 1;
                return ItemKey.of(stack);
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Recipe tag could not be read or written",
                ignored);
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

    public static NBTTagCompound writeToolUses(Map<ToolKind, Long> map) {
        NBTTagCompound tag = new NBTTagCompound();
        if (map == null) {
            return tag;
        }
        NBTTagList list = new NBTTagList();
        for (Map.Entry<ToolKind, Long> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            ItemStack template = entry.getKey()
                .getTemplate();
            ItemKey templateKey = ItemKey.of(template);
            if (templateKey == null) {
                continue;
            }
            NBTTagCompound one = new NBTTagCompound();
            one.setTag("template", writeKey(templateKey));
            one.setString(
                "mode",
                entry.getKey()
                    .getMode()
                    .name());
            one.setInteger(
                "typeDamage",
                entry.getKey()
                    .getTypeDamage());
            one.setLong(
                "uses",
                entry.getValue()
                    .longValue());
            list.appendTag(one);
        }
        tag.setTag("list", list);
        return tag;
    }

    public static Map<ToolKind, Long> readToolUses(NBTTagCompound tag) {
        Map<ToolKind, Long> map = new LinkedHashMap<ToolKind, Long>();
        if (tag == null) {
            return map;
        }
        NBTTagList list = tag.getTagList("list", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey templateKey = readKey(one.getCompoundTag("template"));
            ToolKind.WearMode mode;
            try {
                mode = ToolKind.WearMode.valueOf(one.getString("mode"));
            } catch (IllegalArgumentException e) {
                continue;
            }
            ToolKind kind = ToolKind
                .fromStored(templateKey == null ? null : templateKey.toStack(1), mode, one.getInteger("typeDamage"));
            long uses = one.getLong("uses");
            if (kind != null && uses > 0L) {
                Long current = map.get(kind);
                map.put(kind, Long.valueOf((current == null ? 0L : current.longValue()) + uses));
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
            if (!ingredient.alternatives()
                .isEmpty()) {
                NBTTagList alternatives = new NBTTagList();
                for (RecipeIngredient alternative : ingredient.alternatives()) {
                    NBTTagCompound alt = new NBTTagCompound();
                    alt.setTag("item", writeKey(alternative.item()));
                    alt.setInteger("count", alternative.count());
                    alternatives.appendTag(alt);
                }
                one.setTag("alternatives", alternatives);
            }
            inputs.appendTag(one);
        }
        tag.setTag("inputs", inputs);
        if (!recipe.fluidIngredients()
            .isEmpty()) {
            NBTTagList fluids = new NBTTagList();
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                String name = fluidName(fluid.fluid());
                if (name == null) {
                    continue;
                }
                NBTTagCompound one = new NBTTagCompound();
                one.setString("name", name);
                one.setInteger("amount", fluid.amount());
                fluids.appendTag(one);
            }
            if (fluids.tagCount() > 0) {
                tag.setTag("fluids", fluids);
            }
        }
        if (!recipe.fluidOutputs()
            .isEmpty()) {
            NBTTagList fluids = new NBTTagList();
            for (RecipeFluid fluid : recipe.fluidOutputs()) {
                String name = fluidName(fluid.fluid());
                if (name == null) {
                    continue;
                }
                NBTTagCompound one = new NBTTagCompound();
                one.setString("name", name);
                one.setInteger("amount", fluid.amount());
                if (fluid.chance() != RecipeFluid.FULL_CHANCE) {
                    one.setInteger("chance", fluid.chance());
                }
                fluids.appendTag(one);
            }
            if (fluids.tagCount() > 0) {
                tag.setTag("outFluids", fluids);
            }
        }
        if (!recipe.byproducts()
            .isEmpty()) {
            NBTTagList byproducts = new NBTTagList();
            for (RecipeByproduct byproduct : recipe.byproducts()) {
                NBTTagCompound one = new NBTTagCompound();
                one.setTag("item", writeKey(byproduct.item()));
                one.setInteger("count", byproduct.count());
                one.setInteger("chance", byproduct.chance());
                byproducts.appendTag(one);
            }
            tag.setTag("byproducts", byproducts);
        }
        if (recipe.reversed()) {
            tag.setBoolean("reversed", true);
        }
        if (recipe.circuit() != null) {
            tag.setTag("circuit", writeKey(recipe.circuit()));
        }
        if (recipe.specialItem() != null) {
            tag.setTag("specialItem", writeKey(recipe.specialItem()));
        }
        if (recipe.gtEut() >= 0) {
            tag.setInteger("gtEut", recipe.gtEut());
        }
        if (recipe.gtDuration() >= 0) {
            tag.setInteger("gtDuration", recipe.gtDuration());
        }
        if (recipe.gtSpecialValue() != 0) {
            tag.setInteger("gtSpecialValue", recipe.gtSpecialValue());
        }
        if (recipe.flow() != null && !recipe.flow()
            .isDefault()) {
            tag.setTag(
                "flow",
                recipe.flow()
                    .writeToNBT());
        }
        return tag;
    }

    /**
     * Strict storage decoder. Returns null when a referenced item or fluid cannot be resolved, so
     * {@link RecipeBook} can keep the raw tag and the recipe never disappears because a mod is
     * missing.
     */
    public static TaughtRecipe readRecipe(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("id", 8) || !tag.hasKey("machine", 8)) {
            return null;
        }
        ItemKey output = readKey(tag.getCompoundTag("output"));
        int outCount = tag.getInteger("outCount");
        if (output == null) {
            if (outCount != 0) {
                return null;
            }
        } else if (outCount <= 0 || outCount > RecipeByproduct.MAX_COUNT) {
            return null;
        }
        List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
        NBTTagList inputs = tag.getTagList("inputs", 10);
        if (inputs.tagCount() > 64) {
            return null;
        }
        for (int i = 0; i < inputs.tagCount(); i++) {
            NBTTagCompound one = inputs.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey key = readKey(one.getCompoundTag("item"));
            int count = one.getInteger("count");
            boolean tool = one.getBoolean("tool");
            if (key == null || count <= 0 || count > RecipeByproduct.MAX_COUNT) {
                return null;
            }
            List<RecipeIngredient> alternatives = new ArrayList<RecipeIngredient>();
            if (one.hasKey("alternatives", 9)) {
                NBTTagList altList = one.getTagList("alternatives", 10);
                if (altList.tagCount() > 64) {
                    return null;
                }
                for (int a = 0; a < altList.tagCount(); a++) {
                    NBTTagCompound alt = altList.getCompoundTagAt(a);
                    if (alt == null) {
                        continue;
                    }
                    ItemKey altKey = readKey(alt.getCompoundTag("item"));
                    int altCount = alt.getInteger("count");
                    if (altKey == null || altCount <= 0 || altCount > RecipeByproduct.MAX_COUNT) {
                        return null;
                    }
                    alternatives.add(new RecipeIngredient(altKey, altCount, false));
                }
            }
            ingredients.add(new RecipeIngredient(key, count, tool, alternatives));
        }
        List<RecipeFluid> fluids = new ArrayList<RecipeFluid>();
        if (tag.hasKey("fluids")) {
            if (!tag.hasKey("fluids", 9) && !tag.hasKey("fluids", 10)) {
                return null;
            }
            NBTTagList list = tag.getTagList("fluids", 10);
            if (list.tagCount() > 16) {
                return null;
            }
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound one = list.getCompoundTagAt(i);
                if (one == null) {
                    return null;
                }
                String name = one.getString("name");
                int amount = one.getInteger("amount");
                Fluid fluid = FluidNames.byName(name);
                if (fluid == null || amount <= 0 || amount > RecipeFluid.MAX_AMOUNT) {
                    return null;
                }
                fluids.add(new RecipeFluid(FluidKey.of(fluid, null), amount));
            }
        }
        List<RecipeFluid> fluidOutputs = new ArrayList<RecipeFluid>();
        if (tag.hasKey("outFluids")) {
            if (!tag.hasKey("outFluids", 9) && !tag.hasKey("outFluids", 10)) {
                return null;
            }
            NBTTagList list = tag.getTagList("outFluids", 10);
            if (list.tagCount() > 16) {
                return null;
            }
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound one = list.getCompoundTagAt(i);
                if (one == null) {
                    return null;
                }
                String name = one.getString("name");
                int amount = one.getInteger("amount");
                int chance = one.hasKey("chance") ? one.getInteger("chance") : RecipeFluid.FULL_CHANCE;
                Fluid fluid = FluidNames.byName(name);
                if (fluid == null || amount <= 0
                    || amount > RecipeFluid.MAX_AMOUNT
                    || chance < 0
                    || chance > RecipeFluid.FULL_CHANCE) {
                    return null;
                }
                fluidOutputs.add(new RecipeFluid(FluidKey.of(fluid, null), amount, chance));
            }
        }
        List<RecipeByproduct> byproducts = new ArrayList<RecipeByproduct>();
        if (tag.hasKey("byproducts")) {
            if (!tag.hasKey("byproducts", 9) && !tag.hasKey("byproducts", 10)) {
                return null;
            }
            NBTTagList list = tag.getTagList("byproducts", 10);
            if (list.tagCount() > 16) {
                return null;
            }
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound one = list.getCompoundTagAt(i);
                if (one == null) {
                    return null;
                }
                ItemKey key = readKey(one.getCompoundTag("item"));
                int count = one.getInteger("count");
                int chance = one.hasKey("chance") ? one.getInteger("chance") : RecipeByproduct.FULL_CHANCE;
                if (key == null || count <= 0
                    || count > RecipeByproduct.MAX_COUNT
                    || chance < 0
                    || chance > RecipeByproduct.FULL_CHANCE) {
                    return null;
                }
                byproducts.add(new RecipeByproduct(key, count, chance));
            }
        }
        if (ingredients.isEmpty() && fluids.isEmpty() && !OutsideCrafter.AE2.equals(tag.getString("machine"))) {
            return null;
        }
        ItemKey circuit = tag.hasKey("circuit", 10) ? readKey(tag.getCompoundTag("circuit")) : null;
        ItemKey special = tag.hasKey("specialItem", 10) ? readKey(tag.getCompoundTag("specialItem")) : null;
        int gtEut = tag.hasKey("gtEut") ? tag.getInteger("gtEut")
            : tag.hasKey("euPerTick") ? (int) Math.min(Integer.MAX_VALUE, Math.max(0L, tag.getLong("euPerTick"))) : -1;
        int gtDuration = tag.hasKey("gtDuration") ? tag.getInteger("gtDuration")
            : tag.hasKey("duration") ? tag.getInteger("duration") : -1;
        int gtSpecialValue = tag.hasKey("gtSpecialValue") ? tag.getInteger("gtSpecialValue") : 0;
        io.github.miguelsilvaporto.sccport.craft.RecipeFlow flow = tag.hasKey("flow", 10)
            ? io.github.miguelsilvaporto.sccport.craft.RecipeFlow.readFromNBT(tag.getCompoundTag("flow"))
            : io.github.miguelsilvaporto.sccport.craft.RecipeFlow.NONE;
        try {
            return new TaughtRecipe(
                tag.getString("id"),
                tag.getString("machine"),
                output,
                outCount,
                ingredients,
                fluids,
                byproducts,
                fluidOutputs,
                tag.getBoolean("reversed"),
                circuit,
                special,
                gtEut,
                gtDuration,
                gtSpecialValue,
                flow);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String fluidName(FluidKey key) {
        return key == null ? null : FluidNames.nameOf(key.getFluid());
    }

    public static NBTTagCompound writeFluidKey(FluidKey key) {
        NBTTagCompound tag = new NBTTagCompound();
        if (key == null) {
            return tag;
        }
        String name = fluidName(key);
        if (name != null) {
            tag.setString("name", name);
        }
        if (key.getTag() != null) {
            tag.setTag(
                "tag",
                key.getTag()
                    .copy());
        }
        return tag;
    }

    public static FluidKey readFluidKey(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("name", 8)) {
            return null;
        }
        Fluid fluid = FluidNames.byName(tag.getString("name"));
        if (fluid == null) {
            return null;
        }
        NBTTagCompound extra = tag.hasKey("tag", 10) ? tag.getCompoundTag("tag") : null;
        if (extra != null && extra.hasNoTags()) {
            extra = null;
        }
        return FluidKey.of(fluid, extra);
    }

    public static NBTTagCompound writeFluidMap(Map<FluidKey, Long> map) {
        NBTTagCompound tag = new NBTTagCompound();
        if (map == null) {
            return tag;
        }
        NBTTagList list = new NBTTagList();
        for (Map.Entry<FluidKey, Long> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            String name = fluidName(entry.getKey());
            if (name == null) {
                continue;
            }
            NBTTagCompound one = new NBTTagCompound();
            one.setString("name", name);
            one.setTag(
                "tag",
                entry.getKey()
                    .getTag() == null ? new NBTTagCompound()
                        : entry.getKey()
                            .getTag());
            one.setLong(
                "count",
                entry.getValue()
                    .longValue());
            list.appendTag(one);
        }
        tag.setTag("list", list);
        return tag;
    }

    public static Map<FluidKey, Long> readFluidMap(NBTTagCompound tag) {
        Map<FluidKey, Long> map = new LinkedHashMap<FluidKey, Long>();
        if (tag == null) {
            return map;
        }
        NBTTagList list = tag.getTagList("list", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            String name = one.getString("name");
            Fluid fluid = FluidNames.byName(name);
            long count = one.getLong("count");
            if (fluid == null || count <= 0L) {
                continue;
            }
            NBTTagCompound extra = one.hasKey("tag", 10) ? one.getCompoundTag("tag") : null;
            if (extra != null && extra.hasNoTags()) {
                extra = null;
            }
            FluidKey key = FluidKey.of(fluid, extra);
            Long current = map.get(key);
            map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + count));
        }
        return map;
    }
}
