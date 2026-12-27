package io.github.miguelsilvaporto.sccport.gear;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Stellar Blade adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * StellarBladeItem.java and StellarGear.bladeAttributes.
 * Damage modifier = BLADE_DAMAGE[tier] + resonance; with the player's base 1 this is 9..31.
 */
public class StellarBladeItem extends ItemSword implements StellarGearItem {

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;
    @SideOnly(Side.CLIENT)
    private IIcon[] designIcons;

    public StellarBladeItem() {
        super(Item.ToolMaterial.EMERALD);
        setMaxDamage(0);
        setMaxStackSize(1);
        setHasSubtypes(true);
        setUnlocalizedName("stellar_blade");
    }

    @Override
    public GearEffect.Kind kind() {
        return GearEffect.Kind.BLADE;
    }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(ItemStack stack) {
        return modifiersFor(stack);
    }

    public static Multimap<String, AttributeModifier> modifiersFor(ItemStack stack) {
        HashMultimap<String, AttributeModifier> map = HashMultimap.create();
        double damage = StellarGear.bladeDamage(stack);
        map.put(
            SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
            new AttributeModifier(field_111210_e, "Weapon modifier", damage, 0));
        return map;
    }

    @Override
    public Multimap<String, AttributeModifier> getItemAttributeModifiers() {
        HashMultimap<String, AttributeModifier> map = HashMultimap.create();
        map.put(
            SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
            new AttributeModifier(field_111210_e, "Weapon modifier", StellarGear.BLADE_DAMAGE[0], 0));
        return map;
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        if (attacker != null && !attacker.worldObj.isRemote) {
            EntityPlayer player = attacker instanceof EntityPlayer ? (EntityPlayer) attacker : null;
            if (StellarGear.energy(stack) > 0 && !StellarGear.use(stack, StellarGear.FE_HIT, player)) {
                StellarGear.setEnergy(stack, 0);
            }
            if (player != null && StellarGear.active(stack, GearEffect.RED_HARVEST) && StellarGear.energy(stack) > 0) {
                // Looting +1 is part of the drops; the healing half-heart is handled on the kill event.
            }
        }
        return true;
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z,
        EntityLivingBase entity) {
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote && player != null && !player.isSneaking()) {
            GearEvents.trySunFlash(player, stack);
        }
        return stack;
    }

    @Override
    public int getItemEnchantability() {
        return 15;
    }

    @Override
    public int getItemEnchantability(ItemStack stack) {
        return 15;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        int capacity = StellarGear.capacity(stack);
        if (capacity <= 0) {
            return 0.0D;
        }
        return 1.0D - (double) StellarGear.energy(stack) / (double) capacity;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return 0;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        StellarGear.tooltip(stack, GearEffect.Kind.BLADE, tooltip);
    }

    @Override
    public void getSubItems(Item item, net.minecraft.creativetab.CreativeTabs tab, List list) {
        StellarGear.addTieredCreativeStacks(item, list);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        icons = GearIcons.register(register, "stellar_blade");
        designIcons = GearIcons.registerDesign(register, "stellar_blade");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int metadata) {
        return icons == null ? null : icons[Math.max(0, Math.min(StellarGear.MAX_TIER, metadata))];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack stack, int pass) {
        return GearIcons.pick(icons, designIcons, stack);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconIndex(ItemStack stack) {
        return GearIcons.pick(icons, designIcons, stack);
    }
}
