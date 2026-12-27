package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.Test;

import com.emoniph.witchery.crafting.RecipeShapelessRepair;

import WayofTime.alchemicalWizardry.api.items.ShapedBloodOrbRecipe;
import WayofTime.alchemicalWizardry.api.items.ShapelessBloodOrbRecipe;
import WayofTime.alchemicalWizardry.api.items.interfaces.IBloodOrb;
import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import logisticspipes.recipes.ShapelessResetRecipe;

/** Fixed-result optional table recipes: BloodMagic orbs and LogisticsPipes reset; dynamic Witchery refused. */
class FixedOptionalRecipeKindsTest {

    public static final class OrbItem extends Item implements IBloodOrb {

        private final int level;

        public OrbItem(int level) {
            this.level = level;
            setMaxStackSize(1);
        }

        @Override
        public int getOrbLevel() {
            return level;
        }
    }

    @Test
    void bloodMagicOrbRecipesAndLogisticsResetAreCapturedWhileWitcheryStaysUnknown() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        OrbItem orb = new OrbItem(4);
        register(orb, "scc_test:blood_orb");
        OrbItem weakOrb = new OrbItem(1);
        register(weakOrb, "scc_test:blood_orb_weak");

        Item base = names.item("test:base");
        Item catalyst = names.item("test:catalyst");
        Item dyeA = names.item("test:dye_a");
        Item dyeB = names.item("test:dye_b");
        Item outShaped = names.item("test:blood_shaped");
        Item outShapeless = names.item("test:blood_shapeless");
        Item module = names.item("test:module");

        ShapedBloodOrbRecipe shaped = new ShapedBloodOrbRecipe(
            stack(outShaped, 1),
            new Object[] { stack(base, 1), Integer.valueOf(3), null, stack(catalyst, 1) },
            2,
            2);
        ShapelessBloodOrbRecipe shapeless = new ShapelessBloodOrbRecipe(
            stack(outShapeless, 1),
            stack(base, 1),
            Integer.valueOf(2),
            Arrays.asList(stack(dyeA, 1), stack(dyeB, 1)));
        ShapelessResetRecipe reset = new ShapelessResetRecipe(module, 1);
        RecipeShapelessRepair witchery = new RecipeShapelessRepair();

        List<IRecipe> recipes = new ArrayList<IRecipe>();
        recipes.add(shaped);
        recipes.add(shapeless);
        recipes.add(reset);
        recipes.add(witchery);
        RecipeCache cache = RecipeCache
            .prepareInMemory(RecipeSnapshot.read(recipes, names, new RecipeCacheTestSupport.FakeOres()), names);
        assertEquals(4, cache.getRecipeCount());
        assertEquals(3, cache.getUsableRecipeCount());
        assertEquals(1, cache.getUnknownCount());
        assertTrue(
            cache.getUnknownKinds()
                .containsKey(RecipeShapelessRepair.class.getName()),
            String.valueOf(cache.getUnknownKinds()));

        List<CraftRecipe> shapedList = cache.recipesFor(ItemKey.of(stack(outShaped, 1)));
        assertEquals(1, shapedList.size());
        assertEquals(
            3,
            shapedList.get(0)
                .getIngredients()
                .size());
        ItemStack orbIngredient = null;
        for (Ingredient ingredient : shapedList.get(0)
            .getIngredients()) {
            for (ItemStack accepted : ingredient.getAccepted()) {
                if (accepted.getItem() == orb) {
                    orbIngredient = accepted;
                }
                assertTrue(accepted.getItem() != weakOrb, "an orb below the required level is not accepted");
            }
        }
        assertNotNull(orbIngredient, "the registered level 4 orb is accepted for a level 3 slot");

        List<CraftRecipe> shapelessList = cache.recipesFor(ItemKey.of(stack(outShapeless, 1)));
        assertEquals(1, shapelessList.size());
        assertEquals(
            3,
            shapelessList.get(0)
                .getIngredients()
                .size());
        boolean sawOrb = false;
        boolean sawDyes = false;
        for (Ingredient ingredient : shapelessList.get(0)
            .getIngredients()) {
            for (ItemStack accepted : ingredient.getAccepted()) {
                if (accepted.getItem() == orb) {
                    sawOrb = true;
                }
            }
            if (ingredient.getAccepted()
                .size() == 2) {
                sawDyes = true;
            }
        }
        assertTrue(sawOrb);
        assertTrue(sawDyes);

        ItemStack moduleMeta1 = new ItemStack(module, 1, 1);
        List<CraftRecipe> resetList = cache.recipesFor(ItemKey.of(moduleMeta1));
        assertEquals(1, resetList.size());
        assertEquals(
            1,
            resetList.get(0)
                .getOutputCount());
        assertEquals(
            moduleMeta1.getItemDamage(),
            resetList.get(0)
                .getOutput()
                .getItemDamage());
        assertEquals(
            1,
            resetList.get(0)
                .getIngredients()
                .size());
        assertEquals(
            ItemKey.of(moduleMeta1),
            ItemKey.of(
                resetList.get(0)
                    .getIngredients()
                    .get(0)
                    .getAccepted()
                    .get(0)));
    }

    private static int nextId = 33000;

    @SuppressWarnings("unchecked")
    private static void register(Item item, String name) throws Exception {
        RegistryNamespaced registry = (RegistryNamespaced) Item.itemRegistry;
        Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
        objectsField.setAccessible(true);
        Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
        objects.put(name, item);
        Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
        idMapField.setAccessible(true);
        ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
        idMap.func_148746_a(item, nextId++);
        Field delegateField = Item.class.getField("delegate");
        RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
        Field nameField = delegate.getClass()
            .getDeclaredField("name");
        nameField.setAccessible(true);
        nameField.set(delegate, name);
    }
}
