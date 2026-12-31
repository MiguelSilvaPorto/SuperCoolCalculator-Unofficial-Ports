package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;

/**
 * Star Anvil window container, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code gear/StarAnvilMenu.java}. Slots 0/1 are gear and addon stored on the block entity;
 * slots 2..46 are the 27 main inventory and 9 hotbar slots at the original coordinates.
 */
public class ContainerStarAnvil extends SccContainer {

    public static final int WIDTH = 236;
    public static final int HEIGHT = 240;
    public static final int TOOL_X = 19;
    public static final int TOOL_Y = 30;
    public static final int CORE_X = 19;
    public static final int CORE_Y = 74;
    public static final int INV_X = 38;
    public static final int INV_Y = 158;
    public static final int HOTBAR_Y = 216;

    public static final int BUTTON_UPGRADE = 100;
    public static final int BUTTON_RESONANCE = 101;
    public static final int BUTTON_REMOVE_MODULE = 102;
    public static final int SLOT_COUNT = 2 + 36;

    private final InventoryPlayer playerInventory;
    private final TileEntityStarAnvil tile;
    private final World world;
    private final int posX;
    private final int posY;
    private final int posZ;

    public ContainerStarAnvil(InventoryPlayer playerInventory, TileEntityStarAnvil tile, World world, int x, int y,
        int z) {
        this.playerInventory = playerInventory != null ? playerInventory : new InventoryPlayer(null);
        this.tile = tile != null ? tile : new TileEntityStarAnvil();
        this.world = world;
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        addSlotToContainer(new AnvilSlot(this.tile, 0, TOOL_X, TOOL_Y, true));
        addSlotToContainer(new AnvilSlot(this.tile, 1, CORE_X, CORE_Y, false));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(
                    new Slot(this.playerInventory, column + row * 9 + 9, INV_X + column * 18, INV_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlotToContainer(new Slot(this.playerInventory, column, INV_X + column * 18, HOTBAR_Y));
        }
    }

    public TileEntityStarAnvil tile() {
        return tile;
    }

    public ItemStack tool() {
        return tile.getStackInSlot(0);
    }

    public ItemStack addon() {
        return tile.getStackInSlot(1);
    }

    public InventoryPlayer playerInventory() {
        return playerInventory;
    }

    public int posX() {
        return posX;
    }

    public int posY() {
        return posY;
    }

    public int posZ() {
        return posZ;
    }

    public boolean matches(int x, int y, int z) {
        return posX == x && posY == y && posZ == z;
    }

    /** Called by the client GUI to request one of the anvil actions from the server. */
    public void sendAction(int action, int arg) {
        ForgeNetwork.sendToServer(posX, posY, posZ, action, arg);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (world.getBlock(posX, posY, posZ) != ForgeBlocks.STAR_ANVIL
            || world.getTileEntity(posX, posY, posZ) != tile) {
            return false;
        }
        return player.getDistanceSq(posX + 0.5D, posY + 0.5D, posZ + 0.5D) <= 64.0D;
    }

    @SuppressWarnings("unchecked")
    private List<Slot> slotList() {
        return (List<Slot>) (List<?>) inventorySlots;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < 2) {
            moved = ForgeContainerTransfer.move(slotList(), stack, 2, SLOT_COUNT, true);
        } else
            if (StellarGear.isGear(stack) || io.github.miguelsilvaporto.sccport.tools.StellarPocket.isPocket(stack)) {
                moved = ForgeContainerTransfer.move(slotList(), stack, 0, 1, false);
            } else if (AnvilLogic.isAddon(stack) || AnvilLogic.isPocketAddon(tile.getStackInSlot(0), stack)) {
                moved = ForgeContainerTransfer.move(slotList(), stack, 1, 2, false);
            } else {
                return null;
            }
        if (!moved) {
            return null;
        }
        if (stack.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return original;
    }

    /**
     * Applies a network action sent by the anvil window. Returns true when the tool, addon or
     * player inventory changed; the caller (the network handler) has already checked the window
     * and distance.
     */
    public boolean handleAction(EntityPlayer player, int action, int arg) {
        ItemStack tool = tile.getStackInSlot(0);
        ItemStack addon = tile.getStackInSlot(1);
        boolean changed = false;

        if (action == BUTTON_UPGRADE) {
            ItemStack[] main = player != null && player.inventory != null ? player.inventory.mainInventory
                : playerInventory.mainInventory;
            AnvilLogic.UpgradeKind kind = AnvilLogic.applyUpgrade(tool, addon, main);
            if (kind != AnvilLogic.UpgradeKind.NONE) {
                if (addon != null && addon.stackSize <= 0) {
                    tile.setInventorySlotContents(1, null);
                } else {
                    tile.markDirty();
                }
                if (kind == AnvilLogic.UpgradeKind.POCKET) {
                    playerInventory.markDirty();
                }
                if (world != null) {
                    BlockStarAnvil.playUpgradeEffects(world, posX, posY, posZ, kind, StellarGear.tier(tool));
                }
                changed = true;
            }
        } else if (action == BUTTON_RESONANCE) {
            if (player != null && AnvilLogic.canResonate(tool)) {
                int cost = AnvilLogic.resonanceCost(tool);
                boolean creative = player.capabilities != null && player.capabilities.isCreativeMode;
                if (AnvilLogic.payChronon(player.inventory.mainInventory, cost, creative)) {
                    StellarGear.setResonance(tool, StellarGear.resonance(tool) + 1);
                    tile.markDirty();
                    if (world != null) {
                        BlockStarAnvil.playResonanceEffects(world, posX, posY, posZ);
                    }
                    changed = true;
                } else {
                    SccNotices.actionBar(
                        player,
                        new ChatComponentTranslation(
                            "scc.gear.anvil.resonance.need",
                            io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(cost)));
                }
            }
        } else if (action == BUTTON_REMOVE_MODULE) {
            StellarModule module = StellarModule.byOrdinal(arg);
            if (player != null && module != null) {
                ItemStack removed = AnvilLogic.takeModule(tool, module);
                if (removed != null) {
                    ItemStack leftover = AnvilLogic.giveToMain(player.inventory.mainInventory, removed);
                    if (leftover != null && !player.worldObj.isRemote) {
                        PlayerItems.give(player, leftover);
                    }
                    tile.markDirty();
                    if (world != null) {
                        BlockStarAnvil.playModuleEffects(world, posX, posY, posZ);
                    }
                    changed = true;
                }
            }
        } else if (action >= 0 && action < 100) {
            if (StellarGear.apply(tool, action)) {
                tile.markDirty();
                changed = true;
            }
        }

        if (changed) {
            detectAndSendChanges();
        }
        return changed;
    }

    /** Closing the window leaves the tool and addon in the block, never drops them. */
    @Override
    public void onContainerClosed(EntityPlayer player) {
        if (player != null) {
            super.onContainerClosed(player);
        }
    }

    private static final class AnvilSlot extends Slot {

        private final boolean tool;

        AnvilSlot(IInventory inventory, int index, int x, int y, boolean tool) {
            super(inventory, index, x, y);
            this.tool = tool;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            if (tool) {
                return StellarGear.isGear(stack)
                    || io.github.miguelsilvaporto.sccport.tools.StellarPocket.isPocket(stack);
            }
            ItemStack toolStack = inventory instanceof TileEntityStarAnvil
                ? ((TileEntityStarAnvil) inventory).getStackInSlot(0)
                : null;
            return AnvilLogic.isAddon(stack) || AnvilLogic.isPocketAddon(toolStack, stack);
        }

        @Override
        public int getSlotStackLimit() {
            return tool ? 1 : super.getSlotStackLimit();
        }
    }
}
