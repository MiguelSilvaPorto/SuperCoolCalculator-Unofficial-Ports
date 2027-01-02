package io.github.miguelsilvaporto.sccport.breaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.nei.NeiPage;
import io.github.miguelsilvaporto.sccport.nei.NeiRecipePages;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

class BreakingContentAndConfigTest {

    private ControllerConfig savedConfig;

    @BeforeAll
    static void fixtures() {
        BreakingTestSupport.init();
    }

    @BeforeEach
    void setUp() {
        savedConfig = ControllerConfig.get()
            .copy();
        NetworkCache.clear();
        BreakingChronon.reset();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(savedConfig);
        NetworkCache.clear();
        BreakingChronon.reset();
    }

    @Test
    void sixBlocksAreUpgradableNetworkBlocksWithOriginalCostsAndFortune() {
        int[] costs = { 200, 300, 400, 600, 800, 1200 };
        int[] fortunes = { 0, 1, 2, 3, 5, 7 };
        List<String> names = new ArrayList<String>();
        for (SccTier tier : SccTier.values()) {
            BlockBreakingCalculator block = BreakingBlocks.block(tier);
            assertSame(tier, block.tier());
            assertEquals(BreakingGrade.of(tier), block.grade());
            assertEquals(
                tier == SccTier.BASIC ? "breaking_calculator" : "breaking_calculator_" + tier.id(),
                block.getUnlocalizedName()
                    .replace("tile.", ""));
            assertTrue(names.add(BlockBreakingCalculator.blockName(tier)));
            assertEquals(2.0F, block.getBlockHardness(null, 0, 0, 0), 1.0E-6F);
            // 1.7.10 Block.setResistance multiplies by 3 and getExplosionResistance divides by 5: 6 -> 3.6.
            assertEquals(3.6F, block.getExplosionResistance(null), 1.0E-6F);
            assertSame(Block.soundTypeMetal, block.stepSound);
            assertEquals(0, block.getLightOpacity());
            assertEquals(0, block.getLightValue());
            assertFalse(block.isOpaqueCube());
            assertFalse(block.renderAsNormalBlock());
            assertEquals(costs[tier.ordinal()], block.rawPowerCostHundredths());
            assertEquals(fortunes[tier.ordinal()], block.bonusFortune());
            assertEquals(costs[tier.ordinal()], ControllerHooks.rawCost(block));
            assertTrue(NetworkBlocks.isNetworkBlock(block));
            assertTrue(block instanceof Upgradable);
            assertSame(BreakingBlocks.block(tier), block.upgradedBlock(tier));
            SccTier next = tier == SccTier.SINGULARITY ? SccTier.SINGULARITY : tier.next();
            assertSame(BreakingBlocks.block(next), block.upgradedBlock(next));
            TileEntityBreakingCalculator tile = (TileEntityBreakingCalculator) block
                .createNewTileEntity(BreakingTestWorld.create(), 0);
            assertSame(tier, tile.tier());
            assertSame(block, BreakingBlocks.block(tier));
        }
        assertEquals(6, names.size());
    }

