package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.order.OrderServer;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidCodec;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidListMessage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidListTracker;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Container of the storage terminal; owns the server side list snapshot and polling. */
public class ContainerTerminal extends Container {

    public static final int GRID_COLUMNS = TerminalLayout.DEFAULT_COLUMNS;
    public static final int GRID_ROWS = TerminalLayout.DEFAULT_ROWS;
    public static final int VISIBLE_SLOTS = GRID_COLUMNS * GRID_ROWS;
    public static final int WINDOW_WIDTH = TerminalLayout.windowWidth(GRID_COLUMNS);
    public static final int WINDOW_HEIGHT = TerminalLayout.windowHeight(GRID_ROWS);
    public static final int GRID_Y = TerminalLayout.GRID_Y;
    public static final int PLAYER_MAIN_Y = TerminalLayout.playerMainY(GRID_ROWS);
    public static final int PLAYER_HOTBAR_Y = TerminalLayout.playerHotbarY(GRID_ROWS);
    public static final int SLOT_X = TerminalLayout.GRID_X;
    public static final int SLOT_STEP = TerminalLayout.CELL;

    /** At most two network checks per second while the screen is open. */
    public static final long POLL_INTERVAL_TICKS = 10L;

    /** Shortest time between two full lists a client asks for. */
    public static final long FULL_LIST_INTERVAL_TICKS = 20L;

    private long nextFullListTime;
    private boolean fullListWanted;
    private boolean listCheckWanted;
    private final RequestLimit requests = new RequestLimit();

    protected final EntityPlayer player;
    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final boolean serverSide;
    private final PlayerMainInventory playerMain;
    private final TerminalDeltaTracker tracker = new TerminalDeltaTracker();
    private final Set<ItemKey> unencodable = new HashSet<ItemKey>();

    private final TerminalFluidListTracker fluidTracker = new TerminalFluidListTracker();
    private final Set<TerminalFluidKey> unencodableFluids = new HashSet<TerminalFluidKey>();
    private boolean fluidListFailureLogged;
    private static final AtomicInteger FLUID_SEQUENCE = new AtomicInteger();

    private boolean lastHasNetwork;
    private boolean lastLimitReached;
    private boolean initialized;
    private long lastPollWorldTime;
    private int columns = TerminalLayout.DEFAULT_COLUMNS;
    private int rows = TerminalLayout.DEFAULT_ROWS;
    private boolean layoutSent;

    public ContainerTerminal(EntityPlayer player, World world, int x, int y, int z, boolean serverSide) {
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        this.player = player;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.serverSide = serverSide;
        this.playerMain = new PlayerMainInventory(player.inventory);
        if (serverSide) {
            int[] saved = readLayout(player);
            this.columns = TerminalLayout.clampColumns(saved[0]);
            this.rows = TerminalLayout.clampRows(saved[1]);
            if (player instanceof EntityPlayerMP) {
                OrderServer.playerOpenedTerminal((EntityPlayerMP) player, world, x, y, z);
            }
        }
        addPlayerSlots(player.inventory);
    }

    public ContainerTerminal(EntityPlayer player, int x, int y, int z) {
        this(player, null, x, y, z, false);
    }

    /** Server side initial layout of this terminal; the crafting terminal overrides its default. */
    protected int[] readLayout(EntityPlayer player) {
        return TerminalPlayerData.readLayout(layoutTag(player));
    }

    /** Stores the layout of this terminal for the player. */
    protected void writeLayout(EntityPlayer player) {
        TerminalPlayerData.writeLayout(layoutTag(player), columns, rows);
    }

    protected NBTTagCompound layoutTag(EntityPlayer player) {
        return playerData(player);
    }

    protected int windowHeightFor(int rowCount) {
        return TerminalLayout.windowHeight(rowCount);
    }

    protected int playerMainYFor(int rowCount) {
        return TerminalLayout.playerMainY(rowCount);
    }

    protected int playerHotbarYFor(int rowCount) {
        return TerminalLayout.playerHotbarY(rowCount);
    }

