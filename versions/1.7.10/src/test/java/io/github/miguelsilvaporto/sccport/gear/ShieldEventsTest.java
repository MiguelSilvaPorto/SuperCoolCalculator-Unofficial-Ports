package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.EnumAction;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ShieldEventsTest {

    @BeforeAll
    static void lang() {
        GearLang.register();
    }

    private static ItemStack shield(int tier) {
        StarShieldItem item = new StarShieldItem();
        ItemStack stack = new ItemStack(item, 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    @Test
    void shieldItemRaisesBlockAndCarriesTiersEnergyAndCreativeStacks() {
        StarShieldItem item = new StarShieldItem();
        assertEquals("item.star_shield", item.getUnlocalizedName());
        assertEquals(GearEffect.Kind.SHIELD, item.kind());
        assertEquals(1, item.getItemStackLimit());
        assertEquals(0, item.getMaxDamage());
        assertEquals(15, item.getItemEnchantability());
        ItemStack stack = shield(5);
        assertEquals(0, item.getMaxDamage(stack));
        assertEquals(EnumAction.block, item.getItemUseAction(stack));
        assertEquals(72000, item.getMaxItemUseDuration(stack));
        assertEquals(EnumRarity.rare, item.getRarity(stack));
        assertTrue(item.showDurabilityBar(stack));
        assertEquals(0.0D, item.getDurabilityForDisplay(stack), 1.0E-9D);
        StellarGear.setEnergy(stack, 0);
        assertEquals(1.0D, item.getDurabilityForDisplay(stack), 1.0E-9D);
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        item.getSubItems(item, null, stacks);
        assertEquals(12, stacks.size());
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            assertEquals(
                tier,
                stacks.get(tier * 2)
                    .getItemDamage());
            assertEquals(0, StellarGear.energy(stacks.get(tier * 2)));
            assertEquals(StellarGear.CAPACITY[tier], StellarGear.energy(stacks.get(tier * 2 + 1)));
        }
        assertTrue(StellarGear.isGear(stack));
    }

    @Test
    void shieldHasSixEffectsFromStarMirrorToNovaFlash() {
        assertEquals(
            6,
            GearEffect.of(GearEffect.Kind.SHIELD)
                .size());
        assertEquals(
            GearEffect.STAR_MIRROR,
            GearEffect.of(GearEffect.Kind.SHIELD)
                .get(0));
        assertEquals(
            GearEffect.NOVA_FLASH,
            GearEffect.of(GearEffect.Kind.SHIELD)
                .get(5));
        ItemStack stack = shield(5);
        for (GearEffect effect : GearEffect.of(GearEffect.Kind.SHIELD)) {
            assertTrue(StellarGear.active(stack, effect), effect.id);
            assertTrue(StellarGear.apply(stack, effect.ordinal()), effect.id);
            assertFalse(StellarGear.active(stack, effect), effect.id);
            assertTrue(StellarGear.apply(stack, effect.ordinal()), effect.id);
        }
        ItemStack base = shield(0);
        assertTrue(StellarGear.active(base, GearEffect.STAR_MIRROR));
        assertFalse(StellarGear.active(base, GearEffect.EMBER_RIM));
        assertFalse(StellarGear.apply(base, GearEffect.EMBER_RIM.ordinal()));
        List<String> lines = new ArrayList<String>();
        StellarGear.tooltip(stack, GearEffect.Kind.SHIELD, lines);
        assertFalse(lines.isEmpty());
        assertFalse(GearModules.modular(stack), "shields carry no modules in the original");
    }

    @Test
    void frontAndSpeedAndDenseMirrorRulesMatchOriginal() {
        assertTrue(ShieldEvents.inFront(1.0D, 0.0D, -1.0D, 0.0D));
        assertFalse(ShieldEvents.inFront(1.0D, 0.0D, 1.0D, 0.0D));
        assertFalse(ShieldEvents.inFront(1.0D, 0.0D, 0.0D, 1.0D));
        assertFalse(ShieldEvents.inFront(1.0D, 0.0D, 0.0D, 0.0D));
        assertTrue(ShieldEvents.inFront(0.0D, 1.0D, 0.0D, -2.0D));
        assertEquals(0.9D, ShieldEvents.reflectSpeed(0.1D), 1.0E-9D);
        assertEquals(1.1D, ShieldEvents.reflectSpeed(1.0D), 1.0E-9D);
        assertEquals(2.2D, ShieldEvents.reflectSpeed(2.0D), 1.0E-9D);
        assertEquals(9.0D, ShieldEvents.denseDamage(4.5D), 1.0E-9D);
    }

    @Test
    void effectConditionsRequireActivePowerAndValidTarget() {
        assertTrue(ShieldEvents.emberApplies(true, false));
        assertFalse(ShieldEvents.emberApplies(true, true));
        assertFalse(ShieldEvents.emberApplies(false, false));
        assertTrue(ShieldEvents.mirrorApplies(true, true, true, true));
        assertFalse(ShieldEvents.mirrorApplies(false, true, true, true));
        assertFalse(ShieldEvents.mirrorApplies(true, false, true, true));
        assertFalse(ShieldEvents.mirrorApplies(true, true, false, true));
        assertFalse(ShieldEvents.mirrorApplies(true, true, true, false));
        assertTrue(ShieldEvents.novaApplies(true, true, 36.0D, true));
        assertFalse(ShieldEvents.novaApplies(false, true, 36.0D, true));
        assertFalse(ShieldEvents.novaApplies(true, false, 36.0D, true));
        assertFalse(ShieldEvents.novaApplies(true, true, 36.01D, true));
        assertFalse(ShieldEvents.novaApplies(true, true, 36.0D, false));
        assertNull(ShieldEvents.raised(null));
        ShieldEvents.reflect(null, null, null);
        ShieldEvents.flash(null, null);
        ShieldEvents.clearCooldowns();
        assertEquals(250, ShieldEvents.FE_MIRROR);
        assertEquals(100, ShieldEvents.FE_EMBER_RIM);
        assertEquals(200, ShieldEvents.FE_PUSH);
        assertEquals(1000, ShieldEvents.FE_NOVA);
        assertEquals(100, ShieldEvents.NOVA_COOLDOWN);
        assertEquals(6.0D, ShieldEvents.NOVA_RANGE, 0.0D);
        assertEquals(48.0D, ShieldEvents.HOMING_RANGE, 0.0D);
        assertEquals("scc_reflected", ShieldEvents.TAG_REFLECTED);
    }
}
