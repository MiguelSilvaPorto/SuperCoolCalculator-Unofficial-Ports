/*
 * Power check of the Calculation Crafters, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/SccPowerGrid.java (group "crafters" and powered()) and
 * SccServerConfig power settings; see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Whether the network's crafters may work right now (bill paid, controller online). */
public final class CrafterPower {

    private CrafterPower() {}

    public static boolean powered(World world, NetworkView view) {
        return powered(world, view, io.github.miguelsilvaporto.sccport.controller.PowerGroups.CRAFTERS);
    }

    public static boolean powered(World world, NetworkView view, String group) {
        ControllerConfig config = ControllerConfig.get();
        if (view != null && group != null && view.isShed(group)) {
            return false;
        }
        if (!config.power()) {
            return true;
        }
        if (world == null || view == null) {
            return false;
        }
        boolean controller = false;
        for (NetworkView.Site site : view.sites()) {
            if (!world.blockExists(site.x(), site.y(), site.z())) {
                continue;
            }
            TileEntity tile;
            try {
                tile = world.getTileEntity(site.x(), site.y(), site.z());
            } catch (Throwable ignored) {
                tile = null;
            }
            if (tile instanceof TileEntityCalculatorController) {
                controller = true;
                if (((TileEntityCalculatorController) tile).isOnline()) {
                    return true;
                }
            }
        }
        for (NetworkView.Remote far : view.remote()) {
            TileEntity tile = far.world()
                .getTileEntity(
                    far.site()
                        .x(),
                    far.site()
                        .y(),
                    far.site()
                        .z());
            if (tile instanceof TileEntityCalculatorController) {
                controller = true;
                if (((TileEntityCalculatorController) tile).isOnline()) {
                    return true;
                }
            }
        }
        return !controller && !config.requireController();
    }
}
