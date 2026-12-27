package io.github.miguelsilvaporto.sccport.craft;

/** Result of {@link CraftExecutor#execute}. */
public final class ExecutionResult {

    private final boolean success;
    private final String reason;

    private ExecutionResult(boolean success, String reason) {
        this.success = success;
        this.reason = reason;
    }

    static ExecutionResult success() {
        return new ExecutionResult(true, null);
    }

    static ExecutionResult failure(String reason) {
        return new ExecutionResult(false, reason);
    }

    public boolean isSuccess() {
        return success;
    }

    /** Returns the failure reason, or null on success. */
    public String getReason() {
        return reason;
    }

    @Override
    public String toString() {
        return success ? "ExecutionResult{success}" : "ExecutionResult{failure: " + reason + "}";
    }
}
