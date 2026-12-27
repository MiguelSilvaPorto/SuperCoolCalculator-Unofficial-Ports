package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** One block seen by the Stellar Distributor engine: its keys, energy handle and facts. */
public final class DistributorEndpoint {

    public final String blockKey;
    public final String typeKey;
    public final EnergyEndpoint endpoint;
    public final EnergyInfo info;
    public boolean linked;

    public DistributorEndpoint(String blockKey, String typeKey, EnergyEndpoint endpoint, EnergyInfo info,
        boolean linked) {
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
        this.linked = linked;
    }
}
