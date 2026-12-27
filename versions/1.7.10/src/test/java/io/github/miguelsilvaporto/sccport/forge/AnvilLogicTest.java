package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.gear.StellarModuleItem;
import io.github.miguelsilvaporto.sccport.tier.OmniMiningUpgradeItem;

class AnvilLogicTest {

    @AfterEach
    void resetConfig() {
        ForgeConfig.reset();
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static void addEnchant(ItemStack stack, Enchantment enchantment, int level) {
        NBTTagCompound root = stack.getTagCompound() == null ? new NBTTagCompound() : stack.getTagCompound();
        NBTTagList list = root.getTagList("ench", 10);
        NBTTagCompound entry = new NBTTagCompound();
        entry.setShort("id", (short) enchantment.effectId);
        entry.setShort("lvl", (short) level);
        list.appendTag(entry);
        root.setTag("ench", list);
        stack.setTagCompound(root);
    }

    @Test
    void tierUpgradeConsumesOneMatchingCoreAndKeepsAllState() {
        ItemStack tool = stack(new StellarDrillItem(), 1);
        StellarGear.setTier(tool, 1);
        StellarGear.setEnergy(tool, 123456);
        StellarGear.setMode(tool, StellarGear.MODE_WIDE | StellarGear.MODE_DEEP);
        StellarGear.setResonance(tool, 3);
        StellarGear.setOff(tool, GearEffect.EMBER.bit());
        tool.setStackDisplayName("Broca de Teste");
        addEnchant(tool, Enchantment.unbreaking, 3);
        assertTrue(GearModules.install(tool, StellarModule.EFFICIENCY));
        assertEquals(1, GearModules.count(tool, StellarModule.EFFICIENCY));

        ItemStack core = stack(ForgeMaterials.STAR_CORE_YELLOW_STAR, 3);
        assertTrue(AnvilLogic.canUpgrade(tool, core));
        assertEquals(AnvilLogic.UpgradeKind.TIER, AnvilLogic.applyUpgrade(tool, core));
        assertEquals(2, StellarGear.tier(tool));
        assertEquals(2, core.stackSize);
        assertEquals(123456, StellarGear.energy(tool));
        assertEquals(StellarGear.MODE_WIDE | StellarGear.MODE_DEEP, StellarGear.mode(tool));
        assertEquals(3, StellarGear.resonance(tool));
        assertEquals(GearEffect.EMBER.bit(), StellarGear.off(tool));
        assertEquals(1, GearModules.count(tool, StellarModule.EFFICIENCY));
        assertEquals(
            "Broca de Teste",
            tool.getTagCompound()
                .getCompoundTag("display")
                .getString("Name"));
        assertEquals(3, EnchantmentHelper.getEnchantmentLevel(Enchantment.unbreaking.effectId, tool));
        assertEquals(
            1,
            tool.getTagCompound()
                .getTagList("ench", 10)
                .tagCount());

        ItemStack wrong = stack(ForgeMaterials.STAR_CORE_SINGULARITY, 1);
        assertFalse(AnvilLogic.canUpgrade(tool, wrong));
        assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(tool, wrong));
        assertEquals(1, wrong.stackSize);
        assertEquals(2, StellarGear.tier(tool));

        ItemStack missing = null;
        assertFalse(AnvilLogic.canUpgrade(tool, missing));
        assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(tool, missing));

