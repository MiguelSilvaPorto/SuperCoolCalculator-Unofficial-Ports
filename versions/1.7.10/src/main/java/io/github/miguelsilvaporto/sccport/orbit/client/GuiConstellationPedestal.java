/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal window: ring stage, orbiting satellites, slot help and bonus lines,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/gear/ConstellationPedestalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.orbit.ContainerConstellationPedestal;
import io.github.miguelsilvaporto.sccport.orbit.OrbitRole;
import io.github.miguelsilvaporto.sccport.orbit.OrbitText;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public final class GuiConstellationPedestal extends SccContainerScreen<ContainerConstellationPedestal> {

    private static final int TEXT_X = 104;
    private static final int TEXT_Y = 22;
    private static final int TEXT_RIGHT = 4;
    private static final int TEXT_MAX_H = 98;
    private static final int COMBO_COLOR = 13073919;
    private static final int COMBO_OUTLINE = 0xFFC76AFF;

    private final ContainerConstellationPedestal menu;

    public GuiConstellationPedestal(ContainerConstellationPedestal menu) {
        super(menu);
        this.menu = menu;
        this.xSize = ContainerConstellationPedestal.W;
        this.ySize = ContainerConstellationPedestal.H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("tile.constellation_pedestal.name");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, xSize, ySize, SccGui.BG);
        SccGui.header(left + 1, top + 1, xSize - 2, 14);

        List<Integer> slots = menu.slotsRing();
        int[][] positions = menu.positions();
        boolean hasFormation = menu.formation() != null;
        int cx = left + ContainerConstellationPedestal.CX;
        int cy = top + ContainerConstellationPedestal.CY;

        StarFx.stage(left + 6, top + 18, 92, 106, frameRgb(), hasFormation ? 23L : 17L);
        StarFx.glow(cx, cy, 22, frameRgb(), hasFormation ? 0.8F : 0.25F);
        StarFx.ring(cx, cy, 42, StarFx.argb(frameRgb(), 0.18F));

        for (int i = 0; i < positions.length; i++) {
            int next = (i + 1) % positions.length;
            Integer roleValue = slots.get(i);
            boolean same = roleValue != null && roleValue.intValue() >= 0 && roleValue.equals(slots.get(next));
            OrbitRole role = roleValue == null ? null : OrbitRole.byId(roleValue.intValue());
            boolean combo = !same && role != null
                && OrbitRole.partner(role) != null
                && slots.get(next)
                    .intValue()
                    == OrbitRole.partner(role)
                        .ordinal();
            int rgb = same ? role.color : (combo ? COMBO_COLOR : 0);
            int color = !same && !combo ? SccGui.BORDER : 0xFF000000 | rgb;
            int x1 = left + positions[i][0] + 8;
            int y1 = top + positions[i][1] + 8;
            int x2 = left + positions[next][0] + 8;
            int y2 = top + positions[next][1] + 8;
            line(x1, y1, x2, y2, color, same || combo);
        }

        if (hasFormation) {
            float time = StarFx.time();
            for (int i = 0; i < slots.size(); i++) {
                OrbitRole role = slots.get(i) == null ? null
                    : OrbitRole.byId(
                        slots.get(i)
                            .intValue());
                if (role == null) {
                    continue;
                }
                double angle = time * 0.025D + i * 2.0D * Math.PI / slots.size() + Math.PI / slots.size();
                int x = cx + (int) Math.round(Math.cos(angle) * 42.0D);
                int y = cy + (int) Math.round(Math.sin(angle) * 42.0D);
                StarFx.glow(x, y, 5, role.color & 0xFFFFFF, 1.0F);
                StarFx.star(x, y, 2, 0xFF000000 | role.color);
            }
        }

        SccGui.slot(cx - 8, cy - 8);
        for (int i = 0; i < positions.length; i++) {
            SccGui.slot(left + positions[i][0], top + positions[i][1]);
            if (hasFormation && OrbitRole.inCombo(slots, i)) {
                SccGui.outline(left + positions[i][0] - 2, top + positions[i][1] - 2, 20, 20, COMBO_OUTLINE);
            }
        }

        SccGui.inset(left + TEXT_X - 4, top + 18, xSize - TEXT_X - 2, 106);
        SccGui
            .slotsAround(left + ContainerConstellationPedestal.INV_X, top + ContainerConstellationPedestal.INV_Y, 9, 3);
        SccGui.slotsAround(
            left + ContainerConstellationPedestal.INV_X,
            top + ContainerConstellationPedestal.INV_Y + 58,
            9,
            1);
    }

    private static void line(int x1, int y1, int x2, int y2, int color, boolean solid) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        int radius = solid ? 1 : 0;
        for (int i = 0; i <= steps; i++) {
            int x = x1 + (x2 - x1) * i / Math.max(1, steps);
            int y = y1 + (y2 - y1) * i / Math.max(1, steps);
            if (solid || i / 2 % 2 != 1) {
                SccGui.rect(x - radius, y - radius, x + 1 + radius, y + 1 + radius, color);
            }
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return;
        }
        List<String> lines = new ArrayList<String>(lines());
        int textWidth = xSize - TEXT_X - TEXT_RIGHT - 4;
        if (lines.size() > 1 && height(lines, textWidth, 0.6F) > TEXT_MAX_H) {
            lines.remove(lines.size() - 1);
        }
        float scale = 0.75F;
        while (scale > 0.5F && height(lines, textWidth, scale) > TEXT_MAX_H) {
            scale -= 0.05F;
        }
        int wrapWidth = Math.max(1, (int) (textWidth / scale));
        float lineHeight = 10.5F * scale;
        float y = TEXT_Y;
        for (String line : lines) {
            for (String wrapped : font.listFormattedStringToWidth(line, wrapWidth)) {
                GL11.glPushMatrix();
                try {
                    GL11.glTranslatef(TEXT_X, y, 0.0F);
                    GL11.glScalef(scale, scale, 1.0F);
                    font.drawString(wrapped, 0, 0, SccGui.TEXT & 0xFFFFFF, false);
                } finally {
                    GL11.glPopMatrix();
                }
                y += lineHeight;
            }
            y += 2.0F;
        }
    }

    private float height(List<String> lines, int width, float scale) {
        FontRenderer font = fontRendererObj;
        if (font == null) {
            return 0.0F;
        }
        int wrapWidth = Math.max(1, (int) (width / scale));
        float lineHeight = 10.5F * scale;
        float height = 0.0F;
        for (String line : lines) {
            height += font.listFormattedStringToWidth(line, wrapWidth)
                .size() * lineHeight + 2.0F;
        }
        return height;
    }

    private List<String> lines() {
        List<String> lines = new ArrayList<String>();
        if (menu.formation() == null) {
            lines.add(
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocalFormatted("scc.pedestal.empty", Integer.valueOf(menu.open())));
            if (menu.open() < 6) {
                lines.add(
                    EnumChatFormatting.DARK_GRAY + StatCollector
                        .translateToLocal(menu.open() < 5 ? "scc.pedestal.locked_i" : "scc.pedestal.locked_ii"));
            }
            return lines;
        }
        List<Integer> ring = menu.ring();
        float[] power = OrbitRole.power(ring);
        boolean any = false;
        for (OrbitRole role : OrbitRole.values()) {
            float strength = power[role.ordinal()];
            if (strength <= 0.0F) {
                continue;
            }
            any = true;
            lines.add(
                OrbitText.chatColor(role.color) + "\u25cf " + EnumChatFormatting.RESET + detail(role, strength, ring));
        }
        if (!any) {
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.pedestal.nosat"));
        }
        if (OrbitRole.fullFormation(ring)) {
            lines.add(
                EnumChatFormatting.GOLD
                    + StatCollector.translateToLocalFormatted("scc.orbit.full", Integer.valueOf(Math.round(20.0F))));
        }
        if (OrbitRole.combo(ring, OrbitRole.SHOOT, OrbitRole.LIGHT)) {
            lines.add(EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocal("scc.orbit.combo.shoot_light"));
        }
        if (OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD)) {
            lines.add(EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocal("scc.orbit.combo.heal_shield"));
        }
        int extra = 0;
        for (Integer value : menu.extra()) {
            if (value != null && value.intValue() >= 0) {
                extra++;
            }
        }
        if (extra > 0) {
            lines.add(
                EnumChatFormatting.YELLOW
                    + StatCollector.translateToLocalFormatted("scc.pedestal.extra", Integer.valueOf(extra)));
        }
        lines.add(
            EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocalFormatted(
                "scc.pedestal.bonus",
                Integer.valueOf(Math.round(35.0F)),
                Integer.valueOf(Math.round(20.0F))));
        return lines;
    }

    private static String detail(OrbitRole role, float strength, List<Integer> ring) {
        String value = OrbitText.fmt(strength);
        switch (role) {
            case COLLECT:
                return OrbitText
                    .tr("scc.orbit.detail.collect", value, OrbitText.fmt((float) OrbitRole.collectRadius(strength)));
            case SHOOT:
                return OrbitText.tr(
                    "scc.orbit.detail.shoot",
                    value,
                    OrbitText.fmt(OrbitRole.shootInterval(strength) / 20.0F),
                    OrbitText.fmt((float) OrbitRole.shootRange(strength)))
                    + (OrbitRole.shootTargets(strength) > 1 ? OrbitText.tr("scc.orbit.detail.pierce") : "");
            case HEAL:
                return OrbitText
                    .tr("scc.orbit.detail.heal", value, OrbitText.fmt(OrbitRole.healInterval(strength) / 20.0F))
                    + (OrbitRole.healCleanses(strength) ? OrbitText.tr("scc.orbit.detail.cleanse") : "")
                    + (OrbitRole.healAbsorbs(strength) ? OrbitText.tr("scc.orbit.detail.absorb") : "");
            case LIGHT:
                return OrbitText.tr(
                    "scc.orbit.detail.light",
                    value,
                    Integer.valueOf(OrbitRole.lightLevel(strength)),
                    OrbitText.fmt((float) OrbitRole.glowRadius(strength)),
                    OrbitText.fmt((float) OrbitRole.spawnRadius(strength)));
            case SHIELD:
                return OrbitText.tr(
                    "scc.orbit.detail.shield",
                    value,
                    OrbitText.fmt(
                        OrbitRole.shieldCooldown(strength, OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD))
                            / 20.0F))
                    + (OrbitRole.shieldAbsorbs(strength) ? OrbitText.tr("scc.orbit.detail.absorb") : "");
            case REPAIR:
                return OrbitText
                    .tr("scc.orbit.detail.repair", value, OrbitText.fmt(OrbitRole.repairInterval(strength) / 20.0F));
            case COMET:
                return OrbitText.tr(
                    "scc.orbit.detail.comet",
                    value,
                    Integer.valueOf((int) Math.round(OrbitRole.cometSpeed(strength) * 100.0D)));
            case MAGIC:
                return OrbitText.tr("scc.orbit.detail.magic", value, OrbitText.fmt(OrbitRole.magicResist(strength)));
            default:
                return "";
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        ItemStack carried = mc != null && mc.thePlayer != null && mc.thePlayer.inventory != null
            ? mc.thePlayer.inventory.getItemStack()
            : null;
        if (carried == null) {
            Slot slot = slotUnderMouse(mouseX, mouseY);
            if (slot != null && !slot.getHasStack() && inventorySlots != null) {
                int index = inventorySlots.inventorySlots.indexOf(slot);
                if (index >= 0 && index <= 6) {
                    String key = index == 0 ? "scc.pedestal.slot.formation" : "scc.pedestal.slot.satellite";
                    drawTooltip(
                        Collections.singletonList(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key)),
                        mouseX,
                        mouseY);
                }
            }
        }
    }
}
