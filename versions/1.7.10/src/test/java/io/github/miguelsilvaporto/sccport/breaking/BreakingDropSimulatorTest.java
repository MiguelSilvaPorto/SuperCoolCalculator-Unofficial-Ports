package io.github.miguelsilvaporto.sccport.breaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;

/** Real 1.7.10 harvest path tests on the safe single-block fake world. */
class BreakingDropSimulatorTest {

    @BeforeAll
    static void fixtures() {
        BreakingTestSupport.init();
    }

    private static BreakingDropSimulator.Result simulate(BreakingTestWorld world, ItemStack blockStack,
        ItemStack tool) {
        return BreakingDropSimulator.simulate(world, ItemKey.of(blockStack), tool);
    }

    @Test
    void stoneDropsCobblestoneWithPickaxeAndRefusesWithoutHarvest() {
        BreakingTestWorld world = BreakingTestWorld.create();
        ItemStack stone = BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1);
        BreakingDropSimulator.Result withPick = simulate(world, stone, BreakingTestSupport.pickaxe());
        assertFalse(withPick.refused(), withPick.reason() + ": " + withPick.detail());
        assertEquals(
            1,
            withPick.drops()
                .size());
        assertEquals(
            BreakingTestSupport.COBBLE,
            withPick.drops()
                .get(0)
                .getItem());
        assertTrue(world.getBlock(0, 64, 0) == BreakingTestSupport.AIR, "simulation never writes the real world");

