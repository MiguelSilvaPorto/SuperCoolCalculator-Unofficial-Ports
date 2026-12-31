package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.item.Item;
import net.minecraft.item.crafting.ShapedRecipes;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Analysis window actions restart, clear and cancel the shared recipe preparation safely. */
class RecipePreparerRestartTest {

    @TempDir
    File tempDir;

    private RecipePreparer oldPreparer;
    private RecipePreparer created;

    private static AtomicReference<RecipePreparer> currentField() throws Exception {
        Field field = RecipePreparer.class.getDeclaredField("CURRENT");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) field.get(null);
        return current;
    }

    @BeforeEach
    void saveCurrent() throws Exception {
        oldPreparer = currentField().get();
    }

    @AfterEach
    void restoreCurrent() throws Exception {
        if (created != null) {
            created.stop();
        }
        RecipePreparer current = currentField().get();
        if (current != null && current != oldPreparer && current != created) {
            current.stop();
        }
        currentField().set(oldPreparer);
    }

    private RecipePreparer testPreparer(String cacheName) {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item out = names.item("test:out");
        TestRecipeInput input = new TestRecipeInput();
        input.recipes.add(
            new ShapedRecipes(
                1,
                1,
                new net.minecraft.item.ItemStack[] { RecipeCacheTestSupport.stack(base, 1) },
                RecipeCacheTestSupport.stack(out, 1)));
        return new RecipePreparer(input, new File(tempDir, cacheName), names, null, 0, 20);
    }

    @Test
    void cancelStopsOnlyAPreparingPreparation() throws Exception {
        RecipePreparer preparer = testPreparer("cancel.cache");
        preparer.start();
        assertEquals(RecipePreparer.State.PREPARING, preparer.getState());
        currentField().set(preparer);
        assertTrue(RecipePreparer.cancelCurrent());
        assertEquals(RecipePreparer.State.NOT_STARTED, preparer.getState());
        assertFalse(RecipePreparer.cancelCurrent());
        created = preparer;
    }

    @Test
    void restartReplacesCurrentAndDeletesTheCacheOnlyWhenAsked() throws Exception {
        File cache = new File(tempDir, "restart.cache");
        assertTrue(cache.createNewFile());
        RecipePreparer original = testPreparer("restart.cache");
        currentField().set(original);

        assertTrue(RecipePreparer.restart(false));
        RecipePreparer first = RecipePreparer.current();
        assertNotSame(original, first);
        created = first;
        assertTrue(cache.exists(), "a plain restart keeps the saved recipe cache");
        assertEquals(RecipePreparer.State.PREPARING, first.getState());

        assertTrue(RecipePreparer.restart(true));
        RecipePreparer second = RecipePreparer.current();
        assertNotSame(first, second);
        created = second;
        assertFalse(cache.exists(), "clear cache must delete the saved recipe cache");
        assertEquals(RecipePreparer.State.PREPARING, second.getState());
    }

    @Test
    void restartAndCancelAreRefusedWhenNoPreparationIsCurrent() throws Exception {
        currentField().set(null);
        assertFalse(RecipePreparer.restart(false));
        assertFalse(RecipePreparer.cancelCurrent());
    }
}
