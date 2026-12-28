package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;

import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridLogic;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.github.miguelsilvaporto.sccport.terminal.ShiftCraftSession;

/**
 * In-memory network of ordinary chests, one standalone Storage Connector each, wired like the
 * storage spine used when measuring spread chests: a cable spine with branches of 32 cables and
 * two connectors and chests behind every even cable.
 */
final class SpreadChestFixture {

    static final int SLOT_COUNT = 27;
    static final int KINDS_PER_CHEST = 20;

    /** An ordinary 27-slot chest that counts every slot read and write made by the mod. */
    static final class CountingChest extends TileEntityChest {

        static long reads;
        static long writes;
        long ownReads;

        static void resetCounters() {
            reads = 0L;
            writes = 0L;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            reads++;
            ownReads++;
            return super.getStackInSlot(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            writes++;
            super.setInventorySlotContents(slot, stack);
        }
    }

    final FakeStorageWorld world = new FakeStorageWorld();
    final List<CountingChest> chests = new ArrayList<CountingChest>();
    final List<Item> kinds = new ArrayList<Item>();
    final List<ExternalChest> spots = new ArrayList<ExternalChest>();
    final Item log;
    final Item planks;
    final Item resultChest;
    final NetworkView view;
    final FakeInventory player;
    final CraftingGridState grid = new CraftingGridState();
    final List<ItemStack> homeless = new ArrayList<ItemStack>();
    final CraftingGridLogic.RecipeFinder finder;
    final ShiftCraftSession session;
    final int extraCount;
    final boolean slow;

    /**
     * @param planksMode false: slot 20 holds logs and one log crafts 4 planks;
     *                   true: slot 20 holds planks and 8 planks craft one chest.
     */
    private SpreadChestFixture(int chestCount, int[] kindsPerChest, boolean planksMode, int extraCount, boolean slow) {
        this.extraCount = extraCount;
        this.slow = slow;
        log = new Item().setMaxStackSize(64);
        planks = new Item().setMaxStackSize(64);
        resultChest = new Item().setMaxStackSize(64);
        Item extra = planksMode ? planks : log;
        if (chestCount > 1024) {
            // A straight chain keeps the node count below the scanner limit for thousands of chests.
            for (int i = 0; i < chestCount; i++) {
                world.cable(i, 0, 0);
                world.putConnector(i, 0, 1, 3);
                CountingChest chest = new CountingChest();
                int index = chests.size();
                world.chest(i, 0, 2, index, chest);
                int kindsHere = kindsPerChest[index];
                for (int slot = 0; slot < kindsHere; slot++) {
                    Item item = new Item().setMaxStackSize(64);
                    kinds.add(item);
                    chest.setInventorySlotContents(slot, new ItemStack(item, 5));
                }
                if (extraCount > 0) {
                    chest.setInventorySlotContents(20, new ItemStack(extra, extraCount));
                }
                chests.add(chest);
                spots.add(new ExternalChest(i, 2, chest));
            }
        } else {
            int branches = Math.max(1, (chestCount + 31) / 32);
            int spineTop = 2 + 6 * branches;
            for (int z = 2; z <= spineTop; z++) {
                world.cable(0, 0, z);
            }
            for (int branch = 0; branch < branches; branch++) {
                int cz = 4 + 6 * branch;
                for (int a = 1; a <= 32 && chests.size() < chestCount; a++) {
                    world.cable(a, 0, cz);
                    if ((a & 1) != 0) {
                        continue;
                    }
                    for (int side = -1; side <= 1 && chests.size() < chestCount; side += 2) {
                        int connectorZ = cz + side;
                        int chestZ = cz + 2 * side;
                        world.putConnector(a, 0, connectorZ, side < 0 ? 2 : 3);
                        CountingChest chest = new CountingChest();
                        int index = chests.size();
                        world.chest(a, 0, chestZ, index, chest);
                        int kindsHere = kindsPerChest[index];
                        for (int slot = 0; slot < kindsHere; slot++) {
                            Item item = new Item().setMaxStackSize(64);
                            kinds.add(item);
                            chest.setInventorySlotContents(slot, new ItemStack(item, 5));
                        }
                        if (extraCount > 0) {
                            chest.setInventorySlotContents(20, new ItemStack(extra, extraCount));
                        }
                        chests.add(chest);
                        spots.add(new ExternalChest(a, chestZ, chest));
                    }
                }
            }
        }
        view = NetworkScanner.scan(world, 0, 0, chestCount > 1024 ? 0 : 2);
        if (view.nodeCount() == 0 || view.storages()
            .size() != chestCount) {
            throw new IllegalStateException(
                "fixture network has " + view.nodeCount()
                    + " nodes and "
                    + view.storages()
                        .size()
                    + " connectors");
        }
        player = new FakeInventory(36);
        final Item ingredient = planksMode ? planks : log;
        final int needed = planksMode ? 8 : 1;
        final ItemStack result = new ItemStack(planksMode ? resultChest : planks, planksMode ? 1 : 4);
        finder = new CraftingGridLogic.RecipeFinder() {

            @Override
            public ItemStack result(ItemStack[] gridStacks) {
                return matches(gridStacks) ? result.copy() : null;
            }

            @Override
            public CraftingGridLogic.RecipeMatch match(ItemStack[] gridStacks) {
                if (!matches(gridStacks)) {
                    return null;
                }
                return new CraftingGridLogic.RecipeMatch() {

                    @Override
                    public ItemStack result(ItemStack[] g) {
                        return result.copy();
                    }

                    @Override
                    public boolean repeatable() {
                        return !slow;
                    }
                };
            }

            private boolean matches(ItemStack[] gridStacks) {
                int occupied = 0;
                for (ItemStack stack : gridStacks) {
                    if (stack == null) {
                        continue;
                    }
                    if (stack.getItem() != ingredient) {
                        return false;
                    }
                    occupied++;
                }
                return occupied == needed;
            }
        };
        if (planksMode) {
            for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
                if (slot != 4) {
                    grid.setStackAndPattern(slot, new ItemStack(planks, 1));
                }
            }
        } else {
            grid.setStackAndPattern(4, new ItemStack(log, 1));
        }
        session = CraftingGridLogic.startShiftCraft(grid, finder, player, homeless, null);
    }

