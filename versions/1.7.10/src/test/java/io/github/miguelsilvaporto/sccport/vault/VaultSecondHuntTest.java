package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

/** Second attack on the five vault repairs and on the new file-backed fluid, energy and cleaner paths. */
class VaultSecondHuntTest {

    private static final Item ITEM = VaultTestSupport.item(64);

    @TempDir
    Path temp;

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @BeforeEach
    void reset() {
        VaultContentWriter.forget();
        VaultContentClaims.clear();
    }

    private static ItemKey key(int kind) {
        return ItemKey.of(VaultTestSupport.stack(ITEM, 1, 0, "k", kind));
    }

    private static ItemStack noisyStack(int kind, int bytes, Random random) {
        ItemStack stack = VaultTestSupport.stack(ITEM, 1, 0, "k", kind);
        byte[] noise = new byte[bytes];
        random.nextBytes(noise);
        stack.stackTagCompound.setByteArray("noise", noise);
        return stack;
    }

    private static void writeOldFormat(File folder, String id, String suffix, long version, int kinds)
        throws Exception {
        VaultItemStore store = new VaultItemStore(-1L, null);
        for (int i = 0; i < kinds; i++) {
            store.insertKey(key(i), 2L, false);
        }
        NBTTagCompound storeTag = new NBTTagCompound();
        store.save(storeTag);
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("format", 1);
        root.setString("id", id);
        root.setLong("version", version);
        root.setTag("store", storeTag);
        try (FileOutputStream out = new FileOutputStream(new File(folder, id + suffix))) {
            CompressedStreamTools.writeCompressed(root, out);
        }
    }

