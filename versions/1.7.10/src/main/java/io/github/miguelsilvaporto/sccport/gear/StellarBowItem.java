package io.github.miguelsilvaporto.sccport.gear;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.ArrowNockEvent;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sound.client.FxSounds;

/**
 * Stellar Bow adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * StellarBowItem.java. With FE it shoots plasma arrows without needing arrows;
 * without FE (or without 100 FE) it behaves like a normal bow.
 */
public class StellarBowItem extends ItemBow implements StellarGearItem {

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;
    @SideOnly(Side.CLIENT)
    private IIcon[] designIcons;
    @SideOnly(Side.CLIENT)
    private IIcon[][] pullIcons;
    @SideOnly(Side.CLIENT)
    private IIcon[][] pullDesignIcons;

    public StellarBowItem() {
        super();
        setMaxDamage(0);
        setMaxStackSize(1);
        setHasSubtypes(true);
        setUnlocalizedName("stellar_bow");
    }

    @Override
    public GearEffect.Kind kind() {
        return GearEffect.Kind.BOW;
    }

    public static boolean plasma(ItemStack stack) {
        return StellarGear.energy(stack) > 0 && StellarGear.hasEnergy(stack, StellarGear.FE_ARROW);
    }

    public static int drawTicks(ItemStack stack) {
        if (!plasma(stack)) {
            return 20;
        }
        int level = GearModules.level(stack, StellarModule.QUICK_DRAW);
        return Math.max(5, StellarGear.BOW_DRAW[StellarGear.tier(stack)] - level * 3);
    }

    public static boolean isDrawChime(ItemStack stack, int elapsedTicks) {
        return plasma(stack) && elapsedTicks == drawTicks(stack);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onUsingTick(ItemStack stack, EntityPlayer player, int count) {
        if (player == null || player.worldObj == null || !player.worldObj.isRemote) {
            return;
        }
        int elapsed = getMaxItemUseDuration(stack) - count;
        if (isDrawChime(stack, elapsed)) {
            FxSounds.playUi(SoundCues.BOW_DRAW_CHIME);
        }
    }

    public static float power(ItemStack stack, int useTicks) {
        float f = (float) useTicks / (float) drawTicks(stack);
        f = (f * f + f * 2.0F) / 3.0F;
        return Math.min(1.0F, f);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (GearScreens.opensSettings(player.isSneaking())) {
            if (world.isRemote) {
                GearScreens.openTool(GearScreens.MAIN_HAND);
            }
            return stack;
        }
        if (!plasma(stack)) {
            return super.onItemRightClick(stack, world, player);
        }
        ArrowNockEvent event = new ArrowNockEvent(player, stack);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            return event.result;
        }
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        return stack;
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int count) {
        if (!plasma(stack)) {
            super.onPlayerStoppedUsing(stack, world, player, count);
            if (!world.isRemote) {
                PlayerItems.changed(player);
            }
            return;
        }
        int charge = getMaxItemUseDuration(stack) - count;
        ArrowLooseEvent event = new ArrowLooseEvent(player, stack, charge);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            return;
        }
        charge = event.charge;
        float f = power(stack, charge);
        if (f < 0.1F) {
            return;
        }
        if (!world.isRemote) {
            BowAbilities.fire(world, player, stack, f);
            // Played once on the server: both logical sides call onPlayerStoppedUsing in 1.7.10.
            ServerSounds.playAtEntity(world, player, SoundCues.bowShoot(world.rand.nextFloat(), f));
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
        StellarGear.tooltip(stack, GearEffect.Kind.BOW, tooltip);
    }

    @Override
    public void getSubItems(Item item, net.minecraft.creativetab.CreativeTabs tab, List list) {
        StellarGear.addTieredCreativeStacks(item, list);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        icons = GearIcons.register(register, "stellar_bow");
        designIcons = GearIcons.registerDesign(register, "stellar_bow");
        pullIcons = new IIcon[StellarGear.MAX_TIER + 1][3];
        pullDesignIcons = new IIcon[StellarGear.MAX_TIER + 1][3];
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            String id = StellarGear.tierId(tier);
            for (int pull = 0; pull < 3; pull++) {
                pullIcons[tier][pull] = register
                    .registerIcon(StellarGear.MODID + ":stellar_bow_" + id + "_pulling_" + pull);
                pullDesignIcons[tier][pull] = register
                    .registerIcon(StellarGear.MODID + ":design/stellar_bow_" + id + "_pulling_" + pull);
            }
        }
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

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack stack, int pass, EntityPlayer player, ItemStack usingItem, int useRemaining) {
        if (usingItem == stack && useRemaining > 0) {
            int charge = getMaxItemUseDuration(stack) - useRemaining;
            int draw = drawTicks(stack);
            int frame = charge >= draw * 9 / 10 ? 2 : (charge >= draw * 65 / 100 ? 1 : 0);
            int tier = StellarGear.tier(stack);
            if (GearDesign.design(stack) != null && pullDesignIcons != null) {
                return pullDesignIcons[tier][frame];
            }
            if (pullIcons != null) {
                return pullIcons[tier][frame];
            }
        }
        return GearIcons.pick(icons, designIcons, stack);
    }
}
