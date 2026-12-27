/*
 * Part of Super Cool Calculator (Unofficial Port).
 * RF/FE endpoint adapter (CoFH 1.7.10 IEnergyReceiver/IEnergyProvider shape) read by reflection so
 * no RF mod is required at compile time. For Stellar Distributor rules 8 and 12.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** One RF/FE block reached through the CoFH method shape, on one ForgeDirection side. */
public final class RfEnergyEndpoint implements EnergyEndpoint {

    private final Object tile;
    private final ForgeDirection side;
    private final String id;
    private final Kind kind;
    private final Method receive;
    private final Method extract;
    private final Method stored;
    private final Method capacity;
    private final boolean sideInStored;

    private RfEnergyEndpoint(Object tile, ForgeDirection side, String id, Kind kind, Method receive, Method extract,
        Method stored, Method capacity, boolean sideInStored) {
        this.tile = tile;
        this.side = side == null ? ForgeDirection.UNKNOWN : side;
        this.id = id == null ? tile.getClass()
            .getName() : id;
        this.kind = kind == null ? Kind.MACHINE : kind;
        this.receive = receive;
        this.extract = extract;
        this.stored = stored;
        this.capacity = capacity;
        this.sideInStored = sideInStored;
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
        if (capacity == null) {
            capacity = method(tile.getClass(), "getMaxEnergyStored");
        }
        return new RfEnergyEndpoint(tile, side, id, kind, receive, extract, stored, capacity, sideInStored);
    }

    /**
     * Probes an RF tile and builds its {@link EnergyInfo}. {@code blockId}/{@code typeId} are the
     * registry names of the block/block entity in the world (or a test name).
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
        boolean canReceive = receive != null && connected(tile);
        boolean canExtract = extract != null && connected(tile);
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

    private static boolean connected(Object tile) {
        Method canConnect = method(tile.getClass(), "canConnectEnergy", ForgeDirection.class);
        if (canConnect == null) {
            return true;
        }
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            if (Boolean.TRUE.equals(invoke(tile, canConnect, direction))) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameSides(Object tile, Method receive, Method extract) {
        Method canConnect = method(tile.getClass(), "canConnectEnergy", ForgeDirection.class);
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            if (canConnect != null && !Boolean.TRUE.equals(invoke(tile, canConnect, direction))) {
                continue;
            }
            boolean hasReceive = receive.getParameterTypes().length == 3
                || receive.getParameterTypes().length == 2;
            boolean hasExtract = extract.getParameterTypes().length == 3
                || extract.getParameterTypes().length == 2;
            if (hasReceive && hasExtract) {
                return true;
            }
        }
        return false;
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
        if (stored == null) {
            return 0L;
        }
        Object value = sideInStored ? invoke(tile, stored, side) : invoke(tile, stored);
        if (!(value instanceof Number)) {
            return 0L;
        }
        return Math.max(0L, ((Number) value).longValue());
    }

    @Override
    public long capacity() {
        if (capacity == null) {
            return 0L;
        }
        Object value = method(tile.getClass(), "getMaxEnergyStored", ForgeDirection.class) != null
            ? invoke(tile, capacity, side)
            : invoke(tile, capacity);
        if (!(value instanceof Number)) {
            return 0L;
        }
        return Math.max(0L, ((Number) value).longValue());
    }

    @Override
    public long insert(long amount, boolean simulate) {
        if (receive == null || amount <= 0L) {
            return 0L;
        }
        int request = (int) Math.min(Integer.MAX_VALUE, amount);
        Object value;
        if (receive.getParameterTypes().length == 3) {
            value = invoke(tile, receive, side, Integer.valueOf(request), Boolean.valueOf(simulate));
        } else {
            value = invoke(tile, receive, Integer.valueOf(request), Boolean.valueOf(simulate));
        }
        if (!(value instanceof Number)) {
            return 0L;
        }
        long accepted = ((Number) value).longValue();
        return Math.max(0L, Math.min(amount, accepted));
    }

    @Override
    public long extract(long amount, boolean simulate) {
        if (extract == null || amount <= 0L) {
            return 0L;
        }
        int request = (int) Math.min(Integer.MAX_VALUE, amount);
        Object value;
        if (extract.getParameterTypes().length == 3) {
            value = invoke(tile, extract, side, Integer.valueOf(request), Boolean.valueOf(simulate));
        } else {
            value = invoke(tile, extract, Integer.valueOf(request), Boolean.valueOf(simulate));
        }
        if (!(value instanceof Number)) {
            return 0L;
        }
        long taken = ((Number) value).longValue();
        return Math.max(0L, Math.min(amount, taken));
    }

    private static Method method(Class<?> type, String name, Class<?>... args) {
        try {
            Method found = type.getMethod(name, args);
            found.setAccessible(true);
            return found;
        } catch (Throwable ignored) {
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
            return null;
        }
    }
}
