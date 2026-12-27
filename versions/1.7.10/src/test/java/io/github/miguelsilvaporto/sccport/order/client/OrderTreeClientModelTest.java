package io.github.miguelsilvaporto.sccport.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderIngredientData;
import io.github.miguelsilvaporto.sccport.order.OrderRecipeData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderTreeClientModelTest {

    private static final class ItemFactory {

        private int next = 1;
        private final List<Item> items = new ArrayList<Item>();

        Item item() {
            Item item = new Item();
            items.add(item);
            return item;
        }

        ItemKey key() {
            return ItemKey.of(new net.minecraft.item.ItemStack(item(), 1));
        }
    }

    @Test
    void treeRowsCollapseScrollFocusAndHitAreasFollowTheOriginalGeometry() {
        ItemFactory items = new ItemFactory();
        ItemKey target = items.key();
        ItemKey childItem = items.key();
        ItemKey baseItem = items.key();
        OrderTreeData.Node base = new OrderTreeData.Node(
            baseItem,
            2,
            OrderTreeData.NodeKind.STORAGE,
            null,
            null,
            0,
            false,
            false,
            false,
            false,
            null,
            0,
            false,
            0,
            0,
            Collections.<OrderTreeData.Node>emptyList(),
            0);
        OrderTreeData.Node child = new OrderTreeData.Node(
            childItem,
            2,
            OrderTreeData.NodeKind.CRAFT,
            "recipe-child",
            "minecraft:furnace",
            2,
            false,
            false,
            false,
            false,
            "ing-key",
            2,
            false,
            0,
            0,
            Collections.singletonList(base),
            0);
        OrderTreeData.Node root = new OrderTreeData.Node(
            target,
            2,
            OrderTreeData.NodeKind.TARGET,
            "recipe-root",
            null,
            2,
            2,
            false,
            false,
            false,
            false,
            null,
            1,
            false,
            0,
            0,
            Collections.singletonList(child),
            0);
        OrderTreeModel model = new OrderTreeModel();
        model.openLoading(target, 2, 100, 50, null);
        assertTrue(model.isOpen());
        assertTrue(model.isLoading());
        assertEquals(100, model.left());
        assertEquals(50, model.top());
        assertTrue(model.apply(OrderTreeData.tree(1, target, 2, root.withRecipeCount(2), null), 1000L));
        assertFalse(model.isLoading());
        assertEquals(
            3,
            model.getRows()
                .size());
        assertEquals(3, model.visibleRowCount());
        OrderTreeModel.Row rootRow = model.visibleRow(0);
        OrderTreeModel.Row childRow = model.visibleRow(1);
        OrderTreeModel.Row baseRow = model.visibleRow(2);
        assertNotNull(rootRow);
        assertEquals(0, rootRow.depth());
        assertEquals(1, childRow.depth());
        assertEquals(2, baseRow.depth());
        assertEquals(rootRow, model.rowAt(120, 50 + OrderTreeModel.TOP + 5));
        assertEquals(childRow, model.rowAt(120, 50 + OrderTreeModel.TOP + OrderTreeModel.ROW_H + 5));

        assertTrue(model.hasSwap(rootRow));
        assertTrue(model.hasVariants(childRow));
        assertFalse(model.hasSwap(childRow));
        int rootY = model.rowY(rootRow);
        assertTrue(model.onSwap(rootRow, rootY, model.swapX() + 2, rootY + 5));
        assertFalse(model.onSwap(rootRow, rootY, model.swapX() - 5, rootY + 5));
        int childY = model.rowY(childRow);
        assertTrue(model.onVariant(childRow, childY, model.variantX(childRow) + 2, childY + 5));

        model.toggleCollapse(rootRow);
        assertEquals(
            1,
            model.getRows()
                .size());
        model.toggleCollapse(model.visibleRow(0));
        assertEquals(
            3,
            model.getRows()
                .size());

        assertTrue(model.focus(baseItem, 5000L));
        assertEquals(baseItem, model.getFocusItem());
        assertEquals(5000L, model.getFocusSince());
        assertFalse(model.focus(items.key(), 6000L));
    }

    @Test
    void largeTreeOnlyExposesNineVisibleRowsAndScrollsByThree() {
        ItemFactory items = new ItemFactory();
        ItemKey target = items.key();
        List<OrderTreeData.Node> children = new ArrayList<OrderTreeData.Node>();
        for (int i = 0; i < 30; i++) {
            children.add(
                new OrderTreeData.Node(
                    items.key(),
                    1,
                    OrderTreeData.NodeKind.STORAGE,
                    null,
                    null,
                    0,
                    false,
                    false,
                    false,
                    false,
                    null,
                    0,
                    false,
                    0,
                    0,
                    Collections.<OrderTreeData.Node>emptyList(),
                    0));
        }
        OrderTreeData.Node root = new OrderTreeData.Node(
            target,
            1,
            OrderTreeData.NodeKind.TARGET,
            "root",
            null,
            1,
            false,
            false,
            false,
            false,
            null,
            0,
            false,
            0,
            0,
            children,
            0);
        OrderTreeModel model = new OrderTreeModel();
        model.openLoading(target, 1, 10, 10, null);
        model.apply(OrderTreeData.tree(1, target, 1, root, null), 0L);
        assertEquals(
            31,
            model.getRows()
                .size());
        assertEquals(OrderTreeModel.VISIBLE_ROWS, model.visibleRowCount());
        assertNotNull(model.visibleRow(8));
        assertNull(model.visibleRow(9));
        model.mouseScrolled(-1.0D);
        assertEquals(3, model.getScroll());
        assertEquals(9, model.visibleRowCount());
        for (int i = 0; i < 20; i++) {
            model.mouseScrolled(-1.0D);
        }
        assertEquals(31 - OrderTreeModel.VISIBLE_ROWS, model.getScroll());
        assertEquals(OrderTreeModel.VISIBLE_ROWS, model.visibleRowCount());
        model.mouseScrolled(1.0D);
        assertEquals(31 - OrderTreeModel.VISIBLE_ROWS - 3, model.getScroll());
    }

    @Test
    void optionMenuShowsAutomaticAnyAndAcceptedItemsAndReturnsThePickedEntry() {
        ItemFactory items = new ItemFactory();
        ItemKey output = items.key();
        ItemKey a = items.key();
        ItemKey b = items.key();
        OrderTreeData.Node node = new OrderTreeData.Node(
            a,
            2,
            OrderTreeData.NodeKind.STORAGE,
            null,
            null,
            0,
            false,
            false,
            false,
            false,
            "ing-key",
            2,
            false,
            0,
            0,
            Collections.<OrderTreeData.Node>emptyList(),
            0);
        OrderTreeData.Node parent = new OrderTreeData.Node(
            output,
            2,
            OrderTreeData.NodeKind.TARGET,
            "recipe",
            null,
            2,
            false,
            false,
            false,
            false,
            null,
            1,
            false,
            0,
            0,
            Collections.singletonList(node),
            0);
        OrderTreeModel model = new OrderTreeModel();
        model.openLoading(output, 2, 100, 50, null);
        model.apply(OrderTreeData.tree(1, output, 2, parent, null), 0L);
        OrderTreeModel.Row row = model.visibleRow(1);
        assertTrue(model.openOptions(row, 150, 100));
        assertTrue(model.optionMenuOpen());
        assertTrue(model.optionLoading());
        assertEquals("ing-key", model.optionIngredientKey());
        assertEquals(output, model.optionRequestItem());
        assertEquals(2, model.optionEntryCount());
        assertEquals(
            OrderTreeModel.OptionEntry.AUTO,
            model.optionEntry(0)
                .getKind());
        assertEquals(
            OrderTreeModel.OptionEntry.ANY,
            model.optionEntry(1)
                .getKind());

        OrderIngredientData data = OrderIngredientData.options(
            9,
            output,
            "ing-key",
            2,
            Arrays.asList(new OrderIngredientData.Option(a, 5L), new OrderIngredientData.Option(b, 1L)),
            0);
        assertFalse(
            model.applyOptions(
                OrderIngredientData
                    .options(9, output, "other", 0, Collections.<OrderIngredientData.Option>emptyList(), 0)));
        assertTrue(model.applyOptions(data));
        assertFalse(model.optionLoading());
        assertEquals(4, model.optionEntryCount());
        OrderTreeModel.OptionEntry first = model.optionEntry(2);
        assertEquals(OrderTreeModel.OptionEntry.ITEM, first.getKind());
        assertEquals(a, first.getItem());
        assertEquals(5L, first.getHave());
        assertEquals(a, model.optionPlannedItem());
        assertNull(model.optionFixedItem());

        int left = model.optionLeft();
        int top = model.optionTop();
        assertNull(model.clickOptions(left - 1, top - 1));
        assertFalse(model.optionMenuOpen());

        assertTrue(model.openOptions(row, 150, 100));
        OrderTreeModel.OptionEntry picked = model.clickOptions(left + 5, top + 2 + OrderTreeModel.OPTION_ROW + 5);
        assertNotNull(picked);
        assertEquals(OrderTreeModel.OptionEntry.ANY, picked.getKind());
        assertFalse(model.optionMenuOpen());

        assertTrue(model.openOptions(row, 150, 100));
        model.applyOptions(data);
        OrderTreeModel.OptionEntry itemPicked = model
            .clickOptions(left + 5, top + 2 + 2 * OrderTreeModel.OPTION_ROW + 5);
        assertNotNull(itemPicked);
        assertEquals(OrderTreeModel.OptionEntry.ITEM, itemPicked.getKind());
        assertEquals(a, itemPicked.getItem());
    }

    @Test
    void recipePickerPagesCardsGeometryClicksAndValidationWork() {
        ItemFactory items = new ItemFactory();
        ItemKey target = items.key();
        ItemKey ingredient = items.key();
        OrderRecipeData.Slot slot = new OrderRecipeData.Slot(
            "ing-key",
            false,
            Collections.singletonList(new OrderIngredientData.Option(ingredient, 4L)),
            0);
        OrderRecipeData.Card first = new OrderRecipeData.Card(
            "recipe-one",
            1,
            null,
            true,
            Collections.singletonList(slot));
        OrderRecipeData.Card second = new OrderRecipeData.Card(
            "recipe-two",
            2,
            "minecraft:furnace",
            false,
            Collections.singletonList(slot));
        OrderRecipePickerModel picker = new OrderRecipePickerModel();
        picker.open(target, 6, "recipe-one", null, 100, 50, 310, 208, 2);
        assertTrue(picker.isOpen());
        assertEquals(2, picker.getPageSize());
        assertEquals(0, picker.getPage());
        picker.beginRequest(0, 5);
        assertTrue(picker.isLoading());
        assertNull(picker.click(picker.areaX() + 20, picker.areaY() + 10, 0), "loading page ignores picks");
        assertFalse(
            picker.accept(OrderRecipeData.page(4, target, 0, 2, 2, Arrays.asList(first, second))),
            "wrong nonce is rejected");
        assertFalse(
            picker.accept(OrderRecipeData.page(5, items.key(), 0, 2, 2, Arrays.asList(first, second))),
            "wrong item is rejected");
        assertTrue(picker.accept(OrderRecipeData.page(5, target, 0, 2, 3, Arrays.asList(first, second))));
        assertFalse(picker.isLoading());
        assertEquals(2, picker.getTotalPages());
        assertEquals(3, picker.getTotalCount());
        assertEquals(
            2,
            picker.cards()
                .size());
        OrderRecipePickerModel.CardLayout firstLayout = picker.cards()
            .get(0);
        OrderRecipePickerModel.CardLayout secondLayout = picker.cards()
            .get(1);
        assertEquals(24, firstLayout.height());
        assertEquals(3, firstLayout.cols());
        assertEquals(24, secondLayout.height());
        assertEquals(6, secondLayout.cols());
        assertTrue(secondLayout.machineX() >= 96 && secondLayout.machineX() <= 174);
        assertEquals(firstLayout.arrowX() + 22, firstLayout.outputX());
        assertTrue(picker.hasNext());
        assertFalse(picker.hasPrev());

        int autoX = picker.areaX() + 20;
        int autoY = picker.automaticY() + 10;
        assertTrue(picker.overAutomatic(autoX, autoY));
        OrderRecipePickerModel.Pick autoPick = picker.click(autoX, autoY, 0);
        assertNotNull(autoPick);
        assertTrue(autoPick.automatic);
        assertNull(autoPick.recipeId);

        int cardX = picker.areaX() + 40;
        int cardY = picker.cardY(firstLayout) + 10;
        assertNotNull(picker.cardAt(cardX, cardY));
        OrderRecipePickerModel.Pick recipePick = picker.click(cardX, cardY, 0);
        assertNotNull(recipePick);
        assertFalse(recipePick.automatic);
        assertEquals("recipe-one", recipePick.recipeId);
        assertTrue(
            picker.machineHovered(
                secondLayout,
                picker.areaX() + 1 + secondLayout.machineX() + 2,
                picker.cardY(secondLayout) + (secondLayout.height() - 18) / 2 + 2));
        assertTrue(
            picker.outputHovered(
                firstLayout,
                picker.areaX() + 1 + firstLayout.outputX() + 2,
                picker.cardY(firstLayout) + (firstLayout.height() - 18) / 2 + 2));
        assertTrue(
            picker.slotHovered(
                firstLayout,
                0,
                picker.areaX() + 1 + firstLayout.slotX(0) + 2,
                picker.cardY(firstLayout) + firstLayout.slotY(0) + 2));

        picker.beginRequest(1, 6);
        OrderRecipeData.Card third = new OrderRecipeData.Card(
            "recipe-three",
            1,
            null,
            false,
            Collections.singletonList(slot));
        assertTrue(picker.accept(OrderRecipeData.page(6, target, 1, 2, 3, Collections.singletonList(third))));
        assertEquals(1, picker.getPage());
        assertTrue(picker.hasPrev());
        assertFalse(picker.hasNext());
        assertEquals(2, picker.getTotalPages());
        assertEquals(
            "recipe-three",
            picker.cards()
                .get(0)
                .card()
                .getRecipeId());

        int[] close = picker.closeButton();
        assertNull(picker.click(close[0] + 2, close[1] + 2, 0));
        assertFalse(picker.isOpen());

        picker.open(target, 6, null, "recipe-two", 100, 50, 310, 208, 2);
        picker.beginRequest(0, 7);
        picker.accept(OrderRecipeData.page(7, target, 0, 2, 2, Arrays.asList(first, second)));
        assertEquals("recipe-two", picker.getFixedRecipeId());
        assertFalse(picker.isAutomaticFixed());
        assertNull(picker.click(5, 5, 0));
        assertFalse(picker.isOpen(), "click outside closes the picker");
        assertTrue(picker.getFixedRecipeId() != null);
    }
}
