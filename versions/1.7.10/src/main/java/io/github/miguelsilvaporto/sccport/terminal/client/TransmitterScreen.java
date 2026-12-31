/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wireless Transmitter window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/TransmitterScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessText;
import io.github.miguelsilvaporto.sccport.wireless.network.TransmitterActionMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.TransmitterViewMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;

/** Wireless Transmitter window: stage, counters, receiver list, result and relink dialog. */
@SideOnly(Side.CLIENT)
public final class TransmitterScreen extends GuiScreen {

    private static final int ROW_H = 13;
    private static final int STAGE_W = 86;
    private static final int STAGE_H = 66;

    private TransmitterViewMessage data;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<SccButton> dialogButtons = new ArrayList<SccButton>();
    private int scroll;
    private int confirm;
    private boolean showResult;
    private long receivedAt;
    private int panelW;
    private int panelH;
    private int left;
    private int top;

    private TransmitterScreen(TransmitterViewMessage view) {
        this.data = view;
        this.showResult = view.hasResult();
        this.receivedAt = System.currentTimeMillis();
    }

    /** Called on the client main thread when a TransmitterViewMessage arrives. */
    public static void receive(TransmitterViewMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        MinecraftHolder mc = MinecraftHolder.get();
        if (mc == null) {
            return;
        }
        if (mc.screen() instanceof TransmitterScreen) {
            TransmitterScreen screen = (TransmitterScreen) mc.screen();
            if (screen.samePos(message)) {
                screen.data = message;
                screen.receivedAt = System.currentTimeMillis();
                if (message.hasResult()) {
                    screen.showResult = true;
                    screen.scroll = 0;
                }
                screen.confirm = 0;
                screen.rebuild();
                return;
            }
        }
        mc.setScreen(new TransmitterScreen(message));
    }

    /** Small indirection so the screen class stays free of static fields holding a Minecraft instance. */
    private static final class MinecraftHolder {

        static MinecraftHolder get() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            return mc == null ? null : new MinecraftHolder(mc);
        }

        private final net.minecraft.client.Minecraft mc;

        private MinecraftHolder(net.minecraft.client.Minecraft mc) {
            this.mc = mc;
        }

        Object screen() {
            return mc.currentScreen;
        }

