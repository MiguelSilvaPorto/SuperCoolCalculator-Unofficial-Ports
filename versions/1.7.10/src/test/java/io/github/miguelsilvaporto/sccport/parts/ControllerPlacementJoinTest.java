/*
 * A controller picked up from one network joins another network by the normal controller rules.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

class ControllerPlacementJoinTest {

    @BeforeAll
    static void setUp() {
        WrenchTestSupport.init();
        NetworkCache.clear();
    }

    @AfterAll
    static void tearDown() {
        NetworkCache.clear();
        WrenchTestSupport.restoreStatics();
    }

    @Test
    void pickedControllerRestoresSettingsAndFollowsTheNewNetworkElection() throws Exception {
        // Pick up a configured controller from the first network (with a cable next to it).
        WrenchTestSupport.WorldTest worldA = WrenchTestSupport.WorldTest.create();
        WrenchTestSupport.TestPlayer playerA = WrenchTestSupport.TestPlayer.create(worldA);
        TileEntityCalculatorController source = new TileEntityCalculatorController();
        worldA.putBlock(
            WrenchTestSupport.X,
            WrenchTestSupport.Y,
            WrenchTestSupport.Z,
            SccPort.calculatorController,
            0,
            source);
        TileEntityCable cableA = new TileEntityCable(true);
        worldA.putBlock(
            WrenchTestSupport.X + 1,
            WrenchTestSupport.Y,
            WrenchTestSupport.Z,
            SccPort.cable,
            BlockCable.META_CABLE,
            cableA);
        configure(source, "source", 2, 120, 4321);
        NBTTagCompound expected = settings(source);

        WrenchTestSupport.Scenario scenario = new WrenchTestSupport.Scenario(
            worldA,
            playerA,
            SccPort.calculatorController,
            0,
            source);
        assertTrue(
            WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, 0.5F, 0.5F),
            "wrench must pick up the controller");
        ItemStack picked = findControllerItem(WrenchTestSupport.received(playerA));
        assertNotNull(picked, "picked controller item must be in the player's inventory");
        assertTrue(BlockSettings.hasSavedSettings(picked), "picked controller item carries settings");

        // Empty network: the picked controller becomes the leader and keeps its own settings/energy.
        WrenchTestSupport.WorldTest worldB = WrenchTestSupport.WorldTest.create();
        placeCable(worldB, WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
        TileEntityCalculatorController placed = placeController(
            worldB,
            WrenchTestSupport.X + 1,
            WrenchTestSupport.Y,
            WrenchTestSupport.Z,
            picked);
        NetworkCache.clear();
        NetworkView viewB = NetworkCache.view(
            worldB,
            WrenchTestSupport.X,
            WrenchTestSupport.Y,
            WrenchTestSupport.Z);
        assertNotNull(viewB, "empty network view");
        assertSame(placed, ControllerRules.lead(worldB, viewB), "the only controller leads");
        assertEquals(expected, settings(placed), "settings restored on placement");
        assertEquals(4321, placed.getEnergyStored(), "energy restored on placement");
        invokeBill(placed);
        assertFalse(placed.isResting(), "the only controller must not rest");

        // Another network with an existing controller at a lower position: the new one rests,
        // keeps its own saved settings, and the existing controller supplies the network rules.
        WrenchTestSupport.WorldTest worldC = WrenchTestSupport.WorldTest.create();
        placeCable(worldC, WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
        TileEntityCalculatorController existing = placeController(
            worldC,
            WrenchTestSupport.X - 1,
            WrenchTestSupport.Y,
            WrenchTestSupport.Z,
            new ItemStack(Item.getItemFromBlock(SccPort.calculatorController), 1, 0));
        configure(existing, "existing", 1, 45, 0);
        TileEntityCalculatorController placedC = placeController(
            worldC,
            WrenchTestSupport.X + 1,
            WrenchTestSupport.Y,
            WrenchTestSupport.Z,
            picked);
        NetworkCache.clear();
        NetworkView viewC = NetworkCache.view(
            worldC,
            WrenchTestSupport.X,
            WrenchTestSupport.Y,
            WrenchTestSupport.Z);
        assertNotNull(viewC, "occupied network view");
        assertSame(existing, ControllerRules.lead(worldC, viewC), "existing controller leads by position");
        assertNotSame(placedC, ControllerRules.lead(worldC, viewC), "placed controller must not lead");
        assertEquals(expected, settings(placedC), "resting controller keeps its own settings");
        assertEquals(4321, placedC.getEnergyStored(), "resting controller keeps its own energy");
        assertEquals(45, ControllerRules.orderTimeout(worldC, viewC), "network uses the leader's timeout");
        assertTrue(
            ControllerRules.recipeRules(worldC, viewC)
                .encode()
                .contains("existing"),
            "network uses the leader's recipe rules");
        assertFalse(
            ControllerRules.recipeRules(worldC, viewC)
                .encode()
                .contains("source"),
            "resting controller's rules must not replace the leader's");
        invokeBill(placedC);
        assertTrue(placedC.isResting(), "the second controller rests after the bill");
        assertFalse(placedC.leadAt()
            .isEmpty(), "resting controller reports the leader position");
    }

    private static void placeCable(WrenchTestSupport.WorldTest world, int x, int y, int z) {
        world.putBlock(x, y, z, SccPort.cable, BlockCable.META_CABLE, new TileEntityCable(true));
    }

    private static TileEntityCalculatorController placeController(WrenchTestSupport.WorldTest world, int x, int y, int z,
        ItemStack stack) {
        TileEntityCalculatorController tile = new TileEntityCalculatorController();
        world.putBlock(x, y, z, SccPort.calculatorController, 0, tile);
        world.getBlock(x, y, z)
            .onBlockPlacedBy(world, x, y, z, WrenchTestSupport.TestPlayer.create(world), stack);
        return tile;
    }

    private static ItemStack findControllerItem(List<ItemStack> stacks) {
        Item item = Item.getItemFromBlock(SccPort.calculatorController);
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItem() == item) {
                return stack;
            }
        }
        return null;
    }

    private static void configure(TileEntityCalculatorController controller, String tag, int compressMode,
        int timeout, int energy) {
        String key = "i:" + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE);
        controller.applyRecipeRule("pick\t" + key + "\trecipe-" + tag, "tester");
        controller.applyStandingRule(
            "+i:" + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE)
                + "\ti:"
                + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE)
                + "\t0\t1000\t2");
        controller.setCompressMode(compressMode);
        controller.setOrderTimeoutSeconds(timeout);
        setField(controller, "upgradePriority", "priority-" + tag);
        if (energy > 0) {
            controller.receiveEnergy(energy, false);
        }
    }

    private static NBTTagCompound settings(TileEntityCalculatorController controller) {
        NBTTagCompound out = new NBTTagCompound();
        out.setString("recipeRules", controller.recipeRules()
            .encode());
        out.setString("standingOrders", controller.standingOrders()
            .encode());
        out.setInteger("compressMode", controller.compressMode());
        out.setInteger("orderTimeout", controller.orderTimeoutSeconds());
        out.setString("upgradePriority", String.valueOf(getField(controller, "upgradePriority")));
        return out;
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = target.getClass()
                .getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Object getField(Object target, String name) {
        try {
            Field field = target.getClass()
                .getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void invokeBill(TileEntityCalculatorController controller) {
        try {
            Method method = TileEntityCalculatorController.class.getDeclaredMethod("bill");
            method.setAccessible(true);
            method.invoke(controller);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
