/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network check rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetCheck.java and client/screen/NetCheckScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Pure diagnostic rules of the Network Check window. The server builds a {@link Source} from the
 * live world and network; tests build one from plain values. Every finding is a language key with
 * its arguments so the client localizes it in its own language.
 */
public final class NetCheck {

    public static final int OK = 0;
    public static final int INFO = 1;
    public static final int WARN = 2;
    public static final int ERROR = 3;

    public static final int MAX_ENTRIES = 120;
    public static final int MAX_PER_KIND = 24;

    public static final String ICON_CONTROLLER = "scc_unofficial:calculator_controller";
    public static final String ICON_CALCULATOR = "scc_unofficial:processing_calculator";
    public static final String ICON_CONNECTOR = "scc_unofficial:storage_connector";
    public static final String ICON_TERMINAL = "scc_unofficial:storage_terminal";
    public static final String ICON_CRAFTER = "scc_unofficial:calculation_crafter";
    public static final String ICON_CABLE = "scc_unofficial:cable";

    /** One finding of the check. Strings are language keys or their arguments. */
    public static final class Entry {

        public final int severity;
        public final String icon;
        public final String headKey;
        public final String headArg;
        public final String detailKey;
        public final String[] detailArgs;
        public final String fixKey;
        public final boolean hasPos;
        public final int x;
        public final int y;
        public final int z;
        public final int mark;

        public Entry(int severity, String icon, String headKey, String headArg, String detailKey, String[] detailArgs,
            String fixKey, boolean hasPos, int x, int y, int z, int mark) {
            this.severity = Math.max(OK, Math.min(ERROR, severity));
            this.icon = icon == null ? "" : icon;
            this.headKey = headKey == null ? "" : headKey;
            this.headArg = headArg == null ? "" : headArg;
            this.detailKey = detailKey == null ? "" : detailKey;
            this.detailArgs = detailArgs == null ? new String[0] : detailArgs.clone();
            this.fixKey = fixKey == null ? "" : fixKey;
            this.hasPos = hasPos;
            this.x = x;
            this.y = y;
            this.z = z;
            this.mark = Math.max(0, Math.min(2, mark));
        }
    }

    /** One controller of the network. */
    public static final class Controller {

        public final int x;
        public final int y;
        public final int z;
        public final boolean online;
        public final boolean powerEnabled;
        public final long stored;
        public final long capacity;
        public final long ratePerTick;

