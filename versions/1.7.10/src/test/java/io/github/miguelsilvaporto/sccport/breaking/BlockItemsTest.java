package io.github.miguelsilvaporto.sccport.breaking;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BlockItemsTest {

    /** From play: every GregTech ore in the list of the Star Quarry was an "Empty Ore". */
    @Test
    void theKindOfAnOreStaysInItsKey() {
        assertEquals("gregtech:gt.blockores", BlockItems.keyName("gregtech:gt.blockores@32"));
        assertEquals(32, BlockItems.keyDamage("gregtech:gt.blockores@32"));
        assertEquals("minecraft:iron_ore", BlockItems.keyName("minecraft:iron_ore"));
        assertEquals(0, BlockItems.keyDamage("minecraft:iron_ore"), "lists saved before have no number");
    }

    @Test
    void theItemHasTheNumberThatTheBlockGives() {
        assertEquals(32, BlockItems.damage(true, 32, true, 8032), "made by the world, same item");
        assertEquals(0, BlockItems.damage(false, 4, false, 0), "lapis drops dye, its own item is 0");
        assertEquals(3, BlockItems.damage(false, 0, true, 3));
    }
}
