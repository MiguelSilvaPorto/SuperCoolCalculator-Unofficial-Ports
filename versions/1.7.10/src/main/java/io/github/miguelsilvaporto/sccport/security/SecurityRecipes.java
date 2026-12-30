/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Security Terminal recipe from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * x/data/scc/recipe/security_terminal.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.oredict.ShapedOreRecipe;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

/** The IR/GD/III Security Terminal recipe, switchable like every other recipe. */
public final class SecurityRecipes {

    public static final String KEY = "security_terminal";

    private SecurityRecipes() {}

    public static boolean enabled(Configuration config) {
        return config == null || config.getBoolean(KEY, SccRecipes.CATEGORY, true, "Enable crafting recipe " + KEY);
    }

    public static boolean register(Configuration config) {
        if (!enabled(config) || SccPort.securityTerminal == null || SccPort.storageTerminal == null) {
            return false;
        }
        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                new ItemStack(SccPort.securityTerminal, 1, 0),
                "IRI",
                "GDG",
                "III",
                'I',
                Items.iron_ingot,
                'R',
                Items.redstone,
                'G',
                Items.gold_ingot,
                'D',
                SccPort.storageTerminal));
        return true;
    }
}
