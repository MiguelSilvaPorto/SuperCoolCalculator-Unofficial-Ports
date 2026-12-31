/*
 * Tile entity of the Processing Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/ProcessingCalculatorBlockEntity.java and
 * network/CustomProcessingCalculatorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.distributor.DistributorEndpointFactory;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.order.NetworkBuilder;
import io.github.miguelsilvaporto.sccport.order.OrderReservations;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;

/**
 * One Processing Calculator block. It keeps the six-tier recipe book (all 30 slots persisted so an
 * upgrade reveals hidden recipes again) and every setting, detects the machine in front, and
 * drives the world-free {@link ProcessingEngine} with items from the cable network. Nothing here
 * loads a chunk or runs when the calculator is idle and has no active task.
 */
public class TileEntityProcessingCalculator extends TileEntity implements BlockSettingsHost {

    private static final int[][] HORIZONTAL = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

    private final RecipeBook book = new RecipeBook();
    private final ProcessingSettings settings = new ProcessingSettings();
    private final NetworkStore networkStore = new NetworkStore();
    private final ProcessingEngine engine = new ProcessingEngine(networkStore);

    private SccTier tier = SccTier.BASIC;
    private int syncRevision;
    private int engineCooldown;
    private int fuelCooldown;
    /** Ticks until fuel may be ordered again. */
    private int fuelWaiting;
    private TileEntity supplyTarget;
    private EnergyEndpoint supplyEnergy;
    private final NetworkEnergy networkEnergy = new NetworkEnergy();
    private int idleCooldown;
    private int activeSlot = -1;
    private long lastRunsDone = -1L;
    private ProcessingEngine.Status lastStatus = ProcessingEngine.Status.IDLE;
    private String lastMessage = "";
    private boolean worked;
    private boolean externalActive;
    /** False while the order shown here still waits for a machine. */
    private boolean externalWorking;
    private String externalStatus = "";
    private String externalMessage = "";
    private long externalDelivered;
    private long externalTarget;
    private long externalRunsDone;
    private long externalRunsPlanned;
    private long externalEtaTicks = -1L;
    private int externalStepMachines;
    private String externalMachineLines = "";
    private transient long logicHoldUntil;

    public TileEntityProcessingCalculator() {
        this(SccTier.BASIC);
    }

    public TileEntityProcessingCalculator(SccTier tier) {
        this.tier = tier == null ? SccTier.BASIC : tier;
        engine.setFluidStore(networkStore);
    }

    public SccTier tier() {
        return tier;
    }

    public void setTier(SccTier value) {
        if (value != null) {
            tier = value;
        }
    }

    public RecipeBook recipeBook() {
        return book;
    }

    public ProcessingSettings settings() {
        return settings;
    }

    public ProcessingEngine engine() {
        return engine;
    }

