package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.jobs.JobActions;
import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Random operations on both order kinds must never lose or duplicate an item. */
class OrderQueueRandomConservationTest {

    private static final int[][] EXTRA_SITES = { { 0, 1 }, { 2, 1 }, { 0, -1 } };

    @Test
    void randomOrdersQueueActionsSaveLoadAndBrokenCraftersConserveEverything() throws Exception {
        for (int seed = 0; seed < 5; seed++) {
            run(seed);
        }
    }

    private void run(int seed) throws Exception {
        Random random = new Random(0x5CCL + seed * 7919L);
        OrderQueueTestSupport support = new OrderQueueTestSupport();
        Item machineOut = OrderTestSupport.registeredItem();
        support.addMachineRecipe(support.log, machineOut, 2);
        support.start();
        try {
            support.installMachine();
            int crafters = 1 + random.nextInt(4);
            SccTier[] tiers = SccTier.values();
            support.placeCrafter(tiers[random.nextInt(tiers.length)]);
            for (int i = 1; i < crafters; i++) {
                support
                    .placeCrafterAt(EXTRA_SITES[i - 1][0], EXTRA_SITES[i - 1][1], tiers[random.nextInt(tiers.length)]);
            }
            support.invalidate();

            int initialLogs = 110 + random.nextInt(30);
            support.setSlots(support.log, initialLogs);
            support.invalidate();
            long initialUnits = initialLogs * 8L;

            int orders = 14 + random.nextInt(3);
            int budgetUnits = initialLogs * 8 - 60;
            int accepted = 0;
            for (int i = 0; i < orders; i++) {
                int kind = random.nextInt(4);
                Item item;
                int amount;
                int units;
                switch (kind) {
                    case 0:
                        item = support.chestItem;
                        amount = 1 + random.nextInt(2);
                        units = amount * 16;
                        break;
                    case 1:
                        item = support.table;
                        amount = 1 + random.nextInt(2);
                        units = amount * 8;
                        break;
                    case 2:
                        item = support.stick;
                        amount = 4 * (1 + random.nextInt(2));
                        units = amount;
                        break;
                    default:
                        item = machineOut;
                        amount = 2 * (1 + random.nextInt(2));
                        units = amount * 4;
                        break;
                }
                if (units > budgetUnits) {
                    continue;
                }
                budgetUnits -= units;
                support.requestOrder(item, amount);
                OrderResultData result = support.lastResult();
                assertEquals(
                    OrderResultData.Kind.ORDERED,
                    result.getKind(),
                    "seed " + seed + " order " + i + " got " + result.getReasonKey());
                accepted++;
            }
            assertTrue(accepted >= 8, "seed " + seed + " accepted only " + accepted);

            List<Integer> actions = new ArrayList<Integer>();
            for (int action = 0; action < 7; action++) {
                actions.add(Integer.valueOf(action));
            }
            for (int i = 0; i < 5; i++) {
                actions.add(Integer.valueOf(random.nextInt(4)));
            }
            Collections.shuffle(actions, random);
            for (int action : actions) {
                NetworkView view = support.view();
                switch (action) {
                    case 0:
                        support.tickWorld(4 + random.nextInt(24));
                        break;
                    case 1:
                        pauseSomeQueued(support, view, random, seed);
                        break;
                    case 2:
                        moveSomeQueued(support, view, random, seed);
                        break;
                    case 3:
                        cancelSomeJob(support, view, random, seed);
                        break;
                    case 4:
                        saveAndReload(support);
                        break;
                    case 5:
                        breakOneCrafterAndReplace(support, random);
                        break;
                    case 6:
                        cancelAllAndMaybeOrderAgain(support, view, random, seed, machineOut);
                        break;
                    default:
                        break;
                }
            }

            NetworkView view = support.view();
            for (OrderQueue.Entry entry : new ArrayList<OrderQueue.Entry>(OrderQueue.entries(support.world))) {
                if (entry.paused()) {
                    assertTrue(
                        JobActions.act(
                            support.world,
                            view,
                            entry.machine() ? JobSource.PROCESSING : JobSource.CRAFTER,
                            entry.id(),
                            JobDetailRequestMessage.OP_PAUSE),
                        "unpause queued order " + entry.id());
                }
            }
            for (int[] site : support.crafterSites) {
                if (!(support.world.getTileEntity(site[0], 64, site[1]) instanceof TileEntityCalculationCrafter)) {
                    support.placeCrafterAt(site[0], site[1], SccTier.BASIC);
                }
            }
            support.invalidate();
            int guard = 0;
            while (guard < 60000 && stillWorking(support)) {
                support.tickWorld(50);
                guard += 50;
            }
            assertTrue(!stillWorking(support), "seed " + seed + " left work: " + describeWork(support));
            assertMachineEmpty(support);
            assertTrue(
                unitsInChest(support, machineOut) == initialUnits,
                "seed " + seed
                    + " conserved "
                    + unitsInChest(support, machineOut)
                    + " of "
                    + initialUnits
                    + " units (logs="
                    + support.count(support.log)
                    + ", planks="
                    + support.count(support.planks)
                    + ", chests="
                    + support.count(support.chestItem)
                    + ", tables="
                    + support.count(support.table)
                    + ", sticks="
                    + support.count(support.stick)
                    + ", machine="
                    + support.count(machineOut)
                    + ")");
        } finally {
            support.close();
        }
    }

