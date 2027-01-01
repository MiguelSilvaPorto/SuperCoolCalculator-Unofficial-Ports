package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.ForgeDirection;

import com.mojang.authlib.GameProfile;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridNotification;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CraftingItemList;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingProviderHelper;
import appeng.api.networking.events.MENetworkCraftingPatternChange;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.api.util.DimensionalCoord;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.order.NetworkBuilder;
import io.github.miguelsilvaporto.sccport.order.OrderReservations;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.Ae2Compat;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * The Network Antenna of a game with AE2. Next to an ME network it tells AE2 what SCC can build and AE2 cannot, builds
 * it when an AE2 job waits for it, and hands it over. It takes no channel and carries none.
 */
public final class Ae2AntennaTile extends TileEntityNetworkAntenna
    implements IActionHost, ICraftingProvider, IGridBlock {

    /** The most kinds told to AE2, as in the original. */
    private static final int MAX_OFFERS = 8000;
    private static final int SERVICE_TICKS = 20;
    /** The list is made anew at most once a minute. */
    private static final int ASK_TICKS = 1200;
    /** An answer that takes longer than this got lost. */
    private static final int ANSWER_TICKS = 2400;
    private static final int RETRY_TICKS = 200;
    private static final int NO_PLAN_TICKS = 1200;
    private static final int ORDERS_PER_ROUND = 4;
    private static final int STACKS_PER_ROUND = 64;

    private IGridNode node;
    private boolean joined;
    private int timer;
    private Set<ItemKey> offer = Collections.emptySet();
    private Set<ItemKey> told = Collections.emptySet();
    /** What AE2 waits for by our word; kept also when it leaves the offer, and over a restart. */
    private final Set<ItemKey> serving = new LinkedHashSet<ItemKey>();
    private final Map<ItemKey, Long> holdUntil = new HashMap<ItemKey, Long>();
    private long askedAt = Long.MIN_VALUE;
    private boolean asking;

    @Override
    public boolean canUpdate() {
        return true;
    }

    private IGridNode node() {
        if (node == null && worldObj != null && !worldObj.isRemote && !isInvalid()) {
            node = AEApi.instance()
                .createGridNode(this);
            if (placer() != null && !placerName().isEmpty()) {
                node.setPlayerID(
                    AEApi.instance()
                        .registries()
                        .players()
                        .getID(new GameProfile(placer(), placerName())));
            }
        }
        return node;
    }

    private void leave() {
        joined = false;
        IGridNode old = node;
        node = null;
        if (old != null) {
            old.destroy();
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        leave();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        leave();
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        try {
            if (!joined) {
                joined = true;
                node().updateState();
            }
            NetworkBuilder.tick();
            if (++timer % SERVICE_TICKS == 0) {
                service();
            }
        } catch (RuntimeException e) {
            SccLog.warning(SccLog.Part.COMPAT, "The Network Antenna could not serve the ME network", e);
        } catch (LinkageError e) {
            SccLog.warning(SccLog.Part.COMPAT, "The Network Antenna could not serve the ME network", e);
        }
    }

    private void service() {
        IGridNode mine = node();
        if (mine == null || !mine.isActive()
            || mine.getConnections()
                .isEmpty()) {
            return;
        }
        NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        if (view == null || !ControllerConfig.get()
            .ae2Provider() || !SccSecurity.mayId(placer(), view, SccSecurity.Right.ORDER)) {
            tell(Collections.<ItemKey>emptySet());
            return;
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return;
        }
        long now = worldObj.getTotalWorldTime();
        IGrid grid = mine.getGrid();
        ICraftingGrid crafting = grid.getCache(ICraftingGrid.class);
        askForOffer(view, now, crafting);
        serve(view, now, grid, waiting(crafting));
    }

    private void askForOffer(NetworkView view, long now, ICraftingGrid crafting) {
        if (asking && now - askedAt <= ANSWER_TICKS && now >= askedAt) {
            return;
        }
        if (askedAt != Long.MIN_VALUE && now >= askedAt && now - askedAt < ASK_TICKS) {
            return;
        }
        asking = NetworkBuilder.whatCanBeBuilt(worldObj, view, new NetworkBuilder.Found() {

            @Override
            public void found(Set<ItemKey> items) {
                asking = false;
                if (items != null && !isInvalid() && node != null) {
                    offer = items;
                    tell(withoutPattern());
                }
            }
        });
        if (asking) {
            askedAt = now;
        }
    }

    private static IAEItemStack stack(ItemKey key, long amount) {
        IAEItemStack stack = AEApi.instance()
            .storage()
            .createItemStack(key.toStack(1));
        if (stack != null) {
            stack.setStackSize(amount);
        }
        return stack;
    }

    /** What AE2 has a pattern for stays AE2's own work. */
    private Set<ItemKey> withoutPattern() {
        ICraftingGrid crafting = node.getGrid()
            .getCache(ICraftingGrid.class);
        Set<ItemKey> left = new LinkedHashSet<ItemKey>();
        for (ItemKey key : offer) {
            if (left.size() >= MAX_OFFERS) {
                break;
            }
            if (!hasPattern(crafting, key)) {
                left.add(key);
            }
        }
        return left;
    }

    private boolean hasPattern(ICraftingGrid crafting, ItemKey key) {
        IAEItemStack what = stack(key, 1L);
        return what == null || !crafting.getCraftingFor(what, null, 0, worldObj)
            .isEmpty();
    }

    private void tell(Set<ItemKey> items) {
        if (items.equals(told)) {
            return;
        }
        told = items;
        node.getGrid()
            .postEvent(new MENetworkCraftingPatternChange(this, node));
        SccLog.note(SccLog.Part.COMPAT, "SCC offers " + items.size() + " kinds of items to an ME network");
    }

    @Override
    public void provideCrafting(ICraftingProviderHelper helper) {
        for (ItemKey key : told) {
            IAEItemStack what = stack(key, 1L);
            if (what != null) {
                helper.setEmitable(what);
            }
        }
    }

    /** What the crafting CPUs of the ME network wait for. */
    private static Map<ItemKey, Long> waiting(ICraftingGrid crafting) {
        Map<ItemKey, Long> amounts = new LinkedHashMap<ItemKey, Long>();
        for (ICraftingCPU cpu : crafting.getCpus()) {
            if (!cpu.isBusy() || !(cpu instanceof CraftingCPUCluster)) {
                continue;
            }
            IItemList<IAEItemStack> list = AEApi.instance()
                .storage()
                .createItemList();
            ((CraftingCPUCluster) cpu).getListOfItem(list, CraftingItemList.ACTIVE);
            for (IAEItemStack stack : list) {
                ItemKey key = stack.getStackSize() <= 0L ? null : ItemKey.of(stack.getItemStack());
                if (key != null) {
                    Long before = amounts.get(key);
                    amounts.put(key, Long.valueOf((before == null ? 0L : before.longValue()) + stack.getStackSize()));
                }
            }
        }
        return amounts;
    }

    private void serve(NetworkView view, long now, IGrid grid, Map<ItemKey, Long> waiting) {
        boolean changed = serving.retainAll(waiting.keySet());
        for (Iterator<Long> it = holdUntil.values()
            .iterator(); it.hasNext();) {
            long until = it.next()
                .longValue();
            if (until <= now || until - now > NO_PLAN_TICKS) {
                it.remove();
            }
        }
        for (ItemKey key : waiting.keySet()) {
            if (told.contains(key)) {
                changed |= serving.add(key);
            }
        }
        if (changed) {
            markDirty();
        }
        if (serving.isEmpty()) {
            return;
        }
        Map<ItemKey, Long> free = OrderReservations.stockForPlanning(worldObj, view, view.list());
        Map<ItemKey, Long> onOrder = ProcessingOrders.activeTargets(worldObj, WorldOrderHost.networkKeyOf(view));
        int orders = 0;
        for (ItemKey key : serving) {
            if (!leads(grid, key)) {
                continue;
            }
            long open = waiting.get(key)
                .longValue();
            Long have = free.get(key);
            open -= deliver(view, grid, key, Math.min(open, have == null ? 0L : have.longValue()));
            Long coming = onOrder.get(key);
            open -= coming == null ? 0L : coming.longValue();
            if (open <= 0L || holdUntil.containsKey(key) || orders >= ORDERS_PER_ROUND) {
                continue;
            }
            holdUntil.put(key, Long.valueOf(now + RETRY_TICKS));
            if (order(view, key, (int) Math.min(NetworkBuilder.MAX_ORDER, open))) {
                orders++;
            }
        }
    }

    private boolean order(NetworkView view, final ItemKey key, final int amount) {
        return NetworkBuilder
            .build(worldObj, view, xCoord, yCoord, zCoord, key, amount, "ae2", new NetworkBuilder.Built() {

                @Override
                public void built(boolean started) {
                    if (!started && worldObj != null) {
                        holdUntil.put(key, Long.valueOf(worldObj.getTotalWorldTime() + NO_PLAN_TICKS));
                    }
                }
            });
    }

    /** Hands items to the waiting job. What already lies in the ME network is not taken out for it. */
    private long deliver(NetworkView view, IGrid grid, ItemKey key, long amount) {
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        IMEMonitor<IAEItemStack> items = storage.getItemInventory();
        MachineSource source = new MachineSource(this);
        long done = 0L;
        int size = Math.max(
            1,
            key.toStack(1)
                .getMaxStackSize());
        for (int i = 0; i < STACKS_PER_ROUND && done < amount; i++) {
            int step = (int) Math.min(size, amount - done);
            ItemStack there = Ae2Compat.takeOutsideMe(view, key, step, true);
            if (there == null || there.stackSize <= 0) {
                break;
            }
            IAEItemStack refused = items.injectItems(stack(key, there.stackSize), Actionable.SIMULATE, source);
            int fits = there.stackSize - (refused == null ? 0 : (int) refused.getStackSize());
            ItemStack taken = fits <= 0 ? null : Ae2Compat.takeOutsideMe(view, key, fits, false);
            if (taken == null || taken.stackSize <= 0) {
                break;
            }
            IAEItemStack left = items.injectItems(
                AEApi.instance()
                    .storage()
                    .createItemStack(taken),
                Actionable.MODULATE,
                source);
            int back = left == null ? 0 : (int) left.getStackSize();
            done += taken.stackSize - back;
            if (back > 0) {
                giveBack(view, taken, back);
                break;
            }
        }
        return done;
    }

    private void giveBack(NetworkView view, ItemStack kind, int amount) {
        ItemStack rest = kind.copy();
        rest.stackSize = amount;
        rest = view.insert(rest, false);
        if (rest != null && rest.stackSize > 0) {
            worldObj.spawnEntityInWorld(
                new net.minecraft.entity.item.EntityItem(worldObj, xCoord + 0.5D, yCoord + 1.2D, zCoord + 0.5D, rest));
        }
    }

    /** With several antennas on one ME network only the first one works on an item. */
    private boolean leads(IGrid grid, ItemKey key) {
        for (IGridNode other : grid.getMachines(Ae2AntennaTile.class)) {
            Ae2AntennaTile antenna = (Ae2AntennaTile) other.getMachine();
            if (antenna != this && antenna.serving.contains(key) && antenna.before(this)) {
                return false;
            }
        }
        return true;
    }

    private boolean before(Ae2AntennaTile other) {
        int mine = worldObj == null ? 0 : worldObj.provider.dimensionId;
        int theirs = other.worldObj == null ? 0 : other.worldObj.provider.dimensionId;
        if (mine != theirs) {
            return mine < theirs;
        }
        return yCoord != other.yCoord ? yCoord < other.yCoord
            : xCoord != other.xCoord ? xCoord < other.xCoord : zCoord < other.zCoord;
    }

    /** For tests and the network check: what AE2 was told. */
    public Set<ItemKey> offered() {
        return new HashSet<ItemKey>(told);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagList list = new NBTTagList();
        for (ItemKey key : serving) {
            list.appendTag(
                key.toStack(1)
                    .writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("ae2Serving", list);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        serving.clear();
        NBTTagList list = tag.getTagList("ae2Serving", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(list.getCompoundTagAt(i));
            if (stack != null && stack.getItem() != null) {
                serving.add(ItemKey.of(stack));
            }
        }
    }

    @Override
    public IGridNode getGridNode(ForgeDirection side) {
        return node();
    }

    @Override
    public IGridNode getActionableNode() {
        return node();
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection side) {
        return AECableType.COVERED;
    }

    @Override
    public void securityBreak() {
        worldObj.func_147480_a(xCoord, yCoord, zCoord, true);
    }

    @Override
    public boolean pushPattern(ICraftingPatternDetails pattern, InventoryCrafting table) {
        return false;
    }

    @Override
    public boolean isBusy() {
        return false;
    }

    @Override
    public double getIdlePowerUsage() {
        return 0.0D;
    }

    @Override
    public EnumSet<GridFlags> getFlags() {
        return EnumSet.of(GridFlags.CANNOT_CARRY);
    }

    @Override
    public boolean isWorldAccessible() {
        return true;
    }

    @Override
    public DimensionalCoord getLocation() {
        return new DimensionalCoord(this);
    }

    @Override
    public AEColor getGridColor() {
        return AEColor.Transparent;
    }

    @Override
    public void onGridNotification(GridNotification notification) {}

    @Override
    public void setNetworkStatus(IGrid grid, int channelsInUse) {}

    @Override
    public EnumSet<ForgeDirection> getConnectableSides() {
        return EnumSet.complementOf(EnumSet.of(ForgeDirection.UNKNOWN));
    }

    @Override
    public IGridHost getMachine() {
        return this;
    }

    @Override
    public void gridChanged() {}

    @Override
    public ItemStack getMachineRepresentation() {
        return new ItemStack(TerminalMod.networkAntenna);
    }
}
