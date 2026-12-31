package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.window.TextSource;

class CalculatorCopyTest {

    private static CalculatorAnswerData sample(Item out, Item base, ItemKey baseKey) {
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 3)));
        CalculatorAnswerData planned = CalculatorPlanner.plan(1, stack(out, 1), 2L, source, RecipeChoices.NONE);
        CalculatorCopy.Names resolverNames = new CalculatorCopy.Names() {

            @Override
            public String itemName(ItemKey key) {
                if (key.equals(baseKey)) {
                    return "Iron Ore";
                }
                if (key.equals(ItemKey.of(stack(out, 1)))) {
                    return "Iron Ingot";
                }
                return "Unknown";
            }

            @Override
            public String fluidName(FluidKey key) {
                return "Water";
            }

            @Override
            public String machineName(String machineType) {
                return machineType == null ? "Calculation Crafter" : machineType;
            }
        };
        return CalculatorAnswerData.result(
            1,
            ItemKey.of(stack(out, 1)),
            2L,
            planned.getBaseResources(),
            planned.getBaseFluids(),
            planned.getLeftovers(),
            planned.getSteps(),
            planned.getRoot(),
            false);
    }

    @Test
    void copyTextListsBaseResourcesStepsAndSurplusInBothLanguages() {
        Item out = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        ItemKey baseKey = ItemKey.of(stack(base, 1));
        CalculatorAnswerData data = sample(out, base, baseKey);
        CalculatorCopy.Names names = new CalculatorCopy.Names() {

            @Override
            public String itemName(ItemKey key) {
                if (key.equals(baseKey)) {
                    return "Iron Ore";
                }
                return "Iron Ingot";
            }

            @Override
            public String fluidName(FluidKey key) {
                return "Water";
            }

            @Override
            public String machineName(String machineType) {
                return machineType == null ? "Calculation Crafter" : machineType;
            }
        };
        Map<String, String> en = CalculatorTestSupport
            .lang("en_US", "scc_unofficial", "scc_order", "scc_logic");
        Map<String, String> pt = CalculatorTestSupport
            .lang("pt_BR", "scc_unofficial", "scc_order", "scc_logic");
        TextSource enText = CalculatorTestSupport.text(en);
        TextSource ptText = CalculatorTestSupport.text(pt);

        String english = CalculatorCopy.build(data, "Iron Ingot", enText, names, "en_US");
        assertTrue(english.contains("=== SCC - 2x Iron Ingot ==="), english);
        assertTrue(english.contains("-- base resources --"), english);
        assertTrue(english.contains("6x  Iron Ore"), english);
        assertTrue(english.contains("-- build steps --"), english);
        assertTrue(english.contains("1."), english);
        assertTrue(english.contains("2x  Iron Ingot"), english);
        assertTrue(english.contains("(Calculation Crafter x2)"), english);
        assertFalse(english.contains("-- surplus --"), "no leftovers for this recipe");

        String portuguese = CalculatorCopy.build(data, "Iron Ingot", ptText, names, "pt_BR");
        assertTrue(portuguese.contains("=== SCC - 2x Iron Ingot ==="), portuguese);
        assertTrue(portuguese.contains("-- recursos básicos --"), portuguese);
        assertTrue(portuguese.contains("-- etapas de fabricação --"), portuguese);
        assertFalse(portuguese.contains("base resources"), portuguese);
    }

    @Test
    void copyNumbersFollowTheLanguageAndSurplusAppearsWhenThereIsSome() {
        Item out = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        ItemKey baseKey = ItemKey.of(stack(base, 1));
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 2), stack(base, 1)));
        CalculatorAnswerData planned = CalculatorPlanner.plan(1, stack(out, 1), 3L, source, RecipeChoices.NONE);
        CalculatorAnswerData data = CalculatorAnswerData.result(
            1,
            ItemKey.of(stack(out, 1)),
            3L,
            planned.getBaseResources(),
            planned.getBaseFluids(),
            planned.getLeftovers(),
            planned.getSteps(),
            planned.getRoot(),
            false);
        CalculatorCopy.Names names = new CalculatorCopy.Names() {

            @Override
            public String itemName(ItemKey key) {
                return key.equals(baseKey) ? "Iron Ore" : "Iron Ingot";
            }

            @Override
            public String fluidName(FluidKey key) {
                return "Water";
            }

            @Override
            public String machineName(String machineType) {
                return "Calculation Crafter";
            }
        };
        TextSource en = CalculatorTestSupport
            .text(CalculatorTestSupport.lang("en_US", "scc_unofficial", "scc_order", "scc_logic"));
        String copied = CalculatorCopy.build(data, "Iron Ingot", en, names, "en_US");
        assertTrue(copied.contains("2x"), copied);
        assertTrue(copied.contains("-- surplus --"), copied);
        assertTrue(copied.contains("1x  Iron Ingot"), copied);
        CalculatorAnswerData bigger = CalculatorPlanner
            .plan(1, stack(out, 1), 1500L, source, RecipeChoices.NONE);
        CalculatorAnswerData biggerData = CalculatorAnswerData.result(
            1,
            ItemKey.of(stack(out, 1)),
            1500L,
            bigger.getBaseResources(),
            bigger.getBaseFluids(),
            bigger.getLeftovers(),
            bigger.getSteps(),
            bigger.getRoot(),
            false);
        String enBig = CalculatorCopy.build(biggerData, "Iron Ingot", en, names, "en_US");
        TextSource pt = CalculatorTestSupport
            .text(CalculatorTestSupport.lang("pt_BR", "scc_unofficial", "scc_order", "scc_logic"));
        String ptBig = CalculatorCopy.build(biggerData, "Iron Ingot", pt, names, "pt_BR");
        assertTrue(enBig.contains("750x  Iron Ore"), enBig);
        assertTrue(ptBig.contains("750x  Iron Ore"), ptBig);
        CalculatorAnswerData huge = CalculatorPlanner
            .plan(1, stack(out, 1), 40000L, source, RecipeChoices.NONE);
        CalculatorAnswerData hugeData = CalculatorAnswerData.result(
            1,
            ItemKey.of(stack(out, 1)),
            40000L,
            huge.getBaseResources(),
            huge.getBaseFluids(),
            huge.getLeftovers(),
            huge.getSteps(),
            huge.getRoot(),
            false);
        assertTrue(
            CalculatorCopy.build(hugeData, "Iron Ingot", en, names, "en_US")
                .contains("20,000x  Iron Ore"));
        assertTrue(
            CalculatorCopy.build(hugeData, "Iron Ingot", pt, names, "pt_BR")
                .contains("20.000x  Iron Ore"));
    }
}
