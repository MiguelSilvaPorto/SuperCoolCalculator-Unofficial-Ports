/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Monitor access for standalone blocks and cable panels adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/SccParts.java, MonitorWalls.java and StorageMonitorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

/** Finds monitor cells and their state in the world without ever loading a chunk. */
public final class MonitorAccess {

    /** ForgeDirection order: down, up, north, south, west, east. */
    public static final int[] OFFSET_X = { 0, 0, 0, 0, -1, 1 };
    public static final int[] OFFSET_Y = { -1, 1, 0, 0, 0, 0 };
    public static final int[] OFFSET_Z = { 0, 0, -1, 1, 0, 0 };

    private MonitorAccess() {}

    public static int offsetX(int facing) {
        return facing >= 0 && facing < 6 ? OFFSET_X[facing] : 0;
    }

    public static int offsetY(int facing) {
        return facing >= 0 && facing < 6 ? OFFSET_Y[facing] : 0;
    }

    public static int offsetZ(int facing) {
        return facing >= 0 && facing < 6 ? OFFSET_Z[facing] : 0;
    }

    /**
     * The monitor at a position and host side, or null when the chunk is not loaded, there is no
     * monitor there, or its kind does not match {@code expected}. {@code side == -1} means a
     * standalone monitor block; 0..5 means a cable panel on that side.
     */
    public static MonitorCell cellAt(World world, int x, int y, int z, int side, MonitorKind expected) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        if (side < 0) {
            Block block = world.getBlock(x, y, z);
            if (!(block instanceof BlockMonitor)) {
                return null;
            }
            MonitorKind kind = ((BlockMonitor) block).monitorKind();
            if (expected != null && kind != expected) {
                return null;
            }
            return new MonitorCell(x, y, z, -1, kind, BlockMonitor.facingOf(world.getBlockMetadata(x, y, z)));
        }
        if (side > 5) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityCable)) {
            return null;
        }
        TerminalPanelState panel = ((TileEntityCable) tile).getPanel(side);
        if (panel == null || !panel.monitor()) {
            return null;
        }
        MonitorKind kind = MonitorKind.byPanelKind(panel.kind());
        if (kind == null || expected != null && kind != expected) {
            return null;
        }
        return new MonitorCell(x, y, z, side, kind, side);
    }

    /** Same as {@link #cellAt(World, int, int, int, int, MonitorKind)} without a kind filter. */
    public static MonitorCell cellAt(World world, int x, int y, int z, int side) {
        return cellAt(world, x, y, z, side, null);
    }

    /**
     * Finds the monitor of {@code kind} at a position facing {@code facing}, either as a cable
     * panel on that side or as a standalone block with that facing. Used by wall neighbours.
     */
    public static MonitorCell cellFacing(World world, int x, int y, int z, int facing, MonitorKind kind) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        MonitorCell panel = cellAt(world, x, y, z, facing, kind);
        if (panel != null) {
            return panel;
        }
        return cellAt(world, x, y, z, -1, kind);
    }

    public static TileEntityMonitor monitorTile(World world, MonitorCell cell) {
        if (world == null || cell == null || cell.panel() || !world.blockExists(cell.x(), cell.y(), cell.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(cell.x(), cell.y(), cell.z());
        return tile instanceof TileEntityMonitor ? (TileEntityMonitor) tile : null;
    }

    public static StorageMonitorState storageState(World world, MonitorCell cell) {
        if (world == null || cell == null || cell.kind() != MonitorKind.STORAGE
            || !world.blockExists(cell.x(), cell.y(), cell.z())) {
            return null;
        }
        if (cell.panel()) {
            TileEntity tile = world.getTileEntity(cell.x(), cell.y(), cell.z());
            if (!(tile instanceof TileEntityCable)) {
                return null;
            }
            TerminalPanelState panel = ((TileEntityCable) tile).getPanel(cell.side());
            return panel != null && panel.storageMonitor() ? panel.monitorState() : null;
        }
        TileEntityMonitor monitor = monitorTile(world, cell);
        return monitor != null && monitor.monitorKind() == MonitorKind.STORAGE ? monitor.monitorState() : null;
    }

    public static CalculatorMonitorState calculatorState(World world, MonitorCell cell) {
        if (world == null || cell == null || cell.kind() != MonitorKind.CALCULATOR
            || !world.blockExists(cell.x(), cell.y(), cell.z())) {
            return null;
        }
        if (cell.panel()) {
            TileEntity tile = world.getTileEntity(cell.x(), cell.y(), cell.z());
            if (!(tile instanceof TileEntityCable)) {
                return null;
            }
            TerminalPanelState panel = ((TileEntityCable) tile).getPanel(cell.side());
            return panel != null && panel.calculatorMonitor() ? panel.calculatorState() : null;
        }
        TileEntityMonitor monitor = monitorTile(world, cell);
        return monitor != null && monitor.monitorKind() == MonitorKind.CALCULATOR ? monitor.calculatorState() : null;
    }

    /** State whose wall settings are merged for the cell, or null when the kind has none yet. */
    public static MonitorWalls.Shared sharedState(World world, MonitorCell cell) {
        if (cell == null) {
            return null;
        }
        if (cell.kind() == MonitorKind.STORAGE) {
            return storageState(world, cell);
        }
        if (cell.kind() == MonitorKind.CALCULATOR) {
            return calculatorState(world, cell);
        }
        return null;
    }

    /** Marks the tile entity that hosts the cell dirty so it is saved. */
    public static void markDirty(World world, MonitorCell cell) {
        if (world == null || cell == null || !world.blockExists(cell.x(), cell.y(), cell.z())) {
            return;
        }
        TileEntity tile = world.getTileEntity(cell.x(), cell.y(), cell.z());
        if (tile != null) {
            tile.markDirty();
        }
    }

    /** Returns the master cell of the wall containing this cell, or null when there is none. */
    public static MonitorCell masterCell(World world, int x, int y, int z, int side) {
        MonitorCell cell = cellAt(world, x, y, z, side);
        if (cell == null) {
            return null;
        }
        MonitorWalls.Wall wall = MonitorWalls.of(world, cell);
        return wall == null ? cell : wall.masterCell();
    }
}
