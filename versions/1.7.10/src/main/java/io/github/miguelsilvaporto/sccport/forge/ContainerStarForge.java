package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

/**
 * Star Forge window container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code star/StarForgeMenu.java}: work, matter, output, overclock and regulator slots, then the
 * player inventory at the original coordinates (window 176x182).
 */
public class ContainerStarForge extends SccContainer {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 182;
    public static final int WORK_X = 35;
    public static final int WORK_Y = 30;
    public static final int MATTER_X = 35;
    public static final int MATTER_Y = 54;
    public static final int OUTPUT_X = 136;
    public static final int OUTPUT_Y = 42;
    public static final int UPGRADE_X = 11;
    public static final int OVERCLOCK_Y = 30;
    public static final int REGULATOR_Y = 54;
    public static final int UPGRADE_LIMIT = 4;
    public static final int INV_X = 8;
    public static final int INV_Y = 100;
    public static final int HOTBAR_Y = 158;
    public static final int MACHINE_SLOTS = 5;
    public static final int SLOT_COUNT = MACHINE_SLOTS + 36;

    private final InventoryPlayer playerInventory;
    private final TileEntityStarForge tile;
    private final World world;
    private final int posX;
    private final int posY;
    private final int posZ;

    public ContainerStarForge(InventoryPlayer playerInventory, TileEntityStarForge tile, World world, int x, int y,
        int z) {
        this.playerInventory = playerInventory != null ? playerInventory : new InventoryPlayer(null);
        this.tile = tile != null ? tile : new TileEntityStarForge();
        this.world = world;
        this.posX = x;
        this.posY = y;
        this.posZ = z;

        addSlotToContainer(new ForgeSlot(this.tile, StarForgeRules.SLOT_WORK, WORK_X, WORK_Y, ForgeSlot.WORK));
        addSlotToContainer(new ForgeSlot(this.tile, StarForgeRules.SLOT_MATTER, MATTER_X, MATTER_Y, ForgeSlot.MATTER));
        addSlotToContainer(new ForgeSlot(this.tile, StarForgeRules.SLOT_OUTPUT, OUTPUT_X, OUTPUT_Y, ForgeSlot.OUTPUT));
        addSlotToContainer(
            new ForgeSlot(this.tile, StarForgeRules.SLOT_OVERCLOCK, UPGRADE_X, OVERCLOCK_Y, ForgeSlot.OVERCLOCK));
        addSlotToContainer(
            new ForgeSlot(this.tile, StarForgeRules.SLOT_REGULATOR, UPGRADE_X, REGULATOR_Y, ForgeSlot.REGULATOR));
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

    public TileEntityStarForge tile() {
        return tile;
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

    @Override
    public void onContainerClosed(EntityPlayer player) {
        if (player != null) {
            super.onContainerClosed(player);
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (world.getBlock(posX, posY, posZ) != ForgeBlocks.STAR_FORGE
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
        if (index < MACHINE_SLOTS) {
            moved = ForgeContainerTransfer.move(slotList(), stack, MACHINE_SLOTS, SLOT_COUNT, true);
        } else if (stack.getItem() == ForgeMaterials.FORGE_OVERCLOCK) {
            moved = ForgeContainerTransfer
                .move(slotList(), stack, StarForgeRules.SLOT_OVERCLOCK, StarForgeRules.SLOT_OVERCLOCK + 1, false);
        } else if (stack.getItem() == ForgeMaterials.FORGE_REGULATOR) {
            moved = ForgeContainerTransfer
                .move(slotList(), stack, StarForgeRules.SLOT_REGULATOR, StarForgeRules.SLOT_REGULATOR + 1, false);
        } else if (tile.takesAsMatter(stack)) {
            moved = ForgeContainerTransfer
                .move(slotList(), stack, StarForgeRules.SLOT_MATTER, StarForgeRules.SLOT_MATTER + 1, false);
        } else {
            moved = ForgeContainerTransfer
                .move(slotList(), stack, StarForgeRules.SLOT_WORK, StarForgeRules.SLOT_WORK + 1, false);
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

    /** Slot of the Star Forge window; machine slots enforce the original validity and 4-upgrade cap. */
    private static final class ForgeSlot extends Slot {

        static final int WORK = 0;
        static final int MATTER = 1;
        static final int OUTPUT = 2;
        static final int OVERCLOCK = 3;
        static final int REGULATOR = 4;

        private final int kind;

        ForgeSlot(IInventory inventory, int index, int x, int y, int kind) {
            super(inventory, index, x, y);
            this.kind = kind;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            if (kind == OUTPUT) {
                return false;
            }
            if (kind == OVERCLOCK) {
                return stack != null && stack.getItem() == ForgeMaterials.FORGE_OVERCLOCK;
            }
            if (kind == REGULATOR) {
                return stack != null && stack.getItem() == ForgeMaterials.FORGE_REGULATOR;
            }
            if (inventory instanceof TileEntityStarForge) {
                TileEntityStarForge forge = (TileEntityStarForge) inventory;
                if (kind == WORK) {
                    return forge.slotFor(stack) == StarForgeRules.SLOT_WORK;
                }
                if (kind == MATTER) {
                    return forge.acceptsMatter(stack);
                }
            }
            return false;
        }

        @Override
        public int getSlotStackLimit() {
            if (kind == OVERCLOCK || kind == REGULATOR) {
                return UPGRADE_LIMIT;
            }
            return super.getSlotStackLimit();
        }
    }
}
