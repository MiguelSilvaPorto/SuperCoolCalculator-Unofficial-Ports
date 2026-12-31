package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CalculatorModelTest {

    @Test
    void amountFieldAcceptsExpressionsClampsAndAppliesEnter() {
        Item item = CalculatorTestSupport.item();
        CalculatorModel model = new CalculatorModel(ItemKey.of(stack(item, 1)));
        assertEquals(1L, model.getAmount());
        assertTrue(CalculatorModel.allowedAmountText("3*64+10"));
        assertFalse(CalculatorModel.allowedAmountText("3*64a"));
        assertEquals(202L, CalculatorModel.parseAmount("3*64+10"));
        assertEquals(CalculatorLimits.MAX_AMOUNT, CalculatorModel.parseAmount("9999999999"));
        assertEquals(-1L, CalculatorModel.parseAmount("0"));
        assertEquals(-1L, CalculatorModel.parseAmount("bad"));

        assertTrue(model.setAmountText("3*64+10"));
        assertEquals(202L, model.getAmount());
        assertEquals("3*64+10", model.getAmountText());
        assertFalse(model.setAmountText("0"));
        assertEquals(202L, model.getAmount(), "invalid text must not change the amount");
        assertEquals("0", model.getAmountText());
        assertTrue(model.applyEnter());
        assertEquals(1L, model.getAmount());
        assertEquals("1", model.getAmountText());

        assertTrue(model.pressPreset(8));
        assertEquals(8L, model.getAmount());
        assertEquals("8", model.getAmountText());
        assertTrue(model.pressPreset(64));
        assertEquals(64L, model.getAmount());
        assertTrue(model.more());
        assertEquals(65L, model.getAmount());
        assertTrue(model.less());
        assertEquals(64L, model.getAmount());
        model.setAmount(1L);
        assertFalse(model.less(), "amount must never go below one");
        assertEquals(1L, model.getAmount());
        model.setAmount(CalculatorLimits.MAX_AMOUNT);
        assertFalse(model.more(), "amount must never pass the original limit");
        assertEquals(CalculatorLimits.MAX_AMOUNT, model.getAmount());
    }

    @Test
    void wheelStepsFollowShiftAndControlLikeTheOrderDialog() {
        Item item = CalculatorTestSupport.item();
        CalculatorModel model = new CalculatorModel(ItemKey.of(stack(item, 1)));
        assertTrue(model.wheelAmount(1.0D, false, false));
        assertEquals(2L, model.getAmount());
        assertTrue(model.wheelAmount(1.0D, true, false));
        assertEquals(18L, model.getAmount());
        assertTrue(model.wheelAmount(1.0D, false, true));
        assertEquals(82L, model.getAmount());
        assertFalse(model.wheelAmount(0.0D, false, true));
        assertTrue(model.wheelAmount(-1.0D, false, true));
        assertEquals(18L, model.getAmount());
        model.setAmount(1L);
        assertFalse(model.wheelAmount(-1.0D, true, false));
        assertEquals(1L, model.getAmount());
    }

    @Test
    void modesInventoryHistoryAndResetKeepTheDocumentedState() {
        Item item = CalculatorTestSupport.item();
        Item other = CalculatorTestSupport.item();
        ItemKey first = ItemKey.of(stack(item, 1));
        ItemKey second = ItemKey.of(stack(other, 1));
        CalculatorModel model = new CalculatorModel(first);
        assertFalse(model.isSubtractInventory());
        assertTrue(model.toggleInventory());
        assertTrue(model.isSubtractInventory());
        assertEquals(CalculatorModel.MODE_BASE, model.getMode());
        assertTrue(model.toggleMode());
        assertEquals(CalculatorModel.MODE_TREE, model.getMode());
        model.setAmount(12L);
        assertTrue(model.setTarget(second));
        assertEquals(second, model.getTarget());
        assertEquals(12L, model.getAmount(), "a new target keeps the typed amount");
        assertTrue(model.canGoBack());
        assertTrue(model.goBack());
        assertEquals(first, model.getTarget());
        assertFalse(model.canGoBack());
        assertFalse(model.goBack());
        for (int i = 0; i < 40; i++) {
            model.setTarget(i % 2 == 0 ? first : second);
        }
        assertTrue(model.historySize() <= 32);
    }

    @Test
    void inventoryCountsEverySlotByKeyWithoutChangingTheStacks() {
        Item item = CalculatorTestSupport.item();
        Item other = CalculatorTestSupport.item();
        ItemStack first = stack(item, 3);
        ItemStack second = stack(item, 5, 2);
        ItemStack third = tagged(item, 7);
        ItemStack[] main = new ItemStack[] { first, null, stack(item, 2), second, new ItemStack(new Item()) };
        ItemStack[] armor = new ItemStack[] { third, stack(other, 4) };
        Map<ItemKey, Long> counts = CalculatorInventory.count(main, armor);
        assertEquals(Long.valueOf(5L), counts.get(ItemKey.of(stack(item, 1))));
        assertEquals(Long.valueOf(5L), counts.get(ItemKey.of(stack(item, 1, 2))));
        assertEquals(Long.valueOf(7L), counts.get(ItemKey.of(tagged(item, 1))));
        assertEquals(Long.valueOf(4L), counts.get(ItemKey.of(stack(other, 1))));
        assertEquals(3, first.stackSize);
        Map<ItemKey, Long> empty = CalculatorInventory.count(null, null);
        assertTrue(empty.isEmpty());
        Map<ItemKey, Long> built = new LinkedHashMap<ItemKey, Long>();
        CalculatorInventory.add(built, first);
        assertEquals(Long.valueOf(3L), built.get(ItemKey.of(first)));
    }

    @Test
    void stackSummaryAndInventoryTextsUseTheGroupingOfTheLanguage() {
        assertEquals("1 x 64 + 13", CalculatorModel.stacksText(77L, 64));
        assertEquals("2 x 64", CalculatorModel.stacksText(128L, 64));
        assertEquals("", CalculatorModel.stacksText(64L, 1));
        assertEquals("", CalculatorModel.stacksText(5L, 64));
        java.util.Map<String, String> en = CalculatorTestSupport.lang("en_US", "scc_unofficial");
        java.util.Map<String, String> pt = CalculatorTestSupport.lang("pt_BR", "scc_unofficial");
        io.github.miguelsilvaporto.sccport.window.TextSource enText = CalculatorTestSupport.text(en);
        io.github.miguelsilvaporto.sccport.window.TextSource ptText = CalculatorTestSupport.text(pt);
        assertEquals("have 4,000 - ok", CalculatorInventory.haveText(4000L, 3000L, enText, "en_US"));
        assertEquals("have 4,000 - missing 1,500", CalculatorInventory.haveText(4000L, 5500L, enText, "en_US"));
        assertEquals("tem 4.000 - ok", CalculatorInventory.haveText(4000L, 3000L, ptText, "pt_BR"));
        assertEquals("tem 4.000 - faltam 1.500", CalculatorInventory.haveText(4000L, 5500L, ptText, "pt_BR"));
        assertEquals(CalculatorInventory.TONE_OK, CalculatorInventory.haveTone(4000L, 3000L));
        Item item = CalculatorTestSupport.item();
        java.util.Map<ItemKey, Long> carried = new java.util.LinkedHashMap<ItemKey, Long>();
        CalculatorInventory.add(carried, stack(item, 10));
        assertEquals(
            10L,
            CalculatorInventory.amountOf(
                carried,
                ItemKey.of(stack(item, 1, net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE))),
            "an ore dictionary wildcard row must still find the carried concrete item");
        assertEquals(CalculatorInventory.TONE_MISSING, CalculatorInventory.haveTone(4000L, 5500L));
    }
}
