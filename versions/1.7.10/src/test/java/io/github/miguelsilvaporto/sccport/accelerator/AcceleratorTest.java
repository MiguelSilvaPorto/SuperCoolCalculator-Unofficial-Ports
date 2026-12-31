package io.github.miguelsilvaporto.sccport.accelerator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Scanner;

import javax.imageio.ImageIO;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccTab;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/** Original numbers, block properties, recipe, texts, assets and settings of the Job Accelerator. */
class AcceleratorTest {

    @Test
    void originalLimitsAndSpeedFormulaHold() {
        assertEquals(JobAccelerators.MAX_ACCELERATORS, 8);
        assertEquals(JobAccelerators.PERCENT_EACH, 25);
        assertEquals(JobAccelerators.RAW_COST_HUNDREDTHS, 500);
        assertEquals(5, JobAccelerators.RAW_COST_HUNDREDTHS / 100);
        assertEquals(JobAccelerators.FE_PER_TICK, JobAccelerators.RAW_COST_HUNDREDTHS / 100);

        assertEquals(0, JobAccelerators.effectiveCount(-3));
        assertEquals(0, JobAccelerators.effectiveCount(0));
        assertEquals(8, JobAccelerators.effectiveCount(8));
        assertEquals(8, JobAccelerators.effectiveCount(99));

        assertEquals(0, JobAccelerators.speedPercent(0));
        assertEquals(25, JobAccelerators.speedPercent(1));
        assertEquals(200, JobAccelerators.speedPercent(8));
        assertEquals(200, JobAccelerators.speedPercent(20));
        assertEquals(1.0D, JobAccelerators.jobSpeed(0), 1.0E-9D);
        assertEquals(1.25D, JobAccelerators.jobSpeed(1), 1.0E-9D);
        assertEquals(2.0D, JobAccelerators.jobSpeed(4), 1.0E-9D);
        assertEquals(3.0D, JobAccelerators.jobSpeed(8), 1.0E-9D);
        assertEquals(3.0D, JobAccelerators.jobSpeed(100), 1.0E-9D);

        assertEquals(1, JobAccelerators.parallelSteps(0, 0));
        assertEquals(1, JobAccelerators.parallelSteps(0, 8), "0 means one step after another");
        assertEquals(8, JobAccelerators.parallelSteps(8, 0));
        assertEquals(10, JobAccelerators.parallelSteps(8, 1));
        assertEquals(12, JobAccelerators.parallelSteps(8, 2));
        assertEquals(24, JobAccelerators.parallelSteps(8, 8));
        assertEquals(3, JobAccelerators.parallelSteps(1, 1));
        assertEquals(5, JobAccelerators.parallelSteps(1, 2));
        assertEquals(32, JobAccelerators.parallelSteps(32, 8), "original branch cap is 32");
        assertEquals(32, JobAccelerators.parallelSteps(30, 8));
        assertEquals(32, JobAccelerators.parallelSteps(100, 8));
    }

    @Test
    void processingCalculatorCooldownIsTheOriginalFormula() {
        // max(1, round(ticksPerOperation / 10.0 / jobSpeed))
        assertEquals(1, JobAccelerators.processingCooldown(5, 1.0D));
        assertEquals(1, JobAccelerators.processingCooldown(10, 1.0D));
        assertEquals(2, JobAccelerators.processingCooldown(20, 1.0D));
        assertEquals(4, JobAccelerators.processingCooldown(40, 1.0D));
        assertEquals(2, JobAccelerators.processingCooldown(20, 1.25D));
        assertEquals(1, JobAccelerators.processingCooldown(20, 1.5D));
        assertEquals(3, JobAccelerators.processingCooldown(40, 1.5D));
        assertEquals(2, JobAccelerators.processingCooldown(40, 2.0D));
        assertEquals(1, JobAccelerators.processingCooldown(40, 3.0D));
        assertEquals(3, JobAccelerators.processingCooldown(100, 3.0D));
        assertEquals(2, JobAccelerators.processingCooldown(20, 0.0D), "bad speed falls back to 1.0");
        assertEquals(2, JobAccelerators.processingCooldown(20, Double.NaN));
        assertEquals(1, JobAccelerators.processingCooldown(0, 1.0D), "never less than one tick");
    }

