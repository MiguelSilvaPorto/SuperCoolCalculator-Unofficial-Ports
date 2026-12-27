package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

class CraftPlannerCancellationTest {

    @Test
    void cancellationStopsTheRecipeSearchInsideItsLoops() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        Ingredient[] slots = new Ingredient[50000];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = Ingredient.of(TestItems.stack(base, 1));
        }
        source.add(CraftRecipe.of(TestItems.stack(out, 1), slots));
        final AtomicInteger checks = new AtomicInteger();
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThrows(
                CancellationException.class,
                () -> CraftPlanner.plan(
                    TestItems.stack(out, 1),
                    1L,
                    CraftTestUtil.stock(TestItems.stack(base, 50000)),
                    source,
                    FluidStore.empty(),
                    FluidOption.AUTO,
                    java.util.Collections.<io.github.miguelsilvaporto.sccport.storage.ItemKey>emptyList(),
                    java.util.Collections.<io.github.miguelsilvaporto.sccport.storage.ItemKey, Long>emptyMap(),
                    java.util.Collections.<io.github.miguelsilvaporto.sccport.storage.ItemKey>emptySet(),
                    () -> checks.incrementAndGet() > 20));
        });
        org.junit.jupiter.api.Assertions.assertTrue(checks.get() > 20);
    }
}
