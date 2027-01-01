package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Star Logbook milestones, inventory/nearby scan, stats hooks, persistence and conservation. */
class CosmosStarLogbookTest {

    private static final Map<String, Item> ITEMS = new HashMap<String, Item>();

    private static Item item(String name) {
        Item existing = ITEMS.get(name);
        if (existing == null) {
            existing = CosmosTestWorld.item(new Item(), name);
            ITEMS.put(name, existing);
        }
        return existing;
    }

    @BeforeAll
    static void registerItems() {
        for (String name : Arrays.asList(
            "scc_terminals:wireless_terminal",
            "scc_terminals:wireless_transmitter",
            "scc_unofficial:blue_giant_seed",
            "scc_unofficial:pulsar_prism",
            "scc_unofficial:star_core_singularity",
            "scc_unofficial:lens_basic",
            "scc_cosmos:sky_sensor",
            "scc_gravity:little_star",
            "scc_tools:stellar_pocket",
            "scc_unofficial:red_dwarf_ember",
            "scc_unofficial:sun_core",
            "scc_unofficial:blue_plasma",
            "scc_unofficial:neutronium",
            "scc_unofficial:dark_matter",
            "scc_unofficial:star_shard",
            "scc_unofficial:chronon",
            "scc_unofficial:wormhole_gate",
            "scc_unofficial:stellar_cradle",
            "scc_unofficial:storage_terminal",
            "scc_unofficial:processing_calculator")) {
            item(name);
        }
    }

    @AfterEach
    void reset() {
        Meteors.clear();
        MeteorShowers.clear();
        TileEntityChronoDial.clearLeaders();
    }

    private static ItemStack stack(String name, int count) {
        return new ItemStack(item(name), count);
    }

    @Test
    void milestoneTableMatchesOriginalIdsIconsKindsAndArgs() {
        assertEquals(33, StarLog.ALL.size());
        Set<String> ids = new HashSet<String>();
        for (StarLog.Milestone milestone : StarLog.ALL) {
            assertTrue(ids.add(milestone.id()), "duplicate id " + milestone.id());
            assertNotNull(milestone.icon());
            assertFalse(
                milestone.icon()
                    .isEmpty());
            assertNotNull(milestone.kind());
            assertNotNull(milestone.arg());
        }
        assertMilestone("network", "scc_unofficial:storage_terminal", StarLog.Kind.ADV, "terminal");
        assertMilestone("order", "scc_crafters:calculation_crafter", StarLog.Kind.ADV, "autocraft");
        assertMilestone("chain", "scc_unofficial:processing_calculator", StarLog.Kind.ADV, "multistep");
        assertMilestone("wireless", "scc_terminals:wireless_terminal", StarLog.Kind.ADV, "wireless");
        assertMilestone("bridge", "scc_terminals:wireless_transmitter", StarLog.Kind.ADV, "bridge");
        assertMilestone("upgrade", "scc_unofficial:item_storage_red_dwarf", StarLog.Kind.ADV, "upgrade");
        assertMilestone("lens", "scc_unofficial:lens_basic", StarLog.Kind.ITEM, "scc_unofficial:lens_basic");
        assertMilestone("sky", "scc_unofficial:sky_harvester", StarLog.Kind.ADV, "sky_harvester");
        assertMilestone(
            "matter_red_dwarf",
            "scc_unofficial:red_dwarf_ember",
            StarLog.Kind.ITEM,
            "scc_unofficial:red_dwarf_ember");
        assertMilestone("matter_yellow_star", "scc_unofficial:sun_core", StarLog.Kind.ITEM, "scc_unofficial:sun_core");
        assertMilestone(
            "matter_blue_giant",
            "scc_unofficial:blue_plasma",
            StarLog.Kind.ITEM,
            "scc_unofficial:blue_plasma");
        assertMilestone(
            "matter_neutron_star",
            "scc_unofficial:neutronium",
            StarLog.Kind.ITEM,
            "scc_unofficial:neutronium");
        assertMilestone(
            "matter_singularity",
            "scc_unofficial:dark_matter",
            StarLog.Kind.ITEM,
            "scc_unofficial:dark_matter");
        assertMilestone("meteor", "scc_cosmos:meteorite", StarLog.Kind.EVENT, "");
        assertMilestone("meteor_shower", "scc_unofficial:star_shard", StarLog.Kind.EVENT, "");
        assertMilestone("sky_sensor", "scc_cosmos:sky_sensor", StarLog.Kind.ITEM, "scc_cosmos:sky_sensor");
        assertMilestone("forge", "scc_unofficial:star_forge", StarLog.Kind.ADV, "star_forge");
        assertMilestone("quarry", "scc_unofficial:star_quarry", StarLog.Kind.EVENT, "");
        assertMilestone("cradle", "scc_unofficial:stellar_cradle", StarLog.Kind.ADV, "cradle");
        assertMilestone("supernova", "scc_unofficial:blue_giant_seed", StarLog.Kind.ADV, "supernova");
        assertMilestone("pulsar", "scc_unofficial:pulsar_prism", StarLog.Kind.ADV, "pulsar");
        assertMilestone("singularity", "scc_unofficial:star_core_singularity", StarLog.Kind.ADV, "singularity");
        assertMilestone("chronon", "scc_unofficial:chronon", StarLog.Kind.ITEM, "scc_unofficial:chronon");
        assertMilestone("wormhole", "scc_unofficial:wormhole_gate", StarLog.Kind.ADV, "wormhole");
        for (int tier = 0; tier <= 5; tier++) {
            String id = tier == 0 ? "gear" : "gear_" + StellarGear.TIER_IDS[tier];
            String icon = tier == 0 ? "scc_unofficial:stellar_drill"
                : "scc_unofficial:star_core_" + StellarGear.TIER_IDS[tier];
            assertMilestone(id, icon, StarLog.Kind.GEAR, String.valueOf(tier));
        }
        assertMilestone("little_star", "scc_gravity:little_star", StarLog.Kind.ITEM, "scc_gravity:little_star");
        assertMilestone("pocket", "scc_tools:stellar_pocket", StarLog.Kind.ITEM, "scc_tools:stellar_pocket");
        assertMilestone("exo_flight", "scc_unofficial:stellar_exo_chestplate", StarLog.Kind.FLIGHT, "");
        assertNotNull(StarLog.find("meteor"));
        assertEquals(null, StarLog.find("not_a_milestone"));
        assertEquals(null, StarLog.find(null));
        assertNotNull(StarLog.iconStack("scc_unofficial:lens_basic"));
        assertNotNull(StarLog.iconStack("missing:icon"));
        assertNotNull(
            StarLog.find("meteor")
                .iconStack());
    }

