/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Terminal order queue adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/TerminalBlockEntity.java (active jobs, queue, MAX_QUEUE, standing limits,
 * fillFromQueue, moveQueued, cancelQueued) and network/CraftJob.java (freeSlots wait).
 * Orders wait without reserving items, are planned again when they start, survive restarts,
 * chunk unloads, broken crafters and a network without power.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.CrafterPower;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.jobs.JobIds;
import io.github.miguelsilvaporto.sccport.jobs.JobNotices;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.RecipeNbt;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** One persistent queue for terminal orders that have no free job slot yet. */
public final class OrderQueue {

    public static final int MAX_QUEUE = 32;
    public static final int MAX_STANDING_QUEUED = 16;
    public static final int MAX_ACTIVE = 12;
    public static final int MAX_ADMITTED = 32;
    public static final int MAX_STANDING_ACTIVE = 4;
    private static final String DATA_NAME = "scc_order_queue";
    private static final int RETRY_TICKS = 20;

    private OrderQueue() {}

    public enum Outcome {
        STARTED,
        QUEUED,
        FULL,
        FAILED,
        UNAVAILABLE
    }

    /** What a caller asks the queue to place. */
    public static final class Request {

        public int x;
        public int y;
        public int z;
        public String networkKey = "";
        public ItemKey target;
        public int amount;
        public String ownerName = "";
        public String ownerId = "";
        public String origin = "order";
        public String rule = "";
        public boolean quiet;
        public CraftPlan plan;
        public NetworkView view;
        public long assignedId;
    }

    /** One waiting or admitted-missing order. */
    public static final class Entry {

        long id;
        int x;
        int y;
        int z;
        String networkKey = "";
        ItemKey target;
        int amount;
        String ownerName = "";
        String ownerId = "";
        String origin = "order";
        String rule = "";
        boolean standing;
        boolean quiet;
        long born;
        boolean paused;
        boolean queued = true;
        boolean machine;
        String state = "queued";
        String hint = "";
        Map<ItemKey, Long> missing = new LinkedHashMap<ItemKey, Long>();
        transient long nextTry;
        transient boolean removed;

        Entry() {}

        Entry(long id, Request request, CraftPlan plan) {
            this.id = id;
            this.x = request.x;
            this.y = request.y;
            this.z = request.z;
            this.networkKey = request.networkKey == null ? "" : request.networkKey;
            this.target = request.target;
            this.amount = request.amount;
            this.ownerName = request.ownerName == null ? "" : request.ownerName;
            this.ownerId = request.ownerId == null ? "" : request.ownerId;
            this.origin = request.origin == null || request.origin.isEmpty() ? "order" : request.origin;
            this.rule = request.rule == null ? "" : request.rule;
            this.standing = "standing".equals(this.origin) || !this.rule.isEmpty();
            this.quiet = request.quiet;
            this.machine = hasMachineStep(plan);
            this.state = "queued";
            this.queued = true;
        }

        public long id() {
            return id;
        }

        public ItemKey target() {
            return target;
        }

        public long amount() {
            return amount;
        }

        public String owner() {
            return ownerName;
        }

        public String origin() {
            return origin;
        }

        public String rule() {
            return rule;
        }

        public boolean standing() {
            return standing;
        }

        public boolean quiet() {
            return quiet;
        }

        public boolean paused() {
            return paused;
        }

        public boolean queued() {
            return queued;
        }

        public boolean machine() {
            return machine;
        }

        public String state() {
            return state;
        }

        public String hint() {
            return hint;
        }

        public boolean matches(World world, NetworkView view) {
            if (view == null) {
                return false;
            }
            String key = WorldOrderHost.networkKeyOf(view);
            if (networkKey != null && !networkKey.isEmpty() && networkKey.equals(key)) {
                return true;
            }
            return world != null && target != null && view.hasSite(world, x, y, z);
        }

