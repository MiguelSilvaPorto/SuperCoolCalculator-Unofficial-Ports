package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;

class CraftTreeTest {

    private static OrderTreeData.Node sampleTree() {
        Item out = CalculatorTestSupport.item();
        Item middle = CalculatorTestSupport.item();
        Item middle2 = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(middle2, 1), stack(base, 1)));
        source.add(recipe(stack(middle, 1), stack(middle2, 1)));
        source.add(recipe(stack(out, 1), stack(middle, 1)));
        return CalculatorPlanner.plan(1, stack(out, 1), 3L, source, RecipeChoices.NONE)
            .getRoot();
    }

    @Test
    void autoCollapseHidesNodesAtTheConfiguredDepth() {
        OrderTreeData.Node root = sampleTree();
        CraftTree tree = new CraftTree();
        tree.setRoot(root, 2);
        assertEquals(
            3,
            tree.rows()
                .size(),
            "depth 0 and 1 stay open, depth 2 stays visible but collapsed");
        assertTrue(
            tree.rows()
                .get(0)
                .expandable());
        assertTrue(
            tree.rows()
                .get(0)
                .expanded());
        assertTrue(
            tree.rows()
                .get(1)
                .expandable());
        assertTrue(
            tree.rows()
                .get(1)
                .expanded());
        assertTrue(
            tree.rows()
                .get(2)
                .expandable());
        assertFalse(
            tree.rows()
                .get(2)
                .expanded());
        assertEquals(
            "0",
            tree.rows()
                .get(0)
                .path());
        assertEquals(
            "0.0",
            tree.rows()
                .get(1)
                .path());
        assertEquals(
            "0.0.0",
            tree.rows()
                .get(2)
                .path());
        assertEquals(
            2,
            tree.rows()
                .get(2)
                .depth());
    }

    @Test
    void expandCollapseToggleWorksAlongEachPath() {
        OrderTreeData.Node root = sampleTree();
        CraftTree tree = new CraftTree();
        tree.setRoot(root, 2);
        tree.toggle("0.0.0");
        assertEquals(
            4,
            tree.rows()
                .size());
        assertTrue(
            tree.rows()
                .get(2)
                .expanded());
        assertEquals(
            "0.0.0.0",
            tree.rows()
                .get(3)
                .path());
        tree.toggle("0.0.0");
        assertEquals(
            3,
            tree.rows()
                .size());
        tree.expandAll();
        assertEquals(
            4,
            tree.rows()
                .size());
        tree.collapseAll();
        assertEquals(
            2,
            tree.rows()
                .size(),
            "collapse all keeps the root open but closes depth 1 and 2");
        assertTrue(
            tree.rows()
                .get(0)
                .expanded());
        assertFalse(
            tree.rows()
                .get(1)
                .expanded());
        assertEquals(
            "0.0",
            tree.rows()
                .get(1)
                .path());
        tree.setRoot(root, 0);
        assertEquals(
            1,
            tree.rows()
                .size(),
            "auto collapse zero closes the root");
        tree.clear();
        assertTrue(
            tree.rows()
                .isEmpty());
        assertNotNull(tree);
    }

    @Test
    void leafRowsAreNotExpandable() {
        Item base = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(base, 1), stack(CalculatorTestSupport.item(), 1)));
        OrderTreeData.Node root = CalculatorPlanner.plan(1, stack(base, 1), 1L, source, RecipeChoices.NONE)
            .getRoot();
        CraftTree tree = new CraftTree();
        tree.setRoot(root, 2);
        assertEquals(
            2,
            tree.rows()
                .size());
        assertTrue(
            tree.rows()
                .get(0)
                .expandable());
        assertFalse(
            tree.rows()
                .get(1)
                .expandable());
        assertFalse(
            tree.rows()
                .get(1)
                .expanded());
        tree.toggle("0.0");
        assertEquals(
            2,
            tree.rows()
                .size());
    }

    @Test
    void rowGeometryTracksLastChildAndAncestorRails() {
        Item out = CalculatorTestSupport.item();
        Item a = CalculatorTestSupport.item();
        Item b = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(a, 1), stack(b, 1)));
        OrderTreeData.Node root = CalculatorPlanner.plan(1, stack(out, 1), 1L, source, RecipeChoices.NONE)
            .getRoot();
        CraftTree tree = new CraftTree();
        tree.setRoot(root, 2);
        assertEquals(
            3,
            tree.rows()
                .size());
        CraftTree.Row firstChild = tree.rows()
            .get(1);
        CraftTree.Row secondChild = tree.rows()
            .get(2);
        assertFalse(firstChild.last());
        assertTrue(secondChild.last());
        assertEquals(1, firstChild.depth());
        assertEquals(1, firstChild.rails().length);
        assertFalse(firstChild.rails()[0]);
    }
}
