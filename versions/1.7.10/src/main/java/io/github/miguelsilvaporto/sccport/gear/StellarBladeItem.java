package io.github.miguelsilvaporto.sccport.gear;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sound.client.FxSounds;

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
            spendHit(stack, player);
        }
        return true;
    }

    /** One blade hit costs 100 FE; a failed payment leaves the blade empty. */
    static boolean spendHit(ItemStack stack, EntityPlayer player) {
        if (StellarGear.energy(stack) <= 0) {
            return false;
        }
        if (!StellarGear.use(stack, StellarGear.FE_HIT, player)) {
            StellarGear.setEnergy(stack, 0);
        }
        return true;
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z,
        EntityLivingBase entity) {
        return true;
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player == null || world == null || player.isSneaking()) {
            return false;
        }
        return GearLink.tryLink(stack, world, x, y, z, player);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player == null) {
            return stack;
        }
        if (GearScreens.opensSettings(player.isSneaking())) {
            if (world.isRemote) {
                GearScreens.openTool(GearScreens.MAIN_HAND);
            }
            return stack;
        }
        if (StellarGear.active(stack, GearEffect.TIME_STOP)) {
            player.setItemInUse(stack, getMaxItemUseDuration(stack));
            return stack;
        }
        if (StellarGear.active(stack, GearEffect.SUN_FLASH) && !world.isRemote) {
            BladeAbilities.flash(player, stack);
        }
        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.bow;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onUsingTick(ItemStack stack, EntityPlayer player, int count) {
        if (player == null || player.worldObj == null || !player.worldObj.isRemote) {
            return;
        }
        int held = getMaxItemUseDuration(stack) - count;
        if (BladeAbilities.chargeChime(held)) {
            FxSounds.playUi(SoundCues.BLADE_CHARGE_CHIME);
        }
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int timeLeft) {
        if (player == null || world == null) {
            return;
        }
        int held = getMaxItemUseDuration(stack) - timeLeft;
        int action = BladeAbilities.releaseAction(held);
        if (world.isRemote) {
            if (action == BladeAbilities.RELEASE_FLASH && BladeAbilities.flashReady(player, stack)) {
                BladeAbilities.predictFlash(player);
            }
            return;
        }
        if (action == BladeAbilities.RELEASE_TIMESTOP) {
            BladeAbilities.timeStop(player, stack);
        } else if (StellarGear.active(stack, GearEffect.SUN_FLASH)) {
            BladeAbilities.flash(player, stack);
        }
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
