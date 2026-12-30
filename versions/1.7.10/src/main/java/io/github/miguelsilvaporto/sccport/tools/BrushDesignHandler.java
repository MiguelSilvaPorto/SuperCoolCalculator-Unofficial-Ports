/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server handler of BrushDesignMessage.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;

/** Updates the held brush design with server validation. */
public final class BrushDesignHandler implements IMessageHandler<BrushDesignMessage, IMessage> {

    @Override
    public IMessage onMessage(BrushDesignMessage message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.SERVER) {
            return null;
        }
        try {
            BrushDesignHandler.handle(ctx.getServerHandler().playerEntity, message.design());
        } catch (RuntimeException ignored) {
            // Invalid brush messages never disconnect the player.
        }
        return null;
    }

    public static boolean handle(EntityPlayer player, String design) {
        if (player == null || design == null || !DesignBrushItem.validId(design)) {
            return false;
        }
        ItemStack brush = findBrush(player);
        if (brush == null) {
            return false;
        }
        if (!DesignBrushItem.setDesign(brush, design)) {
            return false;
        }
        PlayerItems.changed(player);
        return true;
    }

    static ItemStack findBrush(EntityPlayer player) {
        if (player == null) {
            return null;
        }
        ItemStack main = player.getCurrentEquippedItem();
        if (main != null && main.getItem() instanceof DesignBrushItem) {
            return main;
        }
        ItemStack off = OffhandCompat.getOffhand(player);
        if (off != null && off.getItem() instanceof DesignBrushItem) {
            return off;
        }
        return null;
    }
}
