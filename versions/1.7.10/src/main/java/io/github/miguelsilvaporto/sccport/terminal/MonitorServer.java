/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side sampling and sync of monitor screens adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlockEntity.java and CalculatorMonitorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Ticks storage and calculator monitors: sampling at 20 ticks and visible-only syncing. */
public final class MonitorServer {

    private static final int SYNC_RETRY_TICKS = 5;
    private static final int CALCULATOR_REPORT_EVERY = 5;
    private static final int CALCULATOR_SAMPLE_TICKS = 20;
    private static final Map<String, Boolean> WARNED = new ConcurrentHashMap<String, Boolean>();

    private MonitorServer() {}

    public static void tickStorage(World world, int x, int y, int z, int side, StorageMonitorState state) {
        if (world == null || world.isRemote || state == null) {
            return;
        }
        MonitorWalls.reconcile(world, x, y, z, side);
        try {
            if (state.cooldown > 0) {
                state.cooldown--;
            } else {
                state.cooldown = StorageMonitorState.SAMPLE_TICKS;
                if (state.hasWatch()) {
                    sampleStorage(world, x, y, z, state);
                }
            }
        } catch (Throwable error) {
            warnOnce("stock@" + x + "," + y + "," + z, error);
        }
        flushStorage(world, x, y, z, side, state);
    }

    private static void sampleStorage(World world, int x, int y, int z, StorageMonitorState state) {
        long nextCount = 0L;
        long nextReserved = 0L;
        if (state.fluidMode()) {
            TerminalFluidKey fluid = state.watchedFluid();
            if (fluid == null) {
                return;
            }
            NetworkView view = NetworkCache.view(world, x, y, z);
            if (view != null) {
                view.keepFresh(state);
                if (view.isDiscovering() && !view.readMissing()) {
                    return;
                }
                nextCount = new NetworkFluids(view).list()
                    .getOrDefault(fluid, Long.valueOf(0L))
                    .longValue();
            }
        } else {
            ItemKey key = state.watchedKey();
            if (key == null) {
                return;
            }
            NetworkView view = NetworkCache.view(world, x, y, z);
            if (view != null) {
                view.keepFresh(state);
                if (view.isDiscovering() && !view.readMissing()) {
                    return;
                }
                nextCount = view.count(key);
            }
        }
        boolean first = !state.sampled();
        state.markSampled();
        state.noteDelta(first ? 0L : nextCount - state.count());
        state.setCount(nextCount);
        state.setReserved(nextReserved);
        MonitorSync.note(state);
    }

    private static void flushStorage(World world, int x, int y, int z, int side, StorageMonitorState state) {
        if (!state.syncTracker()
            .isDirty()) {
            state.syncRetry = 0;
            return;
        }
        if (state.syncRetry > 0) {
            state.syncRetry--;
            return;
        }
        boolean sent = MonitorSync
            .flush(world, x, y, z, side, MonitorKind.STORAGE, state.displayTag(), state.syncTracker());
        state.syncRetry = sent ? 0 : SYNC_RETRY_TICKS;
    }

    public static void tickCalculator(World world, int x, int y, int z, int side, CalculatorMonitorState state) {
        if (world == null || world.isRemote || state == null) {
            return;
        }
        MonitorWalls.reconcile(world, x, y, z, side);
        try {
            if (state.cooldown > 0) {
                state.cooldown--;
            } else {
                state.cooldown = CALCULATOR_SAMPLE_TICKS;
                sampleCalculator(world, x, y, z, state);
            }
        } catch (Throwable error) {
            warnOnce("report@" + x + "," + y + "," + z, error);
        }
        flushCalculator(world, x, y, z, side, state);
    }

    private static void sampleCalculator(World world, int x, int y, int z, CalculatorMonitorState state) {
        String next = MonitorCalculator.buildReport(world, x, y, z, state);
        state.sinceReport++;
        boolean changed = !next.equals(state.report());
        boolean write = changed && (state.sinceReport >= CALCULATOR_REPORT_EVERY || state.report()
            .isEmpty());
        if (write) {
            state.setReport(next);
            state.sinceReport = 0;
            MonitorSync.note(state);
        }
    }

    private static void flushCalculator(World world, int x, int y, int z, int side, CalculatorMonitorState state) {
        if (!state.syncTracker()
            .isDirty()) {
            state.syncRetry = 0;
            return;
        }
        if (state.syncRetry > 0) {
            state.syncRetry--;
            return;
        }
        boolean sent = MonitorSync
            .flush(world, x, y, z, side, MonitorKind.CALCULATOR, state.displayTag(), state.syncTracker());
        state.syncRetry = sent ? 0 : SYNC_RETRY_TICKS;
    }

    static void warnOnce(String key, Throwable error) {
        if (key == null || error == null) {
            return;
        }
        if (WARNED.putIfAbsent(key, Boolean.TRUE) == null) {
            SccPort.LOG.warn("Monitor {}: {}", key, error.toString());
        }
    }
}
