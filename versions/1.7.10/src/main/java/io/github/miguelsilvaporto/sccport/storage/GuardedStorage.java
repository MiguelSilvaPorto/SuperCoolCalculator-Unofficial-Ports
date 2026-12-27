package io.github.miguelsilvaporto.sccport.storage;

/**
 * Internal contract for storage wrappers that talk to another mod and can fail. Failures are
 * recorded per operation, so a broken storage is left out until the operation ends without
 * spamming the log.
 */
interface GuardedStorage {

    /** Starts a new storage operation: failure state from an earlier operation is discarded. */
    void beginOperation();

    /** Returns and clears the failure recorded in the current operation, or null. */
    Throwable takeFailure();

    /** Name of the foreign storage type used for the once-per-type log line. */
    String getStorageTypeName();
}
