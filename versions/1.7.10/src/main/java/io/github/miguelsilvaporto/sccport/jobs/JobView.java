/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One common read-only view of any running order, whichever engine owns it.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Immutable snapshot of a job for the job list report. Both the persistent machine order and a
 * crafter job produce this shape; the client never talks to an engine directly.
 */
public final class JobView {

    public static final class Missing {

        public final ItemKey item;
        public final long need;
        public final long have;

        public Missing(ItemKey item, long need, long have) {
            this.item = item;
            this.need = need;
            this.have = have;
        }
    }

    public static final class StackLine {

        public final ItemKey item;
        public final long need;
        public final long have;

        public StackLine(ItemKey item, long need, long have) {
            this.item = item;
            this.need = need;
            this.have = have;
        }
    }

    public static final class Machine {

        public final char kind;
        public final String block;
        public final String dim;
        public final int x;
        public final int y;
        public final int z;
        public final boolean hasPos;
        /**
         * Original lage code: 1 busy, 2 busy other, 3 idle plain, 4 turn, 5 ingredients, 6 result, 7 full, 8 paused, 9
         * starting.
         */
        public final int lage;

        public Machine(char kind, String block, String dim, int x, int y, int z, boolean hasPos, int lage) {
            this.kind = kind;
            this.block = block == null ? "" : block;
            this.dim = dim == null ? "" : dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.hasPos = hasPos;
            this.lage = lage;
        }
    }

    public static final class Step {

        public final int index;
        public final ItemKey output;
        public final int outputCount;
        public final long crafts;
        public final long done;
        public final String type;
        public final char status;
        public final List<Machine> machines = new ArrayList<Machine>();
        public final List<Missing> missing = new ArrayList<Missing>();

        public Step(int index, ItemKey output, int outputCount, long crafts, long done, String type, char status) {
            this.index = index;
            this.output = output;
            this.outputCount = outputCount;
            this.crafts = crafts;
            this.done = done;
            this.type = type == null ? "" : type;
            this.status = status;
        }
    }

    public long id;
    public JobSource source = JobSource.PROCESSING;
    public String origin = "order";
    public ItemKey target;
    public long amount;
    public String state = "start";
    public boolean paused;
    public boolean queued;
    /** One-based place in the server queue while queued, zero otherwise. */
    public int queuePosition;
    public String owner = "";
    public long born;
    public int stepIndex = -1;
    public int stepCount;
    public ItemKey stepItem;
    public int stepOutputCount;
    public long stepCrafts;
    public long stepDone;
    public String stepType = "";
    public String eta = "?";
    public String hint = "";
    public List<Missing> missing = Collections.emptyList();
    public List<Step> steps = Collections.emptyList();
    public List<StackLine> stock = Collections.emptyList();
    public List<StackLine> inMachine = Collections.emptyList();
    public long made;
    public long madeOf;
    public boolean released;
    public String machine = "";
    public int anchorX;
    public int anchorY;
    public int anchorZ;
    public String networkKey = "";
    public boolean online = true;
    public int speedPercent;
    public long finishedAtMillis;

    public int stepOneBased() {
        return stepIndex < 0 ? 0 : Math.min(stepIndex + 1, Math.max(0, stepCount));
    }

    public boolean finished() {
        return "done".equals(state) || "cancelled".equals(state) || "failed".equals(state);
    }

    public JobView copy() {
        JobView copy = new JobView();
        copy.id = id;
        copy.source = source;
        copy.origin = origin;
        copy.target = target;
        copy.amount = amount;
        copy.state = state;
        copy.paused = paused;
        copy.queued = queued;
        copy.queuePosition = queuePosition;
        copy.owner = owner;
        copy.born = born;
        copy.stepIndex = stepIndex;
        copy.stepCount = stepCount;
        copy.stepItem = stepItem;
        copy.stepOutputCount = stepOutputCount;
        copy.stepCrafts = stepCrafts;
        copy.stepDone = stepDone;
        copy.stepType = stepType;
        copy.eta = eta;
        copy.hint = hint;
        copy.missing = Collections.unmodifiableList(new ArrayList<Missing>(missing));
        List<Step> copiedSteps = new ArrayList<Step>(steps.size());
        for (Step step : steps) {
            Step next = new Step(
                step.index,
                step.output,
                step.outputCount,
                step.crafts,
                step.done,
                step.type,
                step.status);
            next.machines.addAll(step.machines);
            next.missing.addAll(step.missing);
            copiedSteps.add(next);
        }
        copy.steps = Collections.unmodifiableList(copiedSteps);
        copy.stock = Collections.unmodifiableList(new ArrayList<StackLine>(stock));
        copy.inMachine = Collections.unmodifiableList(new ArrayList<StackLine>(inMachine));
        copy.made = made;
        copy.madeOf = madeOf;
        copy.released = released;
        copy.machine = machine;
        copy.anchorX = anchorX;
        copy.anchorY = anchorY;
        copy.anchorZ = anchorZ;
        copy.networkKey = networkKey;
        copy.online = online;
        copy.speedPercent = speedPercent;
        copy.finishedAtMillis = finishedAtMillis;
        return copy;
    }
}
