package io.github.miguelsilvaporto.sccport.wireless;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeCache;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting;
import io.github.miguelsilvaporto.sccport.order.NetworkBuilder;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Lets the network cook food that a player has never eaten, one piece at a time: nothing new is made while something
 * new still lies in storage, so a large store of ingredients is not turned into meals nobody asked for.
 */
final class FreshFoodCook {

    /** Ticks between two looks for one player. */
    private static final int EVERY = 1200;
    /** So many foods are really planned in one look. */
    private static final int PLANS = 8;

    private static final Map<EntityPlayerMP, Long> NEXT = new WeakHashMap<EntityPlayerMP, Long>();
    /** Foods that could not be made lately, for each player, so that the others get their turn. */
    private static final Map<EntityPlayerMP, Set<ItemKey>> FAILED = new WeakHashMap<EntityPlayerMP, Set<ItemKey>>();
    private static RecipeCache knownFor;
    private static List<ItemKey> foods = Collections.emptyList();

    private FreshFoodCook() {}

    static void tick(final EntityPlayerMP player, RestockAccess.Context context, RestockConfig config) {
        NetworkBuilder.tick();
        World world = context.antenna.getWorldObj();
        long now = world.getTotalWorldTime();
        Long next = NEXT.get(player);
        if (next != null && now < next.longValue() && next.longValue() - now <= EVERY) {
            return;
        }
        NEXT.put(player, Long.valueOf(now + EVERY));
        RecipePreparer preparer = RecipePreparer.current();
        RecipeCache cache = preparer == null || !preparer.isReady() ? null : preparer.getCache();
        if (cache == null || ControllerRules.lead(world, context.view) == null
            || !CrafterOrderRouting.hasWorkingCrafter(world, context.view)) {
            return;
        }
        Map<ItemKey, Long> stock = context.view.list();
        List<ItemKey> fresh = new ArrayList<ItemKey>();
        ItemFilter filter = RestockTicker.filterOf(config);
        for (ItemKey key : foods(cache)) {
            ItemStack stack = key.toStack(1);
            if (RestockTicker.allowed(stack, (ItemFood) stack.getItem(), filter, config.feedBad()) && FoodMemory.get()
                .neverEaten(player, stack)) {
                fresh.add(key);
            }
        }
        Set<ItemKey> coming = ProcessingOrders.activeTargets(world, WorldOrderHost.networkKeyOf(context.view))
            .keySet();
        for (ItemKey key : fresh) {
            if (stock.containsKey(key) || coming.contains(key)) {
                return;
            }
        }
        Set<ItemKey> failed = FAILED.get(player);
        if (failed == null) {
            failed = new HashSet<ItemKey>();
            FAILED.put(player, failed);
        }
        List<ItemKey> wanted = likeliest(fresh, failed, stock, cache, PLANS);
        if (wanted.isEmpty()) {
            // Everything was tried once; what is in storage may be different by now.
            failed.clear();
            return;
        }
        failed.addAll(wanted);
        NetworkBuilder.buildFirst(
            world,
            context.view,
            context.antenna.xCoord,
            context.antenna.yCoord,
            context.antenna.zCoord,
            wanted,
            "supply");
    }

    /** Every food that some recipe gives; read again only when the recipes changed. */
    private static List<ItemKey> foods(RecipeCache cache) {
        if (knownFor != cache) {
            List<ItemKey> found = new ArrayList<ItemKey>();
            for (ItemKey key : cache.outputKeys()) {
                if (key.getItem() instanceof ItemFood && !key.hasTag()) {
                    found.add(key);
                }
            }
            for (io.github.miguelsilvaporto.sccport.processing.TaughtRecipe recipe : io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource
                .furnaceRecipes()) {
                ItemKey key = recipe.output();
                if (key.getItem() instanceof ItemFood && !key.hasTag() && !found.contains(key)) {
                    found.add(key);
                }
            }
            foods = found;
            knownFor = cache;
        }
        return foods;
    }

    /** The foods of which most ingredients lie in storage, without those that failed before. */
    static List<ItemKey> likeliest(List<ItemKey> fresh, Set<ItemKey> failed, Map<ItemKey, Long> stock,
        io.github.miguelsilvaporto.sccport.craft.RecipeSource recipes, int most) {
        Set<Item> stored = new HashSet<Item>();
        for (ItemKey key : stock.keySet()) {
            stored.add(key.getItem());
        }
        final Map<ItemKey, Double> share = new HashMap<ItemKey, Double>();
        List<ItemKey> result = new ArrayList<ItemKey>();
        for (ItemKey key : fresh) {
            if (failed.contains(key)) {
                continue;
            }
            double best = 0.0D;
            for (CraftRecipe recipe : recipes.recipesFor(key)) {
                int have = 0;
                int all = 0;
                for (Ingredient ingredient : recipe.getIngredients()) {
                    all++;
                    for (ItemStack option : ingredient.getAccepted()) {
                        if (option != null && stored.contains(option.getItem())) {
                            have++;
                            break;
                        }
                    }
                }
                best = all == 0 ? best : Math.max(best, have / (double) all);
            }
            share.put(key, Double.valueOf(best));
            result.add(key);
        }
        Collections.sort(
            result,
            (first, second) -> share.get(second)
                .compareTo(share.get(first)));
        return new ArrayList<ItemKey>(result.subList(0, Math.min(most, result.size())));
    }
}
