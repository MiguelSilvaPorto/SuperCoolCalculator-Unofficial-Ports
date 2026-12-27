package io.github.miguelsilvaporto.sccport.real;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPInputStream;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.MachineCircuit;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.ReachabilitySource;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipes;
import io.github.miguelsilvaporto.sccport.processing.RecipeFluid;
import io.github.miguelsilvaporto.sccport.processing.RecipeIngredient;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Loader for the real 1.7.10 pack recipes written out from the server:
 * {@code itens.tsv}, {@code receitas.tsv.gz} and {@code redes.tsv} in the folder of the system
 * property {@code scc.real.recipes}. Only for tests; items and tools are lightweight stand-ins
 * that behave like the real ones where the planner looks (NBT, container item and wear).
 */
public final class RealRecipes implements RecipeSource, ReachabilitySource {

    private static final AtomicInteger NEXT_ITEM_ID = new AtomicInteger(40000);
    private static final AtomicInteger NEXT_NAME = new AtomicInteger();
    private static final Map<String, RealRecipes> LOADED = new HashMap<String, RealRecipes>();

    private final Path folder;
    private final List<StackDef> defs;
    private final Map<String, RealItem> itemsById = new LinkedHashMap<String, RealItem>();
    private final Map<String, Fluid> fluids = new LinkedHashMap<String, Fluid>();
    private final Map<String, NBTTagCompound> nbtCache = new HashMap<String, NBTTagCompound>();
    private final Map<ItemKey, int[]> numbersByKey;
    private final Map<Item, List<ItemKey>> keysByItem = new HashMap<Item, List<ItemKey>>();
    private final Map<Item, Map<Integer, List<ItemKey>>> keysByItemDamage = new HashMap<Item, Map<Integer, List<ItemKey>>>();
    private final String[] recipeLines;
    private final int[] outputNumbers;
    private final int[] outputOffsets;
    private final int[] outputLines;
    private final CraftRecipe[] builtRecipes;
    private final Map<String, Network> networks = new LinkedHashMap<String, Network>();
    private final Map<String, Integer> numberByName = new HashMap<String, Integer>();
    private final Map<String, Reachable> reachCache = new HashMap<String, Reachable>();
    private Graph graph;
    private int builtCount;

    public static final class Network {

        private final String name;
        private final List<String> machineTypes;
        private final Map<ItemKey, Long> stock;
        private final Map<ItemKey, Integer> stockNumbers;

