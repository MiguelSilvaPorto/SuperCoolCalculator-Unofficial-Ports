package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.Optional;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.craft.AutoCompress;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.order.OrderBook;
import io.github.miguelsilvaporto.sccport.order.StockWatch;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Calculator Controller tile entity: bill, upgrade preview and run, synced to the controller
 * window. Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code CalculatorControllerBlockEntity} and {@code NetworkUpgrade}.
 */
@Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy", striprefs = true)
public class TileEntityCalculatorController extends TileEntity implements IEnergyReceiver, BlockSettingsHost {

    public static final int BILL_EVERY = 20;
    public static final long RESULT_TICKS = 12000L;

    private static final Map<NetworkView, List<TileEntityCalculatorController>> CONTROLLERS = Collections
        .synchronizedMap(new WeakHashMap<NetworkView, List<TileEntityCalculatorController>>());
    private static final Map<NetworkView, Map<Integer, CountHolder>> RECOUNTS = Collections
        .synchronizedMap(new WeakHashMap<NetworkView, Map<Integer, CountHolder>>());
    private static final Map<NetworkView, String> SURVEYS = Collections
        .synchronizedMap(new WeakHashMap<NetworkView, String>());

    private final ControllerEnergy energy = new ControllerEnergy();
    private final PowerLedger powerLedger = new PowerLedger();
    private Map<String, Long> lastGroupCosts = Collections.<String, Long>emptyMap();
    private Map<String, Integer> lastGroupCounts = Collections.<String, Integer>emptyMap();
    private PowerLedger.View powerView = PowerLedger.View.EMPTY;
    private final RecipeRules recipeRules = new RecipeRules();
    private final StandingOrders standingOrders = new StandingOrders();
    private final OrderBook orderBook = new OrderBook();
    private final StockWatch stockWatch = new StockWatch();
    private final io.github.miguelsilvaporto.sccport.tag.NetworkTags networkTags = new io.github.miguelsilvaporto.sccport.tag.NetworkTags();
    private final Set<UUID> viewers = new LinkedHashSet<UUID>();
    private UUID owner;
    private String ownerName = "";
    private final Map<UUID, Integer> rights = new LinkedHashMap<UUID, Integer>();
    private final Map<UUID, String> names = new LinkedHashMap<UUID, String>();
    private ControllerSyncData.NetworkViewBase cachedNetworkBase;
    private long cachedNetworkBaseAt = Long.MIN_VALUE;
    private int compressMode;
    private int orderTimeout;
    private UpgradeRun run;
    private String upgradePriority = "";
    private String runBy = "";
    private long runFinishedAt;

    // synced to the client window
    private long stored;
    private int capacity;
    private int transfer;
    private boolean powerEnabled = true;
    private boolean online = true;
    private boolean resting;
    private String leadAt = "";
    private int nodeCount;
    private long ratePerTick;
    private long fedLastSecond;
    private long usedLastSecond;
    private long batteryStored;
    private long batteryCapacity;
    private String breakdown = "";
    private String groupBreakdown = "";
    private String survey = "";
    private String previewTier = "";
    private String previewRows = "";
    private String previewGroups = "";
    private String previewPriority = "";
    private int previewBlocks;
    private int previewMax;
    private int previewOf;
    private int previewStones;
    private boolean previewEverything;
    private String runTarget = "";
    private String runStatus = "";
    private String runWaitStone = "";
    private int runDone;
    private int runTotalSteps;
    private int runReached;
    private int runBlocks;
    private int runOf;
    private int runSkipped;
    private String runResultKind = "";
    private String lastSentSignature = "";

    public TileEntityCalculatorController() {}

    public ControllerEnergy energy() {
        return energy;
    }

    /** Network recipe and material rules owned by this controller. */
    public RecipeRules recipeRules() {
        return recipeRules;
    }

    /** Standing orders (automatic network rules) owned by this controller. */
    public StandingOrders standingOrders() {
        return standingOrders;
    }

    /** Order lists saved on this controller and shared by every terminal of the network. */
    public OrderBook orderBook() {
        return orderBook;
    }

    /** Player-defined network tags (own port addition): grouping and automatic-use rules. */
    public io.github.miguelsilvaporto.sccport.tag.NetworkTags networkTags() {
        return networkTags;
    }

    public void setNetworkTags(io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
        this.networkTags.setAll(
            tags == null ? java.util.Collections.<io.github.miguelsilvaporto.sccport.tag.NetworkTag>emptyList()
                : new java.util.ArrayList<io.github.miguelsilvaporto.sccport.tag.NetworkTag>(tags.getTags()));
    }

    /** Farm watch histories saved on this controller. */
    public StockWatch stockWatch() {
        return stockWatch;
    }

