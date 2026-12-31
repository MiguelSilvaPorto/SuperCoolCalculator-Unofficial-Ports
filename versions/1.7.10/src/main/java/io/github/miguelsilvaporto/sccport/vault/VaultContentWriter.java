package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;

/**
 * Versions that are referred to already but not on the disk yet: those of vaults just broken, written on a thread of
 * their own, and those that could not be written, tried again until it works. Until then their contents are here, and
 * whoever asks for such a version gets it from here. Before a chunk or a player is saved the running ones are waited
 * for, see {@link VaultContentEvents}.
 */
final class VaultContentWriter {

    private static final long AGAIN_MILLIS = 5_000L;
    private static final long AGAIN_MOST_MILLIS = 300_000L;
    private static final long TELL_MILLIS = 600_000L;

    private static final class Job {

        final File directory;
        final String id;
        final long version;
        final String owner;
        final VaultStoreSnapshot contents;
        boolean failed;

        Job(File directory, String id, long version, String owner, VaultStoreSnapshot contents) {
            this.directory = directory;
            this.id = id;
            this.version = version;
            this.owner = owner;
            this.contents = contents;
        }
    }

    private static final Map<String, Job> JOBS = new LinkedHashMap<String, Job>();
    private static Thread thread;
    private static volatile boolean waiting;
    private static volatile boolean tell;
    private static long nextTry;
    /** Grows while nothing can be written, so that a full disk does not fill the log as well. */
    private static long pause = AGAIN_MILLIS;
    private static long nextTell;
    private static long failures;

    private VaultContentWriter() {}

    private static String name(File directory, String id, long version) {
        return VaultContentFiles.file(directory, id, version)
            .getAbsolutePath();
    }

    /** Writes on the other thread; {@code failed} ones wait a moment first. */
    static void submit(File directory, String id, long version, String owner, VaultStoreSnapshot contents,
        boolean failed) {
        synchronized (JOBS) {
            Job job = new Job(directory, id, version, owner, contents);
            job.failed = failed;
            JOBS.put(name(directory, id, version), job);
            waiting = true;
            if (failed) {
                nextTry = System.currentTimeMillis() + pause;
            } else {
                start();
            }
        }
    }

    private static void start() {
        if (thread != null) {
            return;
        }
        thread = new Thread(new Runnable() {

            @Override
            public void run() {
                work();
            }
        }, OrderWorker.SERVER_SIDE);
        thread.setDaemon(true);
        thread.start();
    }

    private static void work() {
        while (true) {
            Job next = null;
            synchronized (JOBS) {
                for (Job job : JOBS.values()) {
                    if (!job.failed) {
                        next = job;
                        break;
                    }
                }
                if (next == null) {
                    thread = null;
                    JOBS.notifyAll();
                    return;
                }
            }
            boolean done = false;
            try {
                done = VaultContentFiles.write(next.directory, next.id, next.version, next.owner, next.contents);
            } catch (Throwable error) {
                failed(next.id, error);
                SccLog.fault(
                    SccLog.Part.VAULT,
                    "VaultContentWriter.work",
                    "Vault file " + next.id + " version " + next.version + " could not be written; will retry",
                    error);
            }
            synchronized (JOBS) {
                if (done) {
                    JOBS.remove(name(next.directory, next.id, next.version), next);
                    waiting = !JOBS.isEmpty();
                    pause = AGAIN_MILLIS;
                } else {
                    next.failed = true;
                    pause = Math.min(AGAIN_MOST_MILLIS, pause * 2L);
                    nextTry = System.currentTimeMillis() + pause;
                }
                JOBS.notifyAll();
            }
        }
    }

    /** The contents of a version that is not on the disk yet, or null. */
    static VaultStoreSnapshot contents(File directory, String id, long version) {
        if (!waiting) {
            return null;
        }
        synchronized (JOBS) {
            Job job = JOBS.get(name(directory, id, version));
            return job == null ? null : job.contents;
        }
    }

    static String owner(File directory, String id, long version) {
        synchronized (JOBS) {
            Job job = JOBS.get(name(directory, id, version));
            return job == null ? null : job.owner;
        }
    }

    /** True when this version could not be written so far. */
    static boolean stuck(File directory, String id, long version) {
        if (!waiting) {
            return false;
        }
        synchronized (JOBS) {
            Job job = JOBS.get(name(directory, id, version));
            return job != null && job.failed;
        }
    }

    static int size() {
        synchronized (JOBS) {
            return JOBS.size();
        }
    }

