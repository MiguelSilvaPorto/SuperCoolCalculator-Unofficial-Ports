package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;

import io.github.miguelsilvaporto.sccport.order.OrderWorker;

/**
 * Prepares the compressed bytes of changed vault files on background threads. When a chunk or an item needs a file,
 * the prepared bodies are flushed to their versioned files in parallel; the server thread waits before it names one.
 */
final class VaultContentPreparer {

    /** One version being prepared and then flushed. */
    static final class Prepared {

        final File directory;
        final String id;
        final long fileVersion;
        final String place;
        final long storeVersion;
        final VaultStoreSnapshot contents;
        final long generation;
        byte[] body;
        boolean bodyDone;
        boolean bodyOk;
        boolean flushStarted;
        boolean flushDone;
        boolean success;
        boolean canceled;

        Prepared(File directory, String id, long fileVersion, String place, long storeVersion,
            VaultStoreSnapshot contents) {
            this.directory = directory;
            this.id = id;
            this.fileVersion = fileVersion;
            this.place = place;
            this.storeVersion = storeVersion;
            this.contents = contents;
            this.generation = VaultContentPreparer.generation;
        }
    }

    private static final int THREADS = Math.max(
        2,
        Math.min(
            12,
            Runtime.getRuntime()
                .availableProcessors()));
    private static final Object LOCK = new Object();
    private static final Set<Prepared> PENDING = new LinkedHashSet<Prepared>();
    private static final ExecutorService PACK_POOL = Executors.newFixedThreadPool(THREADS, factory("vault-pack"));
    private static final ExecutorService FLUSH_POOL = Executors.newFixedThreadPool(THREADS, factory("vault-flush"));
    private static volatile long generation;
    private static int active;
    private static boolean flushMode;

    static {
        ((ThreadPoolExecutor) PACK_POOL).prestartAllCoreThreads();
        ((ThreadPoolExecutor) FLUSH_POOL).prestartAllCoreThreads();
    }

    private VaultContentPreparer() {}

    private static ThreadFactory factory(final String suffix) {
        return new ThreadFactory() {

            @Override
            public Thread newThread(Runnable task) {
                Thread thread = new Thread(task, OrderWorker.SERVER_SIDE + "-" + suffix);
                thread.setDaemon(true);
                return thread;
            }
        };
    }

    static boolean isCurrent(long atGeneration) {
        return generation == atGeneration;
    }

    static void schedule(final Prepared prep) {
        synchronized (LOCK) {
            PENDING.add(prep);
        }
        submit(PACK_POOL, prep.generation, new Runnable() {

            @Override
            public void run() {
                pack(prep);
            }
        });
    }

    /** The server is about to name a version: flush every prepared body that is ready (and those that become ready). */
    static void requestFlush() {
        synchronized (LOCK) {
            flushMode = true;
            for (Prepared prep : new ArrayList<Prepared>(PENDING)) {
                submitFlushLocked(prep);
            }
            maybeEndFlushModeLocked();
        }
    }

    /** Waits for this version to be safely on disk; an interrupted caller retries synchronously. */
    static boolean finish(Prepared prep) {
        requestFlush();
        synchronized (prep) {
            while (!prep.flushDone && !prep.canceled) {
                try {
                    prep.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                    return false;
                }
            }
            return prep.success && !prep.canceled;
        }
    }

    static void cancel(Prepared prep) {
        if (prep == null) {
            return;
        }
        synchronized (LOCK) {
            PENDING.remove(prep);
            synchronized (prep) {
                prep.canceled = true;
                if (!prep.flushDone) {
                    prep.flushDone = true;
                    prep.success = false;
                }
                prep.notifyAll();
            }
            maybeEndFlushModeLocked();
        }
    }

    /** A crash or a stopped server: no thread started before this may still write into the world folder. */
    static void forget() {
        synchronized (LOCK) {
            generation++;
            flushMode = false;
            for (Prepared prep : new ArrayList<Prepared>(PENDING)) {
                synchronized (prep) {
                    prep.canceled = true;
                    if (!prep.flushDone) {
                        prep.flushDone = true;
                        prep.success = false;
                    }
                    prep.notifyAll();
                }
            }
            PENDING.clear();
            while (active > 0) {
                try {
                    LOCK.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                    return;
                }
            }
        }
    }

    private static void submit(ExecutorService pool, final long atGeneration, final Runnable work) {
        pool.execute(new Runnable() {

            @Override
            public void run() {
                boolean counted = false;
                synchronized (LOCK) {
                    if (generation == atGeneration) {
                        active++;
                        counted = true;
                    }
                }
                try {
                    work.run();
                } finally {
                    if (counted) {
                        synchronized (LOCK) {
                            active--;
                            LOCK.notifyAll();
                        }
                    }
                }
            }
        });
    }

    private static void pack(Prepared prep) {
        byte[] packed = null;
        boolean valid;
        synchronized (prep) {
            valid = !prep.canceled && generation == prep.generation;
        }
        if (valid) {
            try {
                packed = VaultContentFiles.pack(prep.contents);
            } catch (Throwable error) {
                VaultContentWriter.failed(prep.id, error);
            }
        }
        boolean failed;
        boolean current = generation == prep.generation;
        synchronized (LOCK) {
            synchronized (prep) {
                prep.body = packed;
                prep.bodyDone = true;
                prep.bodyOk = packed != null && current && !prep.canceled;
                failed = !prep.bodyOk;
                if (failed && !prep.flushDone) {
                    prep.flushDone = true;
                    prep.success = false;
                }
                prep.notifyAll();
            }
            if (failed) {
                PENDING.remove(prep);
                maybeEndFlushModeLocked();
            } else if (flushMode) {
                submitFlushLocked(prep);
            }
        }
    }

    /** Called with LOCK held. */
    private static void submitFlushLocked(final Prepared prep) {
        boolean ready;
        synchronized (prep) {
            if (prep.flushStarted || prep.flushDone || prep.canceled || !prep.bodyDone || !prep.bodyOk) {
                return;
            }
            prep.flushStarted = true;
            ready = true;
        }
        if (!ready) {
            return;
        }
        submit(FLUSH_POOL, prep.generation, new Runnable() {

            @Override
            public void run() {
                flush(prep);
            }
        });
    }

    private static void flush(Prepared prep) {
        boolean current;
        byte[] packed;
        String id;
        long version;
        String place;
        File directory;
        synchronized (prep) {
            current = !prep.canceled && generation == prep.generation;
            packed = prep.body;
        }
        boolean written = false;
        if (current && packed != null) {
            id = prep.id;
            version = prep.fileVersion;
            place = prep.place;
            directory = prep.directory;
            written = VaultContentFiles.writePrepared(directory, id, version, place, packed);
        }
        synchronized (LOCK) {
            synchronized (prep) {
                prep.success = written && generation == prep.generation && !prep.canceled;
                prep.flushDone = true;
                prep.notifyAll();
            }
            PENDING.remove(prep);
            maybeEndFlushModeLocked();
        }
    }

    /** Called with LOCK held. */
    private static void maybeEndFlushModeLocked() {
        if (flushMode && PENDING.isEmpty()) {
            flushMode = false;
        }
    }
}
