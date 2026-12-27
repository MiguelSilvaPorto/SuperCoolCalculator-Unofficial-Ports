package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Optional, reflection-only adapters for common modded crafting recipes. No mod class is ever
 * referenced at compile time or loaded unless a recipe with the matching runtime class name is
 * already in the CraftingManager list. Every adapted recipe is still confirmed by its own
 * matches/getCraftingResult in {@link RecipeConverter}; anything that cannot be read safely or
 * does not confirm stays out.
 */
final class OptionalRecipeKinds {

    static final String AE_SHAPED = "appeng.recipes.game.ShapedRecipe";
    static final String AE_SHAPELESS = "appeng.recipes.game.ShapelessRecipe";
    static final String SHAPELESS_UNIVERSAL = "com.dreammaster.recipes.ShapelessUniversalRecipe";
    static final String SHULKER_NBT = "com.dreammaster.scripts.ScriptEFR$ShulkerNBTRecipe";
    static final String BLOOD_SHAPED = "WayofTime.alchemicalWizardry.api.items.ShapedBloodOrbRecipe";
    static final String BLOOD_SHAPELESS = "WayofTime.alchemicalWizardry.api.items.ShapelessBloodOrbRecipe";
    static final String LOGISTICS_RESET = "logisticspipes.recipes.ShapelessResetRecipe";

    private OptionalRecipeKinds() {}

    static boolean isOptional(String className) {
        return AE_SHAPED.equals(className) || AE_SHAPELESS.equals(className)
            || SHAPELESS_UNIVERSAL.equals(className)
            || SHULKER_NBT.equals(className)
            || BLOOD_SHAPED.equals(className)
            || BLOOD_SHAPELESS.equals(className)
            || LOGISTICS_RESET.equals(className);
    }

    /**
     * Returns a captured raw recipe for a supported optional class, or null when the class is not
     * one of ours or its inputs cannot be read safely. A null result makes the caller keep the
     * recipe out (unsupported) instead of guessing.
     */
    static RawRecipe capture(IRecipe recipe, String className, StackData output, ItemNames names, CapturedOres ores) {
        try {
            if (AE_SHAPED.equals(className)) {
                return captureAeShaped(recipe, className, output, names);
            }
            if (AE_SHAPELESS.equals(className)) {
                return captureAeShapeless(recipe, className, output, names);
            }
            if (SHAPELESS_UNIVERSAL.equals(className)) {
                return captureShapelessUniversal(recipe, className, output, names, ores);
            }
            if (SHULKER_NBT.equals(className)) {
                return captureShulker(recipe, className, output, names, ores);
            }
            if (BLOOD_SHAPED.equals(className)) {
                return captureBloodOrb(recipe, className, output, names, true);
            }
            if (BLOOD_SHAPELESS.equals(className)) {
                return captureBloodOrb(recipe, className, output, names, false);
            }
            if (LOGISTICS_RESET.equals(className)) {
                return captureLogisticsReset(recipe, className, output, names);
            }
            return null;
        } catch (Throwable e) {
            // Unreadable optional recipe: leave it out. The caller records it as unsupported.
            return null;
        }
    }

    private static RawRecipe captureAeShaped(IRecipe recipe, String className, StackData output, ItemNames names) {
        Object[] input = toObjectArray(invoke(recipe, "getInput"));
        if (input == null || input.length == 0) {
            return null;
        }
        List<RawInput> inputs = new ArrayList<RawInput>(input.length);
        for (Object entry : input) {
            RawInput captured = captureAeIngredient(entry, names);
            if (captured == null) {
                return null;
            }
            inputs.add(captured);
        }
        int width = optionalInt(recipe, "getWidth");
        int height = optionalInt(recipe, "getHeight");
        int[] dims = dimensions(input.length, width, height);
        return new RawRecipe(
            recipe,
            RawRecipe.Kind.SHAPED_ORE,
            dims[0],
            dims[1],
            inputs,
            output,
            className,
            Collections.<String>emptyList());
    }

