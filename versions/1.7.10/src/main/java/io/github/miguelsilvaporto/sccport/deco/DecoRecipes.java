/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Starlight recipes translated from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * x/data/scc/recipe/starlight_*.json and x/data/scc/tags/item/starlight_*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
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
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** All 30 crafting-table recipes of the starlight blocks (15 base, 15 recolour/dyeing). */
public final class DecoRecipes {

    public static final String CATEGORY = "recipes";
    public static final String ORE_LAMPS = "sccStarlightLamps";
    public static final String ORE_GLASS = "sccStarlightGlass";
    public static final String ORE_PATHS = "sccStarlightPaths";
    public static final String CLEAR_GLASS = "blockGlassColorless";

    private static final Item TEST_DYE = new Item();
    private static final Item TEST_GLOWSTONE = new Item();

    /** Vanilla dye stack; falls back to a plain item in unit tests where Bootstrap did not run. */
    public static ItemStack dyeStack(int damage) {
        Item dye = Items.dye != null ? Items.dye : TEST_DYE;
        return new ItemStack(dye, 1, damage);
    }

    /** The five lamp, glass and path items; injectable so tests need no Forge registration. */
    public static final class BlockItems {

        private final Map<SccTier, Item> lamps = new EnumMap<SccTier, Item>(SccTier.class);
        private final Map<SccTier, Item> glasses = new EnumMap<SccTier, Item>(SccTier.class);
        private final Map<SccTier, Item> paths = new EnumMap<SccTier, Item>(SccTier.class);

        public BlockItems(Map<SccTier, Item> lamps, Map<SccTier, Item> glasses, Map<SccTier, Item> paths) {
            if (lamps == null || glasses == null || paths == null) {
                throw new IllegalArgumentException("starlight items");
            }
            for (SccTier tier : Starlight.TIERS) {
                Item lamp = lamps.get(tier);
                Item glass = glasses.get(tier);
                Item path = paths.get(tier);
                if (lamp == null || glass == null || path == null) {
                    throw new IllegalArgumentException("missing starlight item for " + tier.id());
                }
                this.lamps.put(tier, lamp);
                this.glasses.put(tier, glass);
                this.paths.put(tier, path);
            }
        }

        public Item lamp(SccTier tier) {
            return lamps.get(tier);
        }

        public Item glass(SccTier tier) {
            return glasses.get(tier);
        }

        public Item path(SccTier tier) {
            return paths.get(tier);
        }

        public static BlockItems current() {
            Map<SccTier, Item> lamps = new EnumMap<SccTier, Item>(SccTier.class);
            Map<SccTier, Item> glasses = new EnumMap<SccTier, Item>(SccTier.class);
            Map<SccTier, Item> paths = new EnumMap<SccTier, Item>(SccTier.class);
            for (SccTier tier : Starlight.TIERS) {
                lamps.put(tier, Item.getItemFromBlock(DecoBlocks.lamp(tier)));
                glasses.put(tier, Item.getItemFromBlock(DecoBlocks.glass(tier)));
                paths.put(tier, Item.getItemFromBlock(DecoBlocks.path(tier)));
            }
            return new BlockItems(lamps, glasses, paths);
        }

        public static BlockItems dummy() {
            Map<SccTier, Item> lamps = new EnumMap<SccTier, Item>(SccTier.class);
            Map<SccTier, Item> glasses = new EnumMap<SccTier, Item>(SccTier.class);
            Map<SccTier, Item> paths = new EnumMap<SccTier, Item>(SccTier.class);
            for (SccTier tier : Starlight.TIERS) {
                lamps.put(tier, new Item());
                glasses.put(tier, new Item());
                paths.put(tier, new Item());
            }
            return new BlockItems(lamps, glasses, paths);
        }
    }

    /** One shaped recipe: key values are Item, ItemStack or OreDictionary String. */
    public static final class Definition {

        private final String id;
        private final ItemStack output;
        private final List<String> pattern;
        private final Map<Character, Object> key;

