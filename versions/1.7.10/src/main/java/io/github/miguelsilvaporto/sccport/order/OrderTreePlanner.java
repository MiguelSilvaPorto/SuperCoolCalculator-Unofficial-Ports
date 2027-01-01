package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.forge.StarForgeTarget;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Plans with the player's fixed choices and builds the matching craft tree answer data. */
public final class OrderTreePlanner {

    private OrderTreePlanner() {}

    public static OrderTreeData planAndBuild(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        RecipeChoices choices) {
        return planAndBuild(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            choices);
    }

    /** Builds the tree with the network's free ghost-circuit machine types. */
    public static OrderTreeData planAndBuild(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices) {
        return planAndBuild(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT);
    }

    /** Tree without free ghost circuits, obeying the network's recipe rules. */
    public static OrderTreeData planAndBuild(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        RecipeChoices choices, RecipeRules rules) {
        return planAndBuild(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            seedStock,
            machineTools,
            Collections.<String>emptySet(),
            choices,
            rules);
    }

    /** Builds the tree obeying the network's recipe rules. */
    public static OrderTreeData planAndBuild(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, RecipeRules rules) {
        return planAndBuild(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            PlanEnvironment.DEFAULT,
            rules);
    }

    /** Builds the tree of the plan that an order would get with the machines of this network. */
    public static OrderTreeData planAndBuild(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment) {
        return planAndBuild(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            RecipeRules.EMPTY);
    }

    public static OrderTreeData planAndBuild(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules) {
        return planAndBuild(
            nonce,
            target,
            amount,
            liveStock,
            source,
            fluids,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            rules,
            null);
    }

    /** Builds the tree of the plan that an order would get with machines and recipe rules. */
    public static OrderTreeData planAndBuild(int nonce, ItemStack target, int amount, Map<ItemKey, Long> liveStock,
        RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment, RecipeRules rules,
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
        ItemKey targetKey = ItemKey.of(target);
        if (targetKey == null || source == null) {
            return OrderTreeData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED);
        }
        OrderTreeData real = planned(
            nonce,
            target,
            targetKey,
            amount,
            liveStock,
            source,
            fluids,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            rules,
            tags);
        if (real.getNoteKey() == null || !source.isReady()) {
            return real;
        }
        List<TaughtRecipe> forging = StarForgeTarget.recipes();
        if (forging.isEmpty() || hasForge(real.getRoot())) {
            return real;
        }
        // Without a Star Forge the tree would only say that no recipe is known: show what the forge would need.
        OrderTreeData withForge = planned(
            nonce,
            target,
            targetKey,
            amount,
            liveStock,
            new MachineRecipeSource(source, forging),
            fluids,
            seedStock,
            machineTools,
            freeCircuitTypes,
            choices,
            environment,
            rules,
            tags);
        return hasForge(withForge.getRoot())
            ? OrderTreeData.tree(nonce, targetKey, amount, withForge.getRoot(), OrderTreeBuilder.NOTE_FORGE)
            : real;
    }

    private static boolean hasForge(OrderTreeData.Node node) {
        if (node == null) {
            return false;
        }
        if (StarForgeTarget.TYPE.equals(node.getMachineType())) {
            return true;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            if (hasForge(child)) {
                return true;
            }
        }
        return false;
    }

    private static OrderTreeData planned(int nonce, ItemStack target, ItemKey targetKey, int amount,
        Map<ItemKey, Long> liveStock, RecipeSource source, FluidStore fluids, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, Set<String> freeCircuitTypes, RecipeChoices choices, PlanEnvironment environment,
        RecipeRules rules, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
        Map<ItemKey, Long> planning = OrderPlanning.planningStock(liveStock, targetKey);
        CraftPlan plan = CraftPlanner.plan(
            target,
            amount,
            planning,
            source,
            fluids == null ? FluidStore.empty() : fluids,
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            seedStock == null ? Collections.<ItemKey, Long>emptyMap() : seedStock,
            machineTools == null ? Collections.<ItemKey>emptySet() : machineTools,
            freeCircuitTypes == null ? Collections.<String>emptySet() : freeCircuitTypes,
            choices,
            environment,
            rules == null ? RecipeRules.EMPTY : rules,
            tags,
            null);
        return OrderTreeBuilder
            .build(nonce, target, amount, plan, planning, source, choices, rules == null ? RecipeRules.EMPTY : rules);
    }
}