    private static RawRecipe captureAeShapeless(IRecipe recipe, String className, StackData output, ItemNames names) {
        Object rawInput = invoke(recipe, "getInput");
        List<?> input;
        if (rawInput instanceof Object[]) {
            input = java.util.Arrays.asList((Object[]) rawInput);
        } else if (rawInput instanceof List) {
            input = (List<?>) rawInput;
        } else {
            return null;
        }
        if (input.isEmpty()) {
            return null;
        }
        List<RawInput> inputs = new ArrayList<RawInput>(input.size());
        for (Object entry : input) {
            RawInput captured = captureAeIngredient(entry, names);
            if (captured == null || captured.kind == RawInput.Kind.NULL) {
                return null;
            }
            inputs.add(captured);
        }
        return new RawRecipe(
            recipe,
            RawRecipe.Kind.SHAPELESS_ORE,
            -1,
            -1,
            inputs,
            output,
            className,
            Collections.<String>emptyList());
    }

    private static RawInput captureAeIngredient(Object entry, ItemNames names) {
        if (entry == null) {
            return RawInput.NULL;
        }
        if (entry instanceof ItemStack) {
            return RawInput.stack(StackData.capture((ItemStack) entry, names));
        }
        if (entry instanceof List) {
            return RawInput.capture(entry, names);
        }
        Object stacksValue;
        try {
            stacksValue = invoke(entry, "getItemStackSet");
        } catch (Throwable e) {
            return null;
        }
        List<ItemStack> stacks = toStacks(stacksValue);
        if (stacks == null || stacks.isEmpty()) {
            return null;
        }
        List<RawInput> elements = new ArrayList<RawInput>(stacks.size());
        for (ItemStack stack : stacks) {
            if (stack == null || stack.getItem() == null) {
                continue;
            }
            elements.add(RawInput.stack(StackData.capture(stack, names)));
        }
        if (elements.isEmpty()) {
            return null;
        }
        return RawInput.list(elements);
    }

    private static RawRecipe captureShapelessUniversal(IRecipe recipe, String className, StackData output,
        ItemNames names, CapturedOres ores) {
        Object rawInput = null;
        try {
            rawInput = invokePublicMethod(recipe, "getInput");
        } catch (RuntimeException e) {
            rawInput = null;
        }
        if (!(rawInput instanceof List) || ((List<?>) rawInput).isEmpty()) {
            Object fieldValue = readField(recipe, "recipeXY");
            if (fieldValue instanceof List) {
                rawInput = fieldValue;
            }
        }
        if (!(rawInput instanceof List) || ((List<?>) rawInput).isEmpty()) {
            return null;
        }
        List<?> input = (List<?>) rawInput;
        List<RawInput> inputs = new ArrayList<RawInput>(input.size());
        List<String> usedOres = new ArrayList<String>();
        for (Object entry : input) {
            RawInput captured = captureDreamEntry(entry, names, ores, usedOres);
            if (captured == null || captured.kind == RawInput.Kind.NULL) {
                return null;
            }
            inputs.add(captured);
        }
        return new RawRecipe(recipe, RawRecipe.Kind.SHAPELESS_ORE, -1, -1, inputs, output, className, usedOres);
    }

