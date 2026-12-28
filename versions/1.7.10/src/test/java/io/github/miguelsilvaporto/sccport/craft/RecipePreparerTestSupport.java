package io.github.miguelsilvaporto.sccport.craft;

import java.io.File;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.item.crafting.IRecipe;

/** Installs a ready {@link RecipePreparer} for tests outside the craft package. */
public final class RecipePreparerTestSupport {

    private RecipePreparerTestSupport() {}

    @SuppressWarnings("unchecked")
    public static void install(RecipePreparer preparer) {
        try {
            Field field = RecipePreparer.class.getDeclaredField("CURRENT");
            field.setAccessible(true);
            AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) field.get(null);
            current.set(preparer);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not install the test recipe preparer", e);
        }
    }

    public static RecipePreparer installReady(File cacheFile, IRecipe... recipes) throws InterruptedException {
        TestRecipeInput input = new TestRecipeInput();
        Collections.addAll(input.recipes, recipes);
        RecipePreparer preparer = new RecipePreparer(input, cacheFile, ItemNames.registry(), null, 0, 20);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        if (!preparer.isReady()) {
            throw new AssertionError("recipe preparation failed: " + preparer.getNotReadyReason());
        }
        install(preparer);
        return preparer;
    }
}
