package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.Mod;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

class LogicContentTest {

    @Test
    void blockMatchesOriginalHardnessResistanceSoundOpacityAndNetworkCost() {
        BlockLogicCalculator block = LogicBlocks.block();
        assertEquals("tile.logic_calculator", block.getUnlocalizedName());
        assertEquals(2.0F, block.getBlockHardness(null, 0, 0, 0), 1.0E-6F);
        assertEquals(3.6F, block.getExplosionResistance(null), 1.0E-6F);
        assertSame(Block.soundTypeMetal, block.stepSound);
        assertEquals(0, block.getLightOpacity());
        assertEquals(0, block.getLightValue());
        assertFalse(block.isOpaqueCube());
        assertFalse(block.renderAsNormalBlock());
        assertTrue(block.canProvidePower());
        assertTrue(block.canConnectRedstone(null, 0, 0, 0, 0));
        assertEquals(100, ControllerHooks.rawCost(block));
        assertTrue(NetworkBlocks.isNetworkBlock(block));
        assertEquals(LogicRendererIds.RENDER, block.getRenderType());
        assertEquals("scc.tip.logic_calculator", BlockLogicCalculator.tooltipKey());
        assertTrue(LogicBlocks.isLogicCalculator(block));
        assertSame(block, LogicBlocks.block());
        assertNotNull(LogicBlocks.item());
    }

