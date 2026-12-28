package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** A VaultSavedGame whose chunk tags live in memory instead of gzip/region files; vault files stay real. */
final class VaultMemoryGame {

    static final class Loader extends AnvilChunkLoader {

        final Map<ChunkCoordIntPair, NBTTagCompound> queued = new LinkedHashMap<ChunkCoordIntPair, NBTTagCompound>();
        final Map<ChunkCoordIntPair, NBTTagCompound> disk;

        Loader(File folder, Map<ChunkCoordIntPair, NBTTagCompound> disk) {
            super(folder);
            this.disk = disk;
        }

        @Override
        protected void addChunkToPending(ChunkCoordIntPair at, NBTTagCompound tag) {
            queued.put(at, (NBTTagCompound) tag.copy());
        }

        NBTTagCompound read(int chunkX, int chunkZ) {
            ChunkCoordIntPair at = new ChunkCoordIntPair(chunkX, chunkZ);
            NBTTagCompound waiting = queued.get(at);
            if (waiting != null) {
                return waiting;
            }
            NBTTagCompound saved = disk.get(at);
            return saved == null ? null : (NBTTagCompound) saved.copy();
        }

        void flush() {
            for (Map.Entry<ChunkCoordIntPair, NBTTagCompound> entry : queued.entrySet()) {
                disk.put(entry.getKey(), entry.getValue());
            }
            queued.clear();
        }
    }

    final File root;
    private final Map<Integer, VaultBlockWorld> worlds = new LinkedHashMap<Integer, VaultBlockWorld>();
    private final Map<Integer, Loader> loaders = new LinkedHashMap<Integer, Loader>();
    private final Map<Integer, Map<ChunkCoordIntPair, NBTTagCompound>> disks = new LinkedHashMap<Integer, Map<ChunkCoordIntPair, NBTTagCompound>>();

    VaultMemoryGame(File root) {
        this.root = root;
        root.mkdirs();
        VaultTestSupport.ensureTileMappings();
    }

    private Map<ChunkCoordIntPair, NBTTagCompound> disk(int dimension) {
        Map<ChunkCoordIntPair, NBTTagCompound> disk = disks.get(dimension);
        if (disk == null) {
            disk = new LinkedHashMap<ChunkCoordIntPair, NBTTagCompound>();
            disks.put(dimension, disk);
        }
        return disk;
    }

    VaultBlockWorld world(int dimension) {
        VaultBlockWorld world = worlds.get(dimension);
        if (world == null) {
            world = VaultBlockWorld.create(root, dimension);
            worlds.put(dimension, world);
            loaders.put(dimension, new Loader(root, disk(dimension)));
        }
        return world;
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

    void saveChunk(int dimension, int chunkX, int chunkZ) {
        VaultBlockWorld world = world(dimension);
        Chunk chunk = new Chunk(world, chunkX, chunkZ);
        chunk.chunkTileEntityMap = world.tilesIn(chunkX, chunkZ);
        try {
            loaders.get(dimension)
                .saveChunk(world, chunk);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    void toDisk() {
        for (Loader loader : loaders.values()) {
            loader.flush();
        }
    }

    void loadChunk(int dimension, int chunkX, int chunkZ) {
        VaultBlockWorld world = world(dimension);
        NBTTagCompound tag = loaders.get(dimension)
            .read(chunkX, chunkZ);
        if (tag == null) {
            return;
        }
        NBTTagList saved = tag.getCompoundTag("Level")
            .getTagList("TileEntities", 10);
        List<TileEntity> loaded = new ArrayList<TileEntity>();
        for (int i = 0; i < saved.tagCount(); i++) {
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

    void unloadChunk(int dimension, int chunkX, int chunkZ) {
        saveChunk(dimension, chunkX, chunkZ);
        for (TileEntity tile : world(dimension).tilesIn(chunkX, chunkZ)
            .values()) {
            tile.onChunkUnload();
            world(dimension).vanish(tile);
        }
    }

    void crash() {
        worlds.clear();
        loaders.clear();
        VaultContentWriter.forget();
        VaultContentClaims.clear();
    }

    void close() {
        crash();
    }

    File folder() {
        return new File(root, VaultContentFiles.DIRECTORY);
    }

    Map<Integer, Map<ChunkCoordIntPair, NBTTagCompound>> snapshotChunks() {
        Map<Integer, Map<ChunkCoordIntPair, NBTTagCompound>> copy = new LinkedHashMap<Integer, Map<ChunkCoordIntPair, NBTTagCompound>>();
        for (Map.Entry<Integer, Map<ChunkCoordIntPair, NBTTagCompound>> dimension : disks.entrySet()) {
            Map<ChunkCoordIntPair, NBTTagCompound> chunks = new LinkedHashMap<ChunkCoordIntPair, NBTTagCompound>();
            for (Map.Entry<ChunkCoordIntPair, NBTTagCompound> chunk : dimension.getValue()
                .entrySet()) {
                chunks.put(
                    chunk.getKey(),
                    (NBTTagCompound) chunk.getValue()
                        .copy());
            }
            copy.put(dimension.getKey(), chunks);
        }
        return copy;
    }

    void restoreChunks(Map<Integer, Map<ChunkCoordIntPair, NBTTagCompound>> saved) {
        disks.clear();
        for (Map.Entry<Integer, Map<ChunkCoordIntPair, NBTTagCompound>> dimension : saved.entrySet()) {
            Map<ChunkCoordIntPair, NBTTagCompound> chunks = new LinkedHashMap<ChunkCoordIntPair, NBTTagCompound>();
            for (Map.Entry<ChunkCoordIntPair, NBTTagCompound> chunk : dimension.getValue()
                .entrySet()) {
                chunks.put(
                    chunk.getKey(),
                    (NBTTagCompound) chunk.getValue()
                        .copy());
            }
            disks.put(dimension.getKey(), chunks);
        }
    }

    void blockFolder() throws java.io.IOException {
        File away = new File(root, "scc_vault_away");
        if (folder().exists() && !folder().renameTo(away)) {
            throw new java.io.IOException("could not move the folder");
        }
        if (!folder().createNewFile()) {
            throw new java.io.IOException("could not block the folder");
        }
    }

    void heal() throws java.io.IOException {
        File away = new File(root, "scc_vault_away");
        if (!folder().delete()) {
            throw new java.io.IOException("could not free the folder");
        }
        if (away.exists() && !away.renameTo(folder())) {
            throw new java.io.IOException("could not bring the folder back");
        }
    }
}
