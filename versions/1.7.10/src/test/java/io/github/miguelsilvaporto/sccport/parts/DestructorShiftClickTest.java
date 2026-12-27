/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shift-click must never lose items.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Field;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

class DestructorShiftClickTest {

    private static EntityPlayerMP player() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        EntityPlayerMP player = (EntityPlayerMP) ((Unsafe) field.get(null)).allocateInstance(EntityPlayerMP.class);
        player.inventory = new InventoryPlayer(player);
        return player;
    }

    private static int count(EntityPlayerMP player) {
        int total = 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            total += stack == null ? 0 : stack.stackSize;
        }
        return total;
    }

    @Test
    void aWholeStackLeavesOnlyOneItemInTheToolSlot() throws Exception {
        EntityPlayerMP player = player();
        player.inventory.mainInventory[9] = new ItemStack(new Item(), 64);
        DestructorMenu menu = new DestructorMenu(player, null, 0, 0, 0);
        Slot tool = (Slot) menu.inventorySlots.get(0);

        menu.transferStackInSlot(player, 1);
        assertEquals(1, tool.getStack().stackSize);
        assertEquals(63, count(player));

        menu.transferStackInSlot(player, 1);
        assertEquals(1, tool.getStack().stackSize, "a used slot takes nothing more");
        assertEquals(63, count(player));

        menu.transferStackInSlot(player, 0);
        assertNull(tool.getStack(), "no empty stack stays behind");
        assertEquals(64, count(player));
    }
}
