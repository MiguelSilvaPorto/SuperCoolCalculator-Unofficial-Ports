package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.registry.GameRegistry;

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
    static final String AE_FACADE = "appeng.recipes.game.FacadeRecipe";
    static final String SHAPELESS_UNIVERSAL = "com.dreammaster.recipes.ShapelessUniversalRecipe";
    static final String SHULKER_NBT = "com.dreammaster.scripts.ScriptEFR$ShulkerNBTRecipe";
    static final String BLOOD_SHAPED = "WayofTime.alchemicalWizardry.api.items.ShapedBloodOrbRecipe";
    static final String BLOOD_SHAPELESS = "WayofTime.alchemicalWizardry.api.items.ShapelessBloodOrbRecipe";
    static final String LOGISTICS_RESET = "logisticspipes.recipes.ShapelessResetRecipe";

    private static final Container DUMMY_CONTAINER = new Container() {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }
    };

    private OptionalRecipeKinds() {}

    static boolean isOptional(String className) {
        return AE_SHAPED.equals(className) || AE_SHAPELESS.equals(className)
            || AE_FACADE.equals(className)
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
        List<RawRecipe> all = captureAll(recipe, className, output, names, ores);
        return all.isEmpty() ? null : all.get(0);
    }

    /**
     * Captures every synthetic recipe a dynamic optional recipe stands for. Static optional recipes
     * return zero or one entry; AE2's facade recipe returns one 3x3 cross rule for every block item
     * that can be turned into a facade.
     */
    static List<RawRecipe> captureAll(IRecipe recipe, String className, StackData output, ItemNames names,
        CapturedOres ores) {
        try {
            if (AE_FACADE.equals(className)) {
                return captureFacade(recipe, className, names);
            }
            RawRecipe single = captureSingle(recipe, className, output, names, ores);
            if (single == null) {
                return Collections.emptyList();
            }
            return Collections.singletonList(single);
        } catch (Throwable e) {
            // Unreadable optional recipe: leave it out. The caller records it as unsupported.
            return Collections.emptyList();
        }
    }

    private static RawRecipe captureSingle(IRecipe recipe, String className, StackData output, ItemNames names,
        CapturedOres ores) {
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

    private static List<RawRecipe> captureFacade(IRecipe recipe, String className, ItemNames names) {
        if (findField(recipe.getClass(), "anchor") == null || findField(recipe.getClass(), "maybeFacade") == null) {
            return Collections.emptyList();
        }
        Object anchorDefinition = readField(recipe, "anchor");
        Object facadeDefinition = readField(recipe, "maybeFacade");
        ItemStack anchor = findAnchorStack(anchorDefinition, names);
        if (anchor == null) {
            return Collections.emptyList();
        }
        StackData anchorData = StackData.capture(anchor, names);
        if (anchorData == null) {
            return Collections.emptyList();
        }
        Map<StackData, ItemStack> candidates = new LinkedHashMap<StackData, ItemStack>();
        addFacadeRegistryCandidates(candidates, names);
        List<RawRecipe> recipes = new ArrayList<RawRecipe>();
        probeFacadeCandidates(recipe, className, anchor, anchorData, candidates, names, recipes);
        if (recipes.isEmpty()) {
            Map<StackData, ItemStack> reverse = new LinkedHashMap<StackData, ItemStack>();
            addFacadeReverseCandidates(reverse, facadeDefinition, names);
            for (ItemStack candidate : reverse.values()) {
                RawRecipe raw = probeFacade(recipe, className, anchor, anchorData, candidate, names);
                if (raw != null) {
                    recipes.add(raw);
                    break;
                }
            }
        }
        if (recipes.isEmpty()) {
            Map<StackData, ItemStack> fields = new LinkedHashMap<StackData, ItemStack>();
            collectFieldCandidates(recipe, fields, names, 0, new IdentityHashMap<Object, Boolean>());
            for (ItemStack candidate : fields.values()) {
                RawRecipe raw = probeFacade(recipe, className, anchor, anchorData, candidate, names);
                if (raw != null) {
                    recipes.add(raw);
                    break;
                }
            }
        }
        return recipes;
    }

    private static void probeFacadeCandidates(IRecipe recipe, String className, ItemStack anchor, StackData anchorData,
        Map<StackData, ItemStack> candidates, ItemNames names, List<RawRecipe> recipes) {
        for (ItemStack candidate : candidates.values()) {
            RawRecipe raw = probeFacade(recipe, className, anchor, anchorData, candidate, names);
            if (raw != null) {
                recipes.add(raw);
            }
        }
    }

    private static RawRecipe probeFacade(IRecipe recipe, String className, ItemStack anchor, StackData anchorData,
        ItemStack center, ItemNames names) {
        StackData centerData = StackData.capture(center, names);
        if (centerData == null || !centerData.isValid()) {
            return null;
        }
        InventoryCrafting probe = new InventoryCrafting(DUMMY_CONTAINER, 3, 3);
        ItemStack anchorStack = anchor.copy();
        anchorStack.stackSize = 1;
        ItemStack centerStack = center.copy();
        centerStack.stackSize = 1;
        probe.setInventorySlotContents(1, anchorStack);
        probe.setInventorySlotContents(3, anchorStack.copy());
        probe.setInventorySlotContents(4, centerStack);
        probe.setInventorySlotContents(5, anchorStack.copy());
        probe.setInventorySlotContents(7, anchorStack.copy());
        ItemStack result;
        try {
            if (!recipe.matches(probe, null)) {
                return null;
            }
            result = recipe.getCraftingResult(probe);
        } catch (Throwable e) {
            return null;
        }
        if (!ToolLogic.isValid(result)) {
            return null;
        }
        StackData outputData = StackData.capture(result, names);
        if (outputData == null || !outputData.isValid()) {
            return null;
        }
        List<RawInput> inputs = Arrays.asList(
            RawInput.NULL,
            RawInput.stack(anchorData),
            RawInput.NULL,
            RawInput.stack(anchorData),
            RawInput.stack(centerData),
            RawInput.stack(anchorData),
            RawInput.NULL,
            RawInput.stack(anchorData),
            RawInput.NULL);
        return new RawRecipe(
            recipe,
            RawRecipe.Kind.SHAPED_ORE,
            3,
            3,
            inputs,
            outputData,
            className,
            Collections.<String>emptyList());
    }

    private static void addFacadeRegistryCandidates(Map<StackData, ItemStack> candidates, ItemNames names) {
        try {
            for (Object value : Item.itemRegistry) {
                if (!(value instanceof Item)) {
                    continue;
                }
                Item item = (Item) value;
                addCandidate(candidates, new ItemStack(item, 1, 0), names);
                Block block;
                try {
                    block = Block.getBlockFromItem(item);
                } catch (Throwable ignored) {
                    block = null;
                }
                if (block != null && item.getHasSubtypes()) {
                    // Block items with metadata variants report getHasSubtypes() true in 1.7.10
                    // (ItemBlockWithMetadata, ItemCloth, ItemColored, ItemLeaves, ItemSlab).
                    for (int meta = 1; meta < 16; meta++) {
                        addCandidate(candidates, new ItemStack(item, 1, meta), names);
                    }
                }
            }
        } catch (Throwable ignored) {
            // Registry may not be ready outside a game launch; reverse facade scan is the fallback.
        }
        try {
            for (Object value : Block.blockRegistry) {
                if (!(value instanceof Block)) {
                    continue;
                }
                Item item = Item.getItemFromBlock((Block) value);
                if (item != null) {
                    addCandidate(candidates, new ItemStack(item, 1, 0), names);
                }
            }
        } catch (Throwable ignored) {
            // As above.
        }
    }

    private static void addFacadeReverseCandidates(Map<StackData, ItemStack> candidates, Object facadeDefinition,
        ItemNames names) {
        for (Item facadeItem : extractItems(facadeDefinition)) {
            Object facades;
            try {
                Method method = findMethod(facadeItem.getClass(), "getFacades");
                if (method == null) {
                    continue;
                }
                method.setAccessible(true);
                facades = method.invoke(facadeItem);
            } catch (Throwable ignored) {
                continue;
            }
            List<ItemStack> stacks = toStacks(facades);
            if (stacks == null) {
                continue;
            }
            for (ItemStack facade : stacks) {
                ItemStack center = centerForFacade(facade);
                if (center != null) {
                    addCandidate(candidates, center, names);
                }
            }
        }
    }

    private static ItemStack centerForFacade(ItemStack facade) {
        if (facade == null || facade.stackTagCompound == null) {
            return null;
        }
        NBTTagCompound tag = facade.stackTagCompound;
        int meta = 0;
        if (tag.hasKey("x")) {
            int[] x = tag.getIntArray("x");
            if (x != null && x.length == 2) {
                meta = x[1];
                Block block = Block.getBlockById(x[0]);
                if (block != null) {
                    Item item = Item.getItemFromBlock(block);
                    if (item != null) {
                        return new ItemStack(item, 1, meta);
                    }
                }
            }
        }
        if (tag.hasKey("modid") && tag.hasKey("itemname")) {
            Block block = GameRegistry.findBlock(tag.getString("modid"), tag.getString("itemname"));
            if (block != null) {
                Item item = Item.getItemFromBlock(block);
                if (item != null) {
                    return new ItemStack(item, 1, meta);
                }
            }
        }
        return null;
    }

    private static void addCandidate(Map<StackData, ItemStack> candidates, ItemStack stack, ItemNames names) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        StackData data = StackData.capture(copy, names);
        if (data == null || !data.isValid() || candidates.containsKey(data)) {
            return;
        }
        candidates.put(data, copy);
    }

    private static ItemStack findAnchorStack(Object anchor, ItemNames names) {
        if (anchor == null) {
            return null;
        }
        if (anchor instanceof ItemStack) {
            return copyOne((ItemStack) anchor);
        }
        if (anchor instanceof Item) {
            return new ItemStack((Item) anchor, 1, 0);
        }
        for (String methodName : new String[] { "getStack", "getStacks", "getItemStackSet" }) {
            Method method = findMethod(anchor.getClass(), methodName);
            if (method == null) {
                continue;
            }
            try {
                method.setAccessible(true);
                List<ItemStack> stacks = extractStacks(method.invoke(anchor));
                for (ItemStack stack : stacks) {
                    if (anchorAccepts(anchor, stack)) {
                        return copyOne(stack);
                    }
                }
            } catch (Throwable ignored) {
                // Try the next accessor.
            }
        }
        Method maybeStack = findMethodWithParams(anchor.getClass(), "maybeStack", int.class);
        if (maybeStack != null) {
            try {
                maybeStack.setAccessible(true);
                for (ItemStack stack : extractStacks(maybeStack.invoke(anchor, Integer.valueOf(1)))) {
                    if (anchorAccepts(anchor, stack)) {
                        return copyOne(stack);
                    }
                }
            } catch (Throwable ignored) {
                // Try other accessors.
            }
        }
        for (String methodName : new String[] { "maybeStack", "maybeItem" }) {
            Method method = findMethod(anchor.getClass(), methodName);
            if (method == null) {
                continue;
            }
            try {
                method.setAccessible(true);
                for (ItemStack stack : extractStacks(method.invoke(anchor))) {
                    if (anchorAccepts(anchor, stack)) {
                        return copyOne(stack);
                    }
                }
            } catch (Throwable ignored) {
                // Try the next accessor.
            }
        }
        Map<StackData, ItemStack> fieldStacks = new LinkedHashMap<StackData, ItemStack>();
        collectFieldCandidates(anchor, fieldStacks, names, 0, new IdentityHashMap<Object, Boolean>());
        for (ItemStack stack : fieldStacks.values()) {
            if (anchorAccepts(anchor, stack)) {
                return copyOne(stack);
            }
        }
        try {
            for (Object value : Item.itemRegistry) {
                if (!(value instanceof Item)) {
                    continue;
                }
                Item item = (Item) value;
                for (int meta = 0; meta < 16; meta++) {
                    ItemStack stack = new ItemStack(item, 1, meta);
                    if (anchorAccepts(anchor, stack)) {
                        return stack;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Registry may be unavailable in a unit test.
        }
        return null;
    }

    private static boolean anchorAccepts(Object anchor, ItemStack stack) {
        Method method = findMethodWithParams(anchor.getClass(), "isSameAs", ItemStack.class);
        if (method == null) {
            return true;
        }
        try {
            method.setAccessible(true);
            Object answer = method.invoke(anchor, stack);
            return Boolean.TRUE.equals(answer);
        } catch (Throwable e) {
            return false;
        }
    }

    private static ItemStack copyOne(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    private static List<Item> extractItems(Object value) {
        List<Item> items = new ArrayList<Item>();
        for (ItemStack stack : extractStacks(value)) {
            if (stack.getItem() != null) {
                items.add(stack.getItem());
            }
        }
        return items;
    }

    private static List<ItemStack> extractStacks(Object value) {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        collectStacks(value, stacks, 0, new IdentityHashMap<Object, Boolean>());
        return stacks;
    }

    private static void collectStacks(Object value, List<ItemStack> stacks, int depth, Map<Object, Boolean> seen) {
        if (value == null || depth > 3 || seen.put(value, Boolean.TRUE) != null) {
            return;
        }
        if (value instanceof ItemStack) {
            if (((ItemStack) value).getItem() != null) {
                stacks.add((ItemStack) value);
            }
            return;
        }
        if (value instanceof Item) {
            stacks.add(new ItemStack((Item) value, 1, 0));
            return;
        }
        if (value instanceof Object[]) {
            for (Object element : (Object[]) value) {
                collectStacks(element, stacks, depth + 1, seen);
            }
            return;
        }
        if (value instanceof Iterable) {
            for (Object element : (Iterable<?>) value) {
                collectStacks(element, stacks, depth + 1, seen);
            }
            return;
        }
        Class<?> type = value.getClass();
        String typeName = type.getName();
        boolean optionalLike = typeName.contains("Optional") || findMethod(type, "asSet") != null
            || findMethod(type, "isPresent") != null;
        if (optionalLike) {
            try {
                if (findMethod(type, "isPresent") != null) {
                    Method present = findMethod(type, "isPresent");
                    present.setAccessible(true);
                    if (!Boolean.TRUE.equals(present.invoke(value))) {
                        return;
                    }
                }
                Method asSet = findMethod(type, "asSet");
                if (asSet != null) {
                    asSet.setAccessible(true);
                    collectStacks(asSet.invoke(value), stacks, depth + 1, seen);
                    return;
                }
                Method orNull = findMethod(type, "orNull");
                if (orNull != null) {
                    orNull.setAccessible(true);
                    collectStacks(orNull.invoke(value), stacks, depth + 1, seen);
                    return;
                }
                Method get = findMethod(type, "get");
                if (get != null) {
                    get.setAccessible(true);
                    collectStacks(get.invoke(value), stacks, depth + 1, seen);
                }
            } catch (Throwable ignored) {
                // Not a readable optional.
            }
        }
    }

    private static void collectFieldCandidates(Object target, Map<StackData, ItemStack> candidates, ItemNames names,
        int depth, Map<Object, Boolean> seen) {
        if (target == null || depth > 2 || seen.put(target, Boolean.TRUE) != null) {
            return;
        }
        Class<?> type = target.getClass();
        if (type.getName()
            .startsWith("java.")
            || type.getName()
                .startsWith("net.minecraft.")
            || type.isPrimitive()
            || type == String.class) {
            return;
        }
        if (target instanceof ItemStack || target instanceof Item) {
            for (ItemStack stack : extractStacks(target)) {
                addCandidate(candidates, stack, names);
            }
            return;
        }
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                    continue;
                }
                String name = field.getName();
                if (depth == 0 && ("anchor".equals(name) || "maybeFacade".equals(name))) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(target);
                    for (ItemStack stack : extractStacks(value)) {
                        addCandidate(candidates, stack, names);
                    }
                    if (value != null) {
                        Class<?> valueType = value.getClass();
                        String valueName = valueType.getName();
                        if (!valueName.startsWith("java.") && !valueName.startsWith("net.minecraft.")
                            && !(value instanceof Item)
                            && !(value instanceof ItemStack)) {
                            collectFieldCandidates(value, candidates, names, depth + 1, seen);
                        }
                    }
                } catch (Throwable ignored) {
                    // Unreadable field.
                }
            }
        }
    }

    private static Method findMethodWithParams(Class<?> type, String name, Class<?>... params) {
        try {
            return type.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            for (Class<?> iface : type.getInterfaces()) {
                try {
                    return iface.getMethod(name, params);
                } catch (NoSuchMethodException ignored) {
                    // keep looking
                }
            }
            return null;
        }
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
