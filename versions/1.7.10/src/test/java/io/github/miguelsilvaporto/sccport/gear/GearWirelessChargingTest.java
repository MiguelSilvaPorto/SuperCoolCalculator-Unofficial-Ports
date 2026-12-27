package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class GearWirelessChargingTest {

    private static final class Network implements GearWirelessCharging.EnergyDraw {

        long stored;
        long lastRequested;
        long simulateResult = -1L;
        long actualResult = -1L;
        long givenBack;
        int draws;

        Network(long stored) {
            this.stored = stored;
        }

        @Override
        public long draw(long amount, boolean simulate) {
            lastRequested = amount;
            if (simulate) {
                return simulateResult >= 0L ? Math.min(amount, simulateResult) : Math.min(amount, stored);
            }
            draws++;
            long take = actualResult >= 0L ? actualResult : Math.min(amount, stored);
            stored -= take;
            return take;
        }

        @Override
        public void giveBack(long amount) {
            givenBack += amount;
            stored += amount;
        }
    }

    private static ItemStack gear(Item item, int tier) {
        ItemStack stack = new ItemStack(item, 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, 0);
        return stack;
    }

    @Test
    void eachGearGetsExactlyWirelessPerPassPerPass() {
        ItemStack drill0 = gear(new StellarDrillItem(), 0);
        ItemStack blade5 = gear(new StellarBladeItem(), 5);
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        stacks.add(drill0);
        stacks.add(blade5);
        Network network = new Network(10000000L);
        int charged = GearWirelessCharging.chargePass(stacks, network);
        assertEquals(GearEnergy.wirelessPerPass(drill0) + GearEnergy.wirelessPerPass(blade5), charged);
        assertEquals(StellarGear.CHARGE_RATE[0] * 5 / 4, StellarGear.energy(drill0));
        assertEquals(StellarGear.CHARGE_RATE[5] * 5 / 4, StellarGear.energy(blade5));
        assertEquals(charged, 10000000L - network.stored);
        assertEquals(2, network.draws);
    }

    @Test
    void drawsOnlyWhatIsStoredAndNeverCreatesEnergy() {
        ItemStack drill = gear(new StellarDrillItem(), 2);
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        stacks.add(drill);
        Network network = new Network(137L);
        assertEquals(137, GearWirelessCharging.chargePass(stacks, network));
        assertEquals(137, StellarGear.energy(drill));
        assertEquals(0L, network.stored);

        StellarGear.setEnergy(drill, 0);
        Network empty = new Network(0L);
        assertEquals(0, GearWirelessCharging.chargePass(stacks, empty));
        assertEquals(0, StellarGear.energy(drill));
        assertEquals(0, empty.draws);
    }

    @Test
    void roomClampAndOverdrawGiveBackKeepBothSidesEqual() {
        ItemStack drill = gear(new StellarDrillItem(), 0);
        StellarGear.setEnergy(drill, StellarGear.CAPACITY[0] - 5);
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        stacks.add(drill);
        Network network = new Network(1000L);
        assertEquals(5, GearWirelessCharging.chargePass(stacks, network));
        assertEquals(StellarGear.CAPACITY[0], StellarGear.energy(drill));
        assertEquals(5L, network.lastRequested);
        assertEquals(995L, network.stored);

        ItemStack blade = gear(new StellarBladeItem(), 0);
        StellarGear.setEnergy(blade, 0);
        Network overdraw = new Network(1000L);
        overdraw.simulateResult = 10L;
        overdraw.actualResult = 20L;
        List<ItemStack> one = new ArrayList<ItemStack>();
        one.add(blade);
        assertEquals(10, GearWirelessCharging.chargePass(one, overdraw));
        assertEquals(10, StellarGear.energy(blade));
        assertEquals(10L, overdraw.givenBack);
    }

    @Test
    void skipsFullStackedAndNonGearItemsAndVisitsSixPerPass() {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        ItemStack full = gear(new StellarDrillItem(), 0);
        StellarGear.setEnergy(full, StellarGear.CAPACITY[0]);
        stacks.add(full);
        stacks.add(new ItemStack(new Item(), 2, 0));
        stacks.add(new ItemStack(new StellarDrillItem(), 2, 0));
        stacks.add(new ItemStack(new Item(), 1, 0));
        ItemStack[] gear = new ItemStack[8];
        for (int i = 0; i < gear.length; i++) {
            gear[i] = gear(i % 2 == 0 ? new StellarDrillItem() : new StellarBladeItem(), 0);
            stacks.add(gear[i]);
        }
        Network network = new Network(10000000L);
        int charged = GearWirelessCharging.chargePass(stacks, network);
        int expected = 0;
        for (int i = 0; i < 6; i++) {
            assertTrue(StellarGear.energy(gear[i]) > 0, "gear " + i + " charged");
            expected += StellarGear.energy(gear[i]);
        }
        assertEquals(expected, charged);
        assertEquals(0, StellarGear.energy(gear[6]));
        assertEquals(0, StellarGear.energy(gear[7]));
        assertEquals(0, StellarGear.energy(full) - StellarGear.CAPACITY[0]);
        assertFalse(charged == 0);
    }

    @Test
    void controllerDrawKeepsTheTenPercentReserveAndSpreadsAcrossControllers() {
        io.github.miguelsilvaporto.sccport.controller.ControllerEnergy first = new io.github.miguelsilvaporto.sccport.controller.ControllerEnergy();
        io.github.miguelsilvaporto.sccport.controller.ControllerEnergy second = new io.github.miguelsilvaporto.sccport.controller.ControllerEnergy();
        first.setCapacity(10000);
        first.setStored(4000);
        second.setCapacity(10000);
        second.setStored(4000);
        List<io.github.miguelsilvaporto.sccport.controller.ControllerEnergy> controllers = new ArrayList<io.github.miguelsilvaporto.sccport.controller.ControllerEnergy>();
        controllers.add(first);
        controllers.add(second);
        long simulate = GearNetworkEnergy.drawControllers(controllers, 5000, true);
        assertEquals(5000, simulate);
        assertEquals(4000, first.stored());
        assertEquals(4000, second.stored());
        long drawn = GearNetworkEnergy.drawControllers(controllers, 5000, false);
        assertEquals(5000, drawn);
        assertEquals(1000, first.stored(), "first keeps 10% reserve");
        assertEquals(2000, second.stored(), "second gives the rest down to its reserve");
        assertEquals(0, GearNetworkEnergy.drawControllers(null, 10, false));
        assertFalse(GearNetworkEnergy.drawControllers(controllers, 0, false) != 0);
    }
}