    private static boolean stillWorking(OrderQueueTestSupport support) {
        if (!OrderQueue.entries(support.world)
            .isEmpty()) {
            return true;
        }
        if (!ProcessingOrders.jobs(support.world)
            .isEmpty()) {
            return true;
        }
        for (TileEntityCalculationCrafter tile : support.crafters()) {
            if (tile.isBusy()) {
                return true;
            }
        }
        return false;
    }

    private static String describeWork(OrderQueueTestSupport support) {
        StringBuilder out = new StringBuilder(
            "queue=" + OrderQueue.entries(support.world)
                .size());
        for (OrderQueue.Entry entry : OrderQueue.entries(support.world)) {
            out.append(" [")
                .append(entry.id())
                .append(':')
                .append(entry.state())
                .append(entry.machine() ? ":machine" : ":table")
                .append(']');
        }
        out.append(" processing=")
            .append(
                ProcessingOrders.jobs(support.world)
                    .size());
        for (TileEntityCalculationCrafter tile : support.crafters()) {
            out.append(" crafter=")
                .append(tile.busySlots());
        }
        return out.toString();
    }

    private static void pauseSomeQueued(OrderQueueTestSupport support, NetworkView view, Random random, int seed) {
        List<OrderQueue.Entry> queued = OrderQueue.queued(support.world);
        if (queued.isEmpty()) {
            return;
        }
        OrderQueue.Entry entry = queued.get(random.nextInt(queued.size()));
        assertTrue(
            JobActions.act(
                support.world,
                view,
                entry.machine() ? JobSource.PROCESSING : JobSource.CRAFTER,
                entry.id(),
                JobDetailRequestMessage.OP_PAUSE),
            "seed " + seed + " pause " + entry.id());
    }

    private static void moveSomeQueued(OrderQueueTestSupport support, NetworkView view, Random random, int seed) {
        List<OrderQueue.Entry> queued = OrderQueue.queued(support.world);
        if (queued.size() < 2) {
            return;
        }
        int index = random.nextInt(queued.size());
        OrderQueue.Entry entry = queued.get(index);
        byte op = index == 0 ? JobDetailRequestMessage.OP_DOWN
            : (index == queued.size() - 1 ? JobDetailRequestMessage.OP_UP
                : (random.nextBoolean() ? JobDetailRequestMessage.OP_UP : JobDetailRequestMessage.OP_DOWN));
        assertTrue(
            JobActions
                .act(support.world, view, entry.machine() ? JobSource.PROCESSING : JobSource.CRAFTER, entry.id(), op),
            "seed " + seed + " move " + entry.id());
    }

    private static void cancelSomeJob(OrderQueueTestSupport support, NetworkView view, Random random, int seed) {
        List<JobView> jobs = new ArrayList<JobView>();
        for (JobView job : JobCatalog.list(support.world, view, false)) {
            if (job != null && job.id > 0L
                && job.source != null
                && job.source != JobSource.ACTIVITY
                && !"done".equals(job.state)
                && !"cancelled".equals(job.state)) {
                jobs.add(job);
            }
        }
        if (jobs.isEmpty()) {
            return;
        }
        JobView job = jobs.get(random.nextInt(jobs.size()));
        assertTrue(
            JobActions.act(support.world, view, job.source, job.id, JobDetailRequestMessage.OP_CANCEL),
            "seed " + seed + " cancel " + job.source + " " + job.id + " " + job.state);
    }