    /** True while a redstone signal reaches this calculator (for Lock: signal). */
    public boolean redstonePowered() {
        if (worldObj == null || worldObj.isRemote) {
            return false;
        }
        try {
            return worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public int activeSlot() {
        return activeSlot;
    }

    public int syncRevision() {
        return syncRevision;
    }

    public boolean isWorking() {
        return engine.isActive() || externalActive;
    }

    public boolean hasExternalTask() {
        return externalActive;
    }

    /** Pauses this calculator until the given world time; called by Logic Calculator calc nodes. */
    public void holdByLogic(long until) {
        logicHoldUntil = until;
    }

    /** True while a Logic Calculator keeps this calculator paused. */
    public boolean logicPaused() {
        return worldObj != null && worldObj.getTotalWorldTime() < logicHoldUntil;
    }

    /** Progress of an asynchronous order job driving the machine in front of this block. */
    public void setExternalTask(boolean working, String status, String message, long delivered, long target,
        long runsDone, long runsPlanned) {
        boolean changed = !externalActive || externalDelivered != delivered
            || externalTarget != target
            || externalRunsDone != runsDone
            || externalRunsPlanned != runsPlanned
            || !String.valueOf(status)
                .equals(externalStatus)
            || !String.valueOf(message)
                .equals(externalMessage);
        // Ownership stays true while an order job waits for a machine or works, so the window
        // shows progress and its Cancel button remains usable.
        externalActive = true;
        externalWorking = working;
        externalStatus = status == null ? "" : status;
        externalMessage = message == null ? "" : message;
        externalDelivered = delivered;
        externalTarget = target;
        externalRunsDone = runsDone;
        externalRunsPlanned = runsPlanned;
        if (changed) {
            syncRevision++;
            markDirty();
            if (working && !engine.isActive()) {
                setBlockActive(true);
            }
        }
    }

    /** Job-window detail for the active order: ETA, machine count and their names/places. */
    public void setExternalJob(long etaTicks, int stepMachines, String machineLines) {
        String lines = machineLines == null ? "" : machineLines;
        if (externalEtaTicks == etaTicks && externalStepMachines == stepMachines
            && externalMachineLines.equals(lines)) {
            return;
        }
        externalEtaTicks = etaTicks;
        externalStepMachines = Math.max(0, stepMachines);
        externalMachineLines = lines;
        syncRevision++;
        markDirty();
    }

    public long externalEtaTicks() {
        return externalEtaTicks;
    }

    public int externalStepMachines() {
        return externalStepMachines;
    }

    public String externalMachineLines() {
        return externalMachineLines == null ? "" : externalMachineLines;
    }

    public void clearExternalTask() {
        if (!externalActive && externalStatus.isEmpty()
            && externalMessage.isEmpty()
            && externalEtaTicks < 0L
            && externalStepMachines == 0
            && externalMachineLines.isEmpty()) {
            return;
        }
        externalActive = false;
        externalWorking = false;
        externalStatus = "";
        externalMessage = "";
        externalDelivered = 0L;
        externalTarget = 0L;
        externalRunsDone = 0L;
        externalRunsPlanned = 0L;
        externalEtaTicks = -1L;
        externalStepMachines = 0;
        externalMachineLines = "";
        syncRevision++;
        markDirty();
        if (!engine.isActive()) {
            setBlockActive(false);
        }
    }

    /** True when at least one task ran since the last block-state reset. */
    public boolean worked() {
        return worked;
    }

    public int facing() {
        if (worldObj == null) {
            return ForgeDirection.NORTH.ordinal();
        }
        return BlockProcessingCalculator.facingOf(worldObj.getBlockMetadata(xCoord, yCoord, zCoord));
    }

    public int targetX() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return xCoord + direction.offsetX;
    }

    public int targetY() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return yCoord + direction.offsetY;
    }

