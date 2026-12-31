/*
 * Fluid movement of the Transfer Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), TransferCalculatorBlockEntity.moveFluids/drainIn/fillOut/fluidAllowed;
 * see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidNode;
import io.github.miguelsilvaporto.sccport.fluid.FluidSide;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/**
 * Moves fluid between the tank in the block in front and the network fluid tanks. One pass moves
 * at most {@code batch * 250} mB, the original {@code MB_PER_UNIT}. Automatic sides use the main
 * mode on the face the calculator touches; manual fluid sides decide each face themselves
 * ({@code SideModes.FLUIDS}: IN fills the machine, OUT drains it into the network, BOTH does
 * both). The network side is the port's {@code fluid.NetworkFluids} view.
 */
public final class TransferFluids {

    /** Original {@code MB_PER_UNIT}: millibuckets moved per item of the tier batch. */
    public static final long MB_PER_UNIT = 250L;

    public static final class Result {

        private final long moved;
        private final String status;

        Result(long moved, String status) {
            this.moved = moved;
            this.status = status;
        }

        /** Millibuckets really moved in this pass. */
        public long getMoved() {
            return moved;
        }

        /** "storagefull", "targetfull" or null when nothing blocked a direction. */
        public String getStatus() {
            return status;
        }

        public boolean worked() {
            return moved > 0L;
        }
    }

    private final TransferSettings settings;
    private final TransferTier tier;

    public TransferFluids(TransferSettings settings) {
        this(settings, TransferTier.BASIC);
    }

    public TransferFluids(TransferSettings settings, TransferTier tier) {
        this.settings = settings == null ? new TransferSettings() : settings;
        this.tier = tier == null ? TransferTier.BASIC : tier;
    }

    public TransferTier tier() {
        return tier;
    }

    /**
     * One work pass. {@code sides} holds the fluid side of the block in front for each of the six
     * ForgeDirection faces (missing tanks are null); {@code touchedFace} is the face of the block
     * in front touched by the calculator. {@code batch} is the tier's item batch of this pass.
     */
    public Result work(TerminalFluids network, FluidSide[] sides, int touchedFace, int batch) {
        if (network == null || sides == null || batch <= 0) {
            return new Result(0L, null);
        }
        long budget = (long) batch * MB_PER_UNIT;
        if (budget <= 0L) {
            return new Result(0L, null);
        }
        long remaining = budget;
        long moved = 0L;
        String status = null;
        boolean manual = settings.sides()
            .manual(SideModes.FLUIDS);
        int touched = Math.floorMod(touchedFace, SideModes.FACES);
        for (int face = 0; face < SideModes.FACES && remaining > 0L; face++) {
            FluidSide side = sides[face];
            if (side == null) {
                continue;
            }
            TransferMode effective;
            if (manual) {
                effective = settings.sides()
                    .effectiveMode(settings.mode(), SideModes.FLUIDS, face);
            } else {
                effective = face == touched ? settings.mode() : null;
            }
            if (effective == null) {
                continue;
            }
            FluidNode tank = new FluidNode(side);
            if (effective.imports()) {
                long before = remaining;
                DrainOutcome outcome = drainIn(tank, network, remaining, effective == TransferMode.BOTH);
                remaining = outcome.remaining;
                moved += before - remaining;
                if (outcome.status != null && status == null) {
                    status = outcome.status;
                }
            }
            if (effective.exports() && remaining > 0L) {
                long before = remaining;
                FillOutcome outcome = fillOut(tank, network, remaining);
                remaining = outcome.remaining;
                moved += before - remaining;
                if (outcome.status != null && status == null) {
                    status = outcome.status;
                }
            }
        }
        return new Result(moved, status);
    }

    private static final class DrainOutcome {

        long remaining;
        String status;
    }

