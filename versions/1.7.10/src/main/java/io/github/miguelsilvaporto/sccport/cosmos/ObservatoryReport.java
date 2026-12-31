/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Factory report of the Stellar Observatory, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/FactoryReport.java. The port keeps the same report keys where
 * 1.7.10 has an equivalent, using int arrays for state counts and history because 1.7.10 has
 * no NBTTagCompound long arrays. See docs/research/sky-events.md §5.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Live scan of a network for the observatory window, hologram summary and tests. */
public final class ObservatoryReport {

    public static final int STATE_WORK = 0;
    public static final int STATE_WAIT = 1;
    public static final int STATE_BLOCK = 2;
    public static final int STATE_IDLE = 3;
    public static final int STATE_COUNT = 10;

    private ObservatoryReport() {}

    public static int utilPerMille(int working, int total) {
        if (total <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(1000, working * 1000 / total));
    }

    public static int stateIndex(TileEntity tile) {
        if (tile == null) {
            return -1;
        }
        try {
            if (tile instanceof TileEntityProcessingCalculator) {
                return ((TileEntityProcessingCalculator) tile).isWorking() ? STATE_WORK : STATE_IDLE;
            }
            if (tile instanceof TileEntityCalculationCrafter) {
                return ((TileEntityCalculationCrafter) tile).isBusy() ? STATE_WORK : STATE_IDLE;
            }
            if (tile instanceof TileEntityStarForge) {
                return ((TileEntityStarForge) tile).phase() != TileEntityStarForge.Phase.IDLE ? STATE_WORK : STATE_IDLE;
            }
            if (tile instanceof TileEntityStarQuarry) {
                TileEntityStarQuarry quarry = (TileEntityStarQuarry) tile;
                return quarry.core() != null && isBusyText(
                    quarry.core()
                        .status()) ? STATE_WORK : STATE_IDLE;
            }
            if (tile instanceof TileEntitySkyHarvester) {
                TileEntitySkyHarvester harvester = (TileEntitySkyHarvester) tile;
                return harvester.core() != null && isBusyText(
                    harvester.core()
                        .status()) ? STATE_WORK : STATE_IDLE;
            }
            if (tile instanceof TileEntityBreakingCalculator) {
                return isBusyText(((TileEntityBreakingCalculator) tile).status()) ? STATE_WORK : STATE_IDLE;
            }
        } catch (Throwable ignored) {
            return STATE_IDLE;
        }
        return -1;
    }

    private static boolean isBusyText(String status) {
        if (status == null) {
            return false;
        }
        String lower = status.toLowerCase(Locale.ROOT);
        return !(lower.isEmpty() || lower.contains("idle") || lower.contains("off") || lower.contains("wait"));
    }

    private static String statusText(TileEntity tile) {
        try {
            if (tile instanceof TileEntityProcessingCalculator) {
                return ((TileEntityProcessingCalculator) tile).isWorking() ? "working" : "idle";
            }
            if (tile instanceof TileEntityCalculationCrafter) {
                return ((TileEntityCalculationCrafter) tile).status();
            }
            if (tile instanceof TileEntityStarForge) {
                return ((TileEntityStarForge) tile).status();
            }
            if (tile instanceof TileEntityStarQuarry) {
                return ((TileEntityStarQuarry) tile).core() == null ? ""
                    : ((TileEntityStarQuarry) tile).core()
                        .status();
            }
            if (tile instanceof TileEntitySkyHarvester) {
                return ((TileEntitySkyHarvester) tile).core() == null ? ""
                    : ((TileEntitySkyHarvester) tile).core()
                        .status();
            }
            if (tile instanceof TileEntityBreakingCalculator) {
                return ((TileEntityBreakingCalculator) tile).status();
            }
        } catch (Throwable ignored) {
            return "";
        }
        return "";
    }

