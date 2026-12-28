package io.github.miguelsilvaporto.sccport.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ControllerItemPickerModelTest {

    @Test
    void opensCenteredAndClosesOnButtonOrOutsideClick() {
        ControllerItemPickerModel model = new ControllerItemPickerModel();
        assertFalse(model.isOpen());
        model.open(320, 240);
        assertTrue(model.isOpen());
        assertEquals((320 - ControllerItemPickerModel.WIDTH) / 2, model.left());
        assertEquals((240 - ControllerItemPickerModel.HEIGHT) / 2, model.top());
        assertTrue(model.overPanel(model.left(), model.top()));
        assertFalse(model.overPanel(-1, -1));

        int[] close = model.closeButton();
        assertTrue(model.overClose(close[0] + 1, close[1] + 1));
        assertNull(model.click(close[0] + 1, close[1] + 1, false));
        assertFalse(model.isOpen());

        model.open(320, 240);
        assertNull(model.click(-5, -5, false));
        assertFalse(model.isOpen());

        model.open(320, 240);
        model.recenter(400, 300);
        assertEquals((400 - ControllerItemPickerModel.WIDTH) / 2, model.left());
        assertEquals((300 - ControllerItemPickerModel.HEIGHT) / 2, model.top());
    }

    @Test
    void searchTypingBackspaceRightClickClearAndCraftableToggle() {
        ControllerItemPickerModel model = new ControllerItemPickerModel();
        assertNull(model.click(1, 1, false));
        model.typeChar('a');
        assertEquals("", model.getSearch());

        model.open(320, 240);
        model.typeChar('i');
        model.typeChar('r');
        model.typeChar('o');
        model.typeChar('n');
        assertEquals("iron", model.getSearch());
        model.typeChar('\u0007');
        model.typeChar('\u007f');
        assertEquals("iron", model.getSearch());

        model.backspace();
        assertEquals("iro", model.getSearch());
        model.backspace();
        model.backspace();
        model.backspace();
        assertEquals("", model.getSearch());
        model.backspace();
        assertEquals("", model.getSearch());

        model.typeChar('c');
        int[] search = model.searchField();
        assertTrue(model.overSearch(search[0] + 2, search[1] + 2));
        assertNull(model.click(search[0] + 2, search[1] + 2, true));
        assertEquals("", model.getSearch(), "right-click on the search field clears it");
        assertTrue(model.isOpen());

        assertFalse(model.isCraftableOnly());
        int[] craft = model.craftableButton();
        assertTrue(model.overCraftable(craft[0] + 2, craft[1] + 2));
        assertNull(model.click(craft[0] + 2, craft[1] + 2, false));
        assertTrue(model.isCraftableOnly());
        model.toggleCraftable();
        assertFalse(model.isCraftableOnly());

        // Clicking empty background (inside the frame but outside the grid) keeps the window open.
        int[] grid = { model.gridX(), model.gridY(), model.gridW(), model.gridH() };
        int emptyX = model.left() + 2;
        int emptyY = model.top() + ControllerItemPickerModel.HEIGHT - 4;
        assertFalse(ControllerItemPickerModel.in(emptyX, emptyY, grid));
        assertNull(model.click(emptyX, emptyY, false));
        assertTrue(model.isOpen());

        model.setTip("tip");
        assertEquals("tip", model.getTip());
        model.close();
        assertFalse(model.isOpen());
        assertNull(model.getTip());
    }

    @Test
    void constantsAndGridGeometryStayInsideThePanel() {
        ControllerItemPickerModel model = new ControllerItemPickerModel();
        model.open(320, 240);
        assertEquals(10, ControllerItemPickerModel.columns());
        assertTrue(model.gridX() > model.left());
        assertTrue(model.gridY() > model.top());
        assertTrue(model.gridX() + model.gridW() <= model.left() + ControllerItemPickerModel.WIDTH);
        assertTrue(model.gridY() + model.gridH() <= model.top() + ControllerItemPickerModel.HEIGHT);
        assertTrue(model.visibleRows() >= 1);
        assertNull(model.hovered(-1, -1));
        if (model.results()
            .isEmpty()) {
            assertNull(model.hovered(model.gridX() + 2, model.gridY() + 2));
        } else {
            assertTrue(model.hovered(model.gridX() + 2, model.gridY() + 2) != null);
        }
    }
}
