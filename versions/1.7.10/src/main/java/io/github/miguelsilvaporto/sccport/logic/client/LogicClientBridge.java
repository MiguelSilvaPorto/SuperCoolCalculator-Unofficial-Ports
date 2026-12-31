/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client thread bridge for Logic Calculator payloads and the action bar overlay. Received
 * packets are queued from the network thread and handled on the client tick.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.util.StatCollector;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.logic.LogicPayload;

/** Queues incoming payloads on the client thread. */
@SideOnly(Side.CLIENT)
public final class LogicClientBridge {

    private static final ConcurrentLinkedQueue<Runnable> WORK = new ConcurrentLinkedQueue<Runnable>();
    private static volatile String pendingOpenText;
    private static volatile String pendingOpenExtra;
    private static volatile int pendingOpenX;
    private static volatile int pendingOpenY;
    private static volatile int pendingOpenZ;
    private static volatile long lastActionBar;

    public LogicClientBridge() {}

    public static void receive(final int x, final int y, final int z, final int mode, final String text,
        final String extra) {
        final String safeText = text == null ? "" : text;
        final String safeExtra = extra == null ? "" : extra;
        WORK.add(new Runnable() {

            @Override
            public void run() {
                handle(x, y, z, mode, safeText, safeExtra);
            }
        });
    }

    private static void handle(int x, int y, int z, int mode, String text, String extra) {
        if (mode == LogicPayload.BAR) {
            String title = StatCollector.translateToLocal(text);
            String message = StatCollector.translateToLocalFormatted("scc.msg.logic.message", title, extra);
            LogicHud.show(message);
            return;
        }
        if (mode == LogicPayload.ROUTE_RECIPES) {
            LogicEditorScreen.receiveRouteRecipes(x, y, z, text, extra);
            return;
        }
        if (mode == LogicPayload.OPEN) {
            pendingOpenX = x;
            pendingOpenY = y;
            pendingOpenZ = z;
            pendingOpenText = text;
            pendingOpenExtra = extra;
            return;
        }
        LogicEditorScreen.receive(x, y, z, mode, text, extra);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Runnable task;
        while ((task = WORK.poll()) != null) {
            task.run();
        }
        String plan = pendingOpenText;
        if (plan != null) {
            pendingOpenText = null;
            LogicEditorScreen
                .open(pendingOpenX, pendingOpenY, pendingOpenZ, plan, pendingOpenExtra == null ? "" : pendingOpenExtra);
        }
    }

    public static long lastActionBar() {
        return lastActionBar;
    }

    static void markActionBar() {
        lastActionBar = System.currentTimeMillis();
    }
}
