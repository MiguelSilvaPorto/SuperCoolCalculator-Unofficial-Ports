/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Standing orders (automatic network rules) adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StandingOrders.java and the rule messages of CalculatorControllerScreen.
 * The port keeps the same rule model, ops, limits, statuses and validation; execution runs on the
 * server thread with the existing planner and executors instead of a terminal job queue.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.jobs.JobNotices;
import io.github.miguelsilvaporto.sccport.order.NetworkFluidStore;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.order.OrderServer;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Network standing orders: inflow/overflow conversion rules with validation and execution. */
public final class StandingOrders {

    public static final int MAX_RULES = 16;
    public static final int MODE_INFLOW = 0;
    public static final int MODE_OVERFLOW = 1;
    public static final String SMELT = "@smelt";
    public static final int MAX_JOBS = 8;
    public static final int MAX_RULE_JOBS = 4;
    private static final int MAX_BATCH = 256;
    private static final int FAIL_WAIT = 10;

    private final List<Rule> rules = new ArrayList<Rule>();
    private final List<ProcessingOrderJob> activeJobs = new ArrayList<ProcessingOrderJob>();
    private final Map<String, PendingPlan> pendingPlans = new LinkedHashMap<String, PendingPlan>();
    private final OrderWorker worker;
    private int lastStorages = -1;
    private long revision;
    private long nextToken;

    public StandingOrders() {
        this(null);
    }

    /** Test seam: use a private worker instead of the shared server worker pool. */
    StandingOrders(OrderWorker worker) {
        this.worker = worker;
    }

    public List<Rule> rules() {
        return Collections.unmodifiableList(rules);
    }

