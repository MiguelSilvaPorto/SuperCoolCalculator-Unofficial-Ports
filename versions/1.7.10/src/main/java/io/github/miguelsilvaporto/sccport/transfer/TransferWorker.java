/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.fluid.FluidSide;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/**
 * Server-side tick logic of one Transfer Calculator, separate from the world so the pacing, the
 * redstone rule, the active state and many blocks can be tested with plain inventories. Values
 * mirror SCC 1.7.3 {@code TransferCalculatorBlockEntity.serverTick()/work()/setWorking()}.
 */
public final class TransferWorker {

    public interface Host {

        /** Side of the container touched by the calculator (ForgeDirection order). */
        int touchedFace();

        boolean powered();

        /** The loaded container in front, or null when the target chunk is not loaded or has none. */
        IInventory containerInFront();

        /** Network inventories for the current mode; null or empty when the network has no storage. */
        List<IInventory> networkInventories();

        void statusChanged(String status);

        void activeChanged(boolean active);

        /** Craft-for-export tracker for this server world, or null when orders are unavailable. */
        default TransferOrders orderService() {
            return null;
        }

        /** Backend used to plan/execute export orders for this calculator, or null. */
        default TransferOrders.Backend orderBackend() {
            return null;
        }

        /** Fluid side of the block in front for one face (ForgeDirection order), or null. */
        default FluidSide fluidSide(int face) {
            return null;
        }

        /** Network fluid tanks for the current network, or null when unavailable. */
        default TerminalFluids networkFluids() {
            return null;
        }

        /** True when the network has any storage/controller, even without an inventory list. */
        default boolean hasNetworkSystem() {
            return false;
        }

        /** Energy side of the block in front, or null when it has no energy storage. */
        default TransferEnergy.Node energyTarget() {
            return null;
        }

        /** Summed energy storage of the network, or null when unavailable. */
        default TransferEnergy.Node networkEnergy() {
            return null;
        }

        /** True during the 40 ticks after the front inlet fed power into the network. */
        default boolean energyFedRecently() {
            return false;
        }
    }

    public static final int GLOW_TICKS = 25;

    private final TransferSettings settings;
    private final TransferEngine engine;
    private TransferTier tier;
    private String status = "";
    private int cooldown;
    private int idleRuns;
    private int glow;
    private boolean active;
    private boolean staggered;

    public TransferWorker(TransferSettings settings) {
        this(settings, TransferTier.BASIC);
    }

    public TransferWorker(TransferSettings settings, TransferTier tier) {
        this.settings = settings == null ? new TransferSettings() : settings;
        this.tier = tier == null ? TransferTier.BASIC : tier;
        this.engine = new TransferEngine(this.settings, this.tier);
    }

    public TransferSettings settings() {
        return settings;
    }

    public TransferTier tier() {
        return tier;
    }

    public void setTier(TransferTier tier) {
        if (tier != null) {
            this.tier = tier;
            engine.setTier(tier);
        }
    }

    public TransferEngine engine() {
        return engine;
    }

    public int batch() {
        return tier.itemsPerPass(engine.getWormholeCap());
    }

    public String status() {
        return status;
    }

    /** Clears the shown status after a setting change, like the original setters' {@code status = ""}. */
    public void clearStatus() {
        status = "";
    }

    /** Called by the tile entity when its front inlet accepted RF/FE into the network. */
    public void inletFed(Host host) {
        if (host != null) {
            setStatus(host, "working");
        }
    }

    public int cooldown() {
        return cooldown;
    }

    public int idleRuns() {
        return idleRuns;
    }

    public int glow() {
        return glow;
    }

    public boolean isActive() {
        return active;
    }

    /** Called by the tile entity on load so the cached active flag starts at the block metadata. */
    public void syncActive(boolean value) {
        active = value;
        if (!value) {
            glow = 0;
        }
    }

    /** Spreads the first passes of many calculators across one tier interval. */
    public void staggerAt(int x, int y, int z) {
        if (staggered) {
            return;
        }
        staggered = true;
        int base = Math.max(1, tier.ticksPerOperation());
        int hash = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
        cooldown = (hash & 0x7fffffff) % base;
    }

    /** A neighbour change makes an idle calculator run at once, as {@code wake()} does. */
    public void wake() {
        if (idleRuns != 0) {
            idleRuns = 0;
            cooldown = 0;
        }
    }

