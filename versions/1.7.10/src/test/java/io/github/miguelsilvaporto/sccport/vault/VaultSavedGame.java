package io.github.miguelsilvaporto.sccport.vault;

import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.chunk.storage.RegionFileCache;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/**
 * A saved game with several dimensions in one real world folder. Chunks go through the chunk loader and the region
 * files of the game; only the thread that writes them is replaced, so that a test can stop at every point between.
 */
final class VaultSavedGame {

    static final class Loader extends AnvilChunkLoader {

        final Map<ChunkCoordIntPair, NBTTagCompound> queued = new LinkedHashMap<ChunkCoordIntPair, NBTTagCompound>();

        Loader(File folder) {
            super(folder);
        }

        @Override
        protected void addChunkToPending(ChunkCoordIntPair at, NBTTagCompound tag) {
            queued.put(at, tag);
        }

        NBTTagCompound read(World world, int chunkX, int chunkZ) throws IOException {
            NBTTagCompound waiting = queued.get(new ChunkCoordIntPair(chunkX, chunkZ));
            if (waiting != null) {
                return waiting;
            }
            Object[] data = loadChunk__Async(world, chunkX, chunkZ);
            return data == null ? null : (NBTTagCompound) data[1];
        }

        void writeOne() throws IOException {
            Iterator<Map.Entry<ChunkCoordIntPair, NBTTagCompound>> next = queued.entrySet()
                .iterator();
            if (next.hasNext()) {
                Map.Entry<ChunkCoordIntPair, NBTTagCompound> chunk = next.next();
                next.remove();
                DataOutputStream out = RegionFileCache
                    .getChunkOutputStream(chunkSaveLocation, chunk.getKey().chunkXPos, chunk.getKey().chunkZPos);
                CompressedStreamTools.write(chunk.getValue(), out);
                out.close();
            }
        }
    }

    final File root;
    private final Map<Integer, VaultBlockWorld> worlds = new LinkedHashMap<Integer, VaultBlockWorld>();
    private final Map<Integer, Loader> loaders = new LinkedHashMap<Integer, Loader>();

    VaultSavedGame(File root) {
        this.root = root;
        root.mkdirs();
        VaultTestSupport.ensureTileMappings();
    }

    VaultBlockWorld world(int dimension) {
        VaultBlockWorld world = worlds.get(dimension);
        if (world == null) {
            world = VaultBlockWorld.create(root, dimension);
            worlds.put(dimension, world);
            File folder = dimension == 0 ? root : new File(root, "DIM" + dimension);
            prepareRegion(new File(folder, "region/r.0.0.mca"));
            loaders.put(dimension, new Loader(folder));
        }
        return world;
    }

