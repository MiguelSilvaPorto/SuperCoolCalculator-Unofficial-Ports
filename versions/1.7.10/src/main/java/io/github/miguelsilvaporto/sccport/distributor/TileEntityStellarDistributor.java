/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Distributor block entity, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * StellarDistributorBlockEntity. The pure power/classification rules live in
 * DistributorEngine/DistributorClassifier; this class owns the world scan, links, modules and
 * the window data.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.ControllerEnergy;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.gear.GearWirelessCharging;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.processing.DistributorClassifier;
import io.github.miguelsilvaporto.sccport.processing.DistributorEndpoint;
import io.github.miguelsilvaporto.sccport.processing.DistributorEngine;
import io.github.miguelsilvaporto.sccport.processing.EnergyInfo;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;

/** Tile entity of all six Stellar Distributor tiers. */
public class TileEntityStellarDistributor extends TileEntity implements IInventory, BlockSettingsHost {

    public static final int SLOT_RANGE = 0;
    public static final int SLOT_FE = 1;
    public static final int SLOT_SOURCE = 2;
    public static final int SLOT_CHARGING = 3;
    public static final int SLOTS = 4;

    public static final int MAX_LINKS = 1024;
    public static final int SHOWN = 200;
    public static final int[] RESERVES = { 0, 10, 25, 50, 75 };

    private static final int RESCAN = 100;
    private static final int PUBLISH_EVERY = 20;
    private static final long UNLIMITED_BUDGET = 2305843009213693951L;

    private static final class Target {

        final DistributorPos pos;
        final DistributorEndpoint endpoint;
        final String blockName;
        final int meta;
        final int loss;
        final int linkIndex;

        Target(DistributorPos pos, DistributorEndpoint endpoint, String blockName, int meta, int loss, int linkIndex) {
            this.pos = pos;
            this.endpoint = endpoint;
            this.blockName = blockName;
            this.meta = meta;
            this.loss = loss;
            this.linkIndex = linkIndex;
        }
    }

    private static final class RawHit {

        final int dim;
        final DistributorPos pos;
        final TileEntity tile;
        final String blockName;
        final int meta;

        RawHit(int dim, int x, int y, int z, TileEntity tile, String blockName, int meta) {
            this.dim = dim;
            this.pos = new DistributorPos(dim, x, y, z);
            this.tile = tile;
            this.blockName = blockName;
            this.meta = meta;
        }
    }

    private static final class ChargeResult {

        long drawn;
        int players;
    }

    private final class ChargeDraw implements GearWirelessCharging.EnergyDraw {

        private final long limit;
        private long drawn;

        ChargeDraw(long limit) {
            this.limit = Math.max(0L, limit);
        }

        @Override
        public long draw(long amount, boolean simulate) {
            if (amount <= 0L || worldObj == null) {
                return 0L;
            }
            long allowed = Math.min(amount, Math.max(0L, limit - drawn));
            if (allowed <= 0L) {
                return 0L;
            }
            long got = SkyPower
                .draw(
                    worldObj,
                    xCoord,
                    yCoord,
                    zCoord,
                    allowed,
                    simulate,
                    io.github.miguelsilvaporto.sccport.controller.PowerGroups.DISTRIBUTOR)
                .drawn();
            got = Math.min(allowed, Math.max(0L, got));
            if (!simulate) {
                drawn += got;
            }
            return got;
        }

        @Override
        public void giveBack(long amount) {
            if (amount <= 0L || drawn <= 0L || worldObj == null) {
                return;
            }
            long back = Math.min(amount, drawn);
            long accepted = SkyPower.giveBack(
                worldObj,
                xCoord,
                yCoord,
                zCoord,
                back,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.DISTRIBUTOR);
            drawn = Math.max(0L, drawn - Math.min(back, Math.max(0L, accepted)));
        }
    }

    /** The SCC network's own power as an engine source at this distributor. */
    private final class NetworkEnergyEndpoint implements EnergyEndpoint {

        @Override
        public String id() {
            return "scc:distributor_network";
        }

        @Override
        public Kind kind() {
            return Kind.BATTERY;
        }

        @Override
        public long stored() {
            return Long.MAX_VALUE / 4L;
        }

        @Override
        public long capacity() {
            return Long.MAX_VALUE / 4L;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            if (amount <= 0L || worldObj == null) {
                return 0L;
            }
            if (simulate) {
                return amount;
            }
            return Math.max(
                0L,
                Math.min(
                    amount,
                    SkyPower.giveBack(
                        worldObj,
                        xCoord,
                        yCoord,
                        zCoord,
                        amount,
                        io.github.miguelsilvaporto.sccport.controller.PowerGroups.DISTRIBUTOR)));
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (amount <= 0L || worldObj == null) {
                return 0L;
            }
            return Math.max(
                0L,
                Math.min(
                    amount,
                    SkyPower
                        .draw(
                            worldObj,
                            xCoord,
                            yCoord,
                            zCoord,
                            amount,
                            simulate,
                            io.github.miguelsilvaporto.sccport.controller.PowerGroups.DISTRIBUTOR)
                        .drawn()));
        }
    }

    private final DistributorEngine engine = new DistributorEngine(DistributorConfig.policy());
    private final NetworkEnergyEndpoint networkEndpoint = new NetworkEnergyEndpoint();
    private final DistributorEndpoint networkEntry = new DistributorEndpoint(
        "network:source",
        "network_source",
        "scc",
        networkEndpoint,
        new EnergyInfo("scc:network", "network_source", "NetworkEnergySource", false, true, false, false, false, null),
        false,
        0,
        true);

    private SccTier tier = SccTier.BASIC;
    private final ItemStack[] modules = new ItemStack[SLOTS];
    private boolean linked;
    private boolean batteries;
    private int reserve;

    private final LinkedHashSet<DistributorPos> links = new LinkedHashSet<DistributorPos>();
    private final LinkedHashSet<DistributorPos> excluded = new LinkedHashSet<DistributorPos>();

    private boolean dirty = true;
    private long lastScan = Long.MIN_VALUE;
    private long lastPublish = Long.MIN_VALUE;
    private int lastSyncHash;
    private int lastActiveMeta = -1;
    private boolean active;

    private final List<DistributorEndpoint> engineInput = new ArrayList<DistributorEndpoint>();
    private final List<Target> targets = new ArrayList<Target>();
    private final List<DistributorRow> skippedRows = new ArrayList<DistributorRow>();
    private List<DistributorRow> rows = Collections.emptyList();
    private long lastEngineTick = Long.MIN_VALUE;

    // Values shown in the window and synced to clients.
    private int syncedRange = 16;
    private long syncedRate;
    private int syncedMaxTargets = 16;
    private long deliveredPerTick;
    private boolean announced;
    private long drawnPerTick;
    private int playersCharged;
    private int state = DistributorRow.STATE_IDLE;
    private int feTargetCount;
    private int powerCostSynced = 400;
    private int linkCountSynced;
    private int excludedCountSynced;
    private boolean overLimitSynced;
    private int shownSupplied;
    private int shownSkipped;
    private int shownSources;

