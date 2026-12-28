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
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientData;
import io.github.miguelsilvaporto.sccport.order.OrderRecipeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderRecipePickerRuleTest {

    private static final class Items {

        private final List<Item> list = new ArrayList<Item>();

        ItemKey key() {
            Item item = new Item();
            list.add(item);
            return ItemKey.of(new ItemStack(item, 1));
        }
    }

    private static OrderRecipeData.Slot slot(ItemKey ingredient) {
        return new OrderRecipeData.Slot(
            "ing",
            false,
            Collections.singletonList(new OrderIngredientData.Option(ingredient, 4L)),
            0);
    }

    private static RecipeRules.Rule rule(String pick, List<String> order, List<String> never) {
        return new RecipeRules.Rule("encoded", pick, order, never, "alice", 100L, null);
    }

    @Test
    void ruleSummaryDrivesBadgeStateAndShiftRightCtrlActions() {
        Items items = new Items();
        ItemKey target = items.key();
        ItemKey ingredient = items.key();
        OrderRecipeData.Slot slot = slot(ingredient);
        OrderRecipeData.Card craft = new OrderRecipeData.Card(
            "craft:one",
            1,
            null,
            false,
            Collections.singletonList(slot),
            false,
            false,
            0,
            false,
            true,
            null,
            Collections.<String>emptyList());
        OrderRecipeData.Card furnace = new OrderRecipeData.Card(
            "furnace:one",
            1,
            "test:furnace",
            false,
            Collections.singletonList(slot),
            false,
            false,
            2,
            true,
            true,
            null,
            Collections.singletonList("test:furnace"));
        OrderRecipeData.Card forbiddenRecipe = new OrderRecipeData.Card(
            "bad:one",
            1,
            null,
            false,
            Collections.singletonList(slot),
            false,
            true,
            0,
            false,
            true,
            null,
            Collections.<String>emptyList());
        OrderRecipeData.Card forbiddenType = new OrderRecipeData.Card(
            "bad:type",
            1,
            "test:smelter",
            false,
            Collections.singletonList(slot),
            true,
            false,
            0,
            true,
            true,
            "test:smelter",
            Collections.singletonList("test:smelter"));
        RecipeRules.Rule summary = rule(
            "craft:one",
            Arrays.asList("test:furnace", "minecraft:crafting"),
            Arrays.asList("test:smelter", "=bad:one"));
        OrderRecipePickerModel picker = new OrderRecipePickerModel();
        picker.open(target, 2, null, null, 100, 50, 310, 208, 4);
        picker.beginRequest(0, 9);
        assertTrue(
            picker.accept(
                OrderRecipeData
                    .page(9, target, 0, 4, 4, Arrays.asList(craft, furnace, forbiddenRecipe, forbiddenType), summary)));
        assertTrue(picker.hasRule());
        assertEquals("craft:one", picker.getPreferredRecipe());
        assertEquals(Arrays.asList("test:furnace", "minecraft:crafting"), picker.getRuleOrder());
        assertTrue(picker.forbidsType("test:smelter"));
        assertTrue(picker.forbidsRecipeId("bad:one"));
        assertFalse(picker.forbidsRecipeId("craft:one"));
        assertEquals("craft:one", picker.effectiveFixedRecipe());
        assertFalse(picker.isAutomaticFixed());
        assertEquals(
            4,
            picker.cards()
                .size());

        OrderRecipePickerModel.CardLayout craftLayout = picker.cards()
            .get(0);
        OrderRecipePickerModel.CardLayout furnaceLayout = picker.cards()
            .get(1);
        OrderRecipePickerModel.CardLayout forbiddenRecipeLayout = picker.cards()
            .get(2);
        OrderRecipePickerModel.CardLayout forbiddenTypeLayout = picker.cards()
            .get(3);
        assertEquals(
            2,
            furnaceLayout.card()
                .getRank());
        assertTrue(
            furnaceLayout.card()
                .isMachineChoosable());
        assertTrue(
            forbiddenRecipeLayout.card()
                .isForbidden());
        assertTrue(
            forbiddenTypeLayout.card()
                .isForbiddenType());

        // Left click picks the recipe.
        int cardX = picker.areaX() + 5;
        int craftY = picker.cardY(craftLayout) + craftLayout.height() - 2;
        OrderRecipePickerModel.Pick picked = picker.click(cardX, craftY, 0);
        assertNotNull(picked);
        assertEquals(OrderRecipePickerModel.Action.PICK, picked.action);
        assertEquals("craft:one", picked.recipeId);
        assertNull(OrderRecipePickerModel.actionOp(picked, "key"));

        // Shift + left tries the recipe type first (crafting type for a table recipe).
        OrderRecipePickerModel.Pick shift = picker.click(cardX, craftY, 0, true, false);
        assertNotNull(shift);
        assertEquals(OrderRecipePickerModel.Action.FRONT, shift.action);
        assertEquals("minecraft:crafting", shift.typeId);
        assertEquals("front\tkey\tminecraft:crafting", OrderRecipePickerModel.actionOp(shift, "key"));

        // Shift + left on a machine card removes a never entry for that machine type too.
        int furnaceY = picker.cardY(furnaceLayout) + furnaceLayout.height() - 2;
        OrderRecipePickerModel.Pick machineFront = picker.click(cardX, furnaceY, 0, true, false);
        assertEquals("front\tkey\ttest:furnace", OrderRecipePickerModel.actionOp(machineFront, "key"));

        // Right-click without Ctrl never uses just this recipe.
        OrderRecipePickerModel.Pick neverRecipe = picker.click(cardX, craftY, 1, false, false);
        assertNotNull(neverRecipe);
        assertEquals(OrderRecipePickerModel.Action.NEVER_RECIPE, neverRecipe.action);
        assertEquals("never\tkey\t=craft:one\t1", OrderRecipePickerModel.actionOp(neverRecipe, "key"));

        // A recipe already marked never is allowed again by right-click.
        int forbiddenRecipeY = picker.cardY(forbiddenRecipeLayout) + forbiddenRecipeLayout.height() - 2;
        OrderRecipePickerModel.Pick allowRecipe = picker.click(cardX, forbiddenRecipeY, 1, false, false);
        assertEquals(OrderRecipePickerModel.Action.NEVER_RECIPE, allowRecipe.action);
        assertFalse(allowRecipe.neverOn);
        assertEquals("never\tkey\t=bad:one\t0", OrderRecipePickerModel.actionOp(allowRecipe, "key"));

        // Ctrl + right-click toggles the whole recipe type.
        OrderRecipePickerModel.Pick ctrlNever = picker.click(cardX, furnaceY, 1, false, true);
        assertEquals(OrderRecipePickerModel.Action.NEVER_TYPE, ctrlNever.action);
        assertTrue(ctrlNever.neverOn);
        assertEquals("never\tkey\ttest:furnace\t1", OrderRecipePickerModel.actionOp(ctrlNever, "key"));

        // A type already marked never is toggled back by plain right-click.
        int typeY = picker.cardY(forbiddenTypeLayout) + forbiddenTypeLayout.height() - 2;
        OrderRecipePickerModel.Pick allowType = picker.click(cardX, typeY, 1, false, false);
        assertEquals(OrderRecipePickerModel.Action.NEVER_TYPE, allowType.action);
        assertFalse(allowType.neverOn);
        assertEquals("never\tkey\ttest:smelter\t0", OrderRecipePickerModel.actionOp(allowType, "key"));
        assertTrue(ctrlNever.typeId != null);
    }

    @Test
    void machineClickCyclesPinAndAutomaticClickStillPicksAutomatic() {
        Items items = new Items();
        ItemKey target = items.key();
        ItemKey ingredient = items.key();
        OrderRecipeData.Slot slot = slot(ingredient);
        OrderRecipeData.Card automaticPin = new OrderRecipeData.Card(
            "r:auto",
            1,
            "test:furnace",
            false,
            Collections.singletonList(slot),
            false,
            false,
            0,
            true,
            true,
            null,
            Collections.singletonList("test:furnace"));
        OrderRecipeData.Card pinned = new OrderRecipeData.Card(
            "r:pinned",
            1,
            "test:furnace",
            false,
            Collections.singletonList(slot),
            false,
            false,
            0,
            true,
            true,
            "test:furnace",
            Collections.singletonList("test:furnace"));
        OrderRecipePickerModel picker = new OrderRecipePickerModel();
        picker.open(target, 1, null, null, 100, 50, 310, 208, 2);
        picker.beginRequest(0, 3);
        assertTrue(picker.accept(OrderRecipeData.page(3, target, 0, 2, 2, Arrays.asList(automaticPin, pinned))));

        OrderRecipePickerModel.CardLayout first = picker.cards()
            .get(0);
        int mx = picker.areaX() + 1 + first.machineX() + 3;
        int my = picker.cardY(first) + (first.height() - 18) / 2 + 3;
        assertTrue(picker.machineHovered(first, mx, my));
        OrderRecipePickerModel.Pick cycle1 = picker.click(mx, my, 0);
        assertNotNull(cycle1);
        assertEquals(OrderRecipePickerModel.Action.PICK_MACHINE, cycle1.action);
        assertEquals("test:furnace", cycle1.machineCategory);
        assertEquals("test:furnace", cycle1.machineNext);
        assertEquals("pick\t@test:furnace\ttest:furnace", OrderRecipePickerModel.actionOp(cycle1, "key"));

        // Clicking the already pinned machine returns to automatic (empty pick).
        OrderRecipePickerModel.CardLayout second = picker.cards()
            .get(1);
        int mx2 = picker.areaX() + 1 + second.machineX() + 3;
        int my2 = picker.cardY(second) + (second.height() - 18) / 2 + 3;
        OrderRecipePickerModel.Pick cycle2 = picker.click(mx2, my2, 0);
        assertEquals(OrderRecipePickerModel.Action.PICK_MACHINE, cycle2.action);
        assertNull(cycle2.machineNext);
        assertEquals("pick\t@test:furnace\t", OrderRecipePickerModel.actionOp(cycle2, "key"));

        int autoX = picker.areaX() + 20;
        int autoY = picker.automaticY() + 10;
        assertTrue(picker.overAutomatic(autoX, autoY));
        assertNull(picker.click(autoX, autoY, 1), "right-click on Automatic is consumed without action");
        OrderRecipePickerModel.Pick automatic = picker.click(autoX, autoY, 0);
        assertNotNull(automatic);
        assertTrue(automatic.automatic);
        assertNull(automatic.recipeId);
        assertEquals(OrderRecipePickerModel.Action.PICK, automatic.action);
    }

    @Test
    void clickingOutsideClosesAndMachineCardWithoutChoicesCannotCycle() {
        Items items = new Items();
        ItemKey target = items.key();
        ItemKey ingredient = items.key();
        OrderRecipeData.Card card = new OrderRecipeData.Card(
            "r:one",
            1,
            null,
            false,
            Collections.singletonList(slot(ingredient)));
        OrderRecipePickerModel picker = new OrderRecipePickerModel();
        picker.open(target, 1, null, null, 100, 50, 310, 208, 1);
        picker.beginRequest(0, 2);
        assertTrue(picker.accept(OrderRecipeData.page(2, target, 0, 1, 1, Collections.singletonList(card))));
        assertFalse(
            picker.cards()
                .get(0)
                .card()
                .isMachineChoosable());
        assertNull(picker.click(5, 5, 0));
        assertFalse(picker.isOpen());
    }
}
