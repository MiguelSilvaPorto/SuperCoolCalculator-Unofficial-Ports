package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Real-GTNH review probe ("robot") for the programmed-circuit rules.
 *
 * <p>Run <b>after</b> GregTech post-init has registered its RecipeMaps (for example from a
 * throwaway server command or dev-only event handler in a GTNH 2.9.3 workspace that also has
 * this mod's classes). It is not a standalone unit test: RecipeMaps cannot be initialised
 * without the GTNH game/mod bootstrap. It never edits a world or inventory; it verifies the
 * real maps with GT's own FindRecipeQuery and prints concrete recipes/items that the reviewer
 * runs in the game using the checklist in docs/research/gregtech-circuits.md.</p>
 *
 * <p>Call {@link #run()} on the server thread. The return value is the number of failures.</p>
 */
public final class ProvaCircuito {

    private ProvaCircuito() {}

    private static int passed;
    private static int failed;

    public static int run() {
        passed = 0;
        failed = 0;
        RecipeMap<?>[] maps = new RecipeMap<?>[] {
            RecipeMaps.maceratorRecipes,
            RecipeMaps.assemblerRecipes,
            RecipeMaps.laserEngraverRecipes,
            RecipeMaps.extruderRecipes,
            RecipeMaps.formingPressRecipes,
            RecipeMaps.chemicalReactorRecipes,
            RecipeMaps.circuitAssemblerRecipes,
            RecipeMaps.multiblockChemicalReactorRecipes
        };
        TaughtRecipe ghostExample = null;
        TaughtRecipe specialExample = null;
        TaughtRecipe nonGhostExample = null;
        TaughtRecipe pairFirst = null;
        TaughtRecipe pairSecond = null;
        String pairMap = null;
        String pairMachine = null;
        for (RecipeMap<?> map : maps) {
            if (map == null) {
                continue;
            }
            String machineType = "gregtech:" + map.unlocalizedName;
            List<TaughtRecipe> converted = GregTechRecipes.recipes(map);
            if (converted.isEmpty()) {
                continue;
            }
            for (TaughtRecipe recipe : converted) {
                if (recipe.circuit() != null && recipe.circuitGhostable() && ghostExample == null) {
                    ghostExample = recipe;
                    checkQuery(map, recipe, true, "ghost query in " + map.unlocalizedName);
                    checkQuery(map, recipe, false, "real item query in " + map.unlocalizedName);
                }
                if (recipe.specialItem() != null && specialExample == null) {
                    specialExample = recipe;
                    checkQuery(map, recipe, recipe.circuit() != null && recipe.circuitGhostable(),
                        "special slot query in " + map.unlocalizedName);
                }
                if (recipe.circuit() != null && !recipe.circuitGhostable() && nonGhostExample == null) {
                    nonGhostExample = recipe;
                    checkQuery(map, recipe, false, "non-ghost circuit query in " + map.unlocalizedName);
                }
            }
            if (pairFirst == null) {
                Map<String, List<TaughtRecipe>> groups = new LinkedHashMap<String, List<TaughtRecipe>>();
                for (TaughtRecipe recipe : converted) {
                    if (recipe.circuit() == null) {
                        continue;
                    }
                    String key = groupKey(recipe);
                    List<TaughtRecipe> group = groups.get(key);
                    if (group == null) {
                        group = new ArrayList<TaughtRecipe>();
                        groups.put(key, group);
                    }
                    for (TaughtRecipe other : group) {
                        if (!recipe.circuit().equals(other.circuit())
                            && !recipe.output().equals(other.output())) {
                            pairFirst = other;
                            pairSecond = recipe;
                            pairMap = map.unlocalizedName;
                            pairMachine = machineType;
                            break;
                        }
                    }
                    group.add(recipe);
                    if (pairFirst != null) {
                        break;
                    }
                }
            }
        }
        if (ghostExample != null) {
            pass("real ghost-circuit recipe found: " + describeRecipe(ghostExample));
        } else {
            fail("no real recipe with a ghostable circuit was found");
        }
        if (pairFirst != null && pairSecond != null) {
            pass("real recipes differing only by circuit in " + pairMap + ": "
                + describeRecipe(pairFirst) + "  VS  " + describeRecipe(pairSecond));
            RecipeMap<?> pairRecipeMap = mapByName(maps, pairMap);
            if (pairRecipeMap != null) {
                checkQuery(pairRecipeMap, pairFirst, true, "pair first query");
                checkQuery(pairRecipeMap, pairSecond, true, "pair second query");
            }
        } else {
            info("no recipe pair differing only by circuit was found in the selected maps");
        }
        if (specialExample != null) {
            pass("real special-slot recipe found: " + describeRecipe(specialExample));
        } else {
            info("no converted recipe with mSpecialItems was found in the selected maps");
        }
        if (nonGhostExample != null) {
            pass("real non-ghost circuit recipe found: " + describeRecipe(nonGhostExample));
        } else {
            info("no non-ghost circuit item recipe in the selected maps; checked by unit fakes");
        }
        info("printed machine types: " + (pairMachine == null ? "see maps" : pairMachine));
        info("passed=" + passed + " failed=" + failed);
        return failed;
    }

    private static RecipeMap<?> mapByName(RecipeMap<?>[] maps, String name) {
        for (RecipeMap<?> map : maps) {
            if (map != null && map.unlocalizedName.equals(name)) {
                return map;
            }
        }
        return null;
    }

    private static String groupKey(TaughtRecipe recipe) {
        StringBuilder key = new StringBuilder();
        key.append(recipe.consumedPerRun());
        key.append('|');
        key.append(recipe.toolKeys());
        key.append('|');
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            key.append(fluid.fluid())
                .append('=')
                .append(fluid.amount())
                .append(',');
        }
        key.append('|')
            .append(recipe.specialItem());
        return key.toString();
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void checkQuery(RecipeMap<?> map, TaughtRecipe recipe, boolean ghostCircuit, String label) {
        try {
            List<ItemStack> itemList = new ArrayList<ItemStack>();
            for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
                .entrySet()) {
                long count = entry.getValue() == null ? 0L : entry.getValue()
                    .longValue();
                if (count > 0L) {
                    itemList.add(entry.getKey()
                        .toStack((int) Math.min(Integer.MAX_VALUE, count)));
                }
            }
            for (ItemKey tool : recipe.toolKeys()) {
                itemList.add(tool.toStack(1));
            }
            if (recipe.circuit() != null) {
                ItemStack circuit = recipe.circuit()
                    .toStack(1);
                if (ghostCircuit && recipe.circuitGhostable()) {
                    circuit.stackSize = 0;
                }
                itemList.add(circuit);
            }
            if (recipe.specialItem() != null) {
                itemList.add(recipe.specialItem()
                    .toStack(1));
            }
            Map<FluidKey, Long> fluidAmounts = new LinkedHashMap<FluidKey, Long>();
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                Long current = fluidAmounts.get(fluid.fluid());
                fluidAmounts.put(
                    fluid.fluid(),
                    Long.valueOf((current == null ? 0L : current.longValue()) + fluid.amount()));
            }
            List<FluidStack> fluidList = new ArrayList<FluidStack>();
            for (Map.Entry<FluidKey, Long> entry : fluidAmounts.entrySet()) {
                fluidList.add(entry.getKey()
                    .toFluidStack(entry.getValue()
                        .longValue()));
            }
            ItemStack special = recipe.specialItem() == null ? null : recipe.specialItem()
                .toStack(1);
            long voltage = 1L << 50;
            GTRecipe found = (GTRecipe) ((RecipeMap) map).findRecipeQuery()
                .items(itemList.toArray(new ItemStack[0]))
                .fluids(fluidList.toArray(new FluidStack[0]))
                .specialSlot(special)
                .voltage(voltage)
                .cachedRecipe(null)
                .find();
            if (found == null) {
                fail(label + ": GT found no recipe for " + describeRecipe(recipe));
                return;
            }
            TaughtRecipe actual = GregTechRecipes.convert(
                found,
                "gregtech:" + map.unlocalizedName,
                map.unlocalizedName);
            if (actual == null || !GregTechValidation.sameRecipe(recipe, actual)) {
                fail(label + ": GT found a different recipe for " + describeRecipe(recipe));
                return;
            }
            pass(label + ": " + describeRecipe(recipe));
        } catch (Throwable error) {
            fail(label + ": " + error);
        }
    }

    private static String describeRecipe(TaughtRecipe recipe) {
        StringBuilder text = new StringBuilder();
        text.append(recipe.machineType())
            .append(": ")
            .append(recipe.consumedPerRun())
            .append(" -> ")
            .append(recipe.outputCount())
            .append('x')
            .append(display(recipe.output()));
        if (recipe.circuit() != null) {
            text.append(" circuit=")
                .append(display(recipe.circuit()));
        }
        if (recipe.specialItem() != null) {
            text.append(" special=")
                .append(display(recipe.specialItem()));
        }
        if (!recipe.fluidIngredients()
            .isEmpty()) {
            text.append(" fluids=")
                .append(recipe.fluidIngredients());
        }
        return text.toString();
    }

    private static String display(ItemKey key) {
        if (key == null) {
            return "none";
        }
        return key.toStack(1)
            .getDisplayName() + "(damage " + key.getDamage() + ")";
    }

    private static void pass(String text) {
        passed++;
        System.out.println("[ProvaCircuito] PASS " + text);
    }

    private static void info(String text) {
        System.out.println("[ProvaCircuito] INFO " + text);
    }

    private static void fail(String text) {
        failed++;
        System.out.println("[ProvaCircuito] FAIL " + text);
    }

    /** Not for normal startup; run() must be called after GregTech post-init. */
    public static void main(String[] args) {
        int failures = run();
        if (failures != 0) {
            throw new AssertionError(failures + " ProvaCircuito failures");
        }
    }
}
