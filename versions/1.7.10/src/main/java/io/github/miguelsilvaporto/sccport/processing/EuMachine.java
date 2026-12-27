package io.github.miguelsilvaporto.sccport.processing;

import net.minecraftforge.common.util.ForgeDirection;

/** Safe EU side of a GregTech machine: injects at most its voltage and amperage. */
public interface EuMachine {

    long storedEu();

    long capacityEu();

    long maxVoltage();

    long maxAmperage();

    /** Injects up to voltage*amperage EU; returns the accepted EU, never exceeds the limits. */
    long injectEu(long voltage, long amperage);

    /** Adapter around a GregTech tile entity (getStoredEU/getEUCapacity/getInputVoltage/getInputAmperage). */
    final class Reflective implements EuMachine {

        private final Object tile;
        private final ForgeDirection side;

        public Reflective(Object tile, ForgeDirection side) {
            this.tile = tile;
            this.side = side == null ? ForgeDirection.UNKNOWN : side;
        }

        public static Reflective wrap(Object tile) {
            return new Reflective(tile, ForgeDirection.UNKNOWN);
        }

        @Override
        public long storedEu() {
            return callLong("getStoredEU");
        }

        @Override
        public long capacityEu() {
            return callLong("getEUCapacity");
        }

        @Override
        public long maxVoltage() {
            long value = callLong("getInputVoltage");
            return value > 0L ? value : 32L;
        }

        @Override
        public long maxAmperage() {
            long value = callLong("getInputAmperage");
            return value > 0L ? value : 1L;
        }

        @Override
        public long injectEu(long voltage, long amperage) {
            if (voltage <= 0L || amperage <= 0L) {
                return 0L;
            }
            long safeVoltage = Math.min(voltage, maxVoltage());
            long safeAmps = Math.min(amperage, maxAmperage());
            long room = Math.max(0L, capacityEu() - storedEu());
            long offered = Math.min(safeVoltage * safeAmps, room);
            if (offered <= 0L) {
                return 0L;
            }
            try {
                java.lang.reflect.Method method = tile.getClass()
                    .getMethod(
                        "injectEnergyUnits",
                        ForgeDirection.class,
                        long.class,
                        long.class);
                method.setAccessible(true);
                Object value = method.invoke(tile, side, Long.valueOf(safeVoltage), Long.valueOf(safeAmps));
                if (value instanceof Number) {
                    return Math.max(0L, Math.min(offered, ((Number) value).longValue()));
                }
            } catch (Throwable ignored) {
                // no inject method: treat as not accepted
            }
            return 0L;
        }

        private long callLong(String name) {
            try {
                java.lang.reflect.Method method = tile.getClass()
                    .getMethod(name);
                if (method.getParameterTypes().length != 0) {
                    return 0L;
                }
                method.setAccessible(true);
                Object value = method.invoke(tile);
                return value instanceof Number ? Math.max(0L, ((Number) value).longValue()) : 0L;
            } catch (Throwable ignored) {
                return 0L;
            }
        }
    }
}
