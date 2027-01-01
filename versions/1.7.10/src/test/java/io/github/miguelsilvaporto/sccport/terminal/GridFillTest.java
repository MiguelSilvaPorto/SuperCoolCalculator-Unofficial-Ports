package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.Collections;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class GridFillTest {

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    /** From play: NEI showed an iron mortar, the network had one of flint, and nothing came. */
    @Test
    void theAcceptedThingThatIsThereIsTaken() {
        Item iron = new Item();
        Item flint = new Item();
        Item reeds = new Item();
        GridFill fill = GridFill.choose(
            Arrays.asList(
                Collections.singletonList(stack(reeds, 1, 0)),
                Collections.singletonList(stack(reeds, 1, 0)),
                Collections.<ItemStack>emptyList(),
                Arrays.asList(stack(iron, 1, 0), stack(flint, 1, 0))),
            Arrays.asList(stack(reeds, 1, 0), stack(flint, 1, 0)));
        assertArrayEquals(new boolean[] { true, false, false, true }, fill.present);
        assertSame(flint, fill.targets[3].getItem());
        assertSame(reeds, fill.targets[1].getItem(), "what is missing stays visible in the grid");
        assertNull(fill.targets[2]);
    }

    @Test
    void mostOfItWinsAndEveryPieceCountsOnce() {
        Item planks = new Item();
        ItemStack any = stack(planks, 1, 32767);
        GridFill fill = GridFill.choose(
            Arrays.asList(
                Collections.singletonList(any),
                Collections.singletonList(any),
                Collections.singletonList(any),
                Collections.singletonList(any)),
            Arrays.asList(stack(planks, 1, 1), stack(planks, 2, 2)));
        assertEquals(2, fill.targets[0].getItemDamage());
        assertArrayEquals(new boolean[] { true, true, true, false }, fill.present);
    }

    @Test
    void aWornToolStandsInForTheOneShown() {
        Item tool = new Item() {

            @Override
            public boolean hasContainerItem(ItemStack stack) {
                return true;
            }

            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                return new ItemStack(this, 1, stack.getItemDamage() + 1);
            }
        }.setMaxDamage(100)
            .setMaxStackSize(1);
        ItemKey worn = ItemKey.of(stack(tool, 1, 40));
        assertEquals(worn, GridFill.substitute(Collections.singletonList(worn), stack(tool, 1, 0)));
        assertNull(GridFill.substitute(Collections.singletonList(worn), stack(new Item(), 1, 0)));
    }
}
