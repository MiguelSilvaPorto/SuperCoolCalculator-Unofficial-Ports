package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.client.SccButton;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearLink;
import io.github.miguelsilvaporto.sccport.gear.StellarBowItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarGearItem;

/**
 * Rows and buttons of the Stellar Gear settings window, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), client/gear/GearPanel.java. Every action is an {@code ACT_*} value
 * sent to the server, which applies it again to the real item stack.
 */
public final class GearPanel {

    public static final int ROW = 15;

    public static final class Row {

        public final String label;
        public final GearEffect effect;
        public final String extraKey;
        public final boolean unlocked;
        public final boolean active;
        public final int color;
        int labelW;

        Row(String label, GearEffect effect, String extraKey, boolean unlocked, boolean active, int color) {
            this.label = label;
            this.effect = effect;
            this.extraKey = extraKey;
            this.unlocked = unlocked;
            this.active = active;
            this.color = color;
        }
    }

    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<Row> rows = new ArrayList<Row>();
    private final Map<Integer, SccButton> byAction = new LinkedHashMap<Integer, SccButton>();
    private final Map<SccButton, List<String>> tips = new LinkedHashMap<SccButton, List<String>>();
    private int x;
    private int y;
    private int w;
    private GearLink.Link link;

    public void layout(final ItemStack stack, int x, int y, int w, final IntConsumer send) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.buttons.clear();
        this.rows.clear();
        this.byAction.clear();
        this.tips.clear();
        this.link = null;
        if (!StellarGear.isGear(stack)) {
            return;
        }
        final GearEffect.Kind kind = ((StellarGearItem) stack.getItem()).kind();
        final int tier = StellarGear.tier(stack);
        if (stack.getItem() instanceof StellarBowItem) {
            boolean straight = StellarGear.bowStraight(stack);
            SccButton flight = addButton(
                StellarGear.ACT_BOW_FLIGHT,
                text(straight ? "scc.gear.ui.bow.straight" : "scc.gear.ui.bow.arc"),
                stack,
                send);
            flight.selected = straight;
            List<String> tip = new ArrayList<String>();
            tip.add(text("scc.gear.ui.bow.flight"));
            addDescription(tip, "scc.gear.ui.bow.flight.tip");
            tips.put(flight, tip);
            addExtraRow("scc.gear.ui.bow.flight", flight);
        }
        for (GearEffect effect : GearEffect.of(kind)) {
            boolean unlocked = tier >= effect.tier;
            boolean active = unlocked && (!effect.toggleable || StellarGear.active(stack, effect));
            Row row = new Row(
                effect.title(),
                effect,
                null,
                unlocked,
                active,
                unlocked ? (active ? SccGui.TEXT : SccGui.MUTED) : 0xFF4A5364);
            rows.add(row);
            int right = x + w - 2;
            if (unlocked) {
                if (effect.toggleable) {
                    SccButton toggle = addButton(
                        effect.ordinal(),
                        text(active ? "scc.gear.ui.on" : "scc.gear.ui.off"),
                        stack,
                        send);
                    toggle.selected = active;
                    toggle.bounds(right - 30, y + (rows.size() - 1) * ROW + 1, 30, 13);
                    List<String> tip = new ArrayList<String>();
                    tip.add(EnumChatFormatting.GOLD + effect.title());
                    addDescription(tip, "scc.gear.ui.toggle.tip");
                    addDescription(tip, "scc.gear.effect." + effect.id + ".desc");
                    tips.put(toggle, tip);
                    right -= 33;
                }
                if (effect == GearEffect.WIDE) {
                    int size = StellarGear.areaSize(stack);
                    SccButton sizeButton = addButton(StellarGear.ACT_SIZE, size + "\u00d7" + size, stack, send);
                    sizeButton.bounds(right - 30, y + (rows.size() - 1) * ROW + 1, 30, 13);
                    List<String> sizeTip = new ArrayList<String>();
                    sizeTip.add(EnumChatFormatting.GOLD + text("scc.gear.ui.size"));
                    addDescription(sizeTip, "scc.gear.ui.size.tip");
                    tips.put(sizeButton, sizeTip);
                    right -= 33;
                    SccButton depthButton = addButton(
                        StellarGear.ACT_DEPTH,
                        StatCollector.translateToLocalFormatted("scc.gear.ui.depth", StellarGear.deep(stack) ? 3 : 1),
                        stack,
                        send);
                    depthButton.bounds(right - 50, y + (rows.size() - 1) * ROW + 1, 50, 13);
                    List<String> depthTip = new ArrayList<String>();
                    depthTip.add(EnumChatFormatting.GOLD + text("scc.gear.ui.depth.title"));
                    addDescription(depthTip, "scc.gear.ui.depth.tip");
                    tips.put(depthButton, depthTip);
                    right -= 53;
                }
                if (effect == GearEffect.SILK_FORTUNE) {
                    boolean fortune = StellarGear.fortuneMode(stack);
                    SccButton dropsButton = addButton(
                        StellarGear.ACT_DROPS,
                        text(fortune ? "scc.gear.ui.fortune" : "scc.gear.ui.silk"),
                        stack,
                        send);
                    dropsButton.selected = fortune;
                    dropsButton.bounds(right - 50, y + (rows.size() - 1) * ROW + 1, 50, 13);
                    List<String> dropTip = new ArrayList<String>();
                    dropTip.add(EnumChatFormatting.GOLD + effect.title());
                    addDescription(dropTip, "scc.gear.ui.drops.tip");
                    tips.put(dropsButton, dropTip);
                    right -= 53;
                }
            }
            row.labelW = Math.max(10, right - (x + 11) - 3);
            if (kind == GearEffect.Kind.BOW && effect == GearEffect.PLASMA_BOLT && unlocked) {
                int targets = StellarGear.bowTargets(stack);
                SccButton targetButton = addButton(
                    StellarGear.ACT_BOW_TARGETS,
                    text("scc.gear.ui.bow.targets." + targets),
                    stack,
                    send);
                targetButton.selected = targets != StellarGear.TARGET_OFF;
                List<String> tip = new ArrayList<String>();
                tip.add(EnumChatFormatting.GOLD + text("scc.gear.ui.bow.targets"));
                addDescription(tip, "scc.gear.ui.bow.targets.tip");
                tips.put(targetButton, tip);
                addExtraRow("scc.gear.ui.bow.targets", targetButton);
            }
            if (effect == GearEffect.FLIGHT && StellarGear.hasWings(stack)) {
                boolean elytra = StellarGear.wingsElytra(stack);
                SccButton modeButton = addButton(
                    StellarGear.ACT_WINGS_MODE,
                    text(elytra ? "scc.gear.ui.wings.elytra" : "scc.gear.ui.wings.creative"),
                    stack,
                    send);
                modeButton.selected = elytra;
                List<String> modeTip = new ArrayList<String>();
                modeTip.add(EnumChatFormatting.GOLD + text("scc.gear.ui.wings.mode"));
                addDescription(modeTip, "scc.gear.ui.wings.mode.tip");
                tips.put(modeButton, modeTip);
                addExtraRow("scc.gear.ui.wings.mode", modeButton);
                int boost = StellarGear.wingsBoost(stack);
                SccButton boostButton = addButton(
                    StellarGear.ACT_WINGS_BOOST,
                    text("scc.gear.ui.wings.boost." + boost),
                    stack,
                    send);
                boostButton.selected = boost > 0;
                List<String> boostTip = new ArrayList<String>();
                boostTip.add(EnumChatFormatting.GOLD + text("scc.gear.ui.wings.boost"));
                addDescription(boostTip, "scc.gear.ui.wings.boost.tip");
                tips.put(boostButton, boostTip);
                addExtraRow("scc.gear.ui.wings.boost", boostButton);
            }
        }
        link = GearLink.link(stack);
        if (link != null) {
            Row linkedRow = new Row(
                StatCollector.translateToLocalFormatted("scc.gear.ui.linked", link.x, link.y, link.z),
                null,
                "linked",
                true,
                true,
                SccGui.ACCENT);
            rows.add(linkedRow);
            SccButton unlink = addButton(StellarGear.ACT_UNLINK, text("scc.gear.ui.unlink"), stack, send);
            unlink.bounds(x + w - 52, y + (rows.size() - 1) * ROW + 2, 50, 13);
            List<String> tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.GOLD + text("scc.gear.ui.unlink"));
            addDescription(tip, "scc.gear.ui.unlink.tip");
            tips.put(unlink, tip);
            linkedRow.labelW = Math.max(10, x + w - 60 - (x + 11) - 3);
        }
    }

    private SccButton addButton(final int action, String label, ItemStack stack, final IntConsumer send) {
        SccButton button = new SccButton("act_" + action, new Runnable() {

            @Override
            public void run() {
                send.accept(action);
            }
        });
        button.label = label;
        button.bounds(x + w - 2, y + Math.max(0, rows.size() - 1) * ROW + 1, 30, 13);
        buttons.add(button);
        byAction.put(Integer.valueOf(action), button);
        return button;
    }

    private void addExtraRow(String key, SccButton button) {
        Row row = new Row(text(key), null, key, true, true, SccGui.TEXT);
        rows.add(row);
        button.bounds(x + w - 2 - 60, y + (rows.size() - 1) * ROW + 1, 60, 13);
        row.labelW = Math.max(10, x + w - 2 - 60 - (x + 11) - 3);
    }

    private static String text(String key) {
        return io.github.miguelsilvaporto.sccport.lang.TextFormat
            .unescapedPercent(StatCollector.translateToLocal(key));
    }

    private static void addDescription(List<String> lines, String key) {
        String text = text(key);
        if (text == null || text.isEmpty() || text.equals(key)) {
            return;
        }
        for (String line : text.split("\\n")) {
            lines.add(EnumChatFormatting.GRAY + line);
        }
    }

    public int height() {
        return rows.size() * ROW + 4;
    }

    public List<Row> rows() {
        return Collections.unmodifiableList(rows);
    }

    public List<SccButton> buttons() {
        return Collections.unmodifiableList(buttons);
    }

    public SccButton button(int action) {
        return byAction.get(Integer.valueOf(action));
    }

    public void render(FontRenderer font, int mouseX, int mouseY) {
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int rowY = y + i * ROW;
            if (i % 2 == 0) {
                SccGui.rect(x, rowY, x + w, rowY + ROW, 0x14FFFFFF);
            }
            if (row.effect != null) {
                int unlockedColor = 0xFF000000 | StellarGear.tierColor(row.effect.tier);
                SccGui.rect(x + 3, rowY + 5, x + 7, rowY + 9, row.unlocked ? unlockedColor : 0xFF3A404A);
            } else {
                SccGui.rect(x + 3, rowY + 5, x + 7, rowY + 9, SccGui.ACCENT);
            }
            SccGui.fitted(font, row.label, x + 11, rowY + 4, row.labelW, row.color);
        }
        for (SccButton button : buttons) {
            button.render(font, mouseX, mouseY);
        }
    }

    public List<String> tooltip(int mouseX, int mouseY) {
        if (mouseX < x || mouseX >= x + w || mouseY < y) {
            return null;
        }
        for (SccButton button : buttons) {
            if (button.isOver(mouseX, mouseY)) {
                return tips.get(button);
            }
        }
        int rowIndex = (mouseY - y) / ROW;
        if (rowIndex < 0 || rowIndex >= rows.size()) {
            return null;
        }
        Row row = rows.get(rowIndex);
        List<String> lines = new ArrayList<String>();
        if (row.effect != null) {
            lines.add(EnumChatFormatting.GOLD + row.effect.title());
            addDescription(lines, "scc.gear.effect." + row.effect.id + ".desc");
            lines.add(
                EnumChatFormatting.DARK_GRAY + StatCollector
                    .translateToLocalFormatted("scc.gear.ui.from", StellarGear.tierName(row.effect.tier)));
            if (!row.unlocked) {
                lines.add(EnumChatFormatting.DARK_RED + text("scc.gear.ui.locked"));
            }
        } else if ("linked".equals(row.extraKey) && link != null) {
            lines.add(EnumChatFormatting.GOLD + text("scc.gear.ui.linked.tip"));
            lines.add(
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocalFormatted("scc.gear.ui.linked", link.x, link.y, link.z));
        } else {
            lines.add(EnumChatFormatting.GOLD + text(row.extraKey));
            addDescription(lines, row.extraKey + ".tip");
            lines.add(EnumChatFormatting.AQUA + text("scc.gear.ui.click.next"));
        }
        return lines;
    }

    public boolean click(double mouseX, double mouseY) {
        for (SccButton button : buttons) {
            if (button.click((int) mouseX, (int) mouseY)) {
                return true;
            }
        }
        return false;
    }

    public boolean linked() {
        return link != null;
    }

    public GearLink.Link link() {
        return link;
    }
}
