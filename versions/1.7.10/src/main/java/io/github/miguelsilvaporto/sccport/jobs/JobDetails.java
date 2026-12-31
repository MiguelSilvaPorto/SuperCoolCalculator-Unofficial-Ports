/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side of the job list: builds the compact overview and detail text and validates
 * every request/action. Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * network/JobDetails.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderValidation;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Builds the text of the job list and answers client requests after server-side validation. */
public final class JobDetails {

    public static final int MAX_STEPS = 200;
    public static final int MAX_STOCK = 64;
    public static final int MIN_GAP_TICKS = 10;

    private static final Map<EntityPlayerMP, long[]> LAST = new WeakHashMap<EntityPlayerMP, long[]>();
    private static final Map<EntityPlayerMP, JobDetailRequestMessage> PENDING = new WeakHashMap<EntityPlayerMP, JobDetailRequestMessage>();
    private static final Map<NetworkView, Cached> CACHE = Collections
        .synchronizedMap(new WeakHashMap<NetworkView, Cached>());

    private static final class Cached {

        long tick;
        String overview;
    }

    private JobDetails() {}

    /** Clears per-player request state when a server session starts or stops. */
    public static void reset() {
        LAST.clear();
        PENDING.clear();
        CACHE.clear();
    }

    /** Answers the single request per player that was too early, once the gap is over. */
    public static void tickServer() {
        if (PENDING.isEmpty()) {
            return;
        }
        List<EntityPlayerMP> due = new ArrayList<EntityPlayerMP>();
        for (Map.Entry<EntityPlayerMP, JobDetailRequestMessage> entry : PENDING.entrySet()) {
            EntityPlayerMP player = entry.getKey();
            JobDetailRequestMessage message = entry.getValue();
            if (player == null || message == null || player.worldObj == null || player.worldObj.isRemote) {
                due.add(player);
                continue;
            }
            World world = player.worldObj;
            long now = world.getTotalWorldTime();
            long[] last = LAST.get(player);
            if (last == null || now < last[0] || now - last[0] >= MIN_GAP_TICKS) {
                due.add(player);
            }
        }
        for (EntityPlayerMP player : due) {
            JobDetailRequestMessage message = PENDING.remove(player);
            if (message != null) {
                answer(player, message);
            }
        }
    }

    private static String clean(String value) {
        return value == null ? ""
            : value.replace('|', '/')
                .replace('\n', ' ')
                .replace('\r', ' ');
    }

    private static String encode(io.github.miguelsilvaporto.sccport.storage.ItemKey key) {
        if (key == null) {
            return "";
        }
        String encoded = TerminalItemCodec.encodeKey(key);
        return encoded == null ? "" : encoded;
    }

    private static String networkKey(World world, NetworkView view) {
        String key = WorldOrderHost.networkKeyOf(view);
        if (key == null || key.isEmpty()) {
            key = "";
        }
        return key;
    }

