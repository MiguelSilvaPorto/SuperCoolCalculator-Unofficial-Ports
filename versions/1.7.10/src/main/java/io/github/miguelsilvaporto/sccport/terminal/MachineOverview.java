/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine overview rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/MachineOverview.java and client/screen/MachineOverviewScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.processing.ProcessingEngine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * How the machine overview sorts, filters and describes processing calculators. The server fills
 * the rows from the live world; the screen sorts and filters them on the client.
 */
public final class MachineOverview {

    public static final int FREE = 0;
    public static final int WORKING = 1;
    public static final int BLOCKED = 2;
    public static final int UNLOADED = 3;

    public static final int FILTER_ALL = 0;
    public static final int FILTER_BLOCKED = 1;
    public static final int FILTER_WORKING = 2;
    public static final int FILTER_FREE = 3;
    public static final int FILTER_UNLOADED = 4;

    public static final int SORT_STATE = 0;
    public static final int SORT_NAME = 1;
    public static final int SORT_NEAR = 2;

    public static final String[] FILTER_KEYS = { "scc.machines.filter.all", "scc.machines.filter.blocked",
        "scc.machines.filter.working", "scc.machines.filter.free", "scc.machines.filter.unloaded" };
    public static final String[] SORT_KEYS = { "scc.machines.sort.state", "scc.machines.sort.name",
        "scc.machines.sort.near" };

    public static final int MAX_ROWS = 2000;

    /** One calculator as sent to the window. */
    public static final class Row {

        public final int state;
        public final String icon;
        public final String name;
        public final int x;
        public final int y;
        public final int z;
        public final String statusKey;
        public final String statusArg;
        public final String orderName;
        public final long runsDone;
        public final long runsPlanned;

        public Row(int state, String icon, String name, int x, int y, int z, String statusKey, String statusArg,
            String orderName, long runsDone, long runsPlanned) {
            this.state = Math.max(0, Math.min(UNLOADED, state));
            this.icon = icon == null ? "" : icon;
            this.name = name == null ? "" : name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.statusKey = statusKey == null ? "" : statusKey;
            this.statusArg = statusArg == null ? "" : statusArg;
            this.orderName = orderName == null ? "" : orderName;
            this.runsDone = Math.max(0L, runsDone);
            this.runsPlanned = Math.max(0L, runsPlanned);
        }

        public boolean hasOrder() {
            return !orderName.isEmpty();
        }
    }

    private MachineOverview() {}

    public static boolean passes(Row row, int filter) {
        if (row == null) {
            return false;
        }
        switch (filter) {
            case FILTER_BLOCKED:
                return row.state == BLOCKED;
            case FILTER_WORKING:
                return row.state == WORKING;
            case FILTER_FREE:
                return row.state == FREE;
            case FILTER_UNLOADED:
                return row.state == UNLOADED;
            default:
                return true;
        }
    }

    public static int[] counts(List<Row> rows) {
        int[] counts = new int[4];
        if (rows != null) {
            for (Row row : rows) {
                if (row != null) {
                    counts[Math.max(0, Math.min(3, row.state))]++;
                }
            }
        }
        return counts;
    }

    private static int rank(int state) {
        switch (state) {
            case WORKING:
                return 1;
            case BLOCKED:
                return 0;
            case UNLOADED:
                return 2;
            default:
                return 3;
        }
    }

    /** Rows that pass the filter, in the chosen order. */
    public static List<Row> view(List<Row> rows, int filter, int sort, final double px, final double py,
        final double pz) {
        List<Row> shown = new ArrayList<Row>();
        if (rows != null) {
            for (Row row : rows) {
                if (passes(row, filter)) {
                    shown.add(row);
                }
            }
        }
        final Comparator<Row> byName = new Comparator<Row>() {

            @Override
            public int compare(Row first, Row second) {
                int name = first.name.toLowerCase(Locale.ROOT)
                    .compareTo(second.name.toLowerCase(Locale.ROOT));
                if (name != 0) {
                    return name;
                }
                int state = Integer.compare(rank(first.state), rank(second.state));
                if (state != 0) {
                    return state;
                }
                int x = Integer.compare(first.x, second.x);
                if (x != 0) {
                    return x;
                }
                int y = Integer.compare(first.y, second.y);
                return y != 0 ? y : Integer.compare(first.z, second.z);
            }
        };
        if (sort == SORT_NAME) {
            Collections.sort(shown, byName);
        } else if (sort == SORT_NEAR) {
            Collections.sort(shown, new Comparator<Row>() {

                @Override
                public int compare(Row first, Row second) {
                    double one = distance(first, px, py, pz);
                    double two = distance(second, px, py, pz);
                    int result = Double.compare(one, two);
                    return result != 0 ? result : byName.compare(first, second);
                }
            });
        } else {
            Collections.sort(shown, new Comparator<Row>() {

                @Override
                public int compare(Row first, Row second) {
                    int rank = Integer.compare(rank(first.state), rank(second.state));
                    return rank != 0 ? rank : byName.compare(first, second);
                }
            });
        }
        return shown;
    }

    private static double distance(Row row, double px, double py, double pz) {
        double dx = row.x + 0.5D - px;
        double dy = row.y + 0.5D - py;
        double dz = row.z + 0.5D - pz;
        return dx * dx + dy * dy + dz * dz;
    }

    public static String filterKey(int filter) {
        return FILTER_KEYS[Math.max(0, Math.min(FILTER_KEYS.length - 1, filter))];
    }

    public static String sortKey(int sort) {
        return SORT_KEYS[Math.max(0, Math.min(SORT_KEYS.length - 1, sort))];
    }

