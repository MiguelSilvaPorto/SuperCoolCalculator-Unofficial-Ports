package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class UpgradePlanTest {

    private ItemKey s0;
    private ItemKey s1;
    private ItemKey material;
    private ControllerEngineTestSupport.Stones stones;
    private ControllerEngineTestSupport.Storage storage;
    private ControllerEngineTestSupport.Crafting crafting;

    @BeforeEach
    void setUp() {
        s0 = ControllerEngineTestSupport.key(ControllerEngineTestSupport.item());
        s1 = ControllerEngineTestSupport.key(ControllerEngineTestSupport.item());
        material = ControllerEngineTestSupport.key(ControllerEngineTestSupport.item());
        stones = new ControllerEngineTestSupport.Stones().put(ControllerTier.BASIC, s0)
            .put(ControllerTier.RED_DWARF, s1);
        storage = new ControllerEngineTestSupport.Storage();
        crafting = new ControllerEngineTestSupport.Crafting();
    }

    private UpgradeSite site(String key, UpgradeGroup group, ControllerTier from, double distance) {
        return new UpgradeSite(key, group, from, distance, "test:block");
    }

    @Test
    void stepsStoreCraftAndMissingAreCountedPerStone() {
        UpgradeSite basicNear = site("basic-processing", UpgradeGroup.PROCESSING, ControllerTier.BASIC, 1.0);
        UpgradeSite yellow = site("yellow-transfer", UpgradeGroup.TRANSFER, ControllerTier.RED_DWARF, 2.0);
        UpgradeSite basicFar = site("basic-storage", UpgradeGroup.ITEM_STORAGE, ControllerTier.BASIC, 3.0);
        storage.put(s0, 2L);
        Map<ItemKey, Long> recipe = new LinkedHashMap<ItemKey, Long>();
        recipe.put(material, 3L);
        crafting.recipe(s1, 2L, recipe);
        storage.put(material, 6L);

        UpgradePlan plan = UpgradePlan.plan(
            ControllerEngineTestSupport.list(basicNear, yellow, basicFar),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);

        assertEquals(ControllerTier.YELLOW_STAR, plan.target());
        // Basic blocks need both steps each, the Yellow Star block only s1.
        assertEquals(2L, plan.needed(ControllerTier.BASIC));
        assertEquals(3L, plan.needed(ControllerTier.RED_DWARF));
        assertEquals(2L, plan.stored(ControllerTier.BASIC));
        assertEquals(0L, plan.stored(ControllerTier.RED_DWARF));
        assertEquals(0L, plan.craftable(ControllerTier.BASIC));
        assertEquals(2L, plan.craftable(ControllerTier.RED_DWARF));
        assertEquals(1L, plan.missing(ControllerTier.RED_DWARF));
        assertEquals(3, plan.totalBlocks());
        assertEquals(2, plan.maxUpgradable());
        assertEquals(2, plan.chosenBlocks());
        // One Bottom/Basic stone covers yellow (needs s1 only) and the nearest Basic.
        assertTrue(
            plan.chosenKeys()
                .contains("yellow-transfer"));
        assertTrue(
            plan.chosenKeys()
                .contains("basic-processing"));
        assertFalse(
            plan.chosenKeys()
                .contains("basic-storage"));
        assertFalse(plan.isEverything());
        assertTrue(plan.isFullSelection());
        assertEquals(
            1L,
            plan.row(ControllerTier.RED_DWARF)
                .missing());
        assertNotNull(plan.row(ControllerTier.BASIC));
    }

    @Test
    void rowsOnlyContainNeededStepsAndChosenNeedsMatchChosenBlocks() {
        UpgradeSite yellow = site("yellow", UpgradeGroup.TRANSFER, ControllerTier.YELLOW_STAR, 1.0);
        storage.put(s1, 1L);
        storage.put(s0, 1L);
        UpgradePlan plan = UpgradePlan.plan(
            ControllerEngineTestSupport.list(yellow),
            ControllerTier.BLUE_GIANT,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            new ControllerEngineTestSupport.Stones().put(ControllerTier.YELLOW_STAR, s1)
                .put(ControllerTier.RED_DWARF, s0));
        assertEquals(
            1,
            plan.rows()
                .size());
        assertEquals(
            ControllerTier.YELLOW_STAR,
            plan.rows()
                .get(0)
                .step());
        assertEquals(1L, plan.needed(ControllerTier.YELLOW_STAR));
        assertEquals(1, plan.maxUpgradable());
        assertEquals(
            1,
            plan.chosenNeeds()
                .size());
        assertEquals(
            Long.valueOf(1L),
            plan.chosenNeeds()
                .get(s1));
        assertNull(plan.row(ControllerTier.BASIC));
    }

    @Test
    void priorityOrderAndSingleBlocksDecideWhoGetsTheLimitedStones() {
        UpgradeSite processing = site("proc", UpgradeGroup.PROCESSING, ControllerTier.BASIC, 5.0);
        UpgradeSite transfer = site("trans", UpgradeGroup.TRANSFER, ControllerTier.BASIC, 1.0);
        storage.put(s0, 1L);
        storage.put(s1, 1L);

        UpgradePlan defaults = UpgradePlan.plan(
            ControllerEngineTestSupport.list(processing, transfer),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);
        assertEquals(1, defaults.chosenBlocks());
        assertTrue(
            defaults.chosenKeys()
                .contains("proc"),
            "processing is earlier in the default order");

        UpgradeSelection transferFirst = UpgradeSelection.parse("transfer");
        UpgradePlan moved = UpgradePlan.plan(
            ControllerEngineTestSupport.list(processing, transfer),
            ControllerTier.YELLOW_STAR,
            transferFirst,
            storage,
            crafting,
            stones);
        assertTrue(
            moved.chosenKeys()
                .contains("trans"),
            "priority text puts transfer first");

        UpgradeSelection offProcessing = UpgradeSelection.defaults();
        offProcessing.setOff(UpgradeGroup.PROCESSING, true);
        UpgradePlan withoutProcessing = UpgradePlan.plan(
            ControllerEngineTestSupport.list(processing, transfer),
            ControllerTier.YELLOW_STAR,
            offProcessing,
            storage,
            crafting,
            stones);
        assertFalse(
            withoutProcessing.chosenKeys()
                .contains("proc"));
        assertTrue(
            withoutProcessing.chosenKeys()
                .contains("trans"));
        assertFalse(withoutProcessing.isFullSelection());
        assertFalse(withoutProcessing.isEverything());

        UpgradeSelection single = UpgradeSelection.defaults();
        single.leaveOut("proc");
        UpgradePlan withoutSingle = UpgradePlan.plan(
            ControllerEngineTestSupport.list(processing, transfer),
            ControllerTier.YELLOW_STAR,
            single,
            storage,
            crafting,
            stones);
        assertTrue(
            withoutSingle.chosenKeys()
                .contains("trans"));
        assertFalse(withoutSingle.isEverything());

        UpgradeSelection only = UpgradeSelection.defaults();
        only.setOnlyBlocks(Collections.singletonList("proc"));
        UpgradePlan onlyOne = UpgradePlan.plan(
            ControllerEngineTestSupport.list(processing, transfer),
            ControllerTier.YELLOW_STAR,
            only,
            storage,
            crafting,
            stones);
        assertEquals(1, onlyOne.selectedBlocks());
        assertTrue(
            onlyOne.chosenKeys()
                .contains("proc"));
        assertFalse(onlyOne.isEverything());
    }

    @Test
    void fullSelectionMeansNoGroupAndNoSingleBlockLeftOut() {
        UpgradeSelection plain = UpgradeSelection.defaults();
        assertTrue(plain.isEverything());
        assertTrue(
            UpgradeSelection.parse("processing,transfer")
                .isEverything(),
            "missing groups are appended enabled, so all groups are still in");
        assertFalse(
            UpgradeSelection.parse("-processing")
                .isEverything());
        assertFalse(
            UpgradeSelection.parse("processing,-transfer")
                .isEverything());

        UpgradeSelection leftOut = UpgradeSelection.defaults();
        leftOut.leaveOut("some-block");
        assertFalse(leftOut.isEverything());

        UpgradeSelection only = UpgradeSelection.defaults();
        only.setOnlyBlocks(Collections.singletonList("some-block"));
        assertFalse(only.isEverything());
    }

    @Test
    void everythingIsTrueOnlyWhenAllGroupsAndAllBlocksAreChosen() {
        UpgradeSite a = site("a", UpgradeGroup.PROCESSING, ControllerTier.BASIC, 1.0);
        UpgradeSite b = site("b", UpgradeGroup.ITEM_STORAGE, ControllerTier.BASIC, 2.0);
        storage.put(s0, 5L);
        storage.put(s1, 5L);

        UpgradePlan all = UpgradePlan.plan(
            ControllerEngineTestSupport.list(a, b),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);
        assertTrue(all.isFullSelection());
        assertTrue(all.isEverything());
        assertEquals(2, all.chosenBlocks());

        UpgradePlan partial = UpgradePlan.plan(
            ControllerEngineTestSupport.list(a, b),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            new ControllerEngineTestSupport.Storage().put(s0, 1L)
                .put(s1, 1L),
            crafting,
            stones);
        assertTrue(partial.isFullSelection());
        assertFalse(partial.isEverything(), "only one of two blocks is covered");
        assertEquals(1, partial.chosenBlocks());

        UpgradeSelection leftOut = UpgradeSelection.defaults();
        leftOut.setOff(UpgradeGroup.ITEM_STORAGE, true);
        UpgradePlan selectedSubset = UpgradePlan.plan(
            ControllerEngineTestSupport.list(a, b),
            ControllerTier.YELLOW_STAR,
            leftOut,
            storage,
            crafting,
            stones);
        assertFalse(selectedSubset.isFullSelection());
        assertFalse(selectedSubset.isEverything());
        assertEquals(1, selectedSubset.chosenBlocks());

        UpgradePlan base = UpgradePlan.plan(
            ControllerEngineTestSupport.list(a, b),
            ControllerTier.BASIC,
            UpgradeSelection.defaults(),
            new ControllerEngineTestSupport.Storage().put(s0, 99L),
            crafting,
            stones);
        assertFalse(base.isEverything(), "no blocks below Basic means nothing is chosen");
        assertTrue(base.isFullSelection());
        assertEquals(0, base.totalBlocks());
    }

    @Test
    void planningOnlyReadsNeverOrdersOrTakes() {
        UpgradeSite basic = site("basic", UpgradeGroup.PROCESSING, ControllerTier.BASIC, 1.0);
        Map<ItemKey, Long> recipe = new LinkedHashMap<ItemKey, Long>();
        recipe.put(material, 2L);
        crafting.recipe(s0, 10L, recipe);
        storage.put(material, 4L);

        UpgradePlan plan = UpgradePlan.plan(
            ControllerEngineTestSupport.list(basic),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);

        assertNotNull(plan);
        assertTrue(plan.chosenBlocks() > 0 || plan.maxUpgradable() == 0);
        assertEquals(0, storage.takeCalls);
        assertEquals(0, storage.giveCalls);
        assertEquals(0, crafting.orderCalls);
        assertTrue(crafting.planCalls > 0, "planning reads crafting state");
    }

    @Test
    void withoutPlannerStoredStonesCountAndRestIsMissing() {
        UpgradeSite basic = site("basic", UpgradeGroup.PROCESSING, ControllerTier.BASIC, 1.0);
        storage.put(s0, 1L);
        storage.put(s1, 0L);
        crafting.planner = false;

        UpgradePlan plan = UpgradePlan.plan(
            ControllerEngineTestSupport.list(basic),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);

        assertEquals(1L, plan.needed(ControllerTier.BASIC));
        assertEquals(1L, plan.stored(ControllerTier.BASIC));
        assertEquals(0L, plan.craftable(ControllerTier.BASIC));
        assertEquals(0L, plan.missing(ControllerTier.BASIC));
        assertEquals(1L, plan.needed(ControllerTier.RED_DWARF));
        assertEquals(1L, plan.missing(ControllerTier.RED_DWARF));
        assertEquals(0, plan.chosenBlocks());
        assertEquals(0, crafting.planCalls);
        assertEquals(0, crafting.orderCalls);
    }

    @Test
    void craftingOneStoneConsumesStockBeforeTheNextRow() {
        UpgradeSite basic = site("basic", UpgradeGroup.PROCESSING, ControllerTier.BASIC, 1.0);
        Map<ItemKey, Long> recipeForS0 = new LinkedHashMap<ItemKey, Long>();
        recipeForS0.put(s1, 1L);
        crafting.recipe(s0, 10L, recipeForS0);
        storage.put(s1, 1L);

        UpgradePlan plan = UpgradePlan.plan(
            ControllerEngineTestSupport.list(basic),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);

        // s0 was crafted using the only s1, so the s1 row cannot also count that stored stone.
        assertEquals(0L, plan.stored(ControllerTier.BASIC));
        assertEquals(1L, plan.craftable(ControllerTier.BASIC));
        assertEquals(0L, plan.stored(ControllerTier.RED_DWARF));
        assertEquals(0L, plan.craftable(ControllerTier.RED_DWARF));
        assertEquals(1L, plan.missing(ControllerTier.RED_DWARF));
        assertEquals(0, plan.chosenBlocks());
    }

    @Test
    void directShortcutStoneIsNotUsedForNetworkUpgrade() {
        UpgradeSite basic = site("basic", UpgradeGroup.PROCESSING, ControllerTier.BASIC, 1.0);
        ItemKey shortcut = ControllerEngineTestSupport.key(ControllerEngineTestSupport.item());
        storage.put(shortcut, 99L);
        storage.put(s0, 0L);
        storage.put(s1, 0L);
        UpgradePlan plan = UpgradePlan.plan(
            ControllerEngineTestSupport.list(basic),
            ControllerTier.YELLOW_STAR,
            UpgradeSelection.defaults(),
            storage,
            crafting,
            stones);
        assertEquals(1L, plan.missing(ControllerTier.BASIC));
        assertEquals(1L, plan.missing(ControllerTier.RED_DWARF));
        assertEquals(0, plan.chosenBlocks());
    }
}
