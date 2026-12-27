package io.github.miguelsilvaporto.sccport.terminal;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.storage.StorageNetworkFinder;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Container of the storage terminal; owns the server side list snapshot and polling. */
public final class ContainerTerminal extends Container {

    public static final int GRID_COLUMNS = 9;
    public static final int GRID_ROWS = 6;
    public static final int VISIBLE_SLOTS = GRID_COLUMNS * GRID_ROWS;
    public static final int WINDOW_WIDTH = 194;
    public static final int WINDOW_HEIGHT = 228;
    public static final int GRID_Y = 32;
    public static final int PLAYER_MAIN_Y = 146;
    public static final int PLAYER_HOTBAR_Y = 204;
    public static final int SLOT_X = 8;
    public static final int SLOT_STEP = 18;

    /** At most two network checks per second while the screen is open. */
    public static final long POLL_INTERVAL_TICKS = 10L;

    /** Shortest time between two full lists a client asks for. */
    public static final long FULL_LIST_INTERVAL_TICKS = 20L;

    private long nextFullListTime;
    private boolean fullListWanted;

    private final EntityPlayer player;
    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final boolean serverSide;
    private final PlayerMainInventory playerMain;
    private final TerminalDeltaTracker tracker = new TerminalDeltaTracker();
    private final Set<ItemKey> unencodable = new HashSet<ItemKey>();

    private boolean lastHasNetwork;
    private boolean lastLimitReached;
    private boolean initialized;
    private long lastPollWorldTime;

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
        addPlayerSlots(player.inventory);
    }

    public ContainerTerminal(EntityPlayer player, int x, int y, int z) {
        this(player, null, x, y, z, false);
    }

    private void addPlayerSlots(InventoryPlayer inventory) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(
                    new Slot(inventory, col + row * 9 + 9, SLOT_X + col * SLOT_STEP, PLAYER_MAIN_Y + row * SLOT_STEP));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(inventory, col, SLOT_X + col * SLOT_STEP, PLAYER_HOTBAR_Y));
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
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (!serverSide || world == null || world.isRemote) {
            return;
        }
        long now = world.getTotalWorldTime();
        if (!initialized) {
            initialized = true;
            lastPollWorldTime = now;
            syncFromResult(StorageNetworkFinder.findWithStatus(world, x, y, z), true);
        } else if (fullListWanted && now >= nextFullListTime) {
            sendFullList();
        } else if (now - lastPollWorldTime >= POLL_INTERVAL_TICKS) {
            lastPollWorldTime = now;
            syncFromResult(StorageNetworkFinder.findWithStatus(world, x, y, z), false);
        }
    }

    /** Called by the click handler after it already searched the network and applied a click. */
    public void onNetworkChanged(StorageNetworkFinder.Result result) {
        if (!serverSide || world == null) {
            return;
        }
        initialized = true;
        lastPollWorldTime = world.getTotalWorldTime();
        syncFromResult(result, false);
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
        syncFromResult(StorageNetworkFinder.findWithStatus(world, x, y, z), true);
    }

    private void syncFromResult(StorageNetworkFinder.Result result, boolean forceFull) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        List<IInventory> inventories = result.getInventories();
        Map<ItemKey, Long> current = StorageLogic.list(inventories);
        for (ItemKey key : unencodable) {
            current.remove(key);
        }
        boolean hasNetwork = !inventories.isEmpty();
        boolean limitReached = result.isLimitReached();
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
