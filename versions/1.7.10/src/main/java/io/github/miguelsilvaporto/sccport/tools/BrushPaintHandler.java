/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server handler of BrushPaintMessage.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Paints a carried Stellar Gear stack with the held brush design. */
public final class BrushPaintHandler implements IMessageHandler<BrushPaintMessage, IMessage> {

    @Override
    public IMessage onMessage(BrushPaintMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            BrushPaintHandler.handle(ctx.getServerHandler().playerEntity, message.slot());
        } catch (RuntimeException ignored) {
            // Invalid paint messages never disconnect the player; the gear stays unchanged.
        }
        return null;
    }

    public static boolean handle(EntityPlayer player, int slot) {
        if (player == null || player.inventory == null || !BrushPaintMessage.validSlot(slot)) {
            return false;
        }
        ItemStack brush = BrushDesignHandler.findBrush(player);
        if (brush == null) {
            return false;
        }
        ItemStack target = stackAt(player, slot);
        if (!GearDesign.paintable(target)) {
            return false;
        }
        String design = DesignBrushItem.design(brush);
        if (GearDesign.apply(target, design)) {
            String name = target.getDisplayName();
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.brush.painted_gear",
                    name,
                    StatCollector.translateToLocal(DesignBrushItem.nameKey(design))));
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
                    StatCollector.translateToLocal(DesignBrushItem.nameKey(design))));
        }
        player.inventory.markDirty();
        if (player instanceof EntityPlayerMP) {
            syncSlot((EntityPlayerMP) player, slot, target);
        }
        return true;
    }

    /** Slot 0..3 armor inventory, 4..39 main inventory. */
    public static ItemStack stackAt(EntityPlayer player, int slot) {
        if (player == null || player.inventory == null || !BrushPaintMessage.validSlot(slot)) {
            return null;
        }
        if (slot < BrushPaintMessage.ARMOR_SLOTS) {
            return player.inventory.armorInventory[slot];
        }
        int main = slot - BrushPaintMessage.ARMOR_SLOTS;
        return main >= 0 && main < player.inventory.mainInventory.length ? player.inventory.mainInventory[main] : null;
    }

    /** The slot index for a carried stack, or -1 when not found. */
    public static int slotOf(EntityPlayer player, ItemStack target) {
        if (player == null || player.inventory == null || target == null) {
            return -1;
        }
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            if (player.inventory.armorInventory[i] == target) {
                return i;
            }
        }
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            if (player.inventory.mainInventory[i] == target) {
                return BrushPaintMessage.ARMOR_SLOTS + i;
            }
        }
        return -1;
    }

    static void syncSlot(EntityPlayerMP player, int slot, ItemStack stack) {
        if (player == null || slot < 0 || !BrushPaintMessage.validSlot(slot)) {
            return;
        }
        if (slot < BrushPaintMessage.ARMOR_SLOTS) {
            ToolsSync.syncArmor(player, slot);
        } else {
            ToolsSync.syncMain(player, slot - BrushPaintMessage.ARMOR_SLOTS);
        }
    }
}
