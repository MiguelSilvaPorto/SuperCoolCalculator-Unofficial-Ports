package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

class BlueprintTest {

    private static void ensureBootstrap() {
        BlueprintTestSupport.ensure();
    }

    private static Block blockName(String name) {
        Object value = Block.blockRegistry.getObject("minecraft:" + name);
        assertTrue(value instanceof Block, "missing block " + name);
        return (Block) value;
    }

    private static Item itemName(String name) {
        Object value = Item.itemRegistry.getObject("minecraft:" + name);
        assertTrue(value instanceof Item, "missing item " + name);
        return (Item) value;
    }

    private static ItemKey keyOf(Item item, int damage) {
        ItemKey key = ItemKey.of(new ItemStack(item, 1, damage));
        assertNotNull(key);
        return key;
    }

    private static ItemKey keyOf(Block block, int meta) {
        Item item = Item.getItemFromBlock(block);
        assertNotNull(item, "missing block item for " + block);
        return keyOf(item, meta);
    }

    @Test
    void blockRulesCountSlabsDoorsBedsSnowFluidsAndSilentBlocks() {
        ensureBootstrap();
        ItemKey stone = keyOf(itemName("stone"), 0);
        ItemKey slab = keyOf(itemName("stone_slab"), 3);
        ItemKey door = keyOf(itemName("wooden_door"), 0);
        ItemKey snow = keyOf(itemName("snow_layer"), 0);
        BlueprintMaterials.Builder builder = new BlueprintMaterials.Builder();
        builder.block(blockName("air"), 0, 99L);
        builder.block(blockName("piston_head"), 0, 99L);
        builder.block(blockName("piston_extension"), 0, 99L);
        builder.block(blockName("stone"), 0, 2L);
        builder.block(blockName("double_stone_slab"), 3, 1L);
        builder.block(blockName("wooden_door"), 0, 1L);
        builder.block(blockName("wooden_door"), 8, 1L);
        builder.block(blockName("bed"), 8, 1L);
        builder.block(blockName("snow_layer"), 3, 1L);
        builder.block(blockName("water"), 0, 3L);
        BlueprintMaterials.Result result = builder.build("Test");
        assertEquals("Test", result.name());
        assertEquals(10L, result.blocks(), "silent blocks are not counted; fluids and upper halves are blocks");
        assertEquals(3L, result.fluids(), "water is counted as fluid blocks");
        assertEquals(
            Long.valueOf(2L),
            result.items()
                .get(stone));
        assertEquals(
            Long.valueOf(2L),
            result.items()
                .get(slab),
            "double slab needs two slabs");
        assertEquals(
            Long.valueOf(1L),
            result.items()
                .get(door),
            "only the lower door half needs an item");
        assertEquals(
            Long.valueOf(4L),
            result.items()
                .get(snow),
            "snow layer metadata 3 is four snow layers");
        assertTrue(
            result.noItem()
                .isEmpty());
        assertTrue(
            result.unknown()
                .isEmpty());
        assertNull(BlueprintMaterials.itemFor(blockName("air"), 0));
        assertNull(BlueprintMaterials.itemFor(blockName("wooden_door"), 8));
        assertNull(BlueprintMaterials.itemFor(blockName("bed"), 8));
        assertEquals(2L, BlueprintMaterials.perBlock(blockName("double_wooden_slab"), 0));
        assertEquals(8L, BlueprintMaterials.perBlock(blockName("snow_layer"), 7));
    }

