/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recent orders window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/RecentOrdersScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.order.OrderRecentLine;
import io.github.miguelsilvaporto.sccport.order.client.OrderRecentClient;
import io.github.miguelsilvaporto.sccport.order.client.OrderRecentRow;

/** Your last 18 orders: click opens the order window filled in, shift orders again at once. */
@SideOnly(Side.CLIENT)
public final class RecentOrdersScreen extends TerminalPanelScreen {

    /** What the terminal does with the chosen recent entry after this window closes. */
    public interface Picker {

        void recentPicked(OrderRecentLine line, boolean shift);
    }

    private static final int ROW = 22;
    private static final int HEAD = 26;
    private static final int FOOT = 36;

    private final Picker picker;
    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int scroll;
    private int revision = -1;

    private RecentOrdersScreen(GuiScreen parent, Picker picker, int x, int y, int z) {
        super(parent);
        this.picker = picker;
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
    }

    public static void open(GuiScreen parent, Picker picker, int x, int y, int z) {
        OrderRecentClient.request(x, y, z);
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new RecentOrdersScreen(parent, picker, x, y, z));
        }
    }

    @Override
    protected String windowTitle() {
        return TerminalPanelScreen.tr("scc.gui.recent.title");
    }

    @Override
    protected int preferredWidth() {
        return 240;
    }

    @Override
    protected int preferredHeight() {
        return 284;
    }

    @Override
    protected void layout() {
        listX = left + 6;
        listY = top + HEAD + 2;
        listW = panelW - 12;
        listH = panelH - HEAD - FOOT - 2;
        buttons.add(new SccButton(TerminalPanelScreen.tr("gui.done"), new Runnable() {

            @Override
            public void run() {
                closeScreen();
            }
        }).bounds(left + panelW - 68, top + panelH - 20, 60, 16));
        revision = OrderRecentClient.revision();
        clampScroll();
    }

    private List<OrderRecentLine> lines() {
        return OrderRecentClient.lines();
    }

    private int visibleRows() {
        return Math.max(1, listH / ROW);
    }

    private int maxScroll() {
        return Math.max(0, lines().size() - visibleRows());
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
    }

    private int rowAt(int mouseX, int mouseY) {
        if (!inside(mouseX, mouseY, listX, listY, listW, listH)) {
            return -1;
        }
        int index = (mouseY - listY) / ROW + scroll;
        return index >= 0 && index < lines().size() ? index : -1;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (revision != OrderRecentClient.revision()) {
            revision = OrderRecentClient.revision();
            clampScroll();
        }
    }

    @Override
    protected void renderBody(int mouseX, int mouseY, float partialTicks) {
        List<OrderRecentLine> lines = lines();
        String count = lines.size() + " / " + io.github.miguelsilvaporto.sccport.order.OrderRecentHistory.MAX;
        fitted.right(count, left + panelW - 8, top + 4, panelW - 16, SccGui.MUTED);
        SccGui.inset(listX, listY - 2, listW, listH + 4);
        clampScroll();
        int hovered = rowAt(mouseX, mouseY);
        if (lines.isEmpty()) {
            drawWrapped(TerminalPanelScreen.tr("scc.gui.recent.empty"), listX + 8, listY + 8, listW - 16, SccGui.MUTED);
        } else {
            boolean scissored = beginScissor(listX, listY, listW, listH);
            for (int i = 0; i < visibleRows(); i++) {
                int index = scroll + i;
                if (index >= lines.size()) {
                    break;
                }
                int rowY = listY + i * ROW;
                if (index == hovered) {
                    SccGui.rectAmongItems(listX + 1, rowY, listX + listW - 1, rowY + ROW, SccGui.ROW_HOVER);
                }
                OrderRecentLine line = lines.get(index);
                int iconY = rowY + 3;
                SccGui.slot(listX + 3, iconY - 1);
                drawItemStack(
                    line.getKey()
                        .toStack(1),
                    listX + 4,
                    iconY);
                String amount = "\u00d7" + SccGui.num(line.getAmount());
                int amountW = fontRendererObj.getStringWidth(amount);
                fontRendererObj.drawString(amount, listX + listW - 6 - amountW, rowY + 7, SccGui.ACCENT, false);
                String name = line.getKey()
                    .toStack(1)
                    .getDisplayName();
                fitted.text(name, listX + 24, rowY + 7, listW - 24 - amountW - 14, SccGui.TEXT);
            }
            if (scissored) {
                endScissor();
            }
            drawScroll(listX + listW - 6, listY, listH, lines.size(), visibleRows(), scroll);
        }
        int helpY = top + panelH - FOOT + 5;
        for (Object part : fontRendererObj
            .listFormattedStringToWidth(TerminalPanelScreen.tr("scc.gui.recent.help"), panelW - 84)) {
            if (helpY > top + panelH - 12) {
                break;
            }
            fontRendererObj.drawString(String.valueOf(part), left + 8, helpY, SccGui.MUTED, false);
            helpY += 10;
        }
    }

    private void drawWrapped(String text, int x, int y, int width, int color) {
        int lineY = y;
        for (Object part : fontRendererObj.listFormattedStringToWidth(text, width)) {
            fontRendererObj.drawString(String.valueOf(part), x, lineY, color, false);
            lineY += 10;
        }
    }

    @Override
    protected boolean clickBody(int mouseX, int mouseY, int mouseButton) {
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        OrderRecentLine line = lines().get(index);
        SccButton.clickSound();
        if (mouseButton == 1) {
            OrderRecentClient.forget(terminalX, terminalY, terminalZ, line.getKey());
            return true;
        }
        if (mouseButton == 0) {
            closeScreen();
            if (picker != null) {
                picker.recentPicked(line, GuiScreen.isShiftKeyDown());
            }
            return true;
        }
        return true;
    }

    @Override
    protected boolean scrollBody(int direction) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll + direction));
        return maxScroll() > 0;
    }

    @Override
    protected List<String> tooltipAt(int mouseX, int mouseY) {
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return null;
        }
        return OrderRecentRow.tooltip(lines().get(index));
    }

    /** Tooltip lines of one line for tests and callers; same wording as the row above the grid. */
    public static List<String> describe(OrderRecentLine line) {
        if (line == null) {
            return Collections.emptyList();
        }
        return OrderRecentRow.tooltip(line);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            closeScreen();
            return;
        }
        if (keyCode == 200) {
            scrollBody(-1);
            return;
        }
        if (keyCode == 208) {
            scrollBody(1);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

}
