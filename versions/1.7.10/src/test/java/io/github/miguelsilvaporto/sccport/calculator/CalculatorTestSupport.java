package io.github.miguelsilvaporto.sccport.calculator;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Synthetic items, recipes and registered stacks for calculator tests; no game bootstrap needed. */
final class CalculatorTestSupport {

    private static final AtomicInteger NEXT_ITEM_ID = new AtomicInteger(47000);
    private static final AtomicInteger NEXT_ITEM = new AtomicInteger();

    private CalculatorTestSupport() {}

    static Item item() {
        return new Item().setMaxStackSize(64);
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static ItemStack tagged(Item item, int count, String key, String value) {
        ItemStack stack = new ItemStack(item, count, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(key, value);
        stack.stackTagCompound = tag;
        return stack;
    }

    static ItemStack tagged(Item item, int count) {
        return tagged(item, count, "calc_tag", "1");
    }

    /**
     * Builds a recipe whose counted stacks become repeated one-item slots, the same way the
     * recipe converter and machine recipe views store ingredient counts.
     */
    static CraftRecipe recipe(ItemStack output, ItemStack... ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack ingredient : ingredients) {
            int count = Math.max(1, ingredient.stackSize);
            for (int i = 0; i < count; i++) {
                slots.add(Ingredient.of(new ItemStack(ingredient.getItem(), 1, ingredient.getItemDamage())));
            }
        }
        return CraftRecipe.of(output, slots);
    }

    /** Registers a fresh item in the real item registry so packet ids round trip. */
    static Item registeredItem() {
        Item item = new Item().setMaxStackSize(64);
        int id = NEXT_ITEM_ID.getAndIncrement();
        String name = "scc_calculator_test:item" + NEXT_ITEM.getAndIncrement();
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
            throw new RuntimeException("Could not register calculator test item", e);
        }
    }

    static FluidStack fluidStack(Fluid fluid, int amount, NBTTagCompound tag) {
        try {
            Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            Field fluidField = FluidStack.class.getDeclaredField("fluid");
            fluidField.setAccessible(true);
            Field amountField = FluidStack.class.getDeclaredField("amount");
            amountField.setAccessible(true);
            Field tagField = FluidStack.class.getDeclaredField("tag");
            tagField.setAccessible(true);
            Field delegateField = FluidStack.class.getDeclaredField("fluidDelegate");
            delegateField.setAccessible(true);
            FluidStack stack = (FluidStack) unsafe.allocateInstance(FluidStack.class);
            unsafe.putObject(stack, unsafe.objectFieldOffset(fluidField), fluid);
            unsafe.putInt(stack, unsafe.objectFieldOffset(amountField), amount);
            unsafe.putObject(stack, unsafe.objectFieldOffset(tagField), tag == null ? null : tag.copy());
            unsafe.putObject(
                stack,
                unsafe.objectFieldOffset(delegateField),
                new RegistryDelegate<Fluid>() {

                    @Override
                    public Fluid get() {
                        return fluid;
                    }

                    @Override
                    public String name() {
                        return fluid.getName();
                    }

                    @Override
                    public Class<Fluid> type() {
                        return Fluid.class;
                    }
                });
            return stack;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }



    static Map<String, String> lang(String language, String... domains) {
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (String domain : domains) {
            String resource = "assets/" + domain + "/lang/" + language + ".lang";
            try (java.io.InputStream stream = CalculatorTestSupport.class.getClassLoader()
                .getResourceAsStream(resource)) {
                if (stream == null) {
                    throw new IllegalStateException("missing resource " + resource);
                }
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = stream.read(buffer)) >= 0) {
                    out.write(buffer, 0, read);
                }
                String content = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                for (String line : content.replace("\r\n", "\n")
                    .split("\n")) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue;
                    }
                    int equals = trimmed.indexOf('=');
                    if (equals > 0) {
                        values.put(trimmed.substring(0, equals), trimmed.substring(equals + 1));
                    }
                }
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return values;
    }

    static io.github.miguelsilvaporto.sccport.window.TextSource text(Map<String, String> values) {
        return (key, args) -> {
            String value = values.get(key);
            if (value == null) {
                return key;
            }
            if (args == null || args.length == 0) {
                return value;
            }
            String result = value;
            for (Object arg : args) {
                int at = result.indexOf("%s");
                if (at < 0) {
                    break;
                }
                result = result.substring(0, at) + arg + result.substring(at + 2);
            }
            return result;
        };
    }

    static final class TestResolver implements io.github.miguelsilvaporto.sccport.order.OrderWire.Resolver {

        private final java.util.IdentityHashMap<Item, Integer> ids = new java.util.IdentityHashMap<Item, Integer>();
        private final java.util.HashMap<Integer, Item> items = new java.util.HashMap<Integer, Item>();
        private final Map<String, Fluid> fluids = new LinkedHashMap<String, Fluid>();
        private int nextId = 1;

        Item item() {
            Item item = CalculatorTestSupport.item();
            ids.put(item, Integer.valueOf(nextId));
            items.put(Integer.valueOf(nextId), item);
            nextId++;
            return item;
        }

        Fluid newFluid(String name) {
            Fluid fluid = new Fluid(name);
            fluids.put(name, fluid);
            return fluid;
        }

        @Override
        public int itemId(Item item) {
            Integer id = ids.get(item);
            return id == null ? -1 : id.intValue();
        }

        @Override
        public Item item(int id) {
            return items.get(Integer.valueOf(id));
        }

        @Override
        public String fluidName(Fluid fluid) {
            return fluid == null ? null : fluid.getName();
        }

        @Override
        public Fluid fluid(String name) {
            return fluids.get(name);
        }
    }

    static final class TestRecipeSource implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        private final boolean ready;

        TestRecipeSource() {
            this(true);
        }

        TestRecipeSource(boolean ready) {
            this.ready = ready;
        }

        TestRecipeSource add(CraftRecipe recipe) {
            ItemKey key = recipe.getOutputKey();
            List<CraftRecipe> list = recipes.get(key);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                recipes.put(key, list);
            }
            list.add(recipe);
            return this;
        }

        @Override
        public boolean isReady() {
            return ready;
        }

        @Override
        public String getNotReadyReason() {
            return ready ? null : "test not ready";
        }

        @Override
        public java.util.Set<ItemKey> outputKeys() {
            return recipes.keySet();
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = recipes.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : Collections.unmodifiableList(list);
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            if (pattern == null || pattern.getItem() == null) {
                return result;
            }
            for (ItemKey key : recipes.keySet()) {
                if (RecipeSource.patternMatches(pattern, key)) {
                    result.addAll(recipes.get(key));
                }
            }
            return result;
        }
    }
}
