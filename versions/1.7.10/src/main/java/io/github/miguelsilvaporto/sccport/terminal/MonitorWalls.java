/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wall joining, rectangle packing, link bits and wall settings merge adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/MonitorWalls.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/** Joins adjacent monitors of the same kind and facing into one up to 8x8 screen. */
public final class MonitorWalls {

    public static final int MAX = 8;
    private static final int FLOOD_LIMIT = 320;
    public static final int LINK_UP = 1;
    public static final int LINK_RIGHT = 2;
    public static final int LINK_DOWN = 4;
    public static final int LINK_LEFT = 8;
    private static final int RECONCILE_EVERY = 10;

    private static final Map<World, Cache> CACHES = Collections.synchronizedMap(new WeakHashMap<World, Cache>());
    private static volatile long version;

    private MonitorWalls() {}

    /** Drops every cached wall after a monitor was placed, removed or its host changed. */
    public static void changed() {
        version++;
    }

    /** Screen-right direction in ForgeDirection order. */
    public static int right(int facing) {
        switch (facing) {
            case 0: // DOWN
            case 1: // UP
            case 2: // NORTH
                return 4; // WEST
            case 4: // WEST
                return 3; // SOUTH
            case 3: // SOUTH
                return 5; // EAST
            case 5: // EAST
                return 2; // NORTH
            default:
                return 4;
        }
    }

    /** Screen-up direction in ForgeDirection order. */
    public static int up(int facing) {
        switch (facing) {
            case 1: // UP
                return 3; // SOUTH
            case 0: // DOWN
                return 2; // NORTH
            default:
                return 1; // UP
        }
    }

    public static boolean hiddenMember(World world, int x, int y, int z, int side) {
        MonitorCell cell = MonitorAccess.cellAt(world, x, y, z, side);
        if (cell == null) {
            return false;
        }
        Wall wall = of(world, cell);
        return wall != null && !wall.isMaster(cell);
    }

    public static Wall of(World world, MonitorCell cell) {
        if (world == null || cell == null || !world.blockExists(cell.x(), cell.y(), cell.z())) {
            return null;
        }
        Cache cache;
        synchronized (CACHES) {
            cache = CACHES.get(world);
            if (cache == null) {
                cache = new Cache();
                CACHES.put(world, cache);
            }
        }
        synchronized (cache) {
            if (cache.version != version) {
                cache.walls.clear();
                cache.version = version;
            }
            Wall cached = cache.walls.get(cell);
            if (cached != null) {
                return cached;
            }
            build(world, cell, cache.walls);
            return cache.walls.get(cell);
        }
    }

    interface Lookup {

        MonitorCell cellFacing(int x, int y, int z, int facing, MonitorKind kind);
    }

    private static void build(World world, MonitorCell start, Map<MonitorCell, Wall> map) {
        List<MonitorCell> seen = flood(start, new Lookup() {

            @Override
            public MonitorCell cellFacing(int x, int y, int z, int facing, MonitorKind kind) {
                return MonitorAccess.cellFacing(world, x, y, z, facing, kind);
            }
        });
        for (Wall wall : pack(start, seen)) {
            for (MonitorCell member : wall.members()) {
                map.put(member, wall);
            }
        }
    }

