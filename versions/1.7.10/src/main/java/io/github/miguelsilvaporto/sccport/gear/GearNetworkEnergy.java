package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.ControllerEnergy;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Draws charging power from a ported 1.7.10 network: controller buffers through
 * {@link ControllerEnergy#spareEnergy(long, boolean)} (keeping the original reserve) and then the
 * explicit batteries of {@link ControllerHooks#batteries(World, NetworkView)}. The original
 * also draws from energy storage connectors; that block is still a later task.
 */
public final class GearNetworkEnergy {

    private GearNetworkEnergy() {}

    /** Takes power for one consumer group of the controller's book; a group switched off gets nothing. */
    public static long draw(World world, NetworkView view, long amount, boolean simulate, String group) {
        if (view == null || view.isShed(group)) {
            return 0L;
        }
        long drawn = draw(world, view, amount, simulate);
        if (!simulate) {
            view.bookDraw(group, drawn);
        }
        return drawn;
    }

    public static void giveBack(World world, NetworkView view, long amount, String group) {
        if (world != null && view != null && amount > 0L) {
            view.bookDraw(group, -amount);
            giveBack(world, view, amount);
        }
    }

    private static long draw(World world, NetworkView view, long amount, boolean simulate) {
        if (world == null || view == null || amount <= 0L) {
            return 0L;
        }
        List<ControllerEnergy> controllers = new ArrayList<ControllerEnergy>();
        for (NetworkView.Site site : view.sites()) {
            try {
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityCalculatorController
                    && !containsSame(controllers, ((TileEntityCalculatorController) tile).energy())) {
                    controllers.add(((TileEntityCalculatorController) tile).energy());
                }
            } catch (Throwable ignored) {
                // A foreign block entity never stops charging.
            }
        }
        long drawn = drawControllers(controllers, amount, simulate);
        long remaining = amount - drawn;
        if (remaining > 0L) {
            List<BatteryPool.Entry> entries = ControllerHooks.batteries(world, view);
            if (!entries.isEmpty()) {
                BatteryPool pool = new BatteryPool(entries, ControllerHooks.energyPolicy());
                long took = pool.drawBattery(remaining, simulate);
                if (took > 0L) {
                    drawn += Math.min(remaining, took);
                }
            }
        }
        return Math.min(amount, drawn);
    }

    private static void giveBack(World world, NetworkView view, long amount) {
        if (world == null || view == null || amount <= 0L) {
            return;
        }
        long remaining = amount;
        for (NetworkView.Site site : view.sites()) {
            if (remaining <= 0L) {
                break;
            }
            try {
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityCalculatorController) {
                    remaining -= ((TileEntityCalculatorController) tile).energy()
                        .refill(remaining);
                }
            } catch (Throwable ignored) {
                // Nothing to give back here.
            }
        }
        if (remaining > 0L) {
            List<BatteryPool.Entry> entries = ControllerHooks.batteries(world, view);
            if (!entries.isEmpty()) {
                new BatteryPool(entries, ControllerHooks.energyPolicy()).giveBack(remaining);
            }
        }
    }

    public static long drawControllers(List<ControllerEnergy> controllers, long amount, boolean simulate) {
        if (controllers == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        for (ControllerEnergy controller : controllers) {
            if (remaining <= 0L) {
                break;
            }
            if (controller == null) {
                continue;
            }
            long took = controller.spareEnergy(remaining, simulate);
            if (took > 0L) {
                remaining -= Math.min(remaining, took);
            }
        }
        return amount - remaining;
    }

    private static boolean containsSame(List<ControllerEnergy> list, ControllerEnergy value) {
        for (ControllerEnergy other : list) {
            if (other == value) {
                return true;
            }
        }
        return false;
    }
}
