/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting recipes of the Orbit Formation, satellites, expansions and pedestal,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), data/scc/recipe/orbit_*.json,
 * constellation_expansion_*.json and constellation_pedestal.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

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
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

public final class OrbitRecipes {

    /** Items the recipes need; tests bring their own, as the registry needs the game. */
    public static final class GameItems {

        public final Item formation;
        public final Item[] satellites;
        public final Item expansionI;
        public final Item expansionII;
        public final Item pedestal;

        public GameItems(Item formation, Item[] satellites, Item expansionI, Item expansionII, Item pedestal) {
            this.formation = formation;
            this.satellites = satellites == null ? new Item[OrbitRole.values().length] : satellites.clone();
            this.expansionI = expansionI;
            this.expansionII = expansionII;
            this.pedestal = pedestal;
        }

        static GameItems current() {
            Item[] satellites = new Item[OrbitRole.values().length];
            for (OrbitRole role : OrbitRole.values()) {
                satellites[role.ordinal()] = OrbitContent.SATELLITES.get(role);
            }
            return new GameItems(
                OrbitContent.FORMATION,
                satellites,
                OrbitContent.EXPANSION_I,
                OrbitContent.EXPANSION_II,
                Item.getItemFromBlock(OrbitContent.PEDESTAL));
        }

        public static GameItems dummy() {
            Item[] satellites = new Item[OrbitRole.values().length];
            for (int i = 0; i < satellites.length; i++) {
                satellites[i] = new Item();
            }
            return new GameItems(new Item(), satellites, new Item(), new Item(), new Item());
        }

        public Item satellite(OrbitRole role) {
            return role == null ? null : satellites[role.ordinal()];
        }
    }

    private OrbitRecipes() {}

    public static List<ForgeCrafting.Definition> definitions(GameItems items) {
        List<ForgeCrafting.Definition> list = new ArrayList<ForgeCrafting.Definition>();
        ForgeIngredient gold = ForgeIngredient.vanilla("minecraft:gold_ingot", Items.gold_ingot);
        ForgeIngredient amethyst = ForgeIngredient.compat(
            "minecraft:amethyst_shard",
            "gemAmethyst",
            Items.quartz,
            "minecraft:amethyst_shard",
            "etfuturum:amethyst_shard");
        ForgeIngredient steel = ForgeIngredient.item("scc:stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT);
        ForgeIngredient iron = ForgeIngredient.vanilla("minecraft:iron_ingot", Items.iron_ingot);
        ForgeIngredient redstone = ForgeIngredient.vanilla("minecraft:redstone", Items.redstone);
        ForgeIngredient eye = ForgeIngredient.vanilla("minecraft:ender_eye", Items.ender_eye);

        Map<Character, ForgeIngredient> key = key('G', gold);
        key.put('A', amethyst);
        key.put('S', steel);
        list.add(shaped("orbit_formation", items.formation, 1, key, "GAG", "ASA", "GAG"));

        satellite(
            list,
            items,
            OrbitRole.COLLECT,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.vanillaBlock("minecraft:hopper", Blocks.hopper));
        satellite(
            list,
            items,
            OrbitRole.SHOOT,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.vanillaBlock("minecraft:dispenser", Blocks.dispenser));
        satellite(
            list,
            items,
            OrbitRole.HEAL,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.vanilla("minecraft:glistering_melon_slice", Items.speckled_melon));
        satellite(
            list,
            items,
            OrbitRole.LIGHT,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.vanillaBlock("minecraft:glowstone", Blocks.glowstone));
        satellite(
            list,
            items,
            OrbitRole.SHIELD,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.compat(
                "minecraft:shield",
                null,
                Items.iron_ingot,
                "minecraft:shield",
                "etfuturum:shield",
                "battlegear2:shield"));
        satellite(
            list,
            items,
            OrbitRole.REPAIR,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.vanillaBlock("minecraft:anvil", Blocks.anvil));
        satellite(
            list,
            items,
            OrbitRole.COMET,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.vanilla("minecraft:feather", Items.feather));
        satellite(
            list,
            items,
            OrbitRole.MAGIC,
            amethyst,
            iron,
            redstone,
            ForgeIngredient.vanillaBlock("minecraft:lapis_block", Blocks.lapis_block));

        ForgeIngredient ember = ForgeIngredient.item("scc:red_dwarf_ember", ForgeMaterials.RED_DWARF_EMBER);
        ForgeIngredient plasma = ForgeIngredient.item("scc:blue_plasma", ForgeMaterials.BLUE_PLASMA);
        ForgeIngredient endCrystal = ForgeIngredient
            .compat("minecraft:end_crystal", null, Items.ghast_tear, "minecraft:end_crystal", "etfuturum:end_crystal");

        key = key('A', amethyst);
        key.put('E', ember);
        key.put('S', steel);
        key.put('C', eye);
        list.add(shaped("constellation_expansion_i", items.expansionI, 1, key, "AEA", "SCS", "AEA"));

        key = key('A', amethyst);
        key.put('E', plasma);
        key.put('S', steel);
        key.put('C', endCrystal);
        list.add(shaped("constellation_expansion_ii", items.expansionII, 1, key, "AEA", "SCS", "AEA"));

        key = key('G', gold);
        key.put('A', amethyst);
        key.put('E', eye);
        key.put('Q', ForgeIngredient.vanillaBlock("minecraft:quartz_block", Blocks.quartz_block));
        list.add(shaped("constellation_pedestal", items.pedestal, 1, key, "GAG", "QEQ", "QQQ"));

        return Collections.unmodifiableList(list);
    }

    private static void satellite(List<ForgeCrafting.Definition> list, GameItems items, OrbitRole role,
        ForgeIngredient amethyst, ForgeIngredient iron, ForgeIngredient redstone, ForgeIngredient middle) {
        Map<Character, ForgeIngredient> key = key('A', amethyst);
        key.put('I', iron);
        key.put('X', middle);
        key.put('R', redstone);
        list.add(shaped("orbit_satellite_" + role.id, items.satellite(role), 1, key, " A ", "IXI", " R "));
    }

    private static Map<Character, ForgeIngredient> key(char symbol, ForgeIngredient ingredient) {
        Map<Character, ForgeIngredient> key = new LinkedHashMap<Character, ForgeIngredient>();
        key.put(Character.valueOf(symbol), ingredient);
        return key;
    }

    private static ForgeCrafting.Definition shaped(String id, Item item, int count, Map<Character, ForgeIngredient> key,
        String... pattern) {
        return ForgeCrafting.shaped(id, new ItemStack(item, count), Arrays.asList(pattern), key);
    }

    /** The recipes registered for a given magic-mod state; the Magic Ward recipe is hidden without magic mods. */
    public static List<ForgeCrafting.Definition> visibleDefinitions(GameItems items, boolean magicLoaded) {
        List<ForgeCrafting.Definition> definitions = definitions(items);
        if (magicLoaded) {
            return definitions;
        }
        List<ForgeCrafting.Definition> visible = new ArrayList<ForgeCrafting.Definition>(definitions.size());
        for (ForgeCrafting.Definition definition : definitions) {
            if (!"orbit_satellite_magic".equals(definition.id())) {
                visible.add(definition);
            }
        }
        return Collections.unmodifiableList(visible);
    }

    static int register(Configuration config) {
        return ForgeCrafting.register(config, visibleDefinitions(GameItems.current(), OrbitMagic.anyLoaded()));
    }
}
