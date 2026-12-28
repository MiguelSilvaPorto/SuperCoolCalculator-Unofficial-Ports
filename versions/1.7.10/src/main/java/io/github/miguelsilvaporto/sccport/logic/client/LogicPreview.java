/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small plan preview used by the template and library cards, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), client/screen/LogicPreview.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.logic.LogicPlan;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

/** Draws a whole plan scaled into a small frame. */
@SideOnly(Side.CLIENT)
public final class LogicPreview {

    private LogicPreview() {}

    public static void draw(FontRenderer font, LogicPlan plan, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        StarFx.stage(x, y, width, height, LogicEditorRules.SOURCE_RGB, plan == null ? 0L : plan.nodes.size());
        if (plan == null || plan.nodes.isEmpty()) {
            String empty = StatCollector.translateToLocal("scc.logic.preview.empty");
            if (font != null) {
                int tx = x + Math.max(2, (width - font.getStringWidth(empty)) / 2);
                int ty = y + Math.max(2, (height - 8) / 2);
                font.drawString(empty, tx, ty, SccGui.MUTED);
            }
            return;
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (LogicPlan.Node node : plan.nodes) {
            if (node == null || node.kind() == null) {
                continue;
            }
            minX = Math.min(minX, node.x);
            minY = Math.min(minY, node.y);
            maxX = Math.max(maxX, node.x + LogicEditorRules.nodeWidth(node));
            maxY = Math.max(maxY, node.y + LogicEditorRules.nodeHeight(node, 1));
        }
        if (minX == Integer.MAX_VALUE) {
            return;
        }
        int pad = 8;
        double zoom = Math.min(
            0.9D,
            Math.min(
                (width - pad * 2.0D) / Math.max(1, maxX - minX),
                (height - pad * 2.0D) / Math.max(1, maxY - minY)));
        zoom = Math.max(0.05D, zoom);
        double offsetX = x + width / 2.0D - (minX + maxX) / 2.0D * zoom;
        double offsetY = y + height / 2.0D - (minY + maxY) / 2.0D * zoom;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        try {
            for (LogicPlan.Link link : plan.links) {
                LogicPlan.Node from = plan.node(link.from());
                LogicPlan.Node to = plan.node(link.to());
                if (from == null || to == null || from.kind() == null || to.kind() == null) {
                    continue;
                }
                double x1 = offsetX + (from.x + LogicEditorRules.nodeWidth(from)) * zoom;
                double y1 = offsetY + LogicEditorRules.portY(from, link.out()) * zoom;
                double x2 = offsetX + to.x * zoom;
                double y2 = offsetY + LogicEditorRules.portY(to, link.in()) * zoom;
                double mid = (x1 + x2) / 2.0D;
                int color = StarFx.argb(
                    LogicEditorRules.kindRgb(
                        from.kind()
                            .kind()),
                    0.75F);
                int left = (int) Math.min(x1, x2);
                int right = (int) Math.max(x1, x2) + 1;
                Gui.drawRect(left, (int) y1, (int) mid + 1, (int) y1 + 1, color);
                Gui.drawRect(
                    (int) mid,
                    Math.min((int) y1, (int) y2),
                    (int) mid + 1,
                    Math.max((int) y1, (int) y2) + 1,
                    color);
                Gui.drawRect((int) mid, (int) y2, right, (int) y2 + 1, color);
            }
            for (LogicPlan.Node node : plan.nodes) {
                if (node == null || node.kind() == null) {
                    continue;
                }
                int rgb = "note".equals(node.type) ? LogicEditorRules.noteRgb(node)
                    : LogicEditorRules.kindRgb(
                        node.kind()
                            .kind());
                int nx = (int) Math.round(offsetX + node.x * zoom);
                int ny = (int) Math.round(offsetY + node.y * zoom);
                int nw = Math.max(4, (int) Math.round(LogicEditorRules.nodeWidth(node) * zoom));
                int nh = Math.max(4, (int) Math.round(LogicEditorRules.nodeHeight(node, 1) * zoom));
                Gui.drawRect(nx + 2, ny + 3, nx + nw + 2, ny + nh + 3, 0x55000000);
                Gui.drawRect(nx, ny, nx + nw, ny + nh, StarFx.argb(rgb, 0.75F));
                int inset = nw > 4 && nh > 4 ? 1 : 0;
                Gui.drawRect(nx + inset, ny + inset, nx + nw - inset, ny + nh - inset, 0xFF1A1E27);
                if ("note".equals(node.type)) {
                    Gui.drawRect(nx + 1, ny + 1, nx + 4, ny + nh - 1, StarFx.argb(rgb, 0.9F));
                } else {
                    int head = Math.max(2, (int) Math.round(LogicEditorRules.HEAD * zoom));
                    Gui.drawRect(
                        nx + 1,
                        ny + 1,
                        nx + nw - 1,
                        ny + Math.min(nh - 1, head + 1),
                        StarFx.argb(StarFx.blend(0xFF000000 | rgb, 0xFF000000, 0.55F), 0.9F));
                }
                if (font != null && zoom >= 0.25D && nw >= 26) {
                    float textScale = (float) Math.max(0.5D, Math.min(0.75D, zoom * 1.2D));
                    String label = "note".equals(node.type) ? StatCollector.translateToLocal("scc.logic.node.note")
                        : StatCollector.translateToLocal("scc.logic.node." + node.type);
                    GL11.glPushMatrix();
                    GL11.glTranslatef(nx + 2, ny + 1, 0.0F);
                    GL11.glScalef(textScale, textScale, 1.0F);
                    font.drawString(label, 0, 0, "note".equals(node.type) ? SccGui.MUTED : SccGui.TEXT, false);
                    GL11.glPopMatrix();
                }
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

}