        private Definition(String id, ItemStack output, List<String> pattern, Map<Character, Object> key) {
            this.id = id;
            this.output = output.copy();
            this.pattern = Collections.unmodifiableList(pattern);
            this.key = Collections.unmodifiableMap(key);
        }

        public String id() {
            return id;
        }

        public ItemStack output() {
            return output.copy();
        }

        public int outputCount() {
            return output.stackSize;
        }

        public List<String> pattern() {
            return pattern;
        }

        public Map<Character, Object> key() {
            return key;
        }

        public Object ingredientAt(int row, int column) {
            char symbol = pattern.get(row)
                .charAt(column);
            return symbol == ' ' ? null : key.get(Character.valueOf(symbol));
        }
    }

    private DecoRecipes() {}

    public static Definition byId(List<Definition> definitions, String id) {
        for (Definition definition : definitions) {
            if (definition.id.equals(id)) {
                return definition;
            }
        }
        return null;
    }

    public static Item matter(SccTier tier) {
        switch (tier) {
            case RED_DWARF:
                return ForgeMaterials.RED_DWARF_EMBER;
            case YELLOW_STAR:
                return ForgeMaterials.SUN_CORE;
            case BLUE_GIANT:
                return ForgeMaterials.BLUE_PLASMA;
            case NEUTRON_STAR:
                return ForgeMaterials.NEUTRONIUM;
            case SINGULARITY:
                return ForgeMaterials.DARK_MATTER;
            default:
                return null;
        }
    }

    public static int dyeDamage(SccTier tier) {
        switch (tier) {
            case RED_DWARF:
                return 1;
            case YELLOW_STAR:
                return 11;
            case BLUE_GIANT:
                return 12;
            case NEUTRON_STAR:
                return 15; // 1.7.10 white dye metadata (1.7.3 date value 19 is not a valid 1.7.10 dye)
            case SINGULARITY:
                return 5;
            default:
                return 0;
        }
    }

    public static List<Definition> definitions(BlockItems items) {
        if (items == null) {
            throw new IllegalArgumentException("items");
        }
        List<Definition> list = new ArrayList<Definition>();
        for (SccTier tier : Starlight.TIERS) {
            // starlight_lamp_<tier>.json: G / GMG / G -> 4 lamps.
            Map<Character, Object> lampKey = new LinkedHashMap<Character, Object>();
            lampKey.put(
                'G',
                Blocks.glowstone != null ? new ItemStack(Blocks.glowstone, 1) : new ItemStack(TEST_GLOWSTONE, 1));
            lampKey.put('M', new ItemStack(matter(tier), 1));
            list.add(
                shaped(
                    Starlight.lampName(tier),
                    new ItemStack(items.lamp(tier), 4),
                    Arrays.asList(" G ", "GMG", " G "),
                    lampKey));

            // starlight_glass_<tier>.json: GGG / GMG / GGG -> 8 glass.
            Map<Character, Object> glassKey = new LinkedHashMap<Character, Object>();
            glassKey.put('G', CLEAR_GLASS);
            glassKey.put('M', new ItemStack(matter(tier), 1));
            list.add(
                shaped(
                    Starlight.glassName(tier),
                    new ItemStack(items.glass(tier), 8),
                    Arrays.asList("GGG", "GMG", "GGG"),
                    glassKey));

            // starlight_path_<tier>.json: LLL -> 6 paths.
            Map<Character, Object> pathKey = new LinkedHashMap<Character, Object>();
            pathKey.put('L', new ItemStack(items.lamp(tier), 1));
            list.add(
                shaped(Starlight.pathName(tier), new ItemStack(items.path(tier), 6), Arrays.asList("LLL"), pathKey));
        }

        // Dyeing/recolour: 8 of any of the five family members + one dye -> 8 target blocks.
        for (SccTier tier : Starlight.TIERS) {
            Map<Character, Object> glassDye = new LinkedHashMap<Character, Object>();
            glassDye.put('L', ORE_GLASS);
            glassDye.put('D', dyeStack(dyeDamage(tier)));
            list.add(
                shaped(
                    Starlight.glassName(tier) + "_dyeing",
                    new ItemStack(items.glass(tier), 8),
                    Arrays.asList("LLL", "LDL", "LLL"),
                    glassDye));

            Map<Character, Object> lampDye = new LinkedHashMap<Character, Object>();
            lampDye.put('L', ORE_LAMPS);
            lampDye.put('D', dyeStack(dyeDamage(tier)));
            list.add(
                shaped(
                    Starlight.lampName(tier) + "_dyeing",
                    new ItemStack(items.lamp(tier), 8),
                    Arrays.asList("LLL", "LDL", "LLL"),
                    lampDye));

            Map<Character, Object> pathDye = new LinkedHashMap<Character, Object>();
            pathDye.put('L', ORE_PATHS);
            pathDye.put('D', dyeStack(dyeDamage(tier)));
            list.add(
                shaped(
                    Starlight.pathName(tier) + "_dyeing",
                    new ItemStack(items.path(tier), 8),
                    Arrays.asList("LLL", "LDL", "LLL"),
                    pathDye));
        }
        return Collections.unmodifiableList(list);
    }