        public JobView view(World world, NetworkView network, boolean detail) {
            JobView result = new JobView();
            result.id = id;
            result.source = machine ? JobSource.PROCESSING : JobSource.CRAFTER;
            result.origin = origin;
            result.target = target;
            result.amount = amount;
            result.owner = ownerName;
            result.born = born;
            result.paused = paused;
            result.queued = queued;
            result.anchorX = x;
            result.anchorY = y;
            result.anchorZ = z;
            result.networkKey = networkKey == null ? "" : networkKey;
            result.online = true;
            result.speedPercent = 0;
            result.stepIndex = -1;
            result.stepCount = 0;
            if (paused) {
                result.state = "paused";
                result.eta = "w|paused";
            } else if (queued) {
                result.state = "queued";
                result.eta = "w|queued";
            } else {
                result.state = state == null || state.isEmpty() ? "missing" : state;
                result.eta = "w|" + result.state;
            }
            result.hint = hint == null ? "" : hint;
            List<JobView.Missing> list = new ArrayList<JobView.Missing>();
            List<JobView.StackLine> stock = new ArrayList<JobView.StackLine>();
            for (Map.Entry<ItemKey, Long> entry : missing.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                long need = entry.getValue()
                    .longValue();
                if (need <= 0L) {
                    continue;
                }
                long have = network == null ? 0L : network.count(entry.getKey());
                list.add(new JobView.Missing(entry.getKey(), need, Math.max(0L, have)));
                stock.add(new JobView.StackLine(entry.getKey(), need, Math.max(0L, have)));
                if (list.size() >= 8) {
                    break;
                }
            }
            result.missing = list;
            if (detail) {
                result.stock = stock;
            }
            result.made = 0L;
            result.madeOf = amount;
            result.released = false;
            return result;
        }
    }

    private static final class Store {

        final List<Entry> queue = new ArrayList<Entry>();
        final List<Entry> waiting = new ArrayList<Entry>();
    }

    /** WorldSavedData holding the waiting orders and their missing states. */
    public static final class SavedData extends WorldSavedData {

        final Store store = new Store();

        public SavedData() {
            super(DATA_NAME);
        }

        public SavedData(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            store.queue.clear();
            store.waiting.clear();
            if (tag == null) {
                return;
            }
            readList(tag.getTagList("queue", 10), store.queue, true);
            readList(tag.getTagList("waiting", 10), store.waiting, false);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            if (tag == null) {
                return;
            }
            tag.setTag("queue", writeList(store.queue));
            tag.setTag("waiting", writeList(store.waiting));
        }
    }

    private static NBTTagList writeList(List<Entry> entries) {
        NBTTagList list = new NBTTagList();
        for (Entry entry : entries) {
            if (entry != null && entry.target != null) {
                list.appendTag(writeEntry(entry));
            }
        }
        return list;
    }

