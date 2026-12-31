/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Design Brush item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/DesignBrushItem.java and network/DesignBrushPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;
import java.util.regex.Pattern;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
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
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!BlockDesigns.paintable(block)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (player.isSneaking()) {
            String picked = BlockDesigns.get(world, x, y, z);
            setDesign(stack, picked);
            StellarPocket.message(player, EnumChatFormatting.WHITE, "scc.brush.picked", name(picked));
            ServerSounds.playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, "random.pop", 0.4F, 1.6F);
            return true;
        }
        String selected = design(stack);
        String current = BlockDesigns.get(world, x, y, z);
        if ((current == null ? "" : current).equals(selected == null ? "" : selected)) {
            return true;
        }
        BlockDesigns.set(world, x, y, z, selected);
        StellarPocket
            .message(player, EnumChatFormatting.WHITE, "scc.brush.painted", name(selected));
        ServerSounds.playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, "dig.cloth", 0.8F, 1.2F);
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        ItemStack off = player.isSneaking() ? null : OffhandCompat.getOffhand(player);
        if (GearDesign.paintable(off)) {
            if (!world.isRemote) {
                paint(player, stack, off);
            }
        } else if (world.isRemote) {
            ToolsClientHooks.openBrush();
        }
        return stack;
    }

    /** Gives the gear the design of the brush and tells the player; false when nothing changed. */
    static boolean paint(EntityPlayer player, ItemStack brush, ItemStack gear) {
        String design = design(brush);
        IChatComponent name = new ChatComponentTranslation(nameKey(design));
        if (!GearDesign.apply(gear, design)) {
            StellarPocket.message(player, EnumChatFormatting.WHITE, "scc.brush.gear_same", name);
            return false;
        }
        PlayerItems.changed(player);
        StellarPocket
            .message(player, EnumChatFormatting.WHITE, "scc.brush.painted_gear", StellarPocket.nameOf(gear), name);
        // The brush sound came with archaeology; wool is the nearest one 1.7.10 has.
        ServerSounds.playAt(player.worldObj, player.posX, player.posY, player.posZ, "dig.cloth", 0.8F, 1.4F);
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String selected = design(stack);
        String display = EnumChatFormatting.GOLD + StatCollector.translateToLocal(nameKey(selected));
        tooltip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted("scc.brush.tip.design", display));
        tooltip.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.brush.tip.paint"));
        tooltip.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.brush.tip.pick"));
        tooltip.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.brush.tip.choose"));
        tooltip.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.brush.tip.gear"));
    }
}
