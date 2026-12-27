package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLog;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemBucketMilk;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemReed;
import net.minecraft.item.ItemSeedFood;
import net.minecraft.item.ItemSeeds;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalCategoryTest {

    private final Map<Item, List<String>> oreNames = new IdentityHashMap<Item, List<String>>();

    @BeforeEach
    void useFakeOreNames() {
        TerminalCategory.setOreNameSource(new TerminalCategory.OreNameSource() {

            @Override
            public List<String> namesOf(ItemStack stack) {
                List<String> names = oreNames.get(stack.getItem());
                return names == null ? Collections.<String>emptyList() : names;
            }
        });
    }

    @AfterEach
    void restoreOreNames() {
        TerminalCategory.setOreNameSource(null);
    }

    @Test
    void oreAndMaterialPrefixesFollowTheOreDictionaryConventions() {
        Item ore = item("test_ore");
        oreNames.put(ore, Collections.singletonList("oreTestium"));
        Item ingot = item("test_ingot");
        oreNames.put(ingot, Collections.singletonList("ingotTestium"));
        Item gem = item("test_gem");
        oreNames.put(gem, Collections.singletonList("gemTestium"));
        Item dust = item("test_dust");
        oreNames.put(dust, Collections.singletonList("dustTestium"));
        Item nugget = item("test_nugget");
        oreNames.put(nugget, Collections.singletonList("nuggetTestium"));
        Item plate = item("test_plate");
        oreNames.put(plate, Collections.singletonList("plateTestium"));
        Item gear = item("test_gear");
        oreNames.put(gear, Collections.singletonList("gearTestium"));
        Item rod = item("test_rod");
        oreNames.put(rod, Collections.singletonList("rodTestium"));
        Item plain = item("test_plain");

        assertTrue(TerminalCategory.ORES.matches(key(ore)));
        assertFalse(TerminalCategory.ORES.matches(key(plain)));
        assertFalse(TerminalCategory.MATERIALS.matches(key(ore)));
        assertTrue(TerminalCategory.MATERIALS.matches(key(ingot)));
        assertTrue(TerminalCategory.MATERIALS.matches(key(gem)));
        assertTrue(TerminalCategory.MATERIALS.matches(key(dust)));
        assertTrue(TerminalCategory.MATERIALS.matches(key(nugget)));
        assertTrue(TerminalCategory.MATERIALS.matches(key(plate)));
        assertTrue(TerminalCategory.MATERIALS.matches(key(gear)));
        assertTrue(TerminalCategory.MATERIALS.matches(key(rod)));
        assertFalse(TerminalCategory.MATERIALS.matches(key(plain)));
        assertFalse(TerminalCategory.BLOCKS.matches(key(ingot)));
    }

    @Test
    void blocksToolsFoodPlantsMagicAndBucketsMatchTheirClasses() {
        Item blockItem = new ItemBlock(new Block(Material.rock) {});
        assertTrue(TerminalCategory.BLOCKS.matches(key(blockItem)));
        assertFalse(TerminalCategory.BLOCKS.matches(key(item("not_block"))));

        Item damageable = new Item().setMaxStackSize(1)
            .setMaxDamage(100)
            .setUnlocalizedName("test_tool");
        assertTrue(TerminalCategory.GEAR.matches(key(damageable)));
        Item plainTool = new Item().setMaxStackSize(64)
            .setUnlocalizedName("plain");
        assertFalse(TerminalCategory.GEAR.matches(key(plainTool)));

        Item food = new ItemFood(2, 0.1F, false);
        assertTrue(TerminalCategory.FOOD.matches(key(food)));
        assertFalse(TerminalCategory.FOOD.matches(key(blockItem)));

        Block cropBlock = new Block(Material.plants) {};
        Block soil = new Block(Material.ground) {};
        Item seeds = new ItemSeeds(cropBlock, soil);
        assertTrue(TerminalCategory.PLANTS.matches(key(seeds)));
        assertFalse(TerminalCategory.FOOD.matches(key(seeds)));
        Item seedFood = new ItemSeedFood(2, 0.1F, cropBlock, soil);
        assertTrue(TerminalCategory.PLANTS.matches(key(seedFood)));
        assertTrue(TerminalCategory.FOOD.matches(key(seedFood)));
        Item reed = new ItemReed(cropBlock);
        assertTrue(TerminalCategory.PLANTS.matches(key(reed)));
        Block log = new BlockLog() {};
        Item logItem = new ItemBlock(log);
        assertTrue(TerminalCategory.PLANTS.matches(key(logItem)));
        assertTrue(TerminalCategory.BLOCKS.matches(key(logItem)));
        Item crop = item("test_crop");
        oreNames.put(crop, Collections.singletonList("cropTestium"));
        assertTrue(TerminalCategory.PLANTS.matches(key(crop)));

        assertTrue(TerminalCategory.MAGIC.matches(key(new ItemEnchantedBook())));
        assertTrue(TerminalCategory.MAGIC.matches(key(new ItemPotion())));
        ItemStack enchanted = new ItemStack(item("plain_magic"), 1);
        NBTTagList enchantments = new NBTTagList();
        NBTTagCompound enchantment = new NBTTagCompound();
        enchantment.setShort("id", (short) 0);
        enchantment.setShort("lvl", (short) 1);
        enchantments.appendTag(enchantment);
        enchanted.setTagInfo("ench", enchantments);
        assertTrue(TerminalCategory.MAGIC.matches(ItemKey.of(enchanted)));
        assertFalse(TerminalCategory.MAGIC.matches(key(plainTool)));

        assertTrue(TerminalCategory.FLUIDS.matches(key(new ItemBucket(new Block(Material.water) {}))));
        assertTrue(TerminalCategory.FLUIDS.matches(key(new ItemBucketMilk())));
        assertFalse(TerminalCategory.FLUIDS.matches(key(plainTool)));
    }

    @Test
    void overlappingCategoriesMatchTheOriginalRulesAndAllMatchesEverything() {
        Item plain = item("plain_all");
        assertTrue(TerminalCategory.ALL.matches(key(plain)));
        assertFalse(TerminalCategory.GEAR.matches(key(plain)));
        assertFalse(TerminalCategory.PLANTS.matches(key(plain)));
        assertFalse(TerminalCategory.MAGIC.matches(key(plain)));
        assertFalse(TerminalCategory.ORES.matches(key(plain)));
        assertTrue(TerminalCategory.byId("all") == TerminalCategory.ALL);
        assertTrue(TerminalCategory.byId("fluids") == TerminalCategory.FLUIDS);
        assertTrue(TerminalCategory.byId("unknown") == null);
    }

    private static Item item(String name) {
        return new Item().setMaxStackSize(64)
            .setUnlocalizedName(name);
    }

    private static ItemKey key(Item item) {
        return ItemKey.of(new ItemStack(item, 1));
    }
}
