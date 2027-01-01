package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;

/** Window of the Sky Harvester: lens slot, five matter slots, toggle buttons and progress. */
public class ContainerSkyHarvester extends SccContainer {

    public static final int SLOT_LENS_X = 17;
    public static final int SLOT_LENS_Y = 34;
    public static final int SLOT_OUTPUT_X = 40;
    public static final int SLOT_OUTPUT_Y = 84;
    public static final int BUTTON_PHOTON = 1;
    public static final int BUTTON_BEAMS = 2;

    private final TileEntitySkyHarvester tile;
    private final int x;
    private final int y;
    private final int z;
    private int syncTimer;

    public ContainerSkyHarvester(EntityPlayer player, TileEntitySkyHarvester tile) {
        this(player.inventory, tile);
    }

    public ContainerSkyHarvester(InventoryPlayer playerInventory, TileEntitySkyHarvester tile) {
        this.tile = tile;
        this.x = tile.xCoord;
        this.y = tile.yCoord;
        this.z = tile.zCoord;
        addSlotToContainer(new Slot(tile, SkyHarvesterCore.SLOT_LENS, SLOT_LENS_X, SLOT_LENS_Y) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return super.isItemValid(stack) && stack != null && stack.getItem() instanceof LensItem;
            }

            @Override
            public int getSlotStackLimit() {
                return 1;
            }
        });
        for (int i = 0; i < 5; i++) {
            addSlotToContainer(
                new Slot(tile, SkyHarvesterCore.SLOT_FIRST_OUTPUT + i, SLOT_OUTPUT_X + i * 20, SLOT_OUTPUT_Y) {

                    @Override
                    public boolean isItemValid(ItemStack stack) {
                        return false;
                    }
                });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 116 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, 174));
        }
    }

    public TileEntitySkyHarvester tile() {
        return tile;
    }

    public SkyHarvesterCore core() {
        return tile == null ? null : tile.core();
    }

    public boolean isFor(int x, int y, int z) {
        return tile != null && tile.xCoord == x && tile.yCoord == y && tile.zCoord == z;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return tile != null && tile.isUseableByPlayer(player);
    }

    @SuppressWarnings("unchecked")
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = index >= 0 && index < inventorySlots.size() ? (Slot) inventorySlots.get(index) : null;
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack current = slot.getStack();
        ItemStack copy = current.copy();
        boolean moved;
        if (index < SkyHarvesterCore.SLOTS) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, current, SkyHarvesterCore.SLOTS, inventorySlots.size(), false);
        } else if (current.getItem() instanceof LensItem) {
            moved = ForgeContainerTransfer
                .move(inventorySlots, current, SkyHarvesterCore.SLOT_LENS, SkyHarvesterCore.SLOT_LENS + 1, false);
        } else {
            return null;
        }
        if (!moved) {
            return null;
        }
        if (current.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    @Override
    public void addCraftingToCrafters(ICrafting crafter) {
        super.addCraftingToCrafters(crafter);
        sendState(crafter);
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (syncTimer-- <= 0) {
            syncTimer = 2;
            for (Object object : crafters) {
                if (object instanceof ICrafting) {
                    sendState((ICrafting) object);
                }
            }
        }
    }

    private void sendState(ICrafting crafter) {
        if (crafter == null || tile == null || core() == null) {
            return;
        }
        SkyHarvesterCore c = core();
        crafter.sendProgressBarUpdate(this, 0, coreStatusId(c.status()));
        crafter.sendProgressBarUpdate(this, 1, c.beams());
        crafter.sendProgressBarUpdate(this, 2, (int) Math.min(Integer.MAX_VALUE, c.drawing()));
        crafter.sendProgressBarUpdate(this, 3, (int) Math.min(Integer.MAX_VALUE, c.producing()));
        crafter.sendProgressBarUpdate(this, 4, c.share());
        crafter.sendProgressBarUpdate(this, 5, c.photonMode() ? 1 : 0);
        crafter.sendProgressBarUpdate(this, 6, c.beamsHidden() ? 1 : 0);
        crafter.sendProgressBarUpdate(this, 7, c.formed() ? 1 : 0);
        for (int i = 0; i < 5; i++) {
            crafter.sendProgressBarUpdate(this, 8 + i, (int) Math.round(c.progress(SkyObject.values()[i]) * 1000.0D));
        }
    }

    @Override
    public void updateProgressBar(int id, int data) {
        // Client copy keeps values in GuiSkyHarvester; the tile entity sync carries slots and state.
        if (tile == null) {
            return;
        }
        if (id == 0) {
            clientStatus = statusName(data);
        } else if (id == 1) {
            clientBeams = data;
        } else if (id == 2) {
            clientDrawing = data;
        } else if (id == 3) {
            clientProducing = data;
        } else if (id == 4) {
            clientShare = data;
        } else if (id == 5) {
            clientPhoton = data != 0;
        } else if (id == 6) {
            clientBeamsHidden = data != 0;
        } else if (id == 7) {
            clientFormed = data != 0;
        } else if (id >= 8 && id < 13) {
            clientProgress[id - 8] = data / 1000.0D;
        }
    }

    private static final String[] STATUS_NAMES = { "nolens", "incomplete", "nodim", "nosky", "rain", "nopower",
        "harvesting", "blind", "lowpower", "full", "photonoff", "photons", "nonetwork", "powerfull" };

    private static int coreStatusId(String status) {
        for (int i = 0; i < STATUS_NAMES.length; i++) {
            if (STATUS_NAMES[i].equals(status)) {
                return i;
            }
        }
        return 0;
    }

    private static String statusName(int id) {
        return id >= 0 && id < STATUS_NAMES.length ? STATUS_NAMES[id] : "nolens";
    }

    // Client-only copies updated from progress bars; no world queries.
    public String clientStatus = "nolens";
    public int clientBeams;
    public long clientDrawing;
    public long clientProducing;
    public int clientShare = 100;
    public boolean clientPhoton;
    public boolean clientBeamsHidden;
    public boolean clientFormed;
    public final double[] clientProgress = new double[5];

    public void handleAction(EntityPlayer player, int action, int arg) {
        if (tile == null || core() == null) {
            return;
        }
        if (!canInteractWith(player)) {
            return;
        }
        if (action == BUTTON_PHOTON) {
            core().setPhotonMode(!core().photonMode());
        } else if (action == BUTTON_BEAMS) {
            core().setBeamsHidden(!core().beamsHidden());
        }
        tile.syncNow();
    }

    public void sendAction(int action, int arg) {
        SkyNetwork.sendToServer(new SkyActionMessage(x, y, z, action, arg, ""));
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (tile != null && !(player instanceof EntityPlayerMP)) {
            // nothing to drop: slots live in the tile entity
        }
    }

    public int xCoord() {
        return x;
    }

    public int yCoord() {
        return y;
    }

    public int zCoord() {
        return z;
    }
}
