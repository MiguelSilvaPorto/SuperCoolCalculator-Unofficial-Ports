package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.BlockGreatCrafter;
import io.github.miguelsilvaporto.sccport.crafter.CrafterMeta;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.gravity.BlockGravityLift;
import io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator;
import io.github.miguelsilvaporto.sccport.parts.BlockConstructor;
import io.github.miguelsilvaporto.sccport.parts.BlockDestructor;
import io.github.miguelsilvaporto.sccport.parts.BlockInterface;
import io.github.miguelsilvaporto.sccport.parts.BlockItemCollector;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.parts.BlockRequester;
import io.github.miguelsilvaporto.sccport.parts.BlockToggleBus;
import io.github.miguelsilvaporto.sccport.parts.BlockWallRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;
import io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;

/**
 * Cable-gap geometry over every non-full network block and all six directions: a linked side
 * has a drawn box that touches the block border and is joined to the block body, and an
 * unlinked side never gets a wire.
 */
class CableGapsTest {

    private static final double EPS = 1.0e-6D;
    private static final double TOUCH = 0.25D / 16.0D;
    private static final double CABLE_MIN = 6.0D / 16.0D;
    private static final double CABLE_MAX = 10.0D / 16.0D;

    static final class Case {

        final String name;
        final Block block;
        final int meta;

        Case(String name, Block block, int meta) {
            this.name = name;
            this.block = block;
            this.meta = meta;
        }

        @Override
        public String toString() {
            return name + " meta " + meta;
        }
    }

