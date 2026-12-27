/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One item model override predicate entry from the original 1.7.3 item models
 * (MIT, XxRonaldxX), x/assets/scc/models/item.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** An item model override: all predicates must be met (property value >= threshold). */
public final class ModelOverride {

    public final Map<String, Float> predicates;
    public final ModelNode target;

    public ModelOverride(Map<String, Float> predicates, ModelNode target) {
        Map<String, Float> copy = new LinkedHashMap<String, Float>();
        copy.putAll(predicates);
        this.predicates = Collections.unmodifiableMap(copy);
        this.target = target;
    }
}
