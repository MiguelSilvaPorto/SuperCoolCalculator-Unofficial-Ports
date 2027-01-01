/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One way for every block that orders by itself to plan with the machines of its network.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tag.NetworkTags;

/**
 * What a network can work with at this moment: its machines, the Star Forge, its crafters and all recipes for them.
 * Read once on the server thread; planning may then happen on any thread.
 */
public final class NetworkPlanner {

    private final RecipeSource source;
    private final Set<ItemKey> tools;
    private final Set<String> circuits;
    private final PlanEnvironment environment;
    private final NetworkTags tags;

    private NetworkPlanner(RecipeSource source, NetworkMachines.Info machines, PlanEnvironment environment,
        NetworkTags tags) {
        this.source = source;
        this.tools = new LinkedHashSet<ItemKey>(machines.heldTools());
        this.circuits = machines.selectableCircuitTypes();
        this.environment = environment;
        this.tags = tags;
    }

    /** Null while the recipes are not ready. */
    public static NetworkPlanner of(World world, NetworkView view) {
        RecipePreparer preparer = RecipePreparer.current();
        if (world == null || view == null || preparer == null || !preparer.isReady()) {
            return null;
        }
        NetworkMachines.Info machines = NetworkMachines.scan(world, view);
        return new NetworkPlanner(
            machines.source(preparer),
            machines,
            OrderServer.planEnvironment(world, view, machines),
            io.github.miguelsilvaporto.sccport.controller.ControllerRules.networkTags(world, view));
    }

    public RecipeSource source() {
        return source;
    }

    public CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, FluidStore fluids,
        Map<ItemKey, Long> seeds, RecipeChoices choices, RecipeRules rules) {
        return OrderPlanning.planCraft(
            target,
            (int) Math.min(Integer.MAX_VALUE, amount),
            stock,
            source,
            fluids,
            FluidOption.AUTO,
            seeds,
            tools,
            circuits,
            choices,
            environment,
            rules,
            tags,
            null);
    }
}
