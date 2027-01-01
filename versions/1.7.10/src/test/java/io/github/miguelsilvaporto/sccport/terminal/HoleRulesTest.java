package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class HoleRulesTest {

    private static ItemStack stack(int max) {
        return new ItemStack(TerminalTestSupport.registeredItem(max), 1);
    }

    @Test
    void amountsFollowTheChosenModeAndNeverExceedStock() {
        assertEquals(1L, HoleRules.amount(HoleRules.MODE_ONE, 100L, 64, ""));
        assertEquals(64L, HoleRules.amount(HoleRules.MODE_STACK, 100L, 64, ""));
        assertEquals(10L, HoleRules.amount(HoleRules.MODE_STACK, 10L, 64, ""));
        assertEquals(50L, HoleRules.amount(HoleRules.MODE_ALL, 50L, 64, ""));
        assertEquals(7L, HoleRules.amount(HoleRules.MODE_TYPED, 100L, 64, "7"));
        assertEquals(100L, HoleRules.amount(HoleRules.MODE_TYPED, 100L, 64, "500"));
        assertEquals(0L, HoleRules.amount(HoleRules.MODE_ALL, 0L, 64, ""));
        assertEquals(0L, HoleRules.amount(HoleRules.MODE_TYPED, 100L, 64, ""));
    }

    @Test
    void typedAmountAcceptsOnlyDigitsUpToTheLimit() {
        assertEquals("12", HoleRules.typeDigit("1", '2'));
        assertEquals("12", HoleRules.typeDigit("12", 'x'));
        assertEquals("", HoleRules.typeDigit(null, 'a'));
        String twelve = "123456789012";
        assertEquals(12, twelve.length());
        assertEquals(twelve, HoleRules.typeDigit(twelve, '3'));
        assertEquals("12345678901", HoleRules.backspace(twelve));
        assertEquals("", HoleRules.backspace(""));
        assertEquals("", HoleRules.backspace(null));
    }

    @Test
    void readyRequiresHoleRightsAndPositiveAmount() {
        assertTrue(HoleRules.ready(true, true, 1L));
        assertFalse(HoleRules.ready(false, true, 1L));
        assertFalse(HoleRules.ready(true, false, 1L));
        assertFalse(HoleRules.ready(true, true, 0L));
        assertFalse(HoleRules.ready(true, true, -5L));
    }

    @Test
    void carriedTakeIsClampedAndNeedsAValidStack() {
        ItemStack fifty = new ItemStack(TerminalTestSupport.registeredItem(64), 50);
        assertEquals(5, HoleRules.carriedTake(fifty, 5L));
        assertEquals(50, HoleRules.carriedTake(fifty, 500L));
        assertEquals(0, HoleRules.carriedTake(fifty, 0L));
        assertEquals(0, HoleRules.carriedTake(null, 5L));
    }

    @Test
    void enchantedOrNamedItemsAskForASecondClick() {
        ItemStack plain = stack(64);
        assertFalse(HoleRules.needsConfirm(plain));
        ItemStack named = stack(64);
        named.setStackDisplayName("My Pick");
        assertTrue(HoleRules.needsConfirm(named));
        ItemStack enchanted = stack(1);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound ench = new NBTTagCompound();
        ench.setShort("id", (short) 0);
        ench.setShort("lvl", (short) 1);
        net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
        list.appendTag(ench);
        tag.setTag("ench", list);
        enchanted.stackTagCompound = tag;
        assertTrue(HoleRules.needsConfirm(enchanted));
        assertFalse(HoleRules.needsConfirm(null));
    }
}
