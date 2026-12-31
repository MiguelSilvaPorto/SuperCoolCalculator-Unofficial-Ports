/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Planetarium window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/PlanetariumScreen.java. Reuses the port's GearPanel for gear switches.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.gear.GearPanel;
import io.github.miguelsilvaporto.sccport.cosmos.ContainerPlanetarium;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosText;
import io.github.miguelsilvaporto.sccport.cosmos.PlanetariumLayout;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;
import io.github.miguelsilvaporto.sccport.orbit.OrbitFormationItem;
import io.github.miguelsilvaporto.sccport.orbit.OrbitRole;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;

@SideOnly(Side.CLIENT)
public class GuiPlanetarium extends SccContainerScreen<ContainerPlanetarium> {

    private static final int LIST_X = 6;
    private static final int LIST_Y = 32;
    private static final int LIST_W = 112;
    private static final int ROW_H = 22;
    private static final int VISIBLE = 7;
    private static final int RIGHT_X = 124;
    private static final int RIGHT_Y = 32;
    private static final int RIGHT_W = 126;

    private final ContainerPlanetarium planetarium;
    private final GearPanel gearPanel = new GearPanel();
    private List<Integer> entries = new ArrayList<Integer>();
    private int selected;
    private int scroll;
    private SccButton formationToggle;
    private SccButton sitButton;
    private SccButton callButton;
    private long stageSeed;
    private List<String> gearTooltip;

    public GuiPlanetarium(ContainerPlanetarium container) {
        super(container);
        this.planetarium = container;
        this.xSize = 256;
        this.ySize = 214;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
        this.stageSeed = container.x() * 31L + container.z();
    }

    @Override
    protected String windowTitle() {
        return CosmosText.tr("block.scc.planetarium", "Planetarium");
    }

    @Override
    protected boolean starFrame() {
        return true;
    }

    @Override
    protected int frameRgb() {
        ItemStack stack = selectedStack();
        if (stack != null && StellarGear.isGear(stack)) {
            return StellarGear.tierColor(StellarGear.tier(stack));
        }
        return 0xFF5FC9F8;
    }

    private void refreshEntries() {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        entries = ContainerPlanetarium.entries(player);
        if (entries.isEmpty()) {
            selected = 0;
        } else {
            selected = Math.max(0, Math.min(entries.size() - 1, selected));
        }
        int max = Math.max(0, entries.size() - VISIBLE);
        scroll = Math.max(0, Math.min(max, scroll));
    }

    private ItemStack selectedStack() {
        if (entries == null || selected < 0 || selected >= entries.size()) {
            return null;
        }
        return ContainerPlanetarium.stackAt(
            Minecraft.getMinecraft().thePlayer,
            entries.get(selected)
                .intValue());
    }

    private static int energy(ItemStack stack) {
        return stack == null ? 0 : StellarGear.energy(stack);
    }

    private static int capacity(ItemStack stack) {
        return stack == null ? 1 : Math.max(1, StellarGear.capacity(stack));
    }

    private String energyText(ItemStack stack) {
        return SccGui.num(energy(stack)) + " / " + SccGui.num(capacity(stack)) + " FE";
    }

    @Override
    public void initGui() {
        super.initGui();
        clearButtons();
        formationToggle = addButton(
            new SccButton(CosmosText.tr("scc.planetarium.formation.toggle", "On/Off"), new Runnable() {

                @Override
                public void run() {
                    send(selected * 64 + ContainerPlanetarium.ACT_FORMATION);
                }
            }).bounds(guiLeft + RIGHT_X, guiTop + 146, 60, 13)
                .describe(
                    CosmosText.tr("scc.planetarium.formation", "Satellites in the ring:"),
                    null,
                    CosmosText.tr("scc.planetarium.formation.tip", "")));
        sitButton = addButton(new SccButton(CosmosText.tr("scc.planetarium.star.sit", "Sit/Follow"), new Runnable() {

            @Override
            public void run() {
                send(ContainerPlanetarium.STAR_SIT);
            }
        }).bounds(guiLeft + RIGHT_X, guiTop + 187, 60, 13)
            .describe(
                CosmosText.tr("scc.planetarium.star.sit", "Sit/Follow"),
                null,
                CosmosText.tr("scc.planetarium.star.sit.tip", "")));
        callButton = addButton(new SccButton(CosmosText.tr("scc.planetarium.star.call", "Call"), new Runnable() {

            @Override
            public void run() {
                send(ContainerPlanetarium.STAR_CALL);
            }
        }).bounds(guiLeft + RIGHT_X + 66, guiTop + 187, 60, 13)
            .describe(
                CosmosText.tr("scc.planetarium.star.call", "Call"),
                null,
                CosmosText.tr("scc.planetarium.star.call.tip", "")));
    }