    public TileEntityStellarDistributor() {
        syncDefaults();
    }

    public TileEntityStellarDistributor(SccTier tier) {
        this.tier = tier == null ? SccTier.BASIC : tier;
        syncDefaults();
    }

    private void syncDefaults() {
        syncedRange = computeRange();
        syncedRate = DistributorConfig.rate(tier);
        syncedMaxTargets = DistributorConfig.maxTargets(tier);
        powerCostSynced = Math.max(0, DistributorConfig.baseCost());
    }

    public SccTier tier() {
        return tier == null ? SccTier.BASIC : tier;
    }

    // ---------------------------------------------------------------------------------------
    // Inventory (four module slots)
    // ---------------------------------------------------------------------------------------

    public static boolean fits(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        switch (slot) {
            case SLOT_RANGE:
                return stack.getItem() == TierItems.RANGE_UPGRADE || stack.getItem() == TierItems.INFINITE_RANGE_UPGRADE
                    || stack.getItem() == TierItems.DIMENSIONAL_UPGRADE;
            case SLOT_FE:
                return stack.getItem() == DistributorItems.FE_MODULE;
            case SLOT_SOURCE:
                return stack.getItem() == DistributorItems.SOURCE_MODULE;
            case SLOT_CHARGING:
                return stack.getItem() == DistributorItems.CHARGING_MODULE;
            default:
                return false;
        }
    }

    public static int slotLimit(int slot) {
        return slot == SLOT_RANGE ? 8 : 1;
    }

    public ItemStack module(int slot) {
        return slot >= 0 && slot < SLOTS ? modules[slot] : null;
    }

    public boolean hasModule(int slot) {
        return module(slot) != null;
    }

