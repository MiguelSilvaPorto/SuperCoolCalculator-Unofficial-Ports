/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Calculator Monitor face renderer adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/CalculatorMonitorRenderer.java (idle face and slot label; craft jobs are outside this
 * port).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.CalculatorMonitorState;
import io.github.miguelsilvaporto.sccport.terminal.MonitorTerminalText;

/** Draws the idle Calculator Monitor face (with the pinned slot number). */
@SideOnly(Side.CLIENT)
public final class CalculatorMonitorRenderer {

    private CalculatorMonitorRenderer() {}

    public static void render(CalculatorMonitorState state, int facing, int width, int height, float partialTicks,
        World world) {
        if (state == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc == null ? null : mc.fontRenderer;
        double time = world == null ? 0.0D : (world.getTotalWorldTime() % 100000L) + partialTicks;
        MonitorDraw.beginFace(facing, width, height);
        try {
            MonitorDraw.background(width, height);
            MonitorDraw.pushContent(width, height);
            try {
                if (state.slot() > 0) {
                    MonitorDraw.small(font, "#" + state.slot(), 13.0F, 9.0F, MonitorDraw.MUTED, 0.4F);
                }
                String caption = state.slot() > 0
                    ? MonitorTerminalText.translate(
                        "scc.monitor.slot.empty",
                        "Slot %s: no job",
                        Integer.valueOf(state.slot()))
                    : MonitorTerminalText.translate("scc.craftmon.none", "No job");
                MonitorDraw.idle(font, MonitorDraw.IDLE_CALC, caption, time);
            } finally {
                MonitorDraw.popContent();
            }
        } finally {
            MonitorDraw.endFace();
        }
    }
}
