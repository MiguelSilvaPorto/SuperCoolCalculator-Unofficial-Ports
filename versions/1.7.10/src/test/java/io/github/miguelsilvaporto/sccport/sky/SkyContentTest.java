package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class SkyContentTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SkyTestSupport.init();
    }

    private static InputStream resource(String path) {
        return SkyContentTest.class.getClassLoader()
            .getResourceAsStream(path);
    }

    private static Map<String, String> lang(String code) throws IOException {
        InputStream stream = resource("assets/scc_sky/lang/" + code + ".lang");
        assertNotNull(stream, "missing lang " + code);
        Map<String, String> map = new LinkedHashMap<String, String>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int split = line.indexOf('=');
                assertTrue(split > 0, "bad lang line: " + line);
                String key = line.substring(0, split)
                    .trim();
                assertFalse(map.containsKey(key), "duplicate key " + key + " in " + code);
                map.put(key, line.substring(split + 1));
            }
        } finally {
            reader.close();
        }
        return map;
    }

    @Test
    void texturesFromTheJarArePresentAndValidPngs() throws IOException {
        String[] environment = { "sky_red_dwarf", "sky_yellow_star", "sky_blue_giant", "sky_neutron_star",
            "sky_black_hole_pixel", "sky_black_hole_icon", "sky_glow", "sky_nebula", "sky_remnant", "sky_corona",
            "sky_flare", "sky_spike", "sky_pulsar_beam" };
        for (String name : environment) {
            assertPng("assets/scc_unofficial/textures/environment/" + name + ".png");
        }
        String[] items = { "lens_basic", "lens_red_dwarf", "lens_yellow_star", "lens_blue_giant", "lens_neutron_star",
            "lens_singularity", "quarry_card_void", "quarry_card_silk", "quarry_card_fortune", "quarry_card_ores",
            "quarry_card_fluids", "quarry_card_fill", "quarry_card_orbital", "quarry_card_filter", "star_chart",
            "quarry_survey_tool" };
        for (String name : items) {
            assertPng("assets/scc_unofficial/textures/items/" + name + ".png");
        }
        for (SccTier tier : SccTier.values()) {
            for (String face : new String[] { "front", "side", "top", "bottom" }) {
                assertPng("assets/scc_unofficial/textures/blocks/star_quarry_" + tier.id() + "_" + face + ".png");
            }
        }
    }

    private static void assertPng(String path) throws IOException {
        InputStream stream = resource(path);
        assertNotNull(stream, "missing " + path);
        try {
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image, "bad PNG " + path);
            assertTrue(image.getWidth() > 0 && image.getHeight() > 0, path);
        } finally {
            stream.close();
        }
    }

    @Test
    void languagesHaveTheSameKeysIncludingEveryWindowAndCardText() throws IOException {
        Map<String, String> en = lang("en_US");
        Map<String, String> pt = lang("pt_BR");
        assertEquals(en.keySet(), pt.keySet());
        String[] required = { "scc.sky.red_dwarf", "scc.sky.yellow_star", "scc.sky.blue_giant", "scc.sky.neutron_star",
            "scc.sky.singularity", "item.lens_basic.name", "item.lens_red_dwarf.name", "item.lens_yellow_star.name",
            "item.lens_blue_giant.name", "item.lens_neutron_star.name", "item.lens_singularity.name",
            "item.star_chart.name", "tile.sky_harvester.name", "tile.big_sky_harvester.name",
            "tile.huge_sky_harvester.name", "tile.harvester_mast.name", "tile.harvester_mirror.name",
            "tile.star_quarry.name", "tile.star_quarry_red_dwarf.name", "tile.star_quarry_yellow_star.name",
            "tile.star_quarry_blue_giant.name", "tile.star_quarry_neutron_star.name",
            "tile.star_quarry_singularity.name", "item.quarry_card_void.name", "item.quarry_card_silk.name",
            "item.quarry_card_fortune.name", "item.quarry_card_ores.name", "item.quarry_card_fluids.name",
            "item.quarry_card_fill.name", "item.quarry_card_orbital.name", "item.quarry_card_filter.name",
            "item.quarry_survey_tool.name", "scc.gui.chart.title", "scc.gui.harvester.title", "scc.gui.harvester.lens",
            "scc.gui.harvester.beams", "scc.gui.harvester.photons", "scc.gui.harvester.photons.shared",
            "scc.gui.harvester.power", "scc.gui.harvester.power.need", "scc.gui.harvester.mode.title",
            "scc.gui.harvester.mode.matter", "scc.gui.harvester.mode.photons", "scc.gui.harvester.mode.off",
            "scc.gui.harvester.mode.tip", "scc.gui.harvester.beamshow.title", "scc.gui.harvester.beamshow.on",
            "scc.gui.harvester.beamshow.off", "scc.gui.harvester.beamshow.tip", "scc.gui.harvester.altitude",
            "scc.gui.harvester.progress", "scc.gui.harvester.needlens", "scc.gui.harvester.map",
            "scc.gui.harvester.moon.tip", "scc.gui.quarry.title", "scc.gui.quarry.f.0", "scc.gui.quarry.f.1",
            "scc.gui.quarry.f.2", "scc.gui.quarry.f.3", "scc.gui.quarry.f.4", "scc.gui.quarry.f.5",
            "scc.gui.quarry.step", "scc.gui.quarry.estimate", "scc.gui.quarry.found", "scc.gui.quarry.filter",
            "scc.gui.quarry.run", "scc.gui.quarry.restart", "scc.gui.quarry.scan", "scc.gui.quarry.refill",
            "scc.gui.quarry.fluids", "scc.gui.quarry.fill", "scc.gui.quarry.survey", "scc.gui.quarry.cards",
            "scc.gui.quarry.power", "scc.gui.quarry.map", "scc.gui.quarry.filter.empty", "scc.gui.quarry.filter.black",
            "scc.gui.quarry.filter.white", "scc.quarry.notice.done", "scc.quarry.notice.filled",
            "scc.msg.survey.linked", "scc.tip.quarry_survey.unlinked", "scc.tip.quarry_card.void",
            "scc.tip.quarry_card.orbital_cost" };
        for (String key : required) {
            assertTrue(en.containsKey(key), "missing en " + key);
            assertFalse(
                en.get(key)
                    .trim()
                    .isEmpty(),
                "empty en " + key);
        }
        String[] states = { "incomplete", "nolens", "nodim", "nosky", "rain", "nopower", "harvesting", "blind",
            "lowpower", "full", "photonoff", "photons", "nonetwork", "powerfull" };
        for (String state : states) {
            assertTrue(en.containsKey("scc.gui.harvester.state." + state), "state " + state);
        }
        String[] quarryStates = { "idle", "paused", "working", "done", "filling", "donefilled", "redstone", "full",
            "nopower", "nofill", "unloaded", "orbital" };
        for (String state : quarryStates) {
            assertTrue(en.containsKey("scc.gui.quarry.st." + state), "quarry state " + state);
        }
        for (QuarryCardItem.Kind kind : QuarryCardItem.Kind.values()) {
            assertTrue(en.containsKey("scc.tip.quarry_card." + kind.id), "card tip " + kind.id);
        }
        for (int i = 0; i < 6; i++) {
            assertTrue(en.containsKey("scc.gui.quarry.f." + i + ".tip"), "field tip " + i);
        }
    }

    @Test
    void soundJsonListsEverySoundFileAndSubtitle() throws IOException {
        InputStream stream = resource("assets/scc_sky/sounds.json");
        assertNotNull(stream);
        JsonObject json;
        try {
            json = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonObject();
        } finally {
            stream.close();
        }
        String[] keys = { "harvester_collect", "harvester_pulse", "harvester_beam", "lens_insert" };
        Map<String, String> en = lang("en_US");
        Map<String, String> pt = lang("pt_BR");
        for (String key : keys) {
            JsonObject entry = json.getAsJsonObject(key);
            assertNotNull(entry, key);
            assertNotNull(entry.get("subtitle"), key);
            String subtitle = entry.get("subtitle")
                .getAsString();
            assertTrue(en.containsKey(subtitle), "en subtitle " + subtitle);
            assertTrue(pt.containsKey(subtitle), "pt subtitle " + subtitle);
            JsonArray sounds = entry.getAsJsonArray("sounds");
            assertNotNull(sounds, key);
            assertFalse(sounds.size() == 0, key);
            String name = sounds.get(0)
                .getAsString();
            assertTrue(name.startsWith("scc_sky:"), name);
            String file = "assets/scc_sky/sounds/" + name.substring("scc_sky:".length()) + ".ogg";
            InputStream sound = resource(file);
            assertNotNull(sound, "missing " + file);
            assertTrue(sound.read() >= 0);
            sound.close();
        }
    }

    @Test
    void preparedItemsAndBlocksExposeTheWholeSkyContent() {
        assertEquals(6, Sky.LENSES.length);
        assertEquals(6, Sky.STAR_QUARRIES.length);
        assertEquals(8, Sky.CARDS.length);
        for (int i = 0; i < Sky.LENSES.length; i++) {
            assertNotNull(Sky.LENSES[i]);
            assertSame(SccTier.values()[i], Sky.LENSES[i].tier());
            assertNotNull(Sky.STAR_QUARRIES[i]);
            assertSame(SccTier.values()[i], Sky.STAR_QUARRIES[i].tier());
        }
        assertNotNull(Sky.STAR_CHART);
        assertNotNull(Sky.QUARRY_SURVEY_TOOL);
        assertNotNull(Sky.SKY_HARVESTER);
        assertNotNull(Sky.BIG_SKY_HARVESTER);
        assertNotNull(Sky.HUGE_SKY_HARVESTER);
        assertNotNull(Sky.HARVESTER_MAST);
        assertNotNull(Sky.HARVESTER_MIRROR);
        assertNotNull(Sky.blockItem(Sky.SKY_HARVESTER));
        assertNotNull(Sky.blockItem(Sky.BIG_SKY_HARVESTER));
        assertNotNull(Sky.blockItem(Sky.HUGE_SKY_HARVESTER));
        assertNotNull(Sky.blockItem(Sky.HARVESTER_MAST));
        assertNotNull(Sky.blockItem(Sky.HARVESTER_MIRROR));
        for (QuarryCardItem.Kind kind : QuarryCardItem.Kind.values()) {
            assertNotNull(Sky.CARDS[kind.ordinal()]);
            assertSame(kind, Sky.CARDS[kind.ordinal()].kind());
        }
        assertTrue(NetworkBlocks.isNetworkBlock(Sky.SKY_HARVESTER));
        assertTrue(NetworkBlocks.isNetworkBlock(Sky.BIG_SKY_HARVESTER));
        assertTrue(NetworkBlocks.isNetworkBlock(Sky.HUGE_SKY_HARVESTER));
        assertTrue(NetworkBlocks.isNetworkBlock(Sky.STAR_QUARRIES[0]));
        assertFalse(NetworkBlocks.isNetworkBlock(Sky.HARVESTER_MAST));
        assertFalse(NetworkBlocks.isNetworkBlock(Sky.HARVESTER_MIRROR));

        BlockSkyHarvester harvester = new BlockSkyHarvester();
        assertEquals(2.0F, harvester.getBlockHardness(null, 0, 0, 0), 0.0001F);
        assertEquals(6.0F, harvester.getExplosionResistance(null), 0.0001F);
        assertTrue(harvester.createNewTileEntity(null, 0) instanceof TileEntitySkyHarvester);
        BlockSkyHarvester big = Sky.BIG_SKY_HARVESTER;
        BlockSkyHarvester huge = Sky.HUGE_SKY_HARVESTER;
        assertEquals(3, big.harvesterSize());
        assertEquals(5, huge.harvesterSize());
        assertEquals(7, big.getLightValue(null, 0, 0, 0));
        assertEquals(9, huge.getLightValue(null, 0, 0, 0));
        assertTrue(big.createNewTileEntity(null, 0) instanceof TileEntitySkyHarvester);
        assertTrue(huge.createNewTileEntity(null, 0) instanceof TileEntitySkyHarvester);
        BlockHarvesterMast mast = new BlockHarvesterMast();
        assertEquals(2.0F, mast.getBlockHardness(null, 0, 0, 0), 0.0001F);
        assertEquals(6.0F, mast.getExplosionResistance(null), 0.0001F);
        assertTrue(BlockHarvesterMast.isFormed(1));
        assertTrue(BlockHarvesterMast.isLit(2));
        assertFalse(BlockHarvesterMast.isLit(1));

        BlockStarQuarry quarry = Sky.STAR_QUARRIES[SccTier.BASIC.ordinal()];
        assertEquals(2.0F, quarry.getBlockHardness(null, 0, 0, 0), 0.0001F);
        assertEquals(6.0F, quarry.getExplosionResistance(null), 0.0001F);
        assertEquals(1, BlockStarQuarry.facingOf(0x0D));
        assertEquals(2, BlockStarQuarry.facingOf(0x0A));
        assertEquals(0, BlockStarQuarry.facingFromYaw(0.0F));
        assertEquals(1, BlockStarQuarry.facingFromYaw(90.0F));
        assertEquals(2, BlockStarQuarry.facingFromYaw(180.0F));
        assertEquals(3, BlockStarQuarry.facingFromYaw(-90.0F));
        assertTrue(BlockStarQuarry.isActive(BlockStarQuarry.META_ACTIVE));
        assertFalse(BlockStarQuarry.isActive(0));
        assertEquals(2, BlockStarQuarry.facingSide(0));
        assertEquals(5, BlockStarQuarry.facingSide(1));
        assertEquals(3, BlockStarQuarry.facingSide(2));
        assertEquals(4, BlockStarQuarry.facingSide(3));
        TileEntityStarQuarry tile = (TileEntityStarQuarry) Sky.STAR_QUARRIES[SccTier.SINGULARITY.ordinal()]
            .createNewTileEntity(null, 0);
        assertSame(
            SccTier.SINGULARITY,
            tile.core()
                .tier());
        List<ItemStack> drops = quarry.getDrops(null, 0, 0, 0, 3, 0);
        assertEquals(1, drops.size());
        assertSame(
            Sky.blockItem(quarry),
            drops.get(0)
                .getItem());
        assertEquals(
            3,
            drops.get(0)
                .getItemDamage());
    }

    @Test
    void tileEntityDrainReturnsMachineContentsExactlyOnce() {
        TileEntitySkyHarvester harvester = new TileEntitySkyHarvester();
        harvester.core()
            .setStack(0, new ItemStack(Sky.lens(SccTier.BASIC), 1));
        harvester.core()
            .setStack(1, new ItemStack(ForgeMaterialsForTest.RED_DWARF_EMBER, 2));
        assertEquals(
            2,
            harvester.drain()
                .size());
        assertTrue(
            harvester.drain()
                .isEmpty());
        assertNull(harvester.getStackInSlot(0));
        assertNull(harvester.getStackInSlot(1));

        TileEntityStarQuarry quarry = new TileEntityStarQuarry(SccTier.RED_DWARF);
        quarry.core()
            .setStack(0, new ItemStack(SkyTestBlocks.card(QuarryCardItem.Kind.ORES), 1));
        quarry.core()
            .overflow()
            .add(new ItemStack(SkyTestBlocks.DIAMOND_ITEM, 2));
        assertEquals(
            2,
            quarry.drain()
                .size());
        assertTrue(
            quarry.drain()
                .isEmpty());
        assertTrue(
            quarry.core()
                .overflow()
                .isEmpty());
    }

    @Test
    void cardFilterAndSurveyNbtRoundTrip() {
        ItemStack filterStack = new ItemStack(Sky.CARDS[QuarryCardItem.Kind.FILTER.ordinal()], 1);
        ItemFilter filter = QuarryCardItem.filterOf(filterStack);
        assertTrue(filter.isEmpty());
        assertFalse(filter.blacklist());
        filter.set(0, ItemFilter.itemEntry(SkyTestBlocks.COBBLESTONE_ITEM));
        filter.set(3, ItemFilter.tagEntry("ore*"));
        filter.setBlacklist(true);
        QuarryCardItem.writeFilter(filterStack, filter);
        assertNotNull(filterStack.stackTagCompound);
        ItemFilter loaded = QuarryCardItem.filterOf(filterStack);
        assertEquals(ItemFilter.itemEntry(SkyTestBlocks.COBBLESTONE_ITEM), loaded.entry(0));
        assertEquals(ItemFilter.tagEntry("ore*"), loaded.entry(3));
        assertNull(loaded.entry(1));
        assertTrue(loaded.blacklist());
        loaded.set(0, null);
        loaded.set(3, null);
        loaded.setBlacklist(false);
        QuarryCardItem.writeFilter(filterStack, loaded);
        assertNull(filterStack.stackTagCompound);
        // The filter match rule accepts and rejects according to whitelist/blacklist.
        ItemFilter whitelist = new ItemFilter();
        whitelist.set(0, ItemFilter.itemEntry(SkyTestBlocks.COBBLESTONE_ITEM));
        assertTrue(whitelist.accepts(new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1)));
        assertFalse(whitelist.accepts(new ItemStack(SkyTestBlocks.STONE_ITEM, 1)));
        whitelist.setBlacklist(true);
        assertFalse(whitelist.accepts(new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1)));
        assertTrue(whitelist.accepts(new ItemStack(SkyTestBlocks.STONE_ITEM, 1)));

        ItemStack surveyStack = new ItemStack(Sky.QUARRY_SURVEY_TOOL, 1);
        assertNull(QuarrySurveyItem.survey(surveyStack));
        QuarrySurveyItem.Survey survey = new QuarrySurveyItem.Survey(
            0,
            10,
            20,
            30,
            2,
            3,
            128,
            192,
            new int[] { 12, 9, 7, 1, -2, 4 });
        QuarrySurveyItem.write(surveyStack, survey);
        QuarrySurveyItem.Survey read = QuarrySurveyItem.survey(surveyStack);
        assertNotNull(read);
        assertEquals(0, read.dimension());
        assertEquals(10, read.coreX());
        assertEquals(20, read.coreY());
        assertEquals(30, read.coreZ());
        assertEquals(2, read.facing());
        assertEquals(3, read.tier());
        assertEquals(128, read.maxSide());
        assertEquals(192, read.maxDepth());
        assertEquals(12, read.fields()[0]);
        assertEquals(4, read.fields()[5]);
        QuarrySurveyItem.setFields(surveyStack, new int[] { 1, 2, 3, 4, 5, 6 });
        assertEquals(
            6,
            QuarrySurveyItem.survey(surveyStack)
                .fields()[5]);
        QuarrySurveyItem.write(surveyStack, null);
        assertNull(surveyStack.stackTagCompound);
    }

    @Test
    void skyHarvesterContainerMatchesTheOriginalSlotsAndShiftClickRules() {
        TileEntitySkyHarvester tile = new TileEntitySkyHarvester();
        tile.xCoord = 3;
        tile.yCoord = 4;
        tile.zCoord = 5;
        ContainerSkyHarvester container = new ContainerSkyHarvester(new InventoryPlayer(null), tile);
        assertEquals(42, container.inventorySlots.size());
        assertEquals(17, container.getSlot(0).xDisplayPosition);
        assertEquals(34, container.getSlot(0).yDisplayPosition);
        for (int i = 0; i < 5; i++) {
            assertEquals(40 + i * 20, container.getSlot(1 + i).xDisplayPosition);
            assertEquals(84, container.getSlot(1 + i).yDisplayPosition);
            assertFalse(
                container.getSlot(1 + i)
                    .isItemValid(new ItemStack(ForgeMaterialsForTest.RED_DWARF_EMBER, 1)));
        }
        assertEquals(8, container.getSlot(6).xDisplayPosition);
        assertEquals(116, container.getSlot(6).yDisplayPosition);
        assertEquals(8, container.getSlot(42 - 9).xDisplayPosition);
        assertEquals(174, container.getSlot(42 - 9).yDisplayPosition);
        assertEquals(
            1,
            container.getSlot(0)
                .getSlotStackLimit());
        assertTrue(
            container.getSlot(0)
                .isItemValid(new ItemStack(Sky.LENSES[0], 1)));
        assertFalse(
            container.getSlot(0)
                .isItemValid(new ItemStack(ForgeMaterialsForTest.RED_DWARF_EMBER, 1)));
        assertTrue(container.isFor(3, 4, 5));
        assertFalse(container.isFor(3, 4, 6));
        assertFalse(container.canInteractWith(null));

        ItemStack lens = new ItemStack(Sky.LENSES[1], 1);
        container.getSlot(6)
            .putStack(lens);
        assertNotNull(container.transferStackInSlot(null, 6));
        assertNotNull(
            container.getSlot(0)
                .getStack());
        assertEquals(
            1,
            container.getSlot(0)
                .getStack().stackSize);
        assertNull(
            container.getSlot(6)
                .getStack());
        container.getSlot(1)
            .putStack(new ItemStack(ForgeMaterialsForTest.RED_DWARF_EMBER, 4));
        assertNotNull(container.transferStackInSlot(null, 1));
        assertNull(
            container.getSlot(1)
                .getStack());
        assertEquals(4, countInContainer(container, ForgeMaterialsForTest.RED_DWARF_EMBER));
    }

    private static final class ForgeMaterialsForTest {

        static final Item RED_DWARF_EMBER = io.github.miguelsilvaporto.sccport.forge.ForgeMaterials.RED_DWARF_EMBER;
    }

    private static int countInContainer(net.minecraft.inventory.Container container, Item item) {
        int count = 0;
        for (int i = 0; i < container.inventorySlots.size(); i++) {
            ItemStack stack = container.getSlot(i)
                .getStack();
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    @Test
    void starQuarryContainerSlotsLockedCardsBufferFillAndSurveyWork() {
        TileEntityStarQuarry tile = new TileEntityStarQuarry(SccTier.BASIC);
        tile.xCoord = 5;
        tile.yCoord = 6;
        tile.zCoord = 7;
        ContainerStarQuarry container = new ContainerStarQuarry(new InventoryPlayer(null), tile);
        assertEquals(53, container.inventorySlots.size());
        assertEquals(292, ContainerStarQuarry.WIDTH);
        assertEquals(278, ContainerStarQuarry.HEIGHT);
        assertEquals(8, container.getSlot(0).xDisplayPosition);
        assertEquals(94, container.getSlot(0).yDisplayPosition);
        assertEquals(8 + 5 * 18, container.getSlot(5).xDisplayPosition);
        assertEquals(124, container.getSlot(6).xDisplayPosition);
        assertEquals(124 + 8 * 18, container.getSlot(14).xDisplayPosition);
        assertEquals(27, container.getSlot(15).xDisplayPosition);
        assertEquals(212, container.getSlot(15).yDisplayPosition);
        assertEquals(27, container.getSlot(16).xDisplayPosition);
        assertEquals(248, container.getSlot(16).yDisplayPosition);
        assertEquals(65, container.getSlot(17).xDisplayPosition);
        assertEquals(198, container.getSlot(17).yDisplayPosition);
        assertEquals(65, container.getSlot(44).xDisplayPosition);
        assertEquals(256, container.getSlot(44).yDisplayPosition);
        assertEquals(65 + 8 * 18, container.getSlot(52).xDisplayPosition);
        assertEquals(256, container.getSlot(52).yDisplayPosition);
        assertEquals(
            1,
            container.getSlot(0)
                .getSlotStackLimit());
        assertTrue(
            container.getSlot(0)
                .isItemValid(new ItemStack(Sky.CARDS[0], 1)));
        assertFalse(
            container.getSlot(0)
                .isItemValid(new ItemStack(Sky.CARDS[0], 2)));
        assertFalse(
            container.getSlot(1)
                .isItemValid(new ItemStack(Sky.CARDS[0], 1))); // Basic unlocks only slot 0
        assertFalse(
            container.getSlot(6)
                .isItemValid(new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1)));
        assertTrue(
            container.getSlot(15)
                .isItemValid(new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1)));
        assertFalse(
            container.getSlot(15)
                .isItemValid(new ItemStack(Sky.CARDS[0], 1)));
        assertEquals(
            1,
            container.getSlot(15)
                .getSlotStackLimit());
        assertTrue(
            container.getSlot(16)
                .isItemValid(new ItemStack(Sky.QUARRY_SURVEY_TOOL, 1)));
        assertFalse(
            container.getSlot(16)
                .isItemValid(new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1)));
        assertEquals(
            1,
            container.getSlot(16)
                .getSlotStackLimit());
        assertTrue(container.isFor(5, 6, 7));
        assertFalse(container.isFor(5, 6, 8));
        assertFalse(container.canInteractWith(null));
        assertEquals(16, container.surveySlotNumber());

        container.getSlot(17)
            .putStack(new ItemStack(Sky.CARDS[0], 1));
        assertNotNull(container.transferStackInSlot(null, 17));
        assertNull(
            container.getSlot(17)
                .getStack());
        assertNotNull(
            container.getSlot(0)
                .getStack());
        assertTrue(
            container.getSlot(0)
                .getStack()
                .getItem() instanceof QuarryCardItem);

        container.getSlot(18)
            .putStack(new ItemStack(Sky.QUARRY_SURVEY_TOOL, 1));
        assertNotNull(container.transferStackInSlot(null, 18));
        assertNotNull(
            container.getSlot(16)
                .getStack());
        assertNull(
            container.getSlot(18)
                .getStack());

        container.getSlot(19)
            .putStack(new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1));
        assertNotNull(container.transferStackInSlot(null, 19));
        assertNotNull(
            container.getSlot(15)
                .getStack());
        assertNull(
            container.getSlot(19)
                .getStack());

        // Buffer slots are extract-only; shift-clicking them moves items back to the player.
        container.getSlot(14)
            .putStack(new ItemStack(SkyTestBlocks.COAL_ITEM, 3));
        assertEquals(14, container.getSlot(14).slotNumber);
        assertNotNull(container.transferStackInSlot(null, 14));
        assertNull(
            container.getSlot(14)
                .getStack());
        assertEquals(3, countInContainer(container, SkyTestBlocks.COAL_ITEM));
        container.getSlot(15)
            .putStack(new ItemStack(SkyTestBlocks.COBBLESTONE_ITEM, 1));
        assertNotNull(container.transferStackInSlot(null, 15));
        assertNull(
            container.getSlot(15)
                .getStack());
        assertEquals(1, countInContainer(container, SkyTestBlocks.COBBLESTONE_ITEM));
        assertEquals(
            1,
            tile.core()
                .unlockedCards());
    }

    private static final class ItemsCoalForTest {

        static final Item COAL = net.minecraft.init.Items.coal;
    }
}
