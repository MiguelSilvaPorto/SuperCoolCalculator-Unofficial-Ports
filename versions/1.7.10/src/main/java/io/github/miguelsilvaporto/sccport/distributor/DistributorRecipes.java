/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting-table recipes of the Stellar Distributor package, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX) stellar_distributor.json, fe_module.json, charging_module.json.
 * Source Module has no recipe: it needs Ars Nouveau, which is not in 1.7.10 GTNH.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import java.io.File;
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
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;

/** Crafting table recipes for the distributor and its modules. */
public final class DistributorRecipes {

    public static final String CATEGORY = "recipes";

    public enum IngredientKind {
        ITEM,
        ORE,
        VANILLA
    }

    public static final class Ingredient {

        final IngredientKind kind;
        final Item item;
        final String ore;
        final String vanilla;

        private Ingredient(IngredientKind kind, Item item, String ore, String vanilla) {
            this.kind = kind;
            this.item = item;
            this.ore = ore;
            this.vanilla = vanilla;
        }

        public static Ingredient item(Item item) {
            return new Ingredient(IngredientKind.ITEM, item, null, null);
        }

        public static Ingredient ore(String ore) {
            return new Ingredient(IngredientKind.ORE, null, ore, null);
        }

        public static Ingredient vanilla(String name) {
            return new Ingredient(IngredientKind.VANILLA, null, null, name);
        }

        public Object forgeValue() {
            if (kind == IngredientKind.ITEM) {
                return item;
            }
            if (kind == IngredientKind.ORE) {
                if ("ingotCopper".equals(ore) && OreDictionary.getOres("ingotCopper")
                    .isEmpty()) {
                    return Items.gold_ingot;
                }
                return ore;
            }
            switch (vanilla) {
                case "iron_ingot":
                    return Items.iron_ingot;
                case "gold_ingot":
                    return Items.gold_ingot;
                case "redstone":
                    return Items.redstone;
                case "redstone_block":
                    return Blocks.redstone_block;
                default:
                    return Items.iron_ingot;
            }
        }

        @Override
        public String toString() {
            if (kind == IngredientKind.ITEM) {
                return String.valueOf(item);
            }
            if (kind == IngredientKind.ORE) {
                return "ore:" + ore;
            }
            return "minecraft:" + vanilla;
        }
    }

    public static final class Definition {

        public final String id;
        public final ItemStack output;
        public final List<String> pattern;
        public final Map<Character, Ingredient> key;

        Definition(String id, ItemStack output, List<String> pattern, Map<Character, Ingredient> key) {
            this.id = id;
            this.output = output;
            this.pattern = Collections.unmodifiableList(pattern);
            this.key = Collections.unmodifiableMap(key);
        }
    }

    private DistributorRecipes() {}

    /**
     * The three crafting recipes.
     *
     * @param antennaItem Network Antenna item (base distributor)
     * @param energyItem  Basic Energy Storage item (base distributor)
     */
    public static List<Definition> definitions(Item antennaItem, Item energyItem) {
        List<Definition> list = new ArrayList<Definition>();
        if (antennaItem != null && energyItem != null) {
            Map<Character, Ingredient> base = new LinkedHashMap<Character, Ingredient>();
            base.put('A', Ingredient.item(antennaItem));
            base.put('R', Ingredient.vanilla("redstone_block"));
            base.put('S', Ingredient.item(energyItem));
            base.put('I', Ingredient.vanilla("iron_ingot"));
            base.put('G', Ingredient.vanilla("gold_ingot"));
            list.add(
                new Definition(
                    "stellar_distributor",
                    new ItemStack(DistributorBlocks.item(io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC), 1),
                    Arrays.asList(" A ", "RSR", "IGI"),
                    base));
        }
        Map<Character, Ingredient> fe = new LinkedHashMap<Character, Ingredient>();
        fe.put('I', Ingredient.vanilla("iron_ingot"));
        fe.put('G', Ingredient.vanilla("gold_ingot"));
        fe.put('R', Ingredient.vanilla("redstone"));
        fe.put('B', Ingredient.vanilla("redstone_block"));
        list.add(
            new Definition(
                "fe_module",
                new ItemStack(DistributorItems.FE_MODULE, 1),
                Arrays.asList("IGI", "RBR", "IGI"),
                fe));

        Map<Character, Ingredient> charging = new LinkedHashMap<Character, Ingredient>();
        charging.put('I', Ingredient.vanilla("iron_ingot"));
        charging.put('G', Ingredient.vanilla("gold_ingot"));
        charging.put('L', Ingredient.ore("ingotCopper"));
        charging.put('B', Ingredient.vanilla("redstone_block"));
        list.add(
            new Definition(
                "charging_module",
                new ItemStack(DistributorItems.CHARGING_MODULE, 1),
                Arrays.asList("IGI", "LBL", "IGI"),
                charging));
        return Collections.unmodifiableList(list);
    }

    public static List<Definition> currentDefinitions() {
        Item antenna = null;
        try {
            antenna = Item.getItemFromBlock(io.github.miguelsilvaporto.sccport.terminal.TerminalMod.networkAntenna);
        } catch (Throwable ignored) {
            antenna = null;
        }
        return definitions(antenna, VaultStorage.baseItem(VaultKind.ENERGY));
    }

    public static void register(File configFile) {
        Configuration config = null;
        if (configFile != null) {
            config = new Configuration(configFile);
            config.load();
        }
        for (Definition definition : currentDefinitions()) {
            boolean enabled = config == null
                || config.getBoolean(definition.id, CATEGORY, true, "Enable crafting recipe " + definition.id);
            if (!enabled) {
                continue;
            }
            Object[] args = new Object[definition.pattern.size() + definition.key.size() * 2];
            int index = 0;
            for (String row : definition.pattern) {
                args[index++] = row;
            }
            for (Map.Entry<Character, Ingredient> entry : definition.key.entrySet()) {
                args[index++] = entry.getKey();
                args[index++] = entry.getValue()
                    .forgeValue();
            }
            GameRegistry.addRecipe(new ShapedOreRecipe(definition.output.copy(), args));
        }
        if (config != null && config.hasChanged()) {
            config.save();
        }
    }
}
