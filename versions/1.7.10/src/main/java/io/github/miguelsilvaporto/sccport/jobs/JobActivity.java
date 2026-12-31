/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Short-lived order activities (requester, transfer and terminal planning) shown in the
 * common job list while their planner or execution runs on the server thread.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Observer-side list of planning/order activities that are not yet persistent jobs. */
public final class JobActivity {

    private static final Map<Object, List<Entry>> ACTIVE = new WeakHashMap<Object, List<Entry>>();

    private JobActivity() {}

    public static final class Entry {

        public final long id;
        public final String origin;
        public final ItemKey target;
        public final long amount;
        public final String owner;
        public final String networkKey;
        public final int anchorX;
        public final int anchorY;
        public final int anchorZ;
        public final long born;
        private final Object worldKey;
        private String state = "start";
        private String hint = "";
        private boolean cancelled;
        private boolean finished;
        private Runnable cancelHook;

        private Entry(World world, String origin, ItemKey target, long amount, String owner, String networkKey,
            int anchorX, int anchorY, int anchorZ) {
            this.id = JobIds.next();
            this.worldKey = world;
            this.origin = origin == null || origin.isEmpty() ? "order" : origin;
            this.target = target;
            this.amount = Math.max(0L, amount);
            this.owner = owner == null ? "" : owner;
            this.networkKey = networkKey == null ? "" : networkKey;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.born = world == null ? 0L : world.getTotalWorldTime();
        }

        public long id() {
            return id;
        }

        public boolean cancelled() {
            return cancelled;
        }

        public boolean finished() {
            return finished || cancelled;
        }

        public void setState(String value) {
            if (value != null && !value.isEmpty()) {
                state = value;
            }
        }

        public void setHint(String value) {
            hint = value == null ? ""
                : value.replace('|', '/')
                    .replace('\n', ' ');
        }

        public String state() {
            return cancelled ? "cancelled" : state;
        }

        public String hint() {
            return hint;
        }

        /** Runs once when the activity is cancelled from the job list. */
        public Entry onCancel(Runnable hook) {
            cancelHook = hook;
            return this;
        }

        /** Marks the activity cancelled; the completion callback must then do nothing. */
        public boolean cancel() {
            if (finished || cancelled) {
                return false;
            }
            cancelled = true;
            remove(this);
            Runnable hook = cancelHook;
            cancelHook = null;
            if (hook != null) {
                try {
                    hook.run();
                } catch (RuntimeException ignored) {
                    // Cancellation cleanup must never break the job list.
                }
            }
            return true;
        }

        /** Removes the activity and records its outcome in the job end log and notices. */
        public void finish(boolean ok, String reason, boolean quiet) {
            if (finished || cancelled) {
                finished = true;
                return;
            }
            finished = true;
            cancelHook = null;
            remove(this);
            JobView view = view();
            view.state = ok ? "done" : "failed";
            view.finishedAtMillis = System.currentTimeMillis();
            String detail = JobDetails.detailText(view);
            JobNotices.finished(
                worldKey instanceof World ? (World) worldKey : null,
                view,
                ok,
                false,
                quiet,
                ok ? "done" : "failed",
                reason == null || reason.isEmpty() ? (ok ? "done" : "failed") : reason,
                detail);
        }

        /** Cancels from a UI action and records the silent cancellation. */
        public boolean cancelAndNote(boolean quiet) {
            if (!cancel()) {
                return false;
            }
            remove(this);
            JobView view = view();
            view.state = "cancelled";
            view.finishedAtMillis = System.currentTimeMillis();
            String detail = JobDetails.detailText(view);
            JobNotices.finished(
                worldKey instanceof World ? (World) worldKey : null,
                view,
                false,
                true,
                quiet,
                "cancelled",
                "cancelled",
                detail);
            return true;
        }

        public JobView view() {
            JobView view = new JobView();
            view.id = id;
            view.source = JobSource.ACTIVITY;
            view.origin = origin;
            view.target = target;
            view.amount = amount;
            view.owner = owner;
            view.born = born;
            view.state = state();
            view.stepIndex = -1;
            view.stepCount = 0;
            view.eta = "w|" + view.state;
            view.hint = hint;
            view.anchorX = anchorX;
            view.anchorY = anchorY;
            view.anchorZ = anchorZ;
            view.networkKey = networkKey;
            view.online = true;
            return view;
        }
    }

    /** Registers an activity for the job list. Never returns null. */
    public static Entry start(World world, String origin, ItemKey target, long amount, String owner, String networkKey,
        int anchorX, int anchorY, int anchorZ) {
        Entry entry = new Entry(world, origin, target, amount, owner, networkKey, anchorX, anchorY, anchorZ);
        if (world != null) {
            synchronized (ACTIVE) {
                List<Entry> list = ACTIVE.get(world);
                if (list == null) {
                    list = new ArrayList<Entry>();
                    ACTIVE.put(world, list);
                }
                list.add(entry);
            }
        }
        return entry;
    }

    private static void remove(Entry entry) {
        if (entry == null || !(entry.worldKey instanceof World)) {
            return;
        }
        synchronized (ACTIVE) {
            List<Entry> list = ACTIVE.get(entry.worldKey);
            if (list != null) {
                list.remove(entry);
                if (list.isEmpty()) {
                    ACTIVE.remove(entry.worldKey);
                }
            }
        }
    }

    public static List<Entry> list(World world) {
        if (world == null) {
            return Collections.emptyList();
        }
        synchronized (ACTIVE) {
            List<Entry> list = ACTIVE.get(world);
            return list == null ? Collections.<Entry>emptyList() : new ArrayList<Entry>(list);
        }
    }

    public static Entry find(World world, long id) {
        for (Entry entry : list(world)) {
            if (entry.id == id) {
                return entry;
            }
        }
        return null;
    }

    public static boolean cancel(World world, long id) {
        Entry entry = find(world, id);
        if (entry == null) {
            return false;
        }
        return entry.cancel();
    }

    public static void clear() {
        synchronized (ACTIVE) {
            ACTIVE.clear();
        }
    }
}
