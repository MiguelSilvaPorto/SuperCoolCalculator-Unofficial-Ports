/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-side dispatch of window actions and observatory requests.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

/** Validates reach and right container before touching a block entity. */
public final class CosmosActions {

    private CosmosActions() {}

    public static void handleAction(EntityPlayerMP player, int x, int y, int z, int action, int arg) {
        if (player == null || player.worldObj == null || !player.worldObj.blockExists(x, y, z)) {
            return;
        }
        if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
            return;
        }
        Object container = player.openContainer;
        if (container instanceof ContainerSkySensor) {
            ContainerSkySensor sensor = (ContainerSkySensor) container;
            if (sensor.x() == x && sensor.y() == y && sensor.z() == z) {
                sensor.handleAction(player, action);
            }
        } else if (container instanceof ContainerChronoDial) {
            ContainerChronoDial chrono = (ContainerChronoDial) container;
            if (chrono.x() == x && chrono.y() == y && chrono.z() == z) {
                chrono.handleAction(player, action);
            }
        } else if (container instanceof ContainerPlanetarium) {
            ContainerPlanetarium planetarium = (ContainerPlanetarium) container;
            if (planetarium.x() == x && planetarium.y() == y && planetarium.z() == z) {
                planetarium.handleAction(player, action);
            }
        }
    }

    public static void handleObservatoryRequest(EntityPlayerMP player, int x, int y, int z, int window) {
        if (player == null || player.worldObj == null || !player.worldObj.blockExists(x, y, z)) {
            return;
        }
        if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 256.0D) {
            return;
        }
        TileEntity tile = player.worldObj.getTileEntity(x, y, z);
        if (tile instanceof TileEntityObservatory) {
            ObservatoryServer.answer(player, (TileEntityObservatory) tile, window);
        }
    }
}
