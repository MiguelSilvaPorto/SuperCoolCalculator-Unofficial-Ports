/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Values of the scc: item model properties as the original 1.7.3 model overrides expect them
 * (MIT, XxRonaldxX), GearClient, GearLook, CosmosClient and SccClientSetup.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

import java.util.Map;

/** Mutable property bag reused while selecting a model (no allocation per frame). */
public final class ModelPropertyValues {

    public float tier;
    public float designed;
    public float spin;
    public float ignite;
    public float pulling;
    public float pull;
    public float open;

    public float get(String name) {
        if ("scc:tier".equals(name)) {
            return tier;
        }
        if ("scc:designed".equals(name)) {
            return designed;
        }
        if ("scc:spin".equals(name)) {
            return spin;
        }
        if ("scc:ignite".equals(name)) {
            return ignite;
        }
        if ("scc:pulling".equals(name)) {
            return pulling;
        }
        if ("scc:pull".equals(name)) {
            return pull;
        }
        if ("scc:open".equals(name)) {
            return open;
        }
        return 0.0F;
    }

    public boolean matches(Map<String, Float> predicates) {
        for (Map.Entry<String, Float> entry : predicates.entrySet()) {
            Float threshold = entry.getValue();
            if (threshold == null || get(entry.getKey()) < threshold.floatValue()) {
                return false;
            }
        }
        return true;
    }
}
