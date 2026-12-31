/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Facade item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/FacadeItem.java and network/Facades.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;

/**
 * The facade item: blank or stamped with one block (and its damage value, for GregTech casings
 * and other metadata blocks). Right-click a cable to hide it inside that full block's look.
 */
public class FacadeItem extends Item {

    public static final String TAG_BLOCK = "FacadeBlock";
    public static final String TAG_META = "FacadeMeta";

    public FacadeItem() {
        setMaxStackSize(64);
        setUnlocalizedName("facade");
        setTextureName(SccPort.MODID + ":facade_frame");
    }

    public static ItemStack blank() {
        return new ItemStack(SccPort.facade, 1, 0);
    }

    /** Creates a facade stack that looks like the given block and damage value. */
    public static ItemStack of(Block block, int meta) {
        if (block == null) {
            return blank();
        }
        ItemStack stack = blank();
        stamp(stack, block, meta);
        return stack;
    }

    /** Same, for a specific facade item instance (NEI page building in headless tests). */
    public static ItemStack stackFor(Item item, Block block, int meta) {
        ItemStack stack = new ItemStack(item, 1, 0);
        if (block != null) {
            stamp(stack, block, meta);
        }
        return stack;
    }

    public static void stamp(ItemStack stack, Block block, int meta) {
        if (stack == null || block == null) {
            return;
        }
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        String name = FacadeBlocks.nameOf(block);
        if (name == null) {
            return;
        }
        tag.setString(TAG_BLOCK, name);
        tag.setInteger(TAG_META, meta);
        stack.setTagCompound(tag);
    }

    /** Null for a blank facade or an unknown block. */
    public static FacadeLook lookOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (!tag.hasKey(TAG_BLOCK, 8)) {
            return null;
        }
        Block block = FacadeBlocks.blockFromName(tag.getString(TAG_BLOCK));
        if (block == null) {
            return null;
        }
        int meta = Math.max(0, tag.getInteger(TAG_META));
        return FacadeBlocks.canCover(block, meta) ? new FacadeLook(block, meta) : null;
    }

    public static boolean isBlank(ItemStack stack) {
        return lookOf(stack) == null;
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        FacadeLook look = lookOf(stack);
        if (look == null) {
            return super.getItemStackDisplayName(stack);
        }
        return StatCollector.translateToLocalFormatted("scc.tip.facade.of", look.displayName());
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String line = StatCollector.translateToLocal("scc.tip.facade");
        if (line != null && !line.isEmpty()) {
            tooltip.add(line);
        }
    }

    // Not in onItemUseFirst: what that answers with true on the client is never sent to the server.
    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        return useFacade(stack, player, world, x, y, z);
    }

    private boolean useFacade(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        FacadeLook look = lookOf(stack);
        if (look == null) {
            say(player, "scc.msg.facade.noblock");
            return false;
        }
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        TileEntity tile = world.getTileEntity(x, y, z);
        boolean cable = block instanceof BlockCable && tile instanceof TileEntityCable;
        FacadeHost host = tile instanceof FacadeHost ? (FacadeHost) tile : null;
        if (!cable && host == null) {
            say(player, "scc.msg.facade.nocable");
            return false;
        }
        if ((cable && ((TileEntityCable) tile).hasFacade()) || (host != null && host.hasFacade())) {
            say(player, "scc.msg.facade.already");
            return false;
        }
        if (!io.github.miguelsilvaporto.sccport.security.SccSecurity
            .check(player, world, x, y, z, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.BUILD)) {
            return true;
        }
        if (cable) {
            TileEntityCable cableTile = (TileEntityCable) tile;
            if (!cableTile.setFacade(look.block(), look.meta())) {
                say(player, "scc.msg.facade.noblock");
                return false;
            }
            if (!BlockCable.applyCovered(world, x, y, z, true)) {
                cableTile.clearFacade();
                return false;
            }
        } else if (host != null) {
            if (!host.setFacade(look.block(), look.meta())) {
                say(player, "scc.msg.facade.noblock");
                return false;
            }
        }
        String sound = look.block().stepSound == null ? "dig.stone" : look.block().stepSound.func_150496_b();
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, sound, 1.0F, 1.0F);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            if (stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            PlayerItems.changed(player);
            if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                ((EntityPlayerMP) player).updateHeldItem();
            }
        }
        say(player, "scc.msg.facade.on");
        return true;
    }

    public static void say(EntityPlayer player, String key) {
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation(key));
        }
    }
}
