package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

/**
 * Stable identities of recipes and ingredient option lists. Content identities are SHA-256 hashes
 * of canonical, name-based data (never list order or numeric item ids), so a choice saved on the
 * server keeps pointing at the same recipe or ingredient after a restart and after the recipe
 * cache is rebuilt. Adapted from the fingerprint idea of SCC 1.7.3 RecipeBook ids, without copying
 * any code (MIT, XxRonaldxX).
 */
public final class RecipeIdentity {

    public static final int MAX_ID_LENGTH = 128;

    private static final int VERSION = 1;

    private RecipeIdentity() {}

    /** Stable key of an ingredient slot: independent of the accepted item order. */
    public static String ingredientKey(Ingredient ingredient) {
        return ingredientKey(ingredient, ItemNames.registry());
    }

    static String ingredientKey(Ingredient ingredient, ItemNames names) {
        if (ingredient == null) {
            return null;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(VERSION);
            writeAccepted(out, ingredient, names);
            out.flush();
            return RecipeSnapshot.hex(
                RecipeSnapshot.sha256()
                    .digest(bytes.toByteArray()));
        } catch (IOException e) {
            throw new IllegalStateException("could not build ingredient key", e);
        }
    }

    /** Stable content identity of a recipe, used when the recipe has no explicit fingerprint. */
    public static String contentId(CraftRecipe recipe) {
        return contentId(recipe, ItemNames.registry());
    }

