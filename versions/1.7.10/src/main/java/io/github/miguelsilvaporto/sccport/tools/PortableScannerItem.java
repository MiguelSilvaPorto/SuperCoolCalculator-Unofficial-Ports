/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Portable Scanner item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/PortableScannerItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Right-click block scanner; read-only, opens the scanner window on found storage. */
public final class PortableScannerItem extends Item {

    public static final double REACH = 5.0D;

    public PortableScannerItem() {
        setMaxStackSize(1);
        setUnlocalizedName("portable_scanner");
        setTextureName(ToolsMod.MODID + ":portable_scanner");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world == null || player == null || world.isRemote) {
            return stack;
        }
        MovingObjectPosition hit = rayTrace(player, world);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return stack;
        }
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        int side = hit.sideHit;
        if (!world.blockExists(x, y, z)) {
            return stack;
        }
        if (!player.canPlayerEdit(x, y, z, side, stack)) {
            return stack;
        }
        if (!world.canMineBlock(player, x, y, z)) {
            return stack;
        }
        ScannerContents.Result result = ScannerContents.read(world, x, y, z, side);
        if (!result.found()) {
            StellarPocket.message(player, "scc.msg.scanner.nothing");
            return stack;
        }
        ScannerServer.sendView(player, x, y, z, side, side, true, result);
        return stack;
    }

    public static MovingObjectPosition rayTrace(EntityPlayer player, World world) {
        if (player == null || world == null) {
            return null;
        }
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLookVec();
        Vec3 end = eye.addVector(look.xCoord * REACH, look.yCoord * REACH, look.zCoord * REACH);
        return world.rayTraceBlocks(eye, end, false);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip != null) {
            tooltip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip.portable_scanner"));
        }
    }
}
