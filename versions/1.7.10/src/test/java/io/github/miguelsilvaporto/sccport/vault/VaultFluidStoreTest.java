package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

class VaultFluidStoreTest {

    private static final Fluid WATER = VaultTestFluids.WATER;
    private static final Fluid LAVA = VaultTestFluids.LAVA;

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    private static FluidKey key(Fluid fluid, int tag) {
        return VaultTestFluids.key(fluid, tag);
    }

    private static VaultFluidStore store(int tanks, int perTank, Runnable changed) {
        return new VaultFluidStore(tanks, perTank, changed, VaultTestFluids.FACTORY);
    }

    @Test
    void tankAndPerTankLimitsAllowRepeatedFluidInSeveralTanks() {
        int[] dirty = { 0 };
        VaultFluidStore store = store(4, 4000, new Runnable() {

            @Override
            public void run() {
                dirty[0]++;
            }
        });
        FluidKey water = key(WATER, -1);
        FluidKey taggedWater = key(WATER, 1);
        FluidKey lava = key(LAVA, -1);
        FluidKey taggedLava = key(LAVA, 2);

        assertEquals(5000L, store.fillKey(water, 5000L, true));
        assertEquals(0L, store.totalAmount());
        assertEquals(0, dirty[0]);
        assertEquals(5000L, store.fillKey(water, 5000L, false));
        assertEquals(2, store.usedTanks(), "a fluid past perTank opens a second tank");
        assertEquals(1000L, store.fillKey(water, 1000L, false));
        assertEquals(6000L, store.totalAmount());
        assertEquals(2, store.usedTanks());
        assertEquals(4000L, store.fillKey(taggedWater, 4000L, false));
        assertEquals(3000L, store.fillKey(lava, 3000L, true));
        assertEquals(3000L, store.fillKey(lava, 3000L, false));
        assertEquals(4, store.usedTanks());
        assertEquals(0L, store.fillKey(taggedLava, 9999L, false), "fifth kind refused at four tanks");
        assertEquals(13000L, store.totalAmount());

        FluidTankInfo[] info = store.getTankInfo(ForgeDirection.UNKNOWN);
        assertEquals(4, info.length);
        long totalInfo = 0L;
        for (FluidTankInfo tank : info) {
            assertEquals(4000, tank.capacity);
            if (tank.fluid != null) {
                totalInfo += tank.fluid.amount;
            }
        }
        assertEquals(13000L, totalInfo);
        assertEquals(4, store.getTanks());
        assertNotNull(store.getFluidInTank(0));
        assertNull(store.getFluidInTank(4));
        assertEquals(4000, store.getTankCapacity(0));
        assertTrue(store.canFill(ForgeDirection.UNKNOWN, WATER));
        assertTrue(store.canDrain(ForgeDirection.UNKNOWN, WATER));
        assertFalse(store.canDrain(ForgeDirection.UNKNOWN, new Fluid("vault_missing_fluid")));

        assertEquals(3000L, store.amountOf(lava));
        assertEquals(6000L, store.amountOf(key(WATER, -1)));
        assertEquals(4, dirty[0], "only the four executed fills changed the store");

        // Forge IFluidHandler: false simulates, true executes.
        FluidStack drained = store.drain(ForgeDirection.UNKNOWN, VaultTestFluids.stack(taggedWater, 500), false);
        assertNotNull(drained);
        assertEquals(500, drained.amount);
        assertEquals(4000L, store.amountOf(taggedWater));
        FluidStack realDrained = store.drain(ForgeDirection.UNKNOWN, VaultTestFluids.stack(taggedWater, 500), true);
        assertNotNull(realDrained);
        assertEquals(3500L, store.amountOf(taggedWater));
        // drain(int) uses the first entry's identity, like SccFluidStore.drain(int).
        FluidStack first = store.drain(ForgeDirection.UNKNOWN, 500, true);
        assertNotNull(first);
        assertEquals(
            WATER.getName(),
            first.getFluid()
                .getName());
        assertNull(first.tag);
        assertEquals(5500L, store.amountOf(water));
        assertEquals(6, dirty[0], "only the two executed drains changed the store");
        assertNull(store.drain(ForgeDirection.UNKNOWN, 0, false));
    }

