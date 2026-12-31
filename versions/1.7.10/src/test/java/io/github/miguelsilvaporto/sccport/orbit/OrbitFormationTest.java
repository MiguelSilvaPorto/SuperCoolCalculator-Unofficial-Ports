package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

class OrbitFormationTest {

    @AfterEach
    void clearState() {
        OrbitTicker.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    private static ItemStack stack() {
        OrbitTestWorld.create();
        return new ItemStack(OrbitTestWorld.FORMATION);
    }

    @Test
    void defaultRingIsFourEmptySlots() {
        ItemStack stack = stack();
        assertEquals(Arrays.asList(-1, -1, -1, -1), OrbitFormationItem.ring(stack));
        assertEquals(Arrays.asList(-1, -1, -1, -1), OrbitFormationItem.ring(null));
        assertEquals(0, OrbitFormationItem.count(stack));
        assertTrue(OrbitFormationItem.on(stack));
    }

    @Test
    void ringPadsTruncatesCleansAndRoundTrips() {
        ItemStack stack = stack();
        OrbitFormationItem.setRing(stack, Arrays.asList(0, 1));
        assertEquals(Arrays.asList(0, 1, -1, -1), OrbitFormationItem.ring(stack));
        assertEquals(2, OrbitFormationItem.count(stack));

        OrbitFormationItem.setRing(stack, Arrays.asList(0, 99, -3, 7, 7, 6));
        assertEquals(Arrays.asList(0, -1, -1, 7, 7, 6), OrbitFormationItem.ring(stack));
        assertEquals(4, OrbitFormationItem.count(stack));

        OrbitFormationItem.setRing(stack, Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7, 0));
        assertEquals(
            6,
            OrbitFormationItem.ring(stack)
                .size());
        assertEquals(Arrays.asList(0, 1, 2, 3, 4, 5), OrbitFormationItem.ring(stack));

        OrbitFormationItem.setRing(stack, null);
        assertEquals(Arrays.asList(-1, -1, -1, -1), OrbitFormationItem.ring(stack));
    }

    @Test
    void randomRingRoundTripsAndCountsValidRoles() {
        ItemStack stack = stack();
        Random random = new Random(271828L);
        for (int iteration = 0; iteration < 1000; iteration++) {
            int size = 4 + random.nextInt(3);
            List<Integer> ring = new ArrayList<Integer>(size);
            int count = 0;
            for (int i = 0; i < size; i++) {
                int role = random.nextInt(12) - 2;
                ring.add(Integer.valueOf(role));
                if (role >= 0 && role < OrbitRole.values().length) {
                    count++;
                }
            }
            OrbitFormationItem.setRing(stack, ring);
            List<Integer> read = OrbitFormationItem.ring(stack);
            assertEquals(size, read.size());
            for (int i = 0; i < size; i++) {
                int role = ring.get(i)
                    .intValue();
                int expected = role >= 0 && role < OrbitRole.values().length ? role : -1;
                assertEquals(
                    expected,
                    read.get(i)
                        .intValue());
            }
            assertEquals(count, OrbitFormationItem.count(stack));
        }
    }

    @Test
    void switchingOffAndBackOnKeepsTheRing() {
        ItemStack stack = stack();
        OrbitFormationItem.setRing(stack, Arrays.asList(0, 1, 2, 3));
        StellarGear.setOff(stack, OrbitFormationItem.OFF_BIT);
        assertFalse(OrbitFormationItem.on(stack));
        assertEquals(Arrays.asList(0, 1, 2, 3), OrbitFormationItem.ring(stack));
        StellarGear.setOff(stack, 0);
        assertTrue(OrbitFormationItem.on(stack));
    }

    @Test
    void flipTogglesAndMessagesOnAFakeServerPlayer() {
        OrbitTestWorld world = OrbitTestWorld.create();
        OrbitTestWorld.TestPlayerMP player = world.playerMP("flipper", 0, 64, 0);
        ItemStack stack = stack();
        OrbitFormationItem.setRing(stack, Arrays.asList(0, 1));
        player.hold(stack);
        OrbitFormationItem.flip(player, stack);
        assertFalse(OrbitFormationItem.on(stack));
        assertFalse(player.messages.isEmpty());
        OrbitFormationItem.flip(player, stack);
        assertTrue(OrbitFormationItem.on(stack));
        assertTrue(player.messages.size() >= 2);
    }

