package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.cradle.CradleBalance;
import io.github.miguelsilvaporto.sccport.cradle.CradleConfig;
import io.github.miguelsilvaporto.sccport.cradle.CradleCore;
import io.github.miguelsilvaporto.sccport.cradle.CradleItems;
import io.github.miguelsilvaporto.sccport.cradle.CradleNetwork;
import io.github.miguelsilvaporto.sccport.cradle.CradleTestItems;
import io.github.miguelsilvaporto.sccport.cradle.CradleWorld;
import io.github.miguelsilvaporto.sccport.cradle.Stage;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;

/**
 * The black hole and the other cradle network users over a real {@link NetworkView}: chests,
 * drawers and vaults, with ground-truth item accounting.
 */
class CradleBlackHoleNetworkTest {

    private static Item registeredFood;
    private ControllerConfig savedConfig;
    private Item food;

    @BeforeAll
    static void registerNetworkItems() {
        registeredFood = CradleTestItems.create("cradle_test:network_food");
        CradleTestItems.register(ForgeMaterials.CHRONON, "cradle_test:chronon");
    }

    @BeforeEach
    void saveConfig() {
        savedConfig = ControllerConfig.get()
            .copy();
        ControllerConfig config = savedConfig.copy();
        config.setPower(false);
        config.setCradleSpeed(100);
        config.setCradleFoodPerChronon(40);
        config.setCradleHoleMerges(1000);
        config.setCradleRange(64);
        ControllerConfig.setGlobal(config);
        food = registeredFood;
    }

    @AfterEach
    void restoreConfig() {
        ControllerConfig.setGlobal(savedConfig);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static void addFood(TileEntityChest chest, Item item, int count) {
        int left = count;
        for (int slot = 0; left > 0; slot++) {
            int n = Math.min(64, left);
            chest.setInventorySlotContents(slot, stack(item, n));
            left -= n;
        }
    }

    private static NetworkCradleWorld oneChest(TileEntityChest chest) {
        FakeStorageWorld storage = new FakeStorageWorld().chest(1, 0, 0, 0, chest)
            .cable(0, 0, 0);
        storage.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        NetworkView view = NetworkScanner.scan(storage, 0, 0, 0);
        assertEquals(
            1,
            view.storages()
                .size());
        return new NetworkCradleWorld(view);
    }

    private static CradleCore blackHole(NetworkCradleWorld world, Item filter) {
        CradleCore core = new CradleCore(3, 0, 64, 0);
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        tag.setString("Stage", Stage.BLACK_HOLE.name());
        tag.setLong("HoleBorn", 0L);
        core.readNBT(tag);
        core.setFilter(0, filter);
        world.cores.add(core);
        return core;
    }

    private static void tick(NetworkCradleWorld world, CradleCore core, int ticks) {
        for (int i = 0; i < ticks; i++) {
            world.gameTime++;
            for (NetworkView view : world.views) {
                view.advanceRefresh(world.gameTime);
            }
            core.tick(world);
        }
    }

    private static int chestItem(TileEntityChest chest, Item item) {
        int total = 0;
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            ItemStack s = chest.getStackInSlot(i);
            if (s != null && s.getItem() == item) {
                total += s.stackSize;
            }
        }
        return total;
    }

    private static int storedItem(FakeBulkStorages.FakeDrawerTile drawer, Item item) {
        int total = 0;
        for (int i = 0; i < drawer.getDrawerCount(); i++) {
            ItemStack prototype = drawer.drawer(i)
                .getStoredItemPrototype();
            if (prototype != null && prototype.getItem() == item) {
                total += drawer.drawer(i)
                    .getStoredItemCount();
            }
        }
        return total;
    }

    private static int coreChronon(CradleCore core) {
        int total = core.chrononReady();
        for (int slot = 0; slot < core.getSizeInventory(); slot++) {
            ItemStack s = core.getStack(slot);
            if (s != null && s.getItem() == ForgeMaterials.CHRONON) {
                total += s.stackSize;
            }
        }
        return total;
    }

    private static int coreItem(CradleCore core, Item item) {
        int total = 0;
        for (int slot = 0; slot < core.getSizeInventory(); slot++) {
            ItemStack s = core.getStack(slot);
            if (s != null && s.getItem() == item) {
                total += s.stackSize;
            }
        }
        return total;
    }