    @Test
    void blockHasTheOriginalShapeLightAndNoWindowOrRedstone() {
        BlockJobAccelerator block = AcceleratorBlocks.block();
        assertSame(block, AcceleratorBlocks.block());
        assertTrue(NetworkBlocks.isNetworkBlock(block));
        assertFalse(block instanceof Upgradable, "the original accelerator has no tiers or upgrades");
        assertFalse(block.canProvidePower(), "no redstone behaviour");
        assertFalse(block.isOpaqueCube());
        assertFalse(block.renderAsNormalBlock());
        assertEquals(1, block.getRenderBlockPass());
        assertEquals(2.0F, block.getBlockHardness(null, 0, 0, 0), 1.0E-6F);
        // 1.7.10 setResistance(6) gives explosion resistance 6 * 3 / 5 = 3.6, like other blocks.
        assertEquals(3.6F, block.getExplosionResistance(null), 1.0E-6F);
        assertEquals("tile.job_accelerator.name", block.getUnlocalizedName() + ".name");
        assertEquals("scc_accelerator", AcceleratorMod.MODID);
        assertEquals("tile.job_accelerator", AcceleratorBlocks.BLOCK.getUnlocalizedName());

        assertEquals(0, BlockJobAccelerator.withActive(0, false));
        assertEquals(BlockJobAccelerator.META_ACTIVE, BlockJobAccelerator.withActive(0, true));
        assertTrue(BlockJobAccelerator.isActive(BlockJobAccelerator.META_ACTIVE));
        assertFalse(BlockJobAccelerator.isActive(0));
        assertEquals(
            BlockJobAccelerator.META_ACTIVE,
            BlockJobAccelerator.withActive(BlockJobAccelerator.META_ACTIVE, true));
        assertEquals(0, BlockJobAccelerator.withActive(BlockJobAccelerator.META_ACTIVE, false));

        FakeWorld world = FakeWorld.create();
        TileEntityJobAccelerator tile = new TileEntityJobAccelerator();
        world.put(1, 2, 3, block, 0, tile);
        assertEquals(0, block.getLightValue(world, 1, 2, 3), "dark while idle");
        assertTrue(tile.canUpdate());
        assertFalse(tile.isGlowing());

        world.put(1, 2, 3, block, BlockJobAccelerator.META_ACTIVE, tile);
        assertEquals(7, block.getLightValue(world, 1, 2, 3), "lights while active");

        block.setBlockBoundsBasedOnState(world, 1, 2, 3);
        assertEquals(3.0F / 16.0F, block.getBlockBoundsMinX(), 1.0E-6D);
        assertEquals(3.0F / 16.0F, block.getBlockBoundsMinY(), 1.0E-6D);
        assertEquals(3.0F / 16.0F, block.getBlockBoundsMinZ(), 1.0E-6D);
        assertEquals(13.0F / 16.0F, block.getBlockBoundsMaxX(), 1.0E-6D);
        assertEquals(13.0F / 16.0F, block.getBlockBoundsMaxY(), 1.0E-6D);
        assertEquals(13.0F / 16.0F, block.getBlockBoundsMaxZ(), 1.0E-6D);

        List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
        block.addCollisionBoxesToList(world, 1, 2, 3, null, boxes, null);
        assertEquals(13, boxes.size(), "same 13 boxes as the original model/redstone emitter");
        AxisAlignedBB selected = block.getSelectedBoundingBoxFromPool(world, 1, 2, 3);
        assertNotNull(selected);
        assertEquals(1.0D + 3.0D / 16.0D, selected.minX, 1.0E-6D);
        assertEquals(1.0D + 13.0D / 16.0D, selected.maxX, 1.0E-6D);

        assertFalse(block.onBlockActivated(world, 1, 2, 3, null, 2, 0.5F, 0.5F, 0.5F), "no window");
        int metadata = world.getBlockMetadata(1, 2, 3);
        block.onNeighborBlockChange(world, 1, 2, 3, null);
        assertEquals(metadata, world.getBlockMetadata(1, 2, 3), "neighbours/redstone change nothing");
        block.onBlockAdded(world, 1, 2, 3);
        block.breakBlock(world, 1, 2, 3, block, metadata);
        assertEquals(metadata, world.getBlockMetadata(1, 2, 3), "no error from missing world features");
    }