    static List<Case> cases() {
        List<Case> cases = new ArrayList<Case>();
        BlockCable cable = new BlockCable();
        for (int facing = 0; facing < 6; facing++) {
            cases.add(new Case("storage_connector", new BlockStorageConnector(), facing));
            cases.add(new Case("wall_terminal", new BlockTerminalPanel(false), facing));
            cases.add(new Case("wall_crafting_terminal", new BlockTerminalPanel(true), facing));
            cases.add(new Case("security_terminal", new BlockSecurityTerminal(), facing));
            cases.add(new Case("storage_monitor", new BlockMonitor(false), facing));
            cases.add(new Case("crafting_monitor", new BlockMonitor(true), facing));
            cases.add(new Case("calculator_monitor", new BlockMonitor(MonitorKind.CALCULATOR), facing));
            cases.add(new Case("wall_redstone_emitter", new BlockWallRedstoneEmitter(), facing));
            if (facing == ForgeDirection.NORTH.ordinal()) {
                cases.add(new Case("wall_redstone_emitter_lit", new BlockWallRedstoneEmitter(), facing | 8));
            }
            cases.add(
                new Case(
                    "wall_transfer_calculator",
                    new BlockWallTransferCalculator(SccTier.BASIC),
                    BlockTransferCalculator.metadata(facing, false)));
            cases.add(
                new Case(
                    "wall_processing_calculator",
                    new BlockWallProcessingCalculator(SccTier.BASIC),
                    BlockProcessingCalculator.metadata(facing, false)));
            if (facing >= ForgeDirection.NORTH.ordinal() && facing <= ForgeDirection.EAST.ordinal()) {
                cases.add(new Case("storage_terminal", new BlockStorageTerminal(), facing));
                cases.add(new Case("crafting_terminal", new BlockCraftingTerminal(), facing));
                cases.add(new Case("logic_calculator", new BlockLogicCalculator(), facing));
                cases.add(new Case("breaking_calculator", new BlockBreakingCalculator(SccTier.BASIC), facing));
            }
            cases.add(
                new Case(
                    "transfer_calculator",
                    new BlockTransferCalculator(SccTier.BASIC),
                    BlockTransferCalculator.metadata(facing, false)));
        }
        cases.add(new Case("redstone_emitter", new BlockRedstoneEmitter(), 0));
        cases.add(new Case("item_collector", new BlockItemCollector(), 0));
        cases.add(new Case("toggle_bus", new BlockToggleBus(), BlockToggleBus.metaFor(false)));
        cases.add(new Case("toggle_bus_lit", new BlockToggleBus(), BlockToggleBus.metaFor(true)));
        cases.add(new Case("network_antenna", new BlockNetworkAntenna(), 0));
        cases.add(new Case("wireless_receiver", new BlockWirelessReceiver(), 0));
        cases.add(new Case("wireless_transmitter", new BlockWirelessTransmitter(), 0));
        cases.add(new Case("stellar_distributor", new BlockStellarDistributor(SccTier.BASIC), 0));
        cases.add(new Case("energizing_socket", new BlockEnergizingSocket(), 0));
        cases.add(new Case("calculation_crafter", new BlockCalculationCrafter(SccTier.BASIC), 0));
        cases.add(
            new Case("big_calculation_crafter", new BlockGreatCrafter(SccTier.BASIC, BlockGreatCrafter.BIG_SIZE), 0));
        cases.add(
            new Case(
                "big_calculation_crafter_formed",
                new BlockGreatCrafter(SccTier.BASIC, BlockGreatCrafter.BIG_SIZE),
                CrafterMeta.FORMED));
        cases.add(
            new Case(
                "huge_calculation_crafter_unformed",
                new BlockGreatCrafter(SccTier.BASIC, BlockGreatCrafter.HUGE_SIZE),
                0));
        cases.add(
            new Case(
                "huge_calculation_crafter_formed",
                new BlockGreatCrafter(SccTier.BASIC, BlockGreatCrafter.HUGE_SIZE),
                CrafterMeta.FORMED));
        cases.add(new Case("crafter_lattice_formed", new BlockCrafterLattice(), CrafterMeta.FORMED));
        cases.add(new Case("crafter_spire_formed", new BlockCrafterSpire(), CrafterMeta.FORMED));
        cases.add(new Case("sky_harvester", new BlockSkyHarvester(), 0));
        cases.add(new Case("sky_harvester_big", new BlockSkyHarvester(3, "test_big_harvester", 6) {}, 0));
        cases.add(new Case("sky_harvester_huge", new BlockSkyHarvester(5, "test_huge_harvester", 6) {}, 0));
        cases.add(new Case("sky_harvester_formed", new BlockSkyHarvester(), BlockSkyHarvester.META_FORMED));
        cases.add(
            new Case(
                "sky_harvester_big_formed",
                new BlockSkyHarvester(3, "test_big_harvester_formed", 6) {},
                BlockSkyHarvester.META_FORMED));
        cases.add(new Case("constructor", new BlockConstructor(), 0));
        cases.add(new Case("destructor", new BlockDestructor(), 0));
        cases.add(new Case("interface", new BlockInterface(), 2));
        cases.add(new Case("requester", new BlockRequester(), 2));
        cases.add(new Case("controller", new BlockCalculatorController(), 0));
        cases.add(
            new Case(
                "processing_calculator",
                new BlockProcessingCalculator(SccTier.BASIC),
                BlockProcessingCalculator.metadata(2, false)));
        cases.add(new Case("vault", new BlockVaultStorage(StorageTier.BASIC, VaultKind.ITEM), 0));
        cases.add(new Case("gravity_lift", new BlockGravityLift(), 0));
        cases.add(new Case("star_quarry", new BlockStarQuarry(SccTier.BASIC), 0));
        cases.add(new Case("job_accelerator", new BlockJobAccelerator(), 0));
        cases.add(new Case("wormhole_gate", new BlockWormholeGate(), 0));
        return cases;
    }

    private static FakeWorld worldWithTarget(Block block, int meta) {
        FakeWorld world = FakeWorld.create();
        world.put(0, 64, 0, block, meta);
        return world;
    }

    private static void putCable(FakeWorld world, int x, int y, int z) {
        world.put(x, y, z, new BlockCable(), BlockCable.META_CABLE);
    }

