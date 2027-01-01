/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Logic Calculator block entity: node evaluation, actions, radio, orders, surplus, NBT and
 * live editor state, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/LogicCalculatorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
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
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.common.util.ForgeDirection;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.jobs.JobEndLog;
import io.github.miguelsilvaporto.sccport.jobs.JobNotices;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.order.NetworkFluidStore;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.processing.MachineTarget;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;

/** One Logic Calculator: stores a plan and runs it twice a second (or every tick with a Blinker). */
public class TileEntityLogicCalculator extends TileEntity implements BlockSettingsHost {

    public static final int PERIOD = 10;
    public static final int LIVE_PERIOD = 40;
    public static final double VIEWER_REACH = 12.0D;
    private static final Logger LOG = LogManager.getLogger("scc_logic");

    private LogicPlan plan = new LogicPlan();
    private String planText = LogicPlan.HEADER + "\n";
    private UUID owner;
    private final Map<Integer, long[]> state = new HashMap<Integer, long[]>();
    private final int[] signal = new int[6];
    private final Map<Integer, Long> jobIds = new LinkedHashMap<Integer, Long>();

    private transient final Map<Integer, String> errors = new LinkedHashMap<Integer, String>();
    private transient final Map<Long, LogicPlan.Link> inbound = new HashMap<Long, LogicPlan.Link>();
    private transient List<LogicPlan.Node> order = Collections.emptyList();
    private transient int[] orderIds = new int[0];
    private transient LogicPlan.Type[] orderTypes = new LogicPlan.Type[0];
    private transient long[] orderValues = new long[0];
    private transient boolean[] orderSeen = new boolean[0];
    private transient int[][] inputSources = new int[0][];
    private transient long[][] inputDefaults = new long[0][];
    private transient String[][] inputDefaultKeys = new String[0][];
    private transient Map<Integer, Integer> orderIndex = Collections.emptyMap();
    private transient long[] inputScratch = new long[4];
    private transient boolean everyTick;
    private transient boolean needsNetwork;
    private transient int activeActions;
    private final transient Map<Integer, LogicOrders.PlanOutcome> pendingOutcomes = new HashMap<Integer, LogicOrders.PlanOutcome>();
    private transient long tick;
    private transient long lastLiveSent;
    private transient final Set<Integer> pendingEdges = new HashSet<Integer>();
    private transient final Map<Integer, ProcessingOrderJob> activeJobs = new HashMap<Integer, ProcessingOrderJob>();
    private transient final Map<UUID, Long> viewers = new WeakHashMap<UUID, Long>();
    private transient String radioScope;
    private transient UUID radioScopeOwner;

    public TileEntityLogicCalculator() {
        rebuild();
    }

    // ---------------------------------------------------------------------
    // Plan and editor state
    // ---------------------------------------------------------------------

    public LogicPlan plan() {
        return plan;
    }

    public String planText() {
        return planText == null ? LogicPlan.HEADER + "\n" : planText;
    }

    @Override
    public NBTTagCompound captureSettings() {
        String text = planText();
        if (text.equals(LogicPlan.HEADER + "\n")) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("plan", text);
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        String text = settings == null ? "" : settings.getString("plan");
        LogicPlan decoded = LogicPlan.decode(text);
        if (decoded == null || decoded.validate() != null) {
            decoded = new LogicPlan();
            text = LogicPlan.HEADER + "\n";
        }
        setPlan(decoded, text);
        state.clear();
        clearValues();
        errors.clear();
        pendingEdges.clear();
        activeJobs.clear();
        jobIds.clear();
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    public int nodeCount() {
        return plan.nodes.size();
    }

    public int linkCount() {
        return plan.links.size();
    }

    public boolean everyTick() {
        return everyTick;
    }

    public UUID owner() {
        return owner;
    }

    public void setOwner(UUID value) {
        if ((owner == null && value == null) || (owner != null && owner.equals(value))) {
            return;
        }
        owner = value;
        radioScope = null;
        radioScopeOwner = null;
        markDirty();
    }

    /** Saves a text plan from the editor or server; returns null on success or an error key. */
    public String applyFromEditor(EntityPlayer player, String text) {
        if (worldObj == null || worldObj.isRemote) {
            return "format";
        }
        if (text == null) {
            return "format";
        }
        if (text.length() > LogicPlan.MAX_TEXT) {
            return "size";
        }
        LogicPlan decoded = LogicPlan.decode(text);
        if (decoded == null) {
            return "format";
        }
        String error = decoded.validate();
        if (error != null) {
            return error;
        }
        if (SccSecurity.securityEnabled() && player != null && !LogicAccess.mayEdit(player, this)) {
            return "rights";
        }
        for (LogicPlan.Node node : decoded.nodes) {
            if ("surplus".equals(node.type) && !LogicAccess.mayTake(player, this)) {
                return "rightstake";
            }
        }
        setPlan(decoded, decoded.encode());
        if (owner == null && player != null) {
            owner = player.getUniqueID();
            radioScope = null;
        }
        markDirty();
        return null;
    }

    /** Test / benchmark hook: installs a plan without validation (used for 200 node timing). */
    void setPlanUncheckedForTests(LogicPlan value) {
        setPlan(value == null ? new LogicPlan() : value, value == null ? LogicPlan.HEADER + "\n" : value.encode());
    }

    private void setPlan(LogicPlan value, String text) {
        plan = value == null ? new LogicPlan() : value;
        planText = text == null ? "" : text;
        rebuild();
        Set<Integer> ids = new HashSet<Integer>();
        for (LogicPlan.Node node : plan.nodes) {
            ids.add(Integer.valueOf(node.id));
        }
        state.keySet()
            .retainAll(ids);
        errors.keySet()
            .retainAll(ids);
        pendingEdges.retainAll(ids);
        jobIds.keySet()
            .retainAll(ids);
        activeJobs.keySet()
            .retainAll(ids);
    }

    private void rebuild() {
        int[] oldIds = orderIds;
        long[] oldValues = orderValues;
        boolean[] oldSeen = orderSeen;
        inbound.clear();
        for (LogicPlan.Link link : plan.links) {
            inbound.put(Long.valueOf((long) link.to() << 8 | link.in()), link);
        }
        List<LogicPlan.Node> sorted = plan.order();
        order = sorted == null ? Collections.<LogicPlan.Node>emptyList() : sorted;
        int count = order.size();
        orderIds = new int[count];
        orderTypes = new LogicPlan.Type[count];
        orderValues = new long[count];
        orderSeen = new boolean[count];
        inputSources = new int[count][];
        inputDefaults = new long[count][];
        inputDefaultKeys = new String[count][];
        Map<Integer, Integer> index = new HashMap<Integer, Integer>(Math.max(8, count * 2));
        for (int i = 0; i < count; i++) {
            LogicPlan.Node node = order.get(i);
            orderIds[i] = node.id;
            orderTypes[i] = node.kind();
            index.put(Integer.valueOf(node.id), Integer.valueOf(i));
        }
        orderIndex = index;
        everyTick = false;
        needsNetwork = false;
        for (int i = 0; i < count; i++) {
            LogicPlan.Node node = order.get(i);
            if ("blink".equals(node.type)) {
                everyTick = true;
            }
            if (needsNetwork(node.type)) {
                needsNetwork = true;
            }
            LogicPlan.Type type = orderTypes[i];
            int len = type == null ? 0 : type.ins().length;
            int[] sources = new int[len];
            long[] defaults = new long[len];
            String[] keys = new String[len];
            for (int j = 0; j < len; j++) {
                LogicPlan.Link link = inbound.get(Long.valueOf((long) node.id << 8 | j));
                if (link != null) {
                    Integer source = index.get(Integer.valueOf(link.from()));
                    sources[j] = source == null ? -2 : source.intValue();
                } else {
                    sources[j] = -1;
                    String name = type.ins()[j];
                    defaults[j] = name == null || name.isEmpty() ? 0L : node.num(name);
                    keys[j] = name == null || name.isEmpty() ? "" : node.param(name);
                }
            }
            inputSources[i] = sources;
            inputDefaults[i] = defaults;
            inputDefaultKeys[i] = keys;
            // A plan edit keeps the last value of nodes whose ids survived it.
            if (oldIds != null) {
                for (int k = 0; k < oldIds.length; k++) {
                    if (oldIds[k] == node.id) {
                        orderSeen[i] = oldSeen[k];
                        orderValues[i] = oldValues[k];
                        break;
                    }
                }
            }
        }
    }

    private void clearValues() {
        Arrays.fill(orderSeen, false);
        Arrays.fill(orderValues, 0L);
    }

    private static boolean needsNetwork(String type) {
        if (type == null) {
            return false;
        }
        switch (type) {
            case "stock":
            case "onorder":
            case "power":
            case "jobs":
            case "machine":
            case "jobend":
            case "calc":
            case "surplus":
            case "order":
                return true;
            default:
                return false;
        }
    }

    // ---------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("plan", planText());
        NBTTagCompound memory = new NBTTagCompound();
        for (Map.Entry<Integer, long[]> entry : state.entrySet()) {
            long[] arr = entry.getValue();
            StringBuilder text = new StringBuilder(arr.length * 8);
            for (int i = 0; i < arr.length; i++) {
                if (i > 0) {
                    text.append(',');
                }
                text.append(arr[i]);
            }
            memory.setString(
                Integer.toString(
                    entry.getKey()
                        .intValue()),
                text.toString());
        }
        tag.setTag("memory", memory);
        tag.setIntArray("signal", signal.clone());
        if (owner != null) {
            tag.setString("owner", owner.toString());
        }
        NBTTagCompound jobs = new NBTTagCompound();
        for (Map.Entry<Integer, Long> entry : jobIds.entrySet()) {
            if (entry.getValue() != null) {
                jobs.setLong(
                    Integer.toString(
                        entry.getKey()
                            .intValue()),
                    entry.getValue()
                        .longValue());
            }
        }
        tag.setTag("orderJobs", jobs);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        LogicPlan loaded = null;
        String loadedText = "";
        if (tag.hasKey("plan")) {
            loadedText = tag.getString("plan");
            if (loadedText.length() <= LogicPlan.MAX_TEXT) {
                loaded = LogicPlan.decode(loadedText);
            }
        }
        if (loaded == null || loaded.validate() != null) {
            loaded = new LogicPlan();
            loadedText = LogicPlan.HEADER + "\n";
        }
        setPlan(loaded, loadedText);
        state.clear();
        clearValues();
        errors.clear();
        pendingEdges.clear();
        activeJobs.clear();
        jobIds.clear();
        viewers.clear();
        radioScope = null;
        radioScopeOwner = null;
        if (tag.hasKey("memory", 10)) {
            NBTTagCompound memory = tag.getCompoundTag("memory");
            Set<String> keys;
            try {
                keys = new LinkedHashSet<String>();
                for (Object key : memory.func_150296_c()) {
                    keys.add(String.valueOf(key));
                }
            } catch (RuntimeException ignored) {
                keys = Collections.emptySet();
            }
            for (String key : keys) {
                try {
                    int id = Integer.parseInt(key);
                    long[] arr = parseLongArray(memory.getString(key), 16);
                    if (arr != null && plan.node(id) != null) {
                        state.put(Integer.valueOf(id), arr);
                    }
                } catch (RuntimeException ignored) {
                    // ignore a malformed memory entry
                }
            }
        }
        int[] savedSignal = tag.getIntArray("signal");
        for (int i = 0; i < signal.length; i++) {
            signal[i] = savedSignal != null && i < savedSignal.length ? Math.max(0, Math.min(15, savedSignal[i])) : 0;
        }
        owner = null;
        if (tag.hasKey("owner")) {
            try {
                owner = UUID.fromString(tag.getString("owner"));
            } catch (RuntimeException ignored) {
                owner = null;
            }
        }
        if (tag.hasKey("orderJobs", 10)) {
            NBTTagCompound jobs = tag.getCompoundTag("orderJobs");
            try {
                for (Object rawKey : jobs.func_150296_c()) {
                    String key = String.valueOf(rawKey);
                    try {
                        int id = Integer.parseInt(key);
                        long value = jobs.getLong(key);
                        if (value > 0L && plan.node(id) != null) {
                            jobIds.put(Integer.valueOf(id), Long.valueOf(value));
                        }
                    } catch (RuntimeException ignored) {
                        // skip bad key
                    }
                }
            } catch (RuntimeException ignored) {
                // ignore bad jobs tag
            }
        }
    }

