package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Random games against a model that knows what the disk holds: after every crash each vault and each item must hold
 * exactly what the last saved chunk and the last saved player say. Item, fluid and energy vaults are mixed. This is
 * the long run: 5000 seeds of 60 steps, with memory-resident chunk tags and real vault files.
 */
class VaultSecondRandomTest {

    private static final int SEEDS = 5000;
    private static final int STEPS = 60;
    private static final int[] DIMENSIONS = { 0, -1, 7 };
    private static final Item ITEM = VaultTestSupport.item(64);
    private static final Item OTHER_ITEM = VaultTestSupport.item(64);
    private static final ItemKey[] KEYS = new ItemKey[60];
    private static final FluidKey[] FLUID_KEYS = new FluidKey[60];

    static {
        Random random = new Random(1L);
        for (int i = 0; i < KEYS.length; i++) {
            ItemStack stack = VaultTestSupport.stack(ITEM, 1, 0, "k", i);
            byte[] noise = new byte[500];
            random.nextBytes(noise);
            stack.stackTagCompound.setByteArray("noise", noise);
            KEYS[i] = ItemKey.of(stack);

            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("k", i);
            byte[] fluidNoise = new byte[500];
            random.nextBytes(fluidNoise);
            tag.setByteArray("noise", fluidNoise);
            FLUID_KEYS[i] = FluidKey.of(i % 2 == 0 ? VaultTestFluids.WATER : VaultTestFluids.LAVA, tag);
        }
    }

    @TempDir
    Path temp;

    private static final class Contents {

        final VaultKind kind;
        final Map<Integer, Long> values = new TreeMap<Integer, Long>();

        Contents(VaultKind kind) {
            this.kind = kind;
        }

        Contents copy() {
            Contents copy = new Contents(kind);
            copy.values.putAll(values);
            return copy;
        }
    }

    /** An item, or the tag another mod keeps of a carried or copied block. */
    private static final class Held {

        final ItemStack item;
        final NBTTagCompound tag;
        final Contents contents;

        Held(ItemStack item, NBTTagCompound tag, Contents contents) {
            this.item = item;
            this.tag = tag;
            this.contents = contents;
        }
    }

    private static final class ChunkState {

        boolean loaded = true;
        Map<Integer, Contents> live = new TreeMap<Integer, Contents>();
        Map<Integer, Contents> queued;
        Map<Integer, Contents> disk;
    }

    private static final class Backup {

        final Path folder;
        final List<Map<Integer, Contents>> chunks = new ArrayList<Map<Integer, Contents>>();
        final List<Held> player;
        Map<Integer, Map<net.minecraft.world.ChunkCoordIntPair, NBTTagCompound>> chunksDisk;

        Backup(Path folder, List<Held> player) {
            this.folder = folder;
            this.player = player;
        }
    }

    private Random random;
    private int seed;
    private VaultMemoryGame game;
    private ChunkState[] chunks;
    private List<Held> hands;
    private List<Held> savedHands;
    private Backup backup;
    private int crashes;
    private int large;
    private int itemLarge;
    private int fluidLarge;
    private int blocked;
    private int restored;
    private int cleaned;
    private int inlined;
    private int referencedDrops;
    private int oldFormatChecks;
    private int passChecks;
    private int emergencyChecks;
    private int copiedItems;
    private int keptChecks;

    @Test
    void afterEveryCrashTheWorldIsWhatWasSaved() throws Exception {
        for (int seed = 0; seed < SEEDS; seed++) {
            try {
                play(seed);
            } catch (Throwable error) {
                throw new AssertionError("seed " + seed + ": " + error, error);
            }
        }
        game.close();
        // a test that never comes to the hard cases proves nothing
        assertTrue(crashes > SEEDS, "crashes " + crashes);
        assertTrue(large > SEEDS, "vaults with a file " + large);
        assertTrue(itemLarge > SEEDS / 2, "item vaults with a file " + itemLarge);
        assertTrue(fluidLarge > SEEDS / 4, "fluid vaults with a file " + fluidLarge);
        assertTrue(blocked > SEEDS / 4, "failed writes " + blocked);
        assertTrue(restored > SEEDS / 50, "backups " + restored);
        assertTrue(cleaned > 0, "files cleaned up " + cleaned);
        assertTrue(inlined > SEEDS / 50, "emptied vaults back inline " + inlined);
        assertTrue(referencedDrops > SEEDS / 10, "items naming files " + referencedDrops);
        assertEquals(SEEDS, oldFormatChecks, "old-format checks " + oldFormatChecks);
        assertEquals(SEEDS, passChecks, "foreign pass checks " + passChecks);
        assertTrue(emergencyChecks > 0, "emergency limit checks " + emergencyChecks);
        assertTrue(copiedItems > SEEDS / 20, "copied carried items " + copiedItems);
        assertTrue(keptChecks > 0, "held copied files kept " + keptChecks);
    }

