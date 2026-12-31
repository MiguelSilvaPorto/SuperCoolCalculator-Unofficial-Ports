package io.github.miguelsilvaporto.sccport.tier.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.tileentity.TileEntity;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/** Small side tab for per-machine tier upgrades. */
@SideOnly(Side.CLIENT)
public class MachineTierTab {

    private static final int TAB_W = 20;
    private static final int TAB_H = 22;

    private final int x;
    private final int y;
    private final int z;
    private boolean expanded;

    public MachineTierTab(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void toggle() {
        expanded = !expanded;
    }

    public List<SccTier> targets() {
        List<SccTier> out = new ArrayList<SccTier>();
        TileEntity tile = Minecraft.getMinecraft().theWorld == null ? null
            : Minecraft.getMinecraft().theWorld.getTileEntity(x, y, z);
        if (tile == null) {
            return out;
        }
        net.minecraft.block.Block block = tile.getBlockType();
        if (!(block instanceof Upgradable)) {
            return out;
        }
        Upgradable up = (Upgradable) block;
        SccTier now = up.tier();
        if (now == null) {
            return out;
        }
        for (SccTier t : SccTier.values()) {
            if (t.ordinal() > now.ordinal() && up.upgradedBlock(t) != null) {
                out.add(t);
            }
        }
        return out;
    }

    public void draw(Gui gui, FontRenderer font, int guiLeft, int guiTop, int mouseX, int mouseY) {
        List<SccTier> targets = targets();
        if (targets.isEmpty()) {
            return;
        }
        int tabX = guiLeft - TAB_W + 4;
        int tabY = guiTop + 16;
        Gui.drawRect(tabX, tabY, tabX + TAB_W, tabY + TAB_H, 0xC0182028);
        font.drawString("U", tabX + 7, tabY + 7, 0xFFFFFF);
        if (!expanded) {
            return;
        }
        int panelW = 120;
        int rowH = 14;
        int panelH = 16 + targets.size() * rowH;
        int px = tabX - panelW - 2;
        int py = tabY;
        Gui.drawRect(px, py, px + panelW, py + panelH, 0xE0182028);
        font.drawString(I18n.format("scc.gui.machinetier.title"), px + 4, py + 4, 0xFFFFFF);
        for (int i = 0; i < targets.size(); i++) {
            SccTier t = targets.get(i);
            int ry = py + 14 + i * rowH;
            boolean hover = mouseX >= px && mouseX < px + panelW && mouseY >= ry && mouseY < ry + rowH;
            Gui.drawRect(px + 2, ry, px + panelW - 2, ry + rowH - 2, hover ? 0x80505070 : 0x40303040);
            String name = I18n.format("scc.tier." + t.id());
            font.drawString(name, px + 4, ry + 2, 0xE0E0E0);
        }
    }

    public boolean mouseClicked(int guiLeft, int guiTop, int mouseX, int mouseY, int button) {
        List<SccTier> targets = targets();
        if (targets.isEmpty()) {
            return false;
        }
        int tabX = guiLeft - TAB_W + 4;
        int tabY = guiTop + 16;
        if (mouseX >= tabX && mouseX < tabX + TAB_W && mouseY >= tabY && mouseY < tabY + TAB_H) {
            toggle();
            return true;
        }
        if (!expanded) {
            return false;
        }
        int panelW = 120;
        int rowH = 14;
        int px = tabX - panelW - 2;
        int py = tabY;
        for (int i = 0; i < targets.size(); i++) {
            int ry = py + 14 + i * rowH;
            if (mouseX >= px && mouseX < px + panelW && mouseY >= ry && mouseY < ry + rowH) {
                SccTier t = targets.get(i);
                ModNetwork.sendMachineTierUpgrade(x, y, z, t.ordinal());
                return true;
            }
        }
        if (mouseX >= px && mouseX < px + panelW && mouseY >= py && mouseY < py + 16 + targets.size() * rowH) {
            return true;
        }
        return false;
    }
}
