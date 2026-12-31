package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * The JABBA Better Barrels storage upgrade chain has 81 cores at the top; planning it used to
 * expand every repeated ingredient slot separately and took about a second. Grouping identical
 * slots must keep the same plan and make longer chains cheap.
 */
class UpgradeChainSpeedTest {

    private static final int LOG_STOCK = 100;
    private static final long CHAIN_FIVE_MISSING_LOGS = 609L;

    private static Item item(String name) {
        Item item = new Item();
        item.setUnlocalizedName("probe_" + name);
        return item;
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static CraftRecipe table(ItemStack output, List<ItemStack> inputs, String id) {
        List<Ingredient> ingredients = new ArrayList<Ingredient>(inputs.size());
        for (ItemStack stack : inputs) {
            ingredients.add(Ingredient.of(stack));
        }
        return CraftRecipe.of(output, ingredients, id);
    }

    private static List<ItemStack> stacks(ItemStack... values) {
        return Arrays.asList(values);
    }

    private static final class MapSource implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> byOutput = new LinkedHashMap<ItemKey, List<CraftRecipe>>();

        void add(CraftRecipe recipe) {
            List<CraftRecipe> list = byOutput.get(recipe.getOutputKey());
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                byOutput.put(recipe.getOutputKey(), list);
            }
            list.add(recipe);
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = byOutput.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }

        @Override
        public java.util.Set<ItemKey> outputKeys() {
            return byOutput.keySet();
        }
    }

    private static final class Fixture {

        final MapSource source = new MapSource();
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        final Item core = item("upgrade_core");
        final Item log = item("log");
        final int top;

        Fixture(int upgrades) {
            Item barrel = item("better_barrel");
            Item piston = item("piston");
            Item plank = item("plank");
            Item chest = item("chest");
            Item slab = item("slab");
            Item cobble = item("cobble");
            Item iron = item("iron");
            Item redstone = item("redstone");

            source.add(
                table(
                    new ItemStack(core, 1, 0),
                    stacks(new ItemStack(piston, 1), new ItemStack(barrel, 1), new ItemStack(piston, 1)),
                    "core_base"));
            int[] chain = new int[upgrades + 1];
            chain[0] = 0;
            for (int i = 1; i <= upgrades; i++) {
                chain[i] = i;
            }
            for (int i = 1; i < chain.length; i++) {
                int lower = chain[i - 1];
                int higher = chain[i];
                source.add(
                    table(
                        new ItemStack(core, 1, higher),
                        stacks(
                            new ItemStack(core, 1, lower),
                            new ItemStack(core, 1, lower),
                            new ItemStack(core, 1, lower)),
                        "up_" + lower + "_" + higher));
                source.add(
                    table(
                        new ItemStack(core, 3, lower),
                        stacks(new ItemStack(core, 1, higher)),
                        "down_" + higher + "_" + lower));
            }
            List<ItemStack> barrelInputs = new ArrayList<ItemStack>();
            for (int i = 0; i < 6; i++) {
                barrelInputs.add(new ItemStack(log, 1));
            }
            barrelInputs.add(new ItemStack(chest, 1));
            barrelInputs.add(new ItemStack(slab, 1));
            barrelInputs.add(new ItemStack(slab, 1));
            source.add(table(new ItemStack(barrel, 1), barrelInputs, "barrel"));
            source.add(
                table(
                    new ItemStack(piston, 1),
                    stacks(
                        new ItemStack(plank, 3),
                        new ItemStack(cobble, 4),
                        new ItemStack(iron, 1),
                        new ItemStack(redstone, 1)),
                    "piston"));
            source.add(table(new ItemStack(plank, 4), stacks(new ItemStack(log, 1)), "planks"));
            source.add(
                table(
                    new ItemStack(chest, 1),
                    stacks(
                        new ItemStack(plank, 1),
                        new ItemStack(plank, 1),
                        new ItemStack(plank, 1),
                        new ItemStack(plank, 1),
                        new ItemStack(plank, 1),
                        new ItemStack(plank, 1),
                        new ItemStack(plank, 1),
                        new ItemStack(plank, 1)),
                    "chest"));
            source.add(
                table(
                    new ItemStack(slab, 6),
                    stacks(new ItemStack(plank, 1), new ItemStack(plank, 1), new ItemStack(plank, 1)),
                    "slabs"));

            stock.put(key(cobble, 0), 1000L);
            stock.put(key(iron, 0), 1000L);
            stock.put(key(redstone, 0), 1000L);
            stock.put(key(log, 0), (long) LOG_STOCK);
            top = chain[chain.length - 1];
        }
    }

    private static CraftPlan plan(Fixture fixture) {
        PlanEnvironment environment = PlanEnvironment.builder()
            .noMachines()
            .build();
        return CraftPlanner.plan(
            new ItemStack(fixture.core, 1, fixture.top),
            1L,
            fixture.stock,
            fixture.source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            RecipeChoices.NONE,
            environment,
            null);
    }

    @Test
    void storageUpgradeChainKeepsTheExactMissingCount() {
        Fixture fixture = new Fixture(4);
        CraftPlan plan = plan(fixture);
        assertFalse(plan.isPossible());
        assertEquals(
            10,
            plan.getSteps()
                .size());
        assertEquals(
            1,
            plan.getMissingItems()
                .size());
        assertEquals(
            Long.valueOf(CHAIN_FIVE_MISSING_LOGS),
            plan.getMissingItems()
                .get(key(fixture.log, 0)));
    }

    /** Timing assertion: keep this test alone; under a heavily loaded machine it may need a rerun. */
    @Test
    void longJabbaStorageUpgradeChainIsCheapWhenRunAlone() {
        Fixture fixture = new Fixture(8);
        for (int warmup = 0; warmup < 2; warmup++) {
            assertFalse(plan(fixture).isPossible());
        }
        long[] nanos = new long[3];
        for (int run = 0; run < nanos.length; run++) {
            long start = System.nanoTime();
            CraftPlan plan = plan(fixture);
            nanos[run] = System.nanoTime() - start;
            assertFalse(plan.isPossible());
            assertTrue(
                plan.getMissingItems()
                    .containsKey(key(fixture.log, 0)));
        }
        Arrays.sort(nanos);
        double medianMillis = nanos[nanos.length / 2] / 1_000_000.0D;
        assertTrue(
            medianMillis < 200.0D,
            "long storage-upgrade chain took " + String.format(java.util.Locale.ROOT, "%.1f", medianMillis)
                + " ms in the median run");
    }
}