    static long failures() {
        return failures;
    }

    /**
     * Waits for the versions that are just being written; nothing to do in nearly all calls. There is no time limit:
     * going on would save a chunk or a player that names a file which is not there. The thread always comes to an end,
     * since every version is tried only a few times.
     */
    static void await() {
        if (!waiting) {
            return;
        }
        synchronized (JOBS) {
            while (thread != null) {
                try {
                    JOBS.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                    return;
                }
            }
        }
        // A failed or parked job has no worker left: the saving thread takes every remaining job over itself.
        Set<Job> tried = Collections.newSetFromMap(new IdentityHashMap<Job, Boolean>());
        while (true) {
            Job next = null;
            synchronized (JOBS) {
                if (JOBS.isEmpty()) {
                    waiting = false;
                    return;
                }
                for (Job job : JOBS.values()) {
                    if (!tried.contains(job)) {
                        next = job;
                        break;
                    }
                }
                if (next == null) {
                    waiting = true;
                    nextTry = System.currentTimeMillis() + pause;
                    JOBS.notifyAll();
                    return;
                }
            }
            boolean done = false;
            try {
                done = VaultContentFiles.write(next.directory, next.id, next.version, next.owner, next.contents);
            } catch (Throwable error) {
                failed(next.id, error);
                SccLog.fault(
                    SccLog.Part.VAULT,
                    "VaultContentWriter.work",
                    "Vault file " + next.id + " version " + next.version + " could not be written; will retry",
                    error);
            }
            tried.add(next);
            synchronized (JOBS) {
                if (done) {
                    JOBS.remove(name(next.directory, next.id, next.version), next);
                    waiting = !JOBS.isEmpty();
                    pause = AGAIN_MILLIS;
                } else {
                    next.failed = true;
                    pause = Math.min(AGAIN_MOST_MILLIS, pause * 2L);
                    nextTry = System.currentTimeMillis() + pause;
                }
                JOBS.notifyAll();
            }
        }
    }

    /** Called on the server tick. */
    static void tick() {
        if (tell) {
            tell = false;
            long now = System.currentTimeMillis();
            if (now >= nextTell) {
                nextTell = now + TELL_MILLIS;
                tellOperators("scc.vault.notwritten");
            }
        }
        if (waiting && System.currentTimeMillis() >= nextTry) {
            again();
        }
    }

    static void again() {
        synchronized (JOBS) {
            nextTry = System.currentTimeMillis() + pause;
            boolean any = false;
            for (Job job : JOBS.values()) {
                any |= job.failed;
                job.failed = false;
            }
            if (any) {
                start();
            }
        }
    }

    /** The server has stopped and saved: the last chance for everything still waiting. */
    static void finish() {
        await();
        if (waiting) {
            again();
            await();
        }
        List<Job> lost = new ArrayList<Job>();
        synchronized (JOBS) {
            lost.addAll(JOBS.values());
            JOBS.clear();
            waiting = false;
        }
        VaultContentPreparer.forget();
        for (Job job : lost) {
            SccPort.LOG.error(
                "The contents of vault {} ({} items at {}) could not be written before the server stopped",
                job.id,
                job.contents.stored(),
                job.owner);
            SccLog.fault(
                SccLog.Part.VAULT,
                "VaultContentWriter.finish",
                "The contents of vault " + job.id
                    + " ("
                    + job.contents.stored()
                    + " items) could not be written before the server stopped",
                null);
        }
    }

    /** Forgets everything not written, as a crash does. */
    static void forget() {
        synchronized (JOBS) {
            JOBS.clear();
            waiting = false;
        }
        await0();
        VaultContentPreparer.forget();
    }

    private static void await0() {
        synchronized (JOBS) {
            while (thread != null) {
                try {
                    JOBS.wait(1000L);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }
    }

    static void failed(String id, Throwable error) {
        failures++;
        tell = true;
        SccPort.LOG.warn("Could not write the contents of vault {}: {}", id, String.valueOf(error));
        SccLog.warning(
            SccLog.Part.VAULT,
            "VaultContentWriter.failed",
            "Could not write the contents of vault " + id,
            error);
    }

    static void tellOperators(String key, Object... args) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        for (Object each : server.getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP) each;
            if (player.canCommandSenderUseCommand(2, "scc")) {
                ChatComponentTranslation text = new ChatComponentTranslation(
                    key,
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(args));
                text.getChatStyle()
                    .setColor(EnumChatFormatting.RED);
                player.addChatMessage(text);
            }
        }
    }
}