        BreakingDropSimulator.Result withoutTool = simulate(world, stone, null);
        assertTrue(withoutTool.refused());
        assertEquals("nodrops", withoutTool.reason());
        assertTrue(
            withoutTool.drops()
                .isEmpty());
    }

    @Test
    void fortuneBonusOnlyAppliesWhenTheToolAlreadyHasFortune() {
        BreakingTestWorld world = BreakingTestWorld.create();
        ItemStack ore = BreakingTestSupport.stack(BreakingTestSupport.ORE_ITEM, 1);
        BreakingDropSimulator.Result plain = simulate(world, ore, BreakingTestSupport.pickaxe());
        assertFalse(plain.refused(), plain.reason());
        assertEquals(1, total(plain.drops(), BreakingTestSupport.GEM));

        BreakingDropSimulator.Result fortune1 = simulate(world, ore, BreakingTestSupport.fortunePickaxe(1));
        assertEquals(2, total(fortune1.drops(), BreakingTestSupport.GEM));
        BreakingDropSimulator.Result fortune2 = simulate(world, ore, BreakingTestSupport.fortunePickaxe(2));
        assertEquals(3, total(fortune2.drops(), BreakingTestSupport.GEM));

        TileEntityBreakingCalculator red = new TileEntityBreakingCalculator(BreakingGrade.RED_DWARF);
        ItemStack plainCopy = red.withBonusFortune(BreakingTestSupport.pickaxe());
        assertEquals(0, net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(35, plainCopy));
        BreakingDropSimulator.Result plainWithBonusTier = simulate(world, ore, plainCopy);
        assertEquals(1, total(plainWithBonusTier.drops(), BreakingTestSupport.GEM));

        ItemStack realFortune = BreakingTestSupport.fortunePickaxe(1);
        ItemStack boosted = red.withBonusFortune(realFortune);
        assertEquals(2, net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(35, boosted));
        assertEquals(
            1,
            net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(35, realFortune),
            "the real tool stack must not be mutated by the simulation copy");
        BreakingDropSimulator.Result boostedResult = simulate(world, ore, boosted);
        assertEquals(3, total(boostedResult.drops(), BreakingTestSupport.GEM));
    }

    @Test
    void silkTouchReturnsGlassWhilePlainBreaksItIntoNothing() {
        BreakingTestWorld world = BreakingTestWorld.create();
        ItemStack glass = BreakingTestSupport.stack(BreakingTestSupport.GLASS_ITEM, 1);
        BreakingDropSimulator.Result plain = simulate(world, glass, BreakingTestSupport.pickaxe());
        assertFalse(plain.refused(), plain.reason());
        assertTrue(
            plain.drops()
                .isEmpty());

        BreakingDropSimulator.Result silk = simulate(world, glass, BreakingTestSupport.silkPickaxe());
        assertFalse(silk.refused(), silk.reason());
        assertEquals(
            1,
            silk.drops()
                .size());
        assertEquals(
            BreakingTestSupport.GLASS_ITEM,
            silk.drops()
                .get(0)
                .getItem());
    }

    @Test
    void randomDropsAreSeededByTheRealWorldRandom() {
        ItemStack block = BreakingTestSupport.stack(BreakingTestSupport.RANDOM_BLOCK_ITEM, 1);
        int[] counts = new int[3];
        for (int i = 0; i < 120; i++) {
            BreakingTestWorld first = BreakingTestWorld.create();
            first.rand = new Random(1000L + i);
            int a = total(
                simulate(first, block, BreakingTestSupport.pickaxe()).drops(),
                BreakingTestSupport.RANDOM_DROP);
            first.rand = new Random(1000L + i);
            int b = total(
                simulate(first, block, BreakingTestSupport.pickaxe()).drops(),
                BreakingTestSupport.RANDOM_DROP);
            assertEquals(a, b, "same seed must give the same real random drop");
            assertTrue(a >= 1 && a <= 3);
            counts[a - 1]++;
        }
        assertTrue(counts[0] > 0 && counts[1] > 0 && counts[2] > 0, "all three random outcomes must occur");
    }

    @Test
    void cropsUseTheRealLootTableWithSeedsAndFortuneProduce() {
        BreakingTestWorld world = BreakingTestWorld.create();
        world.rand = new Random(7L);
        ItemStack crop = BreakingTestSupport.stack(BreakingTestSupport.CROP_ITEM, 1, 7);
        BreakingDropSimulator.Result result = simulate(world, crop, BreakingTestSupport.pickaxe());
        assertFalse(result.refused(), result.reason());
        assertTrue(total(result.drops(), BreakingTestSupport.SEED) >= 1);
        assertTrue(total(result.drops(), BreakingTestSupport.WHEAT) <= 9);

        world.rand = new Random(7L);
        BreakingDropSimulator.Result fortune = simulate(world, crop, BreakingTestSupport.fortunePickaxe(3));
        assertFalse(fortune.refused(), fortune.reason());
        assertTrue(total(fortune.drops(), BreakingTestSupport.SEED) >= 1);
        assertTrue(total(fortune.drops(), BreakingTestSupport.WHEAT) <= 9);
    }

    @Test
    void tileEntityItemsAndUnsafeWorldQueriesAreRefusedWithoutGuessing() {
        BreakingTestWorld world = BreakingTestWorld.create();
        BreakingDropSimulator.Result tile = BreakingDropSimulator.simulate(
            world,
            ItemKey.of(BreakingTestSupport.stack(BreakingTestSupport.TILE_ITEM, 1)),
            BreakingTestSupport.pickaxe());
        assertTrue(tile.refused());
        assertEquals("tile_entity", tile.reason());

        ItemStack tagged = BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("display", "custom");
        tagged.setTagCompound(tag);
        BreakingDropSimulator.Result itemNbt = simulate(world, tagged, BreakingTestSupport.pickaxe());
        assertTrue(itemNbt.refused());
        assertEquals("item_nbt", itemNbt.reason());

        BreakingDropSimulator.Result neighbor = BreakingDropSimulator
            .simulate(world, BreakingTestSupport.NEIGHBOR_BLOCK, 0, BreakingTestSupport.pickaxe());
        assertTrue(neighbor.refused());
        assertEquals("world_query", neighbor.reason());
        assertTrue(
            neighbor.drops()
                .isEmpty());

        BreakingDropSimulator.Result throwing = BreakingDropSimulator
            .simulate(world, BreakingTestSupport.THROWING_BLOCK, 0, BreakingTestSupport.pickaxe());
        assertTrue(throwing.refused());
        assertEquals("exception", throwing.reason());

        BreakingDropSimulator.Result unbreakable = BreakingDropSimulator
            .simulate(world, BreakingTestSupport.UNBREAKABLE, 0, BreakingTestSupport.pickaxe());
        assertTrue(unbreakable.refused());
        assertEquals("nodrops", unbreakable.reason());

        BreakingDropSimulator.Result wrongTier = simulate(
            world,
            BreakingTestSupport.stack(BreakingTestSupport.ORE_ITEM, 1),
            new ItemStack(new BreakingTestSupport.TestPickaxe(net.minecraft.item.Item.ToolMaterial.WOOD), 1, 0));
        assertTrue(wrongTier.refused());
        assertEquals("nodrops", wrongTier.reason());
    }

    @Test
    void doTileDropsFalseSuppressesDropsAndContextIsCopied() {
        BreakingTestWorld world = BreakingTestWorld.create();
        world.time = 1234L;
        world.getGameRules()
            .setOrCreateGameRule("doTileDrops", "false");
        BreakingDropSimulator.Result result = simulate(
            world,
            BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1),
            BreakingTestSupport.pickaxe());
        assertFalse(result.refused(), result.reason());
        assertTrue(
            result.drops()
                .isEmpty());
        assertNotNull(BreakingDropSimulator.currentWorld());
        assertEquals(
            1234L,
            BreakingDropSimulator.currentWorld()
                .getWorldTime());
        assertTrue(
            world.getGameRules()
                .getGameRuleBooleanValue("doTileDrops") == false);
        world.getGameRules()
            .setOrCreateGameRule("doTileDrops", "true");
        BreakingDropSimulator.Result restored = simulate(
            world,
            BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1),
            BreakingTestSupport.pickaxe());
        assertEquals(
            1,
            restored.drops()
                .size());
    }

    @Test
    void aBrokenTileApiKeyWithNoItemIsRefused() {
        BreakingDropSimulator.Result result = BreakingDropSimulator.simulate(null, (ItemKey) null, null);
        assertTrue(result.refused());
        assertEquals("noblock", result.reason());
        assertNull(result.player());
    }

    private static int total(List<ItemStack> drops, net.minecraft.item.Item item) {
        int count = 0;
        for (ItemStack stack : drops) {
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }
}
