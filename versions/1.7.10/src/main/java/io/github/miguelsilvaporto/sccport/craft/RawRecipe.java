package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.crafting.IRecipe;

/** Recipe data captured on the main thread, before expensive confirmation and analysis. */
final class RawRecipe {

    enum Kind {
        SHAPED_VANILLA,
        SHAPED_ORE,
        SHAPELESS_VANILLA,
        SHAPELESS_ORE,
        UNSUPPORTED
    }

    final IRecipe recipe;
    final Kind kind;
    final int width;
    final int height;
    final List<RawInput> inputs;
    final StackData output;
    final String recipeClass;
    final List<String> usedOres;
    byte[] fingerprint;

    RawRecipe(IRecipe recipe, Kind kind, int width, int height, List<RawInput> inputs, StackData output,
        String recipeClass, List<String> usedOres) {
        this.recipe = recipe;
        this.kind = kind;
        this.width = width;
        this.height = height;
        this.inputs = Collections.unmodifiableList(new ArrayList<RawInput>(inputs));
        this.output = output;
        this.recipeClass = recipeClass == null ? "" : recipeClass;
        Set<String> distinct = new LinkedHashSet<String>(usedOres == null ? Collections.<String>emptyList() : usedOres);
        List<String> sorted = new ArrayList<String>(distinct);
        Collections.sort(sorted);
        this.usedOres = Collections.unmodifiableList(sorted);
    }

    byte[] canonicalBytes(Map<String, byte[]> oreHashes) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(RecipeCache.FORMAT_VERSION);
            NbtCodec.writeString(out, kind.name());
            NbtCodec.writeString(out, recipeClass);
            boolean shaped = kind == Kind.SHAPED_VANILLA || kind == Kind.SHAPED_ORE;
            out.writeInt(shaped ? width : -1);
            out.writeInt(shaped ? height : -1);
            out.writeInt(inputs.size());
            for (RawInput input : inputs) {
                byte[] encoded = input.canonicalBytes();
                out.writeInt(encoded.length);
                out.write(encoded);
            }
            if (output == null) {
                out.writeBoolean(false);
            } else {
                out.writeBoolean(true);
                byte[] stackBytes = output.canonicalBytes();
                out.writeInt(stackBytes.length);
                out.write(stackBytes);
            }
            out.writeInt(usedOres.size());
            for (String oreName : usedOres) {
                NbtCodec.writeString(out, oreName);
                byte[] oreHash = oreHashes.get(oreName);
                if (oreHash == null) {
                    out.writeBoolean(false);
                } else {
                    out.writeBoolean(true);
                    out.writeInt(oreHash.length);
                    out.write(oreHash);
                }
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("could not encode raw recipe", e);
        }
    }
}