    private void play(int number) throws Exception {
        if (number % 250 == 0) {
            VaultRandomEmergency.check(temp, number);
            emergencyChecks++;
        }
        seed = number;
        random = new Random(seed);
        // One folder for all games; vault files are real, chunk tags live in memory.
        Path root = temp.resolve("world");
        game = new VaultMemoryGame(root.toFile());
        game.crash();
        chunks = new ChunkState[DIMENSIONS.length * 2];
        for (int i = 0; i < chunks.length; i++) {
            chunks[i] = new ChunkState();
            game.saveChunk(dimension(i), i % 2, 0);
        }
        game.toDisk();
        hands = new ArrayList<Held>();
        savedHands = new ArrayList<Held>();
        backup = null;
        randomOldFormatCheck();
        randomPassCheck();
        for (int step = 0; step < STEPS; step++) {
            step(root);
        }
        if (random.nextBoolean()) {
            saveEverything();
        }
        crash();
        for (Held held : hands) {
            check(held.contents, bring(held, 0, 200, 64, 200), "held");
        }
        game.crash();
        delete(root.resolve(VaultContentFiles.DIRECTORY));
        if (backup != null) {
            delete(backup.folder);
        }
    }

    private void randomOldFormatCheck() throws IOException {
        Path scratch = temp.resolve("legacy-" + seed);
        delete(scratch);
        assertTrue(
            scratch.toFile()
                .mkdirs());
        long main = 1L + random.nextInt(30);
        long backup = 1L + random.nextInt(30);
        if (backup == main) {
            backup = (backup % 30L) + 1L;
        }
        long requested = random.nextInt(35);
        writeLegacy(scratch, "id", ".dat", main);
        writeLegacy(scratch, "id", ".dat.bak", backup);
        long older = -1L;
        long newer = -1L;
        for (long version : new long[] { main, backup }) {
            if (version < requested && version > older) {
                older = version;
            } else if (version > requested && (newer < 0L || version < newer)) {
                newer = version;
            }
        }
        long expected = main == requested || backup == requested ? requested : older >= 0L ? older : newer;
        VaultContentFiles.Loaded loaded = VaultContentFiles.load(scratch.toFile(), "id", requested);
        assertNotNull(loaded.store);
        assertEquals(expected, loaded.version, "old format nearest version");
        assertEquals(expected != requested, loaded.recovered, "old format recovery flag");
        delete(scratch);
        oldFormatChecks++;
    }

    private static void writeLegacy(Path folder, String id, String suffix, long version) throws IOException {
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("format", 1);
        root.setString("id", id);
        root.setLong("version", version);
        root.setTag("store", new NBTTagCompound());
        try (FileOutputStream out = new FileOutputStream(
            folder.resolve(id + suffix)
                .toFile())) {
            CompressedStreamTools.writeCompressed(root, out);
        }
    }

    private static final class BigInventory extends TileEntity implements IInventory {

        final ItemStack[] slots;

        BigInventory(int size) {
            slots = new ItemStack[size];
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slots[slot];
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return slots[slot] == null ? null : slots[slot].splitStack(amount);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            slots[slot] = stack;
        }

        @Override
        public String getInventoryName() {
            return "big";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }

