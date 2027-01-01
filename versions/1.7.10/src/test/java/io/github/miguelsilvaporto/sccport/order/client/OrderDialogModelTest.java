package io.github.miguelsilvaporto.sccport.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderKeys;
import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderDialogModelTest {

    private final Item item = new Item().setMaxStackSize(64);
    private final ItemKey key = ItemKey.of(new ItemStack(item, 1));

    private static <T> List<T> single(T value) {
        List<T> list = new ArrayList<T>();
        list.add(value);
        return list;
    }

    private static class Recorder implements OrderDialogModel.Actions {

        final List<String> calls = new ArrayList<String>();
        ItemKey lastItem;
        int lastAmount;
        int lastNonce;

        @Override
        public void sendPlan(ItemKey item, int amount, int nonce) {
            calls.add("plan");
            lastItem = item;
            lastAmount = amount;
            lastNonce = nonce;
        }

        @Override
        public void sendMax(ItemKey item, int nonce) {
            calls.add("max");
            lastItem = item;
            lastNonce = nonce;
        }

        @Override
        public void sendOrder(ItemKey item, int amount) {
            calls.add("order");
            lastItem = item;
            lastAmount = amount;
        }

        @Override
        public void openTree(ItemKey item, int amount) {
            calls.add("tree");
            lastItem = item;
            lastAmount = amount;
        }
    }

    private static OrderPlanData possible(ItemKey target, int amount, int nonce) {
        Item base = new Item().setMaxStackSize(64);
        CraftRecipe recipe = CraftRecipe.of(target.toStack(1), Ingredient.of(new ItemStack(base, 1)));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                List<CraftRecipe> list = new ArrayList<CraftRecipe>();
                if (output != null && output.equals(target)) {
                    list.add(recipe);
                }
                return list;
            }
        };
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(ItemKey.of(new ItemStack(base, 1)), Long.valueOf(Math.max(1, amount)));
        return OrderPlanning
            .planAnswer(nonce, target.toStack(1), amount, stock, source, FluidStore.empty(), FluidOption.AUTO);
    }

    private static OrderPlanData impossible(ItemKey target, int amount, int nonce) {
        Item base = new Item().setMaxStackSize(64);
        CraftRecipe recipe = CraftRecipe.of(target.toStack(1), Ingredient.of(new ItemStack(base, 1)));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                List<CraftRecipe> list = new ArrayList<CraftRecipe>();
                if (output != null && output.equals(target)) {
                    list.add(recipe);
                }
                return list;
            }
        };
        return OrderPlanning.planAnswer(
            nonce,
            target.toStack(1),
            amount,
            new LinkedHashMap<ItemKey, Long>(),
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
    }

    @Test
    void closedDialogNeverConsumesClicksOrKeys() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        assertFalse(model.isOpen());
        assertFalse(model.click(10, 10, 0));
        assertFalse(model.mouseScrolled(10, 10, 1.0D, false, false));
        assertFalse(model.escape());
        assertFalse(model.enter());
        assertFalse(model.typeChar('1'));
        assertFalse(model.backspace());
        assertTrue(
            model.getButtons()
                .isEmpty());
        assertTrue(actions.calls.isEmpty());
    }

    @Test
    void opensCentredAndFits427x240() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        assertTrue(model.isOpen());
        assertEquals(key, model.getItem());
        assertEquals("1", model.getAmountText());
        assertEquals(1000L, model.getOpenedAt());
        assertEquals(OrderDialogModel.WIDTH, model.getWidth());
        assertEquals(OrderDialogModel.HEIGHT, model.getHeight());
        assertTrue(model.getX() >= 4, "x=" + model.getX());
        assertTrue(model.getY() >= 4, "y=" + model.getY());
        assertTrue(model.getX() + model.getWidth() <= 427 - 4);
        assertTrue(model.getY() + model.getHeight() <= 240 - 4);
        assertTrue(model.isOverAmountField(model.getX() + 60, model.getY() + 78));
        for (OrderDialogModel.Button button : model.getButtons()) {
            assertTrue(button.getX() >= model.getX(), button.getId());
            assertTrue(button.getY() >= model.getY(), button.getId());
            assertTrue(button.getX() + button.getWidth() <= model.getX() + model.getWidth(), button.getId());
            assertTrue(button.getY() + button.getHeight() <= model.getY() + model.getHeight(), button.getId());
        }
        assertEquals("preset:1", model.buttonAt(model.getX() + 8 + 2, model.getY() + OrderDialogModel.PRESET_Y + 2));
        assertEquals("confirm", model.buttonAt(model.getX() + 10, model.getY() + model.getHeight() - 20));
        assertEquals("cancel", model.buttonAt(model.getX() + 110, model.getY() + model.getHeight() - 20));
    }

    @Test
    void previewPlanIsDelayedAndOnlyLatestAnswerIsAccepted() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.tick(1249L);
        assertTrue(actions.calls.isEmpty());
        model.tick(1250L);
        assertEquals(single("plan"), actions.calls);
        assertEquals(1, actions.lastAmount);
        int firstNonce = actions.lastNonce;
        model.tick(1600L);
        assertEquals(1, actions.calls.size(), "no duplicate requests while waiting");

        model.typeChar('5');
        assertEquals("5", model.getAmountText());
        model.tick(1600L);
        assertEquals(1, actions.calls.size(), "editing restarts the preview delay");
        model.tick(1850L);
        assertEquals(2, actions.calls.size());
        int secondNonce = actions.lastNonce;
        assertTrue(secondNonce != firstNonce);
        assertEquals(5, actions.lastAmount);

        model.onPlan(possible(key, 1, firstNonce));
        assertNull(model.getPlan(), "stale answer for an old amount is ignored");
        model.onPlan(possible(key, 5, secondNonce));
        assertNotNull(model.getPlan());
        assertTrue(model.canConfirm());
        assertEquals(5, model.previewAmount());
        assertEquals("5", model.getAmountText());
    }

    @Test
    void longPlanShowsStillWorkingAfterOneSecond() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.tick(1250L);
        assertEquals(single("plan"), actions.calls);
        assertTrue(model.isWaitingForPlan());
        assertFalse(model.isWaitingLong(2249L), "999 ms is not yet long");
        assertTrue(model.isWaitingLong(2250L), "one second after asking the dialog says it still works");
        int nonce = actions.lastNonce;
        model.onPlan(possible(key, 1, nonce));
        assertFalse(model.isWaitingLong(5000L), "an answered plan is no longer working");
        model.paste("2");
        model.tick(3250L);
        assertEquals(1, actions.calls.size(), "editing starts a fresh preview delay");
        model.tick(3500L);
        assertEquals(2, actions.calls.size());
        assertFalse(model.isWaitingLong(4499L));
        assertTrue(model.isWaitingLong(4500L));
        model.close();
        assertFalse(model.isWaitingLong(9000L), "closing the dialog ends the wait");
    }

    @Test
    void longMaxRequestAlsoShowsStillWorkingAfterOneSecond() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.pressButton("max");
        assertEquals(single("max"), actions.calls);
        int maxNonce = actions.lastNonce;
        model.tick(2000L);
        assertFalse(model.isWaitingLong(2999L));
        assertTrue(model.isWaitingLong(3000L));
        model.onPlan(OrderPlanData.maxAnswer(maxNonce, key, 42, null));
        assertFalse(model.isWaitingLong(9000L));
    }

    @Test
    void twentyQuickAmountChangesSendOnlyTheLatestPlanAndShowCheckingUntilItArrives() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.tick(1250L);
        model.onPlan(possible(key, 1, actions.lastNonce));
        assertNotNull(model.getPlan(), "the first amount has a visible plan");
        actions.calls.clear();
        for (int value = 2; value <= 21; value++) {
            model.paste(String.valueOf(value));
            assertTrue(model.isWaitingForPlan(), "editing clears the old plan and shows checking ...");
            assertNull(model.getPlan());
        }
        model.tick(1000L);
        assertTrue(actions.calls.isEmpty(), "still inside the preview delay");
        model.tick(1249L);
        assertTrue(actions.calls.isEmpty());
        model.tick(1250L);
        assertEquals(single("plan"), actions.calls);
        assertEquals(21, actions.lastAmount);
        int nonce = actions.lastNonce;
        // An old answer that is still travelling must never become the plan of the new amount.
        model.onPlan(possible(key, 2, nonce - 1));
        assertNull(model.getPlan());
        assertTrue(model.isWaitingForPlan());
        model.onPlan(possible(key, 21, nonce));
        assertNotNull(model.getPlan());
        assertEquals(21, model.previewAmount());
        assertEquals(
            21,
            model.getPlan()
                .getAmount());
        assertFalse(model.isWaitingForPlan());
    }

    @Test
    void staleMaxAnswerAfterEditingIsIgnored() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.pressButton("max");
        int maxNonce = actions.lastNonce;
        model.typeChar('7');
        model.onPlan(OrderPlanData.maxAnswer(maxNonce, key, 64, null));
        assertEquals("7", model.getAmountText(), "the old max answer must not replace the edited amount");
        assertNull(model.getMaxErrorKey());
    }

    @Test
    void keyboardAmountEntryAndWheelStepsFollowTheOriginal() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.typeChar('3');
        assertEquals("3", model.getAmountText());
        assertFalse(model.isPristine());
        assertFalse(model.typeChar('a'), "letters other than k/m/g/x are refused");
        model.backspace();
        assertEquals("", model.getAmountText());
        model.typeChar('1');
        model.typeChar('2');
        model.typeChar('k');
        assertEquals(12000, model.previewAmount());
        model.presetAmount(64);
        assertEquals(64, model.previewAmount());
        model.stepAmount(-1);
        assertEquals(63, model.previewAmount());
        model.stepAmount(8);
        assertEquals(71, model.previewAmount());
        model.presetAmount(OrderLimits.MAX_AMOUNT + 5);
        assertEquals(OrderLimits.MAX_AMOUNT, model.previewAmount());
        model.typeChar('9');
        assertEquals(OrderLimits.MAX_AMOUNT, model.previewAmount(), "fields cannot grow beyond 7 digits");

        OrderDialogModel fresh = new OrderDialogModel(actions);
        fresh.open(key, 0L, 2000L, 427, 240);
        fresh.mouseScrolled(fresh.getX() + 60, fresh.getY() + 40, 1.0D, true, false);
        assertEquals(16, fresh.previewAmount(), "a pristine 1 jumps to the Shift step");
        fresh.mouseScrolled(fresh.getX() + 60, fresh.getY() + 40, 1.0D, false, true);
        assertEquals(80, fresh.previewAmount());
        fresh.mouseScrolled(fresh.getX() + 60, fresh.getY() + 40, -1.0D, false, false);
        assertEquals(79, fresh.previewAmount());
        fresh.mouseScrolled(fresh.getX() + 60, fresh.getY() + 40, 0.0D, false, false);
        assertEquals(79, fresh.previewAmount());
    }

    @Test
    void maxButtonAsksServerThenFillsTheAmountAndPlansAgain() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.click(model.getX() + 175, model.getY() + OrderDialogModel.PRESET_Y + 5, 0);
        assertEquals(single("max"), actions.calls);
        int maxNonce = actions.lastNonce;
        assertTrue(maxNonce != 0);
        model.onPlan(OrderPlanData.maxAnswer(maxNonce, key, 42, null));
        assertEquals("42", model.getAmountText());
        assertTrue(model.isPristine());
        model.tick(1000L);
        assertEquals(2, actions.calls.size());
        assertEquals("plan", actions.calls.get(1));
        assertEquals(42, actions.lastAmount);

        OrderDialogModel none = new OrderDialogModel(actions);
        none.open(key, 0L, 5000L, 427, 240);
        none.click(none.getX() + 175, none.getY() + OrderDialogModel.PRESET_Y + 5, 0);
        int noneNonce = actions.lastNonce;
        none.onPlan(OrderPlanData.maxAnswer(noneNonce, key, 0, OrderKeys.REASON_MISSING));
        assertEquals(OrderKeys.REASON_MISSING, none.getMaxErrorKey());
        assertEquals(OrderKeys.REASON_MISSING, none.getReasonKey());
        assertFalse(none.canConfirm());
    }

    @Test
    void failedMaxDisablesConfirmEvenWhenTheOldPlanStillFits() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.tick(1250L);
        model.onPlan(possible(key, 1, actions.lastNonce));
        assertTrue(model.canConfirm());

        model.pressButton("max");
        int maxNonce = actions.lastNonce;
        model.onPlan(OrderPlanData.maxAnswer(maxNonce, key, 0, OrderKeys.REASON_MISSING));
        assertFalse(model.canConfirm(), "a failed max request keeps Confirm disabled");
        actions.calls.clear();
        assertFalse(model.confirm());
        assertTrue(actions.calls.isEmpty(), "disabled Confirm must not order the previous amount");

        Recorder freshActions = new Recorder();
        OrderDialogModel fresh = new OrderDialogModel(freshActions);
        fresh.open(key, 0L, 1000L, 427, 240);
        fresh.pressButton("max");
        fresh.onPlan(OrderPlanData.maxAnswer(freshActions.lastNonce, key, 0, OrderKeys.REASON_NO_RECIPE));
        assertFalse(fresh.canConfirm());
        freshActions.calls.clear();
        assertFalse(fresh.confirm());
        assertFalse(fresh.isConfirmWhenReady(), "disabled Confirm must not arm an automatic order");
        fresh.tick(5000L);
        if (freshActions.calls.contains("plan")) {
            fresh.onPlan(possible(key, 1, freshActions.lastNonce));
        }
        assertTrue(fresh.isOpen());
        assertFalse(freshActions.calls.contains("order"), "disabled Confirm must not auto-order when a plan arrives");
    }

    @Test
    void confirmWaitsForThePlanAndOrdersOnlyWhenPossible() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 7L, 1000L, 427, 240);
        assertEquals("7", model.getAmountText());
        assertFalse(model.confirm(), "confirm with no plan waits for the plan");
        assertTrue(model.isConfirmWhenReady());
        model.tick(1000L);
        assertEquals(single("plan"), actions.calls);
        int nonce = actions.lastNonce;
        model.onPlan(possible(key, 7, nonce));
        assertEquals(2, actions.calls.size());
        assertEquals("order", actions.calls.get(1));
        assertEquals(7, actions.lastAmount);
        assertEquals(key, actions.lastItem);
        assertFalse(model.isOpen(), "dialog closes after sending the order");

        Recorder failing = new Recorder();
        OrderDialogModel impossible = new OrderDialogModel(failing);
        impossible.open(key, 0L, 1000L, 427, 240);
        impossible.tick(1250L);
        int failNonce = failing.lastNonce;
        impossible.onPlan(impossible(key, 1, failNonce));
        assertTrue(impossible.isOpen());
        assertFalse(impossible.canConfirm());
        assertFalse(impossible.confirm());
        assertTrue(impossible.isOpen());
        assertTrue(failing.calls.size() == 1);
        assertEquals(OrderKeys.REASON_MISSING, impossible.getReasonKey());

        Recorder immediate = new Recorder();
        OrderDialogModel ready = new OrderDialogModel(immediate);
        ready.open(key, 0L, 1000L, 427, 240);
        ready.tick(1250L);
        ready.onPlan(possible(key, 1, immediate.lastNonce));
        assertTrue(ready.confirm());
        assertEquals("order", immediate.calls.get(immediate.calls.size() - 1));
        assertFalse(ready.isOpen());
    }

    @Test
    void clickingMaxCancelsAPendingConfirmInsteadOfOrderingTheNewAmount() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        assertFalse(model.confirm(), "confirm waits for the plan");
        assertTrue(model.isConfirmWhenReady());
        model.pressButton("max");
        assertFalse(model.isConfirmWhenReady(), "asking for the maximum is not a confirmation");
        int maxNonce = actions.lastNonce;
        model.onPlan(OrderPlanData.maxAnswer(maxNonce, key, 42, null));
        assertEquals("42", model.getAmountText());
        model.tick(1000L);
        int planNonce = actions.lastNonce;
        model.onPlan(possible(key, 42, planNonce));
        assertEquals(
            0,
            actions.calls.stream()
                .filter("order"::equals)
                .count());
        assertTrue(model.isOpen(), "the user still has to confirm the new amount");
        assertTrue(model.canConfirm());
    }

    @Test
    void layoutGrowsForTheCostGridWithin427x240AndCostGridScrolls() {
        List<Item> bases = new ArrayList<Item>();
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 55; i++) {
            Item base = new Item().setMaxStackSize(64);
            bases.add(base);
            ingredients.add(Ingredient.of(new ItemStack(base, 1)));
            stock.put(ItemKey.of(new ItemStack(base, 1)), Long.valueOf(10L));
        }
        final CraftRecipe recipe = CraftRecipe.of(new ItemStack(item, 1), ingredients);
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (output != null && output.equals(ItemKey.of(new ItemStack(item, 1)))) {
                    List<CraftRecipe> list = new ArrayList<CraftRecipe>();
                    list.add(recipe);
                    return list;
                }
                return new ArrayList<CraftRecipe>();
            }
        };
        OrderPlanData plan = OrderPlanning
            .planAnswer(1, new ItemStack(item, 1), 1, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible());
        assertEquals(
            55,
            plan.getMaterials()
                .size());

        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.tick(1250L);
        model.onPlan(plan);
        model.layout(427, 240);
        assertEquals(3, model.getCostRows());
        assertEquals(5, model.getCostTotalRows());
        assertEquals(216, model.getHeight());
        assertTrue(model.getY() >= 4);
        assertTrue(model.getY() + model.getHeight() <= 240 - 4);
        assertTrue(model.getX() + model.getWidth() <= 427 - 4);

        double earlierAmount = model.previewAmount();
        int gridX = model.getX() + 8 + 5;
        int gridY = model.getY() + OrderDialogModel.COST_TOP + 5;
        assertTrue(model.mouseScrolled(gridX, gridY, -1.0D, false, false));
        assertEquals(1, model.getCostScroll());
        assertEquals(earlierAmount, model.previewAmount(), "scrolling the grid does not change the amount");
        model.mouseScrolled(gridX, gridY, -1.0D, false, false);
        assertEquals(2, model.getCostScroll());
        model.mouseScrolled(gridX, gridY, -1.0D, false, false);
        assertEquals(2, model.getCostScroll(), "scroll stops at the end");
        model.mouseScrolled(gridX, gridY, 1.0D, false, false);
        assertEquals(1, model.getCostScroll());
    }

    @Test
    void theSwitchForEnchantedThingsAsksForANewPlan() {
        final Boolean[] wish = new Boolean[1];
        Recorder actions = new Recorder() {

            @Override
            public void setEnchanted(boolean allowed) {
                wish[0] = Boolean.valueOf(allowed);
            }
        };
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        model.tick(1250L);
        int first = actions.lastNonce;
        model.onPlan(impossible(key, 1, first).withEnchanted(true));
        model.pressButton("enchanted");
        assertEquals(Boolean.FALSE, wish[0], "it was on, so the click turns it off");
        model.tick(3000L);
        assertTrue(actions.lastNonce != first, "the plan is made again with the other rule");
    }

    @Test
    void treeButtonStaysReachableForMissingMaterialsAndRefreshesThePreview() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        OrderDialogModel.Button treeButton = null;
        for (OrderDialogModel.Button button : model.getButtons()) {
            if ("tree".equals(button.getId())) {
                treeButton = button;
            }
        }
        assertNotNull(treeButton, "the order window has the tree button");
        assertEquals(model.getX() + model.getWidth() - 40, treeButton.getX());
        assertEquals(model.getY() + model.getHeight() - 22, treeButton.getY());
        assertEquals(32, treeButton.getWidth());
        assertEquals(16, treeButton.getHeight());
        assertTrue(model.click(treeButton.getX() + 4, treeButton.getY() + 4, 0));
        assertEquals("tree", actions.calls.get(actions.calls.size() - 1));
        assertEquals(key, actions.lastItem);
        assertEquals(1, actions.lastAmount);

        model.tick(1250L);
        int nonce = actions.lastNonce;
        model.onPlan(impossible(key, 1, nonce));
        model.layout(427, 240);
        assertEquals(OrderKeys.REASON_MISSING, model.getReasonKey());
        for (OrderDialogModel.Button button : model.getButtons()) {
            if ("tree".equals(button.getId())) {
                treeButton = button;
            }
        }
        assertNotNull(treeButton, "the tree button is still there when materials are missing");
        actions.calls.clear();
        model.pressButton("tree");
        assertEquals(single("tree"), actions.calls);
        assertEquals(1, actions.lastAmount);

        model.layout(427, 240);
        int gridX = model.getX() + 8 + 5;
        int gridY = model.getY() + OrderDialogModel.COST_TOP + 5;
        ItemKey missing = model.missingAt(gridX, gridY);
        assertNotNull(missing, "a missing cost-grid cell leads to the focused tree");
        assertEquals(
            model.getMaterials()
                .get(0)
                .getItem(),
            missing);
        assertNull(model.missingAt(model.getX() + 2, model.getY() + 110));

        actions.calls.clear();
        model.refreshPlan();
        model.tick(1250L);
        assertEquals(1, actions.calls.size(), "refresh requests the preview again");
        int planNonce = actions.lastNonce;
        model.onPlan(possible(key, 1, planNonce));
        assertNotNull(model.getPlan());
        model.refreshPlan();
        assertNull(model.getPlan());
        assertTrue(model.canConfirm(), "confirm waits for the refreshed preview");
        model.tick(1250L);
        assertEquals(2, actions.calls.size());
        assertTrue(actions.lastNonce != planNonce);
    }

    @Test
    void confirmDuringBusyPlanWaitsForTheNextPlanInsteadOfLosingTheOrder() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 8L, 1000L, 427, 240);
        model.tick(1250L);
        assertTrue(actions.calls.contains("plan"));
        int firstNonce = actions.lastNonce;
        model.onPlan(OrderPlanData.busy(firstNonce, key, 8));
        assertFalse(model.confirm(), "a rate-limited plan cannot order yet");
        assertTrue(model.isConfirmWhenReady(), "the confirm click waits for the next plan");
        actions.calls.clear();
        model.tick(3000L);
        assertTrue(actions.calls.contains("plan"), "the waiting dialog asks for the plan again later");
        int retryNonce = actions.lastNonce;
        model.onPlan(possible(key, 8, retryNonce));
        assertTrue(actions.calls.contains("order"), "the waiting confirm places the order once the plan is ready");
        assertEquals(8, actions.lastAmount);
        assertFalse(model.isOpen());
    }

    @Test
    void outsideClickCancelAndEscapeCloseTheDialog() {
        Recorder actions = new Recorder();
        OrderDialogModel model = new OrderDialogModel(actions);
        model.open(key, 0L, 1000L, 427, 240);
        assertTrue(model.click(2, 2, 0), "click on the veil closes the dialog and is consumed");
        assertFalse(model.isOpen());
        model.open(key, 0L, 1000L, 427, 240);
        assertTrue(model.click(model.getX() + 120, model.getY() + model.getHeight() - 20, 0));
        assertFalse(model.isOpen());
        model.open(key, 0L, 1000L, 427, 240);
        assertTrue(model.escape());
        assertFalse(model.isOpen());
        model.open(key, 0L, 1000L, 427, 240);
        assertTrue(model.click(model.getX() + 60, model.getY() + 78, 0));
        assertTrue(model.isFocused());
        model.click(model.getX() + 20, model.getY() + 62, 0);
        assertFalse(model.isFocused(), "clicking inside but away from the field drops focus");
    }
}
