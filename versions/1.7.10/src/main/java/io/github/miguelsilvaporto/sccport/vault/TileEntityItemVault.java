package io.github.miguelsilvaporto.sccport.vault;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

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
        retryWaiting();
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
            fillUsed = waitingFillUsed();
        } else if (store != null) {
            fillUsed = store.stored();
        }
    }

    @Override
    public boolean emptyStore() {
        if (pendingReference() || store != null && store.isDamaged()) {
            return false;
        }
        return store == null || store.stored() == 0L && !store.hasUnreadable();
    }

    @Override
    protected void saveStoreTo(NBTTagCompound target) {
        itemStore().save(target);
    }

    @Override
    protected void applyStoreTag(NBTTagCompound source) {
        openStore().load(source);
        syncTier();
    }

    @Override
    protected VaultStoreSnapshot snapshot() {
        return itemStore().snapshot();
    }

    @Override
    protected long storeContentVersion() {
        return itemStore().contentVersion();
    }

    @Override
    protected int storeKinds() {
        return itemStore().types();
    }

    @Override
    protected long storedAmount() {
        return itemStore().stored();
    }

    @Override
    protected List<NBTTagCompound> splitStore(int maxCompressedBytes) {
        return itemStore().splitStore(maxCompressedBytes);
    }

    @Override
    protected void markStoreDamaged() {
        itemStore().markDamaged();
    }

    @Override
    protected boolean storeIsDamaged() {
        return itemStore().isDamaged();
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
