/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Design Brush item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/DesignBrushItem.java and network/DesignBrushPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;
import java.util.regex.Pattern;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Brush item: stores a design id in NBT, paints Stellar Gear in optional offhand or through its window. */
public final class DesignBrushItem extends Item {

    public static final String TAG_DESIGN = "BrushDesign";
    private static final Pattern ID = Pattern.compile("[a-z_]{1,32}");

    public DesignBrushItem() {
        setMaxStackSize(1);
        setUnlocalizedName("design_brush");
        setTextureName(ToolsMod.MODID + ":design_brush");
    }

    public static boolean validId(String id) {
        return id != null && (id.isEmpty() || ID.matcher(id)
            .matches());
    }

    /** Selected design id, or null for Standard / missing / invalid. */
    public static String design(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof DesignBrushItem) || stack.stackTagCompound == null) {
            return null;
        }
        if (!stack.stackTagCompound.hasKey(TAG_DESIGN, 8)) {
            return null;
        }
        String id = stack.stackTagCompound.getString(TAG_DESIGN);
        return id == null || id.isEmpty() || !GearDesign.COLORS.containsKey(id) ? null : id;
    }

    /** Stores a design id; empty/null clears it to Standard. Invalid ids are rejected. */
    public static boolean setDesign(ItemStack stack, String id) {
        if (stack == null || !(stack.getItem() instanceof DesignBrushItem)) {
            return false;
        }
        String value = id == null ? "" : id;
        if (!validId(value)) {
            return false;
        }
        if (!value.isEmpty() && !GearDesign.COLORS.containsKey(value)) {
            return false;
        }
        if (value.isEmpty()) {
            if (stack.stackTagCompound != null) {
                stack.stackTagCompound.removeTag(TAG_DESIGN);
                if (stack.stackTagCompound.hasNoTags()) {
                    stack.stackTagCompound = null;
                }
            }
        } else {
            if (stack.stackTagCompound == null) {
                stack.stackTagCompound = new NBTTagCompound();
            }
            stack.stackTagCompound.setString(TAG_DESIGN, value);
        }
        return true;
    }

    public static String nameKey(String design) {
        return design == null || design.isEmpty() ? "scc.brush.standard" : "scc.design." + design;
    }

    public static String name(String design) {
        return StatCollector.translateToLocal(nameKey(design));
    }

    public static String designName(ItemStack stack) {
        return name(design(stack));
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world == null || player == null) {
            return stack;
        }
        if (world.isRemote) {
            // On the client the offhand gear is painted on the server; otherwise open the design window.
            if (!player.isSneaking()) {
                ItemStack off = OffhandCompat.getOffhand(player);
                if (off != null && GearDesign.paintable(off)) {
                    return stack;
                }
            }
            ToolsClientHooks.openBrush();
            return stack;
        }
        if (!player.isSneaking()) {
            ItemStack off = OffhandCompat.getOffhand(player);
            if (off != null && GearDesign.paintable(off)) {
                String selected = design(stack);
                if (GearDesign.apply(off, selected)) {
                    player.addChatMessage(
                        new ChatComponentTranslation(
                            "scc.brush.painted_gear",
                            safeName(off),
                            StatCollector.translateToLocal(nameKey(selected))));
                    if (player.worldObj != null) {
                        ServerSounds.playAt(
                            world,
                            player.posX,
                            player.posY + player.getEyeHeight(),
                            player.posZ,
                            "dig.cloth",
                            0.8F,
                            1.4F);
                    }
                } else {
                    player.addChatMessage(
                        new ChatComponentTranslation(
                            "scc.brush.gear_same",
                            StatCollector.translateToLocal(nameKey(selected))));
                }
                if (player instanceof EntityPlayerMP) {
                    BrushPaintHandler.syncSlot(
                        (EntityPlayerMP) player,
                        BrushPaintHandler.slotOf(player, off),
                        off);
                }
                return stack;
            }
        }
        return stack;
    }

    /** Server-side helper used by tests and optional Backhand painting. */
    public static boolean paintOffhand(EntityPlayer player, ItemStack brush) {
        if (player == null || brush == null || !(brush.getItem() instanceof DesignBrushItem)) {
            return false;
        }
        ItemStack off = OffhandCompat.getOffhand(player);
        if (off == null || !GearDesign.paintable(off)) {
            return false;
        }
        String selected = design(brush);
        if (GearDesign.apply(off, selected)) {
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.brush.painted_gear",
                    safeName(off),
                    StatCollector.translateToLocal(nameKey(selected))));
            if (player.worldObj != null) {
                ServerSounds.playAt(
                    player.worldObj,
                    player.posX,
                    player.posY + player.getEyeHeight(),
                    player.posZ,
                    "dig.cloth",
                    0.8F,
                    1.4F);
            }
        } else {
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.brush.gear_same",
                    StatCollector.translateToLocal(nameKey(selected))));
        }
        if (player instanceof EntityPlayerMP) {
            BrushPaintHandler.syncSlot((EntityPlayerMP) player, BrushPaintHandler.slotOf(player, off), off);
        }
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String selected = design(stack);
        String display = (selected == null ? EnumChatFormatting.GOLD : EnumChatFormatting.GOLD)
            + StatCollector.translateToLocal(nameKey(selected));
        tooltip.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocalFormatted("scc.brush.tip.design", display));
        tooltip.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.brush.tip.gear"));
        tooltip.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.brush.tip.choose"));
    }

    private static String safeName(ItemStack stack) {
        try {
            return stack.getDisplayName();
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
