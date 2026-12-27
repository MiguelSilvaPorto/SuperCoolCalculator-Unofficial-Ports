package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/**
 * Phase a of recipe preparation: captures the recipe list and the ore dictionary entries it uses,
 * and computes order-independent content fingerprints. Capture and fingerprinting are separated so
 * the incremental preparer can read in small main-thread pieces and hash on a background thread.
 */
final class RecipeSnapshot {

    final List<RawRecipe> recipes;
    final byte[] globalFingerprint;
    final Map<String, byte[]> oreEntryHashes;
    final int preparationFailures;
    final Throwable firstFailure;

    private RecipeSnapshot(List<RawRecipe> recipes, byte[] globalFingerprint, Map<String, byte[]> oreEntryHashes,
        int preparationFailures, Throwable firstFailure) {
        this.recipes = Collections.unmodifiableList(recipes);
        this.globalFingerprint = globalFingerprint;
        this.oreEntryHashes = Collections.unmodifiableMap(new LinkedHashMap<String, byte[]>(oreEntryHashes));
        this.preparationFailures = preparationFailures;
        this.firstFailure = firstFailure;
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
        List<Throwable> oreErrors = new ArrayList<Throwable>();
        CapturedOres capturedOres = captureAllOres(ores, itemNames, oreErrors);

        List<RawRecipe> rawRecipes = new ArrayList<RawRecipe>();
        if (recipeList != null) {
            for (IRecipe recipe : new ArrayList<IRecipe>(recipeList)) {
                if (recipe == null) {
                    continue;
                }
                rawRecipes.addAll(captureRecipesSafe(recipe, itemNames, capturedOres));
            }
        }
        return finishCapture(rawRecipes, capturedOres, itemNames);
    }

    static CapturedOres captureAllOres(OreEntries ores, ItemNames names, List<Throwable> errors) {
        Map<String, List<StackData>> byName = new LinkedHashMap<String, List<StackData>>();
        IdentityHashMap<Object, List<String>> namesByIdentity = new IdentityHashMap<Object, List<String>>();
        if (ores != null) {
            String[] oreNames;
            try {
                oreNames = ores.oreNames();
            } catch (Throwable e) {
                recordError(errors, e);
                oreNames = new String[0];
            }
            if (oreNames != null) {
                for (String name : oreNames) {
                    if (name == null) {
                        continue;
                    }
                    List<ItemStack> live = null;
                    try {
                        live = ores.ores(name);
                    } catch (Throwable e) {
                        recordError(errors, e);
                        continue;
                    }
                    List<StackData> captured = captureOreList(live, names, errors);
                    byName.put(name, captured);
                    if (live != null) {
                        List<String> identityNames = namesByIdentity.get(live);
                        if (identityNames == null) {
                            identityNames = new ArrayList<String>();
                            namesByIdentity.put(live, identityNames);
                        }
                        identityNames.add(name);
                    }
                }
            }
        }
        return new CapturedOres(byName, namesByIdentity);
    }

    static List<StackData> captureOreList(List<ItemStack> live, ItemNames names, List<Throwable> errors) {
        List<StackData> captured = new ArrayList<StackData>();
        if (live == null) {
            return captured;
        }
        for (ItemStack stack : live) {
            if (stack == null) {
                continue;
            }
            try {
                StackData data = StackData.capture(stack, names);
                if (data != null) {
                    captured.add(data);
                }
            } catch (Throwable e) {
                recordError(errors, e);
            }
        }
        return captured;
    }

    private static void recordError(List<Throwable> errors, Throwable error) {
        if (errors != null && errors.isEmpty()) {
            errors.add(error);
        }
    }

    static RawRecipe captureRecipeSafe(IRecipe recipe, ItemNames names, CapturedOres ores) {
        List<RawRecipe> all = captureRecipesSafe(recipe, names, ores);
        return all.isEmpty() ? null : all.get(0);
    }