    @Test
    void everyLinkedSideHasADrawnBoxTouchingTheBorderAndJoinedToTheBody() {
        for (Case testCase : cases()) {
            for (int side = 0; side < 6; side++) {
                ForgeDirection direction = ForgeDirection.getOrientation(side);
                FakeWorld world = worldWithTarget(testCase.block, testCase.meta);
                putCable(world, direction.offsetX, 64 + direction.offsetY, direction.offsetZ);
                assertTrue(
                    (CableWiring.armMaskForRender(world, 0, 64, 0) & (1 << side)) != 0,
                    testCase + " side " + side + " must link to a cable");
                List<double[]> body = CableWires.bodyBoxes(testCase.block, testCase.meta, world, 0, 64, 0);
                assertFalse(body.isEmpty(), testCase + " needs body boxes");
                List<double[]> wires = CableWires.plan(testCase.block, testCase.meta, world, 0, 64, 0)
                    .boxes();
                List<double[]> drawn = new ArrayList<double[]>(body);
                drawn.addAll(wires);
                int touching = -1;
                for (int i = 0; i < drawn.size(); i++) {
                    if (touchesSide(drawn.get(i), side) && overlapsCableCenter(drawn.get(i), side)) {
                        touching = i;
                        break;
                    }
                }
                assertTrue(touching >= 0, testCase + " side " + side + " has no drawn box touching the border");
                assertTrue(
                    joined(drawn, touching, body.size()),
                    testCase + " side " + side + " box is not joined to the block body");
                for (int other = 0; other < 6; other++) {
                    if (other == side) {
                        continue;
                    }
                    for (double[] wire : wires) {
                        assertFalse(
                            touchesSide(wire, other) && overlapsCableCenter(wire, other),
                            testCase + " side " + side + " drew a wire on unlinked side " + other);
                    }
                }
            }
        }
    }

    @Test
    void noLinkedNeighbourDrawsNoWire() {
        for (Case testCase : cases()) {
            FakeWorld world = worldWithTarget(testCase.block, testCase.meta);
            List<double[]> wires = CableWires.plan(testCase.block, testCase.meta, world, 0, 64, 0)
                .boxes();
            assertTrue(wires.isEmpty(), testCase + " must not draw wires without a linked neighbour");
        }
    }

    @Test
    void wireArmsTouchTheBorderOnlyOnTheirLinkedSide() {
        for (int side = 0; side < 6; side++) {
            double[] arm = CableWires.armBox(side);
            assertTrue(touchesSide(arm, side), "arm side " + side + " must touch border");
            assertTrue(overlapsCableCenter(arm, side), "arm side " + side + " must cover the cable");
            for (int other = 0; other < 6; other++) {
                if (other != side) {
                    assertFalse(touchesSide(arm, other), "arm side " + side + " must not touch side " + other);
                }
            }
        }
    }

    @Test
    void coveredCableNeighbourIsLinkedAndReachesItsFace() {
        FakeWorld world = FakeWorld.create();
        BlockCable plain = new BlockCable();
        world.put(0, 64, 0, plain, BlockCable.META_CABLE);
        BlockCableCovered covered = new BlockCableCovered();
        TileEntityCable tile = new TileEntityCable(true);
        world.put(1, 64, 0, covered, BlockCable.META_CABLE, tile);
        assertEquals(1 << ForgeDirection.EAST.ordinal(), CableWiring.armMaskForRender(world, 0, 64, 0));
        List<double[]> arms = CableWires.plan(plain, BlockCable.META_CABLE, world, 0, 64, 0)
            .boxes();
        assertTrue(arms.isEmpty(), "a plain cable draws its arms in the cable renderer, not the wire helper");
        BlockTerminalPanel panel = new BlockTerminalPanel(false);
        TileEntityCable panelTile = new TileEntityCable(false);
        world.put(0, 64, 0, panel, ForgeDirection.NORTH.ordinal(), panelTile);
        List<double[]> wires = CableWires.plan(panel, ForgeDirection.NORTH.ordinal(), world, 0, 64, 0)
            .boxes();
        boolean reachesEast = false;
        for (double[] box : wires) {
            if (touchesSide(box, ForgeDirection.EAST.ordinal())
                && overlapsCableCenter(box, ForgeDirection.EAST.ordinal())) {
                reachesEast = true;
            }
        }
        assertTrue(reachesEast, "the panel beside a covered cable reaches the covered face");
    }

