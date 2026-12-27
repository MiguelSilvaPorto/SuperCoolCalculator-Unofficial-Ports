package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Adapter that turns the live world into the upgrade engine's narrow {@link UpgradeWorld} and
 * lists upgrade candidates through {@link ControllerHooks#tierAt}. Until the tier package is
 * joined and registers a {@link ControllerHooks.TierAccess}, no block is reported as tiered.
 */
public final class ControllerWorldAdapter implements UpgradeWorld {

    private final TileEntityCalculatorController controller;

    public ControllerWorldAdapter(TileEntityCalculatorController controller) {
        this.controller = controller;
    }

    private World world() {
        return controller == null ? null : controller.getWorldObj();
    }

    @Override
    public SiteState probe(UpgradeSite site) {
        World world = world();
        if (world == null || site == null) {
            return SiteState.missing();
        }
        ControllerPos.Ref ref = ControllerPos.parse(site.key());
        if (ref == null) {
            return SiteState.missing();
        }
        if (world.provider == null || ref.dimension != world.provider.dimensionId) {
            return SiteState.unloaded();
        }
        if (!world.blockExists(ref.x, ref.y, ref.z)) {
            return SiteState.unloaded();
        }
        Block block = world.getBlock(ref.x, ref.y, ref.z);
        if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
            return SiteState.missing();
        }
        ControllerTier tier = ControllerHooks.tierAt(world, ref.x, ref.y, ref.z, ref.side);
        return SiteState.present(tier);
    }

    @Override
    public SwapResult tryUpgrade(UpgradeSite site, ControllerTier to) {
        World world = world();
        if (world == null || site == null || to == null) {
            return SwapResult.REFUSED;
        }
        ControllerPos.Ref ref = ControllerPos.parse(site.key());
        if (ref == null) {
            return SwapResult.VANISHED;
        }
        if (world.provider == null || ref.dimension != world.provider.dimensionId
            || !world.blockExists(ref.x, ref.y, ref.z)) {
            return SwapResult.UNLOADED;
        }
        Block block = world.getBlock(ref.x, ref.y, ref.z);
        if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
            return SwapResult.VANISHED;
        }
        ControllerTier current = ControllerHooks.tierAt(world, ref.x, ref.y, ref.z, ref.side);
        if (current == null || current.ordinal() >= to.ordinal()) {
            return SwapResult.REFUSED;
        }
        boolean changed;
        try {
            changed = ControllerHooks.upgrade(world, ref.x, ref.y, ref.z, ref.side, to);
        } catch (Throwable ignored) {
            changed = false;
        }
        if (!changed) {
            block = world.getBlock(ref.x, ref.y, ref.z);
            if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
                return SwapResult.VANISHED;
            }
            return SwapResult.REFUSED;
        }
        NetworkCache.invalidate(world);
        return SwapResult.CHANGED;
    }

    /** All blocks below {@code target} in a scanned network, ready for {@link UpgradePlan}. */
    public static List<UpgradeSite> candidates(TileEntityCalculatorController controller, NetworkView view,
        ControllerTier target) {
        List<UpgradeSite> result = new ArrayList<UpgradeSite>();
        World world = controller == null ? null : controller.getWorldObj();
        if (world == null || view == null || target == null || target == ControllerTier.BASIC) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<String>();
        for (NetworkView.Site site : view.sites()) {
            Block block = world.getBlock(site.x(), site.y(), site.z());
            if (block == null) {
                continue;
            }
            TileEntity tile = null;
            try {
                tile = world.getTileEntity(site.x(), site.y(), site.z());
            } catch (Throwable ignored) {
                tile = null;
            }
            addCandidate(controller, world, site, -1, target, block, seen, result);
            if (tile instanceof TileEntityCable) {
                TileEntityCable cable = (TileEntityCable) tile;
                for (int side = 0; side < 6; side++) {
                    if (cable.getPart(side) != null) {
                        addCandidate(controller, world, site, side, target, block, seen, result);
                    }
                }
            }
        }
        return result;
    }

    private static void addCandidate(TileEntityCalculatorController controller, World world, NetworkView.Site site,
        int side, ControllerTier target, Block block, Set<String> seen, List<UpgradeSite> result) {
        ControllerTier from = ControllerHooks.tierAt(world, site.x(), site.y(), site.z(), side);
        if (from == null || from.ordinal() >= target.ordinal()) {
            return;
        }
        String key = ControllerPos.key(world, site.x(), site.y(), site.z(), side);
        if (!seen.add(key)) {
            return;
        }
        double dx = site.x() - controller.xCoord;
        double dy = site.y() - controller.yCoord;
        double dz = site.z() - controller.zCoord;
        double distance = dx * dx + dy * dy + dz * dz;
        UpgradeGroup group = ControllerHooks.groupOf(world, site.x(), site.y(), site.z(), side);
        String blockId = block.getUnlocalizedName();
        result.add(new UpgradeSite(key, group, from, distance, blockId));
    }
}