    private static String blockId(Block block) {
        try {
            Object name = Block.blockRegistry.getNameForObject(block);
            return name == null ? "" : String.valueOf(name);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String label(Block block) {
        try {
            String text = block.getLocalizedName();
            return text == null || text.isEmpty() ? blockId(block) : text;
        } catch (Throwable ignored) {
            return blockId(block);
        }
    }

    private static String kindOfBlock(String id) {
        String lower = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (lower.contains("cable")) {
            return "cable";
        }
        if (lower.contains("storage") && !lower.contains("terminal")) {
            return "storage";
        }
        if (lower.contains("controller")) {
            return "controller";
        }
        if (lower.contains("terminal")) {
            return "terminal";
        }
        if (lower.contains("observatory")) {
            return "observatory";
        }
        return "machine";
    }

    /** Everything the report needs from the live world; also used by tests with fake worlds. */
    public static final class Scan {

        public TileEntityCalculatorController controller;
        public final List<NBTTagCompound> machines = new ArrayList<NBTTagCompound>();
        public final Map<String, int[]> groups = new LinkedHashMap<String, int[]>();
        public final Map<String, String> groupLabels = new LinkedHashMap<String, String>();
        public int totalMachines;
        public int working;
        public int blocked;
        public int waiting;
        public int idle;
        public int activeOrders;
        public long leadTicks;
        public long leadMax;
        public long feIn;
        public long feOut;
        public long stored;
        public long capacity;
        public long batteryStored;
        public long batteryCapacity;
        public int nodes;
        public boolean online;
        public boolean controllerPresent;
        public int asleep;
        public List<NBTTagCompound> mapSites = new ArrayList<NBTTagCompound>();
    }

    public static Scan scan(World world, NetworkView view) {
        Scan scan = new Scan();
        if (view == null) {
            return scan;
        }
        scan.nodes = view.nodeCount();
        scan.asleep = view.asleep()
            .size();
        for (NetworkView.Site site : view.sites()) {
            if (world == null || !world.blockExists(site.x(), site.y(), site.z())) {
                continue;
            }
            try {
                Block block = world.getBlock(site.x(), site.y(), site.z());
                if (block == null) {
                    continue;
                }
                String id = blockId(block);
                String label = label(block);
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityCalculatorController) {
                    scan.controllerPresent = true;
                    TileEntityCalculatorController candidate = (TileEntityCalculatorController) tile;
                    if (scan.controller == null || candidate.isOnline() && !scan.controller.isOnline()) {
                        scan.controller = candidate;
                    }
                }
                int state = stateIndex(tile);
                if (state >= 0) {
                    scan.totalMachines++;
                    if (state == STATE_WORK) {
                        scan.working++;
                    } else if (state == STATE_WAIT) {
                        scan.waiting++;
                    } else if (state == STATE_BLOCK) {
                        scan.blocked++;
                    } else {
                        scan.idle++;
                    }
                    int[] counts = scan.groups.get(id);
                    if (counts == null) {
                        counts = new int[] { 0, 0 };
                        scan.groups.put(id, counts);
                        scan.groupLabels.put(id, label);
                    }
                    counts[0]++;
                    if (state == STATE_WORK) {
                        counts[1]++;
                    }
                    NBTTagCompound machine = new NBTTagCompound();
                    machine.setString(
                        "k",
                        tile.getClass()
                            .getName());
                    machine.setString("g", id);
                    machine.setString("i", id);
                    machine.setString("l", label);
                    machine.setLong("p", TileEntityChronoDial.packPos(site.x(), site.y(), site.z()));
                    int[] states = new int[STATE_COUNT];
                    states[state] = 1;
                    machine.setIntArray("s", states);
                    machine.setString("lk", id);
                    machine.setString("ls", statusText(tile));
                    machine.setString("li", "");
                    scan.machines.add(machine);
                }
            } catch (Throwable ignored) {
                // A broken foreign block must not break the report.
            }
        }
        if (scan.controller != null) {
            scan.online = scan.controller.isOnline();
            scan.stored = scan.controller.stored();
            scan.capacity = scan.controller.capacity();
            scan.feIn = scan.controller.fedLastSecondValue();
            scan.feOut = scan.controller.usedLastSecond();
            scan.batteryStored = scan.controller.batteryStored();
            scan.batteryCapacity = scan.controller.batteryCapacity();
        }
        if (world != null) {
            try {
                for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
                    if (job != null && !job.isFinished()) {
                        scan.activeOrders++;
                        long remaining = Math.max(0L, job.estimatedTicksRemaining());
                        scan.leadTicks += remaining;
                        scan.leadMax = Math.max(scan.leadMax, remaining);
                    }
                }
            } catch (Throwable ignored) {
                // Order store may not be initialized in a single player world; counts stay zero.
            }
        }
        try {
            ControllerSyncData.NetworkViewBase base = ControllerSyncData.captureNetwork(world, view);
            if (base != null && base.mapSites != null) {
                int max = Math.min(6000, base.mapSites.size());
                for (int i = 0; i < max; i++) {
                    ControllerSyncData.MapSite site = base.mapSites.get(i);
                    NBTTagCompound tag = new NBTTagCompound();
                    tag.setInteger("x", site.x());
                    tag.setInteger("y", site.y());
                    tag.setInteger("z", site.z());
                    tag.setString("k", site.kind());
                    tag.setString("n", site.name());
                    scan.mapSites.add(tag);
                }
            }
        } catch (Throwable ignored) {
            // Map sites are optional if the network is being rescanned.
        }
        return scan;
    }