    private void send(int encoded) {
        if (planetarium != null) {
            planetarium.sendAction(encoded);
        }
    }

    private void refreshButtons(ItemStack selectedStack, List<LittleStarEntity> stars) {
        boolean formation = selectedStack != null && selectedStack.getItem() instanceof OrbitFormationItem;
        formationToggle.hidden(!formation);
        formationToggle.selected(formation && OrbitFormationItem.on(selectedStack));
        boolean hasStars = stars != null && !stars.isEmpty();
        sitButton.hidden(!hasStars);
        callButton.hidden(!hasStars);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        gearTooltip = null;
        refreshEntries();
        ItemStack selectedStack = selectedStack();
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        List<LittleStarEntity> stars = ContainerPlanetarium.stars(player);
        refreshButtons(selectedStack, stars);
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        drawSummary(player);
        drawList(mouseX, mouseY);
        drawRightPanel(selectedStack, mouseX, mouseY);
        drawStars(stars);
    }

    private void drawSummary(EntityPlayer player) {
        long totalEnergy = 0L;
        long totalCapacity = 0L;
        if (player != null) {
            for (Integer index : entries) {
                ItemStack stack = ContainerPlanetarium.stackAt(player, index.intValue());
                totalEnergy += energy(stack);
                totalCapacity += capacity(stack);
            }
        }
        String text = CosmosText.trf(
            "scc.planetarium.total",
            "%s items - charge %s / %s FE",
            Integer.valueOf(entries.size()),
            SccGui.num(totalEnergy),
            SccGui.num(totalCapacity));
        TextFit.Fit fit = PlanetariumLayout.summary(ClientFont.width(fontRendererObj), text);
        ClientFont.draw(fontRendererObj, fit, guiLeft + 6, guiTop + 19, SccGui.MUTED, false);
    }

