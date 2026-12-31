package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The emergency chunk path for a store larger than 640 KiB, without writing into the world folder. */
final class VaultRandomEmergency {

    private VaultRandomEmergency() {}

    static void check(Path temp, long seed) throws Exception {
        Path root = temp.resolve("emergency-" + seed);
        delete(root);
        VaultMemoryGame game = new VaultMemoryGame(root.toFile());
        game.crash();
        try {
            int kinds = 450;
            Item item = VaultTestSupport.item(64);
            Random random = new Random(seed * 31L + 7L);
            TileEntityItemVault vault = game.place(0, 1, 64, 1);
            for (int i = 0; i < kinds; i++) {
                ItemStack stack = VaultTestSupport.stack(item, 1, 0, "k", 1000 + i);
                byte[] noise = new byte[1600];
                random.nextBytes(noise);
                stack.stackTagCompound.setByteArray("noise", noise);
                assertEquals(2L, vault.insertKey(ItemKey.of(stack), 2L, false));
            }
            NBTTagCompound store = new NBTTagCompound();
            vault.saveStoreTo(store);
            assertTrue(
                VaultContentFiles.compressedSize(store) > VaultContentFiles.CHUNK_EMERGENCY_LIMIT,
                "the emergency store was only " + VaultContentFiles.compressedSize(store) + " bytes");

            game.blockFolder();
            game.saveChunk(0, 0, 0);
            game.toDisk();
            game.heal();
            game.crash();
            game.loadChunk(0, 0, 0);
            TileEntityItemVault loaded = game.at(0, 1, 64, 1);
            assertFalse(loaded.damaged(), "a blocked emergency chunk save locked the vault");
            assertEquals(2L * kinds, loaded.stored(), "the emergency chunk lost contents");

            game.blockFolder();
            List<ItemStack> drops = game.breakBlock(0, 1, 64, 1);
            game.heal();
            long total = 0L;
            int x = 2;
            for (ItemStack drop : drops) {
                total += game.place(0, x++, 64, 1, drop)
                    .stored();
            }
            assertEquals(2L * kinds, total, "the blocked emergency break lost contents");
        } finally {
            game.close();
            delete(root);
        }
    }

    private static void delete(Path folder) throws IOException {
        if (!Files.exists(folder)) {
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