    /** Report tag consumed by the window; history is [window][series], arrays are padded to 12/24/30. */
    public static NBTTagCompound build(World world, NetworkView view, TileEntityObservatory tile, int window) {
        int win = Math.max(0, Math.min(2, window));
        Scan scan = scan(world, view);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("win", win);
        tag.setInteger("nodes", scan.nodes);
        boolean logging = io.github.miguelsilvaporto.sccport.controller.ControllerConfig.get()
            .factoryLog();
        int ok = scan.controller == null ? -1 : (logging ? 1 : 0);
        tag.setInteger("ok", ok);
        tag.setInteger("online", scan.online ? 1 : 0);
        tag.setInteger("util", utilPerMille(scan.working, scan.totalMachines));
        int[] totals = new int[STATE_COUNT];
        totals[STATE_WORK] = scan.working;
        totals[STATE_WAIT] = scan.waiting;
        totals[STATE_BLOCK] = scan.blocked;
        totals[STATE_IDLE] = scan.idle;
        tag.setIntArray("tot", totals);
        tag.setLong("feIn", scan.feIn);
        tag.setLong("feOut", scan.feOut);
        tag.setLong("stored", scan.stored);
        tag.setLong("capacity", scan.capacity);
        tag.setLong("batteryStored", scan.batteryStored);
        tag.setLong("batteryCapacity", scan.batteryCapacity);
        tag.setInteger(
            "fill",
            scan.capacity <= 0 ? 0 : (int) Math.max(0L, Math.min(100L, scan.stored * 100L / scan.capacity)));
        tag.setInteger("jobs", scan.activeOrders);
        tag.setInteger("lead", (int) Math.min(Integer.MAX_VALUE, scan.leadTicks));
        tag.setInteger("leadMax", (int) Math.min(Integer.MAX_VALUE, scan.leadMax));
        tag.setInteger("offline", scan.controller != null && !scan.online ? 1 : 0);
        tag.setInteger("asleep", scan.asleep);
        NBTTagList machines = new NBTTagList();
        for (NBTTagCompound machine : scan.machines) {
            machines.appendTag(machine);
        }
        tag.setTag("m", machines);
        NBTTagList groups = new NBTTagList();
        for (Map.Entry<String, int[]> entry : scan.groups.entrySet()) {
            NBTTagCompound group = new NBTTagCompound();
            group.setString("g", entry.getKey());
            group.setString("i", entry.getKey());
            group.setString("l", scan.groupLabels.get(entry.getKey()));
            int[] value = entry.getValue();
            group.setInteger("n", value[0]);
            group.setInteger("w", value[1]);
            group.setInteger("util", utilPerMille(value[1], value[0]));
            groups.appendTag(group);
        }
        tag.setTag("g", groups);
        NBTTagList map = new NBTTagList();
        for (NBTTagCompound site : scan.mapSites) {
            map.appendTag(site);
        }
        tag.setTag("map", map);
        NBTTagList blockers = new NBTTagList();
        tag.setTag("blk", blockers);
        // History series supplied by the tile entity; absent when recording is off or fresh.
        int[] util = tile == null ? new int[0] : tile.history(window, 0);
        tag.setIntArray("hu", util);
        tag.setIntArray("hi", tile == null ? new int[0] : tile.history(window, 1));
        tag.setIntArray("ho", tile == null ? new int[0] : tile.history(window, 2));
        tag.setIntArray("hb", tile == null ? new int[0] : tile.history(window, 3));
        tag.setIntArray("hl", tile == null ? new int[0] : tile.history(window, 4));
        tag.setIntArray("hj", tile == null ? new int[0] : tile.history(window, 5));
        tag.setInteger("slotTicks", tile == null ? 1 : tile.slotTicks());
        tag.setLong("now", world == null ? 0L : world.getTotalWorldTime());
        tag.setLong("since", tile == null ? 0L : tile.since());
        tag.setInteger("covered", tile == null ? 0 : tile.coveredSamples(window));
        return tag;
    }