        void setScreen(TransmitterScreen next) {
            mc.displayGuiScreen(next);
        }
    }

    private boolean samePos(TransmitterViewMessage other) {
        return data.x() == other.x() && data.y() == other.y() && data.z() == other.z();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void initGui() {
        panelW = Math.min(width - 16, 340);
        panelH = Math.min(height - 16, 236);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        rebuild();
    }

    private void rebuild() {
        buttons.clear();
        dialogButtons.clear();
        int bottomY = top + panelH - 21;
        boolean isDefault = data.isDefault();
        SccButton defaultButton = new SccButton(
            tr(isDefault ? "scc.gui.tx.btn.default.on" : "scc.gui.tx.btn.default.off"),
            new Runnable() {

                @Override
                public void run() {
                    send(TransmitterActionMessage.TOGGLE_DEFAULT);
                }
            });
        defaultButton.bounds(left + 6, bottomY, 92, 15)
            .icon(isDefault ? "check" : "flag")
            .tipLines(oneLine(tr(isDefault ? "scc.gui.tx.btn.default.on.tip" : "scc.gui.tx.btn.default.off.tip")))
            .active(data.mayBuild());
        buttons.add(defaultButton);
        int movable = data.movable();
        String relinkLabel = movable > 0 ? trf("scc.gui.tx.btn.relink", SccGui.num(movable))
            : tr("scc.gui.tx.btn.relink.none");
        SccButton relink = new SccButton(relinkLabel, new Runnable() {

            @Override
            public void run() {
                confirm = 1;
                rebuild();
            }
        });
        relink.bounds(left + 102, bottomY, Math.max(10, panelW - 102 - 70), 15)
            .tipLines(oneLine(tr(data.mayBuild() ? "scc.gui.tx.btn.relink.tip" : "scc.gui.tx.nobuild")))
            .active(data.mayBuild() && movable > 0);
        buttons.add(relink);
        SccButton close = new SccButton(tr("scc.gui.report.close"), new Runnable() {

            @Override
            public void run() {
                closeScreen();
            }
        });
        close.bounds(left + panelW - 64, bottomY, 58, 15)
            .icon("close");
        buttons.add(close);
        if (showResult) {
            SccButton back = new SccButton(tr("scc.gui.tx.back"), new Runnable() {

                @Override
                public void run() {
                    showResult = false;
                    scroll = 0;
                    rebuild();
                }
            });
            back.bounds(left + panelW - 96, top + 88, 88, 13)
                .icon("arrow_left");
            buttons.add(back);
        }
        if (confirm > 0) {
            int dialogW = Math.min(panelW - 40, 260);
            int dialogX = left + (panelW - dialogW) / 2;
            int dialogY = dialogY();
            int dialogH = dialogH();
            String yes = confirm == 1 ? tr("scc.gui.tx.confirm.yes")
                : trf("scc.gui.tx.confirm.go", SccGui.num(data.movable()));
            SccButton go = new SccButton(yes, new Runnable() {

                @Override
                public void run() {
                    if (confirm == 1) {
                        confirm = 2;
                        rebuild();
                    } else {
                        confirm = 0;
                        send(TransmitterActionMessage.RELINK_ALL);
                        rebuild();
                    }
                }
            });
            int half = Math.max(1, (dialogW - 24) / 2);
            go.bounds(dialogX + 8, dialogY + dialogH - 21, half + 20, 15)
                .icon(confirm == 1 ? "arrow_right" : "link");
            dialogButtons.add(go);
            SccButton cancel = new SccButton(tr("scc.gui.tx.confirm.no"), new Runnable() {

                @Override
                public void run() {
                    confirm = 0;
                    rebuild();
                }
            });
            cancel.bounds(dialogX + 16 + half + 20, dialogY + dialogH - 21, Math.max(10, half - 20), 15)
                .icon("close");
            dialogButtons.add(cancel);
        }
    }

    private static List<String> oneLine(String line) {
        List<String> list = new ArrayList<String>(1);
        list.add(line);
        return list;
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String trf(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private int dialogY() {
        return top + panelH / 2 - dialogH() / 2;
    }

    private int dialogH() {
        return 106;
    }

    private void send(int action) {
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        WirelessNetwork.sendToServer(new TransmitterActionMessage(data.x(), data.y(), data.z(), action), mc.thePlayer);
    }

    /** Closes only this window; there is no container to close. */
    private void closeScreen() {
        if (mc != null) {
            mc.displayGuiScreen(null);
        }
    }

    private int rgb() {
        if (data.dimensional()) {
            return 11566335;
        }
        if (data.infinite()) {
            return 6277624;
        }
        return 8116367;
    }

    private static int stateRgb(int code) {
        switch (code) {
            case 0:
            case 10:
                return 8116367;
            case 1:
                return 6277624;
            case 2:
                return 9279403;
            case 3:
            case 11:
                return 15899214;
            case 4:
            case 12:
                return 15909198;
            default:
                return 15757688;
        }
    }

    private String rangeText() {
        if (data.dimensional()) {
            return tr("scc.gui.tx.range.anywhere");
        }
        if (data.infinite()) {
            return tr("scc.gui.tx.range.dimension");
        }
        return trf("scc.gui.tx.range.blocks", SccGui.num(32 + data.range() * 32));
    }

    private String badgeText() {
        if (data.dimensional()) {
            return tr("scc.gui.tx.badge.anywhere");
        }
        if (data.infinite()) {
            return tr("scc.gui.tx.badge.dimension");
        }
        return trf("scc.gui.tx.distance", SccGui.num(32 + data.range() * 32));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        boolean modal = confirm > 0;
        int mx = modal ? -10000 : mouseX;
        int my = modal ? -10000 : mouseY;
        int color = rgb();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        StarFx.frame(left, top, panelW, panelH, color);
        String badge = badgeText();
        StarFx.badge(fontRendererObj, badge, left + panelW - 8, top + 4, color);
        int titleWidth = Math.max(0, panelW - 24 - fontRendererObj.getStringWidth(badge));
        SccGui.clippedText(
            fontRendererObj,
            tr("block.scc.wireless_transmitter"),
            left + 8,
            top + 4,
            titleWidth,
            SccGui.ACCENT);

        int live = 0;
        int idle = 0;
        int asleep = 0;
        int far = 0;
        int waiting = 0;
        for (TransmitterViewMessage.Row row : data.rows()) {
            switch (row.code()) {
                case 0:
                    live++;
                    break;
                case 2:
                    asleep++;
                    break;
                case 3:
                    far++;
                    break;
                case 4:
                    waiting++;
                    break;
                default:
                    idle++;
            }
        }
        renderStage(left + 8, top + 20, color, live);
        int infoX = left + 8 + STAGE_W + 8;
        int infoW = Math.max(20, panelW - (infoX - left) - 8);
        SccGui.fittedText(
            fontRendererObj,
            trf(
                "scc.gui.tx.where",
                SccGui.num(data.x()),
                SccGui.num(data.y()),
                SccGui.num(data.z()),
                WirelessText.dimensionLabel(data.dim())),
            infoX,
            top + 21,
            infoW,
            SccGui.TEXT);
        SccGui.fittedText(fontRendererObj, rangeText(), infoX, top + 32, infoW, 0xFF000000 | color);
        StarFx.disc(infoX + 2, top + 48, 2, data.isDefault() ? 8116367 : 9279403);
        SccGui.fittedText(
            fontRendererObj,
            tr(data.isDefault() ? "scc.gui.tx.default.yes" : "scc.gui.tx.default.no"),
            infoX + 8,
            top + 43,
            infoW - 8,
            data.isDefault() ? SccGui.GOOD : SccGui.MUTED);
        int colW = Math.max(20, infoW / 3);
        counter(infoX, top + 56, colW, live, "scc.gui.tx.count.live", 0);
        counter(infoX + colW, top + 56, colW, idle, "scc.gui.tx.count.idle", 1);
        counter(infoX + colW * 2, top + 56, colW, asleep, "scc.gui.tx.count.asleep", 2);
        int halfW = Math.max(20, infoW / 2);
        counter(infoX, top + 68, halfW, far, "scc.gui.tx.count.far", 3);
        counter(infoX + halfW, top + 68, halfW, waiting, "scc.gui.tx.count.waiting", 4);
        List<String> hover = showResult ? renderResult(mx, my) : renderList(mx, my);
        SccButton.renderAll(buttons, fontRendererObj, mx, my);
        if (modal) {
            renderDialog(mouseX, mouseY);
        } else if (!drawButtonsTooltip(buttons, mouseX, mouseY) && hover != null) {
            SccGui.tooltip(fontRendererObj, hover, mouseX, mouseY, width, height);
        }
    }

    private void counter(int x, int y, int width, int count, String key, int code) {
        if (count <= 0) {
            return;
        }
        String text = trf(key, SccGui.num(count));
        StarFx.disc(x + 2, y + 2, 2, stateRgb(code));
        SccGui.fittedText(fontRendererObj, text, x + 7, y, Math.max(0, width - 9), 0xFFE8EDF5);
    }

    private int unknownHeight() {
        return data.unknown() > 0 ? 22 : 0;
    }

    private void renderStage(int x, int y, int color, int live) {
        StarFx.stage(x, y, STAGE_W, STAGE_H, color, (data.x() * 31L + data.y() * 17L + data.z()) * 13L);
        int cx = x + STAGE_W / 2;
        int cy = y + STAGE_H / 2 - 4;
        float time = StarFx.time();
        for (int i = 0; i < 3; i++) {
            float phase = (time * 0.02F + i / 3.0F) % 1.0F;
            int radius = 8 + Math.round(phase * 26.0F);
            StarFx.ring(cx, cy, radius, StarFx.argb(color, 0.55F * (1.0F - phase)));
        }
        StarFx.glow(cx, cy, 10, color, 0.35F);
        int dots = Math.min(live, 24);
        for (int i = 0; i < dots; i++) {
            double angle = time * 0.03D + i * (Math.PI * 2.0D / Math.max(1, dots));
            int px = cx + (int) Math.round(Math.cos(angle) * 32.0D);
            int py = cy + (int) Math.round(Math.sin(angle) * 14.0D);
            StarFx.glow(px, py, 2, 8116367, 0.6F);
            StarFx.px(px, py, 0xFF4FB6B8);
        }
        SccGui.rect(cx - 8, y + STAGE_H - 13, cx + 8, y + STAGE_H - 8, 0xFF232B3B);
        SccGui.rect(cx - 8, y + STAGE_H - 13, cx + 8, y + STAGE_H - 12, StarFx.argb(color, 0.8F));
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (itemRender != null && mc != null && mc.getTextureManager() != null) {
                GL11.glPushMatrix();
                GL11.glTranslatef(cx - 16, y + STAGE_H - 44, 0.0F);
                GL11.glScalef(2.0F, 2.0F, 1.0F);
                itemRender.renderItemAndEffectIntoGUI(
                    fontRendererObj,
                    mc.getTextureManager(),
                    new ItemStack(TerminalMod.wirelessTransmitter, 1, 0),
                    0,
                    0);
                GL11.glPopMatrix();
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        long since = System.currentTimeMillis() - receivedAt;
        if (showResult && since < 900L) {
            SccGui.rect(
                x + 1,
                y + 1,
                x + STAGE_W - 1,
                y + STAGE_H - 1,
                StarFx.argb(0xFFFFFF, 0.25F * (1.0F - since / 900.0F)));
        }
    }

    private int listTop() {
        return top + 20 + STAGE_H + 8;
    }

    private int listBottom() {
        return top + panelH - 26;
    }

    private void drawWrapped(String text, int x, int y, int maxWidth, int maxLines, int color, int lineHeight) {
        TextFit.Wrapped wrapped = TextFit.wrap(text, maxWidth, maxLines, ClientFont.width(fontRendererObj));
        ClientFont.drawWrapped(fontRendererObj, wrapped, x, y, lineHeight, color);
    }

    private List<String> renderList(int mouseX, int mouseY) {
        int listY = listTop();
        List<TransmitterViewMessage.Row> rows = data.rows();
        SccGui.section(left + 8, listY, left + panelW - 8, rgb());
        SccGui.clippedText(
            fontRendererObj,
            trf("scc.gui.tx.list", SccGui.num(rows.size())),
            left + 8,
            listY,
            panelW - 16,
            SccGui.MUTED);
        int rowY = listY + 12;
        if (data.unknown() > 0) {
            drawWrapped(
                trf("scc.gui.tx.unknown", SccGui.num(data.unknown())),
                left + 10,
                rowY,
                panelW - 20,
                2,
                SccGui.MUTED,
                10);
            rowY += unknownHeight();
        }
        int visible = Math.max(1, (listBottom() - rowY) / ROW_H);
        if (rows.isEmpty()) {
            drawWrapped(tr("scc.gui.tx.list.empty"), left + 10, rowY + 2, panelW - 20, 4, SccGui.MUTED, 10);
            return null;
        }
        scroll = Math.max(0, Math.min(scroll, rows.size() - visible));
        int right = left + panelW - 22;
        int coordsW = 84;
        int coordsX = left + 16;
        int dimX = coordsX + coordsW + 2;
        int dimW = 46;
        int distX = dimX + dimW + 2;
        int distW = 60;
        int stateX = distX + distW + 2;
        int stateW = Math.max(20, right - stateX);
        List<String> tip = null;
        for (int i = 0; i < visible && i + scroll < rows.size(); i++) {
            TransmitterViewMessage.Row row = rows.get(i + scroll);
            int y = rowY + i * ROW_H;
            boolean hover = mouseX >= left + 6 && mouseX < left + panelW - 12 && mouseY >= y && mouseY < y + ROW_H;
            if (hover) {
                SccGui.rect(left + 6, y, left + panelW - 12, y + ROW_H - 1, SccGui.ROW_HOVER);
            } else if (i % 2 == 0) {
                SccGui.rect(left + 6, y, left + panelW - 12, y + ROW_H - 1, SccGui.ROW_ALT);
            }
            StarFx.disc(left + 10, y + 4, 2, stateRgb(row.code()));
            int rx = WirelessLink.unpackX(row.pos());
            int ry = WirelessLink.unpackY(row.pos());
            int rz = WirelessLink.unpackZ(row.pos());
            String coords = SccGui.num(rx) + ", " + SccGui.num(ry) + ", " + SccGui.num(rz);
            SccGui.fittedText(fontRendererObj, coords, coordsX, y + 2, coordsW, SccGui.TEXT);
            SccGui.fittedText(fontRendererObj, WirelessText.dimensionLabel(row.dim()), dimX, y + 2, dimW, SccGui.MUTED);
            String distance;
            if (row.dim() == data.dim()) {
                double dx = rx + 0.5D - (data.x() + 0.5D);
                double dy = ry + 0.5D - (data.y() + 0.5D);
                double dz = rz + 0.5D - (data.z() + 0.5D);
                distance = trf("scc.gui.tx.distance", SccGui.num(Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz))));
            } else {
                distance = tr("scc.gui.tx.otherdim");
            }
            SccGui.fittedText(fontRendererObj, distance, distX, y + 2, distW, SccGui.MUTED);
            String state = tr("scc.gui.tx.state." + row.code());
            SccGui.fittedText(fontRendererObj, state, stateX, y + 2, stateW, 0xFF000000 | stateRgb(row.code()));
            if (row.mine()) {
                StarFx.star(left + panelW - 18, y + 6, 2, StarFx.argb(0xFFFFD479, 0.9F));
            }
            if (hover) {
                tip = new ArrayList<String>(3);
                tip.add(EnumChatFormatting.GOLD + coords + "  \u00b7  " + WirelessText.dimensionLabel(row.dim()));
                tip.add(EnumChatFormatting.GRAY + tr("scc.gui.tx.state." + row.code() + ".tip"));
                tip.add(
                    (row.mine() ? EnumChatFormatting.YELLOW : EnumChatFormatting.DARK_GRAY)
                        + tr(row.mine() ? "scc.gui.tx.yours" : "scc.gui.tx.others"));
            }
        }
        SccGui.verticalScrollbar(left + panelW - 10, rowY, visible * ROW_H, rows.size(), 1, visible, scroll);
        return tip;
    }

    private List<String> renderResult(int mouseX, int mouseY) {
        int listY = listTop();
        List<TransmitterViewMessage.Row> rows = data.result();
        SccGui.section(left + 8, listY, left + panelW - 8, 15909198);
        SccGui.clippedText(fontRendererObj, tr("scc.gui.tx.result.title"), left + 8, listY, panelW - 16, SccGui.MUTED);
        int moved = 0;
        int later = 0;
        int skipped = 0;
        for (TransmitterViewMessage.Row row : rows) {
            if (row.code() == 10 || row.code() == 11) {
                moved++;
            } else if (row.code() == 12) {
                later++;
            } else {
                skipped++;
            }
        }
        int cellW = (panelW - 16 - 8) / 3;
        int boxY = listY + 13;
        bigNumber(left + 8, boxY, cellW, moved, "scc.gui.tx.result.moved", 8116367);
        bigNumber(left + 12 + cellW, boxY, cellW, later, "scc.gui.tx.result.later", 15909198);
        bigNumber(left + 16 + 2 * cellW, boxY, cellW, skipped, "scc.gui.tx.result.skipped", 15757688);
        int rowY = boxY + 28;
        if (rows.isEmpty()) {
            drawWrapped(tr("scc.gui.tx.result.none"), left + 10, rowY, panelW - 20, 3, SccGui.MUTED, 10);
            return null;
        }
        int visible = Math.max(1, (listBottom() - rowY) / ROW_H);
        scroll = Math.max(0, Math.min(scroll, rows.size() - visible));
        List<String> tip = null;
        for (int i = 0; i < visible && i + scroll < rows.size(); i++) {
            TransmitterViewMessage.Row row = rows.get(i + scroll);
            int y = rowY + i * ROW_H;
            boolean hover = mouseX >= left + 6 && mouseX < left + panelW - 12 && mouseY >= y && mouseY < y + ROW_H;
            if (hover) {
                SccGui.rect(left + 6, y, left + panelW - 12, y + ROW_H - 1, SccGui.ROW_HOVER);
            } else if (i % 2 == 0) {
                SccGui.rect(left + 6, y, left + panelW - 12, y + ROW_H - 1, SccGui.ROW_ALT);
            }
            StarFx.disc(left + 10, y + 4, 2, stateRgb(row.code()));
            int rx = WirelessLink.unpackX(row.pos());
            int ry = WirelessLink.unpackY(row.pos());
            int rz = WirelessLink.unpackZ(row.pos());
            String coords = SccGui.num(
                rx) + " / " + SccGui.num(ry) + " / " + SccGui.num(rz) + "  " + WirelessText.dimensionLabel(row.dim());
            SccGui.clippedText(fontRendererObj, coords, left + 18, y + 2, Math.max(40, panelW - 200), SccGui.TEXT);
            String result = tr("scc.gui.tx.result." + row.code());
            int resultX = Math.max(left + 18 + panelW - 180, left + 182);
            SccGui.clippedText(
                fontRendererObj,
                result,
                resultX,
                y + 2,
                Math.max(20, left + panelW - 14 - resultX),
                0xFF000000 | stateRgb(row.code()));
            if (hover) {
                tip = new ArrayList<String>(2);
                tip.add(EnumChatFormatting.GOLD + coords);
                tip.add(EnumChatFormatting.GRAY + tr("scc.gui.tx.result." + row.code() + ".tip"));
            }
        }
        SccGui.verticalScrollbar(left + panelW - 10, rowY, visible * ROW_H, rows.size(), 1, visible, scroll);
        return tip;
    }

    private void bigNumber(int x, int y, int width, int count, String key, int color) {
        SccGui.inset(x, y, width, 24);
        SccGui.rect(x + 1, y + 1, x + width - 1, y + 2, StarFx.argb(color, 0.8F));
        String text = SccGui.num(count);
        GL11.glPushMatrix();
        GL11.glTranslatef(x + 6, y + 6, 0.0F);
        GL11.glScalef(1.5F, 1.5F, 1.0F);
        fontRendererObj.drawStringWithShadow(text, 0, 0, 0xFF000000 | color);
        GL11.glPopMatrix();
        int labelX = x + 10 + Math.round(fontRendererObj.getStringWidth(text) * 1.5F);
        int labelW = Math.max(0, x + width - 4 - labelX);
        TextFit.Wrapped wrapped = TextFit.wrap(tr(key), labelW, 2, ClientFont.width(fontRendererObj));
        ClientFont.drawWrapped(fontRendererObj, wrapped, labelX, y + 6, 9, SccGui.TEXT);
    }

    private void renderDialog(int mouseX, int mouseY) {
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 0.0F, 300.0F);
        SccGui.rect(left + 1, top + 1, left + panelW - 1, top + panelH - 1, 0xB0000000);
        int dialogW = Math.min(panelW - 40, 260);
        int dialogX = left + (panelW - dialogW) / 2;
        int dialogY = dialogY();
        int dialogH = dialogH();
        int color = confirm == 1 ? 15909198 : 15757688;
        SccGui.panel(dialogX, dialogY, dialogW, dialogH, SccGui.BG);
        StarFx.frame(dialogX, dialogY, dialogW, dialogH, color);
        StarFx.glow(dialogX + 14, dialogY + 14, 8, color, 0.5F);
        fontRendererObj.drawStringWithShadow("!", dialogX + 13, dialogY + 10, 0xFF000000 | color);
        SccGui.clippedText(
            fontRendererObj,
            tr(confirm == 1 ? "scc.gui.tx.confirm1.title" : "scc.gui.tx.confirm2.title"),
            dialogX + 26,
            dialogY + 10,
            dialogW - 34,
            0xFF000000 | color);
        String text = confirm == 1 ? trf("scc.gui.tx.confirm1.text", SccGui.num(data.movable()))
            : trf(
                "scc.gui.tx.confirm2.text",
                SccGui.num(data.movable()),
                SccGui.num(data.x()),
                SccGui.num(data.y()),
                SccGui.num(data.z()));
        drawWrapped(text, dialogX + 10, dialogY + 28, dialogW - 20, 5, SccGui.TEXT, 10);
        SccButton.renderAll(dialogButtons, fontRendererObj, mouseX, mouseY);
        GL11.glPopMatrix();
    }

    private boolean drawButtonsTooltip(List<SccButton> list, int mouseX, int mouseY) {
        if (list == null) {
            return false;
        }
        for (SccButton button : list) {
            if (button != null && button.isOver(mouseX, mouseY)) {
                List<String> lines = button.tooltipLines();
                if (lines != null && !lines.isEmpty()) {
                    SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return;
        }
        if (confirm > 0) {
            for (SccButton button : dialogButtons) {
                if (button != null && button.click(mouseX, mouseY)) {
                    return;
                }
            }
            return;
        }
        for (SccButton button : buttons) {
            if (button != null && button.click(mouseX, mouseY)) {
                return;
            }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (confirm > 0) {
            return;
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int delta = wheel > 0 ? -1 : 1;
        if (showResult) {
            int visible = Math.max(1, (listBottom() - (listTop() + 41)) / ROW_H);
            scroll = Math.max(
                0,
                Math.min(
                    Math.max(
                        0,
                        data.result()
                            .size() - visible),
                    scroll + delta));
        } else {
            int visible = Math.max(1, (listBottom() - (listTop() + 12 + unknownHeight())) / ROW_H);
            scroll = Math.max(
                0,
                Math.min(
                    Math.max(
                        0,
                        data.rows()
                            .size() - visible),
                    scroll + delta));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (confirm > 0 && keyCode == Keyboard.KEY_ESCAPE) {
            confirm = 0;
            rebuild();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
