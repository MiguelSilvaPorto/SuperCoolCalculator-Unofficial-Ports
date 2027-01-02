package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.controller.client.ControllerItemPickerModel;
import io.github.miguelsilvaporto.sccport.controller.client.ControllerMapView;
import io.github.miguelsilvaporto.sccport.controller.client.ControllerRecipesPanel;
import io.github.miguelsilvaporto.sccport.controller.client.ControllerRulesPanel;
import io.github.miguelsilvaporto.sccport.controller.client.ControllerSyncClient;
import io.github.miguelsilvaporto.sccport.controller.client.ControllerUi;
import io.github.miguelsilvaporto.sccport.craft.OrderTimeouts;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TooltipLayout;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;
import io.github.miguelsilvaporto.sccport.wireless.network.RemoteControllerMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessToolMessage;

/**
 * Calculator Controller window in the SCC 1.7.3 look: Blocks tab, Power tab, the five-tab strip
 * and the upgrade confirmation/priority dialog. Adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), CalculatorControllerScreen, UpgradeConfirmPanel, UpgradePriorityPanel and
 * ControllerPowerPanel.
 */
public class GuiCalculatorController extends SizedScreen implements ItemUnderMouse {

    private static final int W = 230;
    private static final int H = 268;
    private static final int TAB_BLOCKS = 0;
    private static final int TAB_MAP = 1;
    private static final int TAB_POWER = 2;
    private static final int TAB_RULES = 3;
    private static final int TAB_RECIPES = 4;
    private static final ControllerTier[] TARGETS = new ControllerTier[] { ControllerTier.RED_DWARF,
        ControllerTier.YELLOW_STAR, ControllerTier.BLUE_GIANT, ControllerTier.NEUTRON_STAR,
        ControllerTier.SINGULARITY };
    private static final String[] TAB_KEYS = new String[] { "scc.gui.controller.tab.blocks",
        "scc.gui.controller.tab.map", "scc.gui.controller.tab.power", "scc.gui.controller.tab.rules",
        "scc.gui.controller.tab.recipes" };
    private static final String[] TAB_FALLBACK = new String[] { "Blocks", "Map", "Power", "Rules", "Recipes" };

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    /** Set when the window was opened from afar with a wireless terminal. */
    private TileEntityCalculatorController far;
    private int farAge;
    private static boolean farCrafting;
    private int lockedAt = -1000;
    private int left;
    private int top;
    private int tab = TAB_BLOCKS;
    private int scroll;
    private final List<PowerArrow> powerArrows = new ArrayList<PowerArrow>();
    private boolean priorityOpen;
    private boolean dismissedPreview;
    private List<UpgradeGroup> localOrder = UpgradeGroup.defaults();
    private EnumSet<UpgradeGroup> localOff = EnumSet.noneOf(UpgradeGroup.class);
    private String loadedPriority = "";

    private final ControllerRulesPanel rulesPanel = new ControllerRulesPanel();
    private final ControllerRecipesPanel recipesPanel = new ControllerRecipesPanel();
    private final ControllerItemPickerModel itemPicker = new ControllerItemPickerModel();
    private final ControllerMapView mapView = new ControllerMapView();
    private ControllerSyncData mapData;
    private boolean fullMapOpen;
    private final ControllerMapView fullMapView = new ControllerMapView();
    private StackPick pendingPick;
    private List<String> hoverTooltip = Collections.emptyList();

    private interface StackPick {

        void picked(ItemStack stack);
    }

    public GuiCalculatorController(World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        rulesPanel.setSink(new ControllerRulesPanel.Sink() {

            @Override
            public void sendAction(String action) {
                send(action);
            }

            @Override
            public void openItemPicker(final ControllerRulesPanel.ItemPick callback) {
                openPicker(new StackPick() {

                    @Override
                    public void picked(ItemStack stack) {
                        callback.picked(stack);
                    }
                });
            }
        });
        recipesPanel.setSink(new ControllerRecipesPanel.Sink() {

            @Override
            public void sendRecipeOp(String op) {
                send("recipe:" + op);
            }

            @Override
            public void openItemPicker(final ControllerRecipesPanel.ItemPick callback) {
                openPicker(new StackPick() {

                    @Override
                    public void picked(ItemStack stack) {
                        callback.picked(stack);
                    }
                });
            }
        });
    }

    private void openPicker(StackPick callback) {
        pendingPick = callback;
        itemPicker.open(width, height);
    }

    /** The controller of the linked network, seen from afar: everything is shown, nothing can be changed. */
    public static void receiveRemote(RemoteControllerMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        GuiCalculatorController open = mc.currentScreen instanceof GuiCalculatorController
            ? (GuiCalculatorController) mc.currentScreen
            : null;
        boolean showing = open != null && open.far != null;
        if (message.kind == RemoteControllerMessage.CLOSE) {
            if (showing) {
                mc.displayGuiScreen(null);
            }
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null || message.state == null) {
            return;
        }
        if (message.kind == RemoteControllerMessage.OPEN) {
            GuiCalculatorController screen = new GuiCalculatorController(mc.theWorld, message.x, message.y, message.z);
            screen.far = new TileEntityCalculatorController();
            screen.far.setWorldObj(mc.theWorld);
            screen.far.xCoord = message.x;
            screen.far.yCoord = message.y;
            screen.far.zCoord = message.z;
            screen.far.readRemoteState(message.state);
            mc.thePlayer.openContainer = mc.thePlayer.inventoryContainer;
            mc.displayGuiScreen(screen);
        } else if (showing && open.x == message.x && open.y == message.y && open.z == message.z) {
            open.far.readRemoteState(message.state);
        }
    }

    /** Asks for the remote window; Esc leads back to the same kind of terminal. */
    public static void openRemote(net.minecraft.entity.player.EntityPlayer player, boolean crafting) {
        farCrafting = crafting;
        WirelessNetwork.sendToServer(new WirelessToolMessage(WirelessToolMessage.OPEN_CONTROLLER), player);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (far != null && ++farAge % 20 == 0) {
            WirelessNetwork.sendToServer(new WirelessToolMessage(WirelessToolMessage.REFRESH_CONTROLLER), mc.thePlayer);
        }
    }

    private void send(String action) {
        if (!locked()) {
            ControllerNetwork.sendAction(x, y, z, action);
        }
    }

    /** True from afar; the title then says for a moment where this can be done. */
    private boolean locked() {
        if (far == null) {
            return false;
        }
        lockedAt = farAge;
        return true;
    }

