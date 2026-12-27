package io.github.miguelsilvaporto.sccport.terminal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.storage.StorageNetworkFinder;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Container of the storage terminal; owns the server side list snapshot and polling. */
public final class ContainerTerminal extends Container {

    public static final int GRID_COLUMNS = 9;
    public static final int GRID_ROWS = 5;
    public static final int VISIBLE_SLOTS = GRID_COLUMNS * GRID_ROWS;
    public static final int PLAYER_MAIN_Y = 134;
    public static final int PLAYER_HOTBAR_Y = 190;
    public static final int SLOT_X = 8;
    public static final int SLOT_STEP = 18;

    /** At most two network checks per second while the screen is open. */
    public static final long POLL_INTERVAL_TICKS = 10L;

    private final EntityPlayer player;
    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final boolean serverSide;
    private final PlayerMainInventory playerMain;

    private Map<ItemKey, Long> lastSentItems = new LinkedHashMap<ItemKey, Long>();
    private boolean lastHasNetwork;
    private boolean lastLimitReached;
    private boolean initialized;
    private long lastPollWorldTime;
    private int sequence;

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
        lastPollWorldTime = world.getTotalWorldTime();
        syncFromResult(result, false);
    }

    private void syncFromResult(StorageNetworkFinder.Result result, boolean force) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        List<IInventory> inventories = result.getInventories();
        Map<ItemKey, Long> items = StorageLogic.list(inventories);
        boolean hasNetwork = !inventories.isEmpty();
        boolean limitReached = result.isLimitReached();
        if (!force && items.equals(lastSentItems) && hasNetwork == lastHasNetwork && limitReached == lastLimitReached) {
            return;
        }
        byte[] encoded;
        try {
            encoded = TerminalItemCodec.encode(items);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode terminal item list", e);
            return;
        }
        List<byte[]> chunks = TerminalItemCodec.split(encoded, TerminalItemCodec.MAX_CHUNK_BYTES);
        lastSentItems = items;
        lastHasNetwork = hasNetwork;
        lastLimitReached = limitReached;
        int seq = ++sequence;
        EntityPlayerMP playerMP = (EntityPlayerMP) player;
        for (int i = 0; i < chunks.size(); i++) {
            SccPort.network.sendTo(
                new TerminalListMessage(x, y, z, seq, i, chunks.size(), hasNetwork, limitReached, chunks.get(i)),
                playerMP);
        }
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