    /** Compact tag for the hologram (same summary keys as the original). */
    public static NBTTagCompound summary(World world, NetworkView view, TileEntityObservatory tile) {
        NBTTagCompound full = build(world, view, tile, 0);
        NBTTagCompound summary = new NBTTagCompound();
        int online = full.getInteger("online");
        int ok = full.getInteger("ok");
        summary.setInteger("on", ok < 0 ? -1 : online);
        NBTTagList machines = full.getTagList("m", 10);
        summary.setInteger("m", machines.tagCount());
        summary.setInteger("u", full.getInteger("util"));
        summary.setInteger("w", full.getIntArray("tot")[STATE_BLOCK]);
        int[] utilHistory = full.getIntArray("hu");
        int[] padded = new int[12];
        int offset = Math.max(0, 12 - utilHistory.length);
        for (int i = offset; i < 12 && i - offset < utilHistory.length; i++) {
            padded[i] = utilHistory[i - offset];
        }
        summary.setIntArray("h", padded);
        int topUtil = 0;
        String topIcon = "";
        NBTTagList groups = full.getTagList("g", 10);
        for (int i = 0; i < groups.tagCount(); i++) {
            NBTTagCompound group = groups.getCompoundTagAt(i);
            if (group.getInteger("util") > topUtil) {
                topUtil = group.getInteger("util");
                topIcon = group.getString("i");
            }
        }
        summary.setString("tg", topIcon);
        summary.setInteger("tu", topUtil);
        summary.setInteger("j", full.getInteger("jobs"));
        int capacity = (int) full.getLong("capacity");
        summary.setInteger("fi", capacity <= 0 ? 0 : (int) Math.min(100L, full.getLong("feIn") * 100L / capacity));
        summary.setInteger("fo", capacity <= 0 ? 0 : (int) Math.min(100L, full.getLong("feOut") * 100L / capacity));
        int hints = 0;
        if (full.getInteger("util") < 250 && machines.tagCount() > 0) {
            hints++;
        }
        if (full.getIntArray("tot")[STATE_BLOCK] > 0) {
            hints++;
        }
        if (full.getInteger("offline") > 0) {
            hints++;
        }
        summary.setInteger("s", hints);
        return summary;
    }
}
