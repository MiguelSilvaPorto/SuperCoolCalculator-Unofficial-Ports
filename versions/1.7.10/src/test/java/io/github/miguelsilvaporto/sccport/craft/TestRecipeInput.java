package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.item.crafting.IRecipe;

/** Mutable recipe list input for driving RecipePreparer in tests. */
final class TestRecipeInput implements RecipePreparer.RecipeInput {

    final List<IRecipe> recipes = new ArrayList<IRecipe>();
    OreEntries ores = OreEntries.none();
    volatile int calls;

    @Override
    public List<IRecipe> recipes() {
        calls++;
        return recipes;
    }

    @Override
    public OreEntries ores() {
        return ores;
    }

    static void runToDone(RecipePreparer preparer, int maxTicks) throws InterruptedException {
        for (int i = 0; i < maxTicks; i++) {
            preparer.tick(RecipePreparer.DEFAULT_BUDGET_NANOS);
            RecipePreparer.State state = preparer.getState();
            if (state == RecipePreparer.State.READY || state == RecipePreparer.State.FAILED) {
                return;
            }
            Thread.sleep(1L);
        }
        throw new AssertionError("preparation did not finish, state=" + preparer.getState());
    }

    static <T> T callOnOtherThread(Callable<T> action) throws Exception {
        AtomicReference<T> result = new AtomicReference<T>();
        AtomicReference<Throwable> error = new AtomicReference<Throwable>();
        Thread thread = new Thread(() -> {
            try {
                result.set(action.call());
            } catch (Throwable t) {
                error.set(t);
            }
        });
        thread.start();
        thread.join(5000L);
        if (error.get() != null) {
            if (error.get() instanceof Exception) {
                throw (Exception) error.get();
            }
            throw new AssertionError(error.get());
        }
        return result.get();
    }
}
