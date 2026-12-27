/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.nbt.NBTTagCompound;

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
        if (container == null) {
            setStatus(host, "notarget");
            return;
        }
        List<IInventory> network = host.networkInventories();
        if (network == null || network.isEmpty()) {
            setStatus(host, "nostorage");
            return;
        }
        MoveResult result = engine.work(network, container, host.touchedFace(), powered);
        switch (result.getStatus()) {
            case WORKING:
                setStatus(host, "working");
                return;
            case STORAGE_FULL:
                setStatus(host, "storagefull");
                return;
            case TARGET_FULL:
                setStatus(host, "targetfull");
                return;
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
                setStatus(host, "idle");
                return;
            default:
                break;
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