    @Test
    void energyCapacityDurabilityBarAndCreativeStacks() {
        ItemStack stack = stack();
        assertEquals(250000, StellarGear.capacity(stack));
        assertEquals(0, StellarGear.energy(stack));
        assertEquals(0, ((OrbitFormationItem) stack.getItem()).getEnergyStored(stack));
        assertEquals(250000, ((OrbitFormationItem) stack.getItem()).getMaxEnergyStored(stack));
        StellarGear.setEnergy(stack, 125000);
        assertEquals(125000, ((OrbitFormationItem) stack.getItem()).getEnergyStored(stack));
        assertEquals(0.5D, ((OrbitFormationItem) stack.getItem()).getDurabilityForDisplay(stack), 1.0E-9);
        assertTrue(((OrbitFormationItem) stack.getItem()).showDurabilityBar(stack));
        StellarGear.setEnergy(stack, 9999999);
        assertEquals(250000, StellarGear.energy(stack));
        StellarGear.setEnergy(stack, -50);
        assertEquals(0, StellarGear.energy(stack));
        assertEquals(0, ((OrbitFormationItem) stack.getItem()).extractEnergy(stack, 100, false));
        assertTrue(((OrbitFormationItem) stack.getItem()).receiveEnergy(stack, 500, false) > 0);

        assertFalse(((OrbitFormationItem) stack.getItem()).hasEffect(stack));
        OrbitFormationItem.setRing(stack, Arrays.asList(0, 1));
        assertTrue(((OrbitFormationItem) stack.getItem()).hasEffect(stack));
        StellarGear.setOff(stack, OrbitFormationItem.OFF_BIT);
        assertFalse(((OrbitFormationItem) stack.getItem()).hasEffect(stack));
        StellarGear.setOff(stack, 0);
        assertTrue(((OrbitFormationItem) stack.getItem()).hasEffect(stack));

        @SuppressWarnings("unchecked")
        List<ItemStack> creative = new ArrayList<ItemStack>();
        ((OrbitFormationItem) stack.getItem()).getSubItems(OrbitTestWorld.FORMATION, null, creative);
        assertEquals(2, creative.size());
        assertEquals(0, OrbitFormationItem.count(creative.get(0)));
        assertEquals(250000, StellarGear.energy(creative.get(1)));
        assertEquals(Arrays.asList(0, 1, 2, 3), OrbitFormationItem.ring(creative.get(1)));
    }

    @Test
    void nbtRoundTripKeepsRingEnergyAndSwitch() {
        ItemStack stack = stack();
        OrbitFormationItem.setRing(stack, Arrays.asList(4, 5, 6, 7, -1, 2));
        StellarGear.setEnergy(stack, 123456);
        StellarGear.setOff(stack, OrbitFormationItem.OFF_BIT);
        NBTTagCompound tag = new NBTTagCompound();
        stack.writeToNBT(tag);
        ItemStack loaded = ItemStack.loadItemStackFromNBT(tag);
        assertNotNull(loaded);
        assertEquals(Arrays.asList(4, 5, 6, 7, -1, 2), OrbitFormationItem.ring(loaded));
        assertEquals(123456, StellarGear.energy(loaded));
        assertFalse(OrbitFormationItem.on(loaded));
    }

    @Test
    void payUsesTheFormationFirstThenTheWornExoAndCreativeIsFree() {
        OrbitTestWorld world = OrbitTestWorld.create();
        OrbitTestWorld.TestPlayerMP player = world.playerMP("payer", 0, 64, 0);
        ItemStack formation = stack();
        StellarGear.setEnergy(formation, 250000);
        assertTrue(OrbitTicker.pay(player, formation, 150));
        assertEquals(249850, StellarGear.energy(formation));

        StellarGear.setEnergy(formation, 50);
        assertFalse(OrbitTicker.canPay(player, formation, 150));
        assertFalse(OrbitTicker.pay(player, formation, 150));
        assertEquals(50, StellarGear.energy(formation));

        ItemStack chest = new ItemStack(OrbitTestWorld.EXO_CHEST);
        StellarGear.setEnergy(chest, 1000);
        player.inventory.armorInventory[2] = chest;
        assertTrue(OrbitTicker.canPay(player, formation, 150));
        assertTrue(OrbitTicker.pay(player, formation, 400));
        assertEquals(50, StellarGear.energy(formation));
        assertEquals(600, StellarGear.energy(chest));

        player.capabilities.isCreativeMode = true;
        assertEquals(50, StellarGear.energy(formation));
        assertEquals(600, StellarGear.energy(chest));
        assertTrue(OrbitTicker.pay(player, formation, 100000));
        assertTrue(OrbitTicker.canPay(player, null, 100000));
        assertEquals(50, StellarGear.energy(formation));
        assertEquals(600, StellarGear.energy(chest));

        player.capabilities.isCreativeMode = false;
        player.inventory.armorInventory[2] = null;
        assertFalse(OrbitTicker.pay(player, formation, 400));
    }

    @Test
    void tooltipListsRolesCombosAndTipsWithoutCrashing() {
        ItemStack stack = stack();
        OrbitFormationItem.setRing(stack, Arrays.asList(1, 3, 2, 4));
        List<String> lines = new ArrayList<String>();
        ((OrbitFormationItem) stack.getItem()).addInformation(stack, null, lines, false);
        assertFalse(lines.isEmpty());
        boolean dot = false;
        boolean combo = false;
        String shootLight = net.minecraft.util.StatCollector.translateToLocal("scc.orbit.combo.shoot_light");
        String healShield = net.minecraft.util.StatCollector.translateToLocal("scc.orbit.combo.heal_shield");
        for (String line : lines) {
            dot |= line.contains("\u25cf");
            combo |= line.contains(shootLight) || line.contains(healShield);
        }
        assertTrue(dot);
        assertTrue(combo);
        assertTrue(lines.size() >= 9);
    }
}
