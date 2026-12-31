/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small strip of running and finished orders beside the terminal, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX) client/screen/JobStrip.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** The 58x49 job strip at the left of the terminal: up to six running/finished orders. */
@SideOnly(Side.CLIENT)
public final class JobStrip {

    public static final int W = 58;
    public static final int H = 49;
    public static final int CELL = 18;
    private static final int MAX = 6;

    private static final class Job {

        final ItemKey item;
        final long count;
        final String state;
        final int step;
        final int steps;
        final ItemKey stepItem;
        final long done;
        final long crafts;
        final String machine;
        final List<Miss> missing;
        final boolean queued;
        final boolean finished;
        final String hint;

        Job(ItemKey item, long count, String state, int step, int steps, ItemKey stepItem, long done, long crafts,
            String machine, List<Miss> missing, boolean queued, boolean finished, String hint) {
            this.item = item;
            this.count = count;
            this.state = state == null ? "" : state;
            this.step = step;
            this.steps = steps;
            this.stepItem = stepItem;
            this.done = done;
            this.crafts = crafts;
            this.machine = machine == null ? "" : machine;
            this.missing = missing == null ? new ArrayList<Miss>() : missing;
            this.queued = queued;
            this.finished = finished;
            this.hint = hint == null ? "" : hint;
        }
    }

    private static final class Miss {

        final ItemKey item;
        final long need;
        final long have;

        Miss(ItemKey item, long need, long have) {
            this.item = item;
            this.need = need;
            this.have = have;
        }
    }

    private final List<Job> jobs = new ArrayList<Job>();
    private final Map<ItemKey, Long> tracked = new LinkedHashMap<ItemKey, Long>();
    private final Set<ItemKey> seen = new LinkedHashSet<ItemKey>();
    private final Map<ItemKey, Boolean> ended = new LinkedHashMap<ItemKey, Boolean>();
    private final Map<ItemKey, String> endReason = new LinkedHashMap<ItemKey, String>();
    private final Map<ItemKey, Long> endCount = new LinkedHashMap<ItemKey, Long>();
    private final Set<ItemKey> announced = new LinkedHashSet<ItemKey>();
    private final Map<ItemKey, String> etas = new LinkedHashMap<ItemKey, String>();
    private String lastReport = " ";
    private boolean hasReport;
    private int x;
    private int y;

    public JobStrip() {}

    public void clear() {
        jobs.clear();
        tracked.clear();
        ended.clear();
        endReason.clear();
        endCount.clear();
        announced.clear();
        seen.clear();
        etas.clear();
        lastReport = " ";
        hasReport = false;
    }

    /** Last overview the strip received, or null before any answer came. */
    public String knownReport() {
        return hasReport ? lastReport : null;
    }

    public int size() {
        return jobs.size();
    }

    public boolean isEmpty() {
        return jobs.isEmpty() || hidden();
    }

    /** The bell setting filters the strip: off hides it, errors only shows it when something is blocked. */
    private boolean hidden() {
        boolean bad = false;
        for (Job job : jobs) {
            if (!job.finished && !job.queued && colorOf(job.state) == SccGui.BAD) {
                bad = true;
                break;
            }
        }
        return !JobNoticeSettings.strip(bad);
    }

