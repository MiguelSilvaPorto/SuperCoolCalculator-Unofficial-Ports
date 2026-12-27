package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** One block seen by the Stellar Distributor engine: its keys, energy handle and facts. */
public final class DistributorEndpoint {

    public final String blockKey;
    public final String typeKey;
    public final String modKey;
    /** Key used for player/pack classification rules; usually the block type, not one position. */
    public final String ruleBlockKey;
    public final EnergyEndpoint endpoint;
    public final EnergyInfo info;
    public final int loss;
    /** True for the synthetic endpoint that stands for the SCC network's own power. */
    public final boolean networkSource;
    public boolean linked;

    public DistributorEndpoint(String blockKey, String typeKey, EnergyEndpoint endpoint, EnergyInfo info,
        boolean linked) {
        this(blockKey, typeKey, modFromBlockId(info == null ? null : info.blockId), endpoint, info, linked, 0, false);
    }

    public DistributorEndpoint(String blockKey, String typeKey, EnergyEndpoint endpoint, EnergyInfo info,
        boolean linked, int loss) {
        this(
            blockKey,
            typeKey,
            modFromBlockId(info == null ? null : info.blockId),
            endpoint,
            info,
            linked,
            loss,
            false);
    }

    public DistributorEndpoint(String blockKey, String typeKey, String modKey, EnergyEndpoint endpoint, EnergyInfo info,
        boolean linked) {
        this(blockKey, typeKey, modKey, endpoint, info, linked, 0, false);
    }

    public DistributorEndpoint(String blockKey, String typeKey, String modKey, EnergyEndpoint endpoint, EnergyInfo info,
        boolean linked, int loss, boolean networkSource) {
        this(blockKey, typeKey, modKey, null, endpoint, info, linked, loss, networkSource);
    }

    public DistributorEndpoint(String blockKey, String typeKey, String modKey, String ruleBlockKey,
        EnergyEndpoint endpoint, EnergyInfo info, boolean linked, int loss, boolean networkSource) {
        if (endpoint == null) {
            throw new IllegalArgumentException("endpoint");
        }
        this.endpoint = endpoint;
        this.info = info == null ? new EnergyInfo(
            "",
            "",
            endpoint.getClass()
                .getName(),
            true,
            true,
            false,
            false,
            false,
            null) : info;
        this.blockKey = blockKey == null || blockKey.isEmpty() ? "block:" + endpoint.id() : blockKey;
        String type = typeKey;
        if (type == null || type.isEmpty()) {
            type = this.info.typeId != null && !this.info.typeId.isEmpty() ? this.info.typeId
                : "type:" + this.info.className;
        }
        this.typeKey = type;
        this.ruleBlockKey = ruleBlockKey == null || ruleBlockKey.isEmpty() ? this.blockKey : ruleBlockKey;
        String mod = modKey;
        if (mod == null || mod.isEmpty()) {
            mod = modFromBlockId(this.info.blockId);
        }
        this.modKey = mod == null ? "" : mod;
        this.loss = Math.max(0, Math.min(90, loss));
        this.networkSource = networkSource;
        this.linked = linked;
    }

    private static String modFromBlockId(String blockId) {
        if (blockId == null) {
            return "";
        }
        int split = blockId.indexOf(':');
        return split > 0 ? blockId.substring(0, split) : "";
    }
}
