package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class WrenchModeTest {

    @Test
    void defaultModeIsEmpty() {
        ItemStack wrench = new ItemStack(Items.stick);
        assertEquals("", ItemWrench.mode(wrench));
        assertEquals("", ItemWrench.modeName(wrench));
    }

    @Test
    void setAndClearMode() {
        ItemStack wrench = new ItemStack(Items.stick);
        ItemWrench.setMode(wrench, "minecraft:stick");
        assertEquals("minecraft:stick", ItemWrench.mode(wrench));
        ItemWrench.setMode(wrench, "");
        assertEquals("", ItemWrench.mode(wrench));
    }

    @Test
    void normalizeTrimsAndLimits() {
        assertEquals("", WrenchModeMessage.normalize(null));
        assertEquals("", WrenchModeMessage.normalize("   "));
        assertEquals("minecraft:stick", WrenchModeMessage.normalize(" minecraft:stick "));
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longName.append('a');
        }
        assertEquals(
            256,
            WrenchModeMessage.normalize(longName.toString())
                .length());
    }

    @Test
    void allowsEmptyOrKnownWrenchName() {
        assertTrue(WrenchModeMessage.isAllowed(""));
        assertFalse(WrenchModeMessage.isAllowed("minecraft:not_a_real_item_name_123"));
    }
}
