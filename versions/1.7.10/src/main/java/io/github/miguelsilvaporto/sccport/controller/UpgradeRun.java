package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * One running network upgrade. It orders missing stones, waits for them, takes one stone, tries
 * one block and checks the result. State is saved to NBT and continues after a restart; it can
 * be stopped at any time; a stone is spent only when the block really changed and never twice;
 * a stone taken for a block that vanished is given back; and work per call is bounded even with
 * 10,000 blocks.
 *
 * <p>
 * Logic follows SCC 1.7.3 {@code CalculatorControllerBlockEntity.stepUpgrade/orderAhead/swapSite}
 * (MIT, XxRonaldxX), with the world, storage and autocrafting behind narrow interfaces.
 */
public final class UpgradeRun {

    public enum Status {
        RUNNING,
        DONE,
        STOPPED,
        NOCRAFT,
        NOPLANNER,
        FAILED
    }

    /** At most this many swaps in one call (original {@code SWAPS_PER_TICK = 4}). */
    public static final int MAX_SWAPS_PER_TICK = 4;
    /** At most this many pending entries looked at in one call. */
    public static final int MAX_SITE_CHECKS_PER_TICK = 64;
    /** Waits this many upgrade calls before ordering again (original {@code ASK_WAIT = 60}). */
    public static final int ORDER_WAIT_CALLS = 60;
    /** Orders per stone before giving up (original {@code MAX_ATTEMPTS = 2}). */
    public static final int MAX_ATTEMPTS = 2;

    private final UpgradeWorld world;
    private final ControllerStorage storage;
    private final Autocrafting crafting;
    private final TierStones stones;

    private ControllerTier target;
    private Status status = Status.RUNNING;
    private final List<Entry> pending = new ArrayList<Entry>();
    private final int[] remainingNeeds = new int[ControllerTier.values().length];
    private int blocks;
    private int of;
    private int done;
    private int reached;
    private int skipped;
    private int cursor;
    private int waitTicks;
    private ItemKey waitingStone;
    private ItemKey resultStone;
    private boolean giveBackFailed;
    private final Map<ItemKey, Long> giveBacks = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Integer> tries = new LinkedHashMap<ItemKey, Integer>();
    private final Set<ItemKey> noCraft = new LinkedHashSet<ItemKey>();
    private final Set<String> skipKeys = new LinkedHashSet<String>();
    private final Map<ItemKey, Long> missingItems = new LinkedHashMap<ItemKey, Long>();
    private String lastReason = "";

    private static final class Entry {

        final UpgradeSite site;
        ControllerTier current;

        Entry(UpgradeSite site, ControllerTier current) {
            this.site = site;
            this.current = current;
        }
    }

    private UpgradeRun(UpgradeWorld world, ControllerStorage storage, Autocrafting crafting, TierStones stones) {
        if (world == null || storage == null || stones == null) {
            throw new IllegalArgumentException("world, storage and stones must not be null");
        }
        this.world = world;
        this.storage = storage;
        this.crafting = crafting;
        this.stones = stones;
    }

    /**
     * Starts a run for the blocks the plan chose. This is the confirmation step: only here do
     * upgrades and orders begin.
     */
    public static UpgradeRun start(UpgradePlan plan, UpgradeWorld world, ControllerStorage storage,
        Autocrafting crafting, TierStones stones) {
        if (plan == null) {
            throw new IllegalArgumentException("plan must not be null");
        }
        UpgradeRun run = new UpgradeRun(world, storage, crafting, stones);
        run.target = plan.target();
        run.blocks = plan.chosenBlocks();
        run.of = plan.totalBlocks();
        for (UpgradeSite site : plan.chosenSites()) {
            if (site.from()
                .ordinal() < run.target.ordinal()) {
                run.pending.add(new Entry(site, site.from()));
            }
        }
        run.recomputeNeeds();
        run.status = run.pending.isEmpty() ? Status.DONE : Status.RUNNING;
        return run;
    }

