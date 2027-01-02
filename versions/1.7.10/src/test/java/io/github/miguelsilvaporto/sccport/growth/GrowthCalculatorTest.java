package io.github.miguelsilvaporto.sccport.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class GrowthCalculatorTest {

    private static final Item WHEAT = item(3911, "growth_test:wheat");
    private static final Item SEEDS = item(3912, "growth_test:seeds");
    private static final Item WART = item(3913, "growth_test:wart");

    private final List<Integer> tried = new ArrayList<Integer>();
    private GrowthSamples.Grower real;
    private int grown;
    private static boolean mapped;

    @BeforeEach
    void setUp() {
        if (!mapped) {
            mapped = true;
            TileEntity.addMapping(TileEntityGrowthCalculator.class, "scc_test_growth");
        }
        real = GrowthSamples.grower;
        GrowthSamples.clear();
        GrowthSamples.livesPerTick = Integer.MAX_VALUE;
    }

    @AfterEach
    void tearDown() {
        GrowthSamples.grower = real;
        GrowthSamples.livesPerTick = 2;
        GrowthSamples.clear();
    }

    @SuppressWarnings("unchecked")
    private static Item item(int id, String name) {
        Item item = new Item().setUnlocalizedName(name);
        try {
            Field objects = RegistrySimple.class.getDeclaredField("registryObjects");
            objects.setAccessible(true);
            ((Map<Object, Object>) objects.get(Item.itemRegistry)).put(name, item);
            Field ids = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            ids.setAccessible(true);
            ((ObjectIntIdentityMap) ids.get(Item.itemRegistry)).func_148746_a(item, id);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        return item;
    }

    /** The soils are tried in their order; the plant comes up on this one of them, never on -1. */
    private void growsOn(int only, String otherwise) {
        GrowthSamples.grower = new GrowthSamples.Grower() {

            @Override
            public GrowthSimulator.Result grow(World world, ItemStack seed, GrowthSamples.Ground ground) {
                int at = tried.size();
                tried.add(Integer.valueOf(ground.meta));
                if (at < only || only < 0) {
                    return GrowthSimulator.failed(otherwise);
                }
                grown++;
                // By turns 1 and 3: two on average, and one harvest in four gives a seed as well.
                List<ItemStack> drops = new ArrayList<ItemStack>();
                drops.add(new ItemStack(WHEAT, grown % 2 == 0 ? 1 : 3));
                if (grown % 4 == 0) {
                    drops.add(new ItemStack(SEEDS, 1));
                }
                return new GrowthSimulator.Result(drops, 10, 1, null);
            }
        };
    }

    @Test
    void theMeanIsThatOfThePlantAndFewPlantsAreGrown() {
        growsOn(0, "soil");
        GrowthSamples samples = GrowthSamples.of(new ItemStack(SEEDS), null);
        assertTrue(samples.ready(null));
        long wheat = 0L;
        for (int i = 0; i < 20000; i++) {
            for (ItemStack drop : samples.harvest(null)) {
                if (drop.getItem() == WHEAT) {
                    wheat += drop.stackSize;
                }
                // What is handed out may be used up without touching the kept ones.
                drop.stackSize = 0;
            }
        }
        assertEquals(2.0D, wheat / 20000.0D, 0.1D);
        assertTrue(grown < 2000, "grown " + grown);
        List<GrowthSamples.Yield> yields = samples.yields();
        assertEquals(2, yields.size());
        assertEquals(
            WHEAT,
            yields.get(0)
                .stack()
                .getItem());
        assertEquals(
            200L,
            yields.get(0)
                .hundredths(),
            15L);
        assertEquals(
            25L,
            yields.get(1)
                .hundredths(),
            10L);
    }

    @Test
    void theRightSoilIsFoundAndAFailureIsNotTriedAllTheTime() {
        growsOn(3, "soil");
        GrowthSamples samples = GrowthSamples.of(new ItemStack(WART), null);
        assertTrue(samples.ready(null));
        // Wet farmland first, then the four others.
        assertEquals(java.util.Arrays.asList(7, 0, 0, 0), tried);

        tried.clear();
        growsOn(-1, "still");
        GrowthSamples stone = GrowthSamples.of(new ItemStack(WHEAT), null);
        assertFalse(stone.ready(null));
        assertEquals("still", stone.problem());
        int before = tried.size();
        assertFalse(stone.ready(null));
        assertNull(stone.harvest(null));
        assertEquals(before, tried.size());
    }

    @Test
    void onlyAFewPlantsGrowInOneTick() {
        growsOn(4, "soil");
        GrowthSamples.livesPerTick = 2;
        assertFalse(
            GrowthSamples.of(new ItemStack(SEEDS), null)
                .ready(null));
        assertEquals(2, tried.size());
    }

    @Test
    void anUnluckyPlantIsPlantedAgainAndItsEmptyHarvestsCount() {
        GrowthSamples.grower = (world, seed, ground) -> ++grown % 4 != 0 ? GrowthSimulator.failed("nothing")
            : new GrowthSimulator.Result(Collections.singletonList(new ItemStack(WHEAT, 4)), 1, 1, null);
        GrowthSamples samples = GrowthSamples.of(new ItemStack(SEEDS), null);
        assertTrue(samples.ready(null));
        assertEquals(4, grown);
        assertEquals(
            100L,
            samples.yields()
                .get(0)
                .hundredths());
    }

    @Test
    void nothingIsLostOnTheWayThroughTheSave() {
        TileEntityGrowthCalculator tile = new TileEntityGrowthCalculator();
        tile.content()
            .setInventorySlotContents(TileEntityGrowthCalculator.SLOT_SEED, new ItemStack(SEEDS));
        tile.waiting()
            .add(new ItemStack(WHEAT, 300));
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        TileEntityGrowthCalculator next = new TileEntityGrowthCalculator();
        next.readFromNBT(tag);
        List<ItemStack> all = next.takeAll();
        assertEquals(2, all.size());
        assertEquals(300, all.get(0).stackSize);
        assertEquals(
            SEEDS,
            all.get(1)
                .getItem());
        assertEquals(Collections.<ItemStack>emptyList(), next.takeAll());
    }

    @Test
    void everyTierIsFasterAndItsPicturesAreThere() {
        int last = Integer.MAX_VALUE;
        for (SccTier tier : SccTier.values()) {
            int ticks = TileEntityGrowthCalculator.ticksPerHarvest(tier);
            assertTrue(ticks < last && ticks % TileEntityGrowthCalculator.STEP == 0);
            last = ticks;
            for (String folder : new String[] { "blocks", "blocks_light" }) {
                for (String face : new String[] { "side", "side_active", "top", "top_active", "bottom" }) {
                    String path = "/assets/scc_unofficial/textures/" + folder
                        + "/growth_calculator_"
                        + tier.id()
                        + "_"
                        + face
                        + ".png";
                    assertNotNull(getClass().getResource(path), path);
                }
            }
        }
        assertEquals(1200, TileEntityGrowthCalculator.ticksPerHarvest(SccTier.BASIC));
    }
}