    private void drawList(int mouseX, int mouseY) {
        int x0 = guiLeft + LIST_X;
        int y0 = guiTop + LIST_Y;
        SccGui.inset(x0 - 2, y0 - 2, LIST_W + 4, VISIBLE * ROW_H + 4);
        if (entries.isEmpty()) {
            TextFit.Wrapped empty = PlanetariumLayout.empty(
                ClientFont.width(fontRendererObj),
                CosmosText.tr("scc.planetarium.empty", "You carry no Stellar Gear and no gadget with a charge."));
            int lineY = y0 + 4;
            for (String line : empty.lines) {
                fontRendererObj.drawString(line, x0 + 3, lineY, SccGui.MUTED, false);
                lineY += 10;
            }
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        int first = scroll;
        for (int row = 0; row < VISIBLE && first + row < entries.size(); row++) {
            int index = first + row;
            ItemStack stack = ContainerPlanetarium.stackAt(
                Minecraft.getMinecraft().thePlayer,
                entries.get(index)
                    .intValue());
            if (stack == null) {
                continue;
            }
            int y = y0 + row * ROW_H;
            boolean hover = mouseX >= x0 && mouseX < x0 + LIST_W && mouseY >= y && mouseY < y + ROW_H;
            if (hover) {
                SccGui.rect(x0, y, x0 + LIST_W, y + ROW_H, SccGui.ROW_HOVER);
            }
            if (index == selected) {
                SccGui.rect(x0, y, x0 + LIST_W, y + ROW_H, SccGui.ROW_SELECTED);
            }
            RenderItem.getInstance()
                .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x0 + 3, y + 3);
            String name = stack.getDisplayName();
            TextFit.Fit nameFit = PlanetariumLayout.listName(ClientFont.width(fontRendererObj), name);
            ClientFont.draw(fontRendererObj, nameFit, x0 + 23, y + 3, SccGui.TEXT, false);
            int en = energy(stack);
            int cap = capacity(stack);
            int barW = 86;
            int fill = (int) Math.max(0L, Math.min(barW, (long) barW * en / cap));
            SccGui.rect(x0 + 23, y + 14, x0 + 23 + barW, y + 17, SccGui.BAR_BG);
            int color = en <= 0 ? SccGui.BAD
                : (StellarGear.isGear(stack) ? StellarGear.tierColor(StellarGear.tier(stack)) : SccGui.ACCENT);
            if (fill > 0) {
                SccGui.rect(x0 + 23, y + 14, x0 + 23 + fill, y + 17, color);
            }
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (entries.size() > VISIBLE) {
            String footer = (scroll + 1) + "-" + Math.min(entries.size(), scroll + VISIBLE) + " / " + entries.size();
            SccGui.fittedRight(
                fontRendererObj,
                footer,
                x0 + LIST_W,
                y0 + VISIBLE * ROW_H + 12,
                LIST_W - 6,
                SccGui.MUTED);
        }
    }

    private void drawRightPanel(ItemStack stack, int mouseX, int mouseY) {
        int x = guiLeft + RIGHT_X;
        int y = guiTop + RIGHT_Y;
        StarFx.stage(x, y, RIGHT_W, 33, frameRgb(), stageSeed);
        // Orrery: golden sun plus two small orbiting planets.
        float time = StarFx.time();
        int cx = x + RIGHT_W / 2;
        int cy = y + 16;
        StarFx.glow(cx, cy, 8, 16762414, 0.6F);
        StarFx.disc(cx, cy, 3, StarFx.argb(16769658, 1.0F));
        for (int i = 0; i < 2; i++) {
            double angle = time * (i == 0 ? 0.05D : -0.035D) + i * 1.3D;
            int radius = i == 0 ? 22 : 38;
            int px = cx + (int) Math.round(Math.cos(angle) * radius);
            int py = cy + (int) Math.round(Math.sin(angle) * radius * 0.32D);
            int colour = i == 0 ? 0xFF6FD4FF : 0xFFFFB36E;
            StarFx.glow(px, py, 4, colour, 0.55F);
            StarFx.disc(px, py, 2, colour);
        }
        if (stack == null) {
            return;
        }
        int infoY = y + 40;
        TextFit.Fit nameFit = PlanetariumLayout.itemName(ClientFont.width(fontRendererObj), stack.getDisplayName());
        ClientFont.draw(fontRendererObj, nameFit, x, infoY, SccGui.TEXT, false);
        infoY += 12;
        String sub;
        if (StellarGear.isGear(stack)) {
            sub = StellarGear.tierName(StellarGear.tier(stack));
        } else if (stack.getItem() instanceof OrbitFormationItem) {
            sub = CosmosText.tr("scc.planetarium.formation", "Satellites in the ring:");
        } else {
            sub = CosmosText.tr("scc.planetarium.gadget", "Gadget");
        }
        TextFit.Fit subFit = PlanetariumLayout.info(ClientFont.width(fontRendererObj), sub);
        ClientFont.draw(fontRendererObj, subFit, x, infoY, SccGui.MUTED, false);
        infoY += 11;
        TextFit.Fit energyFit = PlanetariumLayout.info(ClientFont.width(fontRendererObj), energyText(stack));
        ClientFont.draw(fontRendererObj, energyFit, x, infoY, SccGui.ACCENT, false);
        infoY += 14;
        if (StellarGear.isGear(stack)) {
            final int selectedIndex = selected;
            gearPanel.layout(stack, x, infoY, RIGHT_W, new IntConsumer() {

                @Override
                public void accept(int action) {
                    send(selectedIndex * 64 + action);
                }
            });
            gearPanel.render(fontRendererObj, mouseX, mouseY);
            gearTooltip = gearPanel.tooltip(mouseX, mouseY);
        } else if (stack.getItem() instanceof OrbitFormationItem) {
            java.util.List<Integer> ring = OrbitFormationItem.ring(stack);
            float[] power = OrbitRole.power(ring);
            int lineY = infoY;
            boolean any = false;
            for (OrbitRole role : OrbitRole.values()) {
                if (power[role.ordinal()] <= 0.0F) {
                    continue;
                }
                if (lineY + 8 > guiTop + PlanetariumLayout.ROLE_BOTTOM) {
                    break;
                }
                any = true;
                SccGui.rect(x + 4, lineY + 2, x + 8, lineY + 6, role.color);
                TextFit.Fit roleFit = PlanetariumLayout
                    .roleTitle(ClientFont.width(fontRendererObj), role.title());
                ClientFont.draw(fontRendererObj, roleFit, x + 12, lineY, SccGui.TEXT, false);
                lineY += PlanetariumLayout.ROLE_STEP;
            }
            if (!any) {
                drawWrapped(CosmosText.tr("scc.orbit.empty", "No satellites yet"), x, infoY, RIGHT_W, SccGui.MUTED, 0);
            }
        } else {
            drawWrapped(
                CosmosText.tr("scc.planetarium.noswitch", "Nothing to switch - this gadget only shows its charge."),
                x,
                infoY,
                RIGHT_W,
                SccGui.MUTED,
                8);
        }
    }

    private int drawWrapped(String text, int x, int y, int width, int color, int indent) {
        if (text == null || text.isEmpty()) {
            return y;
        }
        int wrapWidth = Math.max(20, width - indent);
        TextFit.Wrapped wrapped = TextFit.wrap(text, wrapWidth, 16, ClientFont.width(fontRendererObj));
        for (int i = 0; i < wrapped.lines.size(); i++) {
            int px = i == 0 ? x : x + indent;
            fontRendererObj.drawString(wrapped.lines.get(i), px, y, color, false);
            y += 10;
        }
        return y;
    }

    private void drawStars(List<LittleStarEntity> stars) {
        int y = guiTop + 174;
        if (stars == null || stars.isEmpty()) {
            TextFit.Fit fit = PlanetariumLayout.stars(
                ClientFont.width(fontRendererObj),
                CosmosText.tr("scc.planetarium.stars.none", "No Little Star of yours nearby"));
            ClientFont.draw(fontRendererObj, fit, guiLeft + 6, y, SccGui.MUTED, false);
            return;
        }
        int sitting = 0;
        for (LittleStarEntity star : stars) {
            if (star.sitting()) {
                sitting++;
            }
        }
        String text = CosmosText.trf(
            "scc.planetarium.stars",
            "Little Stars: %s (%s following, %s sitting)",
            Integer.valueOf(stars.size()),
            Integer.valueOf(stars.size() - sitting),
            Integer.valueOf(sitting));
        TextFit.Fit fit = PlanetariumLayout.stars(ClientFont.width(fontRendererObj), text);
        ClientFont.draw(fontRendererObj, fit, guiLeft + 6, y, SccGui.ACCENT, false);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        refreshEntries();
        int x0 = guiLeft + LIST_X;
        int y0 = guiTop + LIST_Y;
        if (mouseButton == 0 && mouseX >= x0 && mouseX < x0 + LIST_W && mouseY >= y0 && mouseY < y0 + VISIBLE * ROW_H) {
            int row = (mouseY - y0) / ROW_H;
            int index = scroll + row;
            if (index >= 0 && index < entries.size()) {
                selected = index;
                return;
            }
        }
        ItemStack selected = selectedStack();
        if (mouseButton == 0 && selected != null && StellarGear.isGear(selected) && gearPanel.click(mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && entries != null) {
            int max = Math.max(0, entries.size() - VISIBLE);
            scroll = Math.max(0, Math.min(max, scroll + (wheel > 0 ? -1 : 1)));
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        if (gearTooltip != null && !gearTooltip.isEmpty()) {
            drawTooltip(gearTooltip, mouseX, mouseY);
        }
    }
}