    private static void saveAndReload(OrderQueueTestSupport support) throws Exception {
        int entries = OrderQueue.entries(support.world)
            .size();
        OrderQueue.SavedData saved = (OrderQueue.SavedData) support.world.perWorldStorage
            .loadData(OrderQueue.SavedData.class, "scc_order_queue");
        if (saved != null) {
            NBTTagCompound tag = new NBTTagCompound();
            saved.writeToNBT(tag);
            OrderQueue.SavedData loaded = new OrderQueue.SavedData("scc_order_queue");
            loaded.readFromNBT(tag);
            support.world.perWorldStorage.setData("scc_order_queue", loaded);
        }
        for (int[] site : new ArrayList<int[]>(support.crafterSites)) {
            TileEntity tile = support.world.getTileEntity(site[0], 64, site[1]);
            if (!(tile instanceof TileEntityCalculationCrafter)) {
                continue;
            }
            Block block = support.world.getBlock(site[0], 64, site[1]);
            if (!(block instanceof BlockCalculationCrafter)) {
                continue;
            }
            NBTTagCompound tag = new NBTTagCompound();
            tile.writeToNBT(tag);
            TileEntityCalculationCrafter reloaded = new TileEntityCalculationCrafter();
            reloaded.readFromNBT(tag);
            support.world.put(site[0], 64, site[1], block, 0, reloaded);
        }
        support.invalidate();
        assertEquals(
            entries,
            OrderQueue.entries(support.world)
                .size(),
            "queue survives save/load");
    }

    private static void breakOneCrafterAndReplace(OrderQueueTestSupport support, Random random) throws Exception {
        List<int[]> sites = support.crafterSites;
        if (sites.isEmpty()) {
            return;
        }
        int[] site = sites.get(random.nextInt(sites.size()));
        Block block = support.world.getBlock(site[0], 64, site[1]);
        SccTier tier = block instanceof BlockCalculationCrafter ? ((BlockCalculationCrafter) block).tier()
            : SccTier.BASIC;
        support.breakCrafterAt(site[0], site[1]);
        support.tickWorld(5);
        support.placeCrafterAt(site[0], site[1], tier);
        support.invalidate();
    }

    private static void cancelAllAndMaybeOrderAgain(OrderQueueTestSupport support, NetworkView view, Random random,
        int seed, Item machineOut) throws Exception {
        JobActions.stopAll(support.world, view, support.player);
        assertTrue(
            OrderQueue.entries(support.world)
                .isEmpty(),
            "cancel all clears queue");
        for (TileEntityCalculationCrafter tile : support.crafters()) {
            assertTrue(!tile.isBusy(), "cancel all clears crafter jobs");
        }
        support.tickWorld(10);
        assertTrue(
            ProcessingOrders.jobs(support.world)
                .isEmpty(),
            "cancel all returns processing jobs");
        if (support.count(support.log) >= 1L) {
            Item item = random.nextBoolean() ? support.table : machineOut;
            int amount = item == machineOut ? 2 : 1;
            support.requestOrder(item, amount);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind(),
                "seed " + seed
                    + " order after cancel all: "
                    + support.lastResult()
                        .getReasonKey());
        }
    }

    private static void assertMachineEmpty(OrderQueueTestSupport support) {
        if (support.machineTile == null) {
            return;
        }
        for (ItemStack stack : support.machineTile.slots) {
            assertTrue(stack == null, "machine finished with leftover " + stack);
        }
    }

    private static long unitsInChest(OrderQueueTestSupport support, Item machineOut) {
        Map<Item, Long> units = new LinkedHashMap<Item, Long>();
        units.put(support.log, Long.valueOf(8L));
        units.put(support.planks, Long.valueOf(2L));
        units.put(support.chestItem, Long.valueOf(16L));
        units.put(support.table, Long.valueOf(8L));
        units.put(support.stick, Long.valueOf(1L));
        units.put(machineOut, Long.valueOf(4L));
        long total = 0L;
        for (int slot = 0; slot < support.chest.getSizeInventory(); slot++) {
            ItemStack stack = support.chest.getStackInSlot(slot);
            if (stack == null) {
                continue;
            }
            Long unit = units.get(stack.getItem());
            assertTrue(unit != null, "unexpected item in chest " + stack);
            total += unit.longValue() * stack.stackSize;
        }
        return total;
    }
}