    public void writeState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        settings.writeToNBT(tag);
        tag.setString("state", status == null ? "" : status);
    }

    public void readState(NBTTagCompound tag) {
        settings.readFromNBT(tag);
        status = tag == null ? "" : tag.getString("state");
        cooldown = 0;
        idleRuns = 0;
        glow = 0;
        active = false;
        staggered = false;
        engine.resetCursors();
    }

    /**
     * One server tick. The cooldown check follows the original's {@code cooldown-- <= 0}; the
     * first pass runs immediately unless {@link #staggerAt} spread it, and an idle calculator
     * backs off up to 20 ticks while a working one runs at its tier's interval.
     */
    public void tick(Host host) {
        if (host == null) {
            return;
        }
        if (cooldown-- <= 0) {
            int base = Math.max(1, tier.ticksPerOperation());
            work(host);
            boolean working = "working".equals(status);
            idleRuns = TransferPacing.nextIdleRuns(idleRuns, working);
            cooldown = working ? base : TransferPacing.nextCooldown(tier, false, idleRuns);
            updateGlow(host, working, cooldown);
        }
    }

    private void work(Host host) {
        boolean powered = host.powered();
        if (!settings.redstone()
            .allows(powered)) {
            setStatus(host, "redstone");
            return;
        }
        IInventory container = host.containerInFront();
        FluidSide[] tankSides = collectFluidSides(host);
        boolean anyFluidSide = false;
        for (FluidSide side : tankSides) {
            if (side != null) {
                anyFluidSide = true;
                break;
            }
        }
        TransferEnergy.Node energyTarget = null;
        if (settings.energyMode()) {
            try {
                energyTarget = host.energyTarget();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer worker operation failed",
                    ignored);
                energyTarget = null;
            }
        }
        if (container == null && !anyFluidSide && energyTarget == null) {
            setStatus(host, "notarget");
            return;
        }
        List<IInventory> network = host.networkInventories();
        boolean hasStorage = network != null && !network.isEmpty();
        if (!hasStorage) {
            hasStorage = host.hasNetworkSystem();
        }
        if (!hasStorage) {
            setStatus(host, "nostorage");
            return;
        }
        boolean worked = false;
        String failure = null;
        if (container != null && network != null && !network.isEmpty()) {
            MoveResult result = engine.work(network, container, host.touchedFace(), powered);
            switch (result.getStatus()) {
                case WORKING:
                    worked = true;
                    break;
                case STORAGE_FULL:
                    failure = "storagefull";
                    break;
                case TARGET_FULL:
                    failure = "targetfull";
                    break;
                case REDSTONE:
                    setStatus(host, "redstone");
                    return;
                case NO_CONTAINER:
                    setStatus(host, "notarget");
                    return;
                case NO_STORAGE:
                    setStatus(host, "nostorage");
                    return;
                case ERROR:
                    failure = "idle";
                    break;
                default:
                    break;
            }
        }
        boolean ordering = false;
        if (container != null && settings.craftExports()
            && host.orderService() != null
            && host.orderBackend() != null) {
            ordering = TransferOrderTrigger.requestMissing(
                host.orderService(),
                host.orderBackend(),
                settings,
                batch(),
                container,
                host.touchedFace());
        }
        if (anyFluidSide) {
            TerminalFluids fluidNetwork = host.networkFluids();
            if (fluidNetwork != null) {
                try {
                    TransferFluids.Result fluidResult = new TransferFluids(settings, tier)
                        .work(fluidNetwork, tankSides, host.touchedFace(), batch());
                    if (fluidResult.worked()) {
                        worked = true;
                    }
                    if (fluidResult.getStatus() != null && failure == null) {
                        failure = fluidResult.getStatus();
                    }
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "Transfer worker operation failed",
                        ignored);
                    // A foreign tank must never stop the server tick.
                }
            }
        }
        boolean onlyEnergy = container == null && !anyFluidSide && energyTarget != null;
        boolean energyRefused = false;
        boolean energyWantsExport = false;
        boolean networkOffline = false;
        if (settings.energyMode() && energyTarget != null) {
            TransferEnergy.Node energyNetwork = null;
            try {
                energyNetwork = host.networkEnergy();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer worker operation failed",
                    ignored);
                energyNetwork = null;
            }
            if (energyNetwork != null) {
                networkOffline = !energyNetwork.isOnline();
                try {
                    TransferEnergy.Result energyResult = new TransferEnergy(settings, tier)
                        .work(energyTarget, energyNetwork, host.energyFedRecently());
                    if (energyResult.worked()) {
                        worked = true;
                    }
                    energyRefused = energyResult.refused();
                    energyWantsExport = energyResult.wantsExport();
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "Transfer worker operation failed",
                        ignored);
                    // A foreign energy block must never stop the server tick.
                }
            }
        }
        if (failure == null && onlyEnergy && !worked) {
            if (networkOffline) {
                failure = "offline";
            } else if (energyRefused) {
                failure = energyWantsExport ? "noenergyin" : "noenergy";
            }
        }
        if (worked) {
            setStatus(host, "working");
            return;
        }
        if (ordering) {
            setStatus(host, "ordering");
            return;
        }
        if (failure != null) {
            setStatus(host, failure);
            return;
        }
        // Original keepReason(): a pass with nothing to do reports idle unless a full target or
        // storage is the reason it cannot move anything.
        if ("working".equals(status) || status == null
            || status.isEmpty()
            || "nostorage".equals(status)
            || "notarget".equals(status)
            || "redstone".equals(status)) {
            setStatus(host, "idle");
        }
    }

    private FluidSide[] collectFluidSides(Host host) {
        FluidSide[] sides = new FluidSide[SideModes.FACES];
        if (settings.sides()
            .manual(SideModes.FLUIDS)) {
            for (int face = 0; face < SideModes.FACES; face++) {
                int mode = settings.sides()
                    .get(SideModes.FLUIDS, face);
                if (mode != SideModes.IN && mode != SideModes.OUT && mode != SideModes.BOTH) {
                    continue;
                }
                try {
                    sides[face] = host.fluidSide(face);
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "Transfer worker operation failed",
                        ignored);
                    sides[face] = null;
                }
            }
        } else {
            int touched = Math.floorMod(host.touchedFace(), SideModes.FACES);
            try {
                sides[touched] = host.fluidSide(touched);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer worker operation failed",
                    ignored);
                sides[touched] = null;
            }
        }
        return sides;
    }

    private void setStatus(Host host, String next) {
        if (next == null) {
            next = "";
        }
        if (!next.equals(status)) {
            status = next;
            host.statusChanged(status);
        }
    }

    private void updateGlow(Host host, boolean working, int cooldownTicks) {
        if (working) {
            glow = GLOW_TICKS;
        } else if (glow > 0) {
            glow = Math.max(0, glow - Math.max(1, cooldownTicks));
        }
        boolean nextActive = glow > 0;
        if (nextActive != active) {
            active = nextActive;
            host.activeChanged(active);
        }
    }
}
