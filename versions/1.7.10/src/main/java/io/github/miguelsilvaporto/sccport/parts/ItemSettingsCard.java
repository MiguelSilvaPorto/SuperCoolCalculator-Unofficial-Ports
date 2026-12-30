/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Settings Card item, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SettingsCardItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

public class ItemSettingsCard extends Item {

    private static final String CARD = "scc_parts:card";
    private static final String SOURCE = "source";
    private static final String SETTINGS = "settings";

    public ItemSettingsCard() {
        setMaxStackSize(1);
        setUnlocalizedName("settings_card");
        setTextureName(SccPort.MODID + ":settings_card");
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        return player.isSneaking() ? copy(world, x, y, z, stack, player) : paste(world, x, y, z, stack, player);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (stack == null || player == null || world == null || !player.isSneaking()) {
            return stack;
        }
        if (world.isRemote) {
            return stack;
        }
        NBTTagCompound container = cardTag(stack);
        if (container == null) {
            say(player, "scc.msg.card.alreadyempty");
            return stack;
        }
        container.removeTag(CARD);
        if (container.hasNoTags()) {
            stack.setTagCompound(null);
        }
        say(player, "scc.msg.card.cleared");
        markDirty(player);
        return stack;
    }

    private static boolean copy(World world, int x, int y, int z, ItemStack stack, EntityPlayer player) {
        TileEntity tile = tileAt(world, x, y, z);
        if (!(tile instanceof SettingsCardHost)) {
            say(player, "scc.msg.card.wrongblock");
            return false;
        }
        Block block = world.getBlock(x, y, z);
        String kind = Block.blockRegistry.getNameForObject(block);
        if (kind == null || kind.isEmpty()) {
            say(player, "scc.msg.card.wrongblock");
            return false;
        }
        NBTTagCompound settings;
        try {
            settings = ((SettingsCardHost) tile).copySettings();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Settings Card operation failed",
                ignored);
            settings = null;
        }
        if (settings == null) {
            settings = new NBTTagCompound();
        }
        NBTTagCompound container = new NBTTagCompound();
        NBTTagCompound card = new NBTTagCompound();
        card.setString(SOURCE, kind);
        card.setTag(SETTINGS, settings.copy());
        container.setTag(CARD, card);
        stack.setTagCompound(container);
        markDirty(player);
        world.playSoundAtEntity(player, SccPort.MODID + ":ui_click", 0.5F, 1.5F);
        say(player, "scc.msg.card.copied", block.getLocalizedName());
        return true;
    }

    private static boolean paste(World world, int x, int y, int z, ItemStack stack, EntityPlayer player) {
        NBTTagCompound card = cardTag(stack);
        if (card == null || !card.hasKey(SETTINGS, 10)) {
            say(player, "scc.msg.card.empty");
            return false;
        }
        TileEntity tile = tileAt(world, x, y, z);
        if (!(tile instanceof SettingsCardHost)) {
            say(player, "scc.msg.card.wrongblock");
            return false;
        }
        Block block = world.getBlock(x, y, z);
        String kind = Block.blockRegistry.getNameForObject(block);
        String source = card.getString(SOURCE);
        if (kind == null || source == null || !kind.equals(source)) {
            say(player, "scc.msg.card.mismatch", sourceName(source), block.getLocalizedName());
            return false;
        }
        boolean applied;
        try {
            applied = ((SettingsCardHost) tile).pasteSettings(
                (NBTTagCompound) card.getCompoundTag(SETTINGS)
                    .copy());
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Settings Card operation failed",
                ignored);
            applied = false;
        }
        if (!applied) {
            say(player, "scc.msg.card.mismatch", sourceName(source), block.getLocalizedName());
            return false;
        }
        world.playSoundAtEntity(player, SccPort.MODID + ":ui_click", 0.5F, 0.95F);
        say(player, "scc.msg.card.pasted", block.getLocalizedName());
        return true;
    }

    private static TileEntity tileAt(World world, int x, int y, int z) {
        try {
            if (!world.blockExists(x, y, z)) {
                return null;
            }
            return world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Settings Card operation failed",
                ignored);
            return null;
        }
    }

    private static NBTTagCompound cardTag(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound container = stack.getTagCompound();
        if (container == null || !container.hasKey(CARD, 10)) {
            return null;
        }
        return container.getCompoundTag(CARD);
    }

    private static String sourceName(String kind) {
        if (kind == null || kind.isEmpty()) {
            return "?";
        }
        try {
            Object block = Block.blockRegistry.getObject(kind);
            if (block instanceof Block) {
                String name = ((Block) block).getLocalizedName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Settings Card operation failed",
                ignored);
            // Fall back to the raw registry name.
        }
        return kind;
    }

    private static void say(EntityPlayer player, String key, Object... args) {
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation(key, args));
        }
    }

    private static void markDirty(EntityPlayer player) {
        PlayerItems.changed(player);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        NBTTagCompound card = cardTag(stack);
        String line;
        if (card == null) {
            line = StatCollector.translateToLocal("scc.tooltip.card.empty");
        } else {
            line = StatCollector
                .translateToLocalFormatted("scc.tooltip.card.holds", sourceName(card.getString(SOURCE)));
        }
        if (line != null && !line.isEmpty()
            && !line.equals("scc.tooltip.card.empty")
            && !line.startsWith("scc.tooltip.card.holds")) {
            TooltipLines.add(tooltip, line);
        }
        String help = StatCollector.translateToLocal("scc.tooltip.card.help");
        if (help != null && !help.isEmpty() && !help.equals("scc.tooltip.card.help")) {
            TooltipLines.add(tooltip, help);
        }
    }
}