    private void randomPassCheck() {
        String otherId = ItemFilter.itemId(OTHER_ITEM);
        String itemId = ItemFilter.itemId(ITEM);
        assertNotNull(otherId);
        assertNotNull(itemId);
        BigInventory big = new BigInventory(600);
        ConnectorState state = new ConnectorState();
        ItemFilter filter = state.filter();
        filter.set(0, "i:" + otherId);
        state.setFilterReads(true);
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityCable cable = world.putCable(0, 0, 0);
        cable.addPart(ForgeDirection.EAST.ordinal(), state);
        world.putBlock(1, 0, 0, Blocks.chest, big);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertTrue(
            view.list()
                .isEmpty());
        int target = 300 + random.nextInt(300);
        big.slots[target] = VaultTestSupport.stack(OTHER_ITEM, 5);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(OTHER_ITEM, 1));
        for (int turn = 0; turn < 40; turn++) {
            filter.set(1, turn % 2 == 0 ? "i:" + itemId : null);
            if (view.list()
                .containsKey(key)) {
                passChecks++;
                return;
            }
        }
        throw new AssertionError("the last slot was never reached while the connector changed");
    }

    private static int dimension(int chunk) {
        return DIMENSIONS[chunk / 2];
    }

    private static int x(int chunk, int spot) {
        return (chunk % 2) * 16 + spot;
    }

    private static Map<Integer, Contents> copy(Map<Integer, Contents> from) {
        Map<Integer, Contents> copy = new TreeMap<Integer, Contents>();
        if (from != null) {
            for (Map.Entry<Integer, Contents> entry : from.entrySet()) {
                copy.put(
                    entry.getKey(),
                    entry.getValue()
                        .copy());
            }
        }
        return copy;
    }

    private void step(Path root) throws Exception {
        int chunk = random.nextInt(chunks.length);
        ChunkState state = chunks[chunk];
        int dimension = dimension(chunk);
        int spot = random.nextInt(3);
        int x = x(chunk, spot);
        if (!state.loaded) {
            game.loadChunk(dimension, chunk % 2, 0);
            state.loaded = true;
            checkChunk(chunk);
            return;
        }
        Contents contents = state.live.get(spot);
        int choice = random.nextInt(100);
        if (choice < 45) {
            if (contents == null) {
                placeSomething(state, dimension, x, spot);
            } else {
                TileEntityVaultStorage tile = game.vaultAt(dimension, x, 64, 1);
                if (random.nextInt(tile.contentId() != null ? 12 : 80) == 0) {
                    emptyAndCheckInline(tile, contents);
                } else {
                    change(tile, contents);
                }
            }
        } else if (choice < 55 && contents != null) {
            breakVault(state, dimension, x, spot, contents);
        } else if (choice < 60 && contents != null) {
            NBTTagCompound tag = new NBTTagCompound();
            TileEntityVaultStorage tile = game.vaultAt(dimension, x, 64, 1);
            tile.writeToNBT(tag);
            hands.add(new Held(null, tag, contents.copy()));
            if (random.nextBoolean()) {
                game.world(dimension)
                    .vanish(tile);
                tile.invalidate();
                state.live.remove(spot);
            }
        } else if (choice < 72) {
            // now and then many saves in a row of which the disk sees none before the next crash
            int saves = contents != null && random.nextInt(8) == 0 ? 11 : 1;
            for (int save = 0; save < saves; save++) {
                if (save > 0) {
                    change(game.vaultAt(dimension, x, 64, 1), contents);
                }
                saveChunk(chunk, save == 0 && random.nextInt(6) == 0);
            }
        } else if (choice < 80) {
            game.toDisk();
            for (ChunkState each : chunks) {
                if (each.queued != null) {
                    each.disk = each.queued;
                    each.queued = null;
                }
            }
        } else if (choice < 86) {
            state.queued = copy(state.live);
            state.loaded = false;
            game.unloadChunk(dimension, chunk % 2, 0);
        } else if (choice < 92) {
            savePlayer();
        } else if (choice < 97) {
            crash();
        } else if (choice < 98 || seed % 5 != 0) {
            saveEverything();
            crash();
            clean();
        } else if (backup == null) {
            VaultContentWriter.await();
            backup = new Backup(temp.resolve("backup-" + root.getFileName()), new ArrayList<Held>(savedHands));
            backup.chunksDisk = game.snapshotChunks();
            copyFolder(root, backup.folder);
            for (ChunkState each : chunks) {
                backup.chunks.add(copy(each.disk));
            }
        } else {
            game.close();
            delete(root);
            copyFolder(backup.folder, root);
            game.restoreChunks(backup.chunksDisk);
            for (int i = 0; i < chunks.length; i++) {
                chunks[i].disk = copy(backup.chunks.get(i));
            }
            savedHands = copyHeld(backup.player);
            restored++;
            crash();
        }
    }

