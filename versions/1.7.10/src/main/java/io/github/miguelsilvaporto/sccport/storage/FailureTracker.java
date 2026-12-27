package io.github.miguelsilvaporto.sccport.storage;

/** Per-wrapper failure flag for the current storage operation. */
final class FailureTracker {

    private final String typeName;
    private Throwable pending;

    FailureTracker(String typeName) {
        this.typeName = typeName == null || typeName.length() == 0 ? "unknown" : typeName;
    }

    String typeName() {
        return typeName;
    }

    boolean hasFailure() {
        return pending != null;
    }

    void fail(Throwable error) {
        Throwable recorded = error == null ? new IllegalStateException("storage failed") : error;
        pending = recorded;
        StorageFailures.logOnce(typeName, recorded);
    }

    Throwable take() {
        Throwable result = pending;
        pending = null;
        return result;
    }

    void clear() {
        pending = null;
    }
}
