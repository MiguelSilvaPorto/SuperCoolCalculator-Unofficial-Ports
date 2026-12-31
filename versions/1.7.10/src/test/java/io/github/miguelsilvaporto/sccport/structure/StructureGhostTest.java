package io.github.miguelsilvaporto.sccport.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.cradle.BlockConfinementCoil;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleDeck;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleObelisk;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.Multiblock;
import io.github.miguelsilvaporto.sccport.forge.BlockFocusPylon;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMast;
import io.github.miguelsilvaporto.sccport.sky.BlockHarvesterMirror;
import io.github.miguelsilvaporto.sccport.sky.Sky;

/** The shared structure definitions are the single source for server surveys and ghosts. */
class StructureGhostTest {

    private static final class Case {

        final StructureKind kind;
        final int size;

        Case(StructureKind kind, int size) {
            this.kind = kind;
            this.size = size;
        }
    }

    private static Case[] cases() {
        return new Case[] { new Case(StructureKind.STAR_FORGE, 0), new Case(StructureKind.SKY_HARVESTER, 1),
            new Case(StructureKind.SKY_HARVESTER, 3), new Case(StructureKind.SKY_HARVESTER, 5),
            new Case(StructureKind.GREAT_CRAFTER, 3), new Case(StructureKind.GREAT_CRAFTER, 5),
            new Case(StructureKind.CRADLE, 3), new Case(StructureKind.CRADLE, 5), new Case(StructureKind.CRADLE, 7) };
    }

