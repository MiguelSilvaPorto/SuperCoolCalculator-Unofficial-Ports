package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.client.StarFx;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearInventory;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.GearNetwork;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.ModuleActionMessage;
import io.github.miguelsilvaporto.sccport.gear.ModuleInfo;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarGearItem;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.terminal.client.SccSounds;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;

/**
 * Stellar Module window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/ModuleScreen.java. Available modules on the left, installed sockets in the stage,
 * installed list on the right, core-load bar below; every click is checked again on the server by
 * {@link ModuleActionMessage}.
 */
@SideOnly(Side.CLIENT)
public final class StellarModuleScreen extends SizedScreen implements ItemUnderMouse {

    private static final int ROW_AVAILABLE = 21;
    private static final int ROW_INSTALLED = 40;
    private static final int SOCKET_R = 13;
    private static final int[] SOCKET_ANGLES = { -125, -55, 0, 55, 125, 180 };

    private static final int HIT_INSTALL = 0;
    private static final int HIT_ROW = 1;
    private static final int HIT_TOGGLE = 2;
    private static final int HIT_LEVEL = 3;
    private static final int HIT_REMOVE = 4;
    private static final int HIT_SOCKET = 5;
    private static final int HIT_LOCKED = 6;
    private static final int HIT_LOAD = 7;

    private final int where;
    private final GuiScreen parent;
    private final List<Hit> hits = new ArrayList<Hit>();
    private final List<Icon> icons = new ArrayList<Icon>();
    private final Map<StellarModule, Integer> lastCount = new EnumMap<StellarModule, Integer>(StellarModule.class);
    private final Map<StellarModule, Boolean> lastOn = new EnumMap<StellarModule, Boolean>(StellarModule.class);
    private boolean seeded;

    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int leftX;
    private int leftW;
    private int stageX;
    private int stageY;
    private int stageW;
    private int stageH;
    private int rightX;
    private int rightW;
    private int contentY;
    private int contentH;
    private int barY;
    private final Map<StellarModule, Long> flashAt = new EnumMap<StellarModule, Long>(StellarModule.class);
    private float dragYaw;
    private boolean dragging;
    private int dragFrom;

    public StellarModuleScreen(int where, GuiScreen parent) {
        this.where = where;
        this.parent = parent;
    }