    /**
     * BloodMagic orb recipes store one input slot as the required orb level (an Integer), not as
     * an item. Every registered blood orb with at least that level is an accepted item for the
     * slot; the result is the fixed declared output. Recipes whose grid contains only fixed
     * stacks/ore entries are captured as ordinary shaped or shapeless recipes.
     */
    private static RawRecipe captureBloodOrb(IRecipe recipe, String className, StackData output, ItemNames names,
        boolean shaped) {
        if (output == null) {
            return null;
        }
        Object rawInput = readField(recipe, "input");
        if (rawInput == null) {
            try {
                rawInput = invokePublicMethod(recipe, "getInput");
            } catch (RuntimeException e) {
                return null;
            }
        }
        Object[] entries = toObjectArray(rawInput);
        if (entries == null || entries.length == 0) {
            return null;
        }
        List<RawInput> inputs = new ArrayList<RawInput>(entries.length);
        for (Object entry : entries) {
            RawInput captured = captureBloodEntry(entry, names);
            if (captured == null) {
                return null;
            }
            inputs.add(captured);
        }
        if (!shaped) {
            return new RawRecipe(
                recipe,
                RawRecipe.Kind.SHAPELESS_ORE,
                -1,
                -1,
                inputs,
                output,
                className,
                Collections.<String>emptyList());
        }
        int width = optionalFieldInt(recipe, "width");
        int height = optionalFieldInt(recipe, "height");
        int[] dims = dimensions(entries.length, width, height);
        return new RawRecipe(
            recipe,
            RawRecipe.Kind.SHAPED_ORE,
            dims[0],
            dims[1],
            inputs,
            output,
            className,
            Collections.<String>emptyList());
    }

    private static RawInput captureBloodEntry(Object entry, ItemNames names) {
        if (entry == null) {
            return RawInput.NULL;
        }
        if (entry instanceof ItemStack) {
            StackData stack = StackData.capture((ItemStack) entry, names);
            return stack == null ? null : RawInput.stack(stack);
        }
        if (entry instanceof List) {
            return RawInput.capture(entry, names);
        }
        if (entry instanceof Number) {
            int minLevel = ((Number) entry).intValue();
            List<RawInput> orbs = orbChoices(minLevel, names);
            if (orbs == null || orbs.isEmpty()) {
                return null;
            }
            return RawInput.list(orbs);
        }
        return null;
    }