    private static void copyFolder(final Path from, final Path to) throws Exception {
        Files.walkFileTree(from, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes)
                throws java.io.IOException {
                Files.createDirectories(to.resolve(from.relativize(folder)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws java.io.IOException {
                Files.copy(
                    file,
                    to.resolve(from.relativize(file)),
                    StandardCopyOption.COPY_ATTRIBUTES,
                    StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private int moveAllFilesOneMonthLater(VaultSavedGame game) {
        int moved = 0;
        String[] names = game.folder()
            .list();
        if (names == null) {
            return 0;
        }
        long now = System.currentTimeMillis() + VaultContentCleaner.AGE_MILLIS + 60_000L;
        for (String name : names) {
            moved += VaultContentCleaner.clean(game.folder(), name, now) ? 1 : 0;
        }
        return moved;
    }

    // ---- hole 1: a broken vault never names a missing file ------------------------------------------------

    @Test
    void breakingWhileTheDiskCannotBeWrittenDropsEverythingInline() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole1")
                .toFile());
        game.crash();
        try {
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            for (int i = 0; i < 600; i++) {
                assertEquals(2L, vault.insertKey(key(i), 2L, false));
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            vault = game.at(0, 1, 64, 1);
            assertEquals(77L, vault.insertKey(key(5000), 77L, false));
            game.blockFolder();
            List<ItemStack> drops = game.breakBlock(0, 1, 64, 1);
            game.heal();
            long total = 0L;
            int x = 2;
            for (ItemStack drop : drops) {
                NBTTagCompound blockTag = drop.stackTagCompound == null ? null
                    : drop.stackTagCompound.getCompoundTag("BlockEntityTag");
                if (blockTag != null && blockTag.hasKey("storeId", 8)) {
                    assertTrue(
                        VaultContentFiles
                            .exists(game.folder(), blockTag.getString("storeId"), blockTag.getLong("storeVersion")),
                        "the item names a file that is not on the disk");
                }
                total += game.place(0, x++, 64, 1, drop)
                    .stored();
            }
            assertEquals(1277L, total, "the broken vault lost or doubled contents");
        } finally {
            game.close();
        }
    }

    @Test
    void breakingALargeFluidVaultWhileTheDiskFailsDropsEveryPartInline() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole1-fluid")
                .toFile());
        game.crash();
        try {
            TileEntityFluidVault vault = (TileEntityFluidVault) game.placeVault(0, 1, 64, 1, VaultKind.FLUID);
            for (int i = 0; i < 600; i++) {
                vault.fluidStore()
                    .fillKey(
                        VaultTestFluids.key(i % 2 == 0 ? VaultTestFluids.WATER : VaultTestFluids.LAVA, i),
                        5L,
                        false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            vault = (TileEntityFluidVault) game.vaultAt(0, 1, 64, 1);
            FluidKey extra = VaultTestFluids.key(VaultTestFluids.WATER, 9999);
            assertEquals(
                9L,
                vault.fluidStore()
                    .fillKey(extra, 9L, false));
            game.blockFolder();
            List<ItemStack> drops = game.breakBlock(0, 1, 64, 1, VaultKind.FLUID);
            game.heal();
            long total = 0L;
            int x = 2;
            for (ItemStack drop : drops) {
                NBTTagCompound blockTag = drop.stackTagCompound.getCompoundTag("BlockEntityTag");
                assertFalse(blockTag.hasKey("storeId", 8), "a failed write must not name a file");
                TileEntityFluidVault placed = (TileEntityFluidVault) game.place(0, x++, 64, 1, VaultKind.FLUID, drop);
                assertFalse(placed.damaged());
                total += placed.totalAmount();
            }
            assertEquals(3009L, total, "the broken fluid vault lost or doubled contents");
        } finally {
            game.close();
        }
    }

    @Test
    void breakingAFileBackedVaultAfterItsFileWasPutAwayStillGivesTheContents() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole1-old")
                .toFile());
        game.crash();
        try {
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            for (int i = 0; i < 600; i++) {
                vault.insertKey(key(i), 2L, false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            // Move the referenced file into scc_vault/old, as the cleaner does after 30 days.
            File folder = game.folder();
            File main = VaultContentFiles.file(folder, vault.contentId(), vault.savedVersion());
            File old = new File(folder, VaultContentFiles.OLD + "/" + main.getName());
            assertTrue(
                old.getParentFile()
                    .mkdirs());
            assertTrue(main.renameTo(old), "could not move the file to old");
            game.crash();
            game.loadChunk(0, 0, 0);
            vault = game.at(0, 1, 64, 1);
            assertFalse(vault.damaged(), "a file in old must still be found");
            assertEquals(1200L, vault.stored());
        } finally {
            game.close();
        }
    }

    // ---- hole 2: fluid and energy vaults in files ----------------------------------------------------------

    @Test
    void fluidVaultWith1600NbtKindsLeavesTheChunkAndReloads() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole2-fluid")
                .toFile());
        game.crash();
        try {
            TileEntityFluidVault vault = (TileEntityFluidVault) game.placeVault(0, 1, 64, 1, VaultKind.FLUID);
            for (int i = 0; i < 1600; i++) {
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
            assertFalse(tag.hasKey("store"), "a large fluid vault must not stay inline in the chunk");
            assertTrue(tag.hasKey("storeId", 8));
            assertTrue(
                VaultContentFiles.file(game.folder(), tag.getString("storeId"), tag.getLong("storeVersion"))
                    .isFile());
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.crash();
            game.loadChunk(0, 0, 0);
            TileEntityFluidVault reloaded = (TileEntityFluidVault) game.vaultAt(0, 1, 64, 1);
            assertFalse(reloaded.damaged(), "the reloaded fluid vault is locked");
            assertEquals(8000L, reloaded.totalAmount());
            assertEquals(
                1600,
                reloaded.fluidStore()
                    .kinds());
        } finally {
            game.close();
        }
    }

    @Test
    void oldInlineFluidAndEnergyVaultsMigrateAndComeBackInline() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole2-old")
                .toFile());
        game.crash();
        try {
            VaultFluidStore oldFluid = new VaultFluidStore(-1, -1, null, VaultTestFluids.FACTORY);
            for (int i = 0; i < 600; i++) {
                oldFluid.fillKey(
                    VaultTestFluids.key(i % 2 == 0 ? VaultTestFluids.WATER : VaultTestFluids.LAVA, i),
                    5L,
                    false);
            }
            NBTTagCompound fluidTag = new NBTTagCompound();
            fluidTag.setString("tier", StorageTier.SINGULARITY.id());
            fluidTag.setTag("Connector", new NBTTagCompound());
            NBTTagCompound fluidStore = new NBTTagCompound();
            oldFluid.save(fluidStore);
            fluidTag.setTag("store", fluidStore);
            fluidTag.setInteger("x", 5);
            fluidTag.setInteger("y", 64);
            fluidTag.setInteger("z", 1);

            TileEntityFluidVault fluid = (TileEntityFluidVault) game.placeVault(0, 5, 64, 1, VaultKind.FLUID);
            fluid.readFromNBT(fluidTag);
            assertFalse(fluid.damaged());
            assertEquals(3000L, fluid.totalAmount());
            assertNotNull(fluid.contentId(), "an old large inline fluid vault must move into a file");
            NBTTagCompound fluidWritten = new NBTTagCompound();
            fluid.writeToNBT(fluidWritten);
            assertFalse(fluidWritten.hasKey("store"));
            assertTrue(fluidWritten.hasKey("storeId", 8));

            for (int i = 0; i < 600; i++) {
                assertTrue(
                    fluid.fluidStore()
                        .drainKey(
                            VaultTestFluids.key(i % 2 == 0 ? VaultTestFluids.WATER : VaultTestFluids.LAVA, i),
                            5L,
                            false)
                        == 5L);
            }
            NBTTagCompound fluidEmpty = new NBTTagCompound();
            fluid.writeToNBT(fluidEmpty);
            assertFalse(fluidEmpty.hasKey("storeId"), "an emptied fluid vault must return to the chunk");
            assertTrue(fluidEmpty.hasKey("store"));

            NBTTagCompound energyTag = new NBTTagCompound();
            energyTag.setString("tier", StorageTier.BASIC.id());
            energyTag.setTag("Connector", new NBTTagCompound());
            NBTTagCompound energyStore = new NBTTagCompound();
            energyStore.setLong("fe", 4321L);
            energyTag.setTag("store", energyStore);
            energyTag.setInteger("x", 9);
            energyTag.setInteger("y", 64);
            energyTag.setInteger("z", 1);
            TileEntityEnergyVault energy = (TileEntityEnergyVault) game.placeVault(0, 9, 64, 1, VaultKind.ENERGY);
            energy.readFromNBT(energyTag);
            assertEquals(4321L, energy.storedExact());
            NBTTagCompound energyWritten = new NBTTagCompound();
            energy.writeToNBT(energyWritten);
            assertTrue(energyWritten.hasKey("store"));
            assertFalse(energyWritten.hasKey("storeId"));
        } finally {
            game.close();
        }
    }

    @Test
    void fileBackedFluidAndEnergyVaultsUpgradeKeepingContents() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole2-upgrade")
                .toFile());
        game.crash();
        try {
            Random random = new Random(11L);
            NBTTagCompound bigTag = new NBTTagCompound();
            byte[] noise = new byte[5000];
            random.nextBytes(noise);
            bigTag.setByteArray("noise", noise);
            NBTTagCompound otherBigTag = new NBTTagCompound();
            byte[] otherNoise = new byte[5000];
            random.nextBytes(otherNoise);
            otherBigTag.setByteArray("noise", otherNoise);
            FluidKey big1 = FluidKey.of(VaultTestFluids.WATER, bigTag);
            FluidKey big2 = FluidKey.of(VaultTestFluids.LAVA, otherBigTag);
            TileEntityFluidVault sourceFluid = new TileEntityFluidVault(StorageTier.BASIC, VaultTestFluids.FACTORY);
            game.world(0)
                .put(1, 64, 1, VaultStorage.block(VaultKind.FLUID, StorageTier.BASIC), sourceFluid);
            assertEquals(
                50L,
                sourceFluid.fluidStore()
                    .fillKey(big1, 50L, false));
            assertEquals(
                60L,
                sourceFluid.fluidStore()
                    .fillKey(big2, 60L, false));
            NBTTagCompound sourceFluidTag = new NBTTagCompound();
            sourceFluid.writeToNBT(sourceFluidTag);
            assertTrue(sourceFluidTag.hasKey("storeId", 8), "big fluid NBT must go to a file");
            TileEntityFluidVault targetFluid = new TileEntityFluidVault(StorageTier.RED_DWARF, VaultTestFluids.FACTORY);
            game.world(0)
                .put(1, 64, 1, VaultStorage.block(VaultKind.FLUID, StorageTier.RED_DWARF), targetFluid);
            assertTrue(TierUpgrades.copyTileData(sourceFluid, targetFluid, sourceFluidTag));
            assertFalse(targetFluid.damaged());
            assertEquals(110L, targetFluid.totalAmount());
            assertEquals(8000, targetFluid.getTankInfo(ForgeDirection.UNKNOWN)[0].capacity);

            TileEntityEnergyVault sourceEnergy = new TileEntityEnergyVault(StorageTier.BASIC);
            game.world(0)
                .put(20, 64, 1, VaultStorage.block(VaultKind.ENERGY, StorageTier.BASIC), sourceEnergy);
            VaultContentClaims.chunkBytes(game.world(0), 1, 0, VaultContentFiles.CHUNK_LIMIT);
            assertEquals(500000L, sourceEnergy.giveEnergy(500000L, false));
            NBTTagCompound sourceEnergyTag = new NBTTagCompound();
            sourceEnergy.writeToNBT(sourceEnergyTag);
            assertTrue(sourceEnergyTag.hasKey("storeId", 8), "an energy vault over the chunk limit must go to a file");
            TileEntityEnergyVault targetEnergy = new TileEntityEnergyVault(StorageTier.RED_DWARF);
            game.world(0)
                .put(20, 64, 1, VaultStorage.block(VaultKind.ENERGY, StorageTier.RED_DWARF), targetEnergy);
            assertTrue(TierUpgrades.copyTileData(sourceEnergy, targetEnergy, sourceEnergyTag));
            assertFalse(targetEnergy.damaged());
            assertEquals(500000L, targetEnergy.storedExact());
            assertTrue(targetEnergy.capacityExact() > 500000L);
        } finally {
            game.close();
        }
    }

