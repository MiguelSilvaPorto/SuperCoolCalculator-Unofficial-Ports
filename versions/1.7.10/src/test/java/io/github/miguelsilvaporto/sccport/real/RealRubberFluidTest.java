package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Rubber Bar through the hand, alloy smelter, chemical reactor and fluid solidifier. */
class RealRubberFluidTest {

    @BeforeAll
    static void requireRealRecipes() {
        org.junit.jupiter.api.Assumptions
            .assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        org.junit.jupiter.api.Assumptions
            .assumeTrue(
                !RealRecipes.configuredCompleteFolder(),
                "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
    }

    private static final int RUBBER_BAR = 19044;
    private static final int RAW_RUBBER_DUST = 13667;
    private static final int SULFUR_DUST = 11892;
    private static final int MOLD_INGOT = 62563;

    @Test
    void rubberBarRoutesAndTheirCosts() {
        RealRecipes real = RealRecipes.loadConfigured();
        ItemKey target = real.key(RUBBER_BAR);
        ItemKey raw = real.key(RAW_RUBBER_DUST);
        ItemKey sulfur = real.key(SULFUR_DUST);
        ItemKey mold = real.key(MOLD_INGOT);
        FluidKey moltenRubber = real.fluidKey("molten.rubber");
        ItemStack bar = target.toStack(1);
        ItemStack rawStack = raw.toStack(1);
        ItemStack sulfurStack = sulfur.toStack(1);

        CraftRecipe hand = CraftRecipe.of(
            bar,
            Arrays.asList(
                Ingredient.of(rawStack),
                Ingredient.of(rawStack),
                Ingredient.of(rawStack),
                Ingredient.of(sulfurStack)),
            "fixture:hand-rubber");
        CraftRecipe alloy = CraftRecipe.machine(
            bar,
            "gregtech:gt.recipe.alloysmelter",
            Collections.<Ingredient>emptyList(),
            Arrays.asList(
                Ingredient.of(rawStack),
                Ingredient.of(rawStack),
                Ingredient.of(rawStack),
                Ingredient.of(sulfurStack)),
            null,
            null,
            100,
            32L,
            null,
            null);
        CraftRecipe chemical = CraftRecipe.machine(
            null,
            "gregtech:gt.recipe.chemicalreactor",
            Collections.<Ingredient>emptyList(),
            Arrays.asList(Ingredient.of(rawStack), Ingredient.of(sulfurStack)),
            null,
            Collections.singletonMap(moltenRubber, Long.valueOf(144L)),
            200,
            32L,
            null,
            Collections.singletonList(new CraftRecipe.FluidOutput(moltenRubber, 144L, 10000)));
        CraftRecipe solidifier = CraftRecipe.machine(
            bar,
            "gregtech:gt.recipe.fluidsolidifier",
            Collections.singletonList(Ingredient.of(mold.toStack(1))),
            Collections.<Ingredient>emptyList(),
            Collections.singletonMap(moltenRubber, Long.valueOf(144L)),
            null,
            20,
            32L,
            null,
            null);

        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(raw, Long.valueOf(12L));
        stock.put(sulfur, Long.valueOf(4L));
        stock.put(mold, Long.valueOf(1L));
        PlanEnvironment handEnv = PlanEnvironment.builder()
            .noMachines()
            .build();
        PlanEnvironment alloyEnv = PlanEnvironment.builder()
            .machine("gregtech:gt.recipe.alloysmelter", 1, 32L, true)
            .build();
        PlanEnvironment fluidEnv = PlanEnvironment.builder()
            .machine("gregtech:gt.recipe.chemicalreactor", 1, 32L, true)
            .machine("gregtech:gt.recipe.fluidsolidifier", 1, 32L, true)
            .build();

        CraftPlan handPlan = plan(bar, stock, new Source(hand), handEnv);
        CraftPlan alloyPlan = plan(bar, stock, new Source(alloy), alloyEnv);
        CraftPlan fluidPlan = plan(bar, stock, new Source(Arrays.asList(chemical, solidifier)), fluidEnv);

        assertTrue(handPlan.isPossible(), describe(handPlan));
        assertTrue(alloyPlan.isPossible(), describe(alloyPlan));
        assertTrue(fluidPlan.isPossible(), describe(fluidPlan));
        assertEquals(
            2,
            fluidPlan.getSteps()
                .size());
        assertTrue(
            fluidPlan.getFluidUsed()
                .isEmpty());

        long handRaw = amount(handPlan, raw);
        long alloyRaw = amount(alloyPlan, raw);
        long fluidRaw = amount(fluidPlan, raw);
        assertEquals(3L, handRaw);
        assertEquals(3L, alloyRaw);
        assertEquals(1L, fluidRaw, "chemical reactor uses one raw rubber dust");
        double handTime = ticks(handPlan, handEnv);
        double alloyTime = ticks(alloyPlan, alloyEnv);
        double fluidTime = ticks(fluidPlan, fluidEnv);
        System.out.println(
            "RUBBER hand raw=" + handRaw
                + " sulfur="
                + amount(handPlan, sulfur)
                + " time="
                + handTime
                + " material="
                + handPlan.getMaterialCost()
                + " steps="
                + handPlan.getSteps()
                    .size());
        System.out.println(
            "RUBBER alloy raw=" + alloyRaw
                + " sulfur="
                + amount(alloyPlan, sulfur)
                + " time="
                + alloyTime
                + " material="
                + alloyPlan.getMaterialCost()
                + " steps="
                + alloyPlan.getSteps()
                    .size());
        System.out.println(
            "RUBBER fluid raw=" + fluidRaw
                + " sulfur="
                + amount(fluidPlan, sulfur)
                + " time="
                + fluidTime
                + " material="
                + fluidPlan.getMaterialCost()
                + " steps="
                + fluidPlan.getSteps()
                    .size());
        assertTrue(fluidTime > handTime, "two machine steps take longer than the hand recipe");
        assertTrue(fluidRaw < alloyRaw, "chemical route costs less raw rubber dust");
    }

    private static CraftPlan plan(ItemStack target, Map<ItemKey, Long> stock, RecipeSource source,
        PlanEnvironment env) {
        Map<ItemKey, Long> planning = new LinkedHashMap<ItemKey, Long>(stock);
        planning.remove(ItemKey.of(target));
        return CraftPlanner.plan(
            target,
            1L,
            planning,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            env,
            null);
    }

    private static long amount(CraftPlan plan, ItemKey key) {
        Long value = plan.getItemsTaken()
            .get(key);
        return value == null ? 0L : value.longValue();
    }

    private static double ticks(CraftPlan plan, PlanEnvironment env) {
        double ticks = 0.0D;
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            if (recipe.isMachineRecipe()) {
                PlanEnvironment.MachineTiming timing = env
                    .machineTiming(recipe.getMachineType(), recipe.getDurationTicks(), recipe.getEuPerTick());
                ticks += timing.getTicksPerRun() * (double) step.getTimes();
            } else {
                ticks += env.tableTicks(step.getTimes());
            }
        }
        return ticks;
    }

