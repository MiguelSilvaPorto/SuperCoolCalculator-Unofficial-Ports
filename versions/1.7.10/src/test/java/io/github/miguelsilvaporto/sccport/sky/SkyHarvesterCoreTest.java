package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class SkyHarvesterCoreTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SkyTestSupport.init();
    }

    @AfterEach
    void reset() {
        SkyConfig.reset();
        SkyPhotonTrack.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    private static final class FakeWorld implements SkyHarvesterWorld {

        boolean loaded = true;
        boolean formed = true;
        boolean skyWorld = true;
        boolean canSeeSky = true;
        boolean raining = false;
        boolean powerEnabled = true;
        boolean powerSource = true;
        boolean acceptPower = true;
        boolean acceptNetwork = false;
        boolean acceptAdjacent = false;
        boolean watched = false;
        long dayTime;
        long gameTime;
        long powerStorage = 10_000_000L;
        long powerDrawn;
        int powerSimulations;
        final List<ItemStack> network = new ArrayList<ItemStack>();
        final List<ItemStack> adjacent = new ArrayList<ItemStack>();
        final List<String> sounds = new ArrayList<String>();
        int bursts;
        int syncs;
        int formedCalls;
        int litCalls;
        boolean lastLit;
        ItemStack lastNetwork;
        ItemStack lastAdjacent;

        @Override
        public boolean blockLoaded(int x, int y, int z) {
            return loaded;
        }

        @Override
        public boolean isFormed(int x, int y, int z) {
            return formed;
        }

        @Override
        public void setFormed(int x, int y, int z, boolean formed) {
            formedCalls++;
            this.formed = formed;
        }

        @Override
        public void setMastLit(int x, int y, int z, boolean lit) {
            litCalls++;
            lastLit = lit;
        }

        @Override
        public boolean isSkyWorld() {
            return skyWorld;
        }

        @Override
        public boolean canSeeSky(int x, int y, int z) {
            return canSeeSky;
        }

        @Override
        public boolean isRainingAt(int x, int y, int z) {
            return raining;
        }

        @Override
        public long dayTime() {
            return dayTime;
        }

        @Override
        public long gameTime() {
            return gameTime;
        }

        @Override
        public boolean powerEnabled() {
            return powerEnabled;
        }

        @Override
        public long drawPower(long wanted, boolean simulate) {
            if (simulate) {
                powerSimulations++;
                return Math.min(wanted, powerStorage);
            }
            long got = Math.min(wanted, powerStorage);
            powerStorage -= got;
            powerDrawn += got;
            return got;
        }

        @Override
        public boolean hasPowerSource() {
            return powerSource;
        }

        @Override
        public long givePower(long amount) {
            if (!acceptPower) {
                return 0L;
            }
            long got = Math.min(amount, Integer.MAX_VALUE);
            return got;
        }

        @Override
        public boolean hasPowerTarget() {
            return powerSource;
        }

        @Override
        public ItemStack insertNetwork(ItemStack stack) {
            lastNetwork = stack.copy();
            if (!acceptNetwork) {
                return stack;
            }
            network.add(stack.copy());
            return null;
        }

        @Override
        public ItemStack insertAdjacent(ItemStack stack) {
            lastAdjacent = stack.copy();
            if (!acceptAdjacent) {
                return stack;
            }
            adjacent.add(stack.copy());
            return null;
        }

        @Override
        public void playSound(String key, double x, double y, double z, float volume, float pitch) {
            sounds.add(key);
        }

        @Override
        public void burst(int x, int y, int z, int kind) {
            bursts++;
        }

        @Override
        public void sync() {
            syncs++;
        }

        @Override
        public boolean watched() {
            return watched;
        }
    }

    private static LensItem lens(SccTier tier) {
        return new LensItem(tier);
    }

    private static SkyHarvesterCore fresh(FakeWorld world, LensItem lens) {
        SkyHarvesterCore core = new SkyHarvesterCore();
        core.setPosition(1, 64, 1);
        core.setWorldKey(world);
        if (lens != null) {
            core.setStack(SkyHarvesterCore.SLOT_LENS, new ItemStack(lens, 1));
        }
        return core;
    }

    private static void runSeconds(SkyHarvesterCore core, FakeWorld world, int seconds) {
        for (int i = 0; i < seconds * 20; i++) {
            world.gameTime++;
            core.tick(world);
        }
    }

    @Test
    void formationStatusesAndStatusPriorityMatchTheHarvester() {
        FakeWorld world = new FakeWorld();
        world.formed = false;
        SkyHarvesterCore core = fresh(world, null);
        runSeconds(core, world, 1);
        assertEquals("nolens", core.status());
        assertFalse(core.formed());
        assertSame(0, core.beams());

        core.setStack(SkyHarvesterCore.SLOT_LENS, new ItemStack(lens(SccTier.BASIC), 1));
        runSeconds(core, world, 1);
        assertEquals("incomplete", core.status());
        world.formed = true;
        runSeconds(core, world, 1);
        assertEquals("harvesting", core.status());
        assertTrue(core.formed());
        assertTrue(world.formedCalls >= 1);
        assertEquals(1, core.beams());

        world.skyWorld = false;
        runSeconds(core, world, 1);
        assertEquals("nodim", core.status());
        world.skyWorld = true;
        world.canSeeSky = false;
        runSeconds(core, world, 1);
        assertEquals("nosky", core.status());
        world.canSeeSky = true;
        world.raining = true;
        runSeconds(core, world, 1);
        assertEquals("rain", core.status());
        world.raining = false;
        world.canSeeSky = true;
        world.skyWorld = true;
        world.powerSource = false;
        runSeconds(core, world, 1);
        assertEquals("nopower", core.status());
        world.powerSource = true;
        world.powerStorage = 0L;
        runSeconds(core, world, 1);
        assertEquals("lowpower", core.status());
        assertEquals(0L, core.drawing());

        // No-sky mode makes the harvester blind and charges x2 (200 %) with spinning beams.
        SkyConfig.setNoSkyAllowed(true);
        SkyConfig.setNoSkyCost(200);
        world.skyWorld = false;
        world.powerStorage = 100_000L;
        runSeconds(core, world, 1);
        assertEquals("blind", core.status());
        assertEquals(80L, core.drawing());
        assertEquals(1, core.beams());
        SkyConfig.setNoSkyAllowed(false);
        runSeconds(core, world, 1);
        assertEquals("nodim", core.status());
        assertEquals(0L, core.drawing());
    }

    @Test
    void matterHarvestingDrawsPowerProgressesAndDeliversWithoutLoss() {
        FakeWorld world = new FakeWorld();
        world.acceptNetwork = true;
        SkyHarvesterCore core = fresh(world, lens(SccTier.BASIC));
        runSeconds(core, world, 1);
        assertEquals("harvesting", core.status());
        assertEquals(40L, core.drawing());
        assertEquals(1, core.beams() & 0b11111);
        // One second draws 20 ticks of 40 FE/t.
        assertEquals(800L, world.powerDrawn);
        double oneSecond = 20.0D * SkyObject.RED_DWARF.heightFactor(0.0D) / 400.0D;
        assertEquals(oneSecond, core.progress(SkyObject.RED_DWARF), 0.0001D);
        assertEquals(0.0D, core.progress(SkyObject.YELLOW_STAR), 0.0D);
        assertEquals(0, world.network.size());

        runSeconds(core, world, 18);
        assertTrue(core.progress(SkyObject.RED_DWARF) < 1.0D);
        assertEquals(1, world.network.size());
        assertSame(
            ForgeMaterials.RED_DWARF_EMBER,
            world.network.get(0)
                .getItem());
        assertEquals(1, world.network.get(0).stackSize);
        assertTrue(world.sounds.contains("harvester_collect"));
        assertEquals(40L * 20L * 19L, world.powerDrawn);
        assertNull(core.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT));
        assertEquals(1 << 0, core.beams());
    }

    @Test
    void fullOutputStopsProgressAndResumesAfterNetworkSpace() {
        FakeWorld world = new FakeWorld();
        world.acceptNetwork = false;
        world.acceptAdjacent = false;
        SkyHarvesterCore core = fresh(world, lens(SccTier.BASIC));
        core.setStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT, new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 64));
        runSeconds(core, world, 17);
        assertEquals("full", core.status());
        assertEquals(1.0D, core.progress(SkyObject.RED_DWARF), 0.000001D);
        assertEquals(64, core.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT).stackSize);
        assertEquals(0, world.network.size());
        assertEquals(ForgeMaterials.RED_DWARF_EMBER, world.lastNetwork.getItem());

        world.acceptNetwork = true;
        runSeconds(core, world, 2);
        assertTrue("full".equals(core.status()) || "harvesting".equals(core.status()));
        assertNull(core.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT), "what was kept goes out as well");
        int sent = 0;
        for (ItemStack each : world.network) {
            sent += each.stackSize;
        }
        assertEquals(65, sent);
        assertTrue(core.progress(SkyObject.RED_DWARF) < 1.0D);
    }

    @Test
    void leftoversGoOutAlsoWhenNothingIsHarvested() {
        FakeWorld world = new FakeWorld();
        SkyHarvesterCore core = fresh(world, null);
        core.setStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT, new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 40));
        runSeconds(core, world, 3);
        assertEquals(40, core.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT).stackSize, "no room anywhere yet");
        world.acceptAdjacent = true;
        runSeconds(core, world, 2);
        assertNull(core.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT));
        assertEquals(1, world.adjacent.size());
        assertEquals(40, world.adjacent.get(0).stackSize);
    }

    @Test
    void deliveryOrderIsNetworkThenAdjacentThenFiveOutputSlots() {
        FakeWorld world = new FakeWorld();
        world.acceptNetwork = true;
        SkyHarvesterCore networkCore = fresh(world, lens(SccTier.BASIC));
        runSeconds(networkCore, world, 17);
        assertEquals(1, world.network.size());
        assertEquals(0, world.adjacent.size());

        FakeWorld adjacentWorld = new FakeWorld();
        adjacentWorld.acceptAdjacent = true;
        SkyHarvesterCore adjacentCore = fresh(adjacentWorld, lens(SccTier.BASIC));
        runSeconds(adjacentCore, adjacentWorld, 17);
        assertEquals(1, adjacentWorld.adjacent.size());
        assertNull(adjacentCore.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT));

        FakeWorld slotWorld = new FakeWorld();
        SkyHarvesterCore slotCore = fresh(slotWorld, lens(SccTier.BASIC));
        runSeconds(slotCore, slotWorld, 17);
        ItemStack slot = slotCore.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT);
        assertNotNull(slot);
        assertSame(ForgeMaterials.RED_DWARF_EMBER, slot.getItem());
        assertEquals(1, slot.stackSize);
        assertEquals(0, slotWorld.network.size());
    }

    @Test
    void singularityLensReachesAllFiveAndPulsingNeutronDoublesOnEvenSeconds() {
        FakeWorld world = new FakeWorld();
        world.dayTime = 0L;
        // The work tick lands on gameTime 40 (an even second) after one runSeconds.
        world.gameTime = 20L;
        SkyHarvesterCore core = fresh(world, lens(SccTier.SINGULARITY));
        runSeconds(core, world, 1);
        assertEquals(0b11111, core.beams());
        // Difficulty: red dwarf reaches only; singularity should have all five progress values > 0.
        for (SkyObject object : SkyObject.values()) {
            assertTrue(core.progress(object) > 0.0D, object.id());
        }
        // The neutron star only gains on even seconds (gameTime/20 % 2 == 0).
        SkyObject neutron = SkyObject.NEUTRON_STAR;
        double afterSecondOne = core.progress(neutron);
        double perEven = 20.0D * 3.5D
            * neutron.heightFactor(0.0D)
            * neutron.bonus(world.dayTime)
            * 2.0D
            / neutron.ticksPerItem();
        assertEquals(perEven, afterSecondOne, 0.000001D);
        // Second second is odd: no pulse, so no gain.
        runSeconds(core, world, 1);
        assertEquals(afterSecondOne, core.progress(neutron), 0.000001D);
        // Third second is even again.
        runSeconds(core, world, 1);
        assertEquals(afterSecondOne * 2.0D, core.progress(neutron), 0.000001D);
        assertTrue(world.sounds.contains("harvester_pulse"));
    }

    @Test
    void photonModeProducesPowerSharedAndRespectsServerSwitch() {
        FakeWorld world = new FakeWorld();
        world.dayTime = 6000L;
        SkyHarvesterCore core = fresh(world, lens(SccTier.BASIC));
        assertTrue(core.setPhotonMode(true));
        runSeconds(core, world, 1);
        assertEquals("photons", core.status());
        assertEquals(0L, core.drawing());
        double raw = Photons.rate(50, 1, world.dayTime);
        long wanted = Math.round(raw * 20.0D);
        assertEquals(Math.max(0L, wanted / 20L), core.producing());
        assertEquals(100, core.share());
        assertEquals(1, core.beams());

        // Sharing: a second better harvester in range halves this one, while the better one keeps 100 %.
        SkyPhotonTrack.clear();
        FakeWorld worldA = new FakeWorld();
        FakeWorld worldB = new FakeWorld();
        worldA.dayTime = 6000L;
        worldB.dayTime = 6000L;
        SkyHarvesterCore basic = fresh(worldA, lens(SccTier.BASIC));
        SkyHarvesterCore better = fresh(worldB, lens(SccTier.RED_DWARF));
        better.setPosition(2, 64, 1);
        basic.setWorldKey("shared");
        better.setWorldKey("shared");
        assertTrue(basic.setPhotonMode(true));
        assertTrue(better.setPhotonMode(true));
        for (int i = 0; i < 40; i++) {
            worldA.gameTime++;
            worldB.gameTime++;
            basic.tick(worldA);
            better.tick(worldB);
        }
        assertEquals(50, basic.share());
        assertEquals(100, better.share());
        assertEquals("photons", basic.status());
        assertEquals("photons", better.status());

        SkyConfig.setPhotonOutput(0);
        assertTrue(core.setPhotonMode(false));
        assertFalse(core.setPhotonMode(true));
        assertTrue(core.setPhotonMode(false));
        runSeconds(core, world, 1);
        assertTrue("harvesting".equals(core.status()) || "nopower".equals(core.status()));
        SkyConfig.setPhotonOutput(100);

        FakeWorld noTarget = new FakeWorld();
        noTarget.acceptPower = false;
        noTarget.powerSource = false;
        SkyHarvesterCore core2 = fresh(noTarget, lens(SccTier.BASIC));
        assertTrue(core2.setPhotonMode(true));
        runSeconds(core2, noTarget, 1);
        assertEquals("nonetwork", core2.status());
        noTarget.powerSource = true;
        runSeconds(core2, noTarget, 1);
        assertEquals("powerfull", core2.status());
    }

    @Test
    void powerOutageStopsProgressAndNbtKeepsProgressAcrossRestart() {
        FakeWorld world = new FakeWorld();
        SkyHarvesterCore core = fresh(world, lens(SccTier.RED_DWARF));
        SkyTestSupport.register(core.lens(), "sky_test:lens_outage");
        runSeconds(core, world, 1);
        double progress = core.progress(SkyObject.RED_DWARF);
        assertTrue(progress > 0.0D);
        world.powerStorage = 0L;
        runSeconds(core, world, 1);
        assertEquals("lowpower", core.status());
        assertEquals(0L, core.drawing());
        assertEquals(progress, core.progress(SkyObject.RED_DWARF), 0.0D);
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        SkyHarvesterCore loaded = new SkyHarvesterCore();
        loaded.readNBT(tag);
        assertEquals(progress, loaded.progress(SkyObject.RED_DWARF), 0.0D);
        assertEquals("lowpower", loaded.status());
        assertEquals(0L, loaded.drawing());
    }

    @Test
    void unloadedHarvesterDoesNoPerTickWork() {
        FakeWorld world = new FakeWorld();
        world.loaded = false;
        SkyHarvesterCore core = fresh(world, lens(SccTier.BASIC));
        runSeconds(core, world, 5);
        assertEquals(0, world.syncs);
        assertEquals(0, world.powerSimulations);
        assertEquals(0, world.formedCalls);
        assertEquals(0, world.sounds.size());
        assertEquals("nolens", core.status());
        assertEquals(0.0D, core.progress(SkyObject.RED_DWARF), 0.0D);
        world.loaded = true;
        runSeconds(core, world, 2);
        assertEquals("harvesting", core.status());
        assertTrue(world.syncs > 0);
    }

    @Test
    void nbtRoundTripKeepsLensProgressModesAndInventoryAndDrainClearsOnce() {
        FakeWorld world = new FakeWorld();
        SkyHarvesterCore core = fresh(world, lens(SccTier.RED_DWARF));
        SkyTestSupport.register(core.lens(), "sky_test:lens_red_dwarf");
        SkyTestSupport.register(ForgeMaterials.SUN_CORE, "scc_test:sun_core");
        core.setPhotonMode(true);
        core.setBeamsHidden(true);
        runSeconds(core, world, 1);
        core.setStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT + 1, new ItemStack(ForgeMaterials.SUN_CORE, 3));
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);

        SkyHarvesterCore loaded = new SkyHarvesterCore();
        loaded.readNBT(tag);
        assertSame(
            SccTier.RED_DWARF,
            loaded.lens()
                .tier());
        assertTrue(loaded.photonMode());
        assertTrue(loaded.beamsHidden());
        assertEquals(core.producing(), loaded.producing());
        assertEquals(core.share(), loaded.share());
        assertEquals(core.beams(), loaded.beams());
        assertEquals(core.progress(SkyObject.RED_DWARF), loaded.progress(SkyObject.RED_DWARF), 0.0D);
        assertSame(
            ForgeMaterials.SUN_CORE,
            loaded.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT + 1)
                .getItem());
        assertEquals(3, loaded.getStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT + 1).stackSize);

        SkyHarvesterCore output = new SkyHarvesterCore();
        output.setStack(SkyHarvesterCore.SLOT_LENS, new ItemStack(lens(SccTier.BASIC), 1));
        output.setStack(SkyHarvesterCore.SLOT_FIRST_OUTPUT, new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 2));
        assertEquals(
            2,
            output.drain()
                .size());
        assertTrue(
            output.drain()
                .isEmpty());
        assertNull(output.getStack(0));
        assertNull(output.getStack(1));
        assertFalse(output.isItemValidForSlot(0, new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 1)));
        assertTrue(output.isItemValidForSlot(1, new ItemStack(ForgeMaterials.RED_DWARF_EMBER, 1)));
        assertFalse(output.isItemValidForSlot(1, new ItemStack(ForgeMaterials.SUN_CORE, 1)));
    }

    @Test
    void greatHarvesterFormationTimingFactorsStatusAndSizeNbtMatchTheOriginal() {
        FakeWorld world = new FakeWorld();
        world.formed = false;
        world.acceptNetwork = true;
        world.powerStorage = 10_000_000L;
        SkyHarvesterCore core = new SkyHarvesterCore(3);
        core.setPosition(1, 64, 1);
        core.setWorldKey(world);
        assertEquals(3, core.size());
        assertEquals(3, core.masts());
        assertEquals(6.1D, core.lensHeight(), 0.0D);

        // A great harvester reports incomplete before looking at the lens.
        runSeconds(core, world, 1);
        assertEquals("incomplete", core.status());
        assertFalse(core.formed());
        assertEquals(0, world.bursts);

        LensItem basicLens = lens(SccTier.BASIC);
        SkyTestSupport.register(basicLens, "sky_test:lens_great_basic");
        core.setStack(SkyHarvesterCore.SLOT_LENS, new ItemStack(basicLens, 1));
        world.formed = true;
        int guard = 0;
        while (!core.formed() && guard++ < 10) {
            world.gameTime++;
            core.tick(world);
        }
        assertTrue(core.formed(), "the five-tick survey must find the completed deck");
        long formedAt = core.formedAt();
        assertEquals(world.gameTime, formedAt);
        assertTrue(world.sounds.contains("forge_charge"));
        assertTrue(world.sounds.contains("forge_complete"));
        assertEquals(2, world.bursts);

        runSeconds(core, world, 2);
        assertEquals("harvesting", core.status());
        assertEquals(120L, core.drawing(), "big harvester draws 3x the lens energy");
        assertEquals(formedAt, core.formedAt());
        int syncs = world.syncs;
        long beforeBursts = world.bursts;
        runSeconds(core, world, 2);
        assertEquals(formedAt, core.formedAt(), "a running harvester must not restart its build animation");
        assertEquals(syncs, world.syncs);
        assertEquals(beforeBursts, world.bursts);

        assertEquals("harvesting", core.status(), "core before save");
        assertEquals(1, core.beams(), "core beams before save");
        assertEquals(120L, core.drawing(), "core drawing before save");
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        SkyHarvesterCore loaded = new SkyHarvesterCore(1);
        loaded.readNBT(tag);
        assertEquals(3, loaded.size());
        assertTrue(loaded.formed());
        assertEquals(formedAt, loaded.formedAt());
        loaded.setPosition(1, 64, 1);
        loaded.setWorldKey(world);
        assertNotNull(loaded.lens(), "loaded lens");
        assertEquals("harvesting", loaded.status(), "loaded core status before tick");
        assertEquals(120L, loaded.drawing(), "loaded core drawing before tick");
        runSeconds(loaded, world, 1);
        assertTrue(loaded.formed());
        assertEquals(formedAt, loaded.formedAt(), "loading the tile must not replay formation");
        assertEquals(beforeBursts, world.bursts);
        assertEquals("harvesting", loaded.status(), "loaded core status after tick");
        assertEquals(120L, loaded.drawing(), "loaded core drawing after tick");
        assertEquals(1, loaded.beams(), "loaded core beams after tick");

        // Great harvesters also check formation before the lens in photon mode.
        FakeWorld photonWorld = new FakeWorld();
        photonWorld.formed = false;
        SkyHarvesterCore photon = new SkyHarvesterCore(5);
        photon.setPosition(2, 64, 2);
        photon.setWorldKey(photonWorld);
        assertTrue(photon.setPhotonMode(true));
        runSeconds(photon, photonWorld, 1);
        assertEquals("incomplete", photon.status());
        assertEquals(5, photon.masts());
        assertEquals(10.2D, photon.lensHeight(), 0.0D);
    }
}
