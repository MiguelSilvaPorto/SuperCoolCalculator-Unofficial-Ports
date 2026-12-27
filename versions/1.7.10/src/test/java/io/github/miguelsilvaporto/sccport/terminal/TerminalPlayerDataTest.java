package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class TerminalPlayerDataTest {

    @Test
    void defaultsMissingValuesAndClampsToTheTerminalLimits() {
        assertArrayEquals(new int[] { 9, 6 }, TerminalPlayerData.readLayout(null));
        assertArrayEquals(new int[] { 9, 6 }, TerminalPlayerData.readLayout(new NBTTagCompound()));

        NBTTagCompound low = new NBTTagCompound();
        low.setInteger(TerminalPlayerData.KEY_COLUMNS, 2);
        low.setInteger(TerminalPlayerData.KEY_ROWS, 0);
        assertArrayEquals(new int[] { 9, 3 }, TerminalPlayerData.readLayout(low));

        NBTTagCompound high = new NBTTagCompound();
        high.setInteger(TerminalPlayerData.KEY_COLUMNS, 99);
        high.setInteger(TerminalPlayerData.KEY_ROWS, 99);
        assertArrayEquals(new int[] { 18, 18 }, TerminalPlayerData.readLayout(high));
    }

    @Test
    void writesInsidePlayerPersistedAndDropsTheOldTopLevelKey() {
        NBTTagCompound data = new NBTTagCompound();
        TerminalPlayerData.writeLayout(data, 14, 10);
        assertFalse(data.hasKey(TerminalPlayerData.KEY_COLUMNS));
        assertFalse(data.hasKey(TerminalPlayerData.KEY_ROWS));
        assertTrue(data.hasKey(TerminalPlayerData.PERSISTED_TAG));
        NBTTagCompound box = data.getCompoundTag(TerminalPlayerData.PERSISTED_TAG);
        assertTrue(box.hasKey(TerminalPlayerData.KEY_COLUMNS));
        assertTrue(box.hasKey(TerminalPlayerData.KEY_ROWS));
        assertArrayEquals(new int[] { 14, 10 }, TerminalPlayerData.readLayout(data));

        data.setInteger(TerminalPlayerData.KEY_COLUMNS, 9);
        data.setInteger(TerminalPlayerData.KEY_ROWS, 6);
        assertArrayEquals(
            new int[] { 14, 10 },
            TerminalPlayerData.readLayout(data),
            "values inside PlayerPersisted win over stale top level ones");
        TerminalPlayerData.writeLayout(data, 12, 8);
        assertFalse(data.hasKey(TerminalPlayerData.KEY_COLUMNS));
        assertFalse(data.hasKey(TerminalPlayerData.KEY_ROWS));
        assertArrayEquals(new int[] { 12, 8 }, TerminalPlayerData.readLayout(data));
    }

    @Test
    void readsLegacyTopLevelLayoutAndSurvivesRespawnCopy() {
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setInteger(TerminalPlayerData.KEY_COLUMNS, 16);
        legacy.setInteger(TerminalPlayerData.KEY_ROWS, 12);
        assertArrayEquals(new int[] { 16, 12 }, TerminalPlayerData.readLayout(legacy));

        NBTTagCompound box = new NBTTagCompound();
        TerminalPlayerData.writeLayout(box, 16, 12);
        NBTTagCompound respawned = new NBTTagCompound();
        if (box.hasKey(TerminalPlayerData.PERSISTED_TAG)) {
            respawned.setTag(
                TerminalPlayerData.PERSISTED_TAG,
                box.getCompoundTag(TerminalPlayerData.PERSISTED_TAG)
                    .copy());
        }
        assertArrayEquals(new int[] { 16, 12 }, TerminalPlayerData.readLayout(respawned));
    }
}
