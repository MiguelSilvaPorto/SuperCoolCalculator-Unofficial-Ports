/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network access for the Stellar Cradle: cable views touching the parts, energy order and
 * item/fluid/autocrafting helpers.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.ControllerEnergy;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructureRequirement;

/** Network reads and moves shared by the live cradle adapter and its helpers. */
public final class CradleNetwork {

    private CradleNetwork() {}

    public static int[][] scanPositions(int x, int y, int z, int size) {
        int normalized = CradleCore.normalizeSize(size);
        Set<Long> seen = new LinkedHashSet<Long>();
        List<int[]> positions = new ArrayList<int[]>();
        addPosition(x, y - 1, z, seen, positions);
        for (StructureRequirement requirement : StructureKind.CRADLE.requirements(normalized)) {
            int px = x + requirement.dx();
            int py = y + requirement.dy();
            int pz = z + requirement.dz();
            addPosition(px + 1, py, pz, seen, positions);
            addPosition(px - 1, py, pz, seen, positions);
            addPosition(px, py, pz + 1, seen, positions);
            addPosition(px, py, pz - 1, seen, positions);
            addPosition(px, py + 1, pz, seen, positions);
            addPosition(px, py - 1, pz, seen, positions);
        }
        return positions.toArray(new int[positions.size()][]);
    }

    private static void addPosition(int x, int y, int z, Set<Long> seen, List<int[]> out) {
        long key = ((long) x & 0x1FFFFFL) << 42 | ((long) z & 0x1FFFFFL) << 21 | ((long) y & 0x1FFFFFL);
        if (seen.add(key)) {
            out.add(new int[] { x, y, z });
        }
    }

    /** Distinct NetworkViews touched by the under-core block and the neighbors of every part. */
    public static List<NetworkView> collectViews(World world, int x, int y, int z, int size) {
        if (world == null) {
            return Collections.emptyList();
        }
        List<NetworkView> views = new ArrayList<NetworkView>();
        Set<NetworkView> seen = Collections.newSetFromMap(new IdentityHashMap<NetworkView, Boolean>());
        for (int[] position : scanPositions(x, y, z, size)) {
            int px = position[0];
            int py = position[1];
            int pz = position[2];
            if (!world.blockExists(px, py, pz)) {
                continue;
            }
            Block block = world.getBlock(px, py, pz);
            if (!NetworkBlocks.isNetworkBlock(block)) {
                continue;
            }
            NetworkView view = NetworkCache.view(world, px, py, pz);
            if (view != null && seen.add(view)) {
                views.add(view);
            }
        }
        return views;
    }

    public static boolean online(World world, List<NetworkView> views) {
        if (world == null || views == null || views.isEmpty()) {
            return false;
        }
        ControllerConfig config = ControllerConfig.get();
        boolean power = config.power();
        boolean anyController = false;
        for (NetworkView view : views) {
            if (view == null) {
                continue;
            }
            for (ControllerEnergy energy : SkyPower.collectControllers(world, view)) {
                anyController = true;
                if (!power) {
                    return true;
                }
                if (energy != null && energy.isOnline()) {
                    return true;
                }
            }
        }
        return !power && !anyController && !config.requireController();
    }