    private DrainOutcome drainIn(FluidNode tank, TerminalFluids network, long remaining, boolean bothMode) {
        DrainOutcome outcome = new DrainOutcome();
        outcome.remaining = remaining;
        Map<FluidKey, Long> contents;
        try {
            contents = tank.list();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Transfer fluid operation failed",
                ignored);
            contents = null;
        }
        if (contents == null || contents.isEmpty()) {
            return outcome;
        }
        FilterList importList = settings.importList();
        FilterList exportList = settings.exportList();
        boolean blacklist = settings.importBlacklist();
        for (Map.Entry<FluidKey, Long> entry : contents.entrySet()) {
            if (outcome.remaining <= 0L) {
                break;
            }
            FluidKey fluid = entry.getKey();
            Long amount = entry.getValue();
            if (fluid == null || amount == null || amount.longValue() <= 0L) {
                continue;
            }
            if (!importList.acceptsFluid(fluid, blacklist)) {
                continue;
            }
            if (bothMode && exportList.fluidNamed(fluid) && !(importList.fluidNamed(fluid) && !blacklist)) {
                continue;
            }
            long want = Math.min(outcome.remaining, amount.longValue());
            if (want <= 0L) {
                continue;
            }
            TerminalFluidKey netKey = terminalKey(fluid);
            long simulatedDrain;
            try {
                simulatedDrain = tank.drain(fluid, want, true);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                continue;
            }
            if (simulatedDrain <= 0L) {
                continue;
            }
            long simulatedFill;
            try {
                simulatedFill = network.fill(netKey, simulatedDrain, true);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                simulatedFill = 0L;
            }
            if (simulatedFill <= 0L) {
                outcome.status = "storagefull";
                continue;
            }
            long take = Math.min(simulatedDrain, simulatedFill);
            long drained;
            try {
                drained = tank.drain(fluid, take, false);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                drained = 0L;
            }
            if (drained <= 0L) {
                continue;
            }
            long accepted;
            try {
                accepted = network.fill(netKey, drained, false);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                accepted = 0L;
            }
            if (accepted < drained) {
                long back = Math.max(0L, drained - accepted);
                try {
                    long returned = tank.fill(fluid, back, false);
                    if (returned < back) {
                        network.fill(netKey, back - returned, false);
                    }
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                        "Transfer fluid operation failed",
                        ignored);
                    // The tank failed to take its fluid back; report storage full below.
                }
            }
            if (accepted <= 0L) {
                outcome.status = "storagefull";
                continue;
            }
            outcome.remaining -= accepted;
        }
        return outcome;
    }

    private static final class FillOutcome {

        long remaining;
        String status;
    }

    private FillOutcome fillOut(FluidNode tank, TerminalFluids network, long remaining) {
        FillOutcome outcome = new FillOutcome();
        outcome.remaining = remaining;
        Map<TerminalFluidKey, Long> stored;
        try {
            stored = network.list();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Transfer fluid operation failed",
                ignored);
            stored = null;
        }
        if (stored == null || stored.isEmpty()) {
            return outcome;
        }
        FilterList exportList = settings.exportList();
        Set<FluidKey> done = new HashSet<FluidKey>();
        for (int slot = 0; slot < FilterList.SLOTS && outcome.remaining > 0L; slot++) {
            if (!exportList.isFluid(slot) || exportList.isDenied(slot)) {
                continue;
            }
            ItemStack icon = exportList.getFilter(slot);
            FluidKey fluid = FilterFluids.fluidOf(icon);
            if (fluid == null || !done.add(fluid)) {
                continue;
            }
            TerminalFluidKey netKey = terminalKey(fluid);
            Long available = stored.get(netKey);
            if (available == null || available.longValue() <= 0L) {
                continue;
            }
            long want = Math.min(outcome.remaining, available.longValue());
            if (want <= 0L) {
                continue;
            }
            long simulatedDrain;
            try {
                simulatedDrain = network.drain(netKey, want, true);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                simulatedDrain = 0L;
            }
            if (simulatedDrain <= 0L) {
                continue;
            }
            long simulatedFill;
            try {
                simulatedFill = tank.fill(fluid, simulatedDrain, true);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                simulatedFill = 0L;
            }
            if (simulatedFill <= 0L) {
                outcome.status = "targetfull";
                continue;
            }
            long take = Math.min(simulatedDrain, simulatedFill);
            long drained;
            try {
                drained = network.drain(netKey, take, false);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                drained = 0L;
            }
            if (drained <= 0L) {
                continue;
            }
            long filled;
            try {
                filled = tank.fill(fluid, drained, false);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Transfer fluid operation failed",
                    ignored);
                filled = 0L;
            }
            if (filled < drained) {
                long back = Math.max(0L, drained - filled);
                try {
                    network.fill(netKey, back, false);
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                        "Transfer fluid operation failed",
                        ignored);
                    // The network may refuse the remainder after a changing state; nothing else to try.
                }
            }
            if (filled <= 0L) {
                outcome.status = "targetfull";
                continue;
            }
            outcome.remaining -= filled;
        }
        return outcome;
    }

    private static TerminalFluidKey terminalKey(FluidKey key) {
        return TerminalFluidKey.of(key.getFluid(), key.getTag());
    }
}
