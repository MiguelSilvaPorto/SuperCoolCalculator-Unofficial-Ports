package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Path;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The file of a vault never loses, doubles or locks anything: the calls and the region files of the real game. */
class VaultFileSafetyTest {

    private static final int KINDS = 600;
    private static final Item ITEM = VaultTestSupport.item(64);

    @TempDir
    Path temp;
    private VaultSavedGame game;

    @BeforeEach
    void start() {
        game = new VaultSavedGame(
            temp.resolve("world")
                .toFile());
        game.crash();
    }

    @AfterEach
    void stop() {
        game.crash();
    }

    private static ItemKey key(int kind) {
        return ItemKey.of(VaultTestSupport.stack(ITEM, 1, 0, "k", kind));
    }

    private static void fill(TileEntityItemVault vault, int kinds) {
        for (int i = 0; i < kinds; i++) {
            assertEquals(2L, vault.insertKey(key(i), 2L, false));
        }
    }

    private void restart() {
        game.toDisk();
        game.crash();
    }

    @Test
    void aLargeVaultSurvivesTheRestartOfTheWorld() {
        fill(game.place(0, 1, 64, 1), KINDS);
        for (int round = 0; round < 3; round++) {
            game.saveChunk(0, 0, 0);
            restart();
            game.loadChunk(0, 0, 0);
            TileEntityItemVault vault = game.at(0, 1, 64, 1);
            assertFalse(vault.damaged(), "locked after restart " + round);
            assertEquals(2L * KINDS, vault.stored(), "restart " + round);
        }
    }

    @Test
    void withoutAWorldTheReferenceIsWrittenBackUnchanged() {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        NBTTagCompound saved = new NBTTagCompound();
        vault.writeToNBT(saved);
        TileEntityItemVault carried = (TileEntityItemVault) TileEntity.createAndLoadEntity(saved);
        assertFalse(carried.emptyStore());
        assertEquals(0L, carried.insertKey(key(1), 1L, false), "nobody may work with contents not read yet");
        NBTTagCompound again = new NBTTagCompound();
        carried.writeToNBT(again);
        assertEquals(saved, again);
    }
}