    private static List<Held> copyHeld(List<Held> held) {
        List<Held> copy = new ArrayList<Held>(held.size());
        for (Held each : held) {
            copy.add(new Held(each.item, each.tag, each.contents.copy()));
        }
        return copy;
    }

    private void placeSomething(ChunkState state, int dimension, int x, int spot) {
        if (hands.isEmpty() || random.nextInt(3) == 0) {
            VaultKind kind = VaultKind.values()[spot % VaultKind.values().length];
            TileEntityVaultStorage tile = game.placeVault(dimension, x, 64, 1, kind);
            Contents contents = new Contents(kind);
            state.live.put(spot, contents);
            change(tile, contents);
            return;
        }
        // Sometimes the item is still there afterwards: a creative player, or a second paste of a copied area.
        int index = random.nextInt(hands.size());
        boolean copy = random.nextInt(4) == 0;
        Held held = copy ? hands.get(index) : hands.remove(index);
        if (copy) {
            copiedItems++;
        }
        TileEntityVaultStorage tile = bring(held, dimension, x, 64, 1);
        check(held.contents, tile, "placed");
        state.live.put(spot, held.contents.copy());
    }

    private TileEntityVaultStorage bring(Held held, int dimension, int x, int y, int z) {
        VaultKind kind = held.contents.kind;
        if (held.item != null) {
            return game.place(dimension, x, y, z, kind, held.item.copy());
        }
        NBTTagCompound tag = (NBTTagCompound) held.tag.copy();
        boolean moved = random.nextBoolean();
        if (moved) {
            tag.setInteger("x", x);
            tag.setInteger("y", y);
            tag.setInteger("z", z);
        }
        VaultBlockWorld world = game.world(dimension);
        TileEntityVaultStorage tile;
        if (random.nextBoolean()) {
            tile = (TileEntityVaultStorage) TileEntity.createAndLoadEntity(tag);
            tile.setWorldObj(world);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.validate();
            world.appear(tile, VaultSavedGame.block(kind));
        } else {
            // the block is there already and its tile entity reads the tag, position and all
            tile = game.placeVault(dimension, x, y, z, kind);
            tile.readFromNBT(tag);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
        }
        return tile;
    }

    private void change(TileEntityVaultStorage tile, Contents contents) {
        assertNotNull(tile);
        assertNotNull(contents);
        assertEquals(contents.kind, tile.kind(), "vault kind");
        int changes = 1 + random.nextInt(random.nextInt(3) == 0 ? 60 : 4);
        switch (tile.kind()) {
            case ITEM:
                changeItem((TileEntityItemVault) tile, contents, changes);
                return;
            case FLUID:
                changeFluid((TileEntityFluidVault) tile, contents, changes);
                return;
            default:
                changeEnergy((TileEntityEnergyVault) tile, contents, changes);
        }
    }

    private void changeItem(TileEntityItemVault tile, Contents contents, int changes) {
        for (int i = 0; i < changes; i++) {
            int kind = random.nextInt(KEYS.length);
            long amount = 1 + random.nextInt(1000);
            Long there = contents.values.get(kind);
            if (random.nextInt(3) == 0) {
                long expected = Math.min(amount, there == null ? 0L : there);
                assertEquals(expected, tile.extractKey(KEYS[kind], amount, false));
                if (expected > 0L) {
                    if (there == expected) {
                        contents.values.remove(kind);
                    } else {
                        contents.values.put(kind, there - expected);
                    }
                }
            } else {
                assertEquals(amount, tile.insertKey(KEYS[kind], amount, false));
                contents.values.put(kind, (there == null ? 0L : there) + amount);
            }
        }
    }

