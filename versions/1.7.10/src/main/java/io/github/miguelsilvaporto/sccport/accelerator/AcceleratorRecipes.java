/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting-table recipe of the Job Accelerator translated from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), x/data/scc/recipe/job_accelerator.json: IQI / QCQ / IQI with iron ingots,
 * quartz and a calculation crafter.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;

import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;

/** The Job Accelerator crafting recipe, switchable by recipe id through the server config. */
public final class AcceleratorRecipes {

    public static final String ID = "job_accelerator";

    private AcceleratorRecipes() {}

    /** Items needed to build the definition; injectable so tests avoid Forge registration. */
    public static final class GameItems {

        public final Item accelerator;
        public final Item calculationCrafter;

        public GameItems(Item accelerator, Item calculationCrafter) {
            if (accelerator == null || calculationCrafter == null) {
                throw new IllegalArgumentException("job accelerator recipe items");
            }
            this.accelerator = accelerator;
            this.calculationCrafter = calculationCrafter;
        }

        public static GameItems dummy() {
            return new GameItems(new Item(), new Item());
        }
    }

    public static List<ForgeCrafting.Definition> definitions(GameItems items) {
        if (items == null) {
            throw new IllegalArgumentException("items");
        }
        Map<Character, ForgeIngredient> key = new LinkedHashMap<Character, ForgeIngredient>();
        key.put('I', ForgeIngredient.vanilla("minecraft:iron_ingot", Items.iron_ingot));
        key.put('Q', ForgeIngredient.vanilla("minecraft:quartz", Items.quartz));
        key.put('C', ForgeIngredient.item("scc:calculation_crafter", items.calculationCrafter));
        return Collections.unmodifiableList(
            Arrays.asList(
                ForgeCrafting
                    .shaped(ID, new ItemStack(items.accelerator, 1), Arrays.asList("IQI", "QCQ", "IQI"), key)));
    }

    public static int register(Configuration config, GameItems items) {
        return ForgeCrafting.register(config, definitions(items));
    }
}