    private static void assertMilestone(String id, String icon, StarLog.Kind kind, String arg) {
        StarLog.Milestone milestone = StarLog.find(id);
        assertNotNull(milestone, "missing milestone " + id);
        assertEquals(icon, milestone.icon(), id + " icon");
        assertEquals(kind, milestone.kind(), id + " kind");
        assertEquals(arg, milestone.arg(), id + " arg");
    }

    @Test
    void todayRecordAwardNearAndStorePersistence() {
        CosmosTestWorld world = CosmosTestWorld.create();
        assertEquals(1, StarLog.today(world));
        world.setWorldTime(23999L);
        assertEquals(1, StarLog.today(world));
        world.setWorldTime(24000L);
        assertEquals(2, StarLog.today(world));
        world.setWorldTime(48000L + 123L);
        assertEquals(3, StarLog.today(world));
        assertEquals(1, StarLog.today(null));

        CosmosTestWorld.TestPlayerMP a = world.playerMP("A", 0.5D, 65.0D, 0.5D);
        CosmosTestWorld.TestPlayerMP b = world.playerMP("B", 100.5D, 65.0D, 0.5D);
        StarLogStore store = StarLogStore.get(world);
        assertNotNull(store);
        world.setWorldTime(2L * 24000L + 10L);
        assertTrue(StarLog.record(a, "meteor", 12));
        assertFalse(StarLog.record(a, "meteor", 13));
        assertFalse(StarLog.record(a, "nope", 13));
        assertFalse(StarLog.record(null, "meteor", 13));
        assertTrue(StarLog.has(a, "meteor"));
        assertEquals(
            Integer.valueOf(12),
            StarLog.log(a)
                .get("meteor"));
        assertFalse(StarLog.has(b, "meteor"));
        assertEquals(
            12,
            store.log(a.getUniqueID())
                .get("meteor")
                .intValue());

        // award uses the world day and sends only once.
        StarLog.award(a, "sky_sensor");
        assertEquals(
            Integer.valueOf(3),
            StarLog.log(a)
                .get("sky_sensor"));
        StarLog.award(a, "sky_sensor");
        assertEquals(
            Integer.valueOf(3),
            StarLog.log(a)
                .get("sky_sensor"));

        // awardNear only players in radius.
        StarLog.awardNear(world, 0, 64, 0, 10.0D, "quarry");
        assertTrue(StarLog.has(a, "quarry"));
        assertFalse(StarLog.has(b, "quarry"));
        StarLog.awardNear(null, 0, 64, 0, 10.0D, "quarry");
        StarLog.awardNear(world, 0, 64, 0, -1.0D, "quarry");
        assertFalse(StarLog.has(b, "quarry"));

        // Store survives write/read; players stay isolated.
        StarLogStore other = new StarLogStore(StarLogStore.DATA_NAME);
        assertTrue(other.record(b.getUniqueID(), "pocket", 5));
        other.addStat(b.getUniqueID(), StarStats.QUARRY, 7L);
        NBTTagCompound saved = new NBTTagCompound();
        other.writeToNBT(saved);
        StarLogStore loaded = new StarLogStore(StarLogStore.DATA_NAME);
        loaded.readFromNBT(saved);
        assertEquals(
            Integer.valueOf(5),
            loaded.log(b.getUniqueID())
                .get("pocket"));
        assertEquals(
            Long.valueOf(7L),
            loaded.stats(b.getUniqueID())
                .get(StarStats.QUARRY));
        assertTrue(
            loaded.log(a.getUniqueID())
                .isEmpty());
        assertFalse(loaded.record(null, "meteor", 1));
        assertFalse(loaded.record(a.getUniqueID(), null, 1));
        assertFalse(loaded.record(a.getUniqueID(), "not_a_milestone", 1));
        assertEquals("pocket:5", loaded.logText(b.getUniqueID()));
        assertEquals("quarry:7", loaded.statsText(b.getUniqueID()));
        assertEquals("pocket", StarLogStore.parseLogLine("pocket:5"));
        assertEquals(null, StarLogStore.parseLogLine("pocket"));
        assertEquals(null, StarLogStore.parseLogLine("pocket:abc"));
        assertTrue(
            StarLogStore.parseLog("bad,x:1")
                .containsKey("x"));
        assertTrue(
            StarLogStore.parseStats("bad,x:2")
                .containsKey("x"));
        assertTrue(
            StarLogStore.parseLog(null)
                .isEmpty());
        assertTrue(
            StarLogStore.parseStats(null)
                .isEmpty());
    }