        public Controller(int x, int y, int z, boolean online, boolean powerEnabled, long stored, long capacity,
            long ratePerTick) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.online = online;
            this.powerEnabled = powerEnabled;
            this.stored = Math.max(0L, stored);
            this.capacity = Math.max(0L, capacity);
            this.ratePerTick = Math.max(0L, ratePerTick);
        }
    }

    /** One processing calculator of the network. */
    public static final class Processor {

        public final int x;
        public final int y;
        public final int z;
        public final boolean hasMachine;
        public final boolean hasInventory;

        public Processor(int x, int y, int z, boolean hasMachine, boolean hasInventory) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.hasMachine = hasMachine;
            this.hasInventory = hasInventory;
        }
    }

    /** Read-only view of the network the server collected before running the rules. */
    public interface Source {

        boolean truncated();

        int nodeCount();

        List<NetworkView.Asleep> asleep();

        /** {used, total} storage slots, or null when there is no counted storage. */
        long[] slotUsage();

        int looseConnectors();

        List<Processor> processors();

        List<Controller> controllers();

        boolean hasTerminal();

        boolean hasCrafter();
    }

    private NetCheck() {}

    /** Runs every rule and returns at most {@link #MAX_ENTRIES} findings. */
    public static List<Entry> collect(Source source) {
        if (source == null) {
            return Collections.emptyList();
        }
        List<Entry> out = new ArrayList<Entry>();

        List<Controller> controllers = safe(source.controllers());
        if (!controllers.isEmpty()) {
            Controller lead = controllers.get(0);
            if (!lead.online) {
                out.add(
                    new Entry(
                        ERROR,
                        ICON_CONTROLLER,
                        "scc.netcheck.offline.head",
                        "",
                        "scc.netcheck.offline.why",
                        new String[] { coords(lead.x, lead.y, lead.z) },
                        "scc.netcheck.offline.fix",
                        true,
                        lead.x,
                        lead.y,
                        lead.z,
                        1));
            }
            if (lead.online && lead.capacity > 0L) {
                if (lead.stored <= 0L) {
                    out.add(
                        new Entry(
                            ERROR,
                            ICON_CONTROLLER,
                            "scc.netcheck.emptypower.head",
                            "",
                            "scc.netcheck.emptypower.why",
                            new String[] { Long.toString(lead.ratePerTick) },
                            "scc.netcheck.lowpower.fix",
                            true,
                            lead.x,
                            lead.y,
                            lead.z,
                            1));
                } else if (lead.stored * 10L < lead.capacity) {
                    long pct = lead.stored * 100L / lead.capacity;
                    out.add(
                        new Entry(
                            WARN,
                            ICON_CONTROLLER,
                            "scc.netcheck.lowpower.head",
                            Long.toString(pct),
                            "scc.netcheck.lowpower.why",
                            new String[] { Long.toString(lead.stored), Long.toString(lead.capacity) },
                            "scc.netcheck.lowpower.fix",
                            true,
                            lead.x,
                            lead.y,
                            lead.z,
                            1));
                }
            }
            int extra = 0;
            for (int i = 1; i < controllers.size(); i++) {
                Controller other = controllers.get(i);
                if (extra++ >= MAX_PER_KIND) {
                    out.add(more(ICON_CONTROLLER, controllers.size() - 1, extra));
                    break;
                }
                out.add(
                    new Entry(
                        WARN,
                        ICON_CONTROLLER,
                        "scc.netcheck.extra.head",
                        Integer.toString(controllers.size()),
                        "scc.netcheck.extra.why",
                        new String[] { coords(lead.x, lead.y, lead.z) },
                        "scc.netcheck.extra.fix",
                        true,
                        other.x,
                        other.y,
                        other.z,
                        1));
            }
        }

        List<NetworkView.Asleep> asleep = safe(source.asleep());
        int shown = 0;
        for (NetworkView.Asleep spot : asleep) {
            if (spot == null) {
                continue;
            }
            if (shown++ >= MAX_PER_KIND) {
                out.add(more(ICON_CABLE, asleep.size(), shown - 1));
                break;
            }
            out.add(
                new Entry(
                    WARN,
                    ICON_CABLE,
                    "scc.netcheck.asleep.head",
                    "",
                    "scc.netcheck.asleep.why",
                    new String[] { coords(spot.x(), spot.y(), spot.z()) },
                    "scc.netcheck.asleep.fix",
                    false,
                    0,
                    0,
                    0,
                    0));
        }

        long[] usage = source.slotUsage();
        if (usage != null && usage.length >= 2 && usage[1] > 0L && usage[0] * 100L >= usage[1] * 90L) {
            long pct = usage[0] * 100L / usage[1];
            out.add(
                new Entry(
                    WARN,
                    ICON_CONNECTOR,
                    "scc.netcheck.full.head",
                    Long.toString(pct),
                    "scc.netcheck.full.why",
                    new String[] { Long.toString(usage[0]), Long.toString(usage[1]) },
                    "scc.netcheck.full.fix",
                    false,
                    0,
                    0,
                    0,
                    0));
        }

        int loose = source.looseConnectors();
        if (loose > 0) {
            out.add(
                new Entry(
                    WARN,
                    ICON_CONNECTOR,
                    "scc.netcheck.loose.head",
                    "",
                    "scc.netcheck.loose.why",
                    new String[] { Integer.toString(loose) },
                    "scc.netcheck.loose.fix",
                    false,
                    0,
                    0,
                    0,
                    0));
        }

        List<Processor> processors = safe(source.processors());
        int blind = 0;
        int noinv = 0;
        int blindShown = 0;
        int noinvShown = 0;
        for (Processor processor : processors) {
            if (processor == null) {
                continue;
            }
            if (!processor.hasMachine) {
                blind++;
                if (blindShown < MAX_PER_KIND) {
                    blindShown++;
                    out.add(
                        new Entry(
                            WARN,
                            ICON_CALCULATOR,
                            "scc.netcheck.blind.head",
                            "",
                            "scc.netcheck.blind.why",
                            new String[] { coords(processor.x, processor.y, processor.z) },
                            "scc.netcheck.blind.fix",
                            true,
                            processor.x,
                            processor.y,
                            processor.z,
                            1));
                }
            } else if (!processor.hasInventory) {
                noinv++;
                if (noinvShown < MAX_PER_KIND) {
                    noinvShown++;
                    out.add(
                        new Entry(
                            ERROR,
                            ICON_CALCULATOR,
                            "scc.netcheck.noinv.head",
                            "",
                            "scc.netcheck.noinv.why",
                            new String[] { coords(processor.x, processor.y, processor.z) },
                            "scc.netcheck.noinv.fix",
                            true,
                            processor.x,
                            processor.y,
                            processor.z,
                            1));
                }
            }
        }
        if (blind > blindShown) {
            out.add(more(ICON_CALCULATOR, blind, blindShown));
        }
        if (noinv > noinvShown) {
            out.add(more(ICON_CALCULATOR, noinv, noinvShown));
        }

        boolean hasTerminal = source.hasTerminal();
        if (!hasTerminal) {
            out.add(
                new Entry(
                    WARN,
                    ICON_TERMINAL,
                    "scc.netcheck.noterminal.head",
                    "",
                    "scc.netcheck.noterminal.why",
                    new String[0],
                    "scc.netcheck.noterminal.fix",
                    false,
                    0,
                    0,
                    0,
                    0));
        }
        if (!processors.isEmpty() && !source.hasCrafter()) {
            out.add(
                new Entry(
                    INFO,
                    ICON_CRAFTER,
                    "scc.netcheck.nocrafter.head",
                    "",
                    "scc.netcheck.nocrafter.why",
                    new String[0],
                    "scc.netcheck.nocrafter.fix",
                    false,
                    0,
                    0,
                    0,
                    0));
        }
        if (source.truncated()) {
            out.add(
                new Entry(
                    WARN,
                    ICON_CABLE,
                    "scc.netcheck.truncated.head",
                    "",
                    "scc.netcheck.truncated.why",
                    new String[0],
                    "scc.netcheck.truncated.fix",
                    false,
                    0,
                    0,
                    0,
                    0));
        }

        if (out.size() > MAX_ENTRIES) {
            return new ArrayList<Entry>(out.subList(0, MAX_ENTRIES));
        }
        return out;
    }

    private static Entry more(String icon, int total, int shown) {
        return new Entry(
            INFO,
            icon,
            "scc.netcheck.more.head",
            Integer.toString(total),
            "scc.netcheck.more.why",
            new String[] { Integer.toString(shown) },
            "scc.netcheck.more.fix",
            false,
            0,
            0,
            0,
            0);
    }

    private static String coords(int x, int y, int z) {
        return x + " " + y + " " + z;
    }

    /** Reads the live world through the cached network view; called on the server thread only. */
    public static Source fromWorld(final World world, final NetworkView view) {
        final List<Controller> controllers = new ArrayList<Controller>();
        final List<Processor> processors = new ArrayList<Processor>();
        final boolean[] flags = new boolean[2];
        if (world != null && view != null) {
            for (NetworkView.Site site : view.sites()) {
                int x = site.x();
                int y = site.y();
                int z = site.z();
                if (!world.blockExists(x, y, z)) {
                    continue;
                }
                Block block = world.getBlock(x, y, z);
                if (block instanceof BlockStorageTerminal
                    || block instanceof io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel) {
                    flags[0] = true;
                }
                if (CrafterBlocks.isCrafterCore(block)) {
                    flags[1] = true;
                }
                TileEntity tile = world.getTileEntity(x, y, z);
                if (tile instanceof TileEntityCalculatorController) {
                    TileEntityCalculatorController controller = (TileEntityCalculatorController) tile;
                    controllers.add(
                        new Controller(
                            x,
                            y,
                            z,
                            controller.isOnline(),
                            controller.powerEnabled(),
                            controller.stored(),
                            controller.capacity(),
                            controller.ratePerTick()));
                } else if (tile instanceof TileEntityProcessingCalculator) {
                    TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                    String target = calculator.targetBlockName();
                    boolean hasMachine = target != null && !target.isEmpty();
                    processors
                        .add(new Processor(x, y, z, hasMachine, hasMachine && calculator.machineInFront() != null));
                }
            }
        }
        final long[] usage = view == null ? null : view.slotUsage();
        int loose = 0;
        if (view != null) {
            for (ConnectorRef connector : view.storages()) {
                if (connector == null || !connector.alive()) {
                    continue;
                }
                try {
                    if (connector.storage() == null) {
                        loose++;
                    }
                } catch (RuntimeException ignored) {
                    loose++;
                }
            }
        }
        final int looseConnectors = loose;
        final boolean hasTerminal = flags[0];
        final boolean hasCrafter = flags[1];
        final int nodes = view == null ? 0 : view.nodeCount();
        final List<NetworkView.Asleep> asleep = view == null ? Collections.<NetworkView.Asleep>emptyList()
            : new ArrayList<NetworkView.Asleep>(view.asleep());
        final boolean truncated = view != null && view.truncated();
        return new Source() {

            @Override
            public boolean truncated() {
                return truncated;
            }

            @Override
            public int nodeCount() {
                return nodes;
            }

            @Override
            public List<NetworkView.Asleep> asleep() {
                return asleep;
            }

            @Override
            public long[] slotUsage() {
                return usage;
            }

            @Override
            public int looseConnectors() {
                return looseConnectors;
            }

            @Override
            public List<Processor> processors() {
                return processors;
            }

            @Override
            public List<Controller> controllers() {
                return controllers;
            }

            @Override
            public boolean hasTerminal() {
                return hasTerminal;
            }

            @Override
            public boolean hasCrafter() {
                return hasCrafter;
            }
        };
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? Collections.<T>emptyList() : list;
    }
}
