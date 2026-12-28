package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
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

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Random games against a model that knows what the disk holds: after every crash each vault and each item must hold
 * exactly what the last saved chunk and the last saved player say.
 */
class VaultFileRandomTest {

    private static final int SEEDS = 500;
    private static final int STEPS = 45;
    private static final int[] DIMENSIONS = { 0, -1, 7 };
    private static final Item ITEM = VaultTestSupport.item(64);
    private static final ItemKey[] KEYS = new ItemKey[60];

    static {
        Random random = new Random(1L);
        for (int i = 0; i < KEYS.length; i++) {
            ItemStack stack = VaultTestSupport.stack(ITEM, 1, 0, "k", i);
            byte[] noise = new byte[500];
            random.nextBytes(noise);
            stack.stackTagCompound.setByteArray("noise", noise);
            KEYS[i] = ItemKey.of(stack);
        }
    }

    @TempDir
    Path temp;

    /** An item, or the tag another mod keeps of a carried or copied block. */
    private static final class Held {

        final ItemStack item;
        final NBTTagCompound tag;
        final Map<Integer, Long> contents;

        Held(ItemStack item, NBTTagCompound tag, Map<Integer, Long> contents) {
            this.item = item;
            this.tag = tag;
            this.contents = contents;
        }
    }

    private static final class ChunkState {

        boolean loaded = true;
        Map<Integer, Map<Integer, Long>> live = new TreeMap<Integer, Map<Integer, Long>>();
        Map<Integer, Map<Integer, Long>> queued;
        Map<Integer, Map<Integer, Long>> disk;
    }

    private static final class Backup {

        final Path folder;
        final List<Map<Integer, Map<Integer, Long>>> chunks = new ArrayList<Map<Integer, Map<Integer, Long>>>();
        final List<Held> player;

        Backup(Path folder, List<Held> player) {
            this.folder = folder;
            this.player = player;
        }
    }