    @Test
    void inventoryAndNearbyScanAwardItemsGearFlightAndTiles() {
        CosmosTestWorld world = CosmosTestWorld.create();
        CosmosTestWorld.TestPlayerMP player = world.playerMP("Scanner", 0.5D, 65.0D, 0.5D);
        world.setWorldTime(2L * 24000L + 10L);
        player.inventory.mainInventory[0] = stack("scc_terminals:wireless_terminal", 1);
        player.inventory.mainInventory[1] = stack("scc_terminals:wireless_transmitter", 1);
        player.inventory.mainInventory[2] = stack("scc_unofficial:blue_giant_seed", 1);
        player.inventory.mainInventory[3] = stack("scc_unofficial:pulsar_prism", 1);
        player.inventory.mainInventory[4] = stack("scc_unofficial:star_core_singularity", 1);
        player.inventory.mainInventory[5] = stack("scc_unofficial:lens_basic", 1);
        player.inventory.mainInventory[6] = stack("scc_cosmos:sky_sensor", 1);
        player.inventory.mainInventory[7] = stack("scc_gravity:little_star", 1);
        player.inventory.mainInventory[8] = stack("scc_tools:stellar_pocket", 1);
        player.inventory.mainInventory[9] = stack("scc_unofficial:red_dwarf_ember", 1);
        player.inventory.mainInventory[10] = stack("scc_unofficial:sun_core", 1);
        player.inventory.mainInventory[11] = stack("scc_unofficial:blue_plasma", 1);
        player.inventory.mainInventory[12] = stack("scc_unofficial:neutronium", 1);
        player.inventory.mainInventory[13] = stack("scc_unofficial:dark_matter", 1);
        ItemStack drill = new ItemStack(new StellarDrillItem());
        StellarGear.setTier(drill, 3);
        player.inventory.mainInventory[14] = drill;

        // First scan without the full Exo set: tier 3 drill records up to gear_blue_giant only.

        // Nearby tiles within 16 blocks award their milestones.
        world.putTile(1, 64, 0, net.minecraft.init.Blocks.stone, 0, new TileEntityCalculatorController());
        world.putTile(2, 64, 0, net.minecraft.init.Blocks.stone, 0, new TileEntityProcessingCalculator(SccTier.BASIC));
        world.putTile(3, 64, 0, net.minecraft.init.Blocks.stone, 0, new TileEntitySkyHarvester());
        world.putTile(4, 64, 0, net.minecraft.init.Blocks.stone, 0, new TileEntityStarForge());
        world.putTile(5, 64, 0, net.minecraft.init.Blocks.stone, 0, new TileEntityStarQuarry());

        StarLog.onLogin(player);
        Map<String, Integer> log = StarLog.log(player);
        for (String id : Arrays.asList(
            "lens",
            "sky_sensor",
            "little_star",
            "pocket",
            "matter_red_dwarf",
            "matter_yellow_star",
            "matter_blue_giant",
            "matter_neutron_star",
            "matter_singularity",
            "gear",
            "gear_red_dwarf",
            "gear_yellow_star",
            "gear_blue_giant")) {
            assertTrue(log.containsKey(id), "missing " + id);
            assertEquals(Integer.valueOf(3), log.get(id), "day of " + id);
        }
        for (String id : Arrays.asList("wireless", "bridge", "supernova", "singularity", "sky", "forge", "quarry")) {
            assertFalse(log.containsKey(id), "only for doing it, not for carrying or standing near: " + id);
        }
        assertFalse(log.containsKey("gear_neutron_star"));
        assertFalse(log.containsKey("gear_singularity"));
        assertFalse(log.containsKey("exo_flight"));
        GearEffect.Kind[] armor = { GearEffect.Kind.EXO_HELMET, GearEffect.Kind.EXO_CHEST, GearEffect.Kind.EXO_LEGS,
            GearEffect.Kind.EXO_BOOTS };
        for (int i = 0; i < 4; i++) {
            ItemStack piece = new ItemStack(new StellarExoItem(armor[i]));
            StellarGear.setTier(piece, StellarGear.MAX_TIER);
            player.inventory.armorInventory[i] = piece;
        }
        StarLog.scan(player);
        assertTrue(StarLog.has(player, "exo_flight"));
        assertTrue(StarLog.has(player, "gear_neutron_star"));
        assertTrue(StarLog.has(player, "gear_singularity"));
        assertFalse(log.containsKey("cradle"));
        assertFalse(log.containsKey("chronon"));
        assertFalse(log.containsKey("wormhole"));
        assertFalse(log.containsKey("meteor"));

        // Higher tier gear records the higher gear milestones.
        StellarGear.setTier(drill, 5);
        StarLog.scan(player);
        assertTrue(StarLog.has(player, "gear_neutron_star"));
        assertTrue(StarLog.has(player, "gear_singularity"));

        // Scan ignores broken or missing inventory.
        StarLog.scan(null);
        CosmosTestWorld.TestPlayerMP empty = world.playerMP("Empty", 500.5D, 65.0D, 500.5D);
        StarLog.scan(empty);
        assertTrue(
            StarLog.log(empty)
                .isEmpty());
        StarLog.tickPlayer(empty);
        StarLog.tickPlayer(null);
    }

