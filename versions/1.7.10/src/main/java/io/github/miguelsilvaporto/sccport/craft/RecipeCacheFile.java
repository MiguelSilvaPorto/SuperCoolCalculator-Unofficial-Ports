package io.github.miguelsilvaporto.sccport.craft;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Binary cache file framing, validation and stack/item-name codec. A short header with magic,
 * format version and payload SHA-256 protects against damaged, cut-off, foreign or older files.
 */
final class RecipeCacheFile {

    static final int MAGIC = 0x53434352; // "SCCR"
    private static final int HEADER_SIZE = 4 + 4 + 4 + 32;
    private static final long MAX_FILE_SIZE = 512L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 5_000_000;
    private static final int MAX_COUNT = 1_000_000;
    private static final int MAX_COMBINED_COUNT = 100_000;
    private static final int MAX_ENTRY_SIZE = 64 * 1024 * 1024;

    private RecipeCacheFile() {}

    static final class Loaded {

        final boolean valid;
        final String problem;
        final byte[] globalFingerprint;
        final Map<RecipeKey, byte[]> entryPayloads;
        final RecipeAnalysis analysis;

        private Loaded(boolean valid, String problem, byte[] globalFingerprint, Map<RecipeKey, byte[]> entryPayloads,
            RecipeAnalysis analysis) {
            this.valid = valid;
            this.problem = problem;
            this.globalFingerprint = globalFingerprint;
            this.entryPayloads = entryPayloads;
            this.analysis = analysis;
        }

        static Loaded invalid(String problem) {
            return new Loaded(false, problem, null, Collections.<RecipeKey, byte[]>emptyMap(), null);
        }

        static Loaded valid(byte[] globalFingerprint, Map<RecipeKey, byte[]> entryPayloads, RecipeAnalysis analysis) {
            return new Loaded(true, null, globalFingerprint, entryPayloads, analysis);
        }
    }

    static Loaded load(File file, ItemNames names) {
        if (file == null) {
            return Loaded.invalid("no cache file configured");
        }
        if (!file.exists()) {
            return Loaded.invalid("no cache file");
        }
        if (file.isDirectory()) {
            return Loaded.invalid("cache path is a directory");
        }
        if (file.length() > MAX_FILE_SIZE) {
            return Loaded.invalid("cache file is too large");
        }
        byte[] all;
        try {
            all = Files.readAllBytes(file.toPath());
        } catch (IOException e) {
            return Loaded.invalid("cache file could not be read");
        } catch (RuntimeException e) {
            return Loaded.invalid("cache file could not be read");
        }
        if (all.length < 12) {
            return Loaded.invalid("cache file is cut off");
        }
        try {
            DataInputStream header = new DataInputStream(new ByteArrayInputStream(all));
            int magic = header.readInt();
            if (magic != MAGIC) {
                return Loaded.invalid("foreign cache file");
            }
            int version = header.readInt();
            if (version != RecipeCache.FORMAT_VERSION) {
                return Loaded.invalid("cache format version " + version + " is not " + RecipeCache.FORMAT_VERSION);
            }
            int payloadLength = header.readInt();
            if (all.length < HEADER_SIZE) {
                return Loaded.invalid("cache file is cut off");
            }
            long expected = (long) HEADER_SIZE + (long) payloadLength;
            if (payloadLength < 0 || expected != all.length) {
                return Loaded.invalid(all.length < expected ? "cache file is cut off" : "cache file is damaged");
            }
            byte[] expectedHash = new byte[32];
            header.readFully(expectedHash);
            byte[] payload = Arrays.copyOfRange(all, HEADER_SIZE, all.length);
            MessageDigest digest = RecipeSnapshot.sha256();
            byte[] actualHash = digest.digest(payload);
            if (!Arrays.equals(expectedHash, actualHash)) {
                return Loaded.invalid("cache file is damaged");
            }
            return parsePayload(payload, names);
        } catch (IOException e) {
            return Loaded.invalid("cache file is damaged");
        } catch (RuntimeException e) {
            return Loaded.invalid("cache file is damaged");
        }
    }

    private static Loaded parsePayload(byte[] payload, ItemNames names) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
        int globalLength = readCount(in, 1, 64);
        if (globalLength != 32) {
            throw new IOException("bad fingerprint length");
        }
        byte[] global = new byte[globalLength];
        in.readFully(global);

        int entryCount = readCount(in, 36, MAX_ENTRIES);
        Map<RecipeKey, byte[]> entries = new LinkedHashMap<RecipeKey, byte[]>();
        for (int i = 0; i < entryCount; i++) {
            byte[] keyBytes = new byte[32];
            in.readFully(keyBytes);
            int length = readCount(in, 1, MAX_ENTRY_SIZE);
            byte[] entry = new byte[length];
            in.readFully(entry);
            RecipeKey key = new RecipeKey(keyBytes);
            if (entries.put(key, entry) != null) {
                throw new IOException("duplicate recipe cache key");
            }
        }