    /**
     * One server upgrade call. The world adapter calls this once per bill second, like the
     * original; tests may call it per simulated tick. Work is bounded per call.
     */
    public void tick() {
        retryGiveBacks();
        if (status != Status.RUNNING) {
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
        }
        int checks = 0;
        int swaps = 0;
        while (!pending.isEmpty() && checks < MAX_SITE_CHECKS_PER_TICK && swaps < MAX_SWAPS_PER_TICK) {
            if (cursor >= pending.size()) {
                cursor = 0;
            }
            Entry entry = pending.get(cursor);
            checks++;
            if (skipKeys.contains(entry.site.key())) {
                removeAt(cursor);
                continue;
            }
            if (entry.current == target) {
                removeAt(cursor);
                continue;
            }
            UpgradeSite site = entry.site;
            ItemKey stone = stones.stoneFor(entry.current);
            if (stone == null) {
                skipped++;
                removeAt(cursor);
                continue;
            }
            if (storage.count(stone) <= 0L) {
                cursor++;
                continue;
            }
            UpgradeWorld.SiteState state = world.probe(site);
            if (state == null || state.presence() != UpgradeWorld.Presence.PRESENT) {
                // Block removed or unloaded before we took a stone: nothing to spend, drop it.
                removeAt(cursor);
                continue;
            }
            ControllerTier current = state.tier();
            if (current == null) {
                removeAt(cursor);
                continue;
            }
            if (current != entry.current) {
                if (current.ordinal() < entry.current.ordinal()) {
                    skipped++;
                }
                removeAt(cursor);
                continue;
            }
            ControllerTier next = current.next();
            if (next == null || next.ordinal() > target.ordinal()) {
                removeAt(cursor);
                continue;
            }
            if (!storage.take(stone, 1L)) {
                cursor++;
                continue;
            }
            UpgradeWorld.SwapResult result = world.tryUpgrade(site, next);
            if (result == UpgradeWorld.SwapResult.CHANGED) {
                done++;
                if (remainingNeeds[current.ordinal()] > 0) {
                    remainingNeeds[current.ordinal()]--;
                }
                entry.current = next;
                tries.remove(stone);
                swaps++;
                if (next == target) {
                    reached++;
                    removeAt(cursor);
                }
                // Otherwise stay on this block: it may take the next step in the same call.
                continue;
            }
            // Not changed: the stone is given back and this block is left out for this run.
            if (!storage.give(stone, 1L)) {
                giveBackFailed = true;
                giveBacks.merge(stone, Long.valueOf(1L), Long::sum);
            }
            skipped++;
            skipKeys.add(site.key());
            removeAt(cursor);
        }
        if (pending.isEmpty()) {
            finish(Status.DONE);
            return;
        }
        orderTick();
    }