    @Test
    void itemAndRecipeMatchTheOriginalIqiQcqIqi() {
        AcceleratorRecipes.GameItems items = AcceleratorRecipes.GameItems.dummy();
        List<ForgeCrafting.Definition> definitions = AcceleratorRecipes.definitions(items);
        assertEquals(1, definitions.size());
        ForgeCrafting.Definition recipe = definitions.get(0);
        assertEquals("job_accelerator", recipe.id());
        assertEquals(ForgeCrafting.Kind.SHAPED, recipe.kind());
        assertEquals(Arrays.asList("IQI", "QCQ", "IQI"), recipe.pattern());
        assertEquals(1, recipe.outputCount());
        assertSame(
            items.accelerator,
            recipe.output()
                .getItem());

        Map<Character, ForgeIngredient> key = recipe.key();
        assertEquals(
            "minecraft:iron_ingot",
            key.get('I')
                .label());
        assertEquals(
            "minecraft:quartz",
            key.get('Q')
                .label());
        assertEquals(
            "scc:calculation_crafter",
            key.get('C')
                .label());
        assertSame(
            items.calculationCrafter,
            key.get('C')
                .fixedItem());
        assertFalse(
            key.get('I')
                .isFixed());
        assertFalse(
            key.get('Q')
                .isFixed());

        // Original uses I 4 times, Q 4 times and C once in the centre.
        char[][] grid = { { 'I', 'Q', 'I' }, { 'Q', 'C', 'Q' }, { 'I', 'Q', 'I' } };
        int iron = 0;
        int quartz = 0;
        int crafter = 0;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                char symbol = grid[row][col];
                assertSame(key.get(symbol), recipe.ingredientAt(row, col));
                if (symbol == 'I') {
                    iron++;
                } else if (symbol == 'Q') {
                    quartz++;
                } else {
                    crafter++;
                }
            }
        }
        assertEquals(4, iron);
        assertEquals(4, quartz);
        assertEquals(1, crafter);
        assertSame(key.get('C'), recipe.ingredientAt(1, 1));

        Item jobItem = AcceleratorBlocks.item();
        assertNotNull(jobItem);
        ItemJobAccelerator item = (ItemJobAccelerator) jobItem;
        List<String> tooltip = new ArrayList<String>();
        item.addInformation(new ItemStack(item, 1, 0), null, tooltip, false);
        assertNotNull(tooltip);
        assertEquals(0, item.getMetadata(BlockJobAccelerator.META_ACTIVE), "item damage is always 0");
    }

    @Test
    void powerCostAndControllerSettingsAreWired() {
        BlockJobAccelerator block = new BlockJobAccelerator();
        assertEquals(500, ControllerHooks.rawCost(block));
        assertEquals(JobAccelerators.FE_PER_TICK, ControllerHooks.rawCost(block) / 100);
        assertEquals(JobAccelerators.POWER_GROUP, "accelerators");

        ControllerConfig config = new ControllerConfig();
        assertEquals(ControllerConfig.DEFAULT_PARALLEL_STEPS, 8);
        assertEquals(8, config.parallelSteps());
        assertEquals(ControllerConfig.MIN_PARALLEL_STEPS, 0);
        assertEquals(ControllerConfig.MAX_PARALLEL_STEPS, 32);
        assertTrue(ControllerCommandLogic.isSetting("parallelSteps"));
        assertTrue(
            ControllerCommandLogic.handle(config, new String[] { "parallelSteps", "5" }, true)
                .ok());
        assertEquals(5, config.parallelSteps());
        assertTrue(
            ControllerCommandLogic.handle(config, new String[] { "parallelSteps", "40" }, true)
                .message()
                .length() > 0);
        assertFalse(
            ControllerCommandLogic.handle(config, new String[] { "parallelSteps", "33" }, true)
                .ok(),
            "above original range 0..32 is refused");
        assertFalse(
            ControllerCommandLogic.handle(config, new String[] { "parallelSteps", "-1" }, true)
                .ok());
        assertEquals(5, config.parallelSteps(), "bad values leave the old setting");
        assertTrue(
            ControllerCommandLogic.handle(config, new String[] { "parallelSteps", "17" }, true)
                .ok());
        assertTrue(
            ControllerCommandLogic.handle(config, new String[] { "parallelSteps" }, true)
                .message()
                .contains("parallelSteps = 17"));
        assertTrue(
            ControllerCommandLogic.handle(config, new String[] { "list" }, true)
                .message()
                .contains("parallelSteps"));

        ControllerConfig copy = config.copy();
        assertEquals(17, copy.parallelSteps());
        copy.setParallelSteps(99);
        assertEquals(32, copy.parallelSteps());
        assertEquals(17, config.parallelSteps(), "copy is independent");

        Properties properties = new Properties();
        config.save(properties);
        assertEquals("17", properties.getProperty("parallelSteps"));
        ControllerConfig loaded = ControllerConfig.load(properties);
        assertEquals(17, loaded.parallelSteps());
        ControllerConfig defaults = ControllerConfig.load(new Properties());
        assertEquals(8, defaults.parallelSteps(), "old configs without the key get the original default");
    }

    @Test
    void textsAssetsAndCreativeTabOrderArePresent() throws Exception {
        Map<String, String> en = loadLang("assets/scc_unofficial/lang/en_US.lang");
        Map<String, String> pt = loadLang("assets/scc_unofficial/lang/pt_BR.lang");
        for (String key : Arrays.asList(
            "tile.job_accelerator.name",
            "scc.tip.job_accelerator",
            "scc.power.group.accelerators",
            "scc.help.setting.parallelSteps")) {
            assertTrue(en.containsKey(key), "missing en " + key);
            assertTrue(pt.containsKey(key), "missing pt " + key);
            assertFalse(
                en.get(key)
                    .trim()
                    .isEmpty(),
                key);
            assertFalse(
                pt.get(key)
                    .trim()
                    .isEmpty(),
                key);
            assertFalse(
                en.get(key)
                    .equals(pt.get(key)),
                "en/pt must be translated: " + key);
        }
        assertTrue(
            en.get("scc.tip.job_accelerator")
                .contains("25%"));
        assertTrue(
            en.get("scc.tip.job_accelerator")
                .contains("8"));
        assertTrue(
            en.get("scc.tip.job_accelerator")
                .contains("5 FE/t"));
        assertTrue(
            en.get("scc.tip.job_accelerator")
                .contains("2 more independent steps"));
        assertTrue(
            pt.get("scc.tip.job_accelerator")
                .contains("25%"));
        assertTrue(
            pt.get("scc.tip.job_accelerator")
                .contains("5 FE/t"));
        assertTrue(
            en.get("scc.help.setting.parallelSteps")
                .contains("2"));
        assertEquals("Job Accelerators", en.get("scc.power.group.accelerators"));
        assertEquals("Aceleradores de Tarefas", pt.get("scc.power.group.accelerators"));

        Map<String, String> guideEn = loadLang("assets/scc_guide/lang/en_US.lang");
        Map<String, String> guidePt = loadLang("assets/scc_guide/lang/pt_BR.lang");
        assertTrue(guideEn.containsKey("scc.guide.automation.accel"));
        assertTrue(guidePt.containsKey("scc.guide.automation.accel"));
        assertTrue(
            guideEn.get("scc.guide.automation.accel")
                .contains("25%"));
        assertTrue(
            guidePt.get("scc.guide.automation.accel")
                .contains("25%"));

        BufferedImage idle = image("assets/scc_unofficial/textures/blocks/job_accelerator.png");
        assertEquals(16, idle.getWidth());
        assertEquals(16, idle.getHeight());
        BufferedImage active = image("assets/scc_unofficial/textures/blocks/job_accelerator_active.png");
        assertEquals(16, active.getWidth());
        assertEquals(128, active.getHeight());
        BufferedImage topActive = image("assets/scc_unofficial/textures/blocks/job_accelerator_top_active.png");
        assertEquals(16, topActive.getWidth());
        assertEquals(128, topActive.getHeight());
        assertTrue(
            text("assets/scc_unofficial/textures/blocks/job_accelerator_active.png.mcmeta").contains("frametime"));
        assertTrue(text("assets/scc_unofficial/textures/blocks/job_accelerator_active.png.mcmeta").contains("3"));
        assertTrue(
            text("assets/scc_unofficial/textures/blocks/job_accelerator_active.png.mcmeta").contains("interpolate"));
        assertTrue(
            text("assets/scc_unofficial/textures/blocks/job_accelerator_top_active.png.mcmeta")
                .contains("interpolate"));
        image("assets/scc_unofficial/textures/blocks/job_accelerator_top.png");
        image("assets/scc_unofficial/textures/blocks/job_accelerator_bottom.png");

        Field orderField = SccTab.class.getDeclaredField("ORDER");
        orderField.setAccessible(true);
        String[] order = (String[]) orderField.get(null);
        int toggle = Arrays.asList(order)
            .indexOf("toggle_bus");
        int accelerator = Arrays.asList(order)
            .indexOf("job_accelerator");
        int constructor = Arrays.asList(order)
            .indexOf("constructor");
        assertEquals(toggle + 1, accelerator, "after toggle_bus");
        assertEquals(accelerator + 1, constructor, "before constructor");
    }

    private static Map<String, String> loadLang(String path) throws Exception {
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (String line : text(path).split("\\r?\\n")) {
            if (line.trim()
                .isEmpty()
                || line.trim()
                    .startsWith("#")) {
                continue;
            }
            int split = line.indexOf('=');
            if (split > 0) {
                values.put(line.substring(0, split), line.substring(split + 1));
            }
        }
        return values;
    }

    private static String text(String path) throws Exception {
        InputStream in = AcceleratorTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(in, path);
        try (Scanner scanner = new Scanner(in, StandardCharsets.UTF_8.name())) {
            scanner.useDelimiter("\\A");
            return scanner.hasNext() ? scanner.next() : "";
        }
    }

    private static BufferedImage image(String path) throws Exception {
        InputStream in = AcceleratorTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(in, path);
        try (InputStream stream = in) {
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image, "not an image: " + path);
            return image;
        }
    }
}
