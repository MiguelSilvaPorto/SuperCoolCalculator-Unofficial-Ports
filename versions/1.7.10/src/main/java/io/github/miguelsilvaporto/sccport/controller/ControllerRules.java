/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Finds the lead Calculator Controller of a network and exposes the network's recipe, standing
 * and timeout settings to planners and requesters. Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/RecipeRules.of(NetworkView) and CalculatorControllerBlockEntity.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Network-wide controller helpers shared by the controller window and the order paths. */
public final class ControllerRules {

    private ControllerRules() {}

    /** Same election as the bill: dimension and position decide the single lead controller. */
    public static TileEntityCalculatorController lead(World world, NetworkView view) {
        if (world == null || view == null) {
            return null;
        }
        List<ControllerElection.Node> nodes = new ArrayList<ControllerElection.Node>();
        Map<String, TileEntityCalculatorController> byLabel = new LinkedHashMap<String, TileEntityCalculatorController>();
        String dimensionName = world.provider == null ? "0"
            : world.provider.dimensionId + ":" + world.provider.getDimensionName();
        for (NetworkView.Site site : view.sites()) {
            TileEntity tile;
            try {
                if (!world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                tile = world.getTileEntity(site.x(), site.y(), site.z());
            } catch (Throwable ignored) {
                continue;
            }
            if (!(tile instanceof TileEntityCalculatorController)) {
                continue;
            }
            TileEntityCalculatorController controller = (TileEntityCalculatorController) tile;
            String label = controller.xCoord + "/" + controller.yCoord + "/" + controller.zCoord;
            if (byLabel.containsKey(label)) {
                continue;
            }
            byLabel.put(label, controller);
            nodes.add(
                new ControllerElection.Node(
                    dimensionName,
                    ControllerPos.pack(controller.xCoord, controller.yCoord, controller.zCoord),
                    label));
        }
        ControllerElection.Result result = ControllerElection.elect(nodes);
        ControllerElection.Node leader = result.leader();
        return leader == null ? null : byLabel.get(leader.label());
    }

    /** Copy of the lead controller's recipe rules, safe to carry to a worker thread. */
    public static RecipeRules recipeRules(World world, NetworkView view) {
        TileEntityCalculatorController controller = lead(world, view);
        return controller == null ? RecipeRules.EMPTY
            : controller.recipeRules()
                .copy();
    }

    /** The network order patience in seconds, 0 when default; see OrderTimeouts. */
    public static int orderTimeout(World world, NetworkView view) {
        TileEntityCalculatorController controller = lead(world, view);
        return controller == null ? 0 : controller.orderTimeoutSeconds();
    }

    /** Copy of the lead controller's network tags, safe to carry to a worker thread. */
    public static io.github.miguelsilvaporto.sccport.tag.NetworkTags networkTags(World world, NetworkView view) {
        TileEntityCalculatorController controller = lead(world, view);
        if (controller == null) {
            return null;
        }
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags = controller.networkTags();
        if (tags == null || tags.size() == 0) {
            return null;
        }
        return io.github.miguelsilvaporto.sccport.tag.NetworkTags.read(tags.write());
    }
}
