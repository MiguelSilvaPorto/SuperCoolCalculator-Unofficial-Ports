/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Facades of the fourth-version Job Accelerator and Wormhole Gate.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.facade.FacadeLook;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeMod;

/** The facade item covers the new blocks and the wrench gives it back before dismantling them. */
class FourthVersionFacadeTest {

    @BeforeAll
    static void setUp() {
        WrenchTestSupport.init();
    }

    @AfterAll
    static void tearDown() {
        WrenchTestSupport.restoreStatics();
    }

    private static void hold(WrenchTestSupport.TestPlayer player, Item item, ItemStack stack) {
        player.inventory.mainInventory[0] = stack;
        player.inventory.currentItem = 0;
    }

    private static int facadeCount(List<ItemStack> stacks) {
        int count = 0;
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItem() instanceof FacadeItem) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static FacadeLook onlyFacade(List<ItemStack> stacks) {
        FacadeLook found = null;
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItem() instanceof FacadeItem) {
                FacadeLook look = FacadeItem.lookOf(stack);
                assertNotNull(look, "unreadable facade drop");
                found = look;
            }
        }
        return found;
    }

    private static List<ItemStack> dropsOf(WrenchTestSupport.Scenario scenario) {
        List<ItemStack> drops = new ArrayList<ItemStack>();
        drops.addAll(scenario.block.getDrops(scenario.world, WrenchTestSupport.X, WrenchTestSupport.Y,
            WrenchTestSupport.Z, scenario.meta, 0));
        return drops;
    }

    private static boolean applyFacade(WrenchTestSupport.Scenario scenario) {
        ItemStack facade = FacadeItem.of(WrenchTestSupport.FACADE_BLOCK, WrenchTestSupport.FACADE_META);
        hold(scenario.player, SccPort.facade, facade);
        assertTrue(
            SccPort.facade.onItemUse(
                facade,
                scenario.player,
                scenario.world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                1,
                0.5F,
                0.5F,
                0.5F),
            "facade item did not apply to " + scenario.block.getClass()
                .getSimpleName());
        return facade.stackSize == 0;
    }

    @Test
    void facadeItemCoversGateAndAcceleratorAndDropsTheFacadeOnce() {
        BlockWormholeGate gate = WormholeMod.wormholeGate;
        WrenchTestSupport.Scenario gateScenario = WrenchTestSupport.scenario(gate);
        assertTrue(applyFacade(gateScenario));
        List<ItemStack> gateDrops = dropsOf(gateScenario);
        assertEquals(1, facadeCount(gateDrops), "gate must drop its facade exactly once");
        FacadeLook look = onlyFacade(gateDrops);
        assertEquals(WrenchTestSupport.FACADE_BLOCK, look.block());
        assertEquals(WrenchTestSupport.FACADE_META, look.meta());

        BlockJobAccelerator accelerator = WrenchTestSupport.JOB_ACCELERATOR;
        WrenchTestSupport.Scenario acceleratorScenario = WrenchTestSupport.scenario(accelerator);
        assertTrue(applyFacade(acceleratorScenario));
        List<ItemStack> acceleratorDrops = dropsOf(acceleratorScenario);
        assertEquals(1, facadeCount(acceleratorDrops), "accelerator must drop its facade exactly once");
        FacadeLook acceleratorLook = onlyFacade(acceleratorDrops);
        assertEquals(WrenchTestSupport.FACADE_BLOCK, acceleratorLook.block());
        assertEquals(WrenchTestSupport.FACADE_META, acceleratorLook.meta());
    }

    @Test
    void wrenchRemovesTheFacadeBeforeDismantlingAndKeepsGateLabel() {
        BlockWormholeGate gate = WormholeMod.wormholeGate;
        WrenchTestSupport.Scenario gateScenario = WrenchTestSupport.scenario(gate);
        ((io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate) gateScenario.tile).setLabel("Home");
        assertTrue(applyFacade(gateScenario));
        assertTrue(
            WrenchTestSupport.useWrench(gateScenario, true, 1, 0.5F, 0.5F, 0.5F),
            "first wrench click on a covered gate");
        assertEquals(gate, gateScenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
        assertEquals(1, facadeCount(WrenchTestSupport.received(gateScenario.player)));
        gateScenario.player.inventory.clearInventory(null, -1);
        gateScenario.player.dropped.clear();
        assertTrue(
            WrenchTestSupport.useWrench(gateScenario, true, 1, 0.5F, 0.5F, 0.5F),
            "second wrench click dismantles the gate");
        List<ItemStack> gateItems = WrenchTestSupport.received(gateScenario.player);
        boolean labelKept = false;
        for (ItemStack stack : gateItems) {
            if (stack != null && stack.getItem() == Item.getItemFromBlock(gate) && stack.hasDisplayName()) {
                labelKept = "Home".equals(stack.getDisplayName());
            }
        }
        assertTrue(labelKept, "wrench must keep the gate label");

        BlockJobAccelerator accelerator = WrenchTestSupport.JOB_ACCELERATOR;
        WrenchTestSupport.Scenario acceleratorScenario = WrenchTestSupport.scenario(accelerator);
        assertTrue(applyFacade(acceleratorScenario));
        acceleratorScenario.player.inventory.clearInventory(null, -1);
        acceleratorScenario.player.dropped.clear();
        assertTrue(
            WrenchTestSupport.useWrench(acceleratorScenario, true, 1, 0.5F, 0.5F, 0.5F),
            "first wrench click on a covered accelerator");
        assertEquals(
            accelerator,
            acceleratorScenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
        assertEquals(1, facadeCount(WrenchTestSupport.received(acceleratorScenario.player)));
        acceleratorScenario.player.inventory.clearInventory(null, -1);
        acceleratorScenario.player.dropped.clear();
        assertTrue(
            WrenchTestSupport.useWrench(acceleratorScenario, true, 1, 0.5F, 0.5F, 0.5F),
            "second wrench click dismantles the accelerator");
        assertEquals(
            1,
            WrenchTestSupport.received(acceleratorScenario.player)
                .size(),
            "accelerator block item after removing the facade");
    }
}
