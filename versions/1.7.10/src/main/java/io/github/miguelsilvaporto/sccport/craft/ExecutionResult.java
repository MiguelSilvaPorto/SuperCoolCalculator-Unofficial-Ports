package io.github.miguelsilvaporto.sccport.craft;

import java.util.Collections;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Result of {@link CraftExecutor#execute}. */
public final class ExecutionResult {

    private final boolean success;
    private final String reason;
    private final Map<ItemKey, Long> homeless;

    private ExecutionResult(boolean success, String reason, Map<ItemKey, Long> homeless) {
        this.success = success;
        this.reason = reason;
        this.homeless = homeless;
    }

    static ExecutionResult success() {
        return new ExecutionResult(true, null, Collections.<ItemKey, Long>emptyMap());
    }

    static ExecutionResult failure(String reason) {
        return failure(reason, Collections.<ItemKey, Long>emptyMap());
    }

    static ExecutionResult failure(String reason, Map<ItemKey, Long> homeless) {
        return new ExecutionResult(false, reason, homeless);
    }

    /** Items that were taken and that the storage did not take back. The caller must give them to somebody. */
    public Map<ItemKey, Long> getHomeless() {
        return homeless;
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
