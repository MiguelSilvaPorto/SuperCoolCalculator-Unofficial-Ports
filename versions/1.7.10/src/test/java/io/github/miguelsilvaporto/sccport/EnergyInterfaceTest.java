package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import cofh.api.energy.IEnergyReceiver;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.RfEnergyBridge;

/** Having the methods is not enough: other mods ask for the interface. */
class EnergyInterfaceTest {

    @Test
    void blocksThatTakeEnergyDeclareIt() {
        TileEntity[] tiles = { new TileEntityCalculatorController(), new TileEntityTransferCalculator(),
            new TileEntityStarQuarry(), RfEnergyBridge.newTile(StorageTier.values()[0]) };
        for (TileEntity tile : tiles) {
            assertTrue(
                tile instanceof IEnergyReceiver,
                tile.getClass()
                    .getName());
        }
        assertTrue(((IEnergyReceiver) tiles[0]).canConnectEnergy(ForgeDirection.UP));
    }

    @Test
    void quarryTakesOnlyWhatFits() {
        IEnergyReceiver quarry = new TileEntityStarQuarry();
        int room = quarry.getMaxEnergyStored(ForgeDirection.UP);
        assertTrue(room > 100);
        assertEquals(100, quarry.receiveEnergy(ForgeDirection.UP, 100, true));
        assertEquals(0, quarry.getEnergyStored(ForgeDirection.UP));
        assertEquals(100, quarry.receiveEnergy(ForgeDirection.UP, 100, false));
        assertEquals(room - 100, quarry.receiveEnergy(ForgeDirection.UP, Integer.MAX_VALUE, false));
        assertEquals(0, quarry.receiveEnergy(ForgeDirection.UP, 5, false));
        assertEquals(0, quarry.receiveEnergy(ForgeDirection.UP, -5, false));
    }
}