    public Rule find(String id) {
        if (id == null) {
            return null;
        }
        for (Rule rule : rules) {
            if (id.equals(rule.id())) {
                return rule;
            }
        }
        return null;
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    public void clear() {
        rules.clear();
        activeJobs.clear();
        pendingPlans.clear();
        revision++;
        lastStorages = -1;
    }

    public void loadEncoded(String encoded) {
        Map<String, Rule> previous = new LinkedHashMap<String, Rule>();
        for (Rule old : rules) {
            previous.put(old.id, old);
        }
        rules.clear();
        activeJobs.clear();
        pendingPlans.clear();
        revision++;
        for (Rule rule : decode(encoded)) {
            Rule old = previous.get(rule.id);
            if (old != null && old.input.equals(rule.input) && old.mode == rule.mode) {
                rule.seen.putAll(old.seen);
                rule.primed = old.primed;
                rule.pending.putAll(old.pending);
                rule.ratio.putAll(old.ratio);
                rule.wait = old.wait;
            }
            rules.add(rule);
        }
    }

    /**
     * Applies one rule op line (+, =, !, -). Returns null on success or a message suffix
     * ("bad", "full", "input", "output", "loop").
     */
    public String apply(String op) {
        if (op == null || op.isEmpty()) {
            return "bad";
        }
        char kind = op.charAt(0);
        String body = op.substring(1);
        if (kind == '!') {
            Rule rule = find(body);
            if (rule == null) {
                return "bad";
            }
            rule.enabled = !rule.enabled;
            rule.wait = 0;
            rule.seen.clear();
            rule.primed = false;
            rule.pending.clear();
            pendingPlans.remove(rule.id);
            revision++;
            return null;
        }
        if (kind == '-') {
            for (Iterator<Rule> iterator = rules.iterator(); iterator.hasNext();) {
                if (body.equals(iterator.next().id)) {
                    iterator.remove();
                    pendingPlans.remove(body);
                    revision++;
                    break;
                }
            }
            return null;
        }
        if (kind != '+' && kind != '=') {
            return "bad";
        }
        String[] parts = body.split("\t", -1);
        int offset = kind == '=' ? 1 : 0;
        if (parts.length < offset + 5) {
            return "bad";
        }
        Rule rule;
        if (kind == '=') {
            rule = find(parts[0]);
            if (rule == null) {
                return "bad";
            }
        } else {
            if (rules.size() >= MAX_RULES) {
                return "full";
            }
            rule = new Rule();
            rule.id = newId();
            rule.enabled = true;
        }
        String input = parts[offset].trim();
        String output = parts[offset + 1].trim();
        if (!validInput(input)) {
            return "input";
        }
        if (!SMELT.equals(output) && !(output.startsWith("i:") && ItemFilter.itemOf(output.substring(2)) != null)) {
            return "output";
        }
        int mode;
        long threshold;
        int maxJobs;
        try {
            mode = Integer.parseInt(parts[offset + 2]) == 1 ? MODE_OVERFLOW : MODE_INFLOW;
            threshold = Math.max(0L, Math.min(1000000000L, Long.parseLong(parts[offset + 3])));
            maxJobs = Math.max(1, Math.min(MAX_JOBS, Integer.parseInt(parts[offset + 4])));
        } catch (NumberFormatException e) {
            return "bad";
        }
        if (undoesAnother(rule, input, output)) {
            return "loop";
        }
        rule.input = input;
        rule.output = output;
        rule.mode = mode;
        rule.threshold = threshold;
        rule.maxJobs = maxJobs;
        rule.filter = null;
        rule.seen.clear();
        rule.primed = false;
        rule.pending.clear();
        rule.ratio.clear();
        rule.wait = 0;
        rule.status = "";
        pendingPlans.remove(rule.id);
        revision++;
        if (kind == '+') {
            rules.add(rule);
        }
        return null;
    }

    private boolean undoesAnother(Rule edited, String input, String output) {
        Item produced = outputItem(output);
        if (produced == null) {
            return false;
        }
        ItemFilter inputFilter = new ItemFilter(1);
        inputFilter.set(0, input);
        for (Rule other : rules) {
            if (other == edited || !other.enabled || !other.output.startsWith("i:")) {
                continue;
            }
            Item otherOutput = ItemFilter.itemOf(other.output.substring(2));
            if (otherOutput != null && other.filter()
                .accepts(new ItemStack(produced)) && inputFilter.accepts(new ItemStack(otherOutput))) {
                return true;
            }
        }
        return false;
    }

    private static Item outputItem(String output) {
        return output != null && output.startsWith("i:") ? ItemFilter.itemOf(output.substring(2)) : null;
    }

    private String newId() {
        String id;
        do {
            id = Integer.toHexString(
                ThreadLocalRandom.current()
                    .nextInt(4096, 65536));
        } while (find(id) != null);
        return id;
    }

    public boolean validInputText(String input) {
        return validInput(input);
    }

    public static boolean validInput(String input) {
        if (input == null || input.length() < 3 || input.length() > 200) {
            return false;
        }
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c < ' ' || c == 127) {
                return false;
            }
        }
        if (input.startsWith("i:")) {
            return ItemFilter.itemOf(input.substring(2)) != null;
        }
        return input.startsWith("t:") && !input.substring(2)
            .trim()
            .isEmpty();
    }

    public static boolean validOutput(String output) {
        return SMELT.equals(output)
            || output != null && output.startsWith("i:") && ItemFilter.itemOf(output.substring(2)) != null;
    }

    public static String inputEntry(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.startsWith("i:") || trimmed.startsWith("t:")) {
            return trimmed;
        }
        if (trimmed.startsWith("#")) {
            String tag = trimmed.substring(1)
                .trim();
            return tag.isEmpty() ? null : "t:" + tag;
        }
        Item item = ItemFilter.itemOf(trimmed);
        if (item != null) {
            String entry = ItemFilter.itemEntry(item);
            if (entry != null) {
                return entry;
            }
        }
        return "t:" + trimmed;
    }

    public static String outputEntry(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        return ItemFilter.itemEntry(stack.getItem());
    }

    public static ItemStack iconForInput(String input) {
        if (input == null) {
            return null;
        }
        try {
            if (input.startsWith("i:")) {
                Item item = ItemFilter.itemOf(input.substring(2));
                return item == null ? null : new ItemStack(item);
            }
            if (input.startsWith("t:")) {
                String pattern = input.substring(2);
                String body = pattern;
                int at = body.indexOf('@');
                if (at >= 0) {
                    body = body.substring(0, at);
                }
                List<ItemStack> ores = net.minecraftforge.oredict.OreDictionary.getOres(body, false);
                if (ores != null) {
                    for (ItemStack stack : ores) {
                        if (stack != null && stack.getItem() != null) {
                            return new ItemStack(stack.getItem(), 1, stack.getItemDamage());
                        }
                    }
                }
                if (body.indexOf('*') >= 0) {
                    String[] names = net.minecraftforge.oredict.OreDictionary.getOreNames();
                    if (names != null) {
                        for (String name : names) {
                            if (name != null && globMatches(name, body)) {
                                List<ItemStack> found = net.minecraftforge.oredict.OreDictionary.getOres(name, false);
                                for (ItemStack stack : found) {
                                    if (stack != null && stack.getItem() != null) {
                                        return new ItemStack(stack.getItem(), 1, stack.getItemDamage());
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Standing order operation failed",
                ignored);
            // client without ore dictionary entries
        }
        return null;
    }

    private static boolean globMatches(String value, String pattern) {
        StringBuilder regex = new StringBuilder();
        String[] parts = pattern.split("\\*", -1);
        if (parts.length == 1) {
            return value.equals(pattern);
        }
        if (!parts[0].isEmpty()) {
            regex.append(java.util.regex.Pattern.quote(parts[0]));
        }
        for (int i = 1; i < parts.length - 1; i++) {
            if (!parts[i].isEmpty()) {
                regex.append(".*")
                    .append(java.util.regex.Pattern.quote(parts[i]));
            }
        }
        regex.append(".*");
        String last = parts[parts.length - 1];
        if (!last.isEmpty()) {
            regex.append(java.util.regex.Pattern.quote(last));
        }
        try {
            return value.matches(regex.toString());
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static ItemStack iconForOutput(Rule rule) {
        if (rule == null) {
            return null;
        }
        if (SMELT.equals(rule.output)) {
            ItemStack input = iconForInput(rule.input);
            if (input != null) {
                try {
                    ItemStack result = FurnaceRecipes.smelting()
                        .getSmeltingResult(input);
                    if (result != null && result.getItem() != null) {
                        return new ItemStack(result.getItem(), 1, result.getItemDamage());
                    }
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                        "Standing order operation failed",
                        ignored);
                    // no furnace recipes outside the game
                }
            }
            return new ItemStack(Blocks.furnace);
        }
        if (rule.output.startsWith("i:")) {
            Item item = ItemFilter.itemOf(rule.output.substring(2));
            return item == null ? null : new ItemStack(item);
        }
        return null;
    }

    public static String entryDisplayName(String entry) {
        if (entry == null || entry.isEmpty()) {
            return "";
        }
        if (SMELT.equals(entry)) {
            return "Furnace result";
        }
        try {
            if (entry.startsWith("i:")) {
                Item item = ItemFilter.itemOf(entry.substring(2));
                if (item != null) {
                    return new ItemStack(item).getDisplayName();
                }
            }
            if (entry.startsWith("t:")) {
                return "#" + entry.substring(2);
            }
            ItemKey key = RecipeRules.REGISTRY.decode(entry);
            if (key != null) {
                return key.toStack(1)
                    .getDisplayName();
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Standing order operation failed",
                ignored);
            // fall through
        }
        return entry;
    }

    public static String lastItemDisplayName(String lastItem) {
        if (lastItem == null || lastItem.isEmpty()) {
            return "";
        }
        try {
            ItemKey key = RecipeRules.REGISTRY.decode(lastItem);
            if (key != null) {
                return key.toStack(1)
                    .getDisplayName();
            }
            Item item = ItemFilter.itemOf(lastItem);
            if (item != null) {
                return new ItemStack(item).getDisplayName();
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Standing order operation failed",
                ignored);
            // fall through
        }
        return lastItem;
    }

    public String encode() {
        StringBuilder out = new StringBuilder(rules.size() * 96);
        for (Rule rule : rules) {
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(rule.id)
                .append('\t')
                .append(rule.input)
                .append('\t')
                .append(rule.output)
                .append('\t')
                .append(rule.mode)
                .append('\t')
                .append(rule.threshold)
                .append('\t')
                .append(rule.maxJobs)
                .append('\t')
                .append(rule.enabled ? 1 : 0)
                .append('\t')
                .append(rule.status)
                .append('\t')
                .append(rule.lastItem)
                .append('\t')
                .append(rule.lastCount)
                .append('\t')
                .append(rule.lastTime)
                .append('\t')
                .append(rule.total);
        }
        return out.toString();
    }

    public static List<Rule> decode(String text) {
        List<Rule> result = new ArrayList<Rule>();
        if (text == null || text.trim()
            .isEmpty()) {
            return result;
        }
        for (String line : text.split("\n")) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            if (parts.length >= 7) {
                try {
                    Rule rule = new Rule();
                    rule.id = parts[0];
                    rule.input = parts[1];
                    rule.output = parts[2];
                    rule.mode = Integer.parseInt(parts[3]) == 1 ? MODE_OVERFLOW : MODE_INFLOW;
                    rule.threshold = Math.max(0L, Math.min(1000000000L, Long.parseLong(parts[4])));
                    rule.maxJobs = Math.max(1, Math.min(MAX_JOBS, Integer.parseInt(parts[5])));
                    rule.enabled = "1".equals(parts[6]);
                    if (parts.length > 7) {
                        rule.status = parts[7];
                    }
                    if (parts.length > 8) {
                        rule.lastItem = parts[8];
                    }
                    if (parts.length > 9) {
                        rule.lastCount = Long.parseLong(parts[9]);
                    }
                    if (parts.length > 10) {
                        rule.lastTime = Long.parseLong(parts[10]);
                    }
                    if (parts.length > 11) {
                        rule.total = Long.parseLong(parts[11]);
                    }
                    if (rule.id.isEmpty() || !validInput(rule.input) || !validOutput(rule.output)) {
                        continue;
                    }
                    result.add(rule);
                } catch (NumberFormatException ignored) {
                    // skip damaged line
                }
                if (result.size() >= MAX_RULES) {
                    break;
                }
            }
        }
        return result;
    }

    private static final class PlannerContext {

        RecipePreparer preparer;
        NetworkMachines.Info machines;
        RecipeSource source;
        FluidStore fluids;
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
    }

    private static final class PendingPlan {

        final String ruleId;
        final Rule rule;
        final long revision;
        final long token;
        final long epoch;
        final ItemKey inputKey;
        final ItemKey outputKey;
        final long now;
        final World world;
        final NetworkView view;
        final TileEntityCalculatorController controller;

        PendingPlan(String ruleId, Rule rule, long revision, long token, long epoch, ItemKey inputKey,
            ItemKey outputKey, long now, World world, NetworkView view, TileEntityCalculatorController controller) {
            this.ruleId = ruleId;
            this.rule = rule;
            this.revision = revision;
            this.token = token;
            this.epoch = epoch;
            this.inputKey = inputKey;
            this.outputKey = outputKey;
            this.now = now;
            this.world = world;
            this.view = view;
            this.controller = controller;
        }
    }

    private void submit(OrderWorker.Job<CraftPlan> job, OrderWorker.Done<CraftPlan> done) {
        if (worker != null) {
            worker.submit(job, done);
        } else {
            OrderServer.submitControllerJob(job, done);
        }
    }

    /**
     * Runs all enabled rules once. Called on the server thread by the lead controller bill.
     * Returns true when any rule ran or changed state.
     */
    public boolean tick(World world, NetworkView view, TileEntityCalculatorController controller, long now,
        RecipeRules rules) {
        if (this.rules.isEmpty() || world == null || view == null || controller == null) {
            return false;
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return false;
        }
        if (!controller.isOnline()) {
            for (Rule rule : this.rules) {
                if (rule.enabled) {
                    rule.status = "offline";
                }
            }
            return true;
        }
        prunePendingPlans();
        pruneActiveJobs();
        PlannerContext context = new PlannerContext();
        context.stock = io.github.miguelsilvaporto.sccport.order.OrderReservations
            .stockForPlanning(world, view, view.list());
        int storages = view.storages()
            .size();
        if (storages != lastStorages) {
            lastStorages = storages;
            for (Rule rule : this.rules) {
                rule.primed = false;
            }
        }
        for (Rule rule : this.rules) {
            try {
                stepRule(world, view, controller, rule, context.stock, now, rules, context);
            } catch (Throwable error) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Standing order " + rule.id + " failed",
                    error);
            }
        }
        return true;
    }

    private void prunePendingPlans() {
        long epoch = OrderServer.sessionEpoch();
        for (Iterator<Map.Entry<String, PendingPlan>> iterator = pendingPlans.entrySet()
            .iterator(); iterator.hasNext();) {
            PendingPlan pending = iterator.next()
                .getValue();
            if (pending == null || pending.epoch != epoch
                || find(pending.ruleId) != pending.rule
                || !pending.rule.enabled) {
                iterator.remove();
            }
        }
    }

    private void pruneActiveJobs() {
        for (Iterator<ProcessingOrderJob> iterator = activeJobs.iterator(); iterator.hasNext();) {
            ProcessingOrderJob job = iterator.next();
            if (job == null || job.isFinished()) {
                iterator.remove();
            }
        }
    }

    private int activeFor(String ruleId) {
        int count = 0;
        for (Iterator<RuleJob> iterator = ruleJobs.iterator(); iterator.hasNext();) {
            RuleJob marker = iterator.next();
            if (marker == null || marker.job == null || marker.job.isFinished()) {
                iterator.remove();
                continue;
            }
            if (ruleId != null && ruleId.equals(marker.ruleId)) {
                count++;
            }
        }
        return count;
    }

    private static final class RuleJob {

        final String ruleId;
        final ProcessingOrderJob job;

        RuleJob(String ruleId, ProcessingOrderJob job) {
            this.ruleId = ruleId;
            this.job = job;
        }
    }

    private final List<RuleJob> ruleJobs = new ArrayList<RuleJob>();

    private void stepRule(World world, NetworkView view, TileEntityCalculatorController controller, Rule rule,
        Map<ItemKey, Long> stock, long now, RecipeRules rules, PlannerContext context) {
        if (!rule.enabled) {
            pendingPlans.remove(rule.id);
            rule.status = "off";
            rule.seen.clear();
            rule.primed = false;
            rule.pending.clear();
            rule.wait = 0;
            return;
        }
        List<ItemKey> matching = new ArrayList<ItemKey>();
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            if (!rule.filter()
                .accepts(
                    entry.getKey()
                        .toStack(1))) {
                continue;
            }
            matching.add(entry.getKey());
            if (rule.mode == MODE_INFLOW) {
                long count = entry.getValue()
                    .longValue();
                Long previous = rule.seen.get(entry.getKey());
                long before = !rule.primed ? count : (previous == null ? 0L : previous.longValue());
                if (count > before) {
                    rule.pending.merge(entry.getKey(), Long.valueOf(count - before), Long::sum);
                }
                rule.seen.put(entry.getKey(), Long.valueOf(count));
            }
            if (matching.size() >= 64) {
                break;
            }
        }
        if (rule.mode == MODE_INFLOW) {
            if (matching.size() < 64) {
                rule.seen.keySet()
                    .retainAll(matching);
                rule.pending.keySet()
                    .retainAll(matching);
            }
            rule.primed = true;
        }
        if (rule.wait > 0) {
            rule.wait--;
            return;
        }
        if (pendingPlans.containsKey(rule.id)) {
            rule.status = "busy";
            return;
        }
        if (OrderQueue.available(world)) {
            if (OrderQueue.standingActive(world, view) + pendingPlans.size() >= MAX_RULE_JOBS) {
                rule.status = "busy";
                return;
            }
            if (OrderQueue.jobsOfRule(world, view, rule.id) >= rule.maxJobs) {
                rule.status = "busy";
                return;
            }
        } else {
            if (activeJobs.size() + pendingPlans.size() >= MAX_RULE_JOBS) {
                rule.status = "busy";
                return;
            }
            if (activeFor(rule.id) >= rule.maxJobs) {
                rule.status = "busy";
                return;
            }
        }
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null || !preparer.isReady()) {
            rule.status = "noplanner";
            rule.wait = 5;
            return;
        }
        String idle = "idle";
        for (ItemKey key : matching) {
            long have = stock.containsKey(key) ? stock.get(key)
                .longValue() : 0L;
            long amount = rule.mode == MODE_OVERFLOW ? have - Math.max(0L, rule.threshold)
                : Math.min(
                    rule.pending.getOrDefault(key, Long.valueOf(0L))
                        .longValue(),
                    have);
            if (amount <= 0L) {
                continue;
            }
            ItemKey outputKey = outputFor(rule, key, world);
            if (outputKey == null) {
                idle = "nooutput";
                continue;
            }
            if (outputKey.equals(key) || rule.filter()
                .accepts(outputKey.toStack(1))) {
                idle = "loop";
                continue;
            }
            Double savedRatio = rule.ratio.get(key);
            double ratio = savedRatio == null ? 1.0D : Math.max(savedRatio.doubleValue(), 1.0E-6D);
            long want = (long) Math.floor(amount / ratio);
            if (want <= 0L) {
                continue;
            }
            want = Math.min(MAX_BATCH, want);
            if (context.machines == null) {
                context.preparer = preparer;
                context.machines = NetworkMachines.scan(world, view);
                context.source = context.machines.source(preparer);
                context.fluids = NetworkFluidStore.snapshot(new NetworkFluids(view));
            }
            final Map<ItemKey, Long> planningStock = Collections
                .unmodifiableMap(new LinkedHashMap<ItemKey, Long>(stock));
            final Set<ItemKey> heldTools = Collections
                .unmodifiableSet(new LinkedHashSet<ItemKey>(context.machines.heldTools()));
            final Set<String> circuits = Collections
                .unmodifiableSet(new LinkedHashSet<String>(context.machines.selectableCircuitTypes()));
            final RecipeSource source = context.source;
            final FluidStore fluids = context.fluids;
            final RecipeRules rulesSnapshot = rules == null ? RecipeRules.EMPTY : rules.copy();
            final ItemStack target = outputKey.toStack(1);
            final int jobWant = (int) want;
            final io.github.miguelsilvaporto.sccport.tag.NetworkTags tagsSnapshot = controller.networkTags()
                .size() <= 0 ? null
                    : io.github.miguelsilvaporto.sccport.tag.NetworkTags.read(
                        controller.networkTags()
                            .write());
            final PendingPlan pending = new PendingPlan(
                rule.id,
                rule,
                revision,
                ++nextToken,
                OrderServer.sessionEpoch(),
                key,
                outputKey,
                now,
                world,
                view,
                controller);
            pendingPlans.put(rule.id, pending);
            rule.status = "busy";
            submit(new OrderWorker.Job<CraftPlan>() {

                @Override
                public CraftPlan run() {
                    return OrderPlanning.planCraft(
                        target,
                        jobWant,
                        planningStock,
                        source,
                        fluids,
                        FluidOption.AUTO,
                        planningStock,
                        heldTools,
                        circuits,
                        RecipeChoices.NONE,
                        io.github.miguelsilvaporto.sccport.craft.PlanEnvironment.DEFAULT,
                        rulesSnapshot,
                        tagsSnapshot,
                        null);
                }
            }, new OrderWorker.Done<CraftPlan>() {

                @Override
                public void done(CraftPlan plan, Throwable error) {
                    completePlan(pending, plan, error);
                }
            });
            return;
        }
        rule.status = idle;
    }

    private void completePlan(PendingPlan pending, CraftPlan plan, Throwable error) {
        if (pendingPlans.get(pending.ruleId) != pending) {
            return;
        }
        Rule rule = find(pending.ruleId);
        if (pending.epoch != OrderServer.sessionEpoch() || rule != pending.rule
            || !rule.enabled
            || pending.revision != revision) {
            pendingPlans.remove(pending.ruleId);
            return;
        }
        TileEntityCalculatorController controller = pending.controller;
        World world = pending.world;
        NetworkView view = pending.view;
        if (world == null || view == null
            || controller == null
            || !controller.isOnline()
            || controller.networkView() != view) {
            pendingPlans.remove(pending.ruleId);
            return;
        }
        pendingPlans.remove(pending.ruleId);
        if (error != null) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Standing order " + rule.id + " planning failed",
                error);
            rule.status = "nocraft";
            rule.wait = FAIL_WAIT;
            return;
        }
        if (plan == null || !plan.isPossible()) {
            rule.status = "nocraft";
            rule.wait = FAIL_WAIT;
            return;
        }
        if (!stillHas(view, plan)) {
            // Inputs changed while the worker was planning: throw the outdated answer away.
            rule.status = "idle";
            return;
        }
        Long consumedValue = plan.getItemsTaken()
            .get(pending.inputKey);
        long consumed = consumedValue == null ? 0L : consumedValue.longValue();
        if (consumed <= 0L) {
            rule.status = "noinput";
            rule.wait = FAIL_WAIT;
            return;
        }
        long created = outputAmount(plan, pending.outputKey);
        if (created <= 0L) {
            created = plan.getTargetAmount();
        }
        rule.ratio.put(pending.inputKey, Double.valueOf((double) consumed / Math.max(1L, created)));
        boolean machineStep = hasMachineStep(plan);
        boolean accepted = false;
        if (OrderQueue.available(world) && (machineStep || CrafterOrderRouting.hasWorkingCrafter(world, view))) {
            OrderQueue.Request request = new OrderQueue.Request();
            request.x = controller.xCoord;
            request.y = controller.yCoord;
            request.z = controller.zCoord;
            request.networkKey = WorldOrderHost.networkKeyOf(view);
            request.target = pending.outputKey;
            request.amount = (int) Math.max(1L, Math.min(1000000L, plan.getTargetAmount()));
            request.ownerName = controller.ownerName();
            request.ownerId = controller.owner() == null ? ""
                : controller.owner()
                    .toString();
            request.origin = "standing";
            request.rule = rule.id;
            request.plan = plan;
            request.view = view;
            OrderQueue.Outcome outcome = OrderQueue.submit(world, request, plan);
            if (outcome == OrderQueue.Outcome.STARTED || outcome == OrderQueue.Outcome.QUEUED) {
                accepted = true;
            }
        } else if (machineStep) {
            ProcessingOrderJob job = ProcessingOrders
                .start(world, controller.xCoord, controller.yCoord, controller.zCoord, null, plan, "standing");
            if (job != null) {
                activeJobs.add(job);
                ruleJobs.add(new RuleJob(rule.id, job));
                accepted = true;
            }
        } else {
            ExecutionResult result = CrafterOrderRouting.lacksCrafter(world, view, plan) ? null
                : CraftExecutor.execute(plan, view, new NetworkFluidStore(new NetworkFluids(view)));
            boolean ok = result != null && result.isSuccess();
            if (ok) {
                accepted = true;
            } else if (result != null) {
                recoverHomeless(world, view, controller, result.getHomeless());
            }
            String reason = ok ? "done"
                : (result == null || result.getReason() == null ? "failed" : result.getReason());
            JobNotices.direct(
                world,
                "standing",
                controller.xCoord,
                controller.yCoord,
                controller.zCoord,
                WorldOrderHost.networkKeyOf(view),
                pending.outputKey,
                created,
                controller.ownerName(),
                ok,
                reason);
        }
        if (!accepted) {
            rule.status = "rejected";
            rule.wait = 5;
            return;
        }
        io.github.miguelsilvaporto.sccport.achievement.SccAchievements
            .awardNear(world, controller.xCoord, controller.yCoord, controller.zCoord, "standing_order");
        rule.pending.computeIfPresent(pending.inputKey, (ignored, value) -> {
            long left = value.longValue() - consumed;
            return left <= 0L ? null : Long.valueOf(left);
        });
        rule.status = "ok";
        String encodedOutput = RecipeRules.REGISTRY.encode(pending.outputKey);
        rule.lastItem = encodedOutput == null ? ItemFilter.itemId(pending.outputKey.getItem()) : encodedOutput;
        rule.lastCount = created;
        rule.lastTime = pending.now;
        rule.total += created;
    }

    private static boolean stillHas(NetworkView view, CraftPlan plan) {
        if (view == null || plan == null) {
            return false;
        }
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            if (view.count(entry.getKey()) < entry.getValue()
                .longValue()) {
                return false;
            }
        }
        Map<io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey, Long> fluids = new NetworkFluids(view)
            .list();
        for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey fluidKey = io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey
                .of(
                    entry.getKey()
                        .getFluid(),
                    entry.getKey()
                        .getTag());
            Long have = fluids.get(fluidKey);
            if (have == null || have.longValue() < entry.getValue()
                .longValue()) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasMachineStep(CraftPlan plan) {
        for (CraftStep step : plan.getSteps()) {
            if (step != null && step.getRecipe() != null
                && step.getRecipe()
                    .isMachineRecipe()) {
                return true;
            }
        }
        return false;
    }

    private static long outputAmount(CraftPlan plan, ItemKey outputKey) {
        long total = 0L;
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            if (recipe == null || outputKey == null || !outputKey.equals(recipe.getOutputKey())) {
                continue;
            }
            total += (long) Math.max(1, recipe.getOutputCount()) * step.getTimes();
        }
        return total;
    }

    private static void recoverHomeless(World world, NetworkView view, TileEntityCalculatorController controller,
        Map<ItemKey, Long> homeless) {
        if (homeless == null || homeless.isEmpty()) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : homeless.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            long left = entry.getValue()
                .longValue();
            while (left > 0L) {
                int chunk = (int) Math.min(64L, left);
                ItemStack stack = entry.getKey()
                    .toStack(chunk);
                ItemStack remaining = view.insert(stack, false);
                int moved = chunk - (remaining == null ? 0 : Math.max(0, remaining.stackSize));
                left -= Math.max(0, moved);
                if (remaining != null && remaining.stackSize > 0) {
                    if (world != null && !world.isRemote && controller != null) {
                        EntityItem entity = new EntityItem(
                            world,
                            controller.xCoord + 0.5D,
                            controller.yCoord + 0.5D,
                            controller.zCoord + 0.5D,
                            remaining.copy());
                        world.spawnEntityInWorld(entity);
                    }
                    left = 0L;
                }
            }
        }
    }

    private static ItemKey outputFor(Rule rule, ItemKey input, World world) {
        if (SMELT.equals(rule.output)) {
            if (input == null || input.getItem() == null) {
                return null;
            }
            try {
                ItemStack result = FurnaceRecipes.smelting()
                    .getSmeltingResult(input.toStack(1));
                if (result == null || result.getItem() == null
                    || result.getItem() == Item.getItemFromBlock(Blocks.air)) {
                    return null;
                }
                ItemStack copy = new ItemStack(result.getItem(), 1, result.getItemDamage());
                if (result.stackTagCompound != null) {
                    copy.stackTagCompound = (net.minecraft.nbt.NBTTagCompound) result.stackTagCompound.copy();
                }
                return ItemKey.of(copy);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Standing order operation failed",
                    ignored);
                return null;
            }
        }
        if (!rule.output.startsWith("i:")) {
            return null;
        }
        Item item = ItemFilter.itemOf(rule.output.substring(2));
        return item == null ? null : ItemKey.of(new ItemStack(item));
    }

    public static String describe(Rule rule) {
        if (rule == null) {
            return "";
        }
        String input = rule.input.startsWith("i:") ? rule.input.substring(2) : "#" + rule.input.substring(2);
        return input + " -> " + rule.output + (rule.mode == MODE_OVERFLOW ? " above " + rule.threshold : " on arrival");
    }

    /** One standing order rule, with the original fields and display state. */
    public static final class Rule {

        private String id = "";
        private String input = "";
        private String output = "";
        private int mode = MODE_INFLOW;
        private long threshold = 1000L;
        private int maxJobs = 2;
        private boolean enabled = true;
        private String status = "";
        private String lastItem = "";
        private long lastCount;
        private long lastTime = -1L;
        private long total;
        private int wait;
        private transient ItemFilter filter;
        private final Map<ItemKey, Long> seen = new HashMap<ItemKey, Long>();
        private boolean primed;
        private final Map<ItemKey, Long> pending = new HashMap<ItemKey, Long>();
        private final Map<ItemKey, Double> ratio = new HashMap<ItemKey, Double>();

        public String id() {
            return id;
        }

        public String input() {
            return input;
        }

        public String output() {
            return output;
        }

        public int mode() {
            return mode;
        }

        public long threshold() {
            return threshold;
        }

        public int maxJobs() {
            return maxJobs;
        }

        public boolean enabled() {
            return enabled;
        }

        public String status() {
            return status;
        }

        public String lastItem() {
            return lastItem;
        }

        public long lastCount() {
            return lastCount;
        }

        public long lastTime() {
            return lastTime;
        }

        public long total() {
            return total;
        }

        ItemFilter filter() {
            if (filter == null) {
                filter = new ItemFilter(1);
                filter.set(0, input);
            }
            return filter;
        }
    }
}
