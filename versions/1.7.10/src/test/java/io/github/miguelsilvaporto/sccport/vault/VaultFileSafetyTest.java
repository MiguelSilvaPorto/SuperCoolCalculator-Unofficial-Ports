package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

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
        game.close();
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

    @Test
    void whatWasAddedSinceAFailedWriteIsStillInTheChunk() throws Exception {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        game.saveChunk(0, 0, 0);
        vault.insertKey(key(5000), 77L, false);
        game.blockFolder();
        game.saveChunk(0, 0, 0);
        restart();
        game.heal();
        game.loadChunk(0, 0, 0);
        assertEquals(
            77L,
            game.at(0, 1, 64, 1)
                .countOf(key(5000)));
        assertEquals(
            2L * KINDS + 77L,
            game.at(0, 1, 64, 1)
                .stored());
    }

    @Test
    void breakingWhileNoFileCanBeWrittenDropsEverything() throws Exception {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        game.saveChunk(0, 0, 0);
        vault.insertKey(key(5000), 77L, false);
        game.blockFolder();
        List<ItemStack> drops = game.breakBlock(0, 1, 64, 1);
        long total = 0L;
        for (int i = 0; i < drops.size(); i++) {
            total += game.place(0, 2 + i, 64, 1, drops.get(i))
                .stored();
        }
        game.heal();
        assertEquals(2L * KINDS + 77L, total);
    }

    @Test
    void aBrokenVaultNeverDropsAnItemNamingAFileThatIsNotOnDisk() throws Exception {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        game.saveChunk(0, 0, 0);
        vault.insertKey(key(5000), 77L, false);

        // Keep the writer busy so the break passes the "can write" probe and queues the real write,
        // which then fails because the folder disappears before it runs (disk full / backup tool).
        File slowParent = temp.resolve("slow")
            .toFile();
        File slowReal = new File(slowParent, VaultContentFiles.DIRECTORY);
        assertTrue(slowReal.mkdirs());
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        File slow = new File(slowParent, VaultContentFiles.DIRECTORY) {

            private static final long serialVersionUID = 1L;

            @Override
            public boolean isDirectory() {
                entered.countDown();
                try {
                    if (!release.await(10L, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("slow folder was never released");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                }
                return super.isDirectory();
            }
        };
        VaultItemStore other = new VaultItemStore(-1L, null);
        other.insertKey(key(1), 1L, false);
        VaultContentWriter.submit(slow, "slow", 1L, "0,0,0,0,", other.snapshot(), false);
        assertTrue(entered.await(10L, TimeUnit.SECONDS), "the writer thread was never occupied");

        List<ItemStack> drops;
        try {
            drops = game.breakBlock(0, 1, 64, 1);
            game.blockFolder();
        } finally {
            release.countDown();
        }
        VaultContentWriter.await();
        game.heal();

        for (ItemStack drop : drops) {
            NBTTagCompound blockTag = drop.stackTagCompound == null ? null
                : drop.stackTagCompound.getCompoundTag("BlockEntityTag");
            if (blockTag != null && blockTag.hasKey("storeId", 8)) {
                assertTrue(
                    VaultContentFiles
                        .exists(game.folder(), blockTag.getString("storeId"), blockTag.getLong("storeVersion")),
                    "the item names a vault file that is not on the disk");
            }
        }
        long total = 0L;
        for (int i = 0; i < drops.size(); i++) {
            total += game.place(0, 2 + i, 64, 1, drops.get(i))
                .stored();
        }
        assertEquals(2L * KINDS + 77L, total, "the broken vault lost contents");
    }

    @Test
    void anUpgradeWhileNoFileCanBeWrittenKeepsEverything() throws Exception {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        game.saveChunk(0, 0, 0);
        vault.insertKey(key(5000), 77L, false);
        game.blockFolder();
        NBTTagCompound data = new NBTTagCompound();
        vault.writeToNBT(data);
        TileEntityItemVault upgraded = game.place(0, 1, 64, 1);
        assertTrue(TierUpgrades.copyTileData(vault, upgraded, data));
        assertEquals(2L * KINDS + 77L, upgraded.stored());
        game.heal();
    }

    @Test
    void anOlderItemHoldsWhatItHeldWhenItWasMade() {
        fill(game.place(0, 1, 64, 1), KINDS);
        game.saveChunk(0, 0, 0);
        ItemStack first = game.breakBlock(0, 1, 64, 1)
            .get(0);
        TileEntityItemVault again = game.place(0, 5, 64, 1, first);
        again.insertKey(key(5000), 77L, false);
        again.extractKey(key(3), 2L, false);
        ItemStack second = game.breakBlock(0, 5, 64, 1)
            .get(0);
        // The crash brings back the player as he was saved before he placed the first one.
        restart();
        TileEntityItemVault old = game.place(0, 1, 64, 1, first);
        assertEquals(2L * KINDS, old.stored());
        assertEquals(2L, old.countOf(key(3)));
        assertEquals(0L, old.countOf(key(5000)));
        assertEquals(
            2L * KINDS + 75L,
            game.place(0, 9, 64, 1, second)
                .stored());
    }

    @Test
    void theChunkFindsItsOwnVersionHoweverOftenTheVaultWasWrittenSince() {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        game.saveChunk(0, 0, 0);
        game.toDisk();
        for (int i = 0; i < 12; i++) {
            vault.insertKey(key(5000 + i), 1L, false);
            if (i % 2 == 0) {
                vault.writeToNBT(new NBTTagCompound());
            } else {
                game.saveChunk(0, 0, 0); // queued, but the crash comes before the region file is written
            }
        }
        game.crash();
        game.loadChunk(0, 0, 0);
        assertEquals(
            2L * KINDS,
            game.at(0, 1, 64, 1)
                .stored());
    }

    @Test
    void twoItemsWithOneReferenceNeverWriteOneFile() {
        fill(game.place(0, 1, 64, 1), KINDS);
        game.saveChunk(0, 0, 0);
        ItemStack item = game.breakBlock(0, 1, 64, 1)
            .get(0);
        TileEntityItemVault here = game.place(0, 1, 64, 1, item.copy());
        TileEntityItemVault nether = game.place(-1, 1, 64, 1, item.copy());
        here.insertKey(key(7000), 10L, false);
        nether.insertKey(key(8000), 20L, false);
        game.unloadChunk(0, 0, 0);
        // the third is placed when the first is not loaded any more
        game.place(0, 40, 64, 1, item.copy())
            .insertKey(key(9000), 30L, false);
        game.saveChunk(0, 2, 0);
        game.saveChunk(-1, 0, 0);
        restart();
        game.loadChunk(0, 0, 0);
        game.loadChunk(0, 2, 0);
        game.loadChunk(-1, 0, 0);
        assertEquals(
            10L,
            game.at(0, 1, 64, 1)
                .countOf(key(7000)));
        assertEquals(
            2L * KINDS + 10L,
            game.at(0, 1, 64, 1)
                .stored());
        assertEquals(
            2L * KINDS + 20L,
            game.at(-1, 1, 64, 1)
                .stored());
        assertEquals(
            2L * KINDS + 30L,
            game.at(0, 40, 64, 1)
                .stored());
    }

    @Test
    void aCopyThatFailsKeepsTheOldReferenceAndTheContents() throws Exception {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        NBTTagCompound copied = new NBTTagCompound();
        vault.writeToNBT(copied);
        copied.setInteger("x", 20);
        game.blockFolder();
        TileEntityItemVault second = game.place(0, 20, 64, 1);
        second.readFromNBT(copied);
        assertEquals(0L, second.insertKey(key(1), 1L, false), "a vault without its contents takes nothing");
        game.saveChunk(0, 1, 0);
        restart();
        game.heal();
        game.loadChunk(0, 1, 0);
        assertFalse(
            game.at(0, 20, 64, 1)
                .damaged());
        assertEquals(
            2L * KINDS,
            game.at(0, 20, 64, 1)
                .stored());
    }

    @Test
    void manyVaultsBelowTheOldLimitDoNotStopTheirChunkFromBeingSaved() {
        Random random = new Random(86L);
        long expected = 0L;
        for (int v = 0; v < 24; v++) {
            TileEntityItemVault vault = game.place(0, v % 16, 64, v / 16);
            for (int i = 0; i < 450; i++) {
                ItemStack stack = VaultTestSupport.stack(ITEM, 1, 0, "k", i);
                byte[] noise = new byte[115];
                random.nextBytes(noise);
                stack.stackTagCompound.setByteArray("noise", noise);
                expected += vault.insertKey(ItemKey.of(stack), 3L, false);
            }
        }
        game.saveChunk(0, 0, 0);
        restart();
        game.loadChunk(0, 0, 0);
        long found = 0L;
        for (int v = 0; v < 24; v++) {
            TileEntityItemVault vault = game.at(0, v % 16, 64, v / 16);
            found += vault == null ? 0L : vault.stored();
        }
        assertEquals(expected, found);
    }

    @Test
    void whatIsBeingWrittenOrCannotBeWrittenIsReadFromMemory() throws Exception {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        ItemStack item = game.breakBlock(0, 1, 64, 1)
            .get(0);
        // placed again at once, most likely before the other thread is done
        TileEntityItemVault again = game.place(0, 5, 64, 1, item);
        assertEquals(2L * KINDS, again.stored());
        VaultContentWriter.await();
        assertEquals(0, VaultContentWriter.size());
        restart();
        assertEquals(
            2L * KINDS,
            game.place(0, 5, 64, 1, item)
                .stored());
    }

    @Test
    void awaitWritesAParkedFailedJobWhenTheFolderIsBack() {
        VaultItemStore store = new VaultItemStore(-1L, null);
        store.insertKey(key(1), 5L, false);
        VaultContentWriter.submit(game.folder(), "parked", 4L, "0,0,0,0,", store.snapshot(), true);
        assertFalse(
            VaultContentFiles.file(game.folder(), "parked", 4L)
                .isFile());
        VaultContentWriter.await();
        assertTrue(
            VaultContentFiles.file(game.folder(), "parked", 4L)
                .isFile(),
            "await returned while a failed job was still not on disk");
        assertEquals(0, VaultContentWriter.size());
    }

    @Test
    void savingWaitsForASlowDiskHoweverLongItTakes() {
        VaultItemStore store = new VaultItemStore(-1L, null);
        store.insertKey(key(1), 5L, false);
        File slow = new File(game.folder(), "slow") {

            private static final long serialVersionUID = 1L;

            @Override
            public boolean isDirectory() {
                try {
                    Thread.sleep(11_000L);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return super.isDirectory();
            }
        };
        assertTrue(slow.mkdirs());
        VaultContentWriter.submit(slow, "id", 3L, "0,0,0,0,", store.snapshot(), false);
        VaultContentWriter.await();
        assertTrue(
            VaultContentFiles.file(slow, "id", 3L)
                .isFile(),
            "the chunk would have been saved without the file");
    }

    /** Contents too large for the chunk that cannot be written either: they stay in memory until it works. */
    @Test
    void contentsTooLargeForTheChunkWaitForTheirFile() throws Exception {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        Random random = new Random(5L);
        for (int i = 0; i < 1500; i++) {
            ItemStack stack = VaultTestSupport.stack(ITEM, 1, 0, "k", i);
            byte[] noise = new byte[600];
            random.nextBytes(noise);
            stack.stackTagCompound.setByteArray("noise", noise);
            vault.insertKey(ItemKey.of(stack), 3L, false);
        }
        game.blockFolder();
        game.unloadChunk(0, 0, 0);
        game.toDisk();
        game.loadChunk(0, 0, 0);
        vault = game.at(0, 1, 64, 1);
        assertEquals(4500L, vault.stored(), "loaded again while nothing can be written");
        vault.insertKey(key(1), 9L, false);
        assertEquals(1, VaultContentWriter.size());
        game.unloadChunk(0, 0, 0);
        game.heal();
        VaultContentWriter.again();
        VaultContentWriter.await();
        assertEquals(0, VaultContentWriter.size());
        restart();
        game.loadChunk(0, 0, 0);
        assertEquals(
            4509L,
            game.at(0, 1, 64, 1)
                .stored());
    }

    @Test
    void oldVersionsGoOnlyWhenNothingRefersToThemAnyMore() {
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        fill(vault, KINDS);
        NBTTagCompound carried = null;
        for (int save = 0; save < 60; save++) {
            vault.insertKey(key(5000 + save), 1L, false);
            game.saveChunk(0, 0, 0);
            game.toDisk();
            if (save == 7) {
                carried = new NBTTagCompound();
                vault.writeToNBT(carried);
            }
        }
        int files = 0;
        for (String name : game.folder()
            .list()) {
            files += name.endsWith(".dat") ? 1 : 0;
        }
        assertTrue(files <= 10, files + " files for one vault");
        // a mod that carries blocks brings the vault back somewhere else, long after
        carried.setInteger("x", 100);
        TileEntityItemVault second = (TileEntityItemVault) TileEntity.createAndLoadEntity(carried);
        second.setWorldObj(game.world(0));
        second.validate();
        assertEquals(2L * KINDS + 8L, second.stored());
    }

    @Test
    void breakingFiftyThousandKindsDoesNotStopTheServer() {
        TileEntityItemVault warm = game.place(0, 40, 64, 1);
        fill(warm, KINDS);
        game.breakBlock(0, 40, 64, 1);
        TileEntityItemVault vault = game.place(0, 1, 64, 1);
        for (int i = 0; i < 50_000; i++) {
            ItemStack stack = VaultTestSupport.stack(ITEM, 1, 0, "k", i);
            for (int gene = 0; gene < 13; gene++) {
                stack.stackTagCompound.setString("gene" + gene, "value" + i * 31 % 97 + gene);
            }
            vault.insertKey(ItemKey.of(stack), 7L, false);
        }
        VaultContentWriter.await();
        long best = Long.MAX_VALUE;
        List<ItemStack> drops = null;
        // the best of a few, since other programs may take the processor away
        for (int round = 0; round < 5; round++) {
            vault.insertKey(key(1), 1L, false);
            // The chunk save writes a changed vault synchronously; breaking may do the same, so this
            // measures the reference path once the version is on the disk (the common case).
            vault.writeToNBT(new NBTTagCompound());
            long start = System.nanoTime();
            drops = VaultStorage.dropStacks(VaultSavedGame.block(), vault);
            best = Math.min(best, System.nanoTime() - start);
            VaultContentWriter.await();
        }
        System.out.println("breaking 50,000 kinds: " + best / 1000L + " us");
        assertEquals(1, drops.size());
        assertTrue(best < 50_000_000L, "breaking took " + best / 1_000_000L + " ms");
        restart();
        assertEquals(
            350_005L,
            game.place(0, 1, 64, 1, drops.get(0))
                .stored());
    }
}
