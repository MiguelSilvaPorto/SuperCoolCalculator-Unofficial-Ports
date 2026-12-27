package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Static recipe-graph facts that depend only on the recipes: item dependency cycles and the
 * topological depth order (base items at depth 0). Nothing here depends on the items in storage.
 */
public final class RecipeAnalysis {

    private final int recipeCount;
    private final Map<ItemKey, Integer> depths;
    private final Set<ItemKey> cycleItems;
    private final List<ItemKey> depthOrder;

    RecipeAnalysis(int recipeCount, Map<ItemKey, Integer> depths, Set<ItemKey> cycleItems, List<ItemKey> depthOrder) {
        this.recipeCount = recipeCount;
        this.depths = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Integer>(depths));
        this.cycleItems = Collections.unmodifiableSet(new HashSet<ItemKey>(cycleItems));
        this.depthOrder = Collections.unmodifiableList(new ArrayList<ItemKey>(depthOrder));
    }

    static RecipeAnalysis empty(int recipeCount) {
        return new RecipeAnalysis(
            recipeCount,
            Collections.<ItemKey, Integer>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<ItemKey>emptyList());
    }

    public int getRecipeCount() {
        return recipeCount;
    }

    public int getItemCount() {
        return depths.size();
    }

    public boolean hasCycles() {
        return !cycleItems.isEmpty();
    }

    public Set<ItemKey> getCycleItems() {
        return cycleItems;
    }

    /** Depth of each item key, or -1 when the key is in or depends on a recipe cycle. */
    public Map<ItemKey, Integer> getDepths() {
        return depths;
    }

    /** Item keys sorted by depth (base materials first), with unresolved keys last. */
    public List<ItemKey> getDepthOrder() {
        return depthOrder;
    }

    static RecipeAnalysis compute(Map<ItemKey, List<CraftRecipe>> index, int recipeCount, ItemNames names) {
        Set<ItemKey> allKeys = new LinkedHashSet<ItemKey>();
        Map<ItemKey, Set<ItemKey>> dependencies = new LinkedHashMap<ItemKey, Set<ItemKey>>();
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : index.entrySet()) {
            ItemKey output = entry.getKey();
            if (!addKey(allKeys, output)) {
                continue;
            }
            Set<ItemKey> deps = new LinkedHashSet<ItemKey>();
            for (CraftRecipe recipe : entry.getValue()) {
                for (Ingredient ingredient : recipe.getIngredients()) {
                    for (ItemStack stack : ingredient.getAccepted()) {
                        try {
                            ItemKey key = ItemKey.of(stack);
                            if (key != null && addKey(allKeys, key)) {
                                deps.add(key);
                            }
                        } catch (Throwable ignored) {
                            // A single unencodable ingredient key must not take the analysis down.
                        }
                    }
                }
            }
            dependencies.put(output, deps);
        }

        Map<ItemKey, List<ItemKey>> graph = new LinkedHashMap<ItemKey, List<ItemKey>>();
        Map<ItemKey, List<ItemKey>> reverse = new LinkedHashMap<ItemKey, List<ItemKey>>();
        for (ItemKey key : allKeys) {
            graph.put(key, new ArrayList<ItemKey>());
            reverse.put(key, new ArrayList<ItemKey>());
        }
        for (Map.Entry<ItemKey, Set<ItemKey>> entry : dependencies.entrySet()) {
            for (ItemKey dep : entry.getValue()) {
                graph.get(entry.getKey())
                    .add(dep);
                reverse.get(dep)
                    .add(entry.getKey());
            }
        }

        Set<ItemKey> cycleItems = findCycleItems(allKeys, graph, reverse);
        Map<ItemKey, Integer> depths = computeDepths(allKeys, dependencies);
        Map<ItemKey, String> keyTexts = new HashMap<ItemKey, String>();
        for (ItemKey key : allKeys) {
            keyTexts.put(key, keyText(key, names));
        }

        List<ItemKey> order = new ArrayList<ItemKey>(allKeys);
        order.sort((first, second) -> {
            int firstDepth = depths.getOrDefault(first, Integer.valueOf(-1))
                .intValue();
            int secondDepth = depths.getOrDefault(second, Integer.valueOf(-1))
                .intValue();
            if (firstDepth != secondDepth) {
                if (firstDepth < 0) {
                    return 1;
                }
                if (secondDepth < 0) {
                    return -1;
                }
                return Integer.compare(firstDepth, secondDepth);
            }
            String firstText = keyTexts.get(first);
            String secondText = keyTexts.get(second);
            return (firstText == null ? "" : firstText).compareTo(secondText == null ? "" : secondText);
        });
        return new RecipeAnalysis(recipeCount, depths, cycleItems, order);
    }

    private static boolean addKey(Set<ItemKey> keys, ItemKey key) {
        if (key == null) {
            return false;
        }
        try {
            key.hashCode();
            keys.add(key);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Set<ItemKey> findCycleItems(Set<ItemKey> nodes, Map<ItemKey, List<ItemKey>> graph,
        Map<ItemKey, List<ItemKey>> reverse) {
        Set<ItemKey> visited = new HashSet<ItemKey>();
        List<ItemKey> finish = new ArrayList<ItemKey>();
        for (ItemKey node : nodes) {
            if (!visited.add(node)) {
                continue;
            }
            Deque<Frame> stack = new ArrayDeque<Frame>();
            stack.push(new Frame(node));
            while (!stack.isEmpty()) {
                Frame frame = stack.peek();
                List<ItemKey> outgoing = graph.get(frame.key);
                if (frame.index < outgoing.size()) {
                    ItemKey next = outgoing.get(frame.index++);
                    if (visited.add(next)) {
                        stack.push(new Frame(next));
                    }
                } else {
                    finish.add(frame.key);
                    stack.pop();
                }
            }
        }

        Set<ItemKey> cycles = new HashSet<ItemKey>();
        Set<ItemKey> visitedReverse = new HashSet<ItemKey>();
        for (int i = finish.size() - 1; i >= 0; i--) {
            ItemKey start = finish.get(i);
            if (!visitedReverse.add(start)) {
                continue;
            }
            List<ItemKey> component = new ArrayList<ItemKey>();
            Deque<ItemKey> stack = new ArrayDeque<ItemKey>();
            stack.push(start);
            while (!stack.isEmpty()) {
                ItemKey current = stack.pop();
                component.add(current);
                for (ItemKey next : reverse.get(current)) {
                    if (visitedReverse.add(next)) {
                        stack.push(next);
                    }
                }
            }
            boolean cycle = component.size() > 1;
            if (!cycle && component.size() == 1) {
                cycle = graph.get(component.get(0))
                    .contains(component.get(0));
            }
            if (cycle) {
                cycles.addAll(component);
            }
        }
        return cycles;
    }

    private static Map<ItemKey, Integer> computeDepths(Set<ItemKey> nodes, Map<ItemKey, Set<ItemKey>> dependencies) {
        Map<ItemKey, List<ItemKey>> dependents = new LinkedHashMap<ItemKey, List<ItemKey>>();
        for (ItemKey node : nodes) {
            dependents.put(node, new ArrayList<ItemKey>());
        }
        Map<ItemKey, Integer> pending = new HashMap<ItemKey, Integer>();
        Map<ItemKey, Integer> depths = new LinkedHashMap<ItemKey, Integer>();
        Map<ItemKey, Integer> maxChildDepth = new HashMap<ItemKey, Integer>();
        Deque<ItemKey> ready = new ArrayDeque<ItemKey>();
        for (ItemKey node : nodes) {
            Set<ItemKey> deps = dependencies.get(node);
            if (deps == null) {
                pending.put(node, Integer.valueOf(0));
                depths.put(node, Integer.valueOf(0));
                ready.add(node);
            } else {
                pending.put(node, Integer.valueOf(deps.size()));
                if (deps.isEmpty()) {
                    depths.put(node, Integer.valueOf(1));
                    ready.add(node);
                }
                for (ItemKey dep : deps) {
                    List<ItemKey> list = dependents.get(dep);
                    if (list != null) {
                        list.add(node);
                    }
                }
            }
        }
        while (!ready.isEmpty()) {
            ItemKey node = ready.poll();
            int depth = depths.get(node)
                .intValue();
            for (ItemKey dependent : dependents.get(node)) {
                Integer current = maxChildDepth.get(dependent);
                if (current == null || depth > current.intValue()) {
                    maxChildDepth.put(dependent, Integer.valueOf(depth));
                }
                int left = pending.get(dependent)
                    .intValue() - 1;
                pending.put(dependent, Integer.valueOf(left));
                if (left == 0) {
                    int dependentDepth = maxChildDepth.get(dependent) == null ? 1
                        : maxChildDepth.get(dependent)
                            .intValue() + 1;
                    depths.put(dependent, Integer.valueOf(dependentDepth));
                    ready.add(dependent);
                }
            }
        }
        for (ItemKey node : nodes) {
            if (!depths.containsKey(node)) {
                depths.put(node, Integer.valueOf(-1));
            }
        }
        return depths;
    }

    static String keyText(ItemKey key, ItemNames names) {
        if (key == null || key.getItem() == null) {
            return "";
        }
        String name;
        try {
            name = names.nameOf(key.getItem());
        } catch (Throwable ignored) {
            name = "";
        }
        StringBuilder builder = new StringBuilder(name == null ? "" : name);
        builder.append('\u0000')
            .append(key.getDamage())
            .append('\u0000');
        try {
            if (key.getTag() != null) {
                builder.append(RecipeSnapshot.hex(NbtCodec.encode(key.getTag())));
            }
        } catch (Throwable ignored) {
            // Keep the key sortable even if its NBT cannot be encoded; the recipe using it is
            // handled separately and this only affects tie-breaking in the analysis order.
            builder.append("invalid-nbt");
        }
        return builder.toString();
    }

    private static final class Frame {

        final ItemKey key;
        int index;

        Frame(ItemKey key) {
            this.key = key;
        }
    }
}
