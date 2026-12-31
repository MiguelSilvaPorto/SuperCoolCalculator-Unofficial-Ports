/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Blueprint material counting adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/blueprint/BlueprintMaterials.java, with the 1.7.10 block metadata rules of this port.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Counts the items a blueprint of blocks needs and keeps the notes about what is not a list line. */
public final class BlueprintMaterials {

    public static final long MAX_COUNT = 2305843009213693951L;
    public static final int MAX_UNKNOWN = 64;
    public static final int MAX_NO_ITEM_SENT = 12;
    public static final long MAX_LINE_AMOUNT = 1000000L;
    public static final int MAX_LINES_SENT = 256;

    private BlueprintMaterials() {}

    private static Block block(String name) {
        try {
            return (Block) Block.blockRegistry.getObject("minecraft:" + name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Item item(String name) {
        try {
            Object value = net.minecraft.item.Item.itemRegistry.getObject("minecraft:" + name);
            return value instanceof Item ? (Item) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Vanilla blocks read from the registry so the rules also work without preloaded static fields. */
    private static final class B {

        static final Block air = block("air");
        static final Block double_stone_slab = block("double_stone_slab");
        static final Block stone_slab = block("stone_slab");
        static final Block double_wooden_slab = block("double_wooden_slab");
        static final Block wooden_slab = block("wooden_slab");
        static final Block wooden_door = block("wooden_door");
        static final Block iron_door = block("iron_door");
        static final Block bed = block("bed");
        static final Block double_plant = block("double_plant");
        static final Block snow_layer = block("snow_layer");
        static final Block log = block("log");
        static final Block log2 = block("log2");
        static final Block leaves = block("leaves");
        static final Block leaves2 = block("leaves2");
        static final Block sapling = block("sapling");
        static final Block wool = block("wool");
        static final Block carpet = block("carpet");
        static final Block stained_hardened_clay = block("stained_hardened_clay");
        static final Block stained_glass = block("stained_glass");
        static final Block stained_glass_pane = block("stained_glass_pane");
        static final Block red_flower = block("red_flower");
        static final Block tallgrass = block("tallgrass");
        static final Block monster_egg = block("monster_egg");
        static final Block planks = block("planks");
        static final Block stonebrick = block("stonebrick");
        static final Block sandstone = block("sandstone");
        static final Block quartz_block = block("quartz_block");
        static final Block cobblestone_wall = block("cobblestone_wall");
        static final Block yellow_flower = block("yellow_flower");
        static final Block piston_head = block("piston_head");
        static final Block piston_extension = block("piston_extension");
        static final Block water = block("water");
        static final Block lava = block("lava");
        static final Block flowing_water = block("flowing_water");
        static final Block flowing_lava = block("flowing_lava");

        private B() {}
    }

    private static final class I {

        static final Item wooden_door = item("wooden_door");
        static final Item iron_door = item("iron_door");
        static final Item bed = item("bed");
        static final Item snowball = item("snowball");

        private I() {}
    }

    /** One buildable block as its item and metadata, or null when it has no item. */
    public static ItemKey itemFor(Block block, int meta) {
        if (block == null || block == B.air) {
            return null;
        }
        Item item = null;
        int itemMeta = itemMeta(block, meta);
        if (block == B.double_stone_slab) {
            item = Item.getItemFromBlock(B.stone_slab);
            itemMeta = meta & 7;
        } else if (block == B.double_wooden_slab) {
            item = Item.getItemFromBlock(B.wooden_slab);
            itemMeta = meta & 7;
        } else if (block == B.wooden_door) {
            if ((meta & 8) != 0) {
                return null;
            }
            item = I.wooden_door;
            itemMeta = 0;
        } else if (block == B.iron_door) {
            if ((meta & 8) != 0) {
                return null;
            }
            item = I.iron_door;
            itemMeta = 0;
        } else if (block == B.bed) {
            if ((meta & 8) != 0) {
                return null;
            }
            item = I.bed;
            itemMeta = 0;
        } else if (block == B.double_plant) {
            if ((meta & 8) != 0) {
                return null;
            }
            item = Item.getItemFromBlock(B.double_plant);
            itemMeta = meta & 7;
        } else if (block == B.snow_layer) {
            item = Item.getItemFromBlock(B.snow_layer);
            if (item == null) {
                item = I.snowball;
            }
            itemMeta = 0;
        } else {
            item = Item.getItemFromBlock(block);
        }
        if (item == null) {
            return null;
        }
        return ItemKey.of(new ItemStack(item, 1, itemMeta));
    }

    /** Number of items one placed block needs; double slabs need two. */
    public static long perBlock(Block block, int meta) {
        if (block == B.double_stone_slab || block == B.double_wooden_slab) {
            return 2L;
        }
        if (block == B.snow_layer) {
            return Math.max(1, Math.min(8, (meta & 7) + 1));
        }
        return 1L;
    }

    private static int itemMeta(Block block, int meta) {
        if (block == B.log || block == B.log2 || block == B.leaves || block == B.leaves2 || block == B.sapling) {
            return meta & 3;
        }
        if (block == B.wool || block == B.carpet
            || block == B.stained_hardened_clay
            || block == B.stained_glass
            || block == B.stained_glass_pane
            || block == B.double_plant
            || block == B.red_flower
            || block == B.tallgrass
            || block == B.monster_egg
            || block == B.planks
            || block == B.stonebrick
            || block == B.sandstone
            || block == B.quartz_block
            || block == B.stone_slab
            || block == B.wooden_slab
            || block == B.cobblestone_wall) {
            return meta & (block == B.wool || block == B.carpet
                || block == B.stained_hardened_clay
                || block == B.stained_glass
                || block == B.stained_glass_pane
                || block == B.red_flower ? 15 : 7);
        }
        if (block == B.yellow_flower) {
            return 0;
        }
        String name = block.getClass()
            .getName();
        if (name.startsWith("net.minecraft.block.")) {
            return 0;
        }
        return meta & 15;
    }

    private static boolean silent(Block block) {
        return block == B.air || block == B.piston_head || block == B.piston_extension;
    }

    private static boolean liquid(Block block) {
        return block instanceof BlockLiquid || block == B.water
            || block == B.lava
            || block == B.flowing_water
            || block == B.flowing_lava;
    }

    private static String blockName(Block block) {
        try {
            Object name = Block.blockRegistry.getNameForObject(block);
            if (name != null) {
                String text = String.valueOf(name);
                if (!text.isEmpty()) {
                    return text;
                }
            }
        } catch (Throwable ignored) {
            // fall through
        }
        String unlocalized = block.getUnlocalizedName();
        return unlocalized == null ? "?" : unlocalized;
    }

    public static final class Builder {

        private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        private final Map<String, Long> noItem = new LinkedHashMap<String, Long>();
        private final List<String> unknown = new ArrayList<String>();
        private long blocks;
        private long fluids;

        public void block(Block block, int meta, long count) {
            if (count <= 0L || block == null || silent(block)) {
                return;
            }
            blocks += count;
            if (liquid(block)) {
                fluids += count;
                return;
            }
            if ((block == B.wooden_door || block == B.iron_door || block == B.bed || block == B.double_plant)
                && (meta & 8) != 0) {
                // The lower half already counts the item; the upper half is only a block.
                return;
            }
            long copies = count * perBlock(block, meta);
            ItemKey key = itemFor(block, meta);
            if (key == null) {
                String name = blockName(block);
                Long current = noItem.get(name);
                noItem.put(name, Math.min(MAX_COUNT, (current == null ? 0L : current.longValue()) + count));
            } else {
                merge(items, key, copies);
            }
        }

        public void item(Item item, long count) {
            item(item, 0, count);
        }

        public void item(Item item, int damage, long count) {
            if (item == null || count <= 0L) {
                return;
            }
            ItemKey key = ItemKey.of(new ItemStack(item, 1, damage));
            if (key != null) {
                merge(items, key, count);
            }
        }

        public void item(ItemStack stack, long count) {
            if (stack == null || stack.getItem() == null || count <= 0L) {
                return;
            }
            ItemKey key = ItemKey.of(stack);
            if (key != null) {
                merge(items, key, count);
            }
        }

        public void unknown(String name) {
            if (unknown.size() < MAX_UNKNOWN) {
                unknown.add(name == null ? "" : name);
            }
        }

        private static void merge(Map<ItemKey, Long> map, ItemKey key, long amount) {
            if (key == null || amount <= 0L) {
                return;
            }
            Long current = map.get(key);
            long total = current == null ? amount : current.longValue() + amount;
            map.put(key, Math.min(MAX_COUNT, total));
        }

        public Result build(String name) {
            List<Map.Entry<ItemKey, Long>> entries = new ArrayList<Map.Entry<ItemKey, Long>>(items.entrySet());
            entries.sort(new Comparator<Map.Entry<ItemKey, Long>>() {

                @Override
                public int compare(Map.Entry<ItemKey, Long> first, Map.Entry<ItemKey, Long> second) {
                    return Long.compare(
                        second.getValue()
                            .longValue(),
                        first.getValue()
                            .longValue());
                }
            });
            Map<ItemKey, Long> sorted = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : entries) {
                sorted.put(entry.getKey(), entry.getValue());
            }
            return new Result(name == null ? "" : name, sorted, blocks, noItem, fluids, unknown);
        }
    }

    /** Result of reading a blueprint or material list. */
    public static final class Result {

        private final String name;
        private final Map<ItemKey, Long> items;
        private final long blocks;
        private final Map<String, Long> noItem;
        private final long fluids;
        private final List<String> unknown;

        public Result(String name, Map<ItemKey, Long> items, long blocks, Map<String, Long> noItem, long fluids,
            List<String> unknown) {
            this.name = name == null ? "" : name;
            this.items = items == null ? Collections.<ItemKey, Long>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(items));
            this.blocks = Math.max(0L, blocks);
            this.noItem = noItem == null ? Collections.<String, Long>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<String, Long>(noItem));
            this.fluids = Math.max(0L, fluids);
            this.unknown = unknown == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(unknown));
        }

        public String name() {
            return name;
        }

        public Map<ItemKey, Long> items() {
            return items;
        }

        public long blocks() {
            return blocks;
        }

        public Map<String, Long> noItem() {
            return noItem;
        }

        public long fluids() {
            return fluids;
        }

        public List<String> unknown() {
            return unknown;
        }

        public boolean isEmpty() {
            return items.isEmpty();
        }

        /** Original NBT shape of a blueprint result, with at most {@code maxLines} item lines. */
        public NBTTagCompound write(int maxLines) {
            NBTTagCompound tag = new NBTTagCompound();
            String safeName = name.trim();
            if (safeName.length() > OrderBook.MAX_NAME) {
                safeName = safeName.substring(0, OrderBook.MAX_NAME);
            }
            tag.setString("name", safeName);
            NBTTagList lines = new NBTTagList();
            int dropped = 0;
            int limit = Math.max(0, maxLines);
            for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
                ItemKey key = entry.getKey();
                String encoded = TerminalItemCodec.encodeKey(key);
                if (encoded == null || encoded.length() > OrderBook.MAX_KEY_CHARS) {
                    continue;
                }
                if (lines.tagCount() >= limit) {
                    dropped++;
                    continue;
                }
                NBTTagCompound line = new NBTTagCompound();
                line.setString("k", encoded);
                line.setLong(
                    "n",
                    Math.max(
                        1L,
                        Math.min(
                            MAX_LINE_AMOUNT,
                            entry.getValue()
                                .longValue())));
                lines.appendTag(line);
            }
            tag.setTag("lines", lines);
            tag.setInteger("dropped", dropped);
            tag.setLong("blocks", blocks);
            tag.setLong("fluids", fluids);
            NBTTagList noItemList = new NBTTagList();
            for (Map.Entry<String, Long> entry : noItem.entrySet()) {
                if (noItemList.tagCount() >= MAX_NO_ITEM_SENT) {
                    break;
                }
                NBTTagCompound item = new NBTTagCompound();
                item.setString("b", entry.getKey());
                item.setLong(
                    "n",
                    entry.getValue()
                        .longValue());
                noItemList.appendTag(item);
            }
            tag.setTag("noitem", noItemList);
            tag.setInteger("unknown", unknown.size());
            return tag;
        }

        /** Reads a result written by {@link #write(int)} or sent by the server. */
        public static Result read(NBTTagCompound tag) {
            if (tag == null) {
                return new Result(
                    "",
                    Collections.<ItemKey, Long>emptyMap(),
                    0L,
                    Collections.<String, Long>emptyMap(),
                    0L,
                    Collections.<String>emptyList());
            }
            String name = OrderBook.normalizeName(tag.getString("name"));
            Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
            NBTTagList lines = tag.getTagList("lines", 10);
            for (int i = 0; i < lines.tagCount() && items.size() < MAX_LINES_SENT; i++) {
                NBTTagCompound line = lines.getCompoundTagAt(i);
                String encoded = line.getString("k");
                if (encoded.isEmpty() || encoded.length() > OrderBook.MAX_KEY_CHARS) {
                    continue;
                }
                ItemKey key = TerminalItemCodec.decodeKey(encoded);
                if (key == null) {
                    continue;
                }
                long amount = Math.max(1L, Math.min(MAX_LINE_AMOUNT, line.getLong("n")));
                Long current = items.get(key);
                items.put(key, Math.min(MAX_COUNT, (current == null ? 0L : current.longValue()) + amount));
            }
            Map<String, Long> noItem = new LinkedHashMap<String, Long>();
            NBTTagList noItems = tag.getTagList("noitem", 10);
            for (int i = 0; i < noItems.tagCount() && noItem.size() < MAX_NO_ITEM_SENT; i++) {
                NBTTagCompound entry = noItems.getCompoundTagAt(i);
                String block = entry.getString("b");
                if (!block.isEmpty()) {
                    noItem.put(block, Math.max(0L, entry.getLong("n")));
                }
            }
            List<String> unknown = new ArrayList<String>();
            int unknownCount = Math.max(0, tag.getInteger("unknown"));
            for (int i = 0; i < Math.min(unknownCount, MAX_UNKNOWN); i++) {
                unknown.add("?");
            }
            return new Result(
                name,
                items,
                Math.max(0L, tag.getLong("blocks")),
                noItem,
                Math.max(0L, tag.getLong("fluids")),
                unknown);
        }
    }
}
