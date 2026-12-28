package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The clean-up touches only what nothing can refer to, and even that is found again. */
class VaultContentCleanerTest {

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
        game.close();
    }

    private TileEntityItemVault filled(int x) {
        TileEntityItemVault vault = game.place(0, x, 64, 1);
        for (int i = 0; i < 600; i++) {
            vault.insertKey(ItemKey.of(VaultTestSupport.stack(ITEM, 1, 0, "k", i)), 2L, false);
        }
        return vault;
    }

    private void save() {
        game.saveChunk(0, 0, 0);
        game.toDisk();
    }

    private int cleanAfterDays(int days) {
        int moved = 0;
        for (String name : game.folder()
            .list()) {
            moved += VaultContentCleaner
                .clean(game.folder(), name, System.currentTimeMillis() + days * 24L * 3600L * 1000L) ? 1 : 0;
        }
        return moved;
    }

    @Test
    void aVaultInTheWorldAndAnItemThatWasNeverPlacedKeepTheirFiles() {
        filled(1);
        filled(2);
        save();
        ItemStack item = game.breakBlock(0, 2, 64, 1)
            .get(0);
        VaultContentWriter.await();
        save();
        game.crash();
        assertEquals(0, cleanAfterDays(4000));
        game.loadChunk(0, 0, 0);
        assertEquals(
            1200L,
            game.at(0, 1, 64, 1)
                .stored());
        assertEquals(
            1200L,
            game.place(0, 5, 64, 1, item)
                .stored());
    }

    @Test
    void theFileOfAPlacedItemGoesAfterThirtyDaysAndComesBackWhenAskedFor() {
        filled(2);
        save();
        ItemStack item = game.breakBlock(0, 2, 64, 1)
            .get(0);
        VaultContentWriter.await();
        game.place(0, 5, 64, 1, item);
        save();
        assertEquals(0, cleanAfterDays(31), "vaults loaded since the start are never touched");
        game.crash();
        assertEquals(0, cleanAfterDays(29));
        assertEquals(1, cleanAfterDays(31));
        String[] old = new File(game.folder(), VaultContentFiles.OLD).list();
        assertTrue(old != null && old.length == 2, "the file and its mark are only put away");
        game.loadChunk(0, 0, 0);
        assertEquals(
            1200L,
            game.at(0, 5, 64, 1)
                .stored());
        TileEntityItemVault again = game.place(0, 9, 64, 1, item);
        assertFalse(again.damaged());
        assertEquals(1200L, again.stored(), "an old player save brought the item back");
    }

    @Test
    void whenTheChunkCannotBeReadNothingGoes() {
        TileEntityItemVault vault = filled(1);
        save();
        vault.insertKey(ItemKey.of(VaultTestSupport.stack(ITEM, 1, 0, "k", 1)), 2L, false);
        save();
        vault.insertKey(ItemKey.of(VaultTestSupport.stack(ITEM, 1, 0, "k", 1)), 2L, false);
        save();
        game.close();
        File region = new File(game.root, "region/r.0.0.mca");
        File away = new File(game.root, "region/away");
        assertTrue(region.renameTo(away));
        assertEquals(0, cleanAfterDays(31));
        game.close();
        assertTrue(away.renameTo(region));
        // three versions: the one in use and the last before it stay
        assertEquals(1, cleanAfterDays(31));
    }
}