    @Test
    void twoServersOnCopiedWorldFoldersDoNotShareContent() throws Exception {
        File base = temp.resolve("copied-base")
            .toFile();
        VaultSavedGame original = new VaultSavedGame(base);
        original.crash();
        try {
            TileEntityItemVault vault = original.place(0, 1, 64, 1);
            for (int i = 0; i < 600; i++) {
                vault.insertKey(key(i), 2L, false);
            }
            original.saveChunk(0, 0, 0);
            original.toDisk();
        } finally {
            original.close();
        }
        Path folderA = temp.resolve("server-a");
        Path folderB = temp.resolve("server-b");
        copyFolder(base.toPath(), folderA);
        copyFolder(base.toPath(), folderB);

        VaultSavedGame gameA = new VaultSavedGame(folderA.toFile());
        gameA.crash();
        gameA.loadChunk(0, 0, 0);
        TileEntityItemVault vaultA = gameA.at(0, 1, 64, 1);
        assertEquals(1200L, vaultA.stored());
        vaultA.insertKey(key(8001), 10L, false);
        gameA.saveChunk(0, 0, 0);
        gameA.toDisk();
        gameA.close();

        VaultSavedGame gameB = new VaultSavedGame(folderB.toFile());
        gameB.crash();
        gameB.loadChunk(0, 0, 0);
        TileEntityItemVault vaultB = gameB.at(0, 1, 64, 1);
        assertEquals(1200L, vaultB.stored(), "the second server saw the first server's changes");
        vaultB.extractKey(key(0), 2L, false);
        gameB.saveChunk(0, 0, 0);
        gameB.toDisk();
        gameB.close();

        VaultSavedGame againA = new VaultSavedGame(folderA.toFile());
        againA.crash();
        againA.loadChunk(0, 0, 0);
        assertEquals(
            1210L,
            againA.at(0, 1, 64, 1)
                .stored());
        assertEquals(
            10L,
            againA.at(0, 1, 64, 1)
                .countOf(key(8001)));
        againA.close();

        VaultSavedGame againB = new VaultSavedGame(folderB.toFile());
        againB.crash();
        againB.loadChunk(0, 0, 0);
        assertEquals(
            1198L,
            againB.at(0, 1, 64, 1)
                .stored());
        assertEquals(
            0L,
            againB.at(0, 1, 64, 1)
                .countOf(key(8001)));
        againB.close();
    }