    @Test
    void placementAndMetadataMappingFollowHorizontalLookAndActiveBit() {
        assertEquals(ForgeDirection.NORTH.ordinal(), ItemBreakingCalculator.facingFromYaw(0.0F));
        assertEquals(ForgeDirection.EAST.ordinal(), ItemBreakingCalculator.facingFromYaw(90.0F));
        assertEquals(ForgeDirection.SOUTH.ordinal(), ItemBreakingCalculator.facingFromYaw(180.0F));
        assertEquals(ForgeDirection.WEST.ordinal(), ItemBreakingCalculator.facingFromYaw(270.0F));
        assertEquals(ForgeDirection.NORTH.ordinal(), ItemBreakingCalculator.facingFromYaw(-1.0F));
        for (int side = 2; side <= 5; side++) {
            int meta = BlockBreakingCalculator.metadata(side, false);
            assertEquals(side, BlockBreakingCalculator.facingOf(meta));
            assertFalse(BlockBreakingCalculator.isActive(meta));
            int active = BlockBreakingCalculator.metadata(side, true);
            assertTrue(BlockBreakingCalculator.isActive(active));
            assertEquals(side, BlockBreakingCalculator.facingOf(active));
        }
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockBreakingCalculator.facingOf(6));
        assertEquals(
            0,
            BlockBreakingCalculator.modelSideOf(ForgeDirection.NORTH.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            1,
            BlockBreakingCalculator.modelSideOf(ForgeDirection.SOUTH.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            2,
            BlockBreakingCalculator.modelSideOf(ForgeDirection.WEST.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            3,
            BlockBreakingCalculator.modelSideOf(ForgeDirection.EAST.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            4,
            BlockBreakingCalculator.modelSideOf(ForgeDirection.UP.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            5,
            BlockBreakingCalculator.modelSideOf(ForgeDirection.DOWN.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            0,
            BlockBreakingCalculator.modelSideOf(ForgeDirection.EAST.ordinal(), ForgeDirection.EAST.ordinal()));

        BreakingTestWorld world = BreakingTestWorld.create();
        BlockBreakingCalculator block = BreakingBlocks.basic();
        world.putBlock(0, 64, 0, block, BlockBreakingCalculator.metadata(ForgeDirection.SOUTH.ordinal(), false));
        assertTrue(BlockBreakingCalculator.setActive(world, 0, 64, 0, true));
        assertTrue(BlockBreakingCalculator.isActive(world.getBlockMetadata(0, 64, 0)));
        assertEquals(
            ForgeDirection.SOUTH.ordinal(),
            BlockBreakingCalculator.facingOf(world.getBlockMetadata(0, 64, 0)));
        assertFalse(BlockBreakingCalculator.setActive(world, 0, 64, 0, true));
        assertTrue(BlockBreakingCalculator.setActive(world, 0, 64, 0, false));

        ItemBreakingCalculator item = (ItemBreakingCalculator) BreakingBlocks.item(SccTier.BASIC);
        assertSame(block, Block.getBlockFromItem(item));
        ItemStack stack = new ItemStack(item, 1, 0);
        assertTrue(item.placeBlockAt(stack, null, world, 4, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertSame(block, world.getBlock(4, 64, 0));
        assertEquals(
            ForgeDirection.NORTH.ordinal(),
            BlockBreakingCalculator.facingOf(world.getBlockMetadata(4, 64, 0)));
    }

    @Test
    void itemTooltipLineUsesConfiguredValuesAndHidesUnobtainableOverdrive() {
        ControllerConfig config = new ControllerConfig();
        config.setBreakBlocks(SccTier.RED_DWARF.ordinal(), 5);
        config.setBreakTicks(SccTier.RED_DWARF.ordinal(), 10);
        ControllerConfig.setGlobal(config);
        String line = ItemBreakingCalculator.breakingLine(BreakingGrade.RED_DWARF);
        assertTrue(line.contains("0.5 s"), line);
        assertTrue(line.contains("5"), line);
        assertTrue(line.contains("+1"), line);
        assertTrue(line.contains("+1"), line);
        assertFalse(line.contains(StatCollector.translateToLocal("scc.tip.overdrive")), line);
        String singular = ItemBreakingCalculator.breakingLine(BreakingGrade.SINGULARITY);
        assertTrue(singular.contains("+7"), singular);
        assertTrue(singular.contains("16"), singular);
    }

    @Test
    void creativeTabRecipesNeiAndStarForgeLadderIncludeBreakingCalculators() {

        Item dummy = new Item();
        Item breaking = new Item();
        Item terminal = new Item();
        List<SccRecipes.Definition> definitions = SccRecipes
            .definitions(dummy, dummy, terminal, dummy, dummy, dummy, dummy, dummy, breaking);
        SccRecipes.Definition recipe = SccRecipes.byId(definitions, "breaking_calculator");
        assertNotNull(recipe);
        assertSame(
            breaking,
            recipe.output()
                .getItem());
        assertEquals(Arrays.asList("IPI", "RTR", "III"), recipe.pattern());
        assertEquals(
            SccRecipes.Vanilla.IRON_PICKAXE,
            recipe.key()
                .get(Character.valueOf('P'))
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.REDSTONE,
            recipe.key()
                .get(Character.valueOf('R'))
                .vanilla());
        assertEquals(
            terminal,
            recipe.key()
                .get(Character.valueOf('T'))
                .item());
        assertNull(
            SccRecipes.byId(
                SccRecipes.definitions(dummy, dummy, terminal, dummy, dummy, dummy, dummy, dummy),
                "breaking_calculator"),
            "old overload must not require breaking item");

        assertEquals(
            105,
            ForgeRecipes.forging()
                .size());
        ForgeRecipe forgeRed = ForgeRecipes.byId("breaking_calculator_red_dwarf");
        assertNotNull(forgeRed);
        assertEquals(
            "scc:breaking_calculator",
            forgeRed.input()
                .label());
        assertSame(
            BreakingBlocks.item(SccTier.RED_DWARF),
            forgeRed.result()
                .getItem());
        assertEquals(ForgeRecipe.Event.NORMAL, forgeRed.event());
        assertEquals(
            ForgeRecipe.Event.COLLAPSE,
            ForgeRecipes.byId("breaking_calculator_singularity")
                .event());
        NeiRecipePages pages = new NeiRecipePages();
        List<NeiPage> page = pages.forResult(new ItemStack(BreakingBlocks.item(SccTier.RED_DWARF)));
        assertFalse(page.isEmpty());
        assertEquals(
            "forge:breaking_calculator_red_dwarf",
            page.get(0)
                .id());
        assertFalse(NeiRecipePages.NO_WAY_EXCEPTIONS.contains("chronon"));
    }

    @Test
    void configDefaultsRangesApplyShowSaveLoadAndCommandsCoverAllBreakingSettings() {
        ControllerConfig config = new ControllerConfig();
        assertTrue(config.overdrive());
        assertEquals(128, config.overdriveMax());
        assertEquals(15, config.overdriveRampSeconds());
        assertArrayEqualsInt(
            new int[] { 1, 2, 4, 8 },
            new int[] { config.overdriveCost(1), config.overdriveCost(2), config.overdriveCost(3),
                config.overdriveCost(4) });
        int[] blocks = { 1, 1, 1, 4, 8, 16 };
        int[] ticks = { 40, 20, 10, 10, 10, 10 };
        for (SccTier tier : SccTier.values()) {
            assertEquals(blocks[tier.ordinal()], config.breakBlocks(tier));
            assertEquals(ticks[tier.ordinal()], config.breakTicks(tier));
        }
        assertTrue(config.apply("overdrive", "off"));
        assertFalse(config.overdrive());
        assertTrue(config.apply("overdrive", "on"));
        assertTrue(config.apply("overdriveMax", "256"));
        assertEquals(256, config.overdriveMax());
        assertFalse(config.apply("overdriveMax", "0"));
        assertFalse(config.apply("overdriveMax", "100001"));
        assertTrue(config.apply("overdriveRampSeconds", "0"));
        assertEquals(0, config.overdriveRampSeconds());
        assertTrue(config.apply("overdriveCost3", "9"));
        assertEquals(9, config.overdriveCost(3));
        assertFalse(config.apply("overdriveCost3", "-1"));
        assertTrue(config.apply("breakBlocksSingularity", "64"));
        assertEquals(64, config.breakBlocks(5));
        assertFalse(config.apply("breakBlocksSingularity", "0"));
        assertTrue(config.apply("breakTicksBasic", "1200"));
        assertEquals(1200, config.breakTicks(0));
        assertFalse(config.apply("breakTicksBasic", "1201"));
        assertEquals("breakBlocksSingularity = 64", config.show("breakBlocksSingularity"));
        assertEquals("breakTicksBasic = 1200", config.show("breakTicksBasic"));
        assertEquals("overdriveRampSeconds = 0", config.show("overdriveRampSeconds"));
        assertEquals("overdriveCost3 = 9", config.show("overdriveCost3"));

        Properties properties = new Properties();
        config.save(properties);
        ControllerConfig loaded = ControllerConfig.load(properties);
        assertEquals(256, loaded.overdriveMax());
        assertEquals(64, loaded.breakBlocks(5));
        assertEquals(1200, loaded.breakTicks(0));
        assertEquals(9, loaded.overdriveCost(3));
        assertTrue(loaded.overdrive());

        String[] names = ControllerCommandLogic.names();
        List<String> list = Arrays.asList(names);
        for (String name : new String[] { "overdrive", "overdriveMax", "overdriveRampSeconds", "overdriveCost1",
            "overdriveCost4", "breakBlocksBasic", "breakBlocksSingularity", "breakTicksBasic",
            "breakTicksSingularity" }) {
            assertTrue(list.contains(name), name);
        }
        assertEquals("1-1024", ControllerCommandLogic.range("breakBlocksBlueGiant"));
        assertEquals("1-1200", ControllerCommandLogic.range("breakTicksBlueGiant"));
        assertEquals("1-100000", ControllerCommandLogic.range("overdriveMax"));
        assertEquals("0-3600", ControllerCommandLogic.range("overdriveRampSeconds"));
        assertEquals("0-10000", ControllerCommandLogic.range("overdriveCost4"));
        assertEquals(null, ControllerCommandLogic.range("overdrive"));
        ControllerCommandLogic.Result result = ControllerCommandLogic
            .handle(config, new String[] { "breakBlocksRedDwarf", "12" }, true);
        assertNotNull(result);
        assertEquals("breakBlocksRedDwarf = 12", result.message());
        assertFalse(
            ControllerCommandLogic.handle(config, new String[] { "breakBlocksRedDwarf", "0" }, true)
                .ok());
    }

    @Test
    void menuTogglesFiltersAndTransfersToolSafely() {
        BreakingTestWorld world = BreakingTestWorld.create();
        TileEntityBreakingCalculator tile = new TileEntityBreakingCalculator(SccTier.BASIC);
        world.putTile(0, 64, 0, BreakingBlocks.basic(), 0, tile);
        BreakingHarvester player = BreakingHarvester.create(world);
        player.setPosition(0.5D, 64.5D, 0.5D);
        BreakingCalculatorMenu menu = new BreakingCalculatorMenu(player, world, 0, 64, 0);
        assertTrue(menu.canInteractWith(player));
        assertEquals(1 + 36, menu.inventorySlots.size());
        assertEquals(BreakingCalculatorMenu.TOOL_X, menu.getSlot(0).xDisplayPosition);
        assertEquals(BreakingCalculatorMenu.TOOL_Y, menu.getSlot(0).yDisplayPosition);
        assertEquals(BreakingCalculatorMenu.INV_Y, menu.getSlot(1).yDisplayPosition);
        assertEquals(BreakingCalculatorMenu.HOTBAR_Y, menu.getSlot(28).yDisplayPosition);
        assertEquals(
            1,
            menu.getSlot(0)
                .getSlotStackLimit());

        // Non-block shift-click moves exactly one item into the tool slot.
        player.inventory.mainInventory[9] = BreakingTestSupport.stack(BreakingTestSupport.COBBLE, 5);
        ItemStack before = player.inventory.mainInventory[9].copy();
        assertNotNull(menu.transferStackInSlot(player, 1));
        assertEquals(1, tile.getStackInSlot(0).stackSize);
        assertEquals(4, player.inventory.mainInventory[9].stackSize);
        assertEquals(5, before.stackSize);

        // Block shift-click adds a filter and never consumes or moves the stack.
        tile.setInventorySlotContents(0, null);
        player.inventory.mainInventory[10] = BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 3);
        menu.transferStackInSlot(player, 2);
        assertNotNull(tile.filterEntry(0));
        assertEquals(3, player.inventory.mainInventory[10].stackSize);
        assertTrue(tile.getStackInSlot(0) == null);

        // Shift-clicking the tool out moves it back to the player inventory.
        tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        menu.transferStackInSlot(player, 0);
        assertTrue(tile.getStackInSlot(0) == null);
    }

    @Test
    void actionAndSyncMessagesRoundTripAndValidateServerValues() {
        BreakingTestWorld world = BreakingTestWorld.create();
        TileEntityBreakingCalculator tile = new TileEntityBreakingCalculator(SccTier.BASIC);
        world.putTile(0, 64, 0, BreakingBlocks.basic(), 0, tile);
        BreakingHarvester player = BreakingHarvester.create(world);
        player.setPosition(0.5D, 64.5D, 0.5D);

        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        BreakingActionMessage action = new BreakingActionMessage(
            0,
            64,
            0,
            BreakingActionMessage.SET_FILTER,
            0,
            BreakingFilters.entryForStack(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1)));
        action.toBytes(buf);
        BreakingActionMessage decoded = new BreakingActionMessage();
        decoded.fromBytes(buf);
        assertTrue(decoded.isValid());
        assertEquals(BreakingActionMessage.SET_FILTER, decoded.action());
        assertTrue(BreakingActionMessage.applyOnServer(decoded, player, tile));
        assertNotNull(tile.filterEntry(0));
        assertEquals(
            "working".equals(tile.status()) || tile.status()
                .isEmpty(),
            true);

        // Invalid non-block filter is rejected.
        BreakingActionMessage invalid = new BreakingActionMessage(
            0,
            64,
            0,
            BreakingActionMessage.SET_FILTER,
            1,
            BreakingFilters.entryForStack(BreakingTestSupport.stack(BreakingTestSupport.DIRT_ITEM, 1))
                .replace("breaking_test:dirt", "breaking_test:cobble"));
        assertFalse(BreakingActionMessage.applyOnServer(invalid, player, tile));
        assertEquals(null, tile.filterEntry(1));
        assertFalse(
            new BreakingActionMessage(0, 64, 0, BreakingActionMessage.TOGGLE_OVERDRIVE, 0, "").applyTo(tile, player));
        assertTrue(
            new BreakingActionMessage(0, 64, 0, BreakingActionMessage.CYCLE_REDSTONE, 0, "").applyTo(tile, player));
        assertEquals(1, tile.redstone());
        assertTrue(
            new BreakingActionMessage(0, 64, 0, BreakingActionMessage.TOGGLE_KEEP_TOOL, 0, "").applyTo(tile, player));
        assertFalse(tile.keepTool());

        NBTTagCompound sync = tile.syncTag();
        io.netty.buffer.ByteBuf syncBuf = io.netty.buffer.Unpooled.buffer();
        BreakingSyncMessage syncMessage = new BreakingSyncMessage(0, 0, 64, 0, sync);
        syncMessage.toBytes(syncBuf);
        BreakingSyncMessage decodedSync = new BreakingSyncMessage();
        decodedSync.fromBytes(syncBuf);
        assertTrue(decodedSync.isValid());
        BreakingClientState.clear();
        BreakingClientState.put(decodedSync);
        BreakingClientState.Snapshot snapshot = BreakingClientState.get(world, 0, 64, 0);
        assertNotNull(snapshot);
        assertEquals(1, snapshot.redstone());
        assertFalse(snapshot.keepTool());
        assertEquals(tile.filterEntry(0), snapshot.filter(0));
        assertTrue(snapshot.toolWears());
        assertEquals(0, snapshot.bonusFortune());
        assertFalse(snapshot.overdriveVisible());
        BreakingClientState.clear();
    }

    @Test
    void overdriveStateAndChrononCacheReset() {
        BreakingChronon.reset();
        assertFalse(BreakingChronon.obtainable());
        assertNotNull(BreakingChronon.key());
        assertEquals(4, BreakingOverdrive.STEPS);
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setOverdrive(false);
        ControllerConfig.setGlobal(config);
        assertFalse(BreakingOverdrive.available(BreakingGrade.SINGULARITY));
        config.setOverdrive(true);
        config.setOverdriveMax(8);
        assertFalse(
            BreakingOverdrive.available(BreakingGrade.SINGULARITY),
            "max must exceed the singularities' base rate of 32 blocks/s");
        config.setOverdriveMax(128);
        config.setOverdriveRampSeconds(0);
        assertEquals(0, BreakingOverdrive.rampTicks());
        assertTrue(BreakingOverdrive.available(BreakingGrade.SINGULARITY));
        assertEquals(32.0D, BreakingGrade.SINGULARITY.blocksPerSecond(), 1.0E-9D);
        double previous = BreakingOverdrive.rate(BreakingGrade.SINGULARITY, 0);
        for (int step = 1; step <= 4; step++) {
            double now = BreakingOverdrive.rate(BreakingGrade.SINGULARITY, step);
            assertTrue(now > previous, "step " + step);
            previous = now;
        }
        assertEquals(128.0D, previous, 1.0E-9D);
        assertEquals(0, BreakingOverdrive.cost(0));
        assertEquals(1, BreakingOverdrive.cost(1));
        assertEquals(8, BreakingOverdrive.cost(4));
        assertEquals(8, BreakingOverdrive.cost(99));
    }

    private static void assertArrayEqualsInt(int[] expected, int[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], "index " + i);
        }
    }
}