    private Random random;
    private int seed;
    private VaultSavedGame game;
    private ChunkState[] chunks;
    private List<Held> hands;
    private List<Held> savedHands;
    private Backup backup;
    private int crashes;
    private int large;
    private int blocked;
    private int restored;
    private int cleaned;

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
        assertTrue(blocked > SEEDS / 4, "failed writes " + blocked);
        assertTrue(restored > SEEDS / 50, "backups " + restored);
        assertTrue(cleaned > 0, "files cleaned up " + cleaned);
    }

    private void play(int number) throws Exception {
        seed = number;
        random = new Random(seed);
        // One folder for all games: opening a region file takes longer than all the rest of a game.
        Path root = temp.resolve("world");
        game = new VaultSavedGame(root.toFile());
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

    private static int dimension(int chunk) {
        return DIMENSIONS[chunk / 2];
    }

    private static int x(int chunk, int spot) {
        return (chunk % 2) * 16 + spot;
    }

    private static Map<Integer, Map<Integer, Long>> copy(Map<Integer, Map<Integer, Long>> from) {
        Map<Integer, Map<Integer, Long>> copy = new TreeMap<Integer, Map<Integer, Long>>();
        if (from != null) {
            for (Map.Entry<Integer, Map<Integer, Long>> entry : from.entrySet()) {
                copy.put(entry.getKey(), new HashMap<Integer, Long>(entry.getValue()));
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
        Map<Integer, Long> contents = state.live.get(spot);
        int choice = random.nextInt(100);
        if (choice < 45) {
            if (contents == null) {
                placeSomething(state, dimension, x, spot);
            } else {
                change(game.at(dimension, x, 64, 1), contents);
            }
        } else if (choice < 55 && contents != null) {
            breakVault(state, dimension, x, spot, contents);
        } else if (choice < 60 && contents != null) {
            NBTTagCompound tag = new NBTTagCompound();
            TileEntityItemVault tile = game.at(dimension, x, 64, 1);
            tile.writeToNBT(tag);
            hands.add(new Held(null, tag, new HashMap<Integer, Long>(contents)));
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
                    change(game.at(dimension, x, 64, 1), contents);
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
            net.minecraft.world.chunk.storage.RegionFileCache.clearRegionFileReferences();
            copyFolder(root, backup.folder);
            for (ChunkState each : chunks) {
                backup.chunks.add(copy(each.disk));
            }
        } else {
            game.close();
            delete(root);
            copyFolder(backup.folder, root);
            for (int i = 0; i < chunks.length; i++) {
                chunks[i].disk = copy(backup.chunks.get(i));
            }
            savedHands = new ArrayList<Held>(backup.player);
            restored++;
            crash();
        }
    }

    private void placeSomething(ChunkState state, int dimension, int x, int spot) {
        if (hands.isEmpty() || random.nextInt(3) == 0) {
            TileEntityItemVault tile = game.place(dimension, x, 64, 1);
            Map<Integer, Long> contents = new HashMap<Integer, Long>();
            state.live.put(spot, contents);
            change(tile, contents);
            return;
        }
        // Sometimes the item is still there afterwards: a creative player, or a second paste of a copied area.
        int index = random.nextInt(hands.size());
        Held held = random.nextInt(4) == 0 ? hands.get(index) : hands.remove(index);
        TileEntityItemVault tile = bring(held, dimension, x, 64, 1);
        check(held.contents, tile, "placed");
        state.live.put(spot, new HashMap<Integer, Long>(held.contents));
    }

    private TileEntityItemVault bring(Held held, int dimension, int x, int y, int z) {
        if (held.item != null) {
            return game.place(dimension, x, y, z, held.item.copy());
        }
        NBTTagCompound tag = (NBTTagCompound) held.tag.copy();
        boolean moved = random.nextBoolean();
        if (moved) {
            tag.setInteger("x", x);
            tag.setInteger("y", y);
            tag.setInteger("z", z);
        }
        VaultBlockWorld world = game.world(dimension);
        TileEntityItemVault tile;
        if (random.nextBoolean()) {
            tile = (TileEntityItemVault) TileEntity.createAndLoadEntity(tag);
            tile.setWorldObj(world);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.validate();
            world.appear(tile, VaultSavedGame.block());
        } else {
            // the block is there already and its tile entity reads the tag, position and all
            tile = game.place(dimension, x, y, z);
            tile.readFromNBT(tag);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
        }
        return tile;
    }

    private void change(TileEntityItemVault tile, Map<Integer, Long> contents) {
        assertNotNull(tile);
        int changes = 1 + random.nextInt(random.nextInt(3) == 0 ? 60 : 4);
        for (int i = 0; i < changes; i++) {
            int kind = random.nextInt(KEYS.length);
            long amount = 1 + random.nextInt(1000);
            Long there = contents.get(kind);
            if (random.nextInt(3) == 0) {
                long expected = Math.min(amount, there == null ? 0L : there);
                assertEquals(expected, tile.extractKey(KEYS[kind], amount, false));
                if (expected > 0L) {
                    if (there == expected) {
                        contents.remove(kind);
                    } else {
                        contents.put(kind, there - expected);
                    }
                }
            } else {
                assertEquals(amount, tile.insertKey(KEYS[kind], amount, false));
                contents.put(kind, (there == null ? 0L : there) + amount);
            }
        }
    }

    private void breakVault(ChunkState state, int dimension, int x, int spot, Map<Integer, Long> contents)
        throws IOException {
        boolean fail = random.nextInt(5) == 0;
        if (fail) {
            VaultContentWriter.await();
            game.blockFolder();
            blocked++;
        }
        List<ItemStack> drops = game.breakBlock(dimension, x, 64, 1);
        if (fail) {
            game.heal();
        }
        state.live.remove(spot);
        if (drops.size() == 1) {
            hands.add(new Held(drops.get(0), null, contents));
        } else {
            Map<Integer, Long> together = new HashMap<Integer, Long>();
            for (ItemStack drop : drops) {
                VaultItemStore part = new VaultItemStore(-1L, null);
                part.load(
                    drop.stackTagCompound.getCompoundTag("BlockEntityTag")
                        .getCompoundTag("store"));
                Map<Integer, Long> each = contents(part);
                for (Map.Entry<Integer, Long> entry : each.entrySet()) {
                    assertNull(together.put(entry.getKey(), entry.getValue()));
                }
                hands.add(new Held(drop, null, each));
            }
            assertEquals(contents, together);
        }
        if (random.nextInt(4) != 0) {
            VaultContentWriter.await(); // picked up; otherwise the crash may come before the file is written
        } else {
            crash();
        }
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
            TileEntityItemVault tile = game.at(dimension(chunk), x(chunk, spot), 64, 1);
            large += tile != null && tile.contentId() != null ? 1 : 0;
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
            savedHands.add(new Held(item, held.tag, held.contents));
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
        hands = new ArrayList<Held>(savedHands);
        for (int chunk = 0; chunk < chunks.length; chunk++) {
            chunks[chunk].live = copy(chunks[chunk].disk);
            chunks[chunk].queued = null;
            chunks[chunk].loaded = true;
            game.loadChunk(dimension(chunk), chunk % 2, 0);
            checkChunk(chunk);
        }
    }

    /** The clean-up a month later, right after a start: nothing that is still referred to may be missed. */
    private void clean() {
        game.crash();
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
        crash();
    }

    private void checkChunk(int chunk) {
        for (int spot = 0; spot < 3; spot++) {
            Map<Integer, Long> expected = chunks[chunk].live.get(spot);
            TileEntityItemVault tile = game.at(dimension(chunk), x(chunk, spot), 64, 1);
            if (expected == null) {
                assertNull(tile);
            } else {
                assertNotNull(tile, "vault gone");
                check(expected, tile, "chunk " + chunk + " spot " + spot);
            }
        }
    }

    private static void check(Map<Integer, Long> expected, TileEntityItemVault tile, String where) {
        assertFalse(tile.damaged(), where + " is locked");
        assertEquals(expected, contents(tile.itemStore()), where);
    }

    private static Map<Integer, Long> contents(VaultItemStore store) {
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
