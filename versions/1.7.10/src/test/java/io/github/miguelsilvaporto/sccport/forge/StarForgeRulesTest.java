package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

class StarForgeRulesTest {

    @AfterEach
    void reset() {
        ForgeConfig.reset();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    @Test
    void upgradePercentFormulasMatchTheOriginal() {
        assertEquals(100, StarForgeRules.energyPercent(0, 0));
        assertEquals(148, StarForgeRules.energyPercent(4, 0));
        assertEquals(72, StarForgeRules.energyPercent(0, 4));
        assertEquals(120, StarForgeRules.energyPercent(4, 4));
        assertEquals(100, StarForgeRules.energyPercent(-3, -2));
        assertEquals(148, StarForgeRules.energyPercent(99, 0));
        assertEquals(72, StarForgeRules.energyPercent(0, 99));
        assertEquals(100, StarForgeRules.chargePercent(0));
        assertEquals(150, StarForgeRules.chargePercent(1));
        assertEquals(300, StarForgeRules.chargePercent(4));
        assertEquals(100, StarForgeRules.durationPercent(0));
        assertEquals(82, StarForgeRules.durationPercent(1));
        assertEquals(28, StarForgeRules.durationPercent(4));
        assertEquals(28, StarForgeRules.durationPercent(99));
        assertEquals(0, StarForgeRules.clamp(-1));
        assertEquals(4, StarForgeRules.clamp(9));
    }

    @Test
    void energyTimeAndChargePerTickFollowTheOriginalOrder() {
        assertEquals(0L, StarForgeRules.energyNeeded(120000L, 100, 1, 0, 0, false));
        assertEquals(120000L, StarForgeRules.energyNeeded(120000L, 100, 1, 0, 0, true));
        assertEquals(60000L, StarForgeRules.energyNeeded(120000L, 50, 1, 0, 0, true));
        assertEquals(240000L, StarForgeRules.energyNeeded(120000L, 100, 2, 0, 0, true));
        assertEquals(280800L, StarForgeRules.energyNeeded(120000L, 100, 2, 2, 1, true));
        assertEquals(0L, StarForgeRules.energyNeeded(120000L, 100, 2, 0, 0, false));

        assertEquals(40, StarForgeRules.minDuration(ForgeRecipe.Event.NORMAL, false));
        assertEquals(24, StarForgeRules.minDuration(ForgeRecipe.Event.NORMAL, true));
        assertEquals(72, StarForgeRules.minDuration(ForgeRecipe.Event.SUPERNOVA, false));
        assertEquals(44, StarForgeRules.minDuration(ForgeRecipe.Event.SUPERNOVA, true));
        assertEquals(72, StarForgeRules.minDuration(ForgeRecipe.Event.COLLAPSE, false));
        assertEquals(44, StarForgeRules.minDuration(ForgeRecipe.Event.COLLAPSE, true));

        assertEquals(40, StarForgeRules.duration(ForgeRecipe.Event.NORMAL, false, 0));
        assertEquals(24, StarForgeRules.duration(ForgeRecipe.Event.NORMAL, true, 0));
        assertEquals(32, StarForgeRules.duration(ForgeRecipe.Event.NORMAL, false, 1));
        assertEquals(11, StarForgeRules.duration(ForgeRecipe.Event.NORMAL, false, 4));
        assertEquals(12, StarForgeRules.duration(ForgeRecipe.Event.COLLAPSE, true, 4));
        assertEquals(8, StarForgeRules.duration(ForgeRecipe.Event.NORMAL, true, 4));
        assertEquals(8, StarForgeRules.duration(ForgeRecipe.Event.NORMAL, true, 99));

        assertEquals(0L, StarForgeRules.chargePerTick(0, 0));
        assertEquals(0L, StarForgeRules.chargePerTick(-1, 4));
        assertEquals(250000L, StarForgeRules.chargePerTick(1, 0));
        assertEquals(750000L, StarForgeRules.chargePerTick(2, 1));
        assertEquals(3000000L, StarForgeRules.chargePerTick(4, 4));
    }

    @Test
    void progressPermilleUsesEnergyOrTimeAndClamps() {
        assertEquals(0, StarForgeRules.permille(0, 100, 0, 40));
        assertEquals(500, StarForgeRules.permille(50, 100, 0, 40));
        assertEquals(1000, StarForgeRules.permille(200, 100, 0, 40));
        assertEquals(0, StarForgeRules.permille(0, 0, -5, 40));
        assertEquals(500, StarForgeRules.permille(0, 0, 20, 40));
        assertEquals(1000, StarForgeRules.permille(0, 0, 60, 40));
        assertEquals(0, StarForgeRules.permille(0, 0, 10, 0));
        assertEquals(1, StarForgeRules.permille(1, 1000, 0, 40));
    }

    @Test
    void outputRoomChecksStackIdentityAndCount() {
        ItemStack shard = new ItemStack(ForgeMaterials.STAR_SHARD, 1);
        ItemStack result2 = new ItemStack(ForgeMaterials.STAR_SHARD, 2);
        assertEquals(32, StarForgeRules.outputRoom(null, result2));
        assertEquals(0, StarForgeRules.outputRoom(new ItemStack(ForgeMaterials.DARK_MATTER, 1), result2));
        assertEquals(31, StarForgeRules.outputRoom(new ItemStack(ForgeMaterials.STAR_SHARD, 2), result2));
        assertEquals(0, StarForgeRules.outputRoom(new ItemStack(ForgeMaterials.STAR_SHARD, 63), result2));
        assertEquals(16, StarForgeRules.outputRoom(null, new ItemStack(ForgeMaterials.STAR_CORE_RED_DWARF, 1)));
        assertTrue(StarForgeRules.sameStack(shard, shard.copy()));
        shard.setItemDamage(1);
        assertFalse(StarForgeRules.sameStack(shard, new ItemStack(ForgeMaterials.STAR_SHARD, 1)));
        assertEquals(0, StarForgeRules.outputRoom(null, null));
    }

    @Test
    void ringAndPylonRecognitionUsesTheBlockTypes() {
        BlockStarForgeFrame frame = new BlockStarForgeFrame();
        BlockStarForge core = new BlockStarForge();
        BlockFocusPylon pylon = new BlockFocusPylon();
        Block[] ring = new Block[8];
        for (int i = 0; i < ring.length; i++) {
            ring[i] = frame;
        }
        assertTrue(StarForgeRules.ringComplete(ring));
        ring[3] = core;
        assertFalse(StarForgeRules.ringComplete(ring));
        ring[3] = frame;
        ring[7] = null;
        assertFalse(StarForgeRules.ringComplete(ring));
        assertFalse(StarForgeRules.ringComplete(new Block[7]));
        assertFalse(StarForgeRules.ringComplete(null));

        Block[] corners = { pylon, core, pylon, frame };
        assertEquals(0b0101, StarForgeRules.pylonMask(corners));
        assertEquals(0, StarForgeRules.pylonMask(new Block[4]));
        assertEquals(0, StarForgeRules.pylonMask(null));
        assertEquals(0b1111, StarForgeRules.pylonMask(new Block[] { pylon, pylon, pylon, pylon }));
    }

    @Test
    void burstKindAndSoundNamesAreStable() {
        assertEquals(2, ForgeSounds.burstKind(ForgeRecipe.Event.NORMAL));
        assertEquals(3, ForgeSounds.burstKind(ForgeRecipe.Event.SUPERNOVA));
        assertEquals(4, ForgeSounds.burstKind(ForgeRecipe.Event.COLLAPSE));
        assertEquals("scc_unofficial:forge_laser", ForgeSounds.soundName("forge_laser"));
        ForgeConfig.setForgeEnergy(-5);
        assertEquals(0, ForgeConfig.forgeEnergy());
        ForgeConfig.setForgeEnergy(150);
        assertEquals(150, ForgeConfig.forgeEnergy());
        ForgeConfig.setResonanceCap(0);
        assertEquals(0, ForgeConfig.resonanceCap());
        ForgeConfig.reset();
        assertEquals(100, ForgeConfig.forgeEnergy());
        assertEquals(50, ForgeConfig.resonanceCap());
    }
}