    static SpreadChestFixture logsToPlanks(int chestCount) {
        return open(closedLogsToPlanks(chestCount));
    }

    static SpreadChestFixture closedLogsToPlanks(int chestCount) {
        int[] kinds = new int[chestCount];
        for (int i = 0; i < chestCount; i++) {
            kinds[i] = KINDS_PER_CHEST;
        }
        return new SpreadChestFixture(chestCount, kinds, false, 10, false);
    }

    private static SpreadChestFixture open(SpreadChestFixture fixture) {
        fixture.openNetwork();
        return fixture;
    }

    static SpreadChestFixture logsAndKindsToPlanks(int chestCount, int totalKinds) {
        return open(closedLogsAndKindsToPlanks(chestCount, totalKinds));
    }

    static SpreadChestFixture closedLogsAndKindsToPlanks(int chestCount, int totalKinds) {
        int[] kinds = new int[chestCount];
        int each = totalKinds / chestCount;
        int extra = totalKinds % chestCount;
        for (int i = 0; i < chestCount; i++) {
            kinds[i] = each + (i < extra ? 1 : 0);
            if (kinds[i] > 20) {
                throw new IllegalArgumentException("too many kinds for the extra slot");
            }
        }
        return new SpreadChestFixture(chestCount, kinds, false, 10, false);
    }

    static SpreadChestFixture slowLogsToPlanks(int chestCount) {
        int[] kinds = new int[chestCount];
        for (int i = 0; i < chestCount; i++) {
            kinds[i] = KINDS_PER_CHEST;
        }
        SpreadChestFixture fixture = new SpreadChestFixture(chestCount, kinds, false, 10, true);
        fixture.openNetwork();
        return fixture;
    }

    static SpreadChestFixture slowLogsAndKindsToPlanks(int chestCount, int totalKinds) {
        int[] kinds = new int[chestCount];
        int each = totalKinds / chestCount;
        int extra = totalKinds % chestCount;
        for (int i = 0; i < chestCount; i++) {
            kinds[i] = each + (i < extra ? 1 : 0);
            if (kinds[i] > 20) {
                throw new IllegalArgumentException("too many kinds for the extra slot");
            }
        }
        SpreadChestFixture fixture = new SpreadChestFixture(chestCount, kinds, false, 10, true);
        fixture.openNetwork();
        return fixture;
    }

    static SpreadChestFixture planksToChests(int chestCount, int planksPerChest) {
        int[] kinds = new int[chestCount];
        for (int i = 0; i < chestCount; i++) {
            kinds[i] = KINDS_PER_CHEST;
        }
        SpreadChestFixture fixture = new SpreadChestFixture(chestCount, kinds, true, planksPerChest, false);
        fixture.openNetwork();
        return fixture;
    }

    /** Opens the terminal's shared stock once before the click, as the player sees the terminal. */
    private void openNetwork() {
        view.list();
        CountingChest.resetCounters();
    }

    int totalKinds() {
        return kinds.size();
    }

    int totalSlots() {
        return chests.size() * SLOT_COUNT;
    }

    static final class TickResult {

        int ticks;
        long totalNanos;
        long maxTickNanos;
        long stepNanos;
        long listNanos;
        int stepRefreshCalls;
        int stepRefreshPasses;
        int listRefreshCalls;
        int listRefreshPasses;
        int extractCalls;
        final List<Long> inventoryFingerprints = new ArrayList<Long>();
        final List<Long> gridFingerprints = new ArrayList<Long>();
        final List<String> tickDetails = new ArrayList<String>();
        boolean changedEveryTick = true;
        int tickOfLastChange = -1;