    private static String describe(CraftPlan plan) {
        return "possible=" + plan.isPossible()
            + " problem="
            + plan.getProblem()
            + " missing="
            + plan.getMissingItems()
            + " missingFluids="
            + plan.getMissingFluids()
            + " steps="
            + plan.getSteps()
                .size();
    }

    private static final class Source implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> items = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        private final Map<FluidKey, List<CraftRecipe>> fluids = new LinkedHashMap<FluidKey, List<CraftRecipe>>();

        Source(CraftRecipe... recipes) {
            this(Arrays.asList(recipes));
        }

        Source(List<CraftRecipe> recipes) {
            for (CraftRecipe recipe : recipes) {
                if (recipe.getOutputKey() != null) {
                    List<CraftRecipe> list = items.get(recipe.getOutputKey());
                    if (list == null) {
                        list = new ArrayList<CraftRecipe>();
                        items.put(recipe.getOutputKey(), list);
                    }
                    list.add(recipe);
                }
                for (FluidKey fluid : recipe.getFluidOutputs()
                    .keySet()) {
                    List<CraftRecipe> list = fluids.get(fluid);
                    if (list == null) {
                        list = new ArrayList<CraftRecipe>();
                        fluids.put(fluid, list);
                    }
                    list.add(recipe);
                }
            }
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = items.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }

        @Override
        public List<CraftRecipe> recipesForFluid(FluidKey fluid) {
            List<CraftRecipe> list = fluids.get(fluid);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }

        @Override
        public java.util.Set<FluidKey> fluidOutputKeys() {
            return fluids.keySet();
        }
    }
}