    @Test
    void unlimitedSingularityAcceptsManyTanksAndLongTotals() {
        VaultFluidStore store = store(-1, -1, null);
        for (int i = 0; i < 200; i++) {
            FluidKey fluid = i % 2 == 0 ? key(WATER, i) : key(LAVA, i);
            assertEquals(1000L, store.fillKey(fluid, 1000L, false));
        }
        assertEquals(200, store.usedTanks());
        assertEquals(200000L, store.totalAmount());
        assertEquals(0L, store.fillKey(key(WATER, 999), 0L, false));
        assertTrue(store.unlimited());
        assertEquals(Integer.MAX_VALUE, store.perTankCapacity());
        assertEquals(201, store.getTanks(), "one extra empty tank is reported while room exists");

        NBTTagCompound saved = new NBTTagCompound();
        store.save(saved);
        VaultFluidStore loaded = store(-1, -1, null);
        loaded.load(saved);
        assertEquals(200000L, loaded.totalAmount());
        assertEquals(200, loaded.usedTanks());
        for (int i = 0; i < 200; i++) {
            FluidKey fluid = i % 2 == 0 ? key(WATER, i) : key(LAVA, i);
            assertEquals(1000L, loaded.amountOf(fluid));
        }
    }

    @Test
    void manyFluidsSplitIntoSafeNbtParts() throws Exception {
        VaultFluidStore store = store(-1, -1, null);
        for (int i = 0; i < 200; i++) {
            assertEquals(1000L, store.fillKey(key(i % 2 == 0 ? WATER : LAVA, i), 1000L, false));
        }
        assertEquals(200000L, store.totalAmount());
        List<NBTTagCompound> parts = store.splitStore(600);
        assertTrue(parts.size() > 1, "splitStore should split many fluids into packet-safe pieces");
        long total = 0L;
        for (NBTTagCompound part : parts) {
            NBTTagCompound wrapper = new NBTTagCompound();
            wrapper.setTag("BlockEntityTag", part);
            assertTrue(CompressedStreamTools.compress(wrapper).length <= 600);
            VaultFluidStore piece = store(-1, -1, null);
            piece.load(part);
            total += piece.totalAmount();
        }
        assertEquals(store.totalAmount(), total);
    }

    @Test
    void unreadableFluidEntriesAreKept() {
        NBTTagCompound saved = new NBTTagCompound();
        NBTTagList tanks = new NBTTagList();
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("FluidName", "missing_fluid");
        unknown.setInteger("Amount", 123);
        tanks.appendTag(unknown);
        saved.setTag("tanks", tanks);
        VaultFluidStore store = store(4, 4000, null);
        store.load(saved);
        assertEquals(0L, store.totalAmount());
        assertTrue(store.hasUnreadable());
        NBTTagCompound again = new NBTTagCompound();
        store.save(again);
        assertEquals(
            1,
            again.getTagList("tanks", 10)
                .tagCount());
        TileEntityFluidVault tile = new TileEntityFluidVault(StorageTier.BASIC, VaultTestFluids.FACTORY);
        tile.loadStoreFrom(saved);
        assertFalse(tile.emptyStore());
    }