    private static long pool(TileEntityItemVault vault, ItemKey key) {
        return vault.countKey(key);
    }

    private static void assertConserved(NetworkCradleWorld world, CradleCore core, Item item, int initialFood,
        int storageChronon) {
        long extracted = world.extracted(item);
        int foodLeft = 0;
        int chronon = 0;
        for (ItemStack stack : world.drops) {
            if (stack != null && stack.getItem() == item) {
                foodLeft += stack.stackSize;
            }
        }
        foodLeft += coreItem(core, item);
        chronon += coreChronon(core) + storageChronon;
        for (ItemStack stack : world.drops) {
            if (stack != null && stack.getItem() == ForgeMaterials.CHRONON) {
                chronon += stack.stackSize;
            }
        }
        assertEquals(initialFood, extracted + foodLeft, "every item extracted or still held");
        assertEquals(extracted / 40, chronon, "one Chronon per forty eaten items");
        assertEquals((extracted % 40) * 1000L, core.chrononFood(), "food units left over in the core");
    }

    @Test
    void robotChestOfThreeHundredTwentyHasOnlyTheEightChrononsLeft() {
        TileEntityChest chest = new TileEntityChest();
        addFood(chest, food, 320);
        NetworkCradleWorld world = oneChest(chest);
        CradleCore core = blackHole(world, food);
        tick(world, core, 400);

        assertEquals(0, chestItem(chest, food), "cobblestone left in the chest");
        assertEquals(8, chestItem(chest, ForgeMaterials.CHRONON), "Chronon returned to the chest");
        assertEquals(320L, world.extracted(food));
        assertConserved(world, core, food, 320, 8);
        assertEquals(Stage.BLACK_HOLE, core.stage());
        assertEquals("hungry", core.status());
        assertEquals(0, core.feedRate());
        NBTTagCompound state = new NBTTagCompound();
        core.writeNBT(state);
        assertEquals(0L, state.getLong("Pool"));
        assertEquals(0, world.drops.size());
    }

    @Test
    void smallChestCountsFromOneToSixtyFiveAreEatenExactly() {
        for (int count : new int[] { 1, 7, 63, 65 }) {
            TileEntityChest chest = new TileEntityChest();
            addFood(chest, food, count);
            NetworkCradleWorld world = oneChest(chest);
            CradleCore core = blackHole(world, food);
            tick(world, core, 400);

            assertEquals(0, chestItem(chest, food), "food left for " + count);
            assertEquals(count / 40, chestItem(chest, ForgeMaterials.CHRONON), "Chronon for " + count);
            assertEquals((long) count, world.extracted(food), "extracted for " + count);
            assertConserved(world, core, food, count, count / 40);
        }
    }

