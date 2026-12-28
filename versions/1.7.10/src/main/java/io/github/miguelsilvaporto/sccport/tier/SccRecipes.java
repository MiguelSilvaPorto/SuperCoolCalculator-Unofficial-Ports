package io.github.miguelsilvaporto.sccport.tier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * The crafting-table recipe table of the port, in one place and switchable recipe by recipe.
 *
 * Every recipe is a 1.7.10 translation of a Super Cool Calculator 1.7.3 recipe JSON (MIT,
 * XxRonaldxX) whose ingredients and output exist in the port. Recipes that need Star Forge items
 * or blocks reserved by other tasks are intentionally kept out of this table; see
 * {@link TierItems#noCraftingTableReason(Item)}, {@link StarAnvilUpgrade} and
 * {@code docs/research/upgrades-recipes.md}.
 *
 * Vanilla ingredients are resolved lazily when {@link #register(Configuration, Item, Item)} runs,
 * so tests can inspect the table without bootstrapping the Minecraft registry.
 */
public final class SccRecipes {

    public static final String CATEGORY = "recipes";
    private static final String NUGGET = "nuggetIron";

    public enum Kind {
        SHAPED,
        SHAPELESS
    }

    /** Chest, glass and other vanilla ingredients, resolved only at registration time. */
    public enum Vanilla {

        REDSTONE("redstone"),
        GLASS("glass"),
        IRON_INGOT("iron_ingot"),
        IRON_PICKAXE("iron_pickaxe"),
        CHEST("chest"),
        HOPPER("hopper"),
        BUCKET("bucket"),
        REDSTONE_BLOCK("redstone_block"),
        ENDER_PEARL("ender_pearl"),
        ENDER_EYE("ender_eye"),
        NETHER_STAR("nether_star"),
        COMPARATOR("comparator"),
        GOLD_INGOT("gold_ingot"),
        REPEATER("repeater"),
        QUARTZ("quartz");

        private final String id;

        Vanilla(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public Object resolve() {
            switch (this) {
                case REDSTONE:
                    return Items.redstone;
                case GLASS:
                    return Blocks.glass;
                case IRON_INGOT:
                    return Items.iron_ingot;
                case IRON_PICKAXE:
                    return Items.iron_pickaxe;
                case CHEST:
                    return Blocks.chest;
                case HOPPER:
                    return Blocks.hopper;
                case BUCKET:
                    return Items.bucket;
                case REDSTONE_BLOCK:
                    return Blocks.redstone_block;
                case ENDER_PEARL:
                    return Items.ender_pearl;
                case ENDER_EYE:
                    return Items.ender_eye;
                case NETHER_STAR:
                    return Items.nether_star;
                case COMPARATOR:
                    return Items.comparator;
                case GOLD_INGOT:
                    return Items.gold_ingot;
                case REPEATER:
                    return Items.repeater;
                case QUARTZ:
                    return Items.quartz;
                default:
                    throw new IllegalStateException("unknown vanilla ingredient " + this);
            }
        }
    }

    /** A recipe ingredient: one of our items, a vanilla item/block, or an OreDictionary name. */
    public static final class Ingredient {

        private final Item item;
        private final Vanilla vanilla;
        private final String oreName;

        private Ingredient(Item item, Vanilla vanilla, String oreName) {
            this.item = item;
            this.vanilla = vanilla;
            this.oreName = oreName;
        }

        public static Ingredient item(Item item) {
            if (item == null) {
                throw new IllegalArgumentException("item");
            }
            return new Ingredient(item, null, null);
        }

        public static Ingredient vanilla(Vanilla vanilla) {
            if (vanilla == null) {
                throw new IllegalArgumentException("vanilla");
            }
            return new Ingredient(null, vanilla, null);
        }

        public static Ingredient ore(String oreName) {
            if (oreName == null || oreName.isEmpty()) {
                throw new IllegalArgumentException("oreName");
            }
            return new Ingredient(null, null, oreName);
        }

        public Item item() {
            return item;
        }

        public Vanilla vanilla() {
            return vanilla;
        }

        public String oreName() {
            return oreName;
        }

        public boolean isOre() {
            return oreName != null;
        }

        public boolean isVanilla() {
            return vanilla != null;
        }

        /** Value accepted by Forge's ShapedOreRecipe/ShapelessOreRecipe at registration time. */
        public Object forgeValue() {
            if (item != null) {
                return item;
            }
            if (vanilla != null) {
                return vanilla.resolve();
            }
            if (NUGGET.equals(oreName) && OreDictionary.getOres(oreName)
                .isEmpty()) {
                // Without a mod that brings iron nuggets the cable must still be makeable, at a higher price.
                return Items.iron_ingot;
            }
            return oreName;
        }

        @Override
        public String toString() {
            if (item != null) {
                String name = TierItems.name(item);
                return name != null ? name : String.valueOf(item);
            }
            if (vanilla != null) {
                return "minecraft:" + vanilla.id();
            }
            return "ore:" + oreName;
        }
    }

    /** Immutable recipe description that both registration and tests use. */
    public static final class Definition {

        private final String id;
        private final Kind kind;
        private final ItemStack output;
        private final List<String> pattern;
        private final Map<Character, Ingredient> key;
        private final List<Ingredient> ingredients;

        private Definition(String id, Kind kind, ItemStack output, List<String> pattern, Map<Character, Ingredient> key,
            List<Ingredient> ingredients) {
            this.id = id;
            this.kind = kind;
            this.output = output;
            this.pattern = Collections.unmodifiableList(pattern);
            this.key = Collections.unmodifiableMap(key);
            this.ingredients = Collections.unmodifiableList(ingredients);
        }

        public String id() {
            return id;
        }

        public Kind kind() {
            return kind;
        }

        public ItemStack output() {
            return output.copy();
        }

        public Item outputItem() {
            return output.getItem();
        }

        public int outputCount() {
            return output.stackSize;
        }

        /** Pattern rows for shaped recipes; empty for shapeless. */
        public List<String> pattern() {
            return pattern;
        }

        /** Pattern key for shaped recipes; empty for shapeless. */
        public Map<Character, Ingredient> key() {
            return key;
        }

        /** Flat ingredient list for shapeless recipes; empty for shaped. */
        public List<Ingredient> ingredients() {
            return ingredients;
        }

        public Ingredient ingredientAt(int row, int column) {
            if (kind != Kind.SHAPED) {
                throw new IllegalStateException("not a shaped recipe: " + id);
            }
            char symbol = pattern.get(row)
                .charAt(column);
            if (symbol == ' ') {
                return null;
            }
            Ingredient ingredient = key.get(symbol);
            if (ingredient == null) {
                throw new IllegalStateException("missing key '" + symbol + "' in " + id);
            }
            return ingredient;
        }
    }

    private SccRecipes() {}

    /**
     * The nine crafting-table recipes implemented by the port.
     *
     * @param cableItem     the port's cable item (from {@code Item.getItemFromBlock(cable)})
     * @param connectorItem the port's Storage Connector item
     */
    public static List<Definition> definitions(Item cableItem, Item connectorItem) {
        return definitions(cableItem, connectorItem, null, null, null, null, null);
    }

    public static List<Definition> definitions(Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem) {
        return definitions(cableItem, connectorItem, terminalItem, transferCalculatorItem, null, null, null);
    }

    public static List<Definition> definitions(Item cableItem, Item connectorItem, Item itemStorage, Item fluidStorage,
        Item energyStorage) {
        return definitions(cableItem, connectorItem, null, null, itemStorage, fluidStorage, energyStorage);
    }

    /**
     * The whole table. A recipe is left out when its result (or the terminal the Transfer Calculator needs) is null.
     * Higher tiers come from the Star Forge.
     */
    public static List<Definition> definitions(Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage) {
        return definitions(
            cableItem,
            connectorItem,
            terminalItem,
            transferCalculatorItem,
            itemStorage,
            fluidStorage,
            energyStorage,
            null);
    }

    /** All blocks; a block that is null gets no recipe. */
    public static List<Definition> definitions(Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage,
        Item processingCalculatorItem) {
        return definitions(
            cableItem,
            connectorItem,
            terminalItem,
            transferCalculatorItem,
            itemStorage,
            fluidStorage,
            energyStorage,
            processingCalculatorItem,
            null);
    }

    /** All blocks including the Breaking Calculator; a block that is null gets no recipe. */
    public static List<Definition> definitions(Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage,
        Item processingCalculatorItem, Item breakingCalculatorItem) {
        return definitions(
            cableItem,
            connectorItem,
            terminalItem,
            transferCalculatorItem,
            itemStorage,
            fluidStorage,
            energyStorage,
            processingCalculatorItem,
            breakingCalculatorItem,
            null,
            null);
    }

    /** All blocks including Breaking and Logic Calculators and the Requester ingredient. */
    public static List<Definition> definitions(Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage,
        Item processingCalculatorItem, Item breakingCalculatorItem, Item requesterItem, Item logicCalculatorItem) {
        if (cableItem == null || connectorItem == null) {
            throw new IllegalArgumentException("cable and connector items are required");
        }
        List<Definition> list = new ArrayList<Definition>();

        // cable.json: III / RGR / III -> 8 cables. Iron nuggets are an OreDictionary ingredient
        // because 1.7.10 has gold nuggets only and GTNH supplies nether/mod nuggets through GT5U.
        Map<Character, Ingredient> cableKey = new LinkedHashMap<Character, Ingredient>();
        cableKey.put('I', Ingredient.ore(NUGGET));
        cableKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
        cableKey.put('G', Ingredient.vanilla(Vanilla.GLASS));
        list.add(shaped("cable", new ItemStack(cableItem, 8), Arrays.asList("III", "RGR", "III"), cableKey));

        // storage_connector.json: IRI / ICI / III -> 1 connector.
        Map<Character, Ingredient> connectorKey = new LinkedHashMap<Character, Ingredient>();
        connectorKey.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
        connectorKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
        connectorKey.put('C', Ingredient.vanilla(Vanilla.CHEST));
        list.add(
            shaped(
                "storage_connector",
                new ItemStack(connectorItem, 1),
                Arrays.asList("IRI", "ICI", "III"),
                connectorKey));

        // range_upgrade.json: IRI / RER / IRI -> 2 Range Upgrades.
        Map<Character, Ingredient> rangeKey = new LinkedHashMap<Character, Ingredient>();
        rangeKey.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
        rangeKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
        rangeKey.put('E', Ingredient.vanilla(Vanilla.ENDER_PEARL));
        list.add(
            shaped(
                "range_upgrade",
                new ItemStack(TierItems.RANGE_UPGRADE, 2),
                Arrays.asList("IRI", "RER", "IRI"),
                rangeKey));

        // infinite_range_upgrade.json: RRR / RER / RRR -> 1 Infinite Range Upgrade.
        Map<Character, Ingredient> infiniteKey = new LinkedHashMap<Character, Ingredient>();
        infiniteKey.put('R', Ingredient.item(TierItems.RANGE_UPGRADE));
        infiniteKey.put('E', Ingredient.vanilla(Vanilla.ENDER_EYE));
        list.add(
            shaped(
                "infinite_range_upgrade",
                new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1),
                Arrays.asList("RRR", "RER", "RRR"),
                infiniteKey));

        // dimensional_upgrade.json: RER / EIE / RDR -> 1 Dimensional Upgrade.
        Map<Character, Ingredient> dimensionalKey = new LinkedHashMap<Character, Ingredient>();
        dimensionalKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
        dimensionalKey.put('E', Ingredient.vanilla(Vanilla.ENDER_EYE));
        dimensionalKey.put('I', Ingredient.item(TierItems.INFINITE_RANGE_UPGRADE));
        dimensionalKey.put('D', Ingredient.vanilla(Vanilla.NETHER_STAR));
        list.add(
            shaped(
                "dimensional_upgrade",
                new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1),
                Arrays.asList("RER", "EIE", "RDR"),
                dimensionalKey));

        // Original shortcut stones are shapeless combinations of the step stones. The step stones
        // themselves come from the Star Forge (not in this port), so these recipes are registered
        // to match the original table but do not make the ladder obtainable before the Star Forge.
        addShortcut(
            list,
            "upgrade_basic_to_yellow_star",
            TierItems.UPGRADE_BASIC_TO_YELLOW_STAR,
            TierItems.UPGRADE_BASIC_TO_RED_DWARF,
            TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR);
        addShortcut(
            list,
            "upgrade_basic_to_blue_giant",
            TierItems.UPGRADE_BASIC_TO_BLUE_GIANT,
            TierItems.UPGRADE_BASIC_TO_RED_DWARF,
            TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR,
            TierItems.UPGRADE_YELLOW_STAR_TO_BLUE_GIANT);
        addShortcut(
            list,
            "upgrade_basic_to_neutron_star",
            TierItems.UPGRADE_BASIC_TO_NEUTRON_STAR,
            TierItems.UPGRADE_BASIC_TO_RED_DWARF,
            TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR,
            TierItems.UPGRADE_YELLOW_STAR_TO_BLUE_GIANT,
            TierItems.UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR);
        addShortcut(
            list,
            "upgrade_basic_to_singularity",
            TierItems.UPGRADE_BASIC_TO_SINGULARITY,
            TierItems.UPGRADE_BASIC_TO_RED_DWARF,
            TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR,
            TierItems.UPGRADE_YELLOW_STAR_TO_BLUE_GIANT,
            TierItems.UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR,
            TierItems.UPGRADE_NEUTRON_STAR_TO_SINGULARITY);

        if (terminalItem != null && transferCalculatorItem != null) {
            Map<Character, Ingredient> transferKey = new LinkedHashMap<Character, Ingredient>();
            transferKey.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
            transferKey.put('H', Ingredient.vanilla(Vanilla.HOPPER));
            transferKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
            transferKey.put('T', Ingredient.item(terminalItem));
            list.add(
                shaped(
                    "transfer_calculator",
                    new ItemStack(transferCalculatorItem, 1),
                    Arrays.asList("IHI", "RTR", "III"),
                    transferKey));
        }
        // item_storage.json: IGI / GCG / IGI -> Item Storage.
        if (itemStorage != null) {
            Map<Character, Ingredient> key = new LinkedHashMap<Character, Ingredient>();
            key.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
            key.put('G', Ingredient.vanilla(Vanilla.GLASS));
            key.put('C', Ingredient.vanilla(Vanilla.CHEST));
            list.add(shaped("item_storage", new ItemStack(itemStorage, 1), Arrays.asList("IGI", "GCG", "IGI"), key));
        }
        // fluid_storage.json: IGI / GBG / IGI -> Fluid Storage.
        if (fluidStorage != null) {
            Map<Character, Ingredient> key = new LinkedHashMap<Character, Ingredient>();
            key.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
            key.put('G', Ingredient.vanilla(Vanilla.GLASS));
            key.put('B', Ingredient.vanilla(Vanilla.BUCKET));
            list.add(shaped("fluid_storage", new ItemStack(fluidStorage, 1), Arrays.asList("IGI", "GBG", "IGI"), key));
        }
        // energy_storage.json: IGI / GRG / IGI -> Energy Storage.
        if (energyStorage != null) {
            Map<Character, Ingredient> key = new LinkedHashMap<Character, Ingredient>();
            key.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
            key.put('G', Ingredient.vanilla(Vanilla.GLASS));
            key.put('R', Ingredient.vanilla(Vanilla.REDSTONE_BLOCK));
            list.add(
                shaped("energy_storage", new ItemStack(energyStorage, 1), Arrays.asList("IGI", "GRG", "IGI"), key));
        }

        if (processingCalculatorItem != null) {
            Map<Character, Ingredient> processingKey = new LinkedHashMap<Character, Ingredient>();
            processingKey.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
            processingKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
            processingKey.put('C', Ingredient.vanilla(Vanilla.COMPARATOR));
            list.add(
                shaped(
                    "processing_calculator",
                    new ItemStack(processingCalculatorItem, 1),
                    Arrays.asList("IRI", "RCR", "III"),
                    processingKey));
        }

        // breaking_calculator.json: IPI / RTR / III -> Breaking Calculator (Basic).
        if (breakingCalculatorItem != null && terminalItem != null) {
            Map<Character, Ingredient> breakingKey = new LinkedHashMap<Character, Ingredient>();
            breakingKey.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
            breakingKey.put('P', Ingredient.vanilla(Vanilla.IRON_PICKAXE));
            breakingKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
            breakingKey.put('T', Ingredient.item(terminalItem));
            list.add(
                shaped(
                    "breaking_calculator",
                    new ItemStack(breakingCalculatorItem, 1),
                    Arrays.asList("IPI", "RTR", "III"),
                    breakingKey));
        }

        // logic_calculator.json: GCG / PRP / GQG -> Logic Calculator.
        if (logicCalculatorItem != null && requesterItem != null) {
            Map<Character, Ingredient> logicKey = new LinkedHashMap<Character, Ingredient>();
            logicKey.put('G', Ingredient.vanilla(Vanilla.GOLD_INGOT));
            logicKey.put('C', Ingredient.vanilla(Vanilla.COMPARATOR));
            logicKey.put('P', Ingredient.vanilla(Vanilla.REPEATER));
            logicKey.put('R', Ingredient.item(requesterItem));
            logicKey.put('Q', Ingredient.vanilla(Vanilla.QUARTZ));
            list.add(
                shaped(
                    "logic_calculator",
                    new ItemStack(logicCalculatorItem, 1),
                    Arrays.asList("GCG", "PRP", "GQG"),
                    logicKey));
        }

        return Collections.unmodifiableList(list);
    }

    private static void addShortcut(List<Definition> list, String id, Item output, Item... steps) {
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (Item step : steps) {
            ingredients.add(Ingredient.item(step));
        }
        list.add(shapeless(id, new ItemStack(output, 1), ingredients));
    }

    private static Definition shaped(String id, ItemStack output, List<String> pattern,
        Map<Character, Ingredient> key) {
        return new Definition(id, Kind.SHAPED, output, pattern, key, Collections.<Ingredient>emptyList());
    }

    private static Definition shapeless(String id, ItemStack output, List<Ingredient> ingredients) {
        return new Definition(
            id,
            Kind.SHAPELESS,
            output,
            Collections.<String>emptyList(),
            Collections.<Character, Ingredient>emptyMap(),
            ingredients);
    }

    public static Definition byId(List<Definition> definitions, String id) {
        for (Definition definition : definitions) {
            if (definition.id.equals(id)) {
                return definition;
            }
        }
        return null;
    }

    /**
     * Filters the table through the {@code recipes} category switches. Each recipe has its own
     * boolean keyed by its original recipe id, defaulting to {@code true}.
     */
    public static List<Definition> enabled(Configuration config, List<Definition> definitions) {
        List<Definition> enabled = new ArrayList<Definition>();
        for (Definition definition : definitions) {
            boolean on = config == null
                || config.getBoolean(definition.id, CATEGORY, true, "Enable crafting recipe " + definition.id);
            if (on) {
                enabled.add(definition);
            }
        }
        return enabled;
    }

    /** Registers every enabled recipe with Forge's crafting manager. */
    public static void register(Configuration config, Item cableItem, Item connectorItem) {
        register(config, cableItem, connectorItem, null, null, null, null, null);
    }

    /** Registers the whole table, see {@link #definitions}. */
    public static void register(Configuration config, Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage) {
        register(
            config,
            cableItem,
            connectorItem,
            terminalItem,
            transferCalculatorItem,
            itemStorage,
            fluidStorage,
            energyStorage,
            null);
    }

    /** All blocks; a block that is null gets no recipe. */
    public static void register(Configuration config, Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage,
        Item processingCalculatorItem) {
        register(
            config,
            cableItem,
            connectorItem,
            terminalItem,
            transferCalculatorItem,
            itemStorage,
            fluidStorage,
            energyStorage,
            processingCalculatorItem,
            null);
    }

    /** All blocks including the Breaking Calculator; a block that is null gets no recipe. */
    public static void register(Configuration config, Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage,
        Item processingCalculatorItem, Item breakingCalculatorItem) {
        register(
            config,
            cableItem,
            connectorItem,
            terminalItem,
            transferCalculatorItem,
            itemStorage,
            fluidStorage,
            energyStorage,
            processingCalculatorItem,
            breakingCalculatorItem,
            null,
            null);
    }

    /** All blocks including Logic Calculator and Requester ingredient. */
    public static void register(Configuration config, Item cableItem, Item connectorItem, Item terminalItem,
        Item transferCalculatorItem, Item itemStorage, Item fluidStorage, Item energyStorage,
        Item processingCalculatorItem, Item breakingCalculatorItem, Item requesterItem, Item logicCalculatorItem) {
        List<Definition> all = definitions(
            cableItem,
            connectorItem,
            terminalItem,
            transferCalculatorItem,
            itemStorage,
            fluidStorage,
            energyStorage,
            processingCalculatorItem,
            breakingCalculatorItem,
            requesterItem,
            logicCalculatorItem);
        for (Definition definition : enabled(config, all)) {
            registerDefinition(definition);
        }
    }

    private static void registerDefinition(Definition definition) {
        if (definition.kind == Kind.SHAPED) {
            int pairs = definition.key.size();
            Object[] args = new Object[definition.pattern.size() + pairs * 2];
            int index = 0;
            for (String row : definition.pattern) {
                args[index++] = row;
            }
            for (Map.Entry<Character, Ingredient> entry : definition.key.entrySet()) {
                args[index++] = entry.getKey();
                args[index++] = entry.getValue()
                    .forgeValue();
            }
            GameRegistry.addRecipe(new ShapedOreRecipe(definition.output(), args));
        } else {
            Object[] args = new Object[definition.ingredients.size()];
            for (int i = 0; i < args.length; i++) {
                args[i] = definition.ingredients.get(i)
                    .forgeValue();
            }
            GameRegistry.addRecipe(new ShapelessOreRecipe(definition.output(), args));
        }
    }
}