    static List<RawRecipe> captureRecipesSafe(IRecipe recipe, ItemNames names, CapturedOres ores) {
        String className = safeClassName(recipe);
        try {
            return captureRecipes(recipe, className, names, ores);
        } catch (Throwable e) {
            return Collections.singletonList(
                new RawRecipe(
                    recipe,
                    RawRecipe.Kind.UNSUPPORTED,
                    -1,
                    -1,
                    Collections.<RawInput>emptyList(),
                    null,
                    className,
                    Collections.<String>emptyList(),
                    true,
                    e));
        }
    }

    private static List<RawRecipe> captureRecipes(IRecipe recipe, String className, ItemNames names,
        CapturedOres ores) {
        StackData output = StackData.capture(recipe.getRecipeOutput(), names);
        if (OptionalRecipeKinds.isOptional(className)) {
            List<RawRecipe> optional = OptionalRecipeKinds.captureAll(recipe, className, output, names, ores);
            if (!optional.isEmpty()) {
                return optional;
            }
            return Collections.singletonList(
                new RawRecipe(
                    recipe,
                    RawRecipe.Kind.UNSUPPORTED,
                    -1,
                    -1,
                    Collections.<RawInput>emptyList(),
                    output,
                    className,
                    Collections.<String>emptyList()));
        }
        return Collections.singletonList(captureBuiltInRecipe(recipe, className, output, names, ores));
    }

