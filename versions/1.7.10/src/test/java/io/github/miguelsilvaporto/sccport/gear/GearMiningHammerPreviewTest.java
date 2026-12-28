package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

/** The Hammer preview target list must equal exactly the area blocks the server loop breaks. */
class GearMiningHammerPreviewTest {

    private static final GearMining.Pos ORIGIN = new GearMining.Pos(0, 10, 0);
    private static final ForgeDirection FACE = ForgeDirection.UP;

    private static final class Cell {

        float hardness;
        boolean airLiquid;
        boolean tile;
        boolean loaded;
        boolean canHarvest;
        boolean vein;

        Cell(float hardness, boolean airLiquid, boolean tile, boolean loaded, boolean canHarvest, boolean vein) {
            this.hardness = hardness;
            this.airLiquid = airLiquid;
            this.tile = tile;
            this.loaded = loaded;
            this.canHarvest = canHarvest;
            this.vein = vein;
        }

        static Cell stone(float hardness) {
            return new Cell(hardness, false, false, true, true, false);
        }

        static Cell ore() {
            return new Cell(3.0F, false, false, true, true, true);
        }
    }

    private static final class Grid implements GearMining.WorldView {

        private final Cell fallback;
        private final Map<GearMining.Pos, Cell> cells = new HashMap<GearMining.Pos, Cell>();

        Grid(Cell fallback) {
            this.fallback = fallback;
        }

        static Grid stone() {
            return new Grid(Cell.stone(3.0F));
        }

        Grid set(int x, int y, int z, Cell cell) {
            cells.put(new GearMining.Pos(x, y, z), cell);
            return this;
        }

        private Cell at(int x, int y, int z) {
            Cell cell = cells.get(new GearMining.Pos(x, y, z));
            return cell == null ? fallback : cell;
        }

        @Override
        public boolean loaded(int x, int y, int z) {
            return at(x, y, z).loaded;
        }

        @Override
        public boolean isAirOrLiquid(int x, int y, int z) {
            return at(x, y, z).airLiquid;
        }

        @Override
        public float hardness(int x, int y, int z) {
            return at(x, y, z).hardness;
        }

        @Override
        public boolean hasTileEntity(int x, int y, int z) {
            return at(x, y, z).tile;
        }

        @Override
        public Object blockKey(int x, int y, int z) {
            return at(x, y, z).vein ? "vein" : "block";
        }

        @Override
        public boolean canHarvest(int x, int y, int z) {
            return at(x, y, z).canHarvest;
        }

        @Override
        public boolean isVeinBlock(int x, int y, int z) {
            return at(x, y, z).vein;
        }
    }

    private static ItemStack drill(int tier, int energy) {
        ItemStack stack = new ItemStack(new StellarDrillItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, energy);
        StellarGear.setMode(stack, 0);
        StellarGear.setOff(stack, 0);
        return stack;
    }

