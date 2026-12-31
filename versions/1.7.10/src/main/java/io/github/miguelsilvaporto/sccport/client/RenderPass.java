/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Which world render pass is being compiled. Forge exposes the pass while WorldRenderer asks
 * blocks whether they render in it. Headless tests cannot initialize Forge's client hooks, so
 * they may pin the pass through {@link #forced} (always -1 in the game).
 */
@SideOnly(Side.CLIENT)
public final class RenderPass {

    private static volatile int forced = -1;

    private RenderPass() {}

    public static int current() {
        int pinned = forced;
        if (pinned >= 0) {
            return pinned;
        }
        try {
            int pass = net.minecraftforge.client.ForgeHooksClient.getWorldRenderPass();
            return pass < 0 ? 0 : pass;
        } catch (RuntimeException | LinkageError ignored) {
            return 0;
        }
    }
}