    /** Compact overview of every job on the network and the latest finished ones. */
    public static String overview(World world, NetworkView view) {
        if (world == null || view == null) {
            return "";
        }
        long now = world.getTotalWorldTime();
        Cached cached = CACHE.get(view);
        if (cached != null && cached.tick == now && cached.overview != null) {
            return cached.overview;
        }
        List<JobView> jobs = JobCatalog.list(world, view, false);
        StringBuilder out = new StringBuilder(Math.min(65536, 128 + jobs.size() * 96));
        List<JobView> queued = new ArrayList<JobView>();
        for (JobView job : jobs) {
            if (job.target == null) {
                continue;
            }
            if (job.queued) {
                queued.add(job);
                continue;
            }
            String item = encode(job.target);
            if (item.isEmpty()) {
                continue;
            }
            out.append("job|")
                .append(item)
                .append('|')
                .append(job.amount)
                .append('|')
                .append(job.stepOneBased())
                .append('|')
                .append(job.stepCount)
                .append('|')
                .append(job.state == null || job.state.isEmpty() ? "start" : job.state)
                .append('|')
                .append(job.id)
                .append('|')
                .append(clean(job.owner))
                .append('|')
                .append(job.born)
                .append('|')
                .append(job.paused ? 1 : 0)
                .append("|0||0|0|")
                .append(job.source == null ? 0 : job.source.code())
                .append('|')
                .append(clean(job.origin))
                .append('\n');
            out.append("eta|")
                .append(job.eta == null || job.eta.isEmpty() ? "?" : clean(job.eta))
                .append('\n');
            if (job.stepItem != null) {
                String stepItem = encode(job.stepItem);
                if (!stepItem.isEmpty()) {
                    out.append("step|")
                        .append(stepItem)
                        .append('|')
                        .append(job.stepOutputCount)
                        .append('|')
                        .append(job.stepCrafts)
                        .append('|')
                        .append(job.stepDone)
                        .append('|')
                        .append(clean(job.stepType))
                        .append('\n');
                }
            }
            if (job.hint != null && !job.hint.isEmpty()) {
                out.append("why|")
                    .append(clean(job.hint))
                    .append('\n');
            }
            if (job.missing != null && !job.missing.isEmpty()) {
                int count = 0;
                for (JobView.Missing miss : job.missing) {
                    String missing = encode(miss.item);
                    if (missing.isEmpty()) {
                        continue;
                    }
                    out.append("miss|")
                        .append(missing)
                        .append('|')
                        .append(miss.need)
                        .append('|')
                        .append(miss.have)
                        .append('\n');
                    if (++count >= 8) {
                        break;
                    }
                }
            }
            if (out.length() > JobTextCodec.MAX_OVERVIEW_BYTES) {
                break;
            }
        }
        for (JobView job : queued) {
            if (job.target == null) {
                continue;
            }
            String item = encode(job.target);
            if (item.isEmpty()) {
                continue;
            }
            out.append("q|")
                .append(item)
                .append('|')
                .append(job.amount)
                .append('|')
                .append(job.id)
                .append('|')
                .append(clean(job.owner))
                .append('|')
                .append(job.born)
                .append('|')
                .append(job.paused ? 1 : 0)
                .append("|0|")
                .append(job.source == null ? 0 : job.source.code())
                .append('|')
                .append(clean(job.origin))
                .append('|')
                .append(job.queuePosition)
                .append('\n');
            if (out.length() > JobTextCodec.MAX_OVERVIEW_BYTES) {
                break;
            }
        }
        List<JobEndLog.End> endings = JobEndLog.recentForNetwork(networkKey(world, view), now);
        int start = Math.max(0, endings.size() - 16);
        for (int i = start; i < endings.size(); i++) {
            JobEndLog.End end = endings.get(i);
            String item = encode(end.item());
            if (item.isEmpty()) {
                continue;
            }
            out.append("end|")
                .append(item)
                .append('|')
                .append(end.count())
                .append('|')
                .append(end.ok() ? 1 : 0)
                .append('|')
                .append(clean(end.reason()))
                .append('|')
                .append(end.quiet() ? 1 : 0)
                .append('\n');
        }
        String text = out.toString();
        if (text.length() > JobTextCodec.MAX_OVERVIEW_BYTES) {
            int cut = JobTextCodec.MAX_OVERVIEW_BYTES;
            int newline = text.lastIndexOf('\n', cut);
            text = newline > 0 ? text.substring(0, newline + 1) : text.substring(0, cut);
        }
        cached = new Cached();
        cached.tick = now;
        cached.overview = text;
        CACHE.put(view, cached);
        return text;
    }

    /** Detailed steps, machines and stock of one job, or gone when it no longer exists. */
    public static String detail(World world, NetworkView view, JobSource source, long id) {
        JobView job = JobCatalog.find(world, view, source, id);
        if (job == null) {
            return "gone|" + id + "\n";
        }
        return detailText(job);
    }

