package io.github.miguelsilvaporto.sccport.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One fluid storage reached from one side. Real operations are measured from snapshots taken
 * before and after the foreign call, never from the handler's return value; simulation uses only
 * the snapshot and canFill/canDrain so a handler whose own simulation lies or mutates cannot
 * change or misreport the result.
 */
public final class FluidNode {

    private static final int MAX_RESTORED_KEYS = 8;

    private final FluidSide side;
    private final Object identity;
    private FluidKey lockedFluid;
    /** What endless tanks of other mods show. */
    private static final long ENDLESS = Integer.MAX_VALUE;

    public FluidNode(FluidSide side) {
        this(side, side == null ? null : side.identity());
    }

    public FluidNode(FluidSide side, Object identity) {
        if (side == null) {
            throw new IllegalArgumentException("fluid side is missing");
        }
        this.side = side;
        Object resolved = identity == null ? side.identity() : identity;
        this.identity = resolved == null ? side : resolved;
    }

    public Object getIdentity() {
        return identity;
    }

    public FluidKey getLockedFluid() {
        return lockedFluid;
    }

    public void lockTo(FluidKey fluid) {
        this.lockedFluid = fluid;
    }

    public void clearLock() {
        this.lockedFluid = null;
    }

    /** Locks to the first non-empty fluid in snapshot order and returns it, or null. */
    public FluidKey lockToCurrent() {
        List<TankState> states = snapshotTanks();
        if (states == null) {
            return null;
        }
        for (TankState state : states) {
            if (state != null && state.getFluid() != null && state.getAmount() > 0L) {
                lockedFluid = state.getFluid();
                return lockedFluid;
            }
        }
        return null;
    }

    FluidSide getSide() {
        return side;
    }

    boolean allows(FluidKey fluid) {
        return fluid != null && (lockedFluid == null || lockedFluid.equals(fluid));
    }

    /** Sanitised snapshot of the tanks; null when the foreign call failed. */
    List<TankState> snapshotTanks() {
        List<TankState> raw;
        try {
            raw = side.tanks();
        } catch (RuntimeException e) {
            fail(e);
            return null;
        } catch (LinkageError e) {
            fail(e);
            return null;
        }
        if (raw == null) {
            return Collections.emptyList();
        }
        int count = Math.min(raw.size(), FluidSide.MAX_TANKS);
        List<TankState> result = new ArrayList<TankState>(count);
        for (int i = 0; i < count; i++) {
            TankState state = raw.get(i);
            if (state == null) {
                continue;
            }
            FluidKey key = state.getFluid();
            long amount = state.getAmount();
            long capacity = state.getCapacity();
            if (amount < 0L) {
                amount = 0L;
            }
            if (capacity < 0L) {
                capacity = 0L;
            }
            if (key == null || amount <= 0L) {
                amount = 0L;
            }
            result.add(new TankState(key, amount, capacity));
        }
        return result;
    }

    /**
     * What can be taken out. Some machines also show fluids that only go in; those are left out. Never asks by a
     * simulated drain, because some tanks lose fluid even then.
     */
    public Map<FluidKey, Long> list() {
        Map<FluidKey, Long> totals = new LinkedHashMap<FluidKey, Long>();
        List<TankState> states = snapshotTanks();
        if (states == null) {
            return totals;
        }
        for (TankState state : states) {
            FluidKey key = state.getFluid();
            if (key == null || state.getAmount() <= 0L || !allows(key)) {
                continue;
            }
            Long current = totals.get(key);
            if (current == null && !canDrain(key)) {
                continue;
            }
            totals.put(key, Long.valueOf(saturatedAdd(current == null ? 0L : current.longValue(), state.getAmount())));
        }
        return totals;
    }

    public long count(FluidKey fluid) {
        if (!allows(fluid) || !canDrain(fluid)) {
            return 0L;
        }
        List<TankState> states = snapshotTanks();
        if (states == null) {
            return 0L;
        }
        long total = 0L;
        for (TankState state : states) {
            if (state.getFluid() != null && state.getAmount() > 0L
                && state.getFluid()
                    .equals(fluid)) {
                total = saturatedAdd(total, state.getAmount());
            }
        }
        return total;
    }

