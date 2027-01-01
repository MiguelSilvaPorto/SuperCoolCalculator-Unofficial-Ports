/*
 * Part of Super Cool Calculator (Unofficial Port).
 * RF/FE endpoint adapter (CoFH 1.7.10 IEnergyReceiver/IEnergyProvider shape) read by reflection so
 * no RF mod is required at compile time. It never uses the fill level to decide what a block is
 * and remembers every side that might accept power.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** One RF/FE block reached through the CoFH method shape, on one or more ForgeDirection sides. */
public final class RfEnergyEndpoint implements EnergyEndpoint {

    private final Object tile;
    private final ForgeDirection side;
    private final ForgeDirection[] sides;
    private final String id;
    private final Kind kind;
    private final Method receive;
    private final Method extract;
    private final Method stored;
    private final Method capacity;
    private final boolean sideInStored;
    private final boolean sideInCapacity;

    private RfEnergyEndpoint(Object tile, ForgeDirection side, ForgeDirection[] sides, String id, Kind kind,
        Method receive, Method extract, Method stored, Method capacity, boolean sideInStored, boolean sideInCapacity) {
        this.tile = tile;
        this.side = side == null ? ForgeDirection.UNKNOWN : side;
        this.sides = sides;
        this.id = id == null ? tile.getClass()
            .getName() : id;
        this.kind = kind == null ? Kind.MACHINE : kind;
        this.receive = receive;
        this.extract = extract;
        this.stored = stored;
        this.capacity = capacity;
        this.sideInStored = sideInStored;
        this.sideInCapacity = sideInCapacity;
    }

    /** Wraps an RF tile; returns null when neither receiveEnergy nor extractEnergy exists. */
    public static RfEnergyEndpoint wrap(Object tile, ForgeDirection side, String id, Kind kind) {
        if (tile == null) {
            return null;
        }
        Method receive = method(tile.getClass(), "receiveEnergy", ForgeDirection.class, int.class, boolean.class);
        if (receive == null) {
            receive = method(tile.getClass(), "receiveEnergy", int.class, boolean.class);
        }
        Method extract = method(tile.getClass(), "extractEnergy", ForgeDirection.class, int.class, boolean.class);
        if (extract == null) {
            extract = method(tile.getClass(), "extractEnergy", int.class, boolean.class);
        }
        if (receive == null && extract == null) {
            return null;
        }
        Method stored = method(tile.getClass(), "getEnergyStored", ForgeDirection.class);
        boolean sideInStored = stored != null;
        if (stored == null) {
            stored = method(tile.getClass(), "getEnergyStored");
        }
        Method capacity = method(tile.getClass(), "getMaxEnergyStored", ForgeDirection.class);
        boolean sideInCapacity = capacity != null;
        if (capacity == null) {
            capacity = method(tile.getClass(), "getMaxEnergyStored");
        }
        ForgeDirection preferred = side;
        if (preferred == null || preferred == ForgeDirection.UNKNOWN) {
            preferred = pickSide(tile, receive);
        }
        ForgeDirection[] candidates = candidates(tile, receive, preferred);
        return new RfEnergyEndpoint(
            tile,
            preferred,
            candidates,
            id,
            kind,
            receive,
            extract,
            stored,
            capacity,
            sideInStored,
            sideInCapacity);
    }

    /**
     * Probes an RF tile and builds its {@link EnergyInfo}. Kind facts only depend on the methods,
     * never on the stored amount, so an empty and a full buffer classify the same.
     */
    public static EnergyInfo info(Object tile, String blockId, String typeId, boolean hasItemsOrFluids,
        Set<String> tags) {
        if (tile == null) {
            return EnergyInfo.builder("", "", "")
                .build();
        }
        Method receive = method(tile.getClass(), "receiveEnergy", ForgeDirection.class, int.class, boolean.class);
        if (receive == null) {
            receive = method(tile.getClass(), "receiveEnergy", int.class, boolean.class);
        }
        Method extract = method(tile.getClass(), "extractEnergy", ForgeDirection.class, int.class, boolean.class);
        if (extract == null) {
            extract = method(tile.getClass(), "extractEnergy", int.class, boolean.class);
        }
        boolean canReceive = receive != null;
        boolean canExtract = extract != null;
        boolean sameSidesBothWays = canReceive && canExtract && sameSides(tile, receive, extract);
        return new EnergyInfo(
            blockId,
            typeId,
            tile.getClass()
                .getName(),
            canReceive,
            canExtract,
            sameSidesBothWays,
            hasItemsOrFluids,
            false,
            tags == null ? new LinkedHashSet<String>() : tags);
    }

    public ForgeDirection side() {
        return side;
    }

