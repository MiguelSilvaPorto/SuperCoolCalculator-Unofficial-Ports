package io.github.miguelsilvaporto.sccport.craft;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One concrete tool type used by a plan: its stock uses, makes and material cost. */
public final class ToolDetail {

    private final ItemKey tool;
    private final String material;
    private final long usesNeeded;
    private final long toolsTaken;
    private final long toolsCrafted;
    private final long toolsBroken;
    private final long toolsReturned;
    private final Map<ItemKey, Long> cost;

    ToolDetail(ItemKey tool, String material, long usesNeeded, long toolsTaken, long toolsCrafted, long toolsBroken,
        long toolsReturned, Map<ItemKey, Long> cost) {
        this.tool = tool;
        this.material = material;
        this.usesNeeded = usesNeeded;
        this.toolsTaken = toolsTaken;
        this.toolsCrafted = toolsCrafted;
        this.toolsBroken = toolsBroken;
        this.toolsReturned = toolsReturned;
        this.cost = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(cost));
    }

    /** The tool stack without its wear, including material NBT when the tool carries it. */
    public ItemKey getTool() {
        return tool;
    }

    /** Material named by the tool's own data, or null when the tool does not name one. */
    public String getMaterial() {
        return material;
    }

    public long getUsesNeeded() {
        return usesNeeded;
    }

    /** Tools of this kind taken from storage only to be used. */
    public long getToolsTaken() {
        return toolsTaken;
    }

    /** Tools of this kind made by the plan. */
    public long getToolsCrafted() {
        return toolsCrafted;
    }

    public long getToolsBroken() {
        return toolsBroken;
    }

    public long getToolsReturned() {
        return toolsReturned;
    }

    /** Material items consumed to make the crafted copies of this tool. */
    public Map<ItemKey, Long> getCost() {
        return cost;
    }
}