    static String contentId(CraftRecipe recipe, ItemNames names) {
        if (recipe == null) {
            return null;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(VERSION);
            writeStack(out, recipe.getOutput(), names);
            List<Ingredient> ingredients = recipe.getIngredients();
            out.writeInt(ingredients.size());
            for (Ingredient ingredient : ingredients) {
                writeAccepted(out, ingredient, names);
            }
            List<Ingredient> tools = recipe.getTools();
            out.writeInt(tools.size());
            for (Ingredient tool : tools) {
                writeAccepted(out, tool, names);
            }
            String machine = recipe.getMachineType();
            NbtCodec.writeString(out, machine);
            // Only custom recipes with flow options change identity, so cached ids of every
            // other recipe stay exactly as they were.
            if (recipe.getFlow() != null && !recipe.getFlow()
                .isDefault()) {
                NbtCodec.writeString(
                    out,
                    recipe.getFlow()
                        .encode());
            }
            writeFluids(out, recipe.getFluidInputs());
            writeFluids(out, recipe.getFluidOutputs());
            List<ItemStack> leftovers = recipe.leftoversView();
            List<byte[]> encodedLeftovers = new ArrayList<byte[]>(leftovers.size());
            for (ItemStack leftover : leftovers) {
                encodedLeftovers.add(
                    StackData.capture(leftover, names)
                        .canonicalBytes());
            }
            RawInput.sortUnsigned(encodedLeftovers);
            out.writeInt(encodedLeftovers.size());
            for (byte[] encoded : encodedLeftovers) {
                out.writeInt(encoded.length);
                out.write(encoded);
            }
            // Machine recipes with GregTech's separate circuit, special-slot item or metadata
            // must not share an identity with a recipe that only differs in those fields.
            if (recipe.getCircuit() != null || recipe.getSpecialItem() != null
                || recipe.isCircuitFree()
                || recipe.getGtEut() != -1
                || recipe.getGtDuration() != -1) {
                writeStack(out, recipe.getCircuit(), names);
                writeStack(out, recipe.getSpecialItem(), names);
                out.writeBoolean(recipe.isCircuitFree());
                out.writeInt(recipe.getGtEut());
                out.writeInt(recipe.getGtDuration());
            }
            // Only recipes with timing/chance/extra outputs add to the hash, so older identities
            // of plain recipes stay unchanged.
            boolean extended = recipe.getDurationTicks() != 0 || recipe.getEuPerTick() != 0L
                || !recipe.getChanceOutputs()
                    .isEmpty()
                || !recipe.getChanceFluidOutputs()
                    .isEmpty();
            out.writeBoolean(extended);
            if (extended) {
                out.writeInt(recipe.getDurationTicks());
                out.writeLong(recipe.getEuPerTick());
                List<byte[]> itemChances = new ArrayList<byte[]>();
                for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
                    ByteArrayOutputStream itemBytes = new ByteArrayOutputStream();
                    DataOutputStream itemOut = new DataOutputStream(itemBytes);
                    StackData data = StackData.capture(
                        output.getItem()
                            .toStack(1),
                        names);
                    byte[] stack = data == null ? new byte[0] : data.canonicalBytes();
                    itemOut.writeInt(stack.length);
                    itemOut.write(stack);
                    itemOut.writeInt(output.getCount());
                    itemOut.writeInt(output.getChance());
                    itemOut.flush();
                    itemChances.add(itemBytes.toByteArray());
                }
                RawInput.sortUnsigned(itemChances);
                out.writeInt(itemChances.size());
                for (byte[] encoded : itemChances) {
                    out.writeInt(encoded.length);
                    out.write(encoded);
                }
                List<byte[]> fluidChances = new ArrayList<byte[]>();
                for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
                    ByteArrayOutputStream fluidBytes = new ByteArrayOutputStream();
                    DataOutputStream fluidOut = new DataOutputStream(fluidBytes);
                    NbtCodec.writeString(
                        fluidOut,
                        output.getFluid()
                            .getName());
                    byte[] tag = NbtCodec.encode(
                        output.getFluid()
                            .getTag());
                    if (tag == null) {
                        fluidOut.writeBoolean(false);
                    } else {
                        fluidOut.writeBoolean(true);
                        fluidOut.writeInt(tag.length);
                        fluidOut.write(tag);
                    }
                    fluidOut.writeLong(output.getAmount());
                    fluidOut.writeInt(output.getChance());
                    fluidOut.flush();
                    fluidChances.add(fluidBytes.toByteArray());
                }
                RawInput.sortUnsigned(fluidChances);
                out.writeInt(fluidChances.size());
                for (byte[] encoded : fluidChances) {
                    out.writeInt(encoded.length);
                    out.write(encoded);
                }
            }
            out.flush();
            return RecipeSnapshot.hex(
                RecipeSnapshot.sha256()
                    .digest(bytes.toByteArray()));
        } catch (IOException e) {
            throw new IllegalStateException("could not build recipe identity", e);
        }
    }

    public static String normalizeId(String id) {
        if (id == null) {
            return null;
        }
        String trimmed = id.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_ID_LENGTH) {
            try {
                return RecipeSnapshot.hex(
                    RecipeSnapshot.sha256()
                        .digest(trimmed.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            } catch (RuntimeException e) {
                return trimmed.substring(0, MAX_ID_LENGTH);
            }
        }
        return trimmed;
    }

    private static void writeAccepted(DataOutputStream out, Ingredient ingredient, ItemNames names) throws IOException {
        List<ItemStack> accepted = ingredient.getAccepted();
        List<byte[]> encoded = new ArrayList<byte[]>(accepted.size());
        for (ItemStack stack : accepted) {
            StackData data = StackData.capture(stack, names);
            if (data != null) {
                encoded.add(data.canonicalBytes());
            }
        }
        RawInput.sortUnsigned(encoded);
        out.writeInt(encoded.size());
        for (byte[] item : encoded) {
            out.writeInt(item.length);
            out.write(item);
        }
    }

    private static void writeStack(DataOutputStream out, ItemStack stack, ItemNames names) throws IOException {
        StackData data = StackData.capture(stack, names);
        if (data == null) {
            out.writeBoolean(false);
            return;
        }
        out.writeBoolean(true);
        byte[] bytes = data.canonicalBytes();
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static void writeFluids(DataOutputStream out, Map<FluidKey, Long> fluids) throws IOException {
        List<byte[]> encoded = new ArrayList<byte[]>();
        if (fluids != null) {
            for (Map.Entry<FluidKey, Long> entry : fluids.entrySet()) {
                FluidKey key = entry.getKey();
                Long amount = entry.getValue();
                if (key == null || amount == null) {
                    continue;
                }
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream item = new DataOutputStream(bytes);
                NbtCodec.writeString(item, key.getName());
                byte[] tag = NbtCodec.encode(key.getTag());
                if (tag == null) {
                    item.writeBoolean(false);
                } else {
                    item.writeBoolean(true);
                    item.writeInt(tag.length);
                    item.write(tag);
                }
                item.writeLong(amount.longValue());
                item.flush();
                encoded.add(bytes.toByteArray());
            }
        }
        RawInput.sortUnsigned(encoded);
        out.writeInt(encoded.size());
        for (byte[] item : encoded) {
            out.writeInt(item.length);
            out.write(item);
        }
    }
}
