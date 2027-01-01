package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class ItemWearTest {

    /** GregTech keeps the wear of its tools in their own data. */
    @Test
    void aGregTechToolShowsItsWear() {
        ItemStack tool = new ItemStack(new Item(), 1, 12);
        tool.stackTagCompound = new NBTTagCompound();
        NBTTagCompound stats = new NBTTagCompound();
        stats.setLong("MaxDamage", 12800L);
        tool.stackTagCompound.setTag("GT.ToolStats", stats);
        assertEquals(0.0D, ItemWear.worn(tool), 0.0001D);
        stats.setLong("Damage", 3200L);
        assertEquals(0.25D, ItemWear.worn(tool), 0.0001D);
        stats.setLong("MaxDamage", 0L);
        assertEquals(-1.0D, ItemWear.worn(tool), 0.0001D);
    }

    @Test
    void onlyWornItemsHaveABarAndABrokenItemOfAnotherModIsLeftAlone() {
        Item pick = new Item().setMaxStackSize(1)
            .setMaxDamage(1561);
        assertEquals(-1.0D, ItemWear.worn(new ItemStack(pick, 1, 0)));
        assertEquals(1461.0D / 1561.0D, ItemWear.worn(new ItemStack(pick, 1, 1461)), 1.0E-9D);
        assertEquals(-1.0D, ItemWear.worn(new ItemStack(new Item(), 1, 5)));
        Item broken = new Item() {

            @Override
            public boolean showDurabilityBar(ItemStack stack) {
                throw new IllegalStateException("another mod");
            }
        };
        assertEquals(-1.0D, ItemWear.worn(new ItemStack(broken)));
    }

    @Test
    void theBarShrinksFromGreenToRed() {
        assertEquals(13, ItemWear.length(0.0D));
        assertEquals(0, ItemWear.length(1.0D));
        assertEquals(0xFF00FF00, ItemWear.colour(0.0D));
        assertEquals(0xFFFF0000, ItemWear.colour(1.0D));
    }
}
