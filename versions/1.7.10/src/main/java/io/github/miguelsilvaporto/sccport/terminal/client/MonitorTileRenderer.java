/*
 * Part of Super Cool Calculator (Unofficial Port).
 * TESR of standalone Storage/Calculator Monitors. Crafting Monitor faces are left to the task
 * that owns its job list; the shared drawing helpers are in {@link MonitorDraw}.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.MonitorAccess;
import io.github.miguelsilvaporto.sccport.terminal.MonitorCell;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.MonitorWalls;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityMonitor;

/** Draws the screen of a standalone Storage or Calculator Monitor. */
@SideOnly(Side.CLIENT)
public final class MonitorTileRenderer extends TileEntitySpecialRenderer {

    private final MonitorTextRenderer jobs = new MonitorTextRenderer();

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityMonitor)) {
            return;
        }
        TileEntityMonitor monitor = (TileEntityMonitor) tile;
        if (monitor.craftingMonitor()) {
            jobs.renderTileEntityAt(tile, x, y, z, partialTicks);
            return;
        }
        World world = monitor.getWorldObj();
        if (world == null) {
            return;
        }
        MonitorCell cell = MonitorAccess.cellAt(world, monitor.xCoord, monitor.yCoord, monitor.zCoord, -1);
        if (cell == null) {
            return;
        }
        MonitorWalls.Wall wall = MonitorWalls.of(world, cell);
        if (wall != null && !wall.isMaster(cell)) {
            return;
        }
        int facing = wall == null ? cell.facing() : wall.facing();
        int width = wall == null ? 1 : wall.width();
        int height = wall == null ? 1 : wall.height();
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            if (monitor.monitorKind() == MonitorKind.STORAGE) {
                StorageMonitorRenderer.render(monitor.monitorState(), facing, width, height, partialTicks, world);
            } else if (monitor.monitorKind() == MonitorKind.CALCULATOR) {
                CalculatorMonitorRenderer.render(monitor.calculatorState(), facing, width, height, partialTicks, world);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }
}