    private static Definition shaped(String id, ItemStack output, List<String> pattern, Map<Character, Object> key) {
        return new Definition(id, output, pattern, key);
    }

    /** Registers every enabled recipe and the three OreDictionary family names. */
    public static int register(Configuration config, BlockItems items) {
        if (items == null) {
            throw new IllegalArgumentException("items");
        }
        List<ItemStack> lamps = new ArrayList<ItemStack>();
        List<ItemStack> glasses = new ArrayList<ItemStack>();
        List<ItemStack> paths = new ArrayList<ItemStack>();
        for (SccTier tier : Starlight.TIERS) {
            lamps.add(new ItemStack(items.lamp(tier), 1));
            glasses.add(new ItemStack(items.glass(tier), 1));
            paths.add(new ItemStack(items.path(tier), 1));
        }
        registerOre(ORE_LAMPS, lamps);
        registerOre(ORE_GLASS, glasses);
        registerOre(ORE_PATHS, paths);

        int count = 0;
        for (Definition definition : definitions(items)) {
            boolean on = config == null
                || config.getBoolean(definition.id, CATEGORY, true, "Enable crafting recipe " + definition.id);
            if (!on) {
                continue;
            }
            Object[] args = new Object[definition.pattern.size() + definition.key.size() * 2];
            int index = 0;
            for (String row : definition.pattern) {
                args[index++] = row;
            }
            boolean valid = true;
            for (Map.Entry<Character, Object> entry : definition.key.entrySet()) {
                Object value = resolve(entry.getValue());
                if (value == null) {
                    valid = false;
                    break;
                }
                args[index++] = entry.getKey();
                args[index++] = value;
            }
            if (!valid) {
                continue;
            }
            GameRegistry.addRecipe(new ShapedOreRecipe(definition.output(), args));
            count++;
        }
        return count;
    }

    private static void registerOre(String name, List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            OreDictionary.registerOre(name, stack.copy());
        }
    }

    private static Object resolve(Object ingredient) {
        if (CLEAR_GLASS.equals(ingredient)) {
            if (!OreDictionary.getOres("blockGlassColorless")
                .isEmpty()) {
                return "blockGlassColorless";
            }
            if (!OreDictionary.getOres("blockGlass")
                .isEmpty()) {
                return "blockGlass";
            }
            return Blocks.glass == null ? null : new ItemStack(Blocks.glass, 1);
        }
        if (ingredient instanceof ItemStack) {
            ItemStack stack = (ItemStack) ingredient;
            if (stack.getItem() == null || stack.stackSize <= 0) {
                return null;
            }
            return stack;
        }
        if (ingredient instanceof Item) {
            return ingredient;
        }
        if (ingredient instanceof String) {
            String name = (String) ingredient;
            return OreDictionary.getOres(name)
                .isEmpty() ? null : name;
        }
        return null;
    }
}
