/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting recipes of the scc_tools package, translated from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX) recipe JSON files: stellar_pocket, portable_scanner, design_brush.
 * The energizing_socket recipe is a documented GTNH substitute because Powah is absent.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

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

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

/** Shaped recipes of the pocket, scanner, brush and socket; headless-testable definitions. */
public final class ToolsRecipes {

    public enum Vanilla {

        LEATHER("leather"),
        GLASS_PANE("glass_pane"),
        IRON_INGOT("iron_ingot"),
        COMPARATOR("comparator"),
        REDSTONE("redstone"),
        REDSTONE_BLOCK("redstone_block"),
        STICK("stick"),
        WOOL("wool");

        private final String id;

        Vanilla(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public Object resolve() {
            switch (this) {
                case LEATHER:
                    return Items.leather;
                case GLASS_PANE:
                    return Blocks.glass_pane;
                case IRON_INGOT:
                    return Items.iron_ingot;
                case COMPARATOR:
                    return Items.comparator;
                case REDSTONE:
                    return Items.redstone;
                case REDSTONE_BLOCK:
                    return Blocks.redstone_block;
                case STICK:
                    return Items.stick;
                case WOOL:
                    return new ItemStack(Blocks.wool, 1, Short.MAX_VALUE);
                default:
                    throw new IllegalStateException("unknown vanilla ingredient " + this);
            }
        }
    }

    /** One recipe ingredient: a port item, a vanilla stack/item or an ore dictionary entry. */
    public static final class Ingredient {

        private final Item item;
        private final Vanilla vanilla;
        private final String ore;
        private final boolean nuggetFallback;

        private Ingredient(Item item, Vanilla vanilla, String ore, boolean nuggetFallback) {
            this.item = item;
            this.vanilla = vanilla;
            this.ore = ore;
            this.nuggetFallback = nuggetFallback;
        }

        public static Ingredient item(Item item) {
            if (item == null) {
                throw new IllegalArgumentException("item");
            }
            return new Ingredient(item, null, null, false);
        }

        public static Ingredient vanilla(Vanilla vanilla) {
            if (vanilla == null) {
                throw new IllegalArgumentException("vanilla");
            }
            return new Ingredient(null, vanilla, null, false);
        }

        public static Ingredient ore(String name) {
            if (name == null || name.isEmpty()) {
                throw new IllegalArgumentException("ore");
            }
            return new Ingredient(null, null, name, false);
        }

        public static Ingredient ironNugget() {
            return new Ingredient(null, null, "nuggetIron", true);
        }

        public Item item() {
            return item;
        }

        public Vanilla vanilla() {
            return vanilla;
        }

        public String ore() {
            return ore;
        }

        public boolean hasNuggetFallback() {
            return nuggetFallback;
        }

        public Object forgeValue() {
            if (item != null) {
                return item;
            }
            if (vanilla != null) {
                return vanilla.resolve();
            }
            if (nuggetFallback) {
                try {
                    List<ItemStack> ores = OreDictionary.getOres(ore);
                    if (ores == null || ores.isEmpty()) {
                        return Items.iron_ingot;
                    }
                } catch (Throwable ignored) {
                    return Items.iron_ingot;
                }
            }
            return ore;
        }

        public String label() {
            if (item != null) {
                String name = Item.itemRegistry.getNameForObject(item);
                return name == null ? String.valueOf(item) : name;
            }
            if (vanilla != null) {
                return "minecraft:" + vanilla.id();
            }
            return "ore:" + ore;
        }
    }

    /** Immutable shaped recipe definition shared by registration and tests. */
    public static final class Definition {

        private final String id;
        private final ItemStack output;
        private final List<String> pattern;
        private final Map<Character, Ingredient> key;

        private Definition(String id, ItemStack output, List<String> pattern, Map<Character, Ingredient> key) {
            this.id = id;
            this.output = output.copy();
            this.pattern = Collections.unmodifiableList(new ArrayList<String>(pattern));
            this.key = Collections.unmodifiableMap(new LinkedHashMap<Character, Ingredient>(key));
        }

        public String id() {
            return id;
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

        public List<String> pattern() {
            return pattern;
        }

        public Map<Character, Ingredient> key() {
            return key;
        }

        public Ingredient ingredientAt(int row, int column) {
            char symbol = pattern.get(row)
                .charAt(column);
            return symbol == ' ' ? null : key.get(symbol);
        }
    }

    /** Items needed to build the recipes; injectable in tests without Forge startup. */
    public static final class GameItems {

        public final Item pocket;
        public final Item scanner;
        public final Item brush;
        public final Item socket;
        public final Item cable;
        public final Item steel;
        public final Item shard;

        public GameItems(Item pocket, Item scanner, Item brush, Item socket, Item cable, Item steel, Item shard) {
            this.pocket = pocket;
            this.scanner = scanner;
            this.brush = brush;
            this.socket = socket;
            this.cable = cable;
            this.steel = steel;
            this.shard = shard;
        }

