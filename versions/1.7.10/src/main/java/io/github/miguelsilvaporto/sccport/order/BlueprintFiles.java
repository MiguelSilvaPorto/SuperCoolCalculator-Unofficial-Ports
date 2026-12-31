/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Blueprint file reading adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/blueprint/BlueprintFiles.java, for the 1.7.10 formats this game actually has:
 * MCEdit/WorldEdit/Schematica .schematic (numeric ids), Sponge .schem and modern NBT are read
 * best effort; Litematica files use a long-array tag that 1.7.10 NBT does not have.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;

/** Finds blueprint file kinds and turns them into material lists. */
public final class BlueprintFiles {

    public static final long MAX_FILE = 64L * 1024L * 1024L;
    private static final long MAX_NBT_BYTES = MAX_FILE;
    private static final int MAX_NBT_DEPTH = 64;
    private static final int MAX_LIST_ENTRIES = 2000000;
    private static final String LIST_DEV_FIELD = "tagList";
    private static final String LIST_SRG_FIELD = "field_74747_a";

    private BlueprintFiles() {}

    private static Block block(String name) {
        try {
            return (Block) Block.blockRegistry.getObject("minecraft:" + name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Registry lookups keep the parser working without preloaded vanilla static fields. */
    private static final class B {

        static final Block air = block("air");
        static final Block stone_slab = block("stone_slab");
        static final Block wooden_slab = block("wooden_slab");
        static final Block double_stone_slab = block("double_stone_slab");
        static final Block double_wooden_slab = block("double_wooden_slab");
        static final Block grass = block("grass");
        static final Block stonebrick = block("stonebrick");
        static final Block planks = block("planks");
        static final Block log = block("log");
        static final Block log2 = block("log2");
        static final Block leaves = block("leaves");
        static final Block leaves2 = block("leaves2");
        static final Block sapling = block("sapling");
        static final Block wool = block("wool");
        static final Block carpet = block("carpet");
        static final Block stained_glass = block("stained_glass");
        static final Block stained_glass_pane = block("stained_glass_pane");
        static final Block stained_hardened_clay = block("stained_hardened_clay");
        static final Block redstone_wire = block("redstone_wire");
        static final Block reeds = block("reeds");
        static final Block nether_wart = block("nether_wart");
        static final Block torch = block("torch");

        private B() {}
    }

    private static final class Pick {

        final Block block;
        final int meta;

        Pick(Block block, int meta) {
            this.block = block;
            this.meta = meta;
        }
    }

    /** Returns the kind label key suffix (list, litematica, structure, worldedit) or null. */
    public static String kind(Path path) {
        if (path == null) {
            return null;
        }
        String name = path.getFileName()
            .toString()
            .toLowerCase(Locale.ROOT);
        if (name.endsWith(".litematic")) {
            return "litematica";
        }
        if (name.endsWith(".nbt")) {
            return "structure";
        }
        if (name.endsWith(".schem") || name.endsWith(".schematic")) {
            return "worldedit";
        }
        if (name.endsWith(".txt") || name.endsWith(".csv")) {
            return "list";
        }
        return null;
    }

    public static BlueprintMaterials.Result read(Path path) throws IOException {
        if (path == null) {
            throw new IOException("no file");
        }
        if (Files.size(path) > MAX_FILE) {
            throw new IOException("file too large");
        }
        String fileName = path.getFileName()
            .toString();
        String baseName = fileName;
        int dot = baseName.lastIndexOf('.');
        if (dot > 0) {
            baseName = baseName.substring(0, dot);
        }
        String kind = kind(path);
        if ("list".equals(kind)) {
            byte[] bytes = Files.readAllBytes(path);
            return BlueprintText.parse(new String(bytes, StandardCharsets.UTF_8), baseName);
        }
        if ("litematica".equals(kind)) {
            throw new IOException("Litematica is not available for Minecraft 1.7.10");
        }
        NBTTagCompound root;
        try {
            root = readNbt(path);
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException("not an NBT file: " + e.getMessage());
        }
        try {
            return read(root, baseName);
        } catch (RuntimeException e) {
            throw new IOException("broken blueprint: " + e.getMessage());
        }
    }

    static NBTTagCompound readNbt(Path path) throws IOException {
        if (Files.size(path) > MAX_FILE) {
            throw new IOException("file too large");
        }
        InputStream raw = new BufferedInputStream(new FileInputStream(path.toFile()));
        try {
            raw.mark(2);
            int first = raw.read();
            int second = raw.read();
            raw.reset();
            InputStream content = first == 0x1f && second == 0x8b ? new GZIPInputStream(raw) : raw;
            BoundedInputStream bounded = new BoundedInputStream(content, MAX_NBT_BYTES);
            DataInputStream input = new DataInputStream(bounded);
            try {
                return readCompoundRoot(input, bounded);
            } catch (IOException e) {
                throw new IOException("not an NBT file: " + e.getMessage());
            } catch (RuntimeException e) {
                throw new IOException(
                    "not an NBT file: " + (e.getMessage() == null ? e.getClass()
                        .getSimpleName() : e.getMessage()));
            } finally {
                input.close();
            }
        } finally {
            raw.close();
        }
    }

    private static final class BoundedInputStream extends FilterInputStream {

        private final long max;
        private long count;

        BoundedInputStream(InputStream in, long max) {
            super(in);
            this.max = max;
        }

        long remaining() {
            return Math.max(0L, max - count);
        }

        @Override
        public int read() throws IOException {
            if (count >= max) {
                throw new IOException("NBT is too large");
            }
            int value = in.read();
            if (value >= 0) {
                count++;
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (buffer == null) {
                throw new NullPointerException();
            }
            if (offset < 0 || length < 0 || offset + length > buffer.length) {
                throw new IndexOutOfBoundsException();
            }
            if (length == 0) {
                return 0;
            }
            if (count >= max) {
                throw new IOException("NBT is too large");
            }
            int allowed = (int) Math.min(length, max - count);
            int read = in.read(buffer, offset, allowed);
            if (read > 0) {
                count += read;
            }
            return read;
        }
    }

    private static NBTTagCompound readCompoundRoot(DataInputStream input, BoundedInputStream bounded)
        throws IOException {
        byte type = input.readByte();
        if (type != 10) {
            throw new IOException("root tag must be a compound");
        }
        input.readUTF();
        if (bounded.remaining() <= 0L) {
            throw new IOException("empty compound");
        }
        NBTTagCompound root = new NBTTagCompound();
        readCompoundEntries(input, bounded, root, 1);
        return root;
    }

    private static void readCompoundEntries(DataInputStream input, BoundedInputStream bounded, NBTTagCompound target,
        int depth) throws IOException {
        if (depth > MAX_NBT_DEPTH) {
            throw new IOException("NBT is nested too deeply");
        }
        while (true) {
            byte type = input.readByte();
            if (type == 0) {
                return;
            }
            if (type < 1 || type > 11) {
                throw new IOException("unknown NBT tag type " + type);
            }
            String name = input.readUTF();
            target.setTag(name, readTagPayload(input, bounded, type, depth));
        }
    }

    private static NBTBase readTagPayload(DataInputStream input, BoundedInputStream bounded, int type, int depth)
        throws IOException {
        if (depth > MAX_NBT_DEPTH) {
            throw new IOException("NBT is nested too deeply");
        }
        switch (type) {
            case 1:
                return new NBTTagByte(input.readByte());
            case 2:
                return new NBTTagShort(input.readShort());
            case 3:
                return new NBTTagInt(input.readInt());
            case 4:
                return new NBTTagLong(input.readLong());
            case 5:
                return new NBTTagFloat(input.readFloat());
            case 6:
                return new NBTTagDouble(input.readDouble());
            case 7: {
                int length = input.readInt();
                if (length < 0 || length > MAX_NBT_BYTES || length > bounded.remaining()) {
                    throw new IOException("NBT byte array is too large: " + length);
                }
                byte[] bytes = new byte[length];
                input.readFully(bytes);
                return new NBTTagByteArray(bytes);
            }
            case 8:
                return new NBTTagString(input.readUTF());
            case 9: {
                byte elementType = input.readByte();
                int count = input.readInt();
                if (count < 0 || count > MAX_LIST_ENTRIES) {
                    throw new IOException("NBT list is too large: " + count);
                }
                if (count == 0) {
                    return new NBTTagList();
                }
                if (elementType < 1 || elementType > 11) {
                    throw new IOException("bad NBT list element type " + elementType);
                }
                int minimum = minimumElementBytes(elementType);
                if (minimum <= 0 || (long) count * minimum > bounded.remaining()) {
                    throw new IOException("NBT list does not fit: " + count);
                }
                NBTTagList list = new NBTTagList();
                for (int i = 0; i < count; i++) {
                    list.appendTag(readTagPayload(input, bounded, elementType, depth + 1));
                }
                return list;
            }
            case 10: {
                NBTTagCompound compound = new NBTTagCompound();
                readCompoundEntries(input, bounded, compound, depth + 1);
                return compound;
            }
            case 11: {
                int length = input.readInt();
                if (length < 0 || length > MAX_NBT_BYTES / 4L || (long) length * 4L > bounded.remaining()) {
                    throw new IOException("NBT int array is too large: " + length);
                }
                int[] values = new int[length];
                for (int i = 0; i < length; i++) {
                    values[i] = input.readInt();
                }
                return new NBTTagIntArray(values);
            }
            default:
                throw new IOException("unknown NBT tag type " + type);
        }
    }

    private static int minimumElementBytes(int type) {
        switch (type) {
            case 1:
                return 1;
            case 2:
                return 2;
            case 3:
            case 5:
                return 4;
            case 4:
            case 6:
                return 8;
            case 7:
                return 4;
            case 8:
                return 2;
            case 9:
                return 5;
            case 10:
                return 1;
            case 11:
                return 4;
            default:
                return 0;
        }
    }

    public static BlueprintMaterials.Result read(NBTTagCompound root, String name) throws IOException {
        BlueprintMaterials.Builder builder = new BlueprintMaterials.Builder();
        if (root == null) {
            throw new IOException("empty blueprint");
        }
        if (root.hasKey("Regions", 10)) {
            throw new IOException("Litematica is not available for Minecraft 1.7.10");
        }
        if (root.hasKey("blocks", 9)) {
            structure(root, builder);
        } else if (root.hasKey("Schematic", 10)) {
            sponge(root.getCompoundTag("Schematic"), builder);
        } else if (root.hasKey("Blocks", 7)) {
            legacyNumeric(root, builder);
        } else if (root.hasKey("Palette", 10) || root.hasKey("Blocks", 10)) {
            sponge(root, builder);
        } else {
            throw new IOException("unknown blueprint format");
        }
        return builder.build(name);
    }

    private static void legacyNumeric(NBTTagCompound root, BlueprintMaterials.Builder builder) throws IOException {
        byte[] blocks = bytes(root, "Blocks");
        if (blocks == null || blocks.length == 0) {
            return;
        }
        byte[] data = bytes(root, "Data");
        byte[] add = bytes(root, "AddBlocks");
        for (int i = 0; i < blocks.length; i++) {
            int id = blocks[i] & 0xFF;
            if (add != null && (i >> 1) < add.length) {
                int packed = add[i >> 1] & 0xFF;
                int high = (i & 1) == 0 ? packed & 0xF : (packed >>> 4) & 0xF;
                id |= high << 8;
            }
            if (id == 0) {
                continue;
            }
            Block block;
            try {
                block = Block.getBlockById(id);
            } catch (Throwable ignored) {
                block = null;
            }
            if (block == null || block == B.air) {
                builder.unknown("block:" + id);
                continue;
            }
            int meta = 0;
            if (data != null && (i >> 1) < data.length) {
                int packed = data[i >> 1] & 0xFF;
                meta = (i & 1) == 0 ? packed & 0xF : (packed >>> 4) & 0xF;
            }
            builder.block(block, meta, 1L);
        }
    }

    private static byte[] bytes(NBTTagCompound tag, String key) {
        if (tag == null || !tag.hasKey(key, 7)) {
            return null;
        }
        try {
            return ((NBTTagByteArray) tag.getTag(key)).func_150292_c();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void structure(NBTTagCompound root, BlueprintMaterials.Builder builder) {
        NBTTagList palettes = root.getTagList("palettes", 9);
        NBTTagList palette = palettes.tagCount() > 0 ? listAt(palettes, 0) : root.getTagList("palette", 10);
        long[] counts = new long[palette == null ? 0 : palette.tagCount()];
        NBTTagList blocks = root.getTagList("blocks", 10);
        for (int i = 0; i < blocks.tagCount(); i++) {
            int state = blocks.getCompoundTagAt(i)
                .getInteger("state");
            if (state >= 0 && state < counts.length) {
                counts[state]++;
            }
        }
        addStates(palette, counts, builder);
    }

    private static NBTTagList listAt(NBTTagList list, int index) {
        if (list == null || index < 0 || index >= list.tagCount()) {
            return null;
        }
        // 1.7.10 has no public getter for a list entry that is itself a list; the field is
        // tagList in the development environment and field_74747_a in the obfuscated game.
        Object entries = listEntries(list, LIST_DEV_FIELD);
        if (!(entries instanceof java.util.List)) {
            entries = listEntries(list, LIST_SRG_FIELD);
        }
        if (!(entries instanceof java.util.List)) {
            return null;
        }
        java.util.List<?> values = (java.util.List<?>) entries;
        if (index >= values.size()) {
            return null;
        }
        Object entry = values.get(index);
        return entry instanceof NBTTagList ? (NBTTagList) entry : null;
    }

    private static Object listEntries(NBTTagList list, String fieldName) {
        try {
            java.lang.reflect.Field items = NBTTagList.class.getDeclaredField(fieldName);
            items.setAccessible(true);
            return items.get(list);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void addStates(NBTTagList palette, long[] counts, BlueprintMaterials.Builder builder) {
        if (palette == null) {
            return;
        }
        for (int i = 0; i < palette.tagCount() && i < counts.length; i++) {
            if (counts[i] <= 0L) {
                continue;
            }
            NBTTagCompound entry = palette.getCompoundTagAt(i);
            String raw = entry.getString("Name");
            if (raw.isEmpty()) {
                continue;
            }
            String key = raw;
            if (key.endsWith(":air") || key.equals("minecraft:air")) {
                continue;
            }
            Pick pick = parseBlockKey(key);
            if (pick == null) {
                builder.unknown(key);
            } else {
                builder.block(pick.block, pick.meta, counts[i]);
            }
        }
    }

    private static void sponge(NBTTagCompound root, BlueprintMaterials.Builder builder) throws IOException {
        NBTTagCompound palette;
        byte[] data;
        if (root.hasKey("Blocks", 10)) {
            NBTTagCompound blocks = root.getCompoundTag("Blocks");
            palette = blocks.getCompoundTag("Palette");
            data = bytes(blocks, "Data");
        } else {
            palette = root.getCompoundTag("Palette");
            data = root.hasKey("BlockData", 7) ? bytes(root, "BlockData") : bytes(root, "Data");
        }
        if (palette == null || palette.hasNoTags()) {
            if (root.hasKey("Blocks", 7)) {
                legacyNumeric(root, builder);
                return;
            }
            throw new IOException("old MCEdit schematic without palette");
        }
        if (data == null || data.length == 0) {
            return;
        }
        Map<String, Integer> index = new HashMap<String, Integer>();
        for (Object each : palette.func_150296_c()) {
            String key = String.valueOf(each);
            int id = palette.getInteger(key);
            index.put(key, Integer.valueOf(id));
        }
        Map<Integer, Long> counts = new HashMap<Integer, Long>();
        int at = 0;
        while (at < data.length) {
            int value = 0;
            int shift = 0;
            while (at < data.length) {
                int next = data[at++] & 0xFF;
                value |= (next & 0x7F) << shift;
                if ((next & 0x80) == 0) {
                    break;
                }
                shift += 7;
                if (shift > 35) {
                    value = -1;
                    break;
                }
            }
            if (value >= 0) {
                Long old = counts.get(Integer.valueOf(value));
                counts.put(Integer.valueOf(value), Long.valueOf(old == null ? 1L : old.longValue() + 1L));
            }
        }
        for (Map.Entry<String, Integer> entry : index.entrySet()) {
            int id = entry.getValue()
                .intValue();
            Long blocks = counts.get(Integer.valueOf(id));
            if (id < 0 || blocks == null || blocks.longValue() <= 0L) {
                continue;
            }
            String raw = entry.getKey();
            if (raw.endsWith(":air") || raw.equals("minecraft:air")) {
                continue;
            }
            Pick pick = parseBlockKey(raw);
            if (pick == null) {
                builder.unknown(raw);
            } else {
                builder.block(pick.block, pick.meta, blocks.longValue());
            }
        }
    }

    private static Pick parseBlockKey(String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.trim();
        if (key.isEmpty()) {
            return null;
        }
        boolean doubleSlab = false;
        String properties = "";
        int bracket = key.indexOf('[');
        if (bracket >= 0) {
            properties = key.substring(bracket);
            key = key.substring(0, bracket);
            if (properties.contains("type=double")) {
                doubleSlab = true;
            }
        }
        key = key.toLowerCase(Locale.ROOT);
        if (key.equals("minecraft:air") || key.endsWith(":air")) {
            return null;
        }
        // Numeric block id, optionally with metadata: "1", "1:3".
        if (key.matches("\\d+")) {
            try {
                Block block = Block.getBlockById(Integer.parseInt(key));
                return block == null || block == B.air ? null : new Pick(block, 0);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (key.matches("\\d+:\\d+")) {
            String[] parts = key.split(":");
            try {
                Block block = Block.getBlockById(Integer.parseInt(parts[0]));
                int meta = Integer.parseInt(parts[1]);
                return block == null || block == B.air ? null : new Pick(block, meta);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        Pick legacy = LegacyNames.find(key);
        if (legacy != null) {
            if (doubleSlab && (legacy.block == B.stone_slab || legacy.block == B.wooden_slab)) {
                Block doubleBlock = legacy.block == B.stone_slab ? B.double_stone_slab : B.double_wooden_slab;
                return new Pick(doubleBlock, legacy.meta);
            }
            return legacy;
        }
        try {
            Object object = Block.blockRegistry.getObject(key);
            if (!(object instanceof Block)) {
                return null;
            }
            Block block = (Block) object;
            if (block == B.air) {
                return null;
            }
            if (doubleSlab) {
                if (block == B.stone_slab) {
                    return new Pick(B.double_stone_slab, 0);
                }
                if (block == B.wooden_slab) {
                    return new Pick(B.double_wooden_slab, 0);
                }
            }
            return new Pick(block, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Common 1.12+ block names to their 1.7.10 block and metadata. */
    private static final class LegacyNames {

        private static final Map<String, Pick> MAP = new HashMap<String, Pick>();

        static {
            put("minecraft:grass_block", B.grass, 0);
            put("minecraft:stone_bricks", B.stonebrick, 0);
            put("minecraft:mossy_stone_bricks", B.stonebrick, 1);
            put("minecraft:cracked_stone_bricks", B.stonebrick, 2);
            put("minecraft:chiseled_stone_bricks", B.stonebrick, 3);
            put("minecraft:oak_planks", B.planks, 0);
            put("minecraft:spruce_planks", B.planks, 1);
            put("minecraft:birch_planks", B.planks, 2);
            put("minecraft:jungle_planks", B.planks, 3);
            put("minecraft:acacia_planks", B.planks, 4);
            put("minecraft:dark_oak_planks", B.planks, 5);
            put("minecraft:oak_log", B.log, 0);
            put("minecraft:spruce_log", B.log, 1);
            put("minecraft:birch_log", B.log, 2);
            put("minecraft:jungle_log", B.log, 3);
            put("minecraft:acacia_log", B.log2, 0);
            put("minecraft:dark_oak_log", B.log2, 1);
            put("minecraft:oak_leaves", B.leaves, 0);
            put("minecraft:spruce_leaves", B.leaves, 1);
            put("minecraft:birch_leaves", B.leaves, 2);
            put("minecraft:jungle_leaves", B.leaves, 3);
            put("minecraft:acacia_leaves", B.leaves2, 0);
            put("minecraft:dark_oak_leaves", B.leaves2, 1);
            put("minecraft:oak_sapling", B.sapling, 0);
            put("minecraft:spruce_sapling", B.sapling, 1);
            put("minecraft:birch_sapling", B.sapling, 2);
            put("minecraft:jungle_sapling", B.sapling, 3);
            put("minecraft:acacia_sapling", B.sapling, 4);
            put("minecraft:dark_oak_sapling", B.sapling, 5);
            String[] colors = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
                "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };
            for (int i = 0; i < colors.length; i++) {
                put("minecraft:" + colors[i] + "_wool", B.wool, i);
                put("minecraft:" + colors[i] + "_carpet", B.carpet, i);
                put("minecraft:" + colors[i] + "_stained_glass", B.stained_glass, i);
                put("minecraft:" + colors[i] + "_stained_glass_pane", B.stained_glass_pane, i);
                put("minecraft:" + colors[i] + "_terracotta", B.stained_hardened_clay, i);
            }
            put("minecraft:stone_slab", B.stone_slab, 0);
            put("minecraft:sandstone_slab", B.stone_slab, 1);
            put("minecraft:cobblestone_slab", B.stone_slab, 3);
            put("minecraft:brick_slab", B.stone_slab, 4);
            put("minecraft:stone_brick_slab", B.stone_slab, 5);
            put("minecraft:nether_brick_slab", B.stone_slab, 6);
            put("minecraft:quartz_slab", B.stone_slab, 7);
            put("minecraft:oak_slab", B.wooden_slab, 0);
            put("minecraft:spruce_slab", B.wooden_slab, 1);
            put("minecraft:birch_slab", B.wooden_slab, 2);
            put("minecraft:jungle_slab", B.wooden_slab, 3);
            put("minecraft:acacia_slab", B.wooden_slab, 4);
            put("minecraft:dark_oak_slab", B.wooden_slab, 5);
            put("minecraft:grass_path", B.grass, 0);
            put("minecraft:dirt_path", B.grass, 0);
            put("minecraft:redstone_wire", B.redstone_wire, 0);
            put("minecraft:sugar_cane", B.reeds, 0);
            put("minecraft:nether_wart", B.nether_wart, 0);
            put("minecraft:wall_torch", B.torch, 0);
            put("minecraft:soul_wall_torch", B.torch, 0);
        }

        private static void put(String name, Block block, int meta) {
            MAP.put(name, new Pick(block, meta));
        }

        private static Pick find(String name) {
            return MAP.get(name);
        }
    }
}
