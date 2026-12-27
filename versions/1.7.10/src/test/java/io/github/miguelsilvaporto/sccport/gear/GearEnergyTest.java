package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

class GearEnergyTest {

    private static ItemStack drill(int tier) {
        ItemStack stack = new ItemStack(new StellarDrillItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, 0);
        return stack;
    }

    @Test
    void capacityAndChargeAreClampedPerTier() {
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            ItemStack stack = drill(tier);
            assertEquals(StellarGear.CAPACITY[tier], StellarGear.capacity(stack));
            assertEquals(StellarGear.CAPACITY[tier], GearEnergy.getMaxEnergyStored(stack));
            assertEquals(0, GearEnergy.getEnergyStored(stack));
            StellarGear.setEnergy(stack, -500);
            assertEquals(0, StellarGear.energy(stack));
            StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier] + 12345);
            assertEquals(StellarGear.CAPACITY[tier], StellarGear.energy(stack));
            assertEquals(0, GearEnergy.extractEnergy(stack, 1000, false));
            assertFalse(GearEnergy.canExtract(stack));
            assertTrue(GearEnergy.canReceive(stack));
            assertEquals(StellarGear.CHARGE_RATE[tier] * 10, GearEnergy.perCall(stack));
            assertEquals(StellarGear.CHARGE_RATE[tier] * 5 / 4, GearEnergy.wirelessPerPass(stack));
        }
        ItemStack tierChange = drill(0);
        StellarGear.setEnergy(tierChange, 200000);
        StellarGear.setTier(tierChange, 1);
        assertEquals(200000, StellarGear.energy(tierChange));
        assertEquals(500000, StellarGear.capacity(tierChange));
        StellarGear.setEnergy(tierChange, 500000);
        StellarGear.setTier(tierChange, 0);
        assertEquals(250000, StellarGear.energy(tierChange));
    }

    @Test
    void receiveRespectsPerCallLimitAndSimulation() {
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            ItemStack stack = drill(tier);
            int perCall = StellarGear.CHARGE_RATE[tier] * 10;
            assertEquals(Math.min(50000, perCall), GearEnergy.receiveEnergy(stack, 50000, true));
            assertEquals(0, StellarGear.energy(stack));
            int accepted = GearEnergy.receiveEnergy(stack, Integer.MAX_VALUE, false);
            assertEquals(perCall, accepted);
            assertEquals(perCall, StellarGear.energy(stack));
            int accepted2 = new GearEnergy(stack).receiveEnergy(Integer.MAX_VALUE, false);
            assertEquals(perCall, accepted2);
            assertEquals(perCall * 2, new GearEnergy(stack).getEnergyStored());
            int calls = 1;
            while (StellarGear.energy(stack) < StellarGear.CAPACITY[tier] && calls < 2000) {
                GearEnergy.receiveEnergy(stack, Integer.MAX_VALUE, false);
                calls++;
            }
            assertEquals(StellarGear.CAPACITY[tier], StellarGear.energy(stack));
            assertTrue(calls < 2000);
            assertEquals(0, GearEnergy.receiveEnergy(stack, 100, false));
        }
        ItemStack stacked = new ItemStack(new StellarDrillItem(), 2, 0);
        assertEquals(0, GearEnergy.receiveEnergy(stacked, 1000, false));
        assertEquals(0, StellarGear.energy(stacked));
    }

    @Test
    void useAppliesUnbreakingAndNeverCreatesEnergy() {
        ItemStack stack = drill(0);
        StellarGear.setEnergy(stack, 100);
        assertTrue(StellarGear.use(stack, 60, null));
        assertEquals(40, StellarGear.energy(stack));
        assertFalse(StellarGear.use(stack, 60, null));
        assertEquals(40, StellarGear.energy(stack));
        assertTrue(StellarGear.use(stack, 0, null));
        assertTrue(StellarGear.use(stack, -5, null));
        assertEquals(40, StellarGear.energy(stack));

        ItemStack enchanted = drill(0);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList ench = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setShort("id", (short) Enchantment.unbreaking.effectId);
        entry.setShort("lvl", (short) 3);
        ench.appendTag(entry);
        root.setTag("ench", ench);
        enchanted.setTagCompound(root);
        StellarGear.setEnergy(enchanted, 1000);
        assertEquals(25, StellarGear.feCost(enchanted, 100));
        StellarGear.setEnergy(enchanted, 24);
        assertFalse(StellarGear.use(enchanted, 100, null));
        assertEquals(24, StellarGear.energy(enchanted));
        StellarGear.setEnergy(enchanted, 25);
        assertTrue(StellarGear.use(enchanted, 100, null));
        assertEquals(0, StellarGear.energy(enchanted));
    }

    @Test
    void tenThousandUsesAtZeroEnergyStayAtZeroAndFail() {
        ItemStack stack = drill(0);
        StellarGear.setEnergy(stack, 0);
        for (int i = 0; i < 10000; i++) {
            assertFalse(StellarGear.use(stack, StellarGear.FE_BLOCK, null), "use " + i);
            assertEquals(0, StellarGear.energy(stack), "energy " + i);
        }
        ItemStack top = drill(StellarGear.MAX_TIER);
        StellarGear.setEnergy(top, 0);
        for (int i = 0; i < 10000; i++) {
            assertFalse(StellarGear.use(top, StellarGear.FE_ARROW, null), "top use " + i);
            assertEquals(0, StellarGear.energy(top), "top energy " + i);
        }
        assertFalse(StellarGear.hasEnergy(stack, 1));
        ItemStack red = drill(1);
        StellarGear.setEnergy(red, 0);
        assertTrue(StellarGear.active(red, GearEffect.EMBER));
        assertTrue(StellarGear.unlocked(red, GearEffect.EMBER));
        assertFalse(StellarGear.active(red, GearEffect.HAMMER));
    }

    @Test
    void modulesAtZeroEnergyReturnLevelZero() {
        ItemStack stack = drill(0);
        assertTrue(GearModules.install(stack, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.setting(stack, StellarModule.EFFICIENCY));
        assertEquals(0, GearModules.level(stack, StellarModule.EFFICIENCY));
        StellarGear.setEnergy(stack, 1);
        assertEquals(1, GearModules.level(stack, StellarModule.EFFICIENCY));
        StellarGear.setEnergy(stack, 0);
        assertEquals(0, GearModules.level(stack, StellarModule.EFFICIENCY));
    }
}