    public int targetZ() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return zCoord + direction.offsetZ;
    }

    // ---------------------------------------------------------------------------------------------
    // Machine in front and network storage
    // ---------------------------------------------------------------------------------------------

    private final class NetworkStore implements ItemStore, FluidStore {

        private NetworkView view() {
            if (worldObj == null || worldObj.isRemote) {
                return null;
            }
            try {
                return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private NetworkView readyView() {
            NetworkView current = view();
            if (current == null) {
                return null;
            }
            current.keepFresh(TileEntityProcessingCalculator.this);
            if (current.isDiscovering() && !current.readMissing()) {
                return null;
            }
            return current;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            NetworkView current = readyView();
            if (current == null || fluid == null) {
                return 0L;
            }
            try {
                Long amount = new NetworkFluids(current).list()
                    .get(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()));
                return amount == null ? 0L : amount.longValue();
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            NetworkView current = readyView();
            if (current == null || fluid == null || amount <= 0L) {
                return 0L;
            }
            try {
                return new NetworkFluids(current)
                    .drain(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            NetworkView current = readyView();
            if (current == null || fluid == null || amount <= 0L) {
                return 0L;
            }
            try {
                return new NetworkFluids(current)
                    .fill(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        @Override
        public Map<ItemKey, Long> list() {
            NetworkView current = readyView();
            return current == null ? Collections.<ItemKey, Long>emptyMap() : current.list();
        }

        @Override
        public long count(ItemKey key) {
            NetworkView current = readyView();
            return current == null || key == null ? 0L : current.count(key);
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            NetworkView current = readyView();
            return current == null ? input : current.insert(input, simulate);
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            NetworkView current = readyView();
            return current == null ? null : current.extract(key, amount, simulate);
        }
    }

    public String targetBlockName() {
        if (worldObj == null) {
            return "";
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        try {
            if (!worldObj.blockExists(xCoord, yCoord, zCoord) || !worldObj.blockExists(tx, ty, tz)) {
                return "";
            }
            Block block = worldObj.getBlock(tx, ty, tz);
            if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
                return "";
            }
            String name = Block.blockRegistry.getNameForObject(block);
            return name == null ? "" : name;
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Builds the adapter for the block in front, or null when there is no usable machine. */
    public MachineTarget machineInFront() {
        if (worldObj == null) {
            return null;
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        if (!worldObj.blockExists(xCoord, yCoord, zCoord) || !worldObj.blockExists(tx, ty, tz)) {
            return null;
        }
        try {
            Block block = worldObj.getBlock(tx, ty, tz);
            if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
                return null;
            }
            TileEntity tile = worldObj.getTileEntity(tx, ty, tz);
            if (tile == null) {
                return null;
            }
            String blockName = Block.blockRegistry.getNameForObject(block);
            int kind = MachineTargets.kindOf(block, worldObj.getBlockMetadata(tx, ty, tz), tile);
            if ("minecraft:lit_furnace".equals(blockName)) {
                // a furnace changes its block while it burns, but it is the same machine
                blockName = FurnaceMachineTarget.TYPE;
            }
            String id = "calculator:" + xCoord + "," + yCoord + "," + zCoord + ":" + blockName;
            MachineTarget target;
            if (tile instanceof TileEntityChest && block instanceof BlockChest) {
                IInventory inventory = chestContainer(tx, ty, tz, (TileEntityChest) tile, (BlockChest) block);
                int size = inventory.getSizeInventory();
                if (size < 2) {
                    return null;
                }
                int[] inputs = new int[size - 1];
                for (int i = 0; i < inputs.length; i++) {
                    inputs[i] = i;
                }
                String type = MachineTargets.typeFor(blockName, kind);
                target = new InventoryMachineTarget(
                    tile,
                    id,
                    type,
                    inventory,
                    inputs,
                    new int[0],
                    new int[] { size - 1 }).unrecognised();
            } else {
                ForgeDirection side = ForgeDirection.getOrientation(facing())
                    .getOpposite();
                target = MachineTargets.wrap(tile, id, blockName, kind, side);
            }
            return applyRouting(target, tile);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private MachineTarget applyRouting(MachineTarget target, TileEntity tile) {
        if (target == null || !settings.routingModule() || !(target instanceof InventoryMachineTarget)) {
            return target;
        }
        InventoryMachineTarget routed = (InventoryMachineTarget) target;
        SideModes sides = settings.sides();
        if (sides.manual(SideModes.ITEMS)) {
            int[] inputFaces = faces(sides, SideModes.ITEMS, SideModes.IN);
            int[] outputFaces = faces(sides, SideModes.ITEMS, SideModes.OUT);
            int[] fuelFaces = new int[6];
            int fuelCount = 0;
            for (int face = 0; face < SideModes.FACES; face++) {
                if (sides.fuel(SideModes.ITEMS, face)) {
                    fuelFaces[fuelCount++] = face;
                }
            }
            int[] fuels = new int[fuelCount];
            System.arraycopy(fuelFaces, 0, fuels, 0, fuelCount);
            routed.routeItems(
                tile instanceof ISidedInventory ? (ISidedInventory) tile : null,
                inputFaces,
                outputFaces,
                fuels);
        }
        if (sides.manual(SideModes.FLUIDS)) {
            routed.routeFluids(
                faces(sides, SideModes.FLUIDS, SideModes.IN),
                faces(sides, SideModes.FLUIDS, SideModes.OUT));
        }
        return routed;
    }

    private static int[] faces(SideModes modes, int kind, int mode) {
        int[] result = new int[SideModes.FACES];
        int count = 0;
        for (int face = 0; face < SideModes.FACES; face++) {
            int current = modes.get(kind, face);
            if (mode == SideModes.IN && (current == SideModes.IN || current == SideModes.BOTH)
                || mode == SideModes.OUT && (current == SideModes.OUT || current == SideModes.BOTH)) {
                result[count++] = face;
            }
        }
        int[] trimmed = new int[count];
        System.arraycopy(result, 0, trimmed, 0, count);
        return trimmed;
    }

    private IInventory chestContainer(int tx, int ty, int tz, TileEntityChest chest, BlockChest block) {
        int type = block.field_149956_a;
        for (int[] offset : HORIZONTAL) {
            int nx = tx + offset[0];
            int nz = tz + offset[1];
            if (!worldObj.blockExists(nx, ty, nz)) {
                continue;
            }
            Block neighbour = worldObj.getBlock(nx, ty, nz);
            if (!(neighbour instanceof BlockChest) || ((BlockChest) neighbour).field_149956_a != type) {
                continue;
            }
            TileEntity otherTile = worldObj.getTileEntity(nx, ty, nz);
            if (!(otherTile instanceof TileEntityChest) || otherTile == chest) {
                continue;
            }
            TileEntityChest other = (TileEntityChest) otherTile;
            boolean otherFirst = offset[0] + offset[1] < 0;
            TileEntityChest first = otherFirst ? other : chest;
            TileEntityChest second = otherFirst ? chest : other;
            return new InventoryLargeChest("container.chestDouble", first, second);
        }
        return chest;
    }

    private List<ProcessingEngine.Offer> machinesForFront() {
        int x = targetX();
        int y = targetY();
        int z = targetZ();
        MachineTarget target = null;
        if (engine.worksElsewhere(x, y, z)) {
            // The block was turned while its task runs: the task ends where it began.
            int[] place = engine.machinePlace();
            x = place[0];
            y = place[1];
            z = place[2];
            if (worldObj != null && worldObj.blockExists(x, y, z)) {
                target = NetworkMachines.machineAt(worldObj, engine.boundMachineId(), xCoord, yCoord, zCoord, x, y, z);
            }
        } else {
            target = machineInFront();
        }
        if (target == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList(new ProcessingEngine.Offer(target, settings, redstonePowered()).at(x, y, z));
    }

    private List<MachineTarget> presentMachines() {
        List<ProcessingEngine.Offer> offers = machinesForFront();
        if (offers.isEmpty()) {
            return Collections.emptyList();
        }
        List<MachineTarget> present = new ArrayList<MachineTarget>(offers.size());
        for (ProcessingEngine.Offer offer : offers) {
            if (offer != null && offer.target != null) {
                present.add(offer.target);
            }
        }
        return present;
    }

    public String targetMachineType() {
        MachineTarget target = machineInFront();
        if (target == null) {
            return "";
        }
        try {
            String type = target.machineType();
            return type == null ? "" : type;
        } catch (Throwable ignored) {
            return "";
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Task control
    // ---------------------------------------------------------------------------------------------

    /**
     * Starts the recipe in {@code slot} for {@code amount} net items (amount &lt;= 0 uses the batch
     * setting). Returns true only when the engine accepted the recipe.
     */
    public boolean startRecipe(int slot, long amount) {
        if (engine.isActive() || externalActive) {
            return false;
        }
        TaughtRecipe recipe = book.get(slot);
        if (recipe == null || slot >= RecipeBook.slotsFor(tier)) {
            return false;
        }
        if (amount <= 0L) {
            amount = Math.max(1, settings.batchMultiplier());
        }
        engine.setPresentMachines(presentMachines());
        engine.reset();
        engine.applySettings(settings);
        engine.setRedstonePowered(redstonePowered());
        activeSlot = slot;
        MachineTarget target = machineInFront();
        String refusal = refusalFor(target, recipe);
        if (refusal != null) {
            engine.fail(refusal);
            engineCooldown = 0;
            worked = true;
            syncRevision++;
            markDirty();
            return false;
        }
        boolean started = engine.start(recipe, amount);
        engineCooldown = 0;
        worked = started || engine.status() != ProcessingEngine.Status.IDLE;
        if (started) {
            setBlockActive(true);
        }
        syncRevision++;
        markDirty();
        return started;
    }

    private static String refusalFor(MachineTarget target, TaughtRecipe recipe) {
        if (target == null) {
            return null;
        }
        try {
            String reason = target.refusal(recipe);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public boolean cancelTask() {
        boolean changed = engine.cancel();
        if (changed) {
            syncRevision++;
            wake();
            markDirty();
        }
        return changed;
    }

    public boolean forgetRecipe(int slot) {
        if (!book.remove(tier, slot)) {
            return false;
        }
        if (activeSlot == slot && !engine.isActive()) {
            activeSlot = -1;
        }
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public void markRecipesChanged() {
        syncRevision++;
        wake();
        markDirty();
    }

    public boolean patternModule() {
        return settings.patternModule();
    }

    public boolean installModule(int bit) {
        if (!settings.installModule(bit)) {
            return false;
        }
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public boolean removeModule(int bit) {
        if (!settings.removeModule(bit)) {
            return false;
        }
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public boolean customOnly() {
        return patternModule() && !settings.alsoJei() && book.hasUsable(tier);
    }

    /**
     * Validates and stores one own recipe from a client payload (or deletes it when the tag is
     * empty). Requires the Custom Pattern Module.
     */
    public boolean saveCustomRecipe(int slot, NBTTagCompound tag) {
        if (!patternModule() || !CustomRecipeValidator.validSlot(tier, slot)) {
            return false;
        }
        if (tag == null || tag.hasNoTags()) {
            if (!book.remove(tier, slot)) {
                return false;
            }
            syncRevision++;
            wake();
            markDirty();
            return true;
        }
        TaughtRecipe recipe = CustomRecipeValidator.sanitize(tag, tier, slot, targetMachineType());
        if (recipe == null) {
            return false;
        }
        book.set(tier, slot, recipe);
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public void markSettingsChanged() {
        syncRevision++;
        wake();
        markDirty();
    }

    public void wake() {
        engineCooldown = 0;
        fuelCooldown = 0;
        idleCooldown = 0;
    }

    private void setBlockActive(boolean active) {
        if (worldObj != null && !worldObj.isRemote) {
            BlockProcessingCalculator.setActive(worldObj, xCoord, yCoord, zCoord, active);
        }
    }

    private int cooldownTicks() {
        if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
            return 1;
        }
        int ticks = tier.ticksPerOperation();
        double jobSpeed = JobAccelerators.jobSpeed(networkStore.view());
        return JobAccelerators.processingCooldown(ticks, jobSpeed);
    }

    /** The Supply Module works whether an order runs or not, as in the original. */
    private void tickSupply() {
        if (!settings.supplyModule()) {
            supplyTarget = null;
            return;
        }
        try {
            if (settings.fuelEnergy()) {
                long rate = tier.energyPerTick();
                ProcessingFuel.topUpEnergy(machineEnergy(), networkEnergy, rate <= 0L ? Integer.MAX_VALUE : rate);
            }
            if (fuelWaiting > 0) {
                fuelWaiting--;
            }
            NetworkBuilder.tick();
            if (fuelCooldown-- > 0) {
                return;
            }
            fuelCooldown = 20;
            MachineTarget front = settings.fuelItem() == null && settings.fuelFluid() == null ? null : machineInFront();
            if (front == null) {
                return;
            }
            if (settings.fuelFluid() != null) {
                ProcessingFuel.topUpFluid(front, networkStore, settings.fuelFluid(), settings.fuelFluidKeep());
            } else {
                supplyItem(front, settings.fuelItem());
            }
        } catch (RuntimeException e) {
            SccLog.warning(SccLog.Part.PROCESSING, "The Supply Module could not supply a machine", e);
            fuelCooldown = 200;
        } catch (LinkageError e) {
            SccLog.warning(SccLog.Part.PROCESSING, "The Supply Module could not supply a machine", e);
            fuelCooldown = 200;
        }
    }

    private void supplyItem(MachineTarget front, ItemKey fuel) {
        int missing = ProcessingFuel.missing(front, fuel, settings.fuelKeep());
        NetworkView view = networkStore.view();
        if (view == null || view.isDiscovering() && !view.readMissing()) {
            return;
        }
        // What a running order has set aside is not burnt.
        Long free = missing <= 0 ? null
            : OrderReservations.stockForPlanning(worldObj, view, view.list())
                .get(fuel);
        int moved = ProcessingFuel
            .topUpItem(front, networkStore, fuel, settings.fuelKeep(), free == null ? 0L : free.longValue());
        if (moved > 0 || missing <= 0 || fuelWaiting > 0) {
            return;
        }
        fuelWaiting = 600;
        if (!ProcessingOrders.activeTargets(worldObj, WorldOrderHost.networkKeyOf(view))
            .containsKey(fuel)) {
            NetworkBuilder.build(worldObj, view, xCoord, yCoord, zCoord, fuel, missing, new NetworkBuilder.Built() {

                @Override
                public void built(boolean started) {}
            });
        }
    }

    /** Energy side of the machine in front, or null; looked up again only when the machine is another one. */
    private EnergyEndpoint machineEnergy() {
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        TileEntity tile = worldObj.blockExists(tx, ty, tz) ? worldObj.getTileEntity(tx, ty, tz) : null;
        if (tile == null || tile.isInvalid()) {
            supplyTarget = null;
            return null;
        }
        if (supplyTarget != tile || worldObj.getTotalWorldTime() % 100L == 0L) {
            supplyTarget = tile;
            DistributorEndpointFactory.Probe probe = DistributorEndpointFactory.probe(
                tile,
                Block.blockRegistry.getNameForObject(worldObj.getBlock(tx, ty, tz)),
                worldObj.getBlockMetadata(tx, ty, tz),
                "supply:" + tx + "," + ty + "," + tz);
            supplyEnergy = probe == null || !probe.info.canReceive ? null : probe.endpoint;
        }
        if (supplyEnergy instanceof TickAwareEndpoint) {
            ((TickAwareEndpoint) supplyEnergy).beginTick();
        }
        return supplyEnergy;
    }

    /** The energy of the whole network, as the Stellar Distributor uses it. */
    private final class NetworkEnergy implements EnergyEndpoint {

        @Override
        public String id() {
            return "supply:network";
        }

        @Override
        public Kind kind() {
            return Kind.BATTERY;
        }

        @Override
        public long stored() {
            return SkyPower.available(worldObj, xCoord, yCoord, zCoord);
        }

        @Override
        public long capacity() {
            return Long.MAX_VALUE;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            return simulate ? amount : SkyPower.give(worldObj, xCoord, yCoord, zCoord, amount);
        }

        @Override
        public long extract(long amount, boolean simulate) {
            return SkyPower.draw(worldObj, xCoord, yCoord, zCoord, amount, simulate)
                .drawn();
        }
    }

    private void writeSupply(NBTTagCompound tag, MachineTarget front) {
        if (!settings.supplyModule()) {
            return;
        }
        if (front != null) {
            tag.setInteger(
                "fuelInside",
                settings.fuelFluid() == null ? front.hasFuelSlot() ? front.countFuelItems() : -1
                    : front.countFluid(settings.fuelFluid()));
        }
        EnergyEndpoint energy = machineEnergy();
        if (energy != null) {
            tag.setLong("feInside", energy.stored());
            tag.setLong("feRoom", energy.capacity());
        }
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        tickSupply();
        boolean engineActive = engine.isActive();
        if (!engineActive && !externalActive) {
            tickIdle();
            return;
        }
        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (!(block instanceof BlockProcessingCalculator)) {
            return;
        }
        SccTier blockTier = ((BlockProcessingCalculator) block).tier();
        if (blockTier != null && blockTier != tier) {
            setTier(blockTier);
        }
        if (!engineActive) {
            if (!externalWorking) {
                // The order may be waiting because of what lies in the machine.
                tickIdle();
            }
            return;
        }
        if (engineCooldown > 0) {
            engineCooldown--;
            return;
        }
        engineCooldown = Math.max(0, cooldownTicks() - 1);
        engine.applySettings(settings);
        engine.setRedstonePowered(redstonePowered());
        engine.setLogicPaused(logicPaused());
        try {
            // Its own chunk is loaded (the tile ticks); if the machine's chunk is unloaded,
            // leave the engine untouched and resume when that chunk comes back.
            if (!worldObj.blockExists(targetX(), targetY(), targetZ())) {
                return;
            }
            engine.tickOffers(machinesForFront());
        } catch (Throwable ignored) {
            // a foreign machine must never stop the server tick
        }
        boolean progressChanged = engine.runsDone() != lastRunsDone || engine.status() != lastStatus
            || !String.valueOf(engine.message())
                .equals(lastMessage);
        lastRunsDone = engine.runsDone();
        lastStatus = engine.status();
        lastMessage = engine.message();
        if (!engine.isActive()) {
            worked = true;
            setBlockActive(false);
            syncRevision++;
            markDirty();
            // make sure the finished/cancelled block state keeps its active flag correct
            syncActiveState();
        } else {
            setBlockActive(true);
            if (progressChanged) {
                syncRevision++;
                markDirty();
            }
        }
    }

    private void tickIdle() {
        boolean waiting = engine.pendingReturns();
        if (!settings.autoPull() && !settings.autoDrain() && !waiting) {
            return;
        }
        if (idleCooldown > 0) {
            idleCooldown--;
            return;
        }
        idleCooldown = 19;
        try {
            if (waiting && engine.flushPending()) {
                markDirty();
            }
            if (!worldObj.blockExists(targetX(), targetY(), targetZ())
                || heldByAnother(targetX(), targetY(), targetZ())) {
                return;
            }
            engine.applySettings(settings);
            List<ProcessingEngine.Offer> machines = machinesForFront();
            if (machines.isEmpty()) {
                return;
            }
            engine.tickOffers(machines);
        } catch (Throwable ignored) {
            // a foreign machine must never break the idle tick
        }
    }

    /**
     * True while a task or an order still has its work in the machine in front. Claims only live in memory, so
     * after a restart this looks at the saved tasks themselves. A neighbour that is not loaded may have one.
     */
    private boolean heldByAnother(int tx, int ty, int tz) {
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            int x = tx + direction.offsetX;
            int y = ty + direction.offsetY;
            int z = tz + direction.offsetZ;
            if (x == xCoord && y == yCoord && z == zCoord || y < 0 || y > 255) {
                continue;
            }
            if (!worldObj.blockExists(x, y, z)) {
                return true;
            }
            TileEntity tile = worldObj.getTileEntity(x, y, z);
            if (tile instanceof TileEntityProcessingCalculator) {
                TileEntityProcessingCalculator other = (TileEntityProcessingCalculator) tile;
                if (!other.engine.reservedMachineId()
                    .isEmpty() && other.faces(tx, ty, tz)) {
                    return true;
                }
            }
        }
        return ProcessingOrders.holdsMachine(worldObj, tx, ty, tz);
    }

    boolean faces(int x, int y, int z) {
        return targetX() == x && targetY() == y && targetZ() == z;
    }

    private void syncActiveState() {
        if (worldObj != null && !worldObj.isRemote) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockProcessingCalculator) {
                BlockProcessingCalculator.setActive(worldObj, xCoord, yCoord, zCoord, engine.isActive());
                worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            }
        }
    }

    /** Called by the block before it is removed: cancel and return what can be returned now. */
    public void onBroken() {
        if (!engine.isActive() && !engine.pendingReturns()) {
            return;
        }
        engine.cancel();
        List<ProcessingEngine.Offer> machines = machinesForFront();
        for (int i = 0; i < 64 && engine.isActive(); i++) {
            try {
                engine.tickOffers(machines);
            } catch (Throwable ignored) {
                break;
            }
        }
        if (engine.pendingReturns()) {
            engine.flushPending();
        }
        if (engine.pendingReturns() && worldObj != null && !worldObj.isRemote) {
            Map<ItemKey, Long> remaining = engine.pendingItems();
            for (Map.Entry<ItemKey, Long> entry : remaining.entrySet()) {
                long count = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                while (count > 0L) {
                    int chunk = (int) Math.min(64L, count);
                    ItemStack stack = entry.getKey()
                        .toStack(chunk);
                    count -= chunk;
                    if (WrenchDrops.record(stack)) {
                        continue;
                    }
                    worldObj.spawnEntityInWorld(
                        new EntityItem(worldObj, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, stack));
                }
            }
            engine.clearPendingReturns();
        }
        syncRevision++;
    }

    // ---------------------------------------------------------------------------------------------
    // NBT and window sync
    // ---------------------------------------------------------------------------------------------

    /** Writes settings and all 30 recipe slots; used for tile NBT, item drops and upgrades. */
    public NBTTagCompound captureState() {
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound settingsTag = new NBTTagCompound();
        settings.writeToNBT(settingsTag);
        tag.setTag("settings", settingsTag);
        book.writeToNBT(tag);
        tag.setInteger("activeSlot", activeSlot);
        return tag;
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (settings.isDefault() && activeSlot < 0
            && book.allStored()
                .isEmpty()
            && book.pendingCount() == 0) {
            return null;
        }
        return captureState();
    }

    @Override
    public void applySettings(NBTTagCompound tag) {
        applyState(tag);
    }

    @Override
    public void writeSettingsToItem(ItemStack stack) {
        NBTTagCompound tag = captureSettings();
        stack.setTagCompound(tag == null ? null : (NBTTagCompound) tag.copy());
    }

    @Override
    public NBTTagCompound settingsFromItem(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root.hasKey("settings", 10) || root.hasKey("recipes", 9) || root.hasKey("activeSlot")) {
            return (NBTTagCompound) root.copy();
        }
        return BlockSettings.settingsOfItem(stack);
    }

    /** Reads settings and recipes from a captured state (tile NBT or item stack). */
    public void applyState(NBTTagCompound tag) {
        if (tag == null) {
            settings.reset();
            book.clear();
            activeSlot = -1;
            return;
        }
        if (tag.hasKey("settings", 10)) {
            settings.readFromNBT(tag.getCompoundTag("settings"));
        } else {
            settings.readFromNBT(null);
        }
        if (tag.hasKey("recipes", 9)) {
            book.readFromNBT(tag);
        } else {
            book.clear();
        }
        activeSlot = tag.hasKey("activeSlot") ? tag.getInteger("activeSlot") : -1;
        syncRevision++;
        markDirty();
    }

    public void readSettingsFromStack(ItemStack stack) {
        applyState(stack == null || !stack.hasTagCompound() ? null : stack.getTagCompound());
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagCompound state = captureState();
        tag.setTag("settings", state.getCompoundTag("settings"));
        if (state.hasKey("recipes", 9)) {
            tag.setTag("recipes", state.getTag("recipes"));
        }
        tag.setInteger("activeSlot", activeSlot);
        if (engine.isActive() || engine.recipe() != null
            || engine.pendingReturns()
            || engine.foreignReport() != null && !engine.foreignReport()
                .isEmpty()) {
            tag.setTag("engine", engine.writeToNBT());
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        applyState(tag);
        if (tag != null && tag.hasKey("engine", 10)) {
            engine.readFromNBT(tag.getCompoundTag("engine"));
            if (engine.isActive()) {
                worked = true;
            }
            syncRevision++;
        }
    }

    /** Server-to-window snapshot: settings, tier, machine, visible recipes and task progress. */
    public NBTTagCompound syncTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("tier", tier.id());
        tag.setInteger("facing", facing());
        tag.setString("targetBlock", targetBlockName());
        String machineType = targetMachineType();
        tag.setString("machineType", machineType == null ? "" : machineType);
        MachineTarget front = machineInFront();
        writeSupply(tag, front);
        if (front instanceof StructuredTarget) {
            StructuredTarget structured = (StructuredTarget) front;
            String structureBlock = structured.structureBlockName();
            String structureState = structured.structureStateKey();
            tag.setString("structureBlock", structureBlock == null ? "" : structureBlock);
            tag.setString("structureState", structureState == null ? "" : structureState);
            NBTTagList parts = new NBTTagList();
            List<StructuredTarget.StructureLine> lines = structured.structureLines();
            if (lines != null) {
                for (StructuredTarget.StructureLine line : lines) {
                    if (line == null || line.role == null) {
                        continue;
                    }
                    NBTTagCompound single = new NBTTagCompound();
                    single.setString("role", line.role.id());
                    single.setInteger("number", line.number);
                    single.setInteger("x", line.x);
                    single.setInteger("y", line.y);
                    single.setInteger("z", line.z);
                    single.setBoolean("usable", line.usable);
                    single.setBoolean("me", line.me);
                    single.setBoolean("voided", line.voided);
                    single.setBoolean("crafting", line.crafting);
                    parts.appendTag(single);
                }
            }
            tag.setTag("structureParts", parts);
        } else {
            tag.setString("structureBlock", "");
            tag.setString("structureState", "");
            tag.setTag("structureParts", new NBTTagList());
        }
        NBTTagCompound settingsTag = new NBTTagCompound();
        settings.writeToNBT(settingsTag);
        tag.setTag("settings", settingsTag);
        // Visible recipes only: a lower tier never shows recipes it cannot use.
        int limit = RecipeBook.slotsFor(tier);
        RecipeBook visible = new RecipeBook();
        for (int slot = 0; slot < limit; slot++) {
            TaughtRecipe recipe = book.get(slot);
            if (recipe != null) {
                visible.set(SccTier.SINGULARITY, slot, recipe);
            }
        }
        NBTTagCompound visibleTag = new NBTTagCompound();
        visible.writeToNBT(visibleTag);
        tag.setTag("recipes", visibleTag.getTagList("recipes", 10));
        boolean external = externalActive && !engine.isActive();
        tag.setInteger("activeSlot", external ? -1 : activeSlot);
        tag.setBoolean("working", isWorking());
        if (external) {
            tag.setString("status", externalStatus);
            tag.setString("message", externalMessage);
            tag.setLong("target", externalTarget);
            tag.setLong("delivered", externalDelivered);
            tag.setLong("runsPlanned", externalRunsPlanned);
            tag.setLong("runsDone", externalRunsDone);
            tag.setLong("etaTicks", externalEtaTicks);
            tag.setInteger("stepMachines", externalStepMachines);
            tag.setString("machineLines", externalMachineLines);
            tag.setString("recipeId", "");
            tag.setString("problemItem", "");
        } else {
            tag.setString(
                "status",
                engine.status()
                    .name());
            String message = engine.message();
            tag.setString("message", message == null ? "" : message);
            tag.setString(
                "problemItem",
                engine.problemItem() == null ? ""
                    : engine.problemItem()
                        .toString());
            tag.setLong("target", engine.targetAmount());
            tag.setLong("delivered", engine.delivered());
            tag.setLong("runsPlanned", engine.runsPlanned());
            tag.setLong("runsDone", engine.runsDone());
            tag.setString(
                "recipeId",
                engine.recipe() == null ? ""
                    : engine.recipe()
                        .id());
        }
        tag.setInteger("revision", syncRevision);
        return tag;
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        tag.setInteger("syncRevision", syncRevision);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt == null) {
            return;
        }
        NBTTagCompound tag = pkt.func_148857_g();
        if (tag != null) {
            readFromNBT(tag);
            if (worldObj != null && worldObj.isRemote) {
                worldObj.markBlockRangeForRenderUpdate(
                    xCoord - 1,
                    yCoord - 1,
                    zCoord - 1,
                    xCoord + 1,
                    yCoord + 1,
                    zCoord + 1);
            }
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj == null) {
            return;
        }
        if (!worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
        // While its chunk is loading the block may not be asked for; updateEntity learns the tier then.
        if (worldObj.blockExists(xCoord, yCoord, zCoord)) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockProcessingCalculator) {
                setTier(((BlockProcessingCalculator) block).tier());
            }
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }
}
