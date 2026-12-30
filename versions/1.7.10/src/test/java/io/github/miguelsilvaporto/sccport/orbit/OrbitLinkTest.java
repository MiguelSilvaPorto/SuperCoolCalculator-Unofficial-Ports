package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.gear.GearLink;

class OrbitLinkTest {

    @Test
    void holdingTheFormationOverALinkBlockCountsAsALinkAttempt() {
        OrbitTestWorld world = OrbitTestWorld.create();
        OrbitTestWorld.TestPlayerMP player = world.playerMP("linker", 0.0D, 64.0D, 0.0D);
        world.set(1, 64, 0, new BlockCalculatorController());
        ItemStack formation = new ItemStack(OrbitTestWorld.FORMATION);
        OrbitFormationItem.setRing(formation, Arrays.asList(0, 1, 2, 3));
        assertTrue(GearLink.attemptsLink(player, formation, world, 1, 64, 0));
        assertFalse(GearLink.attemptsLink(player, new ItemStack(OrbitTestWorld.STONE_ITEM), world, 1, 64, 0));
        assertFalse(GearLink.attemptsLink(player, formation, world, 5, 64, 0));
        player.sneaking = true;
        assertFalse(GearLink.attemptsLink(player, formation, world, 1, 64, 0));
        player.sneaking = false;
        assertTrue(OrbitLink.isLinkBlock(new BlockCalculatorController()));
        assertFalse(OrbitLink.isLinkBlock(OrbitTestWorld.STONE));
        assertFalse(OrbitLink.isLinkBlock(null));
    }
}
