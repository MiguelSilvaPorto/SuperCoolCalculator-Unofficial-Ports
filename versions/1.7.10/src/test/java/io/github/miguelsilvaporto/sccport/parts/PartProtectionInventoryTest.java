package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;

import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;

import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

/** Asking the protection mods wrote a copy of the wrench over whatever the player kept in the first slot. */
class PartProtectionInventoryTest {

    @Test
    void askingForARealPlayerLeavesHisInventoryAlone() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Unsafe unsafe = (Unsafe) field.get(null);
        WorldServer world = (WorldServer) unsafe.allocateInstance(WorldServer.class);
        EntityPlayerMP player = (EntityPlayerMP) unsafe.allocateInstance(EntityPlayerMP.class);
        player.inventory = new InventoryPlayer(player);
        ItemStack treasure = new ItemStack(new Item(), 37);
        ItemStack wrench = new ItemStack(new Item());
        player.inventory.mainInventory[0] = treasure;
        player.inventory.mainInventory[4] = wrench;
        player.inventory.currentItem = 4;
        Block block = new BlockOre();

        PartProtection.canBreak(world, 1, 2, 3, block, 0, player, wrench);
        PartProtection.canPlace(world, 1, 2, 3, block, player, wrench);

        assertSame(treasure, player.inventory.mainInventory[0]);
        assertEquals(37, treasure.stackSize);
        assertSame(wrench, player.inventory.mainInventory[4]);
        assertEquals(4, player.inventory.currentItem);
    }
}
