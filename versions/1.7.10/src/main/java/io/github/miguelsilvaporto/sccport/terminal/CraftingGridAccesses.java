/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Host resolution for crafting grids adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/TerminalAccess.java and WallCraftingTerminalBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

/** Builds the server side grid access for a crafting terminal block or terminal panel. */
public final class CraftingGridAccesses {

    private static final double USE_DISTANCE_SQ = 64.0D;

    private CraftingGridAccesses() {}

    public static CraftingGridAccess block(World world, int x, int y, int z) {
        return new BlockAccess(world, x, y, z);
    }

    /** {@code side >= 0} means a panel hosted on the cable at this position, on that side. */
    public static CraftingGridAccess panel(World world, int x, int y, int z, int side) {
        return side >= 0 ? new CablePanelAccess(world, x, y, z, side) : new StandalonePanelAccess(world, x, y, z);
    }

    private static boolean loadedTile(World world, int x, int y, int z) {
        return world != null && !world.isRemote && world.blockExists(x, y, z);
    }

    private static boolean closeEnough(EntityPlayer player, int x, int y, int z) {
        return player != null && player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= USE_DISTANCE_SQ;
    }

    private static final class BlockAccess implements CraftingGridAccess {

        private final World world;
        private final int x;
        private final int y;
        private final int z;

        private BlockAccess(World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private TileEntityCraftingTerminal tile() {
            if (!loadedTile(world, x, y, z)) {
                return null;
            }
            Block block = world.getBlock(x, y, z);
            if (!(block instanceof BlockCraftingTerminal)) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityCraftingTerminal ? (TileEntityCraftingTerminal) tile : null;
        }

        @Override
        public CraftingGridState gridState() {
            TileEntityCraftingTerminal tile = tile();
            return tile == null ? null : tile.gridState();
        }

        @Override
        public boolean playerCanUse(EntityPlayer player) {
            return closeEnough(player, x, y, z) && tile() != null;
        }

        @Override
        public void gridChanged() {
            TileEntityCraftingTerminal tile = tile();
            if (tile != null) {
                tile.markGridChanged();
            }
        }
    }

    private static final class StandalonePanelAccess implements CraftingGridAccess {

        private final World world;
        private final int x;
        private final int y;
        private final int z;

        private StandalonePanelAccess(World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private TileEntityTerminalPanel tile() {
            if (!loadedTile(world, x, y, z)) {
                return null;
            }
            Block block = world.getBlock(x, y, z);
            if (!(block instanceof BlockTerminalPanel) || !((BlockTerminalPanel) block).crafting()) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityTerminalPanel ? (TileEntityTerminalPanel) tile : null;
        }

        @Override
        public CraftingGridState gridState() {
            TileEntityTerminalPanel tile = tile();
            return tile == null ? null : tile.gridState();
        }

        @Override
        public boolean playerCanUse(EntityPlayer player) {
            TileEntityTerminalPanel tile = tile();
            return tile != null && tile.crafting() && closeEnough(player, x, y, z);
        }

        @Override
        public void gridChanged() {
            TileEntityTerminalPanel tile = tile();
            if (tile != null) {
                tile.markGridChanged();
            }
        }
    }

    private static final class CablePanelAccess implements CraftingGridAccess {

        private final World world;
        private final int x;
        private final int y;
        private final int z;
        private final int side;

        private CablePanelAccess(World world, int x, int y, int z, int side) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.side = side;
        }

        private TileEntityCable cable() {
            if (!loadedTile(world, x, y, z)) {
                return null;
            }
            Block block = world.getBlock(x, y, z);
            if (!(block instanceof BlockCable)) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityCable ? (TileEntityCable) tile : null;
        }

        private TerminalPanelState panel() {
            TileEntityCable cable = cable();
            if (cable == null) {
                return null;
            }
            TerminalPanelState state = cable.getPanel(side);
            return state != null && state.crafting() && state.gridState() != null ? state : null;
        }

        @Override
        public CraftingGridState gridState() {
            TerminalPanelState state = panel();
            return state == null ? null : state.gridState();
        }

        @Override
        public boolean playerCanUse(EntityPlayer player) {
            return panel() != null && closeEnough(player, x, y, z);
        }

        @Override
        public void gridChanged() {
            TileEntityCable cable = cable();
            if (cable != null && cable.getPanel(side) != null) {
                cable.markPartChanged();
            }
        }
    }
}
