package io.github.miguelsilvaporto.sccport.vault;

import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/**
 * Fluid Storage block entity for all six tiers. Implements {@link IFluidHandler} directly, so
 * Forge pipes/tanks and the network's {@code NetworkFluids} reach it without a connector, and the
 * block is part of {@code NetworkFluids} through its own connector view.
 */
public class TileEntityFluidVault extends TileEntityVaultStorage implements IFluidHandler {

    private VaultFluidStore store;
    private FluidStackFactory stacks = FluidStackFactory.FORGE;

    public TileEntityFluidVault() {}

    public TileEntityFluidVault(StorageTier tier) {
        this(tier, FluidStackFactory.FORGE);
    }

    public TileEntityFluidVault(StorageTier tier, FluidStackFactory stacks) {
        super(tier);
        this.stacks = stacks == null ? FluidStackFactory.FORGE : stacks;
    }

    /** Keeps the saved tier to be read from NBT, with a caller-provided fluid stack factory. */
    TileEntityFluidVault(FluidStackFactory stacks) {
        super();
        this.stacks = stacks == null ? FluidStackFactory.FORGE : stacks;
    }

    @Override
    public VaultKind kind() {
        return VaultKind.FLUID;
    }

    public VaultFluidStore fluidStore() {
        if (store == null) {
            StorageTier tier = tier();
            store = new VaultFluidStore(tier.tanks(), tier.perTank(), new Runnable() {

                @Override
                public void run() {
                    onStoreChanged();
                }
            }, stacks);
        }
        syncTier();
        retryWaiting();
        return store;
    }

    private void syncTier() {
        if (store != null) {
            StorageTier tier = tier();
            if (store.tanks() != tier.tanks() || store.perTank() != tier.perTank()) {
                store.setLimits(tier.tanks(), tier.perTank());
            }
        }
    }

    @Override
    public void validate() {
        super.validate();
        fluidStore();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        fluidStore();
    }

    @Override
    protected void recomputeFill() {
        long total = tier().total(StorageTier.Kind.FLUID);
        fillTotal = total < 0L ? 0L : total;
        // the store is only made when it is first used; until then the size of the tier is known already
        if (waiting != null) {
            fillUsed = waitingFillUsed();
        } else if (store != null) {
            fillUsed = store.totalAmount();
        }
    }

    @Override
    public boolean emptyStore() {
        if (pendingReference() || store != null && store.isDamaged()) {
            return false;
        }
        return store == null || store.totalAmount() <= 0L && !store.hasUnreadable();
    }

    @Override
    protected void saveStoreTo(NBTTagCompound target) {
        fluidStore().save(target);
    }

    @Override
    protected void applyStoreTag(NBTTagCompound source) {
        fluidStore().load(source);
        syncTier();
    }

    @Override
    protected VaultStoreSnapshot snapshot() {
        return fluidStore().snapshot();
    }

    @Override
    protected long storeContentVersion() {
        return fluidStore().contentVersion();
    }

    @Override
    protected int storeKinds() {
        return fluidStore().kinds();
    }

    @Override
    protected long storedAmount() {
        return fluidStore().totalAmount();
    }

    @Override
    protected List<NBTTagCompound> splitStore(int maxCompressedBytes) {
        return fluidStore().splitStore(maxCompressedBytes);
    }

    @Override
    protected void markStoreDamaged() {
        fluidStore().markDamaged();
    }

    @Override
    protected boolean storeIsDamaged() {
        return fluidStore().isDamaged();
    }

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        return fluidStore().fill(from, resource, doFill);
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        return fluidStore().drain(from, resource, doDrain);
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        return fluidStore().drain(from, maxDrain, doDrain);
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return fluidStore().canFill(from, fluid);
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return fluidStore().canDrain(from, fluid);
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return fluidStore().getTankInfo(from);
    }

    public long totalAmount() {
        return fluidStore().totalAmount();
    }

    public int usedTanks() {
        return fluidStore().usedTanks();
    }
}
