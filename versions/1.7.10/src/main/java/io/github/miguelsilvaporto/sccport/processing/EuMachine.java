/*
 * Part of Super Cool Calculator (Unofficial Port).
 * EU side of a GregTech target: the same contract as IEnergyConnected.injectEnergyUnits(side,
 * voltage, amperage), whose return value is the number of amperes taken. Every call uses the
 * machine's own voltage, never more, so the machine cannot explode.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;

import net.minecraftforge.common.util.ForgeDirection;

/** Safe EU side of a GregTech machine: injects at most its voltage and amperage. */
public interface EuMachine {

    long storedEu();

    long capacityEu();

    /** The machine's input voltage (0 when it takes no EU); never send a higher voltage. */
    long maxVoltage();

    /** The machine's input amperage for one tick. */
    long maxAmperage();

    /** Injects at most {@code amperage} packets of {@code voltage}; returns the amperes taken. */
    long injectAmperes(long voltage, long amperage);

    /** Adapter around a GregTech tile entity ({@code IBasicEnergyContainer} method shapes). */
    final class Reflective implements EuMachine {

        private final Object tile;
        private final ForgeDirection side;
        private final Method stored;
        private final Method capacity;
        private final Method inputVoltage;
        private final Method inputAmperage;
        private final Method inject;

        public Reflective(Object tile, ForgeDirection side) {
            this.tile = tile;
            ForgeDirection wanted = side;
            if (wanted == null) {
                wanted = chooseInputSide(tile);
            }
            this.side = wanted;
            this.stored = method(tile, "getStoredEU");
            this.capacity = method(tile, "getEUCapacity");
            this.inputVoltage = method(tile, "getInputVoltage");
            this.inputAmperage = method(tile, "getInputAmperage");
            this.inject = method(tile, "injectEnergyUnits", ForgeDirection.class, long.class, long.class);
        }

        /** Wraps a GregTech tile and picks a side that accepts energy. */
        public static Reflective wrap(Object tile) {
            return new Reflective(tile, null);
        }

        /** True when the tile has the GregTech energy method shapes at all. */
        public static boolean matches(Object tile) {
            if (tile == null) {
                return false;
            }
            return method(tile, "getStoredEU") != null && method(tile, "getEUCapacity") != null
                && method(tile, "getInputVoltage") != null
                && method(tile, "getInputAmperage") != null
                && method(tile, "injectEnergyUnits", ForgeDirection.class, long.class, long.class) != null;
        }

        public ForgeDirection side() {
            return side;
        }

        public boolean valid() {
            return tile != null && stored != null
                && capacity != null
                && inputVoltage != null
                && inputAmperage != null
                && inject != null;
        }

        @Override
        public long storedEu() {
            return callLong(stored);
        }

        @Override
        public long capacityEu() {
            return callLong(capacity);
        }

        @Override
        public long maxVoltage() {
            return callLong(inputVoltage);
        }

        @Override
        public long maxAmperage() {
            return callLong(inputAmperage);
        }

        @Override
        public long injectAmperes(long voltage, long amperage) {
            if (!valid() || voltage <= 0L || amperage <= 0L) {
                return 0L;
            }
            long maxV = maxVoltage();
            if (maxV <= 0L || voltage > maxV) {
                return 0L;
            }
            long maxA = maxAmperage();
            if (maxA <= 0L) {
                return 0L;
            }
            long safeAmps = Math.min(amperage, maxA);
            if (safeAmps <= 0L) {
                return 0L;
            }
            try {
                Object value = inject.invoke(tile, side, Long.valueOf(voltage), Long.valueOf(safeAmps));
                if (value instanceof Number) {
                    long taken = ((Number) value).longValue();
                    return Math.max(0L, Math.min(safeAmps, taken));
                }
            } catch (Throwable ignored) {
                // No inject method / wrong tile: treat as not accepted.
            }
            return 0L;
        }

        private long callLong(Method method) {
            if (method == null || tile == null) {
                return 0L;
            }
            try {
                Object value = method.invoke(tile);
                return value instanceof Number ? Math.max(0L, ((Number) value).longValue()) : 0L;
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        private static ForgeDirection chooseInputSide(Object tile) {
            if (tile == null) {
                return ForgeDirection.UNKNOWN;
            }
            Method input = method(tile, "inputEnergyFrom", ForgeDirection.class);
            if (input == null) {
                return ForgeDirection.UNKNOWN;
            }
            for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                try {
                    if (Boolean.TRUE.equals(input.invoke(tile, direction))) {
                        return direction;
                    }
                } catch (Throwable ignored) {
                    return ForgeDirection.UNKNOWN;
                }
            }
            try {
                if (Boolean.TRUE.equals(input.invoke(tile, ForgeDirection.UNKNOWN))) {
                    return ForgeDirection.UNKNOWN;
                }
            } catch (Throwable ignored) {
                // no side
            }
            return ForgeDirection.UNKNOWN;
        }

        private static Method method(Object target, String name, Class<?>... args) {
            if (target == null) {
                return null;
            }
            try {
                Method found = target.getClass()
                    .getMethod(name, args);
                found.setAccessible(true);
                return found;
            } catch (Throwable ignored) {
                return null;
            }
        }
    }
}