    private void changeFluid(TileEntityFluidVault tile, Contents contents, int changes) {
        for (int i = 0; i < changes; i++) {
            int kind = random.nextInt(FLUID_KEYS.length);
            long amount = 1 + random.nextInt(1000);
            Long there = contents.values.get(kind);
            if (random.nextInt(3) == 0) {
                long expected = Math.min(amount, there == null ? 0L : there);
                assertEquals(
                    expected,
                    tile.fluidStore()
                        .drainKey(FLUID_KEYS[kind], amount, false));
                if (expected > 0L) {
                    if (there == expected) {
                        contents.values.remove(kind);
                    } else {
                        contents.values.put(kind, there - expected);
                    }
                }
            } else {
                assertEquals(
                    amount,
                    tile.fluidStore()
                        .fillKey(FLUID_KEYS[kind], amount, false));
                contents.values.put(kind, (there == null ? 0L : there) + amount);
            }
        }
    }

    private void changeEnergy(TileEntityEnergyVault tile, Contents contents, int changes) {
        for (int i = 0; i < changes; i++) {
            long amount = 1L + random.nextInt(100_000);
            Long there = contents.values.get(0);
            if (random.nextInt(3) == 0) {
                long expected = Math.min(amount, there == null ? 0L : there);
                assertEquals(expected, tile.takeEnergy(amount, false));
                if (expected > 0L) {
                    if (there == expected) {
                        contents.values.remove(0);
                    } else {
                        contents.values.put(0, there - expected);
                    }
                }
            } else {
                assertEquals(amount, tile.giveEnergy(amount, false));
                contents.values.put(0, (there == null ? 0L : there) + amount);
            }
        }
    }

    private void emptyAndCheckInline(TileEntityVaultStorage tile, Contents contents) {
        assertNotNull(tile);
        String before = tile.contentId();
        switch (tile.kind()) {
            case ITEM:
                TileEntityItemVault item = (TileEntityItemVault) tile;
                for (Map.Entry<Integer, Long> entry : new ArrayList<Map.Entry<Integer, Long>>(
                    contents.values.entrySet())) {
                    assertEquals(
                        entry.getValue()
                            .longValue(),
                        item.extractKey(KEYS[entry.getKey()], entry.getValue(), false));
                }
                break;
            case FLUID:
                for (Map.Entry<Integer, Long> entry : new ArrayList<Map.Entry<Integer, Long>>(
                    contents.values.entrySet())) {
                    assertEquals(
                        entry.getValue()
                            .longValue(),
                        ((TileEntityFluidVault) tile).fluidStore()
                            .drainKey(FLUID_KEYS[entry.getKey()], entry.getValue(), false));
                }
                break;
            default:
                for (Map.Entry<Integer, Long> entry : new ArrayList<Map.Entry<Integer, Long>>(
                    contents.values.entrySet())) {
                    assertEquals(
                        entry.getValue()
                            .longValue(),
                        ((TileEntityEnergyVault) tile).takeEnergy(entry.getValue(), false));
                }
        }
        contents.values.clear();
        NBTTagCompound probe = new NBTTagCompound();
        tile.writeToNBT(probe);
        assertFalse(probe.hasKey("storeId"), "an emptied vault must return to the chunk");
        assertTrue(probe.hasKey("store"));
        if (before != null) {
            inlined++;
        }
    }

    private void breakVault(ChunkState state, int dimension, int x, int spot, Contents contents) throws IOException {
        VaultKind kind = contents.kind;
        boolean fail = random.nextInt(5) == 0;
        if (fail) {
            VaultContentWriter.await();
            game.blockFolder();
            blocked++;
        }
        List<ItemStack> drops = game.breakBlock(dimension, x, 64, 1, kind);
        if (fail) {
            game.heal();
        }
        state.live.remove(spot);
        if (drops.size() == 1) {
            NBTTagCompound blockTag = drops.get(0).stackTagCompound == null ? null
                : drops.get(0).stackTagCompound.getCompoundTag("BlockEntityTag");
            if (blockTag != null && blockTag.hasKey("storeId", 8)) {
                assertTrue(
                    VaultContentFiles
                        .exists(game.folder(), blockTag.getString("storeId"), blockTag.getLong("storeVersion")),
                    "a broken vault item names a file that is not on the disk");
                referencedDrops++;
            }
            hands.add(new Held(drops.get(0), null, contents.copy()));
        } else {
            Contents together = new Contents(kind);
            for (ItemStack drop : drops) {
                Contents each = partContents(kind, drop);
                for (Map.Entry<Integer, Long> entry : each.values.entrySet()) {
                    Long old = together.values.get(entry.getKey());
                    together.values.put(
                        entry.getKey(),
                        Long.valueOf(
                            (old == null ? 0L : old.longValue()) + entry.getValue()
                                .longValue()));
                }
                hands.add(new Held(drop, null, each));
            }
            assertEquals(contents.kind, together.kind);
            assertEquals(contents.values, together.values, "split drops lost contents");
        }
        if (random.nextInt(4) != 0) {
            VaultContentWriter.await(); // picked up; otherwise the crash may come before the file is written
        } else {
            crash();
        }
    }