    public long fill(FluidKey fluid, long amount, boolean simulate) {
        if (!allows(fluid) || amount <= 0L) {
            return 0L;
        }
        if (simulate) {
            if (!canFill(fluid)) {
                return 0L;
            }
            List<TankState> states = snapshotTanks();
            if (states == null) {
                return 0L;
            }
            return Math.min(amount, spaceOf(states, fluid));
        }
        List<TankState> before = snapshotTanks();
        if (before == null || !canFill(fluid)) {
            return 0L;
        }
        long want = Math.min(amount, spaceOf(before, fluid));
        if (want <= 0L) {
            return 0L;
        }
        long beforeAmount = amountOf(before, fluid);
        boolean threw = false;
        try {
            side.fill(fluid, want, false);
        } catch (RuntimeException e) {
            threw = true;
            fail(e);
        } catch (LinkageError e) {
            threw = true;
            fail(e);
        }
        List<TankState> after = snapshotTanks();
        if (after == null) {
            return 0L;
        }
        if (hasOtherChanges(before, after, fluid)) {
            restoreOtherChanges(before, after, fluid);
            List<TankState> restored = snapshotTanks();
            if (restored != null) {
                after = restored;
            }
        }
        long gained = amountOf(after, fluid) - beforeAmount;
        if (gained < 0L) {
            addDirect(fluid, -gained);
            if (!threw) {
                fail(new IllegalStateException("fill removed fluid from the tank"));
            }
            return 0L;
        }
        if (gained > want) {
            long removed = removeDirect(fluid, gained - want);
            gained -= removed;
            if (gained > want) {
                fail(new IllegalStateException("fill created more fluid than requested"));
                gained = want;
            }
        }
        return Math.max(0L, Math.min(gained, want));
    }

    public long drain(FluidKey fluid, long amount, boolean simulate) {
        if (!allows(fluid) || amount <= 0L) {
            return 0L;
        }
        if (simulate) {
            if (!canDrain(fluid)) {
                return 0L;
            }
            List<TankState> states = snapshotTanks();
            if (states == null) {
                return 0L;
            }
            return Math.min(amount, amountOf(states, fluid));
        }
        List<TankState> before = snapshotTanks();
        if (before == null || !canDrain(fluid)) {
            return 0L;
        }
        long want = Math.min(amount, amountOf(before, fluid));
        if (want <= 0L) {
            return 0L;
        }
        long beforeAmount = amountOf(before, fluid);
        long claimed = 0L;
        boolean threw = false;
        try {
            claimed = side.drain(fluid, want, false);
        } catch (RuntimeException e) {
            threw = true;
            fail(e);
        } catch (LinkageError e) {
            threw = true;
            fail(e);
        }
        List<TankState> after = snapshotTanks();
        if (after == null) {
            return 0L;
        }
        if (hasOtherChanges(before, after, fluid)) {
            restoreOtherChanges(before, after, fluid);
            List<TankState> restored = snapshotTanks();
            if (restored != null) {
                after = restored;
            }
        }
        long removed = beforeAmount - amountOf(after, fluid);
        if (removed == 0L && beforeAmount == ENDLESS) {
            // an endless tank never sinks, so its own answer is all there is
            return Math.max(0L, Math.min(claimed, want));
        }
        if (removed < 0L) {
            removeDirect(fluid, -removed);
            if (!threw) {
                fail(new IllegalStateException("drain added fluid to the tank"));
            }
            return 0L;
        }
        if (removed > want) {
            long restored = addDirect(fluid, removed - want);
            removed -= restored;
            if (removed > want) {
                fail(new IllegalStateException("drain removed more fluid than requested"));
                removed = want;
            }
        }
        return Math.max(0L, Math.min(removed, want));
    }

    private boolean canFill(FluidKey fluid) {
        try {
            return side.canFill(fluid);
        } catch (RuntimeException e) {
            fail(e);
            return false;
        } catch (LinkageError e) {
            fail(e);
            return false;
        }
    }

    private boolean canDrain(FluidKey fluid) {
        try {
            return side.canDrain(fluid);
        } catch (RuntimeException e) {
            fail(e);
            return false;
        } catch (LinkageError e) {
            fail(e);
            return false;
        }
    }

