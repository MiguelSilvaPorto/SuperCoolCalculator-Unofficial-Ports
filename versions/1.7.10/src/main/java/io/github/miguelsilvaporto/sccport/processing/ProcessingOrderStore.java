/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Persistent list of asynchronous processing order jobs; pure NBT so tests can round-trip it.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** Ordered list of processing order jobs with NBT save/load. */
public final class ProcessingOrderStore {

    private final List<ProcessingOrderJob> jobs = new ArrayList<ProcessingOrderJob>();

    public List<ProcessingOrderJob> jobs() {
        return Collections.unmodifiableList(jobs);
    }

    public void add(ProcessingOrderJob job) {
        if (job != null) {
            jobs.add(job);
        }
    }

    public boolean remove(ProcessingOrderJob job) {
        return jobs.remove(job);
    }

    /** Swaps a queued job with the next queued job in the given direction, skipping running jobs. */
    public boolean move(ProcessingOrderJob job, int delta) {
        int index = jobs.indexOf(job);
        if (index < 0 || delta == 0) {
            return false;
        }
        int step = delta > 0 ? 1 : -1;
        int other = index + step;
        while (other >= 0 && other < jobs.size()
            && !jobs.get(other)
                .isQueued()) {
            other += step;
        }
        if (other < 0 || other >= jobs.size()) {
            return false;
        }
        Collections.swap(jobs, index, other);
        return true;
    }

    public void clear() {
        jobs.clear();
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (ProcessingOrderJob job : jobs) {
            list.appendTag(job.writeToNBT());
        }
        root.setTag("jobs", list);
        return root;
    }

    public void readFromNBT(NBTTagCompound root) {
        jobs.clear();
        if (root == null) {
            return;
        }
        NBTTagList list = root.getTagList("jobs", 10);
        for (int i = 0; i < list.tagCount() && i < 1024; i++) {
            ProcessingOrderJob job = ProcessingOrderJob.readFromNBT(list.getCompoundTagAt(i));
            if (job != null) {
                jobs.add(job);
            }
        }
    }
}
