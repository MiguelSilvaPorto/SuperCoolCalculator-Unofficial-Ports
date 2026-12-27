package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class OrderTreeMessageTest {

    private static OrderTreeRequestMessage roundTrip(OrderTreeRequestMessage out) {
        ByteBuf buf = Unpooled.buffer();
        out.toBytes(buf);
        OrderTreeRequestMessage in = new OrderTreeRequestMessage();
        in.fromBytes(buf);
        return in;
    }

    @Test
    void treeRequestRoundTripsAndRejectsBadFieldsAndTrailingBytes() {
        ByteBuf buf = Unpooled.buffer();
        OrderTreeRequestMessage out = OrderTreeRequestMessage
            .tree(10, 64, -7, 12345, new ItemStack(new Item(), 1, 3), 99);
        out.toBytes(buf);
        OrderTreeRequestMessage in = new OrderTreeRequestMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(10, in.getX());
        assertEquals(64, in.getY());
        assertEquals(-7, in.getZ());
        assertEquals(12345, in.getNonce());
        assertEquals(99, in.getRootAmount());
        assertEquals(OrderTreeRequestMessage.OP_TREE, in.getOperation());
        assertNull(in.getRootTarget(), "unregistered test item cannot be resolved on the server");

        assertFalse(
            OrderTreeRequestMessage.tree(1, 2, 3, 4, null, 1)
                .isValid());
        assertFalse(
            OrderTreeRequestMessage.tree(1, 2, 3, 4, new ItemStack(new Item(), 1), 0)
                .isValid());
        assertFalse(
            OrderTreeRequestMessage.tree(1, 2, 3, 4, new ItemStack(new Item(), 1), OrderLimits.MAX_AMOUNT + 1)
                .isValid());

        OrderTreeRequestMessage badOp = new OrderTreeRequestMessage();
        ByteBuf badOpBuf = Unpooled.buffer();
        badOpBuf.writeInt(1)
            .writeInt(2)
            .writeInt(3)
            .writeInt(4)
            .writeByte(9);
        badOp.fromBytes(badOpBuf);
        assertFalse(badOp.isValid());

        ByteBuf trailing = Unpooled.buffer();
        OrderTreeRequestMessage.tree(1, 2, 3, 4, new ItemStack(new Item(), 1), 1)
            .toBytes(trailing);
        trailing.writeByte(9);
        OrderTreeRequestMessage trailingIn = new OrderTreeRequestMessage();
        trailingIn.fromBytes(trailing);
        assertFalse(trailingIn.isValid());

        ByteBuf empty = Unpooled.buffer();
        OrderTreeRequestMessage emptyIn = new OrderTreeRequestMessage();
        emptyIn.fromBytes(empty);
        assertFalse(emptyIn.isValid());

        ByteBuf oversized = Unpooled.buffer();
        oversized.writeBytes(new byte[OrderLimits.MAX_REQUEST_BYTES + 1]);
        OrderTreeRequestMessage tooBig = new OrderTreeRequestMessage();
        tooBig.fromBytes(oversized);
        assertFalse(tooBig.isValid());
    }

    @Test
    void recipeAndIngredientRequestsValidatePagesLimitsAndKeys() {
        OrderTreeRequestMessage recipes = roundTrip(
            OrderTreeRequestMessage.recipes(1, 2, 3, 7, new ItemStack(new Item(), 1), 2, 4));
        assertTrue(recipes.isValid());
        assertEquals(OrderTreeRequestMessage.OP_RECIPES, recipes.getOperation());
        assertEquals(7, recipes.getNonce());
        assertEquals(2, recipes.getPage());
        assertEquals(4, recipes.getPageSize());

        assertFalse(
            OrderTreeRequestMessage.recipes(1, 2, 3, 7, new ItemStack(new Item(), 1), -1, 4)
                .isValid());
        assertFalse(
            OrderTreeRequestMessage.recipes(1, 2, 3, 7, new ItemStack(new Item(), 1), 0, 0)
                .isValid());
        assertFalse(
            OrderTreeRequestMessage
                .recipes(1, 2, 3, 7, new ItemStack(new Item(), 1), 0, OrderLimits.MAX_RECIPE_PAGE + 1)
                .isValid());

        OrderTreeRequestMessage ingredient = roundTrip(
            OrderTreeRequestMessage.ingredient(1, 2, 3, 9, new ItemStack(new Item(), 1), "ingredient-key"));
        assertTrue(ingredient.isValid());
        assertEquals(OrderTreeRequestMessage.OP_INGREDIENT, ingredient.getOperation());
        assertEquals("ingredient-key", ingredient.getIngredientKey());
        assertFalse(
            OrderTreeRequestMessage.ingredient(1, 2, 3, 9, new ItemStack(new Item(), 1), "")
                .isValid());
        assertFalse(
            OrderTreeRequestMessage.ingredient(1, 2, 3, 9, new ItemStack(new Item(), 1), new String(new char[200]))
                .isValid());
    }

    @Test
    void fixedRecipeAndIngredientRequestsValidateChoices() {
        OrderTreeRequestMessage fix = roundTrip(
            OrderTreeRequestMessage
                .fixRecipe(1, 2, 3, 4, new ItemStack(new Item(), 1), 5, new ItemStack(new Item(), 1), "recipe-id"));
        assertTrue(fix.isValid());
        assertEquals(OrderTreeRequestMessage.OP_FIX_RECIPE, fix.getOperation());
        assertEquals("recipe-id", fix.getRecipeId());
        assertEquals(5, fix.getRootAmount());

        OrderTreeRequestMessage clear = roundTrip(
            OrderTreeRequestMessage
                .fixRecipe(1, 2, 3, 4, new ItemStack(new Item(), 1), 5, new ItemStack(new Item(), 1), "  "));
        assertTrue(clear.isValid());
        assertNull(clear.getRecipeId());

        assertFalse(
            OrderTreeRequestMessage.fixRecipe(1, 2, 3, 4, new ItemStack(new Item(), 1), 5, null, "recipe-id")
                .isValid());
        assertFalse(
            OrderTreeRequestMessage
                .fixRecipe(
                    1,
                    2,
                    3,
                    4,
                    new ItemStack(new Item(), 1),
                    5,
                    new ItemStack(new Item(), 1),
                    new String(new char[OrderLimits.MAX_ID_CHARS + 1]))
                .isValid());

        ItemStack choice = new ItemStack(new Item(), 1, 2);
        OrderTreeRequestMessage item = roundTrip(
            OrderTreeRequestMessage.fixIngredient(
                1,
                2,
                3,
                4,
                new ItemStack(new Item(), 1),
                6,
                new ItemStack(new Item(), 1),
                "ing-key",
                OrderTreeRequestMessage.CHOICE_ITEM,
                choice));
        assertTrue(item.isValid());
        assertEquals(OrderTreeRequestMessage.CHOICE_ITEM, item.getChoiceKind());
        assertEquals("ing-key", item.getIngredientKey());

        OrderTreeRequestMessage any = roundTrip(
            OrderTreeRequestMessage.fixIngredient(
                1,
                2,
                3,
                4,
                new ItemStack(new Item(), 1),
                6,
                new ItemStack(new Item(), 1),
                "ing-key",
                OrderTreeRequestMessage.CHOICE_ANY,
                null));
        assertTrue(any.isValid());
        assertEquals(OrderTreeRequestMessage.CHOICE_ANY, any.getChoiceKind());

        assertFalse(
            OrderTreeRequestMessage
                .fixIngredient(
                    1,
                    2,
                    3,
                    4,
                    new ItemStack(new Item(), 1),
                    6,
                    new ItemStack(new Item(), 1),
                    "ing-key",
                    OrderTreeRequestMessage.CHOICE_ITEM,
                    null)
                .isValid());
        assertFalse(
            OrderTreeRequestMessage
                .fixIngredient(
                    1,
                    2,
                    3,
                    4,
                    new ItemStack(new Item(), 1),
                    6,
                    new ItemStack(new Item(), 1),
                    "ing-key",
                    (byte) 7,
                    null)
                .isValid());
    }

    @Test
    void answersRoundTripAndRejectOversizedLengthsAndTrailingBytes() {
        byte[] data = new byte[] { 1, 2, 3, 4, 5 };
        ByteBuf treeBuf = Unpooled.buffer();
        new OrderTreeMessage(data).toBytes(treeBuf);
        OrderTreeMessage tree = new OrderTreeMessage();
        tree.fromBytes(treeBuf);
        assertTrue(tree.isValid());
        assertArrayEquals(data, tree.getData());
        assertFalse(new OrderTreeMessage(new byte[OrderLimits.MAX_TREE_BYTES + 1]).isValid());
        OrderTreeMessage hugeTree = new OrderTreeMessage();
        ByteBuf hugeTreeBuf = Unpooled.buffer();
        hugeTreeBuf.writeInt(OrderLimits.MAX_TREE_BYTES + 1);
        hugeTree.fromBytes(hugeTreeBuf);
        assertFalse(hugeTree.isValid());

        ByteBuf recipesBuf = Unpooled.buffer();
        new OrderRecipesMessage(data).toBytes(recipesBuf);
        OrderRecipesMessage recipes = new OrderRecipesMessage();
        recipes.fromBytes(recipesBuf);
        assertTrue(recipes.isValid());
        assertArrayEquals(data, recipes.getData());
        assertFalse(new OrderRecipesMessage(new byte[OrderLimits.MAX_RECIPES_BYTES + 1]).isValid());
        OrderRecipesMessage trailing = new OrderRecipesMessage();
        ByteBuf trailingBuf = Unpooled.buffer();
        new OrderRecipesMessage(data).toBytes(trailingBuf);
        trailingBuf.writeByte(1);
        trailing.fromBytes(trailingBuf);
        assertFalse(trailing.isValid());

        ByteBuf ingredientBuf = Unpooled.buffer();
        new OrderIngredientMessage(data).toBytes(ingredientBuf);
        OrderIngredientMessage ingredient = new OrderIngredientMessage();
        ingredient.fromBytes(ingredientBuf);
        assertTrue(ingredient.isValid());
        assertArrayEquals(data, ingredient.getData());
        assertFalse(new OrderIngredientMessage(new byte[OrderLimits.MAX_INGREDIENT_BYTES + 1]).isValid());
        OrderIngredientMessage cut = new OrderIngredientMessage();
        ByteBuf cutBuf = Unpooled.buffer();
        cutBuf.writeInt(9);
        cutBuf.writeByte(1);
        cut.fromBytes(cutBuf);
        assertFalse(cut.isValid());
    }
}