    public void update(String report) {
        String text = report == null ? "" : report;
        hasReport = true;
        if (text.equals(lastReport)) {
            return;
        }
        lastReport = text;
        List<Job> finished = new ArrayList<Job>();
        for (Job job : jobs) {
            if (job.finished) {
                finished.add(job);
            }
        }
        jobs.clear();
        etas.clear();
        ended.clear();
        endReason.clear();
        endCount.clear();
        ItemKey item = null;
        long count = 0L;
        int step = 0;
        int steps = 0;
        String state = "start";
        ItemKey stepItem = null;
        long done = 0L;
        long crafts = 0L;
        String machine = "";
        String hint = "";
        String eta = "";
        List<Miss> missing = new ArrayList<Miss>();
        boolean started = false;
        boolean paused = false;
        for (String line : text.split("\n")) {
            String[] parts = line.split("\\|", -1);
            if (parts.length == 0) {
                continue;
            }
            switch (parts[0]) {
                case "job":
                    if (started) {
                        if (!paused) {
                            add(item, count, state, step, steps, stepItem, done, crafts, machine, missing, hint);
                        }
                        if (item != null && !eta.isEmpty()) {
                            etas.put(item, eta);
                        }
                        eta = "";
                        stepItem = null;
                        done = 0L;
                        crafts = 0L;
                        machine = "";
                        hint = "";
                        missing = new ArrayList<Miss>();
                    }
                    started = true;
                    if (parts.length >= 6) {
                        item = itemKey(parts[1]);
                        count = parse(parts[2]);
                        step = (int) parse(parts[3]);
                        steps = (int) parse(parts[4]);
                        state = parts[5];
                        paused = parts.length > 9 && "1".equals(parts[9]);
                    }
                    break;
                case "step":
                    if (parts.length >= 6) {
                        stepItem = itemKey(parts[1]);
                        crafts = parse(parts[3]);
                        done = parse(parts[4]);
                        machine = shortId(parts[5]);
                    }
                    break;
                case "why":
                    if (parts.length >= 2) {
                        hint = parts[1];
                    }
                    break;
                case "eta":
                    eta = line.length() > 4 ? line.substring(4) : "";
                    break;
                case "miss":
                    if (parts.length >= 4) {
                        ItemKey missingItem = itemKey(parts[1]);
                        if (missingItem != null) {
                            missing.add(new Miss(missingItem, parse(parts[2]), parse(parts[3])));
                        }
                    }
                    break;
                case "end":
                    if (parts.length >= 4) {
                        ItemKey endedItem = itemKey(parts[1]);
                        if (endedItem != null && (parts.length <= 5 || !"1".equals(parts[5]))) {
                            ended.put(endedItem, Boolean.valueOf("1".equals(parts[3])));
                            endReason.put(
                                endedItem,
                                parts.length >= 5 ? parts[4] : ("1".equals(parts[3]) ? "done" : "failed"));
                            endCount.put(endedItem, Long.valueOf(parse(parts[2])));
                            if (!"1".equals(parts[3])) {
                                removeFinished(finished, endedItem);
                            }
                        }
                    }
                    break;
                case "q":
                    if (parts.length >= 3 && (parts.length <= 7 || !"1".equals(parts[7]))) {
                        ItemKey queuedItem = itemKey(parts[1]);
                        if (queuedItem != null && jobs.size() < MAX) {
                            jobs.add(
                                new Job(
                                    queuedItem,
                                    parse(parts[2]),
                                    "queued",
                                    0,
                                    0,
                                    null,
                                    0L,
                                    0L,
                                    "",
                                    new ArrayList<Miss>(),
                                    true,
                                    false,
                                    ""));
                        }
                    }
                    break;
                default:
                    break;
            }
        }
        if (started) {
            if (!paused) {
                add(item, count, state, step, steps, stepItem, done, crafts, machine, missing, hint);
            }
            if (item != null && !eta.isEmpty()) {
                etas.put(item, eta);
            }
        }
        markFinished(finished);
        for (Job open : jobs) {
            // Ordered again: the new order takes the place of the finished one.
            removeFinished(finished, open.item);
        }
        jobs.addAll(finished);
        trim();
    }

