package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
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
public abstract class TileEntityVaultStorage extends TileEntity implements BlockSettingsHost {

    private final ConnectorState state = new ConnectorState();
    private StorageTier tierHint;
    protected long fillUsed;
    protected long fillTotal;
    protected int countedBytes;
    /** Id under which this vault, and no other, writes its files; null as long as it has none. */
    protected String contentId;
    /** Where the vault stood when it got the id. */
    protected String contentPlace;
    protected long savedVersion = -1L;
    /** State of the store that file holds. */
    protected long savedContents = Long.MIN_VALUE;
    /** A file whose contents are not in the store: no world yet, busy, or broken. Written back unchanged. */
    protected NBTTagCompound waiting;
    protected boolean damagedReference;
    protected long nextLook;
    /** What this vault holds inside its chunk, see {@link VaultContentClaims#chunkBytes}. */
    protected long countedContents = Long.MIN_VALUE;
    private final Object preparationLock = new Object();
    private VaultContentPreparer.Prepared preparation;

    protected TileEntityVaultStorage() {}

    protected TileEntityVaultStorage(StorageTier tier) {
        this.tierHint = tier;
    }

    public abstract VaultKind kind();

    public ConnectorState state() {
        return state;
    }

    @Override
    public NBTTagCompound captureSettings() {
        NBTTagCompound tag = new NBTTagCompound();
        state.save(tag);
        tag.removeTag("facing");
        return tag.hasNoTags() ? null : tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        int facing = state.facing();
        state.load(settings == null ? new NBTTagCompound() : settings);
        state.setFacing(facing);
        markChanged();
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

    /** Reads the kind-specific store compound into the live store. */
    protected abstract void applyStoreTag(NBTTagCompound store);

    /** Reads the kind-specific store compound. */
    protected void loadStoreFrom(NBTTagCompound source) {
        forgetFile();
        applyStoreTag(source);
    }

    /** The current contents, safe to write on another thread. */
    protected abstract VaultStoreSnapshot snapshot();

    /** The version of the live store, used to notice changes since its file was written. */
    protected abstract long storeContentVersion();

    /** Number of distinct entries in the live store, for the inline limit. */
    protected abstract int storeKinds();

    /** Total contents shown on a dropped item reference. */
    protected abstract long storedAmount();

    /** Splits the live store into item-tag-sized parts when no file can be written. */
    protected abstract List<NBTTagCompound> splitStore(int maxCompressedBytes);

    protected abstract void markStoreDamaged();

    protected abstract boolean storeIsDamaged();

    /** Writes the store part of the chunk tag; a large vault puts it in a versioned file instead. */
    protected void writeStoreToTag(NBTTagCompound tag) {
        File directory = VaultContentFiles.directory(worldObj);
        if (waiting != null || damagedReference) {
            countInChunk(0);
            if (waiting != null && waiting.hasKey("storeId", 8)) {
                tag.setString("storeId", waiting.getString("storeId"));
                tag.setLong("storeVersion", versionIn(waiting));
                keepForOthers(directory, waiting.getString("storeId"), versionIn(waiting));
            }
            if (damagedReference) {
                tag.setBoolean("storeDamaged", true);
            }
            return;
        }
        leaveMovedId(directory);
        long version = storeContentVersion();
        if (contentId != null && savedContents == version
            && (directory == null || VaultContentFiles.exists(directory, contentId, savedVersion))) {
            countInChunk(0);
            writeReference(tag, directory);
            return;
        }
        NBTTagCompound storeTag = new NBTTagCompound();
        saveStoreTo(storeTag);
        if (directory == null) {
            tag.setTag("store", storeTag);
            return;
        }
        if (staysInChunk(version, storeTag)) {
            if (contentId != null) {
                returnToChunk(directory);
            }
            tag.setTag("store", storeTag);
            return;
        }
        if (writeFile(directory)) {
            countInChunk(0);
            writeReference(tag, directory);
            VaultContentClaims.written(directory, contentId, savedVersion);
            return;
        }
        int size = VaultContentFiles.compressedSize(storeTag);
        long together = countInChunk(size);
        if (together <= VaultContentFiles.CHUNK_FALLBACK_LIMIT) {
            tag.setTag("store", storeTag);
            SccPort.LOG.warn(
                "The vault file at {} could not be written; its contents stay in the chunk ({} bytes)",
                place(),
                size);
            deferWrite(directory);
            return;
        }
        if (contentId != null && savedVersion >= 0L && VaultContentFiles.exists(directory, contentId, savedVersion)) {
            countInChunk(0);
            writeReference(tag, directory);
            SccPort.LOG.warn(
                "The vault file at {} could not be written; the last good version {} stays named instead",
                place(),
                savedVersion);
            deferWrite(directory);
            return;
        }
        tag.setTag("store", storeTag);
        SccPort.LOG.error(
            "The vault file at {} could not be written and the contents are too large for the chunk ({} bytes); "
                + "nothing is deleted and the write is tried again",
            place(),
            size);
        deferWrite(directory);
    }

    /** Reads the store part of the chunk tag; a file reference is loaded through the versioned files. */
    protected void readStoreFromTag(NBTTagCompound tag) {
        forgetFile();
        if (tag == null) {
            return;
        }
        if (!tag.getString("storeId")
            .isEmpty()) {
            readReference(tag, false);
            return;
        }
        if (tag.getBoolean("storeDamaged")) {
            damagedReference = true;
            markStoreDamaged();
            return;
        }
        if (tag.hasKey("store", 10)) {
            NBTTagCompound storeTag = tag.getCompoundTag("store");
            applyStoreTag(storeTag);
            File directory = VaultContentFiles.directory(worldObj);
            if (directory != null && !staysInChunk(storeContentVersion(), storeTag)) {
                if (writeFile(directory)) {
                    countInChunk(0);
                }
            }
        }
    }

    /** Notes what this vault holds inside its chunk; returns what all vaults of the chunk hold there now. */
    protected long countInChunk(int bytes) {
        countedContents = Long.MIN_VALUE;
        int change = bytes - countedBytes;
        countedBytes = bytes;
        return VaultContentClaims.chunkBytes(worldObj, xCoord >> 4, zCoord >> 4, change);
    }

    private boolean staysInChunk(long version, NBTTagCompound storeTag) {
        if (storeKinds() > VaultContentFiles.INLINE_TYPE_LIMIT) {
            return false;
        }
        int size = countedBytes;
        if (countedContents != version) {
            size = VaultContentFiles.compressedSize(storeTag);
        }
        if (size > VaultContentFiles.INLINE_COMPRESSED_LIMIT) {
            return false;
        }
        long together = countInChunk(size);
        countedContents = version;
        return together <= VaultContentFiles.CHUNK_LIMIT;
    }

    private void returnToChunk(File directory) {
        VaultContentClaims.release(directory, contentId, this);
        contentId = null;
        contentPlace = null;
        savedVersion = -1L;
        savedContents = Long.MIN_VALUE;
        clearPreparation();
    }

    private static long versionIn(NBTTagCompound reference) {
        return reference.hasKey("storeVersion", 4) ? reference.getLong("storeVersion") : -1L;
    }

    private void writeReference(NBTTagCompound tag, File directory) {
        tag.setString("storeId", contentId);
        tag.setLong("storeVersion", savedVersion);
        keepForOthers(directory, contentId, savedVersion);
    }

    /** Whoever asks for the tag without saving a chunk may carry it away and bring it back at any time. */
    private static void keepForOthers(File directory, String id, long version) {
        if (directory != null && !VaultSavedChunks.beingWritten()) {
            VaultContentFiles.keep(directory, id, version);
        }
    }

    /** The vault was put somewhere else after it was read: the id stays with the place. */
    private void leaveMovedId(File directory) {
        if (contentId != null && directory != null && !place().equals(contentPlace)) {
            VaultContentFiles.keep(directory, contentId, savedVersion);
            VaultContentClaims.release(directory, contentId, this);
            contentId = null;
            contentPlace = null;
            savedVersion = -1L;
            savedContents = Long.MIN_VALUE;
        }
    }

    private String place() {
        return VaultContentClaims.place(worldObj, xCoord, yCoord, zCoord);
    }

    /** Writes the contents as they are now into a new version; false when that is not possible. */
    private boolean writeFile(File directory) {
        long version = storeContentVersion();
        if (usePrepared(version, directory)) {
            return true;
        }
        VaultStoreSnapshot contents = snapshot();
        String id = contentId == null ? UUID.randomUUID()
            .toString() : contentId;
        String place = place();
        long fileVersion = VaultContentClaims.next(directory, id, place, this);
        if (!VaultContentFiles.write(directory, id, fileVersion, place, contents)) {
            return false;
        }
        contentId = id;
        contentPlace = place;
        savedVersion = fileVersion;
        savedContents = version;
        SccStory.recordAt(worldObj, xCoord, yCoord, zCoord, SccStory.Kind.VAULT_WRITTEN, id, fileVersion);
        return true;
    }

    /** Uses the version already written on a background thread, waiting only when it is still running. */
    private boolean usePrepared(long version, File directory) {
        String place = place();
        VaultContentPreparer.Prepared prep;
        boolean discard = false;
        synchronized (preparationLock) {
            prep = preparation;
            if (prep == null) {
                return false;
            }
            if (!VaultContentPreparer.isCurrent(prep.generation) || prep.storeVersion != version
                || contentId == null
                || !prep.id.equals(contentId)
                || !prep.place.equals(place)) {
                preparation = null;
                discard = true;
            }
        }
        if (discard) {
            VaultContentPreparer.cancel(prep);
            return false;
        }
        if (!VaultContentPreparer.finish(prep)) {
            synchronized (preparationLock) {
                if (preparation == prep) {
                    preparation = null;
                }
            }
            return false;
        }
        synchronized (preparationLock) {
            if (preparation != prep) {
                return false;
            }
            if (!VaultContentFiles.exists(directory, prep.id, prep.fileVersion)) {
                preparation = null;
                return false;
            }
            preparation = null;
        }
        contentId = prep.id;
        contentPlace = prep.place;
        savedVersion = prep.fileVersion;
        savedContents = version;
        SccStory.recordAt(worldObj, xCoord, yCoord, zCoord, SccStory.Kind.VAULT_WRITTEN, prep.id, prep.fileVersion);
        return true;
    }

    /** Starts preparing the first change after a save on a background thread while the vault stands. */
    private void prepareInBackground() {
        if (worldObj == null || worldObj.isRemote || waiting != null || damagedReference || storeIsDamaged()) {
            return;
        }
        if (contentId == null || storeKinds() < VaultContentFiles.PREPARE_MIN_KINDS) {
            return;
        }
        long version = storeContentVersion();
        if (savedContents != Long.MIN_VALUE && version != savedContents + 1L) {
            return;
        }
        File directory = VaultContentFiles.directory(worldObj);
        if (directory == null) {
            return;
        }
        String id = contentId;
        String place = place();
        VaultStoreSnapshot contents = snapshot();
        long fileVersion = VaultContentClaims.next(directory, id, place, this);
        final VaultContentPreparer.Prepared prep = new VaultContentPreparer.Prepared(
            directory,
            id,
            fileVersion,
            place,
            version,
            contents);
        VaultContentPreparer.Prepared old;
        synchronized (preparationLock) {
            if (!id.equals(contentId) || storeContentVersion() != version) {
                return;
            }
            old = preparation;
            preparation = prep;
        }
        if (old != null && old != prep) {
            VaultContentPreparer.cancel(old);
        }
        VaultContentPreparer.schedule(prep);
    }

    private void clearPreparation() {
        VaultContentPreparer.Prepared old;
        synchronized (preparationLock) {
            old = preparation;
            preparation = null;
        }
        if (old != null) {
            VaultContentPreparer.cancel(old);
        }
    }

    /**
     * Queues another try for a failed write without changing which version the vault names. Until that file is on
     * disk the chunk carries the contents or keeps the last good version; only a version that exists may be named.
     */
    private void deferWrite(File directory) {
        long version = storeContentVersion();
        VaultStoreSnapshot contents = snapshot();
        String id = contentId == null ? UUID.randomUUID()
            .toString() : contentId;
        String place = place();
        long fileVersion = VaultContentClaims.next(directory, id, place, this);
        VaultContentWriter.submit(directory, id, fileVersion, place, contents, true);
    }

    private void forgetFile() {
        contentId = null;
        contentPlace = null;
        savedVersion = -1L;
        savedContents = Long.MIN_VALUE;
        waiting = null;
        damagedReference = false;
        nextLook = 0L;
        clearPreparation();
    }

    /**
     * Brings in the contents of a file. Only the vault at the place the file names goes on under its id; every other
     * one, and every placed item, keeps the contents and writes them under an id of its own.
     */
    private void readReference(NBTTagCompound tag, boolean item) {
        String id = tag.getString("storeId");
        long version = versionIn(tag);
        File directory = VaultContentFiles.directory(worldObj);
        NBTTagCompound reference = (NBTTagCompound) tag.copy();
        forgetFile();
        if (directory == null) {
            wait(reference, false);
            return;
        }
        VaultStoreSnapshot memory = VaultContentWriter.contents(directory, id, version);
        VaultContentFiles.Loaded loaded = memory == null ? VaultContentFiles.load(directory, id, version)
            : new VaultContentFiles.Loaded(
                memory.toTag(),
                false,
                false,
                version,
                VaultContentWriter.owner(directory, id, version));
        if (loaded.store == null) {
            wait(reference, !loaded.busy);
            nextLook = System.currentTimeMillis() + 5_000L;
            SccPort.LOG.warn(
                "Vault file {} version {} at {} {}; the vault refuses work and nothing is changed",
                id,
                version,
                place(),
                loaded.busy ? "is held by another program" : "is missing or damaged");
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.fault(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.VAULT,
                "Vault file " + id + " version " + version + " is unavailable; the vault refuses work",
                null);
            if (!loaded.busy) {
                VaultContentWriter.tellOperators("scc.vault.damaged");
            }
            return;
        }
        applyStoreTag(loaded.store);
        SccStory.recordAt(worldObj, xCoord, yCoord, zCoord, SccStory.Kind.VAULT_LOADED, id, loaded.version);
        if (loaded.recovered && version >= 0L) {
            SccPort.LOG.error(
                "Vault file {} version {} at {} is missing or damaged; took version {} instead, contents may differ",
                id,
                version,
                place(),
                loaded.version);
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.fault(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.VAULT,
                "Vault file " + id + " version " + version + " is missing or damaged; took version " + loaded.version,
                null);
            VaultContentWriter.tellOperators("scc.vault.recovered", xCoord, yCoord, zCoord);
        }
        if (!item && VaultContentClaims.claim(directory, id, loaded.owner, place(), loaded.version, this)) {
            contentId = id;
            contentPlace = place();
            savedVersion = loaded.version;
            savedContents = loaded.recovered ? Long.MIN_VALUE : storeContentVersion();
            return;
        }
        // Until the chunk of this vault is saved with an id of its own, the disk still refers to the other one.
        // A file of the first format has no owner and only the saved chunk can protect it; it must not get a mark
        // that would keep it in the live folder after the chunk has moved to the new format.
        if (item || loaded.owner != null) {
            VaultContentFiles.keep(directory, id, loaded.version);
        }
        worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
    }

    private void wait(NBTTagCompound reference, boolean damaged) {
        waiting = reference;
        damagedReference = damaged;
        // nobody may put anything into a store whose contents are not known
        markStoreDamaged();
    }

    /**
     * The reference the dropped item carries, or null when it has to carry the contents themselves. The version is
     * written before the item can name it, so an item never names a file that is not on the disk; when it cannot be
     * written the contents go into the items themselves as before.
     */
    NBTTagCompound referenceForDrop() {
        File directory = VaultContentFiles.directory(worldObj);
        NBTTagCompound reference = new NBTTagCompound();
        if (waiting != null || damagedReference) {
            if (waiting != null && waiting.hasKey("storeId", 8)) {
                reference.setString("storeId", waiting.getString("storeId"));
                reference.setLong("storeVersion", versionIn(waiting));
                reference.setLong("storeUsed", waiting.getLong("fillUsed"));
                if (directory != null) {
                    VaultContentFiles.keep(directory, waiting.getString("storeId"), versionIn(waiting));
                }
            }
            if (damagedReference) {
                reference.setBoolean("storeDamaged", true);
            }
            return reference;
        }
        if (directory == null) {
            return null;
        }
        leaveMovedId(directory);
        long version = storeContentVersion();
        if (contentId == null || savedContents != version) {
            if (contentId == null && storeKinds() <= VaultContentFiles.INLINE_TYPE_LIMIT) {
                NBTTagCompound storeTag = new NBTTagCompound();
                saveStoreTo(storeTag);
                if (VaultContentFiles.compressedSize(storeTag) <= VaultContentFiles.INLINE_COMPRESSED_LIMIT) {
                    return null;
                }
            }
            if (!writeFile(directory)) {
                return null;
            }
        } else if (!VaultContentFiles.exists(directory, contentId, savedVersion) && !writeFile(directory)) {
            return null;
        }
        VaultContentFiles.keep(directory, contentId, savedVersion);
        reference.setString("storeId", contentId);
        reference.setLong("storeVersion", savedVersion);
        reference.setLong("storeUsed", storedAmount());
        return reference;
    }

    /** Applies a dropped item that carries a file reference instead of an inline store. */
    boolean applyStoreReference(NBTTagCompound blockTag) {
        if (blockTag.getString("storeId")
            .isEmpty()) {
            forgetFile();
            damagedReference = true;
            markStoreDamaged();
            return true;
        }
        NBTTagCompound reference = (NBTTagCompound) blockTag.copy();
        reference.setLong("fillUsed", blockTag.getLong("storeUsed"));
        readReference(reference, true);
        return true;
    }

    /** True when the store is unreadable; the tile refuses work and never deletes the file. */
    public boolean storeDamaged() {
        return damaged();
    }

    /** True when the external file could not be read; the vault refuses all work. */
    public boolean damaged() {
        return damagedReference || storeIsDamaged();
    }

    public boolean isDamaged() {
        return damaged();
    }

    public String storeError() {
        return damaged() ? "scc.vault.damaged" : null;
    }

    protected final boolean pendingReference() {
        return waiting != null || damagedReference;
    }

    protected final long waitingFillUsed() {
        return waiting == null ? 0L : waiting.getLong("fillUsed");
    }

    /** The game reads a tile entity before it has a world: here a waiting file is looked for again. */
    protected final void retryWaiting() {
        if (waiting != null && !damagedReference
            && VaultContentFiles.directory(worldObj) != null
            && System.currentTimeMillis() >= nextLook) {
            readReference(waiting, false);
            recomputeFill();
        }
    }

    String contentId() {
        return contentId;
    }

    long savedVersion() {
        return savedVersion;
    }

    /** Called whenever content changed; no per-tick work. */
    protected void onStoreChanged() {
        recomputeFill();
        markDirty();
        updateFillMetadata();
        prepareInBackground();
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
        File directory = VaultContentFiles.directory(worldObj);
        if (contentId != null && directory != null) {
            VaultContentClaims.release(directory, contentId, this);
        }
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

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
