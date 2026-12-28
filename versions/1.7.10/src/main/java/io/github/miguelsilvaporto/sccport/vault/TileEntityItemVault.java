package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/**
 * Item Storage block entity for all six tiers. Implements both {@link BulkStorage} (long counts,
 * used by the network through {@code StorageLogic}) and {@link IInventory} (for hoppers/pipes and
 * other 1.7.10 mods). Contents are saved under {@code store} and travel in the dropped item.
 */
public class TileEntityItemVault extends TileEntityVaultStorage implements BulkStorage, IInventory {

    private VaultItemStore store;
    /** Id under which this vault, and no other, writes its files; null as long as it has none. */
    private String contentId;
    /** Where the vault stood when it got the id. */
    private String contentPlace;
    private long savedVersion = -1L;
    /** State of the store that file holds. */
    private long savedContents = Long.MIN_VALUE;
    /** A file whose contents are not in the store: no world yet, busy, or broken. Written back unchanged. */
    private NBTTagCompound waiting;
    private boolean damagedReference;
    private long nextLook;
    /** What this vault holds inside its chunk, see {@link VaultContentClaims#chunkBytes}. */
    private long countedContents = Long.MIN_VALUE;

    public TileEntityItemVault() {}

    public TileEntityItemVault(StorageTier tier) {
        super(tier);
    }

    @Override
    public VaultKind kind() {
        return VaultKind.ITEM;
    }

    public VaultItemStore itemStore() {
        openStore();
        if (waiting != null && !damagedReference
            && VaultContentFiles.directory(worldObj) != null
            && System.currentTimeMillis() >= nextLook) {
            readReference(waiting, false);
            recomputeFill();
        }
        return store;
    }

    /** The store itself, without looking for its file. */
    private VaultItemStore openStore() {
        if (store == null) {
            store = new VaultItemStore(tier().items(), new Runnable() {

                @Override
                public void run() {
                    onStoreChanged();
                }
            });
        }
        syncTier();
        return store;
    }

    private void syncTier() {
        if (store != null) {
            long wanted = tier().items();
            if (store.capacityLimit() != wanted) {
                store.setCapacity(wanted);
            }
        }
    }

    /** The game reads a tile entity before it has a world: only here the file of the vault can be found. */
    @Override
    public void validate() {
        itemStore();
        super.validate();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        itemStore();
    }

    @Override
    protected void recomputeFill() {
        long total = tier().total(StorageTier.Kind.ITEM);
        fillTotal = total < 0L ? 0L : total;
        // the store is only made when it is first used; until then the size of the tier is known already
        if (waiting != null) {
            fillUsed = waiting.getLong("fillUsed");
        } else if (store != null) {
            fillUsed = store.stored();
        }
    }

    @Override
    public boolean emptyStore() {
        if (waiting != null || damagedReference || store != null && store.isDamaged()) {
            return false;
        }
        return store == null || store.stored() == 0L && !store.hasUnreadable();
    }

    @Override
    public boolean storeDamaged() {
        return damaged();
    }

    /** True when the external file could not be read; the vault refuses all work. */
    public boolean damaged() {
        return damagedReference || store != null && store.isDamaged();
    }

    public boolean isDamaged() {
        return damaged();
    }

    public String storeError() {
        return damaged() ? "scc.vault.damaged" : null;
    }

    @Override
    protected void saveStoreTo(NBTTagCompound target) {
        itemStore().save(target);
    }

    @Override
    protected void loadStoreFrom(NBTTagCompound source) {
        forgetFile();
        openStore().load(source);
        syncTier();
    }

    private void forgetFile() {
        contentId = null;
        savedVersion = -1L;
        savedContents = Long.MIN_VALUE;
        waiting = null;
        damagedReference = false;
        nextLook = 0L;
    }

    // Saving ---------------------------------------------------------------------------------

