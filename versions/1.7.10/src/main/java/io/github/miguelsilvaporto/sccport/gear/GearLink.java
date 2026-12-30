package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Network binding of Stellar Gear, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * GearLink.java. 1.7.10 has no network antenna yet, so the port binds to a Storage Terminal or a
 * Calculator Controller in the same dimension within 32 blocks.
 */
public final class GearLink {

    public static final double RANGE = 32.0D;
    public static final String TAG_LINK = "link";
    public static final String TAG_DIMENSION = "dim";
    public static final String TAG_X = "x";
    public static final String TAG_Y = "y";
    public static final String TAG_Z = "z";

    public static final class Link {

        public final int dimension;
        public final int x;
        public final int y;
        public final int z;

        public Link(int dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Link)) {
                return false;
            }
            Link other = (Link) obj;
            return dimension == other.dimension && x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            int result = dimension;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }
    }

    private GearLink() {}

    public static Link link(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        NBTTagCompound tag = StellarGear.tag(stack, false);
        if (tag == null || !tag.hasKey(TAG_LINK, 10)) {
            return null;
        }
        NBTTagCompound link = tag.getCompoundTag(TAG_LINK);
        if (!link.hasKey(TAG_DIMENSION) || !link.hasKey(TAG_X) || !link.hasKey(TAG_Y) || !link.hasKey(TAG_Z)) {
            return null;
        }
        return new Link(
            link.getInteger(TAG_DIMENSION),
            link.getInteger(TAG_X),
            link.getInteger(TAG_Y),
            link.getInteger(TAG_Z));
    }

    public static boolean linked(ItemStack stack) {
        return link(stack) != null;
    }

    public static void setLink(ItemStack stack, int dimension, int x, int y, int z) {
        if (stack == null) {
            return;
        }
        NBTTagCompound link = new NBTTagCompound();
        link.setInteger(TAG_DIMENSION, dimension);
        link.setInteger(TAG_X, x);
        link.setInteger(TAG_Y, y);
        link.setInteger(TAG_Z, z);
        StellarGear.tag(stack, true)
            .setTag(TAG_LINK, link);
    }

    public static boolean unlink(ItemStack stack) {
        NBTTagCompound tag = StellarGear.tag(stack, false);
        if (tag == null || !tag.hasKey(TAG_LINK)) {
            return false;
        }
        tag.removeTag(TAG_LINK);
        return true;
    }

    public static boolean isLinkBlock(Block block) {
        return block instanceof BlockStorageTerminal || block instanceof BlockCalculatorController;
    }

    public static boolean inRange(double px, double py, double pz, int x, int y, int z) {
        double dx = px - (x + 0.5D);
        double dy = py - (y + 0.5D);
        double dz = pz - (z + 0.5D);
        return dx * dx + dy * dy + dz * dz <= RANGE * RANGE;
    }

    /** True when the held tool is about to link this block, so the client must not open a window for it. */
    public static boolean attemptsLink(EntityPlayer player, ItemStack stack, World world, int x, int y, int z) {
        if (player == null || world == null || player.isSneaking() || stack == null) {
            return false;
        }
        Item item = stack.getItem();
        if (!(item instanceof StellarBladeItem) && !(item instanceof StellarDrillItem)
            && !(item instanceof io.github.miguelsilvaporto.sccport.orbit.OrbitFormationItem)) {
            return false;
        }
        return isLinkBlock(world.getBlock(x, y, z));
    }

    public static boolean tryLink(ItemStack stack, World world, int x, int y, int z, EntityPlayer player) {
        if (stack == null || world == null || !StellarGear.isGear(stack)) {
            return false;
        }
        if (world.isRemote) {
            return false;
        }
        if (!isLinkBlock(world.getBlock(x, y, z))) {
            return false;
        }
        if (player != null && !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.PUT)) {
            return true;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        setLink(stack, dimension, x, y, z);
        PlayerItems.changed(player);
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation("scc.gear.msg.linked", x, y, z));
        }
        return true;
    }

    public static NetworkView view(EntityPlayer player, ItemStack stack) {
        return view(player, stack, SccSecurity.Right.TAKE);
    }

    public static NetworkView view(EntityPlayer player, ItemStack stack, SccSecurity.Right right) {
        if (player == null || stack == null || player.worldObj == null || player.worldObj.isRemote) {
            return null;
        }
        Link link = link(stack);
        if (link == null) {
            return null;
        }
        World world = player.worldObj;
        if (world.provider == null || world.provider.dimensionId != link.dimension) {
            return null;
        }
        if (!inRange(player.posX, player.posY, player.posZ, link.x, link.y, link.z)) {
            return null;
        }
        if (!world.blockExists(link.x, link.y, link.z) || !isLinkBlock(world.getBlock(link.x, link.y, link.z))) {
            return null;
        }
        TileEntity tile;
        try {
            tile = world.getTileEntity(link.x, link.y, link.z);
        } catch (Throwable ignored) {
            return null;
        }
        if (!(tile instanceof TileEntityStorageTerminal) && !(tile instanceof TileEntityCalculatorController)) {
            return null;
        }
        try {
            NetworkView view = NetworkCache.view(world, link.x, link.y, link.z);
            if (view == null || !SccSecurity.may(player, view, right)) {
                return null;
            }
            return view;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
