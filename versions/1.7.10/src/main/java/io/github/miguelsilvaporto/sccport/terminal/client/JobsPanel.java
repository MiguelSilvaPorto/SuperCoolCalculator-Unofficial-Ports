/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Running jobs window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * client/screen/JobsPanel.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SccIcons;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobsPanelLayout;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** The modal Running jobs list and detail page. */
@SideOnly(Side.CLIENT)
public final class JobsPanel {

    private static final int PAUSED_COLOR = 0xFF8B96AB;
    private static final long POLL_MS = 1000L;
    private static long testNow = Long.MIN_VALUE;
    private static JobsPanel active;

    private static final class Miss {

        final ItemKey item;
        final long need;
        final long have;

        Miss(ItemKey item, long need, long have) {
            this.item = item;
            this.need = need;
            this.have = have;
        }

        String text() {
            return JobStrip.missingLine(need, item, have);
        }
    }

    private static final class Job {

        final long id;
        final JobSource source;
        final ItemKey item;
        final long count;
        final String state;
        final int step;
        final int steps;
        final String owner;
        final long born;
        final boolean paused;
        final boolean queued;
        final int order;
        final int queuePosition;
        final float progress;
        final String eta;
        final String hint;
        final List<Miss> missing;
        final ItemKey stepItem;
        final long stepDone;
        final long stepCrafts;
        final String machine;
        final long parent;
        final String parentName;

        Job(long id, JobSource source, ItemKey item, long count, String state, int step, int steps, String owner,
            long born, boolean paused, boolean queued, int order, int queuePosition, float progress, String eta,
            String hint, List<Miss> missing, ItemKey stepItem, long stepDone, long stepCrafts, String machine,
            long parent, String parentName) {
            this.id = id;
            this.source = source == null ? JobSource.PROCESSING : source;
            this.item = item;
            this.count = count;
            this.state = state == null ? "start" : state;
            this.step = step;
            this.steps = steps;
            this.owner = owner == null ? "" : owner;
            this.born = born;
            this.paused = paused;
            this.queued = queued;
            this.order = order;
            this.queuePosition = queuePosition;
            this.progress = progress;
            this.eta = eta == null ? "" : eta;
            this.hint = hint == null ? "" : hint;
            this.missing = missing == null ? Collections.<Miss>emptyList() : missing;
            this.stepItem = stepItem;
            this.stepDone = stepDone;
            this.stepCrafts = stepCrafts;
            this.machine = machine == null ? "" : machine;
            this.parent = parent;
            this.parentName = parentName == null ? "" : parentName;
        }
    }

    private static final class DMachine {

        final char kind;
        final String block;
        final String dim;
        final int x;
        final int y;
        final int z;
        final boolean hasPos;
        final int lage;

        DMachine(char kind, String block, String dim, int x, int y, int z, boolean hasPos, int lage) {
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

    private static final class DStep {

        final int index;
        final ItemKey out;
        final int perRun;
        final long crafts;
        final long done;
        final String type;
        final char status;
        final List<DMachine> machines = new ArrayList<DMachine>();
        final List<Miss> missing = new ArrayList<Miss>();

        DStep(int index, ItemKey out, int perRun, long crafts, long done, String type, char status) {
            this.index = index;
            this.out = out;
            this.perRun = perRun;
            this.crafts = crafts;
            this.done = done;
            this.type = type == null ? "" : type;
            this.status = status;
        }
    }

    private static final class Detail {

        long id;
        JobSource source;
        ItemKey item;
        long count;
        String state = "start";
        int step;
        int steps;
        boolean online = true;
        int speed;
        String why = "";
        String owner = "";
        boolean gone;
        final List<DStep> rows = new ArrayList<DStep>();
        final List<Miss> inMachine = new ArrayList<Miss>();
        final List<Miss> stock = new ArrayList<Miss>();
        long made;
        long madeOf;
        boolean released;
    }

    private static final class Hit {

        final int x0;
        final int y0;
        final int x1;
        final int y1;
        final Runnable action;
        final String tip;

        Hit(int x0, int y0, int x1, int y1, Runnable action, String tip) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.action = action == null ? new Runnable() {

                @Override
                public void run() {}
            } : action;
            this.tip = tip == null ? "" : tip;
        }

        boolean over(double mouseX, double mouseY) {
            return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
        }
    }

    private final List<Job> jobs = new ArrayList<Job>();
    private final List<Job> shown = new ArrayList<Job>();
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<SccButton> detailButtons = new ArrayList<SccButton>();
    private final List<Hit> hits = new ArrayList<Hit>();
    private final List<Hit> links = new ArrayList<Hit>();
    private Detail detail;
    private boolean open;
    private int x;
    private int y;
    private int w = JobsPanelLayout.MIN_W;
    private int h = JobsPanelLayout.MIN_H;
    private int scroll;
    private int detailScroll;
    private int detailHeight;
    private static int sort;
    private static boolean onlyWaiting;
    private long detailId;
    private JobSource detailSource;
    private byte via = JobDetailRequestMessage.VIA_TERMINAL;
    private int posX;
    private int posY;
    private int posZ;
    private int hash;
    private long askedAt;
    private boolean answered;
    private boolean known;
    private String titleText = "";
    private int speedPercent;
    private Runnable onStop;
    private Runnable onClose;
    private boolean archived;
    private int screenWidth;
    private int screenHeight;

    public void setSpeedPercent(int value) {
        speedPercent = Math.max(0, value);
    }

    public void setSource(byte via, int x, int y, int z) {
        this.via = via;
        this.posX = x;
        this.posY = y;
        this.posZ = z;
    }

    public byte sourceVia() {
        return via;
    }

    public int sourceX() {
        return posX;
    }

    public int sourceY() {
        return posY;
    }

    public int sourceZ() {
        return posZ;
    }

    public void setOnClose(Runnable action) {
        onClose = action;
    }

    public boolean isOpen() {
        return open;
    }

    public void open(int centerX, int centerY, Runnable onStop) {
        open(centerX, centerY, onStop, null);
    }

    void open(int centerX, int centerY, Runnable onStop, String knownOverview) {
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        open(centerX, centerY, onStop, knownOverview, resolution.getScaledWidth(), resolution.getScaledHeight());
    }

    void open(int centerX, int centerY, Runnable onStop, String knownOverview, int screenWidth, int screenHeight) {
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        w = JobsPanelLayout.panelWidth(screenWidth);
        h = JobsPanelLayout.panelHeight(screenHeight);
        x = Math.max(2, Math.min(screenWidth - w - 2, centerX - w / 2));
        y = Math.max(2, Math.min(screenHeight - h - 2, centerY - h / 2));
        open = true;
        scroll = 0;
        detail = null;
        detailId = 0L;
        detailSource = null;
        this.onStop = onStop;
        hash = 0;
        askedAt = 0L;
        answered = false;
        known = false;
        archived = false;
        titleText = tr("scc.gui.jobs.title");
        active = this;
        if (knownOverview != null) {
            readOverview(knownOverview);
            known = true;
        }
        buildButtons();
    }

    static void setNowForTests(long millis) {
        testNow = millis;
    }

    private static long now() {
        return testNow == Long.MIN_VALUE ? System.currentTimeMillis() : testNow;
    }

    int shownCount() {
        return shown.size();
    }

    int jobCount() {
        return jobs.size();
    }

    boolean hasAnswer() {
        return answered;
    }