    @Override
    protected void writeStoreToTag(NBTTagCompound tag) {
        VaultItemStore current = itemStore();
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
        if (contentId != null && savedContents == current.contentVersion()) {
            countInChunk(0);
            writeReference(tag, directory);
            return;
        }
        NBTTagCompound storeTag = new NBTTagCompound();
        current.save(storeTag);
        if (directory == null || contentId == null && staysInChunk(current, storeTag)) {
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
        if (countInChunk(size) <= VaultContentFiles.CHUNK_EMERGENCY_LIMIT) {
            tag.setTag("store", storeTag);
            return;
        }
        // Too much for the chunk, which would then not be saved at all: the contents wait in memory for their file.
        countInChunk(0);
        submit(directory, true);
        writeReference(tag, directory);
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
            savedVersion = -1L;
            savedContents = Long.MIN_VALUE;
        }
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        File directory = VaultContentFiles.directory(worldObj);
        if (contentId != null && directory != null) {
            VaultContentClaims.release(directory, contentId, this);
        }
    }

    private String place() {
        return VaultContentClaims.place(worldObj, xCoord, yCoord, zCoord);
    }

    @Override
    protected long countInChunk(int bytes) {
        countedContents = Long.MIN_VALUE;
        return super.countInChunk(bytes);
    }

    /** Small contents stay in the chunk, unless all the small ones together are too much for it. */
    private boolean staysInChunk(VaultItemStore current, NBTTagCompound storeTag) {
        if (current.types() > VaultContentFiles.INLINE_TYPE_LIMIT) {
            return false;
        }
        int size = countedBytes;
        if (countedContents != current.contentVersion()) {
            size = VaultContentFiles.compressedSize(storeTag);
        }
        if (size > VaultContentFiles.INLINE_COMPRESSED_LIMIT) {
            return false;
        }
        long together = countInChunk(size);
        countedContents = current.contentVersion();
        return together <= VaultContentFiles.CHUNK_LIMIT;
    }

    /** Writes the contents as they are now into a new version; false when that is not possible. */
    private boolean writeFile(File directory) {
        VaultItemStore current = openStore();
        String id = contentId == null ? UUID.randomUUID()
            .toString() : contentId;
        String place = place();
        long version = VaultContentClaims.next(directory, id, place, this);
        if (!VaultContentFiles.write(directory, id, version, place, current.snapshot())) {
            return false;
        }
        contentId = id;
        contentPlace = place;
        savedVersion = version;
        savedContents = current.contentVersion();
        return true;
    }

    /** Gives the contents as they are now a new version that is written by the other thread. */
    private void submit(File directory, boolean failed) {
        VaultItemStore current = openStore();
        if (contentId == null) {
            contentId = UUID.randomUUID()
                .toString();
        }
        String place = place();
        savedVersion = VaultContentClaims.next(directory, contentId, place, this);
        contentPlace = place;
        savedContents = current.contentVersion();
        VaultContentWriter.submit(directory, contentId, savedVersion, place, current.snapshot(), failed);
    }

    // Loading --------------------------------------------------------------------------------