    private void addPlayerSlots(InventoryPlayer inventory) {
        int slotX = TerminalLayout.inventoryX(columns);
        int mainY = playerMainYFor(rows);
        int hotbarY = playerHotbarYFor(rows);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(
                    new Slot(inventory, col + row * 9 + 9, slotX + col * SLOT_STEP, mainY + row * SLOT_STEP));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(inventory, col, slotX + col * SLOT_STEP, hotbarY));
        }
    }

    private void layoutPlayerSlots() {
        int slotX = TerminalLayout.inventoryX(columns);
        int mainY = playerMainYFor(rows);
        int hotbarY = playerHotbarYFor(rows);
        for (int i = 0; i < inventorySlots.size(); i++) {
            Slot slot = inventorySlots.get(i);
            if (i < 27) {
                slot.xDisplayPosition = slotX + (i % 9) * SLOT_STEP;
                slot.yDisplayPosition = mainY + (i / 9) * SLOT_STEP;
            } else if (i < 36) {
                slot.xDisplayPosition = slotX + (i - 27) * SLOT_STEP;
                slot.yDisplayPosition = hotbarY;
            }
        }
    }

    public int getColumns() {
        return columns;
    }

    public int getRows() {
        return rows;
    }

    public int getWindowWidth() {
        return TerminalLayout.windowWidth(columns);
    }

    public int getWindowHeight() {
        return windowHeightFor(rows);
    }

    public int getInventoryX() {
        return TerminalLayout.inventoryX(columns);
    }

    public int getPlayerMainY() {
        return playerMainYFor(rows);
    }

    public int getPlayerHotbarY() {
        return playerHotbarYFor(rows);
    }

    protected EntityPlayer terminalPlayer() {
        return player;
    }

    protected World terminalWorld() {
        return world;
    }

    protected void markTerminalDirty() {
        // hook for subclasses that keep a block entity or item state
    }

    /** Changes the client container's slot positions and window size. */
    public void applyLayout(int columns, int rows) {
        this.columns = TerminalLayout.clampColumns(columns);
        this.rows = TerminalLayout.clampRows(rows);
        layoutPlayerSlots();
    }

    /** Server side layout change requested by the client: clamps, persists and echoes back. */
    public void applyLayoutFromClient(int requestedColumns, int requestedRows) {
        applyLayout(requestedColumns, requestedRows);
        if (serverSide && player != null) {
            writeLayout(player);
            sendLayoutSync();
        }
    }

    public void sendLayoutSync() {
        if (!serverSide || !(player instanceof EntityPlayerMP)) {
            return;
        }
        layoutSent = true;
        SccPort.network.sendTo(new TerminalLayoutSyncMessage(x, y, z, columns, rows), (EntityPlayerMP) player);
    }

    private static NBTTagCompound playerData(EntityPlayer player) {
        if (player == null) {
            return null;
        }
        try {
            return player.getEntityData();
        } catch (Throwable ignored) {
            // A fake player without persistent data still gets the layout for this session.
            return null;
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        if (!serverSide) {
            return true;
        }
        if (p != player || world == null || p.worldObj != world) {
            return false;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityStorageTerminal)) {
            return false;
        }
        return p.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack slotClick(int slotId, int clickedButton, int mode, EntityPlayer p) {
        if (serverSide) {
            if (p != player || !canInteractWith(p)) {
                return null;
            }
            if (mode < 0 || mode > 6) {
                return null;
            }
            if (slotId < -999 || slotId >= inventorySlots.size()) {
                return null;
            }
            if (slotId < 0 && slotId != -999 && slotId != -1) {
                return null;
            }
            if (mode == 2 && (slotId < 0 || clickedButton < 0 || clickedButton > 8)) {
                return null;
            }
            if (mode == 5) {
                if (slotId != -999 && slotId < 0) {
                    return null;
                }
                if (slotId == -999 && (clickedButton & 3) == 1) {
                    return null;
                }
            }
        }
        return super.slotClick(slotId, clickedButton, mode, p);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        // Shift-clicks on the terminal screen use TerminalClickMessage. Vanilla transfer packets do nothing.
        return null;
    }

    @Override
    public void onContainerClosed(EntityPlayer p) {
        super.onContainerClosed(p);
        if (serverSide && p instanceof EntityPlayerMP && world != null) {
            OrderServer.playerClosedTerminal((EntityPlayerMP) p, world, x, y, z);
        }
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (!serverSide || world == null || world.isRemote) {
            return;
        }
        if (!layoutSent || world.getTotalWorldTime() % 100L == 0L) {
            sendLayoutSync();
        }
        long now = world.getTotalWorldTime();
        if (!initialized) {
            initialized = true;
            lastPollWorldTime = now;
            syncFrom(NetworkCache.view(world, x, y, z), true);
        } else if (fullListWanted && now >= nextFullListTime) {
            sendFullList();
        } else if (listCheckWanted || now - lastPollWorldTime >= POLL_INTERVAL_TICKS) {
            lastPollWorldTime = now;
            syncFrom(NetworkCache.view(world, x, y, z), false);
        }
    }

    /** Called by the click handler after it already searched the network and applied a click. */
    public void onNetworkChanged(NetworkView network) {
        if (!serverSide || world == null) {
            return;
        }
        initialized = true;
        lastPollWorldTime = world.getTotalWorldTime();
        syncFrom(network, false);
    }

    /** A click changed the network; the list goes out with the next tick, once for all clicks. */
    public void networkTouched() {
        listCheckWanted = true;
    }

    /**
     * Counts a request of this player's window. Beyond the limit the request is dropped: a held key,
     * an automatic clicker or a changed client can neither fill the tick nor a queue.
     */
    public boolean allowRequest() {
        return world != null && requests.allow(world.getTotalWorldTime());
    }

    /** Forces a compressed full list, e.g. because the client noticed a gap. */
    public void sendFullList() {
        if (!serverSide || world == null || world.isRemote) {
            return;
        }
        long now = world.getTotalWorldTime();
        if (now < nextFullListTime) {
            // A client may ask as often as it likes; the full list goes out at most once a second.
            fullListWanted = true;
            return;
        }
        nextFullListTime = now + FULL_LIST_INTERVAL_TICKS;
        fullListWanted = false;
        initialized = true;
        lastPollWorldTime = now;
        syncFrom(NetworkCache.view(world, x, y, z), true);
    }

    /** Sends the fluid list only when the network's fluid snapshot changed. */
    private void syncFluidList(TerminalFluids fluids) {
        if (!serverSide || world == null || world.isRemote || !(player instanceof EntityPlayerMP)) {
            return;
        }
        Map<TerminalFluidKey, Long> current;
        try {
            current = fluids.list();
        } catch (RuntimeException e) {
            logFluidListFailure(e);
            return;
        } catch (LinkageError e) {
            logFluidListFailure(e);
            return;
        }
        if (current == null) {
            current = Collections.emptyMap();
        }
        if (!unencodableFluids.isEmpty()) {
            current = new LinkedHashMap<TerminalFluidKey, Long>(current);
            for (TerminalFluidKey bad : unencodableFluids) {
                current.remove(bad);
            }
        }
        TerminalFluidListTracker.Update update = fluidTracker.next(current);
        if (update.getKind() == TerminalFluidListTracker.Kind.NONE) {
            return;
        }
        TerminalFluidCodec.EncodeResult encoded = TerminalFluidCodec
            .encodeResult(update.getEntries(), TerminalFluidCodec.REGISTRY, TerminalFluidListMessage.MAX_DATA_BYTES);
        if (!encoded.getFailures()
            .isEmpty()) {
            List<TerminalFluidKey> failed = new ArrayList<TerminalFluidKey>();
            for (TerminalFluidCodec.FailedEntry failure : encoded.getFailures()) {
                TerminalFluidKey key = failure.getKey();
                if (key != null) {
                    unencodableFluids.add(key);
                    failed.add(key);
                    SccPort.LOG.warn(
                        "Leaving out terminal fluid that cannot be encoded: {} ({})",
                        key,
                        failure.getError()
                            .toString());
                }
            }
            fluidTracker.exclude(failed);
        }
        if (encoded.getData().length > TerminalFluidListMessage.MAX_DATA_BYTES) {
            return;
        }
        SccPort.network.sendTo(
            new TerminalFluidListMessage(
                x,
                y,
                z,
                FLUID_SEQUENCE.incrementAndGet(),
                update.isLimitReached() || encoded.isLimitReached(),
                encoded.getData()),
            (EntityPlayerMP) player);
    }

    private void logFluidListFailure(Throwable error) {
        if (fluidListFailureLogged) {
            return;
        }
        fluidListFailureLogged = true;
        SccPort.LOG.warn("Could not read terminal fluids", error);
    }

    private void syncFrom(NetworkView network, boolean forceFull) {
        listCheckWanted = false;
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        syncFluidList(new NetworkFluids(network));
        Map<ItemKey, Long> current = network.list();
        OrderServer.terminalPolled((EntityPlayerMP) player, world, x, y, z, network, current);
        if (!unencodable.isEmpty()) {
            // The shared snapshot is unmodifiable; filter a copy only when something cannot be encoded.
            current = new LinkedHashMap<ItemKey, Long>(current);
            for (ItemKey key : unencodable) {
                current.remove(key);
            }
        }
        boolean hasNetwork = !network.storages()
            .isEmpty();
        boolean limitReached = network.truncated();
        boolean flagsChanged = hasNetwork != lastHasNetwork || limitReached != lastLimitReached;
        if (tracker.isStarted() && !forceFull && !flagsChanged && tracker.matches(current)) {
            return;
        }
        TerminalDeltaTracker.Update update = tracker.next(current, forceFull || flagsChanged);
        if (update.getKind() == TerminalDeltaTracker.Kind.NONE) {
            lastHasNetwork = hasNetwork;
            lastLimitReached = limitReached;
            return;
        }
        if (update.getKind() == TerminalDeltaTracker.Kind.FULL) {
            Map<ItemKey, Long> full = update.getEntries();
            sendFull(update.getVersion(), full, hasNetwork, limitReached);
            return;
        }
        Map<ItemKey, Long> changes = update.getEntries();
        if (changes.size() > Math.max(
            64,
            tracker.snapshot()
                .size() / 2)) {
            sendFull(update.getVersion(), tracker.snapshot(), hasNetwork, limitReached);
            return;
        }
        TerminalItemCodec.EncodeResult encoded = TerminalItemCodec
            .encodeResult(changes, TerminalItemCodec.REGISTRY, true, unencodable);
        logEncodingFailures(encoded);
        excludeFailed(encoded);
        lastHasNetwork = hasNetwork;
        lastLimitReached = limitReached;
        if (encoded.getData().length > TerminalDeltaMessage.MAX_DATA_BYTES) {
            sendFull(update.getVersion(), tracker.snapshot(), hasNetwork, limitReached);
            return;
        }
        SccPort.network.sendTo(
            new TerminalDeltaMessage(
                x,
                y,
                z,
                update.getBaseVersion(),
                update.getVersion(),
                hasNetwork,
                limitReached,
                encoded.getData()),
            (EntityPlayerMP) player);
    }

    private void sendFull(int version, Map<ItemKey, Long> items, boolean hasNetwork, boolean limitReached) {
        TerminalItemCodec.EncodeResult encoded = TerminalItemCodec
            .encodeResult(items, TerminalItemCodec.REGISTRY, false, unencodable);
        logEncodingFailures(encoded);
        excludeFailed(encoded);
        lastHasNetwork = hasNetwork;
        lastLimitReached = limitReached;
        byte[] compressed;
        try {
            compressed = TerminalItemCodec.compress(encoded.getData());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not compress terminal item list", e);
            return;
        }
        List<byte[]> chunks = TerminalItemCodec.split(compressed, TerminalItemCodec.MAX_CHUNK_BYTES);
        EntityPlayerMP playerMP = (EntityPlayerMP) player;
        for (int i = 0; i < chunks.size(); i++) {
            SccPort.network.sendTo(
                new TerminalListMessage(x, y, z, version, i, chunks.size(), hasNetwork, limitReached, chunks.get(i)),
                playerMP);
        }
    }

    private void logEncodingFailures(TerminalItemCodec.EncodeResult encoded) {
        for (TerminalItemCodec.FailedEntry failure : encoded.getFailures()) {
            ItemKey key = failure.getKey();
            String name = key.getItem() == null ? "?"
                : String.valueOf(Item.itemRegistry.getNameForObject(key.getItem()));
            SccPort.LOG.warn(
                "Leaving out terminal item that cannot be encoded: {} meta {} ({})",
                name,
                Integer.valueOf(key.getDamage()),
                failure.getError()
                    .toString());
        }
    }

    private void excludeFailed(TerminalItemCodec.EncodeResult encoded) {
        if (encoded.getFailures()
            .isEmpty()) {
            return;
        }
        Set<ItemKey> failed = new HashSet<ItemKey>();
        for (TerminalItemCodec.FailedEntry failure : encoded.getFailures()) {
            failed.add(failure.getKey());
        }
        tracker.exclude(failed);
    }

    public boolean isServerSide() {
        return serverSide;
    }

    public World getWorld() {
        return world;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public PlayerMainInventory getPlayerMainInventory() {
        return playerMain;
    }
}