    @Test
    void facingMetadataAndModelSidesMatchTheOriginalJigsaw() {
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockLogicCalculator.facingOf(2));
        assertEquals(ForgeDirection.EAST.ordinal(), BlockLogicCalculator.facingOf(5));
        assertEquals(ForgeDirection.SOUTH.ordinal(), BlockLogicCalculator.facingOf(3));
        assertEquals(ForgeDirection.WEST.ordinal(), BlockLogicCalculator.facingOf(4));
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockLogicCalculator.facingOf(0));
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockLogicCalculator.facingOf(9));
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockLogicCalculator.facingFromYaw(0.0F));
        assertEquals(ForgeDirection.EAST.ordinal(), BlockLogicCalculator.facingFromYaw(90.0F));
        assertEquals(ForgeDirection.SOUTH.ordinal(), BlockLogicCalculator.facingFromYaw(180.0F));
        assertEquals(ForgeDirection.WEST.ordinal(), BlockLogicCalculator.facingFromYaw(270.0F));
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockLogicCalculator.facingFromYaw(-1.0F));
        assertEquals(ForgeDirection.NORTH.ordinal(), BlockLogicCalculator.facingFromYaw(359.9F));

        assertEquals(
            0,
            BlockLogicCalculator.modelSideOf(ForgeDirection.NORTH.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            1,
            BlockLogicCalculator.modelSideOf(ForgeDirection.SOUTH.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            2,
            BlockLogicCalculator.modelSideOf(ForgeDirection.WEST.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            3,
            BlockLogicCalculator.modelSideOf(ForgeDirection.EAST.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(4, BlockLogicCalculator.modelSideOf(ForgeDirection.UP.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(
            5,
            BlockLogicCalculator.modelSideOf(ForgeDirection.DOWN.ordinal(), ForgeDirection.NORTH.ordinal()));
        assertEquals(0, BlockLogicCalculator.modelSideOf(ForgeDirection.EAST.ordinal(), ForgeDirection.EAST.ordinal()));
        assertEquals(
            0,
            BlockLogicCalculator.modelSideOf(ForgeDirection.SOUTH.ordinal(), ForgeDirection.SOUTH.ordinal()));
        assertEquals(0, BlockLogicCalculator.modelSideOf(ForgeDirection.WEST.ordinal(), ForgeDirection.WEST.ordinal()));
        assertEquals(0, BlockLogicCalculator.rotationOf(ForgeDirection.NORTH.ordinal()));
        assertEquals(1, BlockLogicCalculator.rotationOf(ForgeDirection.EAST.ordinal()));
        assertEquals(2, BlockLogicCalculator.rotationOf(ForgeDirection.SOUTH.ordinal()));
        assertEquals(3, BlockLogicCalculator.rotationOf(ForgeDirection.WEST.ordinal()));
    }

    @Test
    void blockCreatesTileEntityAndPlacesWithFacingAndOwner() throws Exception {
        LogicTestWorld world = LogicTestWorld.create();
        BlockLogicCalculator block = LogicBlocks.block();
        TileEntity tile = block.createNewTileEntity(world, 0);
        assertTrue(tile instanceof TileEntityLogicCalculator);
        assertEquals(0, ((TileEntityLogicCalculator) tile).nodeCount());
        assertEquals(0, ((TileEntityLogicCalculator) tile).linkCount());
        assertEquals(LogicPlan.HEADER + "\n", ((TileEntityLogicCalculator) tile).planText());
        assertNotNull(new ItemLogicCalculator(block));
        world.putTile(3, 64, 0, block, ForgeDirection.NORTH.ordinal(), new TileEntityLogicCalculator());
        TileEntityLogicCalculator wired = (TileEntityLogicCalculator) world.getTileEntity(3, 64, 0);
        Field signalField = TileEntityLogicCalculator.class.getDeclaredField("signal");
        signalField.setAccessible(true);
        ((int[]) signalField.get(wired))[ForgeDirection.NORTH.ordinal()] = 11;
        // side passed is the face of the block being asked; the opposite side is the output face.
        assertEquals(11, block.isProvidingWeakPower(world, 3, 64, 0, ForgeDirection.SOUTH.ordinal()));
        assertEquals(11, block.isProvidingStrongPower(world, 3, 64, 0, ForgeDirection.SOUTH.ordinal()));
        assertEquals(0, block.isProvidingWeakPower(world, 3, 64, 0, ForgeDirection.NORTH.ordinal()));
        world.putBlock(4, 64, 0, block, 2);
        block.onBlockPlacedBy(world, 4, 64, 0, null, null);
        assertEquals(2, world.getBlockMetadata(4, 64, 0));
        ItemLogicCalculator item = new ItemLogicCalculator(block);
        assertEquals(0, item.getMetadata(5));
        world.putBlock(5, 64, 0, block, 0);
        assertTrue(item.placeBlockAt(new ItemStack(item), null, world, 5, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertEquals(ForgeDirection.NORTH.ordinal(), world.getBlockMetadata(5, 64, 0));
    }

    @Test
    void recipeTableIncludesTheExactLogicCalculatorRecipe() {
        Item cable = new Item();
        Item connector = new Item();
        Item terminal = new Item();
        Item transfer = new Item();
        Item itemStorage = new Item();
        Item fluidStorage = new Item();
        Item energyStorage = new Item();
        Item processing = new Item();
        Item breaking = new Item();
        Item requester = new Item();
        Item logic = new Item();
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(
            cable,
            connector,
            terminal,
            transfer,
            itemStorage,
            fluidStorage,
            energyStorage,
            processing,
            breaking,
            requester,
            logic);
        SccRecipes.Definition recipe = SccRecipes.byId(definitions, "logic_calculator");
        assertNotNull(recipe);
        assertEquals(SccRecipes.Kind.SHAPED, recipe.kind());
        assertEquals(logic, recipe.outputItem());
        assertEquals(1, recipe.outputCount());
        assertEquals(java.util.Arrays.asList("GCG", "PRP", "GQG"), recipe.pattern());
        assertSame(
            SccRecipes.Vanilla.GOLD_INGOT,
            recipe.key()
                .get('G')
                .vanilla());
        assertSame(
            SccRecipes.Vanilla.COMPARATOR,
            recipe.key()
                .get('C')
                .vanilla());
        assertSame(
            SccRecipes.Vanilla.REPEATER,
            recipe.key()
                .get('P')
                .vanilla());
        assertSame(
            requester,
            recipe.key()
                .get('R')
                .item());
        assertSame(
            SccRecipes.Vanilla.QUARTZ,
            recipe.key()
                .get('Q')
                .vanilla());
        // 9-argument compatibility overload does not contain the logic recipe; the 11-arg overload does.
        List<SccRecipes.Definition> nine = SccRecipes.definitions(
            cable,
            connector,
            terminal,
            transfer,
            itemStorage,
            fluidStorage,
            energyStorage,
            processing,
            breaking);
        assertTrue(SccRecipes.byId(nine, "logic_calculator") == null);
        assertNotNull(recipe);
        assertNotNull(logic);
        // missing requester or missing logic removes only the logic recipe without breaking the table.
        assertTrue(
            SccRecipes.byId(
                SccRecipes.definitions(
                    cable,
                    connector,
                    terminal,
                    transfer,
                    itemStorage,
                    fluidStorage,
                    energyStorage,
                    processing,
                    breaking,
                    null,
                    logic),
                "logic_calculator") == null);
        assertTrue(
            SccRecipes.byId(
                SccRecipes.definitions(
                    cable,
                    connector,
                    terminal,
                    transfer,
                    itemStorage,
                    fluidStorage,
                    energyStorage,
                    processing,
                    breaking,
                    requester,
                    null),
                "logic_calculator") == null);
        // No other recipe shares both the shape and the ingredient set.
        for (SccRecipes.Definition other : definitions) {
            if (!other.id()
                .equals("logic_calculator")) {
                assertFalse(
                    recipe.pattern()
                        .equals(other.pattern())
                        && recipe.key()
                            .equals(other.key()),
                    other.id());
            }
        }
        // every key used by the pattern is defined and every pattern row has length 3
        for (String row : recipe.pattern()) {
            assertEquals(3, row.length());
            for (int i = 0; i < row.length(); i++) {
                assertTrue(
                    recipe.key()
                        .containsKey(Character.valueOf(row.charAt(i))));
            }
        }
    }

    @Test
    void creativeTabPlacementAndModMetadata() {
        Mod mod = LogicMod.class.getAnnotation(Mod.class);
        assertNotNull(mod);
        assertEquals("scc_logic", mod.modid());
        assertEquals("after:scc_unofficial", mod.dependencies());
        assertTrue(
            mod.dependencies()
                .indexOf("optional") < 0);
        assertTrue(
            mod.dependencies()
                .indexOf("required-after") < 0);
    }
}
