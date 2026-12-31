package io.github.miguelsilvaporto.sccport.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.parts.PartWrenchLogic;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

class FacadeTest {

    private BlockCable oldCable;
    private BlockCableCovered oldCovered;
    private BlockCableCovered oldCoveredClear;
    private FacadeItem oldFacade;
    private ControllerConfig oldConfig;
    private BlockCable cable;
    private BlockCableCovered covered;
    private FacadeItem facade;
    private Block full;
    private int nextId = 39100;

    private static final class CraftContainer extends Container {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    @BeforeEach
    void setUp() {
        oldCable = SccPort.cable;
        oldCovered = SccPort.cableCovered;
        oldCoveredClear = SccPort.cableCoveredClear;
        oldFacade = SccPort.facade;
        oldConfig = ControllerConfig.get();
        cable = new BlockCable();
        covered = new BlockCableCovered();
        facade = new FacadeItem();
        SccPort.cable = cable;
        SccPort.cableCovered = covered;
        SccPort.cableCoveredClear = new BlockCableCovered(false, 0);
        SccPort.facade = facade;
        int base = nextId;
        nextId += 10;
        full = new SecurityTestSupport.TestBlock(Material.rock).withBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        full.setBlockName("facade_test_full");
        SecurityTestSupport.registerBlock(full, "scc_facade_test:full_" + base, base);
        SecurityTestSupport.registerBlock(cable, "scc_facade_test:cable_" + base, base + 1);
        SecurityTestSupport.registerItem(new ItemBlock(cable), "scc_facade_test:cable_item_" + base, base + 1);
        SecurityTestSupport.registerBlock(covered, "scc_facade_test:covered_" + base, base + 2);
    }

    @AfterEach
    void tearDown() {
        SccPort.cable = oldCable;
        SccPort.cableCovered = oldCovered;
        SccPort.cableCoveredClear = oldCoveredClear;
        SccPort.facade = oldFacade;
        ControllerConfig.setGlobal(oldConfig);
    }

    @Test
    void coverableRuleAcceptsOnlyPlainFullBlocks() {
        assertTrue(FacadeBlocks.canCover(full, 0));
        Block slab = new SecurityTestSupport.TestBlock(Material.rock).withBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
        assertFalse(FacadeBlocks.canCover(slab, 0));
        assertFalse(FacadeBlocks.canCover(new SecurityTestSupport.TestBlock(Material.air), 0));
        assertFalse(FacadeBlocks.canCover(new SecurityTestSupport.TestBlock(Material.water), 0));
        assertFalse(FacadeBlocks.canCover(cable, 0));
        Block tileByMeta = new SecurityTestSupport.TestBlock(Material.rock) {

            @Override
            public boolean hasTileEntity(int metadata) {
                return metadata == 2;
            }
        };
        assertTrue(FacadeBlocks.canCover(tileByMeta, 0));
        assertFalse(FacadeBlocks.canCover(tileByMeta, 2));
        assertFalse(FacadeBlocks.canCover(null, 0));
    }

    @Test
    void facadeItemStoresBlockAndMetadataInNbtAndRoundTripsTheCableTile() {
        ItemStack blank = new ItemStack(facade, 1, 0);
        assertTrue(FacadeItem.isBlank(blank));
        assertNull(FacadeItem.lookOf(blank));

        ItemStack stamped = FacadeItem.of(full, 5);
        assertFalse(FacadeItem.isBlank(stamped));
        FacadeLook look = FacadeItem.lookOf(stamped);
        assertNotNull(look);
        assertEquals(full, look.block());
        assertEquals(5, look.meta());
        assertEquals(
            FacadeBlocks.nameOf(full),
            stamped.getTagCompound()
                .getString(FacadeItem.TAG_BLOCK));
        assertEquals(
            5,
            stamped.getTagCompound()
                .getInteger(FacadeItem.TAG_META));

        ItemStack invalidName = new ItemStack(facade, 1, 0);
        NBTTagCompound bad = new NBTTagCompound();
        bad.setString(FacadeItem.TAG_BLOCK, "missing:not_here");
        invalidName.setTagCompound(bad);
        assertTrue(FacadeItem.isBlank(invalidName));
        assertNull(FacadeItem.lookOf(invalidName));

        TileEntityCable tile = new TileEntityCable(true);
        assertTrue(tile.setFacade(full, 7));
        assertTrue(tile.hasFacade());
        assertEquals(full, tile.facadeBlock());
        assertEquals(7, tile.facadeMeta());
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeState(tag);
        TileEntityCable read = new TileEntityCable(false);
        read.readState(tag);
        assertTrue(read.hasFacade());
        assertEquals(full, read.facadeBlock());
        assertEquals(7, read.facadeMeta());

        tile.clearFacade();
        assertFalse(tile.hasFacade());
        assertNull(tile.facadeBlock());
        assertEquals(0, tile.facadeMeta());
    }