    private void orderTick() {
        if (waitTicks > 0) {
            return;
        }
        boolean shortage = false;
        boolean activeOrder = false;
        ItemKey firstShortage = null;
        for (ControllerTier step : ControllerTier.values()) {
            int need = remainingNeeds[step.ordinal()];
            if (need <= 0) {
                continue;
            }
            ItemKey stone = stones.stoneFor(step);
            if (stone == null) {
                finishResult(Status.NOCRAFT, null);
                return;
            }
            long stored = Math.max(0L, storage.count(stone));
            if (stored >= need) {
                continue;
            }
            shortage = true;
            if (firstShortage == null) {
                firstShortage = stone;
            }
            long shortfall = need - stored;
            Autocrafting.OrderState state = crafting == null ? Autocrafting.OrderState.NONE : crafting.state(stone);
            if (state == Autocrafting.OrderState.QUEUED || state == Autocrafting.OrderState.RUNNING) {
                waitingStone = stone;
                activeOrder = true;
                continue;
            }
            if (noCraft.contains(stone)) {
                continue;
            }
            int attempts = tries.containsKey(stone) ? tries.get(stone)
                .intValue() : 0;
            if (state == Autocrafting.OrderState.FAILED) {
                if (attempts >= MAX_ATTEMPTS) {
                    finishResult(Status.NOCRAFT, stone);
                    return;
                }
            } else if (state == Autocrafting.OrderState.DONE) {
                if (attempts >= MAX_ATTEMPTS) {
                    finishResult(Status.FAILED, stone);
                    return;
                }
            } else if (attempts >= MAX_ATTEMPTS) {
                finishResult(crafting != null && crafting.hasPlanner() ? Status.FAILED : Status.NOPLANNER, stone);
                return;
            }
            if (crafting == null || !crafting.hasPlanner()) {
                finishResult(Status.NOPLANNER, stone);
                return;
            }
            if (crafting instanceof AsyncAutocrafting) {
                AsyncAutocrafting async = (AsyncAutocrafting) crafting;
                Autocrafting.CraftProbe failure = async.takePlanFailure(stone);
                if (failure != null) {
                    lastReason = failure.reason();
                    for (Map.Entry<ItemKey, Long> entry : failure.missing()
                        .entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null
                            && entry.getValue()
                                .longValue() > 0L) {
                            missingItems.merge(entry.getKey(), entry.getValue(), Long::sum);
                        }
                    }
                    noCraft.add(stone);
                    continue;
                }
                boolean accepted = async.requestOrder(stone, shortfall, storage.snapshot());
                if (!accepted) {
                    finishResult(crafting.hasPlanner() ? Status.NOCRAFT : Status.NOPLANNER, stone);
                    return;
                }
                tries.put(stone, Integer.valueOf(attempts + 1));
                waitingStone = stone;
                waitTicks = ORDER_WAIT_CALLS;
                return;
            }
            Autocrafting.CraftProbe probe = crafting.plan(stone, shortfall, storage.snapshot());
            if (probe != null) {
                lastReason = probe.reason();
                for (Map.Entry<ItemKey, Long> entry : probe.missing()
                    .entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null
                        && entry.getValue()
                            .longValue() > 0L) {
                        missingItems.merge(entry.getKey(), entry.getValue(), Long::sum);
                    }
                }
            }
            if (probe == null || !probe.plannable() || probe.craftable() <= 0L) {
                noCraft.add(stone);
                continue;
            }
            boolean accepted = crafting.order(stone, shortfall);
            if (!accepted) {
                finishResult(crafting.hasPlanner() ? Status.NOCRAFT : Status.NOPLANNER, stone);
                return;
            }
            tries.put(stone, Integer.valueOf(attempts + 1));
            waitingStone = stone;
            waitTicks = ORDER_WAIT_CALLS;
            return;
        }
        if (!shortage) {
            waitingStone = null;
            return;
        }
        if (activeOrder) {
            return;
        }
        waitingStone = firstShortage;
        finishResult(Status.NOCRAFT, firstShortage);
    }

    private void finish(Status end) {
        finishResult(end, waitingStone);
    }

    private void finishResult(Status end, ItemKey stone) {
        if (status != Status.RUNNING) {
            return;
        }
        status = end;
        resultStone = stone;
        waitingStone = null;
        waitTicks = 0;
    }

    /** Stops the run at once. Already swapped blocks stay; no held stone exists between calls. */
    public boolean stop() {
        if (status != Status.RUNNING) {
            return false;
        }
        status = Status.STOPPED;
        pending.clear();
        java.util.Arrays.fill(remainingNeeds, 0);
        waitingStone = null;
        resultStone = null;
        waitTicks = 0;
        cursor = 0;
        return true;
    }

    private void removeAt(int index) {
        Entry removed = pending.remove(index);
        subtractRemaining(removed.current);
        if (cursor >= pending.size()) {
            cursor = 0;
        } else if (cursor > index) {
            cursor--;
        }
        if (pending.isEmpty()) {
            cursor = 0;
        }
    }

    private void subtractRemaining(ControllerTier current) {
        if (target == null || current == null) {
            return;
        }
        for (int step = current.ordinal(); step < target.ordinal(); step++) {
            if (step >= 0 && step < remainingNeeds.length && remainingNeeds[step] > 0) {
                remainingNeeds[step]--;
            }
        }
    }

    private void recomputeNeeds() {
        java.util.Arrays.fill(remainingNeeds, 0);
        if (target == null) {
            return;
        }
        for (Entry entry : pending) {
            for (int step = entry.current.ordinal(); step < target.ordinal(); step++) {
                if (step >= 0 && step < remainingNeeds.length) {
                    remainingNeeds[step]++;
                }
            }
        }
    }

    public Status status() {
        return status;
    }

    public boolean isRunning() {
        return status == Status.RUNNING;
    }

    public ControllerTier target() {
        return target;
    }

    public int blocks() {
        return blocks;
    }

    public int of() {
        return of;
    }

    /** Single-tier swaps done so far (original {@code upgradeDone}). */
    public int done() {
        return done;
    }

    /** Blocks that reached the target tier (original {@code upgradeReached}). */
    public int reached() {
        return reached;
    }

    public int skipped() {
        return skipped;
    }

    public int pendingCount() {
        return pending.size();
    }

    /** Stones still missing per step tier, for display/tests. */
    public int remainingNeed(ControllerTier step) {
        return step == null ? 0 : remainingNeeds[step.ordinal()];
    }

    public int remainingSteps() {
        int total = 0;
        for (int value : remainingNeeds) {
            total += value;
        }
        return total;
    }

    public ItemKey waitingStone() {
        return waitingStone;
    }

    public int waitTicks() {
        return waitTicks;
    }

    public ItemKey resultStone() {
        return resultStone;
    }

    public String lastReason() {
        return lastReason;
    }

    public Map<ItemKey, Long> missingItems() {
        return Collections.unmodifiableMap(missingItems);
    }

    public boolean giveBackFailed() {
        return giveBackFailed;
    }

    /** True while a stone taken for a refused block could not yet be put back into storage. */
    public boolean hasPendingGiveBacks() {
        return !giveBacks.isEmpty();
    }

    /** Retries returning stones that storage refused earlier; keeps them until a give succeeds. */
    public boolean retryGiveBacks() {
        if (giveBacks.isEmpty()) {
            return false;
        }
        boolean changed = false;
        java.util.Iterator<Map.Entry<ItemKey, Long>> iterator = giveBacks.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<ItemKey, Long> entry = iterator.next();
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (amount <= 0L) {
                iterator.remove();
                changed = true;
                continue;
            }
            try {
                if (storage.give(entry.getKey(), amount)) {
                    iterator.remove();
                    changed = true;
                }
            } catch (RuntimeException ignored) {
                giveBackFailed = true;
            }
        }
        return changed;
    }

    public List<UpgradeSite> pendingSites() {
        List<UpgradeSite> result = new ArrayList<UpgradeSite>(pending.size());
        for (Entry entry : pending) {
            result.add(entry.site);
        }
        return result;
    }

    /** Result kind as the original's {@code UpgradeResult}: done/nocraft/noplanner/failed. */
    public String resultKind() {
        switch (status) {
            case DONE:
                return "done";
            case NOCRAFT:
                return "nocraft";
            case NOPLANNER:
                return "noplanner";
            case FAILED:
                return "failed";
            default:
                return "";
        }
    }

    // ---------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------

    public void save(NBTTagCompound tag, ItemCodec codec) {
        if (tag == null || codec == null) {
            return;
        }
        tag.setInteger("ControllerRunVersion", 1);
        tag.setString("Target", target == null ? "" : target.id());
        tag.setString("Status", status.name());
        tag.setInteger("Blocks", blocks);
        tag.setInteger("Of", of);
        tag.setInteger("Done", done);
        tag.setInteger("Reached", reached);
        tag.setInteger("Skipped", skipped);
        tag.setInteger("WaitTicks", waitTicks);
        tag.setBoolean("GiveBackFailed", giveBackFailed);
        tag.setString("WaitingStone", codec.encode(waitingStone));
        tag.setString("ResultStone", codec.encode(resultStone));
        tag.setString("LastReason", lastReason == null ? "" : lastReason);

        NBTTagList pendingList = new NBTTagList();
        for (Entry entry : pending) {
            NBTTagCompound item = new NBTTagCompound();
            item.setString("Key", entry.site.key());
            item.setString(
                "Group",
                entry.site.group()
                    .id());
            item.setString(
                "From",
                entry.site.from()
                    .id());
            item.setString("Current", entry.current.id());
            item.setDouble("Distance", entry.site.distance());
            item.setString("Block", entry.site.blockId());
            pendingList.appendTag(item);
        }
        tag.setTag("Pending", pendingList);

        NBTTagList triesList = new NBTTagList();
        for (Map.Entry<ItemKey, Integer> entry : tries.entrySet()) {
            NBTTagCompound item = new NBTTagCompound();
            item.setString("Item", codec.encode(entry.getKey()));
            item.setInteger(
                "Count",
                entry.getValue()
                    .intValue());
            triesList.appendTag(item);
        }
        tag.setTag("Tries", triesList);

        NBTTagList noCraftList = new NBTTagList();
        for (ItemKey stone : noCraft) {
            NBTTagCompound item = new NBTTagCompound();
            item.setString("Item", codec.encode(stone));
            noCraftList.appendTag(item);
        }
        tag.setTag("NoCraft", noCraftList);

        NBTTagList skipList = new NBTTagList();
        for (String key : skipKeys) {
            NBTTagCompound item = new NBTTagCompound();
            item.setString("Key", key);
            skipList.appendTag(item);
        }
        tag.setTag("SkipKeys", skipList);

        NBTTagList giveBackList = new NBTTagList();
        for (Map.Entry<ItemKey, Long> entry : giveBacks.entrySet()) {
            NBTTagCompound item = new NBTTagCompound();
            item.setString("Item", codec.encode(entry.getKey()));
            item.setLong(
                "Count",
                entry.getValue()
                    .longValue());
            giveBackList.appendTag(item);
        }
        tag.setTag("GiveBacks", giveBackList);

        NBTTagList missingList = new NBTTagList();
        for (Map.Entry<ItemKey, Long> entry : missingItems.entrySet()) {
            NBTTagCompound item = new NBTTagCompound();
            item.setString("Item", codec.encode(entry.getKey()));
            item.setLong(
                "Count",
                entry.getValue()
                    .longValue());
            missingList.appendTag(item);
        }
        tag.setTag("Missing", missingList);
    }

    public static UpgradeRun load(NBTTagCompound tag, ItemCodec codec, UpgradeWorld world, ControllerStorage storage,
        Autocrafting crafting, TierStones stones) {
        if (tag == null || codec == null || !tag.hasKey("ControllerRunVersion")) {
            return null;
        }
        UpgradeRun run = new UpgradeRun(world, storage, crafting, stones);
        run.target = ControllerTier.byId(tag.getString("Target"));
        String statusName = tag.getString("Status");
        try {
            run.status = Status.valueOf(statusName);
        } catch (IllegalArgumentException exception) {
            run.status = run.target == null ? Status.DONE : Status.RUNNING;
        }
        run.blocks = tag.getInteger("Blocks");
        run.of = tag.getInteger("Of");
        run.done = tag.getInteger("Done");
        run.reached = tag.getInteger("Reached");
        run.skipped = tag.getInteger("Skipped");
        run.waitTicks = Math.max(0, tag.getInteger("WaitTicks"));
        run.giveBackFailed = tag.getBoolean("GiveBackFailed");
        run.waitingStone = codec.decode(tag.getString("WaitingStone"));
        run.resultStone = codec.decode(tag.getString("ResultStone"));
        run.lastReason = tag.getString("LastReason");

        NBTTagList pendingList = tag.getTagList("Pending", 10);
        for (int i = 0; i < pendingList.tagCount(); i++) {
            NBTTagCompound item = pendingList.getCompoundTagAt(i);
            UpgradeGroup group = UpgradeGroup.byId(item.getString("Group"));
            ControllerTier from = ControllerTier.byId(item.getString("From"));
            ControllerTier current = ControllerTier.byId(item.getString("Current"));
            if (group == null || from == null || current == null) {
                continue;
            }
            UpgradeSite site = new UpgradeSite(
                item.getString("Key"),
                group,
                from,
                item.getDouble("Distance"),
                item.getString("Block"));
            run.pending.add(new Entry(site, current));
        }
        NBTTagList triesList = tag.getTagList("Tries", 10);
        for (int i = 0; i < triesList.tagCount(); i++) {
            NBTTagCompound item = triesList.getCompoundTagAt(i);
            ItemKey key = codec.decode(item.getString("Item"));
            if (key != null) {
                run.tries.put(key, Integer.valueOf(item.getInteger("Count")));
            }
        }
        NBTTagList noCraftList = tag.getTagList("NoCraft", 10);
        for (int i = 0; i < noCraftList.tagCount(); i++) {
            ItemKey key = codec.decode(
                noCraftList.getCompoundTagAt(i)
                    .getString("Item"));
            if (key != null) {
                run.noCraft.add(key);
            }
        }
        NBTTagList skipList = tag.getTagList("SkipKeys", 10);
        for (int i = 0; i < skipList.tagCount(); i++) {
            run.skipKeys.add(
                skipList.getCompoundTagAt(i)
                    .getString("Key"));
        }
        NBTTagList giveBackList = tag.getTagList("GiveBacks", 10);
        for (int i = 0; i < giveBackList.tagCount(); i++) {
            NBTTagCompound item = giveBackList.getCompoundTagAt(i);
            ItemKey key = codec.decode(item.getString("Item"));
            long count = item.getLong("Count");
            if (key != null && count > 0L) {
                run.giveBacks.merge(key, Long.valueOf(count), Long::sum);
            }
        }
        NBTTagList missingList = tag.getTagList("Missing", 10);
        for (int i = 0; i < missingList.tagCount(); i++) {
            NBTTagCompound item = missingList.getCompoundTagAt(i);
            ItemKey key = codec.decode(item.getString("Item"));
            if (key != null) {
                run.missingItems.put(key, Long.valueOf(item.getLong("Count")));
            }
        }
        run.recomputeNeeds();
        run.cursor = 0;
        return run;
    }
}