    private Contents partContents(VaultKind kind, ItemStack drop) {
        NBTTagCompound blockTag = drop.stackTagCompound.getCompoundTag("BlockEntityTag");
        NBTTagCompound store;
        if (blockTag.hasKey("storeId", 8)) {
            VaultContentFiles.Loaded loaded = VaultContentFiles
                .load(game.folder(), blockTag.getString("storeId"), blockTag.getLong("storeVersion"));
            store = loaded.store;
        } else {
            store = blockTag.getCompoundTag("store");
        }
        Contents contents = new Contents(kind);
        if (kind == VaultKind.ITEM) {
            VaultItemStore parsed = new VaultItemStore(-1L, null);
            parsed.load(store);
            contents.values.putAll(itemContents(parsed));
        } else if (kind == VaultKind.FLUID) {
            VaultFluidStore parsed = new VaultFluidStore(-1, -1, null, VaultTestFluids.FACTORY);
            parsed.load(store);
            contents.values.putAll(fluidContents(parsed));
        } else {
            VaultEnergyStore parsed = new VaultEnergyStore(-1L, null);
            parsed.load(store);
            if (parsed.storedExact() > 0L) {
                contents.values.put(0, parsed.storedExact());
            }
        }
        return contents;
    }

    private void saveChunk(int chunk, boolean fail) throws IOException {
        if (!chunks[chunk].loaded) {
            return;
        }
        if (fail) {
            VaultContentWriter.await();
            game.blockFolder();
            blocked++;
        }
        game.saveChunk(dimension(chunk), chunk % 2, 0);
        if (fail) {
            game.heal();
        }
        chunks[chunk].queued = copy(chunks[chunk].live);
        for (int spot = 0; spot < 3; spot++) {
            TileEntityVaultStorage tile = game.vaultAt(dimension(chunk), x(chunk, spot), 64, 1);
            if (tile != null && tile.contentId() != null) {
                large++;
                if (tile.kind() == VaultKind.ITEM) {
                    itemLarge++;
                } else if (tile.kind() == VaultKind.FLUID) {
                    fluidLarge++;
                }
            }
        }
    }

    private void savePlayer() {
        VaultContentWriter.await();
        savedHands = new ArrayList<Held>();
        for (Held held : hands) {
            ItemStack item = held.item;
            if (item != null) {
                NBTTagCompound written = new NBTTagCompound();
                item.writeToNBT(written);
                item = ItemStack.loadItemStackFromNBT(written);
                if (item == null) {
                    item = held.item.copy(); // the blocks of a test have no number
                }
            }
            savedHands.add(new Held(item, held.tag, held.contents.copy()));
        }
    }

    private void saveEverything() throws IOException {
        savePlayer();
        for (int chunk = 0; chunk < chunks.length; chunk++) {
            saveChunk(chunk, false);
        }
        game.toDisk();
        for (ChunkState each : chunks) {
            if (each.queued != null) {
                each.disk = each.queued;
                each.queued = null;
            }
        }
        VaultContentWriter.finish();
    }

    private void crash() {
        game.crash();
        crashes++;
        hands = copyHeld(savedHands);
        for (int chunk = 0; chunk < chunks.length; chunk++) {
            chunks[chunk].live = copy(chunks[chunk].disk);
            chunks[chunk].queued = null;
            chunks[chunk].loaded = true;
            game.loadChunk(dimension(chunk), chunk % 2, 0);
            checkChunk(chunk);
        }
    }

