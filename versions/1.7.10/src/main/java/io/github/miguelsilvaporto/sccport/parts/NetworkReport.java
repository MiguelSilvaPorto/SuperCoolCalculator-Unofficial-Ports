/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network Tool report builder, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetworkToolItem.java and client/screen/NetworkToolScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTime;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;

/** Builds and parses the tone-tagged text report shown by the Network Tool. */
public final class NetworkReport {

    public static final int MAX_KINDS = 24;

    private NetworkReport() {}

    public static final class Row {

        public final char tone;
        public final String text;

        public Row(char tone, String text) {
            this.tone = tone;
            this.text = text == null ? "" : text;
        }
    }

    public static List<Row> parseRows(String raw) {
        List<Row> rows = new ArrayList<Row>();
        if (raw == null || raw.isEmpty()) {
            return rows;
        }
        for (String line : raw.split("\n")) {
            if (line.length() >= 2 && line.charAt(1) == '|') {
                rows.add(new Row(line.charAt(0), line.substring(2)));
            } else if (!line.trim()
                .isEmpty()) {
                    rows.add(new Row('n', line));
                }
        }
        return rows;
    }

    public static String report(World world, int x, int y, int z) {
        if (world == null) {
            return line(new StringBuilder(), 'b', tr("scc.gui.tool.failed")).toString();
        }
        NetworkView view;
        try {
            view = NetworkCache.view(world, x, y, z);
        } catch (Throwable ignored) {
            return line(new StringBuilder(), 'b', tr("scc.gui.tool.failed")).toString();
        }
        return report(view, x, y, z, ProcessingOrders.jobs(world), WorldOrderHost.networkKeyOf(world));
    }

    /** Pure view report; used by the item and by tests with a fake view. */
    public static String report(NetworkView view, int x, int y, int z) {
        return report(view, x, y, z, Collections.<ProcessingOrderJob>emptyList(), "");
    }

    /** Pure view report with the running jobs of the same network shown in the Orders section. */
    public static String report(NetworkView view, int x, int y, int z, List<ProcessingOrderJob> jobs,
        String networkKey) {
        StringBuilder out = new StringBuilder(512);
        line(out, 't', tr("scc.gui.tool.title"));
        line(out, 'm', x + " / " + y + " / " + z);
        if (view == null) {
            line(out, 'b', tr("scc.gui.tool.failed"));
            return out.toString();
        }
        line(out, 'n', tr("scc.gui.tool.nodes", TerminalNumbers.grouped(view.nodeCount())));
        if (view.truncated()) {
            line(out, 'w', tr("scc.gui.tool.truncated"));
        }
        TileEntityCalculatorController controller = firstController(view);
        if (controller == null) {
            // A network without a controller runs as a plain storage network.
            line(out, 'm', tr("scc.gui.tool.nocontroller"));
        } else {
            line(
                out,
                'n',
                tr(
                    "scc.gui.tool.energy",
                    TerminalNumbers.grouped(controller.stored()),
                    TerminalNumbers.grouped(controller.capacity()),
                    String.format(Locale.ROOT, "%.2f", controller.ratePerTick() / 100.0D)));
            line(
                out,
                'm',
                tr(
                    "scc.gui.tool.controller_at",
                    controller.xCoord + " / " + controller.yCoord + " / " + controller.zCoord));
        }
        line(out, 'a', tr("scc.gui.tool.storage.head"));
        line(
            out,
            'n',
            tr(
                "scc.gui.tool.storages",
                TerminalNumbers.grouped(
                    view.storages()
                        .size())));
        long[] slotUsage = view.slotUsage();
        if (slotUsage != null && slotUsage.length >= 2 && slotUsage[1] > 0L) {
            long percent = slotUsage[0] * 100L / Math.max(1L, slotUsage[1]);
            line(
                out,
                percent >= 90L ? 'b' : 'n',
                tr(
                    "scc.gui.tool.slots",
                    TerminalNumbers.grouped(slotUsage[0]),
                    TerminalNumbers.grouped(slotUsage[1]),
                    Long.toString(percent)));
        }

        Map<String, Integer> kinds = new LinkedHashMap<String, Integer>();
        for (NetworkView.Site site : view.sites()) {
            String name = null;
            try {
                name = view.world()
                    .getBlockName(site.x(), site.y(), site.z());
            } catch (Throwable ignored) {
                name = null;
            }
            if (name == null || name.isEmpty() || "null".equals(name)) {
                continue;
            }
            String display = blockName(name);
            Integer count = kinds.get(display);
            kinds.put(display, Integer.valueOf(count == null ? 1 : count.intValue() + 1));
        }
        if (!kinds.isEmpty()) {
            line(out, 'a', tr("scc.gui.tool.blocks.head"));
            List<Map.Entry<String, Integer>> entries = new ArrayList<Map.Entry<String, Integer>>(kinds.entrySet());
            Collections.sort(entries, new Comparator<Map.Entry<String, Integer>>() {

                @Override
                public int compare(Map.Entry<String, Integer> left, Map.Entry<String, Integer> right) {
                    int byCount = right.getValue()
                        .compareTo(left.getValue());
                    return byCount != 0 ? byCount
                        : left.getKey()
                            .compareTo(right.getKey());
                }
            });
            for (int i = 0; i < entries.size(); i++) {
                if (i >= MAX_KINDS) {
                    line(out, 'm', tr("scc.gui.tool.more", Integer.toString(entries.size() - MAX_KINDS)));
                    break;
                }
                Map.Entry<String, Integer> entry = entries.get(i);
                line(out, 'n', entry.getValue() + "x  " + entry.getKey());
            }
        }
        line(out, 'a', tr("scc.gui.tool.jobs.head"));
        appendJobs(out, jobs, networkKey);
        return out.toString();
    }

