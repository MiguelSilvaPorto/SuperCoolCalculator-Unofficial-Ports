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
        VaultContentWriter.forget();
        VaultContentClaims.clear();
    }

    private File worldDirectory() {
        return temp.resolve("world")
            .toFile();
    }

    private static File fileOf(File world, TileEntityVaultStorage vault) {
        return VaultContentFiles
            .file(new File(world, VaultContentFiles.DIRECTORY), vault.contentId(), vault.savedVersion());
    }

    private static int files(File world) {
        int files = 0;
        for (String name : new File(world, VaultContentFiles.DIRECTORY).list()) {
            files += name.endsWith(".dat") ? 1 : 0;
        }
        return files;
    }

    private static ItemStack keyStack(Item item, int index) {
        return VaultTestSupport.stack(item, 1, index % 7, "k", index);
    }

    private static void writeOldFormat(File folder, String id, String suffix, long version, Item item)
        throws Exception {
        VaultItemStore store = new VaultItemStore(-1L, null);
        assertEquals(2L * version, store.insertKey(ItemKey.of(keyStack(item, (int) version)), 2L * version, false));
        NBTTagCompound storeTag = new NBTTagCompound();
        store.save(storeTag);
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("format", 1);
        root.setString("id", id);
        root.setLong("version", version);
        root.setTag("store", storeTag);
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new File(folder, id + suffix))) {
            net.minecraft.nbt.CompressedStreamTools.writeCompressed(root, out);
        }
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
        File main = fileOf(dir, vault);
        assertTrue(main.isFile() && main.length() > 0L);
        long size = main.length();

        // Saving an unchanged vault must not write a file again.
        vault.writeToNBT(new NBTTagCompound());
        assertEquals(1, files(dir), "unchanged vault wrote another file");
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
        File main = fileOf(dir, migrated);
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
    void aLargeFluidVaultLeavesTheChunkAndReloadsFromItsFile() {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        StorageTier tier = StorageTier.SINGULARITY;
        BlockVaultStorage block = VaultStorage.block(VaultKind.FLUID, tier);
        TileEntityFluidVault vault = new TileEntityFluidVault(tier, VaultTestFluids.FACTORY);
        world.put(0, 0, 0, block, vault);
        for (int i = 0; i < LARGE; i++) {
            assertEquals(
                5L,
                vault.fluidStore()
                    .fillKey(
                        VaultTestFluids.key(i % 2 == 0 ? VaultTestFluids.WATER : VaultTestFluids.LAVA, i),
                        5L,
                        false));
        }
        NBTTagCompound tag = new NBTTagCompound();
        vault.writeToNBT(tag);
        assertFalse(tag.hasKey("store"), "a large fluid vault must not travel inside the chunk tag");
        assertTrue(tag.hasKey("storeId", 8));
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        assertTrue(
            VaultContentFiles.file(folder, tag.getString("storeId"), tag.getLong("storeVersion"))
                .isFile());

        VaultBlockWorld reloadedWorld = VaultBlockWorld.create(dir);
        TileEntityFluidVault reloaded = new TileEntityFluidVault(tier, VaultTestFluids.FACTORY);
        reloadedWorld.put(0, 0, 0, block, reloaded);
        reloaded.readFromNBT(tag);
        assertFalse(reloaded.storeDamaged());
        assertEquals(LARGE * 5L, reloaded.totalAmount());
        assertEquals(
            5L,
            reloaded.fluidStore()
                .amountOf(VaultTestFluids.key(VaultTestFluids.WATER, 0)));
        NBTTagCompound again = new NBTTagCompound();
        reloaded.writeToNBT(again);
        assertFalse(again.hasKey("store"));
        assertEquals(tag.getString("storeId"), again.getString("storeId"));
    }

    @Test
    void aLargeFluidVaultDropsAndPlacesTheReferenceToItsFile() {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        StorageTier tier = StorageTier.SINGULARITY;
        BlockVaultStorage block = VaultStorage.block(VaultKind.FLUID, tier);
        TileEntityFluidVault vault = new TileEntityFluidVault(tier, VaultTestFluids.FACTORY);
        world.put(0, 0, 0, block, vault);
        for (int i = 0; i < LARGE; i++) {
            vault.fluidStore()
                .fillKey(VaultTestFluids.key(VaultTestFluids.WATER, i), 3L, false);
        }
        List<ItemStack> drops = VaultStorage.dropStacks(block, vault);
        assertEquals(1, drops.size());
        NBTTagCompound blockTag = drops.get(0).stackTagCompound.getCompoundTag("BlockEntityTag");
        assertFalse(blockTag.hasKey("store"), "the fluid contents must not travel in the item");
        assertTrue(blockTag.hasKey("storeId", 8));
        assertTrue(
            VaultContentFiles
                .file(
                    new File(dir, VaultContentFiles.DIRECTORY),
                    blockTag.getString("storeId"),
                    blockTag.getLong("storeVersion"))
                .isFile());

        VaultBlockWorld placedWorld = VaultBlockWorld.create(dir);
        TileEntityFluidVault placed = new TileEntityFluidVault(tier, VaultTestFluids.FACTORY);
        placedWorld.put(0, 0, 0, block, placed);
        assertTrue(VaultStorage.applyItemStore(drops.get(0), placed));
        assertFalse(placed.storeDamaged());
        assertEquals(LARGE * 3L, placed.totalAmount());
    }

    @Test
    void anOldInlineFluidVaultMovesOverWithoutLoss() {
        File dir = worldDirectory();
        VaultFluidStore old = new VaultFluidStore(-1, -1, null, VaultTestFluids.FACTORY);
        for (int i = 0; i < LARGE; i++) {
            old.fillKey(VaultTestFluids.key(i % 2 == 0 ? VaultTestFluids.WATER : VaultTestFluids.LAVA, i), 5L, false);
        }
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setString("tier", StorageTier.SINGULARITY.id());
        legacy.setTag("Connector", new NBTTagCompound());
        NBTTagCompound storeTag = new NBTTagCompound();
        old.save(storeTag);
        legacy.setTag("store", storeTag);

        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityFluidVault migrated = new TileEntityFluidVault(StorageTier.SINGULARITY, VaultTestFluids.FACTORY);
        world.put(0, 0, 0, VaultStorage.block(VaultKind.FLUID, StorageTier.SINGULARITY), migrated);
        migrated.readFromNBT(legacy);
        assertFalse(migrated.storeDamaged());
        assertEquals(LARGE * 5L, migrated.totalAmount());
        assertNotNull(migrated.contentId());
        assertTrue(fileOf(dir, migrated).isFile());

        NBTTagCompound next = new NBTTagCompound();
        migrated.writeToNBT(next);
        assertFalse(next.hasKey("store"), "the chunk must drop the inline fluid store after the move");
        assertTrue(next.hasKey("storeId", 8));

        VaultBlockWorld restartWorld = VaultBlockWorld.create(dir);
        TileEntityFluidVault reloaded = new TileEntityFluidVault(StorageTier.SINGULARITY, VaultTestFluids.FACTORY);
        restartWorld.put(0, 0, 0, VaultStorage.block(VaultKind.FLUID, StorageTier.SINGULARITY), reloaded);
        reloaded.readFromNBT(next);
        assertEquals(LARGE * 5L, reloaded.totalAmount());
    }

    @Test
    void oldInlineFluidAndEnergyVaultsStillOpenAndStayInlineWhenSmall() {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);

        VaultFluidStore oldFluidStore = new VaultFluidStore(6, 8000, null, VaultTestFluids.FACTORY);
        oldFluidStore.fillKey(VaultTestFluids.key(VaultTestFluids.WATER, 4), 7000L, false);
        oldFluidStore.fillKey(VaultTestFluids.key(VaultTestFluids.LAVA, -1), 1000L, false);
        NBTTagCompound oldFluid = new NBTTagCompound();
        oldFluid.setString("tier", StorageTier.RED_DWARF.id());
        oldFluid.setTag("Connector", new NBTTagCompound());
        NBTTagCompound fluidStoreTag = new NBTTagCompound();
        oldFluidStore.save(fluidStoreTag);
        oldFluid.setTag("store", fluidStoreTag);
        TileEntityFluidVault fluid = new TileEntityFluidVault(StorageTier.RED_DWARF, VaultTestFluids.FACTORY);
        world.put(0, 0, 0, VaultStorage.block(VaultKind.FLUID, StorageTier.RED_DWARF), fluid);
        fluid.readFromNBT(oldFluid);
        assertEquals(8000L, fluid.totalAmount());
        assertEquals(
            7000L,
            fluid.fluidStore()
                .amountOf(VaultTestFluids.key(VaultTestFluids.WATER, 4)));
        NBTTagCompound fluidWritten = new NBTTagCompound();
        fluid.writeToNBT(fluidWritten);
        assertTrue(fluidWritten.hasKey("store"));

        NBTTagCompound oldEnergy = new NBTTagCompound();
        oldEnergy.setString("tier", StorageTier.BASIC.id());
        oldEnergy.setTag("Connector", new NBTTagCompound());
        NBTTagCompound energyStore = new NBTTagCompound();
        energyStore.setLong("fe", 4321L);
        oldEnergy.setTag("store", energyStore);
        TileEntityEnergyVault energy = new TileEntityEnergyVault(StorageTier.BASIC);
        world.put(1, 0, 0, VaultStorage.block(VaultKind.ENERGY, StorageTier.BASIC), energy);
        energy.readFromNBT(oldEnergy);
        assertEquals(4321L, energy.storedExact());
        NBTTagCompound energyWritten = new NBTTagCompound();
        energy.writeToNBT(energyWritten);
        assertTrue(energyWritten.hasKey("store"));
    }

    @Test
    void fluidAndEnergyVaultsObeyTheChunkLimitAndMoveToFiles() {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        VaultContentClaims.chunkBytes(world, 0, 0, VaultContentFiles.CHUNK_LIMIT);

        TileEntityFluidVault fluid = new TileEntityFluidVault(StorageTier.BASIC, VaultTestFluids.FACTORY);
        world.put(0, 0, 0, VaultStorage.block(VaultKind.FLUID, StorageTier.BASIC), fluid);
        fluid.fluidStore()
            .fillKey(VaultTestFluids.key(VaultTestFluids.WATER, -1), 1000L, false);
        NBTTagCompound fluidTag = new NBTTagCompound();
        fluid.writeToNBT(fluidTag);
        assertTrue(fluidTag.hasKey("storeId", 8), "fluid vault over the chunk limit must move to a file");
        assertFalse(fluidTag.hasKey("store"));

        TileEntityEnergyVault energy = new TileEntityEnergyVault(StorageTier.BASIC);
        world.put(1, 0, 0, VaultStorage.block(VaultKind.ENERGY, StorageTier.BASIC), energy);
        energy.giveEnergy(5000L, false);
        NBTTagCompound energyTag = new NBTTagCompound();
        energy.writeToNBT(energyTag);
        assertTrue(energyTag.hasKey("storeId", 8), "energy vault over the chunk limit must move to a file");
        assertFalse(energyTag.hasKey("store"));
    }

    @Test
    void anOldFormatFilePicksTheNearestOlderVersionThenTheNearestNewer() throws Exception {
        File dir = worldDirectory();
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        assertTrue(folder.mkdirs());
        String id = "legacy-vault";
        Item item = VaultTestSupport.item(64);
        writeOldFormat(folder, id, ".dat", 7L, item);
        writeOldFormat(folder, id, ".dat.bak", 6L, item);

        VaultContentFiles.Loaded nearestNewer = VaultContentFiles.load(folder, id, 5L);
        assertNotNull(nearestNewer.store);
        assertTrue(nearestNewer.recovered);
        assertEquals(6L, nearestNewer.version, "the nearest newer old file must win over the newest");

        VaultContentFiles.Loaded nearestOlder = VaultContentFiles.load(folder, id, 8L);
        assertNotNull(nearestOlder.store);
        assertTrue(nearestOlder.recovered);
        assertEquals(7L, nearestOlder.version, "the nearest older old file must be preferred");

        VaultContentFiles.Loaded exact = VaultContentFiles.load(folder, id, 6L);
        assertNotNull(exact.store);
        assertFalse(exact.recovered);
        assertEquals(6L, exact.version);

        writeOldFormat(folder, id, ".dat.bak", 4L, item);
        VaultContentFiles.Loaded olderOverNewer = VaultContentFiles.load(folder, id, 5L);
        assertNotNull(olderOverNewer.store);
        assertEquals(4L, olderOverNewer.version, "an older version is preferred to any newer one");
        assertTrue(new File(folder, id + ".dat").isFile());
        assertTrue(new File(folder, id + ".dat.bak").isFile());
    }

    @Test
    void aVaultThatFitsInlineAgainReturnsToTheChunk() {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        List<ItemStack> stacks = fillLarge(vault);
        NBTTagCompound withFile = new NBTTagCompound();
        vault.writeToNBT(withFile);
        assertTrue(withFile.hasKey("storeId", 8));
        File old = fileOf(dir, vault);
        assertTrue(old.isFile());
        String id = vault.contentId();

        for (ItemStack stack : stacks) {
            assertEquals(2L, vault.extractKey(ItemKey.of(stack), 2L, false));
        }
        assertEquals(0L, vault.stored());
        NBTTagCompound inline = new NBTTagCompound();
        vault.writeToNBT(inline);
        assertFalse(inline.hasKey("storeId"), "a vault that fits inline again must return to the chunk");
        assertTrue(inline.hasKey("store"));
        assertTrue(old.isFile(), "the old file must not be deleted");
        assertTrue(
            VaultContentFiles.file(new File(dir, VaultContentFiles.DIRECTORY), id, withFile.getLong("storeVersion"))
                .isFile());

        VaultBlockWorld restartWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault reloaded = place(restartWorld, 0, 0, 0);
        reloaded.readFromNBT((NBTTagCompound) inline.copy());
        assertFalse(reloaded.damaged());
        assertEquals(0L, reloaded.stored());
    }

    @Test
    void aCutOffFileIsReportedRefusedAndLeftUntouched() throws Exception {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        fillLarge(vault);
        NBTTagCompound tag = new NBTTagCompound();
        vault.writeToNBT(tag);
        File main = fileOf(dir, vault);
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
        File backup = fileOf(dir, vault);
        assertTrue(backup.isFile());

        // Save a second version: the first good file stays beside it.
        vault.insertKey(ItemKey.of(keyStack(item, 999)), 5L, false);
        NBTTagCompound second = new NBTTagCompound();
        vault.writeToNBT(second);
        File main = fileOf(dir, vault);
        assertTrue(main.isFile());
        assertNotEquals(main, backup);
        assertTrue(backup.isFile());
        long firstCount = LARGE * 2L;

        // Crash before the new temp file was moved into place: only the version before and a
        // partial temp file remain.
        Files.delete(main.toPath());
        Files.write(
            new File(
                main.getPath()
                    .replace(".dat", ".tmp")).toPath(),
            new byte[] { 1, 2, 3, 4 });

        VaultBlockWorld crashedWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault recovered = place(crashedWorld, 0, 0, 0);
        recovered.readFromNBT(first);
        assertFalse(recovered.damaged());
        assertEquals(firstCount, recovered.stored(), "last good copy holds the previous saved content");
        assertEquals(2L, recovered.countOf(ItemKey.of(keyStack(item, 7))));
        assertTrue(backup.isFile());

        // A world that refers to the version that is gone gets the nearest older one, and not silently.
        VaultContentFiles.Loaded nearest = VaultContentFiles.load(
            new File(dir, VaultContentFiles.DIRECTORY),
            second.getString("storeId"),
            second.getLong("storeVersion"));
        assertNotNull(nearest.store);
        assertTrue(nearest.recovered);
        assertEquals(first.getLong("storeVersion"), nearest.version);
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

        // The next save writes another file, but the crash happens before the chunk with the new
        // version reaches the region file.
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

        // The chunk on disk still carries the older version; loading must use the matching file,
        // not the newer one that belongs to a chunk save that never committed.
        VaultBlockWorld oldChunkWorld = VaultBlockWorld.create(dir);
        TileEntityItemVault recovered = place(oldChunkWorld, 0, 0, 0);
        recovered.readFromNBT((NBTTagCompound) committed.copy());
        assertFalse(recovered.damaged());
        assertEquals(committedStored, recovered.stored());
        assertEquals(id, recovered.contentId());
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        assertTrue(
            VaultContentFiles.file(folder, id, committed.getLong("storeVersion"))
                .isFile());
        assertTrue(
            VaultContentFiles.file(folder, id, newer.getLong("storeVersion"))
                .isFile());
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
        NBTTagCompound secondTag = new NBTTagCompound();
        second.writeToNBT(secondTag);
        assertNotNull(second.contentId());
        assertNotEquals(firstId, secondTag.getString("storeId"));
        assertEquals(first.stored(), second.stored());
        assertEquals(2L, second.countOf(ItemKey.of(stacks.get(100))));
        assertTrue(fileOf(dir, first).isFile());
        assertTrue(fileOf(dir, second).isFile());

        // Changing one vault must never change the other's file.
        first.insertKey(ItemKey.of(keyStack(VaultTestSupport.item(64), 5000)), 9L, false);
        first.writeToNBT(new NBTTagCompound());
        assertEquals(2L, second.countOf(ItemKey.of(stacks.get(100))));

        // Creative pick block takes settings only: an empty vault, with the source file untouched.
        long storedBefore = first.stored();
        String idBeforePick = first.contentId();
        ItemStack picked = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF)
            .getPickBlock(null, world, 0, 0, 0, null);
        assertNotNull(picked);
        assertEquals(0L, VaultStorage.storedInItem(picked), "picking must not copy the stored contents");
        assertEquals(storedBefore, first.stored(), "picking must not empty the vault");
        assertEquals(idBeforePick, first.contentId(), "picking must not write a new file");
        assertTrue(fileOf(dir, first).isFile());
        assertEquals(2L, first.countOf(ItemKey.of(stacks.get(100))));
        TileEntityItemVault third = place(world, 4, 0, 0);
        assertFalse(VaultStorage.applyItemStore(picked, third), "an empty picked vault has nothing to store");
        assertFalse(third.damaged());
        assertEquals(0L, third.stored(), "a picked vault is empty");
        assertEquals(storedBefore, first.stored());
    }

    @Test
    void breakingAndPlacingAgainTakesAnOwnFileAndLeavesTheOldOne() throws Exception {
        File dir = worldDirectory();
        VaultBlockWorld world = VaultBlockWorld.create(dir);
        TileEntityItemVault vault = place(world, 0, 0, 0);
        List<ItemStack> stacks = fillLarge(vault);
        vault.writeToNBT(new NBTTagCompound());
        String id = vault.contentId();
        File old = fileOf(dir, vault);
        byte[] before = Files.readAllBytes(old.toPath());
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF);
        List<ItemStack> drops = VaultStorage.dropStacks(block, vault);
        assertEquals(1, drops.size(), "an external store drops one reference item, not hundreds of pieces");
        ItemStack drop = drops.get(0);
        assertEquals(LARGE * 2L, VaultStorage.storedInItem(drop));
        vault.invalidate();

        TileEntityItemVault placed = place(world, 3, 0, 0);
        assertTrue(VaultStorage.applyItemStore(drop, placed));
        assertFalse(placed.damaged());
        assertEquals(LARGE * 2L, placed.stored());
        assertEquals(2L, placed.countOf(ItemKey.of(stacks.get(222))));
        assertEquals(1, files(dir), "breaking and placing alone writes nothing");
        placed.insertKey(ItemKey.of(keyStack(VaultTestSupport.item(64), 1)), 5L, false);
        placed.writeToNBT(new NBTTagCompound());
        assertNotEquals(id, placed.contentId(), "the item may still exist, or exist again after a crash");
        assertEquals(2, files(dir));
        assertTrue(Arrays.equals(before, Files.readAllBytes(old.toPath())));
    }
}
