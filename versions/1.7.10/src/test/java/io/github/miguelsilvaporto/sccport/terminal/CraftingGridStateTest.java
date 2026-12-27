package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftingGridStateTest {

    static {
        TerminalTestSupport.ensureTileMappings();
    }

    private final Item item = TerminalTestSupport.registeredItem(64);

    @Test
    void gridAndPatternSurviveNbtRoundTrip() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(item, 12, 0));
        state.setStackAndPattern(4, new ItemStack(item, 3, 2));
        state.setPattern(8, new ItemStack(item, 1, 5));
        long revision = state.revision();

        NBTTagCompound tag = new NBTTagCompound();
        state.writeToNBT(tag);
        CraftingGridState loaded = new CraftingGridState();
        loaded.readFromNBT(tag);

        assertEquals(12, loaded.stack(0).stackSize);
        assertEquals(3, loaded.stack(4).stackSize);
        assertEquals(
            2,
            loaded.stack(4)
                .getItemDamage());
        assertNull(loaded.stack(1));
        assertEquals(ItemKey.of(new ItemStack(item, 1, 0)), loaded.patternKey(0));
        assertEquals(ItemKey.of(new ItemStack(item, 1, 2)), loaded.patternKey(4));
        assertEquals(ItemKey.of(new ItemStack(item, 1, 5)), loaded.patternKey(8));
        assertTrue(loaded.hasItems());
        assertTrue(loaded.hasPattern());
        assertEquals(15, loaded.countItems());
        assertTrue(loaded.revision() > 0, "loading a saved state starts a fresh revision");
        assertTrue(revision > 0);
    }

    @Test
    void invalidStacksAreNormalizedAndOutOfRangeSlotsIgnored() {
        CraftingGridState state = new CraftingGridState();
        state.setStack(-1, new ItemStack(item, 1, 0));
        state.setStack(9, new ItemStack(item, 1, 0));
        state.setStack(0, new ItemStack(item, 0, 0));
        assertNull(state.stack(0));
        state.setStack(0, new ItemStack(item, 4, 0));
        state.setStack(1, null);
        assertNotNull(state.stack(0));
        assertNull(state.stack(1));
        assertNull(state.stack(-1));
        assertNull(state.stack(9));
    }

    @Test
    void clearPatternsOnlyMarksRevisionWhenSomethingWasRemembered() {
        CraftingGridState state = new CraftingGridState();
        long before = state.revision();
        state.clearPatterns();
        assertEquals(before, state.revision());
        state.setStackAndPattern(0, new ItemStack(item, 1, 0));
        long afterPlace = state.revision();
        state.clearPatterns();
        assertTrue(state.revision() > afterPlace);
        assertFalse(state.hasPattern());
        assertTrue(state.hasItems());
    }

    @Test
    void craftingTerminalTileEntitySavesItsGridState() {
        TileEntityCraftingTerminal tile = new TileEntityCraftingTerminal();
        tile.gridState()
            .setStackAndPattern(3, new ItemStack(item, 6, 0));
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        assertTrue(tag.hasKey("GridState", 10));
        TileEntityCraftingTerminal loaded = new TileEntityCraftingTerminal();
        loaded.readFromNBT(tag);
        assertEquals(
            6,
            loaded.gridState()
                .stack(3).stackSize);
        assertEquals(
            ItemKey.of(new ItemStack(item, 1, 0)),
            loaded.gridState()
                .patternKey(3));
        assertFalse(loaded.canUpdate());
    }

    @Test
    void drainReturnsCopiesAndForgetPatternsClearsBoth() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(item, 5, 0));
        state.setStackAndPattern(1, new ItemStack(item, 7, 1));
        java.util.List<ItemStack> drained = state.drainAndForgetPatterns();
        assertEquals(2, drained.size());
        drained.get(0).stackSize = 1;
        assertNull(state.stack(0));
        assertNull(state.stack(1));
        assertFalse(state.hasPattern());
        assertFalse(state.hasItems());
    }
}
