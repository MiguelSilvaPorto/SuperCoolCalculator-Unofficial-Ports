/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Calculator sampling and report lines adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CalculatorMonitorBlockEntity.java (sample, note, statusOf, line).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Builds the line format the Calculator Monitor window parses from the live network. */
final class MonitorCalculator {

    private MonitorCalculator() {}

    static String buildReport(World world, int x, int y, int z, CalculatorMonitorState state) {
        NetworkView view = world == null ? null : NetworkCache.view(world, x, y, z);
        if (view == null || state == null) {
            return "";
        }
        List<String> lines = new ArrayList<String>();
        Set<String> seen = new HashSet<String>();
        for (NetworkView.Site site : view.sites()) {
            int sx = site.x();
            int sy = site.y();
            int sz = site.z();
            if (!world.blockExists(sx, sy, sz)) {
                continue;
            }
            TileEntity tile = world.getTileEntity(sx, sy, sz);
            if (!(tile instanceof TileEntityTransferCalculator)) {
                continue;
            }
            TileEntityTransferCalculator calculator = (TileEntityTransferCalculator) tile;
            String key = sx + "," + sy + "," + sz;
            boolean busy = calculator.worker()
                .isActive() || "working".equals(
                    calculator.worker()
                        .status());
            MonitorLoads.Load load = state.loads()
                .note(key, busy);
            seen.add(key);
            String status = MonitorLoads.status(busy, load);
            Block block = world.getBlock(sx, sy, sz);
            String blockName = block == null ? ""
                : String.valueOf(
                    Block.blockRegistry.getNameForObject(block));
            SccTier tier = calculator.tier();
            String tierId = tier == null ? "basic" : tier.id();
            lines.add(
                blockName + "|"
                    + tierId
                    + "|"
                    + status
                    + "|"
                    + load.percent()
                    + "|0|0||"
                    + sx
                    + ","
                    + sy
                    + ","
                    + sz);
        }
        state.loads()
            .retain(seen);
        StringBuilder report = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                report.append('\n');
            }
            report.append(lines.get(i));
        }
        return report.toString();
    }
}
