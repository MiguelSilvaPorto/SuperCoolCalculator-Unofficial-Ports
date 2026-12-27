package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class GearModulesTest {

    private static ItemStack drill(int tier) {
        ItemStack stack = new ItemStack(new StellarDrillItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    private static ItemStack blade(int tier) {
        ItemStack stack = new ItemStack(new StellarBladeItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    @Test
    void slotsBudgetCapAndLoadFollowTier() {
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            ItemStack stack = drill(tier);
            assertEquals(tier + 1, GearModules.slots(stack));
            assertEquals(GearModules.BUDGET[tier], GearModules.budget(stack));
            assertEquals(0, GearModules.usedSlots(stack));
            assertEquals(0, GearModules.load(stack));
            assertEquals(0, GearModules.level(stack, StellarModule.EFFICIENCY));
            assertEquals(0, GearModules.reachable(stack, StellarModule.EFFICIENCY));
        }
        ItemStack tier1 = drill(1);
        assertTrue(GearModules.install(tier1, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.count(tier1, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.setting(tier1, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.load(tier1));
        assertTrue(GearModules.install(tier1, StellarModule.EFFICIENCY));
        assertEquals(2, GearModules.count(tier1, StellarModule.EFFICIENCY));
        assertEquals(2, GearModules.setting(tier1, StellarModule.EFFICIENCY));
        assertEquals(2, GearModules.load(tier1));
        assertEquals(2, StellarModule.EFFICIENCY.cap(1));
        assertFalse(GearModules.canInstall(tier1, StellarModule.EFFICIENCY));
        assertEquals("scc.module.why.tier", GearModules.installProblem(tier1, StellarModule.EFFICIENCY));
        assertFalse(GearModules.install(tier1, StellarModule.EFFICIENCY));
    }

    @Test
    void slotsLimitDistinctModulesAndRemovalFreesLoad() {
        ItemStack tier0 = drill(0);
        assertTrue(GearModules.install(tier0, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.usedSlots(tier0));
        assertEquals(1, GearModules.load(tier0));
        assertEquals("scc.module.why.slots", GearModules.installProblem(tier0, StellarModule.FORTUNE));
        assertFalse(GearModules.install(tier0, StellarModule.FORTUNE));
        assertTrue(GearModules.remove(tier0, StellarModule.EFFICIENCY));
        assertEquals(0, GearModules.usedSlots(tier0));
        assertEquals(0, GearModules.load(tier0));
        assertTrue(GearModules.install(tier0, StellarModule.FORTUNE));
        assertEquals(2, GearModules.load(tier0));
        assertEquals(1, GearModules.level(tier0, StellarModule.FORTUNE));
        assertTrue(GearModules.remove(tier0, StellarModule.FORTUNE));
        assertEquals(0, GearModules.load(tier0));
    }

    @Test
    void fullCoreLoadInstallsOffThenTogglesOnWhenBudgetFreesUp() {
        ItemStack blade = blade(3);
        for (int i = 0; i < 4; i++) {
            assertTrue(GearModules.install(blade, StellarModule.SHARPNESS));
        }
        for (int i = 0; i < 2; i++) {
            assertTrue(GearModules.install(blade, StellarModule.ARMOR_BREAKER));
        }
        for (int i = 0; i < 2; i++) {
            assertTrue(GearModules.install(blade, StellarModule.CRITICAL));
        }
        assertEquals(16, GearModules.load(blade));
        assertFalse(GearModules.on(blade, StellarModule.LOOTING));
        assertTrue(GearModules.install(blade, StellarModule.LOOTING));
        assertFalse(GearModules.on(blade, StellarModule.LOOTING));
        assertEquals(0, GearModules.level(blade, StellarModule.LOOTING));
        assertEquals(16, GearModules.load(blade));
        assertFalse(GearModules.toggle(blade, StellarModule.LOOTING));
        assertTrue(GearModules.remove(blade, StellarModule.ARMOR_BREAKER));
        assertEquals(14, GearModules.load(blade));
        assertTrue(GearModules.toggle(blade, StellarModule.LOOTING));
        assertTrue(GearModules.on(blade, StellarModule.LOOTING));
        assertEquals(1, GearModules.level(blade, StellarModule.LOOTING));
        assertEquals(16, GearModules.load(blade));
        assertEquals(1, GearModules.reachable(blade, StellarModule.LOOTING));
    }

    @Test
    void setLevelChecksCountCapAndBudgetAndRemoveReturnsModules() {
        ItemStack tier5 = drill(5);
        for (int i = 0; i < 5; i++) {
            assertTrue(GearModules.install(tier5, StellarModule.EFFICIENCY));
        }
        assertEquals(5, GearModules.count(tier5, StellarModule.EFFICIENCY));
        assertEquals(5, GearModules.setting(tier5, StellarModule.EFFICIENCY));
        assertEquals(5, GearModules.load(tier5));
        assertTrue(GearModules.setLevel(tier5, StellarModule.EFFICIENCY, 2));
        assertEquals(2, GearModules.setting(tier5, StellarModule.EFFICIENCY));
        assertEquals(2, GearModules.load(tier5));
        assertFalse(GearModules.setLevel(tier5, StellarModule.EFFICIENCY, 2));
        assertTrue(GearModules.setLevel(tier5, StellarModule.EFFICIENCY, 99));
        assertEquals(5, GearModules.setting(tier5, StellarModule.EFFICIENCY));
        assertFalse(GearModules.setLevel(tier5, StellarModule.EFFICIENCY, 99));
        assertTrue(GearModules.remove(tier5, StellarModule.EFFICIENCY));
        assertEquals(4, GearModules.setting(tier5, StellarModule.EFFICIENCY));
        assertEquals(4, GearModules.load(tier5));
        assertFalse(GearModules.remove(tier5, StellarModule.FORTUNE));
        for (int i = 0; i < 4; i++) {
            assertTrue(GearModules.remove(tier5, StellarModule.EFFICIENCY));
        }
        assertEquals(0, GearModules.count(tier5, StellarModule.EFFICIENCY));
        assertEquals(0, GearModules.usedSlots(tier5));
        assertNull(GearModules.entry(tier5, StellarModule.EFFICIENCY));
    }

    @Test
    void moduleFitsOnlyItsGearAndFortuneRestsInVirtualSilkMode() {
        ItemStack tier3 = drill(3);
        assertTrue(GearModules.install(tier3, StellarModule.FORTUNE));
        assertTrue(GearModules.install(tier3, StellarModule.FORTUNE));
        assertEquals(2, GearModules.level(tier3, StellarModule.FORTUNE));
        assertFalse(GearModules.fits(tier3, StellarModule.LOOTING));
        StellarGear.setEnergy(tier3, StellarGear.CAPACITY[3]);
        // Active Silk/Fortune switch defaults to Silk Touch (bit 4 clear).
        assertEquals(0, GearModules.moduleFortune(tier3));
        StellarGear.setMode(tier3, StellarGear.MODE_FORTUNE);
        assertEquals(2, GearModules.moduleFortune(tier3));
        StellarGear.setEnergy(tier3, 0);
        assertEquals(0, GearModules.moduleFortune(tier3));

        ItemStack blade = blade(3);
        assertTrue(GearModules.install(blade, StellarModule.LOOTING));
        assertTrue(GearModules.install(blade, StellarModule.LOOTING));
        assertEquals(2, GearModules.level(blade, StellarModule.LOOTING));
        assertEquals(2, GearModules.looting(blade, 1, false));
        assertEquals(3, GearModules.looting(blade, 1, true));
        assertEquals(3, GearModules.looting(blade, 0, true));
        StellarGear.setEnergy(blade, 0);
        assertEquals(1, GearModules.looting(blade, 1, false));
    }

    @Test
    void creativeLevelBypassesEmptyGearEnergy() {
        ItemStack stack = drill(2);
        assertTrue(GearModules.install(stack, StellarModule.EFFICIENCY));
        StellarGear.setEnergy(stack, 0);
        assertEquals(0, GearModules.level(stack, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.level(stack, StellarModule.EFFICIENCY, true));
        assertTrue(GearModules.toggle(stack, StellarModule.EFFICIENCY));
        assertEquals(0, GearModules.level(stack, StellarModule.EFFICIENCY, true));
    }

    @Test
    void designTableAndApplyClearAreValidated() {
        ItemStack stack = drill(2);
        assertNull(GearDesign.design(stack));
        assertEquals("", GearDesign.textureSuffix(stack));
        assertFalse(GearDesign.apply(stack, "not_a_design"));
        assertTrue(GearDesign.apply(stack, "porcelain"));
        assertEquals("porcelain", GearDesign.design(stack));
        assertEquals(
            GearDesign.COLORS.get("porcelain")
                .intValue(),
            GearDesign.color(stack));
        assertEquals("_design", GearDesign.textureSuffix(stack));
        assertFalse(GearDesign.apply(stack, "porcelain"));
        assertTrue(GearDesign.apply(stack, null));
        assertNull(GearDesign.design(stack));
        assertFalse(GearDesign.apply(stack, null));
        assertEquals(GearDesign.DESIGN_IDS.length, GearDesign.COLORS.size());
        for (String id : GearDesign.DESIGN_IDS) {
            assertTrue(GearDesign.COLORS.containsKey(id), id);
            assertTrue(GearDesign.apply(stack, id), id);
            assertTrue(GearDesign.apply(stack, null), id + " clear");
        }
        assertEquals(Integer.valueOf(12855850), GearDesign.COLORS.get("signal_red"));
        assertEquals(Integer.valueOf(2763310), GearDesign.COLORS.get("black_white"));
    }
}
