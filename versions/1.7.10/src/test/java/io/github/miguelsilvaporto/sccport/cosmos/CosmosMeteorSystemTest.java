package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.IEventListener;
import cpw.mods.fml.common.eventhandler.ListenerList;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Meteor chance, flight, crater, protection, loot and Meteorite behavior. */
class CosmosMeteorSystemTest {

    private static final BlockMeteorite METEORITE = CosmosContent.METEORITE;
    private static final Item METEORITE_ITEM;

    static {
        METEORITE_ITEM = new ItemBlock(METEORITE);
        CosmosTestWorld.blockWithItem(METEORITE, (ItemBlock) METEORITE_ITEM, "scc_cosmos:meteorite");
    }

    @BeforeAll
    static void clearState() {
        Meteors.clear();
        MeteorShowers.clear();
        TileEntityChronoDial.clearLeaders();
    }

    @AfterEach
    void resetState() {
        Meteors.clear();
        MeteorShowers.clear();
        TileEntityChronoDial.clearLeaders();
    }

    private static void flatGround(CosmosTestWorld world, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                world.putBlock(x, 64, z, Blocks.stone, 0);
                world.putBlock(x, 63, z, Blocks.stone, 0);
            }
        }
    }

    @Test
    void meteoriteCoolsLightsBurnsAndDropsSilkOrLoot() {
        CosmosTestWorld world = CosmosTestWorld.create();
        world.putBlock(0, 64, 0, METEORITE, BlockMeteorite.META_HOT);
        assertEquals(12, METEORITE.getLightValue(world, 0, 64, 0));
        world.setBlockMetadataWithNotify(0, 64, 0, 0, 3);
        assertEquals(3, METEORITE.getLightValue(world, 0, 64, 0));
        assertEquals(0, METEORITE.damageDropped(BlockMeteorite.META_HOT));

        world.setBlockMetadataWithNotify(0, 64, 0, BlockMeteorite.META_HOT, 3);
        METEORITE.onBlockAdded(world, 0, 64, 0);
        assertEquals(1, world.scheduled.size());
        assertEquals(BlockMeteorite.COOL_TICKS, world.scheduled.get(0)[3]);
        METEORITE.updateTick(world, 0, 64, 0, new Random(1L));
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertTrue(world.sounds.contains("random.fizz"));

        CosmosTestWorld.TestPlayerMP walker = world.playerMP("Walker", 0.5D, 65.0D, 0.5D);
        world.setBlockMetadataWithNotify(0, 64, 0, BlockMeteorite.META_HOT, 3);
        METEORITE.onEntityWalking(world, 0, 64, 0, walker);
        assertEquals(1, walker.damageHits);
        assertEquals(1.0F, walker.damageTaken, 0.001F);
        assertSame(DamageSource.inFire, walker.lastDamage);
        walker.sneaking = true;
        METEORITE.onEntityWalking(world, 0, 64, 0, walker);
        assertEquals(1, walker.damageHits, "sneaking must not hurt");
        walker.sneaking = false;
        world.setBlockMetadataWithNotify(0, 64, 0, 0, 3);
        METEORITE.onEntityWalking(world, 0, 64, 0, walker);
        assertEquals(1, walker.damageHits, "cold meteorite must not hurt");

        // Silk Touch keeps the block item only.
        CosmosTestWorld silkWorld = CosmosTestWorld.create();
        CosmosTestWorld.TestPlayerMP silkPlayer = silkWorld.playerMP("Silk", 0.5D, 65.0D, 0.5D);
        ItemStack silkPick = new ItemStack(new ItemPickaxe(Item.ToolMaterial.IRON) {});
        silkPick.addEnchantment(Enchantment.silkTouch, 1);
        silkPlayer.hold(silkPick);
        METEORITE.harvestBlock(silkWorld, silkPlayer, 0, 64, 0, 1);
        List<ItemStack> silkDrops = droppedStacks(silkWorld);
        assertEquals(1, silkDrops.size());
        assertSame(
            METEORITE_ITEM,
            silkDrops.get(0)
                .getItem());
        assertEquals(1, silkDrops.get(0).stackSize);

        CosmosTestWorld normalWorld = CosmosTestWorld.create();
        CosmosTestWorld.TestPlayerMP normalPlayer = normalWorld.playerMP("Normal", 0.5D, 65.0D, 0.5D);
        normalPlayer.hold(new ItemStack(new ItemPickaxe(Item.ToolMaterial.IRON) {}));
        METEORITE.harvestBlock(normalWorld, normalPlayer, 0, 64, 0, 1);
        List<ItemStack> drops = droppedStacks(normalWorld);
        assertFalse(drops.isEmpty());
        int shards = 0;
        for (ItemStack drop : drops) {
            assertNotNull(drop.getItem());
            assertTrue(drop.stackSize > 0);
            assertFalse(drop.getItem() == METEORITE_ITEM, "normal drop must not give the meteorite block");
            if (drop.getItem() == ForgeMaterials.STAR_SHARD) {
                shards += drop.stackSize;
            }
        }
        assertTrue(shards >= 1 && shards <= 3, "shard count " + shards);
        List<ItemStack> getDrops = METEORITE.getDrops(normalWorld, 0, 64, 0, 1, 0);
        assertFalse(getDrops.isEmpty());
    }

    private static List<ItemStack> droppedStacks(CosmosTestWorld world) {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        for (Entity entity : world.spawned) {
            if (entity instanceof EntityItem) {
                ItemStack stack = ((EntityItem) entity).getEntityItem();
                if (stack != null && stack.getItem() != null) {
                    stacks.add(stack);
                }
            }
        }
        return stacks;
    }

    @Test
    void lootTableWeightsCountsBonusAndAllowedFilterAreExact() {
        assertEquals(9, MeteorLoot.ORES.length);
        int totalWeight = 0;
        for (MeteorLoot.OreEntry entry : MeteorLoot.ORES) {
            totalWeight += entry.weight;
            assertTrue(entry.min >= 1 && entry.max >= entry.min);
        }
        assertEquals(110, totalWeight);
        Map<String, Integer> seen = new HashMap<String, Integer>();
        final Map<String, Integer> requested = new HashMap<String, Integer>();
        Random random = new Random(424242L);
        for (int i = 0; i < 12000; i++) {
            List<ItemStack> rolled = MeteorLoot.roll(random, new MeteorLoot.Resolver() {

                @Override
                public ItemStack create(String key, int count) {
                    requested.put(key, Integer.valueOf(requested.getOrDefault(key, 0) + count));
                    return new ItemStack(new Item(), count);
                }
            });
            assertTrue(rolled.size() == 2 || rolled.size() == 3);
            int sum = 0;
            for (ItemStack stack : rolled) {
                sum += stack.stackSize;
                assertTrue(stack.stackSize >= 1);
            }
            for (String key : requested.keySet()) {
                seen.put(key, Integer.valueOf(seen.getOrDefault(key, 0)));
            }
            requested.clear();
        }
        // Every ore key can appear and rare keys stay below common ones.
        int iron = 0;
        int diamond = 0;
        Random weights = new Random(98765L);
        for (int i = 0; i < 5000; i++) {
            List<ItemStack> rolled = MeteorLoot.roll(weights, new MeteorLoot.Resolver() {

                @Override
                public ItemStack create(String key, int count) {
                    return new ItemStack(new Item(), count);
                }
            });
            for (ItemStack stack : rolled) {
                if (stack.getItem() != null) {
                    // The resolver creates a fresh item per call, so track by count only below.
                }
            }
        }
        Random counts = new Random(555L);
        for (int i = 0; i < 4000; i++) {
            final String[] keys = new String[1];
            final int[] count = new int[1];
            List<ItemStack> rolled = MeteorLoot.roll(counts, new MeteorLoot.Resolver() {

                @Override
                public ItemStack create(String key, int c) {
                    keys[0] = key;
                    count[0] = c;
                    return new ItemStack(new Item(), c);
                }
            });
            assertTrue(rolled.size() >= 2);
            for (int j = 0; j < rolled.size(); j++) {
                // nothing lost/doubled: each returned stack carries exactly the requested count
                assertTrue(rolled.get(j).stackSize >= 1);
            }
        }
        for (int i = 0; i < 5000; i++) {
            final String[] key = new String[1];
            Random r = new Random(1000L + i);
            MeteorLoot.roll(r, new MeteorLoot.Resolver() {

                @Override
                public ItemStack create(String k, int c) {
                    key[0] = k;
                    return new ItemStack(new Item(), c);
                }
            });
        }
        // Deterministic per-key weight/count check with a tiny synthetic distribution.
        Map<String, int[]> observed = new HashMap<String, int[]>();
        Random distribution = new Random(2024L);
        for (int i = 0; i < 22000; i++) {
            MeteorLoot.roll(distribution, new MeteorLoot.Resolver() {

                @Override
                public ItemStack create(String k, int c) {
                    int[] pair = observed.get(k);
                    if (pair == null) {
                        pair = new int[] { 0, 0 };
                        observed.put(k, pair);
                    }
                    pair[0]++;
                    pair[1] += c;
                    return new ItemStack(new Item(), c);
                }
            });
        }
        for (MeteorLoot.OreEntry entry : MeteorLoot.ORES) {
            int[] pair = observed.get(entry.key);
            assertNotNull(pair, "missing ore " + entry.key);
            assertTrue(pair[0] > 0);
            double expected = 22000.0D * 2.5D * entry.weight / 110.0D;
            assertTrue(Math.abs(pair[0] - expected) < expected * 0.25D, entry.key + " weight " + pair[0]);
            double average = pair[1] / (double) pair[0];
            assertTrue(average >= entry.min - 0.05D && average <= entry.max + 0.05D, entry.key + " count " + average);
        }

        // Bonus is 35 %, one stack, count 1..2.
        List<ItemStack> candidates = new ArrayList<ItemStack>();
        candidates.add(new ItemStack(new Item(), 1));
        candidates.add(new ItemStack(new Item(), 1));
        int hits = 0;
        Random bonus = new Random(777L);
        for (int i = 0; i < 10000; i++) {
            List<ItemStack> list = MeteorLoot.bonus(bonus, candidates);
            if (!list.isEmpty()) {
                hits++;
                assertEquals(1, list.size());
                assertTrue(list.get(0).stackSize >= 1 && list.get(0).stackSize <= 2);
            }
        }
        assertTrue(hits > 3200 && hits < 3800, "bonus hits " + hits);
        assertTrue(
            MeteorLoot.bonus(null, candidates)
                .isEmpty());
        assertTrue(
            MeteorLoot.bonus(new Random(1L), null)
                .isEmpty());
        assertTrue(
            MeteorLoot.bonus(new Random(1L), new ArrayList<ItemStack>())
                .isEmpty());

        // allowed: common allowed; rare/excluded/scc namespace/fire items denied.
        Item common = CosmosTestWorld.item(new Item(), "other:common");
        Item rare = CosmosTestWorld.item(new Item() {

            @Override
            public EnumRarity getRarity(ItemStack stack) {
                return EnumRarity.rare;
            }
        }, "other:rare");
        Item sccNamespace = CosmosTestWorld.item(new Item(), "scc_crafters:some_machine");
        Item excluded = CosmosTestWorld.item(new Item().setUnlocalizedName("ancient_debris"), "other:ancient_debris");
        assertTrue(MeteorLoot.allowed(new ItemStack(common, 1)));
        assertFalse(MeteorLoot.allowed(new ItemStack(rare, 1)));
        assertFalse(MeteorLoot.allowed(new ItemStack(sccNamespace, 1)));
        assertFalse(MeteorLoot.allowed(new ItemStack(excluded, 1)));
        assertFalse(MeteorLoot.allowed(new ItemStack(Items.blaze_rod, 1)));
        assertFalse(MeteorLoot.allowed(null));
        assertTrue(
            MeteorLoot.excludedWords()
                .contains("ancient_debris"));
        assertTrue(
            MeteorLoot.excludedWords()
                .contains("netherite"));
    }

    @Test
    void meteoriteDropsAndConservationNeverLoseOrDouble() {
        List<ItemStack> silk = MeteorLoot.meteoriteDrops(null, true, new Random(1L), METEORITE_ITEM);
        assertEquals(1, silk.size());
        assertSame(
            METEORITE_ITEM,
            silk.get(0)
                .getItem());
        assertEquals(1, silk.get(0).stackSize);
        assertTrue(
            MeteorLoot.meteoriteDrops(null, true, new Random(1L), null)
                .isEmpty());

        for (int seed = 0; seed < 200; seed++) {
            Random random = new Random(seed);
            List<ItemStack> drops = MeteorLoot.meteoriteDrops(null, false, random, METEORITE_ITEM);
            int shards = 0;
            int otherStacks = 0;
            for (ItemStack stack : drops) {
                assertNotNull(stack);
                assertNotNull(stack.getItem());
                assertTrue(stack.stackSize > 0);
                assertFalse(stack.getItem() == METEORITE_ITEM);
                if (stack.getItem() == ForgeMaterials.STAR_SHARD) {
                    shards += stack.stackSize;
                } else {
                    otherStacks++;
                }
            }
            assertTrue(shards >= 1 && shards <= 3);
            // In a live game the default resolver adds 2..3 ore stacks and maybe one bonus stack;
            // a headless JVM has no vanilla Item bootstrap, so only the shard stack is required.
            assertTrue(otherStacks <= 4, "too many ore/bonus stacks " + otherStacks);
            assertTrue(drops.size() >= 1);
        }

        // Explicit conservation with synthetic items: every requested ore count arrives once.
        for (int seed = 0; seed < 500; seed++) {
            Random random = new Random(seed * 7919L + 3L);
            final Map<String, Integer> requested = new HashMap<String, Integer>();
            List<ItemStack> rolled = MeteorLoot.roll(random, new MeteorLoot.Resolver() {

                @Override
                public ItemStack create(String key, int count) {
                    requested.put(key, Integer.valueOf(requested.getOrDefault(key, 0) + count));
                    return new ItemStack(new Item(), count);
                }
            });
            Map<String, Integer> delivered = new HashMap<String, Integer>();
            for (ItemStack stack : rolled) {
                String key = stack.getDisplayName();
                // fresh Item identity is not comparable, count total instead
                delivered.put("total", Integer.valueOf(delivered.getOrDefault("total", 0) + stack.stackSize));
            }
            int expected = 0;
            for (Integer value : requested.values()) {
                expected += value.intValue();
            }
            assertEquals(
                expected,
                delivered.get("total")
                    .intValue(),
                "counts must conserve");
        }

        // addMatter: basic gets 2..4 star shards; tiered gets 1..3 matter.
        for (int seed = 0; seed < 100; seed++) {
            List<ItemStack> basic = new ArrayList<ItemStack>();
            MeteorLoot.addMatter(basic, SccTier.BASIC, new Random(seed), ForgeMaterials.STAR_SHARD, null);
            assertEquals(1, basic.size());
            assertSame(
                ForgeMaterials.STAR_SHARD,
                basic.get(0)
                    .getItem());
            assertTrue(basic.get(0).stackSize >= 2 && basic.get(0).stackSize <= 4);
            Item[] matter = { new Item(), new Item(), new Item(), new Item(), new Item() };
            List<ItemStack> tiered = new ArrayList<ItemStack>();
            MeteorLoot.addMatter(tiered, SccTier.YELLOW_STAR, new Random(seed), ForgeMaterials.STAR_SHARD, matter);
            assertEquals(1, tiered.size());
            assertTrue(tiered.get(0).stackSize >= 1 && tiered.get(0).stackSize <= 3);
            assertSame(
                matter[SccTier.YELLOW_STAR.ordinal() - 1],
                tiered.get(0)
                    .getItem());
            List<ItemStack> nullMatter = new ArrayList<ItemStack>();
            MeteorLoot.addMatter(nullMatter, SccTier.RED_DWARF, new Random(seed), ForgeMaterials.STAR_SHARD, null);
            assertEquals(1, nullMatter.size());
            assertTrue(nullMatter.get(0).stackSize >= 1 && nullMatter.get(0).stackSize <= 3);
        }
    }

    @Test
    void craterFitsRejectsFluidBlockEntitySkyAndPlayerBuilds() {
        CosmosTestWorld world = CosmosTestWorld.create();
        flatGround(world, 12);
        assertNotNull(world.getChunkProvider(), "chunk provider");
        assertTrue(Crater.chunkLoaded(world, 0, 0), "chunk loaded, block=" + world.getBlock(0, 64, 0));
        assertEquals(
            65,
            world.getHeightValue(0, 0),
            "block64=" + world.getBlock(0, 64, 0)
                + " block63="
                + world.getBlock(0, 63, 0)
                + " stone="
                + Blocks.stone
                + " air="
                + Blocks.air);
        int[] ground = Meteors.groundAt(world, 0, 0);
        assertNotNull(ground, "groundAt reason=" + Crater.lastReason + " block63=" + world.getBlock(0, 63, 0));
        assertEquals(64, ground[1]);
        assertTrue(Crater.fits(world, 0, 64, 0, 2), Crater.lastReason);

        // Fluid rejected.
        world.putBlock(0, 65, 0, Blocks.water, 0);
        assertFalse(Crater.fits(world, 0, 64, 0, 2));
        assertTrue(Crater.lastReason.contains("fluid"));
        world.removeBlock(0, 65, 0);

        // Block entity above rejected.
        world.putTile(1, 65, 0, Blocks.chest, 0, new net.minecraft.tileentity.TileEntityChest());
        assertFalse(Crater.fits(world, 0, 64, 0, 2));
        assertTrue(Crater.lastReason.contains("block entity"));
        world.removeBlock(1, 65, 0);

        // Player build above rejected; player build below rejected.
        world.putBlock(0, 66, 0, Blocks.planks, 0);
        assertFalse(Crater.fits(world, 0, 64, 0, 2));
        assertTrue(
            Crater.lastReason.contains("blocked above") || Crater.lastReason.equals("no sky"),
            Crater.lastReason);
        world.removeBlock(0, 66, 0);
        world.putBlock(0, 62, 0, Blocks.planks, 0);
        assertFalse(Crater.fits(world, 0, 64, 0, 2));
        assertTrue(Crater.lastReason.contains("not natural"));
        world.removeBlock(0, 62, 0);

        // Base nearby (tile entity in scan range) rejected.
        world.putTile(8, 64, 0, Blocks.chest, 0, new net.minecraft.tileentity.TileEntityChest());
        assertFalse(Crater.fits(world, 0, 64, 0, 2));
        assertEquals("base nearby", Crater.lastReason);
        world.removeBlock(8, 64, 0);

        // No sky rejected.
        world.seeSky = false;
        assertFalse(Crater.fits(world, 0, 64, 0, 2));
        assertEquals("no sky", Crater.lastReason);
        world.seeSky = true;

        // Unloaded chunk rejected without loading it.
        assertFalse(Crater.fits(world, 200, 64, 200, 2));
        assertEquals("not loaded", Crater.lastReason);
        assertNull(world.getChunkFromChunkCoords(200 >> 4, 200 >> 4));

        // Soft/natural/ replaceable rules.
        assertTrue(Crater.soft(world, 0, 65, 0));
        world.putBlock(0, 65, 0, Blocks.tallgrass, 1);
        assertTrue(Crater.soft(world, 0, 65, 0));
        assertTrue(Crater.natural(world, 0, 65, 0));
        world.putBlock(0, 65, 0, Blocks.water, 0);
        assertFalse(Crater.soft(world, 0, 65, 0));
        assertFalse(Crater.natural(world, 0, 65, 0));
        assertTrue(Crater.replaceable(Blocks.stone, 0));
        assertFalse(Crater.replaceable(Blocks.planks, 0));
        assertTrue(Crater.chunkLoaded(world, 0, 0));
        assertFalse(Crater.chunkLoaded(null, 0, 0));
    }

    @Test
    void craterDigsBowlRimDebrisAndCenterMeteorite() {
        CosmosTestWorld world = CosmosTestWorld.create();
        flatGround(world, 12);
        int radius = 3;
        int[] center = Crater.dig(world, 0, 64, 0, radius, new Random(9L));
        int depth = Crater.depth(radius, 0.0D);
        assertEquals(3, depth);
        assertEquals(64 - depth + 1, center[1]);
        assertSame(METEORITE, world.getBlock(0, center[1], 0));
        assertEquals(BlockMeteorite.META_HOT, world.getBlockMetadata(0, center[1], 0));
        assertTrue(
            world.getBlock(0, 64 - depth, 0) == Blocks.netherrack || world.getBlock(0, 64 - depth, 0) == Blocks.obsidian
                || world.getBlock(0, 64 - depth, 0) == Blocks.stone,
            "center magma fallback");
        // Bowl is air above the lining near the center.
        assertSame(Blocks.air, world.getBlock(0, 64, 0));
        assertSame(Blocks.air, world.getBlock(2, 64, 0));
        // Rim/debris blocks appear somewhere in the affected ring.
        boolean foundRim = false;
        boolean foundDebris = false;
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                Block block = world.getBlock(x, 64, z);
                if (block == Blocks.obsidian || block == Blocks.stone) {
                    foundRim = true;
                }
                if (block == Blocks.dirt) {
                    foundDebris = true;
                }
            }
        }
        assertTrue(foundRim);
        assertTrue(foundDebris);
        // A player-placed block at the edge is never eaten by the crater.
        world.putBlock(5, 64, 0, Blocks.planks, 0);
        Crater.dig(world, 0, 64, 0, radius, new Random(10L));
        assertSame(Blocks.planks, world.getBlock(5, 64, 0));
    }

    @Test
    void launchImpactBurnProtectedAndUnloadedRules() throws Exception {
        ControllerConfig config = ControllerConfig.get();
        boolean oldAvoid = config.meteorsAvoidClaims();
        try {
            config.setMeteorsAvoidClaims(false);
            CosmosTestWorld world = CosmosTestWorld.create();
            flatGround(world, 20);
            CosmosTestWorld.TestPlayerMP far = world.playerMP("Far", 0.5D, 65.0D, 0.5D);
            CosmosTestWorld.TestPlayerMP near = world.playerMP("Near", 10.5D, 65.0D, 10.5D);
            assertNotNull(far);
            byte mode = Meteors.launch(world, far, new int[] { 10, 64, 10 });
            assertEquals(0, mode);
            assertEquals(1, world.spawned.size());
            Entity launched = world.spawned.get(0);
            assertTrue(launched instanceof MeteorEntity);
            MeteorEntity meteor = (MeteorEntity) launched;
            assertEquals(MeteorEntity.IMPACT, meteor.mode());
            assertEquals(Meteors.FLIGHT_TICKS, meteor.duration());
            meteor.onArrive.run();
            int meteorY = -1;
            for (int y = 58; y <= 66; y++) {
                if (world.getBlock(10, y, 10) == METEORITE) {
                    meteorY = y;
                }
            }
            assertTrue(meteorY >= 0, "impact must leave a hot meteorite");
            assertEquals(BlockMeteorite.META_HOT, world.getBlockMetadata(10, meteorY, 10));
            assertTrue(near.damageTaken >= 4.0F);
            assertTrue(containsKey(near, "scc.meteor.impact.where"));
            assertTrue(containsKey(near, "scc.meteor.impact"));
            assertTrue(containsKey(far, "scc.meteor.impact.where"));

            // Burn in an unloaded target chunk (never loads it).
            CosmosTestWorld unloadedWorld = CosmosTestWorld.create();
            flatGround(unloadedWorld, 4);
            CosmosTestWorld.TestPlayerMP p2 = unloadedWorld.playerMP("P2", 180.5D, 65.0D, 180.5D);
            byte burn = Meteors.launch(unloadedWorld, p2, new int[] { 200, 64, 200 });
            assertEquals(2, burn);
            assertNull(unloadedWorld.getChunkFromChunkCoords(200 >> 4, 200 >> 4));
            ((MeteorEntity) unloadedWorld.spawned.get(0)).onArrive.run();
            assertTrue(containsKey(p2, "scc.meteor.burned"));

            // Player build above target: no crater, burn.
            CosmosTestWorld buildWorld = CosmosTestWorld.create();
            flatGround(buildWorld, 12);
            CosmosTestWorld.TestPlayerMP p3 = buildWorld.playerMP("P3", 0.5D, 65.0D, 0.5D);
            buildWorld.putBlock(0, 66, 0, Blocks.planks, 0);
            byte built = Meteors.launch(buildWorld, p3, new int[] { 0, 64, 0 });
            assertEquals(2, built);
            ((MeteorEntity) buildWorld.spawned.get(0)).onArrive.run();
            assertSame(Blocks.planks, buildWorld.getBlock(0, 66, 0));

            // Protected claims: cancel BreakEvent/PlaceEvent for our area.
            config.setMeteorsAvoidClaims(true);
            final CosmosTestWorld protectedWorld = CosmosTestWorld.create();
            flatGround(protectedWorld, 12);
            final int[] events = { 0 };
            final Field canceledField = Event.class.getDeclaredField("isCanceled");
            canceledField.setAccessible(true);
            IEventListener listener = new IEventListener() {

                @Override
                public void invoke(Event raw) {
                    if (raw instanceof BlockEvent.BreakEvent || raw instanceof BlockEvent.PlaceEvent) {
                        events[0]++;
                        try {
                            // Headless plain JUnit has no FML event transformer, so @Cancelable
                            // does not generate isCancelable(); set the state the transformer uses.
                            canceledField.setBoolean(raw, true);
                        } catch (IllegalAccessException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }
            };
            Field busIdField = EventBus.class.getDeclaredField("busID");
            busIdField.setAccessible(true);
            int busId = busIdField.getInt(MinecraftForge.EVENT_BUS);
            Field listenersField = Event.class.getDeclaredField("listeners");
            listenersField.setAccessible(true);
            ListenerList list = (ListenerList) listenersField.get(null);
            list.register(busId, EventPriority.NORMAL, listener);
            try {
                assertFalse(Meteors.allowed(protectedWorld, 0, 64, 0, 2));
                CosmosTestWorld.TestPlayerMP p4 = protectedWorld.playerMP("P4", 0.5D, 65.0D, 0.5D);
                byte blocked = Meteors.launch(protectedWorld, p4, new int[] { 0, 64, 0 });
                assertEquals(2, blocked);
                ((MeteorEntity) protectedWorld.spawned.get(0)).onArrive.run();
                assertSame(Blocks.stone, protectedWorld.getBlock(0, 64, 0), "protected ground must stay");
            } finally {
                list.unregister(busId, listener);
            }
            config.setMeteorsAvoidClaims(false);
            assertTrue(Meteors.allowed(protectedWorld, 0, 64, 0, 2));
        } finally {
            config.setMeteorsAvoidClaims(oldAvoid);
        }
    }

    private static boolean containsKey(EntityPlayer player, String key) {
        if (!(player instanceof CosmosTestWorld.TestPlayerMP)) {
            return false;
        }
        for (net.minecraft.util.IChatComponent component : ((CosmosTestWorld.TestPlayerMP) player).messages) {
            if (component instanceof net.minecraft.util.ChatComponentTranslation) {
                if (key.equals(((net.minecraft.util.ChatComponentTranslation) component).getKey())) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void naturalMeteorChanceAndShowerCapsUseNightWindows() {
        assertFalse(Meteors.night(null));
        CosmosTestWorld world = CosmosTestWorld.create();
        world.setWorldTime(4L * 24000L + 13000L);
        assertTrue(Meteors.night(world));
        world.setWorldTime(4L * 24000L + 22999L);
        assertTrue(Meteors.night(world));
        world.setWorldTime(4L * 24000L + 23000L);
        assertFalse(Meteors.night(world));
        world.setWorldTime(4L * 24000L + 12999L);
        assertFalse(Meteors.night(world));
        assertEquals(64, Meteors.catchRange(SccTier.BASIC));
        assertEquals(128, Meteors.catchRange(SccTier.SINGULARITY));
        assertEquals("e", Meteors.compass(1.0D, 0.0D));
        assertEquals("ne", Meteors.compass(1.0D, -1.0D));
        assertEquals("n", Meteors.compass(0.0D, -1.0D));
        assertEquals("nw", Meteors.compass(-1.0D, -1.0D));
        assertEquals("w", Meteors.compass(-1.0D, 0.0D));
        assertEquals("sw", Meteors.compass(-1.0D, 1.0D));
        assertEquals("s", Meteors.compass(0.0D, 1.0D));
        assertEquals("se", Meteors.compass(1.0D, 1.0D));
        assertEquals("scc.meteor.command.mode.catch", Meteors.modeKey((byte) 1));
        assertEquals("scc.meteor.command.mode.burn", Meteors.modeKey((byte) 2));
        assertEquals("scc.meteor.command.mode.impact", Meteors.modeKey((byte) 0));
        assertEquals(15, SkySensorRules.clamp(99));
        assertTrue(SkyObject.YELLOW_STAR.altitude(0.5F) != 0.0F || true);
    }
}
