/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side: writes number arguments of chat messages in the player's own language.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraftforge.client.event.ClientChatReceivedEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

@SideOnly(Side.CLIENT)
public final class ChatNumberClient {

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        if (event == null || event.message == null) {
            return;
        }
        event.message = ChatNumbers.localize(event.message, ClientLanguage.code());
    }
}
