/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side service of per-player fixed recipe and ingredient choices, stored in the overworld
 * saved data like recent orders. Pruning on recipe cache changes removes choices whose recipe no
 * longer exists and tells the player.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

import cpw.mods.fml.common.FMLCommonHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Server side service of the per-player fixed choices. */
public final class OrderChoices {

    private OrderChoices() {}

    private static World overworld(EntityPlayerMP player) {
        try {
            MinecraftServer server = FMLCommonHandler.instance()
                .getMinecraftServerInstance();
            if (server == null && player != null) {
                server = player.mcServer;
            }
            return server == null ? null : server.worldServerForDimension(0);
        } catch (RuntimeException | LinkageError ignored) {
            // Headless tests and very early callers have no FML server yet.
            return null;
        }
    }

    private static OrderChoicesData data(World world) {
        if (world == null || world.mapStorage == null) {
            return null;
        }
        try {
            MapStorage storage = world.mapStorage;
            WorldSavedData loaded = storage.loadData(OrderChoicesData.class, OrderChoicesData.DATA_NAME);
            if (loaded instanceof OrderChoicesData) {
                return (OrderChoicesData) loaded;
            }
            OrderChoicesData created = new OrderChoicesData(OrderChoicesData.DATA_NAME);
            storage.setData(OrderChoicesData.DATA_NAME, created);
            return created;
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not open the recipe choices data", e);
            return null;
        }
    }