        double totalMillis() {
            return totalNanos / 1_000_000.0D;
        }

        double maxTickMillis() {
            return maxTickNanos / 1_000_000.0D;
        }
    }

    TickResult runUntilDone(int limitTicks, boolean heavy, boolean includeTerminalList) {
        if (heavy) {
            for (int i = 0; i < WorkLoad.WINDOW_TICKS; i++) {
                WorkLoad.spent(WorkLoad.Kind.TERMINALS, view, 0, 0, 0, 0, 20_000_000L);
                WorkLoad.tick();
            }
            if (WorkLoad.pause(view, 1L) <= 1L) {
                throw new IllegalStateException("the network was not marked as heavy");
            }
        }
        TickResult result = new TickResult();
        long previousFingerprint = inventoryFingerprint();
        long previousGrid = gridFingerprint();
        result.inventoryFingerprints.add(Long.valueOf(previousFingerprint));
        result.gridFingerprints.add(Long.valueOf(previousGrid));
        while (!session.isDone() && result.ticks < limitTicks) {
            int craftsBefore = session.craftsDone();
            long start = System.nanoTime();
            boolean crafted = session.step(view, start + WorkLoad.slice(WorkLoad.Kind.CRAFTING));
            long stepEnd = System.nanoTime();
            int refreshCallsBefore = view.refreshCalls();
            int refreshPassesBefore = view.refreshPasses();
            long listEnd = stepEnd;
            if (includeTerminalList) {
                view.list();
                listEnd = System.nanoTime();
            }
            long elapsed = listEnd - start;
            result.ticks++;
            result.totalNanos += elapsed;
            if (elapsed > result.maxTickNanos) {
                result.maxTickNanos = elapsed;
            }
            result.stepNanos += stepEnd - start;
            result.listNanos += listEnd - stepEnd;
            result.listRefreshCalls += view.refreshCalls() - refreshCallsBefore;
            result.listRefreshPasses += view.refreshPasses() - refreshPassesBefore;
            long nowFingerprint = inventoryFingerprint();
            long nowGrid = gridFingerprint();
            boolean changed = nowFingerprint != previousFingerprint || nowGrid != previousGrid || crafted;
            if (!changed) {
                result.changedEveryTick = false;
            } else {
                result.tickOfLastChange = result.ticks - 1;
            }
            result.tickDetails.add(
                "#" + result.ticks
                    + " crafts+"
                    + (session.craftsDone() - craftsBefore)
                    + " stepMs="
                    + String.format(java.util.Locale.ROOT, "%.3f", Double.valueOf((stepEnd - start) / 1_000_000.0D))
                    + " listMs="
                    + String.format(java.util.Locale.ROOT, "%.3f", Double.valueOf((listEnd - stepEnd) / 1_000_000.0D))
                    + " changed="
                    + changed
                    + " done="
                    + session.isDone());
            result.inventoryFingerprints.add(Long.valueOf(nowFingerprint));
            result.gridFingerprints.add(Long.valueOf(nowGrid));
            previousFingerprint = nowFingerprint;
            previousGrid = nowGrid;
            if (heavy) {
                WorkLoad.spent(WorkLoad.Kind.TERMINALS, view, 0, 0, 0, 0, 20_000_000L);
            }
            WorkLoad.tick();
        }
        result.stepRefreshCalls = view.refreshCalls() - result.listRefreshCalls;
        result.stepRefreshPasses = view.refreshPasses() - result.listRefreshPasses;
        result.extractCalls = view.extractCalls();
        return result;
    }

    long inventoryFingerprint() {
        long hash = 1469598103934665603L;
        for (int slot = 0; slot < player.getSizeInventory(); slot++) {
            ItemStack stack = player.getStackInSlot(slot);
            if (stack == null) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            hash ^= key == null ? 0L : key.hashCode();
            hash *= 1099511628211L;
            hash ^= stack.stackSize;
            hash *= 1099511628211L;
        }
        return hash;
    }

    long gridFingerprint() {
        long hash = 1469598103934665603L;
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack stack = grid.stack(slot);
            if (stack == null) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            hash ^= key == null ? 0L : key.hashCode();
            hash *= 1099511628211L;
            hash ^= stack.stackSize;
            hash *= 1099511628211L;
        }
        return hash;
    }

    int countInPlayer(Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getSizeInventory(); slot++) {
            ItemStack stack = player.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    static final class ExternalChest {

        final int x;
        final int z;
        final CountingChest chest;

        ExternalChest(int x, int z, CountingChest chest) {
            this.x = x;
            this.z = z;
            this.chest = chest;
        }
    }
}
