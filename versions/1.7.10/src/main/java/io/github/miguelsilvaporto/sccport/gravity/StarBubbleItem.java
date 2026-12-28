/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Bubble,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/StarBubbleItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

public class StarBubbleItem extends Item {

    static final int PASSIVE = 1;
    static final int SMALL = 2;
    static final int HOSTILE = 3;
    private static final String CREATURE = "SccBubbleMob";
    private static final String KIND = "SccBubbleKind";
    private static final String[] ICONS = { "", "_passive", "_small", "_hostile" };

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    public StarBubbleItem() {
        setUnlocalizedName("star_bubble");
        setTextureName(GravityMod.MODID + ":star_bubble");
        setMaxStackSize(16);
    }

    static boolean filled(ItemStack stack) {
        return stack.hasTagCompound() && stack.getTagCompound()
            .hasKey(CREATURE, 10);
    }

    static NBTTagCompound creature(ItemStack stack) {
        return filled(stack) ? stack.getTagCompound()
            .getCompoundTag(CREATURE) : null;
    }

    static int kind(ItemStack stack) {
        return filled(stack) ? Math.max(
            0,
            Math.min(
                HOSTILE,
                stack.getTagCompound()
                    .getInteger(KIND)))
            : 0;
    }

    static ItemStack fill(NBTTagCompound creature, int kind) {
        ItemStack stack = new ItemStack(GravityContent.BUBBLE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(CREATURE, creature);
        tag.setInteger(KIND, kind);
        stack.setTagCompound(tag);
        return stack;
    }

    @Override
    public int getItemStackLimit(ItemStack stack) {
        return filled(stack) ? 1 : super.getItemStackLimit(stack);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.uncommon;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (!filled(stack)) {
            return false;
        }
        return world.isRemote || release(stack, player, world, x, y, z, side);
    }

    /** The bubble is only emptied once the creature is in the world. */
    static boolean release(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side) {
        if (world.getBlock(x, y, z)
            .getCollisionBoundingBoxFromPool(world, x, y, z) != null) {
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
        }
        if (!GravityProtection.mayPlace(player, world, x, y, z)) {
            GravityNotices.refuse(player, "scc.lasso.no.claim");
            return false;
        }
        Entity entity = EntityList.createEntityFromNBT((NBTTagCompound) creature(stack).copy(), world);
        if (entity != null) {
            entity.dimension = world.provider.dimensionId;
            entity.setLocationAndAngles(
                x + 0.5D,
                y,
                z + 0.5D,
                MathHelper.wrapAngleTo180_float(player.rotationYaw + 180.0F),
                0.0F);
            entity.motionX = 0.0D;
            entity.motionY = 0.0D;
            entity.motionZ = 0.0D;
            entity.fallDistance = 0.0F;
        }
        if (entity == null || entity.isEntityInsideOpaqueBlock()
            || entity instanceof IMob && world.difficultySetting == EnumDifficulty.PEACEFUL
            || !world.spawnEntityInWorld(entity)) {
            GravityNotices.refuse(player, "scc.bubble.broken");
            return false;
        }
        empty(stack, player);
        PlayerItems.changed(player);
        double middle = y + entity.height / 2.0F;
        Sparks.burst(
            world,
            SparkKind.END_ROD,
            x + 0.5D,
            middle,
            z + 0.5D,
            20,
            entity.width / 2.0F,
            entity.height / 2.0F,
            entity.width / 2.0F,
            0.05D);
        ServerSounds.playAt(world, x + 0.5D, y, z + 0.5D, SccSoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 1.2F);
        return true;
    }

    private static void empty(ItemStack stack, EntityPlayer player) {
        ItemStack empty = new ItemStack(stack.getItem());
        if (stack.stackSize <= 1) {
            // The stack itself, too: the game still works with it after this click.
            stack.setTagCompound(null);
            return;
        }
        stack.stackSize--;
        if (!player.inventory.addItemStackToInventory(empty)) {
            player.worldObj.spawnEntityInWorld(
                new EntityItem(player.worldObj, player.posX, player.boundingBox.minY + 0.5D, player.posZ, empty));
        }
    }

    private static String creatureName(NBTTagCompound creature) {
        String key = "entity." + creature.getString("id") + ".name";
        return StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : creature.getString("id");
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        NBTTagCompound creature = creature(stack);
        return creature == null ? super.getItemStackDisplayName(stack)
            : StatCollector.translateToLocalFormatted("item.star_bubble.filled", creatureName(creature));
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        NBTTagCompound creature = creature(stack);
        if (creature == null) {
            Gadgets.tipLines("star_bubble", lines);
            return;
        }
        if (!creature.getString("CustomName")
            .isEmpty()) {
            lines.add(EnumChatFormatting.AQUA + "\"" + creature.getString("CustomName") + "\"");
        }
        if (creature.hasKey("HealF", 99)) {
            lines.add(
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.bubble.health",
                    Integer.valueOf(Math.round(creature.getFloat("HealF")))));
        }
        lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.bubble.release"));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerIcons(IIconRegister register) {
        icons = new IIcon[ICONS.length];
        for (int i = 0; i < icons.length; i++) {
            icons[i] = register.registerIcon(getIconString() + ICONS[i]);
        }
        itemIcon = icons[0];
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIconIndex(ItemStack stack) {
        return icons[kind(stack)];
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(ItemStack stack, int pass) {
        return icons[kind(stack)];
    }
}
