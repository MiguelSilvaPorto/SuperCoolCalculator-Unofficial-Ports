package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Path;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.chunk.storage.RegionFileCache;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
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

    private static void writeLegacy(File folder, String id, String suffix, long version) throws Exception {
        Item item = VaultTestSupport.item(64);
        VaultItemStore store = new VaultItemStore(-1L, null);
        store.insertKey(ItemKey.of(VaultTestSupport.stack(item, 2, 0, "k", (int) version)), 2L * version, false);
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
    void theFileOfAPlacedItemStaysForOtherCopiesAndIsListed() {
        TileEntityItemVault original = filled(2);
        save();
        File file = VaultContentFiles.file(game.folder(), original.contentId(), original.savedVersion());
        assertTrue(file.isFile());
        ItemStack item = game.breakBlock(0, 2, 64, 1)
            .get(0);
        VaultContentWriter.await();
        game.place(0, 5, 64, 1, item);
        save();
        long earlier = System.currentTimeMillis() - 45L * 24L * 3600L * 1000L;
        assertTrue(file.setLastModified(earlier));
        assertEquals(0, cleanAfterDays(31), "vaults loaded since the start are never touched");
        game.crash();
        assertEquals(0, cleanAfterDays(45), "a placed copy must not age away the file for another copy");
        assertTrue(file.isFile(), "the file named by a copied item moved away");
        assertFalse(new File(game.folder(), VaultContentFiles.OLD + "/" + file.getName()).exists());
        ChatComponentTranslation listed = find(VaultStorage.status(game.world(0)), "scc.vault.kept.file");
        assertTrue(listed != null, "status did not list the protected vault file");
        assertEquals(file.getName(), listed.getFormatArgs()[0]);
        assertTrue(rawNumber(listed.getFormatArgs()[1]) >= 45L, "status lacks the file age");
        assertTrue(rawNumber(listed.getFormatArgs()[2]) > 0L, "status lacks the file size");
        game.loadChunk(0, 0, 0);
        assertEquals(
            1200L,
            game.at(0, 5, 64, 1)
                .stored());
        TileEntityItemVault again = game.place(0, 9, 64, 1, item);
        assertFalse(again.damaged());
        assertEquals(1200L, again.stored(), "an old player save brought the item back");
    }

    private static long rawNumber(Object arg) {
        assertTrue(arg instanceof ChatComponentTranslation, "expected a number component but was " + arg);
        ChatComponentTranslation marker = (ChatComponentTranslation) arg;
        assertEquals(ChatNumbers.KEY, marker.getKey());
        assertEquals(1, marker.getFormatArgs().length);
        return Long.parseLong(String.valueOf(marker.getFormatArgs()[0]));
    }

    private static ChatComponentTranslation find(IChatComponent component, String key) {
        if (component instanceof ChatComponentTranslation
            && key.equals(((ChatComponentTranslation) component).getKey())) {
            return (ChatComponentTranslation) component;
        }
        for (IChatComponent child : component.getSiblings()) {
            ChatComponentTranslation found = find(child, key);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    void oldFormatFilesMoveWhenNothingCanNameThem() throws Exception {
        File folder = game.folder();
        assertTrue(folder.mkdirs());
        String id = "legacy-clean";
        writeLegacy(folder, id, ".dat", 7L);
        writeLegacy(folder, id, ".dat.bak", 6L);
        try (FileOutputStream out = new FileOutputStream(new File(folder, id + ".dat.tmp"))) {
            out.write(new byte[] { 1, 2, 3 });
        }
        assertEquals(3, cleanAfterDays(31));
        File old = new File(folder, VaultContentFiles.OLD);
        assertTrue(new File(old, id + ".dat").isFile());
        assertTrue(new File(old, id + ".dat.bak").isFile());
        assertTrue(new File(old, id + ".dat.tmp").isFile());

        // Even after the move it is still found if something asks for it after all.
        VaultContentFiles.Loaded loaded = VaultContentFiles.load(folder, id, 5L);
        assertTrue(loaded.store != null);
    }

    @Test
    void oldFormatFilesStayWhenASavedChunkOrAnItemMayNameThem() throws Exception {
        File folder = game.folder();
        assertTrue(folder.mkdirs());
        String inChunk = "legacy-chunk";
        writeLegacy(folder, inChunk, ".dat", 7L);
        writeLegacy(folder, inChunk, ".dat.bak", 6L);
        game.world(0);
        NBTTagCompound chunk = new NBTTagCompound();
        NBTTagCompound level = new NBTTagCompound();
        chunk.setTag("Level", level);
        NBTTagList tiles = new NBTTagList();
        NBTTagCompound tile = new NBTTagCompound();
        tile.setString("storeId", inChunk);
        tile.setLong("storeVersion", 7L);
        tiles.appendTag(tile);
        level.setTag("TileEntities", tiles);
        java.io.DataOutputStream out = RegionFileCache.getChunkOutputStream(new File(game.root, "region"), 0, 0);
        try {
            CompressedStreamTools.write(chunk, out);
        } finally {
            out.close();
            RegionFileCache.clearRegionFileReferences();
        }

        String itemMayName = "legacy-item";
        writeLegacy(folder, itemMayName, ".dat", 8L);
        assertTrue(
            VaultContentFiles.keepFile(folder, itemMayName, 8L)
                .createNewFile());

        String unreadable = "legacy-broken";
        try (FileOutputStream out2 = new FileOutputStream(new File(folder, unreadable + ".dat"))) {
            out2.write(new byte[] { 9, 9, 9 });
        }
        assertEquals(0, cleanAfterDays(31));
        assertTrue(new File(folder, inChunk + ".dat").isFile());
        assertTrue(new File(folder, itemMayName + ".dat").isFile());
        assertTrue(new File(folder, unreadable + ".dat").isFile());
        assertTrue(
            !new File(folder, VaultContentFiles.OLD).exists()
                || new File(folder, VaultContentFiles.OLD).list().length == 0);
    }

    @Test
    void aVaultThatReturnsInlineLetsItsOldFileGoAfterThirtyDays() {
        TileEntityItemVault vault = filled(1);
        save();
        vault.itemStore()
            .clear();
        save();
        game.crash();
        assertEquals(1, cleanAfterDays(31));
        game.loadChunk(0, 0, 0);
        assertEquals(
            0L,
            game.at(0, 1, 64, 1)
                .stored());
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