    private static void readList(NBTTagList list, List<Entry> target, boolean queued) {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.tagCount() && i < 256; i++) {
            Entry entry = readEntry(list.getCompoundTagAt(i), queued);
            if (entry != null) {
                target.add(entry);
            }
        }
    }

    private static NBTTagCompound writeEntry(Entry entry) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("id", entry.id);
        tag.setInteger("x", entry.x);
        tag.setInteger("y", entry.y);
        tag.setInteger("z", entry.z);
        tag.setString("networkKey", entry.networkKey == null ? "" : entry.networkKey);
        tag.setTag("target", RecipeNbt.writeKey(entry.target));
        tag.setInteger("amount", entry.amount);
        tag.setString("ownerName", entry.ownerName == null ? "" : entry.ownerName);
        tag.setString("ownerId", entry.ownerId == null ? "" : entry.ownerId);
        tag.setString("origin", entry.origin == null ? "order" : entry.origin);
        tag.setString("rule", entry.rule == null ? "" : entry.rule);
        tag.setBoolean("standing", entry.standing);
        tag.setBoolean("quiet", entry.quiet);
        tag.setLong("born", entry.born);
        tag.setBoolean("paused", entry.paused);
        tag.setBoolean("queued", entry.queued);
        tag.setBoolean("machine", entry.machine);
        tag.setString("state", entry.state == null ? "queued" : entry.state);
        tag.setString("hint", entry.hint == null ? "" : entry.hint);
        tag.setTag("missing", RecipeNbt.writeMap(entry.missing));
        return tag;
    }

    private static Entry readEntry(NBTTagCompound tag, boolean queuedDefault) {
        if (tag == null) {
            return null;
        }
        Entry entry = new Entry();
        entry.id = tag.getLong("id");
        entry.x = tag.getInteger("x");
        entry.y = tag.getInteger("y");
        entry.z = tag.getInteger("z");
        entry.networkKey = tag.getString("networkKey");
        entry.target = RecipeNbt.readKey(tag.getCompoundTag("target"));
        if (entry.id <= 0L || entry.target == null) {
            return null;
        }
        entry.amount = Math.max(1, Math.min(OrderLimits.MAX_AMOUNT, tag.getInteger("amount")));
        entry.ownerName = tag.getString("ownerName");
        entry.ownerId = tag.getString("ownerId");
        entry.origin = tag.getString("origin");
        entry.rule = tag.getString("rule");
        entry.standing = tag.getBoolean("standing") || "standing".equals(entry.origin) || !entry.rule.isEmpty();
        entry.quiet = tag.getBoolean("quiet");
        entry.born = tag.getLong("born");
        entry.paused = tag.getBoolean("paused");
        entry.queued = tag.hasKey("queued") ? tag.getBoolean("queued") : queuedDefault;
        entry.machine = tag.getBoolean("machine");
        entry.state = tag.hasKey("state") ? tag.getString("state") : (entry.queued ? "queued" : "missing");
        entry.hint = tag.getString("hint");
        entry.missing = RecipeNbt.readMap(tag.getCompoundTag("missing"));
        return entry;
    }

    private static SavedData data(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        MapStorage storage = world.perWorldStorage;
        if (storage == null) {
            return null;
        }
        SavedData data = (SavedData) storage.loadData(SavedData.class, DATA_NAME);
        if (data == null) {
            data = new SavedData(DATA_NAME);
            storage.setData(DATA_NAME, data);
            data.markDirty();
        }
        return data;
    }

    public static boolean available(World world) {
        return data(world) != null;
    }

    /** Visible for tests: loads or builds the saved data. */
    public static SavedData savedDataForTests() {
        return new SavedData(DATA_NAME);
    }

    public static void serverStarted() {}

    public static void serverStopping() {}

    public static List<Entry> entries(World world) {
        SavedData data = data(world);
        if (data == null) {
            return Collections.emptyList();
        }
        List<Entry> result = new ArrayList<Entry>(data.store.queue.size() + data.store.waiting.size());
        result.addAll(data.store.queue);
        result.addAll(data.store.waiting);
        return Collections.unmodifiableList(result);
    }

    public static List<Entry> queued(World world) {
        SavedData data = data(world);
        return data == null ? Collections.<Entry>emptyList()
            : Collections.unmodifiableList(new ArrayList<Entry>(data.store.queue));
    }

    public static Entry find(World world, long id) {
        SavedData data = data(world);
        if (data == null || id <= 0L) {
            return null;
        }
        for (Entry entry : data.store.queue) {
            if (entry.id == id) {
                return entry;
            }
        }
        for (Entry entry : data.store.waiting) {
            if (entry.id == id) {
                return entry;
            }
        }
        return null;
    }

    public static int jobsOfRule(World world, NetworkView view, String rule) {
        if (world == null || rule == null || rule.isEmpty()) {
            return 0;
        }
        int count = 0;
        SavedData data = data(world);
        if (data != null) {
            for (Entry entry : data.store.queue) {
                if (rule.equals(entry.rule) && entry.matches(world, view)) {
                    count++;
                }
            }
            for (Entry entry : data.store.waiting) {
                if (rule.equals(entry.rule) && entry.matches(world, view)) {
                    count++;
                }
            }
        }
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            for (CrafterJob job : tile.rawJobs()) {
                if (rule.equals(job.rule())) {
                    count++;
                }
            }
        }
        for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
            if (job != null && !job.isFinished() && rule.equals(job.rule()) && matches(view, job)) {
                count++;
            }
        }
        return count;
    }

    public static int standingActive(World world, NetworkView view) {
        int count = 0;
        SavedData data = data(world);
        if (data != null) {
            for (Entry entry : data.store.waiting) {
                if (entry.standing && entry.matches(world, view)) {
                    count++;
                }
            }
        }
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            for (CrafterJob job : tile.rawJobs()) {
                if ("standing".equals(job.origin()) || !job.rule()
                    .isEmpty()) {
                    count++;
                }
            }
        }
        for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
            if (job != null && !job.isFinished()
                && !job.isQueued()
                && ("standing".equals(job.origin()) || !job.rule()
                    .isEmpty())
                && matches(view, job)) {
                count++;
            }
        }
        return count;
    }

    public static int totalStandingActive(World world) {
        int count = 0;
        if (world == null) {
            return 0;
        }
        SavedData data = data(world);
        if (data != null) {
            for (Entry entry : data.store.waiting) {
                if (entry.standing) {
                    count++;
                }
            }
        }
        for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
            if (job != null && !job.isFinished()
                && !job.isQueued()
                && ("standing".equals(job.origin()) || !job.rule()
                    .isEmpty())) {
                count++;
            }
        }
        return count;
    }

    private static List<TileEntityCalculationCrafter> crafters(World world, NetworkView view) {
        if (world == null || view == null) {
            return Collections.emptyList();
        }
        try {
            return CrafterNetwork.crafters(world, view);
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
    }

    private static boolean matches(NetworkView view, ProcessingOrderJob job) {
        if (view == null || job == null) {
            return false;
        }
        World world = worldOf(view);
        if (world != null && view.hasSite(world, job.anchorX(), job.anchorY(), job.anchorZ())) {
            return true;
        }
        String key = WorldOrderHost.networkKeyOf(view);
        String jobKey = job.networkKeyView();
        return !key.isEmpty() && key.equals(jobKey);
    }

    private static World worldOf(NetworkView view) {
        if (view == null) {
            return null;
        }
        for (NetworkView.Site site : view.sites()) {
            if (site.worldKey() instanceof World) {
                return (World) site.worldKey();
            }
        }
        return null;
    }

    private static int jobSlotsUsed(World world, NetworkView view, Store store) {
        int used = 0;
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            for (CrafterJob job : tile.rawJobs()) {
                if (!job.isPaused() && !blocked(job.status())) {
                    used++;
                }
            }
        }
        for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
            if (job == null || job.isFinished() || job.isQueued() || job.isPaused()) {
                continue;
            }
            if (matches(view, job)) {
                used++;
            }
        }
        for (Entry entry : store.waiting) {
            if (!entry.paused && !"missing".equals(entry.state)
                && !"failed".equals(entry.state)
                && entry.matches(world, view)) {
                used++;
            }
        }
        return used;
    }

    private static boolean blocked(String status) {
        return "missing".equals(status) || "storagefull".equals(status) || "failed".equals(status);
    }

    private static int mainActive(World world, NetworkView view, Store store) {
        int active = 0;
        for (TileEntityCalculationCrafter tile : crafters(world, view)) {
            active += tile.rawJobs()
                .size();
        }
        for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
            if (job != null && !job.isFinished() && !job.isQueued() && matches(view, job)) {
                active++;
            }
        }
        for (Entry entry : store.waiting) {
            if (entry.matches(world, view)) {
                active++;
            }
        }
        return active;
    }

    private static boolean admits(World world, NetworkView view, Store store) {
        return jobSlotsUsed(world, view, store) < MAX_ACTIVE && mainActive(world, view, store) < MAX_ADMITTED;
    }

    private static boolean standingAdmits(World world, NetworkView view, Store store) {
        return standingActive(world, view) < MAX_STANDING_ACTIVE;
    }

    public static Outcome submit(World world, Request request) {
        return submit(world, request, request == null ? null : request.plan);
    }

    /** Places one order: starts it at once when a slot is free, otherwise queues it. */
    public static Outcome submit(World world, Request request, CraftPlan plan) {
        SavedData data = data(world);
        if (data == null) {
            return Outcome.UNAVAILABLE;
        }
        if (request == null || request.target == null || request.amount <= 0) {
            return Outcome.FAILED;
        }
        if (plan == null || !plan.isPossible()) {
            return Outcome.FAILED;
        }
        NetworkView view = request.view != null ? request.view
            : NetworkCache.view(world, request.x, request.y, request.z);
        if (view == null || view.sites()
            .isEmpty()) {
            return Outcome.UNAVAILABLE;
        }
        if (request.networkKey == null || request.networkKey.isEmpty()) {
            request.networkKey = WorldOrderHost.networkKeyOf(view);
        }
        Store store = data.store;
        boolean standing = "standing".equals(request.origin) || !(request.rule == null || request.rule.isEmpty());
        boolean queuedForView = false;
        for (Entry entry : store.queue) {
            if (entry.matches(world, view)) {
                queuedForView = true;
                break;
            }
        }
        boolean machine = hasMachineStep(plan);
        boolean canStart = !queuedForView && admits(world, view, store)
            && (!standing || standingAdmits(world, view, store))
            && engineCanStart(world, view, plan);
        if (canStart) {
            Entry entry = new Entry(JobIds.next(), request, plan);
            request.assignedId = entry.id;
            entry.queued = false;
            entry.state = "started";
            if (start(world, data, entry, plan, view)) {
                data.markDirty();
                return Outcome.STARTED;
            }
            // A race between planning and starting (stock moved or slot gone) waits in the queue.
            entry.queued = true;
            entry.state = "queued";
            enqueue(store, entry, false);
            data.markDirty();
            return Outcome.QUEUED;
        }
        if (standing) {
            if (queuedForView(store, world, view) >= MAX_QUEUE
                || standingQueued(store, world, view) >= MAX_STANDING_QUEUED) {
                return Outcome.FULL;
            }
        } else if (queuedForView(store, world, view) >= MAX_QUEUE) {
            return Outcome.FULL;
        }
        Entry entry = new Entry(JobIds.next(), request, plan);
        request.assignedId = entry.id;
        entry.queued = true;
        entry.state = "queued";
        enqueue(store, entry, standing);
        data.markDirty();
        return Outcome.QUEUED;
    }

    private static void enqueue(Store store, Entry entry, boolean standing) {
        if (standing) {
            store.queue.add(entry);
            return;
        }
        int at = store.queue.size();
        for (int i = 0; i < store.queue.size(); i++) {
            if (store.queue.get(i).standing) {
                at = i;
                break;
            }
        }
        store.queue.add(at, entry);
    }

    private static int queuedForView(Store store, World world, NetworkView view) {
        int count = 0;
        for (Entry entry : store.queue) {
            if (entry.matches(world, view)) {
                count++;
            }
        }
        return count;
    }

    private static int standingQueued(Store store, World world, NetworkView view) {
        int count = 0;
        for (Entry entry : store.queue) {
            if (entry.standing && entry.matches(world, view)) {
                count++;
            }
        }
        return count;
    }

    private static boolean engineCanStart(World world, NetworkView view, CraftPlan plan) {
        if (hasMachineStep(plan)) {
            return ProcessingOrders.activeCount(ProcessingOrders.jobs(world)) < ProcessingOrders.ADMISSION_LIMIT;
        }
        return CrafterPower.powered(world, view) && CrafterNetwork.freeCrafter(world, view) != null;
    }

    private static boolean start(World world, SavedData data, Entry entry, CraftPlan plan, NetworkView view) {
        if (hasMachineStep(plan)) {
            if (ProcessingOrders.activeCount(ProcessingOrders.jobs(world)) >= ProcessingOrders.ADMISSION_LIMIT) {
                return false;
            }
            ProcessingOrderJob job = ProcessingOrders.startWithId(
                world,
                entry.x,
                entry.y,
                entry.z,
                entry.ownerName,
                plan,
                entry.origin,
                entry.id,
                entry.rule);
            if (job == null) {
                return false;
            }
            job.setQuiet(entry.quiet);
            remove(data.store, entry);
            return true;
        }
        TileEntityCalculationCrafter tile = CrafterNetwork.freeCrafter(world, view);
        if (tile == null) {
            return false;
        }
        if (!tile.startPlanJob(
            plan,
            entry.ownerName,
            entry.id,
            entry.origin,
            entry.rule,
            entry.quiet,
            entry.born,
            entry.ownerId)) {
            return false;
        }
        remove(data.store, entry);
        return true;
    }

    private static void remove(Store store, Entry entry) {
        store.queue.remove(entry);
        store.waiting.remove(entry);
        entry.removed = true;
    }

    private static CraftPlan plan(World world, NetworkView view, Entry entry) {
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null || !preparer.isReady()) {
            return null;
        }
        try {
            Map<ItemKey, Long> stock = OrderReservations.stockForPlanning(world, view, view.list());
            NetworkMachines.Info machines = NetworkMachines.scan(world, view);
            FluidStore fluids = NetworkFluidStore.snapshot(new NetworkFluids(view));
            RecipeRules rules = ControllerRules.recipeRules(world, view);
            io.github.miguelsilvaporto.sccport.tag.NetworkTags tags = ControllerRules.networkTags(world, view);
            RecipeChoices choices = choices(world, entry);
            RecipeSource source = machines.source(preparer);
            ItemStack target = entry.target.toStack(1);
            return OrderPlanning.planCraft(
                target,
                entry.amount,
                stock,
                source,
                fluids,
                FluidOption.AUTO,
                stock,
                machines.heldTools(),
                machines.selectableCircuitTypes(),
                choices,
                io.github.miguelsilvaporto.sccport.craft.PlanEnvironment.DEFAULT,
                rules,
                tags,
                null);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not plan queued order " + entry.id, e);
            return null;
        }
    }

    private static RecipeChoices choices(World world, Entry entry) {
        if (world == null || entry == null || entry.ownerId == null || entry.ownerId.isEmpty()) {
            return RecipeChoices.NONE;
        }
        try {
            UUID id = UUID.fromString(entry.ownerId);
            RecipeChoices found = OrderChoices.choicesFor(world, id);
            return found == null ? RecipeChoices.NONE : found;
        } catch (Throwable ignored) {
            return RecipeChoices.NONE;
        }
    }

    private static NetworkView viewOf(World world, Entry entry) {
        if (world == null || entry == null) {
            return null;
        }
        if (!world.blockExists(entry.x, entry.y, entry.z)) {
            return null;
        }
        try {
            NetworkView view = NetworkCache.view(world, entry.x, entry.y, entry.z);
            if (view == null || view.sites()
                .isEmpty()) {
                return null;
            }
            return view;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void fillMissing(Entry entry, CraftPlan plan, NetworkView view) {
        entry.missing = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> missingItems = plan.getMissingItems();
        if (missingItems != null) {
            for (Map.Entry<ItemKey, Long> item : missingItems.entrySet()) {
                if (item.getKey() != null && item.getValue() != null
                    && item.getValue()
                        .longValue() > 0L
                    && entry.missing.size() < 8) {
                    entry.missing.put(item.getKey(), item.getValue());
                }
            }
        }
        entry.hint = "";
    }

    /** Called when a Calculation Crafter block is broken: its jobs wait in the queue again. */
    public static void requeueBroken(World world, int x, int y, int z, List<CrafterJob> jobs) {
        if (world == null || world.isRemote || jobs == null || jobs.isEmpty()) {
            return;
        }
        SavedData data = data(world);
        if (data == null) {
            return;
        }
        int ax = x;
        int ay = y;
        int az = z;
        String networkKey = "";
        try {
            NetworkView view = NetworkCache.view(world, x, y, z);
            if (view != null && !view.sites()
                .isEmpty()) {
                networkKey = WorldOrderHost.networkKeyOf(view);
                for (NetworkView.Site site : view.sites()) {
                    if (site.x() != x || site.y() != y || site.z() != z) {
                        ax = site.x();
                        ay = site.y();
                        az = site.z();
                        break;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // keep the tile coordinates
        }
        int at = 0;
        for (CrafterJob job : jobs) {
            if (job == null || job.resultKey() == null) {
                continue;
            }
            Entry entry = new Entry();
            entry.id = job.owner();
            entry.x = ax;
            entry.y = ay;
            entry.z = az;
            entry.networkKey = networkKey;
            entry.target = job.resultKey();
            entry.amount = Math.max(1, job.amount());
            entry.ownerName = job.playerName();
            entry.ownerId = job.playerId();
            entry.origin = job.origin();
            entry.rule = job.rule();
            entry.standing = "standing".equals(entry.origin) || !entry.rule.isEmpty();
            entry.quiet = job.quiet();
            entry.born = job.born();
            entry.paused = job.isPaused();
            entry.queued = true;
            entry.machine = false;
            entry.state = "queued";
            data.store.queue.add(at++, entry);
        }
        if (at > 0) {
            data.markDirty();
        }
    }

    /** Server tick: promotes waiting orders in order when a slot is free. */
    public static void tickServer() {
        net.minecraft.server.MinecraftServer server;
        try {
            server = net.minecraft.server.MinecraftServer.getServer();
        } catch (Throwable ignored) {
            return;
        }
        if (server == null || server.worldServers == null) {
            return;
        }
        for (World world : server.worldServers) {
            try {
                tickWorld(world);
            } catch (Throwable ignored) {
                // one bad queue entry must never stop the server tick
            }
        }
    }

    /** Advances all orders of one world: active retries first, then the ordered queue. */
    public static int tickWorld(World world) {
        SavedData data = data(world);
        if (data == null) {
            return 0;
        }
        Store store = data.store;
        if (store.queue.isEmpty() && store.waiting.isEmpty()) {
            return 0;
        }
        long now = world.getTotalWorldTime();
        boolean changed = false;
        List<Entry> waitingSnapshot = new ArrayList<Entry>(store.waiting);
        for (int index = 0; index < waitingSnapshot.size(); index++) {
            Entry entry = waitingSnapshot.get(index);
            if (entry == null || entry.paused || entry.removed || now < entry.nextTry) {
                continue;
            }
            NetworkView view = viewOf(world, entry);
            if (view == null) {
                entry.nextTry = now + 10L;
                continue;
            }
            if (!admits(world, view, store)) {
                entry.nextTry = now + 5L;
                continue;
            }
            CraftPlan plan = plan(world, view, entry);
            if (plan == null) {
                entry.nextTry = now + 10L;
                continue;
            }
            if (!plan.isPossible()) {
                entry.state = plan.hasMissing() ? "missing" : "failed";
                fillMissing(entry, plan, view);
                entry.nextTry = now + RETRY_TICKS + (entry.id & 15L);
                changed = true;
                continue;
            }
            entry.machine = hasMachineStep(plan);
            if (entry.standing && !standingAdmits(world, view, store)) {
                entry.nextTry = now + 10L;
                continue;
            }
            if (!engineCanStart(world, view, plan)) {
                entry.nextTry = now + 10L;
                continue;
            }
            if (start(world, data, entry, plan, view)) {
                changed = true;
            } else {
                entry.nextTry = now + 10L;
            }
        }
        List<Entry> snapshot = new ArrayList<Entry>(store.queue);
        for (Entry entry : snapshot) {
            if (entry == null || entry.paused || entry.removed || !store.queue.contains(entry)) {
                continue;
            }
            NetworkView view = viewOf(world, entry);
            if (view == null) {
                continue;
            }
            if (!admits(world, view, store)) {
                continue;
            }
            if (entry.standing && !standingAdmits(world, view, store)) {
                continue;
            }
            if (!entry.machine
                && (!CrafterPower.powered(world, view) || CrafterNetwork.freeCrafter(world, view) == null)) {
                continue;
            }
            if (entry.machine
                && ProcessingOrders.activeCount(ProcessingOrders.jobs(world)) >= ProcessingOrders.ADMISSION_LIMIT) {
                continue;
            }
            CraftPlan plan = plan(world, view, entry);
            if (plan == null) {
                continue;
            }
            if (!plan.isPossible()) {
                store.queue.remove(entry);
                entry.queued = false;
                entry.state = plan.hasMissing() ? "missing" : "failed";
                fillMissing(entry, plan, view);
                entry.nextTry = now + RETRY_TICKS + (entry.id & 15L);
                store.waiting.add(entry);
                changed = true;
                continue;
            }
            entry.machine = hasMachineStep(plan);
            if (entry.machine
                && ProcessingOrders.activeCount(ProcessingOrders.jobs(world)) >= ProcessingOrders.ADMISSION_LIMIT) {
                continue;
            }
            if (start(world, data, entry, plan, view)) {
                changed = true;
            }
        }
        if (changed) {
            data.markDirty();
        }
        return store.queue.size() + store.waiting.size();
    }

    public static boolean act(World world, NetworkView view, long id, byte op) {
        SavedData data = data(world);
        if (data == null || id <= 0L) {
            return false;
        }
        Store store = data.store;
        boolean inQueue = false;
        Entry entry = null;
        for (Entry candidate : store.queue) {
            if (candidate.id == id) {
                entry = candidate;
                inQueue = true;
                break;
            }
        }
        if (entry == null) {
            for (Entry candidate : store.waiting) {
                if (candidate.id == id) {
                    entry = candidate;
                    break;
                }
            }
        }
        if (entry == null) {
            return false;
        }
        if (op == 1) {
            remove(store, entry);
            // Record the cancellation for the strip and the end log; nothing was reserved.
            net.minecraft.world.World worldRef = world;
            NetworkView network = view;
            JobView snapshot = entry.view(worldRef, network, false);
            snapshot.state = "cancelled";
            snapshot.finishedAtMillis = System.currentTimeMillis();
            String detail = io.github.miguelsilvaporto.sccport.jobs.JobDetails.detailText(snapshot);
            JobNotices.finished(world, snapshot, false, true, entry.quiet, "cancelled", "cancelled", detail);
            data.markDirty();
            return true;
        }
        if (op == 2) {
            entry.paused = !entry.paused;
            entry.nextTry = 0L;
            data.markDirty();
            return true;
        }
        if (op == 3 || op == 4) {
            if (!inQueue) {
                return false;
            }
            int index = store.queue.indexOf(entry);
            int other = index + (op == 3 ? -1 : 1);
            if (index < 0 || other < 0 || other >= store.queue.size()) {
                return false;
            }
            Collections.swap(store.queue, index, other);
            data.markDirty();
            return true;
        }
        return false;
    }

    public static boolean cancel(World world, NetworkView view, long id) {
        return act(world, view, id, (byte) 1);
    }

    public static boolean hasMachineStep(CraftPlan plan) {
        if (plan == null) {
            return false;
        }
        for (CraftStep step : plan.getSteps()) {
            if (step != null && step.getRecipe() != null
                && step.getRecipe()
                    .isMachineRecipe()) {
                return true;
            }
        }
        return false;
    }

    /** True when an order has not finished; used by logic/requester tracking. */
    public static boolean alive(World world, NetworkView view, long id) {
        SavedData data = data(world);
        if (data != null) {
            for (Entry entry : data.store.queue) {
                if (entry.id == id) {
                    return true;
                }
            }
            for (Entry entry : data.store.waiting) {
                if (entry.id == id) {
                    return true;
                }
            }
        }
        if (ProcessingOrders.byId(world, id) != null) {
            return true;
        }
        try {
            for (TileEntityCalculationCrafter tile : CrafterNetwork.crafters(world, view)) {
                if (tile.findJob(id) != null) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            // network gone
        }
        return false;
    }
}