    @Test
    void randomFillDrainMatchesSimplePerFluidModelThroughSaveLoad() {
        FluidKey[] keys = new FluidKey[] { key(WATER, -1), key(WATER, 1), key(WATER, 2), key(LAVA, -1), key(LAVA, 3) };
        Random random = new Random(0x5CC0F1DCL);
        for (int run = 0; run < 3; run++) {
            VaultFluidStore store = run == 0 ? store(4, 1000, null)
                : run == 1 ? store(3, 700, null) : store(-1, -1, null);
            Map<FluidKey, Long> model = new LinkedHashMap<FluidKey, Long>();
            long modelTotal = 0L;
            for (int step = 0; step < 1500; step++) {
                FluidKey fluid = keys[random.nextInt(keys.length)];
                long amount = 1L + random.nextInt(800);
                boolean fill = random.nextBoolean();
                boolean simulate = random.nextInt(5) == 0;
                long before = store.amountOf(fluid);
                List<VaultFluidStore.Entry> beforeEntries = store.entries();
                int usedBefore = store.usedTanks();
                long actual = fill ? store.fillKey(fluid, amount, simulate) : store.drainKey(fluid, amount, simulate);
                assertTrue(actual >= 0L && actual <= amount);
                long expected;
                if (fill) {
                    long space;
                    if (store.tanks() < 0) {
                        space = Long.MAX_VALUE;
                    } else {
                        space = 0L;
                        for (VaultFluidStore.Entry entry : beforeEntries) {
                            if (entry.key()
                                .equals(fluid)) {
                                space += Math.max(0L, (long) store.perTankCapacity() - entry.amount());
                            }
                        }
                        long freeTanks = Math.max(0, store.tanks() - usedBefore);
                        long newSpace = freeTanks * (long) store.perTankCapacity();
                        space = space > Long.MAX_VALUE - newSpace ? Long.MAX_VALUE : space + newSpace;
                    }
                    expected = Math.min(amount, space);
                } else {
                    expected = Math.min(amount, before);
                }
                assertEquals(expected, actual, "step " + step + " run " + run);
                if (!simulate) {
                    if (fill) {
                        Long old = model.get(fluid);
                        model.put(fluid, Long.valueOf((old == null ? 0L : old.longValue()) + actual));
                        modelTotal += actual;
                    } else {
                        Long held = model.get(fluid);
                        long left = (held == null ? 0L : held.longValue()) - actual;
                        if (left <= 0L) {
                            model.remove(fluid);
                        } else {
                            model.put(fluid, Long.valueOf(left));
                        }
                        modelTotal -= actual;
                    }
                }
                assertEquals(modelTotal, store.totalAmount(), "total step " + step);
                for (FluidKey key : keys) {
                    Long held = model.get(key);
                    assertEquals(held == null ? 0L : held.longValue(), store.amountOf(key), "key step " + step);
                }
                assertTrue(store.totalAmount() <= Long.MAX_VALUE);
                if (step % 250 == 0 && step > 0) {
                    NBTTagCompound saved = new NBTTagCompound();
                    store.save(saved);
                    VaultFluidStore loaded = store(store.tanks(), store.perTank(), null);
                    loaded.load(saved);
                    store = loaded;
                    assertEquals(modelTotal, store.totalAmount(), "reload step " + step);
                }
            }
        }
    }

    @Test
    void fluidTileIsIFluidHandlerSavesStoreAndOmitsItFromClientPacket() {
        VaultTestSupport.ensureTileMappings();
        TileEntityFluidVault tile = new TileEntityFluidVault(StorageTier.BASIC, VaultTestFluids.FACTORY);
        tile.xCoord = 1;
        tile.yCoord = 2;
        tile.zCoord = 3;
        FluidStack water = VaultTestFluids.stack(key(WATER, -1), 1500);
        assertEquals(1500, tile.fill(ForgeDirection.UP, water, false));
        assertEquals(1500, tile.fill(ForgeDirection.DOWN, water, true));
        FluidTankInfo[] info = tile.getTankInfo(ForgeDirection.UP);
        assertEquals(2, info.length, "one occupied tank plus one reported empty tank");
        assertEquals(1500L, tile.totalAmount());
        assertEquals(1, tile.usedTanks());
        assertEquals(16000L, tile.fillTotal());
        assertEquals(1500L, tile.fillUsed());

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        assertTrue(tag.hasKey("store"));
        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) tile.getDescriptionPacket();
        assertFalse(
            packet.func_148857_g()
                .hasKey("store"));
        assertEquals(
            1500L,
            packet.func_148857_g()
                .getLong("fillUsed"));