    private static long[] parseLongArray(String text, int max) {
        if (text == null || text.isEmpty()) {
            return new long[0];
        }
        String[] parts = text.split(",", -1);
        if (parts.length > max) {
            return null;
        }
        long[] arr = new long[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                arr[i] = Long.parseLong(parts[i].trim());
            }
            return arr;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // Server tick and evaluation
    // ---------------------------------------------------------------------

    @Override
    public void updateEntity() {
        super.updateEntity();
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (plan.nodes.isEmpty()) {
            if (activeActions != 0 || !errors.isEmpty() || hasSignal()) {
                clearValues();
                errors.clear();
                activeActions = 0;
                clearSignal();
            }
            return;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        tick++;
        int offset = zCoord & 7;
        boolean periodic = (tick + offset) % PERIOD == 0L;
        if (periodic || everyTick) {
            evaluate(worldObj.getTotalWorldTime(), periodic);
        }
    }

    /** Runs one evaluation immediately; package visible for tests and the tick path. */
    void evaluateForTests(long now, boolean periodic) {
        evaluate(now, periodic);
    }

    private void evaluate(long now, boolean periodic) {
        NetworkView view = null;
        if (needsNetwork) {
            view = networkView();
            if (view != null) {
                view.keepFresh(this);
                if (view.isDiscovering() && !view.readMissing()) {
                    return;
                }
            }
        }
        applyPendingOutcomes(view, now);
        if (owner != null && (radioScope == null || !owner.equals(radioScopeOwner))) {
            radioScope = LogicRadio.scope(owner);
            radioScopeOwner = owner;
        } else if (owner == null && periodic) {
            radioScope = null;
            radioScopeOwner = null;
        }
        int[] nextSignal = new int[6];
        int active = 0;
        int count = order.size();
        for (int orderAt = 0; orderAt < count; orderAt++) {
            LogicPlan.Node node = order.get(orderAt);
            LogicPlan.Type type = orderTypes[orderAt];
            if (type == null) {
                continue;
            }
            int len = type.ins().length;
            if (len > inputScratch.length) {
                inputScratch = new long[len];
            }
            long[] inputs = inputScratch;
            int[] sources = inputSources[orderAt];
            long[] defaults = inputDefaults[orderAt];
            String[] keys = inputDefaultKeys[orderAt];
            for (int i = 0; i < len; i++) {
                int source = sources[i];
                if (source >= 0 && source < count) {
                    inputs[i] = orderSeen[source] ? orderValues[source] : 0L;
                } else if (source == -1) {
                    String name = type.ins()[i];
                    if (name != null && !name.isEmpty()) {
                        String text = node.param(name);
                        if (text != keys[i]) {
                            keys[i] = text;
                            defaults[i] = LogicPlan.parseNum(text);
                        }
                    }
                    inputs[i] = defaults[i];
                } else {
                    inputs[i] = 0L;
                }
            }
            long result;
            try {
                result = compute(
                    view,
                    node,
                    inputs,
                    now,
                    nextSignal,
                    periodic,
                    orderSeen[orderAt],
                    orderValues[orderAt]);
            } catch (RuntimeException error) {
                errors.put(Integer.valueOf(node.id), "internal");
                LOG.warn("Logic node {} ({}) at {}, {}, {} failed", node.id, node.type, xCoord, yCoord, zCoord, error);
                result = 0L;
            } catch (LinkageError error) {
                errors.put(Integer.valueOf(node.id), "internal");
                LOG.warn("Logic node {} ({}) at {}, {}, {} failed", node.id, node.type, xCoord, yCoord, zCoord, error);
                result = 0L;
            }
            orderValues[orderAt] = result;
            orderSeen[orderAt] = true;
            if (type.kind() == LogicPlan.Kind.ACTION && isActive(node, inputs, result)) {
                active++;
            }
        }
        activeActions = active;
        boolean changed = false;
        for (int i = 0; i < 6; i++) {
            if (signal[i] != nextSignal[i]) {
                signal[i] = nextSignal[i];
                changed = true;
            }
        }
        if (changed) {
            markDirty();
            notifyNeighbours();
        }
        if (periodic) {
            sendLive(now);
        }
    }

    private static boolean isActive(LogicPlan.Node node, long[] inputs, long result) {
        switch (node.type) {
            case "order":
                return result != 0L;
            case "redstone_out":
                return result > 0L;
            case "message":
            case "radio_tx":
                return inputs.length > 0 && inputs[0] != 0L;
            case "calc":
                return result == 0L;
            case "surplus":
                return result > 0L;
            default:
                return false;
        }
    }

    private void notifyNeighbours() {
        try {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            worldObj.notifyBlocksOfNeighborChange(xCoord, yCoord, zCoord, block);
            for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                worldObj.notifyBlocksOfNeighborChange(
                    xCoord + direction.offsetX,
                    yCoord + direction.offsetY,
                    zCoord + direction.offsetZ,
                    block);
            }
        } catch (RuntimeException error) {
            LOG.debug("Could not notify neighbours of logic calculator", error);
        }
    }

    private boolean hasSignal() {
        for (int value : signal) {
            if (value != 0) {
                return true;
            }
        }
        return false;
    }

    private void clearSignal() {
        boolean changed = false;
        for (int i = 0; i < 6; i++) {
            if (signal[i] != 0) {
                signal[i] = 0;
                changed = true;
            }
        }
        if (changed) {
            markDirty();
            notifyNeighbours();
        }
    }

    private long compute(NetworkView view, LogicPlan.Node node, long[] inputs, long now, int[] nextSignal,
        boolean periodic, boolean hasPrevious, long previous) {
        if (!periodic && hasPrevious) {
            switch (node.type) {
                case "stock":
                case "onorder":
                case "power":
                case "jobs":
                case "machine":
                case "player":
                    return previous;
                case "surplus":
                    return 0L;
                default:
                    break;
            }
        }
        switch (node.type) {
            case "stock":
                return stock(view, node);
            case "onorder":
                return onOrder(view, node);
            case "power":
                return view == null ? 0L : powerPercent(view);
            case "redstone":
                return redstoneIn();
            case "clock": {
                long secs = Math.max(1L, Math.min(86400L, node.num("secs")));
                return now % (secs * 20L) < (everyTick ? 1L : 10L) ? 1L : 0L;
            }
            case "daytime": {
                boolean day = worldObj != null && (worldObj.getWorldTime() % 24000L) < 12000L;
                boolean night = node.num("night") != 0L;
                return night != day ? 1L : 0L;
            }
            case "const":
                return node.num("value");
            case "jobs":
                return jobs(view);
            case "compare": {
                long a = inputs[0];
                long b = inputs[1];
                switch (node.param("op")) {
                    case "<=":
                        return a <= b ? 1L : 0L;
                    case "=":
                        return a == b ? 1L : 0L;
                    case ">=":
                        return a >= b ? 1L : 0L;
                    case ">":
                        return a > b ? 1L : 0L;
                    case "!=":
                        return a != b ? 1L : 0L;
                    default:
                        return a < b ? 1L : 0L;
                }
            }
            case "and":
                return inputs[0] != 0L && inputs[1] != 0L ? 1L : 0L;
            case "or":
                return inputs[0] != 0L || inputs[1] != 0L ? 1L : 0L;
            case "xor":
                return (inputs[0] != 0L) != (inputs[1] != 0L) ? 1L : 0L;
            case "not":
                return inputs[0] != 0L ? 0L : 1L;
            case "math": {
                long a = inputs[0];
                long b = inputs[1];
                switch (node.param("op")) {
                    case "-":
                        return satSub(a, b);
                    case "*":
                        return satMul(a, b);
                    case "/":
                        return b == 0L ? 0L : (a == Long.MIN_VALUE && b == -1L ? Long.MAX_VALUE : a / b);
                    case "min":
                        return Math.min(a, b);
                    case "max":
                        return Math.max(a, b);
                    default:
                        return satAdd(a, b);
                }
            }
            case "delay": {
                long[] memory = memory(node.id, 3);
                long secs = Math.max(0L, Math.min(86400L, node.num("secs")));
                if (inputs[0] != memory[0]) {
                    memory[0] = inputs[0];
                    memory[1] = now;
                }
                if (now - memory[1] >= secs * 20L) {
                    memory[2] = memory[0];
                }
                return memory[2];
            }
            case "edge": {
                long[] memory = memory(node.id, 1);
                boolean rising = inputs[0] != 0L && memory[0] == 0L;
                memory[0] = inputs[0] != 0L ? 1L : 0L;
                return rising ? 1L : 0L;
            }
            case "latch": {
                long[] memory = memory(node.id, 1);
                if (inputs[1] != 0L) {
                    memory[0] = 0L;
                } else if (inputs[0] != 0L) {
                    memory[0] = 1L;
                }
                return memory[0];
            }
            case "counter": {
                long[] memory = memory(node.id, 2);
                if (inputs[1] != 0L) {
                    memory[0] = 0L;
                } else if (inputs[0] != 0L && memory[1] == 0L) {
                    memory[0]++;
                }
                memory[1] = inputs[0] != 0L ? 1L : 0L;
                return memory[0];
            }
            case "blink": {
                long[] memory = memory(node.id, 1);
                if (inputs[0] == 0L) {
                    memory[0] = 0L;
                    return 0L;
                }
                if (memory[0] == 0L) {
                    memory[0] = now + 1L;
                }
                long high = Math.max(0L, Math.min(1200L, node.num("high")));
                long low = Math.max(0L, Math.min(1200L, node.num("low")));
                if (high == 0L) {
                    return 0L;
                }
                if (low == 0L) {
                    return 1L;
                }
                return Math.floorMod(now - (memory[0] - 1L), high + low) < high ? 1L : 0L;
            }
            case "machine":
                return machine(view, node);
            case "jobend":
                return jobEnd(view, node, now);
            case "radio_rx":
                if (radioScope != null && !node.param("channel")
                    .trim()
                    .isEmpty()) {
                    errors.remove(Integer.valueOf(node.id));
                    return LogicRadio.read(server(), radioScope, node.param("channel"), now);
                }
                errors.put(Integer.valueOf(node.id), "nochannel");
                return 0L;
            case "player":
                return players(node);
            case "radio_tx":
                if (radioScope != null && !node.param("channel")
                    .trim()
                    .isEmpty()) {
                    errors.remove(Integer.valueOf(node.id));
                    LogicRadio.send(
                        server(),
                        radioScope,
                        node.param("channel"),
                        dimension() + "@" + xCoord + "," + yCoord + "," + zCoord + "#" + node.id,
                        inputs[0],
                        now);
                    return inputs[0];
                }
                errors.put(Integer.valueOf(node.id), "nochannel");
                return inputs[0];
            case "calc":
                return calcSwitch(view, node, inputs[0], now);
            case "surplus":
                return surplus(view, node, inputs[0], now);
            case "note":
                return 0L;
            case "order":
                return order(view, node, inputs[0], inputs[1], now);
            case "redstone_out": {
                int value = (int) Math.max(0L, Math.min(15L, inputs[0]));
                if (!"level".equals(node.param("mode")) && inputs[0] != 0L) {
                    value = 15;
                }
                String side = node.param("side");
                for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                    int ordinal = direction.ordinal();
                    if ("all".equals(side) || side.equals(sideName(direction))) {
                        nextSignal[ordinal] = Math.max(nextSignal[ordinal], value);
                    }
                }
                return value;
            }
            case "message":
                message(node, inputs[0], now);
                return inputs[0];
            case "display":
                return inputs[0];
            default:
                return 0L;
        }
    }

