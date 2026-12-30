package io.github.miguelsilvaporto.sccport.gear;

import java.util.List;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;

/**
 * Stellar Exo armour adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * StellarExoItem.java. It never uses durability; protection is 1.21-style
 * armour/toughness (through ISpecialArmor) plus the FE star hull and plasma shield.
 */
public class StellarExoItem extends ItemArmor implements StellarGearItem, ISpecialArmor {

    private final GearEffect.Kind kind;
    private final String name;

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;
    @SideOnly(Side.CLIENT)
    private IIcon[] designIcons;

    public StellarExoItem(GearEffect.Kind kind) {
        super(ItemArmor.ArmorMaterial.DIAMOND, 3, armorTypeFor(kind));
        this.kind = kind;
        this.name = nameFor(kind);
        setMaxDamage(0);
        setMaxStackSize(1);
        setHasSubtypes(true);
        setUnlocalizedName(name);
    }

    private static int armorTypeFor(GearEffect.Kind kind) {
        switch (kind) {
            case EXO_HELMET:
                return 0;
            case EXO_CHEST:
                return 1;
            case EXO_LEGS:
                return 2;
            case EXO_BOOTS:
                return 3;
            default:
                throw new IllegalArgumentException("Not an Exo armour slot: " + kind);
        }
    }

    private static String nameFor(GearEffect.Kind kind) {
        switch (kind) {
            case EXO_HELMET:
                return "stellar_exo_helmet";
            case EXO_CHEST:
                return "stellar_exo_chestplate";
            case EXO_LEGS:
                return "stellar_exo_leggings";
            case EXO_BOOTS:
                return "stellar_exo_boots";
            default:
                return "stellar_exo_helmet";
        }
    }

    @Override
    public GearEffect.Kind kind() {
        return kind;
    }

    public String baseName() {
        return name;
    }

    /** Resource path of the worn 3D texture; the design layer is the grayscale overlay mask. */
    public static String texturePath(int tier, boolean design) {
        return "textures/models/armor/stellar_exo3d_" + StellarGear.tierId(tier) + (design ? "_design" : "") + ".png";
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, int slot, String type) {
        int tier = StellarGear.tier(stack);
        return StellarGear.MODID + ":" + texturePath(tier, "overlay".equals(type));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ModelBiped getArmorModel(EntityLivingBase entityLiving, ItemStack itemStack, int armorSlot) {
        if (itemStack == null) {
            return null;
        }
        int tier = StellarGear.tier(itemStack);
        io.github.miguelsilvaporto.sccport.client.gear.ExoArmorModel model = io.github.miguelsilvaporto.sccport.client.gear.ExoArmorModel
            .get(tier, armorSlot);
        if (model == null) {
            return null;
        }
        model.setDesignColor(GearDesign.color(itemStack));
        return model;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player != null && GearScreens.opensSettings(player.isSneaking())) {
            if (world.isRemote) {
                GearScreens.openTool(GearScreens.MAIN_HAND);
            }
            return stack;
        }
        ItemStack result = super.onItemRightClick(stack, world, player);
        // ItemArmor.onItemRightClick in 1.7.10 has no equip sound; emit the original netherite
        // equip sound once (server only, so the player who equips it hears it once).
        if (!world.isRemote && player != null && result != null && result.stackSize <= 0) {
            PlayerItems.changed(player);
            ServerSounds.playAtEntity(world, player, SoundCues.ARMOR_EQUIP);
        }
        return result;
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
    public int getMaxDamage(ItemStack stack) {
        return 0;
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
    public ArmorProperties getProperties(EntityLivingBase player, ItemStack armor, DamageSource source, double damage,
        int slot) {
        if (source != null && source.isUnblockable()) {
            return new ArmorProperties(0, 0.0D, Integer.MAX_VALUE);
        }
        double ratio = 0.0D;
        if (player != null) {
            ItemStack[] worn = player.getLastActiveItems();
            double defense = GearProtection.exoDefense(worn);
            ratio = GearProtection.pieceRatio(
                GearProtection.exoRatio(defense, GearProtection.exoToughness(worn), damage),
                StellarGear.EXO_DEFENSE[armorType],
                defense);
        }
        return new ArmorProperties(0, Math.max(0.0D, Math.min(0.8D, ratio)), Integer.MAX_VALUE);
    }

    @Override
    public int getArmorDisplay(EntityPlayer player, ItemStack armor, int slot) {
        return damageReduceAmount;
    }

    @Override
    public void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot) {
        // Stellar Exo armour has no durability; the star hull spends FE instead.
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        StellarGear.tooltip(stack, kind, tooltip);
    }

    @Override
    public void getSubItems(Item item, net.minecraft.creativetab.CreativeTabs tab, List list) {
        StellarGear.addTieredCreativeStacks(item, list);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        icons = GearIcons.register(register, name);
        designIcons = GearIcons.registerDesign(register, name);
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