    @Test
    void oneCallStatsMethodsRecordStatsAndMilestonesWithoutDoubleCounting() {
        CosmosTestWorld world = CosmosTestWorld.create();
        CosmosTestWorld.TestPlayerMP player = world.playerMP("Stats", 0.5D, 65.0D, 0.5D);
        world.setWorldTime(1L * 24000L + 5L);

        StarStats.stored(player, 10L);
        StarStats.stored(player, 5L);
        StarStats.quarry(player, 2L);
        StarStats.wormhole(player, 1L);
        StarStats.cradle(player);
        StarStats.chronon(player);
        Map<String, Long> stats = StarStats.of(player);
        assertEquals(Long.valueOf(15L), stats.get(StarStats.STORED));
        assertEquals(Long.valueOf(2L), stats.get(StarStats.QUARRY));
        assertEquals(Long.valueOf(1L), stats.get(StarStats.WORMHOLE));
        assertEquals(3, stats.size(), "stored/quarry/wormhole only; cradle/chronon are milestones");
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("quarry"));
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("wormhole"));
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("cradle"));
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("chronon"));

        // Repeated calls add stats but keep the first milestone day once.
        world.setWorldTime(4L * 24000L + 5L);
        StarStats.stored(player, 0L);
        StarStats.stored(player, -5L);
        StarStats.quarry(player, 3L);
        StarStats.wormhole(player, 4L);
        StarStats.cradle(player);
        StarStats.chronon(player);
        assertEquals(
            Long.valueOf(15L),
            StarStats.of(player)
                .get(StarStats.STORED));
        assertEquals(
            Long.valueOf(5L),
            StarStats.of(player)
                .get(StarStats.QUARRY));
        assertEquals(
            Long.valueOf(5L),
            StarStats.of(player)
                .get(StarStats.WORMHOLE));
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("quarry"));
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("wormhole"));
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("cradle"));
        assertEquals(
            Integer.valueOf(2),
            StarLog.log(player)
                .get("chronon"));
        StarStats.stored(null, 5L);
        StarStats.cradle(null);
        StarStats.chronon(null);

        // Overflow saturates instead of wrapping negative; random increments conserve totals.
        StarStats.stored(player, Long.MAX_VALUE);
        StarStats.stored(player, 100L);
        assertEquals(
            Long.MAX_VALUE,
            StarStats.of(player)
                .get(StarStats.STORED)
                .longValue());

        CosmosTestWorld randomWorld = CosmosTestWorld.create();
        CosmosTestWorld.TestPlayerMP p = randomWorld.playerMP("Random", 0.5D, 65.0D, 0.5D);
        Random random = new Random(123456L);
        long stored = 0L;
        long quarry = 0L;
        long wormhole = 0L;
        for (int i = 0; i < 1000; i++) {
            int kind = random.nextInt(3);
            long amount = 1L + random.nextInt(50);
            if (kind == 0) {
                StarStats.stored(p, amount);
                stored += amount;
            } else if (kind == 1) {
                StarStats.quarry(p, amount);
                quarry += amount;
            } else {
                StarStats.wormhole(p, amount);
                wormhole += amount;
            }
            if (i % 7 == 0) {
                StarStats.cradle(p);
                StarStats.chronon(p);
            }
        }
        Map<String, Long> actual = StarStats.of(p);
        assertEquals(Long.valueOf(stored), actual.get(StarStats.STORED));
        assertEquals(Long.valueOf(quarry), actual.get(StarStats.QUARRY));
        assertEquals(Long.valueOf(wormhole), actual.get(StarStats.WORMHOLE));
        assertEquals(3, actual.size());
        assertEquals(
            Integer.valueOf(1),
            StarLog.log(p)
                .get("cradle"));
        assertEquals(
            Integer.valueOf(1),
            StarLog.log(p)
                .get("chronon"));
        assertEquals(
            Integer.valueOf(1),
            StarLog.log(p)
                .get("quarry"));
        assertEquals(
            Integer.valueOf(1),
            StarLog.log(p)
                .get("wormhole"));
        assertEquals(8, StarStats.ALL.size());
        assertNotNull(
            StarStats.ALL.get(0)
                .icon());
        StarStats.request(player);
        StarStats.send(player);
        StarStats.addNear(randomWorld, 0, 64, 0, 5.0D, StarStats.METEORS, 2L);
        assertEquals(
            Long.valueOf(2L),
            StarStats.of(p)
                .get(StarStats.METEORS));
        assertTrue(
            StarStats.of(null)
                .isEmpty());
    }

    @Test
    void logbookItemOpensOnClientAndIsServerSafe() {
        CosmosTestWorld world = CosmosTestWorld.create();
        CosmosTestWorld.TestPlayerMP player = world.playerMP("Book", 0.5D, 65.0D, 0.5D);
        ItemStarLogbook book = CosmosContent.STAR_LOGBOOK;
        assertEquals("item.star_logbook", book.getUnlocalizedName());
        ItemStack stack = new ItemStack(book, 1);
        assertEquals(1, stack.getMaxStackSize());
        assertTrue(book.onItemRightClick(stack, world, player) == stack);
        List<String> tooltip = new ArrayList<String>();
        book.addInformation(stack, player, tooltip, false);
        assertEquals(1, tooltip.size());
        assertNotNull(tooltip.get(0));
    }
}
