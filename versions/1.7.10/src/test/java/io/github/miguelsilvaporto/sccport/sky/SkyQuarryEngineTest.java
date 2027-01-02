package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class SkyQuarryEngineTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SkyTestSupport.init();
    }

    private static final int CX = 10;
    private static final int CY = 10;
    private static final int CZ = 10;
    private static final int TARGET_X = 10;
    private static final int TARGET_Y = 10;
    private static final int TARGET_Z = 9;

    @AfterEach
    void reset() {
        SkyConfig.reset();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    private static final class FakeWorld implements QuarryWorld {

        final Map<Long, Block> blocks = new HashMap<Long, Block>();
        final Map<Long, Integer> metas = new HashMap<Long, Integer>();
        final Map<Long, Float> hardness = new HashMap<Long, Float>();
        final Set<Long> unloadedChunks = new HashSet<Long>();
        final Set<Long> unloadedBlocks = new HashSet<Long>();
        final Set<Long> holdsItems = new HashSet<Long>();
        final Set<Long> networkBlocks = new HashSet<Long>();
        final Set<Long> entities = new HashSet<Long>();
        final Set<Long> cancelled = new HashSet<Long>();
        final Set<Long> removed = new HashSet<Long>();
        final Set<Long> placed = new HashSet<Long>();
        final List<ItemStack> network = new ArrayList<ItemStack>();
        final List<ItemStack> adjacent = new ArrayList<ItemStack>();
        final Map<Item, Integer> networkSupply = new HashMap<Item, Integer>();
        final List<String> sounds = new ArrayList<String>();
        final List<String> notices = new ArrayList<String>();
        final List<UUID> breakOwners = new ArrayList<UUID>();
        final List<String> breakOwnerNames = new ArrayList<String>();
        final List<Boolean> silkSeen = new ArrayList<Boolean>();
        final List<Integer> fortuneSeen = new ArrayList<Integer>();
        boolean powerEnabled = false;
        long powerStored = 10_000_000L;
        long powerDrawn;
        boolean redstone;
        boolean networkOpen = true;
        boolean adjacentOpen = true;
        boolean watched;
        boolean active;
        int activeCalls;
        int syncs;
        long gameTime;

        static long key(int x, int y, int z) {
            return QuarryEngine.packPos(x, y, z);
        }

        static long chunkKey(int x, int z) {
            return ((long) (x >> 4) & 0xFFFFFFFFL) | ((long) (z >> 4) & 0xFFFFFFFFL) << 32;
        }

        void put(int x, int y, int z, Block block) {
            put(x, y, z, block, 0);
        }

        void put(int x, int y, int z, Block block, int meta) {
            long key = key(x, y, z);
            if (block == SkyTestBlocks.AIR) {
                blocks.remove(key);
                metas.remove(key);
            } else {
                blocks.put(key, block);
                metas.put(key, meta);
            }
        }

        Block get(int x, int y, int z) {
            Block block = blocks.get(key(x, y, z));
            return block == null ? SkyTestBlocks.AIR : block;
        }

        @Override
        public boolean blockLoaded(int x, int y, int z) {
            if (y < 0 || y >= 256) {
                return false;
            }
            long key = key(x, y, z);
            return !unloadedChunks.contains(chunkKey(x, z)) && !unloadedBlocks.contains(key);
        }

        @Override
        public Block blockAt(int x, int y, int z) {
            if (!blockLoaded(x, y, z)) {
                throw new AssertionError("blockAt queried an unloaded position " + x + " " + y + " " + z);
            }
            return get(x, y, z);
        }

        @Override
        public int metaAt(int x, int y, int z) {
            if (!blockLoaded(x, y, z)) {
                throw new AssertionError("metaAt queried an unloaded position");
            }
            Integer meta = metas.get(key(x, y, z));
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public float hardness(int x, int y, int z, Block block, int meta) {
            Long key = Long.valueOf(key(x, y, z));
            Float value = hardness.get(key);
            if (value != null) {
                return value.floatValue();
            }
            return block == null ? -1.0F : block.getBlockHardness(null, x, y, z);
        }

        @Override
        public boolean isAir(int x, int y, int z) {
            Block block = blockAt(x, y, z);
            return block == null || block == SkyTestBlocks.AIR
                || block.getMaterial() == net.minecraft.block.material.Material.air;
        }

        @Override
        public boolean isFluid(int x, int y, int z) {
            Block block = blockAt(x, y, z);
            return block != null && block.getMaterial()
                .isLiquid();
        }

        @Override
        public boolean isSourceFluid(int x, int y, int z) {
            return isFluid(x, y, z) && metaAt(x, y, z) == 0;
        }

        int storedFluids;

        @Override
        public void storeFluid(int x, int y, int z) {
            assertTrue(isSourceFluid(x, y, z), "only a source block that still stands fills a bucket");
            storedFluids++;
        }

        @Override
        public boolean isNetworkBlock(int x, int y, int z) {
            return networkBlocks.contains(key(x, y, z));
        }

        @Override
        public boolean holdsItems(int x, int y, int z) {
            return holdsItems.contains(key(x, y, z));
        }

        @Override
        public boolean hasEntities(int x, int y, int z) {
            return entities.contains(key(x, y, z));
        }

        @Override
        public boolean isRedstonePowered(int x, int y, int z) {
            return redstone;
        }

        @Override
        public void setAir(int x, int y, int z) {
            if (!blockLoaded(x, y, z)) {
                throw new AssertionError("setAir on unloaded position");
            }
            long key = key(x, y, z);
            blocks.remove(key);
            metas.remove(key);
            removed.add(key);
        }

        @Override
        public void setBlock(int x, int y, int z, Block block, int meta) {
            if (!blockLoaded(x, y, z)) {
                throw new AssertionError("setBlock on unloaded position");
            }
            put(x, y, z, block, meta);
            placed.add(key(x, y, z));
        }

        @Override
        public boolean fireBreakEvent(int x, int y, int z, Block block, int meta, UUID owner, String ownerName) {
            breakOwners.add(owner);
            breakOwnerNames.add(ownerName);
            return !cancelled.contains(key(x, y, z));
        }

        @Override
        public List<ItemStack> drops(int x, int y, int z, int fortune, boolean silk, UUID owner, String ownerName) {
            List<ItemStack> result = new ArrayList<ItemStack>();
            Block block = blockAt(x, y, z);
            int meta = metaAt(x, y, z);
            fortuneSeen.add(Integer.valueOf(fortune));
            silkSeen.add(Boolean.valueOf(silk));
            if (block == null || block == SkyTestBlocks.AIR) {
                return result;
            }
            if (silk) {
                Item item = Item.getItemFromBlock(block);
                if (item != null) {
                    result.add(new ItemStack(item, 1, meta));
                }
                return result;
            }
            Item item = block.getItemDropped(meta, new Random(1L), fortune);
            if (item != null) {
                int count = block.quantityDropped(meta, fortune, new Random(1L));
                result.add(new ItemStack(item, Math.max(1, count), block.damageDropped(meta)));
            }
            return result;
        }

        @Override
        public boolean powerEnabled() {
            return powerEnabled;
        }

        @Override
        public long drawPower(long wanted, boolean simulate) {
            if (!powerEnabled) {
                return 0L;
            }
            long got = Math.min(wanted, powerStored);
            if (!simulate) {
                powerStored -= got;
                powerDrawn += got;
            }
            return got;
        }

        @Override
        public ItemStack insertNetwork(ItemStack stack) {
            if (!networkOpen || stack == null) {
                return stack;
            }
            network.add(stack.copy());
            return null;
        }

        @Override
        public ItemStack insertAdjacent(ItemStack stack) {
            if (!adjacentOpen || stack == null) {
                return stack;
            }
            adjacent.add(stack.copy());
            return null;
        }

        @Override
        public ItemStack extractNetwork(ItemStack prototype, int amount) {
            if (prototype == null || amount <= 0) {
                return null;
            }
            Integer have = networkSupply.get(prototype.getItem());
            if (have == null || have.intValue() < amount) {
                return null;
            }
            networkSupply.put(prototype.getItem(), Integer.valueOf(have.intValue() - amount));
            return new ItemStack(prototype.getItem(), amount, prototype.getItemDamage());
        }

        @Override
        public long gameTime() {
            return gameTime;
        }

        @Override
        public int maxBuildHeight() {
            return 256;
        }

        @Override
        public void setActive(int x, int y, int z, boolean active) {
            activeCalls++;
            this.active = active;
        }

        @Override
        public void notice(UUID owner, String ownerName, int x, int y, int z, boolean filled) {
            notices.add(filled ? "filled" : "done");
        }

        @Override
        public void sync() {
            syncs++;
        }

        @Override
        public boolean watched() {
            return watched;
        }

        @Override
        public String blockKey(int x, int y, int z) {
            Block block = blockAt(x, y, z);
            return block == null ? "" : String.valueOf(Block.blockRegistry.getNameForObject(block));
        }

        @Override
        public void playSound(String key, double x, double y, double z, float volume, float pitch) {
            sounds.add(key);
        }
    }

    private static Item item(Block block) {
        return Item.getItemFromBlock(block);
    }

    private static ItemStack card(QuarryCardItem.Kind kind) {
        return new ItemStack(SkyTestBlocks.card(kind), 1);
    }

    private static QuarryEngine engine(SccTier tier, FakeWorld world) {
        QuarryEngine core = new QuarryEngine(tier);
        core.setPosition(CX, CY, CZ);
        core.setFacing(2);
        core.setDimensionId(0);
        core.setMaxBuildHeight(256);
        core.setOwner(UUID.fromString("00000000-0000-0000-0000-000000000123"), "Tester");
        core.setFillItem(SkyTestBlocks.COBBLESTONE_ITEM);
        world.put(CX, CY, CZ, SkyTestBlocks.AIR);
        return core;
    }

    private static void singleTarget(QuarryEngine core) {
        core.setField(QuarryEngine.F_AHEAD, 1);
        core.setField(QuarryEngine.F_SIDE, 0);
        core.setField(QuarryEngine.F_WIDTH, 1);
        core.setField(QuarryEngine.F_LENGTH, 1);
        core.setField(QuarryEngine.F_DEPTH, 1);
        core.setField(QuarryEngine.F_HEIGHT, 0);
    }

    private static void step(QuarryEngine core, FakeWorld world) {
        if (core.running()) {
            core.toggleRunning();
        }
        core.toggleRunning();
        world.gameTime++;
        core.tick(world);
    }

    /** From play: lava ran into the places dug before it, and the area had to be run twice. */
    @Test
    void theLiquidsOfASlabGoBeforeItsBlocks() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        singleTarget(core);
        core.setField(QuarryEngine.F_WIDTH, 5);
        core.setField(QuarryEngine.F_LENGTH, 5);
        core.setStack(0, card(QuarryCardItem.Kind.FLUIDS));
        QuarryEngine.Area area = core.area();
        int[] first = area.at(0);
        int[] last = area.at(area.bandEnd(0) - 1);
        world.put(first[0], first[1], first[2], SkyTestBlocks.COBBLESTONE);
        world.put(last[0], last[1], last[2], SkyTestBlocks.WATER);
        step(core, world);
        for (int i = 0; i < 10 && world.storedFluids == 0; i++) {
            world.gameTime += 20;
            core.tick(world);
            if (world.storedFluids == 0) {
                assertSame(SkyTestBlocks.COBBLESTONE, world.get(first[0], first[1], first[2]));
            }
        }
        assertEquals(1, world.storedFluids);
    }

    @Test
    void statsFieldsAreaClampingAndProgressTableMatchTheOriginal() {
        assertEquals(10, QuarryEngine.statsFor(SccTier.BASIC).ticks);
        assertEquals(5, QuarryEngine.statsFor(SccTier.RED_DWARF).ticks);
        assertEquals(2, QuarryEngine.statsFor(SccTier.YELLOW_STAR).ticks);
        assertEquals(1, QuarryEngine.statsFor(SccTier.BLUE_GIANT).ticks);
        assertEquals(2, QuarryEngine.statsFor(SccTier.NEUTRON_STAR).layers);
        assertEquals(3, QuarryEngine.statsFor(SccTier.SINGULARITY).layers);
        assertEquals(2, QuarryEngine.statsFor(SccTier.SINGULARITY).columns);
        assertEquals(6, QuarryEngine.unlockedCards(SccTier.SINGULARITY));
        assertEquals(3, QuarryEngine.unlockedCards(SccTier.YELLOW_STAR));
        assertEquals(48, QuarryEngine.surveySide(32));

        assertEquals(1, QuarryEngine.clampField(QuarryEngine.F_WIDTH, 0, 32, 48, 64, 100, 1, 1));
        assertEquals(48, QuarryEngine.clampField(QuarryEngine.F_WIDTH, 99, 32, 48, 64, 100, 1, 1));
        assertEquals(64, QuarryEngine.clampField(QuarryEngine.F_DEPTH, 99, 32, 48, 64, 100, 1, 1));
        assertEquals(1, QuarryEngine.clampField(QuarryEngine.F_DEPTH, -5, 32, 48, 64, 100, 1, 1));
        assertEquals(-32, QuarryEngine.clampField(QuarryEngine.F_AHEAD, -99, 32, 48, 64, 100, 8, 8));
        assertEquals(72, QuarryEngine.clampField(QuarryEngine.F_AHEAD, 99, 32, 48, 64, 100, 8, 8));
        assertEquals(-64, QuarryEngine.clampField(QuarryEngine.F_HEIGHT, -99, 32, 48, 64, 90, 1, 1));
        assertEquals(90, QuarryEngine.clampField(QuarryEngine.F_HEIGHT, 999, 32, 48, 64, 90, 1, 1));

        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        assertEquals(8, core.field(QuarryEngine.F_WIDTH));
        assertEquals(32, core.maxSize());
        QuarryEngine.Area area = core.area();
        assertEquals(7, area.minX());
        assertEquals(14, area.maxX());
        assertEquals(2, area.minZ());
        assertEquals(9, area.maxZ());
        assertEquals(3, area.minY());
        assertEquals(10, area.maxY());
        assertEquals(512L, area.total());
        assertFalse(area.tiled());
        assertTrue(area.contains(7, 10, 2));
        assertTrue(area.contains(14, 3, 9));
        assertFalse(area.contains(CX, CY, CZ));
        int[] first = area.at(0L);
        assertNotNull(first);
        assertEquals(7, first[0]);
        assertEquals(10, first[1]);
        assertEquals(2, first[2]);
        assertNull(area.at(area.total()));
        assertEquals(32768L, new QuarryEngine.Area(0, 0, 0, 31, 7, 127, 1).total());
        assertFalse(new QuarryEngine.Area(0, 0, 0, 31, 0, 31, 1).tiled());
        assertTrue(new QuarryEngine.Area(0, 0, 0, 32, 0, 0, 1).tiled());
        assertTrue(new QuarryEngine.Area(0, 0, 0, 96, 0, 0, 1).tiled());

        // Layers pad the area when sizeY is not a multiple of the layer count.
        QuarryEngine layered = new QuarryEngine(SccTier.NEUTRON_STAR);
        layered.setPosition(0, 10, 0);
        layered.setFacing(2);
        layered.setField(QuarryEngine.F_AHEAD, 0);
        layered.setField(QuarryEngine.F_SIDE, 0);
        layered.setField(QuarryEngine.F_WIDTH, 1);
        layered.setField(QuarryEngine.F_LENGTH, 1);
        layered.setField(QuarryEngine.F_DEPTH, 5);
        layered.setField(QuarryEngine.F_HEIGHT, 0);
        QuarryEngine.Area padded = layered.area();
        assertEquals(5, padded.sizeY());
        assertEquals(6L, padded.slots());
        assertEquals(6L, padded.total());
        assertNotNull(padded.at(4L));
        assertNull(padded.at(5L));
        assertEquals(5, layered.field(QuarryEngine.F_DEPTH));
    }

    @Test
    void cardsSurchargesCapacityAndSurveyRulesMatchTheTable() {
        FakeWorld world = new FakeWorld();
        QuarryEngine basic = engine(SccTier.BASIC, world);
        assertEquals(1, basic.unlockedCards());
        basic.setStack(0, card(QuarryCardItem.Kind.FORTUNE));
        basic.setStack(1, card(QuarryCardItem.Kind.SILK));
        assertTrue(basic.has(QuarryCardItem.Kind.FORTUNE));
        assertFalse(basic.has(QuarryCardItem.Kind.SILK)); // slot 1 is locked on Basic
        // Fortune is +100 %, so 800 -> 1600; Silk in the locked slot does not add its +50 %.
        assertEquals(100, basic.cardSurcharge());
        assertEquals(1600, basic.nominalCost());
        assertEquals(50000, basic.capacity());
        basic.setStack(0, card(QuarryCardItem.Kind.ORBITAL));
        assertTrue(basic.orbital());
        assertEquals(500000, basic.capacity());
        assertEquals(2084L, basic.fullSpeedFePerTick());
        assertFalse(basic.has(QuarryCardItem.Kind.FORTUNE));
        basic.setStack(0, card(QuarryCardItem.Kind.VOID));
        assertEquals(10, basic.cardSurcharge());
        assertEquals(880, basic.nominalCost());
        basic.setStack(0, card(QuarryCardItem.Kind.FILL));
        assertEquals(0, basic.cardSurcharge());
        assertEquals(25, QuarryCardItem.Kind.FILL.surcharge);
        assertEquals(25, QuarryCardItem.Kind.FLUIDS.surcharge);
        assertEquals(0, QuarryCardItem.Kind.ORBITAL.surcharge);

        FakeWorld world2 = new FakeWorld();
        QuarryEngine red = engine(SccTier.RED_DWARF, world2);
        assertEquals(2, red.unlockedCards());
        red.setStack(0, card(QuarryCardItem.Kind.VOID));
        red.setStack(1, card(QuarryCardItem.Kind.SILK));
        assertEquals(60, red.cardSurcharge());
        assertEquals(1600, red.nominalCost());
        red.setStack(1, card(QuarryCardItem.Kind.FORTUNE));
        assertEquals(110, red.cardSurcharge());
        assertEquals(2100, red.nominalCost());

        // Survey tool applies its stored fields and raises the side limit to 150 %.
        FakeWorld world3 = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world3);
        world3.put(7, 10, 2, SkyTestBlocks.STONE); // first default-area block
        step(core, world3);
        assertTrue(core.cursor() > 0L);
        long cursorBeforeSurvey = core.cursor();
        int[] surveyFields = { 12, 12, 10, 1, -3, 0 };
        ItemStack survey = new ItemStack(new QuarrySurveyItem(), 1);
        QuarrySurveyItem.write(
            survey,
            new QuarrySurveyItem.Survey(0, CX, CY, CZ, 2, SccTier.BASIC.ordinal(), 32, 64, surveyFields));
        core.setStack(QuarryEngine.SURVEY_SLOT, survey);
        assertTrue(core.surveyBonus());
        assertEquals(48, core.maxSize());
        assertEquals(12, core.field(QuarryEngine.F_WIDTH));
        assertEquals(12, core.field(QuarryEngine.F_LENGTH));
        assertEquals(10, core.field(QuarryEngine.F_DEPTH));
        assertTrue(cursorBeforeSurvey > 0L);
        assertEquals(0L, core.cursor());
        core.setField(QuarryEngine.F_WIDTH, 45);
        assertEquals(45, core.field(QuarryEngine.F_WIDTH));
        core.setStack(QuarryEngine.SURVEY_SLOT, null);
        assertFalse(core.surveyBonus());
        assertEquals(32, core.maxSize());
        assertEquals(32, core.field(QuarryEngine.F_WIDTH)); // clamped back to the tier limit
        assertEquals(0L, core.cursor());
    }

    @Test
    void workBudgetHonoursLayersTimesColumnsAndCooldown() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        QuarryEngine.Area area = core.area();
        for (long i = 0; i < area.total(); i++) {
            int[] pos = area.at(i);
            if (pos != null) {
                world.put(pos[0], pos[1], pos[2], SkyTestBlocks.STONE);
            }
        }
        core.toggleRunning();
        world.gameTime++;
        core.tick(world);
        assertEquals(1L, core.mined());
        assertEquals(1L, core.cursor());
        for (int i = 0; i < 9; i++) {
            world.gameTime++;
            core.tick(world);
        }
        assertEquals(1L, core.mined());
        world.gameTime++;
        core.tick(world);
        assertEquals(2L, core.mined());

        FakeWorld world2 = new FakeWorld();
        QuarryEngine singularity = engine(SccTier.SINGULARITY, world2);
        QuarryEngine.Area area2 = singularity.area();
        for (long i = 0; i < area2.total(); i++) {
            int[] pos = area2.at(i);
            if (pos != null) {
                world2.put(pos[0], pos[1], pos[2], SkyTestBlocks.STONE);
            }
        }
        singularity.toggleRunning();
        world2.gameTime++;
        singularity.tick(world2);
        assertEquals(6L, singularity.mined()); // layers 3 x columns 2
        assertEquals(6L, singularity.cursor());
    }

    @Test
    void scanBudgetStopsAt512NonAirAndAirBudgetAt8192() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        QuarryEngine.Area area = core.area();
        for (long i = 0; i < area.total(); i++) {
            int[] pos = area.at(i);
            if (pos != null) {
                world.put(pos[0], pos[1], pos[2], SkyTestBlocks.BEDROCK);
            }
        }
        step(core, world);
        assertEquals(512L, core.cursor());
        assertEquals(512L, core.skipped());
        assertEquals(0L, core.mined());
        assertFalse(world.cancelled.contains(FakeWorld.key(TARGET_X, TARGET_Y, TARGET_Z)));

        FakeWorld world2 = new FakeWorld();
        QuarryEngine blue = engine(SccTier.BLUE_GIANT, world2);
        blue.setField(QuarryEngine.F_WIDTH, 64);
        blue.setField(QuarryEngine.F_LENGTH, 64);
        blue.setField(QuarryEngine.F_DEPTH, 8);
        blue.setField(QuarryEngine.F_AHEAD, 0);
        blue.setField(QuarryEngine.F_SIDE, 0);
        blue.setField(QuarryEngine.F_HEIGHT, 0);
        step(blue, world2);
        assertEquals(8192L, blue.cursor());
        assertEquals(0L, blue.mined());
        assertTrue("working".equals(blue.status()));
    }

    @Test
    void savedTierIsReadBeforeContentAfterRestart() {
        QuarryEngine red = new QuarryEngine(SccTier.RED_DWARF);
        red.setStack(1, card(QuarryCardItem.Kind.ORES));
        NBTTagCompound tag = new NBTTagCompound();
        red.writeNBT(tag);
        QuarryEngine loaded = new QuarryEngine(SccTier.BASIC);
        loaded.readNBT(tag);
        assertSame(SccTier.RED_DWARF, loaded.tier());
        assertEquals(2, loaded.unlockedCards());
        assertTrue(loaded.has(QuarryCardItem.Kind.ORES));
    }

    @Test
    void quarryEnergyOutStopsBeforeBlockAndRefillsFromNetwork() {
        FakeWorld world = new FakeWorld();
        world.powerEnabled = true;
        world.powerStored = 0L;
        QuarryEngine core = engine(SccTier.BASIC, world);
        singleTarget(core);
        world.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        step(core, world);
        assertEquals("nopower", core.status());
        assertEquals(0L, core.mined());
        assertSame(SkyTestBlocks.STONE, world.get(TARGET_X, TARGET_Y, TARGET_Z));
        world.powerStored = 10_000L;
        step(core, world);
        assertEquals(1L, core.mined());
        assertEquals("done", core.status());
        assertSame(SkyTestBlocks.AIR, world.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertTrue(world.powerDrawn > 0L);
    }

    @Test
    void restartMidAreaDoesNotLoseOrDuplicateMinedBlocks() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        core.setField(QuarryEngine.F_WIDTH, 1);
        core.setField(QuarryEngine.F_LENGTH, 1);
        core.setField(QuarryEngine.F_DEPTH, 2);
        core.setField(QuarryEngine.F_AHEAD, 1);
        core.setField(QuarryEngine.F_SIDE, 0);
        core.setField(QuarryEngine.F_HEIGHT, 0);
        QuarryEngine.Area area = core.area();
        assertEquals(2L, area.total());
        for (long i = 0; i < area.total(); i++) {
            int[] pos = area.at(i);
            world.put(pos[0], pos[1], pos[2], SkyTestBlocks.STONE);
        }
        step(core, world);
        assertEquals(1L, core.mined());
        NBTTagCompound saved = new NBTTagCompound();
        core.writeNBT(saved);
        QuarryEngine loaded = new QuarryEngine(SccTier.BASIC);
        loaded.readNBT(saved);
        loaded.setPosition(CX, CY, CZ);
        assertEquals(1L, loaded.mined());
        assertEquals(1L, loaded.cursor());
        step(loaded, world);
        assertEquals(2L, loaded.mined());
        assertEquals(2L, loaded.cursor());
        assertEquals("done", loaded.status());
        assertEquals(2L, totalItemCount(world.network, SkyTestBlocks.COBBLESTONE_ITEM));
        assertEquals(0L, bufferCount(loaded));
        assertTrue(
            loaded.overflow()
                .isEmpty());
    }

    @Test
    void unbreakableHarvestTierClaimsTileEntitiesAndUnloadedChunksAreSafe() {
        // Bedrock is unbreakable.
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        singleTarget(core);
        world.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.BEDROCK);
        step(core, world);
        assertEquals(0L, core.mined());
        assertEquals(1L, core.skipped());
        assertSame(SkyTestBlocks.BEDROCK, world.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertSame(0, world.breakOwners.size());

        // Obsidian cannot be harvested by the Basic iron virtual pick but can by Red Dwarf diamond.
        FakeWorld world2 = new FakeWorld();
        QuarryEngine basic = engine(SccTier.BASIC, world2);
        singleTarget(basic);
        world2.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.OBSIDIAN);
        step(basic, world2);
        assertEquals(0L, basic.mined());
        assertEquals(1L, basic.skipped());
        assertSame(SkyTestBlocks.OBSIDIAN, world2.get(TARGET_X, TARGET_Y, TARGET_Z));

        FakeWorld world3 = new FakeWorld();
        QuarryEngine red = engine(SccTier.RED_DWARF, world3);
        singleTarget(red);
        world3.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.OBSIDIAN);
        step(red, world3);
        assertEquals(1L, red.mined());
        assertEquals(0L, red.skipped());
        assertSame(SkyTestBlocks.AIR, world3.get(TARGET_X, TARGET_Y, TARGET_Z));

        // Claims cancel through the BreakEvent seam and get the owner's fake player identity.
        FakeWorld claimWorld = new FakeWorld();
        QuarryEngine claimed = engine(SccTier.BASIC, claimWorld);
        singleTarget(claimed);
        claimWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        claimWorld.cancelled.add(FakeWorld.key(TARGET_X, TARGET_Y, TARGET_Z));
        step(claimed, claimWorld);
        assertEquals(0L, claimed.mined());
        assertEquals(1L, claimed.skipped());
        assertSame(SkyTestBlocks.STONE, claimWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertEquals(1, claimWorld.breakOwners.size());
        assertEquals(UUID.fromString("00000000-0000-0000-0000-000000000123"), claimWorld.breakOwners.get(0));
        assertEquals("Tester", claimWorld.breakOwnerNames.get(0));
        claimWorld.cancelled.clear();
        claimed.restart();
        step(claimed, claimWorld);
        assertEquals(1L, claimed.mined());
        assertSame(SkyTestBlocks.AIR, claimWorld.get(TARGET_X, TARGET_Y, TARGET_Z));

        // Tile entities holding items or network blocks are skipped; a plain tile entity is mined.
        FakeWorld tileWorld = new FakeWorld();
        QuarryEngine tileCore = engine(SccTier.BASIC, tileWorld);
        singleTarget(tileCore);
        tileWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        tileWorld.holdsItems.add(FakeWorld.key(TARGET_X, TARGET_Y, TARGET_Z));
        step(tileCore, tileWorld);
        assertEquals(0L, tileCore.mined());
        assertEquals(1L, tileCore.skipped());
        assertSame(SkyTestBlocks.STONE, tileWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        tileWorld.holdsItems.clear();
        tileWorld.networkBlocks.add(FakeWorld.key(TARGET_X, TARGET_Y, TARGET_Z));
        tileCore.restart();
        step(tileCore, tileWorld);
        assertEquals(0L, tileCore.mined());
        assertEquals(2L, tileCore.skipped());
        assertSame(SkyTestBlocks.STONE, tileWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        tileWorld.networkBlocks.clear();
        tileCore.restart();
        step(tileCore, tileWorld);
        assertEquals(1L, tileCore.mined());
        assertSame(SkyTestBlocks.AIR, tileWorld.get(TARGET_X, TARGET_Y, TARGET_Z));

        // Unloaded chunks are never queried or loaded; the cursor waits.
        FakeWorld loadWorld = new FakeWorld();
        QuarryEngine loadCore = engine(SccTier.BASIC, loadWorld);
        singleTarget(loadCore);
        // Put the single target in a different chunk from the core so the core keeps ticking.
        loadCore.setField(QuarryEngine.F_AHEAD, 16);
        int farZ = CZ - 16;
        loadWorld.put(TARGET_X, TARGET_Y, farZ, SkyTestBlocks.STONE);
        loadWorld.unloadedChunks.add(FakeWorld.chunkKey(TARGET_X, farZ));
        step(loadCore, loadWorld);
        assertEquals("unloaded", loadCore.status());
        assertEquals(0L, loadCore.cursor());
        assertEquals(0L, loadCore.mined());
        assertSame(SkyTestBlocks.STONE, loadWorld.get(TARGET_X, TARGET_Y, farZ));
        loadWorld.unloadedChunks.clear();
        step(loadCore, loadWorld);
        assertEquals(1L, loadCore.mined());
        assertEquals(1L, loadCore.cursor());
        assertEquals("done", loadCore.status());
    }

    @Test
    void largeAreasAreDugOneChunkAfterTheOther() {
        QuarryEngine.Area area = new QuarryEngine.Area(-5, 10, 3, 60, 40, 50, 3);
        java.util.Set<Long> finished = new java.util.HashSet<Long>();
        java.util.Set<String> seen = new java.util.HashSet<String>();
        long last = Long.MIN_VALUE;
        for (long i = 0L; i < area.total(); i++) {
            int[] at = area.at(i);
            if (at == null) {
                continue;
            }
            assertTrue(seen.add(at[0] + " " + at[1] + " " + at[2]));
            long chunk = (long) (at[0] >> 4) << 32 | (at[2] >> 4) & 0xFFFFFFFFL;
            if (chunk != last) {
                assertTrue(finished.add(chunk), "a chunk is needed twice");
                last = chunk;
            }
        }
        assertEquals(area.volume(), seen.size());
    }

    @Test
    void aPlaceInTheOrderOfOlderVersionsStartsOver() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.SINGULARITY, world);
        core.setField(QuarryEngine.F_WIDTH, 40);
        core.setField(QuarryEngine.F_LENGTH, 2);
        core.setField(QuarryEngine.F_DEPTH, 2);
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        core.writeNBT(tag);
        assertTrue(tag.getBoolean("ByChunk"));
        tag.removeTag("ByChunk");
        tag.setLong("Cursor", 100L);
        tag.setBoolean("Running", true);
        QuarryEngine old = engine(SccTier.SINGULARITY, world);
        old.readNBT(tag);
        int[] first = old.area()
            .at(0L);
        world.put(first[0], first[1], first[2], SkyTestBlocks.STONE);
        for (int i = 0; i < 5; i++) {
            step(old, world);
        }
        assertSame(SkyTestBlocks.AIR, world.get(first[0], first[1], first[2]));
    }

    @Test
    void unloadedChunkDuringLargeAreaScanIsNeverQueried() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        QuarryEngine.Area area = core.area();
        for (long i = 0; i < area.total(); i++) {
            int[] pos = area.at(i);
            if (pos != null) {
                world.put(pos[0], pos[1], pos[2], SkyTestBlocks.STONE);
            }
        }
        // Unload the chunk that owns the second cursor position (x=8, z=2 is still chunk 0,0);
        // unload a far chunk by placing a wide area.
        core.setField(QuarryEngine.F_WIDTH, 16);
        core.setField(QuarryEngine.F_LENGTH, 1);
        core.setField(QuarryEngine.F_DEPTH, 1);
        core.setField(QuarryEngine.F_AHEAD, 0);
        core.setField(QuarryEngine.F_SIDE, 0);
        core.setField(QuarryEngine.F_HEIGHT, 0);
        QuarryEngine.Area wide = core.area();
        for (long i = 0; i < wide.total(); i++) {
            int[] pos = wide.at(i);
            if (pos != null) {
                world.put(pos[0], pos[1], pos[2], SkyTestBlocks.STONE);
            }
        }
        world.unloadedChunks.add(FakeWorld.chunkKey(16, 0));
        // x=10 is the core itself (free skip), so the next five positions x=11..15 are mined.
        for (int i = 0; i < 5; i++) {
            step(core, world);
        }
        assertEquals(5L, core.mined());
        assertEquals(6L, core.cursor());
        assertEquals("working", core.status());
        // The next position x=16 lies in the unloaded chunk: wait without reading or loading it.
        step(core, world);
        assertEquals("unloaded", core.status());
        assertEquals(6L, core.cursor());
        assertEquals(5L, core.mined());
        world.unloadedChunks.clear();
        step(core, world);
        assertEquals(6L, core.mined());
        assertEquals(7L, core.cursor());
    }

    @Test
    void deliveryFlushOverflowAndConservationAcrossNetworkChestAndBuffer() {
        FakeWorld world = new FakeWorld();
        world.networkOpen = false;
        world.adjacentOpen = false;
        QuarryEngine core = engine(SccTier.BASIC, world);
        core.setField(QuarryEngine.F_WIDTH, 1);
        core.setField(QuarryEngine.F_LENGTH, 1);
        core.setField(QuarryEngine.F_DEPTH, 2);
        core.setField(QuarryEngine.F_AHEAD, 1);
        core.setField(QuarryEngine.F_SIDE, 0);
        core.setField(QuarryEngine.F_HEIGHT, 0);
        QuarryEngine.Area area = core.area();
        assertEquals(2L, area.total());
        for (long i = 0; i < area.total(); i++) {
            int[] pos = area.at(i);
            world.put(pos[0], pos[1], pos[2], SkyTestBlocks.STONE);
        }
        // Fill the 9 buffer slots with 64 cobblestone each (576).
        for (int i = 0; i < QuarryEngine.BUFFER_SLOTS; i++) {
            core.setStack(QuarryEngine.CARD_SLOTS + i, new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 64));
        }
        step(core, world);
        assertEquals(1L, core.mined());
        assertEquals("full", core.status());
        assertEquals(576L, bufferCount(core));
        assertEquals(
            1,
            core.overflow()
                .size());
        assertTrue(world.network.isEmpty());
        assertTrue(world.adjacent.isEmpty());
        step(core, world);
        assertEquals(
            1,
            core.overflow()
                .get(0).stackSize);
        assertEquals(1L, core.mined()); // did not mine another block while full
        assertEquals(576L, bufferCount(core));

        // Open the network and flush: 576 + 1 in overflow, then the second stone drops one more.
        world.networkOpen = true;
        step(core, world);
        assertEquals(2L, core.mined());
        // 577 flushed from buffer/overflow + 1 mined = 578
        assertEquals(578L, totalItemCount(world.network, SkyTestBlocks.COBBLESTONE_ITEM));
        assertEquals(0L, bufferCount(core));
        assertTrue(
            core.overflow()
                .isEmpty());
        assertEquals("done", core.status());

        // Network first, adjacent second, buffer last.
        FakeWorld orderWorld = new FakeWorld();
        orderWorld.networkOpen = false;
        orderWorld.adjacentOpen = true;
        QuarryEngine orderCore = engine(SccTier.BASIC, orderWorld);
        singleTarget(orderCore);
        orderWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        step(orderCore, orderWorld);
        assertEquals(1L, totalItemCount(orderWorld.adjacent, SkyTestBlocks.COBBLESTONE_ITEM));
        assertTrue(orderWorld.network.isEmpty());
    }

    private static long bufferCount(QuarryEngine core) {
        long count = 0;
        for (int i = QuarryEngine.CARD_SLOTS; i < QuarryEngine.CARD_SLOTS + QuarryEngine.BUFFER_SLOTS; i++) {
            ItemStack stack = core.getStack(i);
            if (stack != null) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static long totalItemCount(List<ItemStack> stacks, Item item) {
        long count = 0;
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    @Test
    void voidSilkFortuneOresAndFilterCardsChangeDropsAndSkippedBlocks() {
        // Void card removes cobblestone drops and counts them.
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        singleTarget(core);
        core.setStack(0, card(QuarryCardItem.Kind.VOID));
        world.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        step(core, world);
        assertEquals(1L, core.mined());
        assertEquals(1L, core.voided());
        assertTrue(world.network.isEmpty());
        assertTrue(bufferCount(core) == 0L);

        // Silk wins over fortune and asks for silk drops.
        FakeWorld silkWorld = new FakeWorld();
        QuarryEngine silk = engine(SccTier.RED_DWARF, silkWorld);
        singleTarget(silk);
        silk.setStack(0, card(QuarryCardItem.Kind.SILK));
        silk.setStack(1, card(QuarryCardItem.Kind.FORTUNE));
        silkWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.DIAMOND_ORE);
        step(silk, silkWorld);
        assertEquals(1L, silk.mined());
        assertEquals(Boolean.TRUE, silkWorld.silkSeen.get(0));
        assertEquals(Integer.valueOf(0), silkWorld.fortuneSeen.get(0));
        assertEquals(1L, totalItemCount(silkWorld.network, SkyTestBlocks.DIAMOND_ORE_ITEM));

        FakeWorld fortuneWorld = new FakeWorld();
        QuarryEngine fortune = engine(SccTier.RED_DWARF, fortuneWorld);
        singleTarget(fortune);
        fortune.setStack(0, card(QuarryCardItem.Kind.FORTUNE));
        fortuneWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.DIAMOND_ORE);
        step(fortune, fortuneWorld);
        assertEquals(1L, fortune.mined());
        assertEquals(Boolean.FALSE, fortuneWorld.silkSeen.get(0));
        assertEquals(Integer.valueOf(2), fortuneWorld.fortuneSeen.get(0));

        // Ores only skips stone without counting it as skipped, and mines the diamond ore.
        FakeWorld oresWorld = new FakeWorld();
        QuarryEngine ores = engine(SccTier.BASIC, oresWorld);
        singleTarget(ores);
        ores.setStack(0, card(QuarryCardItem.Kind.ORES));
        oresWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        step(ores, oresWorld);
        assertEquals(0L, ores.mined());
        assertEquals(0L, ores.skipped());
        assertSame(SkyTestBlocks.STONE, oresWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        ores.toggleRunning();
        ores.toggleRunning();
        ores.restart();
        oresWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.DIAMOND_ORE);
        step(ores, oresWorld);
        assertEquals(1L, ores.mined());
        assertTrue(
            ores.found()
                .containsKey("minecraft:diamond_ore"));

        // Filter card whitelist/blacklist and NBT persistence.
        FakeWorld filterWorld = new FakeWorld();
        QuarryEngine filterCore = engine(SccTier.BASIC, filterWorld);
        singleTarget(filterCore);
        filterCore.setStack(0, card(QuarryCardItem.Kind.FILTER));
        filterCore.editFilter(0, ItemFilter.itemEntry(SkyTestBlocks.COBBLESTONE_ITEM));
        assertTrue(filterCore.filterAccepts(SkyTestBlocks.COBBLESTONE, 0));
        assertFalse(filterCore.filterAccepts(SkyTestBlocks.STONE, 0));
        filterWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        step(filterCore, filterWorld);
        assertEquals(0L, filterCore.mined());
        assertSame(SkyTestBlocks.STONE, filterWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        filterCore.toggleRunning();
        filterCore.toggleRunning();
        filterCore.restart();
        filterWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.COBBLESTONE);
        step(filterCore, filterWorld);
        assertEquals(1L, filterCore.mined());
        filterCore.editFilter(-1, "1");
        assertFalse(filterCore.filterAccepts(SkyTestBlocks.COBBLESTONE, 0));
        assertTrue(filterCore.filterAccepts(SkyTestBlocks.STONE, 0));
        NBTTagCompound saved = new NBTTagCompound();
        filterCore.writeNBT(saved);
        QuarryEngine loaded = new QuarryEngine(SccTier.BASIC);
        loaded.readNBT(saved);
        assertEquals(
            ItemFilter.itemEntry(SkyTestBlocks.COBBLESTONE_ITEM),
            QuarryCardItem.filterOf(loaded.getStack(0))
                .entry(0));
        assertTrue(
            QuarryCardItem.filterOf(loaded.getStack(0))
                .blacklist());
    }

    @Test
    void fillCardRefillPitFluidsSealAndHolePackingWork() {
        // Fill card fills from the just-gathered drop (dirt) without network filler.
        FakeWorld fillWorld = new FakeWorld();
        QuarryEngine fill = engine(SccTier.BASIC, fillWorld);
        singleTarget(fill);
        fill.setStack(0, card(QuarryCardItem.Kind.FILL));
        fillWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.DIRT);
        step(fill, fillWorld);
        assertEquals(1L, fill.mined());
        assertSame(SkyTestBlocks.DIRT, fillWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertTrue(bufferCount(fill) == 0L);

        // Fill card prefers network cobblestone over the gathered drop.
        FakeWorld fillNetWorld = new FakeWorld();
        QuarryEngine fillNet = engine(SccTier.BASIC, fillNetWorld);
        singleTarget(fillNet);
        fillNet.setStack(0, card(QuarryCardItem.Kind.FILL));
        fillNetWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.DIRT);
        fillNetWorld.networkSupply.put(SkyTestBlocks.COBBLESTONE_ITEM, Integer.valueOf(1));
        step(fillNet, fillNetWorld);
        assertSame(SkyTestBlocks.COBBLESTONE, fillNetWorld.get(TARGET_X, TARGET_Y, TARGET_Z));

        // Refill pit fills bottom-up with a budget of layers*columns per work step.
        FakeWorld refillWorld = new FakeWorld();
        QuarryEngine refill = engine(SccTier.BASIC, refillWorld);
        refill.setField(QuarryEngine.F_AHEAD, 1);
        refill.setField(QuarryEngine.F_SIDE, 0);
        refill.setField(QuarryEngine.F_WIDTH, 1);
        refill.setField(QuarryEngine.F_LENGTH, 1);
        refill.setField(QuarryEngine.F_DEPTH, 2);
        refill.setField(QuarryEngine.F_HEIGHT, 0);
        refillWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        refillWorld.put(TARGET_X, TARGET_Y - 1, TARGET_Z, SkyTestBlocks.STONE);
        step(refill, refillWorld);
        step(refill, refillWorld);
        assertEquals(2L, refill.mined());
        assertEquals("done", refill.status());
        assertSame(SkyTestBlocks.AIR, refillWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertSame(SkyTestBlocks.AIR, refillWorld.get(TARGET_X, TARGET_Y - 1, TARGET_Z));
        refill.toggleRefill();
        assertTrue(refill.refillPit());
        assertFalse(refill.finished());
        refillWorld.networkSupply.put(SkyTestBlocks.COBBLESTONE_ITEM, Integer.valueOf(2));
        step(refill, refillWorld);
        assertEquals(1L, refill.filled());
        assertSame(SkyTestBlocks.COBBLESTONE, refillWorld.get(TARGET_X, TARGET_Y - 1, TARGET_Z));
        assertSame(SkyTestBlocks.AIR, refillWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertEquals("filling", refill.status());
        step(refill, refillWorld);
        assertEquals(2L, refill.filled());
        assertSame(SkyTestBlocks.COBBLESTONE, refillWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertEquals("done", refill.status());

        // Hole packing round-trips and rejects corrupt data.
        short[] holes = { 10, -32768, 4, 4, 7, -32768, 12 };
        byte[] packed = QuarryEngine.packHoles(holes);
        assertTrue(packed.length > 0);
        short[] unpacked = QuarryEngine.unpackHoles(packed, holes.length);
        assertNotNull(unpacked);
        for (int i = 0; i < holes.length; i++) {
            assertEquals(holes[i], unpacked[i]);
        }
        assertNull(QuarryEngine.unpackHoles(new byte[] { 1, 2, 3 }, holes.length));
        assertNull(QuarryEngine.unpackHoles(packed, -1));
        assertEquals(-32768, unpacked[1]);

        // Fluids card removes water; replace fluids swaps a source for the fill block.
        FakeWorld waterWorld = new FakeWorld();
        QuarryEngine water = engine(SccTier.BASIC, waterWorld);
        singleTarget(water);
        water.setStack(0, card(QuarryCardItem.Kind.FLUIDS));
        waterWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.WATER);
        step(water, waterWorld);
        assertSame(SkyTestBlocks.AIR, waterWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        assertEquals(0L, water.mined());
        assertEquals(1, waterWorld.storedFluids);

        FakeWorld swapWorld = new FakeWorld();
        QuarryEngine swap = engine(SccTier.BASIC, swapWorld);
        singleTarget(swap);
        swap.toggleReplaceFluids();
        swapWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.WATER);
        step(swap, swapWorld);
        assertEquals("nofill", swap.status());
        assertSame(SkyTestBlocks.WATER, swapWorld.get(TARGET_X, TARGET_Y, TARGET_Z));
        swapWorld.networkSupply.put(SkyTestBlocks.COBBLESTONE_ITEM, Integer.valueOf(1));
        swap.toggleRunning();
        swap.toggleRunning();
        swap.restart();
        step(swap, swapWorld);
        assertEquals(1L, swap.filled());
        assertSame(SkyTestBlocks.COBBLESTONE, swapWorld.get(TARGET_X, TARGET_Y, TARGET_Z));

        // Sealing replaces a leaking fluid on the area boundary.
        FakeWorld sealWorld = new FakeWorld();
        QuarryEngine seal = engine(SccTier.BASIC, sealWorld);
        singleTarget(seal);
        seal.setStack(0, card(QuarryCardItem.Kind.FLUIDS));
        sealWorld.networkSupply.put(SkyTestBlocks.COBBLESTONE_ITEM, Integer.valueOf(1));
        sealWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        sealWorld.put(TARGET_X + 1, TARGET_Y, TARGET_Z, SkyTestBlocks.WATER);
        step(seal, sealWorld);
        assertEquals(1L, seal.mined());
        assertEquals(1L, seal.sealed());
        assertSame(SkyTestBlocks.COBBLESTONE, sealWorld.get(TARGET_X + 1, TARGET_Y, TARGET_Z));
    }

    @Test
    void orbitalModePaysHaulLootAndStopsWhenNetworkHasNoPower() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        singleTarget(core);
        core.setStack(0, card(QuarryCardItem.Kind.ORBITAL));
        core.setDimensionId(0);
        core.toggleRunning();
        world.gameTime = 12345L;
        core.tick(world);
        assertEquals("orbital", core.status());
        assertEquals(1L, core.mined());
        assertEquals(250000, core.lastCost());
        assertTrue(core.orbitalKinds() >= 1);
        assertFalse(
            core.found()
                .isEmpty());
        assertTrue(totalLoot(world.network) >= 1L);
        assertEquals(0, core.comparatorLevel());

        FakeWorld noPowerWorld = new FakeWorld();
        noPowerWorld.powerEnabled = true;
        noPowerWorld.powerStored = 0L;
        QuarryEngine noPower = engine(SccTier.BASIC, noPowerWorld);
        singleTarget(noPower);
        noPower.setStack(0, card(QuarryCardItem.Kind.ORBITAL));
        step(noPower, noPowerWorld);
        assertEquals("nopower", noPower.status());
        assertEquals(0L, noPower.mined());
        assertTrue(noPowerWorld.network.isEmpty());

        // Loot tables are deterministic for a fixed seed and have the original roll counts.
        List<ItemStack> basic = QuarryEngine.orbitalLoot(SccTier.BASIC, new Random(42L));
        assertEquals(1, basic.size());
        assertEquals(
            basic.size(),
            QuarryEngine.orbitalLoot(SccTier.BASIC, new Random(42L))
                .size());
        assertEquals(
            2,
            QuarryEngine.orbitalLoot(SccTier.YELLOW_STAR, new Random(1L))
                .size());
        assertEquals(
            3,
            QuarryEngine.orbitalLoot(SccTier.NEUTRON_STAR, new Random(1L))
                .size());
        assertEquals(
            4,
            QuarryEngine.orbitalLoot(SccTier.SINGULARITY, new Random(1L))
                .size());
        for (SccTier tier : SccTier.values()) {
            List<ItemStack> loot = QuarryEngine.orbitalLoot(tier, new Random(7L));
            assertFalse(loot.isEmpty(), tier.id());
            for (ItemStack stack : loot) {
                assertNotNull(stack);
                assertTrue(stack.stackSize >= 1);
            }
        }
    }

    @Test
    void orbitalFortuneScalesLootWithoutChangingTheRolledItems() {
        long baseTotal = 0L;
        long fortuneTotal = 0L;
        for (int seed = 0; seed < 32; seed++) {
            List<ItemStack> base = QuarryEngine.orbitalLoot(SccTier.SINGULARITY, new Random(seed));
            List<ItemStack> boosted = QuarryEngine.orbitalLoot(SccTier.SINGULARITY, new Random(seed), 5);
            assertEquals(base.size(), boosted.size());
            for (int i = 0; i < base.size(); i++) {
                assertEquals(
                    base.get(i)
                        .getItem(),
                    boosted.get(i)
                        .getItem());
                assertEquals(
                    base.get(i)
                        .getItemDamage(),
                    boosted.get(i)
                        .getItemDamage());
                assertTrue(boosted.get(i).stackSize >= base.get(i).stackSize, "Fortune must never lower a drop");
                baseTotal += base.get(i).stackSize;
                fortuneTotal += boosted.get(i).stackSize;
            }
        }
        assertTrue(fortuneTotal > baseTotal, "Fortune V must increase orbital haul totals");
    }

    private static long totalLoot(List<ItemStack> stacks) {
        long count = 0;
        for (ItemStack stack : stacks) {
            if (stack != null) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    @Test
    void nbtRoundTripDropOnceFlightsEstimateAndComparator() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        singleTarget(core);
        core.setStack(0, card(QuarryCardItem.Kind.ORES));
        core.setStack(QuarryEngine.FILL_SLOT, new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1));
        world.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.DIAMOND_ORE);
        step(core, world);
        assertEquals(1L, core.mined());
        core.setStack(QuarryEngine.CARD_SLOTS, new ItemStack(SkyTestBlocks.IRON_INGOT_ITEM, 5));
        core.toggleRefill();
        core.toggleReplaceFluids();
        String savedStatus = core.status();
        core.receiveEnergy(1234);
        NBTTagCompound saved = new NBTTagCompound();
        core.writeNBT(saved);

        QuarryEngine loaded = new QuarryEngine(SccTier.BASIC);
        loaded.readNBT(saved);
        loaded.setPosition(CX, CY, CZ);
        assertEquals(1L, loaded.mined());
        assertEquals(1L, loaded.cursor());
        assertEquals(1234, loaded.energy());
        assertEquals("Tester", loaded.ownerName());
        assertEquals(core.owner(), loaded.owner());
        assertEquals(savedStatus, loaded.status());
        assertTrue(loaded.refillPit());
        assertTrue(loaded.replaceFluids());
        assertSame(SkyTestBlocks.COBBLESTONE_ITEM, loaded.fillItem());
        assertTrue(loaded.has(QuarryCardItem.Kind.ORES));
        assertNotNull(loaded.getStack(QuarryEngine.CARD_SLOTS));
        assertEquals(5, loaded.getStack(QuarryEngine.CARD_SLOTS).stackSize);

        // Drain returns cards, buffer, fill, survey and overflow exactly once.
        loaded.setStack(QuarryEngine.SURVEY_SLOT, new ItemStack(new QuarrySurveyItem(), 1));
        loaded.overflow()
            .add(new ItemStack(SkyTestBlocks.DIAMOND_ITEM, 2));
        List<ItemStack> drops = loaded.drain();
        long total = 0;
        boolean sawSurvey = false;
        boolean sawOverflowDiamond = false;
        boolean sawIron = false;
        boolean sawFilterCard = false;
        for (ItemStack stack : drops) {
            total += stack.stackSize;
            if (stack.getItem() instanceof QuarrySurveyItem) {
                sawSurvey = true;
            }
            if (stack.getItem() == SkyTestBlocks.DIAMOND_ITEM && stack.stackSize == 2) {
                sawOverflowDiamond = true;
            }
            if (stack.getItem() == SkyTestBlocks.IRON_INGOT_ITEM && stack.stackSize == 5) {
                sawIron = true;
            }
            if (stack.getItem() instanceof QuarryCardItem) {
                sawFilterCard = true;
            }
        }
        assertTrue(sawSurvey);
        assertTrue(sawOverflowDiamond);
        assertTrue(sawIron);
        assertTrue(sawFilterCard);
        assertTrue(total >= 8);
        assertTrue(
            loaded.drain()
                .isEmpty());
        assertTrue(
            loaded.overflow()
                .isEmpty());

        // Sync NBT carries the FX arrays and the client turns them into timed flights.
        FakeWorld fxWorld = new FakeWorld();
        QuarryEngine fxCore = engine(SccTier.BASIC, fxWorld);
        singleTarget(fxCore);
        fxWorld.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.STONE);
        step(fxCore, fxWorld);
        NBTTagCompound sync = new NBTTagCompound();
        fxCore.writeSyncNBT(sync);
        QuarryEngine client = new QuarryEngine(SccTier.BASIC);
        client.readSyncNBT(sync, 500L);
        assertEquals(
            1,
            client.flights()
                .size());
        assertEquals(
            TARGET_X,
            client.flights()
                .get(0)
                .x());
        assertEquals(
            TARGET_Y,
            client.flights()
                .get(0)
                .y());
        assertEquals(
            TARGET_Z,
            client.flights()
                .get(0)
                .z());
        assertEquals(
            Block.getIdFromBlock(SkyTestBlocks.STONE),
            client.flights()
                .get(0)
                .blockId());
        assertEquals(
            500L,
            client.flights()
                .get(0)
                .start());
        NBTTagCompound empty = new NBTTagCompound();
        fxCore.clearFx();
        fxCore.writeSyncNBT(empty);
        client.readSyncNBT(empty, 510L);
        assertEquals(
            1,
            client.flights()
                .size());
    }

    @Test
    void estimateScansLoadedChunksOnlyAndComparatorFollowsProgress() {
        FakeWorld world = new FakeWorld();
        QuarryEngine core = engine(SccTier.BASIC, world);
        singleTarget(core);
        world.put(TARGET_X, TARGET_Y, TARGET_Z, SkyTestBlocks.DIAMOND_ORE);
        core.requestEstimate();
        world.gameTime++;
        core.tick(world);
        assertTrue(core.estimateDone());
        assertEquals(
            Integer.valueOf(1),
            core.estimate()
                .get("minecraft:diamond_ore"));
        assertEquals(0, core.unknown());

        FakeWorld unloaded = new FakeWorld();
        QuarryEngine unloadedCore = engine(SccTier.BASIC, unloaded);
        unloadedCore.setField(QuarryEngine.F_WIDTH, 1);
        unloadedCore.setField(QuarryEngine.F_LENGTH, 1);
        unloadedCore.setField(QuarryEngine.F_DEPTH, 1);
        unloadedCore.setField(QuarryEngine.F_AHEAD, 16);
        unloadedCore.setField(QuarryEngine.F_SIDE, 0);
        unloadedCore.setField(QuarryEngine.F_HEIGHT, 0);
        unloaded.unloadedChunks.add(FakeWorld.chunkKey(CX, CZ - 16));
        unloadedCore.requestEstimate();
        unloadedCore.tick(unloaded);
        assertTrue(unloadedCore.estimateDone());
        assertEquals(1, unloadedCore.unknown());
        assertTrue(
            unloadedCore.estimate()
                .isEmpty());

        FakeWorld cmpWorld = new FakeWorld();
        QuarryEngine cmp = engine(SccTier.BASIC, cmpWorld);
        cmp.setField(QuarryEngine.F_AHEAD, 1);
        cmp.setField(QuarryEngine.F_SIDE, 0);
        cmp.setField(QuarryEngine.F_WIDTH, 2);
        cmp.setField(QuarryEngine.F_LENGTH, 2);
        cmp.setField(QuarryEngine.F_DEPTH, 1);
        cmp.setField(QuarryEngine.F_HEIGHT, 0);
        QuarryEngine.Area area = cmp.area();
        for (long i = 0; i < area.total(); i++) {
            int[] pos = area.at(i);
            cmpWorld.put(pos[0], pos[1], pos[2], SkyTestBlocks.STONE);
        }
        assertEquals(0, cmp.comparatorLevel());
        step(cmp, cmpWorld);
        assertEquals(4, cmp.comparatorLevel());
        while (cmp.cursor() < area.total()) {
            step(cmp, cmpWorld);
        }
        assertEquals(15, cmp.comparatorLevel());
    }
}
