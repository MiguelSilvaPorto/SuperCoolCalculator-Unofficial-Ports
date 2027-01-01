package io.github.miguelsilvaporto.sccport.calculator.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;

class CalculatorHoverTest {

    private static final class ItemScreen extends GuiScreen implements ItemUnderMouse {

        private final ItemStack stack;

        ItemScreen(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        public ItemStack itemUnderMouse(int mouseX, int mouseY) {
            return mouseX == 7 && mouseY == 9 && stack != null ? stack : null;
        }
    }

    @Test
    void screensDrawingItemsWithoutSlotsReportTheItemUnderTheMouse() {
        Item item = new Item();
        ItemStack stack = new ItemStack(item, 1);
        ItemScreen screen = new ItemScreen(stack);
        ItemStack hovered = CalculatorHover.hovered(screen, 7, 9);
        assertEquals(item, hovered.getItem(), "a custom screen item must be found by the calculator key");
        assertEquals(1, hovered.stackSize);
        assertNull(CalculatorHover.hovered(screen, 8, 9));
        assertNull(CalculatorHover.hovered(new ItemScreen(null), 7, 9));
    }
}
