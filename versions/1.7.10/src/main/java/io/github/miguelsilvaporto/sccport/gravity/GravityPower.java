/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network power for a Gravity Lift ride,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLift.java (pay) and
 * network/SccPowerGrid.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** All or nothing: a network that cannot pay the whole price keeps everything. */
final class GravityPower {

    private GravityPower() {}

    static boolean canPay(World world, int x, int y, int z, long cost) {
        NetworkView view = view(world, x, y, z);
        return view != null && online(world, view)
            && SkyPower.draw(world, view, cost, true, io.github.miguelsilvaporto.sccport.controller.PowerGroups.OTHER)
                .drawn() >= cost;
    }

    static boolean pay(World world, int x, int y, int z, long cost) {
        if (!canPay(world, x, y, z, cost)) {
            return false;
        }
        NetworkView view = view(world, x, y, z);
        long drawn = SkyPower
            .draw(world, view, cost, false, io.github.miguelsilvaporto.sccport.controller.PowerGroups.OTHER)
            .drawn();
        if (drawn < cost) {
            view.bookDraw(
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.OTHER,
                -SkyPower.give(world, view, drawn));
            return false;
        }
        return true;
    }

    private static NetworkView view(World world, int x, int y, int z) {
        return world == null || !world.blockExists(x, y, z) ? null : NetworkCache.view(world, x, y, z);
    }

    private static boolean online(World world, NetworkView view) {
        boolean controller = false;
        for (NetworkView.Site site : view.sites()) {
            if (!world.blockExists(site.x(), site.y(), site.z())) {
                continue;
            }
            TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
            if (tile instanceof TileEntityCalculatorController) {
                if (((TileEntityCalculatorController) tile).isOnline()) {
                    return true;
                }
                controller = true;
            }
        }
        return !controller && !ControllerHooks.batteries(world, view)
            .isEmpty();
    }
}
