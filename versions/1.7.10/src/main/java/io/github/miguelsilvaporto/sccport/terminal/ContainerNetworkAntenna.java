/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network Antenna window container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetworkAntennaMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.forge.ForgeContainerTransfer;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;

/** Container of the Network Antenna window: one link slot and the player inventory. */
public class ContainerNetworkAntenna extends SccContainer {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 188;
    public static final int LINK_X = 80;
    public static final int LINK_Y = 34;
    public static final int INV_X = 8;
    public static final int INV_Y = 106;
    public static final int HOTBAR_Y = 164;
    public static final int SLOT_COUNT = 1 + 36;
    public static final int ACTION_LINK = 0;
    public static final int ACTION_UNLINK = 1;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final IInventory linkSlot = new InventoryBasic("container.scc_network_antenna", false, 1);

    public ContainerNetworkAntenna(InventoryPlayer inventory, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        addSlotToContainer(new Slot(linkSlot, 0, LINK_X, LINK_Y));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(new Slot(inventory, column + row * 9 + 9, INV_X + column * 18, INV_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlotToContainer(new Slot(inventory, column, INV_X + column * 18, HOTBAR_Y));
        }
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public boolean isFor(int px, int py, int pz) {
        return x == px && y == py && z == pz;
    }

    public ItemStack linkStack() {
        return linkSlot.getStackInSlot(0);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (!world.blockExists(x, y, z) || !(world.getTileEntity(x, y, z) instanceof TileEntityNetworkAntenna)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    /** Applies Link or Unlink on the server after the message layer verified position and reach. */
    public void handleAction(EntityPlayer player, int action) {
        if (player == null || world == null
            || world.isRemote
            || !(world.getTileEntity(x, y, z) instanceof TileEntityNetworkAntenna)) {
            return;
        }
        ItemStack stack = linkSlot.getStackInSlot(0);
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            player.addChatMessage(new ChatComponentTranslation("scc.msg.antenna.empty"));
            return;
        }
        if (action != ACTION_LINK && action != ACTION_UNLINK) {
            return;
        }
        if (!LinkTargets.canLink(stack)) {
            player.addChatMessage(new ChatComponentTranslation("scc.msg.antenna.unsupported", stack.getDisplayName()));
            return;
        }
        if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return;
        }
        boolean changed = action == ACTION_LINK ? LinkTargets.link(stack, world, x, y, z) : LinkTargets.unlink(stack);
        if (changed && action == ACTION_LINK) {
            ServerSounds.playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, SoundCues.WIRELESS_LINK);
        }
        String key = !changed ? "scc.msg.antenna.unsupported"
            : (action == ACTION_LINK ? "scc.msg.antenna.linked" : "scc.msg.antenna.unlinked");
        player.addChatMessage(new ChatComponentTranslation(key, stack.getDisplayName()));
        linkSlot.markDirty();
        detectAndSendChanges();
        PlayerItems.changed(player);
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (player == null) {
            return;
        }
        ItemStack stack = linkSlot.getStackInSlot(0);
        if (stack != null && stack.stackSize > 0) {
            linkSlot.setInventorySlotContents(0, null);
            PlayerItems.give(player, stack, true);
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (player == null || index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        boolean moved;
        if (index == 0) {
            moved = ForgeContainerTransfer.move(slotList(), stack, 1, SLOT_COUNT, true);
        } else {
            moved = ForgeContainerTransfer.move(slotList(), stack, 0, 1, false);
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

    private List<Slot> slotList() {
        @SuppressWarnings("unchecked")
        List<Slot> list = inventorySlots;
        return Collections.unmodifiableList(list);
    }
}
