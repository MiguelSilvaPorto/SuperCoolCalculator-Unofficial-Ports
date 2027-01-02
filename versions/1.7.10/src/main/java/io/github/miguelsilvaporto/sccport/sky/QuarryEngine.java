/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Quarry rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/network/StarQuarryBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockOre;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.breaking.BlockItems;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Pure server logic of the Star Quarry: area fields, cards, power, working budget, safety checks,
 * drops, buffer/overflow, hole packing, refill, fluids, orbital loot and NBT. The tile entity
 * only forwards world access through {@link QuarryWorld}; loading never queries the world.
 */
public final class QuarryEngine {

    public static final int ORBITAL_FE = SkyConfig.ORBITAL_FE;
    public static final int SCAN_BUDGET = 512;
    public static final int AIR_BUDGET = 8192;
    public static final int ESTIMATE_BUDGET = 2048;
    public static final long ESTIMATE_LIMIT = 3000000L;
    public static final int CARD_SLOTS = 6;
    public static final int BUFFER_SLOTS = 9;
    public static final int FILL_SLOT = 15;
    public static final int SURVEY_SLOT = 16;
    public static final int MACHINE_SLOTS = 17;
    public static final int F_WIDTH = 0;
    public static final int F_LENGTH = 1;
    public static final int F_DEPTH = 2;
    public static final int F_AHEAD = 3;
    public static final int F_SIDE = 4;
    public static final int F_HEIGHT = 5;
    public static final int FIELDS = 6;
    private static final short NO_HOLE = -32768;
    private static final int LOAD_WAIT = 400;
    private static final int STEP_SKIP = 0;
    private static final int STEP_MINED = 1;
    private static final int STEP_WAIT = -1;

    public static final class Stats {

        public final int maxSide;
        public final int maxDepth;
        public final int ticks;
        public final int layers;
        public final int columns;
        public final int fortune;
        public final int harvest;
        public final int fePerBlock;
        public final int energyCap;
        public final int orbitalTicks;

        public Stats(int maxSide, int maxDepth, int ticks, int layers, int columns, int fortune, int harvest,
            int fePerBlock, int energyCap, int orbitalTicks) {
            this.maxSide = maxSide;
            this.maxDepth = maxDepth;
            this.ticks = Math.max(1, ticks);
            this.layers = Math.max(1, layers);
            this.columns = Math.max(1, columns);
            this.fortune = fortune;
            this.harvest = harvest;
            this.fePerBlock = Math.max(0, fePerBlock);
            this.energyCap = energyCap;
            this.orbitalTicks = Math.max(1, orbitalTicks);
        }

        public double blocksPerSecond() {
            return 20.0D / ticks * layers * columns;
        }
    }

    public static final class Tile {

        private final int x0;
        private final int z0;
        private final int wx;
        private final int wz;
        private final long base;
        private final long size;

        Tile(int x0, int z0, int wx, int wz, long base, long size) {
            this.x0 = x0;
            this.z0 = z0;
            this.wx = wx;
            this.wz = wz;
            this.base = base;
            this.size = size;
        }

        public int x0() {
            return x0;
        }

        public int z0() {
            return z0;
        }

        public int wx() {
            return wx;
        }

        public int wz() {
            return wz;
        }

        public long base() {
            return base;
        }

        public long size() {
            return size;
        }

        public int chunkX() {
            return x0 >> 4;
        }

        public int chunkZ() {
            return z0 >> 4;
        }

        public long chunk() {
            return packChunk(chunkX(), chunkZ());
        }

        public long end() {
            return base + size;
        }
    }

    public static final class Area {

        /**
         * From this side on it digs chunk by chunk, each one all the way down. The original does so from 97 on; here
         * every smaller area fits into nine chunks, which are kept loaded together.
         */
        public static final int TILED_FROM = 33;
        private final int minX;
        private final int minY;
        private final int minZ;
        private final int maxX;
        private final int maxY;
        private final int maxZ;
        private final int layers;

        Area(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int layers) {
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.layers = Math.max(1, layers);
        }

        public int minX() {
            return minX;
        }

        public int minY() {
            return minY;
        }

        public int minZ() {
            return minZ;
        }

        public int maxX() {
            return maxX;
        }

        public int maxY() {
            return maxY;
        }

        public int maxZ() {
            return maxZ;
        }

        public int sizeX() {
            return maxX - minX + 1;
        }

        public int sizeY() {
            return maxY - minY + 1;
        }

        public int sizeZ() {
            return maxZ - minZ + 1;
        }

        public long volume() {
            return (long) sizeX() * sizeY() * sizeZ();
        }

        public boolean tiled() {
            return sizeX() >= TILED_FROM || sizeZ() >= TILED_FROM;
        }

        /** How many chunks are kept loaded at once. */
        int chunksHeld() {
            return tiled() ? 2 : 9;
        }

        /**
         * True when a saved place in the order of older versions means another block now: areas below 97 were dug in
         * layers, and larger ones left out most blocks unless they began at the edge of a chunk.
         */
        boolean orderChanged() {
            return tiled();
        }

        public long slots() {
            long value = (sizeY() + layers - 1) / layers;
            return value * layers;
        }

        public long total() {
            return slots() * sizeX() * sizeZ();
        }

        /** Returns {x,y,z} or null for padding slots. */
        /** Where the slab ends that is dug column by column from here: all its places come before deeper ones. */
        long bandEnd(long cursor) {
            if (tiled()) {
                Tile tile = tile(cursor, slots());
                long band = (long) tile.wx * tile.wz * layers;
                long end = tile.base + ((cursor - tile.base) / band + 1) * band;
                return Math.min(total(), Math.min(end, tile.base + (long) tile.wx * tile.wz * sizeY()));
            }
            long band = (long) sizeX() * sizeZ() * layers;
            return Math.min(total(), (cursor / band + 1) * band);
        }

        public int[] at(long cursor) {
            if (cursor < 0L || cursor >= total()) {
                return null;
            }
            if (tiled()) {
                Tile tile = tile(cursor, slots());
                long local = cursor - tile.base;
                long layerBlock = (long) tile.wx * tile.wz * layers;
                long group = local / layerBlock;
                long rem = local % layerBlock;
                long column = rem / layers;
                long yIndex = group * layers + rem % layers;
                if (yIndex >= sizeY()) {
                    return null;
                }
                int zRow = (int) (column / tile.wx);
                int xCol = (int) (column % tile.wx);
                if ((zRow & 1) == 1) {
                    xCol = tile.wx - 1 - xCol;
                }
                return new int[] { tile.x0 + xCol, maxY - (int) yIndex, tile.z0 + zRow };
            }
            int sx = sizeX();
            int sz = sizeZ();
            long columns = (long) sx * sz;
            long layerBlock = columns * layers;
            long group = cursor / layerBlock;
            long rem = cursor % layerBlock;
            long column = rem / layers;
            long yIndex = group * layers + rem % layers;
            if (yIndex >= sizeY()) {
                return null;
            }
            int zRow = (int) (column / sx);
            int xCol = (int) (column % sx);
            if ((zRow & 1) == 1) {
                xCol = sx - 1 - xCol;
            }
            return new int[] { minX + xCol, maxY - (int) yIndex, minZ + zRow };
        }

        public Tile tile(long cursor, long slots) {
            int sx = sizeX();
            long zIndex = Math.max(0L, cursor / (slots * sx));
            int z0 = Math.max(minZ, (minZ + (int) Math.min(zIndex, sizeZ() - 1)) >> 4 << 4);
            int wz = Math.min(maxZ, (z0 & -16) + 15) - z0 + 1;
            long rowBase = slots * sx * (z0 - minZ);
            long xIndex = Math.max(0L, (cursor - rowBase) / (slots * wz));
            int x0 = Math.max(minX, (minX + (int) Math.min(xIndex, sx - 1)) >> 4 << 4);
            int wx = Math.min(maxX, (x0 & -16) + 15) - x0 + 1;
            long base = rowBase + slots * wz * (x0 - minX);
            return new Tile(x0, z0, wx, wz, base, slots * wx * wz);
        }

        public Tile tileOfChunk(long chunk, long slots) {
            int cx = unpackChunkX(chunk) << 4;
            int cz = unpackChunkZ(chunk) << 4;
            int x0 = Math.max(minX, cx);
            int z0 = Math.max(minZ, cz);
            int wx = Math.min(maxX, (x0 & -16) + 15) - x0 + 1;
            int wz = Math.min(maxZ, (z0 & -16) + 15) - z0 + 1;
            long base = slots * sizeX() * (z0 - minZ) + slots * wz * (x0 - minX);
            return new Tile(x0, z0, wx, wz, base, slots * wx * wz);
        }

        public boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    public static final class Flight {

        private final int x;
        private final int y;
        private final int z;
        private final int blockId;
        private final int meta;
        private final long start;

        public Flight(int x, int y, int z, int blockId, int meta, long start) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.blockId = blockId;
            this.meta = meta;
            this.start = start;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        public int blockId() {
            return blockId;
        }

        public int meta() {
            return meta;
        }

        public long start() {
            return start;
        }
    }

    private SccTier tier;
    private Stats stats;
    private static final int[] DEFAULT_FIELDS = new int[] { 8, 8, 8, 1, -3, 0 };
    private final int[] fields = DEFAULT_FIELDS.clone();
    private final ItemStack[] slots = new ItemStack[MACHINE_SLOTS];
    private final List<ItemStack> overflow = new ArrayList<ItemStack>();
    private final Map<String, Long> found = new LinkedHashMap<String, Long>();
    private final Map<String, Integer> estimate = new LinkedHashMap<String, Integer>();
    private final List<ItemStack> gathered = new ArrayList<ItemStack>();
    static final int MAX_FLIGHTS = 64;
    private final List<Flight> flights = new ArrayList<Flight>();
    private final List<int[]> pendingFx = new ArrayList<int[]>(12);
    private int x;
    private int y;
    private int z;
    private int facing;
    private int dimensionId;
    private int maxBuildHeight = 256;
    private UUID owner;
    private String ownerName = "";
    private boolean running;
    private boolean refillPit;
    private boolean replaceFluids;
    private boolean surveyActive;
    private Item fillItem = Item.getItemFromBlock(Blocks.cobblestone);
    private long cursor;
    /** The slab whose liquids are being taken out first, and how far that has come; not saved, it costs one look. */
    private long drainEnd;
    private long drainFrom;
    private long drainAt;
    /** Water closes a gap between two sources again, so the slab is gone over until it stays dry. */
    private int drainPasses;
    private boolean drainFound;
    private long fillCursor;
    private long filled;
    private long mined;
    private long skipped;
    private long voided;
    private long sealed;
    private int energy;
    private int lastCost;
    private int cooldown;
    private String status = "idle";
    private boolean oldOrder;
    private short[] holeTop;
    private int holeMinX;
    private int holeMinZ;
    private int holeSizeX;
    private int holeMaxY = Integer.MIN_VALUE;
    private byte[] holePacked;
    private long gameTime;
    private int orbitalKinds;
    private int estimateStep = 1;
    private long scanCursor = -1L;
    private int unknown;
    private boolean estimateDone;
    private int lastComparator = -1;
    private boolean syncDirty;
    private boolean dirty;
    private String stepError;
    private ItemFilter cachedFilter;
    private int filterStamp = -1;
    private ItemStack cachedFilterStack;
    private int pendingSyncWait;

