/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage/Calculator Monitor server interactions adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlock.java, StorageMonitorBlockEntity.java,
 * CalculatorMonitorBlock.java, MonitorSlotGesture.java and SccEvents.onLeftClickMonitor.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.ForgeFluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/** Server side actions of the Storage, Calculator and Crafting Monitor panels. */
public final class MonitorActions {

    private MonitorActions() {}

    private static final class FreshItemStore implements ItemStore {

        private final NetworkView view;

        FreshItemStore(NetworkView view) {
            this.view = view;
        }

        @Override
        public Map<ItemKey, Long> list() {
            return view.list();
        }

        @Override
        public long count(ItemKey key) {
            return view.count(key);
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            return view.insert(input, simulate);
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            return view.extractFresh(key, amount, simulate);
        }
    }

    private static ItemStore fresh(NetworkView view) {
        return view == null ? null : new FreshItemStore(view);
    }

    private static boolean ready(NetworkView view, EntityPlayer player, Object owner) {
        if (view == null) {
            return false;
        }
        view.keepFresh(owner == null ? player : owner);
        if (view.isDiscovering() && !view.readMissing()) {
            tell(player, "scc.craft.msg.network_reading");
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------
    // Storage Monitor
    // ---------------------------------------------------------------------------------------

    /** Handles a right-click on the monitor at the position; clicks on a wall act on its master. */
    public static boolean useStorage(World world, EntityPlayer player, int x, int y, int z, int side,
        MonitorKind kind) {
        if (world == null || player == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        MonitorCell clicked = MonitorAccess.cellAt(world, x, y, z, side, MonitorKind.STORAGE);
        if (clicked == null) {
            return false;
        }
        MonitorCell master = MonitorAccess.masterCell(world, x, y, z, side);
        if (master == null) {
            master = clicked;
        }
        StorageMonitorState state = MonitorAccess.storageState(world, master);
        if (state == null) {
            return false;
        }
        return useStorage(world, player, state, master.x(), master.y(), master.z(), master.side(), null);
    }

    /** Compatibility entry point for a known state (used by older callers/tests). */
    public static boolean useStorage(World world, EntityPlayer player, StorageMonitorState state, int x, int y, int z,
        Runnable changed) {
        return useStorage(world, player, state, x, y, z, -1, changed);
    }

    public static boolean useStorage(World world, EntityPlayer player, StorageMonitorState state, int x, int y, int z,
        int side, Runnable changed) {
        if (world == null || player == null || state == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view != null && !ready(view, player, state)) {
            return true;
        }
        ItemStore store = fresh(view);
        IInventory inventory = new PlayerMainInventory(player.inventory);
        int heldSlot = player.inventory.currentItem;
        ItemStack held = heldSlot >= 0 && heldSlot < inventory.getSizeInventory() ? inventory.getStackInSlot(heldSlot)
            : null;
        SccSecurity.Right right = SccSecurity.Right.TAKE;
        if (held != null && held.getItem() != null) {
            io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess.ItemFluid in = ForgeFluidContainerAccess.INSTANCE
                .fluidOf(held);
            if (in == null || in.getAmount() > 0L) {
                right = SccSecurity.Right.PUT;
            }
        }
        if (!SccSecurity.check(player, world, x, y, z, right)) {
            return false;
        }
        TerminalFluids fluids = view == null ? TerminalFluids.EMPTY : new NetworkFluids(view);
        MonitorClicks.Result outcome;
        if (held != null && held.getItem() != null) {
            MonitorClicks.Result fluid = MonitorFluidActions
                .useHeldContainer(ForgeFluidContainerAccess.INSTANCE, fluids, state, inventory, heldSlot);
            outcome = fluid != null ? fluid
                : MonitorClicks.withItem(store, state, inventory, heldSlot, player.isSneaking());
        } else if (player.isSneaking()) {
            outcome = MonitorClicks.emptyHand(store, state, inventory, true);
        } else if (state.fluidMode()) {
            outcome = MonitorFluidActions.fillBucketFromStorage(
                ForgeFluidContainerAccess.INSTANCE,
                fluids,
                store,
                state,
                inventory,
                new ItemStack(Items.bucket));
        } else {
            outcome = MonitorClicks.emptyHand(store, state, inventory, false);
        }
        applyResult(world, player, outcome, state, x, y, z, side, changed);
        return true;
    }

    private static void applyResult(World world, EntityPlayer player, MonitorClicks.Result outcome,
        StorageMonitorState state, int x, int y, int z, int side, Runnable changed) {
        if (outcome == null) {
            return;
        }
        if (outcome.getOverflow() != null && outcome.getOverflow()
            .getItem() != null && outcome.getOverflow().stackSize > 0) {
            PlayerItems.give(player, outcome.getOverflow());
        }
        if (outcome.isChanged()) {
            PlayerItems.changed(player);
            updateHeld(player);
        }
        if (outcome.getMessageKey() != null) {
            tell(player, outcome.getMessageKey(), outcome.getMessageArgs());
        }
        if (player instanceof EntityPlayerMP) {
            if (outcome.getSound() == MonitorClicks.Sound.STORED) {
                TerminalSounds.itemStored((EntityPlayerMP) player);
            } else if (outcome.getSound() == MonitorClicks.Sound.TAKEN) {
                TerminalSounds.itemTaken((EntityPlayerMP) player);
            }
        }
        MonitorSync.note(state);
        MonitorSync.flush(world, x, y, z, side, MonitorKind.STORAGE, state.displayTag(), state.syncTracker());
        if (outcome.isChanged()) {
            mark(changed);
        }
    }

    /** Left click (not sneaking): take a stack or fill a bucket; the caller cancels the block hit. */
    public static boolean leftClickStorage(World world, EntityPlayer player, int x, int y, int z, int side) {
        if (world == null || player == null || world.isRemote) {
            return false;
        }
        MonitorCell master = MonitorAccess.masterCell(world, x, y, z, side);
        if (master == null) {
            master = MonitorAccess.cellAt(world, x, y, z, side, MonitorKind.STORAGE);
        }
        if (master == null) {
            return false;
        }
        StorageMonitorState state = MonitorAccess.storageState(world, master);
        if (state == null || !state.hasWatch()) {
            return false;
        }
        if (!SccSecurity.check(player, world, master.x(), master.y(), master.z(), SccSecurity.Right.TAKE)) {
            return false;
        }
        NetworkView view = NetworkCache.view(world, master.x(), master.y(), master.z());
        if (view != null && !ready(view, player, state)) {
            return true;
        }
        ItemStore store = fresh(view);
        IInventory inventory = new PlayerMainInventory(player.inventory);
        TerminalFluids fluids = view == null ? TerminalFluids.EMPTY : new NetworkFluids(view);
        MonitorClicks.Result outcome = state.fluidMode() ? MonitorFluidActions.fillBucketFromStorage(
            ForgeFluidContainerAccess.INSTANCE,
            fluids,
            store,
            state,
            inventory,
            new ItemStack(Items.bucket)) : MonitorClicks.leftClick(store, state, inventory);
        applyResult(world, player, outcome, state, master.x(), master.y(), master.z(), master.side(), null);
        return true;
    }

    public static boolean leftClickStorage(World world, EntityPlayer player, int x, int y, int z) {
        return leftClickStorage(world, player, x, y, z, -1);
    }

    // ---------------------------------------------------------------------------------------
    // Calculator Monitor
    // ---------------------------------------------------------------------------------------

    public static boolean useCalculator(World world, EntityPlayer player, int x, int y, int z, int side) {
        if (world == null || player == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        MonitorCell clicked = MonitorAccess.cellAt(world, x, y, z, side, MonitorKind.CALCULATOR);
        if (clicked == null) {
            return false;
        }
        MonitorCell master = MonitorAccess.masterCell(world, x, y, z, side);
        if (master == null) {
            master = clicked;
        }
        CalculatorMonitorState state = MonitorAccess.calculatorState(world, master);
        if (state == null) {
            return false;
        }
        if (!SccSecurity.check(player, world, master.x(), master.y(), master.z(), SccSecurity.Right.TAKE)) {
            return false;
        }
        if (player.isSneaking()) {
            MonitorSlotGesture.cycle(state, world, master.x(), master.y(), master.z(), player);
            MonitorAccess.markDirty(world, master);
            MonitorSync.note(state);
            MonitorSync.flush(
                world,
                master.x(),
                master.y(),
                master.z(),
                master.side(),
                MonitorKind.CALCULATOR,
                state.displayTag(),
                state.syncTracker());
            return true;
        }
        int guiId = side >= 0 ? TerminalGuiHandler.GUI_CALCULATOR_MONITOR_BASE + side
            : TerminalGuiHandler.GUI_CALCULATOR_MONITOR;
        player.openGui(TerminalMod.instance, guiId, world, x, y, z);
        return true;
    }

    /** Network report requested by the Calculator Monitor window button. */
    public static boolean reportCalculator(World world, EntityPlayer player, int x, int y, int z, int side) {
        if (world == null || player == null || world.isRemote) {
            return false;
        }
        MonitorCell master = MonitorAccess.masterCell(world, x, y, z, side);
        if (master == null) {
            return false;
        }
        CalculatorMonitorState state = MonitorAccess.calculatorState(world, master);
        if (state == null) {
            return false;
        }
        if (!SccSecurity.check(player, world, master.x(), master.y(), master.z(), SccSecurity.Right.TAKE)) {
            return false;
        }
        NetworkView view = NetworkCache.view(world, master.x(), master.y(), master.z());
        int nodes = view == null ? 0 : view.nodeCount();
        int connectors = view == null ? 0
            : view.storages()
                .size();
        int asleep = view == null ? 0
            : view.asleep()
                .size();
        java.util.List<CalculatorMonitorReport.Entry> entries = CalculatorMonitorReport.parse(state.report());
        tell(
            player,
            "scc.msg.monitor.calculator_report",
            Integer.valueOf(nodes),
            Integer.valueOf(connectors),
            Integer.valueOf(entries.size()),
            Integer.valueOf(asleep));
        for (CalculatorMonitorReport.Entry entry : entries) {
            tell(
                player,
                "scc.msg.monitor.calculator_entry",
                entry.machine()
                    .isEmpty() ? entry.block() : entry.machine(),
                entry.where(),
                entry.status(),
                Integer.valueOf(entry.load()),
                entry.tier());
        }
        return true;
    }

    /** Crafting Monitor report: live network stock plus the running crafter jobs. */
    public static boolean report(World world, EntityPlayer player, int x, int y, int z) {
        if (world == null || player == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.TAKE)) {
            return false;
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view == null) {
            tell(player, "scc.msg.monitor.no_network");
            return true;
        }
        if (!ready(view, player, player)) {
            return true;
        }
        player.addChatMessage(new net.minecraft.util.ChatComponentTranslation("scc.gui.craftmon.title"));
        long kinds = 0L;
        long total = 0L;
        Map<ItemKey, Long> list = view.list();
        for (Long amount : list.values()) {
            if (amount != null && amount.longValue() > 0L) {
                kinds++;
                total += amount.longValue();
            }
        }
        tell(
            player,
            "scc.msg.monitor.report",
            Long.valueOf(kinds),
            Long.valueOf(total),
            Integer.valueOf(
                view.storages()
                    .size()));
        java.util.List<CrafterJobView> jobs = CrafterNetwork.runningJobs(world, view);
        if (world.blockExists(x, y, z)) {
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityMonitor) {
                ((TileEntityMonitor) tile).setJobLines(MonitorLines.lines(jobs, MonitorLines.MAX_LINES));
            }
        }
        if (jobs.isEmpty()) {
            tell(player, "scc.craftmon.none");
        } else {
            for (CrafterJobView job : jobs) {
                String name = job.result() == null ? "?"
                    : job.result()
                        .getDisplayName();
                player.addChatMessage(
                    new ChatComponentTranslation(
                        "scc.craftmon.line",
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                            Integer.valueOf(job.amount()),
                            name,
                            Integer.valueOf(job.step()),
                            Integer.valueOf(job.stepCount()),
                            new ChatComponentTranslation("scc.job.status." + job.statusKeySuffix()))));
            }
        }
        return true;
    }

    private static void mark(Runnable changed) {
        if (changed != null) {
            changed.run();
        }
    }

    private static void updateHeld(EntityPlayer player) {
        if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
            ((EntityPlayerMP) player).updateHeldItem();
        }
    }

    private static void tell(EntityPlayer player, String key, Object... args) {
        if (key == null) {
            return;
        }
        player.addChatMessage(
            new ChatComponentTranslation(key, io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(args)));
    }
}