    private static void appendJobs(StringBuilder out, List<ProcessingOrderJob> jobs, String networkKey) {
        List<ProcessingOrderJob> shown = new ArrayList<ProcessingOrderJob>();
        if (jobs != null) {
            String wanted = networkKey == null ? "" : networkKey;
            for (ProcessingOrderJob job : jobs) {
                if (job == null || job.isFinished()) {
                    continue;
                }
                if (!wanted.isEmpty() && !job.networkKey()
                    .equals(wanted)) {
                    continue;
                }
                shown.add(job);
            }
        }
        if (shown.isEmpty()) {
            line(out, 'm', tr("scc.gui.tool.nojobs"));
            return;
        }
        line(out, 'n', tr("scc.gui.tool.jobs.count", Integer.toString(shown.size())));
        int jobLimit = Math.min(4, shown.size());
        for (int i = 0; i < jobLimit; i++) {
            ProcessingOrderJob job = shown.get(i);
            line(
                out,
                'n',
                tr(
                    "scc.gui.tool.job.order",
                    Long.toString(job.id()),
                    Long.toString(job.amount()),
                    itemName(job.target()),
                    job.state()
                        .name()));
            long eta = job.estimatedTicksRemaining();
            line(
                out,
                'm',
                eta >= 0L ? tr("scc.gui.tool.job.eta", ProcessingTime.formatTicks(eta))
                    : tr("scc.gui.tool.job.eta.unknown"));
            Map<Integer, List<ProcessingOrderJob.MachineUseView>> byStep = new LinkedHashMap<Integer, List<ProcessingOrderJob.MachineUseView>>();
            for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
                Integer step = Integer.valueOf(use.stepIndex);
                List<ProcessingOrderJob.MachineUseView> list = byStep.get(step);
                if (list == null) {
                    list = new ArrayList<ProcessingOrderJob.MachineUseView>();
                    byStep.put(step, list);
                }
                list.add(use);
            }
            for (List<ProcessingOrderJob.MachineUseView> machines : byStep.values()) {
                if (machines.isEmpty()) {
                    continue;
                }
                String stepName = itemName(machines.get(0).stepOutput);
                line(
                    out,
                    'n',
                    tr(
                        "scc.gui.tool.job.step",
                        stepName.isEmpty() ? tr("scc.gui.tool.job.step.default") : stepName,
                        Integer.toString(machines.size())));
                int machineLimit = Math.min(4, machines.size());
                for (int m = 0; m < machineLimit; m++) {
                    ProcessingOrderJob.MachineUseView use = machines.get(m);
                    String name = use.machineName == null || use.machineName.isEmpty() ? use.machineId
                        : blockName(use.machineName);
                    String place = use.place == null || use.place.isEmpty() ? "?" : use.place;
                    line(out, 'm', tr("scc.gui.tool.job.machine", name, place));
                }
                if (machines.size() > machineLimit) {
                    line(out, 'm', tr("scc.gui.tool.job.more", Integer.toString(machines.size() - machineLimit)));
                }
            }
        }
        if (shown.size() > jobLimit) {
            line(out, 'm', tr("scc.gui.tool.job.orders_more", Integer.toString(shown.size() - jobLimit)));
        }
    }

    private static String itemName(ItemKey key) {
        if (key == null) {
            return "";
        }
        try {
            String name = key.toStack(1)
                .getDisplayName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // fall back to the key
        }
        return String.valueOf(key);
    }

    private static TileEntityCalculatorController firstController(NetworkView view) {
        if (view == null || view.sites() == null) {
            return null;
        }
        for (NetworkView.Site site : view.sites()) {
            try {
                TileEntity tile = view.world()
                    .getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityCalculatorController) {
                    return (TileEntityCalculatorController) tile;
                }
            } catch (Throwable ignored) {
                // Skip unreadable sites.
            }
        }
        return null;
    }

    private static String blockName(String registryName) {
        try {
            Object block = Block.blockRegistry.getObject(registryName);
            if (block instanceof Block) {
                String localized = ((Block) block).getLocalizedName();
                if (localized != null && !localized.isEmpty()) {
                    return localized;
                }
            }
        } catch (Throwable ignored) {
            // Fall back to the registry name.
        }
        return registryName;
    }

    private static String tr(String key, Object... args) {
        return args.length == 0 ? StatCollector.translateToLocal(key)
            : StatCollector.translateToLocalFormatted(key, args);
    }

    private static StringBuilder line(StringBuilder out, char tone, String text) {
        out.append(tone)
            .append('|')
            .append(text == null ? "" : text.replace('\n', ' '))
            .append('\n');
        return out;
    }
}