    @Override
    public NBTTagCompound captureSettings() {
        NBTTagCompound tag = new NBTTagCompound();
        if (compressMode != 0) {
            tag.setInteger("cmpmode", compressMode);
        }
        if (orderTimeout != 0) {
            tag.setInteger("ordertimeout", orderTimeout);
        }
        if (!standingOrders.isEmpty()) {
            tag.setString("rules", standingOrders.encode());
        }
        if (!recipeRules.isEmpty()) {
            tag.setString("reciperules", recipeRules.encode());
        }
        if (upgradePriority != null && !upgradePriority.isEmpty()) {
            tag.setString("UpgradePriority", upgradePriority);
        }
        if (!orderBook.isEmpty()) {
            NBTTagList lists = orderBook.write();
            tag.setTag("orderlists", lists);
            NBTTagCompound counter = new NBTTagCompound();
            orderBook.save(counter);
            tag.setInteger("orderlistnext", counter.getInteger("orderlistnext"));
        }
        if (!stockWatch.isEmpty()) {
            NBTTagCompound watchTag = new NBTTagCompound();
            stockWatch.save(watchTag);
            tag.setTag("stockwatch", watchTag.getTag("stockwatch"));
        }
        powerLedger.saveSettings(tag);
        return tag.hasNoTags() ? null : tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        NBTTagCompound tag = settings == null ? new NBTTagCompound() : settings;
        compressMode = Math.max(0, Math.min(3, tag.getInteger("cmpmode")));
        orderTimeout = Math.max(-1, Math.min(604800, tag.getInteger("ordertimeout")));
        standingOrders.loadEncoded(tag.getString("rules"));
        recipeRules.loadFrom(RecipeRules.decode(tag.getString("reciperules")));
        upgradePriority = tag.getString("UpgradePriority");
        orderBook.load(tag);
        stockWatch.load(tag);
        powerLedger.loadSettings(tag);
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidate(worldObj);
        }
    }

    public NBTTagCompound captureItemExtras() {
        NBTTagCompound tag = new NBTTagCompound();
        int storedEnergy = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, energy.stored()));
        if (storedEnergy > 0) {
            tag.setInteger("energy", storedEnergy);
        }
        if (run != null) {
            NBTTagCompound runTag = new NBTTagCompound();
            run.save(runTag, RegistryItemCodec.INSTANCE);
            if (!runTag.hasNoTags()) {
                tag.setTag("upgradeRun", runTag);
            }
        }
        return tag;
    }

    public void applyItemExtras(NBTTagCompound blockTag) {
        if (blockTag == null) {
            return;
        }
        if (blockTag.hasKey("energy", 99)) {
            energy.applyConfig(ControllerConfig.get());
            energy.setStored(Math.max(0, blockTag.getInteger("energy")));
            stored = energy.stored();
            capacity = energy.capacity();
            transfer = energy.transfer();
        }
        if (blockTag.hasKey("upgradeRun", 10)) {
            run = UpgradeRun.load(
                blockTag.getCompoundTag("upgradeRun"),
                RegistryItemCodec.INSTANCE,
                new ControllerWorldAdapter(this),
                new ControllerDynamicStorage(this),
                new ControllerCraftingAdapter(this),
                ControllerHooks.stones());
        }
        markDirty();
    }

    /** Applies one recipe-rule op line; returns null or a message key ("bad", "full"). */
    public String applyRecipeRule(String op, String by) {
        String result = recipeRules.apply(op, by, System.currentTimeMillis());
        if (result == null) {
            markDirty();
            syncViewersNow();
        }
        return result;
    }

    /** Imports a player's own choices once; returns count, 0, or -1 when already imported. */
    public int importRecipeRules(UUID player, String text, String by) {
        int count = recipeRules.importFrom(player, text, by, System.currentTimeMillis());
        if (count >= 0) {
            markDirty();
            syncViewersNow();
        }
        return count;
    }

    /** Applies one standing-order op line; returns null or a message suffix. */
    public String applyStandingRule(String op) {
        String result = standingOrders.apply(op);
        if (result == null) {
            markDirty();
            syncViewersNow();
        }
        return result;
    }

    public int compressMode() {
        return compressMode;
    }

    public void setCompressMode(int mode) {
        int safe = Math.max(0, Math.min(3, mode));
        if (safe != compressMode) {
            compressMode = safe;
            markDirty();
            syncViewersNow();
        }
    }

    public int orderTimeoutSeconds() {
        return orderTimeout;
    }

    public void setOrderTimeoutSeconds(int seconds) {
        int safe = Math.max(-1, Math.min(604800, seconds));
        if (safe != orderTimeout) {
            orderTimeout = safe;
            markDirty();
            syncViewersNow();
        }
    }

    public UpgradeRun upgradeRun() {
        return run;
    }

    public NetworkView networkView() {
        if (worldObj == null) {
            return null;
        }
        try {
            return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        } catch (Throwable error) {
            SccLog.warning(
                SccLog.Part.NETWORK,
                "TileEntityCalculatorController.networkView",
                "Could not open the network of the controller",
                error,
                SccLog.Context.at(worldObj, xCoord, yCoord, zCoord)
                    .block("scc_unofficial:calculator_controller"));
            return null;
        }
    }

    // ---------------------------------------------------------------------------------------
    // Owner and rights (Security Terminal)
    // ---------------------------------------------------------------------------------------

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName == null ? "" : ownerName;
    }

    public void setOwner(UUID id, String name) {
        owner = id;
        ownerName = name == null ? "" : name;
        if (owner != null) {
            rights.remove(owner);
            names.remove(owner);
        }
        markDirty();
    }

    public int rightsOf(UUID playerId) {
        if (playerId == null) {
            return 0;
        }
        Integer bits = rights.get(playerId);
        return bits == null ? 0 : bits.intValue() & io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.ALL;
    }

    /** No FTB Teams on 1.7.10/GTNH: effective rights are the player's own bits. */
    public int effectiveRights(UUID playerId) {
        return rightsOf(playerId);
    }

    public void trust(UUID playerId, String name, int bits) {
        if (playerId == null || playerId.equals(owner)) {
            return;
        }
        rights.put(playerId, Integer.valueOf(bits & io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.ALL));
        names.put(playerId, name == null ? "" : name);
        markDirty();
        syncViewersNow();
    }

    public void untrust(UUID playerId) {
        if (playerId == null || playerId.equals(owner)) {
            return;
        }
        rights.remove(playerId);
        names.remove(playerId);
        markDirty();
        syncViewersNow();
    }

    public boolean trusts(UUID playerId) {
        return playerId != null && rights.containsKey(playerId);
    }

    public List<io.github.miguelsilvaporto.sccport.security.SccSecurity.Trusted> trusted() {
        List<io.github.miguelsilvaporto.sccport.security.SccSecurity.Trusted> list = new ArrayList<io.github.miguelsilvaporto.sccport.security.SccSecurity.Trusted>(
            rights.size());
        for (Map.Entry<UUID, Integer> entry : rights.entrySet()) {
            String name = names.get(entry.getKey());
            list.add(
                new io.github.miguelsilvaporto.sccport.security.SccSecurity.Trusted(
                    entry.getKey(),
                    name == null ? "" : name,
                    entry.getValue()
                        .intValue()));
        }
        return list;
    }

    public List<String> trustList() {
        List<String> lines = new ArrayList<String>(rights.size());
        for (Map.Entry<UUID, Integer> entry : rights.entrySet()) {
            String name = names.get(entry.getKey());
            lines.add(
                (name == null || name.isEmpty() ? entry.getKey()
                    .toString() : name)
                    + ": "
                    + io.github.miguelsilvaporto.sccport.security.SccSecurity.show(
                        entry.getValue()
                            .intValue()));
        }
        return lines;
    }

    // ---------------------------------------------------------------------------------------
    // Energy input, same shape as CoFH 1.7.10 IEnergyReceiver (1 RF = 1 FE)
    // ---------------------------------------------------------------------------------------

    public int receiveEnergy(int maxReceive, boolean simulate) {
        if (worldObj == null || worldObj.isRemote) {
            return 0;
        }
        energy.applyConfig(ControllerConfig.get());
        int accepted = energy.receiveEnergy(maxReceive, simulate);
        if (!simulate && accepted > 0) {
            fedLastSecond += accepted;
            stored = energy.stored();
            capacity = energy.capacity();
            transfer = energy.transfer();
            syncIfChanged();
            markDirty();
        }
        return accepted;
    }

    public int getEnergyStored() {
        return energy.getEnergyStored();
    }

    public int getMaxEnergyStored() {
        return energy.getMaxEnergyStored();
    }

    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    public boolean canConnectEnergy(ForgeDirection from) {
        return true;
    }

    // ---------------------------------------------------------------------------------------
    // Tick and bill
    // ---------------------------------------------------------------------------------------

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        try {
            if (isOnline() && worldObj.rand.nextInt(140) == 0) {
                io.github.miguelsilvaporto.sccport.sparks.SccSparks.idle(worldObj, xCoord, yCoord, zCoord);
            }
            if (worldObj.getTotalWorldTime() % BILL_EVERY == 0L) {
                bill();
                if (!stockWatch.isEmpty()) {
                    NetworkView watchView = networkView();
                    if (watchView != null && stockWatch.tick(worldObj, watchView)) {
                        markDirty();
                    }
                }
            }
        } catch (Throwable error) {
            // A controller must never crash the server tick because of a foreign block entity.
            SccLog.warning(
                SccLog.Part.NETWORK,
                "TileEntityCalculatorController.updateEntity",
                "Controller tick failed at " + labelOf(),
                error,
                SccLog.Context.at(worldObj, xCoord, yCoord, zCoord)
                    .block("scc_unofficial:calculator_controller"));
        }
    }

    private static final class ControllerRef {

        final String label;
        final TileEntityCalculatorController te;

        ControllerRef(String label, TileEntityCalculatorController te) {
            this.label = label;
            this.te = te;
        }
    }

    private void bill() {
        ControllerConfig config = ControllerConfig.get();
        energy.applyConfig(config);
        NetworkView view = networkView();
        if (view == null) {
            return;
        }

        List<ControllerRef> controllers = new ArrayList<ControllerRef>();
        Map<String, TileEntityCalculatorController> byLabel = new LinkedHashMap<String, TileEntityCalculatorController>();
        addController(controllers, byLabel, this);
        List<TileEntityCalculatorController> otherControllers = controllersIn(view);
        for (int i = 0; i < otherControllers.size(); i++) {
            TileEntityCalculatorController other = otherControllers.get(i);
            if (other != this) {
                addController(controllers, byLabel, other);
            }
        }
        List<ControllerElection.Node> nodes = new ArrayList<ControllerElection.Node>(controllers.size());
        String dimensionName = worldObj.provider == null ? "0"
            : worldObj.provider.dimensionId + ":" + worldObj.provider.getDimensionName();
        for (ControllerRef ref : controllers) {
            int x = ref.te.xCoord;
            int y = ref.te.yCoord;
            int z = ref.te.zCoord;
            nodes.add(new ControllerElection.Node(dimensionName, ControllerPos.pack(x, y, z), ref.label));
            ref.te.energy.applyConfig(config);
        }
        ControllerElection.Result election = ControllerElection.elect(nodes);
        ControllerElection.Node leaderNode = election.leader();
        TileEntityCalculatorController leader = leaderNode == null ? this : byLabel.get(leaderNode.label());
        if (leader == null) {
            leader = this;
        }

        // Costs, breakdown, groups and the survey of every tier.
        CountHolder costs = recountCached(view, config);
        this.nodeCount = costs.nodes;
        this.breakdown = costs.breakdown;
        this.groupBreakdown = costs.groupBreakdown;
        this.lastGroupCosts = costs.groupCosts;
        this.lastGroupCounts = costs.groupCounts;
        this.survey = surveyCached(view, config);

        List<BatteryPool.Entry> entries = ControllerHooks.batteries(worldObj, view);
        long batteryStoredNow = 0L;
        long batteryCapacityNow = 0L;
        for (BatteryPool.Entry entry : entries) {
            if (entry != null && entry.endpoint() != null) {
                batteryStoredNow += Math.max(
                    0L,
                    entry.endpoint()
                        .stored());
                batteryCapacityNow += Math.max(
                    0L,
                    entry.endpoint()
                        .capacity());
            }
        }
        this.batteryStored = batteryStoredNow;
        this.batteryCapacity = batteryCapacityNow;
        BatteryPool pool = new BatteryPool(entries, ControllerHooks.energyPolicy());

        this.resting = leader != this;
        boolean wasOnline = this.online;
        if (leader == this) {
            this.leadAt = "";
            List<ControllerEnergy> others = new ArrayList<ControllerEnergy>();
            for (ControllerRef ref : controllers) {
                if (ref.te != this) {
                    others.add(ref.te.energy);
                }
            }
            long effectiveRate = effectiveRate(costs.groupCosts, powerLedger);
            ControllerEnergy.BillResult result = energy.bill(effectiveRate, pool, others);
            this.ratePerTick = effectiveRate;
            this.online = !config.power() || energy.isOnline();
            if (wasOnline && !this.online) {
                SccStory.record(view, SccStory.Kind.CONTROLLER_OFF, xCoord, yCoord, zCoord);
                if (result.offlineNow() || energy.isPowerOffline()) {
                    SccStory.record(view, SccStory.Kind.ENERGY_OUT, xCoord, yCoord, zCoord);
                }
            } else if (!wasOnline && this.online) {
                SccStory.record(view, SccStory.Kind.CONTROLLER_ON, xCoord, yCoord, zCoord);
            }
            this.usedLastSecond = result.charge();
            long fedNow = this.fedLastSecond;
            this.fedLastSecond = 0L;
            this.fedReport = fedNow;
            if (fedNow > 0L) {
                powerLedger.fed(PowerGroups.SRC_CONTROLLER, fedNow);
            }
            this.stored = energy.stored();
            this.capacity = energy.capacity();
            this.transfer = energy.transfer();
            this.powerEnabled = config.power();
            boolean overloaded = result.shortfall() > 0L;
            long storedTotal = this.stored + this.batteryStored;
            long capacityTotal = (long) this.capacity + this.batteryCapacity;
            for (ControllerEnergy other : others) {
                storedTotal += other.stored();
                capacityTotal += other.capacity();
            }
            powerLedger.second(
                costs.groupCosts,
                result.paid(),
                storedTotal,
                capacityTotal,
                overloaded,
                worldObj == null ? 0L : worldObj.getTotalWorldTime(),
                config.power());
            view.setShedGroups(powerLedger.shed());
            view.setPowerBook(powerLedger);
            this.powerView = readPowerView();
        } else {
            this.leadAt = leaderNode == null ? "" : leaderNode.label();
            this.ratePerTick = 0L;
            this.online = !config.power() || leader.energy.isOnline();
            this.usedLastSecond = leader.usedLastSecond;
            this.fedReport = leader.fedReport;
            leader.powerLedger.fed(PowerGroups.SRC_CONTROLLER, this.fedLastSecond);
            this.fedLastSecond = 0L;
            this.stored = energy.stored();
            this.capacity = energy.capacity();
            this.transfer = energy.transfer();
            this.powerEnabled = config.power();
            this.lastGroupCosts = leader.lastGroupCosts;
            this.lastGroupCounts = leader.lastGroupCounts;
            this.powerView = leader.powerView;
            view.setShedGroups(leader.powerLedger.shed());
        }

        if (run != null && (run.isRunning() || run.hasPendingGiveBacks())) {
            boolean wasRunning = run.isRunning();
            run.tick();
            if (wasRunning && !run.isRunning()) {
                onRunFinished();
            }
            markDirty();
        }
        if (run != null) {
            runTarget = run.target() == null ? ""
                : run.target()
                    .id();
            runStatus = run.status()
                .name();
            ItemKey wait = run.waitingStone();
            runWaitStone = wait == null ? ""
                : wait.toStack(1)
                    .getDisplayName();
            runDone = run.done();
            runTotalSteps = run.done() + run.remainingSteps();
            runReached = run.reached();
            runBlocks = run.blocks();
            runOf = run.of();
            runSkipped = run.skipped();
            runResultKind = run.resultKind();
        } else {
            runTarget = "";
            runStatus = "";
            runWaitStone = "";
            runDone = 0;
            runTotalSteps = 0;
            runReached = 0;
            runBlocks = 0;
            runOf = 0;
            runSkipped = 0;
            runResultKind = "";
        }
        this.stored = energy.stored();
        this.capacity = energy.capacity();
        this.transfer = energy.transfer();
        if (leader == this) {
            try {
                if (compressMode > 0 || !standingOrders.isEmpty()) {
                    view.keepFresh(this);
                }
                standingOrders.tick(worldObj, view, this, worldObj.getTotalWorldTime(), recipeRules);
                RecipePreparer preparer = RecipePreparer.current();
                if (compressMode > 0 && preparer != null && preparer.isReady()) {
                    AutoCompress.Table table = AutoCompress.table(preparer);
                    if (!table.isEmpty() && AutoCompress
                        .pack(view, table, compressMode, AutoCompress.OPS_PER_SECOND, new AutoCompress.HomelessSink() {

                            @Override
                            public void drop(ItemKey item, long amount) {
                                dropAtController(item, amount);
                            }
                        }) > 0) {
                        markDirty();
                    }
                }
            } catch (Throwable error) {
                SccLog.warning(
                    SccLog.Part.ORDER,
                    "TileEntityCalculatorController.standingOrders",
                    "Controller standing order tick failed at " + labelOf(),
                    error,
                    SccLog.Context.at(worldObj, xCoord, yCoord, zCoord)
                        .block("scc_unofficial:calculator_controller"));
            }
        }
        updateActiveMetadata();
        syncIfChanged();
        if (!viewers.isEmpty()) {
            syncViewersNow();
        }
    }

    private String labelOf() {
        return xCoord + "/" + yCoord + "/" + zCoord;
    }

    /** Read-only lines for {@code /scc report}; no player names and no item contents. */
    public static List<String> reportLines() {
        List<String> lines = new ArrayList<String>();
        synchronized (CONTROLLERS) {
            IdentityHashMap<TileEntityCalculatorController, Boolean> seen = new IdentityHashMap<TileEntityCalculatorController, Boolean>();
            for (Map.Entry<NetworkView, List<TileEntityCalculatorController>> entry : CONTROLLERS.entrySet()) {
                String key = io.github.miguelsilvaporto.sccport.processing.WorldOrderHost.networkKeyOf(entry.getKey());
                List<TileEntityCalculatorController> list = entry.getValue();
                if (list == null) {
                    continue;
                }
                for (TileEntityCalculatorController controller : list) {
                    if (controller == null || seen.put(controller, Boolean.TRUE) != null) {
                        continue;
                    }
                    lines.add(
                        "controller network=" + key
                            + " dim="
                            + (controller.worldObj == null || controller.worldObj.provider == null ? 0
                                : controller.worldObj.provider.dimensionId)
                            + " pos="
                            + controller.xCoord
                            + ","
                            + controller.yCoord
                            + ","
                            + controller.zCoord
                            + " online="
                            + controller.online
                            + " power="
                            + controller.powerEnabled
                            + " stored="
                            + controller.stored
                            + " capacity="
                            + controller.capacity
                            + " transfer="
                            + controller.transfer
                            + " nodes="
                            + controller.nodeCount
                            + " rate="
                            + controller.ratePerTick);
                }
            }
        }
        return lines;
    }

    private void dropAtController(ItemKey item, long amount) {
        if (item == null || amount <= 0L || worldObj == null || worldObj.isRemote) {
            return;
        }
        long remaining = amount;
        while (remaining > 0L) {
            int chunk = (int) Math.min(64L, remaining);
            ItemStack stack = item.toStack(chunk);
            EntityItem entity = new EntityItem(worldObj, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, stack);
            worldObj.spawnEntityInWorld(entity);
            remaining -= chunk;
        }
    }

    /** Mirrors online() into the block metadata ACTIVE bit (the original ACTIVE block state). */
    private void updateActiveMetadata() {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (!(block instanceof BlockCalculatorController)) {
            return;
        }
        int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        int next = BlockCalculatorController.withActive(meta, online);
        if (next != meta) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, next, 2);
        }
    }

    // fedReport is the value shown this second while fedLastSecond collects the next.
    private long fedReport;

    public long fedLastSecond() {
        return fedReport;
    }

    private List<TileEntityCalculatorController> controllersIn(NetworkView view) {
        synchronized (CONTROLLERS) {
            List<TileEntityCalculatorController> cached = CONTROLLERS.get(view);
            if (cached != null) {
                return cached;
            }
        }
        List<TileEntityCalculatorController> found = new ArrayList<TileEntityCalculatorController>();
        IdentityHashMap<TileEntityCalculatorController, Boolean> seen = new IdentityHashMap<TileEntityCalculatorController, Boolean>();
        for (NetworkView.Site site : view.sites()) {
            TileEntity tile;
            try {
                tile = worldObj.getTileEntity(site.x(), site.y(), site.z());
            } catch (Throwable ignored) {
                tile = null;
            }
            if (tile instanceof TileEntityCalculatorController
                && seen.put((TileEntityCalculatorController) tile, Boolean.TRUE) == null) {
                found.add((TileEntityCalculatorController) tile);
            }
        }
        List<TileEntityCalculatorController> result = Collections.unmodifiableList(found);
        synchronized (CONTROLLERS) {
            List<TileEntityCalculatorController> existing = CONTROLLERS.get(view);
            if (existing != null) {
                return existing;
            }
            CONTROLLERS.put(view, result);
        }
        return result;
    }

    private CountHolder recountCached(NetworkView view, ControllerConfig config) {
        Integer key = Integer.valueOf(config.powerFactor());
        synchronized (RECOUNTS) {
            Map<Integer, CountHolder> forView = RECOUNTS.get(view);
            if (forView != null) {
                CountHolder cached = forView.get(key);
                if (cached != null) {
                    return cached;
                }
            }
        }
        CountHolder computed = recount(view, config);
        synchronized (RECOUNTS) {
            Map<Integer, CountHolder> forView = RECOUNTS.get(view);
            if (forView == null) {
                forView = new LinkedHashMap<Integer, CountHolder>();
                RECOUNTS.put(view, forView);
            }
            CountHolder existing = forView.get(key);
            if (existing != null) {
                return existing;
            }
            forView.put(key, computed);
        }
        return computed;
    }

    private String surveyCached(NetworkView view, ControllerConfig config) {
        synchronized (SURVEYS) {
            String cached = SURVEYS.get(view);
            if (cached != null) {
                return cached;
            }
        }
        String computed = buildSurvey(view, config);
        synchronized (SURVEYS) {
            String existing = SURVEYS.get(view);
            if (existing != null) {
                return existing;
            }
            SURVEYS.put(view, computed);
        }
        return computed;
    }

    private void addController(List<ControllerRef> refs, Map<String, TileEntityCalculatorController> byLabel,
        TileEntityCalculatorController te) {
        String label = te.xCoord + "/" + te.yCoord + "/" + te.zCoord;
        if (byLabel.containsKey(label)) {
            return;
        }
        byLabel.put(label, te);
        refs.add(new ControllerRef(label, te));
    }

    private static final class CountHolder {

        int nodes;
        long rate;
        String breakdown = "";
        String groupBreakdown = "";
        Map<String, Long> groupCosts = Collections.<String, Long>emptyMap();
        Map<String, Integer> groupCounts = Collections.<String, Integer>emptyMap();
    }

    private CountHolder recount(NetworkView view, ControllerConfig config) {
        Map<String, long[]> byName = new LinkedHashMap<String, long[]>();
        Map<String, long[]> byGroup = new LinkedHashMap<String, long[]>();
        long rate = 0L;
        int nodes = 0;
        for (NetworkView.Site site : view.sites()) {
            nodes++;
            net.minecraft.block.Block block = worldObj.getBlock(site.x(), site.y(), site.z());
            if (block == null) {
                continue;
            }
            if (block instanceof BlockCable) {
                int meta = worldObj.getBlockMetadata(site.x(), site.y(), site.z());
                long cableCost = ControllerEnergy.costOf(ControllerHooks.rawCost(block), config.powerFactor());
                if (BlockCable.hasCable(meta)) {
                    addCost(byName, byGroup, block.getUnlocalizedName() + ".name", "cables", cableCost);
                    rate += cableCost;
                }
                TileEntity tile = worldObj.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityCable) {
                    TileEntityCable cable = (TileEntityCable) tile;
                    for (int side = 0; side < 6; side++) {
                        if (cable.getPart(side) != null) {
                            long partCost = ControllerEnergy.costOf(50, config.powerFactor());
                            addCost(byName, byGroup, "tile.storage_connector.name", "storage", partCost);
                            rate += partCost;
                        }
                    }
                    io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState[] panels = cable.panels();
                    for (int side = 0; side < 6; side++) {
                        io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState panel = panels == null ? null
                            : panels[side];
                        if (panel == null) {
                            continue;
                        }
                        String panelName;
                        int rawPanel;
                        switch (panel.kind()) {
                            case io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState.KIND_CRAFTING:
                                rawPanel = 150;
                                panelName = "tile.wall_crafting_terminal.name";
                                break;
                            case io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState.KIND_TERMINAL:
                                rawPanel = 100;
                                panelName = "tile.wall_terminal.name";
                                break;
                            case io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState.KIND_STORAGE_MONITOR:
                                rawPanel = 50;
                                panelName = "tile.storage_monitor.name";
                                break;
                            default:
                                rawPanel = 50;
                                panelName = "tile.crafting_monitor.name";
                                break;
                        }
                        long panelCost = ControllerEnergy.costOf(rawPanel, config.powerFactor());
                        addCost(byName, byGroup, panelName, PowerGroups.TERMINALS, panelCost);
                        rate += panelCost;
                    }
                }
                continue;
            }
            long raw;
            if (block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna
                || block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter
                || block instanceof io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter) {
                raw = ControllerHooks.rawCost(block, worldObj.getTileEntity(site.x(), site.y(), site.z()));
            } else {
                raw = ControllerHooks.rawCost(block);
            }
            long cost = ControllerEnergy.costOf((int) Math.min(Integer.MAX_VALUE, raw), config.powerFactor());
            if (block instanceof io.github.miguelsilvaporto.sccport.block.BlockStorageConnector) {
                addCost(byName, byGroup, block.getUnlocalizedName() + ".name", PowerGroups.STORAGE, cost);
                rate += cost;
            } else if (block instanceof BlockCalculatorController) {
                addCost(byName, byGroup, block.getUnlocalizedName() + ".name", PowerGroups.OTHER, cost);
            } else if (raw > 0) {
                String group = groupOfBlock(block);
                addCost(byName, byGroup, block.getUnlocalizedName() + ".name", group, cost);
                rate += cost;
            }
        }
        CountHolder holder = new CountHolder();
        holder.nodes = nodes;
        holder.rate = rate;
        holder.breakdown = encodeCosts(byName);
        holder.groupBreakdown = encodeCosts(byGroup);
        Map<String, Long> groupCosts = new LinkedHashMap<String, Long>();
        Map<String, Integer> groupCounts = new LinkedHashMap<String, Integer>();
        for (Map.Entry<String, long[]> entry : byGroup.entrySet()) {
            groupCounts.put(entry.getKey(), Integer.valueOf((int) Math.min(Integer.MAX_VALUE, entry.getValue()[0])));
            groupCosts.put(entry.getKey(), Long.valueOf(entry.getValue()[1]));
        }
        holder.groupCosts = groupCosts;
        holder.groupCounts = groupCounts;
        return holder;
    }

    private static void addCost(Map<String, long[]> byName, Map<String, long[]> byGroup, String name, String group,
        long cost) {
        long[] nameRow = byName.get(name);
        if (nameRow == null) {
            nameRow = new long[2];
            byName.put(name, nameRow);
        }
        nameRow[0]++;
        nameRow[1] += cost;
        long[] groupRow = byGroup.get(group);
        if (groupRow == null) {
            groupRow = new long[2];
            byGroup.put(group, groupRow);
        }
        groupRow[0]++;
        groupRow[1] += cost;
    }

    private static String groupOfBlock(net.minecraft.block.Block block) {
        if (block instanceof io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter) {
            return PowerGroups.CRAFTERS;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator) {
            return PowerGroups.ACCELERATORS;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter
            || block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver
            || block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna) {
            return PowerGroups.WIRELESS;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter) {
            return PowerGroups.TERMINALS;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester
            || block instanceof io.github.miguelsilvaporto.sccport.sky.BlockGreatHarvester) {
            return PowerGroups.HARVESTERS;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor) {
            return PowerGroups.DISTRIBUTOR;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.forge.BlockStarForge) {
            return PowerGroups.FORGE;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator
            || block instanceof io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator) {
            return PowerGroups.MACHINES;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockRequester
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockInterface
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockConstructor
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockDestructor
            || block instanceof io.github.miguelsilvaporto.sccport.parts.BlockItemCollector
            || block instanceof io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator) {
            return PowerGroups.LOGISTICS;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate) {
            return PowerGroups.OTHER;
        }
        return PowerGroups.MACHINES;
    }

    private static String encodeCosts(Map<String, long[]> rows) {
        List<Map.Entry<String, long[]>> list = new ArrayList<Map.Entry<String, long[]>>(rows.entrySet());
        list.sort(new Comparator<Map.Entry<String, long[]>>() {

            @Override
            public int compare(Map.Entry<String, long[]> left, Map.Entry<String, long[]> right) {
                return Long.compare(right.getValue()[1], left.getValue()[1]);
            }
        });
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, long[]> entry : list) {
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(entry.getKey())
                .append('\t')
                .append(entry.getValue()[0])
                .append('\t')
                .append(entry.getValue()[1]);
        }
        return out.toString();
    }

    private String buildSurvey(NetworkView view, ControllerConfig config) {
        StringBuilder out = new StringBuilder();
        for (ControllerTier tier : ControllerTier.values()) {
            if (tier == ControllerTier.BASIC) {
                continue;
            }
            List<UpgradeSite> sites = ControllerWorldAdapter.candidates(this, view, tier);
            if (sites.isEmpty()) {
                continue;
            }
            int stones = 0;
            for (UpgradeSite site : sites) {
                stones += tier.ordinal() - site.from()
                    .ordinal();
            }
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(tier.id())
                .append('\t')
                .append(sites.size())
                .append('\t')
                .append(stones);
        }
        return out.toString();
    }

    // ---------------------------------------------------------------------------------------
    // Player actions from the window
    // ---------------------------------------------------------------------------------------

    public boolean handleAction(EntityPlayer player, String action) {
        if (player == null || action == null || worldObj == null || worldObj.isRemote) {
            return false;
        }
        if (player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) > 64.0D) {
            return false;
        }
        NetworkView view = networkView();
        if (view == null) {
            return false;
        }
        if ("unwatch".equals(action)) {
            viewers.remove(player.getUniqueID());
            return true;
        }
        io.github.miguelsilvaporto.sccport.security.SccSecurity.Right required = action.startsWith("rule:")
            ? io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.ORDER
            : io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.BUILD;
        if (!io.github.miguelsilvaporto.sccport.security.SccSecurity.check(player, view, required)) {
            return false;
        }
        ControllerConfig config = ControllerConfig.get();
        energy.applyConfig(config);
        if ("watch".equals(action)) {
            viewers.add(player.getUniqueID());
            syncViewersNow();
            return true;
        }
        if ("unwatch".equals(action)) {
            viewers.remove(player.getUniqueID());
            return true;
        }
        if (isSharedAction(action)) {
            TileEntityCalculatorController lead = ControllerRules.lead(worldObj, view);
            if (lead != null && lead != this) {
                boolean result = lead.handleSharedAction(player, action);
                syncViewersNow();
                return result;
            }
            return handleSharedAction(player, action);
        }
        if ("stop".equals(action)) {
            if (run != null && run.stop()) {
                onRunFinished();
                notifyBar(player, new ChatComponentTranslation("scc.msg.upgrade.net.stopped"));
                markDirty();
                syncNow();
            }
            return true;
        }
        if ("cancel".equals(action)) {
            clearPreview();
            syncNow();
            return true;
        }
        if (action.startsWith("?") || action.startsWith("!")) {
            boolean preview = action.charAt(0) == '?';
            String body = action.substring(1);
            String[] parts = body.split(";", 2);
            ControllerTier target = ControllerTier.byId(parts[0]);
            if (target == null || target == ControllerTier.BASIC) {
                clearPreview();
                syncNow();
                return true;
            }
            String priorityText = parts.length > 1 && !parts[1].isEmpty() ? parts[1]
                : (upgradePriority.isEmpty() ? null : upgradePriority);
            UpgradeSelection selection = priorityText == null ? UpgradeSelection.defaults()
                : UpgradeSelection.parse(priorityText);
            List<UpgradeSite> candidates = ControllerWorldAdapter.candidates(this, view, target);
            Autocrafting crafting = new ControllerCraftingAdapter(this);
            ControllerStorage storage = new NetworkStorage(view);
            TierStones stones = ControllerHooks.stones();
            UpgradePlan plan = UpgradePlan.plan(candidates, target, selection, storage, crafting, stones);
            if (preview) {
                setPreview(plan, selection, candidates);
                markDirty();
                syncNow();
                return true;
            }
            if (plan.chosenBlocks() <= 0) {
                clearPreview();
                notifyBar(player, new ChatComponentTranslation("scc.msg.upgrade.net.nostones"));
                syncNow();
                return true;
            }
            this.upgradePriority = selection.priorityString();
            this.run = UpgradeRun.start(
                plan,
                new ControllerWorldAdapter(this),
                new ControllerDynamicStorage(this),
                new ControllerCraftingAdapter(this),
                stones);
            this.runBy = player.getCommandSenderName();
            this.runFinishedAt = 0L;
            clearPreview();
            IChatComponent tierName = new ChatComponentTranslation("scc.tier." + target.id());
            if (plan.chosenBlocks() >= plan.totalBlocks()) {
                notifyBar(
                    player,
                    new ChatComponentTranslation(
                        "scc.msg.upgrade.net.started",
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers
                            .args(tierName, Integer.valueOf(plan.chosenBlocks()), Long.valueOf(plan.totalStones()))));
            } else {
                notifyBar(
                    player,
                    new ChatComponentTranslation(
                        "scc.msg.upgrade.net.started.part",
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                            Integer.valueOf(plan.chosenBlocks()),
                            Integer.valueOf(plan.totalBlocks()),
                            tierName,
                            Long.valueOf(plan.chosenStones()))));
            }
            markDirty();
            syncNow();
            return true;
        }
        return false;
    }

    private static boolean isSharedAction(String action) {
        return action.startsWith("rule:") || action.startsWith("recipe:")
            || action.startsWith("compress:")
            || action.startsWith("timeout:")
            || action.startsWith("power:");
    }

    private boolean applyPowerAction(String op) {
        if (op == null) {
            return false;
        }
        boolean changed;
        if ("on".equals(op)) {
            powerLedger.setEnabled(true);
            changed = true;
        } else if ("off".equals(op)) {
            powerLedger.setEnabled(false);
            changed = true;
        } else if ("reset".equals(op)) {
            powerLedger.resetOrder();
            changed = true;
        } else if (op.startsWith("up:")) {
            changed = powerLedger.move(op.substring(3), -1);
        } else if (op.startsWith("down:")) {
            changed = powerLedger.move(op.substring(5), 1);
        } else {
            return false;
        }
        if (!changed) {
            return false;
        }
        NetworkView view = networkView();
        if (view != null) {
            view.setShedGroups(powerLedger.shed());
        }
        this.powerView = readPowerView();
        return true;
    }

    private boolean handleSharedAction(EntityPlayer player, String action) {
        if (action.startsWith("rule:")) {
            String error = standingOrders.apply(action.substring("rule:".length()));
            if (error == null) {
                markDirty();
                syncViewersNow();
            } else {
                notify(player, new ChatComponentTranslation("scc.msg.rules." + error));
            }
            return true;
        }
        if (action.startsWith("recipe:")) {
            String op = action.substring("recipe:".length());
            String error = applyRecipeRule(op, player == null ? "" : player.getCommandSenderName());
            if (error != null) {
                notify(player, new ChatComponentTranslation("scc.msg.reciperules." + error));
            }
            return true;
        }
        if (action.startsWith("compress:")) {
            try {
                setCompressMode(
                    Integer.parseInt(
                        action.substring("compress:".length())
                            .trim()));
            } catch (NumberFormatException ignored) {
                return true;
            }
            return true;
        }
        if (action.startsWith("timeout:")) {
            try {
                setOrderTimeoutSeconds(
                    Integer.parseInt(
                        action.substring("timeout:".length())
                            .trim()));
            } catch (NumberFormatException ignored) {
                return true;
            }
            return true;
        }
        if (action.startsWith("power:")) {
            String op = action.substring("power:".length());
            if (applyPowerAction(op)) {
                markDirty();
                syncViewersNow();
                syncNow();
            }
            return true;
        }
        return false;
    }

    private ControllerSyncData snapshotOf(NetworkView view) {
        TileEntityCalculatorController lead = ControllerRules.lead(worldObj, view);
        TileEntityCalculatorController source = lead == null ? this : lead;
        long now = worldObj.getTotalWorldTime();
        if (cachedNetworkBase == null || now < cachedNetworkBaseAt || now - cachedNetworkBaseAt >= 100L) {
            cachedNetworkBase = ControllerSyncData.captureNetwork(worldObj, view);
            cachedNetworkBaseAt = now;
        }
        return ControllerSyncData.capture(worldObj, view, source, this, cachedNetworkBase);
    }

    /** One snapshot for a player who looks from afar. */
    public void syncTo(EntityPlayerMP player) {
        NetworkView view = networkView();
        if (view != null) {
            ControllerNetwork.sendSync(player, xCoord, yCoord, zCoord, snapshotOf(view));
        }
    }

    /** What the window shows of this controller itself. */
    public NBTTagCompound remoteState() {
        NBTTagCompound tag = new NBTTagCompound();
        writeSync(tag);
        return tag;
    }

    public void readRemoteState(NBTTagCompound tag) {
        readSync(tag);
    }

    /** Sends the current network snapshot only to players who have this controller window open. */
    public void syncViewersNow() {
        if (worldObj == null || worldObj.isRemote || viewers.isEmpty()) {
            return;
        }
        NetworkView view = networkView();
        if (view == null) {
            return;
        }
        ControllerSyncData data = snapshotOf(view);
        for (Iterator<UUID> iterator = viewers.iterator(); iterator.hasNext();) {
            UUID id = iterator.next();
            EntityPlayer target = null;
            try {
                target = worldObj.func_152378_a(id);
            } catch (Throwable ignored) {
                // player list not available
            }
            if (target == null) {
                iterator.remove();
                continue;
            }
            if (target instanceof EntityPlayerMP) {
                if (!io.github.miguelsilvaporto.sccport.security.SccSecurity
                    .may(target, view, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.BUILD)) {
                    iterator.remove();
                    continue;
                }
                ControllerNetwork.sendSync((EntityPlayerMP) target, xCoord, yCoord, zCoord, data);
            }
        }
    }

    private void setPreview(UpgradePlan plan, UpgradeSelection selection, List<UpgradeSite> candidates) {
        previewTier = plan.target()
            .id();
        previewBlocks = plan.chosenBlocks();
        previewMax = plan.maxUpgradable();
        previewOf = plan.totalBlocks();
        previewStones = (int) Math.min(Integer.MAX_VALUE, plan.totalStones());
        previewEverything = plan.isEverything();
        previewPriority = selection.priorityString();
        StringBuilder rows = new StringBuilder();
        for (UpgradePlan.StepRow row : plan.rows()) {
            if (rows.length() > 0) {
                rows.append('\n');
            }
            String itemId = "";
            int damage = 0;
            if (row.stone() != null) {
                try {
                    itemId = net.minecraft.item.Item.itemRegistry.getNameForObject(
                        row.stone()
                            .getItem());
                } catch (Throwable ignored) {
                    itemId = "";
                }
                damage = row.stone()
                    .getDamage();
            }
            rows.append(itemId)
                .append('\t')
                .append(damage)
                .append('\t')
                .append(row.needed())
                .append('\t')
                .append(row.stored())
                .append('\t')
                .append(row.craftable())
                .append('\t')
                .append(row.missing());
        }
        previewRows = rows.toString();

        Map<UpgradeGroup, Integer> totalByGroup = new EnumMap<UpgradeGroup, Integer>(UpgradeGroup.class);
        for (UpgradeSite site : candidates) {
            Integer current = totalByGroup.get(site.group());
            totalByGroup.put(site.group(), Integer.valueOf(current == null ? 1 : current + 1));
        }
        Map<UpgradeGroup, Integer> chosenByGroup = new EnumMap<UpgradeGroup, Integer>(UpgradeGroup.class);
        for (UpgradeSite site : plan.chosenSites()) {
            Integer current = chosenByGroup.get(site.group());
            chosenByGroup.put(site.group(), Integer.valueOf(current == null ? 1 : current + 1));
        }
        StringBuilder groups = new StringBuilder();
        for (UpgradeGroup group : selection.order()) {
            if (!totalByGroup.containsKey(group)) {
                // As in the original, only what stands in this network has a line.
                continue;
            }
            if (groups.length() > 0) {
                groups.append('\n');
            }
            Integer total = totalByGroup.get(group);
            Integer chosen = chosenByGroup.get(group);
            groups.append(group.id())
                .append('\t')
                .append(total == null ? 0 : total.intValue())
                .append('\t')
                .append(chosen == null ? 0 : chosen.intValue())
                .append('\t')
                .append(
                    selection.off()
                        .contains(group) ? 1 : 0);
            String block = "";
            int[] tiers = new int[ControllerTier.values().length];
            for (UpgradeSite site : candidates) {
                if (site.group() == group) {
                    block = block.isEmpty() ? site.blockId() : block;
                    tiers[site.from()
                        .ordinal()]++;
                }
            }
            groups.append('\t')
                .append(block)
                .append('\t');
            for (ControllerTier tier : ControllerTier.values()) {
                if (tiers[tier.ordinal()] > 0) {
                    groups.append(tier.id())
                        .append('=')
                        .append(tiers[tier.ordinal()])
                        .append(';');
                }
            }
        }
        previewGroups = groups.toString();
    }

    private void clearPreview() {
        previewTier = "";
        previewRows = "";
        previewGroups = "";
        previewPriority = "";
        previewBlocks = 0;
        previewMax = 0;
        previewOf = 0;
        previewStones = 0;
        previewEverything = false;
    }

    private void onRunFinished() {
        if (worldObj == null || run == null) {
            return;
        }
        runFinishedAt = worldObj.getTotalWorldTime();
        EntityPlayer starter = null;
        if (runBy != null && !runBy.isEmpty()) {
            for (Object object : worldObj.playerEntities) {
                if (object instanceof EntityPlayer && runBy.equals(((EntityPlayer) object).getCommandSenderName())) {
                    starter = (EntityPlayer) object;
                    break;
                }
            }
        }
        if (starter != null && run.target() != null) {
            IChatComponent tierName = new ChatComponentTranslation(
                "scc.tier." + run.target()
                    .id());
            String kind = run.resultKind();
            if ("done".equals(kind)) {
                if (run.reached() >= run.blocks()) {
                    notifyBar(
                        starter,
                        new ChatComponentTranslation(
                            "scc.msg.upgrade.net.done",
                            io.github.miguelsilvaporto.sccport.lang.ChatNumbers
                                .args(Integer.valueOf(run.reached()), tierName)));
                } else {
                    notifyBar(
                        starter,
                        new ChatComponentTranslation(
                            "scc.msg.upgrade.net.done.rest",
                            io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                                Integer.valueOf(run.reached()),
                                Integer.valueOf(run.blocks()),
                                tierName,
                                Integer.valueOf(Math.max(0, run.blocks() - run.reached())))));
                }
            } else if ("nocraft".equals(kind) || "noplanner".equals(kind) || "failed".equals(kind)) {
                String stoneName = run.resultStone() == null ? "?"
                    : run.resultStone()
                        .toStack(1)
                        .getDisplayName();
                IChatComponent message = new ChatComponentTranslation(
                    "scc.msg.upgrade.net.halt." + kind,
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                        Integer.valueOf(run.reached()),
                        Integer.valueOf(run.blocks()),
                        tierName,
                        new ChatComponentText(stoneName)));
                if (!run.missingItems()
                    .isEmpty()) {
                    IChatComponent missing = null;
                    for (Map.Entry<ItemKey, Long> entry : run.missingItems()
                        .entrySet()) {
                        if (missing == null) {
                            missing = new ChatComponentText("");
                        } else {
                            missing.appendSibling(new ChatComponentText(", "));
                        }
                        missing.appendSibling(
                            io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(
                                entry.getValue()
                                    .longValue()));
                        missing.appendSibling(
                            new ChatComponentText(
                                "x " + entry.getKey()
                                    .toStack(1)
                                    .getDisplayName()));
                    }
                    message.appendSibling(
                        new ChatComponentText(" ").appendSibling(
                            new ChatComponentTranslation(
                                "scc.msg.upgrade.net.halt.missing",
                                missing == null ? new ChatComponentText("") : missing)));
                }
                notifyBar(starter, message);
            }
        }
    }

    private static void notify(EntityPlayer player, IChatComponent message) {
        if (player != null && message != null) {
            player.addChatMessage(message);
        }
    }

    private static void notifyBar(EntityPlayer player, IChatComponent message) {
        if (player != null && message != null) {
            SccNotices.actionBar(player, message);
        }
    }

    // ---------------------------------------------------------------------------------------
    // Sync to the window (description packet every second or when an action changes state)
    // ---------------------------------------------------------------------------------------

    private String signature() {
        return stored + "|"
            + capacity
            + "|"
            + transfer
            + "|"
            + powerEnabled
            + "|"
            + online
            + "|"
            + resting
            + "|"
            + leadAt
            + "|"
            + nodeCount
            + "|"
            + ratePerTick
            + "|"
            + fedReport
            + "|"
            + usedLastSecond
            + "|"
            + batteryStored
            + "|"
            + batteryCapacity
            + "|"
            + breakdown
            + "|"
            + groupBreakdown
            + "|"
            + survey
            + "|"
            + previewTier
            + "|"
            + previewRows
            + "|"
            + previewGroups
            + "|"
            + previewPriority
            + "|"
            + previewBlocks
            + "|"
            + previewMax
            + "|"
            + previewOf
            + "|"
            + previewStones
            + "|"
            + previewEverything
            + "|"
            + runTarget
            + "|"
            + runStatus
            + "|"
            + runWaitStone
            + "|"
            + runDone
            + "|"
            + runTotalSteps
            + "|"
            + runReached
            + "|"
            + runBlocks
            + "|"
            + runOf
            + "|"
            + runSkipped
            + "|"
            + runResultKind
            + "|"
            + runFinishedAt
            + "|"
            + powerLedger.signature();
    }

    private void syncIfChanged() {
        String now = signature();
        if (!now.equals(lastSentSignature)) {
            lastSentSignature = now;
            syncNow();
        }
    }

    public void syncNow() {
        lastSentSignature = signature();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    private void writeSync(NBTTagCompound tag) {
        tag.setLong("CEnergy", stored);
        tag.setInteger("CMax", capacity);
        tag.setInteger("CTransfer", transfer);
        tag.setBoolean("CPower", powerEnabled);
        tag.setBoolean("COnline", online);
        tag.setBoolean("CResting", resting);
        tag.setString("CLead", leadAt);
        tag.setInteger("CNodes", nodeCount);
        tag.setLong("CRate", ratePerTick);
        tag.setLong("CFed", fedReport);
        tag.setLong("CUsed", usedLastSecond);
        tag.setLong("CBat", batteryStored);
        tag.setLong("CBatMax", batteryCapacity);
        tag.setString("CBreak", breakdown);
        tag.setString("CGroups", groupBreakdown);
        tag.setString("CSurvey", survey);
        tag.setString("CPTier", previewTier);
        tag.setString("CPRows", previewRows);
        tag.setString("CPGroups", previewGroups);
        tag.setString("CPPrio", previewPriority);
        tag.setInteger("CPBlocks", previewBlocks);
        tag.setInteger("CPMax", previewMax);
        tag.setInteger("CPOf", previewOf);
        tag.setInteger("CPStones", previewStones);
        tag.setBoolean("CPEverything", previewEverything);
        tag.setString("CRTarget", runTarget);
        tag.setString("CRStatus", runStatus);
        tag.setString("CRWait", runWaitStone);
        tag.setInteger("CRDone", runDone);
        tag.setInteger("CRSteps", runTotalSteps);
        tag.setInteger("CRReached", runReached);
        tag.setInteger("CRBlocks", runBlocks);
        tag.setInteger("CROf", runOf);
        tag.setInteger("CRSkipped", runSkipped);
        tag.setString("CRKind", runResultKind);
        tag.setLong("CRAt", runFinishedAt);
        tag.setLong("CNow", worldObj == null ? 0L : worldObj.getTotalWorldTime());
        NBTTagCompound pw = new NBTTagCompound();
        powerLedger.writeView(pw, lastGroupCosts, lastGroupCounts);
        tag.setTag("CLedger", pw);
    }

    private void readSync(NBTTagCompound tag) {
        stored = tag.getLong("CEnergy");
        capacity = tag.getInteger("CMax");
        transfer = tag.getInteger("CTransfer");
        powerEnabled = tag.getBoolean("CPower");
        online = tag.getBoolean("COnline");
        resting = tag.getBoolean("CResting");
        leadAt = tag.getString("CLead");
        nodeCount = tag.getInteger("CNodes");
        ratePerTick = tag.getLong("CRate");
        fedReport = tag.getLong("CFed");
        usedLastSecond = tag.getLong("CUsed");
        batteryStored = tag.getLong("CBat");
        batteryCapacity = tag.getLong("CBatMax");
        breakdown = tag.getString("CBreak");
        groupBreakdown = tag.getString("CGroups");
        survey = tag.getString("CSurvey");
        previewTier = tag.getString("CPTier");
        previewRows = tag.getString("CPRows");
        previewGroups = tag.getString("CPGroups");
        previewPriority = tag.getString("CPPrio");
        previewBlocks = tag.getInteger("CPBlocks");
        previewMax = tag.getInteger("CPMax");
        previewOf = tag.getInteger("CPOf");
        previewStones = tag.getInteger("CPStones");
        previewEverything = tag.getBoolean("CPEverything");
        runTarget = tag.getString("CRTarget");
        runStatus = tag.getString("CRStatus");
        runWaitStone = tag.getString("CRWait");
        runDone = tag.getInteger("CRDone");
        runTotalSteps = tag.getInteger("CRSteps");
        runReached = tag.getInteger("CRReached");
        runBlocks = tag.getInteger("CRBlocks");
        runOf = tag.getInteger("CROf");
        runSkipped = tag.getInteger("CRSkipped");
        runResultKind = tag.getString("CRKind");
        runFinishedAt = tag.getLong("CRAt");
        if (tag.hasKey("CLedger")) {
            powerView = PowerLedger.View.read(tag.getCompoundTag("CLedger"));
        } else {
            powerView = PowerLedger.View.EMPTY;
        }
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeSync(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        readSync(pkt.func_148857_g());
    }

    // ---------------------------------------------------------------------------------------
    // NBT save/load
    // ---------------------------------------------------------------------------------------

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        energy.applyConfig(ControllerConfig.get());
        tag.setInteger("Energy", (int) Math.min(Integer.MAX_VALUE, energy.stored()));
        tag.setString("UpgradePriority", upgradePriority);
        tag.setString("RunBy", runBy);
        tag.setLong("RunFinishedAt", runFinishedAt);
        if (compressMode != 0) {
            tag.setInteger("cmpmode", compressMode);
        }
        if (orderTimeout != 0) {
            tag.setInteger("ordertimeout", orderTimeout);
        }
        if (!standingOrders.isEmpty()) {
            tag.setString("rules", standingOrders.encode());
        }
        if (!recipeRules.isEmpty()) {
            tag.setString("reciperules", recipeRules.encode());
        }
        orderBook.save(tag);
        stockWatch.save(tag);
        if (networkTags.size() > 0) {
            tag.setTag("networkTags", networkTags.write());
        }
        powerLedger.save(tag);
        String imported = recipeRules.importedText();
        if (!imported.isEmpty()) {
            tag.setString("rrimported", imported);
        }
        if (run != null) {
            NBTTagCompound runTag = new NBTTagCompound();
            run.save(runTag, RegistryItemCodec.INSTANCE);
            tag.setTag("UpgradeRun", runTag);
        }
        if (owner != null) {
            tag.setString("owner", owner.toString());
            tag.setString("ownerName", ownerName);
        }
        if (!rights.isEmpty()) {
            net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
            for (Map.Entry<UUID, Integer> entry : rights.entrySet()) {
                NBTTagCompound entryTag = new NBTTagCompound();
                entryTag.setString(
                    "id",
                    entry.getKey()
                        .toString());
                String name = names.get(entry.getKey());
                entryTag.setString("name", name == null ? "" : name);
                entryTag.setInteger(
                    "bits",
                    entry.getValue()
                        .intValue());
                list.appendTag(entryTag);
            }
            tag.setTag("trusted", list);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        energy.applyConfig(ControllerConfig.get());
        energy.setStored(tag.getInteger("Energy"));
        upgradePriority = tag.getString("UpgradePriority");
        runBy = tag.getString("RunBy");
        runFinishedAt = tag.getLong("RunFinishedAt");
        compressMode = Math.max(0, Math.min(3, tag.getInteger("cmpmode")));
        orderTimeout = Math.max(-1, Math.min(604800, tag.getInteger("ordertimeout")));
        standingOrders.loadEncoded(tag.getString("rules"));
        recipeRules.loadFrom(RecipeRules.decode(tag.getString("reciperules")));
        if (tag.hasKey("rrimported")) {
            recipeRules.readImported(tag.getString("rrimported"));
        }
        orderBook.load(tag);
        stockWatch.load(tag);
        networkTags.clear();
        if (tag.hasKey("networkTags", 10)) {
            io.github.miguelsilvaporto.sccport.tag.NetworkTags loaded = io.github.miguelsilvaporto.sccport.tag.NetworkTags
                .read(tag.getCompoundTag("networkTags"));
            networkTags
                .setAll(new java.util.ArrayList<io.github.miguelsilvaporto.sccport.tag.NetworkTag>(loaded.getTags()));
        }
        powerLedger.load(tag);
        if (tag.hasKey("UpgradeRun")) {
            run = UpgradeRun.load(
                tag.getCompoundTag("UpgradeRun"),
                RegistryItemCodec.INSTANCE,
                new ControllerWorldAdapter(this),
                new ControllerDynamicStorage(this),
                new ControllerCraftingAdapter(this),
                ControllerHooks.stones());
        }
        owner = null;
        ownerName = "";
        if (tag.hasKey("owner")) {
            try {
                owner = UUID.fromString(tag.getString("owner"));
            } catch (IllegalArgumentException ignored) {
                owner = null;
            }
            ownerName = tag.getString("ownerName");
        }
        rights.clear();
        names.clear();
        net.minecraft.nbt.NBTTagList trusted = tag.getTagList("trusted", 10);
        for (int i = 0; i < trusted.tagCount(); i++) {
            NBTTagCompound entryTag = trusted.getCompoundTagAt(i);
            if (!entryTag.hasKey("id")) {
                continue;
            }
            try {
                UUID id = UUID.fromString(entryTag.getString("id"));
                if (owner != null && owner.equals(id)) {
                    continue;
                }
                rights.put(
                    id,
                    Integer.valueOf(
                        entryTag.getInteger("bits")
                            & io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.ALL));
                names.put(id, entryTag.getString("name"));
            } catch (IllegalArgumentException ignored) {
                // A broken entry must not keep the rest of the trusted list from loading.
            }
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        viewers.clear();
    }

    // ---------------------------------------------------------------------------------------
    // Accessors for the window
    // ---------------------------------------------------------------------------------------

    public boolean isOnline() {
        return online;
    }

    public boolean isResting() {
        return resting;
    }

    public String leadAt() {
        return leadAt;
    }

    public int nodeCount() {
        return nodeCount;
    }

    public long ratePerTick() {
        return ratePerTick;
    }

    public long stored() {
        return stored;
    }

    public int capacity() {
        return capacity;
    }

    public int transfer() {
        return transfer;
    }

    public boolean powerEnabled() {
        return powerEnabled;
    }

    public long usedLastSecond() {
        return usedLastSecond;
    }

    public long fedLastSecondValue() {
        return fedReport;
    }

    public long batteryStored() {
        return batteryStored;
    }

    public long batteryCapacity() {
        return batteryCapacity;
    }

    public String breakdown() {
        return breakdown;
    }

    public String groupBreakdown() {
        return groupBreakdown;
    }

    public PowerLedger.View powerView() {
        return powerView;
    }

    public PowerLedger powerLedger() {
        return powerLedger;
    }

    private PowerLedger.View readPowerView() {
        NBTTagCompound tag = new NBTTagCompound();
        powerLedger.writeView(tag, lastGroupCosts, lastGroupCounts);
        return PowerLedger.View.read(tag);
    }

    private static long effectiveRate(Map<String, Long> groupCosts, PowerLedger ledger) {
        if (groupCosts == null || groupCosts.isEmpty()) {
            return 0L;
        }
        long rate = 0L;
        for (Map.Entry<String, Long> entry : groupCosts.entrySet()) {
            if (ledger == null || !ledger.isShed(entry.getKey())) {
                rate += entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
            }
        }
        return rate;
    }

    public String survey() {
        return survey;
    }

    public String previewTier() {
        return previewTier;
    }

    public String previewRows() {
        return previewRows;
    }

    public String previewGroups() {
        return previewGroups;
    }

    public String previewPriority() {
        return previewPriority;
    }

    public int previewBlocks() {
        return previewBlocks;
    }

    public int previewMax() {
        return previewMax;
    }

    public int previewOf() {
        return previewOf;
    }

    public int previewStones() {
        return previewStones;
    }

    public boolean previewEverything() {
        return previewEverything;
    }

    public String runTarget() {
        return runTarget;
    }

    public String runStatus() {
        return runStatus;
    }

    public String runWaitStone() {
        return runWaitStone;
    }

    public int runDone() {
        return runDone;
    }

    public int runTotalSteps() {
        return runTotalSteps;
    }

    public int runReached() {
        return runReached;
    }

    public int runBlocks() {
        return runBlocks;
    }

    public int runOf() {
        return runOf;
    }

    public int runSkipped() {
        return runSkipped;
    }

    public String runResultKind() {
        return runResultKind;
    }

    public long runFinishedAt() {
        return runFinishedAt;
    }

    public World world() {
        return worldObj;
    }

    // Cables and generators of other mods only talk to a block that declares the CoFH interface.

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return receiveEnergy(maxReceive, simulate);
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return getEnergyStored();
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return getMaxEnergyStored();
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
