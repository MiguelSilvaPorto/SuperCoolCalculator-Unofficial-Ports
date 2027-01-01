/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GregTech single block recipes as taught recipes; shapes, moulds and programmed circuits are
 * tools (never consumed), chance outputs are not promised. Adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), calc/ViewerRecipeSource.java and docs/research/machine-crafting.md
 * (GT5U RecipeMap / GTRecipe). Uses reflection so GregTech stays optional at compile time.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Reads GregTech recipe maps into {@link TaughtRecipe} objects. */
public final class GregTechRecipes {

    private static volatile Method integratedCircuitCheck;
    private static volatile boolean integratedCircuitChecked;

    private GregTechRecipes() {}

    /** Stable machine type key shared by the recipe reader and the machine adapter. */
    public static String machineType(Object map) {
        if (map == null) {
            return "";
        }
        Object name = field(map, "unlocalizedName");
        if (name == null) {
            name = invoke(map, "getUnlocalizedName");
        }
        if (name == null) {
            return "";
        }
        String value = String.valueOf(name);
        return value.isEmpty() ? "" : "gregtech:" + value;
    }

    public static boolean isToolStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (stack.stackSize <= 0) {
            return true;
        }
        if (isIntegratedCircuit(stack)) {
            return true;
        }
        String name;
        try {
            name = stack.getItem()
                .getUnlocalizedName();
        } catch (Throwable ignored) {
            name = null;
        }
        if (name != null) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("shape") || lower.contains("mold")
                || lower.contains("mould")
                || lower.contains("cast")) {
                return true;
            }
        }
        String cls = stack.getItem()
            .getClass()
            .getSimpleName()
            .toLowerCase(Locale.ROOT);
        return cls.contains("shape") || cls.contains("mold") || cls.contains("mould");
    }

    static boolean isIntegratedCircuit(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (!integratedCircuitChecked) {
            synchronized (GregTechRecipes.class) {
                if (!integratedCircuitChecked) {
                    try {
                        Class<?> utility = Class.forName("gregtech.api.util.GTUtility");
                        Method method = utility.getMethod("isAnyIntegratedCircuit", ItemStack.class);
                        integratedCircuitCheck = method;
                    } catch (Throwable ignored) {
                        integratedCircuitCheck = null;
                    }
                    integratedCircuitChecked = true;
                }
            }
        }
        Method method = integratedCircuitCheck;
        if (method != null) {
            try {
                if (Boolean.TRUE.equals(method.invoke(null, stack))) {
                    return true;
                }
            } catch (Throwable ignored) {
                // fall through to the name check
            }
        }
        String name;
        try {
            name = stack.getItem()
                .getUnlocalizedName();
        } catch (Throwable ignored) {
            name = null;
        }
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("integrated_circuit") || lower.contains("programmed_circuit");
    }

    /**
     * True when GregTech's ghost circuit slot accepts this stack. The real slot tests
     * {@code instanceof ItemIntegratedCircuit}; the name fallback keeps the behaviour testable
     * outside a running game and for the old microtag circuits.
     */
    static boolean isGhostCircuitStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (isIntegratedCircuit(stack)) {
            return true;
        }
        return CircuitItem.TYPE != null && CircuitItem.TYPE.isInstance(stack.getItem());
    }

    /** The circuit item of GregTech, looked up once; GregTech is optional. */
    private static final class CircuitItem {

        static final Class<?> TYPE = find();

        private static Class<?> find() {
            try {
                return Class.forName("gregtech.common.items.ItemIntegratedCircuit");
            } catch (ClassNotFoundException | LinkageError e) {
                return null;
            }
        }
    }

    static boolean isGhostCircuitKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        return isGhostCircuitStack(key.toStack(1));
    }

    /**
     * True for a circuit item in a recipe: programmed/integrated circuits and, as far as the
     * item names tell, bio/breakthrough circuits. Non-integrated kinds still have to be supplied
     * as a real item because GregTech's ghost slot refuses them.
     */
    static boolean isCircuitStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (isGhostCircuitStack(stack)) {
            return true;
        }
        StringBuilder names = new StringBuilder();
        try {
            String registry = net.minecraft.item.Item.itemRegistry.getNameForObject(stack.getItem());
            if (registry != null) {
                names.append(registry)
                    .append(' ');
            }
        } catch (Throwable ignored) {
            // registry not available
        }
        try {
            String unlocalized = stack.getItem()
                .getUnlocalizedName();
            if (unlocalized != null) {
                names.append(unlocalized)
                    .append(' ');
            }
        } catch (Throwable ignored) {
            // item metadata unavailable
        }
        names.append(
            stack.getItem()
                .getClass()
                .getSimpleName());
        String lower = names.toString()
            .toLowerCase(Locale.ROOT);
        if (!lower.contains("circuit")) {
            return false;
        }
        return !(lower.contains("board") || lower.contains("wafer")
            || lower.contains("chip")
            || lower.contains("part")
            || lower.contains("component")
            || lower.contains("plate")
            || lower.contains("foil")
            || lower.contains("silicon")
            || lower.contains("shape")
            || lower.contains("mold")
            || lower.contains("mould")
            || lower.contains("cast"));
    }

    /** True for the visual recipe map used by both assembly line machines. */
    public static boolean isAssemblyLineMap(Object map) {
        if (map == null) {
            return false;
        }
        Object name = field(map, "unlocalizedName");
        return isAssemblyLineType(name == null ? null : String.valueOf(name));
    }

    /**
     * True for the map of the two machines that read {@code RecipeAssemblyLine}. The component and
     * circuit assembly lines have names alike, but ordinary recipe maps of their own.
     */
    public static boolean isAssemblyLineType(String machineType) {
        String suffix = "gt.recipe.fakeassemblylineprocess";
        if (machineType == null) {
            return false;
        }
        int offset = machineType.length() - suffix.length();
        return offset >= 0 && machineType.regionMatches(true, offset, suffix, 0, suffix.length());
    }

    /** All real assembly line recipes from GT's static list, with order and alternatives. */
    public static List<TaughtRecipe> assemblyLineRecipes(String machineType) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        try {
            Class<?> type = Class.forName("gregtech.api.util.GTRecipe$RecipeAssemblyLine");
            Field listField = type.getField("sAssemblylineRecipes");
            Object value = listField.get(null);
            if (!(value instanceof Collection)) {
                return result;
            }
            String typeKey = machineType == null || machineType.isEmpty() ? "gregtech:gt.recipe.fakeAssemblylineProcess"
                : machineType;
            for (Object recipe : (Collection<?>) value) {
                TaughtRecipe taught = convertAssemblyLine(recipe, typeKey, "assemblyline");
                if (taught != null) {
                    result.add(taught);
                }
            }
        } catch (Throwable ignored) {
            // GregTech is optional
        }
        return result;
    }

    /**
     * Converts a {@code GTRecipe.RecipeAssemblyLine}. Input order is the input bus order and is
     * never sorted or merged: slot i goes to input bus i. Alternatives come from {@code mOreDictAlt}.
     */
    public static TaughtRecipe convertAssemblyLine(Object recipe, String machineType, String mapName) {
        if (recipe == null) {
            return null;
        }
        try {
            Object outputValue = field(recipe, "mOutput");
            if (!(outputValue instanceof ItemStack)) {
                return null;
            }
            ItemStack output = (ItemStack) outputValue;
            if (output.getItem() == null || output.stackSize <= 0) {
                return null;
            }
            ItemKey outputKey = ItemKey.of(output);
            if (outputKey == null) {
                return null;
            }
            Object inputsValue = field(recipe, "mInputs");
            if (inputsValue == null || !inputsValue.getClass()
                .isArray()) {
                return null;
            }
            int inputCount = Array.getLength(inputsValue);
            Object altValue = field(recipe, "mOreDictAlt");
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>(inputCount);
            for (int i = 0; i < inputCount; i++) {
                Object inputValue = Array.get(inputsValue, i);
                List<ItemStack> choices = new ArrayList<ItemStack>();
                if (inputValue instanceof ItemStack) {
                    ItemStack stack = (ItemStack) inputValue;
                    if (stack.getItem() != null && stack.stackSize > 0) {
                        choices.add(stack);
                    }
                }
                if (altValue != null && altValue.getClass()
                    .isArray() && i < Array.getLength(altValue)) {
                    Object row = Array.get(altValue, i);
                    if (row != null && row.getClass()
                        .isArray()) {
                        for (int a = 0; a < Array.getLength(row); a++) {
                            Object alt = Array.get(row, a);
                            if (alt instanceof ItemStack) {
                                ItemStack stack = (ItemStack) alt;
                                if (stack.getItem() != null && stack.stackSize > 0) {
                                    ItemKey altKey = ItemKey.of(stack);
                                    boolean duplicate = false;
                                    for (ItemStack existing : choices) {
                                        if (altKey != null && altKey.equals(ItemKey.of(existing))) {
                                            duplicate = true;
                                            break;
                                        }
                                    }
                                    if (!duplicate) {
                                        choices.add(stack);
                                    }
                                }
                            }
                        }
                    }
                }
                if (choices.isEmpty()) {
                    return null;
                }
                ItemStack primary = choices.get(0);
                ItemKey primaryKey = ItemKey.of(primary);
                if (primaryKey == null) {
                    return null;
                }
                List<RecipeIngredient> alternatives = new ArrayList<RecipeIngredient>();
                for (int a = 1; a < choices.size(); a++) {
                    ItemStack alt = choices.get(a);
                    ItemKey altKey = ItemKey.of(alt);
                    if (altKey != null && alt.stackSize > 0) {
                        alternatives.add(new RecipeIngredient(altKey, alt.stackSize, false));
                    }
                }
                ingredients.add(new RecipeIngredient(primaryKey, primary.stackSize, false, alternatives));
            }
            List<RecipeFluid> fluidInputs = readFluidInputs(recipe);
            if (fluidInputs == null) {
                return null;
            }
            if (ingredients.isEmpty() && fluidInputs.isEmpty()) {
                return null;
            }
            String typeKey = machineType == null || machineType.trim()
                .isEmpty() ? "gregtech:gt.recipe.fakeAssemblylineProcess" : machineType.trim();
            String map = mapName == null || mapName.trim()
                .isEmpty() ? "assemblyline" : mapName;
            String id = "gtal:" + map + ":" + Integer.toHexString(System.identityHashCode(recipe)) + ":" + outputKey;
            return new TaughtRecipe(
                id,
                typeKey,
                outputKey,
                output.stackSize,
                ingredients,
                fluidInputs,
                null,
                null,
                false,
                null,
                null,
                intField(recipe, "mEUt", -1),
                intField(recipe, "mDuration", -1),
                intField(recipe, "mSpecialValue", 0));
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Structural equality for assembly line recipes: ordered slots and alternatives matter. */
    public static boolean sameAssemblyLineRecipe(TaughtRecipe first, TaughtRecipe second) {
        if (first == null || second == null) {
            return false;
        }
        if (!Objects.equals(first.output(), second.output()) || first.outputCount() != second.outputCount()) {
            return false;
        }
        List<RecipeIngredient> firstInputs = first.consumedIngredients();
        List<RecipeIngredient> secondInputs = second.consumedIngredients();
        if (firstInputs.size() != secondInputs.size()) {
            return false;
        }
        for (int i = 0; i < firstInputs.size(); i++) {
            if (!sameIngredient(firstInputs.get(i), secondInputs.get(i))) {
                return false;
            }
        }
        List<RecipeFluid> firstFluids = first.fluidIngredients();
        List<RecipeFluid> secondFluids = second.fluidIngredients();
        if (firstFluids.size() != secondFluids.size()) {
            return false;
        }
        for (int i = 0; i < firstFluids.size(); i++) {
            RecipeFluid a = firstFluids.get(i);
            RecipeFluid b = secondFluids.get(i);
            if (a.amount() != b.amount() || !a.fluid()
                .equals(b.fluid())) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameIngredient(RecipeIngredient first, RecipeIngredient second) {
        if (first == null || second == null) {
            return first == second;
        }
        if (!first.item()
            .equals(second.item()) || first.count() != second.count() || first.isTool() != second.isTool()) {
            return false;
        }
        List<RecipeIngredient> firstAlts = first.alternatives();
        List<RecipeIngredient> secondAlts = second.alternatives();
        if (firstAlts.size() != secondAlts.size()) {
            return false;
        }
        for (int i = 0; i < firstAlts.size(); i++) {
            if (!firstAlts.get(i)
                .item()
                .equals(
                    secondAlts.get(i)
                        .item())
                || firstAlts.get(i)
                    .count()
                    != secondAlts.get(i)
                        .count()) {
                return false;
            }
        }
        return true;
    }

    public static boolean isDataStick(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        try {
            Class<?> utils = Class.forName("gregtech.api.util.AssemblyLineUtils");
            Method method = utils.getMethod("isItemDataStick", ItemStack.class);
            Object result = method.invoke(null, stack);
            if (result instanceof Boolean) {
                return ((Boolean) result).booleanValue();
            }
        } catch (Throwable ignored) {
            // fall through to the name check for fakes and unpaged test setups
        }
        String name = stack.getItem()
            .getUnlocalizedName();
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("data_stick") || lower.contains("datastick");
    }

    public static List<Object> dataStickRecipes(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Collections.emptyList();
        }
        try {
            Class<?> utils = Class.forName("gregtech.api.util.AssemblyLineUtils");
            Method method = utils.getMethod("findALRecipeFromDataStick", ItemStack.class);
            Object result = method.invoke(null, stack);
            if (result instanceof Collection) {
                return new ArrayList<Object>((Collection<?>) result);
            }
        } catch (Throwable ignored) {
            // fall through for fakes
        }
        return Collections.emptyList();
    }

    public static List<TaughtRecipe> recipes(Object map) {
        return recipes(map, false);
    }

    /**
     * With {@code shownOnly} also what GregTech lists for the recipe viewer alone, as no machine of its own does it.
     */
    static List<TaughtRecipe> recipes(Object map, boolean shownOnly) {
        if (map == null) {
            return Collections.emptyList();
        }
        if (isAssemblyLineMap(map)) {
            return assemblyLineRecipes(machineType(map));
        }
        Collection<?> all;
        try {
            Object value = invoke(map, "getAllRecipes");
            if (!(value instanceof Collection)) {
                return Collections.emptyList();
            }
            all = (Collection<?>) value;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        String type = machineType(map);
        Object mapNameValue = field(map, "unlocalizedName");
        String mapName = mapNameValue == null ? "map" : String.valueOf(mapNameValue);
        for (Object recipe : all) {
            TaughtRecipe taught = convert(recipe, type, mapName, shownOnly);
            if (taught != null) {
                result.add(taught);
            }
        }
        return result;
    }

    public static TaughtRecipe convert(Object recipe, String machineType, String mapName) {
        return convert(recipe, machineType, mapName, false);
    }

    private static TaughtRecipe convert(Object recipe, String machineType, String mapName, boolean shownOnly) {
        if (recipe == null) {
            return null;
        }
        try {
            if (!shownOnly && boolField(recipe, "mFakeRecipe") || boolField(recipe, "mHidden")
                || !boolFieldDefaultTrue(recipe, "mEnabled")) {
                return null;
            }
            int special = intField(recipe, "mSpecialValue", 0);
            // Low gravity (-100) and low gravity + cleanroom (-300) need a machine this port
            // cannot check. Cleanroom alone (-200) is kept and checked before an order starts.
            if (special == -100 || special == -300) {
                return null;
            }
            if (hasAlternativeFluidInputs(recipe)) {
                return null;
            }
            Object outputs = field(recipe, "mOutputs");
            Object chances = field(recipe, "mOutputChances");
            if (outputs == null || !outputs.getClass()
                .isArray()) {
                return null;
            }
            int outputIndex = -1;
            ItemStack output = null;
            int outputLength = Array.getLength(outputs);
            for (int i = 0; i < outputLength; i++) {
                Object value = Array.get(outputs, i);
                if (!(value instanceof ItemStack)) {
                    continue;
                }
                ItemStack candidate = (ItemStack) value;
                if (candidate.getItem() == null || candidate.stackSize <= 0) {
                    continue;
                }
                if (!deterministic(chances, i)) {
                    continue;
                }
                outputIndex = i;
                output = candidate;
                break;
            }
            if (output == null) {
                return null;
            }
            List<RecipeByproduct> byproducts = new ArrayList<RecipeByproduct>();
            for (int i = 0; i < outputLength && byproducts.size() < RecipeByproduct.MAX_COUNT; i++) {
                if (i == outputIndex) {
                    continue;
                }
                Object value = Array.get(outputs, i);
                if (!(value instanceof ItemStack)) {
                    continue;
                }
                ItemStack candidate = (ItemStack) value;
                if (candidate.getItem() == null || candidate.stackSize <= 0) {
                    continue;
                }
                int chance = chanceOf(chances, i);
                if (chance <= 0) {
                    continue;
                }
                ItemKey key = ItemKey.of(candidate);
                if (key == null) {
                    continue;
                }
                byproducts.add(
                    new RecipeByproduct(
                        key,
                        Math.max(1, Math.min(RecipeByproduct.MAX_COUNT, candidate.stackSize)),
                        Math.max(0, Math.min(RecipeByproduct.FULL_CHANCE, chance))));
            }
            Object inputs = field(recipe, "mInputs");
            if (inputs != null && !inputs.getClass()
                .isArray()) {
                return null;
            }
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
            ItemKey circuit = null;
            boolean consumed = false;
            if (inputs != null) {
                int inputLength = Array.getLength(inputs);
                for (int i = 0; i < inputLength; i++) {
                    Object value = Array.get(inputs, i);
                    if (!(value instanceof ItemStack)) {
                        continue;
                    }
                    ItemStack input = (ItemStack) value;
                    if (input.getItem() == null) {
                        continue;
                    }
                    ItemKey key = ItemKey.of(input);
                    if (key == null) {
                        continue;
                    }
                    if (isToolStack(input)) {
                        if (circuit == null && isCircuitStack(input)) {
                            circuit = key;
                        } else if (!containsTool(ingredients, key)) {
                            ingredients.add(new RecipeIngredient(key, 1, true));
                        }
                    } else if (input.stackSize > 0) {
                        ingredients.add(new RecipeIngredient(key, input.stackSize, false));
                        consumed = true;
                    }
                }
            }
            ItemKey specialItem = specialItem(recipe);
            List<RecipeFluid> fluidInputs = readFluidInputs(recipe);
            if (fluidInputs == null) {
                return null;
            }
            List<RecipeFluid> fluidOutputs = readFluidOutputs(recipe);
            if (fluidOutputs == null) {
                return null;
            }
            if (!consumed && fluidInputs.isEmpty()) {
                return null;
            }
            String id = "gt:" + mapName
                + ":"
                + Integer.toHexString(System.identityHashCode(recipe))
                + ":"
                + outputIndex;
            return new TaughtRecipe(
                id,
                machineType,
                ItemKey.of(output),
                output.stackSize,
                ingredients,
                fluidInputs,
                byproducts,
                fluidOutputs,
                false,
                circuit,
                specialItem,
                intField(recipe, "mEUt", -1),
                intField(recipe, "mDuration", -1),
                special);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean deterministic(Object chances, int index) {
        return chanceOf(chances, index) >= 10000;
    }

    private static int chanceOf(Object chances, int index) {
        if (chances == null || !chances.getClass()
            .isArray() || index < 0 || index >= Array.getLength(chances)) {
            return 10000;
        }
        Object value = Array.get(chances, index);
        return value instanceof Number ? ((Number) value).intValue() : 10000;
    }

    private static boolean hasAlternativeFluidInputs(Object recipe) {
        Object alt = field(recipe, "mAltFluidInputs");
        if (alt == null || !alt.getClass()
            .isArray()) {
            return false;
        }
        int length = Array.getLength(alt);
        for (int i = 0; i < length; i++) {
            Object value = Array.get(alt, i);
            if (value != null && value.getClass()
                .isArray() && Array.getLength(value) > 0) {
                return true;
            }
        }
        return false;
    }

    private static List<RecipeFluid> readFluidInputs(Object recipe) {
        List<RecipeFluid> result = new ArrayList<RecipeFluid>();
        Object raw = field(recipe, "mFluidInputs");
        if (raw == null) {
            return result;
        }
        if (!raw.getClass()
            .isArray()) {
            return null;
        }
        Object chances = field(recipe, "mFluidInputChances");
        for (int i = 0; i < Array.getLength(raw); i++) {
            Object value = Array.get(raw, i);
            if (!(value instanceof FluidStack)) {
                continue;
            }
            FluidStack stack = (FluidStack) value;
            if (stack.getFluid() == null || stack.amount <= 0) {
                continue;
            }
            if (!deterministic(chances, i)) {
                return null;
            }
            if (stack.amount > RecipeFluid.MAX_AMOUNT) {
                return null;
            }
            FluidKey key = FluidKey.of(stack);
            if (key == null) {
                continue;
            }
            result.add(new RecipeFluid(key, stack.amount));
        }
        return result;
    }

    private static List<RecipeFluid> readFluidOutputs(Object recipe) {
        List<RecipeFluid> result = new ArrayList<RecipeFluid>();
        Object raw = field(recipe, "mFluidOutputs");
        if (raw == null) {
            return result;
        }
        if (!raw.getClass()
            .isArray()) {
            return null;
        }
        Object chances = field(recipe, "mFluidOutputChances");
        for (int i = 0; i < Array.getLength(raw); i++) {
            Object value = Array.get(raw, i);
            if (!(value instanceof FluidStack)) {
                continue;
            }
            FluidStack stack = (FluidStack) value;
            int chance = chanceOf(chances, i);
            if (stack.getFluid() == null || stack.amount <= 0 || chance <= 0) {
                continue;
            }
            if (stack.amount > RecipeFluid.MAX_AMOUNT) {
                return null;
            }
            FluidKey key = FluidKey.of(stack);
            if (key != null) {
                result.add(new RecipeFluid(key, stack.amount, Math.min(RecipeFluid.FULL_CHANCE, chance)));
            }
        }
        return result;
    }

    static ItemKey specialItem(Object recipe) {
        Object value = field(recipe, "mSpecialItems");
        if (value instanceof ItemStack) {
            ItemStack stack = (ItemStack) value;
            if (stack.getItem() != null && stack.stackSize >= 0) {
                return ItemKey.of(stack);
            }
        }
        if (value != null && value.getClass()
            .isArray()) {
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                Object each = Array.get(value, i);
                if (each instanceof ItemStack) {
                    ItemStack stack = (ItemStack) each;
                    if (stack.getItem() != null && stack.stackSize >= 0) {
                        return ItemKey.of(stack);
                    }
                }
            }
        }
        return null;
    }

    private static boolean containsTool(List<RecipeIngredient> ingredients, ItemKey key) {
        for (RecipeIngredient ingredient : ingredients) {
            if (ingredient.isTool() && ingredient.item()
                .equals(key)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Fields and methods found by name, also those that do not exist: a failed lookup throws an
     * exception for each class of the hierarchy, and the machines are asked many times per tick.
     */
    private static final ClassValue<ConcurrentHashMap<String, Optional<Field>>> FIELDS = new ClassValue<ConcurrentHashMap<String, Optional<Field>>>() {

        @Override
        protected ConcurrentHashMap<String, Optional<Field>> computeValue(Class<?> type) {
            return new ConcurrentHashMap<String, Optional<Field>>();
        }
    };
    private static final ClassValue<ConcurrentHashMap<String, Optional<Method>>> METHODS = new ClassValue<ConcurrentHashMap<String, Optional<Method>>>() {

        @Override
        protected ConcurrentHashMap<String, Optional<Method>> computeValue(Class<?> type) {
            return new ConcurrentHashMap<String, Optional<Method>>();
        }
    };

    static Field findField(Object target, String name) {
        return target == null ? null : findField(target.getClass(), name);
    }

    static Field findField(Class<?> type, String name) {
        if (type == null) {
            return null;
        }
        ConcurrentHashMap<String, Optional<Field>> map = FIELDS.get(type);
        Optional<Field> optional = map.get(name);
        if (optional == null) {
            optional = Optional.ofNullable(searchField(type, name));
            Optional<Field> raced = map.putIfAbsent(name, optional);
            if (raced != null) {
                optional = raced;
            }
        }
        return optional.orElse(null);
    }

    private static Field searchField(Class<?> start, String name) {
        for (Class<?> type = start; type != null && type != Object.class; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // look in the class above
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Method searchMethod(Class<?> type, String name) {
        try {
            Method method = type.getMethod(name);
            method.setAccessible(true);
            return method;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Object field(Object target, String name) {
        Field field = findField(target, name);
        try {
            return field == null ? null : field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean setField(Object target, String name, Object value) {
        Field field = findField(target, name);
        try {
            if (field != null) {
                field.set(target, value);
                return true;
            }
        } catch (Throwable ignored) {
            // final or of another type
        }
        return false;
    }

    static boolean boolField(Object target, String name) {
        Object value = field(target, name);
        return value instanceof Boolean && ((Boolean) value).booleanValue();
    }

    static boolean boolFieldDefaultTrue(Object target, String name) {
        Object value = field(target, name);
        return !(value instanceof Boolean) || ((Boolean) value).booleanValue();
    }

    static int intField(Object target, String name, int fallback) {
        Object value = field(target, name);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    static Object invoke(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        ConcurrentHashMap<String, Optional<Method>> map = METHODS.get(type);
        Optional<Method> optional = map.get(name);
        if (optional == null) {
            optional = Optional.ofNullable(searchMethod(type, name));
            Optional<Method> raced = map.putIfAbsent(name, optional);
            if (raced != null) {
                optional = raced;
            }
        }
        Method method = optional.orElse(null);
        try {
            return method == null ? null : method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
