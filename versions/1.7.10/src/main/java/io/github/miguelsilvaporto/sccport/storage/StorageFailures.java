package io.github.miguelsilvaporto.sccport.storage;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;

/** Logs a failing foreign storage once per storage type instead of once per operation or tick. */
final class StorageFailures {

    private static final Logger LOG = LogManager.getLogger("scc_unofficial");
    private static final ConcurrentHashMap<String, Boolean> LOGGED_TYPES = new ConcurrentHashMap<String, Boolean>();
    private static final ConcurrentHashMap<String, AtomicInteger> LOG_LINE_COUNTS = new ConcurrentHashMap<String, AtomicInteger>();

    private StorageFailures() {}

    static String typeName(Object storage) {
        if (storage instanceof GuardedStorage) {
            String name = ((GuardedStorage) storage).getStorageTypeName();
            if (name != null && name.length() > 0) {
                return name;
            }
        }
        if (storage == null) {
            return "unknown";
        }
        return storage.getClass()
            .getName();
    }

    static void logOnce(String typeName, Throwable error) {
        String key = typeName == null || typeName.length() == 0 ? "unknown" : typeName;
        if (LOGGED_TYPES.putIfAbsent(key, Boolean.TRUE) == null) {
            AtomicInteger count = LOG_LINE_COUNTS.get(key);
            if (count == null) {
                AtomicInteger created = new AtomicInteger();
                AtomicInteger previous = LOG_LINE_COUNTS.putIfAbsent(key, created);
                count = previous == null ? created : previous;
            }
            count.incrementAndGet();
            String detail = error == null ? "unknown error"
                : error.getClass()
                    .getName() + (error.getMessage() == null ? "" : ": " + error.getMessage());
            LOG.warn("Left out storage {} for this operation: {}", key, detail);
            SccLog.warning(
                SccLog.Part.STORAGE,
                "StorageFailures.logOnce",
                "Left out foreign storage " + key + " for this operation",
                error);
        }
    }

    static int logCount(String typeName) {
        AtomicInteger count = LOG_LINE_COUNTS.get(typeName);
        return count == null ? 0 : count.get();
    }
}
