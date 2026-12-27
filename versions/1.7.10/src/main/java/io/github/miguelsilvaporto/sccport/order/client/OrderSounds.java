package io.github.miguelsilvaporto.sccport.order.client;

import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.client.SccSounds;

/** Order sounds of the original 1.7.3, played through the shared SCC sound settings. */
@SideOnly(Side.CLIENT)
public final class OrderSounds {

    public static final ResourceLocation ORDER_PLACED = new ResourceLocation(SccPort.MODID, "order_placed");
    public static final long ORDER_PLACED_GAP_MS = 150L;
    private static long lastOrderPlaced;

    private OrderSounds() {}

    public static void orderPlaced() {
        long now = System.currentTimeMillis();
        synchronized (OrderSounds.class) {
            if (now - lastOrderPlaced < ORDER_PLACED_GAP_MS) {
                return;
            }
            lastOrderPlaced = now;
        }
        SccSounds.play(ORDER_PLACED, 0.6F, 1.0F);
    }
}
