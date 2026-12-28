/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reads every GregTech recipe map through RecipeMap.ALL_RECIPE_MAPS into the compact
 * {@link MachineRecipe} model. Uses cached reflection so GregTech stays optional at runtime
 * and every refusal is counted instead of silently dropping a recipe.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Reflection reader of GregTech {@code GTRecipe} objects into compact models and exact stats. */
public final class GregTechRecipeReader {

    private static final class Access {

        final Field inputs;
        final Field outputs;
        final Field fluidInputs;
        final Field fluidOutputs;
        final Field altFluidInputs;
        final Field oreDictAlt;
        final Field inputChances;
        final Field outputChances;
        final Field fluidInputChances;
        final Field fluidOutputChances;
        final Field specialValue;
        final Field enabled;
        final Field hidden;
        final Field fakeRecipe;
        final Field duration;
        final Field euT;

        Access(Class<?> type) {
            inputs = field(type, "mInputs");
            outputs = field(type, "mOutputs");
            fluidInputs = field(type, "mFluidInputs");
            fluidOutputs = field(type, "mFluidOutputs");
            altFluidInputs = field(type, "mAltFluidInputs");
            oreDictAlt = field(type, "mOreDictAlt");
            inputChances = field(type, "mInputChances");
            outputChances = field(type, "mOutputChances");
            fluidInputChances = field(type, "mFluidInputChances");
            fluidOutputChances = field(type, "mFluidOutputChances");
            specialValue = field(type, "mSpecialValue");
            enabled = field(type, "mEnabled");
            hidden = field(type, "mHidden");
            fakeRecipe = field(type, "mFakeRecipe");
            duration = field(type, "mDuration");
            euT = field(type, "mEUt");
        }
    }

    private static final Map<Class<?>, Access> ACCESS = new ConcurrentHashMap<Class<?>, Access>();
    private static final ConcurrentHashMap<ItemKey, ItemKey> ITEM_KEYS = new ConcurrentHashMap<ItemKey, ItemKey>();
    private static final ConcurrentHashMap<FluidKey, FluidKey> FLUID_KEYS = new ConcurrentHashMap<FluidKey, FluidKey>();

    private GregTechRecipeReader() {}

    /** Reads one RecipeMap object (any object with getAllRecipes and unlocalizedName). */
    public static MachineRecipeReadResult readMap(Object map) {
        String mapName = "map";
        String machineType = "";
        if (map != null) {
            Object name = field(map.getClass(), "unlocalizedName") == null ? null
                : get(field(map.getClass(), "unlocalizedName"), map);
            if (name == null) {
                Object method = invoke(map, "getUnlocalizedName");
                name = method;
            }
            if (name != null) {
                mapName = String.valueOf(name);
            }
            machineType = GregTechRecipes.machineType(map);
        }
        if (machineType == null || machineType.isEmpty()) {
            machineType = "gregtech:" + mapName;
        }
        Collection<?> recipes = null;
        if (map != null) {
            try {
                Object all = invoke(map, "getAllRecipes");
                if (all instanceof Collection) {
                    recipes = (Collection<?>) all;
                }
            } catch (Throwable ignored) {
                recipes = null;
            }
        }
        return readRecipes(recipes, machineType, mapName);
    }

    /** Adds every item, without its NBT, that a recipe of this map gives; does not read anything else. */
    static void addOutputs(Object map, Set<ItemKey> into) {
        Object all = map == null ? null : invoke(map, "getAllRecipes");
        if (!(all instanceof Collection)) {
            return;
        }
        for (Object recipe : (Collection<?>) all) {
            Object outputs = recipe == null ? null : get(access(recipe.getClass()).outputs, recipe);
            if (!(outputs instanceof ItemStack[])) {
                continue;
            }
            for (ItemStack output : (ItemStack[]) outputs) {
                if (output != null && output.getItem() != null) {
                    into.add(ItemKey.of(new ItemStack(output.getItem(), 1, output.getItemDamage())));
                }
            }
        }
    }

