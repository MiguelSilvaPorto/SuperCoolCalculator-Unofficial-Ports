package io.github.miguelsilvaporto.sccport.vault;

/**
 * The three storage kinds built by this task. Names, colours and units follow Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code network/SccStorageBlock.Kind} and
 * {@code client/screen/StorageConnectorScreen.kindRgb()}.
 */
public enum VaultKind {

    ITEM("item_storage", 6277624, StorageTierKind.ITEM),
    FLUID("fluid_storage", 4164863, StorageTierKind.FLUID),
    ENERGY("energy_storage", 16734794, StorageTierKind.ENERGY);

    /**
     * Mirrors the three constants of {@code tier.StorageTier.Kind} that exist in this port. Kept
     * separate so the vault package does not switch through the chemical/source/soul kinds.
     */
    enum StorageTierKind {
        ITEM,
        FLUID,
        ENERGY
    }

    private final String family;
    private final int color;
    private final StorageTierKind tierKind;

    VaultKind(String family, int color, StorageTierKind tierKind) {
        this.family = family;
        this.color = color;
        this.tierKind = tierKind;
    }

    /** Original {@code SccStorageBlock.Kind.family()} value. */
    public String family() {
        return family;
    }

    /** RGB the original window uses for this kind's vessel and bar. */
    public int color() {
        return color;
    }

    public io.github.miguelsilvaporto.sccport.tier.StorageTier.Kind tierKind() {
        switch (tierKind) {
            case FLUID:
                return io.github.miguelsilvaporto.sccport.tier.StorageTier.Kind.FLUID;
            case ENERGY:
                return io.github.miguelsilvaporto.sccport.tier.StorageTier.Kind.ENERGY;
            default:
                return io.github.miguelsilvaporto.sccport.tier.StorageTier.Kind.ITEM;
        }
    }
}