    @Test
    void crossAndStampRecipesProduceTheExpectedFacadeAndRejectBadGrids() {
        Item nugget = new Item();
        SecurityTestSupport.registerItem(nugget, "minecraft:iron_ingot", 39200 + nextId % 1000);
        // The fallback path in FacadeRecipe also checks the registry name, so any id works.
        InventoryCrafting blankGrid = new InventoryCrafting(new CraftContainer(), 3, 3);
        for (int edge : new int[] { 1, 3, 5, 7 }) {
            blankGrid.setInventorySlotContents(edge, new ItemStack(nugget, 1, 0));
        }
        ItemStack blankResult = FacadeRecipe.fromCross(blankGrid);
        assertNotNull(blankResult);
        assertEquals(facade, blankResult.getItem());
        assertEquals(4, blankResult.stackSize);
        assertFalse(blankResult.hasTagCompound());

        InventoryCrafting fullGrid = new InventoryCrafting(new CraftContainer(), 3, 3);
        for (int edge : new int[] { 1, 3, 5, 7 }) {
            fullGrid.setInventorySlotContents(edge, new ItemStack(nugget, 1, 0));
        }
        fullGrid.setInventorySlotContents(4, new ItemStack(new ItemBlock(full), 1, 5));
        ItemStack fullResult = FacadeRecipe.fromCross(fullGrid);
        assertNotNull(fullResult);
        assertEquals(facade, fullResult.getItem());
        assertEquals(4, fullResult.stackSize);
        assertEquals(
            5,
            fullResult.getTagCompound()
                .getInteger(FacadeItem.TAG_META));

        InventoryCrafting cornerGrid = new InventoryCrafting(new CraftContainer(), 3, 3);
        for (int edge : new int[] { 1, 3, 5, 7 }) {
            cornerGrid.setInventorySlotContents(edge, new ItemStack(nugget, 1, 0));
        }
        cornerGrid.setInventorySlotContents(0, new ItemStack(new ItemBlock(full), 1, 0));
        assertNull(FacadeRecipe.fromCross(cornerGrid));

        InventoryCrafting badEdge = new InventoryCrafting(new CraftContainer(), 3, 3);
        badEdge.setInventorySlotContents(1, new ItemStack(new Item(), 1, 0));
        assertNull(FacadeRecipe.fromCross(badEdge));

        InventoryCrafting stamp = new InventoryCrafting(new CraftContainer(), 2, 2);
        stamp.setInventorySlotContents(0, new ItemStack(facade, 1, 0));
        stamp.setInventorySlotContents(3, new ItemStack(new ItemBlock(full), 1, 3));
        ItemStack stamped = FacadeRecipe.fromStamp(stamp);
        assertNotNull(stamped);
        assertEquals(facade, stamped.getItem());
        assertEquals(1, stamped.stackSize);
        assertEquals(
            3,
            stamped.getTagCompound()
                .getInteger(FacadeItem.TAG_META));

        InventoryCrafting restamp = new InventoryCrafting(new CraftContainer(), 3, 3);
        restamp.setInventorySlotContents(0, FacadeItem.of(full, 1));
        restamp.setInventorySlotContents(4, new ItemStack(new ItemBlock(full), 1, 2));
        assertNull(FacadeRecipe.fromStamp(restamp), "a stamped facade must not be repainted");
        InventoryCrafting doubleFacade = new InventoryCrafting(new CraftContainer(), 3, 3);
        doubleFacade.setInventorySlotContents(0, new ItemStack(facade, 1, 0));
        doubleFacade.setInventorySlotContents(1, new ItemStack(facade, 1, 0));
        doubleFacade.setInventorySlotContents(2, new ItemStack(new ItemBlock(full), 1, 0));
        assertNull(FacadeRecipe.fromStamp(doubleFacade));

        assertEquals(9, new FacadeRecipe().getRecipeSize());
        assertEquals(4, new FacadeRecipe().getRecipeOutput().stackSize);
    }

    @Test
    void coveredSwapKeepsTheTileAndDropsTheFacadeExactlyOnce() {
        FakeWorld world = FakeWorld.create();
        TileEntityCable tile = new TileEntityCable(true);
        world.put(0, 64, 0, cable, BlockCable.META_CABLE, tile);
        assertTrue(tile.setFacade(full, 4));
        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, true));
        assertEquals(covered, world.getBlock(0, 64, 0));
        assertTrue(world.getTileEntity(0, 64, 0) == tile, "the cable tile must survive the block swap");
        assertTrue(tile.hasFacade());

        ArrayList<ItemStack> drops = cable.getDrops(world, 0, 64, 0, world.getBlockMetadata(0, 64, 0), 0);
        assertEquals(2, drops.size());
        assertEquals(
            cable,
            ((ItemBlock) drops.get(0)
                .getItem()).field_150939_a);
        assertEquals(
            facade,
            drops.get(1)
                .getItem());
        FacadeLook look = FacadeItem.lookOf(drops.get(1));
        assertNotNull(look);
        assertEquals(full, look.block());
        assertEquals(4, look.meta());

