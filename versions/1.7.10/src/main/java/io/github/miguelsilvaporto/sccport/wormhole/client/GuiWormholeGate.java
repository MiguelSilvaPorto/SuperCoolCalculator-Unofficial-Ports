/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wormhole Gate / Wormhole Remote window adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/screen/WormholeGateScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.client.StarFx;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wormhole.ContainerWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeColors;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeDestination;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeNetwork;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeText;

@SideOnly(Side.CLIENT)
public final class GuiWormholeGate extends SccContainerScreen<ContainerWormholeGate> {

    private static final int CX = 76;
    private static final int CW = 196;
    private static final int W = 280;
    private static final int H_GATE = 220;
    private static final int H_REMOTE = 196;
    private static final int NAME_Y = 20;
    private static final int INFO_Y = 40;
    private static final int LIST_Y = 54;
    private static final int ROW_H = 24;
    private static final int ROWS = 5;
    private static final int COLOR_Y = 180;
    private static final int SWATCH_Y = 191;
    private static final int SWATCH = 11;
    private static final int SWATCH_STEP = 14;
    private static final long CROSS_DIM_BASE = 4611686018427387903L;

    private static boolean byName;

    private final ContainerWormholeGate menu;
    private final List<SccButton> rows = new ArrayList<SccButton>();
    private final List<SccButton> swatches = new ArrayList<SccButton>();
    private List<Integer> order = Collections.emptyList();
    private int scroll;
    private String typed = "";
    private boolean typing;
    private String label;
    private int color;
    private int openedTicks;
    private int lastRevision = -1;
    private SccButton sortButton;

    public GuiWormholeGate(ContainerWormholeGate container, InventoryPlayer inventory) {
        super(container);
        this.menu = container;
        this.xSize = W;
        this.ySize = container.remote() ? H_REMOTE : H_GATE;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
        this.label = container.label();
        this.color = readColor();
    }

    private int readColor() {
        if (menu.remote()) {
            return 0;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && minecraft.theWorld != null
            && minecraft.theWorld.blockExists(menu.x(), menu.y(), menu.z())) {
            TileEntity tile = minecraft.theWorld.getTileEntity(menu.x(), menu.y(), menu.z());
            if (tile instanceof TileEntityWormholeGate) {
                return ((TileEntityWormholeGate) tile).portalColor();
            }
        }
        return 0;
    }

    @Override
    protected String windowKey() {
        return menu.remote() ? "GuiWormholeRemote" : "GuiWormholeGate";
    }