    private static List<RawInput> orbChoices(int minLevel, ItemNames names) {
        if (minLevel < 0) {
            return null;
        }
        List<RawInput> result = new ArrayList<RawInput>();
        java.util.IdentityHashMap<Item, Boolean> seen = new java.util.IdentityHashMap<Item, Boolean>();
        try {
            for (Object value : Item.itemRegistry) {
                if (!(value instanceof Item)) {
                    continue;
                }
                Item item = (Item) value;
                Integer level = orbLevel(item);
                if (level == null || level.intValue() < minLevel || seen.containsKey(item)) {
                    continue;
                }
                seen.put(item, Boolean.TRUE);
                StackData stack = StackData.capture(new ItemStack(item, 1, 0), names);
                if (stack != null) {
                    result.add(RawInput.stack(stack));
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return result;
    }

    private static Integer orbLevel(Item item) {
        if (item == null) {
            return null;
        }
        boolean orb = implementsInterface(
            item.getClass(),
            "WayofTime.alchemicalWizardry.api.items.interfaces.IBloodOrb");
        if (!orb) {
            for (Class<?> iface : item.getClass()
                .getInterfaces()) {
                if (iface.getName()
                    .endsWith(".IBloodOrb")) {
                    orb = true;
                    break;
                }
            }
        }
        Method method = findMethod(item.getClass(), "getOrbLevel");
        if (!orb && method == null) {
            return null;
        }
        if (method == null) {
            return null;
        }
        try {
            method.setAccessible(true);
            Object level = method.invoke(item);
            if (level instanceof Number) {
                return Integer.valueOf(((Number) level).intValue());
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    /**
     * LogisticsPipes module reset declares a fixed output (clean module) for one module stack;
     * the live class strips NBT and returns a copy per matching grid item. Capturing one input
     * keeps the recipe fixed-result and lets confirmation use the recipe's own matches/result.
     */
    private static RawRecipe captureLogisticsReset(IRecipe recipe, String className, StackData output,
        ItemNames names) {
        Object itemValue = readField(recipe, "item");
        Object metaValue = readField(recipe, "meta");
        if (!(itemValue instanceof Item) || !(metaValue instanceof Number)) {
            return null;
        }
        ItemStack input = new ItemStack((Item) itemValue, 1, ((Number) metaValue).intValue());
        StackData stack = StackData.capture(input, names);
        if (stack == null) {
            return null;
        }
        StackData fixed = output;
        if (fixed == null) {
            Object declared = readField(recipe, "output");
            if (declared instanceof ItemStack) {
                fixed = StackData.capture((ItemStack) declared, names);
            }
        }
        if (fixed == null) {
            return null;
        }
        return new RawRecipe(
            recipe,
            RawRecipe.Kind.SHAPELESS_ORE,
            -1,
            -1,
            Collections.singletonList(RawInput.stack(stack)),
            fixed,
            className,
            Collections.<String>emptyList());
    }

    private static int optionalFieldInt(Object target, String name) {
        Object value = readField(target, name);
        return value instanceof Number ? ((Number) value).intValue() : -1;
    }

    private static RawRecipe captureShulker(IRecipe recipe, String className, StackData output, ItemNames names,
        CapturedOres ores) {
        if (findField(recipe.getClass(), "output") == null || findField(recipe.getClass(), "reqItem") == null
            || findField(recipe.getClass(), "expectedColor") == null
            || findField(recipe.getClass(), "expectedType") == null
            || findField(recipe.getClass(), "dye") == null) {
            return null;
        }
        Object reqValue = readField(recipe, "reqItem");
        Object colorValue = readField(recipe, "expectedColor");
        Object typeValue = readField(recipe, "expectedType");
        Object dyeValue = readField(recipe, "dye");
        if (!(reqValue instanceof Item) || !(colorValue instanceof Integer) || !(typeValue instanceof Integer)) {
            return null;
        }
        Item required = (Item) reqValue;
        int color = ((Integer) colorValue).intValue();
        int type = ((Integer) typeValue).intValue();
        String dye = dyeValue instanceof String ? (String) dyeValue : null;

        ItemStack shulker = new ItemStack(required, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        if (color > 0) {
            tag.setByte("Color", (byte) color);
        }
        tag.setByte("Type", (byte) type);
        shulker.stackTagCompound = tag;

        List<RawInput> inputs = new ArrayList<RawInput>(2);
        inputs.add(RawInput.stack(StackData.capture(shulker, names)));
        List<String> usedOres = new ArrayList<String>();
        if (dye != null) {
            List<StackData> dyeStacks = ores.stacksFor(dye);
            if (dyeStacks.isEmpty()) {
                return null;
            }
            List<RawInput> elements = new ArrayList<RawInput>(dyeStacks.size());
            for (StackData stack : dyeStacks) {
                elements.add(RawInput.stack(stack));
            }
            RawInput dyeInput = RawInput.list(elements);
            dyeInput.setOreNames(Collections.singletonList(dye));
            usedOres.add(dye);
            inputs.add(dyeInput);
        }
        return new RawRecipe(recipe, RawRecipe.Kind.SHAPELESS_ORE, -1, -1, inputs, output, className, usedOres);
    }

    private static RawInput captureDreamEntry(Object entry, ItemNames names, CapturedOres ores, List<String> usedOres) {
        if (entry == null) {
            return RawInput.NULL;
        }
        if (entry instanceof ItemStack) {
            return RawInput.stack(StackData.capture((ItemStack) entry, names));
        }
        if (entry instanceof List) {
            List<?> list = (List<?>) entry;
            List<String> oreNames = ores.namesForIdentity(list);
            List<RawInput> elements = new ArrayList<RawInput>(list.size());
            for (Object element : list) {
                if (element instanceof ItemStack) {
                    elements.add(RawInput.stack(StackData.capture((ItemStack) element, names)));
                } else {
                    Object stack = customItemStack(element);
                    if (!(stack instanceof ItemStack)) {
                        return null;
                    }
                    elements.add(RawInput.stack(StackData.capture((ItemStack) stack, names)));
                }
            }
            if (elements.isEmpty()) {
                return null;
            }
            RawInput captured = RawInput.list(elements);
            captured.setOreNames(oreNames);
            usedOres.addAll(oreNames);
            return captured;
        }
        Object stack = customItemStack(entry);
        if (stack instanceof ItemStack) {
            return RawInput.stack(StackData.capture((ItemStack) stack, names));
        }
        if (entry instanceof Object[]) {
            Object[] array = (Object[]) entry;
            List<RawInput> elements = new ArrayList<RawInput>(array.length);
            for (Object element : array) {
                if (!(element instanceof ItemStack)) {
                    return null;
                }
                elements.add(RawInput.stack(StackData.capture((ItemStack) element, names)));
            }
            return elements.isEmpty() ? null : RawInput.list(elements);
        }
        return null;
    }

    private static Object customItemStack(Object value) {
        if (value == null) {
            return null;
        }
        if (!implementsInterface(value.getClass(), "com.dreammaster.recipes.CustomItem")) {
            return null;
        }
        try {
            return invokePublicMethod(value, "getStack");
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean implementsInterface(Class<?> type, String interfaceName) {
        Class<?> current = type;
        while (current != null) {
            for (Class<?> iface : current.getInterfaces()) {
                if (interfaceName.equals(iface.getName()) || implementsInterface(iface, interfaceName)) {
                    return true;
                }
            }
            current = current.getSuperclass();
        }
        return false;
    }

    private static int[] dimensions(int inputLength, int width, int height) {
        if (width > 0 && height > 0 && width * height == inputLength) {
            return new int[] { width, height };
        }
        return new int[] { width > 0 ? width : -1, height > 0 ? height : -1 };
    }

    private static List<ItemStack> toStacks(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof ItemStack[]) {
            List<ItemStack> result = new ArrayList<ItemStack>();
            for (ItemStack stack : (ItemStack[]) value) {
                result.add(stack);
            }
            return result;
        }
        if (value instanceof Iterable) {
            List<ItemStack> result = new ArrayList<ItemStack>();
            for (Object element : (Iterable<?>) value) {
                if (!(element instanceof ItemStack)) {
                    return null;
                }
                result.add((ItemStack) element);
            }
            return result;
        }
        return null;
    }

    private static Object[] toObjectArray(Object value) {
        if (value instanceof Object[]) {
            return (Object[]) value;
        }
        if (value instanceof List) {
            return ((List<?>) value).toArray();
        }
        return null;
    }

    private static int optionalInt(Object target, String method) {
        Object value;
        try {
            value = invokePublicMethod(target, method);
        } catch (RuntimeException e) {
            return -1;
        }
        return value instanceof Number ? ((Number) value).intValue() : -1;
    }

    private static Object invoke(Object target, String method) {
        try {
            Method found = findMethod(target.getClass(), method);
            if (found == null) {
                throw new IllegalArgumentException("missing method " + method);
            }
            found.setAccessible(true);
            return found.invoke(target);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object invokePublicMethod(Object target, String method) {
        Method found;
        try {
            found = target.getClass()
                .getMethod(method);
        } catch (NoSuchMethodException e) {
            throw new IllegalArgumentException("missing public method " + method);
        }
        try {
            found.setAccessible(true);
            return found.invoke(target);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Method findMethod(Class<?> type, String name) {
        try {
            return type.getMethod(name);
        } catch (NoSuchMethodException e) {
            // fall through to a public method declared on a known interface
        }
        for (Class<?> iface : type.getInterfaces()) {
            try {
                return iface.getMethod(name);
            } catch (NoSuchMethodException e) {
                // keep looking
            }
        }
        return null;
    }

    private static Object readField(Object target, String name) {
        Field field = findField(target.getClass(), name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }
}