    /** The clean-up a month later, right after a start: nothing that is still referred to may be missed. */
    private void clean() throws IOException {
        game.crash();
        if (random.nextInt(4) == 0) {
            String id = "legacy-random-" + seed + "-" + Math.abs(random.nextInt());
            File folder = game.folder();
            assertTrue(folder.isDirectory() || folder.mkdirs());
            writeLegacy(folder.toPath(), id, ".dat", 6L);
            assertTrue(
                VaultContentCleaner
                    .clean(folder, id + ".dat", System.currentTimeMillis() + VaultContentCleaner.AGE_MILLIS + 60_000L),
                "an unreferenced old-format file must move away");
            cleaned++;
        }
        String[] names = game.folder()
            .list();
        if (names != null) {
            for (String name : names) {
                cleaned += VaultContentCleaner
                    .clean(game.folder(), name, System.currentTimeMillis() + VaultContentCleaner.AGE_MILLIS + 60_000L)
                        ? 1
                        : 0;
            }
        }
        for (Held held : savedHands) {
            if (held.item == null || held.item.stackTagCompound == null) {
                continue;
            }
            NBTTagCompound blockTag = held.item.stackTagCompound.getCompoundTag("BlockEntityTag");
            if (!blockTag.hasKey("storeId", 8)) {
                continue;
            }
            assertTrue(
                VaultContentFiles
                    .file(game.folder(), blockTag.getString("storeId"), blockTag.getLong("storeVersion"))
                    .isFile(),
                "the cleaner moved a file named by a held copy");
            keptChecks++;
        }
        crash();
    }

    private void checkChunk(int chunk) {
        for (int spot = 0; spot < 3; spot++) {
            Contents expected = chunks[chunk].live.get(spot);
            TileEntityVaultStorage tile = game.vaultAt(dimension(chunk), x(chunk, spot), 64, 1);
            if (expected == null) {
                assertNull(tile);
            } else {
                assertNotNull(tile, "vault gone");
                check(expected, tile, "chunk " + chunk + " spot " + spot);
            }
        }
    }

    private static void check(Contents expected, TileEntityVaultStorage tile, String where) {
        assertFalse(tile.damaged(), where + " is locked");
        assertEquals(expected.kind, tile.kind(), where + " kind");
        assertEquals(expected.values, contents(tile), where);
    }

    private static Map<Integer, Long> contents(TileEntityVaultStorage tile) {
        switch (tile.kind()) {
            case ITEM:
                return itemContents(((TileEntityItemVault) tile).itemStore());
            case FLUID:
                return fluidContents(((TileEntityFluidVault) tile).fluidStore());
            default:
                Map<Integer, Long> energy = new HashMap<Integer, Long>();
                long stored = ((TileEntityEnergyVault) tile).storedExact();
                if (stored > 0L) {
                    energy.put(0, stored);
                }
                return energy;
        }
    }

    private static Map<Integer, Long> itemContents(VaultItemStore store) {
        final Map<Integer, Long> found = new HashMap<Integer, Long>();
        store.visitKeys(new BulkStorage.KeyVisitor() {

            @Override
            public boolean accept(ItemKey key, long count) {
                found.put(
                    key.getTag()
                        .getInteger("k"),
                    count);
                return true;
            }
        });
        return found;
    }

    private static Map<Integer, Long> fluidContents(VaultFluidStore store) {
        Map<Integer, Long> found = new HashMap<Integer, Long>();
        for (VaultFluidStore.Entry entry : store.entries()) {
            for (int i = 0; i < FLUID_KEYS.length; i++) {
                if (FLUID_KEYS[i].equals(entry.key())) {
                    Long old = found.get(i);
                    found.put(i, (old == null ? 0L : old) + entry.amount());
                    break;
                }
            }
        }
        return found;
    }

    private static void copyFolder(final Path from, final Path to) throws IOException {
        Files.walkFileTree(from, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) throws IOException {
                Files.createDirectories(to.resolve(from.relativize(folder)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.copy(
                    file,
                    to.resolve(from.relativize(file)),
                    StandardCopyOption.COPY_ATTRIBUTES,
                    StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void delete(Path folder) throws IOException {
        if (!new File(folder.toString()).exists()) {
            return;
        }
        Files.walkFileTree(folder, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path each, IOException error) throws IOException {
                Files.delete(each);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
