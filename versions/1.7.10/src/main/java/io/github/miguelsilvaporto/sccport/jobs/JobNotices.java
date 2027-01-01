/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sends the finished-order sound, chat notice and toast packet to the owner,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) TerminalBlockEntity.notifyOwner.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundRules;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One place that records an ended order and informs its owner. */
public final class JobNotices {

    private JobNotices() {}

    /**
     * Orders that the network places by itself: a large automation would fill the screen with them. They are still
     * written down in the list of ended orders. Requesters and transfer calculators have a button of their own.
     */
    static boolean isAutomatic(String origin) {
        return "ae2".equals(origin) || "supply".equals(origin)
            || "standing".equals(origin)
            || "logic".equals(origin)
            || "controller".equals(origin);
    }

    public static void finished(World world, JobView view, boolean ok, boolean cancelled, boolean quiet, String reason,
        String chatReason, String detail) {
        if (view == null || view.target == null) {
            return;
        }
        JobEndLog.note(world, view, ok, cancelled, quiet, reason, detail);
        if (world == null || quiet || isAutomatic(view.origin)) {
            return;
        }
        List<EntityPlayerMP> targets = new ArrayList<EntityPlayerMP>();
        if (view.owner != null && !view.owner.isEmpty()) {
            EntityPlayer player = ServerSounds.playerByName(world, view.owner);
            if (player instanceof EntityPlayerMP) {
                targets.add((EntityPlayerMP) player);
            }
        } else if (world.playerEntities != null) {
            for (Object player : world.playerEntities) {
                if (player instanceof EntityPlayerMP) {
                    targets.add((EntityPlayerMP) player);
                }
            }
        }
        long millis = view.born > 0L ? Math.max(0L, (world.getTotalWorldTime() - view.born) * 50L) : 0L;
        JobToastMessage toast = new JobToastMessage(
            view.id,
            view.source,
            view.target,
            view.amount,
            view.stepCount,
            millis,
            !ok,
            ok ? "done" : reason,
            view.anchorX,
            view.anchorY,
            view.anchorZ);
        JobNoticeMessage notice = new JobNoticeMessage(
            ok ? JobNoticeMessage.KIND_DONE : JobNoticeMessage.KIND_FAILED,
            view.target,
            view.amount,
            chatReason == null || chatReason.isEmpty() ? reason : chatReason,
            view.anchorX,
            view.anchorY,
            view.anchorZ);
        for (EntityPlayerMP online : targets) {
            if (SoundRules.jobShouldSound(ok, reason)) {
                ServerSounds.jobEnded(online, ok, reason);
            }
            if (cancelled) {
                continue;
            }
            if (toast.isValid()) {
                OrderNetwork.sendTo(toast, online);
            }
            if (notice.isValid()) {
                OrderNetwork.sendTo(notice, online);
            }
        }
    }

    /** Notification for a direct order that has no persistent job view. */
    public static void direct(World world, String origin, int anchorX, int anchorY, int anchorZ, String networkKey,
        ItemKey target, long amount, String owner, boolean ok, String reason) {
        if (target == null) {
            return;
        }
        JobView view = new JobView();
        view.id = JobIds.next();
        view.source = JobSource.ACTIVITY;
        view.origin = origin;
        view.target = target;
        view.amount = amount;
        view.owner = owner == null ? "" : owner;
        view.state = ok ? "done" : "failed";
        view.anchorX = anchorX;
        view.anchorY = anchorY;
        view.anchorZ = anchorZ;
        view.networkKey = networkKey == null ? "" : networkKey;
        view.born = world == null ? 0L : world.getTotalWorldTime();
        view.finishedAtMillis = System.currentTimeMillis();
        String detail = JobDetails.detailText(view);
        finished(
            world,
            view,
            ok,
            false,
            false,
            ok ? "done" : "failed",
            reason == null || reason.isEmpty() ? (ok ? "done" : "failed") : reason,
            detail);
    }
}
