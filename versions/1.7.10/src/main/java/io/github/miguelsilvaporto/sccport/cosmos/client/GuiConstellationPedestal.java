/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ConstellationPedestalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.List;

import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.ContainerConstellationPedestal;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosText;
import io.github.miguelsilvaporto.sccport.cosmos.OrbitRole;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public class GuiConstellationPedestal extends SccContainerScreen<ContainerConstellationPedestal> {

    private final ContainerConstellationPedestal pedestal;

    public GuiConstellationPedestal(ContainerConstellationPedestal container) {
        super(container);
        this.pedestal = container;
        this.xSize = 236;
        this.ySize = 214;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return CosmosText.tr("block.scc.constellation_pedestal", "Constellation Pedestal");
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        StarFx.stage(guiLeft + 6, guiTop + 18, 92, 106, frameRgb(), pedestal.x() * 31L + pedestal.z());
        drawSlotBackgrounds();
        drawRing();
        drawEffects();
    }

    private void drawSlotBackgrounds() {
        int[] ring = pedestal.ring();
        int open = pedestal.openSlots();
        java.util.List<Slot> slots = ((net.minecraft.inventory.Container) inventorySlots).inventorySlots;
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot == null) {
                continue;
            }
            if (i == 0) {
                SccGui.slotsAround(guiLeft + slot.xDisplayPosition, guiTop + slot.yDisplayPosition, 1, 1);
            } else if (i <= 6) {
                if (i - 1 < open) {
                    SccGui.slotsAround(guiLeft + slot.xDisplayPosition, guiTop + slot.yDisplayPosition, 1, 1);
                    if (ring != null && i - 1 < ring.length && ring[i - 1] >= 0) {
                        OrbitRole role = OrbitRole.byOrdinal(ring[i - 1]);
                        if (role != null) {
                            SccGui.rect(
                                guiLeft + slot.xDisplayPosition - 1,
                                guiTop + slot.yDisplayPosition - 1,
                                guiLeft + slot.xDisplayPosition + 1,
                                guiTop + slot.yDisplayPosition + 17,
                                role.color);
                        }
                    }
                }
            } else if (i == 7) {
                SccGui.slotsAround(
                    guiLeft + ContainerConstellationPedestal.INV_X,
                    guiTop + ContainerConstellationPedestal.INV_Y,
                    9,
                    3);
                SccGui.slotsAround(
                    guiLeft + ContainerConstellationPedestal.INV_X,
                    guiTop + ContainerConstellationPedestal.HOTBAR_Y,
                    9,
                    1);
            }
        }
    }

    private void drawRing() {
        int[] ring = pedestal.ring();
        int open = pedestal.openSlots();
        int cx = guiLeft + ContainerConstellationPedestal.CENTER_X;
        int cy = guiTop + ContainerConstellationPedestal.CENTER_Y;
        StarFx.glow(cx, cy, 10, 0xFF5FC9F8, pedestal.formation() == null ? 0.2F : 0.65F);
        int n = Math.max(4, Math.min(6, open));
        for (int i = 0; i < n; i++) {
            double angle = -Math.PI / 2.0D + i * 2.0D * Math.PI / n;
            int x = cx + (int) Math.round(Math.cos(angle) * ContainerConstellationPedestal.RING_RADIUS);
            int y = cy + (int) Math.round(Math.sin(angle) * ContainerConstellationPedestal.RING_RADIUS);
            OrbitRole role = ring != null && i < ring.length ? OrbitRole.byOrdinal(ring[i]) : null;
            boolean comboEdge = role != null && OrbitRole.inCombo(ring, i);
            int nextRole = ring != null && i < ring.length ? ring[i] : -1;
            int prevRole = ring != null && i < ring.length ? ring[(i + n - 1) % n] : -1;
            if (role != null && nextRole == prevRole && nextRole >= 0) {
                int x2 = cx + (int) Math
                    .round(Math.cos(angle + 2.0D * Math.PI / n) * ContainerConstellationPedestal.RING_RADIUS);
                int y2 = cy + (int) Math
                    .round(Math.sin(angle + 2.0D * Math.PI / n) * ContainerConstellationPedestal.RING_RADIUS);
                StarFx.px((x + x2) / 2, (y + y2) / 2, comboEdge ? 0xFFC979FF : role.color);
            }
            if (role != null) {
                StarFx.glow(x, y, 4, role.color, 0.55F);
            }
        }
    }

    private void drawEffects() {
        int x = guiLeft + 104;
        int y = guiTop + 20;
        int width = 126;
        int[] ring = pedestal.ring();
        ItemStack formation = pedestal.formation();
        if (formation == null) {
            y = wrapped(
                CosmosText.trf(
                    "scc.pedestal.empty",
                    "Put an Orbit Formation in the middle and up to %s satellites around it.",
                    Integer.valueOf(pedestal.openSlots())),
                x,
                y,
                width,
                SccGui.MUTED) + 6;
        } else {
            boolean any = false;
            for (OrbitRole role : OrbitRole.values()) {
                if (OrbitRole.power(ring, role) <= 0.0D) {
                    continue;
                }
                any = true;
                SccGui.rect(x, y + 2, x + 3, y + 5, role.color);
                y = wrapped(OrbitRole.detail(ring, role), x + 7, y, width - 7, SccGui.TEXT) + 2;
            }
            if (!any) {
                y = wrapped(CosmosText.tr("scc.pedestal.nosat", "No satellites yet"), x, y, width, SccGui.MUTED) + 4;
            }
            if (OrbitRole.full(ring)) {
                y = wrapped(
                    CosmosText.trf("scc.orbit.full", "Full formation: every role +%s%%", Integer.valueOf(20)),
                    x,
                    y,
                    width,
                    SccGui.WARN) + 2;
            }
            if (OrbitRole.combo(ring, OrbitRole.SHOOT, OrbitRole.LIGHT)) {
                y = wrapped(
                    CosmosText.tr("scc.orbit.combo.shoot_light", "Combo Gunner + Lantern"),
                    x,
                    y,
                    width,
                    0xFFC979FF) + 2;
            }
            if (OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD)) {
                y = wrapped(
                    CosmosText.tr("scc.orbit.combo.heal_shield", "Combo Healer + Shield"),
                    x,
                    y,
                    width,
                    0xFFC979FF) + 2;
            }
            int extra = 0;
            if (ring != null) {
                for (int i = pedestal.openSlots(); i < ring.length; i++) {
                    if (ring[i] >= 0) {
                        extra++;
                    }
                }
            }
            if (extra > 0) {
                y = wrapped(
                    CosmosText.trf(
                        "scc.pedestal.extra",
                        "%s more satellite(s) sit in slots this pedestal does not have - they keep working.",
                        Integer.valueOf(extra)),
                    x,
                    y,
                    width,
                    SccGui.WARN) + 2;
            }
            wrapped(
                CosmosText.trf(
                    "scc.pedestal.bonus",
                    "Same role next to each other: +%s%% each. All roles different (4 or more): +%s%%.",
                    Integer.valueOf(35),
                    Integer.valueOf(20)),
                x,
                y,
                width,
                SccGui.MUTED);
        }
        int hintY = guiTop + 132;
        if (pedestal.openSlots() < 5) {
            wrapped(
                CosmosText.tr(
                    "scc.pedestal.locked_i",
                    "Slots 5 and 6: right-click this pedestal with a Constellation Expansion I, then II."),
                x,
                hintY,
                width,
                SccGui.MUTED);
        } else if (pedestal.openSlots() < 6) {
            wrapped(
                CosmosText.tr(
                    "scc.pedestal.locked_ii",
                    "Slot 6: right-click this pedestal with a Constellation Expansion II."),
                x,
                hintY,
                width,
                SccGui.MUTED);
        }
    }

    private int wrapped(String text, int x, int y, int width, int color) {
        if (text == null || text.isEmpty()) {
            return y;
        }
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(20, width));
        for (String line : lines) {
            fontRendererObj.drawString(line, x, y, color);
            y += 10;
        }
        return y;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        if (mouseX < guiLeft + 6 || mouseX >= guiLeft + 98 || mouseY < guiTop + 18 || mouseY >= guiTop + 124) {
            return;
        }
        java.util.List<Slot> slots = ((net.minecraft.inventory.Container) inventorySlots).inventorySlots;
        for (int i = 1; i <= 6; i++) {
            Slot slot = slots.get(i);
            if (slot == null) {
                continue;
            }
            int sx = guiLeft + slot.xDisplayPosition;
            int sy = guiTop + slot.yDisplayPosition;
            if (mouseX >= sx && mouseX < sx + 16 && mouseY >= sy && mouseY < sy + 16) {
                if (pedestal.formation() == null) {
                    drawTooltip(
                        java.util.Collections.singletonList(
                            EnumChatFormatting.GRAY + CosmosText
                                .tr("scc.pedestal.slot.satellite", "Satellite (only with a formation in the middle)")),
                        mouseX,
                        mouseY);
                } else if (i - 1 >= pedestal.openSlots()) {
                    drawTooltip(
                        java.util.Collections.singletonList(
                            EnumChatFormatting.GRAY + CosmosText
                                .tr("scc.pedestal.slot.satellite", "Satellite (only with a formation in the middle)")),
                        mouseX,
                        mouseY);
                }
                return;
            }
        }
    }
}
