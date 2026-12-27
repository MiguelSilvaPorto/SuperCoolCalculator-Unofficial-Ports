package mods.railcraft.api.crafting;

import java.util.List;

/** Minimal test stand-in for the Railcraft crafting manager API; no Railcraft dependency in tests. */
public final class RailcraftCraftingManager {

    public static Object cokeOven;
    public static Object blastFurnace;

    private RailcraftCraftingManager() {}

    public static final class Manager {

        private final List<?> recipes;

        public Manager(List<?> recipes) {
            this.recipes = recipes;
        }

        public List<?> getRecipes() {
            return recipes;
        }
    }
}
