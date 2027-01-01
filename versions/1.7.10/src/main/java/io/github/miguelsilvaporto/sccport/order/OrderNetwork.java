package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;

/**
 * Order messages on their own channel ({@code scc_unofficial_order}), separate from the terminal
 * item list channel. Every packet is validated again on the receiving side.
 */
public final class OrderNetwork {

    public static final String CHANNEL = "scc_unofficial_order";
    private static SimpleNetworkWrapper channel;

    private OrderNetwork() {}

    public static void init() {
        SimpleNetworkWrapper created = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        created.registerMessage(OrderPlanRequestHandler.class, OrderPlanRequestMessage.class, 0, Side.SERVER);
        created.registerMessage(OrderPlanResponseHandler.class, OrderPlanMessage.class, 1, Side.CLIENT);
        created.registerMessage(OrderRequestHandler.class, OrderRequestMessage.class, 2, Side.SERVER);
        created.registerMessage(OrderResultResponseHandler.class, OrderResultMessage.class, 3, Side.CLIENT);
        created.registerMessage(OrderCraftableHandler.class, OrderCraftableMessage.class, 4, Side.CLIENT);
        created.registerMessage(OrderRecentRequestHandler.class, OrderRecentRequestMessage.class, 5, Side.SERVER);
        created.registerMessage(OrderRecentResponseHandler.class, OrderRecentMessage.class, 6, Side.CLIENT);
        created.registerMessage(OrderAvailableHandler.class, OrderAvailableMessage.class, 7, Side.CLIENT);
        created.registerMessage(OrderAvailableRequestHandler.class, OrderAvailableRequestMessage.class, 8, Side.SERVER);
        created.registerMessage(OrderTreeRequestHandler.class, OrderTreeRequestMessage.class, 30, Side.SERVER);
        created.registerMessage(OrderTreeResponseHandler.class, OrderTreeMessage.class, 31, Side.CLIENT);
        created.registerMessage(OrderRecipesResponseHandler.class, OrderRecipesMessage.class, 32, Side.CLIENT);
        created.registerMessage(OrderIngredientResponseHandler.class, OrderIngredientMessage.class, 33, Side.CLIENT);
        created.registerMessage(
            io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestHandler.class,
            io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage.class,
            40,
            Side.SERVER);
        created.registerMessage(
            io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseHandler.class,
            io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseMessage.class,
            41,
            Side.CLIENT);
        created.registerMessage(
            io.github.miguelsilvaporto.sccport.jobs.JobToastHandler.class,
            io.github.miguelsilvaporto.sccport.jobs.JobToastMessage.class,
            42,
            Side.CLIENT);
        created.registerMessage(
            io.github.miguelsilvaporto.sccport.jobs.JobNoticeHandler.class,
            io.github.miguelsilvaporto.sccport.jobs.JobNoticeMessage.class,
            43,
            Side.CLIENT);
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
