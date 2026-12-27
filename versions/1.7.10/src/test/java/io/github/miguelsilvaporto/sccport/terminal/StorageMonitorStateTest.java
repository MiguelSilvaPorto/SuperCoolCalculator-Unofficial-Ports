package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

class StorageMonitorStateTest {

    private final Item item = TerminalTestSupport.registeredItem(64);

    @Test
    void rateWindowNeedsSixtySamplesAndTotalsTheLastMinute() {
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(new ItemStack(item, 1, 0));
        for (int i = 0; i < 59; i++) {
            state.noteDelta(1L);
            assertFalse(state.rateReady(), "after " + (i + 1) + " samples the window is not full yet");
        }
        state.noteDelta(1L);
        assertTrue(state.rateReady());
        assertEquals(60L, state.rate());
        state.noteDelta(-5L);
        assertEquals(54L, state.rate(), "the oldest sample leaves the 60-sample window");
    }

    @Test
    void changingTheWatchResetsTheShownNumberAndRate() {
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(new ItemStack(item, 1, 0));
        state.setCount(12L);
        state.noteDelta(4L);
        state.setWatched(new ItemStack(item, 1, 1));
        assertEquals(0L, state.count());
        assertEquals(0L, state.rate());
        assertFalse(state.rateReady());
    }

    @Test
    void flashLastsSevenHundredMillisecondsAndStartsOnTheChange() {
        MonitorFlash flash = new MonitorFlash();
        assertEquals(0.0F, flash.note(1L, 700L, 1000L), "the first value is not a change");
        assertEquals(1.0F, flash.note(2L, 700L, 1000L), 0.0001F);
        assertEquals(0.5F, flash.note(2L, 700L, 1350L), 0.0001F);
        assertEquals(0.0F, flash.note(2L, 700L, 1700L), 0.0001F);
        flash.reset();
        assertEquals(0.0F, flash.note(2L, 700L, 2000L));
    }

    @Test
    void glideEasesTowardTheTargetAndSnapsWhenClose() {
        MonitorGlide glide = new MonitorGlide();
        assertEquals(0.0F, glide.to(0.0F, 2.5F, 1000L), 0.0001F);
        assertEquals(0.5F, glide.to(1.0F, 2.5F, 1200L), 0.0001F);
        assertEquals(0.8125F, glide.to(1.0F, 2.5F, 1500L), 0.0001F, "elapsed is capped at a quarter second");
        assertEquals(0.999F, glide.to(0.999F, 100.0F, 1700L), 0.0001F, "values closer than 0.002 snap");
        glide.reset();
        assertEquals(0.0F, glide.to(0.0F, 2.5F, 2000L), 0.0001F);
    }

    @Test
    void displayAndWallDataRoundTripThroughNbt() {
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(new ItemStack(item, 5, 3));
        state.setCount(42L);
        state.setReserved(2L);
        state.noteDelta(-7L);
        state.setDisplay3d(true);
        NBTTagCompound tag = new NBTTagCompound();
        state.writeToNBT(tag);
        StorageMonitorState loaded = new StorageMonitorState();
        loaded.readFromNBT(tag);
        assertEquals(1, loaded.watched().stackSize);
        assertEquals(
            3,
            loaded.watched()
                .getItemDamage());
        assertEquals(42L, loaded.count());
        assertEquals(2L, loaded.reserved());
        assertEquals(-7L, loaded.rate());
        assertTrue(loaded.display3d());

        StorageMonitorState copy = new StorageMonitorState();
        copy.readDisplayFromNBT(tag);
        assertEquals(42L, copy.count());
        assertEquals(
            3,
            copy.watched()
                .getItemDamage());
        assertTrue(copy.display3d());
    }

    @Test
    void wallSettingsCarryOnlyTheWatchAndDisplayNotTheCount() {
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(new ItemStack(item, 1, 2));
        state.setCount(99L);
        state.setDisplay3d(true);
        NBTTagCompound settings = state.wallSettings();
        state.setWatched(new ItemStack(item, 1, 5));
        state.setCount(1L);
        state.applyWallSettings(settings);
        assertEquals(
            2,
            state.watched()
                .getItemDamage());
        assertTrue(state.display3d());
        assertFalse(settings.hasKey("Count"));
    }

    @Test
    void fluidWatchIsExclusiveWithTheItemWatch() {
        Fluid water = new Fluid("water");
        StorageMonitorState state = new StorageMonitorState();
        state.setWatched(new ItemStack(item, 1, 0));
        state.setWatchedFluid(TerminalFluidKey.of(water));
        assertTrue(state.fluidMode());
        assertFalse(state.hasWatched());
        assertEquals(
            water,
            state.watchedFluid()
                .getFluid());
        state.setWatched(new ItemStack(item, 1, 0));
        assertFalse(state.fluidMode());
        assertTrue(state.hasWatched());
    }

    @Test
    void fluidAmountUsesMillibucketsAndBucketsAsInTheOriginal() {
        assertEquals("999 mB", MonitorNumbers.fluidAmount(999L));
        assertEquals("1 B", MonitorNumbers.fluidAmount(1000L));
        assertEquals("1.50 B", MonitorNumbers.fluidAmount(1500L));
        assertEquals("10.0 B", MonitorNumbers.fluidAmount(10000L));
        assertEquals("100 B", MonitorNumbers.fluidAmount(100000L));
        assertEquals("100K B", MonitorNumbers.fluidAmount(100000000L));
        assertEquals("100M B", MonitorNumbers.fluidAmount(100000000000L));
    }
}