    private TileEntityCalculatorController controller() {
        if (far != null) {
            return far;
        }
        if (world == null) {
            return null;
        }
        TileEntity tile;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
            return null;
        }
        return tile instanceof TileEntityCalculatorController ? (TileEntityCalculatorController) tile : null;
    }

    /** The network must go on working while the player watches it, also in single player. */
    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, W, H };
    }

    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(chosenGuiScale(), W + 30, H + 8);
    }

    @Override
    public void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        left = Math.max(20, (width - W + 20) / 2);
        top = (height - H) / 2;
        if (far == null) {
            ControllerNetwork.sendAction(x, y, z, "watch");
        }
    }

    @Override
    public void onGuiClosed() {
        if (far == null) {
            ControllerNetwork.sendAction(x, y, z, "unwatch");
        }
        ControllerSyncClient.clear(x, y, z);
        itemPicker.close();
        fullMapOpen = false;
        super.onGuiClosed();
    }

    /** The tip of this picture. It waits until everything is drawn, or what comes later would cover it. */
    private List tip;

    @Override
    protected void drawHoveringText(List lines, int mouseX, int mouseY, FontRenderer font) {
        tip = lines;
    }

    private void paintTip(List lines, int mouseX, int mouseY, FontRenderer font) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        FontRenderer textFont = font == null ? fontRendererObj : font;
        TooltipLayout.Placement place = TooltipLayout
            .place(lines, width, height, mouseX, mouseY, ClientFont.width(textFont));
        int x = place.backgroundLeft;
        int y = place.backgroundTop;
        int w = place.backgroundRight - x;
        int h = place.backgroundBottom - y;
        // Item pictures lie in front of plain drawing, so the tip has to ignore the depth.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        SccGui.rect(x, y, x + w, y + h, 0xF0100010);
        SccGui.rect(x, y, x + w, y + 1, 0x505000FF);
        SccGui.rect(x, y + h - 1, x + w, y + h, 0x5028007F);
        SccGui.rect(x, y + 1, x + 1, y + h - 1, 0x505000FF);
        SccGui.rect(x + w - 1, y + 1, x + w, y + h - 1, 0x5028007F);
        for (int i = 0; i < place.lines.size(); i++) {
            textFont.drawStringWithShadow(
                place.lines.get(i),
                place.left,
                place.top + i * TooltipLayout.LINE_HEIGHT,
                0xFFFFFFFF);
        }
        GL11.glPopAttrib();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        left = Math.max(20, (width - W + 20) / 2);
        top = (height - H) / 2;
        hoverTooltip = Collections.emptyList();
        TileEntityCalculatorController te = controller();
        tip = null;
        drawMain(te, mouseX, mouseY);
        boolean previewOpen = far == null && te != null
            && te.previewTier() != null
            && !te.previewTier()
                .isEmpty()
            && !dismissedPreview;
        if (te != null && (te.previewTier() == null || te.previewTier()
            .isEmpty())) {
            dismissedPreview = false;
            priorityOpen = false;
        }
        if (previewOpen || fullMapOpen || itemPicker.isOpen()) {
            // A window on top: what lies behind it says nothing.
            tip = null;
        }
        if (previewOpen) {
            drawConfirm(te, mouseX, mouseY);
            if (priorityOpen) {
                drawPriority(te, mouseX, mouseY);
            }
        } else {
            priorityOpen = false;
        }
        if (fullMapOpen) {
            drawFullMap(te, mouseX, mouseY);
        }
        if (itemPicker.isOpen()) {
            drawItemPicker(mouseX, mouseY);
        }
        if (!hoverTooltip.isEmpty() && !itemPicker.isOpen() && !fullMapOpen) {
            drawHoveringText(hoverTooltip, mouseX, mouseY, fontRendererObj);
        }
        paintTip(tip, mouseX, mouseY, fontRendererObj);
        tip = null;
    }

    // ---------------------------------------------------------------------------------------
    // Main window
    // ---------------------------------------------------------------------------------------

    private String title() {
        String name = ControllerText.tr("scc.gui.controller.title", "Calculator Controller");
        if (far == null) {
            return name;
        }
        return name + " - "
            + (farAge - lockedAt < 40 ? ControllerText.tr("scc.gui.controller.remote.locked", "Only at the controller")
                : ControllerText.tr("scc.gui.controller.remote.view", "Remote view"));
    }

    private void drawMain(TileEntityCalculatorController te, int mouseX, int mouseY) {
        SccGui.panel(left, top, W, H, SccGui.BG);
        SccGui.header(left + 1, top + 1, W - 2, 14);
        SccGui.fitted(
            fontRendererObj,
            title(),
            left + 8,
            top + 4,
            W - 16,
            far != null && farAge - lockedAt < 40 ? SccGui.BAD : SccGui.ACCENT);
        int right = left + W;

        boolean powerOn = te == null || te.powerEnabled();
        boolean online = te == null || te.isOnline();
        boolean resting = te != null && te.isResting();
        String statusKey;
        String statusFallback;
        int statusColour;
        if (!powerOn) {
            statusKey = "scc.gui.controller.nopowermode";
            statusFallback = "Power off - network runs free";
            statusColour = SccGui.MUTED;
        } else if (online && resting) {
            statusKey = "scc.gui.controller.idle.short";
            statusFallback = "Resting - second controller";
            statusColour = SccGui.WARN;
        } else if (online) {
            statusKey = "scc.gui.controller.running";
            statusFallback = "Network running";
            statusColour = SccGui.GOOD;
        } else {
            statusKey = "scc.gui.controller.stopped";
            statusFallback = "Network stopped - out of power";
            statusColour = SccGui.BAD;
        }
        int infoX = left + 68;
        int infoW = W - 8 - 68;
        int lineY = top + 20;
        SccGui.rect(infoX, lineY + 2, infoX + 3, lineY + 5, statusColour);
        SccGui.fitted(
            fontRendererObj,
            ControllerText.tr(statusKey, statusFallback),
            infoX + 7,
            lineY,
            infoW - 7,
            statusColour);
        lineY += 12;
        long rate = te == null ? 0L : te.ratePerTick();
        SccGui.clipped(
            fontRendererObj,
            ControllerText.tr("scc.gui.controller.draw", "Draw: %s", formatRate(rate)),
            infoX,
            lineY,
            infoW,
            SccGui.TEXT);
        lineY += 12;
        int nodes = te == null ? 0 : te.nodeCount();
        String blocksText = nodes == 1 ? ControllerText.tr("scc.gui.controller.blocks.one", "1 block connected")
            : ControllerText.tr("scc.gui.controller.blocks", "%s blocks connected", Integer.valueOf(nodes));
        SccGui.clipped(fontRendererObj, blocksText, infoX, lineY, infoW, SccGui.MUTED);
        lineY += 13;

        long stored = te == null ? 0L : te.stored();
        int capacity = te == null ? 0 : te.capacity();
        int barX = infoX;
        int barY = top + ControllerTabsLayout.ENERGY_BAR_Y;
        int barW = infoW;
        int barH = ControllerTabsLayout.ENERGY_BAR_H;
        SccGui.inset(barX, barY, barW, barH);
        if (powerOn && capacity > 0) {
            int fill = (int) Math.min(barW - 2L, (long) (barW - 2) * Math.max(0L, stored) / Math.max(1, capacity));
            if (fill > 0) {
                SccGui
                    .rect(barX + 1, barY + 1, barX + 1 + fill, barY + barH - 1, online ? SccGui.ACCENT : SccGui.MUTED);
            }
        }
        String numbers = SccGui.num(stored) + " / " + SccGui.num(capacity) + " FE";
        String brief = TerminalNumbers.shortNumber(stored) + " / " + TerminalNumbers.shortNumber(capacity) + " FE";
        SccGui.firstFitting(
            fontRendererObj,
            powerOn ? new String[] { ControllerText
                .tr("scc.gui.controller.energy.buffer.short", "%s / %s FE", SccGui.num(stored), SccGui.num(capacity)),
                numbers, brief } : new String[] { ControllerText.tr("scc.gui.controller.off", "no power needed") },
            barX + 3,
            barY + ControllerTabsLayout.ENERGY_TEXT_DY,
            barW - 6,
            powerOn ? SccGui.TEXT : SccGui.MUTED);
        if (mouseX >= barX && mouseX < barX + barW && mouseY >= barY && mouseY < barY + barH) {
            List<String> tip = new ArrayList<String>();
            tip.add(
                ControllerText.tr(
                    "scc.gui.controller.energy.buffer",
                    "Controller: %s / %s FE",
                    SccGui.num(stored),
                    SccGui.num(capacity)));
            long battery = te == null ? 0L : te.batteryStored();
            long batteryMax = te == null ? 0L : te.batteryCapacity();
            if (batteryMax > 0L) {
                tip.add(
                    ControllerText.tr(
                        "scc.gui.controller.energy.storages",
                        "Energy Storages: %s / %s FE",
                        SccGui.num(battery),
                        SccGui.num(batteryMax)));
            } else {
                tip.add(
                    ControllerText.tr(
                        "scc.gui.controller.energy.nostorage",
                        "No Energy Storage in the network - add one to store more power"));
            }
            tip.add(
                ControllerText.tr(
                    "scc.gui.controller.energy.feed",
                    "Power comes in through a cable or Flux Point on the Controller or an Energy Storage, or from batteries behind a Storage Connector."));
            drawHoveringText(tip, mouseX, mouseY, fontRendererObj);
        }
        if (resting && te != null
            && !te.leadAt()
                .isEmpty()) {
            int leadY = top + 20;
            if (mouseX >= infoX && mouseX < left + W - 8 && mouseY >= leadY && mouseY < leadY + 12) {
                String where = te.leadAt();
                List<String> tip = new ArrayList<String>();
                tip.add(
                    ControllerText
                        .tr("scc.gui.controller.idle", "Resting - the controller at %s runs this network", where));
                tip.add(
                    ControllerText.tr(
                        "scc.gui.controller.idle.tip",
                        "This network has a second Calculator Controller (at %s) - only the first one pays for power and runs standing orders.",
                        where));
                drawHoveringText(tip, mouseX, mouseY, fontRendererObj);
            }
        }

        drawCore(te);

        // Tabs
        int tabX = left + 8;
        int tabY = top + 76;
        int tabW = (W - 16 - 4) / 5;
        for (int i = 0; i < 5; i++) {
            int bx = tabX + i * (tabW + 1);
            boolean hover = in(mouseX, mouseY, bx, tabY, tabW, 13);
            drawButton(bx, tabY, tabW, 13, ControllerText.tr(TAB_KEYS[i], TAB_FALLBACK[i]), i == tab, true, hover);
        }

        int contentY = top + 92;
        boolean showFoot = tab == TAB_BLOCKS || tab == TAB_MAP;
        int contentH = showFoot ? H - 92 - 30 - 4 : H - 92 - 4;
        ControllerSyncData snapshot = snapshot();
        if (tab == TAB_BLOCKS) {
            drawBlocks(te, contentY, contentH, mouseX, mouseY);
        } else if (tab == TAB_POWER) {
            drawPower(te, contentY, contentH, mouseX, mouseY);
        } else if (tab == TAB_MAP) {
            drawMapTab(snapshot, contentY, contentH, mouseX, mouseY);
        } else if (tab == TAB_RULES) {
            drawRulesTab(snapshot, contentY, contentH, mouseX, mouseY);
        } else if (tab == TAB_RECIPES) {
            drawRecipesTab(snapshot, contentY, contentH, mouseX, mouseY);
        }
        drawRail(mouseX, mouseY, snapshot);
        if (showFoot) {
            drawFooter(te, mouseX, mouseY);
        }
    }

    private ControllerSyncData snapshot() {
        return ControllerSyncClient.snapshot(x, y, z);
    }

    private long worldTime() {
        return world == null ? 0L : world.getTotalWorldTime();
    }

    private void drawRulesTab(ControllerSyncData data, int contentY, int contentH, int mouseX, int mouseY) {
        rulesPanel.draw(fontRendererObj, left + 8, contentY, W - 16, contentH, mouseX, mouseY, data, worldTime());
        List<String> tip = rulesPanel.tooltip();
        if (tip != null && !tip.isEmpty()) {
            hoverTooltip = tip;
        }
    }

    private void drawRecipesTab(ControllerSyncData data, int contentY, int contentH, int mouseX, int mouseY) {
        recipesPanel.draw(fontRendererObj, left + 8, contentY, W - 16, contentH, mouseX, mouseY, data);
        List<String> tip = recipesPanel.tooltip();
        if (tip != null && !tip.isEmpty()) {
            hoverTooltip = tip;
        }
    }

    private void drawMapTab(ControllerSyncData data, int contentY, int contentH, int mouseX, int mouseY) {
        int mx = left + 8;
        int my = contentY;
        int mw = W - 16;
        int mh = contentH;
        SccGui.inset(mx, my, mw, mh);
        if (data == null) {
            SccGui.fitted(
                fontRendererObj,
                ControllerText.tr("scc.constellation.waiting", "Charting the stars..."),
                mx + 4,
                my + mh / 2 - 4,
                mw - 8,
                SccGui.MUTED);
            return;
        }
        ensureMapView(mapView, data, mx, my, mw, mh, false);
        drawMapCanvas(mapView, data, mx, my, mw, mh, false, mouseX, mouseY);
    }

    private void ensureMapView(ControllerMapView view, ControllerSyncData data, int mx, int my, int mw, int mh,
        boolean fitFirst) {
        boolean first = view.data() == null;
        boolean rectChanged = view.left() != mx || view.top() != my || view.width() != mw || view.height() != mh;
        boolean sitesChanged = !sameMapSites(view.sites(), data.getMapSites());
        if (first) {
            view.open(data, x, y, z, mx, my, mw, mh, fitFirst);
        } else if (rectChanged) {
            view.resize(mx, my, mw, mh);
            if (sitesChanged) {
                view.open(data, x, y, z, mx, my, mw, mh, false);
            }
        } else if (sitesChanged) {
            view.open(data, x, y, z, mx, my, mw, mh, false);
        }
    }

    private static boolean sameMapSites(List<ControllerSyncData.MapSite> first,
        List<ControllerSyncData.MapSite> second) {
        if (first == second) {
            return true;
        }
        if (first == null || second == null || first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            ControllerSyncData.MapSite a = first.get(i);
            ControllerSyncData.MapSite b = second.get(i);
            if (a.x() != b.x() || a.y() != b.y()
                || a.z() != b.z()
                || !a.kind()
                    .equals(b.kind())
                || !a.name()
                    .equals(b.name())) {
                return false;
            }
        }
        return true;
    }

    private static boolean beginScissor(int x, int y, int width, int height) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) {
                return false;
            }
            ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
            int scale = Math.max(1, resolution.getScaleFactor());
            GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x * scale, mc.displayHeight - (y + height) * scale, width * scale, height * scale);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glPopAttrib();
    }

    private void drawMapCanvas(ControllerMapView view, ControllerSyncData data, int mx, int my, int mw, int mh,
        boolean large, int mouseX, int mouseY) {
        boolean scissored = beginScissor(mx + 1, my + 1, mw - 2, mh - 2);
        try {
            SccGui.rect(mx + 1, my + 1, mx + mw - 1, my + mh - 1, 0xFF0A0F16);
            List<ControllerSyncData.MapSite> sites = view.sites();
            int starSeed = 17;
            for (int i = 0; i < (large ? 60 : 24); i++) {
                starSeed = starSeed * 1103515245 + 12345;
                int sx = mx + 2 + Math.floorMod(starSeed >> 8, Math.max(1, mw - 4));
                starSeed = starSeed * 1103515245 + 12345;
                int sy = my + 2 + Math.floorMod(starSeed >> 8, Math.max(1, mh - 4));
                SccGui.rect(sx, sy, sx + 1, sy + 1, 0x44FFFFFF);
            }
            for (ControllerMapView.Link link : view.links()) {
                double x1 = view.nodeX(link.a);
                double y1 = view.nodeY(link.a);
                double x2 = view.nodeX(link.b);
                double y2 = view.nodeY(link.b);
                drawLine(
                    (int) Math.round(x1),
                    (int) Math.round(y1),
                    (int) Math.round(x2),
                    (int) Math.round(y2),
                    0x884A9CC4);
            }
            for (int i = 0; i < sites.size(); i++) {
                ControllerSyncData.MapSite site = sites.get(i);
                int nx = (int) Math.round(view.nodeX(i));
                int ny = (int) Math.round(view.nodeY(i));
                if (nx < mx - 4 || nx > mx + mw + 2 || ny < my - 4 || ny > my + mh + 2) {
                    continue;
                }
                int colour = ControllerMapView.kindColour(site.kind());
                SccGui.rect(nx - 4, ny - 4, nx + 5, ny + 5, (colour & 0xFFFFFF) | 0x33000000);
                SccGui.rect(nx - 2, ny - 2, nx + 3, ny + 3, colour);
                if (view.selected() == i) {
                    SccGui.outline(nx - 5, ny - 5, 11, 11, SccGui.WARN);
                }
            }
            String help = ControllerText.tr("scc.constellation.help", "Drag: move - Wheel: zoom - Right-drag: turn");
            List<String> helpLines = fontRendererObj.listFormattedStringToWidth(help, mw - 8);
            int helpCount = Math.min(helpLines.size(), ControllerTabsLayout.MAP_HELP_MAX_LINES);
            int helpTop = my + mh - 12 - (helpCount - 1) * 10;
            for (int h = 0; h < helpCount; h++) {
                SccGui.clipped(fontRendererObj, helpLines.get(h), mx + 4, helpTop + h * 10, mw - 8, SccGui.MUTED);
            }
            if (data.getAsleepCount() > 0) {
                String asleep = ControllerText.tr(
                    "scc.gui.controller.asleep",
                    "Part of the network is not loaded (%s area(s))",
                    Integer.valueOf(data.getAsleepCount()));
                SccGui.fitted(fontRendererObj, asleep, mx + 4, my + 4, mw - 8, SccGui.WARN);
                if (mouseX >= mx + 4 && mouseX < mx + mw - 4 && mouseY >= my + 4 && mouseY < my + 15) {
                    hoverTooltip = wrapTooltip(
                        "\u00a7e" + asleep,
                        "\u00a77" + ControllerText.tr(
                            "scc.gui.controller.asleep.tip",
                            "The network continues into chunks that are not loaded right now. Machines and storage there are missing from upgrades, autocrafting and the item list until those chunks are loaded again. SCC never loads chunks by itself: keep the area loaded with a chunk loader. Not loaded:"));
                }
            }
            if (data.isTruncated()) {
                String trunc = ControllerText.tr(
                    "scc.constellation.truncated",
                    "Big network: %s stars shown of %s blocks",
                    Integer.valueOf(sites.size()),
                    Integer.valueOf(sites.size()));
                int helpLinesCount = Math.min(
                    fontRendererObj.listFormattedStringToWidth(help, mw - 8)
                        .size(),
                    ControllerTabsLayout.MAP_HELP_MAX_LINES);
                int truncY = my + mh - 22 - Math.max(0, helpLinesCount - 1) * 10;
                SccGui.clipped(fontRendererObj, trunc, mx + 4, truncY, mw - 8, SccGui.WARN);
            }
            if (sites.isEmpty()) {
                SccGui.fitted(
                    fontRendererObj,
                    ControllerText.tr("scc.constellation.none", "No SCC network within 12 blocks"),
                    mx + 4,
                    my + mh / 2 - 4,
                    mw - 8,
                    SccGui.MUTED);
            }
            List<String> tip = view.tooltip(mouseX, mouseY);
            if (tip != null && !tip.isEmpty() && !large) {
                hoverTooltip = tip;
            } else if (tip != null && !tip.isEmpty() && large) {
                drawHoveringText(tip, mouseX, mouseY, fontRendererObj);
            }
        } finally {
            if (scissored) {
                endScissor();
            }
        }
    }

    private List<String> wrapTooltip(String... lines) {
        List<String> result = new ArrayList<String>();
        for (String line : lines) {
            for (Object part : fontRendererObj.listFormattedStringToWidth(line, 190)) {
                result.add((String) part);
            }
        }
        return result;
    }

    private static void drawLine(int x1, int y1, int x2, int y2, int colour) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int steps = Math.max(dx, dy);
        if (steps <= 0 || steps > 600) {
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x1 + (x2 - x1) * i / steps;
            int py = y1 + (y2 - y1) * i / steps;
            SccGui.rect(px, py, px + 1, py + 1, colour);
        }
    }

    private void drawFullMap(TileEntityCalculatorController te, int mouseX, int mouseY) {
        SccGui.rect(0, 0, width, height, 0x88000000);
        int pw = Math.min(Math.max(220, width - 12), 360);
        int ph = Math.min(Math.max(150, height - 12), 240);
        int px = (width - pw) / 2;
        int py = (height - ph) / 2;
        SccGui.panel(px, py, pw, ph, SccGui.BG);
        SccGui.header(px + 1, py + 1, pw - 2, 15);
        SccGui.clipped(
            fontRendererObj,
            ControllerText.tr("scc.constellation.title", "Constellation View"),
            px + 8,
            py + 4,
            pw - 60,
            SccGui.ACCENT);
        int[] close = new int[] { px + pw - 17, py + 3, 12, 12 };
        boolean closeHover = in(mouseX, mouseY, close[0], close[1], close[2], close[3]);
        drawPickerStyleButton(fontRendererObj, "cross", close, closeHover, closeHover ? SccGui.BAD : SccGui.MUTED);
        int mx = px + 6;
        int my = py + 19;
        int mw = pw - 12;
        int mh = ph - 19 - 22;
        SccGui.inset(mx, my, mw, mh);
        ControllerSyncData data = snapshot();
        if (data != null) {
            ensureMapView(fullMapView, data, mx, my, mw, mh, true);
            drawMapCanvas(fullMapView, data, mx, my, mw, mh, true, mouseX, mouseY);
        } else {
            SccGui.fitted(
                fontRendererObj,
                ControllerText.tr("scc.constellation.waiting", "Charting the stars..."),
                mx + 6,
                my + mh / 2 - 4,
                mw - 12,
                SccGui.MUTED);
        }
        int by = py + ph - 17;
        boolean fitHover = in(
            mouseX,
            mouseY,
            px + ControllerTabsLayout.FULL_MAP_FIT_DX,
            by,
            ControllerTabsLayout.FULL_MAP_FIT_W,
            ControllerTabsLayout.FULL_MAP_BUTTON_H);
        ControllerUi.drawButton(
            fontRendererObj,
            px + ControllerTabsLayout.FULL_MAP_FIT_DX,
            by,
            ControllerTabsLayout.FULL_MAP_FIT_W,
            ControllerTabsLayout.FULL_MAP_BUTTON_H,
            ControllerText.tr("scc.constellation.btn.fit", "Fit to window"),
            false,
            true,
            fitHover);
        boolean topHover = in(
            mouseX,
            mouseY,
            px + ControllerTabsLayout.FULL_MAP_TOP_DX,
            by,
            ControllerTabsLayout.FULL_MAP_TOP_W,
            ControllerTabsLayout.FULL_MAP_BUTTON_H);
        ControllerUi.drawButton(
            fontRendererObj,
            px + ControllerTabsLayout.FULL_MAP_TOP_DX,
            by,
            ControllerTabsLayout.FULL_MAP_TOP_W,
            ControllerTabsLayout.FULL_MAP_BUTTON_H,
            ControllerText.tr("scc.constellation.btn.top", "Top view"),
            fullMapView.topView(),
            true,
            topHover);
        if (fitHover) {
            hoverTooltip = Collections.singletonList(
                "\u00a77" + ControllerText.tr(
                    "scc.constellation.btn.fit.tip",
                    "Shows the whole network again, seen at an angle from above."));
        } else if (topHover) {
            hoverTooltip = Collections.singletonList(
                "\u00a77" + ControllerText
                    .tr("scc.constellation.btn.top.tip", "Straight from above, north up - like a map."));
        } else if (closeHover) {
            hoverTooltip = Collections.singletonList("\u00a77" + ControllerUi.tr("scc.gui.tree.close", "Close"));
        }
        if (!hoverTooltip.isEmpty()) {
            drawHoveringText(hoverTooltip, mouseX, mouseY, fontRendererObj);
        }
    }

    private static void drawPickerStyleButton(FontRenderer font, String glyph, int[] rect, boolean hover, int colour) {
        SccGui.raised(
            rect[0],
            rect[1],
            rect[2],
            rect[3],
            hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
            hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
            hover ? SccGui.ACCENT : SccGui.BORDER);
        SccGui.glyph(glyph, rect[0], rect[1], rect[2], rect[3], colour);
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (!itemPicker.isOpen()) {
            return null;
        }
        ItemStack stack = itemPicker.hovered(mouseX, mouseY);
        return stack != null && stack.getItem() != null ? stack.copy() : null;
    }

    private void drawItemPicker(int mouseX, int mouseY) {
        itemPicker.recenter(width, height);
        SccGui.rect(0, 0, width, height, 0x88000000);
        int px = itemPicker.left();
        int py = itemPicker.top();
        SccGui.panel(px, py, ControllerItemPickerModel.WIDTH, ControllerItemPickerModel.HEIGHT, SccGui.BG);
        SccGui.header(px + 1, py + 1, ControllerItemPickerModel.WIDTH - 2, 14);
        SccGui.clipped(
            fontRendererObj,
            ControllerUi.tr("scc.gui.pick.title", "Select item"),
            px + 8,
            py + 4,
            ControllerItemPickerModel.WIDTH - 50,
            SccGui.ACCENT);
        int[] close = itemPicker.closeButton();
        drawPickerStyleButton(
            fontRendererObj,
            "cross",
            close,
            itemPicker.overClose(mouseX, mouseY),
            itemPicker.overClose(mouseX, mouseY) ? SccGui.BAD : SccGui.MUTED);
        int[] field = itemPicker.searchField();
        SccGui.textField(field[0], field[1], field[2], field[3], true);
        if (itemPicker.getSearch()
            .isEmpty()) {
            SccGui.clipped(
                fontRendererObj,
                ControllerUi.tr("scc.gui.pick.search", "Search..."),
                field[0] + 4,
                field[1] + 3,
                field[2] - 8,
                SccGui.HINT_TEXT);
        } else {
            SccGui.clipped(
                fontRendererObj,
                itemPicker.getSearch(),
                field[0] + 4,
                field[1] + 3,
                field[2] - 8,
                SccGui.TEXT);
        }
        int[] craft = itemPicker.craftableButton();
        boolean craftHover = itemPicker.overCraftable(mouseX, mouseY);
        ControllerUi.drawButton(
            fontRendererObj,
            craft[0],
            craft[1],
            craft[2],
            craft[3],
            ControllerUi.tr("scc.gui.pick.craftable", "craftable only"),
            itemPicker.isCraftableOnly(),
            true,
            craftHover);
        int gx = itemPicker.gridX();
        int gy = itemPicker.gridY();
        int gw = itemPicker.gridW();
        int gh = itemPicker.gridH();
        SccGui.inset(gx - 1, gy - 1, gw + 2, gh + 2);
        List<ItemStack> results = itemPicker.results();
        int cols = ControllerItemPickerModel.columns();
        int visibleRows = itemPicker.visibleRows();
        ItemStack hovered = itemPicker.hovered(mouseX, mouseY);
        for (int row = 0; row < visibleRows; row++) {
            for (int col = 0; col < cols; col++) {
                int index = (itemPicker.getScroll() + row) * cols + col;
                if (index >= results.size()) {
                    break;
                }
                int sx = gx + col * 18;
                int sy = gy + row * 18;
                SccGui.slot(sx, sy);
                boolean hover = mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
                if (hover) {
                    SccGui.rect(sx + 1, sy + 1, sx + 17, sy + 17, SccGui.GRID_HOVER);
                }
                ControllerUi.drawItem(fontRendererObj, results.get(index), sx + 1, sy + 1);
            }
        }
        int totalRows = (results.size() + cols - 1) / cols;
        if (totalRows > visibleRows) {
            SccGui.verticalScrollbar(gx + gw + 2, gy, gh, results.size(), cols, visibleRows, itemPicker.getScroll());
        } else {
            // keep the same reserved strip stable
        }
        String count = ControllerUi.tr("scc.gui.pick.count", "%s items", Integer.valueOf(results.size()));
        SccGui.clipped(
            fontRendererObj,
            count,
            px + 8,
            py + ControllerItemPickerModel.HEIGHT - 12,
            ControllerItemPickerModel.WIDTH - 16,
            SccGui.MUTED);
        if (hovered != null) {
            try {
                drawHoveringText(Collections.singletonList(hovered.getDisplayName()), mouseX, mouseY, fontRendererObj);
            } catch (RuntimeException ignored) {
                // missing display name
            }
        }
    }

    private static final class RailButton {

        final String id;
        final String glyph;
        final boolean toggled;
        final List<String> tooltip;

        RailButton(String id, String glyph, boolean toggled, List<String> tooltip) {
            this.id = id;
            this.glyph = glyph;
            this.toggled = toggled;
            this.tooltip = tooltip;
        }
    }

    private static final class PowerArrow {

        final int x;
        final int y;
        final String group;
        final int delta;

        PowerArrow(int x, int y, String group, int delta) {
            this.x = x;
            this.y = y;
            this.group = group;
            this.delta = delta;
        }
    }

    private List<RailButton> railButtons(ControllerSyncData data) {
        List<RailButton> buttons = new ArrayList<RailButton>();
        if (tab == TAB_POWER) {
            net.minecraft.tileentity.TileEntity raw = controller();
            TileEntityCalculatorController te = raw instanceof TileEntityCalculatorController
                ? (TileEntityCalculatorController) raw
                : null;
            boolean shedOn = te == null || te.powerView()
                .enabled();
            buttons.add(
                new RailButton(
                    "shed",
                    "fuel",
                    shedOn,
                    java.util.Arrays.asList(
                        "\u00a7f" + ControllerText.tr("scc.gui.power.shed", "Load shedding"),
                        "\u00a77" + (shedOn ? ControllerText.tr("scc.gui.state.on", "On")
                            : ControllerText.tr("scc.gui.state.off", "Off")),
                        "\u00a77" + ControllerText.tr(
                            "scc.gui.power.shed.tip",
                            "On a power shortage, switch off groups in the order shown (Sky Harvesters first, Crafters last) instead of letting the whole network go offline."))));
            buttons.add(
                new RailButton(
                    "powerreset",
                    "refresh",
                    false,
                    java.util.Arrays.asList(
                        "\u00a7f" + ControllerText.tr("scc.gui.power.reset", "Default order"),
                        "\u00a77" + ControllerText.tr(
                            "scc.gui.power.reset.tip",
                            "Put the groups back in the default order: harvesters, distributor, charging, export, forge, accelerators, machines, crafters."))));
        }
        if (tab == TAB_MAP) {
            buttons.add(
                new RailButton(
                    "map",
                    "star",
                    false,
                    java.util.Arrays.asList(
                        "\u00a7f" + ControllerText.tr("scc.constellation.btn.full", "Constellation View"),
                        "\u00a77" + ControllerText.tr(
                            "scc.constellation.btn.full.tip",
                            "Opens the network as a star map in a big window."))));
        } else if (tab == TAB_RULES) {
            buttons.add(
                new RailButton(
                    "newrule",
                    "plus",
                    false,
                    java.util.Arrays.asList(
                        "\u00a7f" + ControllerText.tr("scc.gui.rules.add", "New rule"),
                        "\u00a77" + ControllerText.tr(
                            "scc.gui.rules.add.tip",
                            "Add a standing order: the network processes incoming items or overflow with your autocrafting."))));
        } else if (tab == TAB_RECIPES) {
            buttons.add(
                new RailButton(
                    "addrecipe",
                    "plus",
                    false,
                    java.util.Arrays.asList(
                        "\u00a7f" + ControllerText.tr("scc.gui.reciperules.add", "Add recipe rule"),
                        "\u00a77" + ControllerText.tr(
                            "scc.gui.reciperules.add.tip",
                            "Pick an item, then set the order of its recipe types and which ones are never used."))));
        }
        if (tab == TAB_RULES || tab == TAB_RECIPES) {
            int mode = data == null ? 0 : data.getCompressMode();
            buttons.add(
                new RailButton(
                    "compress",
                    "matter",
                    mode != 0,
                    java.util.Arrays.asList(
                        "\u00a7f" + ControllerUi.tr("scc.gui.compress", "Auto-compress"),
                        "\u00a77" + ControllerUi.tr("scc.gui.compress.mode." + mode, "Off"),
                        "\u00a77" + ControllerUi.tr(
                            "scc.gui.compress.tip",
                            "The network packs nuggets into ingots and ingots into blocks in the background."))));
        }
        int timeout = data == null ? 0 : data.getOrderTimeout();
        String timeoutName = OrderTimeouts.nameOf(timeout);
        buttons.add(
            new RailButton(
                "timeout",
                "clock",
                timeout != 0,
                java.util.Arrays.asList(
                    "\u00a7f" + ControllerUi.tr("scc.gui.controller.timeout", "Order patience (network)"),
                    "\u00a77" + ControllerUi.tr(
                        "scc.gui.sides.timeout.state",
                        "Orders give up after: %s",
                        ControllerUi.tr("scc.settings.orderTimeout." + timeoutName, timeoutName)),
                    "\u00a77" + ControllerUi.tr(
                        "scc.gui.controller.timeout.tip",
                        "How long waiting orders in this network may stand still before they give up on their own - for every order, also from Requesters and order lists."))));
        return buttons;
    }

    private int railX() {
        return left - 20;
    }

    private int railButtonY(int index) {
        return top + 20 + index * 18;
    }

    private void drawRail(int mouseX, int mouseY, ControllerSyncData data) {
        int rx = railX();
        SccGui.rail(rx, top, 18, H);
        List<RailButton> buttons = railButtons(data);
        for (int i = 0; i < buttons.size(); i++) {
            RailButton button = buttons.get(i);
            int bx = rx + 2;
            int by = railButtonY(i);
            boolean hover = in(mouseX, mouseY, bx, by, 14, 14);
            SccGui.raised(
                bx,
                by,
                14,
                14,
                hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
                hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
                hover ? SccGui.ACCENT : (button.toggled ? SccGui.ACCENT : SccGui.BORDER));
            SccGui.glyph(button.glyph, bx, by, 14, 14, button.toggled ? SccGui.ACCENT : SccGui.GLYPH);
            if (hover) {
                hoverTooltip = button.tooltip;
            }
        }
    }

    private boolean railClicked(int mouseX, int mouseY, int button, ControllerSyncData data) {
        int rx = railX();
        if (mouseX < rx || mouseX >= rx + 18 || mouseY < top || mouseY >= top + H) {
            return false;
        }
        List<RailButton> buttons = railButtons(data);
        for (int i = 0; i < buttons.size(); i++) {
            int bx = rx + 2;
            int by = railButtonY(i);
            if (!in(mouseX, mouseY, bx, by, 14, 14)) {
                continue;
            }
            RailButton spec = buttons.get(i);
            if ("map".equals(spec.id)) {
                fullMapOpen = true;
            } else if (locked()) {
                return true;
            } else if ("newrule".equals(spec.id)) {
                tab = TAB_RULES;
                rulesPanel.startNew();
            } else if ("addrecipe".equals(spec.id)) {
                tab = TAB_RECIPES;
                recipesPanel.startNew();
            } else if ("compress".equals(spec.id)) {
                int mode = data == null ? 0 : data.getCompressMode();
                send("compress:" + ((mode + 1) % 4));
            } else if ("timeout".equals(spec.id)) {
                int timeout = data == null ? 0 : data.getOrderTimeout();
                send("timeout:" + OrderTimeouts.next(timeout, button == 1));
            } else if ("shed".equals(spec.id)) {
                net.minecraft.tileentity.TileEntity raw = controller();
                TileEntityCalculatorController te = raw instanceof TileEntityCalculatorController
                    ? (TileEntityCalculatorController) raw
                    : null;
                boolean shedOn = te == null || te.powerView()
                    .enabled();
                send("power:" + (shedOn ? "off" : "on"));
            } else if ("powerreset".equals(spec.id)) {
                send("power:reset");
            }
            return true;
        }
        return true;
    }

    private void drawCore(TileEntityCalculatorController te) {
        boolean online = te == null || te.isOnline();
        boolean powerOn = te == null || te.powerEnabled();
        int cx = left + 8 + 28;
        int cy = top + 18 + 28;
        int glow = online && powerOn ? 0x55 : 0x22;
        SccGui.rect(cx - 20, cy - 20, cx + 20, cy + 20, glow << 24 | 0x2A4A6A);
        SccGui.rect(cx - 16, cy - 16, cx + 16, cy + 16, glow << 24 | (online && powerOn ? 0x3A6A9A : 0x30343A));
        SccGui.rect(cx - 11, cy - 11, cx + 11, cy + 11, online && powerOn ? SccGui.ACCENT : SccGui.MUTED);
        SccGui.rect(cx - 7, cy - 7, cx + 7, cy + 7, SccGui.BG);
        SccGui.rect(cx - 4, cy - 4, cx + 4, cy + 4, online && powerOn ? SccGui.TEXT : SccGui.MUTED);
        int dots = te == null ? 0 : Math.min(12, te.nodeCount());
        for (int i = 0; i < dots; i++) {
            double angle = i * Math.PI * 2.0 / Math.max(1, dots);
            int dx = cx + (int) Math.round(Math.cos(angle) * 16.0);
            int dy = cy + (int) Math.round(Math.sin(angle) * 16.0);
            SccGui.rect(dx, dy, dx + 1, dy + 1, SccGui.TEXT);
        }
    }

    private void drawBlocks(TileEntityCalculatorController te, int contentY, int contentH, int mouseX, int mouseY) {
        List<String[]> rows = breakdownRows(te);
        int visible = Math.max(1, contentH / 12);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - visible)));
        for (int i = 0; i < visible && i + scroll < rows.size(); i++) {
            String[] row = rows.get(i + scroll);
            int rowY = contentY + i * 12;
            String name = ControllerText.blockName(row[0]);
            long count = parseLong(row[1]);
            long cost = parseLong(row[2]);
            String costText = formatRate(cost);
            int nameW = ControllerTabsLayout.blockNameWidth(ClientFont.width(fontRendererObj), costText);
            String rowText = count + "× " + name;
            SccGui.clipped(fontRendererObj, rowText, left + 8, rowY, nameW, SccGui.TEXT);
            int costX = left + W - 12 - fontRendererObj.getStringWidth(costText);
            fontRendererObj.drawString(costText, costX, rowY, SccGui.MUTED);
            if (mouseX >= left + 8 && mouseX < left + W - 12 && mouseY >= rowY && mouseY < rowY + 12) {
                hoverTooltip = Collections.singletonList("\u00a7f" + rowText + "  \u00a77" + costText);
            }
        }
        if (rows.isEmpty()) {
            SccGui.fitted(
                fontRendererObj,
                ControllerText.tr("scc.gui.controller.empty", "Nothing connected yet."),
                left + 8,
                contentY,
                W - 16,
                SccGui.MUTED);
        }
        if (rows.size() > visible) {
            drawScrollbar(left + W - 10, contentY, visible * 12, rows.size(), visible, scroll);
        }
    }

    private void drawPower(TileEntityCalculatorController te, int contentY, int contentH, int mouseX, int mouseY) {
        powerArrows.clear();
        int x0 = left + 8;
        int w = W - 16;
        PowerLedger.View view = te == null ? PowerLedger.View.EMPTY : te.powerView();
        boolean powerOn = te == null || te.powerEnabled();
        long generation = view.generation();
        long use = view.consumption();
        String gen = ControllerText.tr("scc.gui.power.gen", "Generation %s", formatPowerRate(generation));
        String used = ControllerText.tr("scc.gui.power.use", "Use %s", formatPowerRate(use));
        SccGui.clipped(fontRendererObj, gen, x0, contentY, w - fontRendererObj.getStringWidth(used) - 6, SccGui.GOOD);
        fontRendererObj.drawString(used, left + W - 8 - fontRendererObj.getStringWidth(used), contentY, SccGui.WARN);
        int y = contentY + 11;

        long barMax = Math.max(1L, Math.max(generation, use));
        drawPowerBar(x0, y, w, view.sources(), barMax);
        if (in(mouseX, mouseY, x0, y, w, 7)) {
            hoverTooltip = powerSourceTooltip(view);
        }
        y += 8;
        drawPowerUseBar(x0, y, w, view, barMax);
        if (in(mouseX, mouseY, x0, y, w, 7)) {
            hoverTooltip = powerUseTooltip(view);
        }
        y += 10;

        String balance;
        int balanceColour;
        String exact = null;
        if (!powerOn) {
            balance = ControllerText.tr("scc.gui.power.nopowermode", "Power mode is off - nothing is charged");
            balanceColour = SccGui.MUTED;
        } else if (generation == use) {
            balance = ControllerText.tr("scc.gui.power.balanced", "Balanced - generation equals use");
            balanceColour = SccGui.GOOD;
        } else if (generation > use) {
            long surplus = generation - use;
            balance = ControllerText
                .tr("scc.gui.power.surplus", "Surplus %s - the stock is growing", formatPowerRate(surplus));
            exact = formatPowerExact(surplus);
            balanceColour = SccGui.GOOD;
        } else {
            long deficit = use - generation;
            long stored = te == null ? 0L : te.stored() + te.batteryStored();
            long ticksLeft = deficit <= 0L ? 0L
                : (stored > 92233720368547758L ? 461168601842738790L : stored * 100L / deficit);
            balance = ControllerText.tr(
                "scc.gui.power.deficit",
                "Deficit %s - empty in about %s",
                formatPowerRate(deficit),
                duration(ticksLeft / 20L));
            exact = "-" + formatPowerExact(deficit);
            balanceColour = SccGui.BAD;
        }
        SccGui.fitted(fontRendererObj, balance, x0, y, w, balanceColour);
        if (exact != null && in(mouseX, mouseY, x0, y, w, 10)) {
            hoverTooltip = java.util.Arrays
                .asList("\u00a7f" + balance, "\u00a77" + ControllerText.tr("scc.gui.power.exact", "Exact: %s", exact));
        }
        y += 11;

        if (!view.shed()
            .isEmpty()) {
            SccGui.fitted(
                fontRendererObj,
                ControllerText.tr(
                    "scc.gui.power.shedding",
                    "Power shortage: %s group(s) switched off",
                    Integer.valueOf(
                        view.shed()
                            .size())),
                x0,
                y,
                w,
                SccGui.WARN);
            y += 11;
        } else if (!view.enabled()) {
            SccGui.fitted(
                fontRendererObj,
                ControllerText
                    .tr("scc.gui.power.sheddingoff", "Load shedding is off - a shortage stops the whole network"),
                x0,
                y,
                w,
                SccGui.MUTED);
            y += 11;
        }

        y = drawPowerChart(x0, y, w, Math.min(38, Math.max(24, contentY + contentH - y - 60)), view, mouseX, mouseY);
        y += 2;
        y = drawPowerGroups(x0, y, w, contentY + contentH - y, view, mouseX, mouseY);
    }

    private void drawPowerBar(int x, int y, int w, Map<String, Long> sources, long max) {
        SccGui.inset(x, y, w, 6);
        int cx = x + 1;
        for (Map.Entry<String, Long> entry : sources.entrySet()) {
            long value = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            int fill = (int) Math.round((double) (w - 2) * value / (double) max);
            if (fill > 0) {
                int end = Math.min(x + w - 1, cx + fill);
                SccGui.rect(cx, y + 1, end, y + 5, PowerGroups.sourceColour(entry.getKey()));
                cx += fill;
            }
        }
    }

    private void drawPowerUseBar(int x, int y, int w, PowerLedger.View view, long max) {
        SccGui.inset(x, y, w, 6);
        int cx = x + 1;
        for (String group : powerSortedGroups(view)) {
            boolean shed = view.shed()
                .contains(group);
            long[] row = view.groups()
                .get(group);
            long base = row == null || row.length < 1 ? 0L : row[0];
            long drawn = row == null || row.length < 2 ? 0L : row[1];
            long value = (shed ? 0L : base) + drawn;
            if (value <= 0L) {
                continue;
            }
            int fill = (int) Math.round((double) (w - 2) * value / (double) max);
            if (fill > 0) {
                int end = Math.min(x + w - 1, cx + fill);
                SccGui.rect(cx, y + 1, end, y + 5, PowerGroups.groupColour(group));
                cx += fill;
            }
        }
    }

    private List<String> powerSourceTooltip(PowerLedger.View view) {
        List<String> tip = new ArrayList<String>();
        tip.add("\u00a7a" + ControllerText.tr("scc.gui.power.gen.title", "Generation"));
        tip.add(
            "\u00a7f" + ControllerText.tr("scc.gui.power.gen", "Generation %s", formatPowerExact(view.generation())));
        tip.add("\u00a7f" + ControllerText.tr("scc.gui.power.use", "Use %s", formatPowerExact(view.consumption())));
        for (Map.Entry<String, Long> entry : view.sources()
            .entrySet()) {
            String name = powerSourceName(entry.getKey());
            tip.add(
                "\u00a77" + name
                    + "  "
                    + formatPowerRate(
                        entry.getValue() == null ? 0L
                            : entry.getValue()
                                .longValue()));
        }
        if (view.sources()
            .isEmpty()) {
            tip.add("\u00a78" + ControllerText.tr("scc.gui.power.gen.none", "No generation yet"));
        }
        tip.add(
            "\u00a78" + ControllerText.tr(
                "scc.gui.power.gen.tip",
                "Generation from the Calculator Controller, batteries and what flows through Network Cables into the network."));
        return tip;
    }

    private List<String> powerUseTooltip(PowerLedger.View view) {
        List<String> tip = new ArrayList<String>();
        tip.add("\u00a76" + ControllerText.tr("scc.gui.power.use.title", "Consumption"));
        tip.add("\u00a7f" + ControllerText.tr("scc.gui.power.use", "Use %s", formatPowerExact(view.consumption())));
        for (String group : powerSortedGroups(view)) {
            long[] row = view.groups()
                .get(group);
            boolean shed = view.shed()
                .contains(group);
            long base = row == null || row.length < 1 ? 0L : row[0];
            long drawn = row == null || row.length < 2 ? 0L : row[1];
            long value = (shed ? 0L : base) + drawn;
            if (value <= 0L) {
                continue;
            }
            tip.add("\u00a77" + ControllerText.groupName(group) + "  " + formatPowerRate(value));
        }
        return tip;
    }

    private int drawPowerChart(int x, int y, int w, int h, PowerLedger.View view, int mouseX, int mouseY) {
        SccGui.inset(x, y, w, h);
        long[] gen = view.histGen();
        long[] use = view.histUse();
        int[] fill = view.histFill();
        int count = Math.min(gen.length, Math.min(use.length, fill.length));
        int ix = x + 2;
        int iw = w - 4;
        int iy = y + 2;
        int ih = h - 4;
        SccGui.rect(ix, iy + ih / 2, ix + iw, iy + ih / 2 + 1, 0x30606060);
        fontRendererObj.drawString("-24h", x, y + h + 1, SccGui.MUTED);
        String now = ControllerText.tr("scc.gui.power.now", "now");
        fontRendererObj.drawString(now, x + w - fontRendererObj.getStringWidth(now), y + h + 1, SccGui.MUTED);
        String mid = "-12h";
        fontRendererObj.drawString(mid, x + (w - fontRendererObj.getStringWidth(mid)) / 2, y + h + 1, SccGui.MUTED);
        if (count <= 0) {
            SccGui.clipped(
                fontRendererObj,
                ControllerText.tr("scc.gui.power.nohistory", "No history yet (about one sample every 12 minutes)."),
                ix + 2,
                iy + ih / 2 - 4,
                iw - 4,
                SccGui.MUTED);
            return y + h + 10;
        }
        long max = 1L;
        for (int i = 0; i < count; i++) {
            max = Math.max(max, Math.max(gen[i], use[i]));
        }
        int points = 96;
        int offset = points - count;
        int prevGen = -1;
        int prevUse = -1;
        int hover = -1;
        for (int i = 0; i < count; i++) {
            int bucket = offset + i;
            int px = ix + bucket * iw / points;
            int nx = ix + (bucket + 1) * iw / points;
            int fillH = (int) Math.min((long) ih, (long) ih * fill[i] / 1000L);
            if (nx > px) {
                SccGui.rect(px, iy + ih - fillH, nx, iy + ih, 0x30448ED0);
            }
            int gy = iy + ih - 1 - (int) ((ih - 1) * gen[i] / max);
            int uy = iy + ih - 1 - (int) ((ih - 1) * use[i] / max);
            if (prevGen >= 0) {
                SccGui.rect(px, Math.min(prevGen, gy), px + 1, Math.max(prevGen, gy) + 1, SccGui.GOOD);
            }
            if (prevUse >= 0) {
                SccGui.rect(px, Math.min(prevUse, uy), px + 1, Math.max(prevUse, uy) + 1, SccGui.WARN);
            }
            SccGui.rect(px, gy, Math.max(nx, px + 1), gy + 1, SccGui.GOOD);
            SccGui.rect(px, uy, Math.max(nx, px + 1), uy + 1, SccGui.WARN);
            prevGen = gy;
            prevUse = uy;
            if (mouseX >= px && mouseX < Math.max(nx, px + 1) && mouseY >= y && mouseY < y + h) {
                hover = i;
            }
        }
        if (hover >= 0) {
            int bucket = offset + hover;
            int px = ix + bucket * iw / points;
            SccGui.rect(px, iy, px + 1, iy + ih, 0x80FFFFFF);
            long agoTicks = (count - 1 - hover) * 250L;
            hoverTooltip = java.util.Arrays.asList(
                "\u00a7f" + ControllerText.tr(
                    "scc.gui.power.chart.ago",
                    "%s game hours ago",
                    String.format("%.1f", Double.valueOf(agoTicks / 1000.0D))),
                "\u00a7a" + ControllerText.tr("scc.gui.power.gen", "Generation %s", formatPowerRate(gen[hover])),
                "\u00a76" + ControllerText.tr("scc.gui.power.use", "Use %s", formatPowerRate(use[hover])),
                "\u00a7b"
                    + ControllerText.tr("scc.gui.power.chart.fill", "Buffer: %s%%", Integer.valueOf(fill[hover] / 10)));
        }
        return y + h + 10;
    }

    private int drawPowerGroups(int x, int y, int w, int h, PowerLedger.View view, int mouseX, int mouseY) {
        fontRendererObj.drawString(ControllerText.tr("scc.gui.power.groups", "Groups"), x, y, SccGui.TEXT);
        String orderLabel = ControllerText.tr("scc.gui.power.order", "Shortage order");
        fontRendererObj.drawString(orderLabel, x + w - fontRendererObj.getStringWidth(orderLabel), y, SccGui.MUTED);
        if (in(mouseX, mouseY, x + w - 120, y, 120, 9)) {
            hoverTooltip = java.util.Arrays.asList(
                "\u00a7f" + orderLabel,
                "\u00a77" + ControllerText.tr(
                    "scc.gui.power.order.tip",
                    "On a power shortage the controller switches off the numbered groups one by one, number 1 first. They come back on in reverse once generation carries them again."));
        }
        y += 11;
        List<String> groups = powerDisplayGroups(view);
        int rowH = 11;
        int visible = Math.max(1, (h - 11) / rowH);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, groups.size() - visible)));
        for (int i = 0; i < visible && i + scroll < groups.size(); i++) {
            String group = groups.get(i + scroll);
            long[] row = view.groups()
                .get(group);
            long base = row == null || row.length < 1 ? 0L : row[0];
            long drawn = row == null || row.length < 2 ? 0L : row[1];
            long count = row == null || row.length < 3 ? 0L : row[2];
            boolean inOrder = view.order()
                .contains(group);
            boolean shed = view.shed()
                .contains(group);
            int rowY = y + i * rowH;
            if (in(mouseX, mouseY, x, rowY - 1, w - 8, rowH)) {
                SccGui.rect(x, rowY - 1, x + w - 8, rowY + rowH - 1, SccGui.ROW_HOVER);
            }
            SccGui.rect(x + 1, rowY + 1, x + 7, rowY + 7, PowerGroups.groupColour(group));
            int orderIndex = view.order()
                .indexOf(group);
            String label = (inOrder ? (orderIndex + 1) + ". " : "") + ControllerText.groupName(group)
                + (count > 0L ? "  \u00d7" + count : "");
            String value = shed ? ControllerText.tr("scc.gui.power.off", "OFF") : formatPowerRate(base + drawn);
            boolean dim = base <= 0L && drawn <= 0L && count <= 0L;
            SccGui.clipped(
                fontRendererObj,
                label,
                x + 10,
                rowY,
                w - 54 - fontRendererObj.getStringWidth(value),
                !shed && !dim ? SccGui.TEXT : SccGui.MUTED);
            fontRendererObj.drawString(
                value,
                x + w - 30 - fontRendererObj.getStringWidth(value),
                rowY,
                shed ? SccGui.BAD : SccGui.MUTED);
            if (inOrder) {
                int ax = x + w - 27;
                drawPowerArrow(ax, rowY, true, in(mouseX, mouseY, ax - 1, rowY - 1, 9, 11));
                drawPowerArrow(ax + 9, rowY, false, in(mouseX, mouseY, ax + 8, rowY - 1, 9, 11));
                powerArrows.add(new PowerArrow(ax - 1, rowY - 1, group, -1));
                powerArrows.add(new PowerArrow(ax + 8, rowY - 1, group, 1));
                if (in(mouseX, mouseY, ax - 1, rowY - 1, 18, 11)) {
                    hoverTooltip = java.util.Collections.singletonList(
                        "\u00a77" + ControllerText.tr(
                            in(mouseX, mouseY, ax - 1, rowY - 1, 9, 11) ? "scc.gui.power.arrow.up.tip"
                                : "scc.gui.power.arrow.down.tip",
                            in(mouseX, mouseY, ax - 1, rowY - 1, 9, 11)
                                ? "Earlier in the shortage order - switched off sooner."
                                : "Later in the shortage order - switched off later."));
                }
            } else {
                SccGui.rect(x + w - 20, rowY + 2, x + w - 15, rowY + 7, SccGui.GOOD);
            }
            if (in(mouseX, mouseY, x, rowY - 1, w - 30, rowH)) {
                List<String> tip = new ArrayList<String>();
                tip.add("\u00a7f" + ControllerText.groupName(group));
                tip.add(
                    "\u00a77" + ControllerText.tr(
                        "scc.gui.power.row.base",
                        "Base: %s (%s blocks)",
                        formatPowerRate(base),
                        Long.valueOf(count)));
                if (drawn > 0L) {
                    tip.add(
                        "\u00a77"
                            + ControllerText.tr("scc.gui.power.row.draw", "Extra draw: %s", formatPowerRate(drawn)));
                }
                if (!inOrder) {
                    tip.add(
                        "\u00a78" + ControllerText.tr("scc.gui.power.row.core", "Core network: never switched off"));
                } else if (shed) {
                    tip.add("\u00a7c" + ControllerText.tr("scc.gui.power.row.shed", "Switched off: power shortage"));
                } else {
                    tip.add(
                        "\u00a78" + ControllerText
                            .tr("scc.gui.power.row.sheddable", "Switched off in this order on a shortage"));
                }
                hoverTooltip = tip;
            }
        }
        drawScrollbar(x + w - 1, y, visible * rowH, groups.size(), visible, scroll);
        return y + visible * rowH;
    }

    private static void drawPowerArrow(int x, int y, boolean up, boolean hover) {
        int color = hover ? SccGui.ACCENT : SccGui.GLYPH;
        for (int i = 0; i < 4; i++) {
            int py = up ? y + 2 + i : y + 5 - i;
            SccGui.rect(x + 3 - i, py, x + 4 + i, py + 1, color);
        }
    }

    private static List<String> powerSortedGroups(PowerLedger.View view) {
        List<String> result = new ArrayList<String>();
        List<String> rest = new ArrayList<String>();
        for (String group : view.order()) {
            long[] row = view.groups()
                .get(group);
            boolean active = (row != null && (row[0] > 0L || row[1] > 0L || row[2] > 0L)) || view.shed()
                .contains(group);
            (active ? result : rest).add(group);
        }
        result.addAll(rest);
        for (String group : view.groups()
            .keySet()) {
            if (!view.order()
                .contains(group)) {
                result.add(group);
            }
        }
        return result;
    }

    private static List<String> powerDisplayGroups(PowerLedger.View view) {
        List<String> result = new ArrayList<String>(view.order());
        List<String> extras = new ArrayList<String>();
        for (Map.Entry<String, long[]> entry : view.groups()
            .entrySet()) {
            String group = entry.getKey();
            if (view.order()
                .contains(group)) {
                continue;
            }
            long[] row = entry.getValue();
            if ((row != null && (row[0] > 0L || row[1] > 0L)) || view.shed()
                .contains(group)) {
                extras.add(group);
            }
        }
        result.addAll(extras);
        return result;
    }

    private static String powerSourceName(String id) {
        if (id == null) {
            return "?";
        }
        if (id.startsWith("transfer#")) {
            return id.substring("transfer#".length());
        }
        if (id.startsWith("transfer@")) {
            String raw = id.substring("transfer@".length());
            int colon = raw.indexOf(':');
            String name = colon >= 0 ? raw.substring(colon + 1) : raw;
            return ControllerText.prettify(name);
        }
        String key = "scc.power.source." + id;
        String fallback;
        if ("controller".equals(id)) {
            fallback = "Calculator Controller";
        } else if ("transfer".equals(id)) {
            fallback = "Transfer";
        } else if ("other".equals(id)) {
            fallback = "Other";
        } else if ("stellar_cradle".equals(id)) {
            fallback = "Stellar Cradle";
        } else if ("photons".equals(id)) {
            fallback = "Photons";
        } else {
            fallback = ControllerText.prettify(id);
        }
        return ControllerText.tr(key, fallback);
    }

    private static String formatPowerRate(long hundredthsPerTick) {
        if (hundredthsPerTick == 0L) {
            return "0 FE/t";
        }
        long abs = Math.abs(hundredthsPerTick / 100L);
        String[] units = new String[] { "K", "M", "G", "T", "P", "E" };
        if (abs < 1000L) {
            return formatRate(hundredthsPerTick);
        }
        double value = Math.abs((double) hundredthsPerTick) / 100.0D;
        int unit = -1;
        while (value >= 999.995D && unit < units.length - 1) {
            value /= 1000.0D;
            unit++;
        }
        return (hundredthsPerTick < 0L ? "-" : "") + String.format(Locale.ROOT, "%.2f", value)
            + " "
            + units[unit]
            + "FE/t";
    }

    private static String formatPowerExact(long hundredthsPerTick) {
        long absFrac = Math.abs(hundredthsPerTick % 100L);
        String whole = (hundredthsPerTick < 0L && hundredthsPerTick > -100L ? "-" : "")
            + String.format(Locale.ROOT, "%,d", Long.valueOf(hundredthsPerTick / 100L));
        if (absFrac == 0L) {
            return whole + " FE/t";
        }
        return whole + "." + (absFrac < 10L ? "0" + absFrac : String.valueOf(absFrac)) + " FE/t";
    }

    private int drawEnergyRow(int x, int y, int w, String label, long stored, long capacity, int colour) {
        SccGui.fitted(fontRendererObj, label, x, y, w, SccGui.TEXT);
        y += 10;
        SccGui.inset(x, y, w, 7);
        if (capacity > 0L && stored > 0L) {
            int fill = (int) Math.min(w - 2L, (w - 2L) * stored / Math.max(1L, capacity));
            if (fill > 0) {
                SccGui.rect(x + 1, y + 1, x + 1 + fill, y + 6, colour);
            }
        }
        return y + 12;
    }

    private static int groupColour(String group) {
        return PowerGroups.groupColour(group);
    }

    // ---------------------------------------------------------------------------------------
    // Footer and upgrade dialog
    // ---------------------------------------------------------------------------------------

    private void drawFooter(TileEntityCalculatorController te, int mouseX, int mouseY) {
        int footY = top + H - 30;
        SccGui.rect(left + 8, footY, left + W - 8, footY + 1, SccGui.BORDER);
        String status = te == null ? "" : te.runStatus();
        if ("RUNNING".equals(status)) {
            ControllerTier target = ControllerTier.byId(te.runTarget());
            String text;
            int colour;
            if (te.runWaitStone() != null && !te.runWaitStone()
                .isEmpty()) {
                text = ControllerText
                    .tr("scc.gui.controller.upgrade.wait.ordered", "Crafting %s ...", te.runWaitStone());
                colour = SccGui.WARN;
            } else {
                text = ControllerText.tr(
                    "scc.gui.controller.upgrade.running",
                    "To %s: %s of %s",
                    target == null ? "?" : ControllerText.shortTier(target),
                    Integer.valueOf(te.runDone()),
                    Integer.valueOf(Math.max(1, te.runTotalSteps())));
                colour = SccGui.GOOD;
            }
            if (te.runSkipped() > 0) {
                text = text + " "
                    + ControllerText
                        .tr("scc.gui.controller.upgrade.skipped", "(%s skipped)", Integer.valueOf(te.runSkipped()));
            }
            SccGui.fitted(fontRendererObj, text, left + 8, footY + 3, W - 76, colour);
            int barW = W - 76;
            SccGui.inset(left + 8, footY + 13, barW, 9);
            int progress = (int) Math
                .min(barW - 2L, (long) (barW - 2) * te.runDone() / Math.max(1, te.runTotalSteps()));
            if (progress > 0) {
                SccGui.rect(left + 9, footY + 14, left + 9 + progress, footY + 21, SccGui.ACCENT);
            }
            int stopX = left + W - 60;
            boolean hover = in(mouseX, mouseY, stopX, footY, 52, 14);
            drawButton(
                stopX,
                footY,
                52,
                14,
                ControllerText.tr("scc.gui.controller.upgrade.stop", "Stop"),
                false,
                true,
                hover);
            return;
        }
        long now = world == null ? 0L : world.getTotalWorldTime();
        boolean recent = te != null && te.runFinishedAt() > 0L
            && now - te.runFinishedAt() >= 0L
            && now - te.runFinishedAt() < 12000L
            && status != null
            && !status.isEmpty();
        // The result of the last upgrade stands above the buttons, never in their place.
        String result = null;
        int resultColour = SccGui.TEXT;
        if (recent) {
            ControllerTier target = ControllerTier.byId(te.runTarget());
            boolean done = "done".equals(te.runResultKind());
            result = done
                ? ControllerText.tr(
                    "scc.gui.controller.upgrade.last.done",
                    "Done: %s of %s blocks now %s",
                    Integer.valueOf(te.runReached()),
                    Integer.valueOf(te.runBlocks()),
                    target == null ? "?" : ControllerText.tier(target))
                : ControllerText.tr(
                    "scc.gui.controller.upgrade.last.halt",
                    "Stopped: %s of %s blocks now %s",
                    Integer.valueOf(te.runReached()),
                    Integer.valueOf(te.runBlocks()),
                    target == null ? "?" : ControllerText.tier(target));
            resultColour = done ? SccGui.GOOD : SccGui.WARN;
        }
        List<String> survey = surveyRows(te);
        if (survey.isEmpty()) {
            SccGui.fitted(
                fontRendererObj,
                ControllerText.tr("scc.gui.controller.upgrade.none", "Nothing in this network can be upgraded."),
                left + 8,
                footY + (result == null ? 3 : 15),
                W - 16,
                SccGui.MUTED);
            if (result != null) {
                SccGui.fitted(fontRendererObj, result, left + 8, footY + 3, W - 16, resultColour);
            }
            return;
        }
        SccGui.fitted(
            fontRendererObj,
            result == null ? ControllerText.tr("scc.gui.controller.upgrade", "Upgrade the whole network to:") : result,
            left + 8,
            footY + 3,
            W - 16,
            resultColour);
        int tabW = (W - 16 - 4) / 5;
        for (int i = 0; i < TARGETS.length; i++) {
            ControllerTier tier = TARGETS[i];
            int bx = left + 8 + i * (tabW + 1);
            int by = footY + 13;
            int[] counts = surveyCounts(survey, tier);
            boolean enabled = counts != null && counts[0] > 0;
            boolean hover = in(mouseX, mouseY, bx, by, tabW, 14);
            drawButton(bx, by, tabW, 14, ControllerText.shortTier(tier), false, enabled, hover);
            if (hover && enabled) {
                List<String> tip = new ArrayList<String>();
                tip.add(
                    ControllerText.tr(
                        "scc.gui.controller.upgrade.hint",
                        "%s blocks, %s upgrade stones to reach %s. Click to see what it needs and how many blocks the stones cover - nothing starts before you confirm.",
                        Integer.valueOf(counts[0]),
                        Integer.valueOf(counts[1]),
                        ControllerText.tier(tier)));
                drawHoveringText(tip, mouseX, mouseY, fontRendererObj);
            }
        }
    }

    private static String detailText(TileEntityCalculatorController te) {
        if (te.previewBlocks() <= 0) {
            return ControllerText.tr(
                "scc.gui.upgrade.confirm.nostones",
                "Not a single block can be upgraded completely with the stones in storage and what the network can craft.");
        }
        if (te.previewBlocks() < te.previewOf()) {
            return ControllerText.tr(
                "scc.gui.upgrade.confirm.limited",
                "There are stones for %s of %s blocks. Exactly those are upgraded, then the controller stops - the rest keeps its tier.",
                Integer.valueOf(te.previewBlocks()),
                Integer.valueOf(te.previewOf()));
        }
        return ControllerText
            .tr("scc.gui.upgrade.confirm.ready", "Everything is available - missing stones are crafted automatically.");
    }

    private void drawConfirm(TileEntityCalculatorController te, int mouseX, int mouseY) {
        ControllerTier target = ControllerTier.byId(te.previewTier());
        if (target == null) {
            return;
        }
        int[] layout = dialogLayout(te);
        int dx = layout[0];
        int dy = layout[1];
        int dw = layout[2];
        int dh = layout[3];
        SccGui.rect(0, 0, width, height, 0x88000000);
        SccGui.panel(dx, dy, dw, dh, SccGui.BG);
        SccGui.header(dx + 1, dy + 1, dw - 2, 14);
        SccGui.clipped(
            fontRendererObj,
            ControllerText.tr("scc.gui.upgrade.confirm.title", "Upgrade network to %s?", ControllerText.tier(target)),
            dx + 6,
            dy + 4,
            dw - 12,
            SccGui.ACCENT);
        String summary = ControllerText.tr(
            "scc.gui.upgrade.confirm.max",
            "Can upgrade %s of %s blocks",
            Integer.valueOf(te.previewMax()),
            Integer.valueOf(te.previewOf()));
        int summaryColour = te.previewMax() <= 0 ? SccGui.BAD
            : (te.previewMax() >= te.previewOf() ? SccGui.GOOD : SccGui.WARN);
        SccGui.fitted(fontRendererObj, summary, dx + 8, dy + 18, dw - 16, summaryColour);
        String detail = detailText(te);
        int detailColour = te.previewBlocks() <= 0 ? SccGui.BAD
            : (te.previewBlocks() < te.previewOf() ? SccGui.WARN : SccGui.GOOD);
        TextFit.Wrapped detailWrap = ControllerConfirmLayout.wrapDetail(ClientFont.width(fontRendererObj), detail, dw);
        int detailY = dy + ControllerConfirmLayout.DETAIL_Y;
        for (String line : detailWrap.lines) {
            fontRendererObj.drawString(line, dx + ControllerConfirmLayout.DETAIL_X, detailY, detailColour);
            detailY += ControllerConfirmLayout.DETAIL_LINE;
        }
        if (detailWrap.cut && mouseX >= dx + 8
            && mouseX < dx + dw - 8
            && mouseY >= dy + 31
            && mouseY < dy + 31 + detailWrap.lines.size() * ControllerConfirmLayout.DETAIL_LINE) {
            drawHoveringText(fontRendererObj.listFormattedStringToWidth(detail, 190), mouseX, mouseY, fontRendererObj);
        }

        List<String[]> rows = previewRows(te);
        int rowY = dy + ControllerConfirmLayout.ROW_TOP
            + Math.max(0, detailWrap.lines.size() - 1) * ControllerConfirmLayout.DETAIL_LINE;
        if (rows.isEmpty()) {
            fontRendererObj.drawString(
                ControllerText.tr("scc.gui.controller.upgrade.nothing", "Nothing to do at this tier."),
                dx + 8,
                rowY + 4,
                SccGui.MUTED);
        }
        for (String[] row : rows) {
            String itemId = row.length > 0 ? row[0] : "";
            int damage = row.length > 1 ? (int) parseLong(row[1]) : 0;
            long need = row.length > 2 ? parseLong(row[2]) : 0L;
            long stored = row.length > 3 ? parseLong(row[3]) : 0L;
            long craft = row.length > 4 ? parseLong(row[4]) : 0L;
            long missing = row.length > 5 ? parseLong(row[5]) : 0L;
            ItemStack stack = stackOf(itemId, damage);
            SccGui.slot(dx + 8, rowY + 3);
            drawItem(stack, dx + 9, rowY + 4);
            String name = stack != null ? stack.getDisplayName()
                : ControllerText.tr("scc.gui.upgrade.confirm.nostone", "Missing upgrade stone");
            SccGui.clipped(fontRendererObj, name, dx + 30, rowY + 3, dw - 38, SccGui.TEXT);
            String counts = stoneCounts(need, stored, craft, missing);
            SccGui.clipped(
                fontRendererObj,
                counts,
                dx + 30,
                rowY + 13,
                dw - 38,
                missing > 0 ? SccGui.WARN : SccGui.MUTED);
            rowY += 24;
        }

        // Buttons
        int by = dy + dh - 22;
        boolean startHover = in(mouseX, mouseY, dx + 8, by, 84, 16);
        drawButton(
            dx + 8,
            by,
            84,
            16,
            te.previewBlocks() > 0 && te.previewBlocks() < te.previewOf()
                ? ControllerText.tr("scc.gui.upgrade.confirm.startn", "Upgrade %s", Integer.valueOf(te.previewBlocks()))
                : ControllerText.tr("scc.gui.upgrade.confirm.start", "Start"),
            false,
            te.previewBlocks() > 0,
            startHover);
        drawButton(
            dx + 96,
            by,
            60,
            16,
            ControllerText.tr("scc.gui.upgrade.confirm.cancel", "Cancel"),
            false,
            true,
            in(mouseX, mouseY, dx + 96, by, 60, 16));
        drawButton(
            dx + 160,
            by,
            62,
            16,
            ControllerText.tr("scc.gui.upgrade.priority.button", "Priority"),
            priorityOpen,
            true,
            in(mouseX, mouseY, dx + 160, by, 62, 16));
    }

    private static String stoneCounts(long need, long stored, long craft, long missing) {
        if (missing > 0L) {
            return craft > 0L
                ? ControllerText.tr(
                    "scc.gui.upgrade.confirm.partcraft",
                    "%s stored, %s craftable, %s missing",
                    Long.valueOf(stored),
                    Long.valueOf(craft),
                    Long.valueOf(missing))
                : ControllerText.tr(
                    "scc.gui.upgrade.confirm.missing",
                    "%s in storage, %s missing",
                    Long.valueOf(stored),
                    Long.valueOf(missing));
        }
        return craft > 0L
            ? ControllerText.tr(
                "scc.gui.upgrade.confirm.craft",
                "%s in storage, %s will be crafted",
                Long.valueOf(stored),
                Long.valueOf(craft))
            : ControllerText.tr("scc.gui.upgrade.confirm.stored", "All %s in storage", Long.valueOf(need));
    }

    /** A place of the priority window that answers a click: a group, and -1 up, 1 down or 0 in and out. */
    private static final class PriorityHit {

        final int x;
        final int y;
        final int w;
        final int h;
        final UpgradeGroup group;
        final int action;

        PriorityHit(int x, int y, int w, int h, UpgradeGroup group, int action) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.group = group;
            this.action = action;
        }
    }

    private final List<PriorityHit> priorityHits = new ArrayList<PriorityHit>();
    private int priorityScroll;

    private String priorityIntro(TileEntityCalculatorController te) {
        return ControllerText.tr(
            "scc.gui.upgrade.priority.intro",
            "Stones for %s of %s blocks. Put the groups in order, untick what should wait.",
            Integer.valueOf(te.previewMax()),
            Integer.valueOf(te.previewOf()));
    }

    private int drawWrapped(String text, int px, int py, int maxWidth, int maxLines, int colour) {
        List<String> lines = TextFit.wrap(text, maxWidth, maxLines, ClientFont.width(fontRendererObj)).lines;
        for (int i = 0; i < lines.size(); i++) {
            fontRendererObj.drawString(lines.get(i), px, py + i * 10, colour);
        }
        return lines.size();
    }

    private static void line(int px, int py, int length) {
        SccGui.rect(px, py, px + length, py + 1, SccGui.BORDER);
    }

    private static void triangle(int px, int py, boolean up, int colour) {
        for (int i = 0; i < 4; i++) {
            int row = up ? py + 1 + i : py + 4 - i;
            SccGui.rect(px + 3 - i, row, px + 4 + i, row + 1, colour);
        }
    }

    private void drawPriority(TileEntityCalculatorController te, int mouseX, int mouseY) {
        int[] layout = priorityLayout(te, dialogLayout(te));
        int px = layout[0];
        int py = layout[1];
        int pw = layout[2];
        int ph = layout[3];
        int listTop = layout[4];
        int visible = layout[5];
        priorityHits.clear();
        SccGui.panel(px, py, pw, ph, SccGui.BG);
        SccGui.header(px + 1, py + 1, pw - 2, 14);
        SccGui.clipped(
            fontRendererObj,
            ControllerText.tr("scc.gui.upgrade.priority.title", "What gets upgraded first?"),
            px + 6,
            py + 4,
            pw - 12,
            SccGui.ACCENT);
        drawWrapped(priorityIntro(te), px + 8, py + 19, pw - 16, 4, SccGui.MUTED);
        line(px + 8, py + listTop - 4, pw - 16);
        List<String[]> groups = previewGroups(te);
        priorityScroll = Math.max(0, Math.min(priorityScroll, groups.size() - visible));
        long chosenBlocks = 0L;
        StringBuilder will = new StringBuilder();
        for (int i = 0; i < groups.size(); i++) {
            String[] row = groups.get(i);
            long chosen = parseLong(row[3]) != 0L ? 0L : parseLong(row[2]);
            chosenBlocks += chosen;
            if (chosen > 0L) {
                will.append(will.length() > 0 ? ", " : "")
                    .append(chosen)
                    .append("\u00d7 ")
                    .append(ControllerText.upgradeGroupName(row[0]));
            }
            int at = i - priorityScroll;
            if (at >= 0 && at < visible) {
                drawPriorityRow(row, i + 1, px, py + listTop + at * 24, pw, mouseX, mouseY);
            }
        }
        if (groups.size() > visible) {
            SccGui
                .verticalScrollbar(px + pw - 5, py + listTop, visible * 24, groups.size(), 1, visible, priorityScroll);
        }
        int under = py + listTop + visible * 24 + 2;
        line(px + 8, under, pw - 16);
        drawWrapped(
            will.length() == 0
                ? ControllerText
                    .tr("scc.gui.upgrade.priority.will.none", "Nothing will be upgraded with this selection.")
                : ControllerText.tr("scc.gui.upgrade.priority.will", "Will upgrade: %s", will.toString()),
            px + 8,
            under + 4,
            pw - 16,
            3,
            SccGui.TEXT);
        SccGui.clipped(
            fontRendererObj,
            ControllerText.tr(
                "scc.gui.upgrade.priority.total",
                "%s of %s blocks",
                Long.valueOf(chosenBlocks),
                Integer.valueOf(te.previewOf())),
            px + 8,
            under + 35,
            pw - 16,
            chosenBlocks >= te.previewOf() ? SccGui.GOOD : chosenBlocks > 0L ? SccGui.WARN : SccGui.BAD);
        int footY = py + ph - 22;
        boolean overReset = in(mouseX, mouseY, px + 8, footY, 70, 16);
        drawButton(
            px + 8,
            footY,
            70,
            16,
            ControllerText.tr("scc.gui.upgrade.priority.reset", "Reset"),
            false,
            true,
            overReset);
        if (overReset) {
            drawHoveringText(
                Collections.singletonList(
                    ControllerText
                        .tr("scc.gui.upgrade.priority.reset.tip", "Back to the default order, every group ticked.")),
                mouseX,
                mouseY,
                fontRendererObj);
        }
        drawButton(
            px + pw - 68,
            footY,
            60,
            16,
            ControllerText.tr("scc.gui.upgrade.priority.done", "Done"),
            false,
            true,
            in(mouseX, mouseY, px + pw - 68, footY, 60, 16));
    }

    private void drawPriorityRow(String[] row, int number, int px, int rowY, int pw, int mouseX, int mouseY) {
        UpgradeGroup group = UpgradeGroup.byId(row[0]);
        long total = parseLong(row[1]);
        long chosen = parseLong(row[2]);
        boolean off = parseLong(row[3]) != 0L;
        int rowW = pw - 36;
        boolean hover = in(mouseX, mouseY, px + 4, rowY, rowW, 24);
        if (hover) {
            SccGui.rect(px + 4, rowY, px + pw - 32, rowY + 24, SccGui.ROW_HOVER);
        }
        SccGui.inset(px + 7, rowY + 7, 10, 10);
        if (!off) {
            SccGui.glyph("check", px + 8, rowY + 8, 8, 8, SccGui.GOOD);
        }
        SccGui.slot(px + 21, rowY + 3);
        drawItem(row.length > 4 ? stackOf(row[4], 0) : null, px + 22, rowY + 4);
        String name = ControllerText.upgradeGroupName(row[0]);
        SccGui.clipped(
            fontRendererObj,
            number + ". " + name,
            px + 43,
            rowY + 3,
            pw - 75,
            off ? SccGui.MUTED : SccGui.TEXT);
        SccGui.clipped(
            fontRendererObj,
            off ? ControllerText.tr("scc.gui.upgrade.priority.row.off", "Left out: %s blocks", Long.valueOf(total))
                : ControllerText.tr(
                    "scc.gui.upgrade.priority.row.will",
                    "%s of %s will be upgraded",
                    Long.valueOf(chosen),
                    Long.valueOf(total)),
            px + 43,
            rowY + 13,
            pw - 75,
            off ? SccGui.MUTED : chosen >= total ? SccGui.GOOD : chosen > 0L ? SccGui.WARN : SccGui.BAD);
        int arrowX = px + pw - 28;
        triangle(arrowX, rowY + 8, true, in(mouseX, mouseY, arrowX - 1, rowY, 10, 24) ? SccGui.ACCENT : SccGui.GLYPH);
        triangle(
            arrowX + 10,
            rowY + 8,
            false,
            in(mouseX, mouseY, arrowX + 9, rowY, 10, 24) ? SccGui.ACCENT : SccGui.GLYPH);
        if (group != null) {
            priorityHits.add(new PriorityHit(arrowX - 1, rowY, 10, 24, group, -1));
            priorityHits.add(new PriorityHit(arrowX + 9, rowY, 10, 24, group, 1));
            priorityHits.add(new PriorityHit(px + 4, rowY, rowW, 24, group, 0));
        }
        if (hover) {
            List<String> lines = new ArrayList<String>();
            lines.add(name);
            String tiers = tierCounts(row.length > 5 ? row[5] : "");
            if (!tiers.isEmpty()) {
                lines.add(EnumChatFormatting.GRAY + tiers);
            }
            lines.add(
                EnumChatFormatting.DARK_GRAY + ControllerText.tr(
                    off ? "scc.gui.upgrade.priority.row.tip.off" : "scc.gui.upgrade.priority.row.tip",
                    off ? "Click to include this group again."
                        : "Click to leave this group out. Inside a group, blocks with the fewest steps come first, then those nearest the controller."));
            drawHoveringText(lines, mouseX, mouseY, fontRendererObj);
        } else if (in(mouseX, mouseY, arrowX - 1, rowY, 20, 24)) {
            drawHoveringText(
                Collections.singletonList(
                    ControllerText.tr(
                        "scc.gui.upgrade.priority.move.tip",
                        "Move up or down - groups higher up get the stones first.")),
                mouseX,
                mouseY,
                fontRendererObj);
        }
    }

    /** "basic=2;red_dwarf=1;" as the player reads it. */
    private static String tierCounts(String text) {
        StringBuilder out = new StringBuilder();
        for (String part : text.split(";")) {
            int at = part.indexOf('=');
            ControllerTier tier = at > 0 ? ControllerTier.byId(part.substring(0, at)) : null;
            if (tier != null) {
                out.append(out.length() > 0 ? ", " : "")
                    .append(part.substring(at + 1))
                    .append("\u00d7 ")
                    .append(ControllerText.tier(tier));
            }
        }
        return out.toString();
    }

    private void drawItem(ItemStack stack, int px, int py) {
        if (stack == null) {
            return;
        }
        ItemLight.gui();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, px, py);
        // an item leaves its light and depth on, which turned everything drawn later grey
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ---------------------------------------------------------------------------------------
    // Mouse and keyboard
    // ---------------------------------------------------------------------------------------

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        TileEntityCalculatorController te = controller();
        if (te == null) {
            return;
        }
        if (itemPicker.isOpen()) {
            ItemStack picked = itemPicker.click(mouseX, mouseY, mouseButton == 1);
            if (picked != null && pendingPick != null) {
                StackPick callback = pendingPick;
                pendingPick = null;
                callback.picked(picked);
            }
            return;
        }
        if (fullMapOpen) {
            int pw = Math.min(Math.max(220, width - 12), 360);
            int ph = Math.min(Math.max(150, height - 12), 240);
            int px = (width - pw) / 2;
            int py = (height - ph) / 2;
            if (in(mouseX, mouseY, px + pw - 17, py + 3, 12, 12)) {
                fullMapOpen = false;
                return;
            }
            int by = py + ph - 17;
            if (in(
                mouseX,
                mouseY,
                px + ControllerTabsLayout.FULL_MAP_FIT_DX,
                by,
                ControllerTabsLayout.FULL_MAP_FIT_W,
                ControllerTabsLayout.FULL_MAP_BUTTON_H)) {
                fullMapView.fit();
                return;
            }
            if (in(
                mouseX,
                mouseY,
                px + ControllerTabsLayout.FULL_MAP_TOP_DX,
                by,
                ControllerTabsLayout.FULL_MAP_TOP_W,
                ControllerTabsLayout.FULL_MAP_BUTTON_H)) {
                fullMapView.toggleTopView();
                return;
            }
            fullMapView.mousePressed(mouseX, mouseY, mouseButton);
            return;
        }
        boolean previewOpen = te.previewTier() != null && !te.previewTier()
            .isEmpty() && !dismissedPreview;
        if (previewOpen) {
            ControllerTier target = ControllerTier.byId(te.previewTier());
            if (priorityOpen) {
                int[] dlg = dialogLayout(te);
                int[] layout = priorityLayout(te, dlg);
                int px = layout[0];
                int py = layout[1];
                int pw = layout[2];
                int ph = layout[3];
                for (PriorityHit hit : priorityHits) {
                    if (in(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                        if (hit.action == 0) {
                            toggleGroup(hit.group);
                            sendPriorityPreview(te, target);
                        } else {
                            sendPreviewMove(te, hit.group, hit.action);
                        }
                        return;
                    }
                }
                int footY = py + ph - 22;
                if (in(mouseX, mouseY, px + 8, footY, 70, 16)) {
                    resetPriority(te, target);
                    return;
                }
                if (in(mouseX, mouseY, px + pw - 68, footY, 60, 16)) {
                    priorityOpen = false;
                    return;
                }
                return;
            }
            int[] layout = dialogLayout(te);
            int dx = layout[0];
            int dy = layout[1];
            int dw = layout[2];
            int dh = layout[3];
            int by = dy + dh - 22;
            if (in(mouseX, mouseY, dx + 8, by, 84, 16) && te.previewBlocks() > 0 && target != null) {
                dismissedPreview = true;
                priorityOpen = false;
                String priority = te.previewPriority() == null ? "" : te.previewPriority();
                send("!" + target.id() + ";" + priority);
                return;
            }
            if (in(mouseX, mouseY, dx + 96, by, 60, 16)) {
                dismissedPreview = true;
                priorityOpen = false;
                send("cancel");
                return;
            }
            if (in(mouseX, mouseY, dx + 160, by, 62, 16)) {
                priorityOpen = !priorityOpen;
                if (priorityOpen) {
                    loadLocalPriority(te);
                }
                return;
            }
            return;
        }
        ControllerSyncData data = snapshot();
        if (railClicked(mouseX, mouseY, mouseButton, data)) {
            return;
        }
        // tabs
        int tabX = left + 8;
        int tabY = top + 76;
        int tabW = (W - 16 - 4) / 5;
        for (int i = 0; i < 5; i++) {
            if (in(mouseX, mouseY, tabX + i * (tabW + 1), tabY, tabW, 13)) {
                if (i != TAB_RULES) {
                    rulesPanel.closeEditor();
                }
                if (i != TAB_RECIPES) {
                    recipesPanel.closeTransient();
                }
                tab = i;
                scroll = 0;
                return;
            }
        }
        int contentY = top + 92;
        boolean showFoot = tab == TAB_BLOCKS || tab == TAB_MAP;
        int contentH = showFoot ? H - 92 - 30 - 4 : H - 92 - 4;
        if (tab == TAB_MAP) {
            int mx = left + 8;
            if (in(mouseX, mouseY, mx, contentY, W - 16, contentH)) {
                mapView.mousePressed(mouseX, mouseY, mouseButton);
                return;
            }
        }
        if ((tab == TAB_RULES || tab == TAB_RECIPES) && in(mouseX, mouseY, left + 8, contentY, W - 16, contentH)
            && locked()) {
            return;
        }
        if (tab == TAB_RULES) {
            if (rulesPanel.mouseClicked(mouseX, mouseY, mouseButton, left + 8, contentY, W - 16, contentH, data)) {
                return;
            }
        }
        if (tab == TAB_RECIPES) {
            if (recipesPanel.mouseClicked(mouseX, mouseY, mouseButton, left + 8, contentY, W - 16, contentH, data)) {
                return;
            }
        }
        if (tab == TAB_POWER) {
            for (int i = 0; i < powerArrows.size(); i++) {
                PowerArrow arrow = powerArrows.get(i);
                if (in(mouseX, mouseY, arrow.x, arrow.y, 9, 11)) {
                    send("power:" + (arrow.delta < 0 ? "up:" : "down:") + arrow.group);
                    return;
                }
            }
        }
        if (showFoot) {
            int footY = top + H - 30;
            String status = te.runStatus();
            if ("RUNNING".equals(status)) {
                if (in(mouseX, mouseY, left + W - 60, footY, 52, 14)) {
                    send("stop");
                }
                return;
            }
            for (int i = 0; i < TARGETS.length; i++) {
                ControllerTier tier = TARGETS[i];
                int bx = left + 8 + i * (tabW + 1);
                int by = footY + 13;
                if (in(mouseX, mouseY, bx, by, tabW, 14)) {
                    int[] counts = surveyCounts(surveyRows(te), tier);
                    if (counts != null && counts[0] > 0) {
                        dismissedPreview = false;
                        priorityOpen = false;
                        send("?" + tier.id());
                    }
                    return;
                }
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (itemPicker.isOpen()) {
            if (keyCode == 1) {
                itemPicker.close();
                pendingPick = null;
                return;
            }
            if (keyCode == 14) {
                itemPicker.backspace();
                return;
            }
            if (keyCode == 28) {
                return;
            }
            itemPicker.typeChar(typedChar);
            return;
        }
        if (fullMapOpen) {
            if (keyCode == 1) {
                fullMapOpen = false;
            }
            return;
        }
        if (keyCode == 1) {
            TileEntityCalculatorController te = controller();
            if (te != null && priorityOpen) {
                priorityOpen = false;
                return;
            }
            if (far == null && te != null
                && te.previewTier() != null
                && !te.previewTier()
                    .isEmpty()
                && !dismissedPreview) {
                dismissedPreview = true;
                send("cancel");
                return;
            }
            if (tab == TAB_RULES && rulesPanel.keyTyped(typedChar, keyCode)) {
                return;
            }
            if (tab == TAB_RECIPES && recipesPanel.escape()) {
                return;
            }
        }
        if (tab == TAB_RULES && (rulesPanel.isEditing() || keyCode == 1)) {
            if (rulesPanel.keyTyped(typedChar, keyCode)) {
                return;
            }
        }
        if (tab == TAB_RECIPES && keyCode == 1 && recipesPanel.escape()) {
            return;
        }
        if (far != null && keyCode == 1) {
            // Back to the terminal it came from.
            mc.displayGuiScreen(null);
            ModNetwork.sendWirelessOpen(farCrafting);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (fullMapOpen) {
            fullMapView.mouseDragged(mouseX, mouseY);
        } else if (tab == TAB_MAP) {
            mapView.mouseDragged(mouseX, mouseY);
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        super.mouseMovedOrUp(mouseX, mouseY, which);
        mapView.mouseReleased();
        fullMapView.mouseReleased();
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        if (itemPicker.isOpen()) {
            itemPicker.scrollRows(wheel > 0 ? -1 : 1);
            return;
        }
        if (fullMapOpen) {
            fullMapView.mouseScrolled(
                fullMapView.left() + fullMapView.width() / 2.0D,
                fullMapView.top() + fullMapView.height() / 2.0D,
                wheel);
            return;
        }
        TileEntityCalculatorController te = controller();
        if (te == null) {
            return;
        }
        if (te.previewTier() != null && !te.previewTier()
            .isEmpty() && !dismissedPreview) {
            if (priorityOpen) {
                priorityScroll -= wheel > 0 ? 1 : -1;
            }
            return;
        }
        int contentY = top + 92;
        boolean showFoot = tab == TAB_BLOCKS || tab == TAB_MAP;
        int contentH = showFoot ? H - 92 - 30 - 4 : H - 92 - 4;
        if (tab == TAB_BLOCKS) {
            int visible = Math.max(1, contentH / 12);
            int max = Math.max(0, breakdownRows(te).size() - visible);
            scroll = Math.max(0, Math.min(max, scroll - (wheel > 0 ? 1 : -1)));
        } else if (tab == TAB_POWER) {
            scroll = Math.max(0, scroll - (wheel > 0 ? 1 : -1));
        } else if (tab == TAB_MAP) {
            mapView
                .mouseScrolled(mapView.left() + mapView.width() / 2.0D, mapView.top() + mapView.height() / 2.0D, wheel);
        } else if (tab == TAB_RULES) {
            rulesPanel.mouseScrolled(wheel);
        } else if (tab == TAB_RECIPES) {
            recipesPanel.mouseScrolled(wheel, 0, 0, left + 8, contentY, W - 16, contentH);
        }
    }

    // ---------------------------------------------------------------------------------------
    // Priority helpers
    // ---------------------------------------------------------------------------------------

    private void loadLocalPriority(TileEntityCalculatorController te) {
        String text = te.previewPriority();
        loadedPriority = text == null ? "" : text;
        UpgradeSelection selection = loadedPriority.isEmpty() ? UpgradeSelection.defaults()
            : UpgradeSelection.parse(loadedPriority);
        localOrder = new ArrayList<UpgradeGroup>(selection.order());
        localOff = EnumSet.noneOf(UpgradeGroup.class);
        localOff.addAll(selection.off());
    }

    private String writeLocalPriority() {
        StringBuilder out = new StringBuilder();
        for (UpgradeGroup group : localOrder) {
            if (out.length() > 0) {
                out.append(',');
            }
            if (localOff.contains(group)) {
                out.append('-');
            }
            out.append(group.id());
        }
        return out.toString();
    }

    private void toggleGroup(UpgradeGroup group) {
        if (localOff.contains(group)) {
            localOff.remove(group);
        } else {
            localOff.add(group);
        }
    }

    private void sendPreviewMove(TileEntityCalculatorController te, UpgradeGroup group, int delta) {
        // It changes places with the next group on the screen; groups without blocks are not shown.
        List<String[]> shown = previewGroups(te);
        for (int i = 0; i < shown.size(); i++) {
            int other = i + delta;
            if (UpgradeGroup.byId(shown.get(i)[0]) == group && other >= 0 && other < shown.size()) {
                int from = localOrder.indexOf(group);
                int to = localOrder.indexOf(UpgradeGroup.byId(shown.get(other)[0]));
                if (from >= 0 && to >= 0) {
                    Collections.swap(localOrder, from, to);
                    sendPriorityPreview(te, ControllerTier.byId(te.previewTier()));
                }
                return;
            }
        }
    }

    private void sendPriorityPreview(TileEntityCalculatorController te, ControllerTier target) {
        if (target == null) {
            return;
        }
        send("?" + target.id() + ";" + writeLocalPriority());
    }

    private void resetPriority(TileEntityCalculatorController te, ControllerTier target) {
        localOrder = UpgradeGroup.defaults();
        localOff = EnumSet.noneOf(UpgradeGroup.class);
        sendPriorityPreview(te, target);
    }

    // ---------------------------------------------------------------------------------------
    // Geometry, parsing and drawing helpers
    // ---------------------------------------------------------------------------------------

    private int[] dialogLayout(TileEntityCalculatorController te) {
        int rows = previewRows(te).size();
        int extra = 0;
        if (fontRendererObj != null) {
            TextFit.Wrapped wrapped = ControllerConfirmLayout
                .wrapDetail(ClientFont.width(fontRendererObj), detailText(te), W);
            extra = Math.max(0, wrapped.lines.size() - 1) * ControllerConfirmLayout.DETAIL_LINE;
        }
        int dh = 46 + extra + Math.max(1, rows) * 24 + 28;
        int dx = (width - W) / 2;
        int dy = Math.max(4, (height - dh) / 2);
        return new int[] { dx, dy, W, dh };
    }

    /** Left, top, width and height, where the groups begin and how many of them fit. */
    private int[] priorityLayout(TileEntityCalculatorController te, int[] dialog) {
        int pw = 210;
        int intro = fontRendererObj == null ? 2
            : Math.max(1, TextFit.wrap(priorityIntro(te), pw - 16, 4, ClientFont.width(fontRendererObj)).lines.size());
        int listTop = 24 + intro * 10;
        int groups = Math.max(1, previewGroups(te).size());
        int visible = Math.max(1, Math.min(groups, Math.max(72, height - 16 - listTop - 72) / 24));
        int ph = listTop + visible * 24 + 72;
        int px = dialog[0] + 236 + pw <= width ? dialog[0] + 236 : Math.max(2, (width - pw) / 2);
        return new int[] { px, Math.max(4, (height - ph) / 2), pw, ph, listTop, visible };
    }

    private void drawButton(int bx, int by, int bw, int bh, String label, boolean selected, boolean enabled,
        boolean hover) {
        int topColour = selected ? SccGui.BTN_SEL_TOP : SccGui.BTN_TOP;
        int bottomColour = selected ? SccGui.BTN_SEL_BOT : SccGui.BTN_BOT;
        if (enabled && hover) {
            topColour = selected ? SccGui.BTN_SEL_HOVER_TOP : SccGui.BTN_HOVER_TOP;
            bottomColour = selected ? SccGui.BTN_SEL_HOVER_BOT : SccGui.BTN_HOVER_BOT;
        }
        if (!enabled) {
            topColour = SccGui.INSET_BG;
            bottomColour = SccGui.INSET_BG;
        }
        int border = selected || (enabled && hover) ? SccGui.ACCENT : SccGui.BORDER;
        SccGui.raised(bx, by, bw, bh, topColour, bottomColour, border);
        String text = label == null ? "" : label;
        int colour = !enabled ? SccGui.MUTED : (selected ? SccGui.BTN_SEL_TEXT : SccGui.TEXT);
        int tw = fontRendererObj.getStringWidth(text);
        if (tw > bw - 2) {
            SccGui.fitted(fontRendererObj, text, bx + 1, by + 3, bw - 2, colour);
        } else {
            fontRendererObj.drawString(text, bx + (bw - tw) / 2, by + (bh - 8) / 2 + 1, colour);
        }
    }

    private void drawScrollbar(int x, int y, int height, int total, int visible, int offset) {
        SccGui.rect(x, y, x + 3, y + height, SccGui.INSET_BG);
        if (total <= 0 || visible <= 0) {
            return;
        }
        int thumb = Math.max(8, height * visible / total);
        int travel = Math.max(0, height - thumb);
        int pos = travel * offset / Math.max(1, total - visible);
        SccGui.rect(x, y + pos, x + 3, y + pos + thumb, SccGui.ACCENT);
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static long parseLong(String text) {
        if (text == null) {
            return 0L;
        }
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException exception) {
            return 0L;
        }
    }

    private static List<String[]> breakdownRows(TileEntityCalculatorController te) {
        return breakdownRowsFrom(te == null ? "" : te.breakdown());
    }

    private static List<String[]> breakdownRowsFrom(String text) {
        List<String[]> rows = new ArrayList<String[]>();
        if (text == null || text.isEmpty()) {
            return rows;
        }
        for (String line : text.split("\n")) {
            String[] parts = line.split("\t", -1);
            if (parts.length >= 3) {
                rows.add(parts);
            }
        }
        return rows;
    }

    private static List<String[]> previewRows(TileEntityCalculatorController te) {
        List<String[]> rows = new ArrayList<String[]>();
        String text = te == null ? null : te.previewRows();
        if (text == null || text.isEmpty()) {
            return rows;
        }
        for (String line : text.split("\n")) {
            String[] parts = line.split("\t", -1);
            if (parts.length >= 6) {
                rows.add(parts);
            }
        }
        return rows;
    }

    private static List<String[]> previewGroups(TileEntityCalculatorController te) {
        List<String[]> rows = new ArrayList<String[]>();
        String text = te == null ? null : te.previewGroups();
        if (text == null || text.isEmpty()) {
            return rows;
        }
        for (String line : text.split("\n")) {
            String[] parts = line.split("\t", -1);
            if (parts.length >= 4) {
                rows.add(parts);
            }
        }
        return rows;
    }

    private static List<String> surveyRows(TileEntityCalculatorController te) {
        List<String> rows = new ArrayList<String>();
        String text = te == null ? null : te.survey();
        if (text != null && !text.isEmpty()) {
            for (String line : text.split("\n")) {
                if (!line.isEmpty()) {
                    rows.add(line);
                }
            }
        }
        return rows;
    }

    private static int[] surveyCounts(List<String> survey, ControllerTier tier) {
        if (tier == null) {
            return null;
        }
        for (String line : survey) {
            String[] parts = line.split("\t", -1);
            if (parts.length >= 3 && tier.id()
                .equals(parts[0])) {
                try {
                    return new int[] { Integer.parseInt(parts[1]), Integer.parseInt(parts[2]) };
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static ItemStack stackOf(String itemId, int damage) {
        if (itemId == null || itemId.isEmpty()) {
            return null;
        }
        try {
            Item item = (Item) Item.itemRegistry.getObject(itemId);
            return item == null ? null : new ItemStack(item, 1, damage);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String formatRate(long hundredthsPerTick) {
        if (hundredthsPerTick <= 0L) {
            return "0 FE/t";
        }
        return String.format(Locale.ROOT, "%.2f FE/t", hundredthsPerTick / 100.0D);
    }

    private static String formatRateSecond(long fePerSecond) {
        if (fePerSecond <= 0L) {
            return "0 FE/s";
        }
        return String.format(Locale.ROOT, "%,d FE/s", Long.valueOf(fePerSecond));
    }

    private static String duration(long seconds) {
        if (seconds <= 0L) {
            return "0 s";
        }
        if (seconds < 60L) {
            return seconds + " s";
        }
        if (seconds < 3600L) {
            return (seconds / 60L) + " min";
        }
        if (seconds < 86400L) {
            return (seconds / 3600L) + " h";
        }
        return (seconds / 86400L) + " days";
    }
}
