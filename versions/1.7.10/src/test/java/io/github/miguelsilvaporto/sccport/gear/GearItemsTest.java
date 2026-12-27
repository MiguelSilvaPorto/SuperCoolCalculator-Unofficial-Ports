package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import com.google.common.collect.Multimap;

class GearItemsTest {

    @Test
    void drillTiersToolsSpeedZeroEnergyAndCreativeStacks() {
        Item drill = new StellarDrillItem();
        assertEquals("item.stellar_drill", drill.getUnlocalizedName());
        assertEquals(0, drill.getMaxDamage());
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            ItemStack stack = new ItemStack(drill, 1, tier);
            StellarGear.setTier(stack, tier);
            assertTrue(
                drill.getToolClasses(stack)
                    .containsAll(java.util.Arrays.asList("pickaxe", "axe", "shovel")));
            assertEquals(4, drill.getHarvestLevel(stack, "pickaxe"));
            assertEquals(4, drill.getHarvestLevel(stack, "axe"));
            assertEquals(4, drill.getHarvestLevel(stack, "shovel"));
            assertEquals(-1, drill.getHarvestLevel(stack, "sword"));
            assertEquals(0, drill.getMaxDamage(stack));
            assertEquals(15, drill.getItemEnchantability(stack));
            assertTrue(drill.showDurabilityBar(stack));
        }
        ItemStack stack = new ItemStack(drill, 1, 0);
        StellarGear.setTier(stack, 0);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[0]);
        assertEquals(0.0D, drill.getDurabilityForDisplay(stack), 1.0E-9D);
        StellarGear.setEnergy(stack, 0);
        assertEquals(1.0D, drill.getDurabilityForDisplay(stack), 1.0E-9D);
        ItemStack top = new ItemStack(drill, 1, 5);
        StellarGear.setTier(top, 5);
        StellarGear.setEnergy(top, StellarGear.CAPACITY[5]);
        StellarGear.installOmni(top);
        assertTrue(StellarGear.hasOmni(top));
        assertEquals(1000, drill.getHarvestLevel(top, "scythe"));

        List<ItemStack> stacks = new ArrayList<ItemStack>();
        drill.getSubItems(drill, null, stacks);
        assertEquals(12, stacks.size());
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            ItemStack empty = stacks.get(tier * 2);
            ItemStack full = stacks.get(tier * 2 + 1);
            assertEquals(tier, empty.getItemDamage());
            assertEquals(tier, full.getItemDamage());
            assertEquals(0, StellarGear.energy(empty));
            assertEquals(StellarGear.CAPACITY[tier], StellarGear.energy(full));
            assertEquals(1, empty.stackSize);
            assertEquals(1, full.stackSize);
        }
    }

    @Test
    void bladeDamageAttributeResonanceAndAndStackBehaviour() {
        StellarBladeItem blade = new StellarBladeItem();
        assertEquals("item.stellar_blade", blade.getUnlocalizedName());
        assertEquals(0, blade.getMaxDamage());
        assertEquals(15, blade.getItemEnchantability());
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            ItemStack stack = new ItemStack(blade, 1, tier);
            StellarGear.setTier(stack, tier);
            Multimap<String, AttributeModifier> modifiers = blade.getAttributeModifiers(stack);
            Collection<AttributeModifier> damage = modifiers
                .get(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName());
            assertEquals(1, damage.size());
            AttributeModifier modifier = damage.iterator()
                .next();
            assertEquals(StellarGear.BLADE_DAMAGE[tier], (float) modifier.getAmount(), 1.0E-5F);
            assertEquals(0, modifier.getOperation());
        }
        ItemStack stack = new ItemStack(blade, 1, 5);
        StellarGear.setTier(stack, 5);
        StellarGear.setResonance(stack, 2);
        assertEquals(32.0F, StellarGear.bladeDamage(stack), 1.0E-5F);
        AttributeModifier modifier = blade.getAttributeModifiers(stack)
            .get(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName())
            .iterator()
            .next();
        assertEquals(32.0D, modifier.getAmount(), 1.0E-5D);
    }

    @Test
    void bowPlasmaDrawPowerAndEnchantability() {
        StellarBowItem bow = new StellarBowItem();
        assertEquals("item.stellar_bow", bow.getUnlocalizedName());
        assertEquals(0, bow.getMaxDamage());
        assertEquals(15, bow.getItemEnchantability());
        ItemStack stack = new ItemStack(bow, 1, 0);
        StellarGear.setTier(stack, 0);
        StellarGear.setEnergy(stack, 0);
        assertFalse(StellarBowItem.plasma(stack));
        assertFalse(StellarBowItem.isDrawChime(stack, 20));
        assertEquals(20, StellarBowItem.drawTicks(stack));
        StellarGear.setEnergy(stack, 99);
        assertFalse(StellarBowItem.plasma(stack));
        StellarGear.setEnergy(stack, 100);
        assertTrue(StellarBowItem.plasma(stack));
        assertEquals(16, StellarBowItem.drawTicks(stack));
        assertTrue(StellarBowItem.isDrawChime(stack, 16));
        assertFalse(StellarBowItem.isDrawChime(stack, 15));
        assertFalse(StellarBowItem.isDrawChime(stack, 17));
        assertEquals(1.0F, StellarBowItem.power(stack, 16), 1.0E-6F);
        assertEquals(1.0F, StellarBowItem.power(stack, 40), 1.0E-6F);
        assertEquals(0.4166667F, StellarBowItem.power(stack, 8), 1.0E-5F);
        StellarGear.setEnergy(stack, 500000);
        assertTrue(GearModules.install(stack, StellarModule.QUICK_DRAW));
        assertEquals(1, GearModules.level(stack, StellarModule.QUICK_DRAW));
        assertEquals(13, StellarBowItem.drawTicks(stack));
        assertFalse(
            GearModules.install(stack, StellarModule.QUICK_DRAW),
            "same module cannot be installed twice at tier 0 cap 1");
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        bow.getSubItems(bow, null, stacks);
        assertEquals(12, stacks.size());
        assertEquals(0, StellarGear.energy(stacks.get(0)));
        assertEquals(StellarGear.CAPACITY[0], StellarGear.energy(stacks.get(1)));
    }

    @Test
    void exoPiecesExposeDefenseToughnessTexturesAndNeverDamage() {
        StellarExoItem[] pieces = { new StellarExoItem(GearEffect.Kind.EXO_HELMET),
            new StellarExoItem(GearEffect.Kind.EXO_CHEST), new StellarExoItem(GearEffect.Kind.EXO_LEGS),
            new StellarExoItem(GearEffect.Kind.EXO_BOOTS) };
        String[] names = { "item.stellar_exo_helmet", "item.stellar_exo_chestplate", "item.stellar_exo_leggings",
            "item.stellar_exo_boots" };
        for (int i = 0; i < pieces.length; i++) {
            assertEquals(names[i], pieces[i].getUnlocalizedName());
            assertEquals(0, pieces[i].getMaxDamage());
            assertEquals(15, pieces[i].getItemEnchantability());
            ItemStack stack = new ItemStack(pieces[i], 1, 0);
            StellarGear.setTier(stack, 0);
            assertEquals(StellarGear.EXO_DEFENSE[i], pieces[i].getArmorDisplay(null, stack, i));
            assertEquals(0, pieces[i].getProperties(null, stack, null, 10.0D, i).AbsorbRatio, 1.0E-9D);
            assertEquals(Integer.MAX_VALUE, pieces[i].getProperties(null, stack, null, 10.0D, i).AbsorbMax);
            pieces[i].damageArmor(null, stack, null, 5, i);
            assertEquals(0, pieces[i].getMaxDamage(stack));
            assertEquals(0, stack.getItemDamage());
            assertTrue(pieces[i].showDurabilityBar(stack));
        }
        ItemStack helmet = new ItemStack(pieces[0], 1, 3);
        StellarGear.setTier(helmet, 3);
        assertEquals(
            "scc_unofficial:textures/models/armor/stellar_exo3d_blue_giant.png",
            pieces[0].getArmorTexture(helmet, null, 0, null));
        assertEquals(
            "scc_unofficial:textures/models/armor/stellar_exo3d_blue_giant.png",
            pieces[0].getArmorTexture(helmet, null, 1, ""));
        assertEquals(
            "scc_unofficial:textures/models/armor/stellar_exo3d_blue_giant.png",
            pieces[0].getArmorTexture(helmet, null, 2, null));
        assertEquals(
            "scc_unofficial:textures/models/armor/stellar_exo3d_blue_giant_design.png",
            pieces[0].getArmorTexture(helmet, null, 0, "overlay"));
        GearDesign.apply(helmet, "porcelain");
        assertEquals(
            "scc_unofficial:textures/models/armor/stellar_exo3d_blue_giant_design.png",
            pieces[0].getArmorTexture(helmet, null, 0, "overlay"));
        assertEquals(
            "scc_unofficial:textures/models/armor/stellar_exo3d_blue_giant.png",
            pieces[0].getArmorTexture(helmet, null, 0, null));

        ItemStack[] worn = { new ItemStack(pieces[3], 1, 1), new ItemStack(pieces[2], 1, 1),
            new ItemStack(pieces[1], 1, 1), new ItemStack(pieces[0], 1, 1) };
        for (ItemStack item : worn) {
            StellarGear.setTier(item, 1);
        }
        assertEquals(20.0D, GearProtection.exoDefense(worn), 1.0E-9D);
        assertEquals(14.0D, GearProtection.exoToughness(worn), 1.0E-9D);
        assertFalse(GearProtection.fullSingularitySet(worn));
        for (ItemStack item : worn) {
            StellarGear.setTier(item, 5);
        }
        assertTrue(GearProtection.fullSingularitySet(worn));
        assertEquals(22.0D, GearProtection.exoToughness(worn), 1.0E-9D);
    }

    @Test
    void moduleItemsNamesRarityAndCreativeStack() {
        for (StellarModule module : StellarModule.values()) {
            StellarModuleItem item = new StellarModuleItem(module);
            assertEquals("item.stellar_module_" + module.id, item.getUnlocalizedName());
            assertEquals(module, item.module());
            assertEquals(16, item.getItemStackLimit());
            ItemStack stack = new ItemStack(item, 1, 0);
            EnumRarity expected = module.forgeTier >= 3 ? EnumRarity.rare
                : (module.forgeTier >= 2 ? EnumRarity.uncommon : EnumRarity.common);
            assertEquals(expected, item.getRarity(stack));
            List<ItemStack> stacks = new ArrayList<ItemStack>();
            item.getSubItems(item, null, stacks);
            assertEquals(1, stacks.size());
        }
    }

    @Test
    void gearModeSwitchesApplyLikeOriginal() {
        ItemStack drill = new ItemStack(new StellarDrillItem(), 1, 5);
        StellarGear.setTier(drill, 5);
        StellarGear.setEnergy(drill, StellarGear.CAPACITY[5]);
        assertEquals(3, StellarGear.areaSize(drill));
        assertTrue(StellarGear.apply(drill, StellarGear.ACT_SIZE));
        assertEquals(5, StellarGear.areaSize(drill));
        assertTrue(StellarGear.apply(drill, StellarGear.ACT_SIZE));
        assertEquals(7, StellarGear.areaSize(drill));
        assertTrue(StellarGear.apply(drill, StellarGear.ACT_SIZE));
        assertEquals(3, StellarGear.areaSize(drill));
        assertFalse(StellarGear.deep(drill));
        assertTrue(StellarGear.apply(drill, StellarGear.ACT_DEPTH));
        assertTrue(StellarGear.deep(drill));
        assertFalse(StellarGear.fortuneMode(drill));
        assertTrue(StellarGear.apply(drill, StellarGear.ACT_DROPS));
        assertTrue(StellarGear.fortuneMode(drill));
        assertTrue(StellarGear.apply(drill, GearEffect.EMBER.ordinal()));
        assertFalse(StellarGear.active(drill, GearEffect.EMBER));
        assertTrue(StellarGear.apply(drill, GearEffect.EMBER.ordinal()));
        assertTrue(StellarGear.active(drill, GearEffect.EMBER));
        ItemStack tier2 = new ItemStack(new StellarDrillItem(), 1, 2);
        StellarGear.setTier(tier2, 2);
        assertFalse(StellarGear.apply(tier2, StellarGear.ACT_SIZE));
        assertFalse(StellarGear.apply(tier2, StellarGear.ACT_DEPTH));
        assertFalse(StellarGear.apply(tier2, StellarGear.ACT_DROPS));

        ItemStack bow = new ItemStack(new StellarBowItem(), 1, 5);
        StellarGear.setTier(bow, 5);
        StellarGear.setEnergy(bow, StellarGear.CAPACITY[5]);
        assertTrue(StellarGear.bowStraight(bow));
        assertTrue(StellarGear.apply(bow, StellarGear.ACT_BOW_FLIGHT));
        assertFalse(StellarGear.bowStraight(bow));
        assertEquals(0, StellarGear.bowTargets(bow));
        assertTrue(StellarGear.apply(bow, StellarGear.ACT_BOW_TARGETS));
        assertEquals(1, StellarGear.bowTargets(bow));
        assertTrue(StellarGear.apply(bow, StellarGear.ACT_BOW_TARGETS));
        assertEquals(2, StellarGear.bowTargets(bow));
        assertTrue(StellarGear.apply(bow, StellarGear.ACT_BOW_TARGETS));
        assertEquals(3, StellarGear.bowTargets(bow));
        assertTrue(StellarGear.apply(bow, StellarGear.ACT_BOW_TARGETS));
        assertEquals(0, StellarGear.bowTargets(bow));

        ItemStack chest = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1, 5);
        StellarGear.setTier(chest, 5);
        assertFalse(StellarGear.hasWings(chest));
        StellarGear.setMode(chest, StellarGear.MODE_WINGS);
        assertTrue(StellarGear.hasWings(chest));
        assertFalse(StellarGear.wingsElytra(chest));
        assertTrue(StellarGear.apply(chest, StellarGear.ACT_WINGS_MODE));
        assertTrue(StellarGear.wingsElytra(chest));
        assertEquals(2, StellarGear.wingsBoost(chest));
        assertTrue(StellarGear.apply(chest, StellarGear.ACT_WINGS_BOOST));
        assertEquals(3, StellarGear.wingsBoost(chest));
    }
}
