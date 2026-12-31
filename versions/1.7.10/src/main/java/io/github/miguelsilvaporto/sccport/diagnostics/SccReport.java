/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Operator report written in small steps: versions, settings, tick times, networks, controllers,
 * orders, events and the last different faults.
 */
package io.github.miguelsilvaporto.sccport.diagnostics;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraftforge.common.ForgeVersion;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorStatus;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** {@code /scc report} and {@code /scc relatorio}; also the client-side fault file. */
public final class SccReport {

    public static final String FILE_PREFIX = "scc-report-";
    public static final String CLIENT_FILE_PREFIX = "scc-client-faults-";
    public static final int LAST_FAULTS = 50;
    private static final int CONNECTORS_PER_STEP = 64;

    private static final List<Job> JOBS = new ArrayList<Job>();

    private SccReport() {}

    /** Everything the report shows; production fills it from the live server, tests may build it. */
    public static final class Data {

        public final List<NetworkView> networks = new ArrayList<NetworkView>();
        public final List<ProcessingOrderJob> jobs = new ArrayList<ProcessingOrderJob>();
        public final List<String> controllers = new ArrayList<String>();
        public final List<String> extraLines = new ArrayList<String>();

        public static Data live() {
            Data data = new Data();
            data.networks.addAll(NetworkCache.snapshot());
            data.jobs.addAll(ProcessingOrders.reportJobs());
            data.controllers.addAll(TileEntityCalculatorController.reportLines());
            return data;
        }
    }

    public static final class Result {

        private final File file;
        private final long faults;
        private final String error;

        Result(File file, long faults, String error) {
            this.file = file;
            this.faults = faults;
            this.error = error;
        }

        public File file() {
            return file;
        }

        public long faults() {
            return faults;
        }

        public String error() {
            return error;
        }

        public boolean ok() {
            return error == null;
        }
    }

    /** A report job is advanced by one small piece on every server tick. */
    public static final class Job {

        private final ICommandSender sender;
        private final Data data;
        private final StringBuilder out = new StringBuilder(8192);
        private final File folder;
        private int phase;
        private int networkAt;
        private int jobAt;
        private int connectorAt;
        private boolean done;
        private Result result;

        Job(ICommandSender sender, Data data, File folder) {
            this.sender = sender;
            this.data = data == null ? new Data() : data;
            this.folder = folder == null ? SccLog.directory() : folder;
        }

        public boolean done() {
            return done;
        }

        public Result result() {
            return result;
        }

        /** One bounded piece of the report. */
        public void step() {
            if (done) {
                return;
            }
            try {
                if (phase == 0) {
                    appendHeaderAndVersions(out);
                    appendModList(out);
                    appendSettings(out);
                    appendTickTimes(out);
                    phase = 1;
                    return;
                }
                if (phase == 1) {
                    if (networkAt == 0) {
                        out.append("\nNetworks (")
                            .append(data.networks.size())
                            .append("):\n");
                    }
                    if (networkAt < data.networks.size()) {
                        NetworkView view = data.networks.get(networkAt);
                        networkAt++;
                        appendNetwork(out, view);
                        return;
                    }
                    phase = 2;
                    return;
                }
                if (phase == 2) {
                    if (jobAt == 0) {
                        out.append("\nControllers (")
                            .append(data.controllers.size())
                            .append("):\n");
                        for (String line : data.controllers) {
                            out.append("  ")
                                .append(line)
                                .append('\n');
                        }
                        out.append("\nOrders (")
                            .append(data.jobs.size())
                            .append("):\n");
                    }
                    if (jobAt < data.jobs.size()) {
                        appendJob(out, data.jobs.get(jobAt++));
                        return;
                    }
                    phase = 3;
                    return;
                }
                if (phase == 3) {
                    appendStories(out, data);
                    appendFaults(out);
                    for (String line : data.extraLines) {
                        out.append(line)
                            .append('\n');
                    }
                    result = writeText(folder, fileName(FILE_PREFIX, now()), out.toString());
                    finish();
                    return;
                }
            } catch (Throwable error) {
                result = new Result(null, SccLog.faultCount(), error.toString());
                finish();
            }
        }