    public QuarryEngine(SccTier tier) {
        setTier(tier);
    }

    /** Sets the tier before any saved content is read (the tile factory knows it on placement). */
    public void setTier(SccTier value) {
        this.tier = value == null ? SccTier.BASIC : value;
        this.stats = statsFor(this.tier);
    }

    public static Stats statsFor(SccTier tier) {
        switch (tier == null ? SccTier.BASIC : tier) {
            case BASIC:
                return new Stats(32, 64, 10, 1, 1, 1, 0, 800, 50000, 120);
            case RED_DWARF:
                return new Stats(64, 128, 5, 1, 1, 2, 1, 1000, 100000, 90);
            case YELLOW_STAR:
                return new Stats(128, 192, 2, 1, 1, 3, 1, 1200, 250000, 60);
            case BLUE_GIANT:
                return new Stats(256, 256, 1, 1, 1, 3, 2, 1500, 500000, 36);
            case NEUTRON_STAR:
                return new Stats(512, 384, 1, 2, 1, 4, 2, 2000, 1000000, 24);
            case SINGULARITY:
                return new Stats(1000, 384, 1, 3, 2, 5, 2, 2500, 4000000, 12);
            default:
                return new Stats(32, 64, 10, 1, 1, 1, 0, 800, 50000, 120);
        }
    }

    public static long fePerTick(Stats stats, long cost) {
        return (long) Math.ceil(cost * stats.blocksPerSecond() / 20.0D);
    }

    public static int orbitalFe() {
        return SkyConfig.ORBITAL_FE;
    }

    public static int unlockedCards(SccTier tier) {
        return Math.min(6, (tier == null ? SccTier.BASIC : tier).ordinal() + 1);
    }

    public static int surveySide(int maxSide) {
        int bonus = SkyConfig.surveyBonus();
        return Math.max(maxSide, (int) ((long) maxSide * bonus / 100L));
    }

    public static int clampField(int field, int value, int maxSide, int surveySide, int maxDepth, int maxHeight,
        int length, int width) {
        switch (field) {
            case F_WIDTH:
            case F_LENGTH:
                return Math.max(1, Math.min(surveySide, value));
            case F_DEPTH:
                return Math.max(1, Math.min(maxDepth, value));
            case F_AHEAD:
                return Math.max(-maxSide, Math.min(maxSide + surveySide - Math.max(1, length), value));
            case F_SIDE:
                return Math.max(-maxSide, Math.min(maxSide + surveySide - Math.max(1, width), value));
            case F_HEIGHT:
                return Math.max(-maxDepth, Math.min(maxHeight, value));
            default:
                return value;
        }
    }

    public static boolean validFill(Item item) {
        if (item == null) {
            return false;
        }
        Block block = Block.getBlockFromItem(item);
        if (block == null || block == Blocks.air || block.getMaterial() == Material.air) {
            return false;
        }
        if (block.getMaterial()
            .isLiquid() || block instanceof BlockContainer) {
            return false;
        }
        return block.renderAsNormalBlock() && block.isOpaqueCube();
    }