    /** Serializes one common job view into the detail lines parsed by JobsPanel. */
    public static String detailText(JobView job) {
        if (job == null) {
            return "gone|0\n";
        }
        StringBuilder out = new StringBuilder(512);
        out.append("d|")
            .append(job.id)
            .append('|')
            .append(encode(job.target))
            .append('|')
            .append(job.amount)
            .append('|')
            .append(job.state == null || job.state.isEmpty() ? "start" : job.state)
            .append('|')
            .append(job.stepOneBased())
            .append('|')
            .append(job.stepCount)
            .append('|')
            .append(job.online ? 1 : 0)
            .append('|')
            .append(job.speedPercent)
            .append('|')
            .append(job.source == null ? 0 : job.source.code())
            .append('|')
            .append(clean(job.origin))
            .append('|')
            .append(clean(job.owner))
            .append('\n');
        if (job.hint != null && !job.hint.isEmpty()) {
            out.append("why|")
                .append(clean(job.hint))
                .append('\n');
        }
        if (job.made > 0L) {
            out.append("fr|")
                .append(job.made)
                .append('|')
                .append(job.madeOf)
                .append('|')
                .append(job.released ? 1 : 0)
                .append('\n');
        }
        int limit = Math.min(job.steps.size(), MAX_STEPS);
        for (int i = 0; i < limit; i++) {
            JobView.Step step = job.steps.get(i);
            String output = encode(step.output);
            if (output.isEmpty()) {
                continue;
            }
            out.append("s|")
                .append(step.index)
                .append('|')
                .append(output)
                .append('|')
                .append(step.outputCount)
                .append('|')
                .append(step.crafts)
                .append('|')
                .append(step.done)
                .append('|')
                .append(clean(step.type))
                .append('|')
                .append(step.status)
                .append('\n');
            for (JobView.Machine machine : step.machines) {
                out.append("sm|")
                    .append(step.index)
                    .append('|')
                    .append(machine.kind)
                    .append('|')
                    .append(clean(machine.block))
                    .append('|')
                    .append(clean(machine.dim))
                    .append('|')
                    .append(machine.hasPos ? machine.x : "")
                    .append('|')
                    .append(machine.hasPos ? machine.y : "")
                    .append('|')
                    .append(machine.hasPos ? machine.z : "")
                    .append('|')
                    .append(machine.lage)
                    .append('\n');
            }
            for (JobView.Missing miss : step.missing) {
                String item = encode(miss.item);
                if (!item.isEmpty()) {
                    out.append("sn|")
                        .append(step.index)
                        .append('|')
                        .append(item)
                        .append('|')
                        .append(miss.need)
                        .append('|')
                        .append(miss.have)
                        .append('\n');
                }
            }
        }
        for (int i = 0; i < job.inMachine.size() && i < 8; i++) {
            JobView.StackLine line = job.inMachine.get(i);
            String item = encode(line.item);
            if (!item.isEmpty()) {
                out.append("sf|")
                    .append(item)
                    .append('|')
                    .append(line.need)
                    .append('\n');
            }
        }
        for (int i = 0; i < job.stock.size() && i < MAX_STOCK; i++) {
            JobView.StackLine line = job.stock.get(i);
            String item = encode(line.item);
            if (!item.isEmpty()) {
                out.append("r|")
                    .append(item)
                    .append('|')
                    .append(line.need)
                    .append('|')
                    .append(line.have)
                    .append('\n');
            }
        }
        return out.toString();
    }

