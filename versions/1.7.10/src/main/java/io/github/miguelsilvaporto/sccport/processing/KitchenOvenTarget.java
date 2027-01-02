package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemFood;

/** The Cooking Oven of Cooking for Blockheads: a furnace for food only, with nine places to cook at once. */
final class KitchenOvenTarget extends InventoryMachineTarget {

    static final String TYPE = "cookingforblockheads:cookingoven";
    static final String TILE = "net.blay09.mods.cookingforblockheads.tile.TileOven";

    private static final int FUEL = 3;
    private static final int FIRST_COOKING = 7;
    private static final int SLOTS = 16;

    private final Object oven;
    private final IInventory slots;

    KitchenOvenTarget(Object oven, IInventory slots, String id) {
        super(oven, id, TYPE, slots, new int[] { 0, 1, 2 }, new int[0], new int[] { 4, 5, 6 });
        this.oven = oven;
        this.slots = slots;
        fuelSlot(FUEL);
        running(() -> cooking() || burning() && waiting());
    }

    /** Null for an oven of another version whose slots are not known. */
    static MachineTarget wrap(Object tile, String id) {
        return tile instanceof IInventory && ((IInventory) tile).getSizeInventory() == SLOTS
            ? new KitchenOvenTarget(tile, (IInventory) tile, id)
            : null;
    }

    private boolean burning() {
        return Boolean.TRUE.equals(GregTechRecipes.invoke(oven, "isBurning"));
    }

    private boolean cooking() {
        for (int slot = FIRST_COOKING; slot < SLOTS; slot++) {
            if (slots.getStackInSlot(slot) != null) {
                return true;
            }
        }
        return false;
    }

    private boolean waiting() {
        return slots.getStackInSlot(0) != null || slots.getStackInSlot(1) != null || slots.getStackInSlot(2) != null;
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        return (waiting() || cooking()) && !burning() && slots.getStackInSlot(FUEL) == null
            ? "scc.machine.status.nofuel"
            : null;
    }

    @Override
    public int estimatedTicks(TaughtRecipe recipe) {
        return 200;
    }

    /** What the furnace makes of food; the oven takes nothing else. */
    static List<TaughtRecipe> recipes() {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        for (TaughtRecipe recipe : MachineRecipeSource.furnaceRecipes()) {
            if (recipe.ingredients()
                .get(0)
                .item()
                .getItem() instanceof ItemFood) {
                result.add(
                    new TaughtRecipe(
                        "oven:" + recipe.id(),
                        TYPE,
                        recipe.output(),
                        recipe.outputCount(),
                        recipe.ingredients()));
            }
        }
        return result;
    }
}
