package io.github.miguelsilvaporto.sccport.vault;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/**
 * Shared tile entity of every vault storage block. The block is its own storage connector: the
 * connector state (flow, priorities, filter) lives here and the view targets this same position,
 * as in Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), {@code network/SccStorageBlockEntity}.
 *
 * <p>
 * The item/fluid content is never put in the client update packet (like the original's
 * {@code getUpdateTag()} removing {@code "store"}); only the connector settings and fill numbers
 * travel. No ticker runs: fill state is recomputed on changes only.
 */
public abstract class TileEntityVaultStorage extends TileEntity {

    private final ConnectorState state = new ConnectorState();
    private StorageTier tierHint;
    protected long fillUsed;
    protected long fillTotal;
    protected int countedBytes;

    protected TileEntityVaultStorage() {}

    protected TileEntityVaultStorage(StorageTier tier) {
        this.tierHint = tier;
    }

    public abstract VaultKind kind();

    public ConnectorState state() {
        return state;
    }

    public StorageTier tier() {
        BlockVaultStorage block = vaultBlock();
        if (block != null) {
            return block.storageTier();
        }
        return tierHint != null ? tierHint : StorageTier.BASIC;
    }

    protected BlockVaultStorage vaultBlock() {
        if (blockType instanceof BlockVaultStorage) {
            return (BlockVaultStorage) blockType;
        }
        if (worldObj != null && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockVaultStorage) {
                return (BlockVaultStorage) block;
            }
        }
        return null;
    }

    /** Gives the tile its tier before it is attached to a world (created by the block or tests). */
    public void setTierHint(StorageTier tier) {
        this.tierHint = tier;
    }

    public long fillUsed() {
        return fillUsed;
    }

    public long fillTotal() {
        return fillTotal;
    }

    /** Recomputes the cached fill numbers from the live store. */
    protected abstract void recomputeFill();

    public abstract boolean emptyStore();

    /** Writes the kind-specific store compound ({@code entries}, {@code tanks} or {@code fe}). */
    protected abstract void saveStoreTo(NBTTagCompound store);

    /** Reads the kind-specific store compound. */
    protected abstract void loadStoreFrom(NBTTagCompound store);

    /** Writes the store part of the chunk tag; a large item vault overrides this with a file reference. */
    protected void writeStoreToTag(NBTTagCompound tag) {
        NBTTagCompound store = new NBTTagCompound();
        saveStoreTo(store);
        tag.setTag("store", store);
        if (worldObj != null) {
            countInChunk(VaultContentFiles.compressedSize(store));
        }
    }

    /** Reads the store part of the chunk tag; a large item vault overrides this with a file reference. */
    protected void readStoreFromTag(NBTTagCompound tag) {
        if (tag != null && tag.hasKey("store")) {
            loadStoreFrom(tag.getCompoundTag("store"));
        }
    }

    /** Notes what this vault holds inside its chunk; returns what all vaults of the chunk hold there now. */
    protected long countInChunk(int bytes) {
        int change = bytes - countedBytes;
        countedBytes = bytes;
        return VaultContentClaims.chunkBytes(worldObj, xCoord >> 4, zCoord >> 4, change);
    }

    /** True when the store is unreadable; the tile refuses work and never deletes the file. */
    public boolean storeDamaged() {
        return false;
    }

    /** Called whenever content changed; no per-tick work. */
    protected void onStoreChanged() {
        recomputeFill();
        markDirty();
        updateFillMetadata();
    }

    /** Called after a dropped item's store was loaded into a freshly placed block. */
    public void afterStoreLoaded() {
        recomputeFill();
        markDirty();
        updateFillMetadata();
    }

    @Override
    public void validate() {
        super.validate();
        recomputeFill();
        updateFillMetadata();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        countInChunk(0);
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        countInChunk(0);
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    /** Recomputes the fill level metadata (0..4) if the block is placed and it changed. */
    protected void updateFillMetadata() {
        // While its chunk is still being loaded the block may not be asked for: that would load the chunk again,
        // without end.
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        if (!(worldObj.getBlock(xCoord, yCoord, zCoord) instanceof BlockVaultStorage)) {
            return;
        }
        int level = BlockVaultStorage.fillLevel(fillUsed, fillTotal);
        int current = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        if (current != level) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, level, 2);
        }
    }

    /** Marks the network dirty and syncs the small connector settings packet; used by the GUI. */
    public void markChanged() {
        markDirty();
        if (worldObj != null) {
            if (!worldObj.isRemote) {
                worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
                NetworkCache.invalidate(worldObj);
            } else {
                worldObj.markBlockRangeForRenderUpdate(
                    xCoord - 1,
                    yCoord - 1,
                    zCoord - 1,
                    xCoord + 1,
                    yCoord + 1,
                    zCoord + 1);
            }
        }
    }

    public ConnectorRef connectorRef(StorageWorld world, int x, int y, int z) {
        return new ConnectorRef(world, x, y, z, -1, state, new ConnectorRef.Lifecycle() {

            @Override
            public boolean alive() {
                return !isInvalid();
            }

            @Override
            public void changed() {
                markChanged();
            }
        }, true);
    }

    public int comparatorOutput() {
        long used = fillUsed;
        long total = fillTotal;
        if (used <= 0L) {
            return 0;
        }
        if (total <= 0L) {
            return 1;
        }
        if (used >= total) {
            return 15;
        }
        long scaled = used * 15L / total;
        return (int) Math.max(1L, Math.min(15L, scaled));
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        // first of all: a store that is filled with the size of a smaller tier would cut off what does not fit
        readTier(tag);
        state.load(tag.getCompoundTag("Connector"));
        readStoreFromTag(tag);
        recomputeFill();
        if (worldObj != null && !worldObj.isRemote) {
            updateFillMetadata();
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag, true);
        tag.setLong("fillUsed", fillUsed);
        tag.setLong("fillTotal", fillTotal);
    }

    protected void writeState(NBTTagCompound tag, boolean includeStore) {
        // the block cannot be asked while the chunk loads
        tag.setString("tier", tier().id());
        NBTTagCompound stateTag = new NBTTagCompound();
        state.save(stateTag);
        tag.setTag("Connector", stateTag);
        if (includeStore) {
            writeStoreToTag(tag);
        }
    }

    /** Only for a tile made by loading the world; one made by its block, as when upgrading, knows its tier already. */
    private void readTier(NBTTagCompound tag) {
        if (tierHint != null) {
            return;
        }
        for (StorageTier saved : StorageTier.values()) {
            if (saved.id()
                .equals(tag.getString("tier"))) {
                tierHint = saved;
            }
        }
    }

    protected void readState(NBTTagCompound tag) {
        state.load(tag.getCompoundTag("Connector"));
        readTier(tag);
        if (tag.hasKey("fillUsed")) {
            fillUsed = tag.getLong("fillUsed");
        }
        if (tag.hasKey("fillTotal")) {
            fillTotal = tag.getLong("fillTotal");
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag, false);
        tag.setLong("fillUsed", fillUsed);
        tag.setLong("fillTotal", fillTotal);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        readState(pkt.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }
}
