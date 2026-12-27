package io.github.miguelsilvaporto.sccport.crafter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Finds crafters and their running jobs on a network; never loads a chunk. */
public final class CrafterNetwork {

    private CrafterNetwork() {}

    public static List<TileEntityCalculationCrafter> crafters(World world, NetworkView view) {
        if (world == null || view == null) {
            return Collections.emptyList();
        }
        List<TileEntityCalculationCrafter> result = new ArrayList<TileEntityCalculationCrafter>();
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
            if (tile instanceof TileEntityCalculationCrafter) {
                result.add((TileEntityCalculationCrafter) tile);
            }
        }
        return result;
    }

    /** First crafter on the network with a free slot whose block is formed/complete, or null. */
    public static TileEntityCalculationCrafter freeCrafter(World world, NetworkView view) {
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            if (tile.capacity() > 0 && tile.hasFreeSlot()) {
                return tile;
            }
        }
        return null;
    }

    public static List<CrafterJobView> runningJobs(World world, NetworkView view) {
        List<CrafterJobView> result = new ArrayList<CrafterJobView>();
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            result.addAll(tile.views());
        }
        return result;
    }

    public static int totalCapacity(World world, NetworkView view) {
        int sum = 0;
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            sum += Math.max(0, tile.capacity());
        }
        return sum;
    }

    public static int busiestSpeed(World world, NetworkView view) {
        int speed = 0;
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            if (tile.capacity() > 0) {
                int s = Math.max(1, tile.speed());
                speed = speed == 0 ? s : Math.min(speed, s);
            }
        }
        return speed;
    }
}
