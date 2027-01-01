package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Wish from play: two impure dusts are enough, and the network brings the 333 mB of water. */
class CauldronWashTest {

    private final Item impure = new Item();
    private final Item dust = new Item();
    private int level;
    private long water;
    private final List<TaughtRecipe> recipes = CauldronTarget.perPiece(
        Collections.singletonList(
            new TaughtRecipe(
                "redstone",
                "gregtech:gt.recipe.cauldron",
                ItemKey.of(new ItemStack(dust, 1)),
                64,
                Collections.singletonList(RecipeIngredient.of(new ItemStack(impure, 1), 64)))));
    private final CauldronWash.Basin basin = new CauldronWash.Basin() {

        @Override
        public int level() {
            return level;
        }

        @Override
        public void setLevel(int next) {
            level = next;
        }

        @Override
        public boolean takeWater() {
            if (water < CauldronWash.WATER_PER_LEVEL) {
                return false;
            }
            water -= CauldronWash.WATER_PER_LEVEL;
            return true;
        }
    };

    private void run(CauldronWash wash, int ticks) {
        for (int i = 0; i < ticks; i++) {
            wash.tick(basin, recipes);
        }
    }

    @Test
    void twoPiecesAreWashedWithOneLevelFromTheNetwork() {
        assertEquals(
            1,
            recipes.get(0)
                .outputCount(),
            "one piece can be ordered");
        water = 1000L;
        CauldronWash wash = new CauldronWash();
        CauldronTarget target = new CauldronTarget(wash, "test");
        wash.setInventorySlotContents(CauldronWash.INPUT, new ItemStack(impure, 2));
        assertTrue(target.running());
        run(wash, 20);
        assertNull(wash.getStackInSlot(CauldronWash.INPUT));
        assertEquals(
            dust,
            wash.getStackInSlot(CauldronWash.OUTPUT)
                .getItem());
        assertEquals(2, wash.getStackInSlot(CauldronWash.OUTPUT).stackSize);
        assertEquals(667L, water);
        assertFalse(target.running());
    }

    @Test
    void waterInTheCauldronIsUsedFirst() {
        level = 3;
        water = 1000L;
        CauldronWash wash = new CauldronWash();
        wash.setInventorySlotContents(CauldronWash.INPUT, new ItemStack(impure, 64));
        run(wash, 1);
        assertEquals(64, wash.getStackInSlot(CauldronWash.OUTPUT).stackSize, "a whole stack does not wait");
        assertEquals(2, level);
        assertEquals(1000L, water);
    }

    @Test
    void withoutWaterNothingIsLostAndTheReasonIsGiven() {
        water = 332L;
        CauldronWash wash = new CauldronWash();
        CauldronTarget target = new CauldronTarget(wash, "test");
        wash.setInventorySlotContents(CauldronWash.INPUT, new ItemStack(impure, 5));
        run(wash, 40);
        assertEquals(5, wash.getStackInSlot(CauldronWash.INPUT).stackSize);
        assertEquals(332L, water);
        assertEquals("scc_processing.state.cauldron_dry", target.stallReason(null));
        assertFalse(target.running(), "a cancelled order may take the items back");
        water = 333L;
        run(wash, 40);
        assertEquals(5, wash.getStackInSlot(CauldronWash.OUTPUT).stackSize);
    }

    @Test
    void theNextLotWaitsUntilTheOutputHasRoom() {
        level = 3;
        CauldronWash wash = new CauldronWash();
        wash.setInventorySlotContents(CauldronWash.OUTPUT, new ItemStack(dust, 40));
        wash.setInventorySlotContents(CauldronWash.INPUT, new ItemStack(impure, 30));
        run(wash, 30);
        assertEquals(30, wash.getStackInSlot(CauldronWash.INPUT).stackSize);
        assertEquals(3, level);
    }
}