    private static Block blockFor(StructurePartKind kind) {
        switch (kind) {
            case STAR_FORGE_FRAME:
                return new BlockStarForgeFrame();
            case FOCUS_PYLON:
                return new BlockFocusPylon();
            case HARVESTER_MIRROR:
                return new BlockHarvesterMirror();
            case HARVESTER_MAST:
                return new BlockHarvesterMast();
            case CRAFTER_LATTICE:
                return new BlockCrafterLattice();
            case CRAFTER_SPIRE:
                return new BlockCrafterSpire();
            case CONFINEMENT_COIL:
                return new BlockConfinementCoil();
            case CRADLE_DECK:
                return new BlockCradleDeck();
            case CRADLE_OBELISK:
                return new BlockCradleObelisk();
            default:
                throw new IllegalArgumentException(String.valueOf(kind));
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    private static final class FakeView implements StructureView {

        final Map<Long, Block> blocks = new HashMap<Long, Block>();
        final Set<Long> unloaded = new HashSet<Long>();
        int loadedCalls;
        int unloadedBlockCalls;

        void put(int x, int y, int z, Block block) {
            long at = key(x, y, z);
            unloaded.remove(Long.valueOf(at));
            if (block == null) {
                blocks.remove(Long.valueOf(at));
            } else {
                blocks.put(Long.valueOf(at), block);
            }
        }

        void unload(int x, int y, int z) {
            unloaded.add(Long.valueOf(key(x, y, z)));
        }

        void load(int x, int y, int z) {
            unloaded.remove(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean loaded(int x, int y, int z) {
            loadedCalls++;
            return !unloaded.contains(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block block(int x, int y, int z) {
            if (!loaded(x, y, z)) {
                unloadedBlockCalls++;
                return null;
            }
            return blocks.get(Long.valueOf(key(x, y, z)));
        }
    }

    @Test
    void structureBuiltExactlyFromGhostRequirementsFormsForEveryCoreSizeAndOrientation() {
        for (Case each : cases()) {
            for (int orientation = 0; orientation < 4; orientation++) {
                List<StructureRequirement> requirements = each.kind.requirements(each.size, orientation);
                assertFalse(requirements.isEmpty(), each.kind + "/" + each.size + " has no parts");
                FakeView view = new FakeView();
                for (StructureRequirement requirement : requirements) {
                    view.put(
                        10 + requirement.dx(),
                        64 + requirement.dy(),
                        -5 + requirement.dz(),
                        blockFor(requirement.kind()));
                }
                StructureSurvey complete = each.kind.survey(view, 10, 64, -5, each.size, orientation);
                assertTrue(complete.complete(), each.kind + "/" + each.size + "/" + orientation + " must form");
                assertTrue(
                    complete.missing()
                        .isEmpty(),
                    "complete structure has no missing parts");
                assertFalse(complete.hasUnloaded());
                for (StructureRequirement requirement : requirements) {
                    assertTrue(complete.present(requirement.index()), "present " + requirement.kind());
                }

                for (StructureRequirement missingReq : requirements) {
                    int x = 10 + missingReq.dx();
                    int y = 64 + missingReq.dy();
                    int z = -5 + missingReq.dz();
                    view.put(x, y, z, null);
                    StructureSurvey one = each.kind.survey(view, 10, 64, -5, each.size, orientation);
                    assertFalse(
                        one.missing()
                            .isEmpty(),
                        "one part missing must be reported");
                    assertEquals(
                        1,
                        one.missing()
                            .size(),
                        "exactly one part missing: " + missingReq
                            .kind() + " " + missingReq.dx() + "," + missingReq.dy() + "," + missingReq.dz());
                    assertSame(
                        missingReq,
                        one.missing()
                            .get(0));
                    assertEquals(
                        !missingReq.required(),
                        one.complete(),
                        "optional pylon does not stop formation, required part does");
                    assertEquals(complete.totalCount(missingReq.kind()) - 1, one.presentCount(missingReq.kind()));

                    // A wrong solid block counts as missing, not as present.
                    view.put(x, y, z, Blocks.stone);
                    StructureSurvey wrong = each.kind.survey(view, 10, 64, -5, each.size, orientation);
                    assertEquals(
                        1,
                        wrong.missing()
                            .size(),
                        "wrong block counts once");
                    assertSame(
                        missingReq,
                        wrong.missing()
                            .get(0));
                    assertEquals(!missingReq.required(), wrong.complete());

                    // An unloaded chunk is recorded without asking the view for its block.
                    view.put(x, y, z, blockFor(missingReq.kind()));
                    view.unload(x, y, z);
                    int before = view.unloadedBlockCalls;
                    StructureSurvey unloaded = each.kind.survey(view, 10, 64, -5, each.size, orientation);
                    assertTrue(unloaded.hasUnloaded());
                    assertEquals(!missingReq.required(), unloaded.complete());
                    assertEquals(
                        1,
                        unloaded.missing()
                            .size());
                    assertEquals(before, view.unloadedBlockCalls, "never read a block in an unloaded chunk");
                    view.load(x, y, z);
                    view.put(x, y, z, blockFor(missingReq.kind()));
                }
                // Put all parts back for the next orientation's independent view.
                for (StructureRequirement requirement : requirements) {
                    assertTrue(
                        each.kind.survey(view, 10, 64, -5, each.size, orientation)
                            .complete());
                }
            }
        }
    }

    @Test
    void partCountsAlphaPulseSupportAndHeldItemsFollowTheOriginalRules() {
        List<StructureRequirement> forge = StructureKind.STAR_FORGE.requirements(0, 0);
        assertEquals(12, forge.size());
        assertEquals(4, count(StructureKind.STAR_FORGE, StructurePartKind.FOCUS_PYLON));
        assertEquals(8, count(StructureKind.STAR_FORGE, StructurePartKind.STAR_FORGE_FRAME));
        assertEquals(
            8,
            forge.stream()
                .filter(r -> r.kind() == StructurePartKind.STAR_FORGE_FRAME)
                .count());
        assertEquals(
            4,
            forge.stream()
                .filter(r -> r.kind() == StructurePartKind.FOCUS_PYLON)
                .count());
        for (StructureRequirement requirement : forge) {
            if (requirement.kind() == StructurePartKind.STAR_FORGE_FRAME) {
                assertTrue(requirement.required());
                assertEquals(1.0F, requirement.alphaScale());
                assertEquals(-1, requirement.supportIndex());
            } else {
                assertFalse(requirement.required());
                assertEquals(0.8F, requirement.alphaScale());
                StructureRequirement support = forge.get(requirement.supportIndex());
                assertEquals(StructurePartKind.STAR_FORGE_FRAME, support.kind());
                assertEquals(requirement.dx(), support.dx());
                assertEquals(requirement.dy() - 1, support.dy());
                assertEquals(requirement.dz(), support.dz());
            }
        }
        assertEquals(
            java.util.Arrays.asList(StructurePartKind.STAR_FORGE_FRAME, StructurePartKind.FOCUS_PYLON),
            StructureKind.STAR_FORGE.partKinds(0));
        assertFalse(StructureKind.STAR_FORGE.holdsCoreItem());

        // The Forge pylon ghost only appears above an existing frame.
        FakeView bare = new FakeView();
        StructureSurvey bareSurvey = StructureKind.STAR_FORGE.survey(bare, 0, 0, 0, 0);
        assertEquals(
            12,
            bareSurvey.missing()
                .size());
        for (StructureRequirement requirement : bareSurvey.missing()) {
            if (requirement.kind() == StructurePartKind.FOCUS_PYLON) {
                assertFalse(bareSurvey.supports(requirement), "no pylon ghost without a frame below");
            }
        }
        FakeView framesOnly = new FakeView();
        for (StructureRequirement requirement : forge) {
            if (requirement.kind() == StructurePartKind.STAR_FORGE_FRAME) {
                framesOnly.put(requirement.dx(), requirement.dy(), requirement.dz(), blockFor(requirement.kind()));
            }
        }
        StructureSurvey framesSurvey = StructureKind.STAR_FORGE.survey(framesOnly, 0, 0, 0, 0);
        assertTrue(framesSurvey.complete(), "the eight frames form the forge");
        assertEquals(4, framesSurvey.missingCount(StructurePartKind.FOCUS_PYLON));
        for (StructureRequirement requirement : framesSurvey.missing()) {
            assertTrue(framesSurvey.supports(requirement), "pylon ghosts appear above placed frames");
        }

        // Held item rule derived from the same part kinds; Sky has a usable ItemBlock in tests.
        Item mast = Sky.blockItem(Sky.HARVESTER_MAST);
        Item mirror = Sky.blockItem(Sky.HARVESTER_MIRROR);
        Item smallCore = Sky.blockItem(Sky.SKY_HARVESTER);
        Item bigCore = Sky.blockItem(Sky.BIG_SKY_HARVESTER);
        assertTrue(StructureKind.SKY_HARVESTER.holdsPart(mast, 1, Sky.SKY_HARVESTER));
        assertTrue(StructureKind.SKY_HARVESTER.holdsPart(smallCore, 1, Sky.SKY_HARVESTER));
        assertFalse(StructureKind.SKY_HARVESTER.holdsPart(mirror, 1, Sky.SKY_HARVESTER));
        assertTrue(StructureKind.SKY_HARVESTER.holdsPart(mirror, 3, Sky.BIG_SKY_HARVESTER));
        assertTrue(StructureKind.SKY_HARVESTER.holdsPart(mast, 3, Sky.BIG_SKY_HARVESTER));
        assertTrue(StructureKind.SKY_HARVESTER.holdsPart(bigCore, 3, Sky.BIG_SKY_HARVESTER));
        assertFalse(StructureKind.SKY_HARVESTER.holdsPart(new Item(), 3, Sky.BIG_SKY_HARVESTER));

        assertEquals(
            2,
            StructureKind.SKY_HARVESTER.requirements(1, 0)
                .size());
        assertEquals(
            java.util.Collections.singletonList(StructurePartKind.HARVESTER_MAST),
            StructureKind.SKY_HARVESTER.partKinds(1));
        assertEquals(
            11,
            StructureKind.SKY_HARVESTER.requirements(3, 0)
                .size());
        assertEquals(
            29,
            StructureKind.SKY_HARVESTER.requirements(5, 0)
                .size());
        assertEquals(
            java.util.Arrays.asList(StructurePartKind.HARVESTER_MIRROR, StructurePartKind.HARVESTER_MAST),
            StructureKind.SKY_HARVESTER.partKinds(5));
        assertEquals(
            8,
            StructureKind.SKY_HARVESTER.requirements(3, 0)
                .stream()
                .filter(r -> r.kind() == StructurePartKind.HARVESTER_MIRROR)
                .count());
        assertEquals(
            24,
            StructureKind.SKY_HARVESTER.requirements(5, 0)
                .stream()
                .filter(r -> r.kind() == StructurePartKind.HARVESTER_MIRROR)
                .count());
        for (StructureRequirement requirement : StructureKind.SKY_HARVESTER.requirements(5, 0)) {
            assertTrue(requirement.required());
            assertEquals(
                requirement.kind() == StructurePartKind.HARVESTER_MAST ? 0.85F : 1.0F,
                requirement.alphaScale());
        }
        assertTrue(StructureKind.SKY_HARVESTER.holdsCoreItem());

        assertEquals(
            12,
            StructureKind.GREAT_CRAFTER.requirements(3, 0)
                .size());
        assertEquals(
            32,
            StructureKind.GREAT_CRAFTER.requirements(5, 0)
                .size());
        assertEquals(
            java.util.Arrays.asList(StructurePartKind.CRAFTER_LATTICE, StructurePartKind.CRAFTER_SPIRE),
            StructureKind.GREAT_CRAFTER.partKinds(3));
        for (StructureRequirement requirement : StructureKind.GREAT_CRAFTER.requirements(5, 0)) {
            assertTrue(requirement.required());
            assertEquals(
                requirement.kind() == StructurePartKind.CRAFTER_SPIRE ? 0.85F : 1.0F,
                requirement.alphaScale());
        }
        assertTrue(StructureKind.GREAT_CRAFTER.holdsCoreItem());

        // Original pulse formula.
        for (double time : new double[] { 0.0D, 1.0D, 5.25D, 13.9D, 41.9D, 100.0D }) {
            float expected = 0.32F + 0.14F * (float) Math.sin(time * 0.15D);
            assertEquals(expected, StructureStyle.previewAlpha(time), 0.0F, "preview alpha " + time);
        }
        assertEquals(0x99F2FF, StructureStyle.GHOST_RGB);
        assertEquals(0xF000F0, StructureStyle.FULL_BRIGHT);
        assertEquals(0.96F, StructureStyle.GHOST_SCALE, 0.0F);
        assertEquals(256.0D, StructureKind.STAR_FORGE.maxDistanceSquared(0), 0.0D);
        assertEquals(576.0D, StructureKind.SKY_HARVESTER.maxDistanceSquared(5), 0.0D);
        assertEquals(576.0D, StructureKind.GREAT_CRAFTER.maxDistanceSquared(3), 0.0D);
    }

    private static int count(StructureKind kind, StructurePartKind part) {
        int actual = 0;
        for (StructureRequirement requirement : kind.requirements(0, 0)) {
            if (requirement.kind() == part) {
                actual++;
            }
        }
        return actual;
    }

    @Test
    void orientationRotationIsTheOriginalQuarterTurn() {
        assertEquals(1, StructureKind.rotateX(1, 2, 0));
        assertEquals(2, StructureKind.rotateZ(1, 2, 0));
        assertEquals(-2, StructureKind.rotateX(1, 2, 1));
        assertEquals(1, StructureKind.rotateZ(1, 2, 1));
        assertEquals(-1, StructureKind.rotateX(1, 2, 2));
        assertEquals(-2, StructureKind.rotateZ(1, 2, 2));
        assertEquals(2, StructureKind.rotateX(1, 2, 3));
        assertEquals(-1, StructureKind.rotateZ(1, 2, 3));
        // Out-of-range orientations fold by four.
        assertEquals(StructureKind.rotateX(3, -1, 1), StructureKind.rotateX(3, -1, 5));
        // Every definition's rotated requirement set has the same offsets as orientation 0.
        for (Case each : cases()) {
            List<StructureRequirement> base = each.kind.requirements(each.size, 0);
            for (int orientation = 1; orientation < 4; orientation++) {
                List<StructureRequirement> rotated = each.kind.requirements(each.size, orientation);
                assertEquals(base.size(), rotated.size());
                for (StructureRequirement requirement : base) {
                    boolean found = false;
                    int rx = StructureKind.rotateX(requirement.dx(), requirement.dz(), orientation);
                    int rz = StructureKind.rotateZ(requirement.dx(), requirement.dz(), orientation);
                    for (StructureRequirement candidate : rotated) {
                        if (candidate.kind() == requirement.kind() && candidate.dx() == rx
                            && candidate.dy() == requirement.dy()
                            && candidate.dz() == rz) {
                            found = true;
                            break;
                        }
                    }
                    assertTrue(found, "rotated requirement " + requirement.kind());
                }
            }
        }
    }

    private static final class FakeMultiblock implements Multiblock.MutableView {

        final Map<Long, Block> blocks = new HashMap<Long, Block>();
        final Map<Long, Integer> metas = new HashMap<Long, Integer>();

        void put(int x, int y, int z, Block block) {
            long at = key(x, y, z);
            if (block == null) {
                blocks.remove(Long.valueOf(at));
                metas.remove(Long.valueOf(at));
            } else {
                blocks.put(Long.valueOf(at), block);
                metas.put(Long.valueOf(at), Integer.valueOf(0));
            }
        }

        @Override
        public boolean loaded(int x, int y, int z) {
            return true;
        }

        @Override
        public Block block(int x, int y, int z) {
            return blocks.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public int meta(int x, int y, int z) {
            Integer meta = metas.get(Long.valueOf(key(x, y, z)));
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public TileEntity tile(int x, int y, int z) {
            return null;
        }

        @Override
        public void setMeta(int x, int y, int z, int meta) {
            metas.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
        }
    }

    @Test
    void crafterServerSurveyAndSharedSurveyReportTheSameMissingParts() {
        for (int size : new int[] { 3, 5 }) {
            FakeMultiblock world = new FakeMultiblock();
            List<StructureRequirement> requirements = StructureKind.GREAT_CRAFTER.requirements(size, 0);
            for (StructureRequirement requirement : requirements) {
                world.put(requirement.dx(), requirement.dy(), requirement.dz(), blockFor(requirement.kind()));
            }
            Multiblock.Survey complete = Multiblock.survey(world, 0, 0, 0, size);
            assertNotNull(complete);
            assertTrue(complete.complete());
            assertEquals(0, complete.latticeMissing());
            assertEquals(0, complete.spireMissing());
            assertFalse(complete.blocked());
            assertFalse(complete.hasMissing());

            StructureRequirement lattice = requirements.stream()
                .filter(r -> r.kind() == StructurePartKind.CRAFTER_LATTICE)
                .findFirst()
                .get();
            StructureRequirement spire = requirements.stream()
                .filter(r -> r.kind() == StructurePartKind.CRAFTER_SPIRE)
                .findFirst()
                .get();
            world.put(lattice.dx(), lattice.dy(), lattice.dz(), null);
            world.put(spire.dx(), spire.dy(), spire.dz(), null);
            Multiblock.Survey partial = Multiblock.survey(world, 0, 0, 0, size);
            StructureSurvey shared = StructureKind.GREAT_CRAFTER.survey(world, 0, 0, 0, size);
            assertEquals(shared.missingCount(StructurePartKind.CRAFTER_LATTICE), partial.latticeMissing());
            assertEquals(shared.missingCount(StructurePartKind.CRAFTER_SPIRE), partial.spireMissing());
            assertEquals(1, partial.latticeMissing());
            assertEquals(1, partial.spireMissing());
            assertFalse(partial.complete());
            assertTrue(partial.hasMissing());
            StructureRequirement first = shared.firstMissing();
            assertEquals(first.dx(), partial.missingX());
            assertEquals(first.dy(), partial.missingY());
            assertEquals(first.dz(), partial.missingZ());
        }
    }

    @Test
    void scanCacheDoesAtMostTwoScansPerSecondPerCore() {
        FakeView view = new FakeView();
        for (StructureRequirement requirement : StructureKind.GREAT_CRAFTER.requirements(3, 0)) {
            view.put(requirement.dx(), requirement.dy(), requirement.dz(), blockFor(requirement.kind()));
        }
        StructureScanCache cache = new StructureScanCache();
        StructureSurvey firstSurvey = cache.survey(view, 100L, 0, 0, 0, StructureKind.GREAT_CRAFTER, 3);
        assertNotNull(firstSurvey);
        assertTrue(firstSurvey.complete());
        int afterFirst = view.loadedCalls;
        assertTrue(afterFirst > 0);
        for (long tick = 101L; tick < 110L; tick++) {
            cache.survey(view, tick, 0, 0, 0, StructureKind.GREAT_CRAFTER, 3);
            assertEquals(afterFirst, view.loadedCalls, "cached survey at tick " + tick);
        }
        cache.survey(view, 110L, 0, 0, 0, StructureKind.GREAT_CRAFTER, 3);
        assertTrue(view.loadedCalls > afterFirst, "rescans after the interval");

        int scans = 0;
        int previous = view.loadedCalls;
        for (long tick = 200L; tick < 300L; tick++) {
            cache.survey(view, tick, 0, 0, 0, StructureKind.GREAT_CRAFTER, 3);
            if (view.loadedCalls > previous) {
                scans++;
                previous = view.loadedCalls;
            }
        }
        assertEquals(10, scans, "10 ticks between scans over 100 ticks = 2 per second");

        // A replaced core block at the same position uses a new definition immediately.
        int beforeKindChange = view.loadedCalls;
        cache.survey(view, 250L, 0, 0, 0, StructureKind.SKY_HARVESTER, 3);
        assertTrue(view.loadedCalls > beforeKindChange);
        cache.clear();
        assertNotNull(cache.survey(view, 250L, 0, 0, 0, StructureKind.GREAT_CRAFTER, 3));
    }

    @Test
    void hintTextGroupsMissingPartsAndUsesOriginalTitles() {
        FakeView view = new FakeView();
        List<StructureRequirement> forge = StructureKind.STAR_FORGE.requirements(0, 0);
        for (StructureRequirement requirement : forge) {
            view.put(requirement.dx(), requirement.dy(), requirement.dz(), blockFor(requirement.kind()));
        }
        view.put(-1, 0, -1, null);
        view.put(1, 0, 1, null);
        view.put(-1, 1, -1, null);
        StructureSurvey survey = StructureKind.STAR_FORGE.survey(view, 0, 0, 0, 0);
        assertEquals("2x Star Forge Frame, 1x Focus Pylon", StructureHintText.summary(survey));
        assertEquals("Missing: 2x Star Forge Frame, 1x Focus Pylon", StructureHintText.missingLine(survey));
        assertEquals(
            "Needs eight frames around the core",
            StructureHintText.title(StructureKind.STAR_FORGE, 0, survey));
        assertEquals("2x F, 1x P", StructureHintText.summary(survey, new StructureHintText.Names() {

            @Override
            public String name(StructurePartKind kind) {
                return kind == StructurePartKind.STAR_FORGE_FRAME ? "F" : "P";
            }
        }));

        // One pylon missing only: no Forge frame title, the missing line still names it.
        view.put(-1, 0, -1, blockFor(StructurePartKind.STAR_FORGE_FRAME));
        view.put(1, 0, 1, blockFor(StructurePartKind.STAR_FORGE_FRAME));
        StructureSurvey pylonOnly = StructureKind.STAR_FORGE.survey(view, 0, 0, 0, 0);
        assertTrue(pylonOnly.complete(), "pylons are optional for formation");
        assertNull(StructureHintText.title(StructureKind.STAR_FORGE, 0, pylonOnly));
        assertEquals("Missing: 1x Focus Pylon", StructureHintText.missingLine(pylonOnly));

        assertEquals(
            "Build the multiblock to craft",
            StructureHintText.title(StructureKind.GREAT_CRAFTER, 3, pylonOnly));
        assertEquals(
            "Needs 2 harvester masts above",
            StructureHintText.title(StructureKind.SKY_HARVESTER, 1, pylonOnly));
        assertEquals(
            "Needs every deck mirror and mast",
            StructureHintText.title(StructureKind.SKY_HARVESTER, 3, pylonOnly));
        assertNull(StructureHintText.title(StructureKind.STAR_FORGE, 0, null));
    }

    @Test
    void bothLanguageFilesHaveTheHintAndPartTexts() throws IOException {
        Map<String, String> en = lang("assets/scc_unofficial/lang/en_US.lang");
        Map<String, String> pt = lang("assets/scc_unofficial/lang/pt_BR.lang");
        assertEquals("Missing: %s", en.get("scc.hud.structure.missing"));
        assertEquals("Faltando: %s", pt.get("scc.hud.structure.missing"));
        assertEquals(
            "Build the multiblock to craft",
            lang("assets/scc_crafters/lang/en_US.lang").get("scc.gui.greatcrafter.build"));
        assertEquals(
            "Construa o multibloco para fabricar",
            lang("assets/scc_crafters/lang/pt_BR.lang").get("scc.gui.greatcrafter.build"));
        for (String file : new String[] { "assets/scc_forge/lang/en_US.lang", "assets/scc_forge/lang/pt_BR.lang" }) {
            Map<String, String> texts = lang(file);
            assertNotNull(texts.get("tile.star_forge_frame.name"), file);
            assertNotNull(texts.get("tile.focus_pylon.name"), file);
            assertNotNull(texts.get("scc.gui.forge.state.incomplete"), file);
        }
        for (String file : new String[] { "assets/scc_sky/lang/en_US.lang", "assets/scc_sky/lang/pt_BR.lang" }) {
            Map<String, String> texts = lang(file);
            assertNotNull(texts.get("tile.harvester_mirror.name"), file);
            assertNotNull(texts.get("tile.harvester_mast.name"), file);
            assertNotNull(texts.get("scc.gui.harvester.state.incomplete"), file);
            assertNotNull(texts.get("scc.gui.harvester.state.incomplete.great"), file);
        }
        for (String file : new String[] { "assets/scc_crafters/lang/en_US.lang",
            "assets/scc_crafters/lang/pt_BR.lang" }) {
            Map<String, String> texts = lang(file);
            assertNotNull(texts.get("tile.crafter_lattice.name"), file);
            assertNotNull(texts.get("tile.crafter_spire.name"), file);
        }
    }

    private static Map<String, String> lang(String resource) throws IOException {
        InputStream stream = StructureGhostTest.class.getClassLoader()
            .getResourceAsStream(resource);
        assertNotNull(stream, "missing resource " + resource);
        try {
            byte[] bytes = new byte[8192];
            StringBuilder out = new StringBuilder();
            int read;
            while ((read = stream.read(bytes)) >= 0) {
                out.append(new String(bytes, 0, read, StandardCharsets.UTF_8));
            }
            Map<String, String> values = new HashMap<String, String>();
            for (String line : out.toString()
                .replace("\r\n", "\n")
                .split("\n")) {
                int equals = line.indexOf('=');
                if (equals > 0 && !line.startsWith("#")) {
                    values.put(
                        line.substring(0, equals)
                            .trim(),
                        line.substring(equals + 1)
                            .trim());
                }
            }
            return values;
        } finally {
            stream.close();
        }
    }

    @Test
    void everyStructureIsBuiltPieceByPieceFromItsCore() {
        for (Case each : cases()) {
            final FakeView view = new FakeView();
            int clicks = 0;
            for (final StructurePartKind part : StructurePartKind.values()) {
                while (true) {
                    StructureSurvey survey = each.kind.survey(view, 0, 64, 0, each.size, 0);
                    StructureRequirement placed = StructureBuilder
                        .placeNext(survey, part, new StructureBuilder.Placer() {

                            @Override
                            public boolean place(int dx, int dy, int dz) {
                                view.put(dx, 64 + dy, dz, blockFor(part));
                                return true;
                            }
                        });
                    if (placed == null) {
                        assertEquals(0, survey.missingCount(part), each.kind + " " + each.size + " " + part);
                        break;
                    }
                    clicks++;
                }
            }
            StructureSurvey done = each.kind.survey(view, 0, 64, 0, each.size, 0);
            assertTrue(done.complete(), each.kind + " " + each.size);
            assertEquals(
                done.requirements()
                    .size(),
                clicks,
                "one piece for each click");
        }
    }

    @Test
    void aPlaceThatRefusesIsPassedOver() {
        FakeView view = new FakeView();
        StructureSurvey survey = StructureKind.SKY_HARVESTER.survey(view, 0, 64, 0, 1, 0);
        StructureRequirement placed = StructureBuilder
            .placeNext(survey, StructurePartKind.HARVESTER_MAST, new StructureBuilder.Placer() {

                @Override
                public boolean place(int dx, int dy, int dz) {
                    return dy == 2;
                }
            });
        assertEquals(2, placed.dy());
        assertNull(StructureBuilder.placeNext(survey, StructurePartKind.CRADLE_DECK, new StructureBuilder.Placer() {

            @Override
            public boolean place(int dx, int dy, int dz) {
                throw new AssertionError("a part of another machine");
            }
        }));
    }
}