    /** An empty region file as the game makes it, but in one write instead of two thousand. */
    private static void prepareRegion(File file) {
        if (!file.exists()) {
            file.getParentFile()
                .mkdirs();
            try {
                Files.write(file.toPath(), new byte[8192]);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    Loader loader(int dimension) {
        world(dimension);
        return loaders.get(dimension);
    }

    static BlockVaultStorage block() {
        return block(VaultKind.ITEM);
    }

    static BlockVaultStorage block(VaultKind kind) {
        return VaultStorage.block(kind, StorageTier.SINGULARITY);
    }

    TileEntityItemVault place(int dimension, int x, int y, int z) {
        return (TileEntityItemVault) placeVault(dimension, x, y, z, VaultKind.ITEM);
    }

    TileEntityVaultStorage placeVault(int dimension, int x, int y, int z, VaultKind kind) {
        VaultBlockWorld world = world(dimension);
        BlockVaultStorage block = block(kind);
        TileEntityVaultStorage tile = kind == VaultKind.FLUID ? new VaultTestFluidVault(StorageTier.SINGULARITY)
            : (TileEntityVaultStorage) block.createNewTileEntity(world, 0);
        world.put(x, y, z, block, tile);
        return tile;
    }

    /** What {@code ItemVaultStorage.placeBlockAt} does once the block stands. */
    TileEntityItemVault place(int dimension, int x, int y, int z, ItemStack item) {
        return (TileEntityItemVault) place(dimension, x, y, z, VaultKind.ITEM, item);
    }

    TileEntityVaultStorage place(int dimension, int x, int y, int z, VaultKind kind, ItemStack item) {
        TileEntityVaultStorage tile = placeVault(dimension, x, y, z, kind);
        VaultStorage.applyItemStore(item, tile);
        return tile;
    }

    TileEntityItemVault at(int dimension, int x, int y, int z) {
        return (TileEntityItemVault) world(dimension).getTileEntity(x, y, z);
    }

    TileEntityVaultStorage vaultAt(int dimension, int x, int y, int z) {
        return (TileEntityVaultStorage) world(dimension).getTileEntity(x, y, z);
    }

    List<ItemStack> breakBlock(int dimension, int x, int y, int z) {
        return breakBlock(dimension, x, y, z, VaultKind.ITEM);
    }

    List<ItemStack> breakBlock(int dimension, int x, int y, int z, VaultKind kind) {
        VaultBlockWorld world = world(dimension);
        List<ItemStack> drops = block(kind).getDrops(world, x, y, z, 0, 0);
        world.setBlockToAir(x, y, z);
        world.removeTileEntity(x, y, z);
        return drops;
    }

    /** The chunk is written into its tag and queued; {@link #toDisk()} brings it into the region file. */
    void saveChunk(int dimension, int chunkX, int chunkZ) {
        VaultBlockWorld world = world(dimension);
        Chunk chunk = new Chunk(world, chunkX, chunkZ);
        chunk.chunkTileEntityMap = world.tilesIn(chunkX, chunkZ);
        try {
            loader(dimension).saveChunk(world, chunk);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    void toDisk() {
        try {
            for (Loader loader : loaders.values()) {
                while (!loader.queued.isEmpty()) {
                    loader.writeOne();
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    void loadChunk(int dimension, int chunkX, int chunkZ) {
        VaultBlockWorld world = world(dimension);
        NBTTagCompound tag;
        try {
            tag = loader(dimension).read(world, chunkX, chunkZ);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        if (tag == null) {
            return;
        }
        NBTTagList saved = tag.getCompoundTag("Level")
            .getTagList("TileEntities", 10);
        List<TileEntity> loaded = new ArrayList<TileEntity>();
        for (int i = 0; i < saved.tagCount(); i++) {
            // first the tile entity without a world, then the world, then validate: AnvilChunkLoader and Chunk
            TileEntity tile = TileEntity.createAndLoadEntity(saved.getCompoundTagAt(i));
            tile.setWorldObj(world);
            tile.validate();
            loaded.add(tile);
        }
        for (TileEntity tile : loaded) {
            BlockVaultStorage block = tile instanceof TileEntityVaultStorage
                ? block(((TileEntityVaultStorage) tile).kind())
                : block();
            world.appear(tile, block);
        }
    }

    /** ChunkProviderServer: the chunk is saved first, its tile entities hear of it one tick later. */
    void unloadChunk(int dimension, int chunkX, int chunkZ) {
        saveChunk(dimension, chunkX, chunkZ);
        for (TileEntity tile : world(dimension).tilesIn(chunkX, chunkZ)
            .values()) {
            tile.onChunkUnload();
            world(dimension).vanish(tile);
        }
    }

    /** The game is gone from one moment to the next: only what is on the disk stays. */
    void crash() {
        worlds.clear();
        loaders.clear();
        VaultContentWriter.forget();
        VaultContentClaims.clear();
    }

    /** Gives the region files free; the game keeps them open, and opening them takes longer than all the rest. */
    void close() {
        crash();
        RegionFileCache.clearRegionFileReferences();
    }

    File folder() {
        return new File(root, VaultContentFiles.DIRECTORY);
    }

    /** Nothing can be read from or written into the folder of the vaults until {@link #heal()}. */
    void blockFolder() throws IOException {
        File away = new File(root, "scc_vault_away");
        if (folder().exists() && !folder().renameTo(away)) {
            throw new IOException("could not move the folder");
        }
        if (!folder().createNewFile()) {
            throw new IOException("could not block the folder");
        }
    }

    void heal() throws IOException {
        File away = new File(root, "scc_vault_away");
        if (!folder().delete()) {
            throw new IOException("could not free the folder");
        }
        if (away.exists() && !away.renameTo(folder())) {
            throw new IOException("could not bring the folder back");
        }
    }
}
