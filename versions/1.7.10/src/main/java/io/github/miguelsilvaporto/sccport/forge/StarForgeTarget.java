package io.github.miguelsilvaporto.sccport.forge;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.processing.InventoryMachineTarget;
import io.github.miguelsilvaporto.sccport.processing.RecipeIngredient;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;

/**
 * The Star Forge as a machine of the network. Like the original's own network processor, a formed forge that is joined
 * to the network takes orders by itself; a Processing Calculator that faces its core takes them over instead.
 */
public final class StarForgeTarget extends InventoryMachineTarget {

    public static final String TYPE = "scc_unofficial:star_forge";

    private final TileEntityStarForge forge;

    public StarForgeTarget(final TileEntityStarForge forge, String id) {
        super(
            forge,
            id,
            TYPE,
            forge,
            new int[] { StarForgeRules.SLOT_WORK, StarForgeRules.SLOT_MATTER },
            new int[0],
            new int[] { StarForgeRules.SLOT_OUTPUT });
        this.forge = forge;
        strictSlots(true);
        running(new RunningCheck() {

            @Override
            public boolean running() {
                // Without power nothing has been used up yet: a cancelled order may take its items back at once.
                return forge.isCharging() && !starved(forge.status());
            }
        });
    }

    private static boolean starved(String status) {
        return "nopower".equals(status) || "nonetwork".equals(status);
    }

    /** The name an order remembers this forge by when no calculator stands at it. */
    public static String ownId(TileEntityStarForge forge) {
        return "calculator:" + forge.xCoord + "," + forge.yCoord + "," + forge.zCoord + ":" + TYPE;
    }

    /** The forge at this place as its own machine, or null when it is not formed or a calculator faces it. */
    public static StarForgeTarget own(World world, TileEntity tile) {
        if (!(tile instanceof TileEntityStarForge) || !((TileEntityStarForge) tile).isFormed()
            || facedByCalculator(world, tile.xCoord, tile.yCoord, tile.zCoord)) {
            return null;
        }
        return new StarForgeTarget((TileEntityStarForge) tile, ownId((TileEntityStarForge) tile));
    }

    private static boolean facedByCalculator(World world, int x, int y, int z) {
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            int nx = x + side.offsetX;
            int ny = y + side.offsetY;
            int nz = z + side.offsetZ;
            if (world != null && world.blockExists(nx, ny, nz)) {
                TileEntity tile = world.getTileEntity(nx, ny, nz);
                if (tile instanceof TileEntityProcessingCalculator
                    && ((TileEntityProcessingCalculator) tile).faces(x, y, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public int progress() {
        return forge.isCharging() ? forge.chargePermille() : 0;
    }

    @Override
    public int maxProgress() {
        return 1000;
    }

    @Override
    public int estimatedTicks(TaughtRecipe recipe) {
        ForgeRecipe own = recipe == null ? null : ForgeRecipes.byId(recipe.id());
        if (own == null) {
            return 200;
        }
        long perTick = Math.max(1L, StarForgeRules.chargePerTick(Math.max(1, forge.pylonCount()), forge.overclock()));
        long energy = own.energy() * forge.energyPercent() / 100L / perTick;
        return (int) Math
            .min(1_000_000L, Math.max(energy, StarForgeRules.duration(own.event(), true, forge.overclock())));
    }

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (!forge.isFormed()) {
            return "scc.gui.forge.state.incomplete";
        }
        return forge.pylonCount() == 0 ? "scc.gui.forge.state.nopylon" : null;
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        String refusal = refusal(recipe);
        if (refusal != null) {
            return refusal;
        }
        String status = forge.status();
        return starved(status) || "blocked".equals(status) || "full".equals(status) ? "scc.gui.forge.state." + status
            : null;
    }

    /** Every reaction of the forge as the planner reads it: the work item first, then the star matter. */
    public static List<TaughtRecipe> recipes() {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        for (ForgeRecipe recipe : ForgeRecipes.forging()) {
            RecipeIngredient work = ingredient(recipe.input(), recipe.inputCount());
            RecipeIngredient matter = ingredient(recipe.matter(), recipe.matterCount());
            ItemStack out = recipe.result();
            ItemKey output = ItemKey.of(out);
            if (work == null || matter == null || output == null) {
                continue;
            }
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>(2);
            ingredients.add(work);
            ingredients.add(matter);
            result.add(new TaughtRecipe(recipe.id(), TYPE, output, Math.max(1, out.stackSize), ingredients));
        }
        return result;
    }

    private static RecipeIngredient ingredient(ForgeIngredient from, int count) {
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (ItemStack each : from.displayStacks(count)) {
            if (each == null || each.getItem() == null) {
                continue;
            }
            // The wildcard damage is no real item.
            int damage = each.getItemDamage() == OreDictionary.WILDCARD_VALUE ? 0 : each.getItemDamage();
            ItemKey key = ItemKey.of(new ItemStack(each.getItem(), 1, damage));
            if (key != null && !keys.contains(key)) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            return null;
        }
        List<RecipeIngredient> others = new ArrayList<RecipeIngredient>();
        for (int i = 1; i < keys.size(); i++) {
            others.add(new RecipeIngredient(keys.get(i), count, false));
        }
        return others.isEmpty() ? new RecipeIngredient(keys.get(0), count, false)
            : new RecipeIngredient(keys.get(0), count, false, others);
    }
}
