package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.GearNetwork;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalPanelScreen;

/**
 * All worn Exo pieces, or all carried Stellar tools, in one window. Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/gear/ExoScreen.java.
 */
public final class ExoScreen extends TerminalPanelScreen {

    private static final int HEAD = 22;
    private static final int TABS = 17;
    private static final int LIST = 34;
    private static final int SAMPLE_TICKS = 20;
    /** Stays for the next time the window opens. */
    private static boolean tools;

    private final List<GearPanel> panels = new ArrayList<GearPanel>();
    private final List<Integer> where = new ArrayList<Integer>();
    private final List<Integer> heads = new ArrayList<Integer>();
    private final List<SccButton> moduleButtons = new ArrayList<SccButton>();
    private final Map<Integer, long[]> samples = new HashMap<Integer, long[]>();
    private int scroll;
    private int contentH;

    private ExoScreen() {
        super(null);
    }

    public static void open() {
        Minecraft.getMinecraft()
            .displayGuiScreen(new ExoScreen());
    }

    private static ItemStack stack(int where) {
        return GearScreens.stack(Minecraft.getMinecraft().thePlayer, where);
    }

    private static List<Integer> slotsOf(boolean tools) {
        List<Integer> slots = new ArrayList<Integer>();
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            return slots;
        }
        if (!tools) {
            for (int piece = 0; piece < 4; piece++) {
                if (StellarGear.isGear(stack(GearScreens.ARMOR_BASE + piece))) {
                    slots.add(GearScreens.ARMOR_BASE + piece);
                }
            }
            return slots;
        }
        int held = player.inventory.currentItem;
        if (isTool(stack(GearScreens.INVENTORY_BASE + held))) {
            slots.add(GearScreens.INVENTORY_BASE + held);
        }
        for (int slot = 0; slot < player.inventory.mainInventory.length; slot++) {
            if (slot != held && isTool(stack(GearScreens.INVENTORY_BASE + slot))) {
                slots.add(GearScreens.INVENTORY_BASE + slot);
            }
        }
        return slots;
    }

    private static boolean isTool(ItemStack stack) {
        return StellarGear.isGear(stack) && !(stack.getItem() instanceof StellarExoItem);
    }

    @Override
    protected String windowTitle() {
        return tr("scc.gear.ui.title");
    }

    @Override
    protected int preferredWidth() {
        return 260;
    }

    @Override
    protected int preferredHeight() {
        return LIST + 4 + 200;
    }

    private static IntConsumer sender(final int place) {
        return new IntConsumer() {

            @Override
            public void accept(int action) {
                StellarGear.apply(stack(place), action);
                GearNetwork.sendAction(place, action);
            }
        };
    }

    @Override
    protected void layout() {
        where.clear();
        where.addAll(slotsOf(tools));
        while (panels.size() < where.size()) {
            panels.add(new GearPanel());
        }
        int total = 0;
        for (int i = 0; i < where.size(); i++) {
            panels.get(i)
                .layout(stack(where.get(i)), 0, 0, panelW - 16, sender(where.get(i)));
            total += HEAD + panels.get(i)
                .height() + 4;
        }
        contentH = where.isEmpty() ? 34 : total;
        panelH = Math.min(height - 8, LIST + contentH + 4);
        top = Math.max(4, (height - panelH) / 2);
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        heads.clear();
        int y = top + LIST - scroll;
        for (int i = 0; i < where.size(); i++) {
            heads.add(y);
            panels.get(i)
                .layout(stack(where.get(i)), left + 8, y + HEAD, panelW - 16, sender(where.get(i)));
            y += HEAD + panels.get(i)
                .height() + 4;
        }
        buttons.clear();
        int x = left + 6;
        for (final boolean kind : new boolean[] { false, true }) {
            String name = kind ? "tools" : "armor";
            int count = slotsOf(kind).size();
            String label = tr("scc.gear.ui.tab." + name) + (count > 0 ? " (" + count + ")" : "");
            int width = fontRendererObj.getStringWidth(label) + 14;
            buttons.add(new SccButton(label, new Runnable() {

                @Override
                public void run() {
                    tools = kind;
                    scroll = 0;
                }
            }).tabStyle(true)
                .bounds(x, top + TABS, width, 14)
                .selected(kind == tools)
                .tooltip(tr("scc.gear.ui.tab." + name + ".tip")));
            x += width + 2;
        }
    }

    private int viewTop() {
        return top + LIST - 2;
    }

    private int viewBottom() {
        return top + panelH - 3;
    }

    private int maxScroll() {
        return Math.max(0, contentH - (panelH - LIST - 4));
    }

    /** FE per tick of a piece over the last second. */
    private long rate(int place, ItemStack stack) {
        long now = mc.theWorld.getTotalWorldTime();
        long[] seen = samples.get(place);
        if (seen == null) {
            seen = new long[1 + 2 * SAMPLE_TICKS];
            samples.put(place, seen);
        }
        if (seen[0] != now) {
            seen[0] = now;
            int slot = (int) (now % SAMPLE_TICKS);
            seen[1 + 2 * slot] = now;
            seen[2 + 2 * slot] = StellarGear.energy(stack);
        }
        long oldest = Long.MAX_VALUE;
        long energy = 0L;
        for (int i = 0; i < SAMPLE_TICKS; i++) {
            long time = seen[1 + 2 * i];
            if (time > 0L && time < oldest && now - time <= SAMPLE_TICKS) {
                oldest = time;
                energy = seen[2 + 2 * i];
            }
        }
        return oldest != Long.MAX_VALUE && now - oldest >= 5L
            ? Math.round((double) (StellarGear.energy(stack) - energy) / (now - oldest))
            : 0L;
    }

    @Override
    protected void renderBody(int mouseX, int mouseY, float partialTicks) {
        layout();
        SccGui.rect(left + 4, top + LIST - 3, left + panelW - 4, top + LIST - 2, SccGui.BORDER);
        moduleButtons.clear();
        if (where.isEmpty()) {
            fontRendererObj.drawSplitString(
                tr(tools ? "scc.gear.ui.tools_none" : "scc.gear.ui.exo_none"),
                left + 8,
                top + LIST + 4,
                panelW - 16,
                SccGui.MUTED);
            return;
        }
        boolean inView = mouseY >= viewTop() && mouseY < viewBottom();
        int overX = inView ? mouseX : -1;
        int overY = inView ? mouseY : -1;
        boolean clipped = beginScissor(left + 2, viewTop(), panelW - 4, viewBottom() - viewTop());
        for (int i = 0; i < where.size(); i++) {
            int y = heads.get(i);
            if (y <= viewBottom() && y + HEAD
                + panels.get(i)
                    .height()
                >= viewTop()) {
                renderPiece(i, y, overX, overY);
            }
        }
        if (clipped) {
            endScissor();
        }
        int view = viewBottom() - viewTop();
        drawScroll(left + panelW - 5, viewTop(), view, contentH, view, scroll);
    }

    private void renderPiece(int index, int y, int mouseX, int mouseY) {
        final int place = where.get(index);
        ItemStack stack = stack(place);
        if (!StellarGear.isGear(stack)) {
            return;
        }
        int tier = StellarGear.tier(stack);
        int color = 0xFF000000 | StellarGear.tierColor(tier);
        SccGui.inset(
            left + 4,
            y - 2,
            panelW - 8,
            HEAD + panels.get(index)
                .height() + 2);
        drawItemStack(stack, left + 8, y + 1);
        SccGui.fittedText(fontRendererObj, stack.getDisplayName(), left + 28, y + 1, panelW - 108, SccGui.TEXT);
        String tierName = StellarGear.tierName(tier);
        fontRendererObj.drawString(tierName, left + 28, y + 11, color);
        if (GearModules.modular(stack)) {
            String label = GearModules.usedSlots(stack) + "/" + GearModules.slots(stack);
            SccButton button = new SccButton(label, new Runnable() {

                @Override
                public void run() {
                    StellarModuleScreen.open(place, ExoScreen.this);
                }
            }).bounds(
                left + 33 + fontRendererObj.getStringWidth(tierName),
                y + 9,
                fontRendererObj.getStringWidth(label) + 8,
                11)
                .tipLines(
                    Arrays.asList(
                        EnumChatFormatting.GOLD + tr("scc.module.ui.button", label.split("/")),
                        EnumChatFormatting.GRAY + tr("scc.module.ui.button.tip")));
            button.render(fontRendererObj, mouseX, mouseY);
            moduleButtons.add(button);
        }
        int barW = 60;
        int barX = left + panelW - barW - 10;
        int barY = y + 13;
        SccGui.rect(barX, barY, barX + barW, barY + 4, SccGui.BAR_BG);
        int filled = (int) Math
            .round((double) barW * StellarGear.energy(stack) / Math.max(1, StellarGear.capacity(stack)));
        SccGui.rect(barX, barY, barX + filled, barY + 4, color);
        String energy = StellarGear.fe(StellarGear.energy(stack)) + " FE";
        fontRendererObj
            .drawString(energy, barX + barW - fontRendererObj.getStringWidth(energy), barY - 10, SccGui.MUTED);
        long rate = rate(place, stack);
        String use = rateText(rate);
        fontRendererObj.drawString(
            use,
            barX - 6 - fontRendererObj.getStringWidth(use),
            barY - 2,
            rate < 0L ? SccGui.WARN : rate > 0L ? SccGui.GOOD : SccGui.HINT_TEXT);
        panels.get(index)
            .render(fontRendererObj, mouseX, mouseY);
    }

    private static String rateText(long rate) {
        return (rate == 0L ? "0" : (rate > 0L ? "+" : "-") + StellarGear.fe(Math.abs(rate))) + " FE/t";
    }

    @Override
    protected List<String> tooltipAt(int mouseX, int mouseY) {
        if (mouseY < viewTop() || mouseY >= viewBottom()) {
            return null;
        }
        for (SccButton button : moduleButtons) {
            if (button.isOver(mouseX, mouseY)) {
                return button.tooltipLines();
            }
        }
        for (int i = 0; i < where.size() && i < heads.size(); i++) {
            ItemStack stack = stack(where.get(i));
            if (!StellarGear.isGear(stack)) {
                continue;
            }
            int barX = left + panelW - 70;
            int useW = fontRendererObj.getStringWidth(rateText(rate(where.get(i), stack)));
            if (inside(mouseX, mouseY, barX - 6 - useW, heads.get(i) + 10, useW + 6, 10)) {
                return Arrays.asList(
                    EnumChatFormatting.GOLD + tr("scc.gear.ui.live"),
                    EnumChatFormatting.GRAY + tr("scc.gear.ui.live.tip"));
            }
            List<String> tip = panels.get(i)
                .tooltip(mouseX, mouseY);
            if (tip != null && !tip.isEmpty()) {
                return tip;
            }
        }
        return null;
    }

    @Override
    protected boolean clickBody(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0 || mouseY < viewTop() || mouseY >= viewBottom()) {
            return false;
        }
        if (SccButton.clicked(moduleButtons, mouseX, mouseY)) {
            return true;
        }
        for (int i = 0; i < where.size(); i++) {
            if (panels.get(i)
                .click(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean scrollBody(int direction) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll + direction * GearPanel.ROW * 2));
        return true;
    }

    @Override
    protected boolean keyBody(char typedChar, int keyCode) {
        if (keyCode == mc.gameSettings.keyBindInventory.getKeyCode() || keyCode == GearKeys.SETTINGS.getKeyCode()) {
            closeScreen();
            return true;
        }
        return false;
    }
}