    /** Server-side answer to one validated request from the packet thread queue. */
    public static void answer(EntityPlayerMP player, JobDetailRequestMessage message) {
        if (player == null || message == null || !message.isValid() || player.worldObj == null) {
            return;
        }
        World world = player.worldObj;
        if (world.isRemote) {
            return;
        }
        byte via = message.getVia();
        if (via == JobDetailRequestMessage.VIA_TOAST) {
            answerToast(player, message);
            return;
        }
        if (via != JobDetailRequestMessage.VIA_TERMINAL) {
            return;
        }
        ContainerTerminal container = OrderValidation
            .openTerminal(player, message.getX(), message.getY(), message.getZ());
        if (container == null) {
            return;
        }
        boolean op = message.getOp() != JobDetailRequestMessage.OP_ASK;
        if (op && !SccSecurity.check(
            player,
            container.getWorld(),
            container.getX(),
            container.getY(),
            container.getZ(),
            SccSecurity.Right.ORDER)) {
            return;
        }
        NetworkView view;
        try {
            view = NetworkCache.view(world, message.getX(), message.getY(), message.getZ());
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not open network for job list", e);
            return;
        }
        if (view == null) {
            return;
        }
        if (message.getOp() == JobDetailRequestMessage.OP_STOP_ALL) {
            int stopped = JobActions.stopAll(world, view, player);
            player.addChatMessage(new ChatComponentTranslation("scc.msg.craft.stopped", Integer.valueOf(stopped)));
            CACHE.remove(view);
            sendListAnswer(player, message, world, view, world.getTotalWorldTime());
            return;
        }
        if (message.getOp() == JobDetailRequestMessage.OP_EXPLAIN) {
            JobReport.explain(player, world, view);
            return;
        }
        long now = world.getTotalWorldTime();
        if (message.getOp() == JobDetailRequestMessage.OP_ASK) {
            long[] last = LAST.get(player);
            boolean due = last == null || now < last[0] || now - last[0] >= MIN_GAP_TICKS;
            if (!due) {
                // One waiting request per player; the gap is served from tickServer instead of dropping it.
                PENDING.put(player, message);
                return;
            }
            PENDING.remove(player);
            sendListAnswer(player, message, world, view, now);
            return;
        }
        JobActions.act(world, view, message.getSource(), message.getJob(), message.getOp());
        // The action changed the list in this tick; never answer with an overview cached before it.
        CACHE.remove(view);
        sendListAnswer(player, message, world, view, now);
    }

    private static void sendListAnswer(EntityPlayerMP player, JobDetailRequestMessage message, World world,
        NetworkView view, long now) {
        String overviewText = overview(world, view);
        String detailText = message.getJob() == 0L ? "" : detail(world, view, message.getSource(), message.getJob());
        int hash = overviewText.hashCode() * 31 + detailText.hashCode();
        LAST.put(player, new long[] { now, message.getJob(), hash });
        sendAnswer(player, message, overviewText, detailText, hash);
    }

    private static void answerToast(EntityPlayerMP player, JobDetailRequestMessage message) {
        if (message.getOp() != JobDetailRequestMessage.OP_ASK) {
            return;
        }
        String detail = JobEndLog.detailFor(player.getCommandSenderName(), message.getJob(), message.getSource());
        if (detail == null) {
            detail = "gone|" + message.getJob() + "\n";
        }
        String overview = "";
        int hash = overview.hashCode() * 31 + detail.hashCode();
        sendAnswer(player, message, overview, detail, hash);
    }

    private static void sendAnswer(EntityPlayerMP player, JobDetailRequestMessage request, String overview,
        String detail, int hash) {
        JobDetailResponseMessage response = new JobDetailResponseMessage(
            request.getX(),
            request.getY(),
            request.getZ(),
            request.getVia(),
            request.getJob(),
            request.getSource(),
            hash,
            overview,
            detail);
        if (!response.isValid() || !response.fitsPacketLimit()) {
            SccPort.LOG.warn("Job view answer for {} is too large for one packet", request.getJob());
            return;
        }
        OrderNetwork.sendTo(response, player);
    }

    /** Used by callers that need the same overview from a live network. */
    public static String overviewFor(World world, NetworkView view) {
        return overview(world, view);
    }
}