    public static boolean isOreBlock(Block block, int meta) {
        if (block == null || block == Blocks.air) {
            return false;
        }
        if (block instanceof BlockOre) {
            return true;
        }
        try {
            ItemStack stack = BlockItems.of(block, meta);
            if (stack == null) {
                return false;
            }
            int[] ids = OreDictionary.getOreIDs(stack);
            if (ids != null) {
                for (int id : ids) {
                    String name = OreDictionary.getOreName(id);
                    if (name != null && name.toLowerCase(Locale.ROOT)
                        .startsWith("ore")) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
            // ore dictionary unavailable in a test harness
        }
        String name = block.getUnlocalizedName();
        return name != null && name.toLowerCase(Locale.ROOT)
            .contains("ore");
    }

    public static boolean isVoidStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        String id = Item.itemRegistry.getNameForObject(stack.getItem());
        if (id == null) {
            return false;
        }
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return "cobblestone".equals(path) || "stone".equals(path)
            || "dirt".equals(path)
            || "coarse_dirt".equals(path)
            || "gravel".equals(path)
            || "netherrack".equals(path)
            || "end_stone".equals(path)
            || "granite".equals(path)
            || "diorite".equals(path)
            || "andesite".equals(path)
            || "stone_granite".equals(path)
            || "stone_diorite".equals(path)
            || "stone_andesite".equals(path);
    }

    public static long packPos(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    public static int unpackPosX(long pos) {
        return (int) (pos >> 38);
    }

    public static int unpackPosZ(long pos) {
        return (int) (pos << 26 >> 38);
    }

    public static int unpackPosY(long pos) {
        return (int) (pos & 0xFFFL);
    }

    private static long packChunk(int chunkX, int chunkZ) {
        return (long) chunkX & 0xFFFFFFFFL | ((long) chunkZ & 0xFFFFFFFFL) << 32;
    }

    private static int unpackChunkX(long chunk) {
        return (int) chunk;
    }

    private static int unpackChunkZ(long chunk) {
        return (int) (chunk >> 32);
    }

    // ------------------------------------------------------------------ simple accessors

    public SccTier tier() {
        return tier;
    }

    public Stats stats() {
        return stats;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public void setPosition(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public int facing() {
        return facing & 3;
    }

    public void setFacing(int facing) {
        int next = facing & 3;
        if (next != this.facing) {
            this.facing = next;
            if (slots[SURVEY_SLOT] != null) {
                updateSurvey(false);
            }
        }
    }

    public int backFacing() {
        return (facing + 2) & 3;
    }

    public int dimensionId() {
        return dimensionId;
    }

    public void setDimensionId(int dimensionId) {
        if (this.dimensionId != dimensionId) {
            this.dimensionId = dimensionId;
            if (slots[SURVEY_SLOT] != null) {
                updateSurvey(false);
            }
        }
    }

    public int maxBuildHeight() {
        return maxBuildHeight;
    }

    public void setMaxBuildHeight(int maxBuildHeight) {
        this.maxBuildHeight = Math.max(1, maxBuildHeight);
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwner(EntityPlayer player) {
        if (player == null) {
            return;
        }
        setOwner(player.getUniqueID(), player.getCommandSenderName());
    }

    public void setOwner(UUID uuid, String name) {
        this.owner = uuid;
        this.ownerName = name == null ? "" : name;
        markDirty();
    }

    public boolean running() {
        return running;
    }

    /** Settings only: area, running and refill switches; null when everything is default. */
    public NBTTagCompound captureSettings() {
        boolean customArea = !Arrays.equals(fields, DEFAULT_FIELDS);
        if (!customArea && !running && !refillPit && !replaceFluids) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        if (customArea) {
            tag.setIntArray("Area", fields.clone());
        }
        if (running) {
            tag.setBoolean("Running", true);
        }
        if (refillPit) {
            tag.setBoolean("Refill", true);
        }
        if (replaceFluids) {
            tag.setBoolean("ReplaceFluids", true);
        }
        return tag;
    }

    public void applySettings(NBTTagCompound settings) {
        NBTTagCompound tag = settings == null ? new NBTTagCompound() : settings;
        int[] area = tag.getIntArray("Area");
        if (area != null && area.length == FIELDS) {
            System.arraycopy(area, 0, fields, 0, FIELDS);
        } else {
            System.arraycopy(DEFAULT_FIELDS, 0, fields, 0, FIELDS);
        }
        running = tag.getBoolean("Running");
        refillPit = tag.getBoolean("Refill");
        replaceFluids = tag.getBoolean("ReplaceFluids");
        resetProgressForArea();
        status = running ? "working" : "idle";
        markDirty();
        requestSync();
    }

    public void restoreEnergy(int value) {
        energy = Math.max(0, value);
        markDirty();
        requestSync();
    }

    public String status() {
        return status;
    }

    public int energy() {
        return energy;
    }

    public long cursor() {
        return cursor;
    }

    public long mined() {
        return mined;
    }

    public long skipped() {
        return skipped;
    }

    public long voided() {
        return voided;
    }

    public long sealed() {
        return sealed;
    }

    public int lastCost() {
        return lastCost;
    }

    public Map<String, Long> found() {
        return found;
    }

    public Map<String, Integer> estimate() {
        return estimate;
    }

    public int unknown() {
        return unknown;
    }

    public boolean estimateDone() {
        return estimateDone;
    }

    public int orbitalKinds() {
        return orbitalKinds;
    }

    public int estimateStep() {
        return estimateStep;
    }

    public long filled() {
        return filled;
    }

    public long fillCursor() {
        return fillCursor;
    }

    public int field(int index) {
        return index >= 0 && index < FIELDS ? fields[index] : 0;
    }

    public boolean refillPit() {
        return refillPit;
    }

    public boolean replaceFluids() {
        return replaceFluids;
    }

    public Item fillItem() {
        return fillItem;
    }

    public List<Flight> flights() {
        return flights;
    }

    public int deferredCount() {
        return 0;
    }

    public boolean surveyBonus() {
        return surveyActive;
    }

    public int unlockedCards() {
        return unlockedCards(tier);
    }

    public int capacity() {
        int base = stats.energyCap;
        return has(QuarryCardItem.Kind.ORBITAL) ? (int) Math.min(1073741823L, Math.max(base, (long) ORBITAL_FE * 2L))
            : base;
    }

    public int cardSurcharge() {
        int value = 0;
        for (QuarryCardItem.Kind kind : QuarryCardItem.Kind.values()) {
            if (kind == QuarryCardItem.Kind.FILL || kind == QuarryCardItem.Kind.FLUIDS
                || kind == QuarryCardItem.Kind.ORBITAL) {
                continue;
            }
            if (has(kind)) {
                value += kind.surcharge;
            }
        }
        return value;
    }

    public int nominalCost() {
        return (int) Math.ceil(stats.fePerBlock * (100 + cardSurcharge()) / 100.0D);
    }

    public long fullSpeedFePerTick() {
        if (orbital()) {
            return (long) Math.ceil((double) orbitalFe() / Math.max(1, stats.orbitalTicks));
        }
        return fePerTick(stats, lastCost > 0 ? lastCost : nominalCost());
    }

    public int maxSize() {
        return surveyActive ? surveySide(stats.maxSide) : stats.maxSide;
    }

    public int maxHeight() {
        return Math.max(0, maxBuildHeight - 1 - y);
    }

    public int effective(int index) {
        return clamp(index, fields[index]);
    }

    public int clamp(int index, int value) {
        int maxSide = maxSize();
        int length = index == F_AHEAD
            ? clampField(F_LENGTH, fields[F_LENGTH], stats.maxSide, maxSize(), stats.maxDepth, maxHeight(), 1, 1)
            : 1;
        int width = index == F_SIDE
            ? clampField(F_WIDTH, fields[F_WIDTH], stats.maxSide, maxSize(), stats.maxDepth, maxHeight(), 1, 1)
            : 1;
        return clampField(index, value, stats.maxSide, maxSide, stats.maxDepth, maxHeight(), length, width);
    }

    public Area area() {
        int[] values = new int[FIELDS];
        for (int i = 0; i < FIELDS; i++) {
            values[i] = effective(i);
        }
        return areaOf(x, y, z, facing, values, 0, maxBuildHeight - 1, stats.layers);
    }

    public static Area areaOf(int coreX, int coreY, int coreZ, int blockFacing, int[] values, int minY, int maxY,
        int layers) {
        int back = (blockFacing + 2) & 3;
        int clock = (back + 1) & 3;
        int bx = dirX(back);
        int bz = dirZ(back);
        int cx = dirX(clock);
        int cz = dirZ(clock);
        int width = values[F_WIDTH];
        int length = values[F_LENGTH];
        int depth = values[F_DEPTH];
        int ox = coreX + bx * values[F_AHEAD] + cx * values[F_SIDE];
        int oy = coreY + values[F_HEIGHT];
        int oz = coreZ + bz * values[F_AHEAD] + cz * values[F_SIDE];
        int ex = ox + bx * (length - 1) + cx * (width - 1);
        int ez = oz + bz * (length - 1) + cz * (width - 1);
        int top = Math.min(oy, maxY);
        int bottom = oy - depth + 1;
        bottom = Math.max(bottom, minY);
        if (bottom > top) {
            bottom = top;
        }
        return new Area(Math.min(ox, ex), bottom, Math.min(oz, ez), Math.max(ox, ex), top, Math.max(oz, ez), layers);
    }

    private static int dirX(int face) {
        switch (face & 3) {
            case 1:
                return 1;
            case 3:
                return -1;
            default:
                return 0;
        }
    }

    private static int dirZ(int face) {
        switch (face & 3) {
            case 0:
                return -1;
            case 2:
                return 1;
            default:
                return 0;
        }
    }

    public int progressPermille() {
        Area area = area();
        long total = area.total();
        long done = Math.max(0L, Math.min(cursor, total));
        if (!refillPit) {
            return total <= 0L ? 0 : (int) Math.min(1000L, done * 1000L / total);
        }
        long fill = fillTotal(area);
        total += fill;
        return total <= 0L ? 0 : (int) Math.min(1000L, (done + Math.min(fillCursor, fill)) * 1000L / total);
    }

    public boolean finished() {
        Area area = area();
        return cursor >= area.total() && fillDone(area);
    }

    private boolean fillDone(Area area) {
        return !refillPit || fillCursor >= fillTotal(area);
    }

    private long fillTotal(Area area) {
        if (holeTop == null || holeMaxY == Integer.MIN_VALUE) {
            return 0L;
        }
        long height = Math.max(0, Math.min(holeMaxY, area.maxY()) - area.minY() + 1);
        return height * area.sizeX() * area.sizeZ();
    }

    private long fillSlots(Area area) {
        return Math.max(1L, fillTotal(area) / Math.max(1L, (long) area.sizeX() * area.sizeZ()));
    }

    public long secondsLeft() {
        Area area = area();
        long remaining = Math.max(0L, area.total() - cursor);
        if (refillPit) {
            remaining += Math.max(0L, fillTotal(area) - fillCursor);
        }
        double rate = stats.blocksPerSecond();
        if (orbital()) {
            return Math.max(1L, Math.round(stats.orbitalTicks / 20.0D));
        }
        return (long) Math.ceil(remaining / Math.max(0.001D, rate));
    }

    public int comparatorLevel() {
        if (orbital()) {
            return 0;
        }
        if (finished()) {
            return 15;
        }
        return cursor <= 0L ? 0 : 1 + Math.min(13, progressPermille() * 13 / 1000);
    }

    public boolean orbital() {
        return has(QuarryCardItem.Kind.ORBITAL);
    }

    // ------------------------------------------------------------------ inventory

    public int getSizeInventory() {
        return MACHINE_SLOTS;
    }

    public ItemStack getStack(int slot) {
        return slot >= 0 && slot < MACHINE_SLOTS ? slots[slot] : null;
    }

    public ItemStack decrStack(java.util.Random ignored, int slot, int amount) {
        return decrStackSize(slot, amount);
    }

    public ItemStack decrStackSize(int slot, int amount) {
        if (slot < 0 || slot >= MACHINE_SLOTS || slots[slot] == null || amount <= 0) {
            return null;
        }
        ItemStack stack = slots[slot];
        int take = Math.min(amount, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = take;
        stack.stackSize -= take;
        if (stack.stackSize <= 0) {
            slots[slot] = null;
        }
        onSlotChanged(slot);
        return result;
    }

    public void setStack(int slot, ItemStack stack) {
        if (slot < 0 || slot >= MACHINE_SLOTS) {
            return;
        }
        ItemStack value = stack == null || stack.stackSize <= 0 ? null : stack;
        if (slot >= CARD_SLOTS && slot < CARD_SLOTS + BUFFER_SLOTS) {
            // buffer slot: keep
        }
        slots[slot] = value;
        onSlotChanged(slot);
    }

    private void onSlotChanged(int slot) {
        if (slot >= 0 && slot < CARD_SLOTS) {
            invalidateFilter();
        }
        if (slot == FILL_SLOT) {
            if (slots[FILL_SLOT] != null && validFill(slots[FILL_SLOT].getItem())) {
                fillItem = slots[FILL_SLOT].getItem();
            } else if (slots[FILL_SLOT] == null) {
                fillItem = Item.getItemFromBlock(Blocks.cobblestone);
            }
        }
        if (slot == SURVEY_SLOT) {
            updateSurvey(true);
        }
        markDirty();
    }

    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        if (slot >= 0 && slot < CARD_SLOTS) {
            return stack.getItem() instanceof QuarryCardItem && stack.stackSize == 1 && slot < unlockedCards();
        }
        if (slot == FILL_SLOT) {
            return validFill(stack.getItem()) && stack.stackSize == 1;
        }
        if (slot == SURVEY_SLOT) {
            return stack.getItem() instanceof QuarrySurveyItem && stack.stackSize == 1;
        }
        return false;
    }

    public List<ItemStack> drain() {
        List<ItemStack> drops = new ArrayList<ItemStack>();
        for (int i = 0; i < MACHINE_SLOTS; i++) {
            if (slots[i] != null) {
                drops.add(slots[i]);
                slots[i] = null;
            }
        }
        for (ItemStack stack : overflow) {
            if (stack != null && stack.stackSize > 0) {
                drops.add(stack.copy());
            }
        }
        overflow.clear();
        markDirty();
        return drops;
    }

    public List<ItemStack> overflow() {
        return overflow;
    }

    // ------------------------------------------------------------------ cards, filter, survey

    public boolean has(QuarryCardItem.Kind kind) {
        if (kind == null) {
            return false;
        }
        int limit = Math.min(unlockedCards(), CARD_SLOTS);
        for (int i = 0; i < limit; i++) {
            ItemStack stack = slots[i];
            if (stack != null && stack.getItem() instanceof QuarryCardItem
                && ((QuarryCardItem) stack.getItem()).kind() == kind) {
                return true;
            }
        }
        return false;
    }

    public int filterCardSlot() {
        int limit = Math.min(unlockedCards(), CARD_SLOTS);
        for (int i = 0; i < limit; i++) {
            ItemStack stack = slots[i];
            if (stack != null && stack.getItem() instanceof QuarryCardItem
                && ((QuarryCardItem) stack.getItem()).kind() == QuarryCardItem.Kind.FILTER) {
                return i;
            }
        }
        return -1;
    }

    private void invalidateFilter() {
        cachedFilter = null;
        cachedFilterStack = null;
        filterStamp = -1;
    }

    public ItemFilter activeFilter() {
        int cardSlot = filterCardSlot();
        if (cardSlot < 0) {
            return null;
        }
        ItemStack stack = slots[cardSlot];
        ItemFilter filter = QuarryCardItem.filterOf(stack);
        return filter.isEmpty() ? null : filter;
    }

    public boolean filterAccepts(Block block, int meta) {
        ItemFilter filter = activeFilter();
        if (filter == null) {
            return true;
        }
        ItemStack stack = BlockItems.of(block, meta);
        return stack == null ? filter.blacklist() : filter.accepts(stack);
    }

    public void editFilter(int slot, String value) {
        int cardSlot = filterCardSlot();
        if (cardSlot < 0) {
            return;
        }
        ItemStack stack = slots[cardSlot] == null ? null : slots[cardSlot].copy();
        if (stack == null) {
            return;
        }
        ItemFilter filter = QuarryCardItem.filterOf(stack);
        if (slot < 0) {
            filter.setBlacklist("1".equals(value));
        } else {
            filter.set(slot, value);
        }
        QuarryCardItem.writeFilter(stack, filter);
        slots[cardSlot] = stack;
        invalidateFilter();
        markDirty();
    }

    public void updateSurvey(boolean areaChangedOnFieldChange) {
        ItemStack stack = slots[SURVEY_SLOT];
        QuarrySurveyItem.Survey survey = QuarrySurveyItem.survey(stack);
        boolean active = false;
        if (survey != null && survey.coreX() == x
            && survey.coreY() == y
            && survey.coreZ() == z
            && survey.dimension() == dimensionId
            && survey.facing() == facing()) {
            active = true;
            int[] fieldsSurvey = survey.fields();
            int surveyMax = surveySide(stats.maxSide);
            boolean ok = true;
            for (int i = 0; i < FIELDS; i++) {
                if (clampField(
                    i,
                    fieldsSurvey[i],
                    stats.maxSide,
                    surveyMax,
                    stats.maxDepth,
                    maxHeight(),
                    fieldsSurvey[F_LENGTH],
                    fieldsSurvey[F_WIDTH]) != fieldsSurvey[i]) {
                    ok = false;
                }
            }
            if (ok) {
                if (!Arrays.equals(fields, fieldsSurvey)) {
                    System.arraycopy(fieldsSurvey, 0, fields, 0, FIELDS);
                    if (areaChangedOnFieldChange) {
                        resetProgressForArea();
                    }
                }
            } else {
                active = false;
            }
        }
        if (surveyActive != active) {
            surveyActive = active;
            if (!active) {
                boolean changed = false;
                for (int i = 0; i < FIELDS; i++) {
                    int clamped = clampField(
                        i,
                        fields[i],
                        stats.maxSide,
                        stats.maxSide,
                        stats.maxDepth,
                        maxHeight(),
                        fields[F_LENGTH],
                        fields[F_WIDTH]);
                    if (clamped != fields[i]) {
                        fields[i] = clamped;
                        changed = true;
                    }
                }
                if (changed && areaChangedOnFieldChange) {
                    resetProgressForArea();
                }
            }
            markDirty();
        }
    }

    // ------------------------------------------------------------------ actions

    public void toggleRunning() {
        running = !running;
        status = running ? "working" : "paused";
        if (running && finished() && !orbital()) {
            status = "done";
        }
        if (!running) {
            cooldown = 0;
        }
        markDirty();
    }

    public void restart() {
        cursor = 0L;
        fillCursor = 0L;
        cooldown = 0;
        status = running ? "working" : "idle";
        markDirty();
    }

    public void toggleRefill() {
        refillPit = !refillPit;
        if ("done".equals(status) && !finished()) {
            status = running ? "working" : "idle";
        }
        markDirty();
    }

    public void toggleReplaceFluids() {
        replaceFluids = !replaceFluids;
        markDirty();
    }

    public void setFillItem(Item item) {
        Item value = item == null ? Item.getItemFromBlock(Blocks.cobblestone) : item;
        if (validFill(value) && value != fillItem) {
            fillItem = value;
            markDirty();
        }
    }

    public void adjust(int field, int delta) {
        if (field >= 0 && field < FIELDS) {
            setField(field, (int) Math.max(-1073741824L, Math.min(1073741823L, (long) effective(field) + delta)));
        }
    }

    public void setField(int field, int value) {
        if (field < 0 || field >= FIELDS) {
            return;
        }
        int clamped = clamp(field, value);
        if (clamped != fields[field]) {
            fields[field] = clamped;
            resetProgressForArea();
        }
    }

    private void resetProgressForArea() {
        cursor = 0L;
        fillCursor = 0L;
        holeTop = null;
        holeMaxY = Integer.MIN_VALUE;
        holePacked = null;
        estimate.clear();
        unknown = 0;
        estimateDone = false;
        scanCursor = 0L;
        estimateStep = 1;
        if ("done".equals(status) || "filling".equals(status)) {
            status = running ? "working" : "idle";
        }
        markDirty();
    }

    public void requestEstimate() {
        estimate.clear();
        unknown = 0;
        estimateDone = false;
        scanCursor = 0L;
        estimateStep = 1;
        markDirty();
    }

    public void receiveEnergy(int amount) {
        if (amount <= 0) {
            return;
        }
        int room = Math.max(0, capacity() - energy);
        int add = Math.min(room, amount);
        if (add > 0) {
            energy += add;
            markDirty();
        }
    }

    // ------------------------------------------------------------------ tick and work

    public void tick(QuarryWorld world) {
        if (world == null || !world.blockLoaded(x, y, z)) {
            return;
        }
        gameTime = world.gameTime();
        tickEstimate(world);
        if (running) {
            if (cooldown > 0) {
                cooldown--;
            } else {
                work(world);
                pendingSyncWait = running ? 5 : 0;
            }
        }
    }

    private void work(QuarryWorld world) {
        Stats st = stats;
        boolean orb = orbital();
        cooldown = Math.max(0, (orb ? st.orbitalTicks : st.ticks) - 1);
        stepError = null;
        if (world.isRedstonePowered(x, y, z)) {
            setStatus(world, "redstone");
            world.setActive(x, y, z, false);
            return;
        }
        flushBuffer(world);
        if (!overflow.isEmpty()) {
            setStatus(world, "full");
            world.setActive(x, y, z, false);
            markDirty();
            return;
        }
        if (orb) {
            boolean ok = orbitalRoll(world);
            setStatus(world, ok ? "orbital" : (stepError == null ? status : stepError));
            world.setActive(x, y, z, ok);
            markDirty();
            return;
        }
        Area area = area();
        if (oldOrder) {
            oldOrder = false;
            if (area.orderChanged()) {
                // What is dug already is air and passes quickly.
                cursor = 0L;
                fillCursor = 0L;
            }
        }
        long total = area.total();
        int budget = Math.max(1, st.layers * st.columns);
        int minedNow = 0;
        if (cursor >= total && refillPit && fillCursor < fillTotal(area)) {
            minedNow += refillStep(world, area, budget);
        }
        if (cursor < total) {
            minedNow += mainStep(world, area, budget);
        }
        String out;
        if (cursor >= total && fillDone(area)) {
            out = overflow.isEmpty() ? "done" : "full";
        } else if (cursor >= total && refillPit && !fillDone(area)) {
            out = "filling";
        } else {
            out = "working";
        }
        if (stepError != null && minedNow <= 0) {
            out = stepError;
        }
        if (!overflow.isEmpty()) {
            out = "full";
        }
        setStatus(world, out);
        world.setActive(x, y, z, minedNow > 0 && !"full".equals(out) && !"nopower".equals(out));
        markDirty();
    }

    private void setStatus(QuarryWorld world, String value) {
        String next = value == null ? "idle" : value;
        if (!next.equals(status)) {
            status = next;
            markDirty();
            if ("done".equals(next) && !orbital()) {
                world.count(owner, 0L, true);
                world.notice(owner, ownerName, x, y, z, refillPit);
            }
        }
    }

    private int mainStep(QuarryWorld world, Area area, int budget) {
        long total = area.total();
        int minedNow = 0;
        int scanned = 0;
        int air = 0;
        while (minedNow < budget && scanned < SCAN_BUDGET && air < AIR_BUDGET && cursor < total) {
            int[] pos = area.at(cursor);
            if (pos == null) {
                cursor++;
                air++;
                continue;
            }
            int bx = pos[0];
            int by = pos[1];
            int bz = pos[2];
            if (has(QuarryCardItem.Kind.FLUIDS) || replaceFluids) {
                // First the liquids of the whole slab, or they run into what has just been dug behind the quarry.
                int drained = drainBand(world, area, budget - minedNow);
                if (drained < 0) {
                    return minedNow + ~drained;
                }
                minedNow += drained;
                if (minedNow >= budget) {
                    break;
                }
            }
            String wait = world.reach(bx, by, bz, area.chunksHeld());
            if (wait != null) {
                stepError = wait;
                return minedNow;
            }
            if (world.isAir(bx, by, bz)) {
                cursor++;
                air++;
                continue;
            }
            if (bx == x && by == y && bz == z) {
                // The core block itself is skipped but, like any non-air position, counts as a
                // scanned position in the original loop.
                cursor++;
                scanned++;
                continue;
            }
            scanned++;
            int result = mine(world, bx, by, bz);
            if (result == STEP_WAIT) {
                return minedNow;
            }
            cursor++;
            if (result == STEP_MINED) {
                minedNow++;
            }
        }
        return minedNow;
    }

    /**
     * Takes the liquids out of the slab at the cursor. Returns how many blocks that took, or the bitwise not of it when
     * there is more to do before digging may go on.
     */
    private int drainBand(QuarryWorld world, Area area, int budget) {
        long end = area.bandEnd(cursor);
        if (end != drainEnd || cursor < drainFrom) {
            drainEnd = end;
            drainFrom = cursor;
            drainAt = cursor;
            drainPasses = 0;
            drainFound = false;
        }
        int done = 0;
        int looked = 0;
        while (drainAt < end) {
            if (done >= budget || looked >= SCAN_BUDGET) {
                return ~done;
            }
            int[] pos = area.at(drainAt);
            if (pos != null) {
                looked++;
                String wait = world.reach(pos[0], pos[1], pos[2], area.chunksHeld());
                if (wait != null) {
                    stepError = wait;
                    return ~done;
                }
                if (world.isFluid(pos[0], pos[1], pos[2])) {
                    int result = mine(world, pos[0], pos[1], pos[2]);
                    if (result == STEP_WAIT) {
                        return ~done;
                    }
                    if (result == STEP_MINED) {
                        done++;
                        drainFound = true;
                    }
                }
            }
            drainAt++;
        }
        if (drainFound && drainPasses < 3) {
            drainFound = false;
            drainPasses++;
            drainAt = drainFrom;
            return ~done;
        }
        return done;
    }

    private int mine(QuarryWorld world, int bx, int by, int bz) {
        Block block = world.blockAt(bx, by, bz);
        int meta = world.metaAt(bx, by, bz);
        if (block == null || world.isFluid(bx, by, bz)) {
            if (world.isFluid(bx, by, bz)) {
                if (replaceFluids && world.isSourceFluid(bx, by, bz)) {
                    return replaceFluid(world, bx, by, bz, block, meta);
                }
                if (has(QuarryCardItem.Kind.FLUIDS)) {
                    if (world.isSourceFluid(bx, by, bz)) {
                        return removeFluid(world, bx, by, bz, block, meta);
                    }
                    // What only flows dries up by itself; at the edge it may come from outside, which is plugged.
                    seal(world, bx, by, bz);
                }
            }
            return STEP_SKIP;
        }
        float hardness = world.hardness(bx, by, bz, block, meta);
        if (hardness < 0.0F) {
            skipped++;
            return STEP_SKIP;
        }
        if (has(QuarryCardItem.Kind.ORES) && !isOreBlock(block, meta)) {
            return STEP_SKIP;
        }
        if (!filterAccepts(block, meta)) {
            return STEP_SKIP;
        }
        if (world.isNetworkBlock(bx, by, bz)) {
            skipped++;
            return STEP_SKIP;
        }
        if (world.holdsItems(bx, by, bz)) {
            skipped++;
            return STEP_SKIP;
        }
        if (!canHarvest(block, meta, stats.harvest)) {
            int required = block.getHarvestLevel(meta);
            if (stats.harvest < 2 && required <= 4 && canHarvest(block, meta, 2)) {
                skipped++;
                return STEP_SKIP;
            }
        }
        int cost = cost(block, hardness);
        if (!pay(world, cost, true)) {
            stepError = "nopower";
            return STEP_WAIT;
        }
        if (!world.fireBreakEvent(bx, by, bz, block, meta, owner, ownerName)) {
            skipped++;
            return STEP_SKIP;
        }
        boolean silk = has(QuarryCardItem.Kind.SILK);
        boolean fortune = has(QuarryCardItem.Kind.FORTUNE);
        List<ItemStack> drops = world.drops(bx, by, bz, fortune && !silk ? stats.fortune : 0, silk, owner, ownerName);
        if (!pay(world, cost, false)) {
            stepError = "nopower";
            return STEP_WAIT;
        }
        lastCost = cost;
        boolean ore = isOreBlock(block, meta);
        String oreKey = null;
        if (ore) {
            oreKey = world.blockKey(bx, by, bz);
            if (oreKey == null || oreKey.isEmpty()) {
                oreKey = block.getUnlocalizedName();
            }
        }
        world.setAir(bx, by, bz);
        for (ItemStack stack : drops) {
            if (stack != null && stack.stackSize > 0) {
                gather(stack);
            }
        }
        mined++;
        world.count(owner, 1L, false);
        markHole(bx, by, bz);
        if (ore) {
            found.put(oreKey, found.containsKey(oreKey) ? found.get(oreKey) + 1L : 1L);
        }
        if (has(QuarryCardItem.Kind.FLUIDS) || replaceFluids) {
            seal(world, bx, by, bz);
        }
        if (has(QuarryCardItem.Kind.FILL)) {
            fill(world, bx, by, bz, block);
        }
        recordFx(bx, by, bz, Block.getIdFromBlock(block), meta);
        deliverGathered(world);
        return STEP_MINED;
    }

    private int removeFluid(QuarryWorld world, int bx, int by, int bz, Block block, int meta) {
        int cost = Math.max(1, stats.fePerBlock / 2);
        if (!pay(world, cost, true)) {
            stepError = "nopower";
            return STEP_WAIT;
        }
        if (!world.fireBreakEvent(bx, by, bz, block, meta, owner, ownerName)) {
            skipped++;
            return STEP_SKIP;
        }
        boolean source = world.isSourceFluid(bx, by, bz);
        if (source) {
            world.storeFluid(bx, by, bz);
        }
        world.setAir(bx, by, bz);
        if (!pay(world, cost, false)) {
            stepError = "nopower";
            return STEP_WAIT;
        }
        lastCost = cost;
        markHole(bx, by, bz);
        seal(world, bx, by, bz);
        if (has(QuarryCardItem.Kind.FILL) && source) {
            fill(world, bx, by, bz, block);
        }
        recordFx(bx, by, bz, Block.getIdFromBlock(block), meta);
        deliverGathered(world);
        return STEP_MINED;
    }

    private int replaceFluid(QuarryWorld world, int bx, int by, int bz, Block block, int meta) {
        int cost = fillCost();
        if (!pay(world, cost, true)) {
            stepError = "nopower";
            return STEP_WAIT;
        }
        if (!world.fireBreakEvent(bx, by, bz, block, meta, owner, ownerName)) {
            skipped++;
            return STEP_SKIP;
        }
        ItemStack filler = takeFiller(world, new Item[] { fillItem });
        if (filler == null) {
            stepError = "nofill";
            return STEP_WAIT;
        }
        Block place = Block.getBlockFromItem(filler.getItem());
        int placeMeta = filler.getItemDamage();
        if (place == null || place == Blocks.air) {
            stepError = "nofill";
            return STEP_WAIT;
        }
        if (!pay(world, cost, false)) {
            giveBackFiller(filler);
            stepError = "nopower";
            return STEP_WAIT;
        }
        if (has(QuarryCardItem.Kind.FLUIDS)) {
            world.storeFluid(bx, by, bz);
        }
        world.setBlock(bx, by, bz, place, placeMeta);
        filled++;
        recordFx(bx, by, bz, Block.getIdFromBlock(place), placeMeta);
        return STEP_MINED;
    }

    private void fill(QuarryWorld world, int bx, int by, int bz, Block original) {
        String name = original == null ? ""
            : original.getUnlocalizedName()
                .toLowerCase(Locale.ROOT);
        Item cobblestone = vanillaBlockItem("cobblestone", Blocks.cobblestone);
        Item dirt = vanillaBlockItem("dirt", Blocks.dirt);
        Item netherrack = vanillaBlockItem("netherrack", Blocks.netherrack);
        Item[] order = name.contains("nether") ? new Item[] { netherrack, cobblestone, dirt }
            : new Item[] { cobblestone, dirt, netherrack };
        int cost = fillCost();
        if (!pay(world, cost, true)) {
            return;
        }
        ItemStack filler = takeFiller(world, order);
        if (filler == null) {
            return;
        }
        Block place = Block.getBlockFromItem(filler.getItem());
        int placeMeta = filler.getItemDamage();
        if (place == null || place == Blocks.air) {
            giveBackFiller(filler);
            return;
        }
        if (!pay(world, cost, false)) {
            giveBackFiller(filler);
            return;
        }
        world.setBlock(bx, by, bz, place, placeMeta);
    }

    private void giveBackFiller(ItemStack stack) {
        for (ItemStack gatheredStack : gathered) {
            if (gatheredStack.getItem() == stack.getItem() && gatheredStack.getItemDamage() == stack.getItemDamage()
                && gatheredStack.stackSize < gatheredStack.getMaxStackSize()) {
                gatheredStack.stackSize++;
                return;
            }
        }
        gathered.add(stack.copy());
    }

    private int fillCost() {
        return Math.max(1, stats.fePerBlock * QuarryCardItem.Kind.FILL.surcharge / 100);
    }

    private void seal(QuarryWorld world, int bx, int by, int bz) {
        Area area = area();
        boolean boundary = bx == area.minX() || bx == area.maxX()
            || bz == area.minZ()
            || bz == area.maxZ()
            || by == area.maxY();
        if (!boundary) {
            return;
        }
        int[][] dirs = { { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
        Item cobblestone = vanillaBlockItem("cobblestone", Blocks.cobblestone);
        Item dirt = vanillaBlockItem("dirt", Blocks.dirt);
        Item netherrack = vanillaBlockItem("netherrack", Blocks.netherrack);
        Item[] order = replaceFluids ? new Item[] { fillItem, cobblestone, dirt, netherrack }
            : new Item[] { cobblestone, dirt, netherrack };
        for (int[] dir : dirs) {
            int nx = bx + dir[0];
            int ny = by + dir[1];
            int nz = bz + dir[2];
            if (area.contains(nx, ny, nz) || (nx == x && ny == y && nz == z) || !world.blockLoaded(nx, ny, nz)) {
                continue;
            }
            if (!world.isFluid(nx, ny, nz)) {
                continue;
            }
            Block fluidBlock = world.blockAt(nx, ny, nz);
            int fluidMeta = world.metaAt(nx, ny, nz);
            if (!world.fireBreakEvent(nx, ny, nz, fluidBlock, fluidMeta, owner, ownerName)) {
                continue;
            }
            ItemStack filler = takeFiller(world, order);
            if (filler == null) {
                return;
            }
            Block place = Block.getBlockFromItem(filler.getItem());
            if (place == null || place == Blocks.air) {
                giveBackFiller(filler);
                continue;
            }
            world.setBlock(nx, ny, nz, place, filler.getItemDamage());
            sealed++;
        }
    }

    private int refillStep(QuarryWorld world, Area area, int budget) {
        long total = fillTotal(area);
        int placed = 0;
        int scans = 0;
        int air = 0;
        while (placed < budget && scans < SCAN_BUDGET && air < AIR_BUDGET && fillCursor < total) {
            int[] pos = fillAt(area, fillCursor);
            int top = holeTop(area, pos[0], pos[2]);
            if (top != Integer.MIN_VALUE && pos[1] <= top && !(pos[0] == x && pos[1] == y && pos[2] == z)) {
                scans++;
                int bx = pos[0];
                int by = pos[1];
                int bz = pos[2];
                String wait = world.reach(bx, by, bz, area.chunksHeld());
                if (wait != null) {
                    stepError = wait;
                    return placed;
                }
                if (!world.isAir(bx, by, bz) && !world.isFluid(bx, by, bz)) {
                    fillCursor++;
                    continue;
                }
                if (world.hasEntities(bx, by, bz)) {
                    stepError = "filling";
                    return placed;
                }
                int result = placeFill(world, bx, by, bz);
                if (result == STEP_WAIT) {
                    return placed;
                }
                fillCursor++;
                if (result == STEP_MINED) {
                    placed++;
                }
            } else {
                fillCursor++;
                air++;
            }
        }
        return placed;
    }

    private int placeFill(QuarryWorld world, int bx, int by, int bz) {
        int cost = fillCost();
        if (!pay(world, cost, true)) {
            stepError = "nopower";
            return STEP_WAIT;
        }
        Block existing = world.blockAt(bx, by, bz);
        int existingMeta = world.metaAt(bx, by, bz);
        if (!world.fireBreakEvent(bx, by, bz, existing, existingMeta, owner, ownerName)) {
            skipped++;
            return STEP_SKIP;
        }
        ItemStack filler = takeFiller(world, new Item[] { fillItem });
        if (filler == null) {
            stepError = "nofill";
            return STEP_WAIT;
        }
        Block place = Block.getBlockFromItem(filler.getItem());
        int placeMeta = filler.getItemDamage();
        if (place == null || place == Blocks.air) {
            stepError = "nofill";
            return STEP_WAIT;
        }
        if (!pay(world, cost, false)) {
            giveBackFiller(filler);
            stepError = "nopower";
            return STEP_WAIT;
        }
        world.setBlock(bx, by, bz, place, placeMeta);
        filled++;
        recordFx(bx, by, bz, Block.getIdFromBlock(place), placeMeta);
        return STEP_MINED;
    }

    private int[] fillAt(Area area, long index) {
        if (area.tiled()) {
            Tile tile = area.tile(index, fillSlots(area));
            long local = index - tile.base;
            long columns = (long) tile.wx * tile.wz;
            int layer = (int) (local / columns);
            long rem = local % columns;
            return new int[] { tile.x0 + (int) (rem % tile.wx), area.minY() + layer, tile.z0 + (int) (rem / tile.wx) };
        }
        long columns = (long) area.sizeX() * area.sizeZ();
        int layer = (int) (index / columns);
        long rem = index % columns;
        int zRow = (int) (rem / area.sizeX());
        int xCol = (int) (rem % area.sizeX());
        return new int[] { area.minX() + xCol, area.minY() + layer, area.minZ() + zRow };
    }

    private void markHole(int bx, int by, int bz) {
        Area area = area();
        if (!area.contains(bx, by, bz)) {
            return;
        }
        if (holeTop == null || holeMinX != area.minX()
            || holeMinZ != area.minZ()
            || holeSizeX != area.sizeX()
            || holeTop.length != area.sizeX() * area.sizeZ()) {
            holeTop = new short[area.sizeX() * area.sizeZ()];
            Arrays.fill(holeTop, NO_HOLE);
            holeMinX = area.minX();
            holeMinZ = area.minZ();
            holeSizeX = area.sizeX();
            holeMaxY = Integer.MIN_VALUE;
        }
        int index = bx - holeMinX + (bz - holeMinZ) * holeSizeX;
        if (by > holeTop[index]) {
            holeTop[index] = (short) by;
            holePacked = null;
            if (by > holeMaxY) {
                holeMaxY = by;
            }
        }
    }

    private int holeTop(Area area, int bx, int bz) {
        if (holeTop != null && holeMinX == area.minX()
            && holeMinZ == area.minZ()
            && holeSizeX == area.sizeX()
            && holeTop.length == area.sizeX() * area.sizeZ()) {
            short value = holeTop[bx - holeMinX + (bz - holeMinZ) * holeSizeX];
            return value == NO_HOLE ? Integer.MIN_VALUE : value;
        }
        return Integer.MIN_VALUE;
    }

    private void recomputeHoleMax() {
        holeMaxY = Integer.MIN_VALUE;
        if (holeTop != null) {
            for (short value : holeTop) {
                if (value != NO_HOLE && value > holeMaxY) {
                    holeMaxY = value;
                }
            }
        }
    }

    public static byte[] packHoles(short[] holes) {
        ByteArrayOutputStream raw = new ByteArrayOutputStream(Math.max(16, holes.length / 4));
        short previous = 0;
        for (short value : holes) {
            int delta = value - previous;
            previous = value;
            int zigzag = delta << 1 ^ delta >> 31;
            while ((zigzag & -128) != 0) {
                raw.write(zigzag & 127 | 128);
                zigzag >>>= 7;
            }
            raw.write(zigzag);
        }
        Deflater deflater = new Deflater(1);
        deflater.setInput(raw.toByteArray());
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        return out.toByteArray();
    }

    public static short[] unpackHoles(byte[] packed, int length) {
        if (packed == null || length < 0 || length > 4194304) {
            return null;
        }
        try {
            Inflater inflater = new Inflater();
            inflater.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(16, length));
            byte[] buffer = new byte[8192];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                out.write(buffer, 0, count);
            }
            inflater.end();
            byte[] bytes = out.toByteArray();
            short[] holes = new short[length];
            int index = 0;
            int previous = 0;
            label: for (int i = 0; i < length; i++) {
                int value = 0;
                for (int shift = 0; index < bytes.length; shift += 7) {
                    int b = bytes[index++] & 255;
                    value |= (b & 127) << shift;
                    if ((b & 128) == 0) {
                        value = value >>> 1 ^ -(value & 1);
                        previous += value;
                        holes[i] = (short) previous;
                        continue label;
                    }
                }
                return null;
            }
            return holes;
        } catch (Exception ignored) {
            return null;
        }
    }

    // ------------------------------------------------------------------ energy and delivery

    private void flushBuffer(QuarryWorld world) {
        if (!overflow.isEmpty()) {
            List<ItemStack> old = new ArrayList<ItemStack>(overflow);
            overflow.clear();
            for (ItemStack stack : old) {
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                ItemStack remainder = world.insertNetwork(stack.copy());
                if (remainder != null && remainder.stackSize > 0) {
                    remainder = world.insertAdjacent(remainder);
                }
                if (remainder != null && remainder.stackSize > 0) {
                    remainder = insertBuffer(remainder);
                }
                if (remainder != null && remainder.stackSize > 0) {
                    overflow.add(remainder.copy());
                }
            }
            markDirty();
        }
        for (int i = CARD_SLOTS; i < CARD_SLOTS + BUFFER_SLOTS; i++) {
            ItemStack stack = slots[i];
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            int before = stack.stackSize;
            ItemStack remainder = world.insertNetwork(stack.copy());
            if (remainder != null && remainder.stackSize > 0) {
                remainder = world.insertAdjacent(remainder);
            }
            if (remainder == null || remainder.stackSize <= 0) {
                slots[i] = null;
            } else if (remainder.stackSize != before) {
                slots[i] = remainder;
            }
        }
    }

    private ItemStack insertBuffer(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack remainder = stack.copy();
        for (int i = CARD_SLOTS; i < CARD_SLOTS + BUFFER_SLOTS && remainder.stackSize > 0; i++) {
            ItemStack existing = slots[i];
            if (existing != null && existing.getItem() == remainder.getItem()
                && existing.getItemDamage() == remainder.getItemDamage()
                && ItemStack.areItemStackTagsEqual(existing, remainder)) {
                int limit = Math.min(64, existing.getMaxStackSize());
                if (existing.stackSize < limit) {
                    int add = Math.min(remainder.stackSize, limit - existing.stackSize);
                    existing.stackSize += add;
                    remainder.stackSize -= add;
                }
            }
        }
        for (int i = CARD_SLOTS; i < CARD_SLOTS + BUFFER_SLOTS && remainder.stackSize > 0; i++) {
            if (slots[i] == null) {
                int add = Math.min(remainder.stackSize, Math.min(64, remainder.getMaxStackSize()));
                ItemStack copy = remainder.copy();
                copy.stackSize = add;
                slots[i] = copy;
                remainder.stackSize -= add;
            }
        }
        return remainder.stackSize > 0 ? remainder : null;
    }

    private void gather(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        for (ItemStack existing : gathered) {
            if (existing.stackSize < existing.getMaxStackSize() && existing.getItem() == stack.getItem()
                && existing.getItemDamage() == stack.getItemDamage()
                && ItemStack.areItemStackTagsEqual(existing, stack)) {
                int add = Math.min(stack.stackSize, existing.getMaxStackSize() - existing.stackSize);
                existing.stackSize += add;
                stack.stackSize -= add;
                if (stack.stackSize <= 0) {
                    return;
                }
            }
        }
        gathered.add(stack.copy());
    }

    private void deliverGathered(QuarryWorld world) {
        if (gathered.isEmpty()) {
            return;
        }
        List<ItemStack> all = new ArrayList<ItemStack>(gathered);
        gathered.clear();
        for (ItemStack stack : all) {
            deliver(world, stack);
        }
    }

    private void deliver(QuarryWorld world, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        if (has(QuarryCardItem.Kind.VOID) && isVoidStack(stack)) {
            voided += stack.stackSize;
            return;
        }
        ItemStack remainder = world.insertNetwork(stack.copy());
        if (remainder != null && remainder.stackSize > 0) {
            remainder = world.insertAdjacent(remainder);
        }
        if (remainder != null && remainder.stackSize > 0) {
            remainder = insertBuffer(remainder);
        }
        if (remainder != null && remainder.stackSize > 0) {
            overflow.add(remainder.copy());
        }
        markDirty();
    }

    private ItemStack takeFiller(QuarryWorld world, Item[] order) {
        if (order == null) {
            return null;
        }
        for (Item item : order) {
            if (item == null) {
                continue;
            }
            for (int i = 0; i < gathered.size(); i++) {
                ItemStack stack = gathered.get(i);
                if (stack.getItem() == item) {
                    ItemStack taken = stack.copy();
                    taken.stackSize = 1;
                    stack.stackSize--;
                    if (stack.stackSize <= 0) {
                        gathered.remove(i);
                    }
                    return taken;
                }
            }
            ItemStack extracted = world.extractNetwork(new ItemStack(item, 1, 0), 1);
            if (extracted != null && extracted.stackSize > 0) {
                return extracted;
            }
            for (int i = CARD_SLOTS; i < CARD_SLOTS + BUFFER_SLOTS; i++) {
                ItemStack stack = slots[i];
                if (stack != null && stack.getItem() == item) {
                    ItemStack taken = stack.copy();
                    taken.stackSize = 1;
                    stack.stackSize--;
                    if (stack.stackSize <= 0) {
                        slots[i] = null;
                    }
                    return taken;
                }
            }
        }
        return null;
    }

    private void refill(QuarryWorld world, long wanted) {
        int room = capacity() - energy;
        if (room <= 0) {
            return;
        }
        long request = Math.min(room, Math.max(wanted, 1L));
        if (request <= 0) {
            return;
        }
        long drawn = world.drawPower(request, false);
        if (drawn > 0L) {
            energy += (int) Math.min(Integer.MAX_VALUE - energy, drawn);
            markDirty();
        }
    }

    private boolean pay(QuarryWorld world, long cost, boolean simulate) {
        if (!world.powerEnabled() || cost <= 0L) {
            return true;
        }
        if (energy < cost) {
            refill(world, cost * 4L);
        }
        if (energy < cost) {
            return false;
        }
        if (!simulate) {
            energy -= (int) cost;
            markDirty();
        }
        return true;
    }

    private int cost(Block block, float hardness) {
        float clamped = Math.max(0.0F, Math.min(50.0F, hardness));
        double base = stats.fePerBlock * (1.0D + clamped / 10.0D);
        return (int) Math.ceil(base * (100 + cardSurcharge()) / 100.0D);
    }

    private static boolean canHarvest(Block block, int meta, int harvestTier) {
        if (block == null) {
            return false;
        }
        int level = harvestTier <= 0 ? 2 : (harvestTier == 1 ? 3 : 4);
        String tool = block.getHarvestTool(meta);
        int required = Math.max(0, block.getHarvestLevel(meta));
        if (tool != null && !"pickaxe".equals(tool)) {
            return required <= 0;
        }
        if (required > level) {
            return false;
        }
        if (tool == null && !block.getMaterial()
            .isToolNotRequired() && required > 0) {
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ orbital

    private static final class LootEntry {

        private final ItemStack prototype;
        private final int weight;
        private final int min;
        private final int max;

        LootEntry(ItemStack prototype, int weight, int min, int max) {
            this.prototype = prototype;
            this.weight = weight;
            this.min = Math.min(min, max);
            this.max = Math.max(min, max);
        }
    }

    private static ItemStack itemStack(Item item, int meta) {
        return item == null ? null : new ItemStack(item, 1, meta);
    }

    /**
     * Vanilla fields are null in the unit-test JVM (no Bootstrap); fall back to the item registry
     * so tests can register fixtures and production keeps using the real vanilla item.
     */
    private static Item vanillaItem(String name, Item field) {
        if (field != null) {
            return field;
        }
        try {
            Object object = Item.itemRegistry.getObject("minecraft:" + name);
            return object instanceof Item ? (Item) object : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Item vanillaBlockItem(String name, Block field) {
        Item item = field == null ? null : Item.getItemFromBlock(field);
        return item != null ? item : vanillaItem(name, null);
    }

    private static ItemStack oreOr(String ore, Item fallback, int fallbackMeta) {
        try {
            List<ItemStack> list = OreDictionary.getOres(ore);
            if (!list.isEmpty() && list.get(0) != null) {
                ItemStack stack = list.get(0)
                    .copy();
                stack.stackSize = 1;
                return stack;
            }
        } catch (Throwable ignored) {
            // fallback below
        }
        return itemStack(fallback, fallbackMeta);
    }

    private static List<LootEntry> lootFor(SccTier tier) {
        List<LootEntry> list = new ArrayList<LootEntry>();
        Item ironItem = vanillaItem("iron_ingot", Items.iron_ingot);
        Item goldItem = vanillaItem("gold_ingot", Items.gold_ingot);
        Item quartzItem = vanillaItem("quartz", Items.quartz);
        ItemStack coal = itemStack(vanillaItem("coal", Items.coal), 0);
        ItemStack copper = oreOr("ingotCopper", ironItem, 0);
        ItemStack iron = oreOr("ingotIron", ironItem, 0);
        ItemStack gold = oreOr("ingotGold", goldItem, 0);
        ItemStack redstone = itemStack(vanillaItem("redstone", Items.redstone), 0);
        ItemStack lapis = itemStack(vanillaItem("dye", Items.dye), 4);
        ItemStack diamond = itemStack(vanillaItem("diamond", Items.diamond), 0);
        ItemStack emerald = itemStack(vanillaItem("emerald", Items.emerald), 0);
        ItemStack quartz = itemStack(quartzItem, 0);
        ItemStack amethyst = oreOr("gemAmethyst", quartzItem, 0);
        ItemStack debris = oreOr("ingotDebris", vanillaBlockItem("obsidian", Blocks.obsidian), 0);
        switch (tier) {
            case BASIC:
                add(list, coal, 30, 2, 5);
                add(list, copper, 25, 2, 4);
                add(list, iron, 20, 1, 3);
                add(list, redstone, 10, 2, 4);
                add(list, lapis, 8, 2, 4);
                add(list, gold, 6, 1, 2);
                add(list, diamond, 1, 1, 1);
                break;
            case RED_DWARF:
                add(list, coal, 25, 2, 6);
                add(list, copper, 20, 2, 5);
                add(list, iron, 22, 1, 4);
                add(list, redstone, 12, 2, 5);
                add(list, lapis, 8, 2, 5);
                add(list, gold, 8, 1, 3);
                add(list, diamond, 2, 1, 1);
                break;
            case YELLOW_STAR:
                add(list, coal, 20, 3, 6);
                add(list, copper, 18, 2, 6);
                add(list, iron, 22, 2, 4);
                add(list, redstone, 12, 3, 6);
                add(list, lapis, 8, 3, 6);
                add(list, gold, 10, 1, 3);
                add(list, emerald, 3, 1, 1);
                add(list, diamond, 3, 1, 1);
                break;
            case BLUE_GIANT:
                add(list, iron, 22, 2, 5);
                add(list, copper, 15, 3, 6);
                add(list, gold, 12, 2, 4);
                add(list, redstone, 12, 3, 6);
                add(list, lapis, 8, 3, 6);
                add(list, quartz, 10, 2, 5);
                add(list, amethyst, 6, 2, 4);
                add(list, emerald, 4, 1, 1);
                add(list, diamond, 5, 1, 1);
                break;
            case NEUTRON_STAR:
                add(list, iron, 20, 2, 6);
                add(list, gold, 14, 2, 4);
                add(list, redstone, 12, 4, 8);
                add(list, lapis, 8, 4, 8);
                add(list, quartz, 10, 3, 6);
                add(list, emerald, 5, 1, 2);
                add(list, diamond, 7, 1, 2);
                add(list, debris, 1, 1, 1);
                break;
            case SINGULARITY:
                add(list, iron, 18, 3, 7);
                add(list, gold, 14, 2, 5);
                add(list, redstone, 10, 4, 8);
                add(list, lapis, 8, 4, 8);
                add(list, quartz, 10, 4, 8);
                add(list, emerald, 6, 1, 3);
                add(list, diamond, 9, 1, 2);
                add(list, debris, 3, 1, 1);
                break;
            default:
                break;
        }
        return list;
    }

    private static void add(List<LootEntry> list, ItemStack prototype, int weight, int min, int max) {
        if (prototype != null) {
            list.add(new LootEntry(prototype, weight, min, max));
        }
    }

    public static int orbitalRolls(SccTier tier) {
        switch (tier == null ? SccTier.BASIC : tier) {
            case RED_DWARF:
            case BLUE_GIANT:
                return 2; // random 1..2 / 2..3 handled in roll
            case YELLOW_STAR:
                return 2;
            case NEUTRON_STAR:
                return 3;
            case SINGULARITY:
                return 4;
            default:
                return 1;
        }
    }

    /** Deterministic random loot table for a tier; tests can pass a fixed seed. */
    public static List<ItemStack> orbitalLoot(SccTier tier, Random random) {
        return orbitalLoot(tier, random, 0);
    }

    /**
     * Orbital loot with the same Fortune scaling as mining an ore block: each chosen drop gets
     * the vanilla {@code 1 + bonus} multiplier, using only values already drawn for the roll so
     * the no-Fortune sequence stays identical.
     */
    public static List<ItemStack> orbitalLoot(SccTier tier, Random random, int fortune) {
        SccTier t = tier == null ? SccTier.BASIC : tier;
        Random r = random == null ? new Random(1L) : random;
        int rolls;
        switch (t) {
            case RED_DWARF:
                rolls = 1 + r.nextInt(2);
                break;
            case YELLOW_STAR:
                rolls = 2;
                break;
            case BLUE_GIANT:
                rolls = 2 + r.nextInt(2);
                break;
            case NEUTRON_STAR:
                rolls = 3;
                break;
            case SINGULARITY:
                rolls = 4;
                break;
            default:
                rolls = 1;
                break;
        }
        List<LootEntry> table = lootFor(t);
        int total = 0;
        for (LootEntry entry : table) {
            total += entry.weight;
        }
        List<ItemStack> loot = new ArrayList<ItemStack>();
        if (total <= 0) {
            return loot;
        }
        for (int roll = 0; roll < rolls; roll++) {
            int pick = r.nextInt(total);
            LootEntry chosen = table.get(0);
            for (LootEntry entry : table) {
                pick -= entry.weight;
                if (pick < 0) {
                    chosen = entry;
                    break;
                }
            }
            int count = chosen.min + (chosen.max > chosen.min ? r.nextInt(chosen.max - chosen.min + 1) : 0);
            if (fortune > 0) {
                long mix = (long) chosen.weight * 1103515245L + (long) count * 12345L
                    + (long) roll * 2654435761L
                    + (long) fortune * 97L
                    + (long) pick * 31L;
                int bonus = (int) Math.floorMod(mix, (long) fortune + 2L) - 1;
                if (bonus > 0) {
                    count *= 1 + bonus;
                }
            }
            ItemStack stack = chosen.prototype.copy();
            stack.stackSize = count;
            loot.add(stack);
        }
        return loot;
    }

    private boolean orbitalRoll(QuarryWorld world) {
        int cost = orbitalFe();
        if (!pay(world, cost, true)) {
            stepError = "nopower";
            return false;
        }
        if (!pay(world, cost, false)) {
            stepError = "nopower";
            return false;
        }
        lastCost = cost;
        Random random = new Random(
            world.gameTime() * 31L + (long) x * 73856093L + (long) y * 19349663L + (long) z * 83492791L + mined);
        boolean silk = has(QuarryCardItem.Kind.SILK);
        int fortune = has(QuarryCardItem.Kind.FORTUNE) && !silk ? stats.fortune : 0;
        List<ItemStack> loot = orbitalLoot(tier, random, fortune);
        int kinds = 0;
        for (ItemStack stack : loot) {
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            String key = Item.itemRegistry.getNameForObject(stack.getItem());
            if (key == null || key.isEmpty()) {
                key = stack.getItem()
                    .getUnlocalizedName();
            }
            found.put(key, found.containsKey(key) ? found.get(key) + stack.stackSize : stack.stackSize);
            kinds++;
            deliver(world, stack);
        }
        orbitalKinds = kinds;
        mined++;
        return true;
    }

    // ------------------------------------------------------------------ estimate and fx

    private void tickEstimate(QuarryWorld world) {
        if (scanCursor < 0L || estimateDone) {
            return;
        }
        Area area = area();
        if (scanCursor == 0L) {
            double sample = area.volume() / (double) ESTIMATE_LIMIT;
            estimateStep = sample <= 1.0D ? 1 : (int) Math.ceil(Math.sqrt(sample));
        }
        int step = Math.max(1, estimateStep);
        int cols = (area.sizeX() + step - 1) / step;
        int rows = (area.sizeZ() + step - 1) / step;
        long total = (long) cols * rows * area.sizeY();
        int samples = step * step;
        int budget = ESTIMATE_BUDGET;
        while (budget-- > 0 && scanCursor < total) {
            long index = scanCursor++;
            int col = (int) (index % cols);
            int row = (int) ((index / cols) % rows);
            int layer = (int) (index / ((long) cols * rows));
            int bx = area.minX() + Math.min(area.sizeX() - 1, col * step + step / 2);
            int bz = area.minZ() + Math.min(area.sizeZ() - 1, row * step + step / 2);
            int by = area.maxY() - layer;
            if (!world.blockLoaded(bx, by, bz)) {
                unknown += samples;
            } else {
                Block block = world.blockAt(bx, by, bz);
                int meta = world.metaAt(bx, by, bz);
                if (isOreBlock(block, meta)) {
                    String key = world.blockKey(bx, by, bz);
                    if (key == null || key.isEmpty()) {
                        key = block.getUnlocalizedName();
                    }
                    Integer old = estimate.get(key);
                    estimate.put(key, (old == null ? 0 : old) + samples);
                }
            }
        }
        if (scanCursor >= total) {
            estimateDone = true;
            scanCursor = -1L;
            requestSync();
        }
    }

    private void recordFx(int bx, int by, int bz, int blockId, int meta) {
        if (pendingFx.size() >= 12) {
            pendingFx.remove(0);
        }
        pendingFx.add(new int[] { bx, by, bz, blockId, meta });
    }

    // ------------------------------------------------------------------ NBT

    public void markDirty() {
        syncDirty = true;
        dirty = true;
    }

    public boolean consumeDirty() {
        boolean value = dirty;
        dirty = false;
        return value;
    }

    public boolean consumeSync() {
        boolean value = syncDirty;
        syncDirty = false;
        return value;
    }

    public void requestSync() {
        syncDirty = true;
    }

    public void writeNBT(NBTTagCompound tag) {
        tag.setString("Tier", tier.id());
        NBTTagList inventory = new NBTTagList();
        for (int i = 0; i < MACHINE_SLOTS; i++) {
            if (slots[i] != null) {
                NBTTagCompound stackTag = new NBTTagCompound();
                stackTag.setByte("Slot", (byte) i);
                slots[i].writeToNBT(stackTag);
                inventory.appendTag(stackTag);
            }
        }
        tag.setTag("Inventory", inventory);
        NBTTagList overflowTag = new NBTTagList();
        for (ItemStack stack : overflow) {
            if (stack != null && stack.stackSize > 0) {
                overflowTag.appendTag(stack.writeToNBT(new NBTTagCompound()));
            }
        }
        tag.setTag("Overflow", overflowTag);
        tag.setIntArray("Area", fields.clone());
        tag.setBoolean("Running", running);
        tag.setBoolean("Refill", refillPit);
        tag.setBoolean("ReplaceFluids", replaceFluids);
        tag.setBoolean("SurveyActive", surveyActive);
        tag.setInteger("Facing", facing);
        tag.setInteger("Dimension", dimensionId);
        tag.setInteger("Energy", energy);
        tag.setBoolean("ByChunk", !oldOrder);
        tag.setLong("Cursor", cursor);
        tag.setLong("FillCursor", fillCursor);
        tag.setLong("Filled", filled);
        tag.setLong("Mined", mined);
        tag.setLong("Skipped", skipped);
        tag.setLong("Voided", voided);
        tag.setLong("Sealed", sealed);
        tag.setInteger("LastCost", lastCost);
        tag.setString("State", status == null ? "idle" : status);
        tag.setString("Owner", owner == null ? "" : owner.toString());
        tag.setString("OwnerName", ownerName == null ? "" : ownerName);
        tag.setInteger("OrbitalKinds", orbitalKinds);
        NBTTagCompound foundTag = new NBTTagCompound();
        for (Map.Entry<String, Long> entry : found.entrySet()) {
            foundTag.setLong(
                entry.getKey(),
                entry.getValue()
                    .longValue());
        }
        tag.setTag("Found", foundTag);
        NBTTagCompound estimateTag = new NBTTagCompound();
        for (Map.Entry<String, Integer> entry : estimate.entrySet()) {
            estimateTag.setInteger(
                entry.getKey(),
                entry.getValue()
                    .intValue());
        }
        tag.setTag("Estimate", estimateTag);
        tag.setBoolean("EstimateDone", estimateDone);
        tag.setInteger("Unknown", unknown);
        tag.setInteger("EstimateStep", estimateStep);
        tag.setLong("ScanCursor", scanCursor);
        if (holeTop != null) {
            if (holePacked == null) {
                holePacked = packHoles(holeTop);
            }
            tag.setByteArray("HolePack", holePacked.clone());
            tag.setIntArray("HoleAt", new int[] { holeMinX, holeMinZ, holeSizeX, holeTop.length });
        }
    }

    public void readNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        SccTier savedTier = SccTier.byId(tag.getString("Tier"));
        if (savedTier != null) {
            setTier(savedTier);
        }
        for (int i = 0; i < MACHINE_SLOTS; i++) {
            slots[i] = null;
        }
        overflow.clear();
        gathered.clear();
        flights.clear();
        pendingFx.clear();
        NBTTagList inventory = tag.getTagList("Inventory", 10);
        for (int i = 0; i < inventory.tagCount(); i++) {
            NBTTagCompound stackTag = inventory.getCompoundTagAt(i);
            int slot = stackTag.getByte("Slot") & 255;
            if (slot >= 0 && slot < MACHINE_SLOTS) {
                slots[slot] = ItemStack.loadItemStackFromNBT(stackTag);
            }
        }
        NBTTagList overflowTag = tag.getTagList("Overflow", 10);
        for (int i = 0; i < overflowTag.tagCount(); i++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(overflowTag.getCompoundTagAt(i));
            if (stack != null && stack.stackSize > 0) {
                overflow.add(stack);
            }
        }
        int[] area = tag.getIntArray("Area");
        if (area != null && area.length == FIELDS) {
            System.arraycopy(area, 0, fields, 0, FIELDS);
        }
        running = tag.getBoolean("Running");
        refillPit = tag.getBoolean("Refill");
        replaceFluids = tag.getBoolean("ReplaceFluids");
        surveyActive = tag.hasKey("SurveyActive") && tag.getBoolean("SurveyActive");
        facing = tag.hasKey("Facing") ? tag.getInteger("Facing") : 0;
        dimensionId = tag.hasKey("Dimension") ? tag.getInteger("Dimension") : 0;
        energy = tag.getInteger("Energy");
        cursor = tag.getLong("Cursor");
        fillCursor = tag.getLong("FillCursor");
        filled = tag.getLong("Filled");
        mined = tag.getLong("Mined");
        skipped = tag.getLong("Skipped");
        voided = tag.getLong("Voided");
        sealed = tag.getLong("Sealed");
        lastCost = tag.getInteger("LastCost");
        oldOrder = tag.hasKey("Cursor") && !tag.getBoolean("ByChunk");
        String state = tag.getString("State");
        status = state == null || state.isEmpty() ? "idle" : state;
        String ownerText = tag.getString("Owner");
        if (ownerText != null && !ownerText.isEmpty()) {
            try {
                owner = UUID.fromString(ownerText);
            } catch (IllegalArgumentException ignored) {
                owner = null;
            }
        } else {
            owner = null;
        }
        ownerName = tag.getString("OwnerName");
        orbitalKinds = tag.getInteger("OrbitalKinds");
        found.clear();
        NBTTagCompound foundTag = tag.getCompoundTag("Found");
        for (Object keyObject : foundTag.func_150296_c()) {
            String key = String.valueOf(keyObject);
            found.put(key, foundTag.getLong(key));
        }
        estimate.clear();
        NBTTagCompound estimateTag = tag.getCompoundTag("Estimate");
        for (Object keyObject : estimateTag.func_150296_c()) {
            String key = String.valueOf(keyObject);
            estimate.put(key, estimateTag.getInteger(key));
        }
        estimateDone = tag.getBoolean("EstimateDone");
        unknown = tag.getInteger("Unknown");
        estimateStep = tag.hasKey("EstimateStep") ? Math.max(1, tag.getInteger("EstimateStep")) : 1;
        scanCursor = tag.hasKey("ScanCursor") ? tag.getLong("ScanCursor") : -1L;
        holeTop = null;
        holePacked = null;
        holeMaxY = Integer.MIN_VALUE;
        if (tag.hasKey("HolePack")) {
            int[] at = tag.getIntArray("HoleAt");
            if (at != null && at.length == 4) {
                short[] unpacked = unpackHoles(tag.getByteArray("HolePack"), at[3]);
                if (unpacked != null) {
                    holeTop = unpacked;
                    holeMinX = at[0];
                    holeMinZ = at[1];
                    holeSizeX = at[2];
                    recomputeHoleMax();
                }
            }
        }
        if (slots[FILL_SLOT] != null && validFill(slots[FILL_SLOT].getItem())) {
            fillItem = slots[FILL_SLOT].getItem();
        } else {
            fillItem = Item.getItemFromBlock(Blocks.cobblestone);
        }
        invalidateFilter();
        // Re-derive whether a saved survey still matches this core, tier and dimension without
        // reading the world; the tier was chosen by the block before this content was loaded.
        updateSurvey(false);
        cooldown = 0;
        stepError = null;
    }

    public void writeSyncNBT(NBTTagCompound tag) {
        writeNBT(tag);
        int size = pendingFx.size();
        int[] fxX = new int[size];
        int[] fxY = new int[size];
        int[] fxZ = new int[size];
        int[] blockIds = new int[size];
        int[] metas = new int[size];
        for (int i = 0; i < size; i++) {
            int[] entry = pendingFx.get(i);
            fxX[i] = entry[0];
            fxY[i] = entry[1];
            fxZ[i] = entry[2];
            blockIds[i] = entry[3];
            metas[i] = entry[4];
        }
        tag.setIntArray("FxX", fxX);
        tag.setIntArray("FxY", fxY);
        tag.setIntArray("FxZ", fxZ);
        tag.setIntArray("FxBlock", blockIds);
        tag.setIntArray("FxMeta", metas);
    }

    public void clearFx() {
        pendingFx.clear();
    }

    public void readSyncNBT(NBTTagCompound tag, long clientTime) {
        List<Flight> previous = new ArrayList<Flight>(flights);
        readNBT(tag);
        flights.clear();
        flights.addAll(previous);
        int[] fxX = tag.getIntArray("FxX");
        int[] fxY = tag.getIntArray("FxY");
        int[] fxZ = tag.getIntArray("FxZ");
        int[] blockIds = tag.getIntArray("FxBlock");
        int[] metas = tag.getIntArray("FxMeta");
        int length = Math
            .min(fxX.length, Math.min(fxY.length, Math.min(fxZ.length, Math.min(blockIds.length, metas.length))));
        for (int i = 0; i < length; i++) {
            // A block on its way arrives: a fast quarry used to wipe them out half way, and they seemed to jump.
            if (flights.size() >= MAX_FLIGHTS) {
                break;
            }
            flights.add(new Flight(fxX[i], fxY[i], fxZ[i], blockIds[i], metas[i], clientTime + i * 2L));
        }
    }
}
