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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.MissingKind;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipe;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeIndex;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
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
public final class RealRecipes implements RecipeSource {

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
    private final Map<List<String>, RecipeSource> sources = new HashMap<List<String>, RecipeSource>();
    private final Map<List<String>, MachineRecipeIndex> recordedIndexes = new HashMap<List<String>, MachineRecipeIndex>();
    private final boolean completeRecording;
    private final List<MachineRecipe> recordedModels = new ArrayList<MachineRecipe>();
    private final Map<String, List<MachineRecipe>> recordedModelsByType = new LinkedHashMap<String, List<MachineRecipe>>();
    private final List<MachineEnvEntry> machineEnvs = new ArrayList<MachineEnvEntry>();
    private final List<RecordedPlan> recordedPlans = new ArrayList<RecordedPlan>();
    private final List<RecordedPlanResult> recordedPlanResults = new ArrayList<RecordedPlanResult>();
    private Map<ItemKey, Long> recordedStock;
    private Map<ItemKey, Integer> recordedStockNumbers;
    private Map<String, List<ItemStack>> recordedOre;
    private final Table table;
    private int builtCount;

    /** One machine of the recorded player workshop for an age. */
    public static final class MachineEnvEntry {

        public final String age;
        public final String machineType;
        public final long voltage;
        public final boolean powered;

        MachineEnvEntry(String age, String machineType, long voltage, boolean powered) {
            this.age = age;
            this.machineType = machineType;
            this.voltage = voltage;
            this.powered = powered;
        }
    }

    /** One circuit the robot plans, in robot order. */
    public static final class RecordedPlan {

        public final String label;
        public final int targetNumber;
        public final int amount;
        public final String environmentAge;

        RecordedPlan(String label, int targetNumber, int amount, String environmentAge) {
            this.label = label;
            this.targetNumber = targetNumber;
            this.amount = amount;
            this.environmentAge = environmentAge;
        }
    }

    /** One step of the plan the robot recorded. */
    public static final class RecordedStep {

        public final int index;
        public final long times;
        public final int outputNumber;
        public final int outputCount;
        public final String machine;
        public final String recipeId;

        RecordedStep(int index, long times, int outputNumber, int outputCount, String machine, String recipeId) {
            this.index = index;
            this.times = times;
            this.outputNumber = outputNumber;
            this.outputCount = outputCount;
            this.machine = machine;
            this.recipeId = recipeId;
        }
    }

    /** The outcome the robot saw for one of its nine circuits. */
    public static final class RecordedPlanResult {

        public final String label;
        public final boolean possible;
        public final int stepCount;
        public final List<RecordedStep> steps;

        RecordedPlanResult(String label, boolean possible, int stepCount, List<RecordedStep> steps) {
            this.label = label;
            this.possible = possible;
            this.stepCount = stepCount;
            this.steps = Collections.unmodifiableList(new ArrayList<RecordedStep>(steps));
        }
    }

    public static final class Network {

        private final String name;
        private final List<String> machineTypes;
        private final Map<ItemKey, Long> stock;
        private final Map<ItemKey, Integer> stockNumbers;