    public static boolean hasSource(World world, List<NetworkView> views) {
        if (world == null || views == null) {
            return false;
        }
        for (NetworkView view : views) {
            if (!SkyPower.collectControllers(world, view)
                .isEmpty()) {
                return true;
            }
            if (!ControllerHooks.batteries(world, view)
                .isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static long draw(World world, List<NetworkView> views, long wanted, boolean simulate) {
        if (world == null || views == null || views.isEmpty() || wanted <= 0L) {
            return 0L;
        }
        long remaining = wanted;
        long drawn = 0L;
        for (NetworkView view : views) {
            if (remaining <= 0L) {
                break;
            }
            SkyPower.Draw result = SkyPower.draw(
                world,
                view,
                remaining,
                simulate,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.OTHER);
            long got = Math.max(0L, result.drawn());
            if (got > remaining) {
                got = remaining;
            }
            drawn += got;
            remaining -= got;
        }
        return drawn;
    }

    /** Storage batteries first, then controller buffers, like NetworkView.giveEnergy. */
    public static long give(World world, List<NetworkView> views, long amount) {
        if (world == null || views == null || views.isEmpty() || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long accepted = 0L;
        EnergyPolicy policy = ControllerHooks.energyPolicy();
        Set<Object> seenBatteries = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        Set<Object> seenControllers = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (NetworkView view : views) {
            if (remaining <= 0L) {
                break;
            }
            long before = accepted;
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
                if (!seenBatteries.add(endpoint)) {
                    continue;
                }
                long got = endpoint.insert(remaining, false);
                if (got > 0L) {
                    got = Math.min(got, remaining);
                    remaining -= got;
                    accepted += got;
                }
            }
            for (ControllerEnergy energy : SkyPower.collectControllers(world, view)) {
                if (remaining <= 0L) {
                    break;
                }
                if (energy == null || !seenControllers.add(energy)) {
                    continue;
                }
                int take = (int) Math.min(Integer.MAX_VALUE, remaining);
                int got = energy.receiveEnergy(take, false);
                if (got > 0) {
                    remaining -= Math.min(remaining, got);
                    accepted += got;
                }
            }
            if (view != null) {
                view.bookFed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.SRC_CRADLE, accepted - before);
            }
        }
        return accepted;
    }

    public static long stored(World world, List<NetworkView> views) {
        if (world == null || views == null || views.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (NetworkView view : views) {
            for (BatteryPool.Entry entry : ControllerHooks.batteries(world, view)) {
                if (entry != null && entry.endpoint() != null && seen.add(entry.endpoint())) {
                    total += Math.max(
                        0L,
                        entry.endpoint()
                            .stored());
                }
            }
            for (ControllerEnergy energy : SkyPower.collectControllers(world, view)) {
                if (energy != null && seen.add(energy)) {
                    total += Math.max(0L, energy.stored());
                }
            }
        }
        return total;
    }

    public static long networkKey(World world, List<NetworkView> views) {
        if (world == null || views == null) {
            return 0L;
        }
        for (NetworkView view : views) {
            TileEntityCalculatorController lead = ControllerRules.lead(world, view);
            if (lead != null) {
                long packed = ((long) lead.xCoord & 0x3FFFFFFL) << 38 | ((long) lead.zCoord & 0x3FFFFFFL) << 12
                    | ((long) lead.yCoord & 0xFFFL);
                int dimension = world.provider == null ? 0 : world.provider.dimensionId;
                long key = packed * 31L + dimension;
                return key == 0L ? 1L : key;
            }
        }
        return 0L;
    }

    public static boolean orderBusy(World world, List<NetworkView> views, net.minecraft.item.Item item) {
        if (world == null || views == null || views.isEmpty() || item == null) {
            return false;
        }
        net.minecraft.item.ItemStack prototype = new net.minecraft.item.ItemStack(item, 1, 0);
        for (NetworkView view : views) {
            TileEntityCalculatorController lead = ControllerRules.lead(world, view);
            io.github.miguelsilvaporto.sccport.controller.Autocrafting auto = ControllerHooks
                .autocrafting(world, view, lead);
            if (auto == null) {
                continue;
            }
            io.github.miguelsilvaporto.sccport.storage.ItemKey key = io.github.miguelsilvaporto.sccport.storage.ItemKey
                .of(prototype);
            io.github.miguelsilvaporto.sccport.controller.Autocrafting.OrderState state = auto.state(key);
            if (state == io.github.miguelsilvaporto.sccport.controller.Autocrafting.OrderState.QUEUED
                || state == io.github.miguelsilvaporto.sccport.controller.Autocrafting.OrderState.RUNNING) {
                return true;
            }
        }
        return false;
    }

    public static boolean order(World world, List<NetworkView> views, net.minecraft.item.Item item, int amount) {
        if (world == null || views == null || views.isEmpty() || item == null || amount <= 0) {
            return false;
        }
        net.minecraft.item.ItemStack prototype = new net.minecraft.item.ItemStack(item, 1, 0);
        io.github.miguelsilvaporto.sccport.storage.ItemKey key = io.github.miguelsilvaporto.sccport.storage.ItemKey
            .of(prototype);
        for (NetworkView view : views) {
            TileEntityCalculatorController lead = ControllerRules.lead(world, view);
            io.github.miguelsilvaporto.sccport.controller.Autocrafting auto = ControllerHooks
                .autocrafting(world, view, lead);
            if (auto != null && auto.hasPlanner() && auto.order(key, amount)) {
                return true;
            }
        }
        return false;
    }

    /** Extracts up to {@code max} of one item from the given views, using each view's item index. */
    public static ItemStack extractItems(List<NetworkView> views, Item item, int max, Object owner) {
        if (views == null || item == null || max <= 0) {
            return null;
        }
        for (NetworkView view : views) {
            if (view == null) {
                continue;
            }
            if (owner != null) {
                view.keepFresh(owner);
            }
            ItemStack got = view.extractItem(item, max, false);
            if (got != null && got.stackSize > 0) {
                return got;
            }
        }
        return null;
    }

    /** Total stock of one item (every damage/NBT variant) in the given views, using each item index. */
    public static long countItems(List<NetworkView> views, Item item, Object owner) {
        if (views == null || item == null) {
            return 0L;
        }
        long total = 0L;
        for (NetworkView view : views) {
            if (view == null) {
                continue;
            }
            if (owner != null) {
                view.keepFresh(owner);
            }
            total += view.countItem(item);
        }
        return total;
    }

    /** Inserts a stack through the given views in order; returns the remainder or null. */
    public static ItemStack insertItems(List<NetworkView> views, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        if (views == null || views.isEmpty()) {
            return stack.copy();
        }
        ItemStack remaining = stack.copy();
        for (NetworkView view : views) {
            if (remaining == null || remaining.stackSize <= 0) {
                return null;
            }
            if (view == null) {
                continue;
            }
            ItemStack result = view.insert(remaining, false);
            if (result == null || result.stackSize <= 0) {
                return null;
            }
            remaining = result;
        }
        return remaining;
    }

    public static long pushOut(World world, int x, int y, int z, long amount) {
        if (world == null || amount <= 0L) {
            return 0L;
        }
        long pushed = 0L;
        for (net.minecraftforge.common.util.ForgeDirection direction : net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) {
            if (amount - pushed <= 0L) {
                break;
            }
            int nx = x + direction.offsetX;
            int ny = y + direction.offsetY;
            int nz = z + direction.offsetZ;
            if (!world.blockExists(nx, ny, nz)) {
                continue;
            }
            Block block = world.getBlock(nx, ny, nz);
            if (block == null || NetworkBlocks.isNetworkBlock(block)) {
                continue;
            }
            TileEntity tile = world.getTileEntity(nx, ny, nz);
            if (tile == null) {
                continue;
            }
            try {
                io.github.miguelsilvaporto.sccport.processing.RfEnergyEndpoint endpoint = io.github.miguelsilvaporto.sccport.processing.RfEnergyEndpoint
                    .wrap(
                        tile,
                        direction.getOpposite(),
                        "stellar_cradle",
                        io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint.Kind.MACHINE);
                if (endpoint == null) {
                    continue;
                }
                long got = endpoint.insert(Math.min(Integer.MAX_VALUE, amount - pushed), false);
                if (got > 0L) {
                    pushed += Math.min(got, amount - pushed);
                }
            } catch (Throwable ignored) {
                // A foreign energy block that throws is simply skipped.
            }
        }
        return pushed;
    }
}
