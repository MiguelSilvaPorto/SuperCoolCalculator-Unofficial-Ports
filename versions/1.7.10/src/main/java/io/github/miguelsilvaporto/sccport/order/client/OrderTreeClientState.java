package io.github.miguelsilvaporto.sccport.order.client;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ClientNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientData;
import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderRecipeData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeRequestMessage;

/** Client side craft tree requests and answer validation hand-off. */
@SideOnly(Side.CLIENT)
public final class OrderTreeClientState {

    public interface Listener {

        void onTree(OrderTreeData data);

        void onRecipePage(OrderRecipeData data);

        void onIngredientOptions(OrderIngredientData data);
    }

    private static volatile Listener listener;
    private static int nonceCounter;

    private OrderTreeClientState() {}

    public static void setListener(Listener next) {
        listener = next;
    }

    public static void clearListener(Listener expected) {
        if (expected != null && listener == expected) {
            listener = null;
        }
    }

    private static int nextNonce() {
        synchronized (OrderTreeClientState.class) {
            nonceCounter++;
            if (nonceCounter <= 0) {
                nonceCounter = 1;
            }
            return nonceCounter;
        }
    }

    public static int requestTree(int x, int y, int z, ItemStack target, int amount) {
        int nonce = nextNonce();
        OrderNetwork.sendToServer(OrderTreeRequestMessage.tree(x, y, z, nonce, target, amount), ClientNetwork.player());
        return nonce;
    }

    public static int requestRecipes(int x, int y, int z, ItemStack item, int page, int pageSize) {
        int nonce = nextNonce();
        OrderNetwork.sendToServer(
            OrderTreeRequestMessage.recipes(x, y, z, nonce, item, page, pageSize),
            ClientNetwork.player());
        return nonce;
    }

    public static int requestIngredientOptions(int x, int y, int z, ItemStack item, String ingredientKey) {
        int nonce = nextNonce();
        OrderNetwork.sendToServer(
            OrderTreeRequestMessage.ingredient(x, y, z, nonce, item, ingredientKey),
            ClientNetwork.player());
        return nonce;
    }

    public static int rule(int x, int y, int z, ItemStack item, int page, int pageSize, String op) {
        int nonce = nextNonce();
        OrderNetwork.sendToServer(
            OrderTreeRequestMessage.rule(x, y, z, nonce, item, page, pageSize, op),
            ClientNetwork.player());
        return nonce;
    }

    public static int fixRecipe(int x, int y, int z, ItemStack rootTarget, int rootAmount, ItemStack item,
        String recipeId) {
        int nonce = nextNonce();
        OrderNetwork.sendToServer(
            OrderTreeRequestMessage.fixRecipe(x, y, z, nonce, rootTarget, rootAmount, item, recipeId),
            ClientNetwork.player());
        return nonce;
    }

    public static int fixIngredient(int x, int y, int z, ItemStack rootTarget, int rootAmount, ItemStack item,
        String ingredientKey, byte choiceKind, ItemStack choiceItem) {
        int nonce = nextNonce();
        OrderNetwork.sendToServer(
            OrderTreeRequestMessage
                .fixIngredient(x, y, z, nonce, rootTarget, rootAmount, item, ingredientKey, choiceKind, choiceItem),
            ClientNetwork.player());
        return nonce;
    }

    /** Everything received is checked here again before it reaches the tree model. */
    public static void onTree(OrderTreeData data) {
        if (data == null || data.getTarget() == null
            || data.getAmount() < 1
            || data.getAmount() > OrderLimits.MAX_AMOUNT
            || data.getNodeCount() > OrderLimits.MAX_TREE_NODES) {
            return;
        }
        if (data.getKind() == OrderTreeData.Kind.TREE && data.getRoot() == null) {
            return;
        }
        Listener current = listener;
        if (current != null) {
            current.onTree(data);
        }
    }

    public static void onRecipePage(OrderRecipeData data) {
        if (data == null || data.getItem() == null
            || data.getPageSize() < 1
            || data.getPageSize() > OrderLimits.MAX_RECIPE_PAGE
            || data.getPage() < 0
            || data.getTotalCount() < 0
            || data.getCards()
                .size() > data.getPageSize()) {
            return;
        }
        if (data.getKind() == OrderRecipeData.Kind.PAGE && data.getTotalCount() > 0
            && data.getPage() >= data.getTotalPages()) {
            return;
        }
        for (OrderRecipeData.Card card : data.getCards()) {
            if (card == null || card.getRecipeId() == null
                || card.getRecipeId()
                    .isEmpty()
                || card.getSlots()
                    .size() > OrderLimits.MAX_RECIPE_INGREDIENTS) {
                return;
            }
            for (OrderRecipeData.Slot slot : card.getSlots()) {
                if (slot == null || slot.getIngredientKey() == null
                    || slot.getOptions()
                        .isEmpty()
                    || slot.getOptions()
                        .size() > OrderLimits.MAX_ACCEPTED_ITEMS) {
                    return;
                }
                for (OrderIngredientData.Option option : slot.getOptions()) {
                    if (option == null || option.getItem() == null || option.getHave() < 0L) {
                        return;
                    }
                }
            }
        }
        Listener current = listener;
        if (current != null) {
            current.onRecipePage(data);
        }
    }

    public static void onIngredientOptions(OrderIngredientData data) {
        if (data == null || data.getItem() == null
            || data.getIngredientKey() == null
            || data.getIngredientKey()
                .isEmpty()
            || data.getOptions()
                .size() > OrderLimits.MAX_INGREDIENT_OPTIONS
            || data.getOptions()
                .size() + data.getOmitted() > data.getTotalAccepted()) {
            return;
        }
        if (data.getKind() != OrderIngredientData.Kind.OPTIONS && !data.getOptions()
            .isEmpty()) {
            return;
        }
        for (OrderIngredientData.Option option : data.getOptions()) {
            if (option == null || option.getItem() == null || option.getHave() < 0L) {
                return;
            }
        }
        Listener current = listener;
        if (current != null) {
            current.onIngredientOptions(data);
        }
    }

    public static void clear() {
        listener = null;
    }
}
