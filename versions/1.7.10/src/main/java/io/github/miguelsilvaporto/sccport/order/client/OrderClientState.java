package io.github.miguelsilvaporto.sccport.order.client;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ClientNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.order.OrderPlanRequestMessage;
import io.github.miguelsilvaporto.sccport.order.OrderRequestMessage;
import io.github.miguelsilvaporto.sccport.order.OrderResultData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client side order state: sends requests, receives answers and announces the result. */
@SideOnly(Side.CLIENT)
public final class OrderClientState {

    public interface Listener {

        void onOrderPlan(OrderPlanData plan);

        void onOrderResult(OrderResultData result);
    }

    private static volatile Listener listener;
    private static volatile OrderPlanData lastPlan;
    private static volatile OrderResultData lastResult;

    private OrderClientState() {}

    public static void setListener(Listener next) {
        listener = next;
    }

    public static void clearListener(Listener expected) {
        if (expected != null && listener == expected) {
            listener = null;
        }
    }

    /** Sent along with the next question for a plan. */
    private static byte enchantedWish = OrderPlanRequestMessage.KEEP;

    public static void wishEnchanted(boolean allowed) {
        enchantedWish = allowed ? OrderPlanRequestMessage.ALLOW_ENCHANTED : OrderPlanRequestMessage.PLAIN_ONLY;
    }

    public static void requestPlan(int x, int y, int z, ItemKey target, int amount, int nonce) {
        if (target == null) {
            return;
        }
        ItemStack stack = target.toStack(1);
        OrderNetwork.sendToServer(
            new OrderPlanRequestMessage(x, y, z, nonce, stack, amount).enchanted(enchantedWish),
            ClientNetwork.player());
        enchantedWish = OrderPlanRequestMessage.KEEP;
    }

    public static void requestMax(int x, int y, int z, ItemKey target, int nonce) {
        if (target == null) {
            return;
        }
        ItemStack stack = target.toStack(1);
        OrderNetwork.sendToServer(new OrderPlanRequestMessage(x, y, z, nonce, stack, 1, true), ClientNetwork.player());
    }

    public static void requestOrder(int x, int y, int z, ItemKey target, int amount) {
        if (target == null) {
            return;
        }
        ItemStack stack = target.toStack(1);
        OrderNetwork.sendToServer(new OrderRequestMessage(x, y, z, stack, amount), ClientNetwork.player());
    }

    public static void onPlan(OrderPlanData plan) {
        if (plan == null) {
            return;
        }
        lastPlan = plan;
        Listener current = listener;
        if (current != null) {
            current.onOrderPlan(plan);
        }
    }

    public static void onResult(OrderResultData result) {
        if (result == null) {
            return;
        }
        lastResult = result;
        Listener current = listener;
        if (current != null) {
            current.onOrderResult(result);
        }
        if (result.getSound() == OrderResultData.Sound.ORDER_PLACED) {
            OrderSounds.orderPlaced();
        }
        showResultText(result);
    }

    private static void showResultText(OrderResultData result) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.thePlayer == null) {
                return;
            }
            String text;
            if (result.getTextKey() == null) {
                return;
            }
            if (result.getReasonKey() == null) {
                ItemKey target = result.getTarget();
                String name = target == null ? "?"
                    : target.toStack(1)
                        .getDisplayName();
                text = StatCollector.translateToLocalFormatted(
                    result.getTextKey(),
                    io.github.miguelsilvaporto.sccport.window.client.ClientLanguage.grouped(result.getAmount()),
                    name);
            } else {
                String reason = StatCollector.translateToLocal(result.getReasonKey());
                text = StatCollector.translateToLocalFormatted(result.getTextKey(), reason);
            }
            IChatComponent component = new ChatComponentText(text);
            mc.thePlayer.addChatMessage(component);
        } catch (Throwable ignored) {
            // The result text must never break the screen; it is only a notice.
        }
    }

    public static OrderPlanData getLastPlan() {
        return lastPlan;
    }

    public static OrderResultData getLastResult() {
        return lastResult;
    }
}
