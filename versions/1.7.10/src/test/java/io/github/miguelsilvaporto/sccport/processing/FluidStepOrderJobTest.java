package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

class FluidStepOrderJobTest {

    private static final FluidKey RUBBER = FluidKey.of(new Fluid("test_job_rubber"), null);

    @Test
    void orderJobRunsFluidOnlyStepThenUsesThatFluidInTheNextMachine() {
        Item dust = item("job_dust");
        Item ingot = item("job_ingot");
        CraftRecipe fluidRecipe = CraftRecipe.machine(
            null,
            "test:chem",
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(stack(dust, 1))),
            null,
            Collections.singletonMap(RUBBER, Long.valueOf(144L)),
            20,
            32L,
            null,
            Collections.singletonList(new CraftRecipe.FluidOutput(RUBBER, 144L, 10000)));
        CraftRecipe itemRecipe = CraftRecipe.machine(
            stack(ingot, 1),
            "test:solid",
            Collections.<Ingredient>emptyList(),
            Collections.<Ingredient>emptyList(),
            Collections.singletonMap(RUBBER, Long.valueOf(144L)),
            null,
            20,
            32L,
            null,
            null);
        TestSource source = new TestSource().add(fluidRecipe).add(itemRecipe);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(ItemKey.of(stack(dust, 1)), Long.valueOf(1L));
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("test:chem", 1, 32L, true)
            .machine("test:solid", 1, 32L, true)
            .build();
        CraftPlan plan = CraftPlanner.plan(
            stack(ingot, 1),
            1L,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            env,
            null);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " fluid=" + plan.getMissingFluids());
        assertEquals(2, plan.getSteps().size());

        TaughtRecipe chemTaught = MachineRecipes.fromCraftRecipe(fluidRecipe);
        TaughtRecipe solidTaught = MachineRecipes.fromCraftRecipe(itemRecipe);
        assertNotNull(chemTaught);
        assertTrue(chemTaught.fluidOnly());
        FakeMachine chem = new FakeMachine("chem", "test:chem").attach(chemTaught, 2);
        FakeMachine solid = new FakeMachine("solid", "test:solid").attach(solidTaught, 2);
        JobHost host = new JobHost();
        host.storage.put(dust, 1);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 64, 1, chem));
        host.slots.add(new ProcessingOrderHost.MachineSlot(2, 64, 1, solid));
        ProcessingOrderJob job = ProcessingOrderJob.create(7L, 1, 64, 1, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));

        for (int i = 0; i < 80 && !job.isFinished(); i++) {
            job.tick(host);
            chem.tick();
            solid.tick();
        }

        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(1L, host.storage.count(ItemKey.of(stack(ingot, 1))));
        assertEquals(0L, host.fluids.getAmount(RUBBER));
        assertEquals(0L, host.storage.count(ItemKey.of(stack(dust, 1))));
        assertTrue(chem.outputFluids.isEmpty(), "fluid left in the chemical reactor tank");
        assertTrue(solid.fluids.isEmpty(), "fluid left in the solidifier input tank");
    }

    private static final class JobHost implements ProcessingOrderHost {

        final TestStore storage = new TestStore();
        final TestFluidStore fluids = new TestFluidStore();
        final List<MachineSlot> slots = new ArrayList<MachineSlot>();
        String message = "";

        @Override
        public int anchorX() {
            return 1;
        }

        @Override
        public int anchorY() {
            return 64;
        }

        @Override
        public int anchorZ() {
            return 1;
        }

        @Override
        public ItemStore storage() {
            return storage;
        }

        @Override
        public FluidStore fluids() {
            return fluids;
        }

        @Override
        public List<MachineSlot> machines() {
            return new ArrayList<MachineSlot>(slots);
        }

        @Override
        public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
            long target, long runsDone, long runsPlanned) {
            this.message = message == null ? "" : message;
        }

        @Override
        public void clearProgress(int x, int y, int z) {}
    }

    private static final class TestSource implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> items = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        private final Map<FluidKey, List<CraftRecipe>> fluids = new LinkedHashMap<FluidKey, List<CraftRecipe>>();

        TestSource add(CraftRecipe recipe) {
            if (recipe.getOutputKey() != null) {
                List<CraftRecipe> list = items.get(recipe.getOutputKey());
                if (list == null) {
                    list = new ArrayList<CraftRecipe>();
                    items.put(recipe.getOutputKey(), list);
                }
                list.add(recipe);
            }
            for (FluidKey fluid : recipe.getFluidOutputs().keySet()) {
                List<CraftRecipe> list = fluids.get(fluid);
                if (list == null) {
                    list = new ArrayList<CraftRecipe>();
                    fluids.put(fluid, list);
                }
                list.add(recipe);
            }
            return this;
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
