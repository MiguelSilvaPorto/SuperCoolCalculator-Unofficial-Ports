package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Report 264: AE2 facade recipe is captured as a 4 anchors + block -> 4 facades rule. */
class FacadeRecipeCaptureTest {

    private static final class AnchorDefinition {

        private final Item item;

        AnchorDefinition(Item item) {
            this.item = item;
        }

        public boolean isSameAs(ItemStack stack) {
            return stack != null && stack.getItem() == item;
        }
    }

    private static final class FacadeRecipeDouble implements IRecipe {

        private final AnchorDefinition anchor;
        private final Item maybeFacade;
        private final Item block;
        private final Item output;

        FacadeRecipeDouble(Item anchorItem, Item facadeItem, Item block, Item output) {
            this.anchor = new AnchorDefinition(anchorItem);
            this.maybeFacade = facadeItem;
            this.block = block;
            this.output = output;
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            return getOutput(inv) != null;
        }

        private ItemStack getOutput(InventoryCrafting inv) {
            if (inv.getStackInSlot(0) != null || inv.getStackInSlot(2) != null
                || inv.getStackInSlot(6) != null
                || inv.getStackInSlot(8) != null) {
                return null;
            }
            for (int slot : new int[] { 1, 3, 5, 7 }) {
                if (!anchor.isSameAs(inv.getStackInSlot(slot))) {
                    return null;
                }
            }
            ItemStack center = inv.getStackInSlot(4);
            if (center == null || center.getItem() != block) {
                return null;
            }
            ItemStack result = new ItemStack(output, 4);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("blockMeta", center.getItemDamage());
            result.stackTagCompound = tag;
            return result;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            return getOutput(inv);
        }

        @Override
        public int getRecipeSize() {
            return 9;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return null;
        }
    }

    @Test
    void facadeRecipeBecomesACraftableRuleForItsBlock() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item anchor = names.item("test:cable_anchor");
        Item block = names.item("test:facade_block");
        Item facade = names.item("test:facade");
        register(block, "scc_test_facade:block");
        FacadeRecipeDouble recipe = new FacadeRecipeDouble(anchor, facade, block, facade);

        List<RawRecipe> raws = OptionalRecipeKinds
            .captureAll(recipe, OptionalRecipeKinds.AE_FACADE, null, names, CapturedOres.empty());
        assertEquals(1, raws.size(), "one synthetic rule for the one registered block");
        RecipeSnapshot snapshot = RecipeSnapshot.finishCapture(raws, CapturedOres.empty(), names);
        RecipeCache cache = RecipeCache.prepareInMemory(snapshot, names);
        assertEquals(1, cache.getUsableRecipeCount());
        assertEquals(0, cache.getUnknownCount());

        ItemStack facadeOutput = raws.get(0).output.toStack();
        List<CraftRecipe> found = cache.recipesFor(ItemKey.of(facadeOutput));
        assertEquals(1, found.size());
        CraftRecipe recipeOut = found.get(0);
        assertEquals(4, recipeOut.getOutputCount());
        assertNotNull(recipeOut.getOutput().stackTagCompound);
        assertEquals(
            5,
            recipeOut.getIngredients()
                .size(),
            "four cable anchors and one block");
        int anchors = 0;
        int blocks = 0;
        for (Ingredient ingredient : recipeOut.getIngredients()) {
            Item accepted = ingredient.getAccepted()
                .get(0)
                .getItem();
            if (accepted == anchor) {
                anchors++;
            } else if (accepted == block) {
                blocks++;
            }
        }
        assertEquals(4, anchors);
        assertEquals(1, blocks);

        Map<ItemKey, Long> stock = CraftTestUtil.stock(stack(anchor, 4), stack(block, 1));
        CraftPlan plan = CraftPlanner.plan(facadeOutput, 4, stock, cache, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        CraftRecipe planned = plan.getSteps()
            .get(0)
            .getRecipe();
        assertEquals(4, planned.getOutputCount());
    }

    private static int nextId = 34000;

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
