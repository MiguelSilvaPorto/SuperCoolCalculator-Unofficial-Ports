package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawerTile;

/** Autocrafting on a cable network with a chest and drawers of another mod. */
class CraftOnNetworkTest {

    private final Item log = new Item().setMaxStackSize(64);
    private final Item plank = new Item().setMaxStackSize(64);
    private final ItemKey logs = ItemKey.of(new ItemStack(log, 1));
    private final ItemKey planks = ItemKey.of(new ItemStack(plank, 1));
    private final TileEntityChest chest = new TileEntityChest();
    private final FakeDrawerTile drawers = new FakeDrawerTile(1, 5000);
    private final RecipeSource recipes = new RecipeSource() {

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public String getNotReadyReason() {
            return null;
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            return output.equals(planks)
                ? Collections
                    .singletonList(CraftRecipe.of(new ItemStack(plank, 4), Ingredient.of(new ItemStack(log, 1))))
                : Collections.<CraftRecipe>emptyList();
        }
    };

    private NetworkView network() {
        return new FakeStorageWorld().chest(1, 0, 0, 0, chest)
            .tile(-1, 0, 0, drawers)
            .connected();
    }

    private CraftPlan plan(NetworkView network, long amount) {
        CraftPlan plan = CraftPlanner.plan(new ItemStack(plank, 1), amount, network.list(), recipes);
        assertTrue(plan.isPossible());
        return plan;
    }

    @Test
    void craftsFromDrawersIntoTheChest() {
        drawers.drawer(0)
            .put(new ItemStack(log, 1), 100);
        NetworkView network = network();
        ExecutionResult result = CraftExecutor.execute(plan(network, 200L), network, FluidStore.empty());
        assertTrue(result.isSuccess(), result.getReason());
        assertEquals(50L, network.count(logs));
        assertEquals(200L, network.count(planks));
    }

    @Test
    void aFullNetworkGivesEverythingBack() {
        drawers.drawer(0)
            .put(new ItemStack(log, 1), 1000);
        for (int slot = 1; slot < 27; slot++) {
            chest.setInventorySlotContents(slot, new ItemStack(new Item(), 64));
        }
        NetworkView network = network();
        ExecutionResult result = CraftExecutor.execute(plan(network, 400L), network, FluidStore.empty());
        assertFalse(result.isSuccess());
        assertTrue(
            result.getHomeless()
                .isEmpty());
        assertEquals(1000L, network.count(logs));
        assertEquals(0L, network.count(planks));
    }

    @Test
    void failedOutputIntoAnExportOnlyChestIsNotLeftBehindWhileInputsReturn() {
        Item raw = TestItems.item(64);
        Item leftover = TestItems.item(64);
        Item plank = TestItems.item(64);
        raw.setContainerItem(leftover);
        ItemStack rawStack = new ItemStack(raw, 1);
        ItemStack plankStack = new ItemStack(plank, 1);
        final CraftRecipe recipe = CraftRecipe.of(plankStack, Ingredient.of(rawStack));
        final ItemKey plankKey = ItemKey.of(plankStack);
        RecipeSource source = new RecipeSource() {

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public String getNotReadyReason() {
                return null;
            }

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return output.equals(plankKey) ? Collections.singletonList(recipe)
                    : Collections.<CraftRecipe>emptyList();
            }
        };
        CraftPlan plan = CraftPlanner
            .plan(plankStack, 1L, Collections.singletonMap(ItemKey.of(rawStack), Long.valueOf(1L)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            2,
            plan.getItemsLeft()
                .size());

        TileEntityChest input = new TileEntityChest();
        input.setInventorySlotContents(0, rawStack.copy());
        TileEntityChest output = new TileEntityChest();
        Item filler = TestItems.item(64);
        for (int slot = 0; slot < 26; slot++) {
            output.setInventorySlotContents(slot, new ItemStack(filler, 64));
        }
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0)
            .chest(1, 0, 0, 0, input)
            .chest(-1, 0, 0, 0, output);
        ItemFilter inputFilter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        inputFilter.set(0, "i:" + TestItems.id(raw));
        ConnectorState inputState = new ConnectorState(inputFilter);
        ConnectorState outputState = new ConnectorState();
        outputState.setFlow(ConnectorState.Flow.EXPORT);
        outputState.setPriority(10);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), inputState);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.WEST.ordinal(), outputState);
        NetworkView network = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(1L, network.count(ItemKey.of(rawStack)));

        ExecutionResult result = CraftExecutor.execute(plan, network, FluidStore.empty());

        assertFalse(result.isSuccess());
        assertEquals(1L, network.count(ItemKey.of(rawStack)), "the input must be returned");
        assertTrue(
            output.getStackInSlot(26) == null,
            "a failed craft must not leave a produced or returned item in the export-only chest");
    }

    @Test
    void whatAConnectorDoesNotTakeBackIsHandedOut() {
        drawers.drawer(0)
            .put(new ItemStack(log, 1), 1000);
        for (int slot = 0; slot < 27; slot++) {
            chest.setInventorySlotContents(slot, new ItemStack(new Item(), 64));
        }
        NetworkView network = network();
        CraftPlan plan = plan(network, 40L);
        for (ConnectorRef connector : network.storages()) {
            connector.state()
                .setFlow(ConnectorState.Flow.IMPORT);
        }
        ExecutionResult result = CraftExecutor.execute(plan, network, FluidStore.empty());
        assertFalse(result.isSuccess());
        assertEquals(990L, network.count(logs));
        assertEquals(Collections.singletonMap(logs, Long.valueOf(10L)), result.getHomeless());
    }
}