    /** Finds the connected component of one monitor on its wall plane. */
    static List<MonitorCell> flood(final MonitorCell start, Lookup lookup) {
        int facing = start.facing();
        MonitorKind kind = start.kind();
        int rightDir = right(facing);
        int upDir = up(facing);
        Set<MonitorCell> seen = new HashSet<MonitorCell>();
        ArrayDeque<MonitorCell> queue = new ArrayDeque<MonitorCell>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && seen.size() < FLOOD_LIMIT) {
            MonitorCell current = queue.poll();
            int[] dirs = { rightDir, opposite(rightDir), upDir, opposite(upDir) };
            for (int dir : dirs) {
                int nx = current.x() + MonitorAccess.offsetX(dir);
                int ny = current.y() + MonitorAccess.offsetY(dir);
                int nz = current.z() + MonitorAccess.offsetZ(dir);
                MonitorCell next = lookup.cellFacing(nx, ny, nz, facing, kind);
                if (next != null && next.facing() == facing && next.kind() == kind && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return new ArrayList<MonitorCell>(seen);
    }

    /** Packs the connected component into wall rectangles up to {@link #MAX} blocks each side. */
    static List<Wall> pack(MonitorCell start, List<MonitorCell> cells) {
        int facing = start.facing();
        MonitorKind kind = start.kind();
        int rightDir = right(facing);
        int upDir = up(facing);
        final int originX = start.x();
        final int originY = start.y();
        final int originZ = start.z();
        Map<Long, MonitorCell> byCoord = new HashMap<Long, MonitorCell>();
        List<long[]> order = new ArrayList<long[]>();
        for (MonitorCell cell : cells) {
            int dx = cell.x() - originX;
            int dy = cell.y() - originY;
            int dz = cell.z() - originZ;
            int col = dx * MonitorAccess.offsetX(rightDir) + dy * MonitorAccess.offsetY(rightDir)
                + dz * MonitorAccess.offsetZ(rightDir);
            int row = -(dx * MonitorAccess.offsetX(upDir) + dy * MonitorAccess.offsetY(upDir)
                + dz * MonitorAccess.offsetZ(upDir));
            byCoord.put(coordKey(col, row), cell);
            order.add(new long[] { row, col });
        }
        Collections.sort(order, (a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));

        List<Wall> walls = new ArrayList<Wall>();
        Set<Long> used = new HashSet<Long>();
        for (long[] at : order) {
            int row = (int) at[0];
            int col = (int) at[1];
            if (used.contains(coordKey(col, row))) {
                continue;
            }
            int width = 1;
            while (width < MAX && free(byCoord, used, col + width, row)) {
                width++;
            }
            int height;
            outer: for (height = 1; height < MAX; height++) {
                for (int c = col; c < col + width; c++) {
                    if (!free(byCoord, used, c, row + height)) {
                        break outer;
                    }
                }
            }
            List<MonitorCell> members = new ArrayList<MonitorCell>(width * height);
            for (int r = row; r < row + height; r++) {
                for (int c = col; c < col + width; c++) {
                    long key = coordKey(c, r);
                    used.add(key);
                    MonitorCell member = byCoord.get(key);
                    if (member != null) {
                        members.add(member);
                    }
                }
            }
            MonitorCell master = byCoord.get(coordKey(col, row));
            if (master == null || members.isEmpty()) {
                continue;
            }
            walls.add(
                new Wall(
                    master,
                    width,
                    height,
                    facing,
                    kind,
                    rightDir,
                    upDir,
                    Collections.unmodifiableList(members)));
        }
        return walls;
    }

    private static int opposite(int direction) {
        switch (direction) {
            case 0:
                return 1;
            case 1:
                return 0;
            case 2:
                return 3;
            case 3:
                return 2;
            case 4:
                return 5;
            case 5:
                return 4;
            default:
                return direction;
        }
    }

    private static boolean free(Map<Long, MonitorCell> map, Set<Long> used, int col, int row) {
        long key = coordKey(col, row);
        return map.containsKey(key) && !used.contains(key);
    }

    private static long coordKey(int col, int row) {
        return (long) col << 32 ^ row & 0xFFFFFFFFL;
    }

    /** Bit mask of the wall neighbours on the four screen edges, for one monitor cell. */
    public static int links(World world, int x, int y, int z, int side) {
        MonitorCell cell = MonitorAccess.cellAt(world, x, y, z, side);
        if (cell == null) {
            return 0;
        }
        Wall wall = of(world, cell);
        if (wall == null) {
            return 0;
        }
        return linkMask(wall, cell);
    }

    static int linkMask(Wall wall, MonitorCell cell) {
        if (wall == null || cell == null) {
            return 0;
        }
        int dx = cell.x() - wall.master.x();
        int dy = cell.y() - wall.master.y();
        int dz = cell.z() - wall.master.z();
        int rightDir = wall.right;
        int upDir = wall.up;
        int col = dx * MonitorAccess.offsetX(rightDir) + dy * MonitorAccess.offsetY(rightDir)
            + dz * MonitorAccess.offsetZ(rightDir);
        int row = -(dx * MonitorAccess.offsetX(upDir) + dy * MonitorAccess.offsetY(upDir)
            + dz * MonitorAccess.offsetZ(upDir));
        int mask = 0;
        if (row > 0) {
            mask |= LINK_UP;
        }
        if (col < wall.width - 1) {
            mask |= LINK_RIGHT;
        }
        if (row < wall.height - 1) {
            mask |= LINK_DOWN;
        }
        if (col > 0) {
            mask |= LINK_LEFT;
        }
        return mask;
    }

    /**
     * Merges the wall settings of all members of a wall (newest wins, otherwise most common)
     * every 10 ticks on the server. A single monitor has nothing to merge.
     */
    public static void reconcile(World world, int x, int y, int z, int side) {
        if (world == null || world.isRemote) {
            return;
        }
        long now = world.getTotalWorldTime();
        if (now % RECONCILE_EVERY != 0L) {
            return;
        }
        MonitorCell cell = MonitorAccess.cellAt(world, x, y, z, side);
        if (cell == null) {
            return;
        }
        Wall wall = of(world, cell);
        if (wall == null || !wall.isMaster(cell) || wall.width == 1 && wall.height == 1
            || wall.kind == MonitorKind.CRAFTING) {
            return;
        }
        long wallKey = (((((long) wall.master.x() * 31L + wall.width) * 31L + wall.height) * 31L
            + wall.facing()) * 31L)
            + wall.master.side()
            + 2L;
        List<Object[]> members = new ArrayList<Object[]>(wall.members.size());
        for (MonitorCell member : wall.members) {
            Shared shared = MonitorAccess.sharedState(world, member);
            if (shared == null) {
                continue;
            }
            MonitorWallSync sync = shared.wallSync();
            NBTTagCompound settings = shared.wallSettings();
            if (sync.last == null) {
                sync.last = settings;
            } else if (!settings.equals(sync.last)) {
                sync.stamp = now;
                sync.last = settings;
            }
            members.add(new Object[] { member, shared });
        }
        if (members.isEmpty()) {
            return;
        }
        boolean sameKey = true;
        for (Object[] entry : members) {
            if (((Shared) entry[1]).wallSync().wallKey != wallKey) {
                sameKey = false;
                break;
            }
        }
        Shared source = null;
        if (sameKey) {
            source = (Shared) members.get(0)[1];
            for (Object[] entry : members) {
                Shared candidate = (Shared) entry[1];
                if (candidate.wallSync().stamp > source.wallSync().stamp) {
                    source = candidate;
                }
            }
        } else {
            Map<NBTTagCompound, int[]> counts = new HashMap<NBTTagCompound, int[]>();
            Map<NBTTagCompound, Shared> oldest = new HashMap<NBTTagCompound, Shared>();
            for (Object[] entry : members) {
                Shared candidate = (Shared) entry[1];
                NBTTagCompound tag = candidate.wallSync().last;
                if (tag == null || tag.hasNoTags()) {
                    continue;
                }
                int[] count = counts.get(tag);
                if (count == null) {
                    count = new int[1];
                    counts.put(tag, count);
                }
                count[0]++;
                Shared current = oldest.get(tag);
                if (current == null || candidate.wallSync().stamp < current.wallSync().stamp) {
                    oldest.put(tag, candidate);
                }
            }
            NBTTagCompound chosenTag = null;
            for (Map.Entry<NBTTagCompound, int[]> entry : counts.entrySet()) {
                if (chosenTag == null) {
                    chosenTag = entry.getKey();
                    continue;
                }
                int count = entry.getValue()[0];
                int best = counts.get(chosenTag)[0];
                if (count > best || count == best && oldest.get(entry.getKey()).wallSync().stamp
                    < oldest.get(chosenTag).wallSync().stamp) {
                    chosenTag = entry.getKey();
                }
            }
            if (chosenTag != null) {
                source = oldest.get(chosenTag);
            }
        }
        NBTTagCompound chosen = source == null ? null : source.wallSync().last;
        for (Object[] entry : members) {
            MonitorCell member = (MonitorCell) entry[0];
            Shared shared = (Shared) entry[1];
            MonitorWallSync sync = shared.wallSync();
            if (chosen != null && shared != source && !chosen.equals(sync.last)) {
                shared.applyWallSettings((NBTTagCompound) chosen.copy());
                sync.last = shared.wallSettings();
                sync.stamp = source.wallSync().stamp;
                MonitorAccess.markDirty(world, member);
            }
            if (sync.wallKey != wallKey) {
                sync.wallKey = wallKey;
                MonitorAccess.markDirty(world, member);
            }
        }
    }

    /** Settings of one monitor that are shared across a wall. */
    public interface Shared {

        NBTTagCompound wallSettings();

        void applyWallSettings(NBTTagCompound tag);

        MonitorWallSync wallSync();
    }

    /** One rectangular wall; master is its top-left monitor cell. */
    public static final class Wall {

        private final MonitorCell master;
        private final int width;
        private final int height;
        private final int facing;
        private final MonitorKind kind;
        private final int right;
        private final int up;
        private final List<MonitorCell> members;

        Wall(MonitorCell master, int width, int height, int facing, MonitorKind kind, int right, int up,
            List<MonitorCell> members) {
            this.master = master;
            this.width = width;
            this.height = height;
            this.facing = facing;
            this.kind = kind;
            this.right = right;
            this.up = up;
            this.members = members;
        }

        public MonitorCell master() {
            return master;
        }

        public MonitorCell masterCell() {
            return master;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        public int facing() {
            return facing;
        }

        public MonitorKind kind() {
            return kind;
        }

        public int right() {
            return right;
        }

        public int up() {
            return up;
        }

        public List<MonitorCell> members() {
            return members;
        }

        public boolean isMaster(MonitorCell cell) {
            return cell != null && master.equals(cell);
        }

        public boolean isMaster(int x, int y, int z, int side) {
            return master.x() == x && master.y() == y && master.z() == z && master.side() == side;
        }
    }

    private static final class Cache {

        long version = -1L;
        final Map<MonitorCell, Wall> walls = new HashMap<MonitorCell, Wall>();
    }
}
