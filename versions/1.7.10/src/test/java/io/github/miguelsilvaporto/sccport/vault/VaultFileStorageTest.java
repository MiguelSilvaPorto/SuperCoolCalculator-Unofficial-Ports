package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** Large vaults live in a safe per-world file: migration, damage, backup and no shared content. */
class VaultFileStorageTest {

    private static final int LARGE = 600;

    @TempDir
    Path temp;

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @BeforeEach
    void resetClaims() {
        VaultContentClaims.clear();
    }

    private File worldDirectory() {
        return temp.resolve("world")
            .toFile();
    }

    private static ItemStack keyStack(Item item, int index) {
        return VaultTestSupport.stack(item, 1, index % 7, "k", index);
    }

    private static List<ItemStack> fillLarge(TileEntityItemVault vault) {
        Item[] items = new Item[6];
        for (int i = 0; i < items.length; i++) {
            items[i] = VaultTestSupport.item(64);
        }
        ItemStack[] stacks = new ItemStack[LARGE];
        for (int i = 0; i < LARGE; i++) {
            stacks[i] = keyStack(items[i % items.length], i);
            assertEquals(2L, vault.insertKey(ItemKey.of(stacks[i]), 2L, false));
        }
        return Arrays.asList(stacks);
    }

    private static TileEntityItemVault place(VaultBlockWorld world, int x, int y, int z) {
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF);
        TileEntityItemVault tile = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        world.put(x, y, z, block, tile);
        return tile;
    }

    @Test
    void largeVaultMovesToItsOwnFileOnceAndReloadsFromTheWorldDirectory() throws Exception {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        List<ItemStack> stacks = fillLarge(vault);
        assertEquals(
            LARGE,
            vault.itemStore()
                .types());

        NBTTagCompound tag = new NBTTagCompound();
        vault.writeToNBT(tag);
        assertFalse(tag.hasKey("store"), "large store must not travel inside the chunk tag");
        assertTrue(tag.hasKey("storeId", 8));
        String id = vault.contentId();
        assertNotNull(id);
        File main = new File(new File(dir, VaultContentFiles.DIRECTORY), id + ".dat");
        assertTrue(main.isFile() && main.length() > 0L);
        long size = main.length();

        // Saving an unchanged vault must not write the file again (no backup would be created).
        vault.writeToNBT(new NBTTagCompound());
        assertFalse(new File(main.getPath() + ".bak").exists(), "unchanged vault rewrote its file");
        assertEquals(size, main.length());

        // Simulated restart with the same world directory: the chunk carries only the reference.
        VaultBlockWorld reloadedWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault reloaded = place(reloadedWorld, 0, 0, 0);
        reloaded.readFromNBT(tag);
        assertFalse(reloaded.damaged());
        assertEquals(
            LARGE,
            reloaded.itemStore()
                .types());
        assertEquals(LARGE * 2L, reloaded.stored());
        assertEquals(2L, reloaded.countOf(ItemKey.of(stacks.get(321))));
        NBTTagCompound after = new NBTTagCompound();
        reloaded.writeToNBT(after);
        assertFalse(after.hasKey("store"));
        assertEquals(id, after.getString("storeId"));
    }

    @Test
    void anInlineChunkStoreIsMovedOverOnceWithoutLoss() {
        File dir = worldDirectory();
        VaultBlockWorld sourceWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault source = place(sourceWorld, 0, 0, 0);
        List<ItemStack> stacks = fillLarge(source);
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setString("tier", StorageTier.RED_DWARF.id());
        legacy.setTag("Connector", new NBTTagCompound());
        NBTTagCompound storeTag = new NBTTagCompound();
        source.itemStore()
            .save(storeTag);
        legacy.setTag("store", storeTag);

        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault migrated = place(world, 0, 0, 0);
        migrated.readFromNBT(legacy);
        assertEquals(
            LARGE,
            migrated.itemStore()
                .types());
        assertFalse(migrated.damaged());
        assertNotNull(migrated.contentId());
        File main = new File(new File(dir, VaultContentFiles.DIRECTORY), migrated.contentId() + ".dat");
        assertTrue(main.isFile());

        NBTTagCompound nextChunk = new NBTTagCompound();
        migrated.writeToNBT(nextChunk);
        assertFalse(nextChunk.hasKey("store"), "chunk must drop the inline store after the move");
        assertTrue(nextChunk.hasKey("storeId", 8));

        VaultBlockWorld restartWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault reloaded = place(restartWorld, 0, 0, 0);
        reloaded.readFromNBT(nextChunk);
        assertEquals(LARGE * 2L, reloaded.stored());
        assertEquals(2L, reloaded.countOf(ItemKey.of(stacks.get(17))));
    }

    @Test
    void aCutOffFileIsReportedRefusedAndLeftUntouched() throws Exception {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        fillLarge(vault);
        NBTTagCompound tag = new NBTTagCompound();
        vault.writeToNBT(tag);
        File main = new File(new File(dir, VaultContentFiles.DIRECTORY), vault.contentId() + ".dat");
        byte[] whole = Files.readAllBytes(main.toPath());
        byte[] cut = Arrays.copyOf(whole, Math.max(1, whole.length / 2));
        Files.write(main.toPath(), cut);

        VaultBlockWorld brokenWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault broken = place(brokenWorld, 0, 0, 0);
        broken.readFromNBT(tag);
        assertTrue(broken.damaged());
        assertTrue(
            broken.itemStore()
                .isDamaged());
        assertEquals(0L, broken.stored());
        assertEquals(0L, broken.insertKey(ItemKey.of(keyStack(VaultTestSupport.item(64), 1)), 5L, false));
        assertEquals(0L, broken.extractKey(ItemKey.of(keyStack(VaultTestSupport.item(64), 2)), 1L, false));

        NBTTagCompound saved = new NBTTagCompound();
        broken.writeToNBT(saved);
        assertTrue(saved.getBoolean("storeDamaged"));
        assertFalse(saved.hasKey("store"));
        assertTrue(
            Arrays.equals(cut, Files.readAllBytes(main.toPath())),
            "damaged file must not be deleted or changed");
    }

    @Test
    void lastGoodBackupSurvivesACrashBetweenSaves() throws Exception {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        Item item = VaultTestSupport.item(64);
        for (int i = 0; i < LARGE; i++) {
            vault.insertKey(ItemKey.of(keyStack(item, i)), 2L, false);
        }
        NBTTagCompound first = new NBTTagCompound();
        vault.writeToNBT(first);
        String id = vault.contentId();
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        File main = new File(folder, id + ".dat");
        File backup = new File(folder, id + ".dat.bak");
        assertTrue(main.isFile());
        assertFalse(backup.exists());

        // Save a second version: the first good file becomes the backup.
        vault.insertKey(ItemKey.of(keyStack(item, 999)), 5L, false);
        vault.writeToNBT(new NBTTagCompound());
        assertTrue(backup.isFile());
        long firstCount = LARGE * 2L;

        // Crash between moving the old main to backup and moving the new temp file into place:
        // the main file is gone, the backup and a partial temp file remain.
        Files.delete(main.toPath());
        Files.write(new File(folder, id + ".dat.tmp").toPath(), new byte[] { 1, 2, 3, 4 });

        VaultBlockWorld crashedWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault recovered = place(crashedWorld, 0, 0, 0);
        recovered.readFromNBT(first);
        assertFalse(recovered.damaged());
        assertEquals(firstCount, recovered.stored(), "last good copy holds the previous saved content");
        assertEquals(2L, recovered.countOf(ItemKey.of(keyStack(item, 7))));
        // The good backup is copied back to main on recovery, so the next save keeps a good backup.
        assertTrue(main.isFile() && main.length() > 0L);
        assertTrue(backup.isFile());
    }

    @Test
    void crashAfterReplacingTheFileButBeforeTheChunkSaveUsesTheMatchingBackup() {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        Item item = VaultTestSupport.item(64);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        for (int i = 0; i < LARGE; i++) {
            vault.insertKey(ItemKey.of(keyStack(item, i)), 2L, false);
        }
        NBTTagCompound committed = new NBTTagCompound();
        vault.writeToNBT(committed);
        long committedStored = vault.stored();
        String id = vault.contentId();
        assertTrue(committed.getLong("storeVersion") > 0L);

        // The next save replaces the external file and moves the old one to .bak, but the crash
        // happens before the chunk with the new version reaches the region file.
        vault.insertKey(ItemKey.of(keyStack(item, 999)), 5L, false);
        long newerStored = vault.stored();
        NBTTagCompound newer = new NBTTagCompound();
        vault.writeToNBT(newer);
        assertTrue(newer.getLong("storeVersion") > committed.getLong("storeVersion"));
        vault.invalidate();

        // A chunk that did commit the newer version reads the newer main file.
        VaultBlockWorld newChunkWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault fresh = place(newChunkWorld, 0, 0, 0);
        fresh.readFromNBT((NBTTagCompound) newer.copy());
        assertFalse(fresh.damaged());
        assertEquals(newerStored, fresh.stored());
        assertEquals(id, fresh.contentId());
        fresh.invalidate();

        // The chunk on disk still carries the older version; loading must use the matching backup,
        // not the newer main file that belongs to a chunk save that never committed. The uncommitted
        // newer file is rolled back to the backup just like an uncommitted chest save.
        VaultBlockWorld oldChunkWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault recovered = place(oldChunkWorld, 0, 0, 0);
        recovered.readFromNBT((NBTTagCompound) committed.copy());
        assertFalse(recovered.damaged());
        assertEquals(committedStored, recovered.stored());
        assertEquals(id, recovered.contentId());
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        assertTrue(new File(folder, id + ".dat").isFile());
        assertTrue(new File(folder, id + ".dat.bak").isFile());
    }

    @Test
    void noTwoVaultsShareTheSameContentAfterPickBlockOrCopiedTag() throws Exception {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault first = place(world, 0, 0, 0);
        List<ItemStack> stacks = fillLarge(first);
        NBTTagCompound tag = new NBTTagCompound();
        first.writeToNBT(tag);
        String firstId = first.contentId();
        assertNotNull(firstId);

        // World edit / copied chunk tag at another position in the same world.
        TileEntityItemVault second = place(world, 2, 0, 0);
        second.readFromNBT((NBTTagCompound) tag.copy());
        assertFalse(second.damaged());
        assertNotEquals(firstId, second.contentId());
        assertEquals(first.stored(), second.stored());
        assertEquals(2L, second.countOf(ItemKey.of(stacks.get(100))));
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        assertTrue(new File(folder, first.contentId() + ".dat").isFile());
        assertTrue(new File(folder, second.contentId() + ".dat").isFile());

        // Changing one vault must never change the other's file.
        first.insertKey(ItemKey.of(keyStack(VaultTestSupport.item(64), 5000)), 9L, false);
        first.writeToNBT(new NBTTagCompound());
        assertEquals(2L, second.countOf(ItemKey.of(stacks.get(100))));

        // Creative pick block copies the content to an independent tile and leaves the original.
        long storedBefore = first.stored();
        ItemStack picked = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF)
            .getPickBlock(null, world, 0, 0, 0, null);
        assertNotNull(picked);
        assertEquals(storedBefore, VaultStorage.storedInItem(picked));
        assertEquals(storedBefore, first.stored(), "picking must not empty the vault");
        TileEntityItemVault third = place(world, 4, 0, 0);
        assertTrue(VaultStorage.applyItemStore(picked, third));
        assertFalse(third.damaged());
        assertNotEquals(first.contentId(), third.contentId());
        assertEquals(storedBefore, third.stored());
    }

    @Test
    void breakingAndPlacingAgainFollowsTheSameFile() {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        List<ItemStack> stacks = fillLarge(vault);
        vault.writeToNBT(new NBTTagCompound());
        String id = vault.contentId();
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF);
        List<ItemStack> drops = VaultStorage.dropStacks(block, vault);
        assertEquals(1, drops.size(), "an external store drops one reference item, not hundreds of pieces");
        ItemStack drop = drops.get(0);
        assertEquals(LARGE * 2L, VaultStorage.storedInItem(drop));
        vault.invalidate();

        TileEntityItemVault placed = place(world, 3, 0, 0);
        assertTrue(VaultStorage.applyItemStore(drop, placed));
        assertFalse(placed.damaged());
        assertEquals(id, placed.contentId(), "the same file follows the broken and placed block");
        assertEquals(LARGE * 2L, placed.stored());
        assertEquals(2L, placed.countOf(ItemKey.of(stacks.get(222))));
        File main = new File(new File(dir, VaultContentFiles.DIRECTORY), id + ".dat");
        assertTrue(main.isFile());
        File[] files = new File(dir, VaultContentFiles.DIRECTORY).listFiles();
        assertNotNull(files);
        int vaults = 0;
        for (File file : files) {
            if (file.getName()
                .endsWith(".dat")) {
                vaults++;
            }
        }
        assertEquals(1, vaults);
    }
}