    @Override
    protected String windowTitle() {
        return I18n.format(menu.remote() ? "scc.gui.wormhole_remote.title" : "scc.gui.wormhole.title");
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected int frameRgb() {
        return portalRgb();
    }

    @Override
    public void initGui() {
        super.initGui();
        clearRail();
        rows.clear();
        swatches.clear();
        if (!menu.remote()) {
            rail(new SccButton(I18n.format("scc.gui.wormhole.rename"), new Runnable() {

                @Override
                public void run() {
                    startTyping();
                }
            }).icon("rename")
                .describe(I18n.format("scc.gui.wormhole.rename"), null, I18n.format("scc.gui.wormhole.rename.tip")));
        }
        sortButton = rail(new SccButton(I18n.format("scc.gui.wormhole.sort"), new Runnable() {

            @Override
            public void run() {
                toggleSort();
            }
        }));
        swatches.clear();
        if (!menu.remote()) {
            int firstX = guiLeft + CX + 1;
            for (int i = 0; i < WormholeColors.COUNT; i++) {
                final int chosen = i;
                swatches.add(new SccButton(colorName(i), new Runnable() {

                    @Override
                    public void run() {
                        pickColor(chosen);
                    }
                }).bounds(firstX + i * SWATCH_STEP, guiTop + SWATCH_Y, SWATCH, SWATCH));
            }
        }
        rebuildRows();
    }

    private static String colorName(int color) {
        return I18n.format("scc.gui.wormhole.color." + WormholeColors.NAMES[WormholeColors.clamp(color)]);
    }

    private void toggleSort() {
        byName = !byName;
        scroll = 0;
        rebuildRows();
    }

    private void startTyping() {
        typing = true;
        typed = label;
    }

    private void commitTyped() {
        if (!typing) {
            return;
        }
        typing = false;
        String clean = WormholeText.sanitizeLabel(typed);
        if (!clean.equals(label)) {
            label = clean;
            WormholeNetwork.sendRename(menu.x(), menu.y(), menu.z(), clean);
        }
    }

    private void pickColor(int chosen) {
        if (chosen != color) {
            color = chosen;
            WormholeNetwork.sendColor(menu.x(), menu.y(), menu.z(), chosen);
        }
    }

    private void jump(int index) {
        if (mc != null && mc.playerController != null) {
            mc.playerController.sendEnchantPacket(menu.windowId, index);
        }
    }

    private static String name(WormholeDestination destination) {
        if (destination.label() != null && !destination.label()
            .isEmpty()) {
            return destination.label();
        }
        String fallback = I18n.format("tile.wormhole_gate.name");
        return fallback == null || fallback.isEmpty() ? "Wormhole Gate" : fallback;
    }

    private void rebuildRows() {
        List<WormholeDestination> targets = menu.targets();
        List<Integer> nextOrder = new ArrayList<Integer>();
        for (int i = 0; i < targets.size(); i++) {
            nextOrder.add(Integer.valueOf(i));
        }
        if (byName) {
            Collections.sort(nextOrder, new Comparator<Integer>() {

                @Override
                public int compare(Integer first, Integer second) {
                    String a = name(
                        menu.targets()
                            .get(first.intValue())).toLowerCase(Locale.ROOT);
                    String b = name(
                        menu.targets()
                            .get(second.intValue())).toLowerCase(Locale.ROOT);
                    return a.compareTo(b);
                }
            });
        } else {
            Collections.sort(nextOrder, new Comparator<Integer>() {

                @Override
                public int compare(Integer first, Integer second) {
                    WormholeDestination a = menu.targets()
                        .get(first.intValue());
                    WormholeDestination b = menu.targets()
                        .get(second.intValue());
                    return Long.compare(distanceKey(a), distanceKey(b));
                }
            });
        }
        order = nextOrder;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, order.size() - ROWS)));
        rows.clear();
        for (int row = 0; row < Math.min(ROWS, order.size()); row++) {
            final int targetIndex = order.get(scroll + row)
                .intValue();
            WormholeDestination destination = targets.get(targetIndex);
            rows.add(new SccButton(name(destination), new Runnable() {

                @Override
                public void run() {
                    jump(targetIndex);
                }
            }).bounds(guiLeft + CX, guiTop + LIST_Y + 2 + row * ROW_H, 190, ROW_H - 2));
        }
        if (sortButton != null) {
            sortButton.icon(byName ? "sort_name" : "sort_near");
            sortButton.describe(
                I18n.format("scc.gui.wormhole.sort"),
                I18n.format(byName ? "scc.gui.wormhole.sort.name" : "scc.gui.wormhole.sort.near"),
                I18n.format("scc.gui.wormhole.sort.tip"));
        }
    }

    private static long distanceKey(WormholeDestination destination) {
        if (destination.distance() < 0) {
            long cost = Math.min(destination.cost(), Long.MAX_VALUE / 4L);
            return CROSS_DIM_BASE + cost;
        }
        return destination.distance();
    }

    private int portalRgb() {
        return color == 0 ? 9062143 : WormholeColors.swatch(color);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        io.github.miguelsilvaporto.sccport.terminal.client.SccGui
            .panel(left, top, xSize, ySize, io.github.miguelsilvaporto.sccport.terminal.client.SccGui.BG);
        io.github.miguelsilvaporto.sccport.terminal.client.SccGui.header(left + 1, top + 1, xSize - 2, 14);
        io.github.miguelsilvaporto.sccport.terminal.client.SccGui.inset(left + CX - 1, top + LIST_Y, 198, 123);
        drawStage(left + 7, top + 18, 64, ySize - 25);
    }

    private void drawStage(int x, int y, int width, int height) {
        int rgb = portalRgb();
        int accent = color == 0 ? 5234943 : StarFx.blend(0xFF000000 | rgb, -1, 0.45F) & 0xFFFFFF;
        long seed = WirelessLink.packPosition(menu.x(), menu.y(), menu.z());
        StarFx.stage(x, y, width, height, rgb, seed);
        float time = StarFx.time();
        boolean ready = cooldownSeconds() <= 0;
        int cx = x + width / 2;
        int cy = y + height / 2 - 4;
        int rx = width / 2 - 8;
        int ry = Math.min(52, height / 2 - 18);
        StarFx.ellipseFill(cx, cy, rx + 6, ry + 6, StarFx.argb(rgb, ready ? 0.22F : 0.08F), StarFx.argb(rgb, 0.02F));
        StarFx.ellipseFill(cx, cy, rx + 3, ry + 3, -15068124, -13884872);
        StarFx.ellipseFill(
            cx,
            cy,
            rx,
            ry,
            StarFx.blend(-16448758, 0xFF000000 | rgb, ready ? 0.12F : 0.05F),
            StarFx.blend(-16448758, 0xFF000000 | rgb, ready ? 0.5F : 0.25F));
        float spin = time * (ready ? 0.11F : 0.025F);
        for (int arm = 0; arm < 3; arm++) {
            int armRgb = arm % 2 == 0 ? rgb : accent;
            for (int i = 0; i < 46; i++) {
                float s = i / 46.0F;
                double angle = spin + arm * Math.PI * 2.0D / 3.0D + s * 5.5D;
                int px = cx + (int) Math.round(Math.cos(angle) * s * (rx - 1));
                int py = cy + (int) Math.round(Math.sin(angle) * s * (ry - 1));
                float alpha = (ready ? 1.0F : 0.45F) * (0.35F + 0.65F * s);
                int dot = s < 0.2F ? 16777215 : StarFx.blend(0xFF000000 | armRgb, -1, 0.25F) & 0xFFFFFF;
                StarFx.px(px, py, StarFx.argb(dot, alpha));
                if (s > 0.3F) {
                    StarFx.px(px + 1, py, StarFx.argb(armRgb, alpha * 0.8F));
                    StarFx.px(px, py + 1, StarFx.argb(armRgb, alpha * 0.6F));
                }
            }
        }
        if (ready) {
            for (int i = 0; i < 5; i++) {
                float period = 40.0F;
                float phase = (time + i * period / 5.0F) / period;
                long cycle = (long) Math.floor(phase);
                float p = phase - (float) cycle;
                Random random = new Random(cycle * 13L + i * 101L);
                double angle = random.nextDouble() * Math.PI * 2.0D + p * 2.5D;
                float distance = 1.0F - p;
                int px = cx + (int) Math.round(Math.cos(angle) * distance * rx);
                int py = cy + (int) Math.round(Math.sin(angle) * distance * ry);
                StarFx.star(px, py, p < 0.6F ? 2 : 1, StarFx.argb(16777215, 0.9F * distance + 0.1F));
            }
        }
        StarFx.glow(cx, cy, 7, 16777215, ready ? 0.9F : 0.3F);
        StarFx.ellipse(
            cx,
            cy,
            rx,
            ry,
            StarFx.argb(StarFx.blend(0xFF000000 | rgb, -1, 0.5F) & 0xFFFFFF, ready ? 0.95F : 0.5F));
        StarFx.ellipse(cx, cy, rx + 3, ry + 3, -12766896);
        int barY = y + height - 12;
        long cooldownTicks = Math.max(1L, menu.cooldown());
        float fill = ready ? 1.0F : 1.0F - Math.max(0L, menu.cooldown() - openedTicks) / (float) cooldownTicks;
        StarFx.glassBar(x + 6, barY, width - 12, 6, fill, ready ? rgb : 15909198);
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        syncContainer();
        drawTitle();
        if (menu.remote()) {
            SccGui.clipped(
                fontRendererObj,
                I18n.format("scc.gui.wormhole_remote.hint"),
                CX,
                NAME_Y + 3,
                CW,
                SccGui.ACCENT);
        } else {
            SccGui.textField(CX, NAME_Y, CW, 14, typing);
            String shown = typing ? typed : label;
            if (typing) {
                if (shown.length() < 48) {
                    shown = shown + "_";
                }
            }
            if (shown == null || shown.isEmpty()) {
                SccGui.clipped(
                    fontRendererObj,
                    I18n.format("scc.gui.wormhole.name.hint"),
                    CX + 3,
                    NAME_Y + 3,
                    CW - 6,
                    SccGui.HINT_TEXT);
            } else {
                SccGui.clipped(fontRendererObj, shown, CX + 3, NAME_Y + 3, CW - 6, SccGui.TEXT);
            }
        }
        int seconds = cooldownSeconds();
        String cooldown = seconds > 0 ? I18n.format("scc.gui.wormhole.cooldown", Integer.valueOf(seconds))
            : I18n.format("scc.gui.wormhole.ready");
        int cooldownWidth = fontRendererObj.getStringWidth(cooldown);
        SccGui.clipped(
            fontRendererObj,
            I18n.format("scc.gui.wormhole.power", SccGui.num(menu.stored())),
            CX,
            INFO_Y,
            Math.max(0, 188 - cooldownWidth),
            SccGui.MUTED);
        drawStringRight(cooldown, xSize - 8, INFO_Y, seconds > 0 ? SccGui.WARN : SccGui.GOOD);
        List<WormholeDestination> targets = menu.targets();
        if (targets.isEmpty()) {
            text().wrapped(I18n.format("scc.gui.wormhole.empty"), CX + 6, LIST_Y + 10, 184, 6, SccGui.MUTED, 9);
        }
        for (int row = 0; row < rows.size(); row++) {
            SccButton button = rows.get(row);
            WormholeDestination destination = targets.get(
                order.get(scroll + row)
                    .intValue());
            boolean over = button.isOver(mouseX, mouseY);
            boolean affordable = destination.cost() <= menu.stored();
            int bx = button.getX() - guiLeft;
            int by = button.getY() - guiTop;
            if (over) {
                SccGui.rect(bx, by, bx + button.getWidth(), by + button.getHeight(), SccGui.ROW_HOVER);
            } else if (row % 2 == 1) {
                SccGui.rect(bx, by, bx + button.getWidth(), by + button.getHeight(), SccGui.ROW_ALT);
            }
            SccGui.rect(bx + 4, by + 7, bx + 9, by + 12, affordable ? -5213953 : -10859920);
            SccGui.rect(bx + 5, by + 8, bx + 8, by + 11, -15989228);
            String cost = destination.cost() <= 0L ? I18n.format("scc.gui.wormhole.free")
                : I18n.format("scc.gui.wormhole.cost", SccGui.num(destination.cost()));
            int costWidth = fontRendererObj.getStringWidth(cost);
            SccGui.clipped(
                fontRendererObj,
                name(destination),
                bx + 14,
                by + 2,
                button.getWidth() - 22 - costWidth,
                over ? SccGui.ACCENT : SccGui.TEXT);
            drawStringRight(cost, bx + button.getWidth() - 4, by + 2, affordable ? SccGui.GOOD : SccGui.BAD);
            SccGui.clipped(fontRendererObj, where(destination), bx + 14, by + 12, button.getWidth() - 18, SccGui.MUTED);
        }
        if (order.size() > ROWS) {
            int sbX = xSize - 13;
            int sbY = LIST_Y + 2;
            int sbH = 118;
            SccGui.rect(sbX, sbY, sbX + 4, sbY + sbH, SccGui.SCROLL_TRACK);
            int thumb = Math.max(10, sbH * ROWS / order.size());
            int thumbY = sbY + (sbH - thumb) * scroll / Math.max(1, order.size() - ROWS);
            SccGui.rect(sbX, thumbY, sbX + 4, thumbY + thumb, SccGui.SCROLL_THUMB);
        }
        if (!swatches.isEmpty()) {
            SccGui.clipped(fontRendererObj, I18n.format("scc.gui.wormhole.color"), CX, COLOR_Y, CW, SccGui.MUTED);
            for (int i = 0; i < swatches.size(); i++) {
                SccButton swatch = swatches.get(i);
                boolean selected = i == color;
                boolean hover = swatch.isOver(mouseX, mouseY);
                int border = selected ? -1 : (hover ? -5197632 : -14013900);
                int sx = swatch.getX() - guiLeft;
                int sy = swatch.getY() - guiTop;
                SccGui.rect(sx - 1, sy - 1, sx + swatch.getWidth() + 1, sy + swatch.getHeight() + 1, border);
                SccGui.rect(
                    sx,
                    sy,
                    sx + swatch.getWidth(),
                    sy + swatch.getHeight(),
                    0xFF000000 | WormholeColors.swatch(i));
                if (i == 0) {
                    SccGui.rect(sx, sy, sx + swatch.getWidth() / 2, sy + swatch.getHeight() / 2, -7715073);
                    SccGui.rect(
                        sx + swatch.getWidth() / 2,
                        sy + swatch.getHeight() / 2,
                        sx + swatch.getWidth(),
                        sy + swatch.getHeight(),
                        -11542273);
                }
            }
        }
    }

    private void drawStringRight(String text, int rightX, int y, int color) {
        if (text == null) {
            return;
        }
        fontRendererObj.drawString(text, rightX - fontRendererObj.getStringWidth(text), y, color);
    }

    private String where(WormholeDestination destination) {
        String dim = WormholeText.dimensionName(destination.dimension());
        return destination.distance() < 0 ? I18n.format("scc.gui.wormhole.other_dim", dim)
            : I18n.format("scc.gui.wormhole.distance", dim, SccGui.num(destination.distance()));
    }

    private int cooldownSeconds() {
        long left = (long) menu.cooldown() - openedTicks;
        return left <= 0L ? 0 : (int) ((left + 19L) / 20L);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawRailTooltip(mouseX, mouseY)) {
            return;
        }
        for (int i = 0; i < swatches.size(); i++) {
            if (swatches.get(i)
                .isOver(mouseX, mouseY)) {
                List<String> lines = new ArrayList<String>();
                lines.add((i == color ? EnumChatFormatting.GOLD : EnumChatFormatting.WHITE) + colorName(i));
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.wormhole.color.tip"));
                drawTooltip(lines, mouseX, mouseY);
                return;
            }
        }
        List<WormholeDestination> targets = menu.targets();
        for (int row = 0; row < rows.size(); row++) {
            if (rows.get(row)
                .isOver(mouseX, mouseY)) {
                WormholeDestination destination = targets.get(
                    order.get(scroll + row)
                        .intValue());
                List<String> lines = new ArrayList<String>();
                lines.add(EnumChatFormatting.WHITE + name(destination));
                lines.add(
                    EnumChatFormatting.GRAY.toString() + destination.x()
                        + ", "
                        + destination.y()
                        + ", "
                        + destination.z()
                        + "  "
                        + WormholeText.dimensionName(destination.dimension()));
                if (destination.cost() > menu.stored()) {
                    lines.add(
                        EnumChatFormatting.RED
                            + I18n.format("scc.gui.wormhole.short", SccGui.num(destination.cost() - menu.stored())));
                } else {
                    lines.add(
                        EnumChatFormatting.AQUA
                            + I18n.format(menu.remote() ? "scc.gui.wormhole_remote.open" : "scc.gui.wormhole.jump"));
                }
                drawTooltip(lines, mouseX, mouseY);
                return;
            }
        }
    }

    private boolean overName(int mouseX, int mouseY) {
        return !menu.remote() && mouseX >= guiLeft + CX
            && mouseX < guiLeft + xSize - 8
            && mouseY >= guiTop + NAME_Y
            && mouseY < guiTop + NAME_Y + 14;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && overName(mouseX, mouseY)) {
            if (!typing) {
                startTyping();
            }
            return;
        }
        if (typing) {
            commitTyped();
        }
        if (mouseButton == 0) {
            for (SccButton swatch : swatches) {
                if (swatch.click(mouseX, mouseY)) {
                    return;
                }
            }
            for (SccButton row : rows) {
                if (row.click(mouseX, mouseY)) {
                    return;
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || order.size() <= ROWS || mc == null) {
            return;
        }
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (mouseY >= guiTop + LIST_Y && mouseY < guiTop + LIST_Y + 123) {
            int next = Math.max(0, Math.min(order.size() - ROWS, scroll - (wheel > 0 ? 1 : -1)));
            if (next != scroll) {
                scroll = next;
                rebuildRows();
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (typing) {
            if (keyCode == 14) {
                if (!typed.isEmpty()) {
                    typed = typed.substring(0, typed.length() - 1);
                }
                return;
            }
            if (keyCode == 28 || keyCode == 156) {
                commitTyped();
                return;
            }
            if (keyCode == 1) {
                typing = false;
                typed = "";
                return;
            }
            if (typedChar >= ' ' && typedChar != 167 && typed.length() < 48) {
                typed = typed + typedChar;
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        openedTicks++;
        syncContainer();
    }

    private void syncContainer() {
        WormholeClientProxy.applyPending(menu);
        if (menu.revision() != lastRevision) {
            lastRevision = menu.revision();
            if (!typing) {
                label = menu.label();
            }
            rebuildRows();
        }
    }

    @Override
    public void onGuiClosed() {
        commitTyped();
        super.onGuiClosed();
    }
}
