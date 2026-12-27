/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting-table recipes of the Calculation Crafter package, translated from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), x/data/scc/recipe/calculation_crafter.json,
 * crafter_lattice.json and crafter_spire.json. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter;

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

import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The three crafting-table recipes: Basic Calculation Crafter, Lattice and Spire. */
public final class CrafterRecipes {

    /** Items needed to build the definitions; injectable so tests avoid Forge registration. */
    public static final class GameItems {

        public final Item calculation;
        public final Item lattice;
        public final Item spire;

        public GameItems(Item calculation, Item lattice, Item spire) {
            if (calculation == null || lattice == null || spire == null) {
                throw new IllegalArgumentException("crafter recipe items");
            }
            this.calculation = calculation;
            this.lattice = lattice;
            this.spire = spire;
        }

        public static GameItems current() {
            Item calc = Item.getItemFromBlock(CrafterBlocks.CALCULATION.get(SccTier.BASIC));
            Item lat = Item.getItemFromBlock(CrafterBlocks.LATTICE);
            Item sp = Item.getItemFromBlock(CrafterBlocks.SPIRE);
            if (calc == null || lat == null || sp == null) {
                throw new IllegalStateException("crafter blocks not registered");
            }
            return new GameItems(calc, lat, sp);
        }

        public static GameItems dummy() {
            return new GameItems(new Item(), new Item(), new Item());
        }
    }

    private CrafterRecipes() {}

    public static List<ForgeCrafting.Definition> definitions(GameItems items) {
        if (items == null) {
            throw new IllegalArgumentException("items");
        }
        List<ForgeCrafting.Definition> list = new ArrayList<ForgeCrafting.Definition>();

        Map<Character, ForgeIngredient> calcKey = new LinkedHashMap<Character, ForgeIngredient>();
        calcKey.put('I', ForgeIngredient.vanilla("minecraft:iron_ingot", Items.iron_ingot));
        calcKey.put('R', ForgeIngredient.vanilla("minecraft:redstone", Items.redstone));
        calcKey.put('T', ForgeIngredient.vanillaBlock("minecraft:crafting_table", Blocks.crafting_table));
        list.add(
            ForgeCrafting.shaped(
                "calculation_crafter",
                new ItemStack(items.calculation, 1),
                Arrays.asList("IRI", "RTR", "IRI"),
                calcKey));

        Map<Character, ForgeIngredient> latticeKey = new LinkedHashMap<Character, ForgeIngredient>();
        latticeKey.put('Q', ForgeIngredient.vanilla("minecraft:quartz", Items.quartz));
        latticeKey.put('I', ForgeIngredient.vanilla("minecraft:iron_ingot", Items.iron_ingot));
        latticeKey.put('C', ForgeIngredient.item("scc:calculation_crafter", items.calculation));
        list.add(
            ForgeCrafting.shaped(
                "crafter_lattice",
                new ItemStack(items.lattice, 1),
                Arrays.asList("QIQ", "ICI", "QIQ"),
                latticeKey));

        Map<Character, ForgeIngredient> spireKey = new LinkedHashMap<Character, ForgeIngredient>();
        spireKey.put(
            'A',
            ForgeIngredient.compat(
                "minecraft:amethyst_shard",
                "gemAmethyst",
                Items.quartz,
                "minecraft:amethyst_shard",
                "etfuturum:amethyst_shard"));
        spireKey.put(
            'L',
            ForgeIngredient.compat(
                "minecraft:lightning_rod",
                "ingotCopper",
                Items.gold_ingot,
                "minecraft:lightning_rod",
                "etfuturum:lightning_rod"));
        spireKey.put('B', ForgeIngredient.vanillaBlock("minecraft:iron_block", Blocks.iron_block));
        list.add(
            ForgeCrafting
                .shaped("crafter_spire", new ItemStack(items.spire, 2), Arrays.asList(" A ", " L ", " B "), spireKey));

        return Collections.unmodifiableList(list);
    }

    public static int register(Configuration config, GameItems items) {
        return ForgeCrafting.register(config, definitions(items));
    }
}
