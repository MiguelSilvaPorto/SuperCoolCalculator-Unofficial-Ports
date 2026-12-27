package io.github.miguelsilvaporto.sccport.craft;

/** Tool usage summary of a plan, kept apart from material items. */
public final class ToolSummary {

    private final ToolKind kind;
    private final long usesNeeded;
    private final long toolsTaken;
    private final long toolsCrafted;
    private final long toolsBroken;
    private final long toolsReturned;

    ToolSummary(ToolKind kind, long usesNeeded, long toolsTaken, long toolsCrafted, long toolsBroken,
        long toolsReturned) {
        this.kind = kind;
        this.usesNeeded = usesNeeded;
        this.toolsTaken = toolsTaken;
        this.toolsCrafted = toolsCrafted;
        this.toolsBroken = toolsBroken;
        this.toolsReturned = toolsReturned;
    }

    public ToolKind getKind() {
        return kind;
    }

    public long getUsesNeeded() {
        return usesNeeded;
    }

    public long getToolsTaken() {
        return toolsTaken;
    }

    public long getToolsCrafted() {
        return toolsCrafted;
    }

    public long getToolsBroken() {
        return toolsBroken;
    }

    /** Number of worn tools returned to the storage after the plan. */
    public long getToolsReturned() {
        return toolsReturned;
    }

    @Override
    public String toString() {
        return "ToolSummary{" + kind
            + ", uses="
            + usesNeeded
            + ", taken="
            + toolsTaken
            + ", crafted="
            + toolsCrafted
            + ", broken="
            + toolsBroken
            + ", returned="
            + toolsReturned
            + "}";
    }
}