    private long addDirect(FluidKey fluid, long amount) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        List<TankState> before = snapshotTanks();
        if (before == null) {
            return 0L;
        }
        long beforeAmount = amountOf(before, fluid);
        try {
            side.fill(fluid, amount, false);
        } catch (RuntimeException e) {
            fail(e);
        } catch (LinkageError e) {
            fail(e);
        }
        List<TankState> after = snapshotTanks();
        if (after == null) {
            return 0L;
        }
        long gained = amountOf(after, fluid) - beforeAmount;
        return Math.max(0L, Math.min(gained, amount));
    }

    private long removeDirect(FluidKey fluid, long amount) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        List<TankState> before = snapshotTanks();
        if (before == null) {
            return 0L;
        }
        long beforeAmount = amountOf(before, fluid);
        try {
            side.drain(fluid, amount, false);
        } catch (RuntimeException e) {
            fail(e);
        } catch (LinkageError e) {
            fail(e);
        }
        List<TankState> after = snapshotTanks();
        if (after == null) {
            return 0L;
        }
        long removed = beforeAmount - amountOf(after, fluid);
        return Math.max(0L, Math.min(removed, amount));
    }

    private boolean hasOtherChanges(List<TankState> before, List<TankState> after, FluidKey target) {
        Map<FluidKey, Long> first = totals(before);
        Map<FluidKey, Long> second = totals(after);
        if (target != null) {
            first.remove(target);
            second.remove(target);
        }
        return !first.equals(second);
    }

    private void restoreOtherChanges(List<TankState> before, List<TankState> after, FluidKey target) {
        Map<FluidKey, Long> first = totals(before);
        Map<FluidKey, Long> second = totals(after);
        if (target != null) {
            first.remove(target);
            second.remove(target);
        }
        int restored = 0;
        for (Map.Entry<FluidKey, Long> entry : first.entrySet()) {
            FluidKey key = entry.getKey();
            long want = entry.getValue()
                .longValue();
            long have = second.containsKey(key) ? second.get(key)
                .longValue() : 0L;
            long delta = have - want;
            if (delta == 0L) {
                continue;
            }
            if (restored >= MAX_RESTORED_KEYS) {
                fail(new IllegalStateException("too many unexpected fluid changes to restore"));
                return;
            }
            restored++;
            if (delta > 0L) {
                removeDirect(key, delta);
            } else {
                addDirect(key, -delta);
            }
        }
        for (Map.Entry<FluidKey, Long> entry : second.entrySet()) {
            if (first.containsKey(entry.getKey())) {
                continue;
            }
            long delta = entry.getValue()
                .longValue();
            if (delta <= 0L) {
                continue;
            }
            if (restored >= MAX_RESTORED_KEYS) {
                fail(new IllegalStateException("too many unexpected fluid changes to restore"));
                return;
            }
            restored++;
            removeDirect(entry.getKey(), delta);
        }
    }

    private void fail(Throwable error) {
        String type;
        try {
            type = side.typeName();
        } catch (RuntimeException e) {
            type = side.getClass()
                .getName();
        } catch (LinkageError e) {
            type = side.getClass()
                .getName();
        }
        FluidFailures.logOnce(type, error);
    }

    private static long amountOf(List<TankState> states, FluidKey fluid) {
        if (fluid == null) {
            return 0L;
        }
        long total = 0L;
        for (TankState state : states) {
            if (state.getFluid() != null && state.getAmount() > 0L
                && state.getFluid()
                    .equals(fluid)) {
                total = saturatedAdd(total, state.getAmount());
            }
        }
        return total;
    }

    private static long spaceOf(List<TankState> states, FluidKey fluid) {
        if (fluid == null) {
            return 0L;
        }
        long total = 0L;
        for (TankState state : states) {
            FluidKey key = state.getFluid();
            if (key != null && !key.equals(fluid)) {
                continue;
            }
            long space = state.getCapacity() - state.getAmount();
            if (space > 0L) {
                total = saturatedAdd(total, space);
            }
        }
        return total;
    }

    private static Map<FluidKey, Long> totals(List<TankState> states) {
        Map<FluidKey, Long> result = new LinkedHashMap<FluidKey, Long>();
        for (TankState state : states) {
            FluidKey key = state.getFluid();
            if (key == null || state.getAmount() <= 0L) {
                continue;
            }
            Long current = result.get(key);
            result.put(key, Long.valueOf(saturatedAdd(current == null ? 0L : current.longValue(), state.getAmount())));
        }
        return result;
    }

    private static long saturatedAdd(long first, long second) {
        if (second > 0L && Long.MAX_VALUE - first < second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }
}