    private static ForgeDirection pickSide(Object tile, Method receive) {
        if (receive == null || receive.getParameterTypes().length < 3) {
            return ForgeDirection.UNKNOWN;
        }
        Method canConnect = method(tile.getClass(), "canConnectEnergy", ForgeDirection.class);
        if (canConnect == null) {
            return ForgeDirection.UNKNOWN;
        }
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            if (Boolean.TRUE.equals(invoke(tile, canConnect, direction))) {
                return direction;
            }
        }
        return ForgeDirection.UNKNOWN;
    }

    private static ForgeDirection[] candidates(Object tile, Method receive, ForgeDirection preferred) {
        if (receive == null || receive.getParameterTypes().length < 3) {
            return new ForgeDirection[] { ForgeDirection.UNKNOWN };
        }
        List<ForgeDirection> found = new ArrayList<ForgeDirection>(7);
        if (preferred != null) {
            found.add(preferred);
        }
        Method canConnect = method(tile.getClass(), "canConnectEnergy", ForgeDirection.class);
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            if (found.contains(direction)) {
                continue;
            }
            if (canConnect == null || Boolean.TRUE.equals(invoke(tile, canConnect, direction))) {
                found.add(direction);
            }
        }
        if (!found.contains(ForgeDirection.UNKNOWN)) {
            found.add(ForgeDirection.UNKNOWN);
        }
        return found.toArray(new ForgeDirection[0]);
    }

    private static boolean sameSides(Object tile, Method receive, Method extract) {
        boolean receiveDirectional = receive.getParameterTypes().length >= 3;
        boolean extractDirectional = extract.getParameterTypes().length >= 3;
        if (!receiveDirectional && !extractDirectional) {
            return true;
        }
        Method canConnect = method(tile.getClass(), "canConnectEnergy", ForgeDirection.class);
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            if (canConnect != null && !Boolean.TRUE.equals(invoke(tile, canConnect, direction))) {
                continue;
            }
            if (receiveDirectional && !receiveDirectionalConnect(tile, receive, direction)) {
                continue;
            }
            if (extractDirectional && !extractDirectionalConnect(tile, extract, direction)) {
                continue;
            }
            return true;
        }
        return false;
    }

    private static boolean receiveDirectionalConnect(Object tile, Method receive, ForgeDirection direction) {
        Object value = invoke(tile, receive, direction, Integer.valueOf(0), Boolean.TRUE);
        return value instanceof Number;
    }

    private static boolean extractDirectionalConnect(Object tile, Method extract, ForgeDirection direction) {
        Object value = invoke(tile, extract, direction, Integer.valueOf(0), Boolean.TRUE);
        return value instanceof Number;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Kind kind() {
        return kind;
    }

    @Override
    public long stored() {
        return readLong(stored, sideInStored);
    }

    @Override
    public long capacity() {
        return readLong(capacity, sideInCapacity);
    }

    /** Reads a storage getter, trying every connectable side when the preferred one answers 0. */
    private long readLong(Method getter, boolean directional) {
        if (getter == null) {
            return 0L;
        }
        if (!directional) {
            Object value = invoke(tile, getter);
            return value instanceof Number ? Math.max(0L, ((Number) value).longValue()) : 0L;
        }
        long best = 0L;
        if (sides != null) {
            for (ForgeDirection direction : sides) {
                Object value = invoke(tile, getter, direction);
                if (value instanceof Number) {
                    long number = Math.max(0L, ((Number) value).longValue());
                    if (number > 0L) {
                        return number;
                    }
                    best = Math.max(best, number);
                }
            }
        }
        Object value = invoke(tile, getter, side);
        if (value instanceof Number) {
            best = Math.max(best, Math.max(0L, ((Number) value).longValue()));
        }
        return best;
    }

    @Override
    public long insert(long amount, boolean simulate) {
        if (receive == null || amount <= 0L) {
            return 0L;
        }
        int request = (int) Math.min(Integer.MAX_VALUE, amount);
        boolean directional = receive.getParameterTypes().length >= 3;
        ForgeDirection[] order = directional ? sides : new ForgeDirection[] { ForgeDirection.UNKNOWN };
        for (ForgeDirection direction : order) {
            Object value = directional
                ? invoke(tile, receive, direction, Integer.valueOf(request), Boolean.valueOf(simulate))
                : invoke(tile, receive, Integer.valueOf(request), Boolean.valueOf(simulate));
            if (!(value instanceof Number)) {
                continue;
            }
            long accepted = ((Number) value).longValue();
            if (accepted > 0L) {
                return Math.min(amount, accepted);
            }
        }
        return 0L;
    }

    @Override
    public long extract(long amount, boolean simulate) {
        if (extract == null || amount <= 0L) {
            return 0L;
        }
        int request = (int) Math.min(Integer.MAX_VALUE, amount);
        boolean directional = extract.getParameterTypes().length >= 3;
        ForgeDirection[] order = directional ? sides : new ForgeDirection[] { ForgeDirection.UNKNOWN };
        for (ForgeDirection direction : order) {
            Object value = directional
                ? invoke(tile, extract, direction, Integer.valueOf(request), Boolean.valueOf(simulate))
                : invoke(tile, extract, Integer.valueOf(request), Boolean.valueOf(simulate));
            if (!(value instanceof Number)) {
                continue;
            }
            long taken = ((Number) value).longValue();
            if (taken > 0L) {
                return Math.min(amount, taken);
            }
        }
        return 0L;
    }

    private static Method method(Class<?> type, String name, Class<?>... args) {
        try {
            Method found = type.getMethod(name, args);
            found.setAccessible(true);
            return found;
        } catch (NoSuchMethodException none) {
            return null; // most blocks have no energy at all
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "RF energy endpoint operation failed",
                ignored);
            return null;
        }
    }

    private static Object invoke(Object target, Method method, Object... args) {
        if (target == null || method == null) {
            return null;
        }
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "RF energy endpoint operation failed",
                ignored);
            return null;
        }
    }
}