        Network(String name, List<String> machineTypes, Map<ItemKey, Long> stock, Map<ItemKey, Integer> stockNumbers) {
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
        final boolean ifluid;
        final int capacity;
        final String fluidSpec;
        final int hasContainer;

        StackDef(String itemId, int damage, String nbtText, String name, int maxDamage, boolean damageable,
            int maxStack, String containerSpec, String itemClass) {
            this(
                itemId,
                damage,
                nbtText,
                name,
                maxDamage,
                damageable,
                maxStack,
                containerSpec,
                itemClass,
                false,
                0,
                "",
                -1);
        }

        StackDef(String itemId, int damage, String nbtText, String name, int maxDamage, boolean damageable,
            int maxStack, String containerSpec, String itemClass, boolean ifluid, int capacity, String fluidSpec,
            int hasContainer) {
            this.itemId = itemId;
            this.damage = damage;
            this.nbtText = nbtText;
            this.name = name;
            this.maxDamage = maxDamage;
            this.damageable = damageable;
            this.maxStack = maxStack;
            this.containerSpec = containerSpec;
            this.itemClass = itemClass;
            this.ifluid = ifluid;
            this.capacity = capacity;
            this.fluidSpec = fluidSpec;
            this.hasContainer = hasContainer;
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

    private static final class ContainerPresence {

        final int damage;
        final NBTTagCompound expectedTag;
        final boolean has;

        ContainerPresence(int damage, NBTTagCompound expectedTag, boolean has) {
            this.damage = damage;
            this.expectedTag = expectedTag;
            this.has = has;
        }
    }

    private static final class CapacityEntry {

        final int damage;
        final NBTTagCompound expectedTag;
        final int capacity;

        CapacityEntry(int damage, NBTTagCompound expectedTag, int capacity) {
            this.damage = damage;
            this.expectedTag = expectedTag;
            this.capacity = capacity;
        }
    }

    private static final class FluidEntry {

        final int damage;
        final NBTTagCompound expectedTag;
        final Fluid fluid;
        final int amount;
        final ItemStack empty;
        final int capacity;

        FluidEntry(int damage, NBTTagCompound expectedTag, Fluid fluid, int amount, ItemStack empty, int capacity) {
            this.damage = damage;
            this.expectedTag = expectedTag;
            this.fluid = fluid;
            this.amount = amount;
            this.empty = empty;
            this.capacity = capacity;
        }
    }

    /**
     * Stand-in item: original registry id, NBT tools with real wear, simple container items. Like
     * GregTech's MetaBaseItem, every stand-in also implements IFluidContainerItem with capacity 0
     * and no fluid unless a recorded container says otherwise; this catches tools being mistaken
     * for fluid containers.
     */
    static final class RealItem extends Item implements IFluidContainerItem {

        final String registryId;
        final String displayName;
        final Map<Integer, String> displayNames = new HashMap<Integer, String>();
        boolean gtTool;
        final Map<Long, Long> stepByDamage;
        final List<ContainerEntry> containers = new ArrayList<ContainerEntry>();
        final Map<Integer, List<ContainerEntry>> containersByDamage = new HashMap<Integer, List<ContainerEntry>>();
        final List<ContainerPresence> containerPresences = new ArrayList<ContainerPresence>();
        final Map<Integer, List<ContainerPresence>> presencesByDamage = new HashMap<Integer, List<ContainerPresence>>();
        final List<FluidEntry> fluidEntries = new ArrayList<FluidEntry>();
        final Map<Integer, List<FluidEntry>> fluidsByDamage = new HashMap<Integer, List<FluidEntry>>();
        final List<CapacityEntry> capacityEntries = new ArrayList<CapacityEntry>();
        final Map<Integer, List<CapacityEntry>> capacitiesByDamage = new HashMap<Integer, List<CapacityEntry>>();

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

        void addPresence(int damage, NBTTagCompound expectedTag, boolean has) {
            ContainerPresence presence = new ContainerPresence(damage, expectedTag, has);
            containerPresences.add(presence);
            List<ContainerPresence> list = presencesByDamage.get(Integer.valueOf(damage));
            if (list == null) {
                list = new ArrayList<ContainerPresence>(2);
                presencesByDamage.put(Integer.valueOf(damage), list);
            }
            list.add(presence);
        }

        void addCapacityEntry(int damage, NBTTagCompound expectedTag, int capacity) {
            CapacityEntry entry = new CapacityEntry(damage, expectedTag, capacity);
            capacityEntries.add(entry);
            List<CapacityEntry> list = capacitiesByDamage.get(Integer.valueOf(damage));
            if (list == null) {
                list = new ArrayList<CapacityEntry>(2);
                capacitiesByDamage.put(Integer.valueOf(damage), list);
            }
            list.add(entry);
        }

        void addFluidEntry(FluidEntry entry) {
            fluidEntries.add(entry);
            List<FluidEntry> list = fluidsByDamage.get(Integer.valueOf(entry.damage));
            if (list == null) {
                list = new ArrayList<FluidEntry>(2);
                fluidsByDamage.put(Integer.valueOf(entry.damage), list);
            }
            list.add(entry);
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            FluidEntry entry = findFluidEntry(container);
            return entry == null || entry.fluid == null || entry.amount <= 0 ? null
                : fluidStack(entry.fluid, entry.amount);
        }

        @Override
        public int getCapacity(ItemStack container) {
            CapacityEntry capacity = findCapacity(container);
            if (capacity != null) {
                return capacity.capacity;
            }
            FluidEntry entry = findFluidEntry(container);
            if (entry != null && entry.capacity > 0) {
                return entry.capacity;
            }
            return 0;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
            FluidEntry entry = findFluidEntry(container);
            if (entry == null || entry.fluid == null || entry.amount <= 0 || maxDrain <= 0) {
                return null;
            }
            int amount = Math.min(maxDrain, entry.amount);
            if (doDrain && container != null && entry.empty != null && container.getItem() == entry.empty.getItem()) {
                container.setItemDamage(entry.empty.getItemDamage());
                container.stackTagCompound = entry.empty.stackTagCompound == null ? null
                    : (NBTTagCompound) entry.empty.stackTagCompound.copy();
            }
            return fluidStack(entry.fluid, amount);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            if (stack == null) {
                return false;
            }
            ContainerPresence presence = findPresence(stack);
            if (presence != null) {
                return presence.has;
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

        private ContainerPresence findPresence(ItemStack stack) {
            List<ContainerPresence> entries = presencesByDamage.get(Integer.valueOf(stack.getItemDamage()));
            if (entries == null) {
                return null;
            }
            NBTTagCompound tag = stack.stackTagCompound;
            ContainerPresence fallback = null;
            for (int i = 0; i < entries.size(); i++) {
                ContainerPresence entry = entries.get(i);
                if (entry.expectedTag == null) {
                    if (fallback == null) {
                        fallback = entry;
                    }
                } else if (entry.expectedTag.equals(tag)) {
                    return entry;
                }
            }
            return fallback;
        }

        private CapacityEntry findCapacity(ItemStack stack) {
            if (stack == null) {
                return null;
            }
            List<CapacityEntry> entries = capacitiesByDamage.get(Integer.valueOf(stack.getItemDamage()));
            if (entries == null) {
                return null;
            }
            NBTTagCompound tag = stack.stackTagCompound;
            CapacityEntry fallback = null;
            for (int i = 0; i < entries.size(); i++) {
                CapacityEntry entry = entries.get(i);
                if (entry.expectedTag == null) {
                    if (fallback == null) {
                        fallback = entry;
                    }
                } else if (entry.expectedTag.equals(tag)) {
                    return entry;
                }
            }
            return fallback;
        }

        private FluidEntry findFluidEntry(ItemStack stack) {
            if (stack == null) {
                return null;
            }
            List<FluidEntry> entries = fluidsByDamage.get(Integer.valueOf(stack.getItemDamage()));
            if (entries == null) {
                return null;
            }
            NBTTagCompound tag = stack.stackTagCompound;
            FluidEntry fallback = null;
            for (int i = 0; i < entries.size(); i++) {
                FluidEntry entry = entries.get(i);
                if (entry.expectedTag == null) {
                    if (fallback == null) {
                        fallback = entry;
                    }
                } else if (entry.expectedTag.equals(tag)) {
                    return entry;
                }
            }
            return fallback;
        }

        private ItemStack findContainer(ItemStack stack) {
            List<ContainerEntry> entries = containersByDamage.get(Integer.valueOf(stack.getItemDamage()));
            if (entries == null) {
                return null;
            }
            NBTTagCompound tag = stack.stackTagCompound;
            ContainerEntry fallback = null;
            for (int i = 0; i < entries.size(); i++) {
                ContainerEntry entry = entries.get(i);
                if (entry.expectedTag == null) {
                    if (fallback == null) {
                        fallback = entry;
                    }
                } else if (entry.expectedTag.equals(tag)) {
                    return entry.result;
                }
            }
            return fallback == null ? null : fallback.result;
        }

        private ItemStack wearOnce(ItemStack stack) {
            NBTTagCompound tag = stack.stackTagCompound == null ? null : (NBTTagCompound) stack.stackTagCompound.copy();
            if (tag == null || !tag.hasKey("GT.ToolStats", 10)) {
                // Like the real GT tool item: a bare placeholder stack without material NBT has
                // no usable container result (ToolLogic treats it as a template to resolve).
                return null;
            }
            Long step = stepByDamage.get(Long.valueOf(stack.getItemDamage()));
            if (step == null) {
                // No tool of this type gave anything back in the recording: electric tools without charge.
                return null;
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
            boolean ifluid = p.length > 8 && "1".equals(p[8].trim());
            int capacity = 0;
            if (p.length > 9) {
                try {
                    capacity = Integer.parseInt(p[9].trim());
                } catch (NumberFormatException ignored) {
                    capacity = 0;
                }
            }
            String fluidSpec = p.length > 10 ? p[10].trim() : "";
            int hasContainer = -1;
            if (p.length > 11) {
                try {
                    hasContainer = Integer.parseInt(p[11].trim());
                } catch (NumberFormatException ignored) {
                    hasContainer = -1;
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
                p[7].trim(),
                ifluid,
                capacity,
                fluidSpec,
                hasContainer);
            defs.add(def);
            RealItem item = item(def.itemId, def.name);
            item.setMaxStackSize(def.maxStack);
            if (maxDamage > 0 && item.getMaxDamage() == 0) {
                item.setMaxDamage(maxDamage);
            }
            if (def.name != null && !def.name.isEmpty()) {
                item.displayNames.putIfAbsent(Integer.valueOf(damage), def.name);
            }
            if (def.name != null && !def.name.isEmpty() && !numberByName.containsKey(def.name) && damage == 0) {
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
                values[j] = list.get(j)
                    .intValue();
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
                && parsed.nbtText != null
                && parsed.nbtText.contains("GT.ToolStats")) {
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
            ContainerEntry entry = new ContainerEntry(def.damage, expected, result);
            item.containers.add(entry);
            List<ContainerEntry> sameDamage = item.containersByDamage.get(Integer.valueOf(def.damage));
            if (sameDamage == null) {
                sameDamage = new ArrayList<ContainerEntry>(2);
                item.containersByDamage.put(Integer.valueOf(def.damage), sameDamage);
            }
            sameDamage.add(entry);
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

        // Behaviours recorded by the complete recorder: explicit hasContainer flag and fluid
        // container contents (including the empty container stack number).
        for (int i = 0; i < defs.size(); i++) {
            StackDef def = defs.get(i);
            RealItem item = itemsById.get(def.itemId);
            if (item == null) {
                continue;
            }
            if (def.hasContainer >= 0 && !item.gtTool) {
                item.addPresence(def.damage, parseNbtOrNull(def.nbtText), def.hasContainer == 1);
            }
            if (def.capacity > 0) {
                item.addCapacityEntry(def.damage, parseNbtOrNull(def.nbtText), def.capacity);
            }
            if (def.fluidSpec != null && !def.fluidSpec.isEmpty() && !"-".equals(def.fluidSpec)) {
                String[] parts = def.fluidSpec.split("\\*", -1);
                if (parts.length >= 4) {
                    int amount;
                    int emptyNumber;
                    try {
                        amount = Integer.parseInt(parts[1].trim());
                        emptyNumber = Integer.parseInt(parts[2].trim());
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    if (amount <= 0 || parts[0].trim()
                        .isEmpty()) {
                        continue;
                    }
                    Fluid fluid = recordedFluid(parts[0].trim());
                    ItemStack empty = emptyNumber >= 0 ? stackInternal(emptyNumber, 1) : null;
                    item.addFluidEntry(
                        new FluidEntry(def.damage, parseNbtOrNull(def.nbtText), fluid, amount, empty, def.capacity));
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
        this.completeRecording = Files.exists(folder.resolve("modelos.tsv.gz"));
        if (Files.exists(folder.resolve("redes.tsv"))) {
            readNetworks(folder.resolve("redes.tsv"));
        }
        if (completeRecording) {
            readRecordedModels(folder.resolve("modelos.tsv.gz"));
            readRecordedMetadata(folder);
        }
        this.table = new Table();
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
            register(created, NEXT_ITEM_ID.getAndIncrement(), "real:" + id + "_" + NEXT_NAME.incrementAndGet());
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
            ItemKey key = key(
                entry.getKey()
                    .intValue());
            Long current = stock.get(key);
            stock.put(
                key,
                Long.valueOf(
                    (current == null ? 0L : current.longValue()) + entry.getValue()
                        .longValue()));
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
                    networks
                        .put(currentName, buildNetwork(currentName, currentMachines, currentCounts, currentNumbers));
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
                currentCounts
                    .put(Integer.valueOf(number), Long.valueOf((prev == null ? 0L : prev.longValue()) + count));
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
            int number = entry.getKey()
                .intValue();
            ItemKey key = key(number);
            Long prev = stock.get(key);
            stock.put(
                key,
                Long.valueOf(
                    (prev == null ? 0L : prev.longValue()) + entry.getValue()
                        .longValue()));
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
        return Integer.parseInt(
            output.substring(star + 1)
                .trim());
    }

    /** A machine recipe as the mod reads it, or null when nothing goes in. */
    private TaughtRecipe taughtRecipe(int lineIndex) {
        String[] p = Arrays.copyOf(recipeLines[lineIndex].split("\t", -1), 6);
        List<RecipeIngredient> all = new ArrayList<RecipeIngredient>(machineIngredients(p[2]));
        List<RecipeFluid> fluidIn = recipeFluids(p[4]);
        if (all.isEmpty() && fluidIn.isEmpty()) {
            return null;
        }
        ItemKey circuit = null;
        for (RecipeIngredient tool : toolIngredients(p[3])) {
            if (circuit == null && isCircuit(tool.item())) {
                circuit = tool.item();
            } else {
                all.add(tool);
            }
        }
        ItemStack output = stackInternal(outputNumber(p[1]), 1);
        return new TaughtRecipe(
            "real:" + lineIndex,
            p[0].trim(),
            ItemKey.of(output),
            outputCount(p[1]),
            all,
            fluidIn,
            null,
            recipeFluids(p[5]),
            false,
            circuit,
            null,
            -1,
            -1);
    }

    private static boolean isCircuit(ItemKey key) {
        return "gregtech:gt.integrated_circuit".equals(((RealItem) key.getItem()).registryId);
    }

    private CraftRecipe buildRecipe(int lineIndex) {
        CraftRecipe existing = builtRecipes[lineIndex];
        if (existing != null) {
            return existing;
        }
        String line = recipeLines[lineIndex];
        String[] raw = line.split("\t", -1);
        String[] p = new String[6];
        Arrays.fill(p, "");
        System.arraycopy(raw, 0, p, 0, Math.min(raw.length, p.length));
        String machine = p[0].trim();
        int outNumber = outputNumber(p[1]);
        int outCount = outputCount(p[1]);
        ItemStack output = stackInternal(outNumber, outCount);
        String id = completeRecording && raw.length > 6
            && !raw[6].trim()
                .isEmpty() ? raw[6].trim() : "real:" + lineIndex;
        CraftRecipe recipe;
        if ("mesa".equals(machine)) {
            List<Ingredient> ingredients = tableIngredients(p[2]);
            if (ingredients.isEmpty()) {
                throw new IllegalArgumentException("table recipe without ingredients: " + line);
            }
            recipe = CraftRecipe.of(output, ingredients, id);
        } else {
            recipe = MachineRecipes.toCraftRecipe(taughtRecipe(lineIndex));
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
        return FluidKey.of(fluidStack(recordedFluid(name), 1));
    }

    private Fluid recordedFluid(String name) {
        Fluid fluid = fluids.get(name);
        if (fluid == null) {
            fluid = new Fluid(name);
            fluids.put(name, fluid);
        }
        return fluid;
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

    /**
     * The recipes a network really has in the game: the table recipes and those of its own machines,
     * put together by the classes the mod itself uses.
     */
    public synchronized RecipeSource source(Network network) {
        List<String> machines = new ArrayList<String>(network.machineTypes());
        Collections.sort(machines);
        RecipeSource source = sources.get(machines);
        if (source == null) {
            List<TaughtRecipe> taught = new ArrayList<TaughtRecipe>();
            for (int line = 0; line < recipeLines.length; line++) {
                if (machines.contains(recipeLines[line].substring(0, recipeLines[line].indexOf('\t')))) {
                    TaughtRecipe recipe = taughtRecipe(line);
                    if (recipe != null) {
                        taught.add(recipe);
                    }
                }
            }
            source = new MachineRecipeSource(table, MachineRecipeIndex.of(taught));
            sources.put(machines, source);
        }
        return source;
    }

    /** The network's real recipes plus extra fixtures (for example fluid-only recipes). */
    public synchronized RecipeSource sourceWith(Network network, List<TaughtRecipe> extra) {
        List<String> machines = new ArrayList<String>(network.machineTypes());
        Collections.sort(machines);
        List<TaughtRecipe> taught = new ArrayList<TaughtRecipe>();
        for (int line = 0; line < recipeLines.length; line++) {
            if (machines.contains(recipeLines[line].substring(0, recipeLines[line].indexOf('\t')))) {
                TaughtRecipe recipe = taughtRecipe(line);
                if (recipe != null) {
                    taught.add(recipe);
                }
            }
        }
        if (extra != null) {
            for (TaughtRecipe recipe : extra) {
                if (recipe != null) {
                    taught.add(recipe);
                }
            }
        }
        return new MachineRecipeSource(table, MachineRecipeIndex.of(taught));
    }

    /** A plan as an order of the player asks for it. */
    public CraftPlan plan(String networkName, ItemKey target, int amount, FluidStore fluids) {
        Network network = network(networkName);
        return OrderPlanning.planCraft(
            target.toStack(1),
            amount,
            network.stock(),
            source(network),
            fluids,
            FluidOption.AUTO,
            network.stock(),
            Collections.<ItemKey>emptySet(),
            new HashSet<String>(network.machineTypes()),
            RecipeChoices.NONE,
            environment(network),
            null);
    }

    /** One powered LV machine of every type of the network. */
    public static PlanEnvironment environment(Network network) {
        PlanEnvironment.Builder builder = PlanEnvironment.builder()
            .noMachines();
        for (String machine : network.machineTypes()) {
            builder.machine(machine, 1, 32L, true);
        }
        return builder.build();
    }

    /** Raw material by the English name, because the recording has no ore dictionary. */
    private static boolean rawDisplayName(String name) {
        if (name == null || name.startsWith("Small Pile") || name.startsWith("Tiny Pile")) {
            return false;
        }
        return name.endsWith("Ingot") || name.endsWith("Dust")
            || name.endsWith("Ore")
            || name.endsWith("Wood")
            || name.endsWith("Sand")
            || name.endsWith("Gravel")
            || name.endsWith("Cobblestone")
            || name.endsWith("Diamond")
            || name.endsWith("Emerald")
            || name.endsWith("Redstone");
    }

    /** The table recipes alone, listed like the prepared recipe cache of the mod. */
    private final class Table implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> byOutput = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        private final Map<Item, List<ItemKey>> byItem;
        private final Map<Item, Map<Integer, List<ItemKey>>> byItemDamage;
        private final Map<ItemKey, MissingKind> missingCache = new java.util.concurrent.ConcurrentHashMap<ItemKey, MissingKind>();
        private final Map<Item, Map<Integer, Boolean>> madeElsewhereCache = new HashMap<Item, Map<Integer, Boolean>>();

        Table() {
            for (int line = 0; line < recipeLines.length; line++) {
                if (!recipeLines[line].startsWith("mesa\t")) {
                    continue;
                }
                CraftRecipe recipe = buildRecipe(line);
                List<CraftRecipe> list = byOutput.get(recipe.getOutputKey());
                if (list == null) {
                    list = new ArrayList<CraftRecipe>(2);
                    byOutput.put(recipe.getOutputKey(), list);
                }
                list.add(recipe);
            }
            byItem = RecipeSource.keysByItem(byOutput.keySet());
            byItemDamage = RecipeSource.keysByItemDamage(byOutput.keySet());
        }

        @Override
        public Set<ItemKey> outputKeys() {
            return byOutput.keySet();
        }

        @Override
        public MissingKind missingKind(ItemKey key) {
            if (key == null) {
                return MissingKind.UNKNOWN;
            }
            MissingKind cached = missingCache.get(key);
            if (cached != null) {
                return cached;
            }
            MissingKind named = missingKindByName(key);
            if (named == MissingKind.SYMBOL) {
                missingCache.put(key, named);
                return named;
            }
            if (named != MissingKind.RAW) {
                Item item = key.getItem();
                String displayName;
                if (item instanceof RealItem) {
                    RealItem realItem = (RealItem) item;
                    String namedDamage = realItem.displayNames.get(Integer.valueOf(key.getDamage()));
                    displayName = namedDamage != null && !namedDamage.isEmpty() ? namedDamage : realItem.displayName;
                } else {
                    displayName = key.toStack(1)
                        .getDisplayName();
                }
                if (rawDisplayName(displayName)) {
                    missingCache.put(key, MissingKind.RAW);
                    return MissingKind.RAW;
                }
            }
            // Like the game, which looks through the lists of the machines this network does not have.
            if (madeElsewhere(key)) {
                missingCache.put(key, MissingKind.MADE_ELSEWHERE);
                return MissingKind.MADE_ELSEWHERE;
            }
            MissingKind kind = named == null ? MissingKind.UNKNOWN : named;
            MissingKind previous = missingCache.putIfAbsent(key, kind);
            return previous == null ? kind : previous;
        }

        private boolean madeElsewhere(ItemKey key) {
            Item item = key.getItem();
            Map<Integer, Boolean> byDamage = madeElsewhereCache.get(item);
            if (byDamage == null) {
                byDamage = new HashMap<Integer, Boolean>(4);
                madeElsewhereCache.put(item, byDamage);
            }
            Integer damage = Integer.valueOf(key.getDamage());
            Boolean cached = byDamage.get(damage);
            if (cached != null) {
                return cached.booleanValue();
            }
            boolean found = false;
            Map<Integer, List<ItemKey>> allDamage = keysByItemDamage.get(item);
            List<ItemKey> sameDamage = allDamage == null ? null : allDamage.get(damage);
            if (sameDamage != null) {
                for (ItemKey same : sameDamage) {
                    int[] numbers = numbersByKey.get(same);
                    if (numbers == null) {
                        continue;
                    }
                    for (int number : numbers) {
                        if (outputOffsets[number] < outputOffsets[number + 1]) {
                            found = true;
                            break;
                        }
                    }
                    if (found) {
                        break;
                    }
                }
            }
            byDamage.put(damage, Boolean.valueOf(found));
            return found;
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> found = byOutput.get(output);
            return found == null ? Collections.<CraftRecipe>emptyList() : found;
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            List<ItemKey> keys;
            if (pattern.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
                keys = byItem.get(pattern.getItem());
            } else {
                Map<Integer, List<ItemKey>> byDamage = byItemDamage.get(pattern.getItem());
                keys = byDamage == null ? null : byDamage.get(Integer.valueOf(pattern.getItemDamage()));
            }
            if (keys != null) {
                for (ItemKey key : keys) {
                    if (RecipeSource.patternMatches(pattern, key)) {
                        result.addAll(byOutput.get(key));
                    }
                }
            }
            return result;
        }
    }

    /** True when this folder is a complete recording with models, environment and plan files. */
    public boolean completeRecording() {
        return completeRecording;
    }

    /** True when the configured folder is the extended complete recording (without opening it). */
    public static boolean configuredCompleteFolder() {
        String folder = configuredFolder();
        return folder != null && Files.exists(
            Paths.get(folder)
                .resolve("modelos.tsv.gz"));
    }

    public int recordedModelCount() {
        return recordedModels.size();
    }

    public List<MachineEnvEntry> recordedMachines() {
        return Collections.unmodifiableList(new ArrayList<MachineEnvEntry>(machineEnvs));
    }

    public List<String> recordedAges() {
        List<String> ages = new ArrayList<String>();
        for (MachineEnvEntry entry : machineEnvs) {
            if (!ages.contains(entry.age)) {
                ages.add(entry.age);
            }
        }
        return ages;
    }

    public List<String> machineTypesForAge(String age) {
        List<String> types = new ArrayList<String>();
        for (MachineEnvEntry entry : machineEnvs) {
            if (age.equals(entry.age) && !types.contains(entry.machineType)) {
                types.add(entry.machineType);
            }
        }
        return types;
    }

    public PlanEnvironment environmentForAge(String age) {
        PlanEnvironment.Builder builder = PlanEnvironment.builder()
            .onlyGivenMachines();
        for (MachineEnvEntry entry : machineEnvs) {
            if (age.equals(entry.age)) {
                builder.machine(entry.machineType, 1, entry.voltage, entry.powered);
            }
        }
        return builder.build();
    }

    public List<RecordedPlan> recordedPlans() {
        return Collections.unmodifiableList(new ArrayList<RecordedPlan>(recordedPlans));
    }

    public List<RecordedPlanResult> recordedPlanResults() {
        return Collections.unmodifiableList(new ArrayList<RecordedPlanResult>(recordedPlanResults));
    }

    public Map<ItemKey, Long> recordedStock() {
        loadRecordedStock();
        return Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(recordedStock));
    }

    public Map<ItemKey, Integer> recordedStockNumbers() {
        loadRecordedStock();
        return Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Integer>(recordedStockNumbers));
    }

    /** Ore dictionary rows written by the recorder, as copies of the recorded stacks. */
    public Map<String, List<ItemStack>> recordedOreDictionary() {
        loadRecordedOre();
        Map<String, List<ItemStack>> copy = new LinkedHashMap<String, List<ItemStack>>();
        for (Map.Entry<String, List<ItemStack>> entry : recordedOre.entrySet()) {
            List<ItemStack> stacks = new ArrayList<ItemStack>(
                entry.getValue()
                    .size());
            for (ItemStack stack : entry.getValue()) {
                stacks.add(stack.copy());
            }
            copy.put(entry.getKey(), Collections.unmodifiableList(stacks));
        }
        return Collections.unmodifiableMap(copy);
    }

    private void loadRecordedOre() {
        if (recordedOre != null) {
            return;
        }
        Map<String, List<ItemStack>> ore = new LinkedHashMap<String, List<ItemStack>>();
        Path path = folder.resolve("oredict.tsv");
        if (Files.exists(path)) {
            for (String line : readLines(path, false)) {
                if (line.trim()
                    .isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\t", -1);
                if (p.length < 1 || p[0].trim()
                    .isEmpty()) {
                    continue;
                }
                String name = p[0].trim();
                List<ItemStack> stacks = new ArrayList<ItemStack>();
                if (p.length > 1 && !p[1].trim()
                    .isEmpty()) {
                    for (String entry : p[1].split(";")) {
                        if (entry.isEmpty()) {
                            continue;
                        }
                        String[] pair = splitItemAmount(entry);
                        try {
                            int number = Integer.parseInt(pair[0].trim());
                            int count = Integer.parseInt(pair[1].trim());
                            if (count > 0 && number >= 0 && number < defs.size()) {
                                stacks.add(stackInternal(number, count));
                            }
                        } catch (NumberFormatException ignored) {
                            // malformed ore entry
                        }
                    }
                }
                ore.put(name, Collections.unmodifiableList(stacks));
            }
        }
        recordedOre = ore;
    }

    /** Machine models for exactly these machine types, in the order the robot uses them. */
    public MachineRecipeIndex recordedModelsFor(List<String> machineTypes) {
        List<String> key = new ArrayList<String>(machineTypes);
        MachineRecipeIndex index = recordedIndexes.get(key);
        if (index == null) {
            List<MachineRecipe> selected = new ArrayList<MachineRecipe>();
            for (String type : key) {
                List<MachineRecipe> models = recordedModelsByType.get(type);
                if (models != null) {
                    selected.addAll(models);
                }
            }
            index = MachineRecipeIndex.ofModels(selected);
            recordedIndexes.put(key, index);
        }
        return index;
    }

    public RecipeSource sourceForMachines(List<String> machineTypes) {
        return new MachineRecipeSource(table, recordedModelsFor(machineTypes));
    }

    private void loadRecordedStock() {
        if (recordedStock != null) {
            return;
        }
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Integer> numbers = new LinkedHashMap<ItemKey, Integer>();
        Path path = folder.resolve("estoque.tsv");
        if (Files.exists(path)) {
            for (String line : readLines(path, false)) {
                if (line.trim()
                    .isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\t", -1);
                if (p.length < 2) {
                    continue;
                }
                int number;
                long count;
                try {
                    number = Integer.parseInt(p[0].trim());
                    count = Long.parseLong(p[1].trim());
                } catch (NumberFormatException ignored) {
                    continue;
                }
                ItemKey key = key(number);
                Long previous = stock.get(key);
                stock.put(key, Long.valueOf((previous == null ? 0L : previous.longValue()) + count));
                if (!numbers.containsKey(key)) {
                    numbers.put(key, Integer.valueOf(number));
                }
            }
        }
        recordedStock = stock;
        recordedStockNumbers = numbers;
    }

    private void readRecordedMetadata(Path folder) {
        Path machinesPath = folder.resolve("maquinas.tsv");
        if (Files.exists(machinesPath)) {
            for (String line : readLines(machinesPath, false)) {
                if (line.trim()
                    .isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\t", -1);
                if (p.length < 4) {
                    continue;
                }
                long voltage;
                try {
                    voltage = Long.parseLong(p[2].trim());
                } catch (NumberFormatException ignored) {
                    voltage = 32L;
                }
                machineEnvs.add(new MachineEnvEntry(p[0].trim(), p[1].trim(), voltage, !"0".equals(p[3].trim())));
            }
        }
        Path plansPath = folder.resolve("circuitos.tsv");
        if (Files.exists(plansPath)) {
            for (String line : readLines(plansPath, false)) {
                if (line.trim()
                    .isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\t", -1);
                if (p.length < 5 || !"circuito".equals(p[0])) {
                    continue;
                }
                try {
                    recordedPlans.add(
                        new RecordedPlan(
                            p[1],
                            Integer.parseInt(p[2].trim()),
                            Integer.parseInt(p[3].trim()),
                            p[4].trim()));
                } catch (NumberFormatException ignored) {
                    // malformed plan line
                }
            }
        }
        Path resultsPath = folder.resolve("planos.tsv");
        if (Files.exists(resultsPath)) {
            Map<String, Boolean> possible = new LinkedHashMap<String, Boolean>();
            Map<String, Integer> expectedSteps = new LinkedHashMap<String, Integer>();
            Map<String, List<RecordedStep>> steps = new LinkedHashMap<String, List<RecordedStep>>();
            for (String line : readLines(resultsPath, false)) {
                if (line.trim()
                    .isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\t", -1);
                try {
                    if ("resultado".equals(p[0]) && p.length >= 5) {
                        String label = p[1];
                        possible.put(label, "1".equals(p[3].trim()));
                        expectedSteps.put(label, Integer.valueOf(Integer.parseInt(p[4].trim())));
                        if (!steps.containsKey(label)) {
                            steps.put(label, new ArrayList<RecordedStep>());
                        }
                    } else if ("passo".equals(p[0]) && p.length >= 8) {
                        String label = p[1];
                        RecordedStep step = new RecordedStep(
                            Integer.parseInt(p[2].trim()),
                            Long.parseLong(p[3].trim()),
                            Integer.parseInt(p[4].trim()),
                            Integer.parseInt(p[5].trim()),
                            p[6],
                            p[7]);
                        List<RecordedStep> list = steps.get(label);
                        if (list == null) {
                            list = new ArrayList<RecordedStep>();
                            steps.put(label, list);
                        }
                        list.add(step);
                    }
                } catch (NumberFormatException ignored) {
                    // malformed result line
                }
            }
            for (Map.Entry<String, Boolean> entry : possible.entrySet()) {
                String label = entry.getKey();
                List<RecordedStep> list = steps.get(label);
                int count = expectedSteps.containsKey(label) ? expectedSteps.get(label)
                    .intValue() : (list == null ? 0 : list.size());
                recordedPlanResults.add(
                    new RecordedPlanResult(
                        label,
                        entry.getValue()
                            .booleanValue(),
                        count,
                        list == null ? Collections.<RecordedStep>emptyList() : list));
            }
        }
    }

    private void readRecordedModels(Path path) {
        List<String> lines = readLines(path, true);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.trim()
                .isEmpty()) {
                continue;
            }
            try {
                MachineRecipe model = parseModel(line);
                recordedModels.add(model);
                List<MachineRecipe> list = recordedModelsByType.get(model.machineType());
                if (list == null) {
                    list = new ArrayList<MachineRecipe>();
                    recordedModelsByType.put(model.machineType(), list);
                }
                list.add(model);
            } catch (RuntimeException e) {
                throw new RuntimeException("Could not parse machine model line " + (i + 1) + ": " + e.getMessage(), e);
            }
        }
    }

    private MachineRecipe parseModel(String line) {
        String[] p = line.split("\t", -1);
        if (p.length < 12) {
            throw new IllegalArgumentException("expected 12 columns, got " + p.length);
        }
        String machineType = p[0].trim();
        String mapName = p[1];
        int ordinal = Integer.parseInt(p[2].trim());
        boolean hidden = "1".equals(p[3].trim());
        int duration = Integer.parseInt(p[4].trim());
        int euT = Integer.parseInt(p[5].trim());
        int specialValue = Integer.parseInt(p[6].trim());
        ItemKey special = "-".equals(p[7].trim()) || p[7].trim()
            .isEmpty() ? null : key(Integer.parseInt(p[7].trim()));
        MachineRecipe.ItemOutput[] itemOutputs = parseModelItemOutputs(p[8]);
        MachineRecipe.FluidOutput[] fluidOutputs = parseModelFluidOutputs(p[9]);
        MachineRecipe.ItemInput[] itemInputs = parseModelItemInputs(p[10]);
        MachineRecipe.FluidInput[] fluidInputs = parseModelFluidInputs(p[11]);
        return new MachineRecipe(
            machineType,
            mapName,
            ordinal,
            itemInputs,
            fluidInputs,
            itemOutputs,
            fluidOutputs,
            hidden,
            duration,
            euT,
            specialValue,
            special);
    }

    private MachineRecipe.ItemInput[] parseModelItemInputs(String column) {
        List<MachineRecipe.ItemInput> result = new ArrayList<MachineRecipe.ItemInput>();
        if (column == null || column.isEmpty()) {
            return new MachineRecipe.ItemInput[0];
        }
        for (String slotText : column.split(";", -1)) {
            if (slotText.isEmpty()) {
                continue;
            }
            String[] parts = slotText.split(":", 3);
            if (parts.length != 3) {
                throw new IllegalArgumentException("item input slot: " + slotText);
            }
            boolean tool = "T".equals(parts[0]);
            int slot = Integer.parseInt(parts[1].trim());
            String[] choices = parts[2].split("\\|", -1);
            ItemKey[] items = new ItemKey[choices.length];
            int[] counts = new int[choices.length];
            for (int i = 0; i < choices.length; i++) {
                String[] pair = splitItemAmount(choices[i]);
                items[i] = key(Integer.parseInt(pair[0]));
                counts[i] = Integer.parseInt(pair[1]);
            }
            result.add(new MachineRecipe.ItemInput(items, counts, tool, slot));
        }
        return result.toArray(new MachineRecipe.ItemInput[result.size()]);
    }

    private MachineRecipe.FluidInput[] parseModelFluidInputs(String column) {
        List<MachineRecipe.FluidInput> result = new ArrayList<MachineRecipe.FluidInput>();
        if (column == null || column.isEmpty()) {
            return new MachineRecipe.FluidInput[0];
        }
        for (String slotText : column.split(";", -1)) {
            if (slotText.isEmpty()) {
                continue;
            }
            int colon = slotText.indexOf(':');
            if (colon < 0) {
                throw new IllegalArgumentException("fluid input slot: " + slotText);
            }
            int slot = Integer.parseInt(
                slotText.substring(0, colon)
                    .trim());
            String[] choices = slotText.substring(colon + 1)
                .split("\\|", -1);
            FluidKey[] fluids = new FluidKey[choices.length];
            int[] amounts = new int[choices.length];
            for (int i = 0; i < choices.length; i++) {
                String choice = choices[i];
                int star = choice.lastIndexOf('*');
                if (star <= 0) {
                    throw new IllegalArgumentException("fluid input choice: " + choice);
                }
                fluids[i] = fluidKey(choice.substring(0, star));
                amounts[i] = Integer.parseInt(
                    choice.substring(star + 1)
                        .trim());
            }
            result.add(new MachineRecipe.FluidInput(fluids, amounts, slot));
        }
        return result.toArray(new MachineRecipe.FluidInput[result.size()]);
    }

    private MachineRecipe.ItemOutput[] parseModelItemOutputs(String column) {
        List<MachineRecipe.ItemOutput> result = new ArrayList<MachineRecipe.ItemOutput>();
        if (column == null || column.isEmpty()) {
            return new MachineRecipe.ItemOutput[0];
        }
        for (String entry : column.split(";", -1)) {
            if (entry.isEmpty()) {
                continue;
            }
            String[] parts = entry.split("\\*", -1);
            if (parts.length != 3) {
                throw new IllegalArgumentException("item output: " + entry);
            }
            result.add(
                new MachineRecipe.ItemOutput(
                    key(Integer.parseInt(parts[0].trim())),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())));
        }
        return result.toArray(new MachineRecipe.ItemOutput[result.size()]);
    }

    private MachineRecipe.FluidOutput[] parseModelFluidOutputs(String column) {
        List<MachineRecipe.FluidOutput> result = new ArrayList<MachineRecipe.FluidOutput>();
        if (column == null || column.isEmpty()) {
            return new MachineRecipe.FluidOutput[0];
        }
        for (String entry : column.split(";", -1)) {
            if (entry.isEmpty()) {
                continue;
            }
            String[] parts = entry.split("\\*", -1);
            if (parts.length != 3) {
                throw new IllegalArgumentException("fluid output: " + entry);
            }
            result.add(
                new MachineRecipe.FluidOutput(
                    fluidKey(parts[0]),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())));
        }
        return result.toArray(new MachineRecipe.FluidOutput[result.size()]);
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