        Network(String name, List<String> machineTypes, Map<ItemKey, Long> stock,
            Map<ItemKey, Integer> stockNumbers) {
            this.name = name;
            this.machineTypes = Collections.unmodifiableList(new ArrayList<String>(machineTypes));
            this.stock = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(stock));
            this.stockNumbers = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Integer>(stockNumbers));
        }

        public String name() {
            return name;
        }

        public List<String> machineTypes() {
            return machineTypes;
        }

        public Map<ItemKey, Long> stock() {
            return stock;
        }

        public Map<ItemKey, Integer> stockNumbers() {
            return stockNumbers;
        }
    }

    private static final class StackDef {

        final String itemId;
        final int damage;
        final String nbtText;
        final String name;
        final int maxDamage;
        final boolean damageable;
        final int maxStack;
        final String containerSpec;
        final String itemClass;

        StackDef(String itemId, int damage, String nbtText, String name, int maxDamage, boolean damageable,
            int maxStack, String containerSpec, String itemClass) {
            this.itemId = itemId;
            this.damage = damage;
            this.nbtText = nbtText;
            this.name = name;
            this.maxDamage = maxDamage;
            this.damageable = damageable;
            this.maxStack = maxStack;
            this.containerSpec = containerSpec;
            this.itemClass = itemClass;
        }
    }

    private static final class ContainerEntry {

        final int damage;
        final NBTTagCompound expectedTag;
        final ItemStack result;

        ContainerEntry(int damage, NBTTagCompound expectedTag, ItemStack result) {
            this.damage = damage;
            this.expectedTag = expectedTag;
            this.result = result;
        }
    }

    /** Stand-in item: original registry id, NBT tools with real wear, simple container items. */
    static final class RealItem extends Item {

        final String registryId;
        final String displayName;
        final Map<Integer, String> displayNames = new HashMap<Integer, String>();
        boolean gtTool;
        final Map<Long, Long> stepByDamage;
        final List<ContainerEntry> containers = new ArrayList<ContainerEntry>();

        RealItem(String registryId, String displayName, boolean gtTool) {
            this.registryId = registryId;
            this.displayName = displayName;
            this.gtTool = gtTool;
            this.stepByDamage = new HashMap<Long, Long>();
        }

        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            if (stack != null) {
                String name = displayNames.get(Integer.valueOf(stack.getItemDamage()));
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
            return displayName;
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            if (stack == null) {
                return false;
            }
            if (gtTool) {
                return true;
            }
            return findContainer(stack) != null;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            if (stack == null) {
                return null;
            }
            if (gtTool) {
                return wearOnce(stack);
            }
            ItemStack result = findContainer(stack);
            return result == null ? null : result.copy();
        }

        private ItemStack findContainer(ItemStack stack) {
            NBTTagCompound tag = stack.stackTagCompound;
            for (int i = 0; i < containers.size(); i++) {
                ContainerEntry entry = containers.get(i);
                if (entry.damage != stack.getItemDamage()) {
                    continue;
                }
                if (entry.expectedTag == null) {
                    continue;
                }
                if (entry.expectedTag.equals(tag)) {
                    return entry.result;
                }
            }
            for (int i = 0; i < containers.size(); i++) {
                ContainerEntry entry = containers.get(i);
                if (entry.damage == stack.getItemDamage() && entry.expectedTag == null) {
                    return entry.result;
                }
            }
            return null;
        }

        private ItemStack wearOnce(ItemStack stack) {
            NBTTagCompound tag = stack.stackTagCompound == null ? null
                : (NBTTagCompound) stack.stackTagCompound.copy();
            if (tag == null || !tag.hasKey("GT.ToolStats", 10)) {
                // Like the real GT tool item: a bare placeholder stack without material NBT has
                // no usable container result (ToolLogic treats it as a template to resolve).
                return null;
            }
            long step = 100L;
            Long known = stepByDamage.get(Long.valueOf(stack.getItemDamage()));
            if (known != null) {
                step = known.longValue();
            }
            ItemStack copy = new ItemStack(this, 1, stack.getItemDamage());
            NBTTagCompound stats = tag.getCompoundTag("GT.ToolStats");
            long max = stats.hasKey("MaxDamage") ? stats.getLong("MaxDamage") : 0L;
            long damage = (stats.hasKey("Damage") ? stats.getLong("Damage") : 0L) + step;
            if (max > 0L && damage >= max) {
                return null;
            }
            stats.setLong("Damage", damage);
            copy.stackTagCompound = tag;
            return copy;
        }
    }

    private RealRecipes(Path folder) {
        this.folder = folder;
        List<String> itemLines = readLines(folder.resolve("itens.tsv"), false);
        this.defs = new ArrayList<StackDef>(itemLines.size());
        for (int i = 0; i < itemLines.size(); i++) {
            String line = itemLines.get(i);
            String[] p = line.split("\t", -1);
            if (p.length < 8) {
                String[] q = new String[8];
                System.arraycopy(p, 0, q, 0, p.length);
                for (int j = p.length; j < 8; j++) {
                    q[j] = "";
                }
                p = q;
            }
            int damage;
            try {
                damage = Integer.parseInt(p[2].trim());
            } catch (NumberFormatException e) {
                damage = 0;
            }
            String nbtText = normalizeNbt(p[3]);
            String durability = p[5];
            int maxDamage = 0;
            boolean damageable = false;
            int maxStack = 64;
            String[] d = durability.split("/");
            if (d.length >= 3) {
                try {
                    maxDamage = Integer.parseInt(d[0].trim());
                } catch (NumberFormatException ignored) {
                    maxDamage = 0;
                }
                damageable = "true".equals(d[1].trim());
                try {
                    maxStack = Math.max(1, Integer.parseInt(d[2].trim()));
                } catch (NumberFormatException ignored) {
                    maxStack = 64;
                }
            }
            StackDef def = new StackDef(
                p[1].trim(),
                damage,
                nbtText,
                p[4],
                maxDamage,
                damageable,
                maxStack,
                p[6].trim(),
                p[7].trim());
            defs.add(def);
            RealItem item = item(def.itemId, def.name);
            item.setMaxStackSize(def.maxStack);
            if (maxDamage > 0 && item.getMaxDamage() == 0) {
                item.setMaxDamage(maxDamage);
            }
            if (def.name != null && !def.name.isEmpty()) {
                item.displayNames.putIfAbsent(Integer.valueOf(damage), def.name);
            }
            if (def.name != null && !def.name.isEmpty() && !numberByName.containsKey(def.name)
                && damage == 0) {
                numberByName.put(def.name, Integer.valueOf(i));
            }
        }
        // Keep the first row of a name even when its damage is not zero.
        for (int i = 0; i < defs.size(); i++) {
            String name = defs.get(i).name;
            if (name != null && !name.isEmpty() && !numberByName.containsKey(name)) {
                numberByName.put(name, Integer.valueOf(i));
            }
        }

        // Build item keys for all rows and the output index before parsing any recipe.
        int count = defs.size();
        Map<ItemKey, List<Integer>> grouped = new LinkedHashMap<ItemKey, List<Integer>>();
        for (int i = 0; i < count; i++) {
            ItemStack stack = stackInternal(i, 1);
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                continue;
            }
            List<Integer> list = grouped.get(key);
            if (list == null) {
                list = new ArrayList<Integer>(1);
                grouped.put(key, list);
                List<ItemKey> byItem = keysByItem.get(key.getItem());
                if (byItem == null) {
                    byItem = new ArrayList<ItemKey>();
                    keysByItem.put(key.getItem(), byItem);
                }
                byItem.add(key);
                Map<Integer, List<ItemKey>> byDamage = keysByItemDamage.get(key.getItem());
                if (byDamage == null) {
                    byDamage = new HashMap<Integer, List<ItemKey>>();
                    keysByItemDamage.put(key.getItem(), byDamage);
                }
                List<ItemKey> damageKeys = byDamage.get(Integer.valueOf(key.getDamage()));
                if (damageKeys == null) {
                    damageKeys = new ArrayList<ItemKey>();
                    byDamage.put(Integer.valueOf(key.getDamage()), damageKeys);
                }
                damageKeys.add(key);
            }
            list.add(Integer.valueOf(i));
        }
        Map<ItemKey, int[]> keyNumbers = new HashMap<ItemKey, int[]>(grouped.size() * 2);
        for (Map.Entry<ItemKey, List<Integer>> entry : grouped.entrySet()) {
            List<Integer> list = entry.getValue();
            int[] values = new int[list.size()];
            for (int j = 0; j < values.length; j++) {
                values[j] = list.get(j).intValue();
            }
            keyNumbers.put(entry.getKey(), values);
        }
        this.numbersByKey = keyNumbers;

        // Containers and tool wear behaviour.
        for (int i = 0; i < defs.size(); i++) {
            StackDef def = defs.get(i);
            if (def.containerSpec.isEmpty()) {
                continue;
            }
            RealItem item = itemsById.get(def.itemId);
            if (item == null) {
                continue;
            }
            ContainerSpec parsed = parseContainerSpec(def.containerSpec);
            if (parsed.itemId.equals(def.itemId) && parsed.damage == def.damage
                && parsed.nbtText != null && parsed.nbtText.contains("GT.ToolStats")) {
                item.gtTool = true;
                long step = toolStep(def, parsed);
                if (step > 0L) {
                    item.stepByDamage.put(Long.valueOf(def.damage), Long.valueOf(step));
                }
                continue;
            }
            NBTTagCompound expected = parseNbtOrNull(def.nbtText);
            RealItem containerItem = item(parsed.itemId, parsed.itemId);
            ItemStack result = new ItemStack(containerItem, 1, parsed.damage);
            NBTTagCompound resultTag = parseNbtOrNull(parsed.nbtText);
            if (resultTag != null) {
                result.stackTagCompound = resultTag;
            }
            item.containers.add(new ContainerEntry(def.damage, expected, result));
        }
        // Tool items without a row carrying a container still need hasContainerItem for templates.
        for (RealItem item : itemsById.values()) {
            if ("gregtech:gt.metatool.01".equals(item.registryId)
                || "gregtech:gt.detrav.metatool.01".equals(item.registryId)) {
                item.gtTool = true;
            }
            if (item.gtTool) {
                // Every GT tool type in the dump has a constant per-use damage; fall back to a
                // known value from any row with the same item and damage, then to 100.
                for (int i = 0; i < defs.size(); i++) {
                    StackDef def = defs.get(i);
                    if (!def.itemId.equals(item.registryId) || def.containerSpec.isEmpty()) {
                        continue;
                    }
                    Long known = item.stepByDamage.get(Long.valueOf(def.damage));
                    if (known != null) {
                        continue;
                    }
                    ContainerSpec parsed = parseContainerSpec(def.containerSpec);
                    if (parsed.nbtText == null) {
                        continue;
                    }
                    long step = toolStep(def, parsed);
                    if (step > 0L) {
                        item.stepByDamage.put(Long.valueOf(def.damage), Long.valueOf(step));
                    }
                }
            }
        }

        // Recipes: index by output number, parse lines lazily.
        List<String> lines = readLines(folder.resolve("receitas.tsv.gz"), true);
        this.recipeLines = lines.toArray(new String[lines.size()]);
        int lineCount = recipeLines.length;
        this.outputNumbers = new int[lineCount];
        int[] counts = new int[count];
        for (int i = 0; i < lineCount; i++) {
            String line = recipeLines[i];
            int tab = line.indexOf('\t');
            int tab2 = line.indexOf('\t', tab + 1);
            String out = line.substring(tab + 1, tab2);
            int num = outputNumber(out);
            outputNumbers[i] = num;
            if (num >= 0 && num < counts.length) {
                counts[num]++;
            }
        }
        this.outputOffsets = new int[count + 1];
        for (int i = 0; i < count; i++) {
            outputOffsets[i + 1] = outputOffsets[i] + counts[i];
        }
        int[] fill = new int[count];
        System.arraycopy(outputOffsets, 0, fill, 0, count);
        this.outputLines = new int[lineCount];
        for (int i = 0; i < lineCount; i++) {
            int num = outputNumbers[i];
            if (num >= 0 && num < count) {
                outputLines[fill[num]++] = i;
            }
        }
        this.builtRecipes = new CraftRecipe[lineCount];
        readNetworks(folder.resolve("redes.tsv"));
        this.graph = buildGraph();
    }

    private static long toolStep(StackDef def, ContainerSpec container) {
        long before = 0L;
        NBTTagCompound own = parseNbt(def.nbtText);
        if (own != null && own.hasKey("GT.ToolStats", 10)) {
            NBTTagCompound stats = own.getCompoundTag("GT.ToolStats");
            if (stats.hasKey("Damage")) {
                before = stats.getLong("Damage");
            }
        }
        NBTTagCompound after = parseNbt(container.nbtText);
        long afterDamage = 0L;
        if (after != null && after.hasKey("GT.ToolStats", 10)) {
            NBTTagCompound stats = after.getCompoundTag("GT.ToolStats");
            if (stats.hasKey("Damage")) {
                afterDamage = stats.getLong("Damage");
            }
        }
        long step = afterDamage - before;
        return step > 0L ? step : (afterDamage > 0L ? afterDamage : 0L);
    }

    private static ContainerSpec parseContainerSpec(String spec) {
        String text = spec.trim();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("^(.*)/([0-9]+)(?: (.*))?$")
            .matcher(text);
        String itemId = text;
        int damage = 0;
        String right = "null";
        if (matcher.matches()) {
            itemId = matcher.group(1);
            try {
                damage = Integer.parseInt(matcher.group(2));
            } catch (NumberFormatException ignored) {
                damage = 0;
            }
            if (matcher.group(3) != null) {
                right = matcher.group(3);
            }
        }
        return new ContainerSpec(itemId, damage, normalizeNbt(right));
    }

    private static final class ContainerSpec {

        final String itemId;
        final int damage;
        final String nbtText;

        ContainerSpec(String itemId, int damage, String nbtText) {
            this.itemId = itemId;
            this.damage = damage;
            this.nbtText = nbtText;
        }
    }

    private RealItem item(String id, String displayName) {
        RealItem existing = itemsById.get(id);
        if (existing != null) {
            return existing;
        }
        String registryName = id;
        Object named = null;
        try {
            named = Item.itemRegistry.getObject(registryName);
        } catch (RuntimeException ignored) {
            named = null;
        }
        if (named instanceof RealItem) {
            RealItem reused = (RealItem) named;
            itemsById.put(id, reused);
            return reused;
        }
        if (named != null) {
            registryName = "real:" + id + "_" + NEXT_NAME.incrementAndGet();
        }
        RealItem created = new RealItem(id, displayName == null ? id : displayName, false);
        created.setUnlocalizedName(id.replace(':', '.') + "." + (named == null ? "" : NEXT_NAME.incrementAndGet()));
        try {
            register(created, NEXT_ITEM_ID.getAndIncrement(), registryName);
        } catch (RuntimeException e) {
            // Registry name already used by a foreign item: register under a unique name.
            register(created, NEXT_ITEM_ID.getAndIncrement(),
                "real:" + id + "_" + NEXT_NAME.incrementAndGet());
        }
        itemsById.put(id, created);
        return created;
    }

    private static void register(Item item, int id, String name) {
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
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register real test item " + name, e);
        }
    }

    private static String normalizeNbt(String text) {
        if (text == null) {
            return null;
        }
        String value = text.trim();
        if (value.isEmpty() || "null".equals(value)) {
            return null;
        }
        return value;
    }

    private static NBTTagCompound parseNbt(String text) {
        String value = normalizeNbt(text);
        if (value == null) {
            return null;
        }
        try {
            net.minecraft.nbt.NBTBase tag = JsonToNBT.func_150315_a(value);
            if (tag instanceof NBTTagCompound) {
                return (NBTTagCompound) tag;
            }
            throw new IllegalArgumentException("NBT text is not a compound: " + value);
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not parse NBT: " + value, e);
        }
    }

    private NBTTagCompound parseNbtOrNull(String text) {
        String value = normalizeNbt(text);
        if (value == null) {
            return null;
        }
        NBTTagCompound cached = nbtCache.get(value);
        if (cached == null) {
            cached = parseNbt(value);
            nbtCache.put(value, cached);
        }
        return (NBTTagCompound) cached.copy();
    }

    private ItemStack stackInternal(int number, int count) {
        if (number < 0 || number >= defs.size()) {
            throw new IllegalArgumentException("unknown item number " + number);
        }
        StackDef def = defs.get(number);
        RealItem item = itemsById.get(def.itemId);
        if (item == null) {
            item = item(def.itemId, def.name);
        }
        ItemStack stack = new ItemStack(item, count, def.damage);
        if (def.nbtText != null) {
            stack.stackTagCompound = parseNbtOrNull(def.nbtText);
        }
        return stack;
    }

    public ItemStack stack(int number, int count) {
        return stackInternal(number, count);
    }

    public ItemStack stack(int number) {
        return stackInternal(number, 1);
    }

    public StackInfo info(int number) {
        StackDef def = defs.get(number);
        return new StackInfo(number, def.itemId, def.damage, def.nbtText, def.name);
    }

    public static final class StackInfo {

        public final int number;
        public final String itemId;
        public final int damage;
        public final String nbt;
        public final String name;

        StackInfo(int number, String itemId, int damage, String nbt, String name) {
            this.number = number;
            this.itemId = itemId;
            this.damage = damage;
            this.nbt = nbt;
            this.name = name;
        }

        @Override
        public String toString() {
            return number + " " + itemId + ":" + damage + " " + name;
        }
    }

    public int numberByName(String name) {
        Integer value = numberByName.get(name);
        if (value == null) {
            throw new IllegalArgumentException("no item named " + name);
        }
        return value.intValue();
    }

    public int itemCount() {
        return defs.size();
    }

    public int recipeCount() {
        return recipeLines.length;
    }

    /** Raw recipe lines for independent reference solvers in tests. Do not modify the array. */
    public String[] rawRecipeLines() {
        return recipeLines;
    }

    /** All item numbers whose stack identity equals the given key. */
    public int[] numbersForKey(ItemKey key) {
        int[] numbers = numbersByKey.get(key);
        return numbers == null ? new int[0] : numbers.clone();
    }

    /** Output item number of a raw recipe line. */
    public int outputNumberAtLine(int lineIndex) {
        return lineIndex < 0 || lineIndex >= outputNumbers.length ? -1 : outputNumbers[lineIndex];
    }

    /** Output key of the recipe line at the given zero-based index, for test sampling. */
    public ItemKey outputKeyAtLine(int lineIndex) {
        if (lineIndex < 0 || lineIndex >= recipeLines.length || outputNumbers[lineIndex] < 0) {
            return null;
        }
        return ItemKey.of(stackInternal(outputNumbers[lineIndex], 1));
    }

    public int recipesBuilt() {
        return builtCount;
    }

    public int numberCount() {
        return defs.size();
    }

    public ItemKey key(int number) {
        return ItemKey.of(stackInternal(number, 1));
    }

    public Map<ItemKey, Long> stockFromNumbers(Map<Integer, Long> counts) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<Integer, Long> entry : counts.entrySet()) {
            ItemKey key = key(entry.getKey().intValue());
            Long current = stock.get(key);
            stock.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + entry.getValue().longValue()));
        }
        return stock;
    }

    public Network network(String name) {
        Network network = networks.get(name);
        if (network == null) {
            throw new IllegalArgumentException("no network named " + name);
        }
        return network;
    }

    public List<String> networkNames() {
        return new ArrayList<String>(networks.keySet());
    }

    private void readNetworks(Path path) {
        List<String> lines = readLines(path, false);
        String currentName = null;
        List<String> currentMachines = new ArrayList<String>();
        Map<Integer, Long> currentCounts = new LinkedHashMap<Integer, Long>();
        Map<Integer, Integer> currentNumbers = new LinkedHashMap<Integer, Integer>();
        for (String line : lines) {
            if (line.trim()
                .isEmpty()) {
                continue;
            }
            String[] p = line.split("\t", -1);
            if ("rede".equals(p[0])) {
                if (currentName != null) {
                    networks.put(currentName, buildNetwork(currentName, currentMachines, currentCounts,
                        currentNumbers));
                }
                currentName = p[1].trim();
                currentMachines = new ArrayList<String>();
                currentCounts = new LinkedHashMap<Integer, Long>();
                currentNumbers = new LinkedHashMap<Integer, Integer>();
            } else if ("maquinas".equals(p[0])) {
                String body = p[1].trim();
                if (body.startsWith("[")) {
                    body = body.substring(1);
                }
                if (body.endsWith("]")) {
                    body = body.substring(0, body.length() - 1);
                }
                body = body.trim();
                if (!body.isEmpty()) {
                    for (String part : body.split(",")) {
                        String value = part.trim();
                        if (!value.isEmpty()) {
                            currentMachines.add(value);
                        }
                    }
                }
            } else if ("tem".equals(p[0])) {
                int number = Integer.parseInt(p[1].trim());
                long count = Long.parseLong(p[2].trim());
                Long prev = currentCounts.get(Integer.valueOf(number));
                currentCounts.put(Integer.valueOf(number),
                    Long.valueOf((prev == null ? 0L : prev.longValue()) + count));
                if (!currentNumbers.containsKey(Integer.valueOf(number))) {
                    currentNumbers.put(Integer.valueOf(number), Integer.valueOf(number));
                }
            }
        }
        if (currentName != null) {
            networks.put(currentName, buildNetwork(currentName, currentMachines, currentCounts, currentNumbers));
        }
    }

    private Network buildNetwork(String name, List<String> machines, Map<Integer, Long> counts,
        Map<Integer, Integer> numbers) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Integer> stockNumbers = new LinkedHashMap<ItemKey, Integer>();
        for (Map.Entry<Integer, Long> entry : counts.entrySet()) {
            int number = entry.getKey().intValue();
            ItemKey key = key(number);
            Long prev = stock.get(key);
            stock.put(key, Long.valueOf((prev == null ? 0L : prev.longValue()) + entry.getValue().longValue()));
            if (!stockNumbers.containsKey(key)) {
                stockNumbers.put(key, Integer.valueOf(number));
            }
        }
        return new Network(name, machines, stock, stockNumbers);
    }

    private static List<String> readLines(Path path, boolean gzip) {
        try {
            InputStream in = Files.newInputStream(path);
            if (gzip) {
                in = new GZIPInputStream(in, 1 << 16);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1 << 16);
            List<String> lines = new ArrayList<String>();
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                }
            } finally {
                reader.close();
            }
            return lines;
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + path, e);
        }
    }

    private static int outputNumber(String output) {
        int star = output.indexOf('*');
        String body = star < 0 ? output : output.substring(0, star);
        return Integer.parseInt(body.trim());
    }

    private static int outputCount(String output) {
        int star = output.indexOf('*');
        if (star < 0) {
            return 1;
        }
        return Integer.parseInt(output.substring(star + 1)
            .trim());
    }

    private CraftRecipe buildRecipe(int lineIndex) {
        CraftRecipe existing = builtRecipes[lineIndex];
        if (existing != null) {
            return existing;
        }
        String line = recipeLines[lineIndex];
        String[] p = line.split("\t", -1);
        for (int j = p.length; j < 6; j++) {
            p = java.util.Arrays.copyOf(p, 6);
            p[j] = "";
        }
        String machine = p[0].trim();
        int outNumber = outputNumber(p[1]);
        int outCount = outputCount(p[1]);
        ItemStack output = stackInternal(outNumber, outCount);
        String id = "real:" + lineIndex;
        CraftRecipe recipe;
        if ("mesa".equals(machine)) {
            List<Ingredient> ingredients = tableIngredients(p[2]);
            if (ingredients.isEmpty()) {
                throw new IllegalArgumentException("table recipe without ingredients: " + line);
            }
            recipe = CraftRecipe.of(output, ingredients, id);
        } else {
            List<RecipeIngredient> ingredients = machineIngredients(p[2]);
            List<RecipeIngredient> tools = toolIngredients(p[3]);
            List<RecipeFluid> fluidIn = recipeFluids(p[4]);
            List<RecipeFluid> fluidOut = recipeFluids(p[5]);
            if (ingredients.isEmpty() && fluidIn.isEmpty() && tools.isEmpty()) {
                throw new IllegalArgumentException("machine recipe without input: " + line);
            }
            if (ingredients.isEmpty() && fluidIn.isEmpty()) {
                // A machine recipe with only kept tools cannot run; keep it out of plans.
                recipe = null;
            } else {
                List<RecipeIngredient> all = new ArrayList<RecipeIngredient>(ingredients.size() + tools.size());
                all.addAll(ingredients);
                all.addAll(tools);
                TaughtRecipe taught = new TaughtRecipe(
                    id,
                    machine,
                    ItemKey.of(output),
                    outCount,
                    all,
                    fluidIn,
                    Collections.<io.github.miguelsilvaporto.sccport.processing.RecipeByproduct>emptyList(),
                    fluidOut,
                    false,
                    0,
                    0L);
                recipe = MachineRecipes.toCraftRecipe(taught);
                if (recipe == null) {
                    recipe = null;
                }
            }
        }
        if (recipe == null) {
            // Remember a placeholder sentinel so we do not parse again. Use a tiny dummy? We
            // keep an explicit null in the array and a parallel built flag.
        }
        builtRecipes[lineIndex] = recipe;
        builtCount++;
        return recipe;
    }

    private final java.util.BitSet builtEmpty = new java.util.BitSet();

    private List<CraftRecipe> recipesFor(int number) {
        int start = outputOffsets[number];
        int end = outputOffsets[number + 1];
        List<CraftRecipe> result = new ArrayList<CraftRecipe>(Math.max(0, end - start));
        for (int i = start; i < end; i++) {
            int line = outputLines[i];
            CraftRecipe recipe = builtRecipes[line];
            if (recipe == null && !builtEmpty.get(line)) {
                recipe = buildRecipe(line);
                if (recipe == null) {
                    builtEmpty.set(line);
                }
            }
            if (recipe != null) {
                result.add(recipe);
            }
        }
        return result;
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        int[] numbers = numbersByKey.get(output);
        if (numbers == null || numbers.length == 0) {
            return Collections.emptyList();
        }
        if (numbers.length == 1) {
            return recipesFor(numbers[0]);
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        for (int number : numbers) {
            result.addAll(recipesFor(number));
        }
        return result;
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
        if (pattern == null || pattern.getItem() == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        int damage = pattern.getItemDamage();
        List<ItemKey> candidates;
        if (damage == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
            candidates = keysByItem.get(pattern.getItem());
        } else {
            Map<Integer, List<ItemKey>> byDamage = keysByItemDamage.get(pattern.getItem());
            candidates = byDamage == null ? null : byDamage.get(Integer.valueOf(damage));
        }
        if (candidates == null) {
            return result;
        }
        for (ItemKey key : candidates) {
            if (!RecipeSource.patternMatches(pattern, key)) {
                continue;
            }
            int[] numbers = numbersByKey.get(key);
            if (numbers == null) {
                continue;
            }
            for (int number : numbers) {
                result.addAll(recipesFor(number));
            }
        }
        return result;
    }

    private List<Ingredient> tableIngredients(String column) {
        if (column == null || column.isEmpty()) {
            return Collections.emptyList();
        }
        List<Ingredient> result = new ArrayList<Ingredient>();
        String[] slots = column.split(";");
        for (String slot : slots) {
            if (slot.isEmpty()) {
                continue;
            }
            String[] alternatives = slot.split("\\|");
            List<ItemStack> stacks = new ArrayList<ItemStack>(alternatives.length);
            for (String alternative : alternatives) {
                if (alternative.isEmpty()) {
                    continue;
                }
                String[] pair = splitItemAmount(alternative);
                int number = Integer.parseInt(pair[0]);
                int amount = Integer.parseInt(pair[1]);
                stacks.add(stackInternal(number, amount));
            }
            if (!stacks.isEmpty()) {
                result.add(Ingredient.of(stacks));
            }
        }
        return result;
    }

    private List<RecipeIngredient> machineIngredients(String column) {
        if (column == null || column.isEmpty()) {
            return Collections.emptyList();
        }
        List<RecipeIngredient> result = new ArrayList<RecipeIngredient>();
        for (String slot : column.split(";")) {
            if (slot.isEmpty()) {
                continue;
            }
            String[] pair = splitItemAmount(slot);
            int number = Integer.parseInt(pair[0]);
            int amount = Integer.parseInt(pair[1]);
            ItemKey key = ItemKey.of(stackInternal(number, amount));
            result.add(new RecipeIngredient(key, amount, false));
        }
        return result;
    }

    private List<RecipeIngredient> toolIngredients(String column) {
        if (column == null || column.isEmpty()) {
            return Collections.emptyList();
        }
        List<RecipeIngredient> result = new ArrayList<RecipeIngredient>();
        for (String slot : column.split(";")) {
            if (slot.isEmpty()) {
                continue;
            }
            String first = slot;
            int bar = first.indexOf('|');
            if (bar >= 0) {
                first = first.substring(0, bar);
            }
            String[] pair = splitItemAmount(first);
            int number = Integer.parseInt(pair[0]);
            ItemKey key = ItemKey.of(stackInternal(number, 1));
            result.add(RecipeIngredient.tool(key));
        }
        return result;
    }

    private List<RecipeFluid> recipeFluids(String column) {
        if (column == null || column.isEmpty()) {
            return Collections.emptyList();
        }
        List<RecipeFluid> result = new ArrayList<RecipeFluid>();
        for (String entry : column.split(";")) {
            if (entry.isEmpty()) {
                continue;
            }
            int star = entry.lastIndexOf('*');
            if (star <= 0) {
                continue;
            }
            String name = entry.substring(0, star);
            int amount;
            try {
                amount = Integer.parseInt(entry.substring(star + 1));
            } catch (NumberFormatException e) {
                continue;
            }
            if (amount <= 0) {
                continue;
            }
            if (amount > RecipeFluid.MAX_AMOUNT) {
                amount = RecipeFluid.MAX_AMOUNT;
            }
            result.add(new RecipeFluid(fluidKey(name), amount));
        }
        return result;
    }

    public FluidKey fluidKey(String name) {
        Fluid fluid = fluids.get(name);
        if (fluid == null) {
            fluid = new Fluid(name);
            fluids.put(name, fluid);
        }
        return FluidKey.of(fluidStack(fluid, 1));
    }

    /** Builds a FluidStack without forcing FluidRegistry and vanilla block statics to boot. */
    private static FluidStack fluidStack(Fluid fluid, int amount) {
        try {
            java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            FluidStack stack = (FluidStack) unsafe.allocateInstance(FluidStack.class);
            java.lang.reflect.Field fluidField = FluidStack.class.getDeclaredField("fluid");
            fluidField.setAccessible(true);
            unsafe.putObject(stack, unsafe.objectFieldOffset(fluidField), fluid);
            java.lang.reflect.Field amountField = FluidStack.class.getDeclaredField("amount");
            amountField.setAccessible(true);
            unsafe.putInt(stack, unsafe.objectFieldOffset(amountField), amount);
            java.lang.reflect.Field delegateField = FluidStack.class.getDeclaredField("fluidDelegate");
            delegateField.setAccessible(true);
            unsafe.putObject(
                stack,
                unsafe.objectFieldOffset(delegateField),
                new cpw.mods.fml.common.registry.RegistryDelegate<Fluid>() {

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
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String[] splitItemAmount(String text) {
        int star = text.lastIndexOf('*');
        if (star < 0) {
            return new String[] { text.trim(), "1" };
        }
        return new String[] { text.substring(0, star)
            .trim(),
            text.substring(star + 1)
                .trim() };
    }

    private static final class IntBuf {

        int[] values = new int[64];
        int size;

        void add(int value) {
            if (size == values.length) {
                values = Arrays.copyOf(values, values.length * 2);
            }
            values[size++] = value;
        }

        int get(int index) {
            return values[index];
        }

        int[] toArray() {
            return Arrays.copyOf(values, size);
        }
    }

    private static final class Graph {

        int nodeCount;
        int recipeCount;
        int slotCount;
        int[] defNode;
        Map<Item, Map<Integer, Integer>> nodeByItemDamage;
        Map<Item, Integer> wildcardByItem;
        Map<String, Integer> fluidNodeByName;
        List<String> fluidNames;
        List<String> machineTypes;
        int[] recipeOutputNode;
        int[] recipeMachine;
        int[] recipeRemaining;
        int[] recipeFluidStart;
        int[] recipeFluidNodes;
        int[] nodeEdgeStart;
        int[] nodeEdgeSlot;
        int[] slotRecipe;
        int[] wildcardOfNode;

        int nodeId(Item item, int damage) {
            Map<Integer, Integer> byDamage = nodeByItemDamage.get(item);
            if (byDamage == null) {
                return -1;
            }
            Integer value = byDamage.get(Integer.valueOf(damage));
            return value == null ? -1 : value.intValue();
        }
    }

    private Graph buildGraph() {
        final class Nodes {

            final Map<Item, Map<Integer, Integer>> byItem = new HashMap<Item, Map<Integer, Integer>>();
            final Map<Item, Integer> wildcard = new HashMap<Item, Integer>();
            final List<Item> items = new ArrayList<Item>();
            final List<Integer> damages = new ArrayList<Integer>();

            int node(Item item, int damage) {
                Map<Integer, Integer> byDamage = byItem.get(item);
                if (byDamage == null) {
                    byDamage = new HashMap<Integer, Integer>();
                    byItem.put(item, byDamage);
                }
                Integer existing = byDamage.get(Integer.valueOf(damage));
                if (existing != null) {
                    return existing.intValue();
                }
                int id = items.size();
                items.add(item);
                damages.add(Integer.valueOf(damage));
                byDamage.put(Integer.valueOf(damage), Integer.valueOf(id));
                return id;
            }

            int wildcard(Item item) {
                Integer existing = wildcard.get(item);
                if (existing != null) {
                    return existing.intValue();
                }
                int id = node(item, 32767);
                wildcard.put(item, Integer.valueOf(id));
                return id;
            }
        }

        Graph g = new Graph();
        Nodes nodes = new Nodes();
        int defCount = defs.size();
        int[] defNode = new int[defCount];
        for (int i = 0; i < defCount; i++) {
            StackDef def = defs.get(i);
            RealItem item = itemsById.get(def.itemId);
            if (item == null) {
                item = item(def.itemId, def.name);
            }
            int wild = nodes.wildcard(item);
            defNode[i] = def.damage == 32767 ? wild : nodes.node(item, def.damage);
        }
        int lineCount = recipeLines.length;
        int[] outputNode = new int[lineCount];
        int[] recipeMachine = new int[lineCount];
        int[] remaining = new int[lineCount];
        int[] fluidStart = new int[lineCount + 1];
        Map<String, Integer> machineIds = new LinkedHashMap<String, Integer>();
        List<String> machineTypes = new ArrayList<String>();
        Map<String, Integer> fluidIds = new LinkedHashMap<String, Integer>();
        List<String> fluidNames = new ArrayList<String>();
        IntBuf edgeNode = new IntBuf();
        IntBuf edgeSlot = new IntBuf();
        IntBuf slotRecipe = new IntBuf();
        IntBuf fluidOutputs = new IntBuf();
        for (int i = 0; i < lineCount; i++) {
            String line = recipeLines[i];
            String[] p = line.split("\t", -1);
            String machine = p[0];
            if (!"mesa".equals(machine)) {
                Integer mid = machineIds.get(machine);
                if (mid == null) {
                    mid = Integer.valueOf(machineTypes.size());
                    machineIds.put(machine, mid);
                    machineTypes.add(machine);
                }
                recipeMachine[i] = mid.intValue();
            } else {
                recipeMachine[i] = -1;
            }
            outputNode[i] = defNode[outputNumbers[i]];
            int rem = 0;
            if (p.length > 2 && !p[2].isEmpty()) {
                String[] slots = p[2].split(";", -1);
                for (String slot : slots) {
                    if (slot.isEmpty()) {
                        continue;
                    }
                    int sid = slotRecipe.size;
                    slotRecipe.add(i);
                    rem++;
                    String[] alternatives = slot.split("\\|", -1);
                    for (String alternative : alternatives) {
                        if (alternative.isEmpty()) {
                            continue;
                        }
                        int number = itemNumber(alternative);
                        edgeNode.add(defNode[number]);
                        edgeSlot.add(sid);
                    }
                }
            }
            if (p.length > 3 && !p[3].isEmpty()) {
                String[] tools = p[3].split(";", -1);
                for (String tool : tools) {
                    if (tool.isEmpty()) {
                        continue;
                    }
                    int sid = -1;
                    String[] alternatives = tool.split("\\|", -1);
                    for (String alternative : alternatives) {
                        if (alternative.isEmpty()) {
                            continue;
                        }
                        int number = itemNumber(alternative);
                        StackDef td = defs.get(number);
                        if ("gregtech:gt.integrated_circuit".equals(td.itemId)) {
                            continue;
                        }
                        if (sid < 0) {
                            sid = slotRecipe.size;
                            slotRecipe.add(i);
                            rem++;
                        }
                        edgeNode.add(defNode[number]);
                        edgeSlot.add(sid);
                    }
                }
            }
            if (p.length > 4 && !p[4].isEmpty()) {
                String[] fluids = p[4].split(";", -1);
                for (String fluid : fluids) {
                    if (fluid.isEmpty()) {
                        continue;
                    }
                    int star = fluid.lastIndexOf('*');
                    if (star <= 0) {
                        continue;
                    }
                    String name = fluid.substring(0, star);
                    Integer fid = fluidIds.get(name);
                    if (fid == null) {
                        fid = Integer.valueOf(nodes.items.size());
                        nodes.items.add(null);
                        nodes.damages.add(Integer.valueOf(-1));
                        fluidIds.put(name, fid);
                        fluidNames.add(name);
                    }
                    int sid = slotRecipe.size;
                    slotRecipe.add(i);
                    rem++;
                    edgeNode.add(fid.intValue());
                    edgeSlot.add(sid);
                }
            }
            remaining[i] = rem;
            fluidStart[i] = fluidOutputs.size;
            if (p.length > 5 && !p[5].isEmpty()) {
                String[] fluids = p[5].split(";", -1);
                for (String fluid : fluids) {
                    if (fluid.isEmpty()) {
                        continue;
                    }
                    int star = fluid.lastIndexOf('*');
                    String name = star <= 0 ? fluid : fluid.substring(0, star);
                    Integer fid = fluidIds.get(name);
                    if (fid == null) {
                        fid = Integer.valueOf(nodes.items.size());
                        nodes.items.add(null);
                        nodes.damages.add(Integer.valueOf(-1));
                        fluidIds.put(name, fid);
                        fluidNames.add(name);
                    }
                    fluidOutputs.add(fid.intValue());
                }
            }
        }
        fluidStart[lineCount] = fluidOutputs.size;
        g.nodeCount = nodes.items.size();
        g.recipeCount = lineCount;
        g.slotCount = slotRecipe.size;
        g.defNode = defNode;
        g.nodeByItemDamage = nodes.byItem;
        g.wildcardByItem = nodes.wildcard;
        g.fluidNodeByName = fluidIds;
        g.fluidNames = fluidNames;
        g.machineTypes = machineTypes;
        g.recipeOutputNode = outputNode;
        g.recipeMachine = recipeMachine;
        g.recipeRemaining = remaining;
        g.recipeFluidStart = fluidStart;
        g.recipeFluidNodes = fluidOutputs.toArray();
        g.slotRecipe = slotRecipe.toArray();
        int[] starts = new int[g.nodeCount + 1];
        int edgeCount = edgeNode.size;
        for (int i = 0; i < edgeCount; i++) {
            int node = edgeNode.get(i);
            if (node >= 0 && node < g.nodeCount) {
                starts[node + 1]++;
            }
        }
        for (int i = 0; i < g.nodeCount; i++) {
            starts[i + 1] += starts[i];
        }
        int[] fill = Arrays.copyOf(starts, starts.length);
        int[] edgeSlots = new int[edgeCount];
        for (int i = 0; i < edgeCount; i++) {
            int node = edgeNode.get(i);
            if (node >= 0 && node < g.nodeCount) {
                edgeSlots[fill[node]++] = edgeSlot.get(i);
            }
        }
        g.nodeEdgeStart = starts;
        g.nodeEdgeSlot = edgeSlots;
        int[] wildcardOfNode = new int[g.nodeCount];
        Arrays.fill(wildcardOfNode, -1);
        for (int id = 0; id < g.nodeCount; id++) {
            Item item = nodes.items.get(id);
            if (item == null) {
                continue;
            }
            Integer wild = nodes.wildcard.get(item);
            if (wild != null) {
                wildcardOfNode[id] = wild.intValue();
            }
        }
        g.wildcardOfNode = wildcardOfNode;
        return g;
    }

    private static int itemNumber(String entry) {
        int star = entry.indexOf('*');
        String text = star < 0 ? entry : entry.substring(0, star);
        return Integer.parseInt(text.trim());
    }

    private int nodeOfKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return -1;
        }
        int[] numbers = numbersByKey.get(key);
        if (numbers != null && numbers.length > 0) {
            return graph.defNode[numbers[0]];
        }
        return graph.nodeId(key.getItem(), key.getDamage());
    }

    private static final class ClosureRun {

        final Graph graph;
        final boolean[] machineAllowed;
        final boolean[] reached;
        final int[] queue;
        int head;
        int tail;
        final int[] remaining;
        final boolean[] slotDone;
        final boolean[] activated;

        ClosureRun(Graph graph, boolean[] machineAllowed) {
            this.graph = graph;
            this.machineAllowed = machineAllowed;
            this.reached = new boolean[graph.nodeCount];
            this.queue = new int[graph.nodeCount];
            this.remaining = graph.recipeRemaining.clone();
            this.slotDone = new boolean[graph.slotCount];
            this.activated = new boolean[graph.recipeCount];
        }

        void mark(int node) {
            if (node < 0 || node >= graph.nodeCount || reached[node]) {
                return;
            }
            reached[node] = true;
            queue[tail++] = node;
            int wild = graph.wildcardOfNode[node];
            if (wild >= 0 && wild != node && !reached[wild]) {
                reached[wild] = true;
                queue[tail++] = wild;
            }
        }

        boolean allowed(int recipe) {
            int mid = graph.recipeMachine[recipe];
            return mid < 0 || (mid < machineAllowed.length && machineAllowed[mid]);
        }

        void activate(int recipe) {
            if (activated[recipe] || !allowed(recipe)) {
                return;
            }
            activated[recipe] = true;
            mark(graph.recipeOutputNode[recipe]);
            int start = graph.recipeFluidStart[recipe];
            int end = graph.recipeFluidStart[recipe + 1];
            for (int i = start; i < end; i++) {
                mark(graph.recipeFluidNodes[i]);
            }
        }

        void run(BooleanSupplier cancelled) {
            for (int i = 0; i < graph.recipeCount; i++) {
                if (remaining[i] == 0) {
                    activate(i);
                }
            }
            while (head < tail) {
                if (cancelled != null && (head & 2047) == 0 && cancelled.getAsBoolean()) {
                    throw new java.util.concurrent.CancellationException("order plan cancelled");
                }
                int node = queue[head++];
                int start = graph.nodeEdgeStart[node];
                int end = graph.nodeEdgeStart[node + 1];
                for (int e = start; e < end; e++) {
                    int slot = graph.nodeEdgeSlot[e];
                    if (slotDone[slot]) {
                        continue;
                    }
                    slotDone[slot] = true;
                    int recipe = graph.slotRecipe[slot];
                    if (activated[recipe] || !allowed(recipe)) {
                        continue;
                    }
                    remaining[recipe]--;
                    if (remaining[recipe] == 0) {
                        activate(recipe);
                    }
                }
            }
        }
    }

    private static void appendNodes(StringBuilder key, int[] nodes) {
        int[] copy = Arrays.copyOf(nodes, nodes.length);
        Arrays.sort(copy);
        for (int node : copy) {
            key.append(node)
                .append(',');
        }
    }

    @Override
    public synchronized Reachable computeReachable(Map<ItemKey, Long> stock, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, FluidStore fluids, PlanEnvironment environment, BooleanSupplier cancelled) {
        final Graph g = graph;
        PlanEnvironment env = environment == null ? PlanEnvironment.DEFAULT : environment;
        FluidStore fluidStore = fluids == null ? FluidStore.empty() : fluids;
        boolean[] machineAllowed = new boolean[g.machineTypes.size()];
        StringBuilder cacheKey = new StringBuilder(256);
        for (int i = 0; i < machineAllowed.length; i++) {
            machineAllowed[i] = env.canRunMachine(g.machineTypes.get(i));
            cacheKey.append(machineAllowed[i] ? '1' : '0');
        }
        cacheKey.append('|');
        int[] stockNodes = nodesOf(stock, true);
        int[] seedNodes = nodesOf(seedStock, true);
        int[] toolNodes = nodesOf(machineTools, false);
        appendNodes(cacheKey, stockNodes);
        cacheKey.append('|');
        appendNodes(cacheKey, seedNodes);
        cacheKey.append('|');
        appendNodes(cacheKey, toolNodes);
        cacheKey.append('|');
        int[] fluidNodes = new int[g.fluidNames.size()];
        for (int i = 0; i < g.fluidNames.size(); i++) {
            String name = g.fluidNames.get(i);
            Fluid fluid = this.fluids.get(name);
            if (fluid == null) {
                fluid = new Fluid(name);
                this.fluids.put(name, fluid);
            }
            long amount = fluidStore.getAmount(FluidKey.of(fluidStack(fluid, 1)));
            fluidNodes[i] = amount > 0L ? g.fluidNodeByName.get(name)
                .intValue() : -1;
            cacheKey.append(amount > 0L ? '1' : '0');
        }
        String key = cacheKey.toString();
        Reachable cached = reachCache.get(key);
        if (cached != null) {
            return cached;
        }
        ClosureRun run = new ClosureRun(g, machineAllowed);
        for (int node : stockNodes) {
            run.mark(node);
        }
        for (int node : seedNodes) {
            run.mark(node);
        }
        for (int node : toolNodes) {
            run.mark(node);
        }
        for (int node : fluidNodes) {
            run.mark(node);
        }
        run.run(cancelled);
        final boolean[] reached = run.reached;
        Reachable computed = new Reachable() {

            @Override
            public boolean contains(ItemKey key) {
                if (key == null || key.getItem() == null) {
                    return false;
                }
                int node = nodeOfKey(key);
                return node >= 0 && reached[node];
            }

            @Override
            public boolean containsTemplate(ItemStack template) {
                if (template == null || template.getItem() == null) {
                    return false;
                }
                int node;
                if (template.getItemDamage() == 32767) {
                    Integer wild = g.wildcardByItem.get(template.getItem());
                    node = wild == null ? -1 : wild.intValue();
                } else {
                    node = g.nodeId(template.getItem(), template.getItemDamage());
                }
                return node >= 0 && reached[node];
            }

            @Override
            public boolean containsFluid(FluidKey fluid) {
                if (fluid == null) {
                    return false;
                }
                Integer node = g.fluidNodeByName.get(fluid.getName());
                return node != null && reached[node.intValue()];
            }
        };
        reachCache.put(key, computed);
        return computed;
    }

    private int[] nodesOf(Map<ItemKey, Long> keys, boolean requireCount) {
        if (keys == null || keys.isEmpty()) {
            return new int[0];
        }
        int[] tmp = new int[keys.size()];
        int n = 0;
        for (Map.Entry<ItemKey, Long> entry : keys.entrySet()) {
            if (requireCount && (entry.getValue() == null || entry.getValue()
                .longValue() <= 0L)) {
                continue;
            }
            int node = nodeOfKey(entry.getKey());
            if (node >= 0) {
                tmp[n++] = node;
            }
        }
        return Arrays.copyOf(tmp, n);
    }

    private int[] nodesOf(Set<ItemKey> keys, boolean requireCount) {
        if (keys == null || keys.isEmpty()) {
            return new int[0];
        }
        int[] tmp = new int[keys.size()];
        int n = 0;
        for (ItemKey key : keys) {
            if (key == null) {
                continue;
            }
            int node = nodeOfKey(key);
            if (node >= 0) {
                tmp[n++] = node;
            }
        }
        return Arrays.copyOf(tmp, n);
    }

    public static String configuredFolder() {
        String value = System.getProperty("scc.real.recipes");
        if (value == null) {
            value = System.getenv("SCC_REAL_RECIPES");
        }
        return value == null || value.trim()
            .isEmpty() ? null : value.trim();
    }

    public static synchronized RealRecipes loadConfigured() {
        String folder = configuredFolder();
        if (folder == null) {
            throw new IllegalStateException(
                "scc.real.recipes is not set; pass -Dscc.real.recipes=<folder> to Gradle to run real recipe tests");
        }
        return load(Paths.get(folder));
    }

    public static synchronized RealRecipes load(Path folder) {
        String key = folder.toAbsolutePath()
            .normalize()
            .toString();
        RealRecipes loaded = LOADED.get(key);
        if (loaded == null) {
            loaded = new RealRecipes(Paths.get(key));
            LOADED.put(key, loaded);
        }
        return loaded;
    }

    public Path folder() {
        return folder;
    }
}
