/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common action-bar message helper adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SccNotices.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.notice;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;

/** Sends the mod's action-bar lines (above the hotbar), never into the chat window. */
public final class SccNotices {

    private SccNotices() {}

    public static void actionBar(EntityPlayer player, String key, Object... args) {
        if (key == null) {
            return;
        }
        actionBar(player, new ChatComponentTranslation(key, ChatNumbers.args(args)));
    }

    public static void actionBar(EntityPlayer player, EnumChatFormatting colour, String key, Object... args) {
        if (key == null) {
            return;
        }
        ChatComponentTranslation message = new ChatComponentTranslation(key, ChatNumbers.args(args));
        if (colour != null) {
            message.getChatStyle()
                .setColor(colour);
        }
        actionBar(player, message);
    }

    public static void actionBar(EntityPlayer player, EnumChatFormatting colour, IChatComponent component) {
        if (component != null && colour != null) {
            component.getChatStyle()
                .setColor(colour);
        }
        actionBar(player, component);
    }

    public static void actionBar(EntityPlayer player, IChatComponent component) {
        if (player == null || component == null) {
            return;
        }
        if (player instanceof ActionBarReceiver) {
            ((ActionBarReceiver) player).showActionBar(component);
            return;
        }
        if (player instanceof EntityPlayerMP) {
            EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
            if (SccPort.network != null && serverPlayer.playerNetServerHandler != null) {
                try {
                    String json = IChatComponent.Serializer.func_150696_a(component);
                    SccPort.network.sendTo(new NoticeMessage(json), serverPlayer);
                } catch (RuntimeException ignored) {
                    // A broken component must never break an interaction.
                }
            }
            return;
        }
        if (player.worldObj != null && player.worldObj.isRemote && SccPort.proxy != null) {
            SccPort.proxy.showActionBar(component);
        }
    }
}