    private static OrderChoicesData data(EntityPlayerMP player) {
        OrderChoicesData store = data(overworld(player));
        if (store != null) {
            return store;
        }
        try {
            return player == null || player.worldObj == null ? null : data(player.worldObj);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Stable player key; same form as recent orders (UUID text). */
    public static String playerKey(EntityPlayerMP player) {
        if (player == null) {
            return null;
        }
        try {
            UUID id = player.getUniqueID();
            if (id != null) {
                return id.toString();
            }
        } catch (RuntimeException ignored) {
            // Fall through to the game profile id.
        }
        return player.getGameProfile() == null ? null
            : player.getGameProfile()
                .getId()
                .toString();
    }

    /** Raw choices of a player, without pruning (safe to call before planning on a worker). */
    public static RecipeChoices choicesFor(EntityPlayerMP player) {
        if (player == null) {
            return RecipeChoices.NONE;
        }
        OrderChoicesData store = data(player);
        return store == null ? RecipeChoices.NONE : store.choices(playerKey(player));
    }

    /** Choices of a player in a world context (Requester owner planning). */
    public static RecipeChoices choicesFor(World world, UUID player) {
        if (world == null || player == null) {
            return RecipeChoices.NONE;
        }
        OrderChoicesData store = data(playerWorld(world));
        return store == null ? RecipeChoices.NONE : store.choices(player.toString());
    }

    private static World playerWorld(World fallback) {
        try {
            MinecraftServer server = FMLCommonHandler.instance()
                .getMinecraftServerInstance();
            if (server != null) {
                World overworld = server.worldServerForDimension(0);
                if (overworld != null) {
                    return overworld;
                }
            }
        } catch (RuntimeException ignored) {
            // Fall back to the given world when no server is running.
        }
        return fallback;
    }

    /**
     * Returns the player's choices after dropping fixed recipes that no longer exist and telling
     * the player about each dropped choice. Must run on the server thread.
     */
    public static RecipeChoices choicesChecked(EntityPlayerMP player, RecipeSource source) {
        if (player == null) {
            return RecipeChoices.NONE;
        }
        OrderChoicesData store = data(player);
        if (store == null) {
            return RecipeChoices.NONE;
        }
        String key = playerKey(player);
        if (key == null) {
            return RecipeChoices.NONE;
        }
        OrderChoiceRules.Pruned pruned = store.prune(key, source);
        notifyDropped(player, pruned.dropped);
        return pruned.kept;
    }

    /** Drops stale recipe choices of every online player after a recipe cache publish. */
    public static void onRecipeCacheReady(RecipeSource source) {
        if (source == null) {
            return;
        }
        List<EntityPlayerMP> online = new ArrayList<EntityPlayerMP>();
        try {
            MinecraftServer server = FMLCommonHandler.instance()
                .getMinecraftServerInstance();
            if (server != null && server.getConfigurationManager() != null) {
                for (Object object : server.getConfigurationManager().playerEntityList) {
                    if (object instanceof EntityPlayerMP) {
                        online.add((EntityPlayerMP) object);
                    }
                }
            }
        } catch (RuntimeException e) {
            return;
        }
        for (EntityPlayerMP player : online) {
            if (player != null && player.playerNetServerHandler != null) {
                choicesChecked(player, source);
            }
        }
    }

    private static void notifyDropped(EntityPlayerMP player, List<OrderChoiceRules.Dropped> dropped) {
        if (player == null || dropped == null || dropped.isEmpty()) {
            return;
        }
        for (OrderChoiceRules.Dropped choice : dropped) {
            if (choice == null || choice.getItem() == null) {
                continue;
            }
            try {
                player.addChatMessage(
                    new ChatComponentTranslation(
                        OrderKeys.CHOICE_DROPPED,
                        choice.getItem()
                            .toStack(1)
                            .func_151000_E()));
            } catch (RuntimeException ignored) {
                // A notice must never break the choice handling.
            }
        }
    }

    /** Saves a worker-validated choice snapshot and tells the player about dropped recipes. */
    public static void saveAndNotify(EntityPlayerMP player, RecipeChoices choices,
        List<OrderChoiceRules.Dropped> dropped) {
        if (player == null) {
            return;
        }
        OrderChoicesData store = data(player);
        String key = playerKey(player);
        if (store != null && key != null && choices != null) {
            try {
                store.setChoices(key, choices);
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Could not save fixed choices", e);
            }
        }
        notifyDropped(player, dropped);
    }

    /** Saves one fixed recipe for the player. */
    public static void setRecipe(EntityPlayerMP player, ItemKey item, String recipeId) {
        if (player == null || item == null) {
            return;
        }
        OrderChoicesData store = data(player);
        String key = playerKey(player);
        if (store == null || key == null) {
            return;
        }
        try {
            store.setRecipe(key, item, recipeId);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not save a fixed recipe", e);
        }
    }

    /** Lets the orders of this player use enchanted ingredients, or not. */
    public static void setEnchanted(EntityPlayerMP player, boolean allowed) {
        OrderChoicesData store = data(player);
        String key = playerKey(player);
        if (store != null && key != null) {
            store.setChoices(
                key,
                store.choices(key)
                    .withEnchanted(allowed));
        }
    }

    /** Marks or unmarks one item as a base resource for this player. */
    public static void setBase(EntityPlayerMP player, ItemKey item, boolean base) {
        if (player == null || item == null) {
            return;
        }
        OrderChoicesData store = data(player);
        String key = playerKey(player);
        if (store == null || key == null) {
            return;
        }
        try {
            store.setBase(key, item, base);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not save a base item choice", e);
        }
    }

    /** Saves one fixed ingredient (or clears it with a null choice). */
    public static void setIngredient(EntityPlayerMP player, String ingredientKey,
        RecipeChoices.IngredientChoice choice) {
        if (player == null || ingredientKey == null) {
            return;
        }
        OrderChoicesData store = data(player);
        String key = playerKey(player);
        if (store == null || key == null) {
            return;
        }
        try {
            store.setIngredient(key, ingredientKey, choice);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not save a fixed ingredient", e);
        }
    }

    /** Clears every choice (used when a player is removed or by tests/diagnostics). */
    public static void clear(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
        OrderChoicesData store = data(serverPlayer);
        String key = playerKey(serverPlayer);
        if (store != null && key != null) {
            store.setChoices(key, RecipeChoices.NONE);
        }
    }

    /** Only used by tests to inspect a store without a running server. */
    static List<String> players(OrderChoicesData store) {
        return store == null ? Collections.<String>emptyList() : store.players();
    }
}
