package io.github.miguelsilvaporto.sccport.forge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerEnergy;
import io.github.miguelsilvaporto.sccport.controller.PowerGroups;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Network energy for the Star Forge. Every cable network touching a frame of the forge, or the
 * block under the core, is scanned for controller buffers; drawing uses the controller's
 * {@link ControllerEnergy#spareEnergy(long, boolean)} reserve rule (1 RF = 1 FE).
 */
public final class ForgePower {

    public static final class Draw {

        private final long drawn;
        private final boolean hasController;

        public Draw(long drawn, boolean hasController) {
            this.drawn = Math.max(0L, drawn);
            this.hasController = hasController;
        }

        public long drawn() {
            return drawn;
        }

        public boolean hasController() {
            return hasController;
        }
    }

    private ForgePower() {}

    public static Draw draw(World world, int x, int y, int z, long wanted, boolean simulate) {
        if (world == null) {
            return new Draw(0L, false);
        }
        List<NetworkView> views = new ArrayList<NetworkView>();
        List<ControllerEnergy> controllers = collect(world, x, y, z, views);
        for (NetworkView view : views) {
            if (view.isShed(PowerGroups.FORGE)) {
                return new Draw(0L, !controllers.isEmpty());
            }
        }
        Draw result = drawControllers(controllers, wanted, simulate);
        if (!simulate && !views.isEmpty()) {
            views.get(0)
                .bookDraw(PowerGroups.FORGE, result.drawn());
        }
        return result;
    }

    public static Draw drawControllers(List<ControllerEnergy> controllers, long wanted, boolean simulate) {
        if (controllers == null || controllers.isEmpty()) {
            return new Draw(0L, false);
        }
        if (wanted <= 0L) {
            return new Draw(0L, true);
        }
        long remaining = wanted;
        boolean hasController = false;
        for (ControllerEnergy energy : controllers) {
            if (energy == null) {
                continue;
            }
            hasController = true;
            if (remaining > 0L) {
                long got = energy.spareEnergy(remaining, simulate);
                if (got > 0L) {
                    remaining -= Math.min(remaining, got);
                }
            }
        }
        return new Draw(wanted - remaining, hasController);
    }

    /**
     * Every block position a cable network can touch: directly under the core, and all six
     * neighbors of each of the eight frame positions (the original frame's six link sides).
     * Positions are unique and packed as x, y, z triples.
     */
    public static int[][] scanPositions(int x, int y, int z) {
        Set<Long> seen = new LinkedHashSet<Long>();
        List<int[]> positions = new ArrayList<int[]>();
        addPosition(x, y - 1, z, seen, positions);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int fx = x + dx;
                int fz = z + dz;
                addPosition(fx + 1, y, fz, seen, positions);
                addPosition(fx - 1, y, fz, seen, positions);
                addPosition(fx, y, fz + 1, seen, positions);
                addPosition(fx, y, fz - 1, seen, positions);
                addPosition(fx, y + 1, fz, seen, positions);
                addPosition(fx, y - 1, fz, seen, positions);
            }
        }
        return positions.toArray(new int[positions.size()][]);
    }

    private static void addPosition(int x, int y, int z, Set<Long> seen, List<int[]> out) {
        long key = ((long) x & 0x1FFFFF) << 42 | ((long) z & 0x1FFFFF) << 21 | ((long) y & 0x1FFFFF);
        if (seen.add(key)) {
            out.add(new int[] { x, y, z });
        }
    }

    public static List<ControllerEnergy> collect(World world, int x, int y, int z) {
        return collect(world, x, y, z, new ArrayList<NetworkView>());
    }

    private static List<ControllerEnergy> collect(World world, int x, int y, int z, List<NetworkView> views) {
        if (world == null) {
            return Collections.emptyList();
        }
        Set<TileEntityCalculatorController> seen = Collections
            .newSetFromMap(new IdentityHashMap<TileEntityCalculatorController, Boolean>());
        List<ControllerEnergy> out = new ArrayList<ControllerEnergy>();
        for (int[] position : scanPositions(x, y, z)) {
            scan(world, position[0], position[1], position[2], seen, out, views);
        }
        return out;
    }

    private static void scan(World world, int x, int y, int z, Set<TileEntityCalculatorController> seen,
        List<ControllerEnergy> out, List<NetworkView> views) {
        if (!world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!NetworkBlocks.isNetworkBlock(block)) {
            return;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view == null || views.contains(view)) {
            return;
        }
        views.add(view);
        for (NetworkView.Site site : view.sites()) {
            if (!world.blockExists(site.x(), site.y(), site.z())) {
                continue;
            }
            TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
            if (tile instanceof TileEntityCalculatorController) {
                TileEntityCalculatorController controller = (TileEntityCalculatorController) tile;
                if (seen.add(controller)) {
                    out.add(controller.energy());
                }
            }
        }
    }
}
