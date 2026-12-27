package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import cofh.api.energy.IEnergyReceiver;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.RfEnergyBridge;
import io.github.miguelsilvaporto.sccport.vault.TileEntityEnergyVault;

/**
 * GregTech cables feed any CoFH IEnergyReceiver when RF output is on. The GTNH 2.9.3 pack uses
 * mEUtoRF = 360 (1 EU = 3.6 FE) and RFExplosions = false. This reproduces GT's
 * NodeEnergyReceiver conversion faithfully (without initializing GregTech's API) and checks the
 * SCC receivers: Controller, Energy Storage and Star Quarry.
 */
class GregTechReceivingTest {

    /** Faithful stand-in for GT5U NodeEnergyReceiver's RF delivery. */
    private static final class FakeGtCable {

        final long euToRfPer100;
        final boolean rfExplosions;

        FakeGtCable(long euToRfPer100, boolean rfExplosions) {
            this.euToRfPer100 = euToRfPer100;
            this.rfExplosions = rfExplosions;
        }

        /** Returns the RF GT tries to push for one EU packet (eu * rate / 100 clamped to int). */
        int rfForPacket(long voltage, long amperes) {
            long eu = voltage * amperes;
            long rf = eu * euToRfPer100 / 100L;
            return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, rf));
        }

        int deliver(IEnergyReceiver receiver, ForgeDirection side, long voltage, long amperes) {
            int rf = rfForPacket(voltage, amperes);
            if (rf <= 0) {
                return 0;
            }
            int accepted = receiver.receiveEnergy(side, rf, false);
            if (rfExplosions && accepted < rf) {
                long room = receiver.getMaxEnergyStored(side);
                if (room < (long) rf * 600L) {
                    throw new IllegalStateException("GT would explode a too small RF receiver");
                }
            }
            return accepted;
        }
    }

    public static final class FakeGtApi {

        public static int mEUtoRF = 720;
        public static int mZero = 0;
    }

    @Test
    void gtRateComesFromGregTechConfigAndFallsBackToThePackDefault() {
        assertEquals(360L, GregTechPower.DEFAULT_EU_TO_RF_PER_100);
        assertEquals(720L, GregTechPower.readRateField(FakeGtApi.class, "mEUtoRF", 360L));
        assertEquals(360L, GregTechPower.readRateField(FakeGtApi.class, "missing", 360L));
        assertEquals(360L, GregTechPower.readRateField(FakeGtApi.class, "mZero", 360L));
        assertEquals(360L, GregTechPower.readRateField(null, "mEUtoRF", 360L));
        if (!GregTechPower.available()) {
            GregTechPower.refresh();
            assertEquals(360L, GregTechPower.euToRfPer100());
        }
    }

    @Test
    void controllerEnergyStorageAndQuarryAreRfReceiversOnEverySide() {
        TileEntity[] tiles = { new TileEntityCalculatorController(), new TileEntityStarQuarry(),
            RfEnergyBridge.newTile(StorageTier.BASIC), RfEnergyBridge.newTile(StorageTier.RED_DWARF),
            RfEnergyBridge.newTile(StorageTier.SINGULARITY) };
        for (TileEntity tile : tiles) {
            assertTrue(
                tile instanceof IEnergyReceiver,
                tile.getClass()
                    .getName());
            IEnergyReceiver receiver = (IEnergyReceiver) tile;
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                assertTrue(
                    receiver.canConnectEnergy(side),
                    tile.getClass()
                        .getName() + " side "
                        + side);
            }
            assertTrue(receiver.getMaxEnergyStored(ForgeDirection.UP) > 0);
        }
        // The controller only accepts when it is part of a world; its energy core is covered by
        // ControllerEnergyTest and this receiver shape is the same int path.
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        assertEquals(0, controller.receiveEnergy(ForgeDirection.UP, 100, true));
        assertEquals(controller.getEnergyStored(), controller.getEnergyStored(ForgeDirection.UP));
        assertEquals(controller.getMaxEnergyStored(), controller.getMaxEnergyStored(ForgeDirection.DOWN));
    }

    @Test
    void everyGtVoltageAndAmperageFeedsQuarryAndStorageWithoutLoss() {
        FakeGtCable cable = new FakeGtCable(360L, false);
        long[] voltages = { 8L, 32L, 128L, 512L, 2048L, 8192L, 32768L, 131072L, 524288L, 2097152L, 8388608L, 33554432L,
            134217728L, 536870912L, 2147483647L };
        long[] amperages = { 1L, 2L, 4L, 16L };

        for (long voltage : voltages) {
            for (long amperage : amperages) {
                int attempted = cable.rfForPacket(voltage, amperage);
                assertTrue(attempted > 0, voltage + "V " + amperage + "A");

                TileEntityStarQuarry quarry = new TileEntityStarQuarry();
                IEnergyReceiver quarryReceiver = (IEnergyReceiver) quarry;
                int quarryBefore = quarryReceiver.getEnergyStored(ForgeDirection.UP);
                int quarryAccepted = quarryReceiver.receiveEnergy(ForgeDirection.UP, attempted, true);
                assertEquals(quarryBefore, quarryReceiver.getEnergyStored(ForgeDirection.UP), "simulate keeps stored");
                int quarryReal = cable.deliver(quarryReceiver, ForgeDirection.UP, voltage, amperage);
                assertEquals(quarryAccepted, quarryReal, "quarry accepts what its room allows");
                assertEquals(quarryBefore + quarryReal, quarryReceiver.getEnergyStored(ForgeDirection.UP));

                TileEntityEnergyVault vault = RfEnergyBridge.newTile(StorageTier.RED_DWARF);
                IEnergyReceiver vaultReceiver = (IEnergyReceiver) vault;
                int vaultBefore = vaultReceiver.getEnergyStored(ForgeDirection.NORTH);
                int vaultReal = cable.deliver(vaultReceiver, ForgeDirection.NORTH, voltage, amperage);
                assertTrue(vaultReal <= attempted);
                assertTrue(vaultReal > 0);
                assertEquals(vaultBefore + vaultReal, vaultReceiver.getEnergyStored(ForgeDirection.NORTH));
                assertEquals(vaultReal, vault.storedExact(), "1 RF = 1 FE without conversion loss");
            }
        }

        FakeGtCable pack = new FakeGtCable(360L, true);
        TileEntityEnergyVault small = RfEnergyBridge.newTile(StorageTier.BASIC);
        int received = pack.deliver((IEnergyReceiver) small, ForgeDirection.UP, 32L, 1L);
        assertEquals(115, received, "32 EU * 3.6 = 115.2 -> 115 RF via safeInt");
        assertEquals(115L, small.storedExact());
    }

    @Test
    void singularityEnergyStorageFillsAcrossTheIntBoundaryWithLongArithmetic() {
        TileEntityEnergyVault storage = RfEnergyBridge.newTile(StorageTier.SINGULARITY);
        assertTrue(storage instanceof IEnergyReceiver);
        IEnergyReceiver receiver = (IEnergyReceiver) storage;
        assertTrue(storage.capacityExact() == Long.MAX_VALUE);

        // Three full int-sized transfers for the same side already exceed Integer.MAX_VALUE.
        long total = 0L;
        for (int i = 0; i < 3; i++) {
            int accepted = receiver.receiveEnergy(ForgeDirection.UP, Integer.MAX_VALUE, false);
            assertEquals(Integer.MAX_VALUE, accepted);
            total += accepted;
        }
        assertTrue(total > Integer.MAX_VALUE);
        assertEquals(total, storage.storedExact(), "long store keeps every FE above the int range");
        int intView = receiver.getEnergyStored(ForgeDirection.UP);
        assertTrue(intView > 0 && intView <= Integer.MAX_VALUE, "int getter stays in int range: " + intView);
        assertEquals(1073741823, intView, "original SccEnergyStore int rule above int capacity");

        // GT packets at MAX voltage clamp to safeInt and still fill further without overflow.
        FakeGtCable cable = new FakeGtCable(360L, false);
        int maxPacket = cable.rfForPacket(2147483647L, 16L);
        assertEquals(Integer.MAX_VALUE, maxPacket, "safeInt clamps the RF packet to int range");
        int accepted = cable.deliver(receiver, ForgeDirection.DOWN, 2147483647L, 16L);
        assertEquals(Integer.MAX_VALUE, accepted);
        total += accepted;
        assertEquals(total, storage.storedExact());
        assertTrue(receiver.getEnergyStored(ForgeDirection.DOWN) >= 0, "int getter never wraps negative");

        // Near the top of a long, the remaining room is exact and no power is lost or duplicated.
        long remaining = Long.MAX_VALUE - total;
        long got = storage.giveEnergy(remaining, false);
        assertEquals(remaining, got);
        assertEquals(Long.MAX_VALUE, storage.storedExact());
        assertEquals(0, receiver.receiveEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(Long.MAX_VALUE, storage.storedExact());
    }

    @Test
    void finiteEnergyStorageAndQuarryKeepExactRoomWithoutOverflow() {
        TileEntityEnergyVault basic = RfEnergyBridge.newTile(StorageTier.BASIC);
        IEnergyReceiver receiver = (IEnergyReceiver) basic;
        int capacity = receiver.getMaxEnergyStored(ForgeDirection.UP);
        assertEquals(1_000_000, capacity);
        int first = receiver.receiveEnergy(ForgeDirection.UP, Integer.MAX_VALUE, false);
        assertEquals(capacity, first);
        assertEquals(0, receiver.receiveEnergy(ForgeDirection.DOWN, 1, false));
        assertEquals(capacity, receiver.getEnergyStored(ForgeDirection.UP));
        assertFalse(
            basic.energyStore()
                .unlimited());

        TileEntityStarQuarry quarry = new TileEntityStarQuarry();
        IEnergyReceiver quarryReceiver = (IEnergyReceiver) quarry;
        int quarryMax = quarryReceiver.getMaxEnergyStored(ForgeDirection.UP);
        assertNotNull(quarry);
        assertEquals(quarryMax, quarryReceiver.receiveEnergy(ForgeDirection.UP, Integer.MAX_VALUE, false));
        assertEquals(0, quarryReceiver.receiveEnergy(ForgeDirection.EAST, Integer.MAX_VALUE, false));
        assertEquals(quarryMax, quarryReceiver.getEnergyStored(ForgeDirection.UP));
    }
}
