/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-side actions of the job list: cancel, pause/resume, queue order and cancel all.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Applies validated job list actions on the server thread. */
public final class JobActions {

    private JobActions() {}

    public static boolean act(World world, NetworkView view, JobSource source, long id, byte op) {
        if (world == null || world.isRemote || source == null || id <= 0L) {
            return false;
        }
        if (JobCatalog.find(world, view, source, id) == null) {
            return false;
        }
        if (OrderQueue.find(world, id) != null) {
            return OrderQueue.act(world, view, id, op);
        }
        if (source == JobSource.PROCESSING) {
            if (op == JobDetailRequestMessage.OP_CANCEL) {
                return ProcessingOrders.cancelById(world, id);
            }
            ProcessingOrderJob job = ProcessingOrders.byId(world, id);
            if (job == null) {
                return false;
            }
            if (op == JobDetailRequestMessage.OP_PAUSE) {
                return ProcessingOrders.pauseById(world, id, !job.isPaused());
            }
            if (op == JobDetailRequestMessage.OP_UP) {
                return ProcessingOrders.moveQueued(world, id, -1);
            }
            if (op == JobDetailRequestMessage.OP_DOWN) {
                return ProcessingOrders.moveQueued(world, id, 1);
            }
            return false;
        }
        if (source == JobSource.CRAFTER) {
            TileEntityCalculationCrafter tile = crafterWith(world, view, id);
            if (tile == null) {
                return false;
            }
            if (op == JobDetailRequestMessage.OP_CANCEL) {
                return tile.cancelJob(id);
            }
            if (op == JobDetailRequestMessage.OP_PAUSE) {
                CrafterJob job = tile.findJob(id);
                return job != null && tile.pauseJob(id, !job.isPaused());
            }
            return false;
        }
        JobActivity.Entry entry = JobActivity.find(world, id);
        if (entry == null) {
            return false;
        }
        if (op == JobDetailRequestMessage.OP_CANCEL) {
            return entry.cancelAndNote(false);
        }
        return false;
    }

    public static int stopAll(World world, NetworkView view, EntityPlayerMP player) {
        if (world == null || world.isRemote) {
            return 0;
        }
        List<JobView> jobs = JobCatalog.list(world, view, false);
        int stopped = 0;
        for (JobView job : jobs) {
            if (job == null || job.id <= 0L || job.source == null) {
                continue;
            }
            if (OrderQueue.find(world, job.id) != null) {
                if (OrderQueue.cancel(world, view, job.id)) {
                    stopped++;
                }
            } else if (job.source == JobSource.PROCESSING) {
                if (ProcessingOrders.cancelById(world, job.id)) {
                    stopped++;
                }
            } else if (job.source == JobSource.CRAFTER) {
                TileEntityCalculationCrafter tile = crafterWith(world, view, job.id);
                if (tile != null && tile.cancelJob(job.id)) {
                    stopped++;
                }
            } else if (job.source == JobSource.ACTIVITY) {
                JobActivity.Entry entry = JobActivity.find(world, job.id);
                if (entry != null && entry.cancelAndNote(false)) {
                    stopped++;
                }
            }
        }
        return stopped;
    }

    private static TileEntityCalculationCrafter crafterWith(World world, NetworkView view, long id) {
        try {
            for (TileEntityCalculationCrafter tile : CrafterNetwork.crafters(world, view)) {
                if (tile != null && tile.findJob(id) != null) {
                    return tile;
                }
            }
        } catch (RuntimeException ignored) {
            // The network went away; nothing to act on.
        }
        return null;
    }
}
