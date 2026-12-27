package io.github.miguelsilvaporto.sccport.sky;

import java.util.Locale;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;

/**
 * Self-contained blocks and items for the Sky tests so they do not depend on whether vanilla
 * Bootstrap has run in the unit-test JVM. Blocks and block items share a numeric id, so
 * Item.getItemFromBlock and Block.getBlockFromItem resolve each other as they do in game.
 */
final class SkyTestBlocks {

    // ItemStack NBT stores the numeric item id in a short, so every id must stay below 32768.
    static final Item COAL_ITEM = SkyTestSupport.register(new Item(), "minecraft:coal", 24100);
    static final Item DIAMOND_ITEM = SkyTestSupport.register(new Item(), "minecraft:diamond", 24101);
    static final Item IRON_INGOT_ITEM = SkyTestSupport.register(new Item(), "minecraft:iron_ingot", 24102);
    static final Item GOLD_INGOT_ITEM = SkyTestSupport.register(new Item(), "minecraft:gold_ingot", 24103);
    static final Item REDSTONE_ITEM = SkyTestSupport.register(new Item(), "minecraft:redstone", 24104);
    static final Item DYE_ITEM = SkyTestSupport.register(new Item(), "minecraft:dye", 24105);
    static final Item EMERALD_ITEM = SkyTestSupport.register(new Item(), "minecraft:emerald", 24106);
    static final Item QUARTZ_ITEM = SkyTestSupport.register(new Item(), "minecraft:quartz", 24107);

    static final TestBlock AIR = new TestBlock(Material.air, "air", 0.0F, null, 0, null);

    static final TestBlock COBBLESTONE = new TestBlock(Material.rock, "cobblestone", 2.0F, "pickaxe", 0, null);
    static final ItemBlock COBBLESTONE_ITEM = new ItemBlock(COBBLESTONE);
    static final TestBlock STONE = new TestBlock(Material.rock, "stone", 1.5F, "pickaxe", 0, null);
    static final ItemBlock STONE_ITEM = new ItemBlock(STONE);
    static final TestBlock DIRT = new TestBlock(Material.ground, "dirt", 0.5F, "shovel", 0, null);
    static final ItemBlock DIRT_ITEM = new ItemBlock(DIRT);
    static final TestBlock DIAMOND_ORE = new TestBlock(Material.rock, "diamond_ore", 3.0F, "pickaxe", 2, null);
    static final ItemBlock DIAMOND_ORE_ITEM = new ItemBlock(DIAMOND_ORE);
    static final TestBlock OBSIDIAN = new TestBlock(Material.rock, "obsidian", 50.0F, "pickaxe", 3, null);
    static final ItemBlock OBSIDIAN_ITEM = new ItemBlock(OBSIDIAN);
    static final TestBlock BEDROCK = new TestBlock(Material.rock, "bedrock", -1.0F, null, 0, null);
    static final TestBlock WATER = new TestBlock(Material.water, "water", 100.0F, null, 0, null);

    static final Item[] CARDS = new Item[QuarryCardItem.Kind.values().length];
    static final QuarrySurveyItem SURVEY_ITEM = (QuarrySurveyItem) SkyTestSupport
        .register(new QuarrySurveyItem(), "sky_test:quarry_survey_tool", 24300);

    static {
        COBBLESTONE.setDrop(COBBLESTONE_ITEM);
        STONE.setDrop(COBBLESTONE_ITEM);
        DIRT.setDrop(DIRT_ITEM);
        DIAMOND_ORE.setDrop(DIAMOND_ITEM);
        OBSIDIAN.setDrop(OBSIDIAN_ITEM);
        SkyTestSupport.registerBlockItem(COBBLESTONE, COBBLESTONE_ITEM, "minecraft:cobblestone", 24000);
        SkyTestSupport.registerBlockItem(STONE, STONE_ITEM, "minecraft:stone", 24001);
        SkyTestSupport.registerBlockItem(DIRT, DIRT_ITEM, "minecraft:dirt", 24002);
        SkyTestSupport.registerBlockItem(DIAMOND_ORE, DIAMOND_ORE_ITEM, "minecraft:diamond_ore", 24003);
        SkyTestSupport.registerBlockItem(OBSIDIAN, OBSIDIAN_ITEM, "minecraft:obsidian", 24004);
        for (QuarryCardItem.Kind kind : QuarryCardItem.Kind.values()) {
            String name = "sky_test:quarry_card_" + kind.name()
                .toLowerCase(Locale.ROOT);
            CARDS[kind.ordinal()] = SkyTestSupport.register(new QuarryCardItem(kind), name, 24200 + kind.ordinal());
        }
    }

    private SkyTestBlocks() {}

    static void init() {
        // Loads this class and registers the fixture blocks and items.
    }

    static Item card(QuarryCardItem.Kind kind) {
        return CARDS[kind.ordinal()];
    }

    static final class TestBlock extends Block {

        private final String harvestTool;
        private final int harvestLevel;
        private Item drop;

        TestBlock(Material material, String name, float hardness, String harvestTool, int harvestLevel, Item drop) {
            super(material);
            setBlockName(name);
            if (hardness < 0.0F) {
                setBlockUnbreakable();
            } else {
                setHardness(hardness);
            }
            this.harvestTool = harvestTool;
            this.harvestLevel = harvestLevel;
            this.drop = drop;
        }

        void setDrop(Item drop) {
            this.drop = drop;
        }

        @Override
        public Item getItemDropped(int meta, Random random, int fortune) {
            return drop;
        }

        @Override
        public int quantityDropped(Random random) {
            return drop == null ? 0 : 1;
        }

        @Override
        public int quantityDroppedWithBonus(int fortune, Random random) {
            return drop == null ? 0 : 1;
        }

        @Override
        public int damageDropped(int meta) {
            return 0;
        }

        @Override
        public String getHarvestTool(int meta) {
            return harvestTool;
        }

        @Override
        public int getHarvestLevel(int meta) {
            return harvestLevel;
        }
    }
}