    /** Reads the processing calculators of the network; called on the server thread only. */
    public static List<Row> collect(World world, NetworkView view) {
        List<Row> rows = new ArrayList<Row>();
        if (world == null || view == null) {
            return rows;
        }
        List<ProcessingOrderJob> jobs = ProcessingOrders.jobs(world);
        java.util.Map<String, JobMatch> byCalculator = matchJobs(jobs);
        for (NetworkView.Site site : view.sites()) {
            if (rows.size() >= MAX_ROWS) {
                break;
            }
            int x = site.x();
            int y = site.y();
            int z = site.z();
            if (!world.blockExists(x, y, z)) {
                continue;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityProcessingCalculator)) {
                continue;
            }
            TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
            Block own = world.getBlock(x, y, z);
            String ownName = own == null ? "" : String.valueOf(Block.blockRegistry.getNameForObject(own));
            String ownDisplay = displayOf(own);
            String target = calculator.targetBlockName();
            boolean hasMachine = target != null && !target.isEmpty();
            boolean hasInventory = hasMachine && calculator.machineInFront() != null;
            String icon = hasMachine ? target : ownName;
            String name = ownDisplay;
            if (hasMachine) {
                int tx = calculator.targetX();
                int ty = calculator.targetY();
                int tz = calculator.targetZ();
                Block machine = world.blockExists(tx, ty, tz) ? world.getBlock(tx, ty, tz) : null;
                String display = displayOf(machine);
                if (!display.isEmpty()) {
                    name = display;
                }
            }
            if (name.isEmpty()) {
                name = icon;
            }
            JobMatch match = byCalculator.get(x + "," + y + "," + z);
            int state;
            String statusKey;
            String statusArg = "";
            String orderName = "";
            long done = 0L;
            long planned = 0L;
            if (!hasMachine) {
                state = BLOCKED;
                statusKey = "scc.machines.state.nomachine";
            } else if (!hasInventory) {
                state = BLOCKED;
                statusKey = "scc.machines.state.noaccess";
            } else if (match != null) {
                orderName = match.orderName;
                done = match.runsDone;
                planned = match.runsPlanned;
                int matchState = stateOf(match.status);
                state = matchState;
                if (matchState == BLOCKED) {
                    statusKey = statusKeyOf(match.status);
                } else {
                    statusKey = "scc.machines.state.working";
                    statusArg = statusTextKey(match.status);
                }
            } else if (calculator.isWorking()) {
                state = WORKING;
                statusKey = "scc.machines.state.working";
            } else {
                state = FREE;
                statusKey = "scc.machines.state.idle";
            }
            rows.add(new Row(state, icon, name, x, y, z, statusKey, statusArg, orderName, done, planned));
        }
        return rows;
    }

    private static String displayOf(Block block) {
        if (block == null) {
            return "";
        }
        try {
            net.minecraft.item.Item item = net.minecraft.item.Item.getItemFromBlock(block);
            if (item != null) {
                String display = new ItemStack(item).getDisplayName();
                if (display != null && !display.isEmpty()) {
                    return display;
                }
            }
        } catch (RuntimeException ignored) {
            // fall back to the block name below
        }
        try {
            String name = block.getLocalizedName();
            return name == null ? "" : name;
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static final class JobMatch {

        final String status;
        final String orderName;
        final long runsDone;
        final long runsPlanned;

        JobMatch(String status, String orderName, long runsDone, long runsPlanned) {
            this.status = status;
            this.orderName = orderName;
            this.runsDone = runsDone;
            this.runsPlanned = runsPlanned;
        }
    }

    /** One pass over the running orders instead of one pass per calculator. */
    private static java.util.Map<String, JobMatch> matchJobs(List<ProcessingOrderJob> jobs) {
        java.util.Map<String, JobMatch> byCalculator = new java.util.HashMap<String, JobMatch>();
        if (jobs == null) {
            return byCalculator;
        }
        for (ProcessingOrderJob job : jobs) {
            if (job == null || job.isFinished()) {
                continue;
            }
            for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
                String key = use.calculatorX + "," + use.calculatorY + "," + use.calculatorZ;
                if (byCalculator.containsKey(key)) {
                    continue;
                }
                String output = "";
                if (use.stepOutput != null) {
                    ItemStack stack = use.stepOutput.toStack(1);
                    if (stack != null && stack.getItem() != null) {
                        output = stack.getDisplayName();
                    }
                }
                byCalculator.put(key, new JobMatch(use.status, output, use.runsDone, use.runsPlanned));
            }
        }
        return byCalculator;
    }

    /** Waiting states block the machine; active states mean it is working. */
    public static int stateOf(String status) {
        if (status == null || status.isEmpty() || "IDLE".equals(status)) {
            return WORKING;
        }
        if (status.startsWith("WAITING_") || "MACHINE_FULL".equals(status)
            || "STORAGE_FULL".equals(status)
            || status.startsWith("FAILED")) {
            return BLOCKED;
        }
        return WORKING;
    }

    private static String statusKeyOf(String status) {
        if ("WAITING_MACHINE".equals(status)) {
            return "scc.machines.state.missing";
        }
        if ("WAITING_POWER".equals(status) || "WAITING_VOLTAGE".equals(status)) {
            return "scc.machines.state.nopower";
        }
        if ("WAITING_OUTPUT_FULL".equals(status) || "MACHINE_FULL".equals(status)) {
            return "scc.machines.state.full";
        }
        return "scc.machines.state.blocked";
    }

    private static String statusTextKey(String status) {
        if (status == null || status.isEmpty()) {
            return "";
        }
        String lower = status.toLowerCase(Locale.ROOT);
        for (ProcessingEngine.Status value : ProcessingEngine.Status.values()) {
            if (value.name()
                .toLowerCase(Locale.ROOT)
                .equals(lower)) {
                return "scc_processing.state." + lower;
            }
        }
        return "";
    }
}