    @Test
    void collisionAndSelectionIncludeTheOriginalArmsWhenLinked() {
        for (Case testCase : cases()) {
            if (!hasArmsInTheOriginalShape(testCase.block)) {
                continue;
            }
            for (int side = 0; side < 6; side++) {
                ForgeDirection direction = ForgeDirection.getOrientation(side);
                FakeWorld world = worldWithTarget(testCase.block, testCase.meta);
                world.put(
                    direction.offsetX,
                    64 + direction.offsetY,
                    direction.offsetZ,
                    new BlockCable(),
                    BlockCable.META_CABLE);
                List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
                AxisAlignedBB mask = AxisAlignedBB.getBoundingBox(0, 64, 0, 1, 65, 1);
                testCase.block.addCollisionBoxesToList(world, 0, 64, 0, mask, boxes, null);
                boolean touches = false;
                for (AxisAlignedBB box : boxes) {
                    double[] local = { box.minX, box.minY - 64.0D, box.minZ, box.maxX, box.maxY - 64.0D, box.maxZ };
                    touches |= touchesSide(local, side) && overlapsCableCenter(local, side);
                }
                assertTrue(touches, testCase + " side " + side + " collision lacks the linked arm");
                AxisAlignedBB selected = testCase.block.getSelectedBoundingBoxFromPool(world, 0, 64, 0);
                assertTrue(selected != null, testCase + " selection box");
                double[] local = { selected.minX, selected.minY - 64.0D, selected.minZ, selected.maxX,
                    selected.maxY - 64.0D, selected.maxZ };
                assertTrue(
                    touchesSide(local, side) && overlapsCableCenter(local, side),
                    testCase + " side " + side + " selection lacks the linked arm");
            }
        }
    }

    @Test
    void fullCubeSelectionAndCollisionStayAFullBlock() {
        Block[] full = { new BlockConstructor(), new BlockInterface(), new BlockCalculatorController(),
            new BlockVaultStorage(StorageTier.BASIC, VaultKind.ITEM), new BlockGravityLift(), new BlockWormholeGate() };
        for (Block block : full) {
            FakeWorld world = worldWithTarget(block, 0);
            putCable(world, 1, 64, 0);
            AxisAlignedBB selected = block.getSelectedBoundingBoxFromPool(world, 0, 64, 0);
            assertEquals(0.0D, selected.minX, EPS);
            assertEquals(64.0D, selected.minY, EPS);
            assertEquals(0.0D, selected.minZ, EPS);
            assertEquals(1.0D, selected.maxX, EPS);
            assertEquals(65.0D, selected.maxY, EPS);
            assertEquals(1.0D, selected.maxZ, EPS);
        }
    }

    private static boolean hasArmsInTheOriginalShape(Block block) {
        return block instanceof BlockStorageConnector || block instanceof BlockTerminalPanel
            || block instanceof BlockSecurityTerminal
            || block instanceof BlockJobAccelerator
            || block instanceof BlockMonitor
            || block instanceof BlockRedstoneEmitter
            || block instanceof BlockItemCollector
            || block instanceof BlockToggleBus
            || block instanceof BlockNetworkAntenna
            || block instanceof BlockWirelessReceiver
            || block instanceof BlockWirelessTransmitter
            || block instanceof BlockWallTransferCalculator
            || block instanceof BlockWallProcessingCalculator;
    }

