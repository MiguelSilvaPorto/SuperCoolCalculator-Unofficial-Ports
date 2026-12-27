package io.github.miguelsilvaporto.sccport.distributor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraftforge.common.config.Configuration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.parts.ItemNetworkTool;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class DistributorContentTest {

    @BeforeAll
    static void tileMapping() {
        TileEntity.addMapping(TileEntityStellarDistributor.class, "scc_distributor:stellar_distributor_test");
        registerItem(TierItems.RANGE_UPGRADE, "scc_test:range_upgrade");
        registerItem(DistributorItems.FE_MODULE, "scc_test:fe_module");
        registerItem(DistributorItems.CHARGING_MODULE, "scc_test:charging_module");
    }

    private static int nextItemId = 29001;

    private static void registerItem(Item item, String name) {
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Map<String, Item> objects = (java.util.Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, nextItemId++);
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item " + name, e);
        }
    }

    @AfterEach
    void resetRules() {
        DistributorConfig.resetForTests();
    }

    @Test
    void blocksItemsAndIntegrationHooksCoverAllSixTiers() {
        for (SccTier tier : SccTier.values()) {
            BlockStellarDistributor block = DistributorBlocks.block(tier);
            assertNotNull(block);
            assertEquals(tier, block.tier());
            assertEquals("tile." + BlockStellarDistributor.blockName(tier), block.getUnlocalizedName());
            Item item = DistributorBlocks.item(tier);
            assertNotNull(item);
            assertTrue(item instanceof ItemBlock);
            assertSame(block, ((ItemBlock) item).field_150939_a);
            assertEquals(0, item.getMetadata(1), "active metadata must never leak into item damage");
            assertTrue(NetworkBlocks.isNetworkBlock(block));
            assertEquals(2.0F, block.getBlockHardness(null, 0, 0, 0));
            assertFalse(block.isOpaqueCube());
            assertFalse(block.renderAsNormalBlock());
            assertEquals(3, block.getLightValue());
        }
        assertFalse(DistributorBlocks.block(SccTier.BASIC) == DistributorBlocks.block(SccTier.RED_DWARF));
        assertEquals(400, ControllerHooks.rawCost(DistributorBlocks.block(SccTier.BASIC)));
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.BASIC);
        assertEquals(400, ControllerHooks.rawCost(DistributorBlocks.block(SccTier.BASIC), tile));

        ItemStack tooltip = new ItemStack(DistributorBlocks.item(SccTier.RED_DWARF), 1);
        List<String> lines = new ArrayList<String>();
        ((ItemStellarDistributor) DistributorBlocks.item(SccTier.RED_DWARF))
            .addInformation(tooltip, null, lines, false);
        assertFalse(lines.isEmpty());
    }

    @Test
    void moduleSlotsOnlyAcceptTheirModuleAndRespectStackLimits() {
        assertTrue(TileEntityStellarDistributor.fits(0, new ItemStack(TierItems.RANGE_UPGRADE, 1)));
        assertTrue(TileEntityStellarDistributor.fits(0, new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1)));
        assertTrue(TileEntityStellarDistributor.fits(0, new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1)));
        assertFalse(TileEntityStellarDistributor.fits(0, new ItemStack(DistributorItems.FE_MODULE, 1)));
        assertFalse(TileEntityStellarDistributor.fits(0, new ItemStack(TierItems.OMNI_MINING_UPGRADE, 1)));
        assertTrue(TileEntityStellarDistributor.fits(1, new ItemStack(DistributorItems.FE_MODULE, 1)));
        assertTrue(TileEntityStellarDistributor.fits(2, new ItemStack(DistributorItems.SOURCE_MODULE, 1)));
        assertTrue(TileEntityStellarDistributor.fits(3, new ItemStack(DistributorItems.CHARGING_MODULE, 1)));
        assertFalse(TileEntityStellarDistributor.fits(1, new ItemStack(DistributorItems.SOURCE_MODULE, 1)));
        assertFalse(TileEntityStellarDistributor.fits(2, new ItemStack(DistributorItems.CHARGING_MODULE, 1)));
        assertFalse(TileEntityStellarDistributor.fits(4, new ItemStack(DistributorItems.FE_MODULE, 1)));
        assertFalse(TileEntityStellarDistributor.fits(1, null));
        assertEquals(8, TileEntityStellarDistributor.slotLimit(0));
        assertEquals(1, TileEntityStellarDistributor.slotLimit(1));
        assertEquals(1, TileEntityStellarDistributor.slotLimit(3));
        assertEquals(16, DistributorItems.FE_MODULE.getItemStackLimit());
        assertEquals(DistributorModuleItem.Kind.FE, DistributorItems.FE_MODULE.kind());
    }

    @Test
    void rangeUpgradesAndNbtRoundTripPreserveTierModulesLinksAndOrder() {
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.SINGULARITY);
        assertEquals(16, tile.range());
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 5));
        assertEquals(160, tile.range());
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 8));
        assertEquals(256, tile.range());
        tile.setInventorySlotContents(0, new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1));
        assertEquals(-1, tile.range());
        tile.setInventorySlotContents(0, new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1));
        assertEquals(-2, tile.range());
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 3));
        tile.setInventorySlotContents(1, new ItemStack(DistributorItems.FE_MODULE, 1));
        tile.setInventorySlotContents(3, new ItemStack(DistributorItems.CHARGING_MODULE, 1));
        tile.toggleLinkedMode();
        tile.setIncludeBatteries(true);
        tile.cycleReserve();
        tile.cycleReserve();
        assertEquals(25, tile.reserve());
        tile.addLink(new DistributorPos(0, 3, 64, 5));
        tile.addLink(new DistributorPos(-1, 7, 65, 9));
        tile.addLink(new DistributorPos(0, 3, 64, 5));
        tile.toggleExcluded(new DistributorPos(0, 8, 64, 1));
        assertEquals(2, tile.linkCount());
        assertEquals(1, tile.excludedCount());

        NBTTagCompound saved = new NBTTagCompound();
        tile.writeToNBT(saved);
        assertEquals(SccTier.SINGULARITY.id(), saved.getString("Tier"));

        TileEntityStellarDistributor loaded = new TileEntityStellarDistributor();
        assertEquals(SccTier.BASIC, loaded.tier());
        loaded.readFromNBT(saved);
        assertEquals(SccTier.SINGULARITY, loaded.tier(), "tier must be read before any content");
        assertEquals(96, loaded.range());
        assertTrue(loaded.linkedMode());
        assertTrue(loaded.includeBatteries());
        assertEquals(25, loaded.reserve());
        assertEquals(3, loaded.getStackInSlot(0).stackSize);
        assertEquals(
            TierItems.RANGE_UPGRADE,
            loaded.getStackInSlot(0)
                .getItem());
        assertEquals(
            DistributorItems.FE_MODULE,
            loaded.getStackInSlot(1)
                .getItem());
        assertEquals(
            DistributorItems.CHARGING_MODULE,
            loaded.getStackInSlot(3)
                .getItem());
        assertNull(loaded.getStackInSlot(2));
        List<DistributorPos> links = new ArrayList<DistributorPos>(loaded.links());
        assertEquals(new DistributorPos(0, 3, 64, 5), links.get(0));
        assertEquals(new DistributorPos(-1, 7, 65, 9), links.get(1));
        assertTrue(loaded.isExcluded(new DistributorPos(0, 8, 64, 1)));
        assertFalse(loaded.isExcluded(new DistributorPos(0, 9, 64, 1)));

        // Lifecycle hooks never query the world before blockExists (they do not query it at all).
        loaded.validate();
        loaded.onChunkUnload();
        loaded.invalidate();
        assertTrue(
            loaded.shown()
                .isEmpty());
    }

    @Test
    void containerShiftClickMovesModulesWithoutLosingStacks() {
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.BASIC);
        InventoryPlayer inv = new InventoryPlayer(null);
        DistributorContainer container = new DistributorContainer(inv, tile);
        inv.mainInventory[0] = new ItemStack(DistributorItems.FE_MODULE, 10);
        ItemStack moved = container.transferStackInSlot(null, 31);
        assertNotNull(moved);
        assertEquals(1, tile.module(1).stackSize, "module slots hold one");
        assertEquals(9, inv.mainInventory[0].stackSize, "the rest stays in the inventory");

        inv.mainInventory[1] = new ItemStack(TierItems.RANGE_UPGRADE, 10);
        assertNotNull(container.transferStackInSlot(null, 32));
        assertEquals(8, tile.module(0).stackSize, "range slot holds up to eight");
        assertEquals(2, inv.mainInventory[1].stackSize);
        assertNull(container.transferStackInSlot(null, 32), "full range slot refuses the rest");
        assertEquals(2, inv.mainInventory[1].stackSize, "nothing lost on a refused move");

        inv.mainInventory[2] = new ItemStack(DistributorItems.CHARGING_MODULE, 2);
        assertNotNull(container.transferStackInSlot(null, 33));
        assertEquals(1, tile.module(3).stackSize);
        assertEquals(1, inv.mainInventory[2].stackSize);

        inv.mainInventory[3] = new ItemStack(new Item(), 1);
        assertNull(container.transferStackInSlot(null, 34), "wrong item cannot enter a module slot");
        assertEquals(1, inv.mainInventory[3].stackSize);
        assertEquals(4 + 36, container.inventorySlots.size());
        assertTrue(container.isFor(0, 0, 0));
    }

    @Test
    void breakingTheBlockDropsEveryModuleAndTheBlockItself() {
        DistributorTestWorld world = DistributorTestWorld.create();
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.YELLOW_STAR);
        BlockStellarDistributor block = DistributorBlocks.block(SccTier.YELLOW_STAR);
        world.putTile(2, 64, 3, block, BlockStellarDistributor.META_ACTIVE, tile);
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 6));
        tile.setInventorySlotContents(1, new ItemStack(DistributorItems.FE_MODULE, 1));
        tile.setInventorySlotContents(3, new ItemStack(DistributorItems.CHARGING_MODULE, 1));
        block.breakBlock(world, 2, 64, 3, block, BlockStellarDistributor.META_ACTIVE);
        assertEquals(3, world.spawned.size(), "three non-empty module stacks drop");
        List<Integer> counts = new ArrayList<Integer>();
        List<Item> items = new ArrayList<Item>();
        for (Object each : world.spawned) {
            EntityItem entity = (EntityItem) each;
            items.add(
                entity.getEntityItem()
                    .getItem());
            counts.add(Integer.valueOf(entity.getEntityItem().stackSize));
        }
        assertTrue(items.contains(TierItems.RANGE_UPGRADE));
        assertTrue(items.contains(DistributorItems.FE_MODULE));
        assertTrue(items.contains(DistributorItems.CHARGING_MODULE));
        assertTrue(counts.contains(Integer.valueOf(6)));
        assertNull(tile.module(0));
        assertNull(tile.module(1));
        assertNull(world.getTileEntity(2, 64, 3), "the tile entity is removed by breakBlock");
        List<ItemStack> drops = block.getDrops(world, 2, 64, 3, BlockStellarDistributor.META_ACTIVE, 0);
        assertEquals(1, drops.size());
        assertEquals(
            0,
            drops.get(0)
                .getItemDamage(),
            "active metadata does not damage the dropped item");
        assertEquals(
            block,
            ((ItemBlock) drops.get(0)
                .getItem()).field_150939_a);
    }

    @Test
    void configLoadsBalanceLossesAndRulesAndSavesWindowRuleChanges(@TempDir Path dir) throws Exception {
        java.lang.reflect.Field homeField = cpw.mods.fml.relauncher.FMLInjectionData.class
            .getDeclaredField("minecraftHome");
        homeField.setAccessible(true);
        Object oldHome = homeField.get(null);
        homeField.set(null, dir.toFile());
        try {
            runConfigRulesTest(dir);
        } finally {
            homeField.set(null, oldHome);
        }
    }

    private void runConfigRulesTest(Path dir) {
        File file = dir.resolve("scc_distributor.cfg")
            .toFile();
        Configuration config = new Configuration(file);
        config.load();
        config.get("distributor", "distRateBasic", 2000)
            .set(1234);
        config.get("distributor", "distTargetsBasic", 16)
            .set(5);
        config.get("distributor", "distBaseCost", 400)
            .set(450);
        config.get("distributor", "distTargetCost", 10)
            .set(20);
        config.get("distributor", "distLossFree", 16)
            .set(4);
        config.get("distributor", "distLossStep", 16)
            .set(2);
        config.get("distributor", "distLossMax", 10)
            .set(30);
        config.get("distributor", "distInfiniteLoss", 15)
            .set(12);
        config.get("distributor", "distDimensionalLoss", 25)
            .set(40);
        config.get("classify", "rules", new String[0])
            .set(
                new String[] { "mod:gregtech=always battery", "block:thermalexpansion:cell:0=always machine",
                    "block:tile.geothermal:0=never", "mod:auto_mod=auto" });
        config.save();

        DistributorConfig.load(file);
        assertEquals(1234L, DistributorConfig.rate(SccTier.BASIC));
        assertEquals(8000L, DistributorConfig.rate(SccTier.RED_DWARF));
        assertEquals(5, DistributorConfig.maxTargets(SccTier.BASIC));
        assertEquals(450, DistributorConfig.baseCost());
        assertEquals(20, DistributorConfig.targetCost());
        assertEquals(4, DistributorConfig.lossFree());
        assertEquals(2, DistributorConfig.lossStep());
        assertEquals(30, DistributorConfig.lossMax());
        assertEquals(12, DistributorConfig.infiniteLoss());
        assertEquals(40, DistributorConfig.dimensionalLoss());
        EnergyPolicy policy = DistributorConfig.policy();
        assertEquals(EnergyPolicy.ClassRule.BATTERY, policy.classRule("block:other:0", "type:other", "gregtech"));
        assertEquals(
            EnergyPolicy.ClassRule.MACHINE,
            policy.classRule("block:thermalexpansion:cell:0", "type:cell", "thermalexpansion"));
        assertEquals(EnergyPolicy.ClassRule.NEVER, policy.classRule("block:tile.geothermal:0", "type:g", "thermal"));
        assertEquals(EnergyPolicy.ClassRule.AUTO, policy.classRule("block:x:0", "type:x", "auto_mod"));

        assertEquals("always machine", DistributorConfig.currentBlockRuleText("block:thermalexpansion:cell:0"));
        assertEquals("always battery", DistributorConfig.currentModRuleText("gregtech"));

        assertEquals(
            "always machine",
            DistributorConfig.ruleText(DistributorConfig.cycleBlockRule("block:test:block:1")));
        assertEquals(
            "always battery",
            DistributorConfig.ruleText(DistributorConfig.cycleBlockRule("block:test:block:1")));
        assertEquals("never", DistributorConfig.ruleText(DistributorConfig.cycleBlockRule("block:test:block:1")));
        assertEquals("auto", DistributorConfig.ruleText(DistributorConfig.cycleBlockRule("block:test:block:1")));
        assertEquals("always machine", DistributorConfig.ruleText(DistributorConfig.cycleModRule("mod:my_mod")));
        assertTrue(
            DistributorConfig.exportedRules()
                .containsKey("mod:my_mod"));
        DistributorConfig.saveRules();

        DistributorConfig.resetForTests();
        assertEquals(2000L, DistributorConfig.rate(SccTier.BASIC));
        DistributorConfig.load(file);
        assertEquals(
            EnergyPolicy.ClassRule.MACHINE,
            DistributorConfig.policy()
                .classRule("block:other:0", "type:other", "my_mod"),
            "window rule changes persist in the config file");
        assertEquals("always machine", DistributorConfig.currentModRuleText("my_mod"));
        assertEquals("always battery", DistributorConfig.currentModRuleText("gregtech"));
    }

    @Test
    void recipesCoverDistributorModulesAndStarForgeTiers() {
        Item antenna = new Item();
        Item energy = new Item();
        List<DistributorRecipes.Definition> defs = DistributorRecipes.definitions(antenna, energy);
        assertEquals(3, defs.size(), "base distributor, FE module and Charging module; Source needs Ars");
        DistributorRecipes.Definition base = byId(defs, "stellar_distributor");
        DistributorRecipes.Definition fe = byId(defs, "fe_module");
        DistributorRecipes.Definition charging = byId(defs, "charging_module");
        assertNotNull(base);
        assertNotNull(fe);
        assertNotNull(charging);
        assertEquals(Arrays.asList(" A ", "RSR", "IGI"), base.pattern);
        assertEquals(antenna, base.key.get('A').item);
        assertEquals(energy, base.key.get('S').item);
        assertEquals(Arrays.asList("IGI", "RBR", "IGI"), fe.pattern);
        assertEquals(Arrays.asList("IGI", "LBL", "IGI"), charging.pattern);
        assertEquals("ingotCopper", charging.key.get('L').ore);
        assertSame(DistributorItems.FE_MODULE, fe.output.getItem());
        assertSame(DistributorItems.CHARGING_MODULE, charging.output.getItem());
        assertSame(DistributorBlocks.item(SccTier.BASIC), base.output.getItem());
        assertNull(byId(defs, "source_module"));

        // Current definitions can be built before Forge registration; missing ingredients are skipped.
        assertNotNull(DistributorRecipes.currentDefinitions());

        ForgeRecipes.resetForgeCache();
        SccTier[] targets = { SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY };
        SccTier[] inputs = { SccTier.BASIC, SccTier.RED_DWARF, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT,
            SccTier.NEUTRON_STAR };
        Item[] matters = { ForgeMaterials.RED_DWARF_EMBER, ForgeMaterials.SUN_CORE, ForgeMaterials.BLUE_PLASMA,
            ForgeMaterials.NEUTRONIUM, ForgeMaterials.DARK_MATTER };
        int[] counts = { 2, 2, 2, 2, 4 };
        long[] energies = { 20000L, 80000L, 320000L, 1280000L, 5120000L };
        ForgeRecipe.Event[] events = { ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL, ForgeRecipe.Event.NORMAL,
            ForgeRecipe.Event.SUPERNOVA, ForgeRecipe.Event.COLLAPSE };
        for (int i = 0; i < targets.length; i++) {
            ForgeRecipe recipe = ForgeRecipes.byId("stellar_distributor_" + targets[i].id());
            assertNotNull(recipe, targets[i].id());
            assertEquals(1, recipe.inputCount());
            assertSame(
                DistributorBlocks.item(inputs[i]),
                recipe.input()
                    .sampleItem(),
                "tier " + targets[i].id() + " chains from " + inputs[i].id());
            assertEquals(
                "scc:stellar_distributor" + (inputs[i] == SccTier.BASIC ? "" : "_" + inputs[i].id()),
                recipe.input()
                    .label());
            assertSame(
                matters[i],
                recipe.matter()
                    .fixedItem());
            assertEquals(counts[i], recipe.matterCount());
            assertSame(
                DistributorBlocks.item(targets[i]),
                recipe.result()
                    .getItem());
            assertEquals(energies[i], recipe.energy());
            assertEquals(targets[i], recipe.tier());
            assertEquals(events[i], recipe.event());
        }
    }

    @Test
    void networkToolBindingRoundTripsAndActionMessageValidatesItsBytes() {
        ItemNetworkTool tool = new ItemNetworkTool();
        ItemStack stack = new ItemStack(tool, 1, 0);
        assertNull(tool.boundPos(stack));
        ItemNetworkTool.bind(stack, -1, 12, 64, -7);
        assertArrayEquals(new int[] { -1, 12, 64, -7 }, tool.boundPos(stack));
        List<String> tooltip = new ArrayList<String>();
        tool.addInformation(stack, null, tooltip, false);
        assertNotNull(tooltip);
        ItemNetworkTool.unbind(stack);
        assertNull(tool.boundPos(stack));
        assertNull(stack.getTagCompound());
        tool.addInformation(stack, null, new ArrayList<String>(), false);
        tool.addInformation(stack, null, null, false);

        DistributorActionMessage message = new DistributorActionMessage(1, 64, -2, 7, 123, 456);
        ByteBuf buffer = Unpooled.buffer();
        message.toBytes(buffer);
        assertEquals(21, buffer.readableBytes());
        DistributorActionMessage read = new DistributorActionMessage();
        read.fromBytes(buffer);
        assertEquals(1, read.x());
        assertEquals(64, read.y());
        assertEquals(-2, read.z());
        assertEquals(7, read.action());
        assertEquals(123, read.a());
        assertEquals(456, read.b());
        assertNull(new DistributorActionMessage.Handler().onMessage(read, null));
        ByteBuf broken = Unpooled.buffer();
        broken.writeInt(1);
        DistributorActionMessage malformed = new DistributorActionMessage();
        malformed.fromBytes(broken);
        assertNull(new DistributorActionMessage.Handler().onMessage(malformed, null));
    }

    private static DistributorRecipes.Definition byId(List<DistributorRecipes.Definition> defs, String id) {
        for (DistributorRecipes.Definition def : defs) {
            if (id.equals(def.id)) {
                return def;
            }
        }
        return null;
    }
}