    /** Reads a raw collection of GTRecipe objects; public for tests and scale benchmarks. */
    public static MachineRecipeReadResult readRecipes(Collection<?> recipes, String machineType, String mapName) {
        String type = machineType == null || machineType.isEmpty() ? "gregtech:unknown" : machineType;
        String source = mapName == null || mapName.isEmpty() ? type : mapName;
        MachineRecipeStats.Builder stats = new MachineRecipeStats.Builder(type);
        List<MachineRecipe> models = new ArrayList<MachineRecipe>();
        int ordinal = 0;
        if (recipes != null) {
            for (Object recipe : recipes) {
                int current = ordinal++;
                if (recipe == null) {
                    stats.refused(MachineRecipeStats.Refusal.MALFORMED);
                    continue;
                }
                try {
                    MachineRecipe model = readOne(recipe, type, source, current, stats);
                    if (model != null) {
                        models.add(model);
                    }
                } catch (Throwable ignored) {
                    stats.refused(MachineRecipeStats.Refusal.MALFORMED);
                }
            }
        }
        String lower = (type + " " + source).toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("assemblyline") || lower.contains("assembly_line")) {
            int assembly = assemblyLineCount();
            if (assembly > 0) {
                stats.assemblyLine(assembly, 0);
            }
        }
        return new MachineRecipeReadResult(models, stats.build());
    }

    /** Number of real GT assembly line recipes; read only with the assembly line list. */
    static int assemblyLineCount() {
        try {
            Class<?> type = Class.forName("gregtech.api.util.GTRecipe$RecipeAssemblyLine");
            Field field = type.getField("sAssemblylineRecipes");
            Object value = field.get(null);
            if (value instanceof Collection) {
                return ((Collection<?>) value).size();
            }
        } catch (Throwable ignored) {
            // GregTech absent or assembly line list unavailable
        }
        return 0;
    }

    /** Drops the interning pools (catalog clear, tests). */
    public static void clearCaches() {
        ITEM_KEYS.clear();
        FLUID_KEYS.clear();
        ACCESS.clear();
    }

    private static MachineRecipe readOne(Object recipe, String machineType, String mapName, int ordinal,
        MachineRecipeStats.Builder stats) {
        Access access = access(recipe.getClass());
        if (bool(access.fakeRecipe, recipe, false)) {
            stats.refused(MachineRecipeStats.Refusal.FAKE);
            return null;
        }
        if (!bool(access.enabled, recipe, true)) {
            stats.refused(MachineRecipeStats.Refusal.DISABLED);
            return null;
        }
        boolean hidden = bool(access.hidden, recipe, false);

        boolean inputChanceProblem = false;
        boolean fluidAmountProblem = false;
        boolean alternativeUsed = false;

        List<MachineRecipe.ItemInput> itemInputs = new ArrayList<MachineRecipe.ItemInput>();
        int consumedItemSlots = 0;
        Object rawInputs = get(access.inputs, recipe);
        if (rawInputs != null && !rawInputs.getClass()
            .isArray()) {
            throw new IllegalArgumentException("mInputs is not an array");
        }
        Object rawAlts = get(access.oreDictAlt, recipe);
        if (rawAlts != null && !rawAlts.getClass()
            .isArray()) {
            rawAlts = null;
        }
        List<ItemKey> toolSeen = new ArrayList<ItemKey>();
        if (rawInputs != null) {
            int length = Array.getLength(rawInputs);
            for (int i = 0; i < length; i++) {
                Object value = Array.get(rawInputs, i);
                ItemStack representative = value instanceof ItemStack ? (ItemStack) value : null;
                ItemStack[] alternatives = itemAlternatives(rawAlts, i);
                if (representative == null && (alternatives == null || alternatives.length == 0)) {
                    continue;
                }
                int chance = chanceOf(get(access.inputChances, recipe), i);
                if (chance < 10000) {
                    inputChanceProblem = true;
                }
                boolean tool = representative != null ? GregTechRecipes.isToolStack(representative)
                    : firstStack(alternatives) != null && GregTechRecipes.isToolStack(firstStack(alternatives));
                Map<String, ItemChoice> choices = new LinkedHashMap<String, ItemChoice>();
                if (alternatives != null) {
                    for (ItemStack alternative : alternatives) {
                        addItemChoice(choices, alternative, tool);
                    }
                }
                addItemChoice(choices, representative, tool);
                if (choices.isEmpty()) {
                    continue;
                }
                if (tool && choices.size() > 1) {
                    // Tool slots must not multiply a recipe into many copies; the first valid tool is enough
                    // because GT tool inputs (shapes, moulds, circuits) are not ore-dictionary alternatives.
                    ItemChoice first = choices.values()
                        .iterator()
                        .next();
                    choices = new LinkedHashMap<String, ItemChoice>();
                    choices.put("first", first);
                }
                ItemKey[] choiceItems = new ItemKey[choices.size()];
                int[] choiceCounts = new int[choices.size()];
                int choiceIndex = 0;
                for (ItemChoice choice : choices.values()) {
                    choiceItems[choiceIndex] = choice.key;
                    choiceCounts[choiceIndex] = choice.count;
                    choiceIndex++;
                }
                MachineRecipe.ItemInput input = new MachineRecipe.ItemInput(choiceItems, choiceCounts, tool, -1);
                if (tool) {
                    boolean duplicate = false;
                    for (ItemKey seen : toolSeen) {
                        if (seen.equals(input.item(0))) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (duplicate) {
                        continue;
                    }
                    toolSeen.add(input.item(0));
                }
                itemInputs.add(input);
                if (!tool) {
                    consumedItemSlots++;
                }
                if (input.choiceCount() > 1) {
                    alternativeUsed = true;
                }
            }
        }

        List<MachineRecipe.FluidInput> fluidInputs = new ArrayList<MachineRecipe.FluidInput>();
        int consumedFluidSlots = 0;
        Object rawFluidInputs = get(access.fluidInputs, recipe);
        if (rawFluidInputs != null && !rawFluidInputs.getClass()
            .isArray()) {
            throw new IllegalArgumentException("mFluidInputs is not an array");
        }
        Object rawFluidAlts = get(access.altFluidInputs, recipe);
        if (rawFluidAlts != null && !rawFluidAlts.getClass()
            .isArray()) {
            rawFluidAlts = null;
        }
        if (rawFluidInputs != null) {
            int length = Array.getLength(rawFluidInputs);
            for (int i = 0; i < length; i++) {
                Object value = Array.get(rawFluidInputs, i);
                FluidStack representative = value instanceof FluidStack ? (FluidStack) value : null;
                FluidStack[] alternatives = fluidAlternatives(rawFluidAlts, i);
                if (!validFluid(representative) && (alternatives == null || alternatives.length == 0)) {
                    continue;
                }
                int chance = chanceOf(get(access.fluidInputChances, recipe), i);
                if (chance < 10000) {
                    inputChanceProblem = true;
                }
                Map<String, FluidChoice> choices = new LinkedHashMap<String, FluidChoice>();
                if (alternatives != null) {
                    for (FluidStack alternative : alternatives) {
                        if (!validFluid(alternative)) {
                            continue;
                        }
                        if (alternative.amount > RecipeFluid.MAX_AMOUNT) {
                            fluidAmountProblem = true;
                            continue;
                        }
                        addFluidChoice(choices, alternative);
                    }
                }
                if (validFluid(representative)) {
                    if (representative.amount > RecipeFluid.MAX_AMOUNT) {
                        fluidAmountProblem = true;
                    } else {
                        addFluidChoice(choices, representative);
                    }
                }
                if (choices.isEmpty()) {
                    continue;
                }
                List<FluidKey> keys = new ArrayList<FluidKey>(choices.size());
                int[] amounts = new int[choices.size()];
                int index = 0;
                for (FluidChoice choice : choices.values()) {
                    keys.add(choice.key);
                    amounts[index++] = choice.amount;
                }
                MachineRecipe.FluidInput input = new MachineRecipe.FluidInput(
                    keys.toArray(new FluidKey[0]),
                    amounts,
                    -1);
                fluidInputs.add(input);
                consumedFluidSlots++;
                if (input.choiceCount() > 1) {
                    alternativeUsed = true;
                }
            }
        }

        List<MachineRecipe.ItemOutput> itemOutputs = new ArrayList<MachineRecipe.ItemOutput>();
        int guaranteedItemSlots = 0;
        Object rawOutputs = get(access.outputs, recipe);
        if (rawOutputs != null && !rawOutputs.getClass()
            .isArray()) {
            throw new IllegalArgumentException("mOutputs is not an array");
        }
        if (rawOutputs != null) {
            int length = Array.getLength(rawOutputs);
            for (int i = 0; i < length; i++) {
                Object value = Array.get(rawOutputs, i);
                if (!(value instanceof ItemStack)) {
                    continue;
                }
                ItemStack stack = (ItemStack) value;
                if (stack.getItem() == null || stack.stackSize <= 0) {
                    continue;
                }
                int chance = chanceOf(get(access.outputChances, recipe), i);
                if (chance <= 0) {
                    continue;
                }
                int boundedChance = Math.min(10000, chance);
                ItemKey key = itemKey(stack);
                if (key == null) {
                    continue;
                }
                itemOutputs.add(new MachineRecipe.ItemOutput(key, stack.stackSize, boundedChance));
                if (boundedChance >= 10000) {
                    guaranteedItemSlots++;
                }
            }
        }

        List<MachineRecipe.FluidOutput> fluidOutputs = new ArrayList<MachineRecipe.FluidOutput>();
        Object rawFluidOutputs = get(access.fluidOutputs, recipe);
        if (rawFluidOutputs != null && !rawFluidOutputs.getClass()
            .isArray()) {
            throw new IllegalArgumentException("mFluidOutputs is not an array");
        }
        if (rawFluidOutputs != null) {
            int length = Array.getLength(rawFluidOutputs);
            for (int i = 0; i < length; i++) {
                Object value = Array.get(rawFluidOutputs, i);
                if (!(value instanceof FluidStack)) {
                    continue;
                }
                FluidStack stack = (FluidStack) value;
                if (stack.getFluid() == null || stack.amount <= 0) {
                    continue;
                }
                int chance = chanceOf(get(access.fluidOutputChances, recipe), i);
                if (chance <= 0) {
                    continue;
                }
                int boundedChance = Math.min(10000, chance);
                if (stack.amount > RecipeFluid.MAX_AMOUNT) {
                    fluidAmountProblem = true;
                    continue;
                }
                FluidKey key = FluidKey.of(stack);
                if (key == null) {
                    continue;
                }
                fluidOutputs.add(new MachineRecipe.FluidOutput(internFluid(key), stack.amount, boundedChance));
            }
        }

        int special = intValue(access.specialValue, recipe, 0);
        boolean specialProblem = special == -100 || special == -200 || special == -300;
        if (specialProblem) {
            if (hidden) {
                stats.addHidden();
            }
            stats.refused(MachineRecipeStats.Refusal.SPECIAL_REQUIREMENT);
            return null;
        }
        if (inputChanceProblem) {
            if (hidden) {
                stats.addHidden();
            }
            stats.refused(MachineRecipeStats.Refusal.INPUT_CHANCE);
            return null;
        }
        if (fluidAmountProblem) {
            if (hidden) {
                stats.addHidden();
            }
            stats.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT);
            return null;
        }
        if (consumedItemSlots == 0 && consumedFluidSlots == 0) {
            if (hidden) {
                stats.addHidden();
            }
            stats.refused(MachineRecipeStats.Refusal.NO_INPUT);
            return null;
        }
        if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) {
            if (hidden) {
                stats.addHidden();
            }
            stats.refused(MachineRecipeStats.Refusal.NO_OUTPUT);
            return null;
        }
        boolean hasAnyChanceOutput = false;
        for (MachineRecipe.ItemOutput output : itemOutputs) {
            if (!output.guaranteed()) {
                hasAnyChanceOutput = true;
                break;
            }
        }
        if (!hasAnyChanceOutput) {
            for (MachineRecipe.FluidOutput output : fluidOutputs) {
                if (!output.guaranteed()) {
                    hasAnyChanceOutput = true;
                    break;
                }
            }
        }
        MachineRecipe model = new MachineRecipe(
            machineType,
            mapName,
            ordinal,
            itemInputs.toArray(new MachineRecipe.ItemInput[0]),
            fluidInputs.toArray(new MachineRecipe.FluidInput[0]),
            itemOutputs.toArray(new MachineRecipe.ItemOutput[0]),
            fluidOutputs.toArray(new MachineRecipe.FluidOutput[0]),
            hidden,
            intValue(access.duration, recipe, 0),
            intValue(access.euT, recipe, 0),
            special,
            intern(GregTechRecipes.specialItem(recipe)));
        if (model.hasAlternatives() && model.variantCount() > MachineRecipeViews.MAX_VARIANTS) {
            if (hidden) {
                stats.addHidden();
            }
            stats.refused(MachineRecipeStats.Refusal.ALTERNATIVE_LIMIT);
            return null;
        }
        if (guaranteedItemSlots > 0) {
            // Every distinct guaranteed output item is one target; repeated same-key stacks
            // are aggregated by the view builder.
            int targets = model.guaranteedItemOutputs()
                .size();
            stats.acceptedItem(
                targets,
                guaranteedItemSlots > 1,
                alternativeUsed,
                !fluidOutputs.isEmpty(),
                hasAnyChanceOutput,
                hidden);
        } else if (!fluidOutputs.isEmpty()) {
            stats.acceptedFluidOnly(!model.hasGuaranteedFluidOutput(), alternativeUsed, hasAnyChanceOutput, hidden);
        } else {
            stats.acceptedChanceOnly(alternativeUsed, hidden);
        }
        return model;
    }

    private static void addItemChoice(Map<String, ItemChoice> choices, ItemStack stack, boolean tool) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        int count = tool ? 1 : stack.stackSize;
        if (count <= 0) {
            return;
        }
        ItemKey key = itemKey(stack);
        if (key == null) {
            return;
        }
        String identity = key.hashCode() + ":" + key.getDamage() + ":" + count + ":" + key;
        if (!choices.containsKey(identity)) {
            choices.put(identity, new ItemChoice(key, count));
        }
    }

    private static void addFluidChoice(Map<String, FluidChoice> choices, FluidStack stack) {
        FluidKey key = FluidKey.of(stack);
        if (key == null) {
            return;
        }
        key = internFluid(key);
        String identity = key.hashCode() + ":" + stack.amount + ":" + key;
        if (!choices.containsKey(identity)) {
            choices.put(identity, new FluidChoice(key, stack.amount));
        }
    }

    private static final class ItemChoice {

        final ItemKey key;
        final int count;

        ItemChoice(ItemKey key, int count) {
            this.key = key;
            this.count = count;
        }
    }

    private static final class FluidChoice {

        final FluidKey key;
        final int amount;

        FluidChoice(FluidKey key, int amount) {
            this.key = key;
            this.amount = amount;
        }
    }

    private static ItemStack firstStack(ItemStack[] stacks) {
        if (stacks != null) {
            for (ItemStack stack : stacks) {
                if (stack != null && stack.getItem() != null) {
                    return stack;
                }
            }
        }
        return null;
    }

    private static ItemStack[] itemAlternatives(Object rawAlts, int index) {
        if (rawAlts == null || index < 0 || index >= Array.getLength(rawAlts)) {
            return null;
        }
        Object value = Array.get(rawAlts, index);
        if (value instanceof ItemStack[]) {
            return (ItemStack[]) value;
        }
        if (value != null && value.getClass()
            .isArray()) {
            int length = Array.getLength(value);
            ItemStack[] result = new ItemStack[length];
            for (int i = 0; i < length; i++) {
                Object element = Array.get(value, i);
                if (element instanceof ItemStack) {
                    result[i] = (ItemStack) element;
                }
            }
            return result;
        }
        return null;
    }

    private static FluidStack[] fluidAlternatives(Object rawAlts, int index) {
        if (rawAlts == null || index < 0 || index >= Array.getLength(rawAlts)) {
            return null;
        }
        Object value = Array.get(rawAlts, index);
        if (value instanceof FluidStack[]) {
            return (FluidStack[]) value;
        }
        if (value != null && value.getClass()
            .isArray()) {
            int length = Array.getLength(value);
            FluidStack[] result = new FluidStack[length];
            for (int i = 0; i < length; i++) {
                Object element = Array.get(value, i);
                if (element instanceof FluidStack) {
                    result[i] = (FluidStack) element;
                }
            }
            return result;
        }
        return null;
    }

    private static boolean validFluid(FluidStack stack) {
        return stack != null && stack.getFluid() != null && stack.amount > 0;
    }

    private static int chanceOf(Object array, int index) {
        if (array == null || !array.getClass()
            .isArray() || index < 0 || index >= Array.getLength(array)) {
            return 10000;
        }
        Object value = Array.get(array, index);
        return value instanceof Number ? ((Number) value).intValue() : 10000;
    }

    private static ItemKey itemKey(ItemStack stack) {
        return intern(ItemKey.of(stack));
    }

    private static ItemKey intern(ItemKey key) {
        if (key == null) {
            return null;
        }
        ItemKey existing = ITEM_KEYS.putIfAbsent(key, key);
        return existing == null ? key : existing;
    }

    private static FluidKey internFluid(FluidKey key) {
        FluidKey existing = FLUID_KEYS.putIfAbsent(key, key);
        return existing == null ? key : existing;
    }

    private static Access access(Class<?> type) {
        Access existing = ACCESS.get(type);
        if (existing != null) {
            return existing;
        }
        Access created = new Access(type);
        Access previous = ACCESS.putIfAbsent(type, created);
        return previous == null ? created : previous;
    }

    private static Field field(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Object get(Field field, Object target) {
        if (field == null || target == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean bool(Field field, Object target, boolean fallback) {
        Object value = get(field, target);
        return value instanceof Boolean ? ((Boolean) value).booleanValue() : fallback;
    }

    private static int intValue(Field field, Object target, int fallback) {
        Object value = get(field, target);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    private static Object invoke(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass()
                .getMethod(name);
            if (method.getParameterTypes().length != 0) {
                return null;
            }
            method.setAccessible(true);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