        RecipeAnalysis analysis = decodeAnalysis(in, names);
        if (in.available() != 0) {
            throw new IOException("trailing bytes in cache payload");
        }
        return Loaded.valid(global, entries, analysis);
    }

    static PreparedRecipe decodeEntry(byte[] payload, ItemNames names) throws IOException {
        return decodeEntry(payload, names, null);
    }

    static PreparedRecipe decodeEntry(byte[] payload, ItemNames names, String id) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
        boolean present = in.readBoolean();
        if (!present) {
            if (in.available() != 0) {
                throw new IOException("trailing bytes in skipped recipe entry");
            }
            return PreparedRecipe.SKIPPED;
        }
        StackData outputData = StackData.readFrom(in, names);
        if (outputData == null || !outputData.isValid()) {
            throw new IOException("invalid cached recipe output");
        }
        ItemStack output = toStack(outputData);
        int ingredientCount = readCount(in, 1, MAX_COMBINED_COUNT);
        if (ingredientCount <= 0) {
            throw new IOException("cached recipe has no ingredients");
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>(ingredientCount);
        try {
            for (int i = 0; i < ingredientCount; i++) {
                int acceptedCount = readCount(in, 1, MAX_COMBINED_COUNT);
                List<ItemStack> accepted = new ArrayList<ItemStack>(acceptedCount);
                for (int j = 0; j < acceptedCount; j++) {
                    StackData data = StackData.readFrom(in, names);
                    if (data == null || !data.isValid()) {
                        throw new IOException("invalid cached ingredient");
                    }
                    accepted.add(toStack(data));
                }
                ingredients.add(Ingredient.of(accepted));
            }
            int leftoverCount = readCount(in, 1, MAX_COMBINED_COUNT);
            List<ItemStack> leftovers = new ArrayList<ItemStack>(leftoverCount);
            for (int i = 0; i < leftoverCount; i++) {
                StackData data = StackData.readFrom(in, names);
                if (data == null || !data.isValid()) {
                    throw new IOException("invalid cached leftover");
                }
                leftovers.add(toStack(data));
            }
            if (in.available() != 0) {
                throw new IOException("trailing bytes in recipe entry");
            }
            return new PreparedRecipe(CraftRecipe.restore(output, ingredients, leftovers, id));
        } catch (IllegalArgumentException e) {
            throw new IOException("invalid cached recipe", e);
        } catch (IllegalStateException e) {
            throw new IOException("invalid cached recipe", e);
        }
    }

    private static ItemStack toStack(StackData data) throws IOException {
        try {
            return data.toStack();
        } catch (RuntimeException e) {
            throw new IOException("invalid cached stack NBT", e);
        }
    }

    static void write(File file, byte[] globalFingerprint, Map<RecipeKey, PreparedRecipe> entries,
        RecipeAnalysis analysis, ItemNames names) throws IOException {
        byte[] payload = encodePayload(globalFingerprint, entries, analysis, names);
        byte[] hash = RecipeSnapshot.sha256()
            .digest(payload);
        File absolute = file.getAbsoluteFile();
        File parent = absolute.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("cannot create cache directory " + parent);
        }
        File temp = new File(absolute.getPath() + ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))) {
                out.writeInt(MAGIC);
                out.writeInt(RecipeCache.FORMAT_VERSION);
                out.writeInt(payload.length);
                out.write(hash);
                out.write(payload);
                out.flush();
            }
            try {
                Files.move(
                    temp.toPath(),
                    absolute.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp.toPath(), absolute.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            if (temp.exists()) {
                temp.delete();
            }
        }
    }

    private static byte[] encodePayload(byte[] globalFingerprint, Map<RecipeKey, PreparedRecipe> entries,
        RecipeAnalysis analysis, ItemNames names) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        if (globalFingerprint == null) {
            throw new IOException("missing global fingerprint");
        }
        out.writeInt(globalFingerprint.length);
        out.write(globalFingerprint);

        List<RecipeKey> keys = new ArrayList<RecipeKey>(entries.keySet());
        Collections.sort(keys);
        out.writeInt(keys.size());
        for (RecipeKey key : keys) {
            if (Thread.currentThread()
                .isInterrupted()) {
                throw new IOException("cache write cancelled");
            }
            byte[] entry = encodeEntry(entries.get(key), names);
            out.write(key.bytes);
            out.writeInt(entry.length);
            out.write(entry);
        }
        encodeAnalysis(out, analysis, names);
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] encodeEntry(PreparedRecipe prepared, ItemNames names) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        if (prepared == null || prepared.isSkipped()) {
            out.writeBoolean(false);
            out.flush();
            return bytes.toByteArray();
        }
        out.writeBoolean(true);
        CraftRecipe recipe = prepared.recipe;
        StackData.capture(recipe.getOutput(), names)
            .writeTo(out);
        List<Ingredient> ingredients = recipe.getIngredients();
        out.writeInt(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            List<ItemStack> accepted = ingredient.getAccepted();
            out.writeInt(accepted.size());
            for (ItemStack stack : accepted) {
                StackData.capture(stack, names)
                    .writeTo(out);
            }
        }
        List<ItemStack> leftovers = recipe.getLeftovers();
        out.writeInt(leftovers.size());
        for (ItemStack stack : leftovers) {
            StackData.capture(stack, names)
                .writeTo(out);
        }
        out.flush();
        return bytes.toByteArray();
    }

    private static void encodeAnalysis(DataOutputStream out, RecipeAnalysis analysis, ItemNames names)
        throws IOException {
        if (analysis == null) {
            out.writeBoolean(false);
            return;
        }
        out.writeBoolean(true);
        out.writeInt(analysis.getRecipeCount());
        Map<ItemKey, Integer> depths = analysis.getDepths();
        List<ItemKey> keys = new ArrayList<ItemKey>(depths.keySet());
        Map<ItemKey, String> keyTexts = new LinkedHashMap<ItemKey, String>();
        for (ItemKey key : keys) {
            keyTexts.put(key, RecipeAnalysis.keyText(key, names));
        }
        keys.sort(
            (first, second) -> keyTexts.get(first)
                .compareTo(keyTexts.get(second)));
        out.writeInt(keys.size());
        Set<ItemKey> cycles = analysis.getCycleItems();
        for (ItemKey key : keys) {
            writeItemKey(out, key, names);
            out.writeInt(depths.get(key));
            out.writeBoolean(cycles.contains(key));
        }
        List<ItemKey> order = analysis.getDepthOrder();
        out.writeInt(order.size());
        for (ItemKey key : order) {
            writeItemKey(out, key, names);
        }
    }

    private static RecipeAnalysis decodeAnalysis(DataInputStream in, ItemNames names) throws IOException {
        boolean present = in.readBoolean();
        if (!present) {
            return null;
        }
        int recipeCount = readCount(in, 1, MAX_COUNT);
        int keyCount = readCount(in, 1, MAX_ENTRIES);
        Map<ItemKey, Integer> depths = new LinkedHashMap<ItemKey, Integer>();
        Set<ItemKey> cycles = new LinkedHashSet<ItemKey>();
        boolean complete = true;
        for (int i = 0; i < keyCount; i++) {
            ItemKey key = readItemKey(in, names);
            int depth = in.readInt();
            boolean cycle = in.readBoolean();
            if (key == null) {
                complete = false;
            } else {
                depths.put(key, Integer.valueOf(depth));
                if (cycle) {
                    cycles.add(key);
                }
            }
        }
        int orderCount = readCount(in, 1, MAX_ENTRIES);
        List<ItemKey> order = new ArrayList<ItemKey>(orderCount);
        for (int i = 0; i < orderCount; i++) {
            ItemKey key = readItemKey(in, names);
            if (key == null) {
                complete = false;
            } else {
                order.add(key);
            }
        }
        if (!complete) {
            return null;
        }
        if (order.size() != depths.size()) {
            return null;
        }
        return new RecipeAnalysis(recipeCount, depths, cycles, order);
    }

    private static void writeItemKey(DataOutputStream out, ItemKey key, ItemNames names) throws IOException {
        Item item = key.getItem();
        out.writeBoolean(item != null);
        if (item != null) {
            NbtCodec.writeString(out, names.nameOf(item));
        }
        out.writeInt(key.getDamage());
        net.minecraft.nbt.NBTTagCompound tag = key.getTag();
        if (tag == null) {
            out.writeInt(-1);
        } else {
            byte[] encoded = NbtCodec.encode(tag);
            out.writeInt(encoded.length);
            out.write(encoded);
        }
    }

    private static ItemKey readItemKey(DataInputStream in, ItemNames names) throws IOException {
        boolean hasItem = in.readBoolean();
        String name = hasItem ? NbtCodec.readString(in) : null;
        int damage = in.readInt();
        int tagLength = in.readInt();
        byte[] tagBytes = null;
        if (tagLength >= 0) {
            if (tagLength > 16 * 1024 * 1024 || tagLength > in.available()) {
                throw new IOException("invalid NBT length in item key");
            }
            tagBytes = new byte[tagLength];
            in.readFully(tagBytes);
        } else if (tagLength != -1) {
            throw new IOException("invalid NBT marker in item key");
        }
        Item item = null;
        if (hasItem) {
            if (name == null) {
                return null;
            }
            item = names.itemOf(name);
            if (item == null) {
                return null;
            }
        } else {
            return null;
        }
        ItemStack stack = new ItemStack(item, 1, damage);
        if (tagBytes != null) {
            stack.stackTagCompound = NbtCodec.decode(tagBytes);
        }
        return ItemKey.of(stack);
    }

    private static int readCount(DataInputStream in, int minimumBytesPerItem, int maximum) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > maximum) {
            throw new IOException("invalid cache count " + count);
        }
        if (minimumBytesPerItem > 0 && (long) count * minimumBytesPerItem > in.available()) {
            throw new IOException("cache count exceeds remaining data");
        }
        return count;
    }
}