    @Override
    public int getSizeInventory() {
        return SLOTS;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot >= 0 && slot < SLOTS ? modules[slot] : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        if (slot < 0 || slot >= SLOTS || modules[slot] == null || count <= 0) {
            return null;
        }
        ItemStack stack = modules[slot];
        if (stack.stackSize <= count) {
            modules[slot] = null;
            modulesChanged();
            return stack;
        }
        ItemStack split = stack.splitStack(count);
        modulesChanged();
        return split;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return null;
        }
        ItemStack stack = modules[slot];
        modules[slot] = null;
        return stack;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        modules[slot] = stack;
        modulesChanged();
    }

    @Override
    public String getInventoryName() {
        return "container.stellar_distributor";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (player == null || worldObj == null) {
            return false;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return false;
        }
        return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D * 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return fits(slot, stack);
    }

    private void modulesChanged() {
        if (worldObj != null && !worldObj.isRemote && dirty == false) {
            // Scan again on the next tick and send the new state at once.
            lastPublish = Long.MIN_VALUE;
        }
        dirty = true;
        markDirty();
    }

    /** Drops every module stack at this block, used by the block's breakBlock. */
    public void dropModules(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = modules[i];
            if (stack == null) {
                continue;
            }
            modules[i] = null;
            if (WrenchDrops.record(stack)) {
                continue;
            }
            EntityItem item = new EntityItem(
                world,
                x + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.5D,
                y + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.5D,
                z + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.5D,
                stack.copy());
            world.spawnEntityInWorld(item);
        }
        markDirty();
    }

    // ---------------------------------------------------------------------------------------
    // Settings and range
    // ---------------------------------------------------------------------------------------

    @Override
    public NBTTagCompound captureSettings() {
        if (!linked && !batteries && reserve == 0 && links.isEmpty() && excluded.isEmpty()) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        if (linked) {
            tag.setBoolean("Linked", true);
        }
        if (batteries) {
            tag.setBoolean("Batteries", true);
        }
        if (reserve != 0) {
            tag.setInteger("Reserve", reserve);
        }
        if (!links.isEmpty()) {
            tag.setTag("Links", writePosList(links));
        }
        if (!excluded.isEmpty()) {
            tag.setTag("Excluded", writePosList(excluded));
        }
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        NBTTagCompound tag = settings == null ? new NBTTagCompound() : settings;
        linked = tag.getBoolean("Linked");
        batteries = tag.getBoolean("Batteries");
        reserve = clampReserve(tag.getInteger("Reserve"));
        links.clear();
        readPosList(tag.getTagList("Links", 10), links);
        excluded.clear();
        readPosList(tag.getTagList("Excluded", 10), excluded);
        dirty = true;
        lastScan = Long.MIN_VALUE;
        lastPublish = Long.MIN_VALUE;
        targets.clear();
        skippedRows.clear();
        engineInput.clear();
        rows = Collections.emptyList();
        markDirty();
    }

    public boolean linkedMode() {
        return linked;
    }

    public boolean includeBatteries() {
        return batteries;
    }

    public int reserve() {
        return reserve;
    }

    public int range() {
        if (worldObj != null && worldObj.isRemote) {
            return syncedRange;
        }
        return computeRange();
    }

    public int computeRange() {
        ItemStack stack = modules[SLOT_RANGE];
        if (stack == null || stack.getItem() == null) {
            return 16;
        }
        if (stack.getItem() == TierItems.INFINITE_RANGE_UPGRADE) {
            return -1;
        }
        if (stack.getItem() == TierItems.DIMENSIONAL_UPGRADE) {
            return -2;
        }
        if (stack.getItem() == TierItems.RANGE_UPGRADE) {
            int count = Math.max(1, Math.min(8, stack.stackSize));
            return count * 32;
        }
        return 16;
    }

    public int maxTargets() {
        if (worldObj != null && worldObj.isRemote) {
            return syncedMaxTargets;
        }
        return DistributorConfig.maxTargets(tier());
    }

    public long rate() {
        if (worldObj != null && worldObj.isRemote) {
            return syncedRate;
        }
        return DistributorConfig.rate(tier());
    }

    public void wake() {
        dirty = true;
        lastScan = Long.MIN_VALUE;
        lastPublish = Long.MIN_VALUE;
    }

    private void markSettingsChanged() {
        dirty = true;
        lastScan = Long.MIN_VALUE;
        lastPublish = Long.MIN_VALUE;
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    public void setLinkedMode(boolean value) {
        if (linked != value) {
            linked = value;
            markSettingsChanged();
        }
    }

    public void toggleLinkedMode() {
        linked = !linked;
        markSettingsChanged();
    }

    public void setIncludeBatteries(boolean value) {
        if (batteries != value) {
            batteries = value;
            markSettingsChanged();
        }
    }

    public void cycleReserve() {
        int next = 0;
        for (int i = 0; i < RESERVES.length; i++) {
            if (RESERVES[i] == reserve) {
                next = RESERVES[(i + 1) % RESERVES.length];
                break;
            }
        }
        reserve = next;
        markSettingsChanged();
    }

    public Set<DistributorPos> links() {
        return Collections.unmodifiableSet(links);
    }

    public Set<DistributorPos> excluded() {
        return Collections.unmodifiableSet(excluded);
    }

    public int linkCount() {
        return worldObj != null && worldObj.isRemote ? linkCountSynced : links.size();
    }

    public int excludedCount() {
        return worldObj != null && worldObj.isRemote ? excludedCountSynced : excluded.size();
    }

    public boolean hasLink(DistributorPos pos) {
        return pos != null && links.contains(pos);
    }

    public boolean isExcluded(DistributorPos pos) {
        return pos != null && excluded.contains(pos);
    }

    public boolean addLink(DistributorPos pos) {
        if (pos == null || links.contains(pos)) {
            return true;
        }
        if (links.size() >= MAX_LINKS) {
            return false;
        }
        links.add(pos);
        markSettingsChanged();
        return true;
    }

    public boolean removeLink(DistributorPos pos) {
        if (pos == null || !links.remove(pos)) {
            return false;
        }
        markSettingsChanged();
        return true;
    }

    public boolean toggleExcluded(DistributorPos pos) {
        if (pos == null) {
            return false;
        }
        if (excluded.remove(pos)) {
            markSettingsChanged();
            return false;
        }
        if (excluded.size() >= MAX_LINKS) {
            markSettingsChanged();
            return true;
        }
        excluded.add(pos);
        markSettingsChanged();
        return true;
    }

    public boolean unlinkIndex(int index, int check) {
        if (index < 0 || index >= links.size()) {
            return false;
        }
        List<DistributorPos> snapshot = new ArrayList<DistributorPos>(links);
        DistributorPos pos = snapshot.get(index);
        if (pos.check() != (check & 0xFFFF)) {
            return false;
        }
        if (!links.remove(pos)) {
            return false;
        }
        markSettingsChanged();
        return true;
    }

    public void clearLinks() {
        if (!links.isEmpty()) {
            links.clear();
            markSettingsChanged();
        }
    }

    public void clearExcluded() {
        if (!excluded.isEmpty()) {
            excluded.clear();
            markSettingsChanged();
        }
    }

    public boolean inRange(DistributorPos pos) {
        if (pos == null || worldObj == null) {
            return false;
        }
        int range = range();
        int dim = dimension(worldObj);
        if (pos.dim != dim) {
            return range == -2;
        }
        if (range == -1 || range == -2) {
            return true;
        }
        return Math.abs(pos.x - xCoord) <= range && Math.abs(pos.y - yCoord) <= range
            && Math.abs(pos.z - zCoord) <= range;
    }

    // ---------------------------------------------------------------------------------------
    // Server tick
    // ---------------------------------------------------------------------------------------

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        try {
            long now = worldObj.getTotalWorldTime();
            boolean rescan = dirty || lastScan == Long.MIN_VALUE || now - lastScan >= RESCAN || now < lastScan;
            if (rescan) {
                scan();
                lastScan = now;
                dirty = false;
                lastPublish = Long.MIN_VALUE;
            }
            tickPower(now);
            boolean publishNow = rescan || lastPublish == Long.MIN_VALUE
                || now - lastPublish >= PUBLISH_EVERY
                || now < lastPublish;
            if (publishNow) {
                publish(now, rescan || lastPublish == Long.MIN_VALUE);
                lastPublish = now;
            }
        } catch (Throwable ignored) {
            // A foreign block entity or an unloading chunk must never crash the server tick.
        }
    }

    /** The controller keeps the distributors off while power is short. */
    private boolean switchedOff() {
        NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        return view != null && view.isShed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.DISTRIBUTOR);
    }

    private void tickPower(long now) {
        boolean hasFE = moduleIs(SLOT_FE, DistributorItems.FE_MODULE);
        boolean hasCharging = moduleIs(SLOT_CHARGING, DistributorItems.CHARGING_MODULE);
        boolean hasSource = moduleIs(SLOT_SOURCE, DistributorItems.SOURCE_MODULE);
        deliveredPerTick = 0L;
        drawnPerTick = 0L;
        if (!hasFE && !hasCharging && !hasSource) {
            state = DistributorRow.STATE_NO_MODULE;
            playersCharged = 0;
            setActiveMeta(false);
            return;
        }
        if (!networkOnline() || switchedOff()) {
            state = DistributorRow.STATE_OFFLINE;
            setActiveMeta(false);
            return;
        }
        if (reserve > 0 && networkBelowReserve()) {
            state = DistributorRow.STATE_RESERVE;
            setActiveMeta(false);
            return;
        }
        if (!hasFE && !hasCharging) {
            state = DistributorRow.STATE_NO_TARGETS;
            setActiveMeta(false);
            return;
        }
        long budget = budgetPerTick();
        long used = 0L;
        boolean worked = false;
        if (hasFE && !targets.isEmpty() && !engineInput.isEmpty()) {
            long delivered = engine.tick(engineInput, budget);
            deliveredPerTick = delivered;
            if (delivered > 0L && !announced) {
                announced = io.github.miguelsilvaporto.sccport.achievement.SccAchievements
                    .awardNear(worldObj, xCoord, yCoord, zCoord, "distributor");
            }
            drawnPerTick = Math.max(0L, engine.lastDrawn());
            lastEngineTick = now;
            used = Math.min(budget, drawnPerTick);
            worked = delivered > 0L || drawnPerTick > 0L;
        } else if (!hasFE) {
            deliveredPerTick = 0L;
            drawnPerTick = 0L;
        }
        if (hasCharging) {
            if (now % 5L == 0L) {
                long left = budget == UNLIMITED_BUDGET ? (Long.MAX_VALUE / 4L) : Math.max(0L, budget - used);
                if (left > 0L) {
                    ChargeResult charged = chargePlayers(left);
                    drawnPerTick += charged.drawn;
                    used += charged.drawn;
                    playersCharged = charged.players;
                    worked = worked || charged.drawn > 0L || charged.players > 0;
                } else {
                    playersCharged = 0;
                }
            }
        } else {
            playersCharged = 0;
        }
        if (worked) {
            state = DistributorRow.STATE_WORKING;
        } else if (!hasFE && !hasCharging) {
            state = DistributorRow.STATE_NO_TARGETS;
        } else if (hasFE && targets.isEmpty() && !hasCharging) {
            state = DistributorRow.STATE_NO_TARGETS;
        } else if (!networkHasPower()) {
            state = DistributorRow.STATE_NO_POWER;
        } else {
            state = DistributorRow.STATE_IDLE;
        }
        setActiveMeta(worked);
    }

    private boolean moduleIs(int slot, Object expected) {
        ItemStack stack = modules[slot];
        return stack != null && stack.getItem() == expected;
    }

    private long budgetPerTick() {
        long configured = DistributorConfig.rate(tier());
        return configured <= 0L ? UNLIMITED_BUDGET : configured;
    }

    private void setActiveMeta(boolean wanted) {
        active = wanted;
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        try {
            int meta = wanted ? BlockStellarDistributor.META_ACTIVE : 0;
            if (lastActiveMeta == meta) {
                return;
            }
            if (worldObj.getBlock(xCoord, yCoord, zCoord) instanceof BlockStellarDistributor) {
                if (worldObj.getBlockMetadata(xCoord, yCoord, zCoord) != meta) {
                    worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, meta, 2);
                }
                lastActiveMeta = meta;
            }
        } catch (Throwable ignored) {
            // Never let a render update break the server tick.
        }
    }

    private boolean networkOnline() {
        if (worldObj == null) {
            return false;
        }
        if (!ControllerConfig.get()
            .power()) {
            return true;
        }
        NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        if (view == null) {
            return false;
        }
        List<ControllerEnergy> controllers = SkyPower.collectControllers(worldObj, view);
        if (!controllers.isEmpty()) {
            for (NetworkView.Site site : view.sites()) {
                if (!worldObj.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = worldObj.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityCalculatorController
                    && ((TileEntityCalculatorController) tile).isOnline()) {
                    return true;
                }
            }
            return false;
        }
        return !ControllerHooks.batteries(worldObj, view)
            .isEmpty();
    }

    private boolean networkHasPower() {
        if (worldObj == null) {
            return false;
        }
        try {
            return SkyPower.available(worldObj, xCoord, yCoord, zCoord) > 0L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private long[] networkStats() {
        long stored = 0L;
        long capacity = 0L;
        if (worldObj == null) {
            return new long[] { 0L, 0L };
        }
        NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        if (view == null) {
            return new long[] { 0L, 0L };
        }
        Set<TileEntityCalculatorController> seen = Collections
            .newSetFromMap(new IdentityHashMap<TileEntityCalculatorController, Boolean>());
        for (NetworkView.Site site : view.sites()) {
            if (!worldObj.blockExists(site.x(), site.y(), site.z())) {
                continue;
            }
            TileEntity tile = worldObj.getTileEntity(site.x(), site.y(), site.z());
            if (tile instanceof TileEntityCalculatorController && seen.add((TileEntityCalculatorController) tile)) {
                ControllerEnergy energy = ((TileEntityCalculatorController) tile).energy();
                stored = saturatedAdd(stored, Math.max(0L, energy.stored()));
                capacity = saturatedAdd(capacity, Math.max(0L, energy.capacity()));
            }
        }
        for (BatteryPool.Entry entry : ControllerHooks.batteries(worldObj, view)) {
            if (entry == null || entry.endpoint() == null) {
                continue;
            }
            stored = saturatedAdd(
                stored,
                Math.max(
                    0L,
                    entry.endpoint()
                        .stored()));
            capacity = saturatedAdd(
                capacity,
                Math.max(
                    0L,
                    entry.endpoint()
                        .capacity()));
        }
        return new long[] { stored, capacity };
    }

    private boolean networkBelowReserve() {
        if (reserve <= 0) {
            return false;
        }
        long[] stats = networkStats();
        if (stats[1] <= 0L) {
            return false;
        }
        return stats[0] < stats[1] * (reserve / 100.0D);
    }

    private static long saturatedAdd(long a, long b) {
        if (b <= 0L) {
            return a;
        }
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }

    private ChargeResult chargePlayers(long budget) {
        ChargeResult result = new ChargeResult();
        if (worldObj == null || budget <= 0L) {
            return result;
        }
        int range = computeRange();
        List<World> worlds = new ArrayList<World>();
        if (range == -2) {
            World[] all = DimensionManager.getWorlds();
            if (all != null) {
                for (World world : all) {
                    if (world != null) {
                        worlds.add(world);
                    }
                }
            }
        } else {
            worlds.add(worldObj);
        }
        for (World world : worlds) {
            if (world == null || world.playerEntities == null) {
                continue;
            }
            for (Object each : world.playerEntities) {
                if (result.drawn >= budget) {
                    return result;
                }
                if (!(each instanceof EntityPlayer)) {
                    continue;
                }
                EntityPlayer player = (EntityPlayer) each;
                if (player.isDead || !player.isEntityAlive()) {
                    continue;
                }
                if (range >= 0 && !playerInCube(player, range)) {
                    continue;
                }
                List<ItemStack> stacks = new ArrayList<ItemStack>();
                if (player.inventory != null) {
                    if (player.inventory.armorInventory != null) {
                        for (ItemStack stack : player.inventory.armorInventory) {
                            stacks.add(stack);
                        }
                    }
                    if (player.inventory.mainInventory != null) {
                        for (ItemStack stack : player.inventory.mainInventory) {
                            stacks.add(stack);
                        }
                    }
                }
                ChargeDraw draw = new ChargeDraw(budget - result.drawn);
                int charged = GearWirelessCharging.chargePass(stacks, draw);
                result.drawn += draw.drawn;
                if (charged > 0) {
                    result.players++;
                }
            }
        }
        return result;
    }

    private boolean playerInCube(EntityPlayer player, int range) {
        if (player.dimension != dimension(worldObj)) {
            return false;
        }
        double dx = Math.abs(player.posX - (xCoord + 0.5D));
        double dy = Math.abs(player.posY - (yCoord + 0.5D));
        double dz = Math.abs(player.posZ - (zCoord + 0.5D));
        return dx <= range + 0.5D && dy <= range + 0.5D && dz <= range + 0.5D;
    }

    // ---------------------------------------------------------------------------------------
    // World scan
    // ---------------------------------------------------------------------------------------

    private void scan() {
        targets.clear();
        skippedRows.clear();
        engineInput.clear();
        engineInput.add(networkEntry);
        engine.setIncludeBatteries(batteries);
        if (worldObj == null) {
            return;
        }
        int range = computeRange();
        int max = DistributorConfig.maxTargets(tier());
        int dim = dimension(worldObj);
        EnergyPolicy policy = DistributorConfig.policy();
        if (linked) {
            scanLinked(range, dim, max, policy);
        } else {
            scanArea(range, dim, max, policy);
        }
        if (targets.isEmpty()) {
            lastEngineTick = Long.MIN_VALUE;
        }
    }

    private void scanLinked(int range, int currentDim, int max, EnergyPolicy policy) {
        int index = 0;
        for (DistributorPos pos : links) {
            int linkIndex = index++;
            int check = pos.check();
            World targetWorld = worldForDim(pos.dim);
            if (targetWorld == null) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_UNLOADED,
                        0,
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        "minecraft:air",
                        0,
                        "chunk not loaded - the distributor never loads chunks",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            if (!inRangeFor(pos, range, currentDim)) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_RANGE,
                        lossTo(pos.dim, pos.x, pos.y, pos.z, range, currentDim),
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        blockNameAt(targetWorld, pos.x, pos.y, pos.z),
                        metaAt(targetWorld, pos.x, pos.y, pos.z),
                        "outside the distributor's range",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            if (!targetWorld.blockExists(pos.x, pos.y, pos.z)) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_UNLOADED,
                        lossTo(pos.dim, pos.x, pos.y, pos.z, range, currentDim),
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        "minecraft:air",
                        0,
                        "chunk not loaded - the distributor never loads chunks",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            Block block = targetWorld.getBlock(pos.x, pos.y, pos.z);
            int meta = targetWorld.getBlockMetadata(pos.x, pos.y, pos.z);
            String blockName = registryBlockName(block);
            TileEntity tile = targetWorld.getTileEntity(pos.x, pos.y, pos.z);
            if (isOwn(block, tile)) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_OWN,
                        lossTo(pos.dim, pos.x, pos.y, pos.z, range, currentDim),
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        blockName,
                        meta,
                        "SCC block - never supplied",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            if (tile == null) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_NO_FE,
                        lossTo(pos.dim, pos.x, pos.y, pos.z, range, currentDim),
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        blockName,
                        meta,
                        "takes no FE on any side",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            DistributorEndpointFactory.Probe probe = DistributorEndpointFactory
                .probe(tile, blockName, meta, idFor(pos, blockName, meta));
            if (probe == null) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_NO_FE,
                        lossTo(pos.dim, pos.x, pos.y, pos.z, range, currentDim),
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        blockName,
                        meta,
                        "takes no FE on any side",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            int loss = lossTo(pos.dim, pos.x, pos.y, pos.z, range, currentDim);
            String blockKey = "block:" + probe.blockId() + "@" + pos.dim + ":" + pos.x + ":" + pos.y + ":" + pos.z;
            DistributorEndpoint endpoint = new DistributorEndpoint(
                blockKey,
                "type:" + probe.typeId,
                probe.modId,
                probe.ruleBlockKey(),
                probe.endpoint,
                probe.info,
                true,
                loss,
                false);
            DistributorClassifier.Kind kind = DistributorClassifier.classify(endpoint, policy);
            if (kind == DistributorClassifier.Kind.NEVER || kind == DistributorClassifier.Kind.IGNORED) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_IGNORED,
                        loss,
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        blockName,
                        meta,
                        DistributorClassifier.reason(endpoint, policy, false, false),
                        linkIndex,
                        check,
                        true));
                continue;
            }
            if (!probe.info.canReceive) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_NO_FE,
                        loss,
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        blockName,
                        meta,
                        "takes no FE on any side",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            if (targets.size() >= max) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_LIMIT,
                        loss,
                        pos.dim,
                        pos.x,
                        pos.y,
                        pos.z,
                        blockName,
                        meta,
                        "over the tier limit - nearest blocks win",
                        linkIndex,
                        check,
                        true));
                continue;
            }
            targets.add(new Target(pos, endpoint, blockName, meta, loss, linkIndex));
            engineInput.add(endpoint);
        }
    }

    private void scanArea(int range, int currentDim, int max, EnergyPolicy policy) {
        List<RawHit> hits = new ArrayList<RawHit>();
        if (range == -2) {
            World[] all = DimensionManager.getWorlds();
            if (all != null) {
                for (World world : all) {
                    if (world != null) {
                        collectWorld(world, dimension(world), range, currentDim, hits);
                    }
                }
            }
        } else if (worldObj != null) {
            collectWorld(worldObj, currentDim, range, currentDim, hits);
        }
        Collections.sort(hits, new Comparator<RawHit>() {

            @Override
            public int compare(RawHit left, RawHit right) {
                int ld = left.dim == currentDim ? 0 : 1;
                int rd = right.dim == currentDim ? 0 : 1;
                if (ld != rd) {
                    return ld - rd;
                }
                long ls = left.pos.distanceSquared(xCoord, yCoord, zCoord);
                long rs = right.pos.distanceSquared(xCoord, yCoord, zCoord);
                return ls < rs ? -1 : ls > rs ? 1 : 0;
            }
        });
        for (RawHit hit : hits) {
            DistributorEndpointFactory.Probe probe = DistributorEndpointFactory
                .probe(hit.tile, hit.blockName, hit.meta, idFor(hit.pos, hit.blockName, hit.meta));
            if (probe == null) {
                continue;
            }
            int loss = lossTo(hit.dim, hit.pos.x, hit.pos.y, hit.pos.z, range, currentDim);
            String blockKey = "block:" + probe
                .blockId() + "@" + hit.dim + ":" + hit.pos.x + ":" + hit.pos.y + ":" + hit.pos.z;
            DistributorEndpoint endpoint = new DistributorEndpoint(
                blockKey,
                "type:" + probe.typeId,
                probe.modId,
                probe.ruleBlockKey(),
                probe.endpoint,
                probe.info,
                false,
                loss,
                false);
            DistributorClassifier.Kind kind = DistributorClassifier.classify(endpoint, policy);
            int check = hit.pos.check();
            if (kind == DistributorClassifier.Kind.NEVER || kind == DistributorClassifier.Kind.IGNORED) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_IGNORED,
                        loss,
                        hit.dim,
                        hit.pos.x,
                        hit.pos.y,
                        hit.pos.z,
                        hit.blockName,
                        hit.meta,
                        DistributorClassifier.reason(endpoint, policy, false, false),
                        -1,
                        check,
                        false));
                continue;
            }
            if (!probe.info.canReceive && kind != DistributorClassifier.Kind.BATTERY) {
                continue;
            }
            if (kind == DistributorClassifier.Kind.BATTERY && (!batteries || !probe.info.canReceive)) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_BATTERY,
                        loss,
                        hit.dim,
                        hit.pos.x,
                        hit.pos.y,
                        hit.pos.z,
                        hit.blockName,
                        hit.meta,
                        DistributorClassifier.reason(endpoint, policy, false, false),
                        -1,
                        check,
                        false));
                continue;
            }
            if (targets.size() >= max) {
                skippedRows.add(
                    new DistributorRow(
                        DistributorRow.ST_LIMIT,
                        loss,
                        hit.dim,
                        hit.pos.x,
                        hit.pos.y,
                        hit.pos.z,
                        hit.blockName,
                        hit.meta,
                        "over the tier limit - nearest blocks win",
                        -1,
                        check,
                        false));
                continue;
            }
            targets.add(new Target(hit.pos, endpoint, hit.blockName, hit.meta, loss, -1));
            engineInput.add(endpoint);
        }
        // Exclusions stay listed with their reason so the + button can bring them back.
        for (DistributorPos pos : excluded) {
            World world = worldForDim(pos.dim);
            String blockName = "minecraft:air";
            int meta = 0;
            if (world != null && world.blockExists(pos.x, pos.y, pos.z)) {
                blockName = blockNameAt(world, pos.x, pos.y, pos.z);
                meta = metaAt(world, pos.x, pos.y, pos.z);
            }
            int loss = lossTo(pos.dim, pos.x, pos.y, pos.z, range, currentDim);
            skippedRows.add(
                new DistributorRow(
                    DistributorRow.ST_EXCLUDED,
                    loss,
                    pos.dim,
                    pos.x,
                    pos.y,
                    pos.z,
                    blockName,
                    meta,
                    "excluded - never supplied",
                    -1,
                    pos.check(),
                    false));
        }
    }

    private void collectWorld(World world, int dim, int range, int currentDim, List<RawHit> out) {
        if (world == null) {
            return;
        }
        if (range >= 0) {
            int minCx = (xCoord - range) >> 4;
            int maxCx = (xCoord + range) >> 4;
            int minCz = (zCoord - range) >> 4;
            int maxCz = (zCoord + range) >> 4;
            for (int cx = minCx; cx <= maxCx; cx++) {
                for (int cz = minCz; cz <= maxCz; cz++) {
                    if (!world.getChunkProvider()
                        .chunkExists(cx, cz)) {
                        continue;
                    }
                    Chunk chunk;
                    try {
                        chunk = world.getChunkFromChunkCoords(cx, cz);
                    } catch (Throwable ignoredError) {
                        continue;
                    }
                    collectChunk(world, chunk, dim, range, currentDim, out);
                }
            }
        } else {
            if (world.getChunkProvider() instanceof ChunkProviderServer) {
                List<Chunk> loaded = ((ChunkProviderServer) world.getChunkProvider()).func_152380_a();
                if (loaded != null) {
                    for (Chunk chunk : new ArrayList<Chunk>(loaded)) {
                        collectChunk(world, chunk, dim, range, currentDim, out);
                    }
                }
            }
        }
    }

    private void collectChunk(World world, Chunk chunk, int dim, int range, int currentDim, List<RawHit> out) {
        if (chunk == null || chunk.chunkTileEntityMap == null || chunk.chunkTileEntityMap.isEmpty()) {
            return;
        }
        try {
            if (worldObj != null && !worldObj.blockExists(chunk.xPosition << 4, 0, chunk.zPosition << 4)) {
                // The chunk is no longer loaded; never touch it.
                return;
            }
        } catch (Throwable ignored) {
            // Keep going with the chunk object we already have.
        }
        for (Object value : chunk.chunkTileEntityMap.values()) {
            if (!(value instanceof TileEntity)) {
                continue;
            }
            TileEntity tile = (TileEntity) value;
            if (tile == null || tile.isInvalid()) {
                continue;
            }
            int tx = tile.xCoord;
            int ty = tile.yCoord;
            int tz = tile.zCoord;
            if (dim == currentDim && tx == xCoord && ty == yCoord && tz == zCoord) {
                continue;
            }
            if (range >= 0
                && (Math.abs(tx - xCoord) > range || Math.abs(ty - yCoord) > range || Math.abs(tz - zCoord) > range)) {
                continue;
            }
            if (ty < 0 || ty > 255) {
                continue;
            }
            if (!world.blockExists(tx, ty, tz)) {
                continue;
            }
            Block block = world.getBlock(tx, ty, tz);
            if (block == null) {
                continue;
            }
            int meta = world.getBlockMetadata(tx, ty, tz);
            if (isOwn(block, tile)) {
                continue;
            }
            DistributorPos pos = new DistributorPos(dim, tx, ty, tz);
            if (!linked && excluded.contains(pos)) {
                continue;
            }
            out.add(new RawHit(dim, tx, ty, tz, tile, registryBlockName(block), meta));
        }
    }

    private static boolean isOwn(Block block, TileEntity tile) {
        return BlockStellarDistributor.isOwnBlock(block);
    }

    private World worldForDim(int dim) {
        if (worldObj == null) {
            return null;
        }
        if (dimension(worldObj) == dim) {
            return worldObj;
        }
        return DimensionManager.getWorld(dim);
    }

    private static int dimension(World world) {
        return world == null || world.provider == null ? 0 : world.provider.dimensionId;
    }

    private boolean inRangeFor(DistributorPos pos, int range, int currentDim) {
        if (pos.dim != currentDim) {
            return range == -2;
        }
        if (range == -1 || range == -2) {
            return true;
        }
        return Math.abs(pos.x - xCoord) <= range && Math.abs(pos.y - yCoord) <= range
            && Math.abs(pos.z - zCoord) <= range;
    }

    private String blockNameAt(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return "minecraft:air";
        }
        try {
            return registryBlockName(world.getBlock(x, y, z));
        } catch (Throwable ignored) {
            return "minecraft:air";
        }
    }

    private int metaAt(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return 0;
        }
        try {
            return world.getBlockMetadata(x, y, z);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private String registryBlockName(Block block) {
        if (block == null) {
            return "minecraft:air";
        }
        try {
            String name = Block.blockRegistry.getNameForObject(block);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // Unregistered test blocks fall back to their unlocalized name.
        }
        String fallback = block.getUnlocalizedName();
        return fallback == null || fallback.isEmpty() ? "minecraft:air" : fallback;
    }

    private String idFor(DistributorPos pos, String blockName, int meta) {
        return "d:" + pos.dim + ":" + pos.x + ":" + pos.y + ":" + pos.z + ":" + blockName + ":" + meta;
    }

    // ---------------------------------------------------------------------------------------
    // Loss and distance
    // ---------------------------------------------------------------------------------------

    private int lossTo(int targetDim, int tx, int ty, int tz, int range, int currentDim) {
        if (targetDim != currentDim) {
            return DistributorConfig.dimensionalLoss();
        }
        long dx = (long) tx - xCoord;
        long dy = (long) ty - yCoord;
        long dz = (long) tz - zCoord;
        long distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > 256L * 256L) {
            return DistributorConfig.infiniteLoss();
        }
        int free = Math.max(0, DistributorConfig.lossFree());
        if (distSq <= (long) free * free) {
            return 0;
        }
        int step = Math.max(1, DistributorConfig.lossStep());
        int max = DistributorConfig.lossMax();
        for (int percent = 1; percent <= max; percent++) {
            long threshold = free + (long) percent * step;
            if (distSq <= threshold * threshold) {
                return percent;
            }
        }
        return max;
    }

    // ---------------------------------------------------------------------------------------
    // Publishing (rows, counts and the tile packet)
    // ---------------------------------------------------------------------------------------

    private void publish(long now, boolean force) {
        Map<String, DistributorEngine.View> views = new HashMap<String, DistributorEngine.View>();
        boolean ranRecently = lastEngineTick != Long.MIN_VALUE && now >= lastEngineTick && now - lastEngineTick <= 2L;
        if (ranRecently) {
            for (DistributorEngine.View view : engine.views()) {
                views.put(view.blockKey(), view);
            }
        }
        List<DistributorRow> built = new ArrayList<DistributorRow>();
        int supplied = 0;
        for (Target target : targets) {
            if (built.size() >= SHOWN) {
                break;
            }
            DistributorEngine.View view = views.get(target.endpoint.blockKey);
            long stored = view != null ? view.stored() : safeStored(target.endpoint.endpoint);
            long capacity = view != null ? view.capacity() : safeCapacity(target.endpoint.endpoint);
            boolean full = capacity > 0L && stored >= capacity;
            int status = full ? DistributorRow.ST_FULL : DistributorRow.ST_SUPPLIED;
            String reason = view != null ? view.reason()
                : DistributorClassifier.reason(target.endpoint, DistributorConfig.policy(), false, true);
            built.add(
                new DistributorRow(
                    status,
                    target.loss,
                    target.pos.dim,
                    target.pos.x,
                    target.pos.y,
                    target.pos.z,
                    target.blockName,
                    target.meta,
                    reason,
                    target.linkIndex,
                    target.pos.check(),
                    target.linkIndex >= 0));
            supplied++;
        }
        boolean overLimit = false;
        for (DistributorRow row : skippedRows) {
            if (row.status == DistributorRow.ST_LIMIT) {
                overLimit = true;
            }
            if (built.size() >= SHOWN) {
                continue;
            }
            built.add(row);
        }
        rows = Collections.unmodifiableList(built);
        shownSupplied = supplied;
        shownSkipped = built.size() - supplied;
        shownSources = 0;
        overLimitSynced = overLimit;
        feTargetCount = targets.size();
        syncedRange = computeRange();
        syncedRate = DistributorConfig.rate(tier());
        syncedMaxTargets = DistributorConfig.maxTargets(tier());
        int cost = (int) Math.min(
            Integer.MAX_VALUE,
            (long) DistributorConfig.baseCost()
                + (long) DistributorConfig.targetCost() * (targets.size() + sourceCount()));
        powerCostSynced = Math.max(0, cost);
        linkCountSynced = links.size();
        excludedCountSynced = excluded.size();
        int hash = syncHash();
        if (force || hash != lastSyncHash) {
            lastSyncHash = hash;
            if (worldObj != null && !worldObj.isRemote) {
                try {
                    worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
                } catch (Throwable ignored) {
                    // A tile removed this tick needs no packet.
                }
            }
        }
    }

    private int syncHash() {
        int hash = state;
        hash = hash * 31 + (linked ? 1 : 0);
        hash = hash * 31 + (batteries ? 1 : 0);
        hash = hash * 31 + reserve;
        hash = hash * 31 + syncedRange;
        hash = hash * 31 + (int) deliveredPerTick;
        hash = hash * 31 + (int) drawnPerTick;
        hash = hash * 31 + playersCharged;
        hash = hash * 31 + feTargetCount;
        hash = hash * 31 + powerCostSynced;
        hash = hash * 31 + linkCountSynced;
        hash = hash * 31 + excludedCountSynced;
        hash = hash * 31 + (overLimitSynced ? 1 : 0);
        for (DistributorRow row : rows) {
            hash = hash * 31 + row.status;
            hash = hash * 31 + row.x;
            hash = hash * 31 + row.y;
            hash = hash * 31 + row.z;
            hash = hash * 31 + row.dim;
            hash = hash * 31 + row.meta;
            hash = hash * 31 + row.loss;
            hash = hash * 31 + row.blockName.hashCode();
            hash = hash * 31 + row.reason.hashCode();
        }
        return hash;
    }

    private static long safeStored(EnergyEndpoint endpoint) {
        try {
            return Math.max(0L, endpoint.stored());
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long safeCapacity(EnergyEndpoint endpoint) {
        try {
            return Math.max(0L, endpoint.capacity());
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    // ---------------------------------------------------------------------------------------
    // Window view accessors
    // ---------------------------------------------------------------------------------------

    public List<DistributorRow> shown() {
        return rows;
    }

    public int shownSupplied() {
        return shownSupplied;
    }

    public int shownSkipped() {
        return shownSkipped;
    }

    public int shownSources() {
        return shownSources;
    }

    public int sourceCount() {
        return 0;
    }

    public int feTargets() {
        return worldObj != null && worldObj.isRemote ? feTargetCount : targets.size();
    }

    public boolean overLimit() {
        return overLimitSynced;
    }

    public int state() {
        return state;
    }

    public long deliveredPerTick() {
        return deliveredPerTick;
    }

    public long drawnPerTick() {
        return drawnPerTick;
    }

    public int playersCharged() {
        return playersCharged;
    }

    public int powerCost() {
        if (worldObj != null && worldObj.isRemote) {
            return powerCostSynced;
        }
        long cost = (long) DistributorConfig.baseCost()
            + (long) DistributorConfig.targetCost() * (targets.size() + sourceCount());
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, cost));
    }

    // ---------------------------------------------------------------------------------------
    // Window actions
    // ---------------------------------------------------------------------------------------

    public boolean toggleExcludedRow(int rowIndex, int check) {
        if (rowIndex < 0 || rowIndex >= rows.size()) {
            return false;
        }
        DistributorRow row = rows.get(rowIndex);
        if ((row.check & 0xFFFF) != (check & 0xFFFF)) {
            return false;
        }
        if (row.linkedRow || row.status == DistributorRow.ST_OWN
            || row.status == DistributorRow.ST_UNLOADED
            || row.status == DistributorRow.ST_RANGE) {
            return false;
        }
        DistributorPos pos = row.pos();
        if (excluded.contains(pos)) {
            excluded.remove(pos);
        } else {
            if (excluded.size() >= MAX_LINKS) {
                return false;
            }
            excluded.add(pos);
        }
        markSettingsChanged();
        return true;
    }

    /** Cycles the block rule of a shown row; returns the new rule text or null when stale. */
    public String cycleBlockRuleForRow(int rowIndex, int check) {
        DistributorRow row = rowAt(rowIndex, check);
        if (row == null || row.blockName.isEmpty() || "minecraft:air".equals(row.blockName)) {
            return null;
        }
        EnergyPolicy.ClassRule rule = DistributorConfig.cycleBlockRule("block:" + row.blockName + ":" + row.meta);
        markSettingsChanged();
        return DistributorConfig.ruleText(rule);
    }

    /** Cycles the mod rule of a shown row; returns the new rule text or null when stale. */
    public String cycleModRuleForRow(int rowIndex, int check) {
        DistributorRow row = rowAt(rowIndex, check);
        if (row == null || row.blockName.isEmpty()) {
            return null;
        }
        int split = row.blockName.indexOf(':');
        String mod = split > 0 ? row.blockName.substring(0, split) : row.blockName;
        if (mod.isEmpty() || "minecraft".equals(mod)) {
            return null;
        }
        EnergyPolicy.ClassRule rule = DistributorConfig.cycleModRule(mod);
        markSettingsChanged();
        return DistributorConfig.ruleText(rule);
    }

    private DistributorRow rowAt(int rowIndex, int check) {
        if (rowIndex < 0 || rowIndex >= rows.size()) {
            return null;
        }
        DistributorRow row = rows.get(rowIndex);
        if ((row.check & 0xFFFF) != (check & 0xFFFF)) {
            return null;
        }
        return row;
    }

    // ---------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        SccTier saved = SccTier.byId(tag.getString("Tier"));
        tier = saved == null ? tier : saved;
        linked = tag.getBoolean("Linked");
        batteries = tag.getBoolean("Batteries");
        reserve = clampReserve(tag.getInteger("Reserve"));
        for (int i = 0; i < SLOTS; i++) {
            modules[i] = null;
        }
        NBTTagList savedModules = tag.getTagList("Modules", 10);
        for (int i = 0; i < savedModules.tagCount(); i++) {
            NBTTagCompound entry = savedModules.getCompoundTagAt(i);
            int slot = entry.getByte("Slot") & 0xFF;
            if (slot < 0 || slot >= SLOTS) {
                continue;
            }
            ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
            if (stack != null) {
                modules[slot] = stack;
            }
        }
        links.clear();
        readPosList(tag.getTagList("Links", 10), links);
        excluded.clear();
        readPosList(tag.getTagList("Excluded", 10), excluded);
        dirty = true;
        lastScan = Long.MIN_VALUE;
        lastPublish = Long.MIN_VALUE;
        targets.clear();
        skippedRows.clear();
        engineInput.clear();
        rows = Collections.emptyList();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("Tier", tier().id());
        tag.setBoolean("Linked", linked);
        tag.setBoolean("Batteries", batteries);
        tag.setInteger("Reserve", reserve);
        NBTTagList moduleList = new NBTTagList();
        for (int i = 0; i < SLOTS; i++) {
            if (modules[i] == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            modules[i].writeToNBT(entry);
            moduleList.appendTag(entry);
        }
        tag.setTag("Modules", moduleList);
        tag.setTag("Links", writePosList(links));
        tag.setTag("Excluded", writePosList(excluded));
    }

    private static int clampReserve(int value) {
        int best = 0;
        int bestDistance = Integer.MAX_VALUE;
        for (int allowed : RESERVES) {
            int distance = Math.abs(allowed - value);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = allowed;
            }
        }
        return best;
    }

    private static void readPosList(NBTTagList list, Set<DistributorPos> out) {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.tagCount() && out.size() < MAX_LINKS; i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            out.add(
                new DistributorPos(
                    entry.getInteger("d"),
                    entry.getInteger("x"),
                    entry.getInteger("y"),
                    entry.getInteger("z")));
        }
    }

    private static NBTTagList writePosList(Set<DistributorPos> positions) {
        NBTTagList list = new NBTTagList();
        int count = 0;
        for (DistributorPos pos : positions) {
            if (pos == null || count >= MAX_LINKS) {
                break;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("d", pos.dim);
            entry.setInteger("x", pos.x);
            entry.setInteger("y", pos.y);
            entry.setInteger("z", pos.z);
            list.appendTag(entry);
            count++;
        }
        return list;
    }

    @Override
    public void validate() {
        super.validate();
        dirty = true;
        lastScan = Long.MIN_VALUE;
        lastPublish = Long.MIN_VALUE;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        clearRuntime();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        clearRuntime();
        dirty = true;
        lastScan = Long.MIN_VALUE;
        lastPublish = Long.MIN_VALUE;
    }

    private void clearRuntime() {
        targets.clear();
        skippedRows.clear();
        engineInput.clear();
        lastEngineTick = Long.MIN_VALUE;
    }

    // ---------------------------------------------------------------------------------------
    // Tile packets
    // ---------------------------------------------------------------------------------------

    @Override
    public S35PacketUpdateTileEntity getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeSync(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    private void writeSync(NBTTagCompound tag) {
        tag.setBoolean("Sync", true);
        tag.setInteger("Range", syncedRange);
        tag.setInteger("Rate", (int) Math.max(0L, Math.min(Integer.MAX_VALUE, syncedRate)));
        tag.setInteger("MaxTargets", syncedMaxTargets);
        tag.setBoolean("Linked", linked);
        tag.setBoolean("Batteries", batteries);
        tag.setInteger("Reserve", reserve);
        tag.setLong("Delivered", deliveredPerTick);
        tag.setLong("Drawn", drawnPerTick);
        tag.setInteger("Players", playersCharged);
        tag.setInteger("State", state);
        tag.setInteger("FeTargets", feTargetCount);
        tag.setInteger("PowerCost", powerCostSynced);
        tag.setInteger("LinkCount", linkCountSynced);
        tag.setInteger("ExcludedCount", excludedCountSynced);
        tag.setBoolean("OverLimit", overLimitSynced);
        tag.setInteger("ShownSupplied", shownSupplied);
        tag.setInteger("ShownSkipped", shownSkipped);
        NBTTagList list = new NBTTagList();
        for (DistributorRow row : rows) {
            if (row != null) {
                list.appendTag(row.write());
            }
        }
        tag.setTag("Rows", list);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet == null || packet.func_148857_g() == null) {
            return;
        }
        readSync(packet.func_148857_g());
    }

    private void readSync(NBTTagCompound tag) {
        if (!tag.getBoolean("Sync")) {
            return;
        }
        syncedRange = tag.getInteger("Range");
        syncedRate = tag.getInteger("Rate");
        syncedMaxTargets = tag.getInteger("MaxTargets");
        linked = tag.getBoolean("Linked");
        batteries = tag.getBoolean("Batteries");
        reserve = clampReserve(tag.getInteger("Reserve"));
        deliveredPerTick = tag.getLong("Delivered");
        drawnPerTick = tag.getLong("Drawn");
        playersCharged = tag.getInteger("Players");
        state = tag.getInteger("State");
        feTargetCount = tag.getInteger("FeTargets");
        powerCostSynced = tag.getInteger("PowerCost");
        linkCountSynced = tag.getInteger("LinkCount");
        excludedCountSynced = tag.getInteger("ExcludedCount");
        overLimitSynced = tag.getBoolean("OverLimit");
        shownSupplied = tag.getInteger("ShownSupplied");
        shownSkipped = tag.getInteger("ShownSkipped");
        NBTTagList list = tag.getTagList("Rows", 10);
        List<DistributorRow> built = new ArrayList<DistributorRow>();
        for (int i = 0; i < list.tagCount() && built.size() < SHOWN; i++) {
            DistributorRow row = DistributorRow.read(list.getCompoundTagAt(i));
            if (row != null) {
                built.add(row);
            }
        }
        rows = Collections.unmodifiableList(built);
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB
            .getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1.0D, yCoord + 21.0D / 16.0D, zCoord + 1.0D);
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
