package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/**
 * Phase a of recipe preparation: reads the recipe list on the main thread, snapshots every recipe
 * and the ore dictionary entries it uses, and computes order-independent content fingerprints.
 */
final class RecipeSnapshot {

    final List<RawRecipe> recipes;
    final byte[] globalFingerprint;
    final Map<String, byte[]> oreEntryHashes;

    private RecipeSnapshot(List<RawRecipe> recipes, byte[] globalFingerprint, Map<String, byte[]> oreEntryHashes) {
        this.recipes = Collections.unmodifiableList(recipes);
        this.globalFingerprint = globalFingerprint;
        this.oreEntryHashes = Collections.unmodifiableMap(oreEntryHashes);
    }

    static RecipeSnapshot readCraftingManager(ItemNames names, OreEntries ores) {
        List<IRecipe> list = new ArrayList<IRecipe>();
        try {
            List<IRecipe> current = CraftingManager.getInstance()
                .getRecipeList();
            if (current != null) {
                list.addAll(current);
            }
        } catch (RuntimeException e) {
            // Keep an empty recipe list instead of failing game start.
        } catch (LinkageError e) {
            // Outside a game launch CraftingManager may not be available.
        }
        return read(list, names, ores);
    }

    static RecipeSnapshot read(List<IRecipe> recipeList, ItemNames names, OreEntries ores) {
        ItemNames itemNames = names == null ? ItemNames.registry() : names;
        OreContext oreContext = new OreContext(
            ores == null ? Collections.<String, List<ItemStack>>emptyMap() : ores.snapshot(),
            itemNames);

        List<RawRecipe> rawRecipes = new ArrayList<RawRecipe>();
        if (recipeList != null) {
            for (IRecipe recipe : new ArrayList<IRecipe>(recipeList)) {
                if (recipe == null) {
                    continue;
                }
                RawRecipe raw;
                try {
                    raw = readRecipe(recipe, itemNames, oreContext);
                } catch (RuntimeException e) {
                    raw = fallback(recipe);
                } catch (LinkageError e) {
                    raw = fallback(recipe);
                }
                rawRecipes.add(raw);
            }
        }

        MessageDigest digest = sha256();
        List<byte[]> recipeFingerprints = new ArrayList<byte[]>(rawRecipes.size());
        for (RawRecipe raw : rawRecipes) {
            byte[] canonical = raw.canonicalBytes(oreContext.hashes);
            digest.reset();
            raw.fingerprint = digest.digest(canonical);
            recipeFingerprints.add(raw.fingerprint);
        }
        RawInput.sortUnsigned(recipeFingerprints);

        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(RecipeCache.FORMAT_VERSION);
            out.writeInt(rawRecipes.size());
            for (byte[] fingerprint : recipeFingerprints) {
                out.writeInt(fingerprint.length);
                out.write(fingerprint);
            }
            out.flush();
            digest.reset();
            byte[] global = digest.digest(bytes.toByteArray());
            return new RecipeSnapshot(rawRecipes, global, oreContext.hashes);
        } catch (IOException e) {
            throw new IllegalStateException("could not build recipe fingerprint", e);
        }
    }

    private static RawRecipe readRecipe(IRecipe recipe, ItemNames names, OreContext ores) {
        String className = recipe.getClass()
            .getName();
        StackData output = captureOutput(recipe, names);

        if (recipe instanceof ShapedOreRecipe) {
            ShapedOreRecipe shapedOre = (ShapedOreRecipe) recipe;
            Object[] input = shapedOre.getInput();
            List<RawInput> inputs = new ArrayList<RawInput>();
            List<String> usedOres = new ArrayList<String>();
            if (input != null) {
                for (Object entry : input) {
                    RawInput captured = captureInput(entry, names, ores, usedOres);
                    inputs.add(captured);
                }
            }
            return new RawRecipe(
                recipe,
                RawRecipe.Kind.SHAPED_ORE,
                RecipeConverter.shapedOreWidth(shapedOre),
                RecipeConverter.shapedOreHeight(shapedOre),
                inputs,
                output,
                className,
                usedOres);
        }
        if (recipe instanceof ShapelessOreRecipe) {
            List<Object> input = ((ShapelessOreRecipe) recipe).getInput();
            List<RawInput> inputs = new ArrayList<RawInput>();
            List<String> usedOres = new ArrayList<String>();
            if (input != null) {
                for (Object entry : input) {
                    inputs.add(captureInput(entry, names, ores, usedOres));
                }
            }
            return new RawRecipe(recipe, RawRecipe.Kind.SHAPELESS_ORE, -1, -1, inputs, output, className, usedOres);
        }
        if (recipe instanceof ShapedRecipes) {
            ShapedRecipes shaped = (ShapedRecipes) recipe;
            List<RawInput> inputs = new ArrayList<RawInput>();
            if (shaped.recipeItems != null) {
                for (ItemStack stack : shaped.recipeItems) {
                    inputs.add(captureInput(stack, names, ores, null));
                }
            }
            return new RawRecipe(
                recipe,
                RawRecipe.Kind.SHAPED_VANILLA,
                shaped.recipeWidth,
                shaped.recipeHeight,
                inputs,
                output,
                className,
                Collections.<String>emptyList());
        }
        if (recipe instanceof ShapelessRecipes) {
            ShapelessRecipes shapeless = (ShapelessRecipes) recipe;
            List<RawInput> inputs = new ArrayList<RawInput>();
            if (shapeless.recipeItems != null) {
                for (ItemStack stack : shapeless.recipeItems) {
                    inputs.add(captureInput(stack, names, ores, null));
                }
            }
            return new RawRecipe(
                recipe,
                RawRecipe.Kind.SHAPELESS_VANILLA,
                -1,
                -1,
                inputs,
                output,
                className,
                Collections.<String>emptyList());
        }
        return new RawRecipe(
            recipe,
            RawRecipe.Kind.UNSUPPORTED,
            -1,
            -1,
            Collections.<RawInput>emptyList(),
            output,
            className,
            Collections.<String>emptyList());
    }

    private static StackData captureOutput(IRecipe recipe, ItemNames names) {
        try {
            return StackData.capture(recipe.getRecipeOutput(), names);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static RawInput captureInput(Object entry, ItemNames names, OreContext ores, List<String> usedOres) {
        RawInput captured = RawInput.capture(entry, names);
        if (captured.kind == RawInput.Kind.LIST) {
            List<String> oreNames = ores.namesFor(entry, captured);
            captured.setOreNames(oreNames);
            if (usedOres != null) {
                usedOres.addAll(oreNames);
            }
        }
        return captured;
    }

    private static RawRecipe fallback(IRecipe recipe) {
        String className;
        try {
            className = recipe.getClass()
                .getName();
        } catch (RuntimeException e) {
            className = "unknown";
        }
        return new RawRecipe(
            recipe,
            RawRecipe.Kind.UNSUPPORTED,
            -1,
            -1,
            Collections.<RawInput>emptyList(),
            null,
            className,
            Collections.<String>emptyList());
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(Character.forDigit((value >> 4) & 0xF, 16));
            builder.append(Character.forDigit(value & 0xF, 16));
        }
        return builder.toString();
    }

    private static final class OreContext {

        final Map<Object, List<String>> namesByIdentity = new IdentityHashMap<Object, List<String>>();
        final Map<String, List<String>> namesByContent = new LinkedHashMap<String, List<String>>();
        final Map<String, byte[]> hashes = new LinkedHashMap<String, byte[]>();

        OreContext(Map<String, List<ItemStack>> oreMap, ItemNames names) {
            MessageDigest digest = sha256();
            for (Map.Entry<String, List<ItemStack>> entry : oreMap.entrySet()) {
                String name = entry.getKey();
                List<ItemStack> stacks = entry.getValue();
                if (name == null || stacks == null) {
                    continue;
                }
                List<StackData> captured = new ArrayList<StackData>();
                for (ItemStack stack : stacks) {
                    if (stack != null) {
                        captured.add(StackData.capture(stack, names));
                    }
                }
                byte[] hash = hashStacks(captured, digest);
                hashes.put(name, hash);
                String key = hex(hash);
                List<String> contentNames = namesByContent.get(key);
                if (contentNames == null) {
                    contentNames = new ArrayList<String>();
                    namesByContent.put(key, contentNames);
                }
                contentNames.add(name);
                List<String> identityNames = namesByIdentity.get(stacks);
                if (identityNames == null) {
                    identityNames = new ArrayList<String>();
                    namesByIdentity.put(stacks, identityNames);
                }
                identityNames.add(name);
            }
        }

        List<String> namesFor(Object originalList, RawInput captured) {
            if (originalList != null) {
                List<String> direct = namesByIdentity.get(originalList);
                if (direct != null) {
                    return direct;
                }
            }
            if (namesByContent.isEmpty()) {
                return Collections.emptyList();
            }
            List<StackData> stacks = new ArrayList<StackData>();
            for (RawInput element : captured.elements) {
                if (element != null && element.kind == RawInput.Kind.STACK && element.stack != null) {
                    stacks.add(element.stack);
                }
            }
            byte[] hash = hashStacks(stacks, sha256());
            List<String> found = namesByContent.get(hex(hash));
            return found == null ? Collections.<String>emptyList() : found;
        }

        private static byte[] hashStacks(List<StackData> stacks, MessageDigest digest) {
            List<byte[]> encoded = new ArrayList<byte[]>(stacks.size());
            for (StackData stack : stacks) {
                encoded.add(stack.canonicalBytes());
            }
            RawInput.sortUnsigned(encoded);
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeInt(RecipeCache.FORMAT_VERSION);
                out.writeInt(encoded.size());
                for (byte[] item : encoded) {
                    out.writeInt(item.length);
                    out.write(item);
                }
                out.flush();
                digest.reset();
                return digest.digest(bytes.toByteArray());
            } catch (IOException e) {
                throw new IllegalStateException("could not hash ore entry", e);
            }
        }
    }
}