    public static void open(int where, GuiScreen parent) {
        if (!GearScreens.validWhere(where)) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return;
        }
        minecraft.displayGuiScreen(new StellarModuleScreen(where, parent));
    }

    private ItemStack stack() {
        EntityPlayer player = mc == null ? null : mc.thePlayer;
        return player == null ? null : GearScreens.stack(player, where);
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public void initGui() {
        layout();
    }

    private void layout() {
        panelW = Math.max(160, Math.min(width - 8, 416));
        panelH = Math.max(120, Math.min(height - 8, 240));
        left = Math.max(0, (width - panelW) / 2);
        top = Math.max(0, (height - panelH) / 2);
        int inner = panelW - 20;
        leftW = Math.max(70, Math.min(104, inner * 30 / 100));
        rightW = Math.max(76, Math.min(116, inner * 32 / 100));
        stageW = Math.max(30, inner - leftW - rightW);
        if (leftW + stageW + rightW > inner) {
            rightW = Math.max(60, inner - leftW - stageW);
        }
        leftX = left + 6;
        stageX = leftX + leftW + 4;
        rightX = stageX + stageW + 4;
        contentY = top + 20;
        barY = top + panelH - 22;
        contentH = Math.max(40, barY - contentY - 4);
        stageY = contentY;
        stageH = contentH;
    }

    private int availableRowY(int index) {
        return contentY + 16 + index * ROW_AVAILABLE;
    }

    private int installedRowHeight(int count) {
        if (count <= 0) {
            return ROW_INSTALLED;
        }
        int available = contentH - 16;
        return Math.max(34, Math.min(ROW_INSTALLED, available / count));
    }

    private int installedRowY(int index, int rowH) {
        return contentY + 16 + index * rowH;
    }

    private int[][] socketPositions() {
        int cx = stageX + stageW / 2;
        int cy = stageY + stageH * 46 / 100;
        int rx = Math.max(0, stageW / 2 - SOCKET_R - 4);
        int ry = Math.max(0, stageH / 2 - SOCKET_R - 8);
        int[][] positions = new int[6][2];
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(SOCKET_ANGLES[i]);
            positions[i][0] = cx + (int) Math.round(Math.cos(angle) * rx);
            positions[i][1] = cy + (int) Math.round(Math.sin(angle) * ry);
        }
        return positions;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        ItemStack gear = stack();
        if (gear == null || !GearModules.modular(gear) || mc == null || mc.thePlayer == null) {
            close();
            return;
        }
        layout();
        hits.clear();
        icons.clear();
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            trackInstalls(gear);
            drawBackground(gear, mc.thePlayer, mouseX, mouseY);
            drawIcons();
            drawForeground(gear, mouseX, mouseY);
            List<String> tip = tooltipAt(mouseX, mouseY, gear, mc.thePlayer);
            if (tip != null && !tip.isEmpty()) {
                List<String> wrapped = new ArrayList<String>();
                int wrapWidth = Math.max(80, Math.min(200, width / 2 - 24));
                for (String line : tip) {
                    if (line == null) {
                        continue;
                    }
                    for (Object part : fontRendererObj.listFormattedStringToWidth(line, wrapWidth)) {
                        wrapped.add((String) part);
                    }
                }
                if (!wrapped.isEmpty()) {
                    drawHoveringText(wrapped, mouseX, mouseY, fontRendererObj);
                }
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            if (lighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            if (depth) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
            if (blend) {
                GL11.glEnable(GL11.GL_BLEND);
            } else {
                GL11.glDisable(GL11.GL_BLEND);
            }
            if (texture) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
            } else {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    private void drawBackground(ItemStack gear, EntityPlayer player, int mouseX, int mouseY) {
        int tier = StellarGear.tier(gear);
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        SccGui.inset(leftX, contentY, leftW, contentH);
        drawStage(gear);
        SccGui.inset(rightX, contentY, rightW, contentH);

        GearEffect.Kind kind = ((StellarGearItem) gear.getItem()).kind();
        int index = 0;
        for (StellarModule module : StellarModule.of(kind)) {
            int rowY = availableRowY(index);
            if (rowY + ROW_AVAILABLE - 1 > contentY + contentH - 14) {
                break;
            }
            boolean hover = inside(mouseX, mouseY, leftX + 2, rowY, leftW - 4, ROW_AVAILABLE - 1);
            boolean installable = canInstallFromWindow(gear, module, player);
            int rowColor = hover ? (installable ? mix(SccGui.INSET_BG, module.color(), 0.25F) : SccGui.PANEL)
                : SccGui.BG;
            SccGui.rect(leftX + 2, rowY, leftX + leftW - 2, rowY + ROW_AVAILABLE - 1, rowColor);
            SccGui.rect(leftX + 2, rowY, leftX + 3, rowY + ROW_AVAILABLE - 1, 0xFF000000 | module.color());
            addIcon(module, leftX + 5, rowY + 2);
            hits.add(new Hit(leftX + 2, rowY, leftW - 4, ROW_AVAILABLE - 1, HIT_INSTALL, module, installable ? 1 : 0));
            index++;
        }

        List<StellarModule> installed = GearModules.installed(gear);
        int slots = GearModules.slots(gear);
        int[][] sockets = socketPositions();
        for (int i = 0; i < 6; i++) {
            int sx = sockets[i][0];
            int sy = sockets[i][1];
            StellarModule module = i < installed.size() ? installed.get(i) : null;
            boolean hover = Math.abs(mouseX - sx) <= SOCKET_R && Math.abs(mouseY - sy) <= SOCKET_R;
            if (i >= slots) {
                hex(sx, sy, 13, 0xFF111821, 0xFF252E3D);
                hex(sx, sy, 9, 0, 0xFF1D2531);
                drawLock(sx, sy);
                hits.add(new Hit(sx - 13, sy - 13, 26, 26, HIT_LOCKED, null, i));
            } else if (module == null) {
                hex(sx, sy, 13, 0xFF101720, hover ? 0xFF5FC9F8 : 0xFF33405A);
                hex(sx, sy, 9, 0, 0xFF1C2634);
            } else {
                boolean on = GearModules.on(gear, module);
                int edge = 0xFF000000 | (on ? module.color() : 0xFF8D97AB);
                if (on) {
                    StarFx.glow(sx, sy, 19, module.color(), 0.7F);
                }
                hex(sx, sy, 13, 0xFF0C1118, edge);
                hex(sx, sy, 9, 0, 0xFF18222F);
                float flash = flash(module);
                if (flash > 0.0F) {
                    hex(sx, sy, 15 + Math.round((1.0F - flash) * 14.0F), 0, StarFx.argb(module.color(), flash));
                    hex(sx, sy, 13 + Math.round((1.0F - flash) * 7.0F), 0, StarFx.argb(16777215, flash * 0.8F));
                }
                addIcon(module, sx - 8, sy - 8);
                hits.add(new Hit(sx - 13, sy - 13, 26, 26, HIT_SOCKET, module, 0));
            }
        }

        int load = GearModules.load(gear);
        int budget = GearModules.budget(gear);
        int barX = stageX + 2;
        int barW = Math.max(10, stageW - 4);
        SccGui.rect(barX, barY + 10, barX + barW, barY + 18, 0xFF111821);
        float ratio = budget <= 0 ? 0.0F : Math.max(0.0F, Math.min(1.0F, (float) load / budget));
        int fillColor = ratio > 0.999F ? 0xFFD86A5A : (ratio > 0.8F ? 0xFFF2C14E : 0xFF4A9CC4);
        SccGui.rect(barX, barY + 10, barX + Math.round(barW * ratio), barY + 18, fillColor);
        hits.add(new Hit(stageX, barY, stageW, 20, HIT_LOAD, null, 0));

        int rowH = installedRowHeight(installed.size());
        for (int i = 0; i < installed.size(); i++) {
            StellarModule module = installed.get(i);
            int rowY = installedRowY(i, rowH);
            if (rowY + rowH > contentY + contentH) {
                break;
            }
            boolean on = GearModules.on(gear, module);
            int rowColor = on ? mix(SccGui.INSET_BG, module.color(), 0.12F) : SccGui.BG;
            SccGui.rect(rightX + 2, rowY, rightX + rightW - 2, rowY + rowH - 2, rowColor);
            SccGui.rect(rightX + 2, rowY, rightX + 3, rowY + rowH - 2, on ? 0xFF000000 | module.color() : 0xFF4A5364);
            addIcon(module, rightX + 5, rowY + 2);
            hits.add(new Hit(rightX + 2, rowY, rightW - 4, rowH - 2, HIT_ROW, module, 0));

            int toggleX = rightX + rightW - 26;
            int toggleY = rowY + 3;
            boolean toggleHover = inside(mouseX, mouseY, toggleX, toggleY, 22, 10);
            drawToggle(toggleX, toggleY, on, module.color(), toggleHover);
            hits.add(new Hit(toggleX, toggleY, 22, 10, HIT_TOGGLE, module, 0));

            int count = GearModules.count(gear, module);
            int setting = GearModules.setting(gear, module);
            int cap = module.cap(tier);
            int barsX = rightX + 23;
            int barsY = rowY + Math.min(15, Math.max(13, rowH - 21));
            int levelBarW = Math.max(5, Math.min(11, (rightW - 23 - 34) / Math.max(1, cap)));
            for (int level = 1; level <= cap; level++) {
                int bx = barsX + (level - 1) * levelBarW;
                boolean activeBar = level <= setting;
                boolean present = level <= count;
                int color;
                if (activeBar) {
                    color = on ? 0xFF000000 | module.color() : 0xFF6A7284;
                } else if (present) {
                    color = mix(SccGui.BG, module.color(), on ? 0.35F : 0.2F);
                } else {
                    color = 0xFF1B2430;
                }
                SccGui.rect(bx, barsY, bx + levelBarW - 1, barsY + 9, color);
                if (activeBar) {
                    SccGui.rect(bx, barsY, bx + levelBarW - 1, barsY + 1, 0xFFE8EDF5);
                }
                if (present) {
                    hits.add(new Hit(bx, barsY, Math.max(1, levelBarW - 1), 9, HIT_LEVEL, module, level));
                }
            }
            int removeX = rightX + rightW - 15;
            int removeY = barsY;
            boolean removeHover = inside(mouseX, mouseY, removeX, removeY, 10, 9);
            SccGui.rect(removeX, removeY, removeX + 10, removeY + 9, removeHover ? 0xFF3A4658 : 0xFF2A3342);
            SccGui.rect(removeX + 2, removeY + 4, removeX + 8, removeY + 5, removeHover ? 0xFFE8EDF5 : 0xFF8D97AB);
            hits.add(new Hit(removeX, removeY, 10, 9, HIT_REMOVE, module, 0));
        }
    }

    private void drawStage(ItemStack gear) {
        int tier = StellarGear.tier(gear);
        int color = GearHologramRules.stageColor(tier);
        StarFx.stage(stageX, stageY, stageW, stageH, color, 6032869L + where);
        int cx = stageX + stageW / 2;
        int cy = stageY + stageH * 46 / 100;
        float time = StarFx.time();
        StarFx.glow(cx, cy, Math.min(stageW, stageH) / 3, color, 0.55F);
        int floorY = GearHologramRules.scanFloorY(cy, stageH);
        int floorRx = Math.min(36, stageW / 4);
        StarFx.ellipseFill(cx, floorY + 2, floorRx + 4, 6, -15064526, -16117992);
        StarFx.ellipse(cx, floorY, floorRx, 5, StarFx.argb(color, 0.85F));
        StarFx.ellipse(cx, floorY, Math.max(1, floorRx - 9), 3, StarFx.argb(color, 0.45F));
        for (int i = 0; i < 3; i++) {
            double angle = time * 0.05D + i * Math.PI * 2.0D / 3.0D;
            int sx = cx + (int) Math.round(Math.cos(angle) * floorRx);
            int sy = floorY + (int) Math.round(Math.sin(angle) * 5.0D);
            StarFx.star(sx, sy, 2, StarFx.argb(16777215, 0.9F));
        }
        drawBeams(gear, cx, cy, time);
        float radius = GearHologramRules.radius(stageW, stageH);
        float yaw = GearHologramRules.yaw(time, dragYaw);
        GearHologram.render(gear, cx, cy, radius, yaw);
        GearHologram.scanlines(
            GearHologramRules.scanX1(cx, radius),
            GearHologramRules.scanY1(cy, radius),
            GearHologramRules.scanX2(cx, radius),
            GearHologramRules.scanY2(cy, radius),
            floorY,
            color);
    }

    /** Original ModuleScreen.renderStage: a beam from every used socket, a bolt after installing. */
    private void drawBeams(ItemStack gear, int cx, int cy, float time) {
        List<StellarModule> installed = GearModules.installed(gear);
        boolean energy = StellarGear.energy(gear) > 0;
        int[][] sockets = socketPositions();
        for (int i = 0; i < installed.size() && i < 6; i++) {
            StellarModule module = installed.get(i);
            int sx = sockets[i][0];
            int sy = sockets[i][1];
            if (energy && GearModules.on(gear, module)) {
                StarFx.pulseBeam(sx, sy, cx, cy, module.color(), 0.9F, 0.025F);
            } else {
                StarFx.wire(sx, sy, cx, cy, StarFx.argb(module.color(), 0.18F));
            }
            float flash = flash(module);
            if (flash > 0.0F) {
                StarFx.bolt(sx, sy, cx, cy, module.color(), flash, (long) (time / 3.0F), 3);
            }
        }
    }

    /** 1 right after a module was installed, 0 one second later. */
    private float flash(StellarModule module) {
        Long at = flashAt.get(module);
        if (at == null) {
            return 0.0F;
        }
        float left = GearHologramRules.flash(Minecraft.getSystemTime() - at.longValue());
        if (left <= 0.0F) {
            flashAt.remove(module);
        }
        return left;
    }

    private void drawIcons() {
        if (icons.isEmpty()) {
            return;
        }
        ItemLight.gui();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        for (Icon icon : icons) {
            if (icon.stack != null && icon.stack.getItem() != null) {
                itemRender.renderItemIntoGUI(fontRendererObj, mc.getTextureManager(), icon.stack, icon.x, icon.y);
            }
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawForeground(ItemStack gear, int mouseX, int mouseY) {
        int tier = StellarGear.tier(gear);
        int tierColor = 0xFF000000 | StellarGear.tierColor(tier);
        String tierName = StellarGear.tierName(tier);
        int badgeW = fontRendererObj.getStringWidth(tierName) + 8;
        SccGui.rect(
            left + panelW - badgeW - 4,
            top + 2,
            left + panelW - 4,
            top + 14,
            mix(SccGui.HEADER_BOT, tierColor, 0.25F));
        fontRendererObj.drawString(tierName, left + panelW - badgeW, top + 4, tierColor, false);
        String title = StatCollector.translateToLocal("scc.module.ui.title") + " \u00b7 " + gear.getDisplayName();
        SccGui.fitted(fontRendererObj, title, left + 6, top + 4, panelW - badgeW - 18, SccGui.ACCENT);

        SccGui.fitted(
            fontRendererObj,
            StatCollector.translateToLocal("scc.module.ui.available"),
            leftX + 4,
            contentY + 4,
            leftW - 8,
            SccGui.ACCENT);
        GearEffect.Kind kind = ((StellarGearItem) gear.getItem()).kind();
        int index = 0;
        for (StellarModule module : StellarModule.of(kind)) {
            int rowY = availableRowY(index);
            if (rowY + ROW_AVAILABLE - 1 > contentY + contentH - 14) {
                break;
            }
            Item item = GearModules.item(module);
            int count = item == null ? 0 : GearInventory.count(mc.thePlayer.inventory.mainInventory, item);
            int have = GearModules.count(gear, module);
            int cap = module.cap(tier);
            boolean installable = canInstallFromWindow(gear, module, mc.thePlayer);
            int textColor = installable ? SccGui.TEXT : SccGui.MUTED;
            SccGui.fitted(fontRendererObj, module.title(), leftX + 23, rowY + 2, leftW - 27, textColor);
            String countText = "\u00d7" + count;
            String levelText = have > 0 ? StellarModule.roman(have) + "/" + StellarModule.roman(cap) : "";
            drawSmall(
                countText + (levelText.isEmpty() ? "" : "  " + levelText),
                leftX + 23,
                rowY + 12,
                count > 0 ? SccGui.TEXT : SccGui.MUTED,
                leftW - 27);
            index++;
        }

        List<StellarModule> installed = GearModules.installed(gear);
        int slots = GearModules.slots(gear);
        int[][] sockets = socketPositions();
        for (int i = 0; i < 6 && i < installed.size(); i++) {
            StellarModule module = installed.get(i);
            boolean on = GearModules.on(gear, module);
            String level = StellarModule.roman(GearModules.setting(gear, module));
            int sx = sockets[i][0];
            int sy = sockets[i][1];
            drawSmall(level, sx + 4, sy + 5, on ? 0xFF000000 | module.color() : 0xFF8D97AB, 18);
        }

        SccGui.fitted(
            fontRendererObj,
            StatCollector.translateToLocal("scc.module.ui.installed"),
            rightX + 4,
            contentY + 4,
            rightW - 8,
            SccGui.ACCENT);
        int rowH = installedRowHeight(installed.size());
        if (installed.isEmpty()) {
            fontRendererObj.drawSplitString(
                StatCollector.translateToLocal("scc.module.ui.nothing"),
                rightX + 4,
                contentY + 18,
                rightW - 8,
                SccGui.MUTED);
        } else {
            for (int i = 0; i < installed.size(); i++) {
                StellarModule module = installed.get(i);
                int rowY = installedRowY(i, rowH);
                if (rowY + rowH > contentY + contentH) {
                    break;
                }
                boolean on = GearModules.on(gear, module);
                int setting = GearModules.setting(gear, module);
                int cap = module.cap(tier);
                int color = on ? 0xFF000000 | module.color() : SccGui.MUTED;
                SccGui.fitted(
                    fontRendererObj,
                    module.title(),
                    rightX + 23,
                    rowY + 2,
                    rightW - 23 - 30,
                    on ? SccGui.TEXT : SccGui.MUTED);
                int barsX = rightX + 23;
                int barsY = rowY + Math.min(15, Math.max(13, rowH - 21));
                int barW = Math.max(5, Math.min(11, (rightW - 23 - 34) / Math.max(1, cap)));
                String levelText = StellarModule.roman(setting) + "/" + StellarModule.roman(cap);
                drawSmall(
                    levelText,
                    barsX + cap * barW + 2,
                    barsY + 1,
                    color,
                    Math.max(16, rightX + rightW - 28 - (barsX + cap * barW + 2)));
                String detail = ModuleInfo.effect(module, setting, gear) + "  \u00b7  "
                    + ModuleInfo.costText(module, setting);
                int textY = rowY + Math.max(23, rowH - 11);
                drawSmall(detail, rightX + 5, textY, on ? SccGui.TEXT : SccGui.MUTED, rightW - 12);
            }
        }

        int load = GearModules.load(gear);
        int budget = GearModules.budget(gear);
        String loadText = StatCollector.translateToLocalFormatted("scc.module.ui.load.bar", load, budget);
        String slotsText = StatCollector
            .translateToLocalFormatted("scc.module.ui.slots", GearModules.usedSlots(gear), slots);
        fontRendererObj.drawString(loadText, stageX + 1, barY, SccGui.TEXT, false);
        fontRendererObj.drawString(
            slotsText,
            stageX + stageW - fontRendererObj.getStringWidth(slotsText),
            barY,
            SccGui.MUTED,
            false);
        String freeText = StatCollector
            .translateToLocalFormatted("scc.module.ui.load.free", Math.max(0, budget - load));
        drawSmall(freeText, stageX + stageW - 1 - smallWidth(freeText), barY + 12, SccGui.ACCENT, stageW);

        String energy = StellarGear.fe(StellarGear.energy(gear)) + " / "
            + StellarGear.fe(StellarGear.capacity(gear))
            + " FE";
        int upkeep = ModuleInfo.upkeep(gear);
        if (upkeep > 0) {
            energy = energy + "  \u00b7  "
                + StatCollector.translateToLocalFormatted("scc.module.ui.upkeep", StellarGear.fe(upkeep));
        }
        drawSmall(
            energy,
            stageX + 4,
            stageY + stageH - 11,
            StellarGear.energy(gear) > 0 ? SccGui.GOOD : SccGui.BAD,
            stageW - 8);
    }

    private boolean canInstallFromWindow(ItemStack gear, StellarModule module, EntityPlayer player) {
        if (!GearModules.canInstall(gear, module)) {
            return false;
        }
        if (player != null && player.capabilities != null && player.capabilities.isCreativeMode) {
            return true;
        }
        Item item = GearModules.item(module);
        return item != null && GearInventory.count(player.inventory.mainInventory, item) > 0;
    }

    private void addIcon(StellarModule module, int x, int y) {
        Item item = GearModules.item(module);
        if (item != null) {
            icons.add(new Icon(new ItemStack(item), x, y));
        }
    }

    private void addIcon(StellarGearItem item, ItemStack stack, int x, int y) {
        if (item != null && stack != null) {
            icons.add(new Icon(stack.copy(), x, y));
        }
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        for (int i = icons.size() - 1; i >= 0; i--) {
            Icon icon = icons.get(i);
            if (icon.stack != null && icon.stack.getItem() != null
                && mouseX >= icon.x
                && mouseX < icon.x + 18
                && mouseY >= icon.y
                && mouseY < icon.y + 18) {
                return icon.stack.copy();
            }
        }
        return null;
    }

    private List<String> tooltipAt(int mouseX, int mouseY, ItemStack gear, EntityPlayer player) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (!hit.over(mouseX, mouseY)) {
                continue;
            }
            switch (hit.kind) {
                case HIT_INSTALL:
                    return availableTooltip(gear, player, hit.module);
                case HIT_ROW:
                    return installedTooltip(gear, hit.module);
                case HIT_TOGGLE:
                    return toggleTooltip(gear, hit.module);
                case HIT_LEVEL:
                    return levelTooltip(gear, hit.module, hit.value);
                case HIT_REMOVE:
                    return removeTooltip();
                case HIT_SOCKET:
                    return socketTooltip(gear, hit.module);
                case HIT_LOCKED:
                    return lockedTooltip(hit.value);
                case HIT_LOAD:
                    return loadTooltip(gear);
                default:
                    break;
            }
        }
        int cx = stageX + stageW / 2;
        int cy = stageY + stageH * 46 / 100;
        float radius = GearHologramRules.radius(stageW, stageH);
        if (Math.abs(mouseX - cx) < radius * 0.6F && Math.abs(mouseY - cy) < radius * 0.6F) {
            List<String> lines = new ArrayList<String>();
            lines.add(StellarGear.tierFormat(StellarGear.tier(gear)) + gear.getDisplayName());
            lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.module.ui.rotate"));
            return lines;
        }
        return null;
    }

    private List<String> availableTooltip(ItemStack gear, EntityPlayer player, StellarModule module) {
        List<String> lines = new ArrayList<String>();
        String color = StellarGear.tierFormat(module.forgeTier)
            .toString();
        lines.add(color + module.title());
        addDescription(lines, module.description());
        lines.add(
            EnumChatFormatting.DARK_AQUA + StatCollector.translateToLocalFormatted("scc.module.ui.load", module.load));
        int tier = StellarGear.tier(gear);
        int cap = module.cap(tier);
        int count = GearModules.count(gear, module);
        String problem = GearModules.installProblem(gear, module);
        if (problem == null) {
            int next = Math.max(1, Math.min(cap, Math.min(count + 1, module.max())));
            lines.add(
                EnumChatFormatting.WHITE + StatCollector.translateToLocalFormatted(
                    "scc.module.ui.next",
                    StellarModule.roman(next),
                    ModuleInfo.effect(module, next, gear),
                    ModuleInfo.costText(module, next)));
            int free = GearModules.budget(gear) - GearModules.load(gear);
            boolean fits = free >= module.load;
            lines.add(
                (fits ? EnumChatFormatting.DARK_AQUA : EnumChatFormatting.GOLD)
                    + StatCollector.translateToLocalFormatted(
                        fits ? "scc.module.ui.next.fits" : "scc.module.ui.next.off",
                        module.load,
                        Math.max(0, free)));
        }
        lines.add(
            EnumChatFormatting.DARK_AQUA + StatCollector.translateToLocalFormatted(
                "scc.module.ui.cap",
                StellarModule.roman(cap),
                StellarModule.roman(module.max())));
        if (problem != null) {
            lines.add(EnumChatFormatting.RED + StatCollector.translateToLocalFormatted(problem, module.title()));
        } else if (!canInstallFromWindow(gear, module, player)) {
            lines.add(EnumChatFormatting.RED + StatCollector.translateToLocal("scc.module.ui.none"));
        } else {
            lines.add(EnumChatFormatting.AQUA + StatCollector.translateToLocal("scc.module.ui.click.inv"));
        }
        return lines;
    }

    private List<String> installedTooltip(ItemStack gear, StellarModule module) {
        List<String> lines = new ArrayList<String>();
        int setting = GearModules.setting(gear, module);
        boolean on = GearModules.on(gear, module);
        String color = StellarGear.tierFormat(module.forgeTier)
            .toString();
        lines.add(color + module.title() + " " + StellarModule.roman(setting));
        addDescription(lines, module.description());
        lines.add(
            (on ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY)
                + StatCollector.translateToLocal(on ? "scc.module.ui.state.on" : "scc.module.ui.state.off"));
        lines.add(
            EnumChatFormatting.DARK_AQUA
                + StatCollector.translateToLocalFormatted("scc.module.ui.load.of", setting * module.load));
        return lines;
    }

    private List<String> socketTooltip(ItemStack gear, StellarModule module) {
        List<String> lines = new ArrayList<String>();
        int setting = GearModules.setting(gear, module);
        boolean on = GearModules.on(gear, module);
        String color = StellarGear.tierFormat(module.forgeTier)
            .toString();
        lines.add(color + module.title() + " " + StellarModule.roman(setting));
        addDescription(lines, module.description());
        lines.add(
            (on ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY)
                + StatCollector.translateToLocal(on ? "scc.module.ui.state.on" : "scc.module.ui.state.off"));
        lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.module.ui.socket.tip"));
        return lines;
    }

    private List<String> toggleTooltip(ItemStack gear, StellarModule module) {
        List<String> lines = new ArrayList<String>();
        boolean on = GearModules.on(gear, module);
        lines.add(
            EnumChatFormatting.GOLD
                + StatCollector.translateToLocal(on ? "scc.module.ui.toggle.off" : "scc.module.ui.toggle.on"));
        lines.add(
            EnumChatFormatting.GRAY + StatCollector
                .translateToLocalFormatted("scc.module.ui.load.of", GearModules.setting(gear, module) * module.load));
        return lines;
    }

    private List<String> levelTooltip(ItemStack gear, StellarModule module, int level) {
        List<String> lines = new ArrayList<String>();
        String color = StellarGear.tierFormat(module.forgeTier)
            .toString();
        lines.add(
            color + StatCollector
                .translateToLocalFormatted("scc.module.ui.level", module.title(), StellarModule.roman(level)));
        lines.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocalFormatted("scc.module.ui.load.of", level * module.load));
        int count = GearModules.count(gear, module);
        boolean on = GearModules.on(gear, module);
        if (level > count) {
            lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.module.ui.level.more"));
        } else if (on && level > GearModules.reachable(gear, module)) {
            lines.add(EnumChatFormatting.RED + StatCollector.translateToLocal("scc.module.ui.level.budget"));
        } else {
            lines.add(EnumChatFormatting.AQUA + StatCollector.translateToLocal("scc.module.ui.level.click"));
        }
        return lines;
    }

    private static List<String> removeTooltip() {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("scc.module.ui.remove"));
        lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.module.ui.remove.tip"));
        return lines;
    }

    private List<String> lockedTooltip(int slotIndex) {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.module.ui.locked"));
        int tier = Math.max(0, Math.min(StellarGear.MAX_TIER, slotIndex));
        lines.add(
            StellarGear.tierFormat(tier)
                + StatCollector.translateToLocalFormatted("scc.module.ui.locked.tip", StellarGear.tierName(tier)));
        return lines;
    }

    private List<String> loadTooltip(ItemStack gear) {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("scc.module.ui.load.title"));
        int budget = GearModules.budget(gear);
        lines.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocalFormatted("scc.module.ui.load.tip", budget, GearModules.slots(gear)));
        for (StellarModule module : GearModules.installed(gear)) {
            if (GearModules.on(gear, module)) {
                int setting = GearModules.setting(gear, module);
                lines.add(
                    EnumChatFormatting.AQUA + "  "
                        + (setting * module.load)
                        + "  "
                        + StellarGear.tierFormat(module.forgeTier)
                        + module.title()
                        + " "
                        + StellarModule.roman(setting));
            }
        }
        lines.add(
            EnumChatFormatting.DARK_AQUA + StatCollector.translateToLocalFormatted(
                "scc.module.ui.load.free.tip",
                Math.max(0, budget - GearModules.load(gear))));
        return lines;
    }

    private static void addDescription(List<String> lines, String description) {
        if (description == null || description.isEmpty() || description.startsWith("scc.")) {
            return;
        }
        for (String line : description.split("\\\\n|\n")) {
            lines.add(EnumChatFormatting.GRAY + line);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (!hit.over(mouseX, mouseY)) {
                continue;
            }
            if (mouseButton == 0) {
                switch (hit.kind) {
                    case HIT_INSTALL:
                        if (hit.value == 1) {
                            send(ModuleActionMessage.INSTALL, hit.module, 0);
                        }
                        return;
                    case HIT_TOGGLE:
                        send(ModuleActionMessage.TOGGLE, hit.module, 0);
                        return;
                    case HIT_LEVEL:
                        send(ModuleActionMessage.LEVEL, hit.module, hit.value);
                        return;
                    case HIT_REMOVE:
                        send(ModuleActionMessage.REMOVE, hit.module, 0);
                        return;
                    default:
                        break;
                }
            } else if (mouseButton == 1 && hit.kind == HIT_SOCKET && hit.module != null) {
                send(ModuleActionMessage.REMOVE, hit.module, 0);
                return;
            }
            return;
        }
        if (mouseButton == 0 && inside(mouseX, mouseY, stageX, stageY, stageW, stageH)) {
            dragging = true;
            dragFrom = mouseX;
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        if (dragging && button == 0) {
            dragYaw = GearHologramRules.drag(dragYaw, mouseX - dragFrom);
            dragFrom = mouseX;
            return;
        }
        super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        if (dragging && which == 0) {
            dragging = false;
            return;
        }
        super.mouseMovedOrUp(mouseX, mouseY, which);
    }

    private void send(int action, StellarModule module, int value) {
        ItemStack gear = stack();
        boolean changed = (action == ModuleActionMessage.TOGGLE || action == ModuleActionMessage.LEVEL)
            && GearModules.apply(gear, action, module, value);
        GearNetwork.sendModuleAction(where, action, module.ordinal(), value);
        if (action == ModuleActionMessage.LEVEL) {
            if (changed) {
                SccSounds.uiClick();
            } else {
                ModuleSounds.refused();
            }
        } else if (action == ModuleActionMessage.TOGGLE && !changed) {
            ModuleSounds.refused();
        }
    }

    /** Plays install/remove/toggle sounds when the synced gear shows the change, as the original did. */
    private void trackInstalls(ItemStack gear) {
        for (StellarModule module : StellarModule.values()) {
            int count = GearModules.count(gear, module);
            boolean on = count > 0 && GearModules.on(gear, module);
            Integer previousCount = lastCount.put(module, Integer.valueOf(count));
            Boolean previousOn = lastOn.put(module, Boolean.valueOf(on));
            if (seeded && previousCount != null) {
                if (count > previousCount.intValue()) {
                    ModuleSounds.install();
                    flashAt.put(module, Long.valueOf(Minecraft.getSystemTime()));
                } else if (count < previousCount.intValue()) {
                    ModuleSounds.remove();
                } else if (count > 0 && previousOn != null && previousOn.booleanValue() != on) {
                    ModuleSounds.toggle(on);
                }
            }
        }
        seeded = true;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (mc != null && (keyCode == 1 || keyCode == mc.gameSettings.keyBindInventory.getKeyCode())) {
            close();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void close() {
        if (mc != null) {
            mc.displayGuiScreen(parent);
        }
    }

    private static boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void drawToggle(int x, int y, boolean on, int rgb, boolean hover) {
        int track = on ? (hover ? 0xFF3A8FB5 : 0xFF2B6F8E) : (hover ? 0xFF3A4452 : 0xFF242C38);
        SccGui.rect(x + 1, y, x + 21, y + 10, track);
        SccGui.rect(x, y + 1, x + 22, y + 9, track);
        int knob = on ? x + 13 : x + 2;
        int knobColor = on ? 0xFFE8EDF5 : 0xFF8D97AB;
        SccGui.rect(knob, y + 2, knob + 7, y + 8, knobColor);
        SccGui.rect(knob + 1, y + 1, knob + 6, y + 9, knobColor);
    }

    static void hex(int cx, int cy, int radius, int fill, int edge) {
        int half = Math.round(radius * 0.866F);
        for (int row = -half; row <= half; row++) {
            int width = Math.round(radius - Math.abs(row) * 0.577F);
            boolean tip = Math.abs(row) == half;
            if ((fill >>> 24) != 0 && !tip) {
                SccGui.rect(cx - width + 1, cy + row, cx + width, cy + row + 1, fill);
            }
            if ((edge >>> 24) != 0) {
                if (tip) {
                    SccGui.rect(cx - width, cy + row, cx + width + 1, cy + row + 1, edge);
                } else {
                    SccGui.rect(cx - width, cy + row, cx - width + 1, cy + row + 1, edge);
                    SccGui.rect(cx + width, cy + row, cx + width + 1, cy + row + 1, edge);
                }
            }
        }
    }

    private void drawLock(int cx, int cy) {
        int color = 0xFF4A5364;
        SccGui.rect(cx - 3, cy - 1, cx + 4, cy + 4, color);
        SccGui.rect(cx - 2, cy - 4, cx - 1, cy - 1, color);
        SccGui.rect(cx + 2, cy - 4, cx + 3, cy - 1, color);
        SccGui.rect(cx - 2, cy - 5, cx + 3, cy - 4, color);
        SccGui.rect(cx, cy + 1, cx + 1, cy + 2, 0xFF10151E);
    }

    private int smallWidth(String text) {
        return Math.round(fontRendererObj.getStringWidth(text) * 0.75F);
    }

    private void drawSmall(String text, int x, int y, int color, int maxWidth) {
        if (text == null || text.isEmpty()) {
            return;
        }
        String shown = text;
        float scale = 0.75F;
        int width = smallWidth(shown);
        if (maxWidth > 0 && width > maxWidth) {
            scale = Math.max(0.5F, 0.75F * maxWidth / width);
            shown = fontRendererObj.trimStringToWidth(shown, (int) (maxWidth / scale));
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        fontRendererObj.drawString(shown, 0, 0, color, false);
        GL11.glPopMatrix();
    }

    private static int mix(int from, int to, float amount) {
        int rgb = SccGui.blend(from, to, amount);
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    private static final class Hit {

        final int x;
        final int y;
        final int w;
        final int h;
        final int kind;
        final StellarModule module;
        final int value;

        Hit(int x, int y, int w, int h, int kind, StellarModule module, int value) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.kind = kind;
            this.module = module;
            this.value = value;
        }

        boolean over(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        }
    }

    private static final class Icon {

        final ItemStack stack;
        final int x;
        final int y;

        Icon(ItemStack stack, int x, int y) {
            this.stack = stack;
            this.x = x;
            this.y = y;
        }
    }
}