    @Test
    void fluidAndEnergyVaultsInTwoDimensionsDoNotShareFiles() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole2-dims")
                .toFile());
        game.crash();
        try {
            TileEntityFluidVault first = (TileEntityFluidVault) game.placeVault(0, 1, 64, 1, VaultKind.FLUID);
            for (int i = 0; i < 600; i++) {
                first.fluidStore()
                    .fillKey(VaultTestFluids.key(VaultTestFluids.WATER, i), 5L, false);
            }
            TileEntityFluidVault second = (TileEntityFluidVault) game.placeVault(-1, 1, 64, 1, VaultKind.FLUID);
            for (int i = 0; i < 600; i++) {
                second.fluidStore()
                    .fillKey(VaultTestFluids.key(VaultTestFluids.WATER, i), 7L, false);
            }
            game.saveChunk(0, 0, 0);
            game.saveChunk(-1, 0, 0);
            game.toDisk();
            String firstId = first.contentId();
            String secondId = second.contentId();
            assertNotNull(firstId);
            assertNotNull(secondId);
            assertNotEquals(firstId, secondId);
            game.crash();
            game.loadChunk(0, 0, 0);
            game.loadChunk(-1, 0, 0);
            assertEquals(3000L, ((TileEntityFluidVault) game.vaultAt(0, 1, 64, 1)).totalAmount());
            assertEquals(4200L, ((TileEntityFluidVault) game.vaultAt(-1, 1, 64, 1)).totalAmount());
        } finally {
            game.close();
        }
    }

    @Test
    void fluidAndEnergyItemCopiesStayIndependent() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole2-copy")
                .toFile());
        game.crash();
        try {
            TileEntityFluidVault source = (TileEntityFluidVault) game.placeVault(0, 1, 64, 1, VaultKind.FLUID);
            for (int i = 0; i < 600; i++) {
                source.fluidStore()
                    .fillKey(
                        VaultTestFluids.key(i % 2 == 0 ? VaultTestFluids.WATER : VaultTestFluids.LAVA, i),
                        5L,
                        false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            List<ItemStack> drops = game.breakBlock(0, 1, 64, 1, VaultKind.FLUID);
            assertEquals(1, drops.size());
            ItemStack firstDrop = drops.get(0);
            ItemStack secondDrop = firstDrop.copy();
            TileEntityFluidVault first = (TileEntityFluidVault) game.place(0, 5, 64, 1, VaultKind.FLUID, firstDrop);
            TileEntityFluidVault second = (TileEntityFluidVault) game.place(-1, 5, 64, 1, VaultKind.FLUID, secondDrop);
            assertFalse(first.damaged());
            assertFalse(second.damaged());
            assertEquals(3000L, first.totalAmount());
            assertEquals(3000L, second.totalAmount());
            assertEquals(
                5L,
                first.fluidStore()
                    .drainKey(VaultTestFluids.key(VaultTestFluids.WATER, 0), 5L, false));
            game.saveChunk(0, 0, 0);
            game.saveChunk(-1, 0, 0);
            game.toDisk();
            assertNotEquals(first.contentId(), second.contentId());
            game.crash();
            game.loadChunk(0, 0, 0);
            game.loadChunk(-1, 0, 0);
            assertEquals(2995L, ((TileEntityFluidVault) game.vaultAt(0, 5, 64, 1)).totalAmount());
            assertEquals(3000L, ((TileEntityFluidVault) game.vaultAt(-1, 5, 64, 1)).totalAmount());
        } finally {
            game.close();
        }
    }

    @Test
    void comparatorAndPipeInTheSameTickDoNotLoseOrDouble() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole2-tick")
                .toFile());
        game.crash();
        try {
            TileEntityFluidVault fluid = (TileEntityFluidVault) game.placeVault(0, 1, 64, 1, VaultKind.FLUID);
            for (int i = 0; i < 600; i++) {
                fluid.fluidStore()
                    .fillKey(VaultTestFluids.key(VaultTestFluids.WATER, i), 5L, false);
            }
            BlockVaultStorage fluidBlock = VaultStorage.block(VaultKind.FLUID, StorageTier.SINGULARITY);
            game.world(0)
                .put(1, 64, 1, fluidBlock, fluid);
            game.saveChunk(0, 0, 0);
            game.toDisk();
            int before = fluidBlock.getComparatorInputOverride(game.world(0), 1, 64, 1, 1);
            FluidStack drained = fluid.drain(ForgeDirection.UNKNOWN, 7, true);
            assertNotNull(drained);
            FluidKey fresh = VaultTestFluids.key(VaultTestFluids.LAVA, 9999);
            assertEquals(9L, fluid.fill(ForgeDirection.UNKNOWN, VaultTestFluids.stack(fresh, 9), true));
            int after = fluidBlock.getComparatorInputOverride(game.world(0), 1, 64, 1, 1);
            assertTrue(before >= 1 && after >= 1);
            long expected = 3000L - drained.amount + 9L;
            assertEquals(expected, fluid.totalAmount());
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.crash();
            game.loadChunk(0, 0, 0);
            TileEntityFluidVault reloaded = (TileEntityFluidVault) game.vaultAt(0, 1, 64, 1);
            assertFalse(reloaded.damaged());
            assertEquals(expected, reloaded.totalAmount());
            assertEquals(
                9L,
                reloaded.fluidStore()
                    .amountOf(fresh));
        } finally {
            game.close();
        }
    }

    // ---- hole 3: old format nearest version ----------------------------------------------------------------

    @Disabled("HOLE hunt-vaults-2 3: load() tries newer new-format files before an exact old-format file")
    @Test
    void oldFormatExactVersionBeatsANewerNewFormatFile() throws Exception {
        File dir = temp.resolve("hole3-exact")
            .toFile();
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        assertTrue(folder.mkdirs());
        String id = "legacy-exact";
        writeOldFormat(folder, id, ".dat", 7L, 1);
        VaultItemStore newer = new VaultItemStore(-1L, null);
        newer.insertKey(key(999), 99L, false);
        assertTrue(VaultContentFiles.write(folder, id, 1000L, "0,0,0,0,", newer.snapshot()));
        VaultContentFiles.Loaded loaded = VaultContentFiles.load(folder, id, 7L);
        assertNotNull(loaded.store);
        assertEquals(7L, loaded.version, "the exact old-format version must win over a newer new-format file");
        VaultItemStore parsed = new VaultItemStore(-1L, null);
        parsed.load(loaded.store);
        assertEquals(2L, parsed.countOf(key(0)));
        assertEquals(0L, parsed.countOf(key(999)));
    }

    @Disabled("HOLE hunt-vaults-2 3: load() tries newer new-format files before nearest older old-format files")
    @Test
    void oldFormatNearestOlderBeatsANewerNewFormatFile() throws Exception {
        File dir = temp.resolve("hole3-older")
            .toFile();
        File folder = new File(dir, VaultContentFiles.DIRECTORY);
        assertTrue(folder.mkdirs());
        String id = "legacy-older";
        writeOldFormat(folder, id, ".dat", 6L, 1);
        VaultItemStore newer = new VaultItemStore(-1L, null);
        newer.insertKey(key(999), 99L, false);
        assertTrue(VaultContentFiles.write(folder, id, 1000L, "0,0,0,0,", newer.snapshot()));
        VaultContentFiles.Loaded loaded = VaultContentFiles.load(folder, id, 7L);
        assertNotNull(loaded.store);
        assertEquals(6L, loaded.version, "the nearest older old-format version must win over a newer new-format file");
        assertTrue(loaded.recovered);
        VaultItemStore parsed = new VaultItemStore(-1L, null);
        parsed.load(loaded.store);
        assertEquals(2L, parsed.countOf(key(0)));
        assertEquals(0L, parsed.countOf(key(999)));
    }

    // ---- hole 5 and the cleaner -----------------------------------------------------------------------------

    @Test
    void theFirstReportOldFormatFileAndEmptiedVaultFileAreCleaned() throws Exception {
        File folder = temp.resolve("hole5-first")
            .toFile();
        assertTrue(folder.mkdirs());
        String id = "legacy-first-report";
        writeOldFormat(folder, id, ".dat", 7L, 1);
        long now = System.currentTimeMillis() + VaultContentCleaner.AGE_MILLIS + 60_000L;
        assertTrue(VaultContentCleaner.clean(folder, id + ".dat", now), "old unreferenced file did not move");
        assertTrue(new File(folder, VaultContentFiles.OLD + "/" + id + ".dat").isFile());

        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole5-first-world")
                .toFile());
        game.crash();
        try {
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            for (int i = 0; i < 600; i++) {
                vault.insertKey(key(i), 2L, false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            File file = VaultContentFiles.file(game.folder(), vault.contentId(), vault.savedVersion());
            assertTrue(file.isFile());
            for (int i = 0; i < 600; i++) {
                vault.extractKey(key(i), 2L, false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.crash();
            moveAllFilesOneMonthLater(game);
            assertTrue(!file.exists(), "the file of an emptied placed vault stayed in the live folder");
            assertTrue(new File(game.folder(), VaultContentFiles.OLD + "/" + file.getName()).isFile());
        } finally {
            game.close();
        }
    }

    @Disabled("HOLE hunt-vaults-2 5: loading an old-format file leaves an empty keep mark, so it is never cleaned")
    @Test
    void migratedOldFormatFileIsStillCleanedAfterTheChunkMovedToTheNewFormat() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole5-migrated")
                .toFile());
        game.crash();
        try {
            File folder = game.folder();
            assertTrue(folder.mkdirs());
            String id = "legacy-migrated";
            writeOldFormat(folder, id, ".dat", 7L, 600);

            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            NBTTagCompound reference = new NBTTagCompound();
            vault.writeToNBT(reference);
            reference.removeTag("store");
            reference.setString("storeId", id);
            reference.setLong("storeVersion", 7L);
            vault.readFromNBT(reference);
            assertFalse(vault.damaged());
            assertEquals(1200L, vault.stored(), "old-format contents must load");
            // The loaded old-format file got a .keep mark; save the chunk with the new id.
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.crash();
            int moved = moveAllFilesOneMonthLater(game);
            assertTrue(
                !new File(folder, id + ".dat").exists(),
                "the old-format file of the migrated vault is still in the live folder (moved " + moved + ")");
            assertTrue(new File(folder, VaultContentFiles.OLD + "/" + id + ".dat").isFile());
            game.loadChunk(0, 0, 0);
            assertEquals(
                1200L,
                game.at(0, 1, 64, 1)
                    .stored());
        } finally {
            game.close();
        }
    }

    @Disabled("HOLE hunt-vaults-2 cleaner: used() overwrites the empty keep mark; after 30 days the file of a surviving copy moves")
    @Test
    void aFileNamedByACopiedItemIsMovedAfterAnotherCopyWasPlaced() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole5-copy")
                .toFile());
        game.crash();
        try {
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            for (int i = 0; i < 600; i++) {
                vault.insertKey(key(i), 2L, false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            File folder = game.folder();
            String oldId = vault.contentId();
            long oldVersion = vault.savedVersion();
            File file = VaultContentFiles.file(folder, oldId, oldVersion);
            assertTrue(file.isFile());
            List<ItemStack> drops = game.breakBlock(0, 1, 64, 1);
            ItemStack keptCopy = drops.get(0)
                .copy(); // a creative copy, backup or second player
            game.place(0, 5, 64, 1, VaultKind.ITEM, drops.get(0)); // placing writes the .keep mark as used
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.crash();
            moveAllFilesOneMonthLater(game);
            assertTrue(file.isFile(), "a file still named by an item in an inventory moved away");
            assertFalse(
                new File(folder, VaultContentFiles.OLD + "/" + file.getName()).exists(),
                "the file of the copied item was moved to old");
            // The copy still finds its contents if loaded after the clean-up.
            VaultSavedGame reader = new VaultSavedGame(
                temp.resolve("hole5-copy")
                    .toFile());
            reader.crash();
            try {
                TileEntityItemVault placed = (TileEntityItemVault) reader.place(0, 9, 64, 1, VaultKind.ITEM, keptCopy);
                assertFalse(placed.damaged());
                assertEquals(1200L, placed.stored());
            } finally {
                reader.close();
            }
        } finally {
            game.close();
        }
    }

    @Test
    void aFileNamedByAnUnplacedItemInAnotherDimensionNeverMoves() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole5-item")
                .toFile());
        game.crash();
        try {
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            for (int i = 0; i < 600; i++) {
                vault.insertKey(key(i), 2L, false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            File folder = game.folder();
            File file = VaultContentFiles.file(folder, vault.contentId(), vault.savedVersion());
            List<ItemStack> drops = game.breakBlock(0, 1, 64, 1);
            assertEquals(1, drops.size());
            // The reference item sits in a player/ender-chest/backpack-like NBT file in another
            // dimension; the saved chunk no longer contains the vault at its first place.
            File playerFolder = new File(game.root, "playerdata");
            assertTrue(playerFolder.mkdirs());
            NBTTagCompound player = new NBTTagCompound();
            player.setString("UUID", "00000000-0000-0000-0000-000000000001");
            player.setTag(
                "Inventory",
                drops.get(0)
                    .writeToNBT(new NBTTagCompound()));
            try (FileOutputStream out = new FileOutputStream(new File(playerFolder, "player.dat"))) {
                CompressedStreamTools.writeCompressed(player, out);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.crash();
            VaultContentWriter.forget();
            VaultContentClaims.clear();
            moveAllFilesOneMonthLater(game);
            assertTrue(file.isFile(), "the file of an unplaced item in a player's inventory moved away");
            assertFalse(new File(folder, VaultContentFiles.OLD + "/" + file.getName()).exists());
        } finally {
            game.close();
        }
    }

    @Test
    void aFileOfAVaultInAnotherDimensionStaysWhileItsChunkRefersToIt() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("hole5-dim")
                .toFile());
        game.crash();
        try {
            TileEntityItemVault vault = (TileEntityItemVault) game.placeVault(-1, 1, 64, 1, VaultKind.ITEM);
            for (int i = 0; i < 600; i++) {
                vault.insertKey(key(i), 2L, false);
            }
            game.saveChunk(-1, 0, 0);
            game.toDisk();
            File folder = game.folder();
            File file = VaultContentFiles.file(folder, vault.contentId(), vault.savedVersion());
            assertTrue(file.isFile());
            game.crash();
            assertEquals(0, moveAllFilesOneMonthLater(game), "the file of a vault in another dimension moved");
            assertTrue(file.isFile());
        } finally {
            game.close();
        }
    }

    // ---- crash between file operations --------------------------------------------------------------------

    @Disabled("HOLE hunt-vaults-2 crash: a failed async write still enters the chunk tag; await() does not wait for it and a crash locks the vault")
    @Test
    void aFailedWriteOverTheEmergencyLimitDoesNotLeaveTheChunkNamingAMissingFileAfterCrash() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("crash-emergency")
                .toFile());
        game.crash();
        try {
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            Random random = new Random(17L);
            for (int i = 0; i < 500; i++) {
                assertEquals(2L, vault.insertKey(ItemKey.of(noisyStack(i, 1500, random)), 2L, false));
            }
            NBTTagCompound store = new NBTTagCompound();
            vault.saveStoreTo(store);
            int size = VaultContentFiles.compressedSize(store);
            assertTrue(size > VaultContentFiles.CHUNK_EMERGENCY_LIMIT, "store is only " + size + " bytes");
            game.blockFolder();
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.heal();
            // Crash before the retry ever runs; only what is on the disk survives.
            game.crash();
            game.loadChunk(0, 0, 0);
            TileEntityItemVault loaded = game.at(0, 1, 64, 1);
            assertFalse(loaded.damaged(), "the vault is locked after a crash at the chunk save");
            assertEquals(1000L, loaded.stored(), "the contents saved in the chunk were lost");
        } finally {
            game.close();
        }
    }

    @Test
    void stoppingBetweenAnyTwoFileOperationsNeverLosesASavedVersion() throws Exception {
        File base = temp.resolve("crash-base")
            .toFile();
        VaultSavedGame game = new VaultSavedGame(base);
        game.crash();
        try {
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            for (int i = 0; i < 600; i++) {
                vault.insertKey(key(i), 2L, false);
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            File folder = game.folder();
            String id = vault.contentId();
            long version = vault.savedVersion();
            File good = VaultContentFiles.file(folder, id, version);
            byte[] content = Files.readAllBytes(good.toPath());
            assertTrue(content.length > 0);
            game.close();

            // 1. A partial or complete temp file exists, the version target does not.
            Path partial = temp.resolve("crash-partial");
            copyFolder(base.toPath(), partial);
            File partialFolder = partial.resolve(VaultContentFiles.DIRECTORY)
                .toFile();
            Files.write(new File(partialFolder, id + ".999.tmp").toPath(), new byte[] { 1, 2, 3, 4 });
            checkVaultIntact(partial.toFile(), 1200L);

            Path completeTemp = temp.resolve("crash-complete-temp");
            copyFolder(base.toPath(), completeTemp);
            File completeFolder = completeTemp.resolve(VaultContentFiles.DIRECTORY)
                .toFile();
            Files.write(new File(completeFolder, id + ".999.tmp").toPath(), content);
            checkVaultIntact(completeTemp.toFile(), 1200L);

            // 2. A newer version file exists but the chunk on disk still names the old one.
            Path newer = temp.resolve("crash-newer-file");
            copyFolder(base.toPath(), newer);
            File newerFolder = newer.resolve(VaultContentFiles.DIRECTORY)
                .toFile();
            VaultItemStore changed = new VaultItemStore(-1L, null);
            changed.insertKey(key(9000), 99L, false);
            assertTrue(VaultContentFiles.write(newerFolder, id, 999L, "0,1,64,1,", changed.snapshot()));
            checkVaultIntact(newer.toFile(), 1200L);

            // 3. The old version was moved to old/ (clean-up), the chunk still names it.
            Path moved = temp.resolve("crash-moved");
            copyFolder(base.toPath(), moved);
            File movedFolder = moved.resolve(VaultContentFiles.DIRECTORY)
                .toFile();
            File oldFolder = new File(movedFolder, VaultContentFiles.OLD);
            assertTrue(oldFolder.mkdirs());
            assertTrue(
                VaultContentFiles.file(movedFolder, id, version)
                    .renameTo(new File(oldFolder, id + "." + version + ".dat")));
            checkVaultIntact(moved.toFile(), 1200L);

            // 4. The keep marker is being written (empty or 1), the chunk still names the version.
            Path keep = temp.resolve("crash-keep");
            copyFolder(base.toPath(), keep);
            File keepFolder = keep.resolve(VaultContentFiles.DIRECTORY)
                .toFile();
            assertTrue(new File(keepFolder, id + "." + version + ".keep").createNewFile());
            checkVaultIntact(keep.toFile(), 1200L);

            // 5. The vault was changed and its new file written, but the chunk was not saved yet.
            Path unsaved = temp.resolve("crash-unsaved-chunk");
            copyFolder(base.toPath(), unsaved);
            VaultSavedGame changer = new VaultSavedGame(unsaved.toFile());
            changer.crash();
            changer.loadChunk(0, 0, 0);
            TileEntityItemVault unsavedVault = changer.at(0, 1, 64, 1);
            unsavedVault.insertKey(key(9000), 77L, false);
            unsavedVault.writeToNBT(new NBTTagCompound());
            changer.close();
            checkVaultIntact(unsaved.toFile(), 1200L);

            // 6. The changed chunk was saved to the region file and then crashed with both files there.
            Path saved = temp.resolve("crash-saved-new");
            copyFolder(base.toPath(), saved);
            VaultSavedGame saver = new VaultSavedGame(saved.toFile());
            saver.crash();
            saver.loadChunk(0, 0, 0);
            saver.at(0, 1, 64, 1)
                .insertKey(key(9000), 77L, false);
            saver.saveChunk(0, 0, 0);
            saver.toDisk();
            saver.close();
            checkVaultIntact(saved.toFile(), 1277L);

            // 7. A newer file exists and the old version was deleted after the new chunk save.
            Path deleted = temp.resolve("crash-deleted-old");
            copyFolder(base.toPath(), deleted);
            VaultSavedGame deleter = new VaultSavedGame(deleted.toFile());
            deleter.crash();
            deleter.loadChunk(0, 0, 0);
            TileEntityItemVault changedVault = deleter.at(0, 1, 64, 1);
            changedVault.insertKey(key(9000), 77L, false);
            deleter.saveChunk(0, 0, 0);
            deleter.toDisk();
            File oldVersionFile = VaultContentFiles
                .file(new File(deleted.toFile(), VaultContentFiles.DIRECTORY), changedVault.contentId(), version);
            if (oldVersionFile.exists()) {
                assertTrue(oldVersionFile.delete());
            }
            deleter.close();
            checkVaultIntact(deleted.toFile(), 1277L);
        } finally {
            game.close();
        }
    }

    private static void checkVaultIntact(File root, long expected) {
        VaultSavedGame game = new VaultSavedGame(root);
        game.crash();
        try {
            game.loadChunk(0, 0, 0);
            TileEntityItemVault loaded = game.at(0, 1, 64, 1);
            assertNotNull(loaded, "vault missing after crash state");
            assertFalse(loaded.damaged(), "vault locked after crash state");
            assertEquals(expected, loaded.stored(), "contents after crash state");
        } finally {
            game.close();
        }
    }

    // ---- synchronous break time ---------------------------------------------------------------------------

    @Disabled("HOLE hunt-vaults-2 timing: breaking 50 changed vaults writes 50 files synchronously on the server thread (0.8-1.9 s; 841 ms alone)")
    @Test
    void breakingFiftyChangedLargeVaultsInOneTickDoesNotStopTheServer() throws Exception {
        VaultSavedGame game = new VaultSavedGame(
            temp.resolve("break-time")
                .toFile());
        game.crash();
        try {
            int vaults = 50;
            int kinds = 256;
            Random random = new Random(23L);
            TileEntityItemVault[] tiles = new TileEntityItemVault[vaults];
            int[] xs = new int[vaults];
            int[] zs = new int[vaults];
            for (int v = 0; v < vaults; v++) {
                xs[v] = v % 8;
                zs[v] = v / 8;
                tiles[v] = game.place(0, xs[v], 64, 1 + zs[v]);
                for (int k = 0; k < kinds; k++) {
                    tiles[v].insertKey(ItemKey.of(noisyStack(k, 600, random)), 2L, false);
                }
            }
            game.saveChunk(0, 0, 0);
            game.toDisk();
            for (int v = 0; v < vaults; v++) {
                tiles[v].insertKey(key(5000 + v), 1L, false);
            }
            long start = System.nanoTime();
            int dropped = 0;
            for (int v = 0; v < vaults; v++) {
                dropped += game.breakBlock(0, xs[v], 64, 1 + zs[v])
                    .size();
            }
            long elapsed = System.nanoTime() - start;
            System.out.println("breaking 50 changed vaults with 256 NBT kinds: " + elapsed / 1_000_000L + " ms");
            assertTrue(dropped >= vaults, "drops " + dropped);
            assertTrue(elapsed < 250_000_000L, "breaking 50 vaults took " + elapsed / 1_000_000L + " ms");
        } finally {
            game.close();
        }
    }
}
