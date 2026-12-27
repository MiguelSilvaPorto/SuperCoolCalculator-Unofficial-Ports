/*
 * Energy movement of the Transfer Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), TransferCalculatorBlockEntity.moveEnergy; see
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/**
 * Moves energy between the block in front and the network energy storage at the tier's rate.
 * Both sides are seen through {@link Node}, so this class has no world, CoFH or block dependency
 * and 1 RF is passed through 1:1 as 1 FE, exactly like the original.
 */
public final class TransferEnergy {

    /** One side of an energy move: the block in front or the summed network energy storage. */
    public interface Node {

        boolean canExtract();

        boolean canReceive();

        long stored();

        long capacity();

        /** Extracts up to {@code amount} FE; returns how much was really taken. Obeys simulate. */
        long extract(long amount, boolean simulate);

        /** Inserts up to {@code amount} FE; returns how much was really accepted. Obeys simulate. */
        long receive(long amount, boolean simulate);

        /** False when a controller of the network is offline; other networks stay online. */
        default boolean isOnline() {
            return true;
        }
    }

    public static final class Result {

        private final boolean worked;
        private final boolean refused;
        private final boolean wantsExport;
        private final long moved;

        Result(boolean worked, boolean refused, boolean wantsExport, long moved) {
            this.worked = worked;
            this.refused = refused;
            this.wantsExport = wantsExport;
            this.moved = moved;
        }

        public boolean worked() {
            return worked;
        }

        /** True when the direction the mode asks for could not even be offered to the target. */
        public boolean refused() {
            return refused;
        }

        /** True when an import-mode target only accepts FE; the window suggests Export. */
        public boolean wantsExport() {
            return wantsExport;
        }

        public long moved() {
            return moved;
        }
    }

    private final TransferSettings settings;
    private final TransferTier tier;

    public TransferEnergy(TransferSettings settings, TransferTier tier) {
        this.settings = settings == null ? new TransferSettings() : settings;
        this.tier = tier == null ? TransferTier.BASIC : tier;
    }

    /** FE one pass may move: the tier's energy rate, capped to the int range of 1.7.10 APIs. */
    public long passAmount() {
        long rate = tier.energyPerTick();
        long capped = Math.min(Math.max(1L, rate), Integer.MAX_VALUE);
        return capped <= 0L ? 1L : capped;
    }

    /**
     * One energy move pass. Only runs when {@code energyMode} is on. Import pulls from the target
     * into the network when the mode is Import/Both, export pushes from the network into the
     * target when the mode is Export/Both and the calculator's inlet was not fed in the last 40
     * ticks (the original {@code fedTicks} guard against pushing back power just received).
     */
    public Result work(Node target, Node network, boolean fedRecently) {
        if (!settings.energyMode() || target == null || network == null) {
            return new Result(false, false, false, 0L);
        }
        TransferMode mode = settings.mode();
        boolean importDirection = mode == TransferMode.IMPORT || mode == TransferMode.BOTH;
        boolean exportDirection = mode == TransferMode.EXPORT || mode == TransferMode.BOTH;
        long amount = passAmount();
        boolean worked = false;
        boolean tried = false;
        boolean canExtract = target.canExtract();
        boolean canReceive = target.canReceive();
        long moved = 0L;

        if (importDirection && canExtract) {
            tried = true;
            long simulatedExtract = clamp(target.extract(amount, true), amount);
            if (simulatedExtract > 0L) {
                long accepted = clamp(network.receive(simulatedExtract, true), simulatedExtract);
                if (accepted > 0L) {
                    long extracted = clamp(target.extract(accepted, false), accepted);
                    if (extracted > 0L) {
                        long fed = clamp(network.receive(extracted, false), extracted);
                        if (fed < extracted) {
                            safeReceive(target, extracted - fed, false);
                        }
                        moved += fed;
                        if (fed > 0L) {
                            worked = true;
                        }
                    }
                }
            }
        }

        if (fedRecently) {
            tried = true;
        } else if (exportDirection && canReceive) {
            tried = true;
            long simulatedReceive = clamp(target.receive(amount, true), amount);
            if (simulatedReceive > 0L) {
                long drawn = clamp(network.extract(simulatedReceive, false), simulatedReceive);
                if (drawn > 0L) {
                    long given = clamp(target.receive(drawn, false), drawn);
                    if (given < drawn) {
                        safeReceive(network, drawn - given, false);
                    }
                    moved += given;
                    if (given > 0L) {
                        worked = true;
                    }
                }
            }
        }

        boolean refused = (importDirection || exportDirection) && !tried;
        boolean wantsExport = refused && mode == TransferMode.IMPORT && !canExtract && canReceive;
        return new Result(worked, refused, wantsExport, moved);
    }

    private static long safeReceive(Node node, long amount, boolean simulate) {
        if (amount <= 0L) {
            return 0L;
        }
        try {
            return clamp(node.receive(amount, simulate), amount);
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long clamp(long value, long max) {
        if (value <= 0L) {
            return 0L;
        }
        return Math.min(value, Math.max(0L, max));
    }
}