    @Override
    protected void readStoreFromTag(NBTTagCompound tag) {
        VaultItemStore current = openStore();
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
            current.markDamaged();
            return;
        }
        if (tag.hasKey("store", 10)) {
            NBTTagCompound storeTag = tag.getCompoundTag("store");
            current.load(storeTag);
            File directory = VaultContentFiles.directory(worldObj);
            if (directory != null && !staysInChunk(current, storeTag)) {
                writeFile(directory);
            }
        }
    }

    /**
     * Brings in the contents of a file. Only the vault at the place the file names goes on under its id; every other
     * one, and every placed item, keeps the contents and writes them under an id of its own.
     */
    private void readReference(NBTTagCompound tag, boolean item) {
        VaultItemStore current = openStore();
        String id = tag.getString("storeId");
        long version = versionIn(tag);
        File directory = VaultContentFiles.directory(worldObj);
        NBTTagCompound reference = (NBTTagCompound) tag.copy();
        forgetFile();
        if (directory == null) {
            wait(reference, current, false);
            return;
        }
        VaultItemStore.Snapshot memory = VaultContentWriter.contents(directory, id, version);
        VaultContentFiles.Loaded loaded = memory == null ? VaultContentFiles.load(directory, id, version)
            : new VaultContentFiles.Loaded(
                memory.toTag(),
                false,
                false,
                version,
                VaultContentWriter.owner(directory, id, version));
        if (loaded.store == null) {
            wait(reference, current, !loaded.busy);
            nextLook = System.currentTimeMillis() + 5_000L;
            SccPort.LOG.warn(
                "Vault file {} version {} at {} {}; the vault refuses work and nothing is changed",
                id,
                version,
                place(),
                loaded.busy ? "is held by another program" : "is missing or damaged");
            if (!loaded.busy) {
                VaultContentWriter.tellOperators("scc.vault.damaged");
            }
            return;
        }
        current.load(loaded.store);
        if (loaded.recovered && version >= 0L) {
            SccPort.LOG.error(
                "Vault file {} version {} at {} is missing or damaged; took version {} instead, contents may differ",
                id,
                version,
                place(),
                loaded.version);
            VaultContentWriter.tellOperators("scc.vault.recovered", xCoord, yCoord, zCoord);
        }
        if (!item && VaultContentClaims.claim(directory, id, loaded.owner, place(), loaded.version, this)) {
            contentId = id;
            contentPlace = place();
            savedVersion = loaded.version;
            savedContents = loaded.recovered ? Long.MIN_VALUE : current.contentVersion();
            return;
        }
        // Until the chunk of this vault is saved with an id of its own, the disk still refers to the other one.
        VaultContentFiles.keep(directory, id, loaded.version);
        if (item) {
            VaultContentFiles.used(directory, id, loaded.version);
        }
        worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
    }

    private void wait(NBTTagCompound reference, VaultItemStore current, boolean damaged) {
        waiting = reference;
        damagedReference = damaged;
        // nobody may put anything into a store whose contents are not known
        current.markDamaged();
    }

    // Dropping -------------------------------------------------------------------------------

    /**
     * The reference the dropped item carries, or null when it has to carry the contents themselves. A version that
     * is not on the disk yet is written by another thread; that a file can be made at all is tried here before.
     */
    NBTTagCompound referenceForDrop() {
        VaultItemStore current = itemStore();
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
        if (contentId == null || savedContents != current.contentVersion()) {
            if (contentId == null && current.types() <= VaultContentFiles.INLINE_TYPE_LIMIT) {
                NBTTagCompound storeTag = new NBTTagCompound();
                current.save(storeTag);
                if (VaultContentFiles.compressedSize(storeTag) <= VaultContentFiles.INLINE_COMPRESSED_LIMIT) {
                    return null;
                }
            }
            long estimated = 1_000_000L + 1_000L * current.types();
            if (!VaultContentFiles.canWrite(directory, "probe", 0L, estimated)) {
                return null;
            }
            submit(directory, false);
        } else if (VaultContentWriter.stuck(directory, contentId, savedVersion)) {
            return null;
        }
        VaultContentFiles.keep(directory, contentId, savedVersion);
        reference.setString("storeId", contentId);
        reference.setLong("storeVersion", savedVersion);
        reference.setLong("storeUsed", current.stored());
        return reference;
    }

    String contentId() {
        return contentId;
    }

    long savedVersion() {
        return savedVersion;
    }

    /** Applies a dropped item that carries a file reference instead of an inline store. */
    boolean applyStoreReference(NBTTagCompound blockTag) {
        if (blockTag.getString("storeId")
            .isEmpty()) {
            forgetFile();
            damagedReference = true;
            openStore().markDamaged();
            return true;
        }
        NBTTagCompound reference = (NBTTagCompound) blockTag.copy();
        reference.setLong("fillUsed", blockTag.getLong("storeUsed"));
        readReference(reference, true);
        return true;
    }

    // BulkStorage (long network view) --------------------------------------------------------

    @Override
    public boolean isKeyed() {
        return true;
    }

    @Override
    public long countKey(ItemKey key) {
        return itemStore().countKey(key);
    }

    @Override
    public boolean containsKey(ItemKey key) {
        return itemStore().containsKey(key);
    }

    @Override
    public long insertKey(ItemKey key, long amount, boolean simulate) {
        return itemStore().insertKey(key, amount, simulate);
    }

    @Override
    public long extractKey(ItemKey key, long amount, boolean simulate) {
        return itemStore().extractKey(key, amount, simulate);
    }

    @Override
    public boolean visitKeys(KeyVisitor visitor) {
        return itemStore().visitKeys(visitor);
    }

    @Override
    public long contentVersion() {
        return itemStore().contentVersion();
    }

    @Override
    public long roomKey(ItemKey key) {
        return itemStore().roomKey(key);
    }

    @Override
    public int getSlotCount() {
        return itemStore().getSlotCount();
    }

    @Override
    public ItemStack getPrototype(int slot) {
        return itemStore().getPrototype(slot);
    }

    @Override
    public long getCount(int slot) {
        return itemStore().getCount(slot);
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        return itemStore().canInsert(slot, stack);
    }

    @Override
    public long totalCapacity() {
        return itemStore().capacity();
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        return itemStore().getCapacity(slot, stack);
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        return itemStore().insert(slot, stack, amount, simulate);
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        return itemStore().extract(slot, prototype, amount, simulate);
    }

    @Override
    public boolean isVoid(int slot) {
        return false;
    }

    @Override
    public boolean isCreative(int slot) {
        return false;
    }

    @Override
    public void contentChanged() {
        markDirty();
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    @Override
    public Object getStorageIdentity() {
        return this;
    }

    // IInventory (other mods) ----------------------------------------------------------------

    @Override
    public int getSizeInventory() {
        return itemStore().getSizeInventory();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return itemStore().getStackInSlot(slot);
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        return itemStore().decrStackSize(slot, amount);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return itemStore().getStackInSlotOnClosing(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        // Written as a difference to what was shown: a pile may be larger than one stack can say.
        VaultItemStore items = itemStore();
        ItemStack shown = items.getStackInSlot(slot);
        ItemKey shownKey = ItemKey.of(shown);
        ItemKey wantedKey = stack == null || stack.stackSize <= 0 ? null : ItemKey.of(stack);
        long wanted = wantedKey == null ? 0L : stack.stackSize;
        if (shownKey != null && shownKey.equals(wantedKey)) {
            long more = wanted - shown.stackSize;
            if (more > 0L) {
                items.insertKey(wantedKey, more, false);
            } else {
                items.extractKey(wantedKey, -more, false);
            }
            return;
        }
        if (shownKey != null) {
            items.extractKey(shownKey, shown.stackSize, false);
        }
        items.insertKey(wantedKey, wanted, false);
    }

    @Override
    public String getInventoryName() {
        BlockVaultStorage block = vaultBlock();
        return block == null ? "item_storage" : block.getLocalizedName();
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return itemStore().getInventoryStackLimit();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (player == null || worldObj == null || worldObj.isRemote) {
            return true;
        }
        return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        // Hoppers and many pipes raise the stack they were shown and never write it back, which deleted the items.
        // So others may only put into the empty slot at the end; the item joins its own kind by itself.
        VaultItemStore items = itemStore();
        return stack != null && stack.getItem() != null
            && stack.stackSize > 0
            && slot == items.types()
            && items.room() >= stack.stackSize;
    }

    // Helpers used by tests/drops ------------------------------------------------------------
    public long stored() {
        return itemStore().stored();
    }

    public long countOf(ItemKey key) {
        return itemStore().countOf(key);
    }
}
