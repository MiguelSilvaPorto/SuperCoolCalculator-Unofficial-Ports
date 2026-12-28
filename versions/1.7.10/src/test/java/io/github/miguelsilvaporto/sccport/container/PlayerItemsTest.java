package io.github.miguelsilvaporto.sccport.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

/** An item given during a click on a block was in the inventory but stayed invisible to the player. */
class PlayerItemsTest {

    private static final class Watched extends Container {

        private final EntityPlayer owner;
        private int seen;

        private Watched(EntityPlayer owner) {
            this.owner = owner;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public void detectAndSendChanges() {
            seen += owner.inventory.mainInventory[0] == null ? 0 : owner.inventory.mainInventory[0].stackSize;
        }
    }

    @Test
    void theNewItemIsSentAfterItLiesInTheInventory() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        EntityPlayerMP player = (EntityPlayerMP) ((Unsafe) field.get(null)).allocateInstance(EntityPlayerMP.class);
        player.inventory = new InventoryPlayer(player);
        Watched window = new Watched(player);
        player.inventoryContainer = window;
        Item item = new Item();

        PlayerItems.give(player, new ItemStack(item, 3));

        assertSame(item, player.inventory.mainInventory[0].getItem());
        assertEquals(3, window.seen);
    }

    @Test
    void changedTellsTheOpenWindowAndNotTheInventory() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        EntityPlayerMP player = (EntityPlayerMP) ((Unsafe) field.get(null)).allocateInstance(EntityPlayerMP.class);
        player.inventory = new InventoryPlayer(player);
        Watched inventory = new Watched(player);
        Watched open = new Watched(player);
        player.inventoryContainer = inventory;
        player.openContainer = open;
        player.inventory.mainInventory[0] = new ItemStack(new Item(), 4);

        PlayerItems.changed(player);

        assertEquals(0, inventory.seen, "the inventory window is not the one open");
        assertEquals(4, open.seen, "the open window is told what changed");
    }
}
