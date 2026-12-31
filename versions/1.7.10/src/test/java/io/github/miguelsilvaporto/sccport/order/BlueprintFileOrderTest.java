package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Real .schem, .schematic and structure .nbt files from disk into an order list, plus bad input. */
class BlueprintFileOrderTest {

    private static void ensureBootstrap() {
        BlueprintTestSupport.ensure();
    }

    private static Block block(String name) {
        Object value = Block.blockRegistry.getObject("minecraft:" + name);
        assertNotNull(value, "missing block " + name);
        return (Block) value;
    }

    private static Item item(String name) {
        Object value = Item.itemRegistry.getObject("minecraft:" + name);
        assertNotNull(value, "missing item " + name);
        return (Item) value;
    }

    private static ItemKey key(String item, int damage) {
        return ItemKey.of(new ItemStack(item(item), 1, damage));
    }

    private static NBTTagCompound named(String name) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Name", name);
        return tag;
    }

    private static NBTTagCompound structureRoot() {
        NBTTagList palette = new NBTTagList();
        palette.appendTag(named("minecraft:stone"));
        palette.appendTag(named("minecraft:planks"));
        NBTTagList palettes = new NBTTagList();
        palettes.appendTag(palette);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("palettes", palettes);
        NBTTagList blocks = new NBTTagList();
        for (int i = 0; i < 3; i++) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("state", i == 2 ? 1 : 0);
            blocks.appendTag(entry);
        }
        root.setTag("blocks", blocks);
        return root;
    }

    private static NBTTagCompound spongeRoot() {
        NBTTagCompound palette = new NBTTagCompound();
        palette.setInteger("minecraft:stone", 0);
        palette.setInteger("minecraft:planks", 1);
        NBTTagCompound schematic = new NBTTagCompound();
        schematic.setTag("Palette", palette);
        schematic.setByteArray("BlockData", new byte[] { 0, 1, 0, 0, 1 });
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Schematic", schematic);
        return root;
    }

    private static NBTTagCompound legacyRoot(byte[] blocks, byte[] data) {
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("Width", blocks.length);
        root.setInteger("Height", 1);
        root.setInteger("Length", 1);
        root.setTag("Blocks", new NBTTagByteArray(blocks));
        if (data != null) {
            root.setTag("Data", new NBTTagByteArray(data));
        }
        return root;
    }

    private static void writeFile(Path path, NBTTagCompound root, boolean gzip) throws IOException {
        if (gzip) {
            try (FileOutputStream out = new FileOutputStream(path.toFile())) {
                CompressedStreamTools.writeCompressed(root, out);
            }
        } else {
            CompressedStreamTools.write(root, path.toFile());
        }
    }

    private static Map<ItemKey, Long> toOrderList(BlueprintMaterials.Result result) {
        NBTTagCompound written = result.write(OrderBook.MAX_LINES);
        NBTTagList raw = written.getTagList("lines", 10);
        List<OrderBook.Line> lines = new ArrayList<OrderBook.Line>();
        for (int i = 0; i < raw.tagCount(); i++) {
            NBTTagCompound line = raw.getCompoundTagAt(i);
            ItemKey key = io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec
                .decodeKey(line.getString("k"));
            assertNotNull(key);
            lines.add(new OrderBook.Line(key, line.getLong("n")));
        }
        OrderBook book = new OrderBook();
        String id = book.put(new OrderBook.OrderList("", written.getString("name"), true, lines));
        assertNotNull(id, "the saved order list must fit the order book");
        OrderBook.OrderList stored = OrderBook.OrderList.read(book.byId(id).write());
        Map<ItemKey, Long> out = new LinkedHashMap<ItemKey, Long>();
        for (OrderBook.Line line : stored.lines()) {
            out.put(line.key(), Long.valueOf(line.amount()));
        }
        return out;
    }

    private static Map<ItemKey, Long> map(Object... pairs) {
        Map<ItemKey, Long> out = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            out.put((ItemKey) pairs[i], (Long) pairs[i + 1]);
        }
        return out;
    }

    @Test
    void realSchematicStructureAndSpongeFilesReachAnOrderListBothGzipAndRaw(@TempDir Path dir) throws Exception {
        ensureBootstrap();
        ItemKey stone = key("stone", 0);
        ItemKey planks = key("planks", 0);
        ItemKey slab = key("stone_slab", 3);
        ItemKey stoneBlockKey = key("stone", 0);
        assertNotNull(block("stone"));

        NBTTagCompound structure = structureRoot();
        NBTTagCompound sponge = spongeRoot();
        NBTTagCompound legacy = legacyRoot(
            new byte[] { 1, 0, 44, 5 },
            new byte[] { 0x00, 0x03 });

        for (boolean gzip : new boolean[] { true, false }) {
            String suffix = gzip ? ".nbt" : "-raw.nbt";
            Path structureFile = dir.resolve("house" + suffix);
            writeFile(structureFile, structure, gzip);
            BlueprintMaterials.Result fromStructure = BlueprintFiles.read(structureFile);
            assertEquals(3L, fromStructure.blocks());
            assertEquals(map(stoneBlockKey, 2L, planks, 1L), toOrderList(fromStructure));

            String schemSuffix = gzip ? ".schem" : "-raw.schem";
            Path spongeFile = dir.resolve("tower" + schemSuffix);
            writeFile(spongeFile, sponge, gzip);
            BlueprintMaterials.Result fromSponge = BlueprintFiles.read(spongeFile);
            assertEquals(5L, fromSponge.blocks());
            assertEquals(map(stoneBlockKey, 3L, planks, 2L), toOrderList(fromSponge));

            String legacySuffix = gzip ? ".schematic" : "-raw.schematic";
            Path legacyFile = dir.resolve("old" + legacySuffix);
            writeFile(legacyFile, legacy, gzip);
            BlueprintMaterials.Result fromLegacy = BlueprintFiles.read(legacyFile);
            assertEquals(3L, fromLegacy.blocks());
            assertEquals(map(stoneBlockKey, 1L, slab, 1L, planks, 1L), toOrderList(fromLegacy));
        }
    }

    @Test
    void bigSchematicFileIsReadCompletely(@TempDir Path dir) throws Exception {
        ensureBootstrap();
        byte[] blocks = new byte[500000];
        Arrays.fill(blocks, (byte) 1);
        Path big = dir.resolve("big.schematic");
        writeFile(big, legacyRoot(blocks, null), true);
        BlueprintMaterials.Result result = BlueprintFiles.read(big);
        assertEquals(500000L, result.blocks());
        assertEquals(
            Long.valueOf(500000L),
            toOrderList(result)
                .get(key("stone", 0)));
    }

    @Test
    void oversizedFileIsRefusedBeforeReading(@TempDir Path dir) throws Exception {
        ensureBootstrap();
        Path huge = dir.resolve("huge.schem");
        RandomAccessFile file = new RandomAccessFile(huge.toFile(), "rw");
        try {
            file.setLength(BlueprintFiles.MAX_FILE + 1L);
        } finally {
            file.close();
        }
        IOException error = assertThrows(IOException.class, () -> BlueprintFiles.read(huge));
        assertTrue(
            error.getMessage()
                .contains("large"),
            error.getMessage());
    }

    @Test
    void brokenFilesAreRejectedWithoutCrashing(@TempDir Path dir) throws Exception {
        ensureBootstrap();
        Path garbage = dir.resolve("garbage.nbt");
        Files.write(garbage, "this is not NBT at all".getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> BlueprintFiles.read(garbage));

        Path notCompound = dir.resolve("notcompound.nbt");
        Files.write(notCompound, new byte[] { 1, 0, 0 });
        assertThrows(IOException.class, () -> BlueprintFiles.read(notCompound));

        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("foo", "bar");
        Path unknownFile = dir.resolve("unknown.schem");
        writeFile(unknownFile, unknown, true);
        assertThrows(IOException.class, () -> BlueprintFiles.read(unknownFile));

        Path truncatedGzip = dir.resolve("truncated.nbt");
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            DataOutputStream out = new DataOutputStream(gzip);
            CompressedStreamTools.write(structureRoot(), out);
            out.flush();
        }
        byte[] all = compressed.toByteArray();
        Files.write(truncatedGzip, Arrays.copyOf(all, Math.max(4, all.length / 2)));
        assertThrows(IOException.class, () -> BlueprintFiles.read(truncatedGzip));

        Path truncatedRaw = dir.resolve("truncated-raw.nbt");
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        DataOutputStream rawOut = new DataOutputStream(raw);
        CompressedStreamTools.write(structureRoot(), rawOut);
        rawOut.flush();
        byte[] rawBytes = raw.toByteArray();
        Files.write(truncatedRaw, Arrays.copyOf(rawBytes, rawBytes.length / 2));
        assertThrows(IOException.class, () -> BlueprintFiles.read(truncatedRaw));

        // AddBlocks shorter than Blocks must not throw IndexOutOfBounds.
        NBTTagCompound shortAdd = new NBTTagCompound();
        shortAdd.setTag("Blocks", new NBTTagByteArray(new byte[] { 1, 1, 1 }));
        shortAdd.setTag("AddBlocks", new NBTTagByteArray(new byte[] { 0 }));
        Path shortAddFile = dir.resolve("shortadd.schematic");
        writeFile(shortAddFile, shortAdd, true);
        assertEquals(
            3L,
            BlueprintFiles.read(shortAddFile)
                .blocks());
    }

    @Test
    void hostileNbtSizesAndPaletteIdsAreHandledSafely(@TempDir Path dir) throws Exception {
        ensureBootstrap();

        // A sponge palette id of Integer.MAX_VALUE used to allocate a 16 GB array.
        NBTTagCompound palette = new NBTTagCompound();
        palette.setInteger("minecraft:stone", Integer.MAX_VALUE);
        NBTTagCompound schematic = new NBTTagCompound();
        schematic.setTag("Palette", palette);
        schematic.setByteArray(
            "BlockData",
            new byte[] { (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0x07 });
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Schematic", schematic);
        Path hugeId = dir.resolve("hugeid.schem");
        writeFile(hugeId, root, true);
        BlueprintMaterials.Result result = BlueprintFiles.read(hugeId);
        assertEquals(
            Long.valueOf(1L),
            toOrderList(result)
                .get(key("stone", 0)));

        Path absurdLength = dir.resolve("absurd.nbt");
        ByteArrayOutputStream gz = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(new GZIPOutputStream(gz));
        out.writeByte(10);
        out.writeUTF("");
        out.writeByte(7);
        out.writeUTF("Blocks");
        out.writeInt(Integer.MAX_VALUE);
        out.flush();
        byte[] nbt = gz.toByteArray();
        Files.write(absurdLength, nbt);
        assertThrows(IOException.class, () -> BlueprintFiles.read(absurdLength));

        Path hugeList = dir.resolve("hugelist.nbt");
        ByteArrayOutputStream listGz = new ByteArrayOutputStream();
        DataOutputStream listOut = new DataOutputStream(new GZIPOutputStream(listGz));
        listOut.writeByte(10);
        listOut.writeUTF("");
        listOut.writeByte(9);
        listOut.writeUTF("blocks");
        listOut.writeByte(10);
        listOut.writeInt(70_000_000);
        listOut.flush();
        Files.write(hugeList, listGz.toByteArray());
        assertThrows(IOException.class, () -> BlueprintFiles.read(hugeList));
    }
}