    @Test
    void resultWriteAndReadKeepTheLineAndNoteLimits() {
        ensureBootstrap();
        Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < OrderBook.MAX_LINES + 5; i++) {
            ItemKey key = keyOf(itemName("stone"), i);
            items.put(key, Long.valueOf(OrderBook.MAX_AMOUNT + i));
        }
        Map<String, Long> noItem = new LinkedHashMap<String, Long>();
        for (int i = 0; i < BlueprintMaterials.MAX_NO_ITEM_SENT + 4; i++) {
            noItem.put("block" + i, Long.valueOf(i + 1L));
        }
        List<String> unknown = new ArrayList<String>();
        for (int i = 0; i < BlueprintMaterials.MAX_UNKNOWN + 3; i++) {
            unknown.add("missing" + i);
        }
        BlueprintMaterials.Result result = new BlueprintMaterials.Result(
            "A very long name that must be cut at the original limit",
            items,
            123L,
            noItem,
            7L,
            unknown);
        NBTTagCompound written = result.write(OrderBook.MAX_LINES);
        assertEquals(5, written.getInteger("dropped"));
        assertEquals(
            BlueprintMaterials.MAX_NO_ITEM_SENT,
            written.getTagList("noitem", 10)
                .tagCount());
        assertEquals(BlueprintMaterials.MAX_UNKNOWN + 3, written.getInteger("unknown"));
        BlueprintMaterials.Result read = BlueprintMaterials.Result.read(written);
        assertEquals(
            OrderBook.MAX_NAME,
            read.name()
                .length());
        assertEquals(
            OrderBook.MAX_LINES,
            read.items()
                .size());
        assertEquals(
            OrderBook.MAX_AMOUNT,
            read.items()
                .values()
                .iterator()
                .next()
                .longValue());
        assertEquals(123L, read.blocks());
        assertEquals(7L, read.fluids());
        assertEquals(
            BlueprintMaterials.MAX_NO_ITEM_SENT,
            read.noItem()
                .size());
        assertEquals(
            BlueprintMaterials.MAX_UNKNOWN,
            read.unknown()
                .size());
        assertTrue(
            BlueprintMaterials.Result.read(new NBTTagCompound())
                .isEmpty());
    }

    @Test
    void textParserReadsTablesCsvSimpleLinesAndUnknownItems() {
        ensureBootstrap();
        Item stoneItem = itemName("stone");
        Item planksItem = itemName("planks");
        assertNotNull(stoneItem);
        assertNotNull(planksItem);
        ItemKey stone = keyOf(stoneItem, 0);
        ItemKey planks = keyOf(planksItem, 0);

        BlueprintMaterials.Result simple = BlueprintText.parse(
            "64 minecraft:stone\nminecraft:planks x 16\n" + Item.getIdFromItem(stoneItem) + ":3, 2\nbogus_item 4\n",
            "Kit");
        assertEquals(
            Long.valueOf(64L),
            simple.items()
                .get(stone));
        assertEquals(
            Long.valueOf(16L),
            simple.items()
                .get(planks));
        assertEquals(
            Long.valueOf(2L),
            simple.items()
                .get(keyOf(stoneItem, 3)));
        assertTrue(
            simple.unknown()
                .contains("bogus_item"));

        BlueprintMaterials.Result table = BlueprintText
            .parse("Name, Count\nminecraft:stone, 30\nown_unknown, 5\n", "Table");
        assertEquals(
            Long.valueOf(30L),
            table.items()
                .get(stone));
        assertTrue(
            table.unknown()
                .contains("own_unknown"));

        BlueprintMaterials.Result missingColumn = BlueprintText
            .parse("Item, Total, Missing\nminecraft:stone, 64, 12\n", "Missing");
        assertEquals(
            Long.valueOf(12L),
            missingColumn.items()
                .get(stone),
            "the Missing column is used when present");

        BlueprintMaterials.Result csv = BlueprintText
            .parse("\"minecraft:stone\", \"1,000\"\n\"ignored_ticked\", 0\n", "CSV");
        assertEquals(
            Long.valueOf(1000L),
            csv.items()
                .get(stone));
        assertEquals(-1L, BlueprintText.number("64 foo"));
        assertEquals(64L, BlueprintText.number("64 (2 stacks)"));
        assertEquals(-1L, BlueprintText.number("not a number"));
    }

    @Test
    void fileKindsAndReadersCoverListStructureSpongeLegacyAndRejectLitematica(@TempDir Path dir) throws Exception {
        ensureBootstrap();
        assertEquals("litematica", BlueprintFiles.kind(dir.resolve("a.litematic")));
        assertEquals("structure", BlueprintFiles.kind(dir.resolve("a.nbt")));
        assertEquals("worldedit", BlueprintFiles.kind(dir.resolve("a.schem")));
        assertEquals("worldedit", BlueprintFiles.kind(dir.resolve("a.schematic")));
        assertEquals("list", BlueprintFiles.kind(dir.resolve("a.txt")));
        assertEquals("list", BlueprintFiles.kind(dir.resolve("a.csv")));
        assertNull(BlueprintFiles.kind(dir.resolve("a.json")));

        Path list = dir.resolve("materials.csv");
        Files.write(list, "minecraft:stone, 42\n".getBytes(StandardCharsets.UTF_8));
        BlueprintMaterials.Result listed = BlueprintFiles.read(list);
        assertEquals("materials", listed.name());
        assertEquals(
            Long.valueOf(42L),
            listed.items()
                .get(keyOf(itemName("stone"), 0)));

        Path litematica = dir.resolve("build.litematic");
        Files.write(litematica, new byte[] { 0 });
        IOException litematicaError = assertThrows(IOException.class, () -> BlueprintFiles.read(litematica));
        assertTrue(
            litematicaError.getMessage()
                .contains("1.7.10"));

        NBTTagCompound litematicaRoot = new NBTTagCompound();
        litematicaRoot.setTag("Regions", new NBTTagCompound());
        assertThrows(IOException.class, () -> BlueprintFiles.read(litematicaRoot, "x"));

        // 1.12 structure NBT
        NBTTagCompound structure = new NBTTagCompound();
        NBTTagList palette = new NBTTagList();
        palette.appendTag(new NBTTagCompound());
        palette.getCompoundTagAt(0)
            .setString("Name", "minecraft:stone");
        NBTTagCompound planksTag = new NBTTagCompound();
        planksTag.setString("Name", "minecraft:planks");
        palette.appendTag(planksTag);
        structure.setTag("palette", palette);
        NBTTagList blocks = new NBTTagList();
        for (int i = 0; i < 3; i++) {
            NBTTagCompound block = new NBTTagCompound();
            block.setInteger("state", i == 2 ? 1 : 0);
            blocks.appendTag(block);
        }
        structure.setTag("blocks", blocks);
        Path structureFile = dir.resolve("house.nbt");
        try (FileOutputStream out = new FileOutputStream(structureFile.toFile())) {
            CompressedStreamTools.writeCompressed(structure, out);
        }
        BlueprintMaterials.Result structured = BlueprintFiles.read(structureFile);
        assertEquals(
            Long.valueOf(2L),
            structured.items()
                .get(keyOf(itemName("stone"), 0)));
        assertEquals(
            Long.valueOf(1L),
            structured.items()
                .get(keyOf(itemName("planks"), 0)));

        // Raw NBT must be read as a fallback as well.
        NBTTagCompound rawRoot = new NBTTagCompound();
        rawRoot.setTag("palette", palette);
        rawRoot.setTag("blocks", blocks);
        Path rawFile = dir.resolve("raw.nbt");
        CompressedStreamTools.write(rawRoot, rawFile.toFile());
        assertEquals(
            2L,
            BlueprintFiles.read(rawFile)
                .items()
                .size());

        // Sponge schematic with a palette and varint block data
        NBTTagCompound sponge = new NBTTagCompound();
        NBTTagCompound schematic = new NBTTagCompound();
        NBTTagCompound spongePalette = new NBTTagCompound();
        spongePalette.setInteger("minecraft:stone", 0);
        spongePalette.setInteger("minecraft:planks", 1);
        schematic.setTag("Palette", spongePalette);
        schematic.setByteArray("BlockData", new byte[] { 0, 1, 0, 0, 1 });
        sponge.setTag("Schematic", schematic);
        Path spongeFile = dir.resolve("sponge.schem");
        try (FileOutputStream out = new FileOutputStream(spongeFile.toFile())) {
            CompressedStreamTools.writeCompressed(sponge, out);
        }
        BlueprintMaterials.Result sponged = BlueprintFiles.read(spongeFile);
        assertEquals(
            Long.valueOf(3L),
            sponged.items()
                .get(keyOf(itemName("stone"), 0)));
        assertEquals(
            Long.valueOf(2L),
            sponged.items()
                .get(keyOf(itemName("planks"), 0)));

        // Legacy MCEdit/WorldEdit .schematic with numeric ids and packed nibble data
        // Other tests of the same run may have added blocks of their own.
        int free = 255;
        while (free > 200 && net.minecraft.block.Block.blockRegistry.getObjectById(free) != null
            && net.minecraft.block.Block.blockRegistry.getObjectById(free) != net.minecraft.init.Blocks.air) {
            free--;
        }
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setInteger("Width", 2);
        legacy.setInteger("Height", 2);
        legacy.setInteger("Length", 1);
        legacy.setTag("Blocks", new NBTTagByteArray(new byte[] { 1, 0, 44, (byte) free }));
        legacy.setTag("Data", new NBTTagByteArray(new byte[] { 0x00, 0x03 }));
        Path legacyFile = dir.resolve("legacy.schematic");
        try (FileOutputStream out = new FileOutputStream(legacyFile.toFile())) {
            CompressedStreamTools.writeCompressed(legacy, out);
        }
        BlueprintMaterials.Result legacied = BlueprintFiles.read(legacyFile);
        assertEquals(
            Long.valueOf(1L),
            legacied.items()
                .get(keyOf(itemName("stone"), 0)));
        assertEquals(
            Long.valueOf(1L),
            legacied.items()
                .get(keyOf(itemName("stone_slab"), 3)));
        assertTrue(
            legacied.unknown()
                .contains("block:" + free));
    }
}
