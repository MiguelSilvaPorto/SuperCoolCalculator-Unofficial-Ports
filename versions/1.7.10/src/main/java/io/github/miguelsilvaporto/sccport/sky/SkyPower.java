/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network power rules follow Super Cool Calculator 1.7.3 SccPowerGrid/NetworkView:
 * energy storages first, then controller spare energy (10 % reserve).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.ControllerEnergy;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Energy of the Sky Harvester and Star Quarry. Draw order is the original one: network energy
 * storages (battery endpoints) first, then controller buffers through {@link ControllerEnergy#spareEnergy}
 * which keeps the 10 % reserve. Photon output goes to controllers first, then to the storages.
 */
public final class SkyPower {

    public static final class Draw {

        private final long drawn;
        private final boolean hasController;
        private final boolean hasBattery;

        public Draw(long drawn, boolean hasController, boolean hasBattery) {
            this.drawn = Math.max(0L, drawn);
            this.hasController = hasController;
            this.hasBattery = hasBattery;
        }

        public long drawn() {
            return drawn;
        }

        public boolean hasController() {
            return hasController;
        }

        public boolean hasBattery() {
            return hasBattery;
        }

        public boolean hasSource() {
            return hasController || hasBattery;
        }
    }

    private SkyPower() {}

    /** Draws from the network at a position; used by the tile entities and the photon counter. */
    public static Draw draw(World world, int x, int y, int z, long wanted, boolean simulate) {
        if (world == null || wanted <= 0L) {
            return new Draw(0L, false, false);
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        return draw(world, view, wanted, simulate);
    }

    /** A group switched off in a shortage gets nothing; what the others take is written in the controller's book. */
    public static Draw draw(World world, int x, int y, int z, long wanted, boolean simulate, String group) {
        if (world == null || wanted <= 0L) {
            return new Draw(0L, false, false);
        }
        return draw(world, NetworkCache.view(world, x, y, z), wanted, simulate, group);
    }

    public static Draw draw(World world, NetworkView view, long wanted, boolean simulate, String group) {
        boolean shed = view != null && view.isShed(group);
        Draw result = draw(world, view, shed ? 0L : wanted, simulate);
        if (view != null && !simulate) {
            view.bookDraw(group, result.drawn());
        }
        return result;
    }

    /** Power a group took and did not need. */
    public static long giveBack(World world, int x, int y, int z, long amount, String group) {
        if (world == null || amount <= 0L) {
            return 0L;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        long accepted = give(world, view, amount);
        if (view != null) {
            view.bookDraw(group, -accepted);
        }
        return accepted;
    }

    public static long feed(World world, int x, int y, int z, long amount, String source) {
        if (world == null || amount <= 0L) {
            return 0L;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        long accepted = give(world, view, amount);
        if (view != null) {
            view.bookFed(source, accepted);
        }
        return accepted;
    }

    public static Draw draw(World world, NetworkView view, long wanted, boolean simulate) {
        if (world == null || view == null) {
            return new Draw(0L, false, false);
        }
        List<BatteryPool.Entry> entries = ControllerHooks.batteries(world, view);
        boolean hasBattery = !entries.isEmpty();
        long remaining = Math.max(0L, wanted);
        long drawn = 0L;
        if (remaining > 0L && hasBattery) {
            EnergyPolicy policy = new EnergyPolicy();
            for (BatteryPool.Entry entry : entries) {
                if (remaining <= 0L) {
                    break;
                }
                if (entry == null || entry.endpoint() == null) {
                    continue;
                }
                if (!policy.isBattery(entry.endpoint(), entry.blockKey(), entry.typeKey())) {
                    continue;
                }
                long took = entry.endpoint()
                    .extract(remaining, simulate);
                if (took > 0L) {
                    took = Math.min(took, remaining);
                    drawn += took;
                    remaining -= took;
                }
            }
        }
        List<ControllerEnergy> controllers = collectControllers(world, view);
        boolean hasController = !controllers.isEmpty();
        if (remaining > 0L) {
            drawn += drawControllersInto(controllers, remaining, simulate);
        }
        return new Draw(drawn, hasController, hasBattery);
    }

    public static long drawControllersLong(List<ControllerEnergy> controllers, long wanted, boolean simulate) {
        return drawControllersInto(controllers, wanted, simulate);
    }

    private static long drawControllersInto(List<ControllerEnergy> controllers, long wanted, boolean simulate) {
        if (controllers == null || controllers.isEmpty() || wanted <= 0L) {
            return 0L;
        }
        long remaining = wanted;
        for (ControllerEnergy energy : controllers) {
            if (remaining <= 0L) {
                break;
            }
            if (energy == null) {
                continue;
            }
            long got = energy.spareEnergy(remaining, simulate);
            if (got > 0L) {
                remaining -= Math.min(remaining, got);
            }
        }
        return wanted - remaining;
    }

    /** All controllers connected to the view, in site order, without duplicates. */
    public static List<ControllerEnergy> collectControllers(World world, NetworkView view) {
        if (world == null || view == null) {
            return Collections.emptyList();
        }
        Set<TileEntityCalculatorController> seen = Collections
            .newSetFromMap(new IdentityHashMap<TileEntityCalculatorController, Boolean>());
        List<ControllerEnergy> result = new ArrayList<ControllerEnergy>();
        for (NetworkView.Site site : view.sites()) {
            if (!world.blockExists(site.x(), site.y(), site.z())) {
                continue;
            }
            TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
            if (tile instanceof TileEntityCalculatorController) {
                TileEntityCalculatorController controller = (TileEntityCalculatorController) tile;
                if (seen.add(controller)) {
                    result.add(controller.energy());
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
            if (tile instanceof TileEntityCalculatorController && seen.add((TileEntityCalculatorController) tile)) {
                result.add(((TileEntityCalculatorController) tile).energy());
            }
        }
        return result;
    }

    /**
     * Feeds power into the network: controllers first (the original photon mode), then the
     * network energy storages. Returns the accepted FE.
     */
    public static long give(World world, int x, int y, int z, long amount) {
        if (world == null || amount <= 0L) {
            return 0L;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        return give(world, view, amount);
    }

    public static long give(World world, NetworkView view, long amount) {
        if (world == null || view == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long accepted = 0L;
        for (ControllerEnergy energy : collectControllers(world, view)) {
            if (remaining <= 0L) {
                break;
            }
            if (energy == null) {
                continue;
            }
            int take = (int) Math.min(Integer.MAX_VALUE, remaining);
            int got = energy.receiveEnergy(take, false);
            if (got > 0) {
                remaining -= Math.min(remaining, got);
                accepted += got;
            }
        }
        if (remaining > 0L) {
            EnergyPolicy policy = new EnergyPolicy();
            for (BatteryPool.Entry entry : ControllerHooks.batteries(world, view)) {
                if (remaining <= 0L) {
                    break;
                }
                if (entry == null || entry.endpoint() == null) {
                    continue;
                }
                EnergyEndpoint endpoint = entry.endpoint();
                if (endpoint.kind() != EnergyEndpoint.Kind.BATTERY
                    || !policy.isBattery(endpoint, entry.blockKey(), entry.typeKey())) {
                    continue;
                }
                long got = endpoint.insert(remaining, false);
                if (got > 0L) {
                    got = Math.min(got, remaining);
                    remaining -= got;
                    accepted += got;
                }
            }
        }
        return accepted;
    }

    public static boolean hasSource(World world, int x, int y, int z) {
        if (world == null) {
            return false;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view == null) {
            return false;
        }
        if (!collectControllers(world, view).isEmpty()) {
            return true;
        }
        return !ControllerHooks.batteries(world, view)
            .isEmpty();
    }

    public static long available(World world, int x, int y, int z) {
        if (world == null) {
            return 0L;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view == null) {
            return 0L;
        }
        long capacity = 0L;
        for (ControllerEnergy energy : collectControllers(world, view)) {
            if (energy != null) {
                capacity += Math.max(0L, energy.spareEnergy(1_000_000_000L, true));
            }
        }
        for (BatteryPool.Entry entry : ControllerHooks.batteries(world, view)) {
            if (entry != null && entry.endpoint() != null) {
                capacity += Math.max(
                    0L,
                    entry.endpoint()
                        .stored());
            }
        }
        return capacity;
    }
}
