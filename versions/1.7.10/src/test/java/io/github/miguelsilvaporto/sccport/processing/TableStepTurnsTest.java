package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** A craft before the machine, with the orders looked at in the turns of the real server. */
class TableStepTurnsTest {

    private static final class CrafterHost extends ManyMachinesTest.MultiHost {

        final TileEntityCalculationCrafter crafter;

        CrafterHost(SccTier tier) {
            crafter = new TileEntityCalculationCrafter(tier);
        }

        @Override
        public long tableCrafts(long order, long wanted) {
            return crafter.craftFor(order, wanted);
        }
    }

    @Test
    void everyCrafterFinishesTheCraftBeforeTheMachine() {
        for (SccTier tier : SccTier.values()) {
            for (long pause : new long[] { 1L, 20L }) {
                int ticks = run(tier, pause);
                assertTrue(
                    pause > 1L || ticks <= tier.ticksPerOperation() + 20,
                    tier.id() + " took " + ticks + " ticks");
            }
        }
    }

    private static int run(SccTier tier, long pause) {
        OrderShare.clear();
        String name = "turns_" + tier.id() + pause;
        final Item block = item("block_" + name);
        final Item dust = item("dust_" + name);
        Item module = item("module_" + name);
        final CraftRecipe unpack = CraftRecipe.of(stack(dust, 9), Ingredient.of(stack(block, 1)));
        RecipeSource table = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return key(dust).equals(output) ? Collections.singletonList(unpack)
                    : Collections.<CraftRecipe>emptyList();
            }
        };
        TaughtRecipe forge = ManyMachinesTest.recipe(name, "test:forge", module, dust);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(block), 1L);
        CraftPlan plan = CraftPlanner.plan(
            stack(module, 1),
            1,
            stock,
            new MachineRecipeSource(table, Collections.singletonList(forge)),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        CrafterHost host = new CrafterHost(tier);
        host.storage.put(block, 1);
        FaithfulMachine machine = new FaithfulMachine(name, "test:forge").attach(forge);
        machine.cookTicks = 2;
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(900L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        OrderTurns turns = new OrderTurns();
        int ticks = 0;
        for (; ticks < 3000 && !job.isFinished(); ticks++) {
            host.ticks++;
            for (ProcessingOrderJob due : turns.due(Collections.singletonList(job), ticks)) {
                due.tick(host);
                turns.done(due, ticks, pause, 1L);
            }
            host.crafter.tickJobs(null, FluidStore.empty(), true, 1.0D);
            machine.tick();
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), name + " " + job.message());
        assertEquals(1L, host.storage.count(key(module)), name);
        assertEquals(8L, host.storage.count(key(dust)), name);
        return ticks;
    }
}