    private static ItemKey itemKey(String encoded) {
        try {
            return TerminalItemCodec.decodeKey(encoded);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void removeFinished(List<Job> list, ItemKey item) {
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).item == item) {
                list.remove(i);
            }
        }
    }

    private void trim() {
        while (jobs.size() > MAX) {
            int at = -1;
            for (int i = 0; i < jobs.size(); i++) {
                if (jobs.get(i).finished) {
                    at = i;
                    break;
                }
            }
            if (at < 0) {
                for (int i = jobs.size() - 1; i >= 0; i--) {
                    if (jobs.get(i).queued) {
                        at = i;
                        break;
                    }
                }
            }
            jobs.remove(at < 0 ? jobs.size() - 1 : at);
        }
    }

    private void markFinished(List<Job> finished) {
        Set<ItemKey> running = new LinkedHashSet<ItemKey>();
        Map<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        for (Job job : jobs) {
            running.add(job.item);
            Long old = counts.get(job.item);
            counts.put(job.item, Long.valueOf(old == null ? job.count : Math.max(old.longValue(), job.count)));
        }
        for (Map.Entry<ItemKey, Boolean> entry : ended.entrySet()) {
            ItemKey item = entry.getKey();
            if (running.contains(item)) {
                announced.remove(item);
            } else if (!entry.getValue()
                .booleanValue()) {
                    removeFinished(finished, item);
                    announced.add(item);
                } else if (announced.add(item)) {
                    removeFinished(finished, item);
                    Long amount = tracked.get(item);
                    if (amount == null || amount.longValue() <= 0L) {
                        amount = endCount.get(item);
                    }
                    finished.add(
                        new Job(
                            item,
                            amount != null && amount.longValue() > 0L ? amount.longValue() : 1L,
                            "done",
                            0,
                            0,
                            null,
                            0L,
                            0L,
                            "",
                            new ArrayList<Miss>(),
                            false,
                            true,
                            ""));
                }
        }
        while (finished.size() > MAX) {
            finished.remove(0);
        }
        tracked.clear();
        tracked.putAll(counts);
    }

    private void add(ItemKey item, long count, String state, int step, int steps, ItemKey stepItem, long done,
        long crafts, String machine, List<Miss> missing, String hint) {
        if (item == null || jobs.size() >= MAX) {
            return;
        }
        Job job = new Job(
            item,
            count,
            state,
            step,
            steps,
            stepItem,
            done,
            crafts,
            machine,
            missing,
            false,
            false,
            hint);
        int at = 0;
        while (at < jobs.size() && !jobs.get(at).queued) {
            at++;
        }
        jobs.add(at, job);
    }

    public void render(FontRenderer font, RenderItem itemRender, TextureManager textureManager, int x, int y,
        int mouseX, int mouseY) {
        this.x = x;
        this.y = y;
        if (isEmpty()) {
            return;
        }
        SccGui.panel(x, y, W, H, SccGui.PANEL);
        String title = I18n.format("scc.gui.jobs.strip.title");
        font.drawString(font.trimStringToWidth(title, 54), x + 3, y + 2, SccGui.ACCENT);
        for (int i = 0; i < MAX; i++) {
            if (i < jobs.size() && jobs.get(i).finished) {
                seen.add(jobs.get(i).item);
            }
            int cellX = cellX(i);
            int cellY = cellY(i);
            SccGui.slot(cellX, cellY);
            if (i >= jobs.size()) {
                continue;
            }
            Job job = jobs.get(i);
            int color = colorOf(job.state);
            ItemStack stack = job.item.toStack(1);
            SccGui.item(itemRender, font, textureManager, stack, cellX + 1, cellY + 1);
            SccGui.count(font, cellX, cellY, TerminalNumbers.shortNumber(job.count), true);
            final boolean hover = over(mouseX, mouseY, i);
            if (hover) {
                SccGui.aboveItem(new Runnable() {

                    @Override
                    public void run() {
                        SccGui.rect(cellX + 1, cellY + 1, cellX + 17, cellY + 17, SccGui.ITEM_VEIL);
                    }
                });
            }
            final int cellX0 = cellX;
            final int cellY0 = cellY;
            final int color0 = color;
            SccGui.aboveItem(new Runnable() {

                @Override
                public void run() {
                    SccGui.rect(cellX0 + 1, cellY0 + 1, cellX0 + 17, cellY0 + 2, color0);
                    if (!job.queued && !job.finished && job.crafts > 0L) {
                        int width = (int) Math.max(0L, Math.min(16L, 16L * job.done / job.crafts));
                        SccGui.rect(cellX0 + 1, cellY0 + 15, cellX0 + 17, cellY0 + 17, SccGui.PLATE_BG);
                        if (width > 0) {
                            SccGui.rect(cellX0 + 1, cellY0 + 15, cellX0 + 1 + width, cellY0 + 17, color0);
                        }
                    } else if (job.finished) {
                        SccGui.rect(cellX0 + 1, cellY0 + 15, cellX0 + 17, cellY0 + 17, SccGui.PLATE_GOOD);
                        SccGui.rect(cellX0 + 1, cellY0 + 15, cellX0 + 17, cellY0 + 16, color0);
                    }
                }
            });
        }
    }

    public List<String> tooltip(int mouseX, int mouseY) {
        if (isEmpty()) {
            return null;
        }
        for (int i = 0; i < jobs.size(); i++) {
            if (!over(mouseX, mouseY, i)) {
                continue;
            }
            Job job = jobs.get(i);
            List<String> lines = new ArrayList<String>();
            lines.add(
                EnumChatFormatting.WHITE.toString() + ClientLanguage.grouped(job.count) + "x " + displayName(job.item));
            if (job.finished) {
                lines.add(EnumChatFormatting.GREEN + I18n.format("scc.gui.jobs.strip.done"));
                lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.jobs.strip.take"));
                lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.jobs.strip.dismiss"));
                return lines;
            }
            if (job.queued) {
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.jobs.waiting"));
                return lines;
            }
            lines.add(
                EnumChatFormatting.GRAY + I18n.format(
                    "scc.gui.jobs.progress",
                    Integer.valueOf(job.step),
                    Integer.valueOf(job.steps),
                    I18n.format("scc.msg.job.reason." + (job.state.isEmpty() ? "start" : job.state))));
            String eta = etaText(etas.get(job.item), job.state, job.hint);
            if (eta != null) {
                lines.add(EnumChatFormatting.YELLOW + eta);
            }
            if (job.stepItem != null) {
                lines.add(
                    EnumChatFormatting.AQUA + I18n.format(
                        "scc.gui.jobs.step",
                        displayName(job.stepItem),
                        ClientLanguage.grouped(job.done),
                        ClientLanguage.grouped(job.crafts),
                        job.machine));
            }
            if (!job.hint.isEmpty()) {
                lines.add(EnumChatFormatting.GOLD + job.hint);
            }
            for (Miss miss : job.missing) {
                lines.add(EnumChatFormatting.RED + missingLine(miss.need, miss.item, miss.have));
            }
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.jobs.strip.tip"));
            return lines;
        }
        return null;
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

    public ItemKey stepIcon() {
        Job running = running();
        if (running == null) {
            return null;
        }
        return running.stepItem != null ? running.stepItem : running.item;
    }

    public int stepColor() {
        Job running = running();
        return running == null ? SccGui.MUTED : colorOf(running.state);
    }

    public String stepLine() {
        Job running = running();
        if (running == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(96);
        out.append(running.step)
            .append('/')
            .append(running.steps)
            .append("  ");
        String eta = etaText(etas.get(running.item), running.state, running.hint);
        if (eta != null && !"w".equals(etaKind(etas.get(running.item)))) {
            out.append(eta)
                .append("  ");
        }
        if (running.stepItem != null) {
            out.append(
                I18n.format(
                    "scc.gui.jobs.step",
                    displayName(running.stepItem),
                    ClientLanguage.grouped(running.done),
                    ClientLanguage.grouped(running.crafts),
                    running.machine));
        } else {
            out.append(running.count)
                .append("x ")
                .append(displayName(running.item));
        }
        if (!running.missing.isEmpty()) {
            Miss miss = running.missing.get(0);
            out.append("  -  ")
                .append(missingLine(miss.need, miss.item, miss.have));
            if (running.missing.size() > 1) {
                out.append(" +")
                    .append(running.missing.size() - 1);
            }
        } else {
            out.append("  -  ")
                .append(I18n.format("scc.msg.job.reason." + (running.state.isEmpty() ? "start" : running.state)));
        }
        return out.toString();
    }

    private Job running() {
        for (Job job : jobs) {
            if (!job.queued && !job.finished) {
                return job;
            }
        }
        return null;
    }

    public ItemKey finishedAt(int mouseX, int mouseY) {
        if (isEmpty()) {
            return null;
        }
        for (int i = 0; i < jobs.size(); i++) {
            if (over(mouseX, mouseY, i)) {
                Job job = jobs.get(i);
                return job.finished ? job.item : null;
            }
        }
        return null;
    }

    public void dismiss(ItemKey item) {
        if (item == null) {
            return;
        }
        for (int i = jobs.size() - 1; i >= 0; i--) {
            Job job = jobs.get(i);
            if (job.finished && job.item == item) {
                jobs.remove(i);
            }
        }
    }

    public boolean over(int mouseX, int mouseY) {
        return !isEmpty() && mouseX >= x && mouseX < x + W && mouseY >= y && mouseY < y + H;
    }

    private boolean over(int mouseX, int mouseY, int index) {
        if (index >= MAX) {
            return false;
        }
        int cellX = cellX(index);
        int cellY = cellY(index);
        return mouseX >= cellX && mouseX < cellX + 18 && mouseY >= cellY && mouseY < cellY + 18;
    }

    private int cellX(int index) {
        return x + 2 + index % 3 * 18;
    }

    private int cellY(int index) {
        return y + 11 + index / 3 * 18;
    }

    static int colorOf(String state) {
        if ("missing".equals(state) || "nomachine".equals(state)
            || "nocrafter".equals(state)
            || "failed".equals(state)
            || "cancelling".equals(state)) {
            return SccGui.BAD;
        }
        if ("waiting".equals(state) || "queued".equals(state) || "paused".equals(state) || "returning".equals(state)) {
            return SccGui.MUTED;
        }
        if ("done".equals(state)) {
            return SccGui.GOOD;
        }
        return SccGui.WARN;
    }

    static String missingLine(long need, ItemKey item, long have) {
        String name = displayName(item);
        if (have == -2L) {
            return I18n.format("scc.gui.jobs.missing.rs", ClientLanguage.grouped(need), name);
        }
        if (have < 0L) {
            return I18n.format("scc.gui.jobs.missing.ae2", ClientLanguage.grouped(need), name);
        }
        return I18n.format(
            "scc.gui.jobs.missing",
            ClientLanguage.grouped(need),
            name,
            ClientLanguage.grouped(Math.max(0L, have)));
    }

    public static boolean etaTimed(String eta) {
        String kind = etaKind(eta);
        return !kind.isEmpty() && Character.isDigit(kind.charAt(0));
    }

    private static String etaKind(String eta) {
        if (eta == null || eta.isEmpty()) {
            return "";
        }
        int at = eta.indexOf('|');
        return at < 0 ? eta : eta.substring(0, at);
    }

    public static String etaText(String eta, String state, String hint) {
        if (eta == null || eta.isEmpty()) {
            return null;
        }
        String kind = etaKind(eta);
        if ("?".equals(kind)) {
            return I18n.format("scc.gui.jobs.eta.estimating");
        }
        if ("w".equals(kind)) {
            String wait = eta.length() > 2 ? eta.substring(2) : "";
            String reason;
            if ("nopower".equals(wait)) {
                reason = I18n.format("scc.gui.jobs.eta.nopower");
            } else if (hint != null && !hint.isEmpty()) {
                reason = hint;
            } else {
                reason = I18n.format("scc.msg.job.reason." + (state != null && !state.isEmpty() ? state : "start"));
            }
            return I18n.format("scc.gui.jobs.eta.wait", reason);
        }
        long seconds;
        try {
            seconds = Long.parseLong(kind.trim());
        } catch (NumberFormatException e) {
            return null;
        }
        return seconds <= 0L ? I18n.format("scc.gui.jobs.eta.soon") : I18n.format("scc.gui.jobs.eta", clock(seconds));
    }

    static String clock(long seconds) {
        long hours = seconds / 3600L;
        long minutes = seconds / 60L % 60L;
        long secs = seconds % 60L;
        return hours > 0L ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs)
            : String.format(Locale.ROOT, "%d:%02d", minutes, secs);
    }

    private static String shortId(String type) {
        if ("AE2".equals(type) || "RS".equals(type)) {
            return type;
        }
        int colon = type == null ? -1 : type.indexOf(':');
        return colon > 0 ? type.substring(colon + 1) : (type == null ? "" : type);
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (RuntimeException e) {
            return 0L;
        }
    }
}
