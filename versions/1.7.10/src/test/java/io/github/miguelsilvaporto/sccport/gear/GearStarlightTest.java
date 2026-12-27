package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class GearStarlightTest {

    private static final class Dark implements GearLight.WorldView {

        boolean feetAir = true;
        boolean aboveAir = true;
        int light;

        @Override
        public boolean isAir(int x, int y, int z) {
            return y == 64 ? feetAir : aboveAir;
        }

        @Override
        public int light(int x, int y, int z) {
            return light;
        }
    }

    @Test
    void starlightBlockIsInvisibleAirLikeLight13AndDropsNothing() {
        BlockStarlight block = new BlockStarlight();
        assertEquals(13, block.getLightValue());
        assertEquals(13, block.getLightValue(null, 0, 0, 0));
        assertFalse(block.isOpaqueCube());
        assertFalse(block.renderAsNormalBlock());
        assertEquals(-1, block.getRenderType());
        assertNull(block.getCollisionBoundingBoxFromPool(null, 0, 0, 0));
        assertNull(block.collisionRayTrace(null, 0, 0, 0, null, null));
        assertTrue(block.isReplaceable(null, 0, 0, 0));
        assertEquals(0, block.quantityDropped(null));
        assertNull(block.getItemDropped(0, null, 0));
    }

    @Test
    void lightTargetPrefersFeetThenAboveAndOnlyInTheDark() {
        Dark world = new Dark();
        assertEquals(new GearLight.Spot(3, 64, -2), GearLight.find(world, 3, 64, -2));
        world.feetAir = false;
        assertEquals(new GearLight.Spot(3, 65, -2), GearLight.find(world, 3, 64, -2));
        world.aboveAir = false;
        assertNull(GearLight.find(world, 3, 64, -2));
        world.feetAir = true;
        world.aboveAir = true;
        world.light = 6;
        assertNotNull(GearLight.find(world, 3, 64, -2));
        world.light = 7;
        assertNull(GearLight.find(world, 3, 64, -2));
        assertNull(GearLight.find(null, 3, 64, -2));
    }

    @Test
    void lightModuleCostFitsDrillAndUsesTwoHundredFe() {
        ItemStack drill = new ItemStack(new StellarDrillItem(), 1, 1);
        StellarGear.setTier(drill, 1);
        StellarGear.setEnergy(drill, StellarGear.CAPACITY[1]);
        assertTrue(GearModules.install(drill, StellarModule.LIGHT));
        assertEquals(1, GearModules.level(drill, StellarModule.LIGHT));
        assertEquals(200, ModuleInfo.cost(StellarModule.LIGHT, 1));
        assertEquals(ModuleInfo.CostKind.LIGHT, ModuleInfo.costKind(StellarModule.LIGHT));
        assertEquals(200, GearModules.FE_LIGHT);
        assertTrue(StellarGear.use(drill, ModuleInfo.cost(StellarModule.LIGHT, 1), null));
        assertEquals(StellarGear.CAPACITY[1] - 200, StellarGear.energy(drill));
        assertFalse(GearModules.fits(drill, StellarModule.WATER_WALK));
    }
}