    int shownIndexOf(long id) {
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).id == id) {
                return i;
            }
        }
        return -1;
    }

    String emptyListKey() {
        if (!known) {
            return "scc.gui.jobs.loading";
        }
        return onlyWaiting && !jobs.isEmpty() ? "scc.gui.jobs.none.waiting" : "scc.gui.jobs.none";
    }

    List<String> shownStatuses() {
        List<String> result = new ArrayList<String>();
        for (Job job : shown) {
            result.add(statusText(job));
        }
        return result;
    }

    public void close() {
        if (!open) {
            return;
        }
        open = false;
        jobs.clear();
        shown.clear();
        detail = null;
        detailId = 0L;
        detailSource = null;
        if (active == this) {
            active = null;
        }
        Runnable callback = onClose;
        if (callback != null) {
            callback.run();
        }
    }

    private static String tr(String key, Object... args) {
        try {
            return I18n.format(key, args);
        } catch (RuntimeException e) {
            return key;
        }
    }

    private Job jobById(long id, JobSource source) {
        if (id == 0L) {
            return null;
        }
        for (Job job : jobs) {
            if (job.id == id && (source == null || job.source == source)) {
                return job;
            }
        }
        for (Job job : jobs) {
            if (job.id == id) {
                return job;
            }
        }
        return null;
    }

    private void buildButtons() {
        buttons.clear();
        detailButtons.clear();
        Job selected = jobById(detailId, detailSource);
        boolean paused = selected != null && selected.paused;
        boolean sound = true;
        try {
            sound = TerminalClientConfig.get()
                .isJobSound();
        } catch (Throwable ignored) {
            sound = true;
        }
        JobsPanelLayout.Text text = new JobsPanelLayout.Text() {

            @Override
            public String text(String key, Object... args) {
                return tr(key, args);
            }
        };
        List<JobsPanelLayout.Button> layout = JobsPanelLayout
            .buttons(text, x, y, w, h, onStop != null, detailId != 0L, paused, sort, sound);
        for (final JobsPanelLayout.Button spec : layout) {
            if (detailId != 0L && (archived || selected == null)
                && ("pause".equals(spec.id) || "cancel".equals(spec.id))) {
                continue;
            }
            final SccButton button = new SccButton(spec.label, new Runnable() {

                @Override
                public void run() {
                    action(spec.id);
                }
            }).bounds(spec.x, spec.y, spec.width, spec.height)
                .icon(spec.icon, "sound".equals(spec.id) ? sound : true);
            if (spec.tip != null && !spec.tip.isEmpty()) {
                button.tipLines(Collections.singletonList(EnumChatFormatting.GRAY + spec.tip));
            }
            if ("sound".equals(spec.id)) {
                button.selected(sound);
            }
            if ("filter".equals(spec.id)) {
                button.selected(onlyWaiting);
            }
            if ("stop".equals(spec.id) || "sound".equals(spec.id)
                || "close".equals(spec.id)
                || "sort".equals(spec.id)
                || "filter".equals(spec.id)) {
                buttons.add(button);
            } else {
                detailButtons.add(button);
            }
        }
    }

    private void action(String id) {
        if ("stop".equals(id)) {
            if (onStop != null) {
                onStop.run();
            }
            jobs.clear();
            rebuildShown();
            scroll = 0;
            askedAt = now();
        } else if ("sound".equals(id)) {
            boolean next = !TerminalClientConfig.get()
                .isJobSound();
            TerminalClientConfig.get()
                .setJobSound(next);
            TerminalClientConfig.save();
            buildButtons();
        } else if ("close".equals(id)) {
            close();
        } else if ("sort".equals(id)) {
            sort = (sort + 1) % 3;
            rebuildShown();
            buildButtons();
        } else if ("filter".equals(id)) {
            onlyWaiting = !onlyWaiting;
            scroll = 0;
            rebuildShown();
            buildButtons();
        } else if ("back".equals(id)) {
            back();
        } else if ("pause".equals(id)) {
            act(detailId, detailSource, JobDetailRequestMessage.OP_PAUSE);
        } else if ("cancel".equals(id)) {
            long idValue = detailId;
            JobSource source = detailSource;
            act(idValue, source, JobDetailRequestMessage.OP_CANCEL);
            back();
        }
    }

    private List<SccButton> visibleButtons() {
        List<SccButton> result = new ArrayList<SccButton>();
        for (SccButton button : buttons) {
            if (detailId == 0L || button.getY() >= y + JobsPanelLayout.TOP) {
                result.add(button);
            }
        }
        if (detailId != 0L) {
            result.addAll(detailButtons);
        }
        return result;
    }

    public void showFinished(long job, JobSource source) {
        archived = true;
        detailId = job;
        detailSource = source;
        detail = null;
        detailScroll = 0;
        hash = 0;
        askedAt = 0L;
        buildButtons();
        askCurrent();
    }

    private void back() {
        if (archived) {
            close();
            return;
        }
        detail = null;
        detailId = 0L;
        detailSource = null;
        detailScroll = 0;
        hash = 0;
        askedAt = 0L;
        buildButtons();
        askCurrent();
    }

    private void openDetail(long job, JobSource source) {
        detailId = job;
        detailSource = source;
        detail = null;
        detailScroll = 0;
        hash = 0;
        askedAt = 0L;
        buildButtons();
        askCurrent();
    }

    private void act(long job, JobSource source, byte op) {
        if (job == 0L) {
            return;
        }
        askedAt = now();
        if (via == JobDetailRequestMessage.VIA_TOAST) {
            return;
        }
        JobDetailsClient.requestDetail(posX, posY, posZ, job, source, op, 0);
    }

    private void askCurrent() {
        askedAt = now();
        long job = detailId != 0L ? detailId : 0L;
        JobSource source = detailId != 0L ? detailSource : null;
        int requestHash = detailId != 0L ? hash : this.hash;
        if (via == JobDetailRequestMessage.VIA_TOAST) {
            JobDetailsClient.requestToast(posX, posY, posZ, job, source, requestHash);
        } else {
            JobDetailsClient.requestDetail(posX, posY, posZ, job, source, JobDetailRequestMessage.OP_ASK, requestHash);
        }
    }

    public void accept(JobDetailResponseMessage message, String overview, String detailText) {
        if (message == null || !open) {
            return;
        }
        if (message.getVia() != via || message.getX() != posX || message.getY() != posY || message.getZ() != posZ) {
            return;
        }
        answered = true;
        known = true;
        hash = message.getHash();
        readOverview(overview);
        if (detailId != 0L && message.getJob() == detailId && detailText != null && !detailText.isEmpty()) {
            readDetail(detailText);
        }
        buildButtons();
    }

    public void refresh(boolean terminalOpen) {
        if (!open) {
            return;
        }
        if (now() - askedAt >= POLL_MS) {
            askCurrent();
        }
    }

    private static ItemKey decode(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return null;
        }
        try {
            return TerminalItemCodec.decodeKey(encoded);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void readOverview(String overview) {
        jobs.clear();
        String[] jobLine = null;
        String etaText = "";
        String why = "";
        ItemKey stepItem = null;
        long stepDone = 0L;
        long stepCrafts = 0L;
        String stepType = "";
        List<Miss> missing = new ArrayList<Miss>();
        int order = 0;
        int nextQueued = 1;
        if (overview != null) {
            for (String line : overview.split("\n")) {
                String[] parts = line.split("\\|", -1);
                if (parts.length == 0) {
                    continue;
                }
                if ("job".equals(parts[0])) {
                    if (jobLine != null) {
                        addRunning(jobLine, etaText, why, stepItem, stepDone, stepCrafts, stepType, missing, order++);
                    }
                    jobLine = parts;
                    etaText = "";
                    why = "";
                    stepItem = null;
                    stepDone = 0L;
                    stepCrafts = 0L;
                    stepType = "";
                    missing = new ArrayList<Miss>();
                } else if ("eta".equals(parts[0])) {
                    etaText = line.length() > 4 ? line.substring(4) : "";
                } else if ("why".equals(parts[0])) {
                    why = parts.length >= 2 ? parts[1] : "";
                } else if ("step".equals(parts[0])) {
                    if (parts.length >= 6) {
                        stepItem = decode(parts[1]);
                        stepCrafts = parse(parts[3]);
                        stepDone = parse(parts[4]);
                        stepType = parts[5];
                    }
                } else if ("miss".equals(parts[0])) {
                    if (parts.length >= 4) {
                        ItemKey key = decode(parts[1]);
                        if (key != null) {
                            missing.add(new Miss(key, parse(parts[2]), parse(parts[3])));
                        }
                    }
                } else if ("q".equals(parts[0])) {
                    if (parts.length >= 4) {
                        ItemKey key = decode(parts[1]);
                        if (key != null) {
                            boolean paused = parts.length > 6 && "1".equals(parts[6]);
                            JobSource source = sourceAt(parts, 8);
                            int queuePlace = parts.length > 10 ? (int) parse(parts[10]) : nextQueued;
                            nextQueued++;
                            if (queuePlace <= 0) {
                                queuePlace = nextQueued - 1;
                            }
                            jobs.add(
                                new Job(
                                    parse(parts[3]),
                                    source,
                                    key,
                                    parse(parts[2]),
                                    paused ? "paused" : "queued",
                                    0,
                                    0,
                                    parts.length > 4 ? parts[4] : "",
                                    parts.length > 5 ? parse(parts[5]) : 0L,
                                    paused,
                                    true,
                                    order++,
                                    queuePlace,
                                    0.0F,
                                    "",
                                    "",
                                    Collections.<Miss>emptyList(),
                                    null,
                                    0L,
                                    0L,
                                    "",
                                    0L,
                                    ""));
                        }
                    }
                }
            }
        }
        if (jobLine != null) {
            addRunning(jobLine, etaText, why, stepItem, stepDone, stepCrafts, stepType, missing, order);
        }
        rebuildShown();
        if (detail != null && jobById(detailId, detailSource) == null && !jobs.isEmpty()) {
            detail.gone = true;
        }
    }

    private static JobSource sourceAt(String[] parts, int index) {
        if (parts.length > index) {
            int code = (int) parse(parts[index]);
            JobSource source = JobSource.byCode(code);
            if (source != null) {
                return source;
            }
        }
        return JobSource.PROCESSING;
    }

    private void addRunning(String[] parts, String eta, String hint, ItemKey stepItem, long stepDone, long stepCrafts,
        String machine, List<Miss> missing, int order) {
        if (parts.length < 6) {
            return;
        }
        ItemKey item = decode(parts[1]);
        if (item == null) {
            return;
        }
        int step = (int) parse(parts[3]);
        int steps = (int) parse(parts[4]);
        boolean paused = parts.length > 9 && "1".equals(parts[9]);
        String state = paused ? "paused" : (parts[5] == null || parts[5].isEmpty() ? "start" : parts[5]);
        float stepFraction = stepCrafts > 0L ? Math.min(1.0F, (float) stepDone / (float) stepCrafts) : 0.0F;
        float progress = steps > 0
            ? Math.min(1.0F, Math.max(0.0F, (Math.max(0, step - 1) + stepFraction) / (float) steps))
            : 0.0F;
        JobSource source = sourceAt(parts, 14);
        String parentName = "";
        if (parts.length >= 13 && !parts[11].isEmpty()) {
            ItemKey parentItem = decode(parts[11]);
            if (parentItem != null) {
                parentName = TerminalNumbers.grouped(parse(parts[12])) + "x " + displayName(parentItem);
            }
        }
        jobs.add(
            new Job(
                parts.length > 6 ? parse(parts[6]) : 0L,
                source,
                item,
                parse(parts[2]),
                state,
                step,
                steps,
                parts.length > 7 ? parts[7] : "",
                parts.length > 8 ? parse(parts[8]) : 0L,
                paused,
                false,
                order,
                0,
                progress,
                eta,
                hint,
                missing,
                stepItem,
                stepDone,
                stepCrafts,
                machine,
                parts.length > 10 ? parse(parts[10]) : 0L,
                parentName));
    }

    private static String displayName(ItemKey item) {
        if (item == null || item.getItem() == null) {
            return "?";
        }
        try {
            return item.toStack(1)
                .getDisplayName();
        } catch (RuntimeException e) {
            return String.valueOf(
                item.getItem()
                    .getUnlocalizedName());
        }
    }

    private void rebuildShown() {
        shown.clear();
        for (Job job : jobs) {
            if (!onlyWaiting || waiting(job)) {
                shown.add(job);
            }
        }
        final Comparator<Job> base = new Comparator<Job>() {

            @Override
            public int compare(Job first, Job second) {
                int byBorn = Long.compare(first.born, second.born);
                return byBorn != 0 ? byBorn : Integer.compare(first.order, second.order);
            }
        };
        if (sort == 0) {
            Collections.sort(shown, Collections.reverseOrder(base));
        } else if (sort == 1) {
            Collections.sort(shown, base);
        } else {
            Collections.sort(shown, new Comparator<Job>() {

                @Override
                public int compare(Job first, Job second) {
                    int rank = Integer.compare(rank(first), rank(second));
                    return rank != 0 ? rank : base.compare(first, second);
                }
            });
        }
        int max = Math.max(0, listHeight() - (h - JobsPanelLayout.TOP - JobsPanelLayout.BOTTOM));
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private boolean waiting(Job job) {
        return job.queued || job.paused || colorOf(job) != SccGui.GOOD;
    }

    private int rank(Job job) {
        if (job.queued) {
            return 4;
        }
        if (job.paused) {
            return 3;
        }
        int color = colorOf(job);
        return color == SccGui.BAD ? 0 : (color == SccGui.WARN ? 1 : 2);
    }

    private boolean blockedNow(Job job) {
        if (job.queued) {
            return false;
        }
        if (job.paused) {
            return true;
        }
        int color = colorOf(job);
        return color == SccGui.BAD || color == SccGui.WARN && !"machinefull".equals(job.state);
    }

    private String blockReason(Job job) {
        if (job.paused) {
            return tr("scc.gui.jobs.st.paused");
        }
        if (job.eta.startsWith("w|nopower")) {
            return tr("scc.gui.jobs.eta.nopower");
        }
        return tr("scc.msg.job.reason." + (job.state.isEmpty() ? "start" : job.state));
    }

    private static int colorOf(String state) {
        if (state == null) {
            return SccGui.GOOD;
        }
        if ("missing".equals(state) || "nomachine".equals(state)
            || "nocrafter".equals(state)
            || "recipe".equals(state)
            || "nomatch".equals(state)
            || "empty".equals(state)
            || "nofuel".equals(state)
            || "nocpu".equals(state)
            || "storagefull".equals(state)
            || "stalled".equals(state)
            || "locked".equals(state)
            || "noaccess".equals(state)
            || "failed".equals(state)) {
            return SccGui.BAD;
        }
        if ("machinefull".equals(state) || "redstonewait".equals(state)
            || "flowwait".equals(state)
            || "returning".equals(state)
            || "cancelling".equals(state)
            || "nopower".equals(state)) {
            return SccGui.WARN;
        }
        if ("paused".equals(state)) {
            return PAUSED_COLOR;
        }
        if ("queued".equals(state)) {
            return SccGui.MUTED;
        }
        return SccGui.GOOD;
    }

    private int colorOf(Job job) {
        if (job.paused) {
            return PAUSED_COLOR;
        }
        if (job.queued) {
            return SccGui.MUTED;
        }
        if (job.eta.startsWith("w|nopower")) {
            return SccGui.BAD;
        }
        return colorOf(job.state);
    }

    private String iconOf(Job job) {
        if (job.paused) {
            return "";
        }
        if (job.queued) {
            return "clock";
        }
        if (job.eta.startsWith("w|nopower")) {
            return "energy";
        }
        int color = colorOf(job);
        if (color == SccGui.BAD) {
            return "warning";
        }
        return color == SccGui.WARN ? "clock" : "play";
    }

    private String statusText(Job job) {
        if (job.paused) {
            return tr("scc.gui.jobs.st.paused");
        }
        if (job.queued) {
            return tr("scc.gui.jobs.st.queued", Integer.valueOf(job.queuePosition));
        }
        if (job.eta.startsWith("w|nopower")) {
            return tr("scc.gui.jobs.eta.nopower");
        }
        if ("missing".equals(job.state) && !job.missing.isEmpty()) {
            Miss miss = job.missing.get(0);
            String name = displayName(miss.item);
            return job.missing.size() > 1
                ? tr("scc.gui.jobs.st.missing.more", name, Integer.valueOf(job.missing.size() - 1))
                : tr("scc.gui.jobs.st.missing", name);
        }
        if (colorOf(job.state) == SccGui.GOOD && job.stepItem != null) {
            return tr(
                "scc.gui.jobs.st.run",
                displayName(job.stepItem),
                ClientLanguage.grouped(job.stepDone),
                ClientLanguage.grouped(job.stepCrafts));
        }
        return tr("scc.msg.job.reason." + (job.state.isEmpty() ? "start" : job.state));
    }

    private int listHeight() {
        return shown.size() * JobsPanelLayout.ROW_H;
    }

    public void render(FontRenderer font, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        if (!open) {
            return;
        }
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 0.0F, 400.0F);
        try {
            SccGui.rect(0, 0, screenWidth, screenHeight, SccGui.MODAL_VEIL);
            SccGui.panel(x, y, w, h, SccGui.BG);
            SccGui.header(x + 1, y + 1, w - 2, 14);
            StarFx.frame(x, y, w, h, SccGui.ACCENT & 0xFFFFFF);
            hits.clear();
            links.clear();
            if (detailId != 0L) {
                renderDetail(font, mouseX, mouseY);
            } else {
                renderList(font, mouseX, mouseY);
            }
            List<SccButton> visible = visibleButtons();
            SccButton.renderAll(visible, font, mouseX, mouseY);
            renderTips(font, visible, mouseX, mouseY);
        } finally {
            GL11.glPopMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void renderTips(FontRenderer font, List<SccButton> visible, int mouseX, int mouseY) {
        List<String> buttonTip = SccButton.tooltipAt(visible, mouseX, mouseY);
        if (buttonTip != null && !buttonTip.isEmpty()) {
            SccGui.tooltip(font, buttonTip, mouseX, mouseY, screenWidth, screenHeight);
            return;
        }
        for (Hit hit : hits) {
            if (hit.over(mouseX, mouseY) && !hit.tip.isEmpty()) {
                List<String> lines = new ArrayList<String>();
                for (String part : hit.tip.split("\n")) {
                    lines.add(part);
                }
                SccGui.tooltip(font, lines, mouseX, mouseY, screenWidth, screenHeight);
                return;
            }
        }
    }

    private void enableScissor(int left, int top, int right, int bottom) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayHeight <= 0) {
            return;
        }
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(
            left * scale,
            mc.displayHeight - bottom * scale,
            Math.max(0, right - left) * scale,
            Math.max(0, bottom - top) * scale);
    }

    private void disableScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    private void drawString(FontRenderer font, String text, int x, int y, int color) {
        if (text != null && !text.isEmpty()) {
            font.drawString(text, x, y, color);
        }
    }

    private void drawItem(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        RenderItem itemRender = RenderItem.getInstance();
        Minecraft mc = Minecraft.getMinecraft();
        if (itemRender == null || mc == null) {
            return;
        }
        SccGui.item(itemRender, fontRenderer(), mc.getTextureManager(), stack, x, y);
    }

    private static FontRenderer fontRenderer() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc == null ? null : mc.fontRenderer;
    }

    private void smallItem(ItemKey key, int x, int y) {
        if (key == null) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0F);
        GL11.glScalef(0.5F, 0.5F, 1.0F);
        drawItem(key.toStack(1), 0, 0);
        GL11.glPopMatrix();
    }

    private void renderList(FontRenderer font, int mouseX, int mouseY) {
        drawString(font, titleText, x + 6, y + 4, SccGui.ACCENT);
        int running = 0;
        int blocked = 0;
        int queued = 0;
        for (Job job : jobs) {
            if (job.queued) {
                queued++;
            } else if (blockedNow(job)) {
                blocked++;
            } else {
                running++;
            }
        }
        String summary = tr(
            "scc.gui.jobs.summary3",
            Integer.valueOf(running),
            Integer.valueOf(blocked),
            Integer.valueOf(queued));
        if (speedPercent > 0) {
            summary = summary + "   " + tr("scc.gui.jobs.speed", Integer.valueOf(speedPercent));
        }
        int titleWidth = font.getStringWidth(titleText);
        int room = Math.max(0, w - titleWidth - 18);
        String shownSummary = font.trimStringToWidth(summary, room);
        font.drawString(shownSummary, x + w - 8 - font.getStringWidth(shownSummary), y + 4, SccGui.MUTED);
        int listTop = y + JobsPanelLayout.TOP;
        int listBottom = y + h - JobsPanelLayout.BOTTOM;
        enableScissor(x + 2, listTop, x + w - 2, listBottom);
        try {
            int rowY = listTop - scroll;
            boolean inside = mouseX >= x && mouseX < x + w && mouseY >= listTop && mouseY < listBottom;
            for (Job job : shown) {
                if (rowY + JobsPanelLayout.ROW_H >= listTop && rowY <= listBottom) {
                    renderRow(font, job, rowY, mouseX, mouseY, inside);
                }
                rowY += JobsPanelLayout.ROW_H;
            }
            if (shown.isEmpty()) {
                String text = tr(emptyListKey());
                StarFx.emptyState(
                    font,
                    x,
                    listTop,
                    w,
                    Math.min(listBottom - listTop, 120),
                    text,
                    SccGui.ACCENT & 0xFFFFFF);
            }
        } finally {
            disableScissor();
        }
        scrollbar(listTop, listBottom, listHeight(), scroll);
    }

    private void scrollbar(int top, int bottom, int contentHeight, int offset) {
        int height = bottom - top;
        if (contentHeight > height) {
            int thumb = Math.max(12, height * height / contentHeight);
            int thumbY = top + (height - thumb) * offset / Math.max(1, contentHeight - height);
            SccGui.rect(x + w - 6, top, x + w - 3, bottom, SccGui.SCROLL_TRACK);
            SccGui.rect(x + w - 6, thumbY, x + w - 3, thumbY + thumb, SccGui.SCROLL_THUMB);
        }
    }

    private int[] rowOps(Job job) {
        return job.queued ? new int[] { 3, 4, 2, 1 } : new int[] { 2, 1 };
    }

    private int rowButtonsX(Job job) {
        return x + w - 14 - (job.id == 0L ? 0 : rowOps(job).length * 14);
    }

    private void renderRow(FontRenderer font, Job job, int rowY, int mouseX, int mouseY, boolean inside) {
        int left = x + 6;
        int right = x + w - 9;
        int bottom = rowY + JobsPanelLayout.ROW_H - 3;
        boolean hover = inside && mouseX >= left && mouseX < right && mouseY >= rowY && mouseY < bottom;
        int buttonsX = rowButtonsX(job);
        boolean rowHover = hover && mouseX < buttonsX;
        SccGui.rect(left, rowY, right, bottom, SccGui.PANEL);
        if (hover) {
            SccGui.rect(left, rowY, right, bottom, SccGui.ROW_HOVER);
        }
        SccGui.outline(left, rowY, right - left, bottom - rowY, rowHover ? SccGui.ACCENT : SccGui.BORDER);
        int color = colorOf(job);
        int bar = color;
        if (color == SccGui.BAD) {
            float pulse = 0.55F + 0.45F * (float) Math.sin(System.currentTimeMillis() / 180.0);
            bar = (Math.round(pulse * 255.0F) << 24) | color & 0xFFFFFF;
        }
        SccGui.rect(left, rowY, left + 2, bottom, bar);
        SccGui.slot(left + 5, rowY + 4);
        drawItem(job.item.toStack(1), left + 6, rowY + 5);
        int textX = left + 28;
        int room = buttonsX - 6 - textX;
        final String eta = job.queued ? "" : etaShort(job);
        final int etaWidth = eta.isEmpty() ? 0 : font.getStringWidth(eta);
        final String title = ClientLanguage.grouped(job.count) + "x " + displayName(job.item);
        final int rowTextX = textX;
        final int rowRoom = room;
        final int rowColor = color;
        final String status = statusText(job);
        final String owner = job.owner == null || job.owner.isEmpty() || job.parent != 0L ? "" : job.owner;
        final int ownerWidth = owner.isEmpty() ? 0 : Math.min(font.getStringWidth(owner), room / 3);
        final int barRight = buttonsX - 34;
        SccGui.aboveItem(new Runnable() {

            @Override
            public void run() {
                drawString(
                    font,
                    font.trimStringToWidth(title, Math.max(0, rowRoom - etaWidth - 6)),
                    rowTextX,
                    rowY + 4,
                    SccGui.TEXT);
                if (etaWidth > 0) {
                    drawString(
                        font,
                        eta,
                        rowTextX + rowRoom - etaWidth,
                        rowY + 4,
                        JobStrip.etaTimed(job.eta) ? SccGui.ACCENT : SccGui.MUTED);
                }
                drawState(job, rowTextX, rowY + 14);
                drawString(
                    font,
                    font.trimStringToWidth(status, Math.max(0, rowRoom - 14 - ownerWidth - 6)),
                    rowTextX + 14,
                    rowY + 16,
                    rowColor);
                if (ownerWidth > 0) {
                    drawString(
                        font,
                        font.trimStringToWidth(owner, ownerWidth),
                        rowTextX + rowRoom - ownerWidth,
                        rowY + 16,
                        SccGui.MUTED);
                }
                if (!job.queued) {
                    StarFx.glassBar(
                        rowTextX,
                        rowY + 27,
                        Math.max(1, barRight - rowTextX),
                        5,
                        job.progress,
                        rowColor & 0xFFFFFF);
                    String percent = Math.round(job.progress * 100.0F) + "%";
                    drawString(font, percent, barRight + 4, rowY + 26, SccGui.MUTED);
                }
                renderRowButtons(font, job, rowY, mouseX, mouseY);
            }
        });
        if (rowHover) {
            List<String> tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.AQUA + title);
            if (!job.queued && job.steps > 0) {
                tip.add(
                    EnumChatFormatting.GRAY + tr(
                        "scc.gui.jobs.progress",
                        Integer.valueOf(job.step),
                        Integer.valueOf(job.steps),
                        tr("scc.msg.job.reason." + (job.state.isEmpty() ? "start" : job.state))));
            }
            if (!job.hint.isEmpty()) {
                tip.add(EnumChatFormatting.YELLOW + Localized.translate(job.hint));
            }
            for (Miss miss : job.missing) {
                tip.add(EnumChatFormatting.RED + miss.text());
            }
            tip.add(EnumChatFormatting.DARK_GRAY + tr("scc.gui.jobs.row.tip"));
            hits.add(new Hit(left, rowY, buttonsX, bottom, new Runnable() {

                @Override
                public void run() {
                    openDetail(job.id, job.source);
                }
            }, String.join("\n", tip)));
        }
    }

    private static String etaShort(Job job) {
        if (job.eta == null || job.eta.isEmpty() || job.eta.startsWith("w")) {
            return "";
        }
        String text = JobStrip.etaText(job.eta, job.state, job.hint);
        return text == null ? "" : text;
    }

    private void drawState(Job job, int x, int y) {
        String icon = iconOf(job);
        if (icon.isEmpty()) {
            pauseGlyph(x + 2, y + 2, PAUSED_COLOR);
        } else {
            SccIcons.draw(icon, x, y, 12, 12);
        }
    }

    private void pauseGlyph(int x, int y, int color) {
        SccGui.rect(x + 1, y, x + 4, y + 8, color);
        SccGui.rect(x + 5, y, x + 8, y + 8, color);
    }

    private void renderRowButtons(FontRenderer font, Job job, int rowY, int mouseX, int mouseY) {
        if (job.id == 0L) {
            return;
        }
        int[] ops = rowOps(job);
        int startX = rowButtonsX(job);
        int buttonY = rowY + 12;
        for (int i = 0; i < ops.length; i++) {
            int buttonX = startX + i * 14;
            boolean hover = mouseX >= buttonX && mouseX < buttonX + 12 && mouseY >= buttonY && mouseY < buttonY + 12;
            SccGui.rect(buttonX, buttonY, buttonX + 12, buttonY + 12, hover ? SccGui.ROW_BTN_HOVER : SccGui.ROW_BTN);
            SccGui.rect(buttonX, buttonY, buttonX + 12, buttonY + 1, SccGui.BORDER);
            int op = ops[i];
            String tip;
            if (op == 1) {
                font.drawString("x", buttonX + 4, buttonY + 2, hover ? SccGui.BAD_HOVER : SccGui.BAD);
                tip = tr(job.queued ? "scc.gui.jobs.unqueue.tip" : "scc.gui.jobs.cancel.tip");
            } else if (op == 2) {
                if (job.paused) {
                    font.drawString(">", buttonX + 4, buttonY + 2, hover ? SccGui.BTN_SEL_TEXT : SccGui.GOOD);
                    tip = tr("scc.gui.jobs.resume.tip");
                } else {
                    pauseGlyph(buttonX + 2, buttonY + 2, hover ? SccGui.BTN_SEL_TEXT : PAUSED_COLOR);
                    tip = tr("scc.gui.jobs.pause.tip");
                }
            } else {
                font.drawString(
                    op == 3 ? "^" : "v",
                    buttonX + 4,
                    buttonY + 2,
                    hover ? SccGui.BTN_SEL_TEXT : SccGui.TEXT);
                tip = tr(op == 3 ? "scc.gui.jobs.up.tip" : "scc.gui.jobs.down.tip");
            }
            if (hover) {
                hits.add(0, new Hit(buttonX, buttonY, buttonX + 12, buttonY + 12, new Runnable() {

                    @Override
                    public void run() {
                        act(job.id, job.source, (byte) op);
                    }
                }, tip));
            }
        }
    }

    private int section(FontRenderer font, String text, int left, int right, int y) {
        drawString(font, text, left, y + 2, SccGui.ACCENT);
        SccGui.rect(left + font.getStringWidth(text) + 4, y + 6, right, y + 7, SccGui.HEADER_LINE);
        return y + 13;
    }

    private int wrapped(FontRenderer font, String text, int left, int y, int width, int color) {
        if (text == null || text.isEmpty()) {
            return y;
        }
        for (Object line : font.listFormattedStringToWidth(text, Math.max(20, width))) {
            font.drawString(String.valueOf(line), left, y, color);
            y += 10;
        }
        return y;
    }

    private void renderDetail(FontRenderer font, int mouseX, int mouseY) {
        Job selected = jobById(detailId, detailSource);
        Detail current = detail;
        ItemKey key = current != null && current.item != null ? current.item
            : (selected == null ? null : selected.item);
        long count = current != null && current.item != null ? current.count : (selected == null ? 0L : selected.count);
        String heading = key == null ? titleText : ClientLanguage.grouped(count) + "x " + displayName(key);
        drawString(font, font.trimStringToWidth(heading, w - 16), x + 6, y + 4, SccGui.ACCENT);
        int top = y + JobsPanelLayout.TOP;
        int bottom = y + h - JobsPanelLayout.BOTTOM;
        if (current == null) {
            String message = tr(selected == null ? "scc.gui.jobs.detail.gone" : "scc.gui.jobs.detail.loading");
            font.drawString(message, x + (w - font.getStringWidth(message)) / 2, top + 20, SccGui.MUTED);
            return;
        }
        enableScissor(x + 2, top, x + w - 2, bottom);
        try {
            int cursor = top + 2 - detailScroll;
            int left = x + 8;
            int right = x + w - 10;
            String state = selected != null && selected.paused ? "paused" : current.state;
            int color = selected != null ? colorOf(selected) : colorOf(state);
            SccGui.rect(left - 2, cursor, right, cursor + 44, SccGui.PANEL);
            SccGui.rect(left - 2, cursor, left, cursor + 44, color);
            SccGui.slot(left + 3, cursor + 4);
            if (key != null) {
                drawItem(key.toStack(1), left + 4, cursor + 5);
            }
            final int headerY = cursor;
            final int textX = left + 26;
            final Job headerJob = selected;
            final String headerState = state;
            final int headerColor = color;
            SccGui.aboveItem(new Runnable() {

                @Override
                public void run() {
                    if (headerJob != null) {
                        drawState(headerJob, textX, headerY + 3);
                    }
                    String stateText = current.gone ? tr("scc.gui.jobs.detail.gone")
                        : (headerJob != null ? statusText(headerJob) : tr("scc.msg.job.reason." + headerState));
                    drawString(
                        font,
                        font.trimStringToWidth(stateText, right - textX - 20),
                        textX + 14,
                        headerY + 5,
                        headerColor);
                }
            });
            String stepText = tr(
                "scc.gui.jobs.detail.step",
                Integer.valueOf(current.step),
                Integer.valueOf(current.steps));
            final float progress = selected != null ? selected.progress : (archived ? finishedShare(current) : 0.0F);
            final int barRight = right - 40;
            SccGui.aboveItem(new Runnable() {

                @Override
                public void run() {
                    StarFx.glassBar(textX, headerY + 17, Math.max(1, barRight - textX), 6, progress, headerColor);
                    drawString(font, Math.round(progress * 100.0F) + "%", barRight + 4, headerY + 16, SccGui.MUTED);
                }
            });
            StringBuilder meta = new StringBuilder(stepText);
            String eta = selected == null ? null : JobStrip.etaText(selected.eta, selected.state, selected.hint);
            if (eta != null && !selected.eta.startsWith("w")) {
                meta.append("   ")
                    .append(eta);
            }
            meta.append("   ")
                .append(tr(current.online ? "scc.gui.jobs.detail.power.on" : "scc.gui.jobs.detail.power.off"));
            if (current.speed > 0) {
                meta.append("   ")
                    .append(tr("scc.gui.jobs.speed", Integer.valueOf(current.speed)));
            }
            String ownerName = selected != null && !selected.owner.isEmpty() ? selected.owner : current.owner;
            if (!ownerName.isEmpty()) {
                meta.append("   ")
                    .append(tr("scc.gui.jobs.detail.owner", ownerName));
            }
            drawString(font, font.trimStringToWidth(meta.toString(), right - textX), textX, cursor + 28, SccGui.TEXT);
            cursor += 48;
            if (!current.why.isEmpty()) {
                cursor = wrapped(font, Localized.translate(current.why), left, cursor, right - left, SccGui.WARN);
                cursor += 2;
            }
            if (current.made > 0L && !current.gone) {
                String ready = tr(
                    current.released ? "scc.gui.jobs.detail.ready" : "scc.gui.jobs.detail.ready.held",
                    ClientLanguage.grouped(current.made),
                    ClientLanguage.grouped(current.madeOf));
                cursor = wrapped(
                    font,
                    ready,
                    left,
                    cursor,
                    right - left,
                    current.released ? SccGui.GOOD : SccGui.MUTED);
                cursor += 2;
            }
            List<Job> branches = new ArrayList<Job>();
            for (Job other : jobs) {
                if (other.parent == detailId && other.id != detailId) {
                    branches.add(other);
                }
            }
            if (!branches.isEmpty()) {
                cursor = section(
                    font,
                    tr("scc.gui.jobs.detail.branches", Integer.valueOf(branches.size())),
                    left,
                    right,
                    cursor);
                for (final Job branch : branches) {
                    boolean hover = mouseX >= left && mouseX < right && mouseY >= cursor && mouseY < cursor + 11;
                    smallItem(branch.item, left + 2, cursor);
                    String etaShort = etaShort(branch);
                    String line = ClientLanguage.grouped(branch.count) + "x "
                        + displayName(branch.item)
                        + "  -  "
                        + statusText(branch);
                    int etaWidth = etaShort.isEmpty() ? 0 : font.getStringWidth(etaShort);
                    drawString(
                        font,
                        font.trimStringToWidth(line, right - left - 22 - etaWidth),
                        left + 14,
                        cursor + 1,
                        hover ? SccGui.TEXT : colorOf(branch));
                    if (etaWidth > 0) {
                        drawString(font, etaShort, right - etaWidth - 4, cursor + 1, SccGui.ACCENT);
                    }
                    hits.add(new Hit(left, cursor, right, cursor + 11, new Runnable() {

                        @Override
                        public void run() {
                            openDetail(branch.id, branch.source);
                        }
                    }, tr("scc.gui.jobs.detail.branch.tip")));
                    cursor += 11;
                }
                cursor += 2;
            }
            cursor = section(
                font,
                tr("scc.gui.jobs.detail.steps", Integer.valueOf(current.rows.size())),
                left,
                right,
                cursor);
            for (DStep step : current.rows) {
                cursor = renderStep(font, step, current, left, right, cursor, mouseX, mouseY);
            }
            if (!current.inMachine.isEmpty()) {
                cursor = section(font, tr("scc.gui.jobs.detail.inmachine"), left, right, cursor);
                for (Miss line : current.inMachine) {
                    smallItem(line.item, left + 2, cursor);
                    drawString(
                        font,
                        ClientLanguage.grouped(line.need) + "x " + displayName(line.item),
                        left + 14,
                        cursor + 1,
                        SccGui.TEXT);
                    cursor += 11;
                }
                cursor += 2;
            }
            if (!current.stock.isEmpty()) {
                cursor = section(font, tr("scc.gui.jobs.detail.stock"), left, right, cursor);
                for (Miss line : current.stock) {
                    boolean enough = line.have >= line.need;
                    smallItem(line.item, left + 2, cursor);
                    String name = displayName(line.item);
                    String amount = ClientLanguage.grouped(Math.min(line.have, line.need)) + " / "
                        + ClientLanguage.grouped(line.need);
                    int amountWidth = font.getStringWidth(amount);
                    drawString(
                        font,
                        enough ? "\u00a7aok" : "\u00a7cx",
                        left + 14,
                        cursor + 1,
                        enough ? SccGui.GOOD : SccGui.BAD);
                    drawString(
                        font,
                        font.trimStringToWidth(name, right - left - 40 - amountWidth),
                        left + 26,
                        cursor + 1,
                        SccGui.TEXT);
                    drawString(font, amount, right - amountWidth - 4, cursor + 1, enough ? SccGui.MUTED : SccGui.BAD);
                    cursor += 11;
                }
            }
            detailHeight = cursor + detailScroll - top + 4;
        } finally {
            disableScissor();
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.y1 <= top || hit.y0 >= bottom) {
                hits.remove(i);
            }
        }
        scrollbar(top, bottom, detailHeight, detailScroll);
    }

    private int renderStep(FontRenderer font, DStep step, Detail current, int left, int right, int cursor, int mouseX,
        int mouseY) {
        int color;
        switch (step.status) {
            case 'd':
                color = SccGui.GOOD;
                break;
            case 'r':
                color = SccGui.ACCENT;
                break;
            case 'w':
                color = SccGui.WARN;
                break;
            case 'x':
                color = SccGui.BAD;
                break;
            default:
                color = SccGui.MUTED;
                break;
        }
        int top = cursor;
        boolean selected = step.status == 'r' || step.status == 'w'
            || step.status == 'x' && current != null && step.index == current.step - 1;
        if (selected) {
            SccGui.rect(left - 2, cursor - 1, right, cursor + 19, SccGui.ROW_SELECTED);
        }
        if (step.status == 'd') {
            SccIcons.draw("check", left, cursor + 2, 12, 12);
        } else if (step.status == 'r') {
            SccIcons.draw("play", left, cursor + 2, 12, 12);
        } else if (step.status == 'w') {
            SccIcons.draw("clock", left, cursor + 2, 12, 12);
        } else if (step.status == 'x') {
            drawString(font, "x", left + 3, cursor + 4, SccGui.BAD);
        } else {
            SccGui.rect(left + 5, cursor + 7, left + 8, cursor + 10, SccGui.MUTED);
        }
        if (step.out != null) {
            drawItem(step.out.toStack(1), left + 14, cursor);
        }
        int textX = left + 34;
        long total = (long) step.perRun * step.crafts;
        String title = (total > 0L ? ClientLanguage.grouped(total) + "x " : "")
            + (step.out == null ? "?" : displayName(step.out));
        String doneText = ClientLanguage.grouped(Math.min(step.done, step.crafts)) + "/"
            + ClientLanguage.grouped(step.crafts);
        int doneWidth = font.getStringWidth(doneText);
        drawString(
            font,
            font.trimStringToWidth(title, right - textX - doneWidth - 56),
            textX,
            cursor + 1,
            step.status == 'd' ? SccGui.MUTED : SccGui.TEXT);
        int barX = right - 46;
        float ratio = step.crafts > 0L ? Math.min(1.0F, (float) step.done / (float) step.crafts) : 0.0F;
        StarFx.glassBar(barX, cursor + 3, Math.max(1, right - 2 - barX), 5, ratio, color & 0xFFFFFF);
        drawString(font, doneText, barX - doneWidth - 4, cursor + 1, color);
        cursor += 10;
        if (step.machines.isEmpty() && step.status != 'd') {
            drawString(
                font,
                font.trimStringToWidth(categoryText(step.type), right - textX),
                textX,
                cursor + 1,
                SccGui.MUTED);
            cursor += 10;
        }
        for (final DMachine machine : step.machines) {
            String text = machineText(machine);
            int width = Math.min(font.getStringWidth(text), right - textX - 10);
            boolean clickable = machine.hasPos;
            boolean hover = clickable && mouseX >= textX
                && mouseX < textX + width + 10
                && mouseY >= cursor
                && mouseY < cursor + 10;
            ItemStack icon = blockIcon(machine);
            if (icon != null) {
                GL11.glPushMatrix();
                GL11.glTranslatef(textX, cursor + 1, 0.0F);
                GL11.glScalef(0.5F, 0.5F, 1.0F);
                drawItem(icon, 0, 0);
                GL11.glPopMatrix();
            }
            int textColor = machine.kind == 'n' ? SccGui.BAD
                : (hover ? SccGui.ACCENT
                    : (machine.lage != 2 && machine.lage != 4 && machine.lage != 5 && machine.lage != 7 ? SccGui.MUTED
                        : SccGui.WARN));
            drawString(font, font.trimStringToWidth(text, width), textX + 10, cursor + 1, textColor);
            if (hover) {
                SccGui.rect(textX + 10, cursor + 10, textX + 10 + width, cursor + 11, SccGui.ACCENT);
            }
            if (clickable) {
                hits.add(new Hit(textX, cursor, textX + width + 10, cursor + 10, new Runnable() {

                    @Override
                    public void run() {
                        mark(machine);
                    }
                }, tr("scc.gui.jobs.detail.mark.tip")));
            }
            cursor += 10;
        }
        for (Miss missing : step.missing) {
            drawString(
                font,
                font.trimStringToWidth("x " + missing.text(), right - textX),
                textX,
                cursor + 1,
                SccGui.BAD);
            cursor += 10;
        }
        SccGui.rect(left, cursor + 2, right, cursor + 3, SccGui.HEADER_LINE);
        return Math.max(cursor + 5, top + 22);
    }

    private static float finishedShare(Detail detail) {
        if ("done".equals(detail.state)) {
            return 1.0F;
        }
        if (detail.rows.isEmpty()) {
            return 0.0F;
        }
        int done = 0;
        for (DStep step : detail.rows) {
            if (step.status == 'd') {
                done++;
            }
        }
        return (float) done / (float) detail.rows.size();
    }

    private static String categoryText(String type) {
        if (type == null || type.isEmpty()) {
            return "";
        }
        return type;
    }

    private String machineText(DMachine machine) {
        String base;
        if ("a".equals(String.valueOf(machine.kind))) {
            base = "AE2";
        } else if ("n".equals(String.valueOf(machine.kind))) {
            base = tr("scc.gui.jobs.detail.nomachine", machine.block.isEmpty() ? "?" : blockName(machine.block));
        } else if ("r".equals(String.valueOf(machine.kind))) {
            base = "RS";
        } else {
            base = blockName(machine.block);
        }
        if (!machine.hasPos) {
            return base;
        }
        Minecraft mc = Minecraft.getMinecraft();
        boolean otherDim = mc != null && mc.theWorld != null
            && mc.theWorld.provider != null
            && !machine.dim.isEmpty()
            && !String.valueOf(mc.theWorld.provider.dimensionId)
                .equals(machine.dim);
        String where = base + "   "
            + machine.x
            + " "
            + machine.y
            + " "
            + machine.z
            + (otherDim ? " (" + machine.dim + ")" : "");
        if (machine.lage == 3) {
            return where;
        }
        String key;
        switch (machine.lage) {
            case 1:
                key = "scc.gui.jobs.detail.m.busy";
                break;
            case 2:
                key = "scc.gui.jobs.detail.m.other";
                break;
            case 4:
                key = "scc.gui.jobs.detail.m.turn";
                break;
            case 5:
                key = "scc.gui.jobs.detail.m.ingredients";
                break;
            case 6:
                key = "scc.gui.jobs.detail.m.result";
                break;
            case 7:
                key = "scc.gui.jobs.detail.m.full";
                break;
            case 8:
                key = "scc.gui.jobs.detail.m.paused";
                break;
            case 9:
                key = "scc.gui.jobs.detail.m.starting";
                break;
            default:
                key = "scc.gui.jobs.detail.m.free";
                break;
        }
        return where + "   " + tr(key);
    }

    private static ItemStack blockIcon(DMachine machine) {
        if (machine.kind != 'm' && machine.kind != 'c') {
            return null;
        }
        Block block = blockOf(machine.block);
        if (block == null) {
            return null;
        }
        Item item = Item.getItemFromBlock(block);
        return item == null ? null : new ItemStack(item, 1, 0);
    }

    private static Block blockOf(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            Object value = Block.blockRegistry.getObject(name);
            return value instanceof Block ? (Block) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String blockName(String name) {
        Block block = blockOf(name);
        if (block == null) {
            return name == null ? "" : name;
        }
        try {
            return block.getLocalizedName();
        } catch (RuntimeException e) {
            return name;
        }
    }

    private void mark(DMachine machine) {
        if (!machine.hasPos) {
            return;
        }
        JobLocate.mark(machine.dim, machine.x, machine.y, machine.z, machine.block);
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation("scc.gui.jobs.detail.marked", machineText(machine)));
        }
        close();
        if (mc != null && mc.thePlayer != null) {
            mc.thePlayer.closeScreen();
        }
    }

    private void readDetail(String text) {
        Detail next = new Detail();
        DStep step = null;
        for (String line : text.split("\n")) {
            String[] parts = line.split("\\|", -1);
            if (parts.length == 0) {
                continue;
            }
            switch (parts[0]) {
                case "gone":
                    next.gone = true;
                    break;
                case "d":
                    if (parts.length >= 9) {
                        next.id = parse(parts[1]);
                        next.item = decode(parts[2]);
                        next.count = parse(parts[3]);
                        next.state = parts[4];
                        next.step = (int) parse(parts[5]);
                        next.steps = (int) parse(parts[6]);
                        next.online = "1".equals(parts[7]);
                        next.speed = (int) parse(parts[8]);
                        if (parts.length > 9) {
                            next.source = sourceAt(parts, 9);
                        }
                        if (parts.length > 11) {
                            next.owner = parts[11] == null ? "" : parts[11];
                        }
                    }
                    break;
                case "why":
                    next.why = parts.length > 1 ? parts[1] : "";
                    break;
                case "s":
                    if (parts.length >= 8) {
                        ItemKey out = decode(parts[2]);
                        if (out != null) {
                            step = new DStep(
                                (int) parse(parts[1]),
                                out,
                                (int) parse(parts[3]),
                                parse(parts[4]),
                                parse(parts[5]),
                                parts[6],
                                parts[7].isEmpty() ? 'p' : parts[7].charAt(0));
                            next.rows.add(step);
                        }
                    }
                    break;
                case "sm":
                    if (parts.length >= 9 && step != null && !parts[2].isEmpty()) {
                        boolean hasPos = !parts[5].isEmpty() && !parts[6].isEmpty() && !parts[7].isEmpty();
                        step.machines.add(
                            new DMachine(
                                parts[2].charAt(0),
                                parts[3],
                                parts[4],
                                hasPos ? (int) parse(parts[5]) : 0,
                                hasPos ? (int) parse(parts[6]) : 0,
                                hasPos ? (int) parse(parts[7]) : 0,
                                hasPos,
                                (int) parse(parts[8])));
                    }
                    break;
                case "sn":
                    if (parts.length >= 5 && step != null) {
                        ItemKey item = decode(parts[2]);
                        if (item != null) {
                            step.missing.add(new Miss(item, parse(parts[3]), parse(parts[4])));
                        }
                    }
                    break;
                case "sf":
                    if (parts.length >= 3) {
                        ItemKey item = decode(parts[1]);
                        if (item != null) {
                            next.inMachine.add(new Miss(item, parse(parts[2]), 0L));
                        }
                    }
                    break;
                case "r":
                    if (parts.length >= 4) {
                        ItemKey item = decode(parts[1]);
                        if (item != null) {
                            next.stock.add(new Miss(item, parse(parts[2]), parse(parts[3])));
                        }
                    }
                    break;
                case "fr":
                    if (parts.length >= 4) {
                        next.made = parse(parts[1]);
                        next.madeOf = parse(parts[2]);
                        next.released = "1".equals(parts[3]);
                    }
                    break;
                default:
                    break;
            }
        }
        if (next.item != null || next.gone) {
            if (next.gone && detail != null) {
                detail.gone = true;
            } else if (next.item != null) {
                if (next.source == null) {
                    next.source = detailSource;
                }
                detailSource = next.source;
                detail = next;
            }
        }
    }

    public boolean mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (!open) {
            return false;
        }
        for (SccButton button : visibleButtons()) {
            if (button.click(mouseX, mouseY)) {
                return true;
            }
        }
        if (mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) {
            close();
            return true;
        }
        if (detailId != 0L) {
            for (Hit hit : new ArrayList<Hit>(hits)) {
                if (hit.over(mouseX, mouseY)) {
                    SccButton.clickSound();
                    hit.action.run();
                    return true;
                }
            }
            return true;
        }
        int top = y + JobsPanelLayout.TOP;
        int bottom = y + h - JobsPanelLayout.BOTTOM;
        if (mouseY < top || mouseY >= bottom) {
            return true;
        }
        for (Hit link : new ArrayList<Hit>(links)) {
            if (link.over(mouseX, mouseY)) {
                SccButton.clickSound();
                link.action.run();
                return true;
            }
        }
        int rowY = top - scroll;
        for (Job job : shown) {
            if (mouseY >= rowY && mouseY < rowY + JobsPanelLayout.ROW_H - 3) {
                int buttonsX = rowButtonsX(job);
                if (job.id != 0L && mouseX >= buttonsX) {
                    int index = (int) ((mouseX - buttonsX) / 14.0);
                    int[] ops = rowOps(job);
                    if (index >= 0 && index < ops.length && mouseY >= rowY + 12 && mouseY < rowY + 24) {
                        SccButton.clickSound();
                        act(job.id, job.source, (byte) ops[index]);
                    }
                    return true;
                }
                if (job.id != 0L) {
                    SccButton.clickSound();
                    openDetail(job.id, job.source);
                } else if (!job.queued && onStop != null && mouseX < buttonsX) {
                    onStop.run();
                }
                return true;
            }
            rowY += JobsPanelLayout.ROW_H;
        }
        return true;
    }

    public boolean mouseScrolled(int wheel) {
        if (!open || wheel == 0) {
            return false;
        }
        int direction = wheel > 0 ? -1 : 1;
        if (detailId != 0L) {
            int viewHeight = h - JobsPanelLayout.TOP - JobsPanelLayout.BOTTOM;
            int max = Math.max(0, detailHeight - viewHeight);
            detailScroll = Math.max(0, Math.min(max, detailScroll + direction * 14));
        } else {
            int viewHeight = h - JobsPanelLayout.TOP - JobsPanelLayout.BOTTOM;
            int max = Math.max(0, listHeight() - viewHeight);
            scroll = Math.max(0, Math.min(max, scroll + direction * 14));
        }
        return true;
    }

    public boolean keyPressed(int keyCode) {
        if (!open) {
            return false;
        }
        if (keyCode == 1 || keyCode == 14) {
            if (detailId != 0L) {
                back();
            } else {
                close();
            }
        }
        return true;
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value == null ? "" : value.trim());
        } catch (RuntimeException e) {
            return 0L;
        }
    }
}
