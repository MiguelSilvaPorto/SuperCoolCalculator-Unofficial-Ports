/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting recipes,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), data/scc/recipe/gravity_*.json, star_lasso.json,
 * star_bubble.json and little_star.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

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

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

public final class GravityRecipes {

    /** Items the recipes need; tests bring their own, as the registry needs the game. */
    public static final class GameItems {

        final Item lift;
        final Item gauntlet;
        final Item lasso;
        final Item bubble;
        final Item grenade;
        final Item star;
        final Item cable;

        GameItems(Item lift, Item gauntlet, Item lasso, Item bubble, Item grenade, Item star, Item cable) {
            this.lift = lift;
            this.gauntlet = gauntlet;
            this.lasso = lasso;
            this.bubble = bubble;
            this.grenade = grenade;
            this.star = star;
            this.cable = cable;
        }

        static GameItems current() {
            return new GameItems(
                Item.getItemFromBlock(GravityContent.LIFT),
                GravityContent.GAUNTLET,
                GravityContent.LASSO,
                GravityContent.BUBBLE,
                GravityContent.GRENADE,
                GravityContent.LITTLE_STAR,
                Item.getItemFromBlock(SccPort.cable));
        }

        public static GameItems dummy() {
            return new GameItems(new Item(), new Item(), new Item(), new Item(), new Item(), new Item(), new Item());
        }
    }

    private GravityRecipes() {}

    public static List<ForgeCrafting.Definition> definitions(GameItems items) {
        List<ForgeCrafting.Definition> list = new ArrayList<ForgeCrafting.Definition>();
        ForgeIngredient iron = ForgeIngredient.vanilla("minecraft:iron_ingot", Items.iron_ingot);
        ForgeIngredient pearl = ForgeIngredient.vanilla("minecraft:ender_pearl", Items.ender_pearl);
        ForgeIngredient amethyst = ForgeIngredient.compat(
            "minecraft:amethyst_shard",
            "gemAmethyst",
            Items.quartz,
            "minecraft:amethyst_shard",
            "etfuturum:amethyst_shard");

        Map<Character, ForgeIngredient> key = key('I', iron);
        key.put('F', ForgeIngredient.vanilla("minecraft:feather", Items.feather));
        key.put('P', pearl);
        key.put('C', ForgeIngredient.item("scc:cable", items.cable));
        list.add(shaped("gravity_lift", items.lift, 2, key, "IFI", "IPI", "ICI"));

        key = key('I', iron);
        key.put('E', ForgeIngredient.vanilla("minecraft:ender_eye", Items.ender_eye));
        key.put('S', ForgeIngredient.item("scc:stellar_steel_ingot", ForgeMaterials.STELLAR_STEEL_INGOT));
        key.put('L', ForgeIngredient.vanilla("minecraft:leather", Items.leather));
        list.add(shaped("gravity_gauntlet", items.gauntlet, 1, key, "IEI", "ISI", " L "));

        key = key('S', ForgeIngredient.vanilla("minecraft:string", Items.string));
        key.put('G', ForgeIngredient.vanilla("minecraft:gold_ingot", Items.gold_ingot));
        key.put('P', pearl);
        key.put('L', ForgeIngredient.vanilla("minecraft:lead", Items.lead));
        list.add(shaped("star_lasso", items.lasso, 1, key, "SGS", "GPG", "SGL"));

        key = key('G', ForgeIngredient.vanillaBlock("minecraft:glass", Blocks.glass));
        key.put('A', amethyst);
        key.put('P', pearl);
        list.add(shaped("star_bubble", items.bubble, 4, key, "GAG", "APA", "GAG"));

        key = key('A', amethyst);
        key.put('I', iron);
        key.put('P', pearl);
        list.add(shaped("gravity_grenade", items.grenade, 4, key, "AIA", "IPI", "AIA"));

        key = key('S', ForgeIngredient.item("scc:star_shard", ForgeMaterials.STAR_SHARD));
        key.put('D', ForgeIngredient.vanilla("minecraft:glowstone_dust", Items.glowstone_dust));
        key.put('C', ForgeIngredient.item("scc:sun_core", ForgeMaterials.SUN_CORE));
        list.add(shaped("little_star", items.star, 1, key, "SDS", "DCD", "SDS"));
        return Collections.unmodifiableList(list);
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

    static int register(Configuration config) {
        return ForgeCrafting.register(config, definitions(GameItems.current()));
    }
}