    @Test
    void twoChestsDrawerAndVaultAreAllEatenAndCounted() {
        TileEntityChest leftChest = new TileEntityChest();
        TileEntityChest rightChest = new TileEntityChest();
        addFood(leftChest, food, 100);
        addFood(rightChest, food, 220);
        FakeStorageWorld two = new FakeStorageWorld().chest(1, 0, 0, 0, leftChest)
            .chest(-1, 0, 0, 0, rightChest)
            .cable(0, 0, 0);
        two.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        two.getCable(0, 0, 0)
            .addPart(ForgeDirection.WEST.ordinal(), new ConnectorState());
        NetworkView twoView = NetworkScanner.scan(two, 0, 0, 0);
        assertEquals(
            2,
            twoView.storages()
                .size());
        NetworkCradleWorld twoWorld = new NetworkCradleWorld(twoView);
        CradleCore twoCore = blackHole(twoWorld, food);
        tick(twoWorld, twoCore, 400);
        assertEquals(0, chestItem(leftChest, food) + chestItem(rightChest, food));
        assertEquals(8, chestItem(leftChest, ForgeMaterials.CHRONON) + chestItem(rightChest, ForgeMaterials.CHRONON));
        assertEquals(320L, twoWorld.extracted(food));
        assertConserved(twoWorld, twoCore, food, 320, 8);

        FakeBulkStorages.FakeDrawerTile drawer = new FakeBulkStorages.FakeDrawerTile(1, 1000);
        drawer.drawer(0)
            .put(stack(food, 1), 320);
        FakeStorageWorld drawerStorage = new FakeStorageWorld().tile(1, 0, 0, drawer)
            .cable(0, 0, 0);
        drawerStorage.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        NetworkCradleWorld drawerWorld = new NetworkCradleWorld(NetworkScanner.scan(drawerStorage, 0, 0, 0));
        CradleCore drawerCore = blackHole(drawerWorld, food);
        tick(drawerWorld, drawerCore, 400);
        assertEquals(0, storedItem(drawer, food));
        assertEquals(320L, drawerWorld.extracted(food));
        int drawerStoredChronon = storedItem(drawer, ForgeMaterials.CHRONON);
        assertEquals(8, drawerStoredChronon + coreChronon(drawerCore));
        assertConserved(drawerWorld, drawerCore, food, 320, drawerStoredChronon);

        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY);
        ItemKey foodKey = ItemKey.of(stack(food, 1));
        ItemKey chrononKey = ItemKey.of(stack(ForgeMaterials.CHRONON, 1));
        assertTrue(vault.insertKey(foodKey, 320L, false) > 0L);
        FakeStorageWorld vaultStorage = new FakeStorageWorld().tile(1, 0, 0, vault)
            .cable(0, 0, 0);
        vaultStorage.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        NetworkCradleWorld vaultWorld = new NetworkCradleWorld(NetworkScanner.scan(vaultStorage, 0, 0, 0));
        CradleCore vaultCore = blackHole(vaultWorld, food);
        tick(vaultWorld, vaultCore, 400);
        assertEquals(0L, pool(vault, foodKey));
        assertEquals(8L, pool(vault, chrononKey));
        assertEquals(320L, vaultWorld.extracted(food));
        assertConserved(vaultWorld, vaultCore, food, 320, 8);
    }

    @Test
    void seedsAndFuelArePulledThroughTheRealViewOnceAndKept() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, stack(ForgeMaterials.RED_DWARF_SEED, 3));
        NetworkCradleWorld world = oneChest(chest);
        CradleCore seedCore = new CradleCore(3, 0, 64, 0);
        seedCore.cycleKeep();
        world.cores.add(seedCore);
        tick(world, seedCore, 20);
        assertEquals(1, seedCore.getStack(CradleCore.SLOT_SEED).stackSize);
        assertEquals(2, chestItem(chest, ForgeMaterials.RED_DWARF_SEED));
        assertEquals("pulled|" + CradleItems.id(ForgeMaterials.RED_DWARF_SEED), seedCore.keepNote());

        chest.setInventorySlotContents(0, stack(ForgeMaterials.SUN_CORE, 4));
        NetworkCradleWorld fuelWorld = oneChest(chest);
        CradleCore fuelCore = new CradleCore(3, 0, 64, 0);
        NBTTagCompound tag = new NBTTagCompound();
        fuelCore.writeNBT(tag);
        tag.setString("Stage", Stage.YELLOW_STAR.name());
        tag.setLong("Life", (long) CradleBalance.lifetimeMinutes(Stage.YELLOW_STAR) * 1200L);
        tag.setLong("Age", (long) CradleBalance.YELLOW_FUEL_MINUTES * 1200L);
        fuelCore.readNBT(tag);
        fuelCore.cycleKeep();
        fuelWorld.cores.add(fuelCore);
        tick(fuelWorld, fuelCore, 20);
        assertEquals(1, fuelCore.getStack(CradleCore.SLOT_MATTER).stackSize);
        assertEquals(3, chestItem(chest, ForgeMaterials.SUN_CORE));
        assertEquals("pulled|" + CradleItems.id(ForgeMaterials.SUN_CORE), fuelCore.keepNote());
    }

    @Test
    void orderFoodSeesStockAndChrononWaitsInTheCoreWhenNetworkRefusesWrites() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, stack(food, 40));
        FakeStorageWorld storage = new FakeStorageWorld().chest(1, 0, 0, 0, chest)
            .cable(0, 0, 0);
        ConnectorState state = new ConnectorState();
        storage.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), state);
        NetworkView view = NetworkScanner.scan(storage, 0, 0, 0);
        NetworkCradleWorld world = new NetworkCradleWorld(view);
        CradleCore core = blackHole(world, food);
        core.toggleOrderFood();
        // Twenty ticks without landing on a multiple of ten: the second check runs without
        // feeding first, so the stock is still in the chest when orderFood looks at it.
        for (int i = 0; i < 20; i++) {
            world.gameTime = i < 9 ? i + 1 : i < 18 ? i + 2 : i + 3;
            view.advanceRefresh(world.gameTime);
            core.tick(world);
        }
        assertEquals("stocked", core.foodNote());
        assertEquals(0, world.orderCalls);

        world.orderResult = true;
        chest.setInventorySlotContents(0, null);
        view.noticeAt(1, 0, 0);
        tick(world, core, 20);
        assertEquals("ordered|" + CradleItems.id(food), core.foodNote());
        assertEquals(1, world.orderCalls);

        // A read-only network returns food but refuses the Chronon insert.
        chest.setInventorySlotContents(1, stack(food, 40));
        core.setStack(CradleCore.SLOT_OUTPUT, stack(ForgeMaterials.SUN_CORE, 1));
        state.setFlow(ConnectorState.Flow.IMPORT);
        view.noticeAt(1, 0, 0);
        tick(world, core, 20);
        assertEquals(1, core.chrononReady(), "the Chronon is held in memory while it cannot enter the network");
        assertEquals(0, chestItem(chest, ForgeMaterials.CHRONON));
        assertEquals(1, core.getStack(CradleCore.SLOT_OUTPUT).stackSize);

        // With room in the network again, the held Chronon is delivered on the next second.
        state.setFlow(ConnectorState.Flow.BOTH);
        view.noticeAt(1, 0, 0);
        tick(world, core, 20);
        assertEquals(1, chestItem(chest, ForgeMaterials.CHRONON));
        assertEquals(1, chestItem(chest, ForgeMaterials.SUN_CORE), "what had to stay in the output slot goes too");
        org.junit.jupiter.api.Assertions.assertNull(core.getStack(CradleCore.SLOT_OUTPUT));
        assertEquals(0, core.chrononReady());
    }

    @Test
    void powerOnWithTooLittleControllerEnergyStopsAllNetworkUseUntilOnline() {
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(true);
        ControllerConfig.setGlobal(config);
        assertTrue(CradleConfig.power());

        TileEntityChest chest = new TileEntityChest();
        addFood(chest, food, 40);
        FakeStorageWorld storage = new FakeStorageWorld().chest(0, 1, 0, 0, chest)
            .cable(0, 0, 0);
        storage.getCable(0, 0, 0)
            .addPart(ForgeDirection.UP.ordinal(), new ConnectorState());
        io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController controller = new io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController();
        storage.putNode(1, 0, 0, controller);
        NetworkView view = NetworkScanner.scan(storage, 0, 0, 0);
        io.github.miguelsilvaporto.sccport.distributor.DistributorTestWorld realWorld = io.github.miguelsilvaporto.sccport.distributor.DistributorTestWorld
            .create();
        realWorld.putTile(1, 0, 0, Blocks.stone, 0, controller);
        controller.energy()
            .setPowerEnabled(true);
        for (int i = 0; i < 3; i++) {
            controller.energy()
                .bill(1000L, null, null);
        }
        assertFalse(
            controller.energy()
                .isOnline(),
            "three missed bills take the controller offline");
        assertFalse(CradleNetwork.online(realWorld, java.util.Collections.singletonList(view)));
        FakeStorageWorld bareStorage = new FakeStorageWorld().cable(0, 0, 0);
        NetworkView bareView = NetworkScanner.scan(bareStorage, 0, 0, 0);
        assertFalse(
            CradleNetwork.online(realWorld, java.util.Collections.singletonList(bareView)),
            "power on without a controller leaves the network offline");

        NetworkCradleWorld world = new NetworkCradleWorld(view);
        world.realWorld = realWorld;
        CradleCore core = blackHole(world, food);
        tick(world, core, 100);
        assertEquals(0L, world.extracted(food), "an offline network feeds nothing");
        assertEquals(40, chestItem(chest, food));

        controller.energy()
            .setStored(1_000_000L);
        controller.energy()
            .bill(1000L, null, null);
        assertTrue(
            controller.energy()
                .isOnline(),
            "paying the bill brings the controller back");
        tick(world, core, 200);
        assertEquals(40L, world.extracted(food));
        assertEquals(1, chestItem(chest, ForgeMaterials.CHRONON));
        assertConserved(world, core, food, 40, 1);

        // Power off makes the same controller online even before its own bill changes.
        ControllerConfig off = ControllerConfig.get()
            .copy();
        off.setPower(false);
        ControllerConfig.setGlobal(off);
        controller.energy()
            .setStored(0L);
        controller.energy()
            .setPowerEnabled(true);
        for (int i = 0; i < 3; i++) {
            controller.energy()
                .bill(1000L, null, null);
        }
        assertFalse(
            controller.energy()
                .isOnline());
        assertTrue(CradleNetwork.online(realWorld, java.util.Collections.singletonList(view)));
    }

    @Test
    void thousandsOfRandomFillEmptyMergeBreakSaveLoadStepsNeverLoseOrDouble() {
        Item other = TestItems.item(64);
        ItemKey foodKey = ItemKey.of(stack(food, 1));
        ItemKey otherKey = ItemKey.of(stack(other, 1));
        ItemKey chrononKey = ItemKey.of(stack(ForgeMaterials.CHRONON, 1));
        int[] seeds = { 0x51A7, 0x2C0D, 0x7E47 };
        int stepsPerSeed = 1000;
        for (int seedIndex = 0; seedIndex < seeds.length; seedIndex++) {
            Random random = new Random(seeds[seedIndex]);
            TileEntityChest[] chests = new TileEntityChest[] { new TileEntityChest(), new TileEntityChest() };
            int[] chestX = { 1, -1 };
            boolean[] present = { true, true };
            FakeStorageWorld storage = new FakeStorageWorld().chest(1, 0, 0, 0, chests[0])
                .chest(-1, 0, 0, 0, chests[1])
                .cable(0, 0, 0);
            storage.getCable(0, 0, 0)
                .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
            storage.getCable(0, 0, 0)
                .addPart(ForgeDirection.WEST.ordinal(), new ConnectorState());
            NetworkView view = NetworkScanner.scan(storage, 0, 0, 0);
            NetworkCradleWorld world = new NetworkCradleWorld(view);
            Map<ItemKey, Long> held = new LinkedHashMap<ItemKey, Long>();
            held.put(foodKey, Long.valueOf(3000L));
            held.put(otherKey, Long.valueOf(240L));
            CradleCore coreA = blackHole(world, food);
            coreA.setPosition(0, 64, 0);
            setStage(coreA, Stage.BLACK_HOLE, 100L);
            CradleCore coreB = blackHole(world, food);
            coreB.setPosition(2, 64, 0);
            setStage(coreB, Stage.BLACK_HOLE, 200L);

            boolean sawMerge = false;
            int fills = 0;
            int empties = 0;
            int chestBreaks = 0;
            int coreBreaks = 0;
            int savesAndLoads = 0;
            for (int step = 0; step < stepsPerSeed; step++) {
                world.gameTime++;
                view.advanceRefresh(world.gameTime);
                for (int i = 0; i < world.cores.size(); i++) {
                    world.cores.get(i)
                        .tick(world);
                }
                for (CradleCore core : world.cores) {
                    if (core.merges() > 0) {
                        sawMerge = true;
                    }
                }
                if (step % 50 == 45) {
                    for (int i = 0; i < world.cores.size(); i++) {
                        CradleCore core = world.cores.get(i);
                        if (core.stage() != Stage.BLACK_HOLE) {
                            setStage(core, Stage.BLACK_HOLE, world.gameTime + 1000L + i);
                        }
                    }
                }

                int choice = random.nextInt(100);
                if (choice < 28) {
                    if (fillRandomChest(chests, present, held, random, view, chestX)) {
                        fills++;
                    }
                } else if (choice < 40) {
                    if (emptyRandomChest(chests, present, held, random, view, chestX)) {
                        empties++;
                    }
                } else if (choice < 47) {
                    if (breakRandomChest(storage, chests, present, held, random, view, chestX)) {
                        chestBreaks++;
                    }
                } else if (choice < 54) {
                    if (placeChest(storage, chests, present, random, view, chestX)) {
                        fills++;
                    }
                } else if (choice < 64) {
                    saveLoadCore(world, random);
                    savesAndLoads++;
                } else if (choice < 69) {
                    if (breakRandomCore(world, random, food)) {
                        coreBreaks++;
                    }
                }

                assertRandomConserved(world, held, chests, present, foodKey, otherKey, chrononKey, 3000L, 240L);
            }
            assertTrue(sawMerge, "seed " + seedIndex + " merged black holes");
            assertTrue(world.extracted(food) >= 40L, "seed " + seedIndex + " fed a black hole and made Chronon");
            assertTrue(fills > 0, "seed " + seedIndex + " filled a chest");
            assertTrue(empties > 0, "seed " + seedIndex + " emptied a chest");
            assertTrue(chestBreaks > 0, "seed " + seedIndex + " broke a chest");
            assertTrue(coreBreaks > 0, "seed " + seedIndex + " broke a cradle");
            assertTrue(savesAndLoads > 0, "seed " + seedIndex + " saved and loaded a cradle");
        }
    }

    private static void setStage(CradleCore core, Stage stage, long holeBorn) {
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        tag.setString("Stage", stage.name());
        tag.setLong("HoleBorn", holeBorn);
        core.readNBT(tag);
    }

    private static boolean fillRandomChest(TileEntityChest[] chests, boolean[] present, Map<ItemKey, Long> held,
        Random random, NetworkView view, int[] chestX) {
        List<Integer> open = new ArrayList<Integer>();
        List<ItemKey> stock = new ArrayList<ItemKey>();
        for (int i = 0; i < chests.length; i++) {
            if (present[i]) {
                open.add(Integer.valueOf(i));
            }
        }
        for (Map.Entry<ItemKey, Long> entry : held.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                stock.add(entry.getKey());
            }
        }
        if (open.isEmpty() || stock.isEmpty()) {
            return false;
        }
        int which = open.get(random.nextInt(open.size()))
            .intValue();
        TileEntityChest chest = chests[which];
        int slot = random.nextInt(chest.getSizeInventory());
        ItemStack existing = chest.getStackInSlot(slot);
        ItemKey key;
        int room;
        if (existing != null) {
            key = ItemKey.of(existing);
            room = Math.min(64, existing.getMaxStackSize()) - existing.stackSize;
        } else {
            key = stock.get(random.nextInt(stock.size()));
            room = 64;
        }
        Long have = held.get(key);
        if (have == null || have.longValue() <= 0L || room <= 0) {
            return false;
        }
        int limit = (int) Math.min((long) room, have.longValue());
        if (limit <= 0) {
            return false;
        }
        int amount = 1 + random.nextInt(limit);
        if (existing != null) {
            existing.stackSize += amount;
        } else {
            chest.setInventorySlotContents(slot, key.toStack(amount));
        }
        held.put(key, Long.valueOf(have.longValue() - amount));
        if (random.nextBoolean()) {
            view.noticeAt(chestX[which], 0, 0);
        }
        return true;
    }

    private static boolean emptyRandomChest(TileEntityChest[] chests, boolean[] present, Map<ItemKey, Long> held,
        Random random, NetworkView view, int[] chestX) {
        List<Integer> open = new ArrayList<Integer>();
        for (int i = 0; i < chests.length; i++) {
            if (present[i]) {
                open.add(Integer.valueOf(i));
            }
        }
        if (open.isEmpty()) {
            return false;
        }
        int which = open.get(random.nextInt(open.size()))
            .intValue();
        return emptyChest(chests[which], held, view, chestX[which], random);
    }

    private static boolean emptyChest(TileEntityChest chest, Map<ItemKey, Long> held, NetworkView view, int x,
        Random random) {
        boolean moved = false;
        for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
            ItemStack stack = chest.getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            addHeld(held, ItemKey.of(stack), stack.stackSize);
            chest.setInventorySlotContents(slot, null);
            moved = true;
        }
        if (moved && random.nextBoolean()) {
            view.noticeAt(x, 0, 0);
        }
        return moved;
    }

    private static boolean breakRandomChest(FakeStorageWorld storage, TileEntityChest[] chests, boolean[] present,
        Map<ItemKey, Long> held, Random random, NetworkView view, int[] chestX) {
        List<Integer> open = new ArrayList<Integer>();
        for (int i = 0; i < chests.length; i++) {
            if (present[i]) {
                open.add(Integer.valueOf(i));
            }
        }
        if (open.isEmpty()) {
            return false;
        }
        int which = open.get(random.nextInt(open.size()))
            .intValue();
        emptyChest(chests[which], held, view, chestX[which], random);
        storage.remove(chestX[which], 0, 0);
        storage.unload(chestX[which], 0, 0);
        chests[which] = null;
        present[which] = false;
        view.noticeAt(chestX[which], 0, 0);
        return true;
    }

    private static boolean placeChest(FakeStorageWorld storage, TileEntityChest[] chests, boolean[] present,
        Random random, NetworkView view, int[] chestX) {
        List<Integer> closed = new ArrayList<Integer>();
        for (int i = 0; i < chests.length; i++) {
            if (!present[i]) {
                closed.add(Integer.valueOf(i));
            }
        }
        if (closed.isEmpty()) {
            return false;
        }
        int which = closed.get(random.nextInt(closed.size()))
            .intValue();
        TileEntityChest fresh = new TileEntityChest();
        storage.chest(chestX[which], 0, 0, 0, fresh);
        chests[which] = fresh;
        present[which] = true;
        view.noticeAt(chestX[which], 0, 0);
        return true;
    }

    private static void saveLoadCore(NetworkCradleWorld world, Random random) {
        int which = random.nextInt(world.cores.size());
        CradleCore old = world.cores.get(which);
        NBTTagCompound tag = new NBTTagCompound();
        old.writeNBT(tag);
        CradleCore copy = new CradleCore(old.buildSize(), old.x(), old.y(), old.z());
        copy.readNBT(tag);
        world.cores.set(which, copy);
    }

    private static boolean breakRandomCore(NetworkCradleWorld world, Random random, Item food) {
        List<Integer> clean = new ArrayList<Integer>();
        for (int i = 0; i < world.cores.size(); i++) {
            if (world.cores.get(i)
                .chrononFood() == 0L) {
                clean.add(Integer.valueOf(i));
            }
        }
        if (clean.isEmpty()) {
            return false;
        }
        int which = clean.get(random.nextInt(clean.size()))
            .intValue();
        CradleCore old = world.cores.get(which);
        for (ItemStack drop : old.drainAll()) {
            if (drop != null && drop.stackSize > 0) {
                world.drops.add(drop.copy());
            }
        }
        CradleCore fresh = new CradleCore(old.buildSize(), old.x(), old.y(), old.z());
        fresh.setFilter(0, food);
        world.cores.set(which, fresh);
        return true;
    }

    private static void addHeld(Map<ItemKey, Long> held, ItemKey key, long amount) {
        Long old = held.get(key);
        long next = (old == null ? 0L : old.longValue()) + amount;
        if (next <= 0L) {
            held.remove(key);
        } else {
            held.put(key, Long.valueOf(next));
        }
    }

    private static void assertRandomConserved(NetworkCradleWorld world, Map<ItemKey, Long> held,
        TileEntityChest[] chests, boolean[] present, ItemKey foodKey, ItemKey otherKey, ItemKey chrononKey,
        long initialFood, long initialOther) {
        long food = 0L;
        long other = 0L;
        long chronon = 0L;
        long units = 0L;
        for (Map.Entry<ItemKey, Long> entry : held.entrySet()) {
            long count = entry.getValue()
                .longValue();
            if (entry.getKey()
                .equals(foodKey)) {
                food += count;
            } else if (entry.getKey()
                .equals(otherKey)) {
                    other += count;
                } else if (entry.getKey()
                    .equals(chrononKey)) {
                        chronon += count;
                    }
        }
        for (int i = 0; i < chests.length; i++) {
            if (!present[i] || chests[i] == null) {
                continue;
            }
            for (int slot = 0; slot < chests[i].getSizeInventory(); slot++) {
                ItemStack stack = chests[i].getStackInSlot(slot);
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                if (key.equals(foodKey)) {
                    food += stack.stackSize;
                } else if (key.equals(otherKey)) {
                    other += stack.stackSize;
                } else if (key.equals(chrononKey)) {
                    chronon += stack.stackSize;
                } else {
                    throw new AssertionError("unexpected stack in a chest: " + key);
                }
            }
        }
        for (ItemStack stack : world.drops) {
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            if (key.equals(foodKey)) {
                food += stack.stackSize;
            } else if (key.equals(otherKey)) {
                other += stack.stackSize;
            } else if (key.equals(chrononKey)) {
                chronon += stack.stackSize;
            } else {
                throw new AssertionError("unexpected drop: " + key);
            }
        }
        for (CradleCore core : world.cores) {
            for (int slot = 0; slot < core.getSizeInventory(); slot++) {
                ItemStack stack = core.getStack(slot);
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                if (key.equals(foodKey)) {
                    food += stack.stackSize;
                } else if (key.equals(otherKey)) {
                    other += stack.stackSize;
                } else if (key.equals(chrononKey)) {
                    chronon += stack.stackSize;
                } else {
                    throw new AssertionError("unexpected stack in a cradle: " + key);
                }
            }
            chronon += core.chrononReady();
            units += core.chrononFood();
        }
        long extracted = world.extracted(foodKey.getItem());
        assertEquals(initialFood, food + extracted, "food items lost or doubled");
        assertEquals(initialOther, other, "other items lost or doubled");
        assertEquals(extracted * 1000L, chronon * 40000L + units, "Chronon food units lost or doubled");
    }

    private static final class NetworkCradleWorld implements CradleWorld {

        final List<NetworkView> views;
        final List<CradleCore> cores = new ArrayList<CradleCore>();
        final List<ItemStack> drops = new ArrayList<ItemStack>();
        final Object owner = new Object();
        final Map<Item, Long> extracted = new IdentityHashMap<Item, Long>();
        long gameTime;
        boolean online = true;
        boolean powerEnabled;
        boolean formed = true;
        boolean clear = true;
        boolean orderResult;
        int orderCalls;
        net.minecraft.world.World realWorld;

        NetworkCradleWorld(NetworkView view) {
            this.views = java.util.Collections.singletonList(view);
        }

        long extracted(Item item) {
            Long value = extracted.get(item);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public boolean blockLoaded(int x, int y, int z) {
            return true;
        }

        @Override
        public long gameTime() {
            return gameTime;
        }

        @Override
        public long dayTime() {
            return 6000L;
        }

        @Override
        public int moonPhase() {
            return 0;
        }

        @Override
        public boolean powerEnabled() {
            return powerEnabled;
        }

        @Override
        public Formation survey() {
            return Formation.of(formed, clear, 0, 0, false);
        }

        @Override
        public void applyFormed(boolean value) {}

        @Override
        public void invalidateNetwork() {}

        @Override
        public void sync() {}

        @Override
        public void updateRedstone(boolean dying) {}

        @Override
        public void playSound(String key, double x, double y, double z, float volume, float pitch) {}

        @Override
        public void burstAt(double x, double y, double z, int kind) {}

        @Override
        public void dropItem(double x, double y, double z, ItemStack stack) {
            if (stack != null) {
                drops.add(stack.copy());
            }
        }

        @Override
        public void destroyPart(int dx, int dy, int dz) {}

        @Override
        public void explode() {}

        @Override
        public void log(String area, String message) {}

        @Override
        public boolean hasNetwork() {
            return !views.isEmpty();
        }

        @Override
        public boolean networkOnline() {
            if (realWorld != null) {
                return CradleNetwork.online(realWorld, views);
            }
            return online;
        }

        @Override
        public boolean hasPowerSource() {
            return false;
        }

        @Override
        public long drawPower(long wanted, boolean simulate) {
            return 0L;
        }

        @Override
        public long givePower(long amount) {
            return 0L;
        }

        @Override
        public long pushOut(long amount) {
            return 0L;
        }

        @Override
        public long powerStored() {
            return 0L;
        }

        @Override
        public long networkKey() {
            return 1L;
        }

        @Override
        public List<CradleCore> loadedCradles() {
            return cores;
        }

        @Override
        public boolean isFluidItem(Item item) {
            return false;
        }

        @Override
        public long drainFluid(Item containerItem, long amountMb, boolean simulate) {
            return 0L;
        }

        @Override
        public ItemStack extractNetwork(Item item, int max) {
            ItemStack got = CradleNetwork.extractItems(views, item, max, owner);
            if (got != null && got.stackSize > 0) {
                Long old = extracted.get(item);
                extracted.put(item, Long.valueOf((old == null ? 0L : old.longValue()) + got.stackSize));
            }
            return got;
        }

        @Override
        public long countNetworkItem(Item item) {
            return CradleNetwork.countItems(views, item, owner);
        }

        @Override
        public ItemStack insertNetwork(ItemStack stack) {
            return CradleNetwork.insertItems(views, stack);
        }

        @Override
        public boolean orderBusy(Item item) {
            return false;
        }

        @Override
        public boolean orderItem(Item item, int amount) {
            orderCalls++;
            return orderResult;
        }
    }
}
