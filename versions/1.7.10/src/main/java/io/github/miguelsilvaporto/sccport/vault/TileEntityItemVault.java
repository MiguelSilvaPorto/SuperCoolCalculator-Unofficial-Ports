package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;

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

    private static final String[] REFERENCE_KEYS = { "storeId", "storeVersion", "storeDamaged" };

    private VaultItemStore store;
    private String contentId;
    private boolean damagedReference;
    private long savedVersion = -1L;
    /** What the chunk said about the file while there was no world to look for it; written back unchanged. */
    private NBTTagCompound waiting;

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
        if (waiting != null && VaultContentFiles.directory(worldObj) != null) {
            NBTTagCompound reference = waiting;
            waiting = null;
            readStoreFromTag(reference);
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
        return damaged() || damagedReference;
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
        itemStore().load(source);
        syncTier();
    }

    @Override
    protected void writeStoreToTag(NBTTagCompound tag) {
        VaultItemStore current = itemStore();
        if (waiting != null) {
            for (String key : REFERENCE_KEYS) {
                if (waiting.hasKey(key)) {
                    tag.setTag(
                        key,
                        waiting.getTag(key)
                            .copy());
                }
            }
            return;
        }
        if (current.isDamaged() || damagedReference) {
            if (contentId != null) {
                tag.setString("storeId", contentId);
            }
            tag.setBoolean("storeDamaged", true);
            return;
        }
        File directory = VaultContentFiles.directory(worldObj);
        if (contentId != null) {
            if (current.contentVersion() != savedVersion && directory != null) {
                NBTTagCompound storeTag = new NBTTagCompound();
                current.save(storeTag);
                long version = current.contentVersion();
                if (VaultContentFiles.write(directory, contentId, storeTag, version)) {
                    savedVersion = version;
                } else {
                    SccPort.LOG.warn("Could not save external vault file {}", contentId);
                }
            }
            tag.setString("storeId", contentId);
            tag.setLong("storeVersion", savedVersion);
            return;
        }
        NBTTagCompound storeTag = new NBTTagCompound();
        current.save(storeTag);
        if (directory != null && VaultContentFiles.shouldExternalize(current, storeTag)) {
            String id = VaultContentClaims.claim(worldObj, contentId, this, directory);
            long version = current.contentVersion();
            if (VaultContentFiles.write(directory, id, storeTag, version)) {
                contentId = id;
                savedVersion = version;
                tag.setString("storeId", contentId);
                tag.setLong("storeVersion", savedVersion);
                return;
            }
        }
        tag.setTag("store", storeTag);
    }

    @Override
    protected void readStoreFromTag(NBTTagCompound tag) {
        VaultItemStore current = openStore();
        waiting = null;
        damagedReference = false;
        String id = tag != null && tag.hasKey("storeId", 8) ? tag.getString("storeId") : null;
        if (id != null && !id.isEmpty()) {
            if (VaultContentFiles.directory(worldObj) == null) {
                waiting = (NBTTagCompound) tag.copy();
                contentId = null;
                savedVersion = -1L;
                // nobody may put anything into a store whose contents are not known yet
                current.markDamaged();
                return;
            }
            contentId = id;
            File directory = VaultContentFiles.directory(worldObj);
            if (directory != null) {
                contentId = VaultContentClaims.claim(worldObj, id, this, directory);
                long expectedVersion = tag.hasKey("storeVersion", 4) ? tag.getLong("storeVersion") : -1L;
                VaultContentFiles.Loaded loaded = VaultContentFiles.load(directory, contentId, expectedVersion);
                if (loaded.store != null) {
                    current.load(loaded.store, loaded.version);
                    savedVersion = current.contentVersion();
                    if (loaded.recovered) {
                        SccPort.LOG.warn("Recovered vault {} from its last good backup file", contentId);
                    }
                } else {
                    markDamagedReference(current);
                    SccPort.LOG.warn("Vault file {} is damaged; the vault refuses work", contentId);
                }
            } else {
                markDamagedReference(current);
            }
            return;
        }
        contentId = null;
        savedVersion = -1L;
        if (tag != null && tag.getBoolean("storeDamaged")) {
            markDamagedReference(current);
            return;
        }
        if (tag != null && tag.hasKey("store", 10)) {
            NBTTagCompound storeTag = tag.getCompoundTag("store");
            current.load(storeTag);
            File directory = VaultContentFiles.directory(worldObj);
            if (directory != null && VaultContentFiles.shouldExternalize(current, storeTag)) {
                String fresh = VaultContentClaims.claim(worldObj, null, this, directory);
                NBTTagCompound saved = new NBTTagCompound();
                current.save(saved);
                long version = current.contentVersion();
                if (VaultContentFiles.write(directory, fresh, saved, version)) {
                    contentId = fresh;
                    savedVersion = version;
                }
            }
        }
    }

    private void markDamagedReference(VaultItemStore current) {
        damagedReference = true;
        current.markDamaged();
    }

    @Override
    protected void releaseStoreClaim() {
        if (contentId != null) {
            VaultContentClaims.release(worldObj, contentId, this);
        }
    }

    /** Writes the latest in-memory content to the external file before the block is dropped. */
    boolean flushForDrop() {
        VaultItemStore current = itemStore();
        if (current.isDamaged() || damagedReference || contentId == null) {
            return contentId != null;
        }
        if (current.contentVersion() == savedVersion) {
            return true;
        }
        File directory = VaultContentFiles.directory(worldObj);
        if (directory == null) {
            return false;
        }
        NBTTagCompound storeTag = new NBTTagCompound();
        current.save(storeTag);
        long version = current.contentVersion();
        if (VaultContentFiles.write(directory, contentId, storeTag, version)) {
            savedVersion = version;
            return true;
        }
        return false;
    }

    boolean hasExternalReference() {
        return contentId != null;
    }

    String contentId() {
        return contentId;
    }

    /** Applies a dropped item that carries a file reference instead of an inline store. */
    boolean applyStoreReference(NBTTagCompound blockTag) {
        VaultItemStore current = openStore();
        waiting = null;
        damagedReference = false;
        String id = blockTag != null && blockTag.hasKey("storeId", 8) ? blockTag.getString("storeId") : null;
        if (id == null || id.isEmpty()) {
            markDamagedReference(current);
            return true;
        }
        contentId = id;
        File directory = VaultContentFiles.directory(worldObj);
        if (directory != null) {
            contentId = VaultContentClaims.claim(worldObj, id, this, directory);
            long expectedVersion = blockTag.hasKey("storeVersion", 4) ? blockTag.getLong("storeVersion") : -1L;
            VaultContentFiles.Loaded loaded = VaultContentFiles.load(directory, contentId, expectedVersion);
            if (loaded.store != null) {
                current.load(loaded.store, loaded.version);
                savedVersion = current.contentVersion();
            } else {
                markDamagedReference(current);
                SccPort.LOG.warn("Vault file {} is damaged; the vault refuses work", contentId);
            }
        } else {
            markDamagedReference(current);
        }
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
        itemStore().setInventorySlotContents(slot, stack);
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
        return itemStore().isItemValidForSlot(slot, stack);
    }

    // Helpers used by tests/drops ------------------------------------------------------------
    public long stored() {
        return itemStore().stored();
    }

    public long countOf(ItemKey key) {
        return itemStore().countOf(key);
    }
}
