package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class StarForgeTileEntityTest {

    @AfterEach
    void reset() {
        ForgeConfig.reset();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ForgePower.Draw granted(long wanted) {
        return new ForgePower.Draw(wanted, true);
    }

    private static ForgePower.Draw denied(boolean controller) {
        return new ForgePower.Draw(0L, controller);
    }

    @Test
    void descriptionPacketCarriesFormedAtWithoutClientReplay() {
        NBTTagCompound source = new NBTTagCompound();
        source.setBoolean("Formed", true);
        source.setLong("FormedAt", 4321L);
        source.setString("Phase", "IDLE");
        source.setString("Status", "idle");
        TileEntityStarForge server = new TileEntityStarForge();
        server.readState(source);
        assertTrue(server.isFormed());
        assertEquals(4321L, server.formedAt());
        net.minecraft.network.play.server.S35PacketUpdateTileEntity packet = (net.minecraft.network.play.server.S35PacketUpdateTileEntity) server
            .getDescriptionPacket();
        NBTTagCompound synced = packet.func_148857_g();
        assertTrue(synced.getBoolean("Formed"));
        assertEquals(4321L, synced.getLong("FormedAt"));
        TileEntityStarForge client = new TileEntityStarForge();
        client.onDataPacket(null, packet);
        assertTrue(client.isFormed());
        assertEquals(4321L, client.formedAt(), "late clients must receive the saved timestamp, not restart it");
    }

    @Test
    void normalReactionChargesConsumesAndCopiesWorkNameAndBlockData() {
        TileEntityStarForge tile = new TileEntityStarForge();
        ItemStack work = stack(ForgeMaterials.PROTOSTAR_SHELL, 3);
        work.setStackDisplayName("Shell");
        NBTTagCompound block = new NBTTagCompound();
        block.setInteger("Energy", 42);
        work.getTagCompound()
            .setTag("BlockEntityTag", block);
        tile.setInventorySlotContents(0, work);
        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 8));
        tile.setStructureState(true, 1, true);
        ForgeRecipe recipe = ForgeRecipes.byId("red_dwarf_seed");

        tile.begin(recipe, 2, 100L);
        assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase());
        assertEquals(2, tile.sets());
        assertEquals(40, tile.duration());
        assertEquals(40_000L, tile.energyNeeded());
        assertEquals(0L, tile.energyHave());
        assertEquals("charging", tile.status());
        assertEquals("red_dwarf_seed", tile.recipeId());
        assertEquals(SccTier.RED_DWARF, tile.tier());
        assertEquals(ForgeRecipe.Event.NORMAL, tile.event());

        tile.tickCharge(140L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return granted(wanted);
            }
        });
        assertEquals(TileEntityStarForge.Phase.IDLE, tile.phase());
        assertEquals(0, tile.sets());
        assertNull(tile.recipeId());
        assertEquals(0L, tile.energyNeeded());
        assertEquals(0L, tile.energyHave());
        assertEquals(140L, tile.doneTick());
        assertEquals(ForgeRecipe.Event.NORMAL, tile.doneEvent());
        assertEquals(SccTier.RED_DWARF, tile.doneTier());
        assertEquals("idle", tile.status());
        assertEquals(1, tile.getStackInSlot(0).stackSize);
        assertNull(tile.getStackInSlot(1));
        ItemStack output = tile.getStackInSlot(2);
        assertNotNull(output);
        assertEquals(ForgeMaterials.RED_DWARF_SEED, output.getItem());
        assertEquals(2, output.stackSize);
        assertEquals(
            "Shell",
            output.getTagCompound()
                .getCompoundTag("display")
                .getString("Name"));
        assertEquals(
            42,
            output.getTagCompound()
                .getCompoundTag("BlockEntityTag")
                .getInteger("Energy"));
        block.setInteger("Energy", 99);
        assertEquals(
            42,
            output.getTagCompound()
                .getCompoundTag("BlockEntityTag")
                .getInteger("Energy"));
    }

    @Test
    void chargeTicksReportNetworkAndPowerStatesAndAbortOnInputLoss() {
        TileEntityStarForge tile = new TileEntityStarForge();
        tile.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 2));
        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 8));
        tile.setStructureState(true, 1, true);
        tile.begin(ForgeRecipes.byId("red_dwarf_seed"), 2, 100L);

        tile.tickCharge(110L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return denied(false);
            }
        });
        assertEquals("nonetwork", tile.status());
        assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase());
        assertEquals(0L, tile.energyHave());

        tile.tickCharge(120L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return denied(true);
            }
        });
        assertEquals("nopower", tile.status());
        assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase());

        tile.tickCharge(130L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return new ForgePower.Draw(10_000L, true);
            }
        });
        assertEquals("charging", tile.status());
        assertEquals(10_000L, tile.energyHave());
        assertEquals(250, tile.chargePermille());
        assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase());

        tile.tickCharge(150L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return granted(wanted);
            }
        });
        assertEquals(TileEntityStarForge.Phase.IDLE, tile.phase());
        assertEquals(2, tile.getStackInSlot(2).stackSize);

        // A second reaction starts, then losing the matter aborts without consuming anything.
        tile.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 2));
        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 8));
        tile.begin(ForgeRecipes.byId("red_dwarf_seed"), 1, 200L);
        tile.setInventorySlotContents(1, null);
        tile.tickCharge(210L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return granted(wanted);
            }
        });
        assertEquals(TileEntityStarForge.Phase.IDLE, tile.phase());
        assertEquals(0, tile.sets());
        assertNull(tile.recipeId());
        assertEquals("idle", tile.status());
        assertEquals(2, tile.getStackInSlot(0).stackSize);
        assertEquals(2, tile.getStackInSlot(2).stackSize);

        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 8));
        tile.begin(ForgeRecipes.byId("red_dwarf_seed"), 1, 300L);
        tile.setStructureState(false, 0, false);
        tile.tickCharge(310L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return granted(wanted);
            }
        });
        assertEquals(TileEntityStarForge.Phase.IDLE, tile.phase());
        assertEquals("idle", tile.status());
    }

    @Test
    void overclockAndRegulatorChangeEnergyTimeAndChargeDraw() {
        TileEntityStarForge tile = new TileEntityStarForge();
        tile.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1));
        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 4));
        tile.setInventorySlotContents(3, stack(ForgeMaterials.FORGE_OVERCLOCK, 1));
        tile.setInventorySlotContents(4, stack(ForgeMaterials.FORGE_REGULATOR, 2));
        tile.setStructureState(true, 1, true);
        assertEquals(1, tile.overclock());
        assertEquals(2, tile.regulator());
        assertEquals(98, tile.energyPercent());
        assertEquals(150, tile.chargePercent());
        assertEquals(82, tile.durationPercent());

        tile.begin(ForgeRecipes.byId("red_dwarf_seed"), 1, 0L);
        assertEquals(19_600L, tile.energyNeeded());
        assertEquals(32, tile.duration());
        final long[] requested = { -1L };
        tile.tickCharge(1L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                requested[0] = wanted;
                return new ForgePower.Draw(0L, true);
            }
        });
        assertEquals(19_600L, requested[0]);

        TileEntityStarForge capped = new TileEntityStarForge();
        capped.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1));
        capped.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 4));
        capped.setInventorySlotContents(3, stack(ForgeMaterials.FORGE_OVERCLOCK, 99));
        capped.setStructureState(true, 1, true);
        assertEquals(4, capped.overclock());
        assertEquals(148, capped.energyPercent());
        assertEquals(300, capped.chargePercent());
        assertEquals(28, capped.durationPercent());
        capped.begin(ForgeRecipes.byId("red_dwarf_seed"), 1, 0L);
        assertEquals(29_600L, capped.energyNeeded());
        assertEquals(11, capped.duration());
        final long[] cappedAsked = { -1L };
        capped.tickCharge(1L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                cappedAsked[0] = wanted;
                return new ForgePower.Draw(0L, true);
            }
        });
        assertEquals(29_600L, cappedAsked[0]);
    }

    @Test
    void powerOffFinishesWithoutNetworkAndTimeElapsedIsEnough() {
        ControllerConfig old = ControllerConfig.get();
        ControllerConfig off = new ControllerConfig();
        off.setPower(false);
        ControllerConfig.setGlobal(off);
        try {
            TileEntityStarForge tile = new TileEntityStarForge();
            tile.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1));
            tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 4));
            tile.setStructureState(true, 1, true);
            tile.begin(ForgeRecipes.byId("red_dwarf_seed"), 1, 100L);
            assertEquals(0L, tile.energyNeeded());
            assertEquals(40, tile.duration());
            final int[] draws = { 0 };
            TileEntityStarForge.PowerSource source = new TileEntityStarForge.PowerSource() {

                @Override
                public ForgePower.Draw draw(long wanted) {
                    draws[0]++;
                    return denied(false);
                }
            };
            tile.tickCharge(139L, source);
            assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase());
            assertEquals(0, draws[0]);
            tile.tickCharge(140L, source);
            assertEquals(TileEntityStarForge.Phase.IDLE, tile.phase());
            assertEquals(0, draws[0]);
            assertEquals(1, tile.getStackInSlot(2).stackSize);
        } finally {
            ControllerConfig.setGlobal(old);
            ForgeConfig.reset();
        }
    }

    @Test
    void supernovaAndCollapseUseLongerDurationAndQuickFollowUp() {
        TileEntityStarForge tile = new TileEntityStarForge();
        tile.setInventorySlotContents(0, stack(ForgeMaterials.STELLAR_STEEL_INGOT, 2));
        tile.setInventorySlotContents(1, stack(ForgeMaterials.NEUTRONIUM, 4));
        tile.setStructureState(true, 1, true);
        ForgeRecipe neutron = ForgeRecipes.byId("star_core_neutron_star");
        tile.begin(neutron, 1, 100L);
        assertEquals(ForgeRecipe.Event.SUPERNOVA, tile.event());
        assertEquals(SccTier.NEUTRON_STAR, tile.tier());
        assertEquals(72, tile.duration());
        assertEquals(1_600_000L, tile.energyNeeded());
        TileEntityStarForge.PowerSource source = new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return granted(wanted);
            }
        };
        // One pylon draws up to 250k per tick; seven ticks fill 1.6M, but time still matters.
        long[] tickTimes = { 100L, 101L, 102L, 103L, 104L, 105L, 106L };
        for (long time : tickTimes) {
            tile.tickCharge(time, source);
        }
        assertEquals(1_600_000L, tile.energyHave());
        assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase(), "energy alone is not enough");
        tile.tickCharge(172L, source);
        assertEquals(TileEntityStarForge.Phase.IDLE, tile.phase());
        assertEquals(ForgeRecipe.Event.SUPERNOVA, tile.doneEvent());
        assertEquals(SccTier.NEUTRON_STAR, tile.doneTier());
        assertNotNull(tile.getStackInSlot(2));
        assertEquals(
            ForgeMaterials.STAR_CORE_NEUTRON_STAR,
            tile.getStackInSlot(2)
                .getItem());
        assertNull(tile.getStackInSlot(0));
        assertNull(tile.getStackInSlot(1));

        // doneTick = 172; starting 100 ticks later triggers the quick duration (44 instead of 72).
        tile.setInventorySlotContents(0, stack(ForgeMaterials.STELLAR_STEEL_INGOT, 2));
        tile.setInventorySlotContents(1, stack(ForgeMaterials.DARK_MATTER, 4));
        tile.setInventorySlotContents(2, null);
        tile.begin(ForgeRecipes.byId("star_core_singularity"), 1, 272L);
        assertEquals(ForgeRecipe.Event.COLLAPSE, tile.event());
        assertEquals(SccTier.SINGULARITY, tile.tier());
        assertEquals(44, tile.duration());
        assertEquals(4_000_000L, tile.energyNeeded());
    }

    @Test
    void finishWaitsForOutputRoomAndNeverConsumesWhenFull() {
        TileEntityStarForge tile = new TileEntityStarForge();
        tile.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1));
        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 4));
        tile.setInventorySlotContents(2, stack(ForgeMaterials.DARK_MATTER, 64));
        tile.setStructureState(true, 1, true);
        tile.begin(ForgeRecipes.byId("red_dwarf_seed"), 1, 0L);
        TileEntityStarForge.PowerSource source = new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return granted(wanted);
            }
        };
        tile.tickCharge(40L, source);
        assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase());
        assertEquals("full", tile.status());
        assertEquals(1, tile.getStackInSlot(0).stackSize);
        assertEquals(4, tile.getStackInSlot(1).stackSize);
        assertEquals(
            ForgeMaterials.DARK_MATTER,
            tile.getStackInSlot(2)
                .getItem());
        assertEquals(64, tile.getStackInSlot(2).stackSize);

        tile.setInventorySlotContents(2, null);
        tile.tickCharge(41L, source);
        assertEquals(TileEntityStarForge.Phase.IDLE, tile.phase());
        assertEquals(1, tile.getStackInSlot(2).stackSize);
        assertEquals(
            ForgeMaterials.RED_DWARF_SEED,
            tile.getStackInSlot(2)
                .getItem());
        assertNull(tile.getStackInSlot(0));
        assertNull(tile.getStackInSlot(1));
    }

    @Test
    void inventoryRoutingAutomationAndDrainFollowTheOriginal() {
        TileEntityStarForge tile = new TileEntityStarForge();
        assertEquals(5, tile.getSizeInventory());
        assertEquals(64, tile.getInventoryStackLimit());
        assertFalse(tile.hasCustomInventoryName());
        assertEquals("container.star_forge", tile.getInventoryName());
        assertTrue(tile.acceptsMatter(stack(ForgeMaterials.RED_DWARF_EMBER, 1)));
        assertTrue(tile.forgeable(stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertEquals(0, tile.slotFor(stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertEquals(1, tile.slotFor(stack(ForgeMaterials.RED_DWARF_EMBER, 1)));
        assertEquals(-1, tile.slotFor(stack(ForgeMaterials.STAR_SHARD, 1)));
        assertTrue(tile.takesAsMatter(stack(ForgeMaterials.DARK_MATTER, 1)));
        assertFalse(tile.takesAsMatter(stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertEquals(-1, tile.slotFor(null));

        tile.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1));
        assertEquals(1, tile.slotFor(stack(ForgeMaterials.DARK_MATTER, 1)));
        assertEquals(0, tile.slotFor(stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertTrue(tile.isItemValidForSlot(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertFalse(tile.isItemValidForSlot(0, stack(ForgeMaterials.DARK_MATTER, 1)));
        assertTrue(tile.isItemValidForSlot(1, stack(ForgeMaterials.DARK_MATTER, 1)));
        assertFalse(tile.isItemValidForSlot(1, stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertFalse(tile.isItemValidForSlot(2, stack(ForgeMaterials.RED_DWARF_SEED, 1)));
        assertTrue(tile.isItemValidForSlot(3, stack(ForgeMaterials.FORGE_OVERCLOCK, 1)));
        assertFalse(tile.isItemValidForSlot(3, stack(ForgeMaterials.FORGE_REGULATOR, 1)));
        assertTrue(tile.isItemValidForSlot(4, stack(ForgeMaterials.FORGE_REGULATOR, 1)));
        assertFalse(tile.isItemValidForSlot(4, stack(ForgeMaterials.FORGE_OVERCLOCK, 1)));

        assertEquals(3, tile.getAccessibleSlotsFromSide(0).length);
        assertEquals(0, tile.getAccessibleSlotsFromSide(0)[0]);
        assertEquals(1, tile.getAccessibleSlotsFromSide(0)[1]);
        assertEquals(2, tile.getAccessibleSlotsFromSide(0)[2]);
        assertTrue(tile.canInsertItem(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1), 0));
        assertFalse(tile.canInsertItem(1, stack(ForgeMaterials.PROTOSTAR_SHELL, 1), 0));
        assertTrue(tile.canInsertItem(1, stack(ForgeMaterials.RED_DWARF_EMBER, 1), 0));
        assertFalse(tile.canInsertItem(0, stack(ForgeMaterials.RED_DWARF_EMBER, 1), 0));
        assertFalse(tile.canInsertItem(2, stack(ForgeMaterials.RED_DWARF_SEED, 1), 0));
        assertFalse(tile.canInsertItem(3, stack(ForgeMaterials.FORGE_OVERCLOCK, 1), 0));
        assertTrue(tile.canExtractItem(2, stack(ForgeMaterials.RED_DWARF_SEED, 1), 0));
        assertFalse(tile.canExtractItem(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 1), 0));
        assertFalse(tile.canExtractItem(4, stack(ForgeMaterials.FORGE_REGULATOR, 1), 0));

        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 7));
        tile.setInventorySlotContents(2, stack(ForgeMaterials.RED_DWARF_SEED, 3));
        tile.setInventorySlotContents(3, stack(ForgeMaterials.FORGE_OVERCLOCK, 4));
        tile.setInventorySlotContents(4, stack(ForgeMaterials.FORGE_REGULATOR, 2));
        ItemStack taken = tile.decrStackSize(1, 3);
        assertEquals(3, taken.stackSize);
        assertEquals(4, tile.getStackInSlot(1).stackSize);
        assertEquals(3, tile.decrStackSize(2, 99).stackSize);
        assertNull(tile.getStackInSlot(2));
        assertNull(tile.decrStackSize(2, 1));
        assertNull(tile.decrStackSize(0, 0));

        List<ItemStack> drained = tile.drain();
        assertEquals(4, drained.size());
        assertTrue(
            tile.drain()
                .isEmpty());
        assertEquals(5, tile.getSizeInventory());
    }

    @Test
    void progressAndSlotsSurviveNbtRoundTripAndContinueCharging() {
        ForgeTestRegistry.register(ForgeMaterials.PROTOSTAR_SHELL, "scc_forge_test:shell");
        ForgeTestRegistry.register(ForgeMaterials.RED_DWARF_EMBER, "scc_forge_test:ember");
        ForgeTestRegistry.register(ForgeMaterials.RED_DWARF_SEED, "scc_forge_test:seed");
        ForgeTestRegistry.register(ForgeMaterials.FORGE_OVERCLOCK, "scc_forge_test:overclock");
        ForgeTestRegistry.register(ForgeMaterials.FORGE_REGULATOR, "scc_forge_test:regulator");

        TileEntityStarForge tile = new TileEntityStarForge();
        tile.setInventorySlotContents(0, stack(ForgeMaterials.PROTOSTAR_SHELL, 3));
        tile.setInventorySlotContents(1, stack(ForgeMaterials.RED_DWARF_EMBER, 9));
        tile.setInventorySlotContents(2, stack(ForgeMaterials.RED_DWARF_SEED, 1));
        tile.setInventorySlotContents(3, stack(ForgeMaterials.FORGE_OVERCLOCK, 1));
        tile.setInventorySlotContents(4, stack(ForgeMaterials.FORGE_REGULATOR, 1));
        tile.setStructureState(true, 0b0101, true);
        tile.begin(ForgeRecipes.byId("red_dwarf_seed"), 2, 100L);
        tile.tickCharge(125L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return new ForgePower.Draw(10_000L, true);
            }
        });
        String expectedStatus = tile.status();
        int expectedPermille = tile.chargePermille();
        assertEquals(TileEntityStarForge.Phase.CHARGE, tile.phase());

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeState(tag);
        assertTrue(tag.hasKey("Inventory"));
        assertTrue(tag.hasKey("Upgrades"));
        assertEquals("CHARGE", tag.getString("Phase"));
        assertEquals("red_dwarf_seed", tag.getString("Recipe"));
        assertEquals(2, tag.getInteger("Sets"));
        assertEquals(0b0101, tag.getInteger("Pylons"));
        assertTrue(tag.getBoolean("Formed"));
        assertEquals(expectedPermille, tag.getInteger("Permille"));

        TileEntityStarForge loaded = new TileEntityStarForge();
        loaded.readState(tag);
        assertEquals(TileEntityStarForge.Phase.CHARGE, loaded.phase());
        assertEquals(tile.startTick(), loaded.startTick());
        assertEquals(tile.duration(), loaded.duration());
        assertEquals(tile.energyNeeded(), loaded.energyNeeded());
        assertEquals(tile.energyHave(), loaded.energyHave());
        assertEquals(tile.sets(), loaded.sets());
        assertEquals(tile.recipeId(), loaded.recipeId());
        assertEquals(tile.event(), loaded.event());
        assertEquals(tile.tier(), loaded.tier());
        assertEquals(tile.doneTick(), loaded.doneTick());
        assertEquals(tile.doneEvent(), loaded.doneEvent());
        assertEquals(tile.doneTier(), loaded.doneTier());
        assertEquals(tile.pylons(), loaded.pylons());
        assertEquals(tile.isFormed(), loaded.isFormed());
        assertEquals(tile.formedAt(), loaded.formedAt());
        assertEquals(expectedStatus, loaded.status());
        assertEquals(expectedPermille, loaded.chargePermille());
        assertEquals(1, loaded.overclock());
        assertEquals(1, loaded.regulator());
        assertEquals(3, loaded.getStackInSlot(0).stackSize);
        assertEquals(9, loaded.getStackInSlot(1).stackSize);
        assertEquals(1, loaded.getStackInSlot(2).stackSize);
        assertEquals(
            ForgeMaterials.FORGE_OVERCLOCK,
            loaded.getStackInSlot(3)
                .getItem());
        assertEquals(
            ForgeMaterials.FORGE_REGULATOR,
            loaded.getStackInSlot(4)
                .getItem());

        loaded.tickCharge(150L, new TileEntityStarForge.PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return granted(wanted);
            }
        });
        assertEquals(TileEntityStarForge.Phase.IDLE, loaded.phase());
        assertEquals(3, loaded.getStackInSlot(2).stackSize);
        assertEquals(1, loaded.getStackInSlot(0).stackSize);
        assertEquals(1, loaded.getStackInSlot(1).stackSize);
        assertEquals(
            ForgeMaterials.RED_DWARF_SEED,
            loaded.getStackInSlot(2)
                .getItem());

        TileEntityStarForge empty = new TileEntityStarForge();
        empty.readState(new NBTTagCompound());
        assertEquals(TileEntityStarForge.Phase.IDLE, empty.phase());
        assertEquals("idle", empty.status());
        assertEquals(0, empty.chargePermille());
        assertEquals(-1000L, empty.doneTick());
        assertEquals(SccTier.RED_DWARF, empty.tier());
        assertTrue(empty.getStackInSlot(0) == null);
    }
}
