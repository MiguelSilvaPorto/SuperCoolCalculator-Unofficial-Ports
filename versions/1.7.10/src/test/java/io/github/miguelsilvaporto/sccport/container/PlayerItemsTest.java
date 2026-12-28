package io.github.miguelsilvaporto.sccport.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearInventory;
import io.github.miguelsilvaporto.sccport.order.OrderDelivery;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.CraftingDrops;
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

    private static Watched watched(EntityPlayerMP player, Watched[] box) {
        box[0] = new Watched(player);
        player.inventoryContainer = box[0];
        return box[0];
    }

    private static EntityPlayerMP serverPlayer() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        EntityPlayerMP player = (EntityPlayerMP) ((Unsafe) field.get(null)).allocateInstance(EntityPlayerMP.class);
        player.inventory = new InventoryPlayer(player);
        return player;
    }

    @Test
    void craftingLeftoversAreSentThroughPlayerItems() throws Exception {
        EntityPlayerMP player = serverPlayer();
        Watched[] box = new Watched[1];
        watched(player, box);
        Item item = new Item();

        CraftingDrops.giveOrDrop(player, new ItemStack(item, 4));

        assertSame(item, player.inventory.mainInventory[0].getItem());
        assertEquals(4, box[0].seen);
    }

    @Test
    void orderDeliveryIsSentThroughPlayerItems() throws Exception {
        EntityPlayerMP player = serverPlayer();
        Watched[] box = new Watched[1];
        watched(player, box);
        Item item = new Item();
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        items.put(ItemKey.of(new ItemStack(item, 1)), Long.valueOf(4L));

        OrderDelivery.deliverToPlayer(player, items);

        assertSame(item, player.inventory.mainInventory[0].getItem());
        assertEquals(4, box[0].seen);
    }

    @Test
    void gearModuleGiveIsSentThroughPlayerItems() throws Exception {
        EntityPlayerMP player = serverPlayer();
        Watched[] box = new Watched[1];
        watched(player, box);
        Item item = new Item();

        GearInventory.giveOrDrop(player, new ItemStack(item, 2));

        assertSame(item, player.inventory.mainInventory[0].getItem());
        assertEquals(2, box[0].seen);
    }
}