    private static RawRecipe captureBuiltInRecipe(IRecipe recipe, String className, StackData output, ItemNames names,
        CapturedOres ores) {

        if (recipe instanceof ShapedOreRecipe) {
            ShapedOreRecipe shapedOre = (ShapedOreRecipe) recipe;
            Object[] input = shapedOre.getInput();
            List<RawInput> inputs = new ArrayList<RawInput>();
            List<String> usedOres = new ArrayList<String>();
            if (input != null) {
                for (Object entry : input) {
                    inputs.add(captureInput(entry, names, ores, usedOres));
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

    private static RawInput captureInput(Object entry, ItemNames names, CapturedOres ores, List<String> usedOres) {
        RawInput captured = RawInput.capture(entry, names);
        if (captured.kind == RawInput.Kind.LIST) {
            List<String> oreNames = ores == null ? Collections.<String>emptyList() : ores.namesForIdentity(entry);
            captured.setOreNames(oreNames);
            if (usedOres != null) {
                usedOres.addAll(oreNames);
            }
        }
        return captured;
    }

    static String safeClassName(IRecipe recipe) {
        if (recipe == null) {
            return "unknown";
        }
        try {
            String name = recipe.getClass()
                .getName();
            return name == null ? "unknown" : name;
        } catch (RuntimeException e) {
            return "unknown";
        } catch (LinkageError e) {
            return "unknown";
        }
    }

    /**
     * Background-friendly part of phase a: hashes the captured ore entries, resolves ore names
     * that were not matched by list identity, fingerprints every recipe independently and builds
     * the order-independent global fingerprint. A recipe whose canonical data cannot be encoded is
     * marked failed and left out without affecting the rest.
     */
    static RecipeSnapshot finishCapture(List<RawRecipe> rawRecipes, CapturedOres capturedOres, ItemNames names) {
        OreIndex oreIndex = new OreIndex(capturedOres == null ? CapturedOres.empty() : capturedOres);
        Throwable firstFailure = null;
        int failures = 0;
        List<RawRecipe> recipes = new ArrayList<RawRecipe>(rawRecipes == null ? 0 : rawRecipes.size());
        if (rawRecipes != null) {
            for (RawRecipe raw : rawRecipes) {
                if (Thread.currentThread()
                    .isInterrupted()) {
                    throw new CancellationException("recipe preparation cancelled");
                }
                if (raw == null) {
                    continue;
                }
                recipes.add(raw);
                if (raw.captureFailed) {
                    failures++;
                    if (firstFailure == null) {
                        firstFailure = raw.failure;
                    }
                    raw.fingerprint = null;
                    continue;
                }
                try {
                    resolveContentOreNames(raw, raw.inputs, oreIndex);
                    byte[] canonical = raw.canonicalBytes(oreIndex.hashes);
                    MessageDigest digest = sha256();
                    raw.fingerprint = digest.digest(canonical);
                } catch (Throwable e) {
                    raw.fingerprint = null;
                    raw.captureFailed = true;
                    if (raw.failure == null) {
                        raw.failure = e;
                    }
                    failures++;
                    if (firstFailure == null) {
                        firstFailure = e;
                    }
                }
            }
        }

        List<byte[]> fingerprints = new ArrayList<byte[]>();
        for (RawRecipe raw : recipes) {
            if (raw.fingerprint != null) {
                fingerprints.add(raw.fingerprint);
            } else {
                String marker = "invalid:" + RecipeCache.FORMAT_VERSION + ":" + raw.kind.name() + ":" + raw.recipeClass;
                fingerprints.add(sha256().digest(marker.getBytes(StandardCharsets.UTF_8)));
            }
        }
        RawInput.sortUnsigned(fingerprints);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(RecipeCache.FORMAT_VERSION);
            out.writeInt(fingerprints.size());
            for (byte[] fingerprint : fingerprints) {
                out.writeInt(fingerprint.length);
                out.write(fingerprint);
            }
            out.flush();
            byte[] global = sha256().digest(bytes.toByteArray());
            return new RecipeSnapshot(recipes, global, oreIndex.hashes, failures, firstFailure);
        } catch (IOException e) {
            throw new IllegalStateException("could not build recipe fingerprint", e);
        }
    }

    private static void resolveContentOreNames(RawRecipe raw, List<RawInput> inputs, OreIndex oreIndex) {
        if (inputs == null) {
            return;
        }
        for (RawInput input : inputs) {
            if (input == null) {
                continue;
            }
            if (input.kind == RawInput.Kind.LIST) {
                if (input.getOreNames()
                    .isEmpty()) {
                    List<StackData> stacks = stackElements(input);
                    if (stacks != null && !stacks.isEmpty()) {
                        List<String> names = oreIndex.namesForStacks(stacks);
                        if (!names.isEmpty()) {
                            input.setOreNames(names);
                            raw.addUsedOres(names);
                        }
                    }
                }
                resolveContentOreNames(raw, input.elements, oreIndex);
            }
        }
    }

    private static List<StackData> stackElements(RawInput input) {
        if (input.elements == null) {
            return null;
        }
        List<StackData> stacks = new ArrayList<StackData>(input.elements.size());
        for (RawInput element : input.elements) {
            if (element == null || element.kind != RawInput.Kind.STACK || element.stack == null) {
                return null;
            }
            stacks.add(element.stack);
        }
        return stacks;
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

    private static final class OreIndex {

        final Map<String, byte[]> hashes = new LinkedHashMap<String, byte[]>();
        final Map<String, List<String>> namesByContent = new LinkedHashMap<String, List<String>>();

        OreIndex(CapturedOres captured) {
            MessageDigest digest = sha256();
            for (Map.Entry<String, List<StackData>> entry : captured.byName.entrySet()) {
                String name = entry.getKey();
                if (name == null) {
                    continue;
                }
                byte[] hash;
                try {
                    hash = hashStacks(entry.getValue(), digest);
                } catch (Throwable e) {
                    hash = null;
                }
                if (hash == null) {
                    continue;
                }
                hashes.put(name, hash);
                String key = hex(hash);
                List<String> contentNames = namesByContent.get(key);
                if (contentNames == null) {
                    contentNames = new ArrayList<String>();
                    namesByContent.put(key, contentNames);
                }
                contentNames.add(name);
            }
        }

        List<String> namesForStacks(List<StackData> stacks) {
            try {
                String key = hex(hashStacks(stacks, sha256()));
                List<String> found = namesByContent.get(key);
                return found == null ? Collections.<String>emptyList() : found;
            } catch (Throwable e) {
                return Collections.emptyList();
            }
        }

        private static byte[] hashStacks(List<StackData> stacks, MessageDigest digest) {
            List<byte[]> encoded = new ArrayList<byte[]>(stacks.size());
            for (StackData stack : stacks) {
                if (stack == null) {
                    continue;
                }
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