        TileEntityFluidVault loaded = new TileEntityFluidVault(StorageTier.RED_DWARF, VaultTestFluids.FACTORY);
        loaded.readFromNBT(tag);
        assertEquals(1500L, loaded.totalAmount());
        assertEquals(8000L, loaded.getTankInfo(ForgeDirection.UP)[0].capacity);

        List<ItemStack> drops = VaultStorage
            .dropStacks(VaultStorage.block(VaultKind.FLUID, StorageTier.RED_DWARF), loaded);
        assertEquals(1, drops.size());
        TileEntityFluidVault placed = new TileEntityFluidVault(StorageTier.RED_DWARF, VaultTestFluids.FACTORY);
        assertTrue(VaultStorage.applyItemStore(drops.get(0), placed));
        assertEquals(1500L, placed.totalAmount());
        FluidStack drained = placed.drain(ForgeDirection.UNKNOWN, 600, true);
        assertNotNull(drained);
        assertEquals(600, drained.amount);
        assertEquals(900L, placed.totalAmount());
    }

    @Test
    void networkFluidsSeesOwnFluidVaultBlocksAndMovesFluidBetweenThem() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        world.putBlock(
            0,
            0,
            0,
            VaultStorage.block(VaultKind.FLUID, StorageTier.BASIC),
            new TileEntityFluidVault(StorageTier.BASIC, VaultTestFluids.FACTORY));
        world.putBlock(
            1,
            0,
            0,
            VaultStorage.block(VaultKind.FLUID, StorageTier.RED_DWARF),
            new TileEntityFluidVault(StorageTier.RED_DWARF, VaultTestFluids.FACTORY));
        TileEntityFluidVault first = (TileEntityFluidVault) world.getTileEntity(0, 0, 0);
        TileEntityFluidVault second = (TileEntityFluidVault) world.getTileEntity(1, 0, 0);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(2, view.nodeCount());
        assertEquals(
            2,
            view.storages()
                .size());
        NetworkFluids fluids = new NetworkFluids(view, VaultTestFluids.FACTORY);
        assertTrue(
            fluids.list()
                .isEmpty());

        TerminalFluidKey water = TerminalFluidKey.of(WATER);
        // Basic holds 16,000 mB (4 x 4,000); the rest goes into the Red Dwarf block (6 x 8,000).
        // FluidNode simulates from the reported tanks, so a huge fill may take several calls.
        long moved = 0L;
        for (int call = 0; call < 20 && moved < 20000L; call++) {
            long accepted = fluids.fill(water, 20000L - moved, false);
            if (accepted <= 0L) {
                break;
            }
            moved += accepted;
        }
        assertEquals(20000L, moved);
        assertEquals(moved, first.totalAmount() + second.totalAmount());
        assertTrue(first.totalAmount() <= 16000L);
        assertTrue(second.totalAmount() <= 48000L);
        assertTrue(second.totalAmount() > 0L, "the second block takes what the first cannot");
        assertEquals(
            Long.valueOf(20000L),
            fluids.list()
                .get(water));

        assertEquals(5000L, fluids.drain(water, 5000L, true));
        assertEquals(20000L, first.totalAmount() + second.totalAmount());
        assertEquals(5000L, fluids.drain(water, 5000L, false));
        assertEquals(15000L, first.totalAmount() + second.totalAmount());
        assertEquals(
            Long.valueOf(15000L),
            new NetworkFluids(NetworkScanner.scan(world, 1, 0, 0), VaultTestFluids.FACTORY).list()
                .get(water));
    }
}