        public static GameItems current() {
            Item cableItem = SccPort.cable == null ? null : Item.getItemFromBlock(SccPort.cable);
            return new GameItems(
                ToolsItems.STELLAR_POCKET,
                ToolsItems.PORTABLE_SCANNER,
                ToolsItems.DESIGN_BRUSH,
                Item.getItemFromBlock(ToolsItems.ENERGIZING_SOCKET),
                cableItem,
                ForgeMaterials.STELLAR_STEEL_INGOT,
                ForgeMaterials.STAR_SHARD);
        }
    }

    private ToolsRecipes() {}

    public static List<String> recipeIds() {
        return Collections
            .unmodifiableList(Arrays.asList("stellar_pocket", "portable_scanner", "design_brush", "energizing_socket"));
    }

    public static List<Definition> definitions(GameItems items) {
        if (items == null || items.pocket == null
            || items.scanner == null
            || items.brush == null
            || items.socket == null
            || items.steel == null
            || items.shard == null) {
            throw new IllegalArgumentException("recipe items are required");
        }
        List<Definition> list = new ArrayList<Definition>();

        // stellar_pocket.json: LSL / LHL / LLL (leather x7, Stellar Steel Ingot, Star Shard).
        Map<Character, Ingredient> pocketKey = new LinkedHashMap<Character, Ingredient>();
        pocketKey.put('L', Ingredient.vanilla(Vanilla.LEATHER));
        pocketKey.put('S', Ingredient.item(items.steel));
        pocketKey.put('H', Ingredient.item(items.shard));
        list.add(
            new Definition(
                "stellar_pocket",
                new ItemStack(items.pocket, 1, 0),
                Arrays.asList("LSL", "LHL", "LLL"),
                pocketKey));

        // portable_scanner.json: " G " / "ICI" / "IRI" (glass pane, 4 iron, comparator, redstone).
        Map<Character, Ingredient> scannerKey = new LinkedHashMap<Character, Ingredient>();
        scannerKey.put('G', Ingredient.vanilla(Vanilla.GLASS_PANE));
        scannerKey.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
        scannerKey.put('C', Ingredient.vanilla(Vanilla.COMPARATOR));
        scannerKey.put('R', Ingredient.vanilla(Vanilla.REDSTONE));
        list.add(
            new Definition(
                "portable_scanner",
                new ItemStack(items.scanner, 1, 0),
                Arrays.asList(" G ", "ICI", "IRI"),
                scannerKey));

        // design_brush.json: " W" / " N " / "S " (any wool, iron nugget with fallback, stick).
        Map<Character, Ingredient> brushKey = new LinkedHashMap<Character, Ingredient>();
        brushKey.put('W', Ingredient.vanilla(Vanilla.WOOL));
        brushKey.put('N', Ingredient.ironNugget());
        brushKey.put('S', Ingredient.vanilla(Vanilla.STICK));
        list.add(
            new Definition(
                "design_brush",
                new ItemStack(items.brush, 1, 0),
                Arrays.asList("  W", " N ", "S  "),
                brushKey));

        // GTNH substitute for the Powah-gated socket recipe: SCS / IKI / III.
        // S = Stellar Steel Ingot (steel_energized), C = redstone block (capacitor_basic),
        // K = SCC cable (dielectric_casing), I = iron ingot.
        if (items.cable != null) {
            Map<Character, Ingredient> socketKey = new LinkedHashMap<Character, Ingredient>();
            socketKey.put('S', Ingredient.item(items.steel));
            socketKey.put('C', Ingredient.vanilla(Vanilla.REDSTONE_BLOCK));
            socketKey.put('K', Ingredient.item(items.cable));
            socketKey.put('I', Ingredient.vanilla(Vanilla.IRON_INGOT));
            list.add(
                new Definition(
                    "energizing_socket",
                    new ItemStack(items.socket, 1, 0),
                    Arrays.asList("SCS", "IKI", "III"),
                    socketKey));
        }
        return list;
    }

    public static int register(Configuration config) {
        GameItems items = GameItems.current();
        if (items.pocket == null || items.scanner == null
            || items.brush == null
            || items.socket == null
            || items.steel == null
            || items.shard == null
            || items.cable == null) {
            return 0;
        }
        int registered = 0;
        for (Definition definition : definitions(items)) {
            boolean enabled = config == null || config
                .getBoolean(definition.id, SccRecipes.CATEGORY, true, "Enable crafting recipe " + definition.id);
            if (!enabled) {
                continue;
            }
            Object[] args = new Object[definition.pattern.size() + definition.key.size() * 2];
            int index = 0;
            for (String row : definition.pattern) {
                args[index++] = row;
            }
            boolean ok = true;
            for (Map.Entry<Character, Ingredient> entry : definition.key.entrySet()) {
                Object value = entry.getValue()
                    .forgeValue();
                if (value == null) {
                    ok = false;
                    break;
                }
                args[index++] = entry.getKey();
                args[index++] = value;
            }
            if (!ok) {
                continue;
            }
            GameRegistry.addRecipe(new ShapedOreRecipe(definition.output.copy(), args));
            registered++;
        }
        return registered;
    }

}
