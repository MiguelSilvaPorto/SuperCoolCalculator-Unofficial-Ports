package io.github.miguelsilvaporto.sccport.crafter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

/** Finds crafters and their running jobs on a network; never loads a chunk. */
public final class CrafterNetwork {

    private CrafterNetwork() {}

    public static List<TileEntityCalculationCrafter> crafters(NetworkView view) {
        if (view == null) {
            return Collections.emptyList();
        }
        List<TileEntityCalculationCrafter> result = new ArrayList<TileEntityCalculationCrafter>();
        addCrafters(view.world(), view.sites(), result);
        for (NetworkView.Remote remote : view.remote()) {
            addCrafter(remote.world(), remote.site(), result);
        }
        return result;
    }

    public static List<TileEntityCalculationCrafter> crafters(World world, NetworkView view) {
        return crafters(view);
    }

    private static void addCrafters(StorageWorld world, List<NetworkView.Site> sites,
        List<TileEntityCalculationCrafter> result) {
        if (world == null || sites == null) {
            return;
        }
        for (NetworkView.Site site : sites) {
            addCrafter(world, site, result);
        }
    }

    private static void addCrafter(StorageWorld world, NetworkView.Site site,
        List<TileEntityCalculationCrafter> result) {
        if (world == null || site == null || !world.isLoaded(site.x(), site.y(), site.z())) {
            return;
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

    /** First crafter on the network with a free slot whose block is formed/complete, or null. */
    public static TileEntityCalculationCrafter freeCrafter(NetworkView view) {
        for (TileEntityCalculationCrafter tile : crafters(view)) {
            if (tile.capacity() > 0 && tile.hasFreeSlot()) {
                return tile;
            }
        }
        return null;
    }

    public static TileEntityCalculationCrafter freeCrafter(World world, NetworkView view) {
        return freeCrafter(view);
    }

    public static List<CrafterJobView> runningJobs(NetworkView view) {
        List<CrafterJobView> result = new ArrayList<CrafterJobView>();
        for (TileEntityCalculationCrafter tile : crafters(view)) {
            result.addAll(tile.views());
        }
        return result;
    }

    public static List<CrafterJobView> runningJobs(World world, NetworkView view) {
        return runningJobs(view);
    }

    public static int totalCapacity(NetworkView view) {
        int sum = 0;
        for (TileEntityCalculationCrafter tile : crafters(view)) {
            sum += Math.max(0, tile.capacity());
        }
        return sum;
    }

    public static int totalCapacity(World world, NetworkView view) {
        return totalCapacity(view);
    }

    public static int busiestSpeed(NetworkView view) {
        int speed = 0;
        for (TileEntityCalculationCrafter tile : crafters(view)) {
            if (tile.capacity() > 0) {
                int s = Math.max(1, tile.speed());
                speed = speed == 0 ? s : Math.min(speed, s);
            }
        }
        return speed;
    }

    public static int busiestSpeed(World world, NetworkView view) {
        return busiestSpeed(view);
    }
}
