package io.github.miguelsilvaporto.sccport.order;

import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.processing.FluidOutputStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class FluidOutputStorageTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    @Test
    void machineFluidOutputsRequireRoomInTheNetwork() {
        Item target = resolver.item();
        Item base = resolver.item();
        Fluid fluid = resolver.fluid();
        FluidKey fluidKey = FluidKey.of(fluid, null);
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        CraftRecipe machine = CraftRecipe.machine(
            stack(target, 1),
            "test:chem",
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(stack(base, 1))),
            null,
            Collections.singletonMap(fluidKey, 250L));
        source.add(machine);
        Map<ItemKey, Long> liveStock = stock(stack(base, 2));
        CraftPlan plan = OrderPlanning.planCraft(
            stack(target, 1),
            2,
            liveStock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE);
        assertTrue(plan.isPossible(), String.valueOf(plan.getMissingItems()));
        assertEquals(
            Long.valueOf(500L),
            FluidOutputStorage.requiredFluidStorage(plan)
                .get(fluidKey));
        assertFalse(FluidOutputStorage.hasEnoughFluidStorage(plan, new LimitedStore(fluidKey, 499L)));
        assertEquals(fluidKey, FluidOutputStorage.missingFluidStorage(plan, new LimitedStore(fluidKey, 499L)));
        assertTrue(FluidOutputStorage.hasEnoughFluidStorage(plan, new LimitedStore(fluidKey, 500L)));
        assertFalse(FluidOutputStorage.hasEnoughFluidStorage(plan, FluidStore.empty()));
    }

    private static final class LimitedStore implements FluidStore {

        private final FluidKey allowed;
        private final long capacity;

        LimitedStore(FluidKey allowed, long capacity) {
            this.allowed = allowed;
            this.capacity = capacity;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            return 0L;
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            return 0L;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || !fluid.equals(allowed) || amount <= 0L) {
                return 0L;
            }
            return Math.min(capacity, amount);
        }
    }
}
