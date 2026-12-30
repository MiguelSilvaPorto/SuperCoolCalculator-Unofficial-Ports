package io.github.miguelsilvaporto.sccport.vault;

import java.util.Collections;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.block.ConnectorInventory;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.transfer.MoveResult;
import io.github.miguelsilvaporto.sccport.transfer.TransferEngine;
import io.github.miguelsilvaporto.sccport.transfer.TransferMode;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;
import io.github.miguelsilvaporto.sccport.transfer.TransferTier;

/**
 * Hand-started benchmark for the storage speed task:
 *
 * <pre>
 * ./gradlew -q storageBenchmark
 * </pre>
 *
 * It prints operation counts/timings for 30,000 plain kinds, 1,000 NBT kinds and the 50,000-kind
 * save/load/split rules. It is deliberately not a JUnit test, so the normal test run stays fast.
 */
public final class StorageBenchmark {

    private interface Body {

        void run() throws Exception;
    }

    private StorageBenchmark() {}

    private static double ms(int iterations, Body body) throws Exception {
        long limit = System.nanoTime() + 150_000_000L;
        for (int i = 0; i < iterations && System.nanoTime() < limit; i++) {
            body.run();
        }
        long started = System.nanoTime();
        int runs = 0;
        do {
            body.run();
            runs++;
        } while (runs < iterations && System.nanoTime() - started < 250_000_000L);
        return (System.nanoTime() - started) / 1_000_000.0D / runs;
    }

    private static ItemStack stack(Item item, int damage, boolean nbt, int tag) {
        ItemStack stack = new ItemStack(item, 1, damage);
        if (nbt) {
            stack.stackTagCompound = nbtTag(tag);
        }
        return stack;
    }

    private static NBTTagCompound nbtTag(int seed) {
        Random random = new Random(seed);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound genome = new NBTTagCompound();
        genome.setInteger("id", seed);
        NBTTagList chromosomes = new NBTTagList();
        for (int i = 0; i < 13; i++) {
            NBTTagCompound one = new NBTTagCompound();
            one.setString("UID0", "forestry.gene" + random.nextInt(300));
            one.setString("UID1", "forestry.gene" + random.nextInt(300));
            one.setByte("Slot", (byte) i);
            chromosomes.appendTag(one);
        }
        genome.setTag("Chromosomes", chromosomes);
        root.setTag("Genome", genome);
        return root;
    }

    private static void scenario(int kinds, boolean nbt) throws Exception {
        VaultTestSupport.ensureTileMappings();
        Item[] items = new Item[200];
        for (int i = 0; i < items.length; i++) {
            items[i] = VaultTestSupport.item(64);
        }
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        world.putCable(0, 0, 0);
        TileEntityItemVault vault = world.putVault(1, 0, 0, VaultKind.ITEM, StorageTier.SINGULARITY);
        vault.setTierHint(StorageTier.SINGULARITY);
        ItemKey last = null;
        for (int i = 0; i < kinds; i++) {
            ItemStack sample = stack(items[i % items.length], i / items.length, nbt, i);
            ItemKey key = ItemKey.of(sample);
            vault.insertKey(key, 1_000_000_000L, false);
            last = key;
        }
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ItemKey wanted = last;
        vault.itemStore()
            .countOf(wanted);

        double hash = ms(
            100_000,
            () -> vault.itemStore()
                .countOf(wanted));
        double count = ms(5_000, () -> view.count(wanted));
        double extract = ms(2_000, () -> view.extract(wanted, 1, false));
        double list = ms(300, () -> view.list());

        // Insert into a second vault holding the same kinds.
        TileEntityItemVault out = new TileEntityItemVault(StorageTier.SINGULARITY);
        out.setTierHint(StorageTier.SINGULARITY);
        for (int i = 0; i < kinds; i++) {
            ItemStack sample = stack(items[i % items.length], i / items.length, nbt, i);
            out.insertKey(ItemKey.of(sample), 1_000_000_000L, false);
        }
        double insert = ms(
            2_000,
            () -> StorageLogic.insert(
                Collections.<io.github.miguelsilvaporto.sccport.storage.BulkStorage>singletonList(out),
                wanted.toStack(1),
                false));

        NBTTagCompound tag = new NBTTagCompound();
        long saveStart = System.nanoTime();
        vault.itemStore()
            .save(tag);
        double saveMs = (System.nanoTime() - saveStart) / 1_000_000.0D;
        byte[] compressed = CompressedStreamTools.compress(tag);
        int splitParts = 0;
        double splitMs = 0.0D;
        if (kinds <= 5_000 || nbt) {
            long splitStart = System.nanoTime();
            splitParts = vault.itemStore()
                .splitStore(28_000)
                .size();
            splitMs = (System.nanoTime() - splitStart) / 1_000_000.0D;
        }

        ConnectorInventory connector = new ConnectorInventory(
            view.storages()
                .get(0));
        Item fresh = VaultTestSupport.item(64);
        InventoryBasic chest = new InventoryBasic("chest", false, 27);
        chest.setInventorySlotContents(0, new ItemStack(fresh, 64));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.IMPORT);
        TransferEngine engine = new TransferEngine(settings, TransferTier.SINGULARITY);
        int passes = 0;
        while (chest.getStackInSlot(0) != null && passes < 5_000) {
            MoveResult result = engine.work(Collections.<IInventory>singletonList(connector), chest, 0, false);
            passes++;
            if (result.getMoved() <= 0) {
                break;
            }
        }

        System.out.printf(
            "kinds=%d nbt=%s count=%.4fms extract=%.4fms insert=%.4fms hash=%.6fms list=%.4fms "
                + "saveNBT=%.2fms gz=%dKB splitParts=%d split=%.0fms passesToImportOneStack=%d%n",
            kinds,
            nbt ? "yes" : "no",
            count,
            extract,
            insert,
            hash,
            list,
            saveMs,
            compressed.length / 1024,
            splitParts,
            splitMs,
            passes);
    }

    private static void saveLoadAndSplit50k() {
        VaultTestSupport.ensureTileMappings();
        Item[] items = new Item[50];
        for (int i = 0; i < items.length; i++) {
            items[i] = VaultTestSupport.item(64);
        }
        VaultItemStore store = new VaultItemStore(-1L, null);
        for (int i = 0; i < 50_000; i++) {
            store.insertKey(
                ItemKey.of(stack(items[i % items.length], (i / items.length) % 1000, true, i)),
                1000L,
                false);
        }
        long start = System.nanoTime();
        NBTTagCompound tag = new NBTTagCompound();
        store.save(tag);
        VaultItemStore loaded = new VaultItemStore(-1L, null);
        loaded.load(tag);
        double saveLoadMs = (System.nanoTime() - start) / 1_000_000.0D;
        start = System.nanoTime();
        int parts = store.splitStore(28_000)
            .size();
        double splitMs = (System.nanoTime() - start) / 1_000_000.0D;
        System.out.printf(
            "50,000 NBT kinds save+load=%.0fms splitParts=%d split=%.0fms loadedTypes=%d%n",
            saveLoadMs,
            parts,
            splitMs,
            loaded.types());
    }

    public static void main(String[] args) throws Exception {
        if (args != null && args.length >= 2) {
            scenario(Integer.parseInt(args[0]), Boolean.parseBoolean(args[1]));
            return;
        }
        scenario(30_000, false);
        scenario(1_000, true);
        saveLoadAndSplit50k();
    }
}
