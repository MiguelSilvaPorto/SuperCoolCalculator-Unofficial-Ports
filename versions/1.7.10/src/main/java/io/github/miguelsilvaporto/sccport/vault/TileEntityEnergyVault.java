package io.github.miguelsilvaporto.sccport.vault;

import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/**
 * Energy Storage block entity for all six tiers. Public RF receiver/provider methods follow
 * CoFH's 1.7.10 signatures with 1 RF = 1 FE; when the CoFH API is present at runtime the
 * generated {@link RfEnergyBridge} subclass also implements its interfaces. Direct RF in/out is
 * always allowed like the original {@code SccEnergyStore} capability; the network flow setting
 * only gates the controller battery endpoint / drain.
 */
public class TileEntityEnergyVault extends TileEntityVaultStorage {

    private VaultEnergyStore store;

    public TileEntityEnergyVault() {}

    public TileEntityEnergyVault(StorageTier tier) {
        super(tier);
    }

    @Override
    public VaultKind kind() {
        return VaultKind.ENERGY;
    }

    public VaultEnergyStore energyStore() {
        if (store == null) {
            store = new VaultEnergyStore(tier().energy(), new Runnable() {

                @Override
                public void run() {
                    onStoreChanged();
                }
            });
        }
        syncTier();
        retryWaiting();
        return store;
    }

    private void syncTier() {
        if (store != null) {
            long wanted = tier().energy();
            if (store.capacityExact() != (wanted < 0L ? Long.MAX_VALUE : wanted)) {
                store.setCapacity(wanted);
            }
        }
    }

    @Override
    public void validate() {
        super.validate();
        energyStore();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        energyStore();
    }

    @Override
    protected void recomputeFill() {
        long total = tier().total(StorageTier.Kind.ENERGY);
        fillTotal = total < 0L ? 0L : total;
        // the store is only made when it is first used; until then the size of the tier is known already
        if (waiting != null) {
            fillUsed = waitingFillUsed();
        } else if (store != null) {
            fillUsed = store.storedExact();
        }
    }

    @Override
    public boolean emptyStore() {
        if (pendingReference() || store != null && store.isDamaged()) {
            return false;
        }
        return store == null || store.storedExact() <= 0L;
    }

    @Override
    protected void saveStoreTo(NBTTagCompound target) {
        energyStore().save(target);
    }

    @Override
    protected void applyStoreTag(NBTTagCompound source) {
        energyStore().load(source);
        syncTier();
    }

    @Override
    protected VaultStoreSnapshot snapshot() {
        return energyStore().snapshot();
    }

    @Override
    protected long storeContentVersion() {
        return energyStore().contentVersion();
    }

    @Override
    protected int storeKinds() {
        return energyStore().kinds();
    }

    @Override
    protected long storedAmount() {
        return energyStore().storedExact();
    }

    @Override
    protected List<NBTTagCompound> splitStore(int maxCompressedBytes) {
        NBTTagCompound store = new NBTTagCompound();
        energyStore().save(store);
        java.util.List<NBTTagCompound> parts = new java.util.ArrayList<NBTTagCompound>(1);
        parts.add(store);
        return parts;
    }

    @Override
    protected void markStoreDamaged() {
        energyStore().markDamaged();
    }

    @Override
    protected boolean storeIsDamaged() {
        return energyStore().isDamaged();
    }

    // ---------------------------------------------------------------------------------------
    // RF / FE, 1:1. Exact CoFH 1.7.10 method shapes both non-directional and directional.
    // ---------------------------------------------------------------------------------------

    public long storedExact() {
        return energyStore().storedExact();
    }

    public long capacityExact() {
        return energyStore().capacityExact();
    }

    public long giveEnergy(long amount, boolean simulate) {
        return energyStore().give(amount, simulate);
    }

    public long takeEnergy(long amount, boolean simulate) {
        return energyStore().take(amount, simulate);
    }

    public int receiveEnergy(int maxReceive, boolean simulate) {
        return energyStore().receiveEnergy(maxReceive, simulate);
    }

    public int extractEnergy(int maxExtract, boolean simulate) {
        return energyStore().extractEnergy(maxExtract, simulate);
    }

    public int getEnergyStored() {
        return energyStore().getEnergyStored();
    }

    public int getMaxEnergyStored() {
        return energyStore().getMaxEnergyStored();
    }

    public boolean canConnectEnergy(ForgeDirection from) {
        return true;
    }

    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return receiveEnergy(maxReceive, simulate);
    }

    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        return extractEnergy(maxExtract, simulate);
    }

    public int getEnergyStored(ForgeDirection from) {
        return getEnergyStored();
    }

    public int getMaxEnergyStored(ForgeDirection from) {
        return getMaxEnergyStored();
    }

    public int getEnergyStored(int from) {
        return getEnergyStored();
    }

    public int getMaxEnergyStored(int from) {
        return getMaxEnergyStored();
    }
}