        private void finish() {
            done = true;
            if (sender == null) {
                return;
            }
            try {
                if (result != null && result.ok()) {
                    sender.addChatMessage(
                        new ChatComponentTranslation(
                            "scc.cmd.report.done",
                            result.file() == null ? ""
                                : result.file()
                                    .getName(),
                            Long.valueOf(result.faults())));
                    if (sender instanceof EntityPlayerMP && SccPort.network != null) {
                        try {
                            SccPort.network.sendTo(new SccReportMessage(), (EntityPlayerMP) sender);
                        } catch (Throwable ignored) {
                            // no client channel; the server report itself is already written
                        }
                    }
                } else {
                    sender.addChatMessage(
                        new ChatComponentTranslation(
                            "scc.cmd.report.failed",
                            result == null ? "error" : String.valueOf(result.error())));
                }
            } catch (Throwable ignored) {
                // chat must never break the report
            }
        }
    }

    /** Starts a report; the returned job is advanced from the server tick. */
    public static Job start(ICommandSender sender) {
        Job job = new Job(sender, Data.live(), SccLog.directory());
        synchronized (JOBS) {
            JOBS.add(job);
        }
        return job;
    }

    /** Advances all running report jobs a little; called once per server tick. */
    public static void tickServer() {
        List<Job> snapshot;
        synchronized (JOBS) {
            if (JOBS.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<Job>(JOBS);
        }
        for (Job job : snapshot) {
            job.step();
            if (job.done()) {
                synchronized (JOBS) {
                    JOBS.remove(job);
                }
            }
        }
    }

    /** Runs a report to its end synchronously; useful in tests and on a stopped server. */
    public static Result runNow(Data data, File folder) {
        Job job = new Job(null, data, folder);
        int guard = 0;
        while (!job.done() && guard++ < 100000) {
            job.step();
        }
        return job.result();
    }

    /** Writes a report for the given data now and returns the result. */
    public static Result writeNow(ICommandSender sender, Data data) {
        Job job = new Job(sender, data, SccLog.directory());
        int guard = 0;
        while (!job.done() && guard++ < 100000) {
            job.step();
        }
        return job.result();
    }

    /** Writes the client's own faults into the client's logs/scc folder (called through the client proxy). */
    public static File writeClientFaults() {
        try {
            StringBuilder out = new StringBuilder(2048);
            out.append("SCC client diagnostics\n")
                .append("time=")
                .append(SccLog.formatTime(now()))
                .append(" version=")
                .append(SccLog.modVersion())
                .append(" side=")
                .append(SccLog.currentSide())
                .append(" faults=")
                .append(SccLog.faultCount())
                .append('\n');
            out.append("log=")
                .append(
                    SccLog.file()
                        .getName())
                .append('\n');
            List<SccLog.FaultInfo> recent = SccLog.recentFaults(LAST_FAULTS);
            out.append("faults (last ")
                .append(LAST_FAULTS)
                .append(" different):\n");
            for (SccLog.FaultInfo fault : recent) {
                out.append("  count=")
                    .append(fault.total())
                    .append(" part=")
                    .append(
                        fault.part()
                            .id())
                    .append(" place=")
                    .append(fault.place())
                    .append(" level=")
                    .append(
                        fault.level()
                            .name())
                    .append(" message=")
                    .append(fault.message())
                    .append('\n');
            }
            Result result = writeText(SccLog.directory(), fileName(CLIENT_FILE_PREFIX, now()), out.toString());
            return result.file();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String fileName(String prefix, long millis) {
        String stamp;
        try {
            stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date(millis));
        } catch (Throwable error) {
            stamp = String.valueOf(millis);
        }
        return prefix + stamp + ".txt";
    }

    private static long now() {
        return SccLog.now();
    }

    public static Result writeText(File folder, String name, String text) {
        if (folder == null) {
            return new Result(null, SccLog.faultCount(), "no diagnostics folder");
        }
        try {
            if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
                return new Result(null, SccLog.faultCount(), "cannot create " + folder.getName());
            }
            File file = new File(folder, name);
            try (FileOutputStream stream = new FileOutputStream(file);
                Writer writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
                writer.write(text);
                writer.write('\n');
            }
            return new Result(file, SccLog.faultCount(), null);
        } catch (Throwable error) {
            return new Result(null, SccLog.faultCount(), error.toString());
        }
    }

    // ---------------------------------------------------------------------------------------
    // Sections
    // ---------------------------------------------------------------------------------------

    private static void appendHeaderAndVersions(StringBuilder out) {
        out.append("SCC diagnostics report\n");
        out.append("time=")
            .append(SccLog.formatTime(now()))
            .append('\n');
        out.append("mod=SCC - Super Cool Calculator (Unofficial Port) version=")
            .append(SccLog.modVersion())
            .append('\n');
        out.append("minecraft=")
            .append(safeMinecraft())
            .append('\n');
        out.append("forge=")
            .append(safeForge())
            .append('\n');
        out.append("gregtech=")
            .append(safeGregTech())
            .append('\n');
        out.append("side=")
            .append(SccLog.currentSide())
            .append('\n');
        out.append("totalFaults=")
            .append(SccLog.faultCount())
            .append('\n');
        out.append("droppedLogEntries=")
            .append(SccLog.droppedCount())
            .append('\n');
    }

    private static void appendModList(StringBuilder out) {
        out.append("mods:\n");
        try {
            Loader loader = Loader.instance();
            List<ModContainer> mods = loader == null ? null : loader.getModList();
            if (mods == null || mods.isEmpty()) {
                out.append("  (mod list not available)\n");
                return;
            }
            List<ModContainer> sorted = new ArrayList<ModContainer>(mods);
            Collections.sort(sorted, new Comparator<ModContainer>() {

                @Override
                public int compare(ModContainer first, ModContainer second) {
                    String a = first == null ? "" : String.valueOf(first.getModId());
                    String b = second == null ? "" : String.valueOf(second.getModId());
                    return a.compareToIgnoreCase(b);
                }
            });
            for (ModContainer mod : sorted) {
                if (mod == null) {
                    continue;
                }
                out.append("  ")
                    .append(String.valueOf(mod.getModId()))
                    .append(' ')
                    .append(String.valueOf(mod.getVersion()))
                    .append(' ')
                    .append(String.valueOf(mod.getName()))
                    .append('\n');
            }
        } catch (Throwable error) {
            out.append("  (mod list unavailable: ")
                .append(
                    error.getClass()
                        .getSimpleName())
                .append(")\n");
        }
    }

    private static void appendSettings(StringBuilder out) {
        out.append("\nSettings:\n");
        try {
            ControllerConfig config = ControllerConfig.get();
            for (String name : ControllerCommandLogic.names()) {
                String shown = config == null ? null : config.show(name);
                if (shown != null) {
                    out.append("  ")
                        .append(shown)
                        .append('\n');
                }
            }
        } catch (Throwable error) {
            out.append("  controller settings unavailable: ")
                .append(error.toString())
                .append('\n');
        }
        out.append("  diagnostics.faultMessage=")
            .append(SccLog.faultMessageEnabled() ? "on" : "off")
            .append('\n');
        try {
            for (String line : io.github.miguelsilvaporto.sccport.load.WorkLoad.reportSettings()) {
                out.append("  ")
                    .append(line)
                    .append('\n');
            }
        } catch (Throwable ignored) {
            // settings are informative
        }
        try {
            for (String line : io.github.miguelsilvaporto.sccport.storage.StorageConfig.reportSettings()) {
                out.append("  ")
                    .append(line)
                    .append('\n');
            }
        } catch (Throwable ignored) {
            // settings are informative
        }
        try {
            for (String line : io.github.miguelsilvaporto.sccport.processing.FurnaceConfig.reportSettings()) {
                out.append("  ")
                    .append(line)
                    .append('\n');
            }
        } catch (Throwable ignored) {
            // settings are informative
        }
    }

    private static void appendTickTimes(StringBuilder out) {
        long[] stats = SccLog.tickStats();
        out.append("\nTick times (server):\n");
        out.append("  samples=")
            .append(stats[0])
            .append(" lastMs=")
            .append(formatMillis(stats[1]))
            .append(" avgMs=")
            .append(formatMillis(stats[2]))
            .append(" maxMs=")
            .append(formatMillis(stats[3]))
            .append('\n');
    }

    private static void appendNetwork(StringBuilder out, NetworkView view) {
        if (view == null) {
            out.append("  network unknown\n");
            return;
        }
        String key = WorldOrderHost.networkKeyOf(view);
        int nodes = view.nodeCount();
        int storages = view.storages()
            .size();
        int broken = 0;
        int unloaded = 0;
        int refused = 0;
        List<ConnectorRef> connectors = view.storages();
        int limit = Math.min(connectors.size(), CONNECTORS_PER_STEP);
        for (int i = 0; i < limit; i++) {
            try {
                ConnectorStatus.Result status = ConnectorStatus.inspect(connectors.get(i));
                if (status.reason() == ConnectorStatus.Reason.FOREIGN_ERROR) {
                    broken++;
                } else if (status.reason() == ConnectorStatus.Reason.UNLOADED) {
                    unloaded++;
                } else if (status.reason() == ConnectorStatus.Reason.REFUSED) {
                    refused++;
                }
            } catch (Throwable failure) {
                broken++;
                SccLog.warning(
                    SccLog.Part.STORAGE,
                    "SccReport.inspectConnector",
                    "Could not inspect a storage connector during the report",
                    failure,
                    SccLog.Context.at(
                        view.world() == null ? 0
                            : view.world()
                                .dimension(),
                        0,
                        0,
                        0)
                        .network(view));
            }
        }
        long items = -1L;
        int kinds = -1;
        String listError = "";
        try {
            Map<ItemKey, Long> list = view.list();
            if (list != null) {
                kinds = list.size();
                long total = 0L;
                for (Long count : list.values()) {
                    if (count != null) {
                        total += count.longValue();
                    }
                }
                items = total;
            }
        } catch (Throwable failure) {
            listError = failure.getClass()
                .getSimpleName();
            SccLog.warning(
                SccLog.Part.STORAGE,
                "SccReport.listNetwork",
                "Could not list a network during the report",
                failure,
                SccLog.Context.at(
                    view.world() == null ? 0
                        : view.world()
                            .dimension(),
                    0,
                    0,
                    0)
                    .network(view));
        }
        out.append("  network=")
            .append(key == null || key.isEmpty() ? SccStory.nameOf(view) : key)
            .append(" dim=")
            .append(
                view.world() == null ? 0
                    : view.world()
                        .dimension())
            .append(" nodes=")
            .append(nodes)
            .append(" storages=")
            .append(storages)
            .append(" broken=")
            .append(broken)
            .append(" unloaded=")
            .append(unloaded)
            .append(" refused=")
            .append(refused)
            .append(" kinds=")
            .append(kinds)
            .append(" items=")
            .append(items)
            .append(" asleep=")
            .append(
                view.asleep()
                    .size());
        if (!listError.isEmpty()) {
            out.append(" listError=")
                .append(listError);
        }
        out.append('\n');
        List<String> story = SccStory.lines(view);
        for (String line : story) {
            out.append("    event ")
                .append(line)
                .append('\n');
        }
    }

    private static void appendJob(StringBuilder out, ProcessingOrderJob job) {
        if (job == null) {
            out.append("  order unknown\n");
            return;
        }
        String reason = job.message();
        if (reason == null || reason.isEmpty()) {
            if (job.state() == ProcessingOrderJob.State.RUNNING && job.isWaitingForMachine()) {
                reason = "WAITING_MACHINE";
            } else if (job.engine() != null) {
                reason = job.engine()
                    .status()
                    .name();
            } else {
                reason = job.state()
                    .name();
            }
        }
        if (reason != null && reason.startsWith("scc.")) {
            reason = reason.replace('\u001f', ' ');
        }
        String target = job.target() == null ? "-" : String.valueOf(job.target());
        if (target.length() > 120) {
            target = target.substring(0, 120);
        }
        out.append("  order=")
            .append(job.id())
            .append(" state=")
            .append(job.state())
            .append(" target=")
            .append(target)
            .append(" amount=")
            .append(job.amount())
            .append(" delivered=")
            .append(job.delivered())
            .append(" waiting=")
            .append(job.isWaitingForMachine())
            .append(" step=")
            .append(job.stepIndex())
            .append(" reason=")
            .append(reason == null || reason.isEmpty() ? "-" : reason)
            .append('\n');
    }

    private static void appendStories(StringBuilder out, Data data) {
        out.append("\nLast events:\n");
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (NetworkView view : data.networks) {
            if (!seen.add(view)) {
                continue;
            }
            List<String> lines = SccStory.lines(view);
            if (lines.isEmpty()) {
                continue;
            }
            out.append("  network ")
                .append(WorldOrderHost.networkKeyOf(view))
                .append(":\n");
            for (String line : lines) {
                out.append("    ")
                    .append(line)
                    .append('\n');
            }
        }
        for (ProcessingOrderJob job : data.jobs) {
            String key = job.networkKey();
            if (key == null || key.isEmpty() || !seen.add(key)) {
                continue;
            }
            List<String> lines = SccStory.lines(key);
            if (lines.isEmpty()) {
                continue;
            }
            out.append("  network ")
                .append(key)
                .append(":\n");
            for (String line : lines) {
                out.append("    ")
                    .append(line)
                    .append('\n');
            }
        }
    }

    private static void appendFaults(StringBuilder out) {
        out.append("\nLast different faults (at most ")
            .append(LAST_FAULTS)
            .append(", total counted=")
            .append(SccLog.faultCount())
            .append("):\n");
        List<SccLog.FaultInfo> faults = SccLog.recentFaults(LAST_FAULTS);
        if (faults.isEmpty()) {
            out.append("  none\n");
            return;
        }
        for (SccLog.FaultInfo fault : faults) {
            out.append("  count=")
                .append(fault.total())
                .append(" level=")
                .append(
                    fault.level()
                        .name())
                .append(" part=")
                .append(
                    fault.part()
                        .id())
                .append(" place=")
                .append(fault.place())
                .append(" error=")
                .append(fault.errorClass())
                .append(" dim=")
                .append(fault.dimension())
                .append(" pos=")
                .append(fault.x())
                .append(',')
                .append(fault.y())
                .append(',')
                .append(fault.z())
                .append(" message=")
                .append(fault.message())
                .append('\n');
        }
    }

    private static String safeMinecraft() {
        try {
            String value = Loader.instance()
                .getMCVersionString();
            return value == null || value.isEmpty() ? "unknown" : value;
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static String safeForge() {
        try {
            String value = ForgeVersion.getVersion();
            return value == null || value.isEmpty() ? "unknown" : value;
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static String safeGregTech() {
        try {
            Loader loader = Loader.instance();
            Map<String, ModContainer> indexed = loader == null ? null : loader.getIndexedModList();
            if (indexed == null) {
                return "not loaded";
            }
            ModContainer mod = indexed.get("gregtech");
            if (mod == null) {
                return "not loaded";
            }
            String version = mod.getVersion();
            if (version == null || version.isEmpty()) {
                version = mod.getDisplayVersion();
            }
            return version == null || version.isEmpty() ? "unknown" : version;
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static String formatMillis(long nanos) {
        return String.format(Locale.ROOT, "%.3f", Double.valueOf(nanos / 1_000_000.0D));
    }

    public static Result writeNowForTests(Data data, File folder) {
        return runNow(data, folder);
    }
}
