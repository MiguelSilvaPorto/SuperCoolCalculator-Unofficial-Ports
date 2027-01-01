package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Steps that an ME network builds, with a stand-in for AE2. */
class OutsideStepsTest {

    private static final class FakeOrder implements OutsideCrafter.Order {

        final long amount;
        OutsideCrafter.State state = OutsideCrafter.State.PLANNING;
        long delivered;
        boolean cancelled;

        FakeOrder(long amount) {
            this.amount = amount;
        }

        @Override
        public OutsideCrafter.State poll() {
            return state;
        }

        @Override
        public long delivered() {
            return delivered;
        }

        @Override
        public Map<ItemKey, Long> missing() {
            return Collections.emptyMap();
        }

        @Override
        public void cancel() {
            cancelled = true;
        }
    }

    private final ItemKey plate = ItemKey.of(new ItemStack(new Item(), 1));
    private final List<FakeOrder> orders = new ArrayList<FakeOrder>();
    private final OutsideSteps steps = new OutsideSteps();
    private boolean there = true;
    private long inStorage;
    private long now = 1000L;
    private final OutsideCrafter crafter = new OutsideCrafter() {

        @Override
        public Collection<ItemKey> craftables() {
            return Collections.singletonList(plate);
        }

        @Override
        public Order begin(ItemKey key, long amount) {
            if (!there) {
                return null;
            }
            orders.add(new FakeOrder(amount));
            return orders.get(orders.size() - 1);
        }
    };

    private long tick(long needed) {
        now++;
        return steps.tick(0, plate, needed, crafter, new OutsideSteps.Collector() {

            @Override
            public long collect(ItemKey key, long amount) {
                long got = Math.min(amount, inStorage);
                inStorage -= got;
                return got;
            }
        }, now);
    }

    /** The ingredients of such a recipe are the ME network's own business, so there are none to show. */
    @Test
    void anOrderIsMadeFromAPlanWithARecipeWithoutIngredients() {
        TaughtRecipe taught = new TaughtRecipe(
            "ae2",
            OutsideCrafter.AE2,
            plate,
            1,
            Collections.<RecipeIngredient>emptyList());
        TaughtRecipe back = MachineRecipes.fromCraftRecipe(MachineRecipes.toCraftRecipe(taught));
        assertTrue(back != null, "the recipe survives the way through the planner");
        assertEquals(OutsideCrafter.AE2, back.machineType());
        assertEquals(plate, back.output());
    }

    @Test
    void takesWhatIsFinishedAndNeverMore() {
        assertEquals(0L, tick(10L));
        FakeOrder order = orders.get(0);
        assertEquals(10L, order.amount);
        inStorage = 100L; // other items of the same kind already lay there
        assertEquals(0L, tick(10L));
        order.state = OutsideCrafter.State.RUNNING;
        order.delivered = 4L;
        assertEquals(4L, tick(10L));
        assertEquals(0L, tick(6L));
        order.delivered = 10L;
        order.state = OutsideCrafter.State.DONE;
        assertEquals(6L, tick(6L));
        assertEquals(90L, inStorage);
        assertFalse(steps.working());
        assertEquals(1, orders.size());
    }

    @Test
    void waitsForItemsTheStorageShowsLate() {
        tick(10L);
        orders.get(0).state = OutsideCrafter.State.DONE;
        orders.get(0).delivered = 10L;
        assertEquals(0L, tick(10L));
        inStorage = 10L;
        assertEquals(10L, tick(10L));
        assertEquals(1, orders.size());
    }

    @Test
    void ordersAgainWhatSomebodyElseTook() {
        tick(10L);
        orders.get(0).state = OutsideCrafter.State.DONE;
        orders.get(0).delivered = 10L;
        inStorage = 7L;
        assertEquals(7L, tick(10L));
        now += OutsideSteps.RETRY_TICKS;
        tick(3L);
        tick(3L);
        assertEquals(2, orders.size());
        assertEquals(3L, orders.get(1).amount);
    }

    @Test
    void missingIngredientsAreTriedAgainLater() {
        tick(10L);
        orders.get(0).state = OutsideCrafter.State.MISSING;
        tick(10L);
        assertTrue(orders.get(0).cancelled);
        assertFalse(
            steps.message()
                .isEmpty());
        tick(10L);
        assertEquals(1, orders.size());
        now += OutsideSteps.RETRY_TICKS;
        tick(10L);
        assertEquals(2, orders.size());
    }

    @Test
    void aSmallProcessorGetsSmallerOrders() {
        tick(10L);
        orders.get(0).state = OutsideCrafter.State.TOO_SMALL;
        tick(10L);
        tick(10L);
        assertEquals(5L, orders.get(1).amount);
    }

    @Test
    void cancellingAlsoCancelsInAe2() {
        tick(10L);
        orders.get(0).state = OutsideCrafter.State.RUNNING;
        tick(10L);
        steps.cancelAll();
        assertTrue(orders.get(0).cancelled);
        assertFalse(steps.working());
    }

    @Test
    void aNetworkThatIsGoneDoesNotFailTheOrder() {
        there = false;
        assertEquals(0L, tick(10L));
        assertFalse(steps.working());
        there = true;
        now += OutsideSteps.RETRY_TICKS;
        tick(10L);
        assertTrue(steps.working());
    }

    @Test
    void anOrderForAPatternOfAe2GoesToAe2() {
        ItemStack ingot = new ItemStack(new Item(), 1);
        final CraftRecipe byHand = CraftRecipe.of(plate.toStack(1), Ingredient.of(ingot));
        RecipeSource table = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return output.equals(plate) ? Collections.singletonList(byHand) : Collections.<CraftRecipe>emptyList();
            }
        };
        RecipeSource source = MachineRecipeSource
            .lazy(table, Collections.<String>emptyList(), OutsideCrafters.recipes(crafter));
        PlanEnvironment environment = PlanEnvironment.builder()
            .machine(OutsideCrafter.AE2, 1, 32L, true)
            .build();
        for (long ingots : new long[] { 0L, 64L }) {
            CraftPlan plan = OrderPlanning.planCraft(
                plate.toStack(1),
                20,
                ingots == 0L ? Collections.<ItemKey, Long>emptyMap()
                    : Collections.singletonMap(ItemKey.of(ingot), ingots),
                source,
                FluidStore.empty(),
                null,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                environment);
            assertTrue(plan.isPossible(), plan.getProblemMessage());
            assertEquals(
                1,
                plan.getSteps()
                    .size());
            CraftStep step = plan.getSteps()
                .get(0);
            assertEquals(
                OutsideCrafter.AE2,
                step.getRecipe()
                    .getMachineType());
            assertEquals(20L, step.getTimes());
            ProcessingOrderJob job = ProcessingOrderJob.create(1L, 0, 0, 0, "", plan, 0);
            assertEquals(
                OutsideCrafter.AE2,
                job.stepList()
                    .get(0).machineType);
        }
    }
}
