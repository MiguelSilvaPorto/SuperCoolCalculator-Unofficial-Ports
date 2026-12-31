/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Own network channel of the cost calculator ({@code scc_calc}), so it works
 * without any storage terminal or controller. Every packet is validated on both sides.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.order.OrderCraftableHandler;
import io.github.miguelsilvaporto.sccport.order.OrderCraftableMessage;

/** Network registration and sends of the cost calculator. */
public final class CalculatorNetwork {

    public static final String CHANNEL = "scc_calc";
    private static SimpleNetworkWrapper channel;

    private CalculatorNetwork() {}

    public static void init() {
        SimpleNetworkWrapper created = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        created.registerMessage(CalculatorRequestMessage.Handler.class, CalculatorRequestMessage.class, 0, Side.SERVER);
        created.registerMessage(CalculatorActionMessage.Handler.class, CalculatorActionMessage.class, 1, Side.SERVER);
        created.registerMessage(CalculatorAnswerMessage.Handler.class, CalculatorAnswerMessage.class, 2, Side.CLIENT);
        created.registerMessage(OrderCraftableHandler.class, OrderCraftableMessage.class, 3, Side.CLIENT);
        created.registerMessage(CalculatorChoiceMessage.Handler.class, CalculatorChoiceMessage.class, 4, Side.SERVER);
        channel = created;
    }

    public static void sendToServer(IMessage message, EntityPlayer player) {
        if (channel == null || message == null) {
            return;
        }
        NetworkMessageGuard.sendToServer(channel, message, player);
    }

    public static void sendTo(IMessage message, EntityPlayerMP player) {
        if (channel != null && message != null && player != null) {
            channel.sendTo(message, player);
        }
    }
}