    private long[] memory(int id, int length) {
        long[] current = state.get(Integer.valueOf(id));
        if (current == null || current.length < length) {
            long[] grown = new long[length];
            if (current != null) {
                System.arraycopy(current, 0, grown, 0, current.length);
            }
            current = grown;
            state.put(Integer.valueOf(id), current);
        }
        return current;
    }

    public long[] memoryOf(int id) {
        long[] current = state.get(Integer.valueOf(id));
        return current == null ? new long[0] : current.clone();
    }

    public long valueOf(int id) {
        Integer index = orderIndex.get(Integer.valueOf(id));
        if (index == null) {
            return 0L;
        }
        int at = index.intValue();
        return at >= 0 && at < orderSeen.length && orderSeen[at] ? orderValues[at] : 0L;
    }

    public String errorOf(int id) {
        return errors.get(Integer.valueOf(id));
    }

    /** Redstone output level set for ForgeDirection ordinal 0..5. */
    public int signal(int side) {
        return side < 0 || side >= signal.length ? 0 : signal[side];
    }

    public int activeActions() {
        return activeActions;
    }

    // ---------------------------------------------------------------------
    // Sources and logic
    // ---------------------------------------------------------------------

    private NetworkView networkView() {
        if (worldObj == null || worldObj.isRemote) {
            return null;
        }
        try {
            if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
                return null;
            }
            return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        } catch (RuntimeException error) {
            return null;
        } catch (LinkageError error) {
            return null;
        }
    }

    private long noItem(LogicPlan.Node node) {
        errors.put(Integer.valueOf(node.id), "noitem");
        return 0L;
    }

    private static LogicItemKey itemOf(LogicPlan.Node node) {
        String text = node.param("item");
        if (text == null || text.isEmpty()) {
            return null;
        }
        return LogicItemKey.decode(text);
    }

    private long stock(NetworkView view, LogicPlan.Node node) {
        LogicItemKey key = itemOf(node);
        if (key == null || view == null) {
            return noItem(node);
        }
        errors.remove(Integer.valueOf(node.id));
        if (key.isFluid()) {
            return fluidAmount(view, key);
        }
        return key.item() == null ? 0L : Math.max(0L, view.count(key.item()));
    }

    private long fluidAmount(NetworkView view, LogicItemKey key) {
        if (key == null || !key.isFluid() || key.fluid() == null) {
            return 0L;
        }
        try {
            Long amount = new NetworkFluids(view).list()
                .get(key.fluid());
            return amount == null ? 0L : Math.max(0L, amount.longValue());
        } catch (RuntimeException error) {
            return 0L;
        }
    }

    private long onOrder(NetworkView view, LogicPlan.Node node) {
        LogicItemKey key = itemOf(node);
        if (key == null || view == null) {
            return noItem(node);
        }
        errors.remove(Integer.valueOf(node.id));
        if (!key.isItem() || key.item() == null) {
            return 0L;
        }
        long total = 0L;
        if (worldObj != null && !worldObj.isRemote) {
            for (ProcessingOrderJob job : ProcessingOrders.jobs(worldObj)) {
                if (job == null || job.isFinished()
                    || job.target() == null
                    || !job.target()
                        .equals(key.item())) {
                    continue;
                }
                if (LogicOrders.inView(view, job.anchorX(), job.anchorY(), job.anchorZ())) {
                    long remaining = job.amount() - job.delivered();
                    if (remaining > 0L) {
                        total = satAdd(total, remaining);
                    }
                }
            }
        }
        return total;
    }

    private long jobs(NetworkView view) {
        if (view == null || worldObj == null || worldObj.isRemote) {
            return 0L;
        }
        long count = 0L;
        for (ProcessingOrderJob job : ProcessingOrders.jobs(worldObj)) {
            if (job != null && !job.isFinished()
                && LogicOrders.inView(view, job.anchorX(), job.anchorY(), job.anchorZ())) {
                count++;
            }
        }
        return count;
    }

    private long powerPercent(NetworkView view) {
        if (view == null || worldObj == null) {
            return 0L;
        }
        long stored = 0L;
        long capacity = 0L;
        try {
            for (NetworkView.Site site : view.sites()) {
                if (!worldObj.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = worldObj.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityCalculatorController) {
                    TileEntityCalculatorController controller = (TileEntityCalculatorController) tile;
                    stored = satAdd(stored, Math.max(0L, controller.stored()));
                    capacity = satAdd(capacity, Math.max(0L, controller.capacity()));
                }
            }
        } catch (RuntimeException ignored) {
            // fall through with what we have
        }
        try {
            List<BatteryPool.Entry> batteries = ControllerHooks.batteries(worldObj, view);
            if (batteries != null) {
                for (BatteryPool.Entry entry : batteries) {
                    if (entry == null || entry.endpoint() == null) {
                        continue;
                    }
                    stored = satAdd(
                        stored,
                        Math.max(
                            0L,
                            entry.endpoint()
                                .stored()));
                    capacity = satAdd(
                        capacity,
                        Math.max(
                            0L,
                            entry.endpoint()
                                .capacity()));
                }
            }
        } catch (RuntimeException ignored) {
            // no battery pool
        }
        if (capacity <= 0L) {
            return 0L;
        }
        double fraction = Math.min(1.0D, (double) stored / (double) capacity);
        return Math.max(0L, Math.min(100L, Math.round(fraction * 100.0D)));
    }

    private long redstoneIn() {
        if (worldObj == null) {
            return 0L;
        }
        int result = 0;
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            if (signal[direction.ordinal()] > 0) {
                continue;
            }
            int nx = xCoord + direction.offsetX;
            int ny = yCoord + direction.offsetY;
            int nz = zCoord + direction.offsetZ;
            if (!worldObj.blockExists(nx, ny, nz)) {
                continue;
            }
            int level = worldObj.getIndirectPowerLevelTo(nx, ny, nz, direction.ordinal());
            result = Math.max(result, Math.max(0, Math.min(15, level)));
        }
        return result;
    }

    private long machine(NetworkView view, LogicPlan.Node node) {
        TileEntityProcessingCalculator processor = processorOf(view, node);
        if (processor == null) {
            return 0L;
        }
        String what = node.param("what");
        if (!"idle".equals(what)) {
            int fill = machineFill(processor);
            if (fill < 0) {
                errors.put(Integer.valueOf(node.id), "noinventory");
                return 0L;
            }
            return "full".equals(what) ? (fill >= 100 ? 1L : 0L) : fill;
        }
        boolean busy = processor.isWorking();
        if (!busy) {
            try {
                MachineTarget target = processor.machineInFront();
                busy = target != null && (target.busy() || target.running());
            } catch (RuntimeException ignored) {
                busy = false;
            }
        }
        return busy ? 0L : 1L;
    }

    private TileEntityProcessingCalculator processorOf(NetworkView view, LogicPlan.Node node) {
        LogicPlan.Vec3i pos = LogicPlan.parsePos(node.param("pos"));
        if (pos == null) {
            errors.put(Integer.valueOf(node.id), "nocalc");
            return null;
        }
        if (view != null && worldObj != null) {
            for (NetworkView.Site site : view.sites()) {
                if (site.x() != pos.x || site.y() != pos.y || site.z() != pos.z) {
                    continue;
                }
                try {
                    if (!worldObj.blockExists(pos.x, pos.y, pos.z)) {
                        continue;
                    }
                    TileEntity tile = worldObj.getTileEntity(pos.x, pos.y, pos.z);
                    if (tile instanceof TileEntityProcessingCalculator) {
                        errors.remove(Integer.valueOf(node.id));
                        return (TileEntityProcessingCalculator) tile;
                    }
                } catch (RuntimeException ignored) {
                    // skip bad site
                }
            }
        }
        errors.put(Integer.valueOf(node.id), "calcgone");
        return null;
    }

    private int machineFill(TileEntityProcessingCalculator processor) {
        if (worldObj == null) {
            return -1;
        }
        int tx = processor.targetX();
        int ty = processor.targetY();
        int tz = processor.targetZ();
        try {
            if (!worldObj.blockExists(tx, ty, tz)) {
                return -1;
            }
            TileEntity tile = worldObj.getTileEntity(tx, ty, tz);
            if (!(tile instanceof IInventory)) {
                return -1;
            }
            IInventory inventory = (IInventory) tile;
            int size = inventory.getSizeInventory();
            if (size <= 0) {
                return -1;
            }
            int inventoryLimit = Math.max(1, Math.min(65536, inventory.getInventoryStackLimit()));
            long filled = 0L;
            long total = 0L;
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                long limit = inventoryLimit;
                if (stack != null && stack.stackSize > 0) {
                    limit = Math.min(limit, Math.max(1, stack.getMaxStackSize()));
                }
                limit = Math.max(1L, Math.min(65536L, limit));
                total += limit;
                if (stack != null && stack.stackSize > 0) {
                    filled += Math.min(limit, stack.stackSize);
                }
            }
            return total <= 0L ? 0 : (int) Math.min(100L, filled * 100L / total);
        } catch (RuntimeException ignored) {
            return -1;
        }
    }

    private long jobEnd(NetworkView view, LogicPlan.Node node, long now) {
        long[] memory = memory(node.id, 2);
        long latest = LogicJobLog.latest();
        if (memory[1] != 0L && memory[0] <= latest) {
            if (memory[0] != latest && view != null) {
                Set<String> anchors = new LinkedHashSet<String>();
                for (NetworkView.Site site : view.sites()) {
                    anchors.add(dimension() + "@" + site.x() + "," + site.y() + "," + site.z());
                }
                LogicItemKey wanted = itemOf(node);
                String what = node.param("what");
                boolean found = false;
                for (LogicJobLog.End end : LogicJobLog.since(memory[0])) {
                    if (end == null || end.cancelled()) {
                        continue;
                    }
                    String anchor = end.dimension() + "@" + end.x() + "," + end.y() + "," + end.z();
                    if (!anchors.contains(anchor)) {
                        continue;
                    }
                    if (wanted != null) {
                        if (wanted.isItem() && wanted.item() != null && end.item() != null) {
                            boolean same = wanted.item()
                                .equals(end.item())
                                || (wanted.item()
                                    .getItem() != null
                                    && end.item()
                                        .getItem()
                                        == wanted.item()
                                            .getItem());
                            if (!same) {
                                continue;
                            }
                        } else if (wanted.isFluid()) {
                            continue;
                        }
                    }
                    if ("done".equals(what) && !end.ok()) {
                        continue;
                    }
                    if ("failed".equals(what) && end.ok()) {
                        continue;
                    }
                    found = true;
                    break;
                }
                memory[0] = latest;
                return found ? 1L : 0L;
            }
            return 0L;
        }
        memory[0] = latest;
        memory[1] = 1L;
        return 0L;
    }

    private long players(LogicPlan.Node node) {
        String name = node.param("name")
            .trim();
        MinecraftServer server = server();
        if (server == null || server.getConfigurationManager() == null) {
            return 0L;
        }
        List<EntityPlayerMP> online = playerList(server);
        if (!"near".equals(node.param("what"))) {
            if (name.isEmpty()) {
                return online.size();
            }
            for (EntityPlayerMP player : online) {
                if (player != null && name.equalsIgnoreCase(player.getCommandSenderName())) {
                    return 1L;
                }
            }
            return 0L;
        }
        double range = Math.max(1L, Math.min(64L, node.num("range")));
        double centerX = xCoord + 0.5D;
        double centerY = yCoord + 0.5D;
        double centerZ = zCoord + 0.5D;
        long count = 0L;
        for (EntityPlayerMP player : online) {
            if (player == null || player.worldObj != worldObj) {
                continue;
            }
            if (!name.isEmpty()
                && (player.getCommandSenderName() == null || !name.equalsIgnoreCase(player.getCommandSenderName()))) {
                continue;
            }
            if (player.getDistanceSq(centerX, centerY, centerZ) <= range * range) {
                count++;
            }
        }
        return count;
    }

    private long calcSwitch(NetworkView view, LogicPlan.Node node, long input, long now) {
        TileEntityProcessingCalculator processor = processorOf(view, node);
        if (processor == null) {
            return 0L;
        }
        long[] memory = memory(node.id, 1);
        if (input == 0L) {
            processor.holdByLogic(now + 25L);
            memory[0] = 1L;
            return 0L;
        }
        if (memory[0] != 0L) {
            processor.holdByLogic(0L);
        }
        memory[0] = 0L;
        return processor.logicPaused() ? 0L : 1L;
    }

    private long surplus(NetworkView view, LogicPlan.Node node, long input, long now) {
        if (input == 0L) {
            return 0L;
        }
        LogicItemKey key = itemOf(node);
        if (key == null || view == null) {
            return noItem(node);
        }
        if (!key.isItem() || key.item() == null) {
            errors.put(Integer.valueOf(node.id), "nofluid");
            return 0L;
        }
        if (!LogicAccess.mayTake(owner, view)) {
            errors.put(Integer.valueOf(node.id), "rightstake");
            return 0L;
        }
        ItemKey item = key.item();
        long keep = Math.max(0L, node.num("keep"));
        long excess = view.count(item) - keep;
        if (excess <= 0L) {
            errors.remove(Integer.valueOf(node.id));
            return 0L;
        }
        int limit = (int) Math.min(excess, Math.max(1L, Math.min(LogicPlan.MAX_RATE, node.num("rate"))));
        int maxStack = 64;
        try {
            ItemStack display = item.toStack(1);
            if (display != null && display.getItem() != null) {
                maxStack = Math.max(1, display.getMaxStackSize());
            }
        } catch (RuntimeException ignored) {
            maxStack = 64;
        }
        if (node.num("destroy") == 1L) {
            int removed = 0;
            while (removed < limit) {
                int want = Math.min(maxStack, limit - removed);
                ItemStack taken;
                try {
                    taken = view.extract(item, want, false);
                } catch (RuntimeException error) {
                    break;
                }
                if (taken == null || taken.stackSize <= 0) {
                    break;
                }
                removed += taken.stackSize;
            }
            if (removed > 0) {
                errors.remove(Integer.valueOf(node.id));
                long[] memory = memory(node.id, 1);
                if (now - memory[0] > 1200L) {
                    memory[0] = now;
                    LOG.info(
                        "Logic surplus node {} at {}, {}, {} destroyed {}x {} (destroy setting on)",
                        node.id,
                        xCoord,
                        yCoord,
                        zCoord,
                        removed,
                        displayName(item));
                }
            }
            return removed;
        }
        ForgeDirection direction = ForgeDirection.getOrientation(sideOrdinal(node.param("side")));
        int tx = xCoord + direction.offsetX;
        int ty = yCoord + direction.offsetY;
        int tz = zCoord + direction.offsetZ;
        try {
            if (worldObj.blockExists(tx, ty, tz) && NetworkBlocks.isNetworkBlock(worldObj.getBlock(tx, ty, tz))) {
                errors.put(Integer.valueOf(node.id), "loop");
                return 0L;
            }
        } catch (RuntimeException ignored) {
            // treat as a normal target
        }
        for (io.github.miguelsilvaporto.sccport.storage.ConnectorRef connector : view.storages()) {
            if (connector != null && connector.targetX() == tx
                && connector.targetY() == ty
                && connector.targetZ() == tz) {
                errors.put(Integer.valueOf(node.id), "loop");
                return 0L;
            }
        }
        StorageAccess.Storage target;
        try {
            target = StorageAccess.at(
                new WorldStorageWorld(worldObj),
                tx,
                ty,
                tz,
                direction.getOpposite()
                    .ordinal());
        } catch (RuntimeException error) {
            target = null;
        }
        if (target == null) {
            errors.put(Integer.valueOf(node.id), "notarget");
            return 0L;
        }
        int moved = 0;
        while (moved < limit) {
            int chunk = Math.min(maxStack, limit - moved);
            ItemStack probe = item.toStack(chunk);
            ItemStack simulated = target.insert(probe, true);
            int can = chunk - (simulated == null ? 0 : simulated.stackSize);
            if (can <= 0) {
                break;
            }
            ItemStack taken;
            try {
                taken = view.extract(item, can, false);
            } catch (RuntimeException error) {
                taken = null;
            }
            if (taken == null || taken.stackSize <= 0) {
                break;
            }
            ItemStack remainder;
            try {
                remainder = target.insert(taken, false);
            } catch (RuntimeException error) {
                remainder = taken;
            }
            int put = taken.stackSize - (remainder == null ? 0 : Math.max(0, remainder.stackSize));
            moved += Math.max(0, put);
            if (remainder != null && remainder.stackSize > 0) {
                ItemStack back = null;
                try {
                    back = view.insert(remainder, false);
                } catch (RuntimeException ignored) {
                    back = remainder;
                }
                if (back != null && back.stackSize > 0) {
                    dropStack(back);
                }
                break;
            }
        }
        if (moved == 0) {
            errors.put(Integer.valueOf(node.id), "targetfull");
        } else {
            errors.remove(Integer.valueOf(node.id));
        }
        return moved;
    }

    private String displayName(ItemKey key) {
        try {
            LogicItemKey wrapped = LogicItemKey.ofItem(key);
            return wrapped == null ? "?" : wrapped.displayName();
        } catch (RuntimeException error) {
            return "?";
        }
    }

    // ---------------------------------------------------------------------
    // Orders
    // ---------------------------------------------------------------------

    private long order(NetworkView view, LogicPlan.Node node, long on, long target, long now) {
        long[] memory = memory(node.id, 5);
        if (!LogicAccess.mayOrder(owner, view)) {
            errors.put(Integer.valueOf(node.id), "rights");
            return 0L;
        }
        target = Math.max(0L, Math.min(target, 2305843009213693951L));
        boolean rising = on != 0L && memory[0] == 0L;
        memory[0] = on != 0L ? 1L : 0L;
        boolean edgeMode = "edge".equals(node.param("mode"));
        if (rising && edgeMode) {
            pendingEdges.add(Integer.valueOf(node.id));
        }
        LogicItemKey key = itemOf(node);
        if (key == null || !key.isItem() || key.item() == null || view == null) {
            return noItem(node);
        }
        ItemKey item = key.item();
        watchJob(view, node, memory, now);
        ProcessingOrderJob job = activeJobs.get(Integer.valueOf(node.id));
        if (memory[2] > now || job != null) {
            return 1L;
        }
        memory[2] = 0L;
        boolean need = edgeMode;
        if (!need && on != 0L) {
            long gap = target - stockValue(view, item) - onOrderValue(view, item);
            need = gap > 0L;
        }
        if (!need) {
            clearOrderWait(node, memory, now);
            return 0L;
        }
        if (now < memory[1] && memory[3] > 0L && gapFilled(view, errors.get(Integer.valueOf(node.id)))) {
            memory[1] = now;
        }
        if (now < memory[1]) {
            return 0L;
        }
        long amount;
        if (edgeMode) {
            if (!pendingEdges.remove(Integer.valueOf(node.id))) {
                return 0L;
            }
            amount = Math.max(1L, node.num("amount"));
        } else {
            if (on == 0L) {
                clearOrderWait(node, memory, now);
                return 0L;
            }
            long gap = target - stockValue(view, item) - onOrderValue(view, item);
            if (gap <= 0L) {
                clearOrderWait(node, memory, now);
                return 0L;
            }
            gap = Math.min(gap, 100000L);
            long batch = Math.max(0L, Math.min(99999L, node.num("batch")));
            if ("step".equals(node.param("mode"))) {
                gap = Math.min(gap, Math.max(1L, batch));
            } else if (batch > 0L) {
                gap = (gap + batch - 1L) / batch * batch;
            }
            amount = gap;
        }
        amount = Math.max(1L, Math.min(amount, 100000L));
        if (LogicOrders.terminalSite(worldObj, view) == null) {
            errors.put(Integer.valueOf(node.id), "noterminal");
            memory[1] = now + 100L;
            return 0L;
        }
        List<LogicPlan.RouteEntry> routes = routesOf(node);
        if (!LogicOrders.submit(worldObj, view, xCoord, yCoord, zCoord, node.id, item, (int) amount, routes, owner)) {
            errors.put(Integer.valueOf(node.id), "noplanner");
            memory[1] = now + 100L;
            return 0L;
        }
        errors.remove(Integer.valueOf(node.id));
        memory[2] = now + 600L;
        long cooldown = Math.max(1L, Math.min(86400L, node.num("cooldown")));
        memory[1] = now + cooldown * 20L;
        return 1L;
    }

    private long stockValue(NetworkView view, ItemKey item) {
        try {
            return Math.max(0L, view.count(item));
        } catch (RuntimeException error) {
            return 0L;
        }
    }

    private long onOrderValue(NetworkView view, ItemKey item) {
        long total = 0L;
        if (worldObj == null || worldObj.isRemote) {
            return 0L;
        }
        try {
            for (OrderQueue.Entry entry : OrderQueue.entries(worldObj)) {
                if (entry != null && item != null && item.equals(entry.target()) && entry.matches(worldObj, view)) {
                    total = satAdd(total, entry.amount());
                }
            }
            for (TileEntityCalculationCrafter tile : CrafterNetwork.crafters(worldObj, view)) {
                if (tile == null) {
                    continue;
                }
                for (CrafterJob craft : tile.rawJobs()) {
                    if (craft != null && item != null && item.equals(craft.resultKey())) {
                        total = satAdd(total, craft.amount());
                    }
                }
            }
            List<ProcessingOrderJob> jobs = ProcessingOrders.jobs(worldObj);
            for (ProcessingOrderJob job : jobs) {
                if (job == null || job.isFinished()
                    || job.target() == null
                    || !job.target()
                        .equals(item)) {
                    continue;
                }
                if (LogicOrders.inView(view, job.anchorX(), job.anchorY(), job.anchorZ())) {
                    long remaining = job.amount() - job.delivered();
                    if (remaining > 0L) {
                        total = satAdd(total, remaining);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return total;
    }

    private void clearOrderWait(LogicPlan.Node node, long[] memory, long now) {
        boolean hadError = errors.remove(Integer.valueOf(node.id)) != null;
        if (hadError && (memory[3] > 0L || memory[4] > 0L)) {
            memory[1] = Math.min(memory[1], now);
        }
        memory[3] = 0L;
        memory[4] = 0L;
    }

    private List<LogicPlan.RouteEntry> routesOf(LogicPlan.Node node) {
        LogicPlan.Type type = node.kind();
        int index = type == null ? -1 : type.in("route");
        if (index < 0) {
            return Collections.emptyList();
        }
        LogicPlan.Link link = inbound.get(Long.valueOf((long) node.id << 8 | index));
        LogicPlan.Node from = link == null ? null : plan.node(link.from());
        return from == null ? Collections.<LogicPlan.RouteEntry>emptyList() : LogicPlan.routeEntries(from);
    }

    private void watchJob(NetworkView view, LogicPlan.Node node, long[] memory, long now) {
        ProcessingOrderJob job = activeJobs.get(Integer.valueOf(node.id));
        if (job == null) {
            Long stored = jobIds.get(Integer.valueOf(node.id));
            if (stored != null) {
                job = findJob(stored.longValue());
                if (job == null) {
                    if (OrderQueue.alive(worldObj, view, stored.longValue())) {
                        return;
                    }
                    jobIds.remove(Integer.valueOf(node.id));
                    markDirty();
                    JobEndLog.End end = JobEndLog.find(stored.longValue(), null);
                    if (end != null && !end.ok() && !end.cancelled()) {
                        jobFailed(node, memory, now, end.reason());
                    } else {
                        memory[4] = 0L;
                        errors.remove(Integer.valueOf(node.id));
                    }
                    return;
                }
                activeJobs.put(Integer.valueOf(node.id), job);
            }
        }
        if (job == null) {
            return;
        }
        if (!job.isFinished()) {
            if (!LogicOrders.inView(view, job.anchorX(), job.anchorY(), job.anchorZ())) {
                activeJobs.remove(Integer.valueOf(node.id));
                jobIds.remove(Integer.valueOf(node.id));
                markDirty();
            }
            return;
        }
        activeJobs.remove(Integer.valueOf(node.id));
        jobIds.remove(Integer.valueOf(node.id));
        markDirty();
        ProcessingOrderJob.State state = job.state();
        if (state == ProcessingOrderJob.State.FAILED) {
            jobFailed(node, memory, now, job.message());
        } else if (state == ProcessingOrderJob.State.CANCELLED) {
            memory[4] = 0L;
            errors.remove(Integer.valueOf(node.id));
        } else {
            memory[4] = 0L;
            errors.remove(Integer.valueOf(node.id));
        }
    }

    private ProcessingOrderJob findJob(long id) {
        if (worldObj == null || worldObj.isRemote) {
            return null;
        }
        try {
            for (ProcessingOrderJob job : ProcessingOrders.jobs(worldObj)) {
                if (job != null && job.id() == id) {
                    return job;
                }
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return null;
    }

    void applyPlanOutcome(int nodeId, LogicOrders.PlanOutcome outcome, long now) {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        LogicPlan.Node node = plan.node(nodeId);
        if (node == null || !"order".equals(node.type)) {
            return;
        }
        NetworkView view = networkView();
        if (!LogicAccess.mayOrder(owner, view)) {
            errors.put(Integer.valueOf(nodeId), "rights");
            memory(nodeId, 5)[2] = 0L;
            return;
        }
        if (view != null) {
            view.keepFresh(this);
            boolean missing = outcome != null && outcome.error() != null
                && outcome.error()
                    .startsWith("missing\u0001");
            if (view.isDiscovering() && !view.readMissing()) {
                pendingOutcomes.put(Integer.valueOf(nodeId), outcome);
                return;
            }
            if (missing && view.isRefreshing() && !view.readMissing()) {
                pendingOutcomes.put(Integer.valueOf(nodeId), outcome);
                return;
            }
        }
        long[] memory = memory(nodeId, 5);
        if (memory[2] <= now) {
            return;
        }
        memory[2] = 0L;
        if (outcome == null || outcome.error() != null || outcome.plan() == null) {
            refused(node, memory, now, outcome == null ? "norecipe" : outcome.error());
            return;
        }
        CraftPlan craftPlan = outcome.plan();
        if (!craftPlan.isPossible()) {
            refused(node, memory, now, "norecipe");
            return;
        }
        if (view == null) {
            view = networkView();
        }
        NetworkView.Site terminal = LogicOrders.terminalSite(worldObj, view);
        if (terminal == null) {
            errors.put(Integer.valueOf(nodeId), "noterminal");
            memory[1] = now + 100L;
            return;
        }
        LogicItemKey decoded = itemOf(node);
        ItemKey targetKey = decoded == null || !decoded.isItem() ? null : decoded.item();
        if (OrderQueue.available(worldObj)
            && (hasMachineStep(craftPlan) || CrafterOrderRouting.hasWorkingCrafter(worldObj, view))) {
            OrderQueue.Request request = new OrderQueue.Request();
            request.x = terminal.x();
            request.y = terminal.y();
            request.z = terminal.z();
            request.networkKey = WorldOrderHost.networkKeyOf(view);
            request.target = targetKey;
            request.amount = (int) Math.max(1L, Math.min(1000000L, craftPlan.getTargetAmount()));
            EntityPlayerMP owner = ownerPlayer();
            request.ownerName = owner == null ? "" : owner.getCommandSenderName();
            request.ownerId = owner == null ? ""
                : owner.getUniqueID()
                    .toString();
            request.origin = "logic";
            request.plan = craftPlan;
            request.view = view;
            OrderQueue.Outcome queued = OrderQueue.submit(worldObj, request, craftPlan);
            if (queued == OrderQueue.Outcome.STARTED || queued == OrderQueue.Outcome.QUEUED) {
                jobIds.put(Integer.valueOf(nodeId), Long.valueOf(request.assignedId));
                markDirty();
                memory[3] = 0L;
                memory[4] = 0L;
                errors.remove(Integer.valueOf(nodeId));
                return;
            }
            if (queued == OrderQueue.Outcome.FULL) {
                refused(node, memory, now, "rejected");
                return;
            }
            if (queued == OrderQueue.Outcome.FAILED) {
                refused(node, memory, now, "norecipe");
                return;
            }
        }
        if (hasMachineStep(craftPlan)) {
            ProcessingOrderJob job = ProcessingOrders
                .start(worldObj, terminal.x(), terminal.y(), terminal.z(), ownerPlayer(), craftPlan, "logic");
            if (job == null) {
                refused(node, memory, now, "rejected");
                return;
            }
            activeJobs.put(Integer.valueOf(nodeId), job);
            jobIds.put(Integer.valueOf(nodeId), Long.valueOf(job.id()));
            markDirty();
            memory[3] = 0L;
            errors.remove(Integer.valueOf(nodeId));
            return;
        }
        if (view == null) {
            refused(node, memory, now, "rejected");
            return;
        }
        ExecutionResult result;
        try {
            result = CrafterOrderRouting.lacksCrafter(worldObj, view, craftPlan) ? null
                : CraftExecutor.execute(craftPlan, view, new NetworkFluidStore(new NetworkFluids(view)));
        } catch (RuntimeException error) {
            LOG.warn("Logic order execution failed", error);
            result = null;
        }
        if (result != null) {
            dropHomeless(result.getHomeless());
        }
        boolean ok = result != null && result.isSuccess();
        EntityPlayerMP owner = ownerPlayer();
        String ownerName = owner == null ? "" : owner.getCommandSenderName();
        String reason = ok ? "done" : (result == null || result.getReason() == null ? "failed" : result.getReason());
        JobNotices.direct(
            worldObj,
            "logic",
            terminal.x(),
            terminal.y(),
            terminal.z(),
            WorldOrderHost.networkKeyOf(view),
            targetKey,
            craftPlan.getTargetAmount(),
            ownerName,
            ok,
            reason);
        if (ok) {
            LogicJobLog.note(worldObj, xCoord, yCoord, zCoord, targetKey, true, false);
            memory[3] = 0L;
            memory[4] = 0L;
            errors.remove(Integer.valueOf(nodeId));
        } else {
            LogicJobLog.note(worldObj, xCoord, yCoord, zCoord, targetKey, false, false);
            jobFailed(node, memory, now, reason);
        }
    }

    private static boolean hasMachineStep(CraftPlan plan) {
        for (CraftStep step : plan.getSteps()) {
            if (step != null && step.getRecipe() != null
                && step.getRecipe()
                    .isMachineRecipe()) {
                return true;
            }
        }
        return false;
    }

    private void refused(LogicPlan.Node node, long[] memory, long now, String error) {
        memory[3] = Math.min(memory[3] + 1L, 30L);
        int seconds = (int) Math.min(600L, 30L << (int) Math.min(memory[3] - 1L, 4L));
        long cooldown = Math.max(1L, Math.min(86400L, node.num("cooldown")));
        seconds = Math.max(seconds, (int) Math.min(86400L, cooldown));
        memory[1] = Math.max(memory[1], now + seconds * 20L);
        errors.put(Integer.valueOf(node.id), error == null ? "norecipe" : error);
    }

    private void jobFailed(LogicPlan.Node node, long[] memory, long now, String reason) {
        memory[4] = Math.min(memory[4] + 1L, 30L);
        int seconds = (int) Math.min(600L, 30L << (int) Math.min(memory[4] - 1L, 5L));
        memory[1] = Math.max(memory[1], now + seconds * 20L);
        errors.put(Integer.valueOf(node.id), "jobfailed\u0001" + cleanReason(reason));
    }

    private static String cleanReason(String reason) {
        if (reason == null || reason.isEmpty()) {
            return "?";
        }
        String text = Localized.translate(reason);
        if (text == null || text.isEmpty()) {
            text = reason;
        }
        text = text.replace('\n', ' ')
            .replace('\u0001', ' ')
            .replace('\u0002', ' ');
        return text.length() > 120 ? text.substring(0, 120) : text;
    }

    private void applyPendingOutcomes(NetworkView view, long now) {
        if (pendingOutcomes.isEmpty() || view == null) {
            return;
        }
        if (view.isDiscovering() || view.isRefreshing()) {
            view.keepFresh(this);
            if (!view.readMissing()) {
                return;
            }
        }
        List<Integer> ids = new ArrayList<Integer>(pendingOutcomes.keySet());
        for (Integer id : ids) {
            LogicOrders.PlanOutcome outcome = pendingOutcomes.remove(id);
            if (outcome != null) {
                applyPlanOutcome(id.intValue(), outcome, now);
            }
        }
    }

    private boolean gapFilled(NetworkView view, String error) {
        if (view == null || error == null || !error.startsWith("missing\u0001")) {
            return false;
        }
        String body = error.substring("missing\u0001".length());
        if (body.isEmpty()) {
            return false;
        }
        for (String part : body.split("\u0002")) {
            int itemMark = part.indexOf("x i:");
            int fluidMark = part.indexOf("x f:");
            boolean fluid = fluidMark > itemMark;
            int mark = fluid ? fluidMark : itemMark;
            if (mark <= 0) {
                return false;
            }
            long need;
            try {
                need = Long.parseLong(
                    part.substring(0, mark)
                        .trim());
            } catch (NumberFormatException exception) {
                return false;
            }
            LogicItemKey key = LogicItemKey.decode(part.substring(mark + 4));
            if (key == null) {
                return false;
            }
            if (fluid) {
                if (!key.isFluid() || fluidAmount(view, key) < need) {
                    return false;
                }
            } else {
                if (!key.isItem() || key.item() == null || stockValue(view, key.item()) < need) {
                    return false;
                }
            }
        }
        return true;
    }

    private void dropHomeless(Map<ItemKey, Long> homeless) {
        if (homeless == null || homeless.isEmpty()) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : homeless.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                dropKey(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
    }

    private void dropKey(ItemKey key, long count) {
        if (worldObj == null || key == null || count <= 0L) {
            return;
        }
        int maxStack = 64;
        try {
            ItemStack one = key.toStack(1);
            if (one != null && one.getItem() != null) {
                maxStack = Math.max(1, one.getMaxStackSize());
            }
        } catch (RuntimeException ignored) {
            maxStack = 64;
        }
        long left = count;
        while (left > 0L) {
            int amount = (int) Math.min(maxStack, left);
            dropStack(key.toStack(amount));
            left -= amount;
        }
    }

    private void dropStack(ItemStack stack) {
        if (worldObj == null || stack == null || stack.stackSize <= 0) {
            return;
        }
        try {
            EntityItem entity = new EntityItem(worldObj, xCoord + 0.5D, yCoord + 1.0D, zCoord + 0.5D, stack);
            entity.motionX = 0.0D;
            entity.motionY = 0.1D;
            entity.motionZ = 0.0D;
            worldObj.spawnEntityInWorld(entity);
        } catch (RuntimeException error) {
            LOG.warn("Could not drop items from logic calculator", error);
        }
    }

    // ---------------------------------------------------------------------
    // Messages and radio
    // ---------------------------------------------------------------------

    private void message(LogicPlan.Node node, long input, long now) {
        long[] memory = memory(node.id, 2);
        boolean rising = input != 0L && memory[0] == 0L;
        memory[0] = input != 0L ? 1L : 0L;
        if (!rising || now < memory[1]) {
            return;
        }
        memory[1] = now + Math.max(1L, Math.min(86400L, node.num("cooldown"))) * 20L;
        String text = node.param("text");
        if (text.length() > LogicPlan.MAX_MESSAGE) {
            text = text.substring(0, LogicPlan.MAX_MESSAGE);
        }
        String style = node.param("style");
        String to = node.param("to");
        List<EntityPlayerMP> targets = new ArrayList<EntityPlayerMP>();
        MinecraftServer server = server();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        List<EntityPlayerMP> online = playerList(server);
        if ("all".equals(to)) {
            for (EntityPlayerMP player : online) {
                if (player != null && LogicAccess.mayTake(player, this)) {
                    targets.add(player);
                }
            }
        } else if (owner != null) {
            for (EntityPlayerMP player : online) {
                if (player != null && owner.equals(player.getUniqueID())) {
                    targets.add(player);
                    break;
                }
            }
        }
        for (EntityPlayerMP player : targets) {
            if ("bar".equals(style)) {
                LogicNetwork.sendActionBar(player, text);
            } else {
                IChatComponent title = new ChatComponentTranslation("tile.logic_calculator.name");
                player.addChatMessage(
                    new ChatComponentTranslation("scc.msg.logic.message", title, new ChatComponentText(text)));
            }
        }
    }

    private int dimension() {
        return worldObj == null || worldObj.provider == null ? 0 : worldObj.provider.dimensionId;
    }

    private MinecraftServer server() {
        try {
            return MinecraftServer.getServer();
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<EntityPlayerMP> playerList(MinecraftServer server) {
        try {
            List<EntityPlayerMP> list = server.getConfigurationManager().playerEntityList;
            return list == null ? Collections.<EntityPlayerMP>emptyList() : list;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private EntityPlayerMP ownerPlayer() {
        if (owner == null) {
            return null;
        }
        MinecraftServer server = server();
        if (server == null || server.getConfigurationManager() == null) {
            return null;
        }
        for (EntityPlayerMP player : playerList(server)) {
            if (player != null && owner.equals(player.getUniqueID())) {
                return player;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // Editor viewers and live text
    // ---------------------------------------------------------------------

    public void watch(EntityPlayerMP player) {
        if (player == null || worldObj == null) {
            return;
        }
        long now = worldObj.getTotalWorldTime();
        viewers.put(player.getUniqueID(), Long.valueOf(now + 80L));
    }

    public void unwatch(EntityPlayerMP player) {
        if (player != null) {
            viewers.remove(player.getUniqueID());
        }
    }

    private void sendLive(long now) {
        if (viewers.isEmpty()) {
            return;
        }
        String text = null;
        MinecraftServer server = server();
        if (server == null || server.getConfigurationManager() == null) {
            viewers.clear();
            return;
        }
        List<EntityPlayerMP> online = playerList(server);
        Iterator<Map.Entry<UUID, Long>> iterator = viewers.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Long> entry = iterator.next();
            UUID id = entry.getKey();
            Long expires = entry.getValue();
            EntityPlayerMP target = null;
            for (EntityPlayerMP player : online) {
                if (player != null && id != null && id.equals(player.getUniqueID())) {
                    target = player;
                    break;
                }
            }
            if (target == null || target.worldObj != worldObj || expires == null || expires.longValue() < now) {
                iterator.remove();
                continue;
            }
            if (text == null) {
                text = liveText();
            }
            LogicNetwork.sendLive(target, xCoord, yCoord, zCoord, text);
            entry.setValue(Long.valueOf(now + 80L));
        }
    }

    public String liveText() {
        int seen = 0;
        for (boolean each : orderSeen) {
            if (each) {
                seen++;
            }
        }
        StringBuilder out = new StringBuilder(64 + seen * 12);
        out.append("S\t")
            .append(activeActions)
            .append('\t')
            .append(errors.size())
            .append('\n');
        for (int i = 0; i < orderSeen.length; i++) {
            if (orderSeen[i]) {
                out.append("V\t")
                    .append(orderIds[i])
                    .append('\t')
                    .append(orderValues[i])
                    .append('\n');
            }
        }
        for (Map.Entry<Integer, String> entry : errors.entrySet()) {
            out.append("E\t")
                .append(entry.getKey())
                .append('\t')
                .append(
                    String.valueOf(entry.getValue())
                        .replace('\n', ' '))
                .append('\n');
        }
        for (LogicPlan.Node node : plan.nodes) {
            if ("blink".equals(node.type)) {
                long[] memory = state.get(Integer.valueOf(node.id));
                if (memory != null && memory.length > 0 && memory[0] != 0L) {
                    out.append("B\t")
                        .append(node.id)
                        .append("\t1\n");
                }
            }
        }
        return out.toString();
    }

    public String processorsText() {
        StringBuilder out = new StringBuilder();
        if (worldObj == null) {
            return "";
        }
        NetworkView view = networkView();
        if (view == null) {
            return "";
        }
        int count = 0;
        for (NetworkView.Site site : view.sites()) {
            if (count >= 256) {
                break;
            }
            try {
                if (!worldObj.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = worldObj.getTileEntity(site.x(), site.y(), site.z());
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    continue;
                }
                TileEntityProcessingCalculator processor = (TileEntityProcessingCalculator) tile;
                String label = processor.targetBlockName();
                String machine = processor.targetMachineType();
                if (out.length() > 0) {
                    out.append('\u0002');
                }
                out.append(LogicPlan.posText(site.x(), site.y(), site.z()))
                    .append('\u0001')
                    .append(
                        label == null ? ""
                            : label.replace('\u0001', ' ')
                                .replace('\u0002', ' ')
                                .replace('\n', ' '))
                    .append('\u0001')
                    .append(
                        machine == null ? ""
                            : machine.replace('\u0001', ' ')
                                .replace('\u0002', ' ')
                                .replace('\n', ' '));
                count++;
            } catch (RuntimeException ignored) {
                // skip broken processor
            }
        }
        return out.toString();
    }

    public String machinesText() {
        if (worldObj == null) {
            return "";
        }
        NetworkView view = networkView();
        if (view == null) {
            return "";
        }
        try {
            NetworkMachines.Info info = NetworkMachines.scan(worldObj, view);
            StringBuilder out = new StringBuilder();
            for (String type : info.machineTypes()) {
                if (type == null || type.isEmpty()) {
                    continue;
                }
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append(type);
            }
            return out.toString();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    public String openExtra() {
        return machinesText() + "\n" + processorsText() + "\n" + liveText();
    }

    // ---------------------------------------------------------------------
    // Small helpers
    // ---------------------------------------------------------------------

    private static String sideName(ForgeDirection direction) {
        switch (direction) {
            case DOWN:
                return "down";
            case UP:
                return "up";
            case NORTH:
                return "north";
            case SOUTH:
                return "south";
            case WEST:
                return "west";
            case EAST:
                return "east";
            default:
                return "down";
        }
    }

    private static int sideOrdinal(String name) {
        if ("up".equals(name)) {
            return ForgeDirection.UP.ordinal();
        }
        if ("north".equals(name)) {
            return ForgeDirection.NORTH.ordinal();
        }
        if ("south".equals(name)) {
            return ForgeDirection.SOUTH.ordinal();
        }
        if ("west".equals(name)) {
            return ForgeDirection.WEST.ordinal();
        }
        if ("east".equals(name)) {
            return ForgeDirection.EAST.ordinal();
        }
        return ForgeDirection.DOWN.ordinal();
    }

    private static long satAdd(long a, long b) {
        long result = a + b;
        if (((a ^ result) & (b ^ result)) < 0L) {
            return a < 0L ? Long.MIN_VALUE : Long.MAX_VALUE;
        }
        return result;
    }

    private static long satSub(long a, long b) {
        long result = a - b;
        if (((a ^ b) & (a ^ result)) < 0L) {
            return a < 0L ? Long.MIN_VALUE : Long.MAX_VALUE;
        }
        return result;
    }

    private static long satMul(long a, long b) {
        if (a == 0L || b == 0L) {
            return 0L;
        }
        long result = a * b;
        if (a == -1L && b == Long.MIN_VALUE || b == -1L && a == Long.MIN_VALUE) {
            return Long.MAX_VALUE;
        }
        if (result / a != b) {
            boolean positive = (a > 0L) == (b > 0L);
            return positive ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        return result;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