    private static void addUnbreaking(ItemStack stack, int level) {
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            stack.setTagCompound(root);
        }
        NBTTagList ench = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setShort("id", (short) Enchantment.unbreaking.effectId);
        entry.setShort("lvl", (short) level);
        ench.appendTag(entry);
        root.setTag("ench", ench);
    }

    /**
     * Same steps as GearEvents.onBreak, GearMining.breakInOrder, GearMining.allowed in the breaker
     * and StellarDrillItem.onBlockDestroyed, on the fake grid. It returns the positions whose
     * breakAt call succeeded; the stack is mutated like the server does.
     */
    private static List<GearMining.Pos> serverBreaks(Grid grid, GearMining.Pos origin, ForgeDirection face,
        ItemStack stack, boolean sneaking, boolean creative) {
        List<GearMining.Pos> broken = new ArrayList<GearMining.Pos>();
        if (stack == null || !(stack.getItem() instanceof StellarDrillItem) || StellarGear.energy(stack) <= 0) {
            return broken;
        }
        if (sneaking) {
            return broken;
        }
        if (!grid.canHarvest(origin.x, origin.y, origin.z) || grid.hardness(origin.x, origin.y, origin.z) < 0.0F) {
            return broken;
        }
        boolean vein = StellarGear.active(stack, GearEffect.BLACK_HOLE)
            && grid.isVeinBlock(origin.x, origin.y, origin.z);
        List<GearMining.Pos> targets;
        if (vein) {
            targets = GearMining.vein(grid, origin, StellarGear.VEIN_MAX - 1);
        } else {
            if (!StellarGear.active(stack, GearEffect.HAMMER)) {
                return broken;
            }
            targets = GearMining.area(
                grid,
                origin,
                face,
                StellarGear.areaSize(stack),
                StellarGear.deep(stack),
                StellarGear.active(stack, GearEffect.PLASMA_CUTTER));
        }
        int baseCost = vein ? StellarGear.FE_VEIN : StellarGear.FE_BLOCK;
        for (GearMining.Pos pos : targets) {
            if (!creative && StellarGear.energy(stack) < baseCost) {
                break;
            }
            if (!GearMining.allowed(grid, pos.x, pos.y, pos.z)) {
                continue;
            }
            broken.add(pos);
            if (!creative && grid.hardness(pos.x, pos.y, pos.z) != 0.0F) {
                int cost = baseCost + 10 * GearModules.level(stack, StellarModule.EFFICIENCY);
                if (!StellarGear.use(stack, cost, null)) {
                    StellarGear.setEnergy(stack, 0);
                }
            }
        }
        return broken;
    }

    private static void assertPreviewMatchesServer(Grid grid, ItemStack previewStack, ItemStack serverStack,
        boolean sneaking, boolean creative) {
        List<GearMining.Pos> preview = GearMining.hammerTargets(grid, ORIGIN, FACE, previewStack, sneaking, creative);
        List<GearMining.Pos> server = serverBreaks(grid, ORIGIN, FACE, serverStack, sneaking, creative);
        assertEquals(server, preview, "preview must list exactly the blocks the server loop breaks");
    }

    @Test
    void basicHammerPreviewEqualsServerBreakOrder() {
        Grid grid = Grid.stone();
        ItemStack preview = drill(4, 100000);
        ItemStack server = drill(4, 100000);
        List<GearMining.Pos> targets = GearMining.hammerTargets(grid, ORIGIN, FACE, preview, false, false);
        assertEquals(8, targets.size());
        assertEquals(new GearMining.Pos(-1, 10, -1), targets.get(0));
        assertEquals(new GearMining.Pos(1, 10, 1), targets.get(7));
        assertPreviewMatchesServer(grid, preview, server, false, false);
    }

    @Test
    void energyLimitMatchesServerForExactThresholds() {
        int[] energies = { 0, 1, 99, 100, 150, 250, 350, 450 };
        int[] expectedCounts = { 0, 0, 0, 1, 1, 2, 3, 4 };
        for (int i = 0; i < energies.length; i++) {
            Grid grid = Grid.stone();
            ItemStack preview = drill(4, energies[i]);
            ItemStack server = drill(4, energies[i]);
            assertEquals(
                expectedCounts[i],
                GearMining.hammerTargets(grid, ORIGIN, FACE, preview, false, false)
                    .size(),
                "energy " + energies[i]);
            assertPreviewMatchesServer(grid, preview, server, false, false);
        }
    }

    @Test
    void efficiencyAndUnbreakingCostsMatchServer() {
        Grid grid = Grid.stone();
        ItemStack preview = drill(4, 350);
        ItemStack server = drill(4, 350);
        assertTrue(GearModules.install(preview, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(preview, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(server, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(server, StellarModule.EFFICIENCY));
        assertEquals(2, GearModules.level(preview, StellarModule.EFFICIENCY));
        assertEquals(
            3,
            GearMining.hammerTargets(grid, ORIGIN, FACE, preview, false, false)
                .size(),
            "120 FE per block: 3 blocks at 350, fourth would fail the 100 FE pre-check");
        assertPreviewMatchesServer(grid, preview, server, false, false);

        ItemStack enchantedPreview = drill(4, 220);
        ItemStack enchantedServer = drill(4, 220);
        addUnbreaking(enchantedPreview, 3);
        addUnbreaking(enchantedServer, 3);
        assertTrue(GearModules.install(enchantedPreview, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(enchantedPreview, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(enchantedServer, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(enchantedServer, StellarModule.EFFICIENCY));
        assertEquals(30, StellarGear.feCost(enchantedPreview, 120), "Unbreaking III: (120 + 3) / 4");
        assertEquals(
            5,
            GearMining.hammerTargets(grid, ORIGIN, FACE, enchantedPreview, false, false)
                .size());
        assertPreviewMatchesServer(grid, enchantedPreview, enchantedServer, false, false);
    }

    /** At 350 FE a price of 100 and one of 120 give the same number of blocks; at 560 they do not. */
    @Test
    void efficiencyRaisesThePriceAtEveryCharge() {
        Grid grid = Grid.stone();
        for (int energy = 0; energy <= 1100; energy += 10) {
            for (int unbreaking = 0; unbreaking <= 3; unbreaking += 3) {
                ItemStack preview = drill(4, energy);
                ItemStack server = drill(4, energy);
                for (ItemStack stack : new ItemStack[] { preview, server }) {
                    if (unbreaking > 0) {
                        addUnbreaking(stack, unbreaking);
                    }
                    assertTrue(GearModules.install(stack, StellarModule.EFFICIENCY));
                    assertTrue(GearModules.install(stack, StellarModule.EFFICIENCY));
                }
                if (energy == 560 && unbreaking == 0) {
                    assertEquals(
                        4,
                        GearMining.hammerTargets(grid, ORIGIN, FACE, preview, false, false)
                            .size());
                }
                assertPreviewMatchesServer(grid, preview, server, false, false);
            }
        }
    }

    @Test
    void freeHardnessZeroBlocksStillRequireBaseEnergyAndDoNotCharge() {
        Grid grid = Grid.stone()
            .set(-1, 10, -1, Cell.stone(0.0F));
        ItemStack preview = drill(4, 150);
        ItemStack server = drill(4, 150);
        List<GearMining.Pos> targets = GearMining.hammerTargets(grid, ORIGIN, FACE, preview, false, false);
        assertEquals(2, targets.size(), "free block + one paid block");
        assertEquals(new GearMining.Pos(-1, 10, -1), targets.get(0));
        assertEquals(new GearMining.Pos(-1, 10, 0), targets.get(1));
        assertPreviewMatchesServer(grid, preview, server, false, false);

        // Even a free block needs the 100 FE pre-check before it is broken.
        Grid freeOnly = Grid.stone()
            .set(-1, 10, -1, Cell.stone(0.0F));
        assertEquals(
            0,
            GearMining.hammerTargets(freeOnly, ORIGIN, FACE, drill(4, 99), false, false)
                .size());
        assertPreviewMatchesServer(freeOnly, drill(4, 99), drill(4, 99), false, false);
    }

    @Test
    void plasmaCutterWidensTheHardnessLimitOnlyWhenActive() {
        Grid grid = Grid.stone()
            .set(-1, 10, -1, Cell.stone(10.0F));
        ItemStack cutter = drill(4, 100000);
        ItemStack serverCutter = drill(4, 100000);
        List<GearMining.Pos> withCutter = GearMining.hammerTargets(grid, ORIGIN, FACE, cutter, false, false);
        assertEquals(8, withCutter.size(), "all 3x3 blocks pass with the cutter");
        assertTrue(withCutter.contains(new GearMining.Pos(-1, 10, -1)), "hard block included only with cutter");
        assertPreviewMatchesServer(grid, cutter, serverCutter, false, false);

        ItemStack noCutter = drill(4, 100000);
        ItemStack serverNoCutter = drill(4, 100000);
        StellarGear.setOff(noCutter, GearEffect.PLASMA_CUTTER.bit());
        StellarGear.setOff(serverNoCutter, GearEffect.PLASMA_CUTTER.bit());
        List<GearMining.Pos> withoutCutter = GearMining.hammerTargets(grid, ORIGIN, FACE, noCutter, false, false);
        assertEquals(7, withoutCutter.size(), "hard block excluded without the cutter");
        assertTrue(!withoutCutter.contains(new GearMining.Pos(-1, 10, -1)));
        assertPreviewMatchesServer(grid, noCutter, serverNoCutter, false, false);
    }

    @Test
    void wideDeepHugeAreaEqualsServerBreakOrder() {
        for (int mode : new int[] { StellarGear.MODE_WIDE | StellarGear.MODE_DEEP,
            StellarGear.MODE_WIDE | StellarGear.MODE_DEEP | StellarGear.MODE_HUGE }) {
            Grid grid = Grid.stone();
            ItemStack preview = drill(5, 100000);
            ItemStack server = drill(5, 100000);
            StellarGear.setMode(preview, mode);
            StellarGear.setMode(server, mode);
            StellarGear.setOff(preview, GearEffect.BLACK_HOLE.bit());
            StellarGear.setOff(server, GearEffect.BLACK_HOLE.bit());
            List<GearMining.Pos> targets = GearMining.hammerTargets(grid, ORIGIN, FACE, preview, false, false);
            int size = StellarGear.areaSize(preview);
            assertEquals(size * size * 3 - 1, targets.size());
            assertPreviewMatchesServer(grid, preview, server, false, false);
        }
    }

    @Test
    void sneakingEmptyDrillDisabledHammerNonDrillAndBadOriginReturnNothing() {
        Grid grid = Grid.stone();
        ItemStack stack = drill(4, 100000);
        assertTrue(
            GearMining.hammerTargets(grid, ORIGIN, FACE, stack, true, false)
                .isEmpty(),
            "sneaking");
        assertTrue(
            GearMining.hammerTargets(grid, ORIGIN, FACE, drill(4, 0), false, false)
                .isEmpty(),
            "empty drill");

        ItemStack off = drill(4, 100000);
        StellarGear.setOff(off, GearEffect.HAMMER.bit());
        assertTrue(
            GearMining.hammerTargets(grid, ORIGIN, FACE, off, false, false)
                .isEmpty(),
            "Hammer disabled");

        ItemStack blade = new ItemStack(new StellarBladeItem(), 1, 4);
        StellarGear.setEnergy(blade, 100000);
        assertTrue(
            GearMining.hammerTargets(grid, ORIGIN, FACE, blade, false, false)
                .isEmpty(),
            "not a drill");

        Grid unharvestable = Grid.stone()
            .set(0, 10, 0, new Cell(3.0F, false, false, true, false, false));
        assertTrue(
            GearMining.hammerTargets(unharvestable, ORIGIN, FACE, stack, false, false)
                .isEmpty());
        assertPreviewMatchesServer(unharvestable, drill(4, 100000), drill(4, 100000), false, false);

        Grid bedrockOrigin = Grid.stone()
            .set(0, 10, 0, Cell.stone(-1.0F));
        assertTrue(
            GearMining.hammerTargets(bedrockOrigin, ORIGIN, FACE, stack, false, false)
                .isEmpty());
        assertPreviewMatchesServer(bedrockOrigin, drill(4, 100000), drill(4, 100000), false, false);

        assertTrue(
            GearMining.hammerTargets(null, ORIGIN, FACE, stack, false, false)
                .isEmpty());
        assertTrue(
            GearMining.hammerTargets(grid, null, FACE, stack, false, false)
                .isEmpty());
        assertTrue(
            GearMining.hammerTargets(grid, ORIGIN, null, stack, false, false)
                .isEmpty());
        assertTrue(
            GearMining.hammerTargets(grid, ORIGIN, FACE, null, false, false)
                .isEmpty());
    }

    @Test
    void blackHoleVeinOriginHasNoHammerPreviewButNonVeinOriginStillDoes() {
        Grid oreGrid = Grid.stone()
            .set(0, 10, 0, Cell.ore())
            .set(1, 10, 0, Cell.ore());
        ItemStack preview = drill(5, 100000);
        ItemStack server = drill(5, 100000);
        assertTrue(
            StellarGear.active(preview, GearEffect.BLACK_HOLE),
            "tier 5 drill starts with Black Hole unlocked and on");
        assertTrue(
            GearMining.hammerTargets(oreGrid, ORIGIN, FACE, preview, false, false)
                .isEmpty(),
            "vein mode uses the vein preview, not Hammer");
        List<GearMining.Pos> veinBroken = serverBreaks(oreGrid, ORIGIN, FACE, server, false, false);
        assertEquals(1, veinBroken.size(), "server breaks the adjacent vein block");
        assertEquals(new GearMining.Pos(1, 10, 0), veinBroken.get(0));

        Grid stoneOrigin = Grid.stone()
            .set(0, 10, 0, Cell.stone(3.0F));
        assertPreviewMatchesServer(stoneOrigin, drill(5, 100000), drill(5, 100000), false, false);
    }

    @Test
    void creativeIgnoresEnergyCostsButStillRequiresNonEmptyDrill() {
        Grid grid = Grid.stone();
        ItemStack preview = drill(4, 1);
        ItemStack server = drill(4, 1);
        assertEquals(
            8,
            GearMining.hammerTargets(grid, ORIGIN, FACE, preview, false, true)
                .size());
        assertPreviewMatchesServer(grid, preview, server, false, true);

        assertTrue(
            GearMining.hammerTargets(grid, ORIGIN, FACE, drill(4, 0), false, true)
                .isEmpty(),
            "server requires energy > 0 even in creative");
        assertPreviewMatchesServer(grid, drill(4, 0), drill(4, 0), false, true);
    }
}
