/*
 * Part of Super Cool Calculator (Unofficial Port).
 * TESR of the Storage/Calculator Monitor panels hosted on a Network Cable. Several panels on
 * one cable are drawn independently, each following its own wall.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.terminal.MonitorAccess;
import io.github.miguelsilvaporto.sccport.terminal.MonitorCell;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.MonitorWalls;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

/** Draws the screens of monitor panels on a Network Cable. */
@SideOnly(Side.CLIENT)
public final class CableMonitorRenderer extends TileEntitySpecialRenderer {

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityCable)) {
            return;
        }
        TileEntityCable cable = (TileEntityCable) tile;
        World world = cable.getWorldObj();
        if (world == null) {
            return;
        }
        for (int side = 0; side < 6; side++) {
            TerminalPanelState panel = cable.getPanel(side);
            if (panel == null || !panel.monitor() || panel.craftingMonitor()) {
                continue;
            }
            MonitorKind kind = panel.monitorKind();
            if (kind == null) {
                continue;
            }
            MonitorCell cell = MonitorAccess.cellAt(world, cable.xCoord, cable.yCoord, cable.zCoord, side, kind);
            if (cell == null) {
                continue;
            }
            MonitorWalls.Wall wall = MonitorWalls.of(world, cell);
            if (wall != null && !wall.isMaster(cell)) {
                continue;
            }
            int facing = wall == null ? side : wall.facing();
            int width = wall == null ? 1 : wall.width();
            int height = wall == null ? 1 : wall.height();
            GL11.glPushMatrix();
            try {
                GL11.glTranslated(x, y, z);
                if (kind == MonitorKind.STORAGE) {
                    StorageMonitorRenderer.render(panel.monitorState(), facing, width, height, partialTicks, world);
                } else if (kind == MonitorKind.CALCULATOR) {
                    CalculatorMonitorRenderer
                        .render(panel.calculatorState(), facing, width, height, partialTicks, world);
                }
            } finally {
                GL11.glPopMatrix();
            }
        }
    }
}