        assertTrue(BlockCable.applyCovered(world, 0, 64, 0, false));
        assertEquals(cable, world.getBlock(0, 64, 0));
        assertTrue(world.getTileEntity(0, 64, 0) == tile);
    }

    @Test
    void applyingAndWrenchRemovingABlankOrStampedFacadeConservesTheItem() {
        FakeWorld world = FakeWorld.create();
        TileEntityCable tile = new TileEntityCable(true);
        world.put(0, 64, 0, cable, BlockCable.META_CABLE, tile);
        FakePlayer player = FakePlayer.create(world, "Builder", "00000000-0000-0000-0000-000000000001", false);
        ItemStack stamped = FacadeItem.of(full, 2);
        player.inventory.mainInventory[0] = stamped;
        player.inventory.currentItem = 0;

        assertTrue(facade.onItemUse(stamped, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(covered, world.getBlock(0, 64, 0));
        assertTrue(tile.hasFacade());
        assertEquals(2, tile.facadeMeta());
        assertTrue(stamped.stackSize == 0 || player.inventory.mainInventory[0] == null);
        assertTrue(player.actionBars.contains("scc.msg.facade.on"));
        assertTrue(player.messages.isEmpty(), "facade messages belong above the hotbar, not in chat");

        // A second facade is refused before anything is consumed.
        ItemStack second = FacadeItem.of(full, 2);
        assertFalse(facade.onItemUse(second, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(1, second.stackSize);
        assertTrue(player.actionBars.contains("scc.msg.facade.already"));
        assertTrue(player.messages.isEmpty());

        ConnectorState part = new ConnectorState();
        tile.addPart(2, part);
        tile.addPanel(1, new TerminalPanelState(false));
        assertTrue(PartWrenchLogic.dismantle(world, 0, 64, 0, player));
        assertEquals(cable, world.getBlock(0, 64, 0), "removing a facade keeps the cable block");
        assertFalse(tile.hasFacade(), "the facade is cleared");
        assertNotNull(tile.getPart(2), "parts stay when only the facade is removed");
        assertNotNull(tile.getPanel(1), "panels stay when only the facade is removed");
        List<ItemStack> received = new ArrayList<ItemStack>();
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() != null) {
                received.add(stack);
            }
        }
        received.addAll(player.dropped);
        int facadeCount = 0;
        for (ItemStack stack : received) {
            if (stack.getItem() instanceof FacadeItem) {
                facadeCount += stack.stackSize;
                assertEquals(
                    2,
                    stack.getTagCompound()
                        .getInteger(FacadeItem.TAG_META));
            }
        }
        assertEquals(1, facadeCount, "the removed facade must be returned exactly once");
        assertTrue(player.actionBars.contains("scc.msg.wrench.facade"));
        assertTrue(player.messages.isEmpty());
    }

    @Test
    void facadeApplicationUsesTheBuildRightWhenSecurityIsOn() {
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        FakeWorld world = FakeWorld.create();
        TileEntityCable cableTile = new TileEntityCable(true);
        world.put(0, 64, 0, cable, BlockCable.META_CABLE, cableTile);
        BlockCalculatorController controllerBlock = new BlockCalculatorController();
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        world.put(1, 64, 0, controllerBlock, 0, controller);
        controller.setOwner(java.util.UUID.fromString("00000000-0000-0000-0000-000000000099"), "Owner");

        FakePlayer player = FakePlayer.create(world, "Builder", "00000000-0000-0000-0000-000000000002", false);
        ItemStack stack = FacadeItem.of(full, 1);
        player.inventory.mainInventory[0] = stack;
        player.inventory.currentItem = 0;
        assertTrue(facade.onItemUse(stack, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(cableTile.hasFacade(), "a stranger without BUILD must not apply a facade");
        assertEquals(1, stack.stackSize);
        assertTrue(player.actionBars.contains("scc.msg.security.denied"));

        controller.trust(player.id, "Builder", SccSecurityBuild());
        assertTrue(facade.onItemUse(stack, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(cableTile.hasFacade(), "BUILD allows the facade");
        assertEquals(0, stack.stackSize);
    }

    private static int SccSecurityBuild() {
        return io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.BUILD.bit();
    }

    @Test
    void blankFacadeAndNonCableTargetsGiveTheirMessages() {
        FakeWorld world = FakeWorld.create();
        world.put(0, 64, 0, full, 0);
        world.put(1, 64, 0, cable, BlockCable.META_CABLE, new TileEntityCable(true));
        FakePlayer player = FakePlayer.create(world, "Builder", "00000000-0000-0000-0000-000000000003", false);
        ItemStack blank = new ItemStack(facade, 1, 0);
        assertFalse(facade.onItemUse(blank, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(player.actionBars.contains("scc.msg.facade.noblock"));
        ItemStack stamped = FacadeItem.of(full, 0);
        assertFalse(facade.onItemUse(stamped, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(player.actionBars.contains("scc.msg.facade.nocable"));
        assertEquals(1, stamped.stackSize);
        assertTrue(player.messages.isEmpty());
    }
}