        ItemStack maxed = stack(new StellarDrillItem(), 1);
        StellarGear.setTier(maxed, 5);
        ItemStack core5 = stack(ForgeMaterials.STAR_CORE_SINGULARITY, 1);
        assertFalse(AnvilLogic.canUpgrade(maxed, core5));
        assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(maxed, core5));
        assertEquals(1, core5.stackSize);
    }

    @Test
    void wingsAndOmniInstallOnceAndPreserveModeBits() {
        ItemStack chest = stack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1);
        StellarGear.setTier(chest, 5);
        StellarGear.setEnergy(chest, 777);
        StellarGear.setMode(chest, 512);
        Item elytra = ForgeCompatibility.elytra();
        assertNotNull(elytra);
        ItemStack wings = stack(elytra, 2);
        assertTrue(AnvilLogic.canInstallWings(chest, wings));
        assertTrue(AnvilLogic.isAddon(wings));
        assertEquals(AnvilLogic.UpgradeKind.WINGS, AnvilLogic.applyUpgrade(chest, wings));
        assertTrue(StellarGear.hasWings(chest));
        assertTrue(StellarGear.wingsElytra(chest));
        assertEquals(777, StellarGear.energy(chest));
        assertEquals(512, StellarGear.mode(chest) & 512);
        assertEquals(1, wings.stackSize);
        assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(chest, wings));
        assertEquals(1, wings.stackSize);

        ItemStack lowChest = stack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1);
        StellarGear.setTier(lowChest, 4);
        assertFalse(AnvilLogic.canInstallWings(lowChest, stack(elytra, 1)));

        ItemStack helmet = stack(new StellarExoItem(GearEffect.Kind.EXO_HELMET), 1);
        StellarGear.setTier(helmet, 5);
        assertFalse(AnvilLogic.canInstallWings(helmet, stack(elytra, 1)));

        ItemStack drill = stack(new StellarDrillItem(), 1);
        StellarGear.setTier(drill, 2);
        StellarGear.setMode(drill, StellarGear.MODE_WIDE);
        StellarGear.setEnergy(drill, 4321);
        ItemStack omni = stack(new OmniMiningUpgradeItem(), 2);
        assertTrue(AnvilLogic.canInstallOmni(drill, omni));
        assertEquals(AnvilLogic.UpgradeKind.OMNI, AnvilLogic.applyUpgrade(drill, omni));
        assertTrue(StellarGear.hasOmni(drill));
        assertEquals(StellarGear.MODE_WIDE, StellarGear.mode(drill) & StellarGear.MODE_WIDE);
        assertEquals(4321, StellarGear.energy(drill));
        assertEquals(1, omni.stackSize);
        assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(drill, omni));

        ItemStack blade = stack(new StellarBladeItem(), 1);
        assertFalse(AnvilLogic.canInstallOmni(blade, stack(new OmniMiningUpgradeItem(), 1)));
    }

    @Test
    void moduleInstallAndRemovalKeepGearStateAndReturnTheModuleItem() {
        StellarModuleItem moduleItem = new StellarModuleItem(StellarModule.EFFICIENCY);
        Item previous = GearModules.ITEMS.put(StellarModule.EFFICIENCY, moduleItem);
        try {
            ItemStack drill = stack(new StellarDrillItem(), 1);
            StellarGear.setTier(drill, 2);
            StellarGear.setEnergy(drill, 9999);
            drill.setStackDisplayName("Módulo");
            ItemStack modules = stack(moduleItem, 3);
            assertTrue(AnvilLogic.isAddon(modules));
            assertTrue(AnvilLogic.canUpgrade(drill, modules));
            assertEquals(AnvilLogic.UpgradeKind.MODULE, AnvilLogic.applyUpgrade(drill, modules));
            assertEquals(2, modules.stackSize);
            assertEquals(1, GearModules.count(drill, StellarModule.EFFICIENCY));
            assertEquals(AnvilLogic.UpgradeKind.MODULE, AnvilLogic.applyUpgrade(drill, modules));
            assertEquals(1, modules.stackSize);
            assertEquals(2, GearModules.count(drill, StellarModule.EFFICIENCY));
            assertEquals(9999, StellarGear.energy(drill));
            assertEquals(
                "Módulo",
                drill.getTagCompound()
                    .getCompoundTag("display")
                    .getString("Name"));

            ItemStack incompatible = stack(moduleItem, 1);
            ItemStack blade = stack(new StellarBladeItem(), 1);
            StellarGear.setTier(blade, 2);
            // Efficiency only fits the drill.
            assertFalse(AnvilLogic.canUpgrade(blade, incompatible));
            assertEquals(AnvilLogic.UpgradeKind.NONE, AnvilLogic.applyUpgrade(blade, incompatible));
            assertEquals(1, incompatible.stackSize);

            ItemStack removed = AnvilLogic.takeModule(drill, StellarModule.EFFICIENCY);
            assertNotNull(removed);
            assertEquals(moduleItem, removed.getItem());
            assertEquals(1, removed.stackSize);
            assertEquals(1, GearModules.count(drill, StellarModule.EFFICIENCY));
            assertEquals(9999, StellarGear.energy(drill));
            assertEquals(
                "Módulo",
                drill.getTagCompound()
                    .getCompoundTag("display")
                    .getString("Name"));

            GearModules.ITEMS.remove(StellarModule.EFFICIENCY);
            ItemStack unresolved = AnvilLogic.takeModule(drill, StellarModule.EFFICIENCY);
            assertNull(unresolved);
            assertEquals(1, GearModules.count(drill, StellarModule.EFFICIENCY));
            assertNull(AnvilLogic.takeModule(drill, StellarModule.FORTUNE));
        } finally {
            if (previous == null) {
                GearModules.ITEMS.remove(StellarModule.EFFICIENCY);
            } else {
                GearModules.ITEMS.put(StellarModule.EFFICIENCY, previous);
            }
        }
    }

    @Test
    void resonanceChecksBladeTierCapAndPaymentFromMainInventory() {
        ItemStack blade = stack(new StellarBladeItem(), 1);
        StellarGear.setTier(blade, 2);
        StellarGear.setResonance(blade, 3);
        assertEquals(4, AnvilLogic.resonanceCost(blade));
        assertTrue(AnvilLogic.canResonate(blade));

        ItemStack drill = stack(new StellarDrillItem(), 1);
        StellarGear.setResonance(drill, 0);
        assertFalse(AnvilLogic.canResonate(drill));
        assertFalse(AnvilLogic.canResonate(null));

        ForgeConfig.setResonanceCap(3);
        assertFalse(AnvilLogic.canResonate(blade));
        ForgeConfig.setResonanceCap(4);
        assertTrue(AnvilLogic.canResonate(blade));
        ForgeConfig.setResonanceCap(0);
        assertFalse(AnvilLogic.canResonate(blade));
        ForgeConfig.setResonanceCap(-1);
        assertTrue(AnvilLogic.canResonate(blade));

        ItemStack chronon = stack(ForgeMaterials.CHRONON, 1);
        ItemStack[] inventory = { stack(ForgeMaterials.CHRONON, 2), stack(ForgeMaterials.STAR_SHARD, 5), null,
            stack(ForgeMaterials.CHRONON, 1) };
        assertEquals(3, AnvilLogic.countChronon(inventory));
        assertFalse(AnvilLogic.payChronon(inventory, 4, false));
        assertEquals(3, AnvilLogic.countChronon(inventory));
        assertTrue(AnvilLogic.payChronon(inventory, 3, false));
        assertEquals(0, AnvilLogic.countChronon(inventory));
        assertNull(inventory[0]);
        assertNotNull(inventory[1]);
        assertNull(inventory[3]);
        assertTrue(AnvilLogic.payChronon(new ItemStack[0], 5, true));
        assertFalse(AnvilLogic.payChronon(new ItemStack[0], 1, false));
        assertEquals(0, AnvilLogic.count(new ItemStack[] { chronon }, ForgeMaterials.CHRONON) - 1);
    }

    @Test
    void givingModulesStacksUpToMaxAndReturnsOnlyTheOverflow() {
        Item module = new StellarModuleItem(StellarModule.EFFICIENCY);
        ItemStack[] inventory = { stack(module, 15), null, stack(ForgeMaterials.STAR_SHARD, 64) };
        ItemStack removed = stack(module, 2);
        ItemStack leftover = AnvilLogic.giveToMain(inventory, removed);
        assertEquals(16, inventory[0].stackSize);
        assertEquals(1, inventory[1].stackSize);
        assertEquals(module, inventory[1].getItem());
        assertEquals(64, inventory[2].stackSize);
        assertNull(leftover);
        assertEquals(0, removed.stackSize);

        ItemStack[] full = { stack(module, 16), stack(module, 16) };
        ItemStack overflow = AnvilLogic.giveToMain(full, stack(module, 1));
        assertNotNull(overflow);
        assertEquals(1, overflow.stackSize);
        assertEquals(module, overflow.getItem());
        assertEquals(16, full[0].stackSize);
        assertEquals(16, full[1].stackSize);
    }
}