    @Test
    void acceleratorAndGateUseTheSharedWireGeometry() {
        BlockJobAccelerator accelerator = new BlockJobAccelerator();
        FakeWorld wired = worldWithTarget(accelerator, 0);
        putCable(wired, 1, 64, 0);
        CableWires.WirePlan plan = CableWires.plan(accelerator, 0, wired, 0, 64, 0);
        assertTrue(plan.core, "the accelerator draws the cable core");
        assertTrue((plan.armMask & (1 << ForgeDirection.EAST.ordinal())) != 0, "accelerator arm to the cable");
        assertTrue(
            CableWires.bodyBoxes(accelerator, 0, wired, 0, 64, 0)
                .size() > 1,
            "the accelerator body is the open frame, not a full cube");
        BlockWormholeGate gate = new BlockWormholeGate();
        FakeWorld gateWorld = worldWithTarget(gate, 0);
        putCable(gateWorld, 1, 64, 0);
        assertTrue(
            CableWires.plan(gate, 0, gateWorld, 0, 64, 0)
                .boxes()
                .isEmpty(),
            "the full-cube gate needs no extra wire");
        for (int side = 0; side < 6; side++) {
            boolean touches = false;
            for (double[] box : CableWires.bodyBoxes(gate, 0, gateWorld, 0, 64, 0)) {
                touches |= touchesSide(box, side) && overlapsCableCenter(box, side);
            }
            assertTrue(touches, "gate side " + side);
        }
    }

    @Test
    void fullCubeBlocksStillTouchEverySideWithoutWires() {
        Block[] full = { new BlockConstructor(), new BlockDestructor(), new BlockInterface(), new BlockRequester(),
            new BlockCalculatorController(), new BlockVaultStorage(StorageTier.BASIC, VaultKind.ITEM),
            new BlockGravityLift(), new BlockStarQuarry(SccTier.BASIC), new BlockWormholeGate() };
        for (Block block : full) {
            FakeWorld world = worldWithTarget(block, 0);
            for (int side = 0; side < 6; side++) {
                ForgeDirection direction = ForgeDirection.getOrientation(side);
                putCable(world, direction.offsetX, 64 + direction.offsetY, direction.offsetZ);
            }
            List<double[]> body = CableWires.bodyBoxes(block, 0, world, 0, 64, 0);
            for (int side = 0; side < 6; side++) {
                boolean touches = false;
                for (double[] box : body) {
                    touches |= touchesSide(box, side) && overlapsCableCenter(box, side);
                }
                assertTrue(touches, block.getUnlocalizedName() + " side " + side);
            }
        }
    }

    /** World box (0..1) touches the block border on side, within the model inset allowed by the original. */
    private static boolean touchesSide(double[] box, int side) {
        switch (side) {
            case 0:
                return box[1] <= TOUCH;
            case 1:
                return box[4] >= 1.0D - TOUCH;
            case 2:
                return box[2] <= TOUCH;
            case 3:
                return box[5] >= 1.0D - TOUCH;
            case 4:
                return box[0] <= TOUCH;
            default:
                return box[3] >= 1.0D - TOUCH;
        }
    }

    private static boolean overlapsCableCenter(double[] box, int side) {
        int axisA;
        int axisB;
        switch (side) {
            case 0:
            case 1:
                axisA = 0;
                axisB = 2;
                break;
            case 2:
            case 3:
                axisA = 0;
                axisB = 1;
                break;
            default:
                axisA = 1;
                axisB = 2;
                break;
        }
        return box[axisA] < CABLE_MAX - EPS && box[axisA + 3] > CABLE_MIN + EPS
            && box[axisB] < CABLE_MAX - EPS
            && box[axisB + 3] > CABLE_MIN + EPS;
    }

    private static boolean joined(List<double[]> boxes, int start, int bodyCount) {
        boolean[] seen = new boolean[boxes.size()];
        int[] queue = new int[boxes.size()];
        int head = 0;
        int tail = 0;
        queue[tail++] = start;
        seen[start] = true;
        while (head < tail) {
            int current = queue[head++];
            if (current < bodyCount) {
                return true;
            }
            for (int next = 0; next < boxes.size(); next++) {
                if (!seen[next] && touches(boxes.get(current), boxes.get(next))) {
                    seen[next] = true;
                    queue[tail++] = next;
                }
            }
        }
        return false;
    }

    private static boolean touches(double[] a, double[] b) {
        return a[0] <= b[3] + EPS && a[3] >= b[0] - EPS
            && a[1] <= b[4] + EPS
            && a[4] >= b[1] - EPS
            && a[2] <= b[5] + EPS
            && a[5] >= b[2] - EPS;
    }
}
