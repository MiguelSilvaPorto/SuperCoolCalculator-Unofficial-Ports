/*
 * Tile entity of the Processing Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/ProcessingCalculatorBlockEntity.java and
 * network/CustomProcessingCalculatorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockChest;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.util.ForgeDirection;

import com.mojang.authlib.GameProfile;

import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.distributor.DistributorEndpointFactory;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.order.NetworkBuilder;
import io.github.miguelsilvaporto.sccport.order.OrderReservations;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;

/**
 * One Processing Calculator block. It keeps the six-tier recipe book (all 30 slots persisted so an
 * upgrade reveals hidden recipes again) and every setting, detects the machine in front, and
 * drives the world-free {@link ProcessingEngine} with items from the cable network. Nothing here
 * loads a chunk or runs when the calculator is idle and has no active task.
 */
public class TileEntityProcessingCalculator extends TileEntity implements BlockSettingsHost, FlowHost {

    private static final int[][] HORIZONTAL = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

    private final RecipeBook book = new RecipeBook();
    private final ProcessingSettings settings = ProcessingSettings.ofNewCalculator();
    private final List<CustomPort> ports = new ArrayList<CustomPort>();
    private final NetworkStore networkStore = new NetworkStore();
    private final CauldronWash wash = new CauldronWash();
    private final ProcessingEngine engine = new ProcessingEngine(networkStore);
    private FluidStackFactory fluidStacks = FluidStackFactory.FORGE;

    private SccTier tier = SccTier.BASIC;
    private int syncRevision;
    private int engineCooldown;
    private int fuelCooldown;
    /** Ticks until fuel may be ordered again. */
    private int fuelWaiting;
    private TileEntity supplyTarget;
    private EnergyEndpoint supplyEnergy;
    private final NetworkEnergy networkEnergy = new NetworkEnergy();
    private int idleCooldown;
    private int activeSlot = -1;
    private long lastRunsDone = -1L;
    private ProcessingEngine.Status lastStatus = ProcessingEngine.Status.IDLE;
    private String lastMessage = "";
    private boolean worked;
    private boolean externalActive;
    /** False while the order shown here still waits for a machine. */
    private boolean externalWorking;
    private String externalStatus = "";
    private String externalMessage = "";
    private long externalDelivered;
    private long externalTarget;
    private long externalRunsDone;
    private long externalRunsPlanned;
    private long externalEtaTicks = -1L;
    private int externalStepMachines;
    private String externalMachineLines = "";
    private TaughtRecipe externalRecipe;
    private transient long logicHoldUntil;
    private transient int flowPower;
    private transient long flowPowerUntil;
    /** Machines that already got their extra time in this tick: two calculators do not add up. */
    private static final Map<TileEntity, Long> DILATED = new java.util.WeakHashMap<TileEntity, Long>();
    private int dilation;
    private int chrononCredit;
    private boolean chrononStarved;
    private int chrononRetry;
    private int shownChrononCost;
    private String manualMachine;
    private String manualCategory;
    private TableStation station = new TableStation();
    private transient int stationCooldown;
    private static final GameProfile STATION_PROFILE = new GameProfile(
        UUID.fromString("5c3f7f2a-8b6e-4a0e-9b1a-1c2d3e4f5a6b"),
        "scc_station");

    public TileEntityProcessingCalculator() {
        this(SccTier.BASIC);
    }

    public TileEntityProcessingCalculator(SccTier tier) {
        this.tier = tier == null ? SccTier.BASIC : tier;
        engine.setFluidStore(networkStore);
        engine.setFlowHost(this);
    }

    public int flowPower() {
        return flowPower;
    }

    public boolean manualPick() {
        return manualMachine != null && !manualMachine.isEmpty() || manualCategory != null && !manualCategory.isEmpty();
    }

    public String manualMachine() {
        return manualMachine == null || manualMachine.isEmpty() ? null : manualMachine;
    }

    public String manualCategory() {
        return manualCategory == null || manualCategory.isEmpty() ? null : manualCategory;
    }

    public void setManualPick(String machine, String category) {
        String m = machine == null || machine.trim()
            .isEmpty() ? null : machine.trim();
        String c = category == null || category.trim()
            .isEmpty() ? null : category.trim();
        if (c == null && m != null) {
            c = m;
        }
        manualMachine = m;
        manualCategory = c;
        syncRevision++;
        wake();
        markDirty();
    }

    public TableStation station() {
        return station;
    }

    void setFluidStackFactory(FluidStackFactory factory) {
        fluidStacks = factory == null ? FluidStackFactory.FORGE : factory;
    }

    /** Anvil or enchanting table in front; a machine the player picked by hand always wins over it. */
    public int stationKind() {
        if (worldObj == null || manualPick()) {
            return TableStation.NONE;
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        if (!worldObj.blockExists(tx, ty, tz)) {
            return TableStation.NONE;
        }
        Block block = worldObj.getBlock(tx, ty, tz);
        int kind = TableStation.kindOf(block);
        if (kind == TableStation.NONE && station.anvilLost() && block == Blocks.air) {
            return TableStation.ANVIL;
        }
        return kind;
    }

    public void setStationItem(int field, ItemKey key) {
        station.setItem(field, key);
        stationCooldown = 0;
        syncRevision++;
        wake();
        markDirty();
    }

    public boolean adjustStation(int direction, boolean shift, boolean ctrl) {
        int kind = stationKind();
        if (kind == TableStation.NONE) {
            return false;
        }
        station.adjustKind(kind == TableStation.ANVIL, direction, shift, ctrl);
        stationCooldown = 0;
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public boolean cycleStationSlot() {
        if (stationKind() != TableStation.ENCHANT) {
            return false;
        }
        station.cycleSlot();
        stationCooldown = 0;
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Table stations (enchanting table / anvil)
    // ---------------------------------------------------------------------------------------------

    private enum AnvilMode {
        COMBINE,
        MATERIAL,
        APPLY
    }

    private static final class AnvilProcess {

        final String statusKey;
        final int statusLevel;
        final int statusArg;
        final ItemStack result;
        final ItemStack leftoverLeft;
        final ItemStack leftoverRight;

        AnvilProcess(String statusKey, int statusLevel, int statusArg, ItemStack result, ItemStack leftoverLeft,
            ItemStack leftoverRight) {
            this.statusKey = statusKey;
            this.statusLevel = statusLevel;
            this.statusArg = statusArg;
            this.result = result;
            this.leftoverLeft = leftoverLeft;
            this.leftoverRight = leftoverRight;
        }

        static AnvilProcess fail(String key, int level, int arg) {
            return new AnvilProcess(key, level, arg, null, null, null);
        }

        boolean ok() {
            return result != null;
        }
    }

    private static final class AnvilPreview {

        final ItemStack output;
        final int cost;

        AnvilPreview(ItemStack output, int cost) {
            this.output = output;
            this.cost = cost;
        }
    }

    private void tickStation() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        int kind = stationKind();
        if (kind == TableStation.NONE) {
            return;
        }
        if (stationCooldown > 0) {
            stationCooldown--;
            return;
        }
        stationCooldown = Math.max(10, tier.ticksPerOperation());
        try {
            if (kind == TableStation.ENCHANT) {
                stationEnchant();
            } else {
                stationAnvil();
            }
        } catch (Throwable ignored) {
            sayStation("scc_processing.station.error", 2, 0);
            stationCooldown = 200;
        }
    }

    private void sayStation(String key, int level, int arg) {
        if (station.statusKey()
            .equals(key) && station.statusLevel() == level
            && station.statusArg() == arg) {
            return;
        }
        station.say(key, level, arg);
        syncRevision++;
        markDirty();
    }

    EntityPlayer stationPlayer() {
        if (!(worldObj instanceof WorldServer)) {
            return null;
        }
        return FakePlayerFactory.get((WorldServer) worldObj, STATION_PROFILE);
    }

    private ItemKey firstKey() {
        Map<ItemKey, Long> items = networkStore.list();
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                return entry.getKey();
            }
        }
        return null;
    }

    private Map<ItemKey, Long> stationItems() {
        return networkStore.list();
    }

    private ItemStack extractStation(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return null;
        }
        try {
            ItemStack got = networkStore.extract(key, count, false);
            return got == null || got.stackSize <= 0 ? null : got;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void giveBackStation(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return;
        }
        ItemStack left;
        try {
            left = networkStore.insert(stack, false);
        } catch (Throwable ignored) {
            left = stack;
        }
        if (left != null && left.stackSize > 0 && worldObj != null && !worldObj.isRemote) {
            worldObj.spawnEntityInWorld(new EntityItem(worldObj, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, left));
        }
    }

    private ItemKey lapisKey() {
        try {
            net.minecraft.item.Item dye = Items.dye;
            if (dye == null) {
                Object registered = net.minecraft.item.Item.itemRegistry.getObject("dye");
                if (registered instanceof net.minecraft.item.Item) {
                    dye = (net.minecraft.item.Item) registered;
                }
            }
            if (dye == null) {
                return null;
            }
            return ItemKey.of(new ItemStack(dye, 1, 4));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private List<FluidKey> xpFluidKeys() {
        List<FluidKey> keys = new ArrayList<FluidKey>();
        for (net.minecraftforge.fluids.Fluid fluid : StationXp.experienceFluids()) {
            FluidKey key = FluidKey.of(fluid, null);
            if (key != null) {
                keys.add(key);
            }
        }
        return keys;
    }

    private long xpPoints() {
        long amount = 0L;
        for (FluidKey key : xpFluidKeys()) {
            try {
                amount += Math.max(0L, networkStore.getAmount(key));
            } catch (Throwable ignored) {
                // none
            }
        }
        return amount / StationXp.MB_PER_XP;
    }

    private boolean drainXpPoints(long points, boolean simulate) {
        long need = StationXp.mbForPoints(points);
        if (need <= 0L) {
            return true;
        }
        List<FluidKey> keys = xpFluidKeys();
        long available = 0L;
        for (FluidKey key : keys) {
            try {
                available += Math.max(0L, networkStore.getAmount(key));
            } catch (Throwable ignored) {
                // none
            }
        }
        if (available < need) {
            return false;
        }
        if (simulate) {
            return true;
        }
        long left = need;
        for (FluidKey key : keys) {
            if (left <= 0L) {
                break;
            }
            try {
                long taken = networkStore.drain(key, left, false);
                left -= Math.max(0L, Math.min(left, taken));
            } catch (Throwable ignored) {
                // keep trying other experience fluids
            }
        }
        return left <= 0L;
    }

    private void refundXpPoints(long points) {
        long amount = StationXp.mbForPoints(points);
        if (amount <= 0L) {
            return;
        }
        for (FluidKey key : xpFluidKeys()) {
            try {
                long filled = networkStore.fill(key, amount, false);
                if (filled >= amount) {
                    return;
                }
                amount -= Math.max(0L, filled);
            } catch (Throwable ignored) {
                // none
            }
        }
    }

    private int countEnchanted(ItemStack target) {
        int count = 0;
        for (Map.Entry<ItemKey, Long> entry : stationItems().entrySet()) {
            ItemStack stack = entry.getKey()
                .toStack(1);
            if (stack == null || stack.getItem() == null || entry.getValue() == null) {
                continue;
            }
            if (Items.book != null && target.getItem() == Items.book) {
                if (stack.getItem() == Items.enchanted_book) {
                    count += entry.getValue()
                        .intValue();
                }
            } else if (stack.getItem() == target.getItem() && stack.isItemEnchanted()) {
                count += entry.getValue()
                    .intValue();
            }
        }
        return count;
    }

    private ItemKey findPlainKey(ItemStack target) {
        for (Map.Entry<ItemKey, Long> entry : stationItems().entrySet()) {
            if (entry.getValue() == null || entry.getValue()
                .longValue() <= 0L) {
                continue;
            }
            ItemStack stack = entry.getKey()
                .toStack(1);
            if (stack == null || stack.getItem() == null || stack.getItem() != target.getItem()) {
                continue;
            }
            if (stack.isItemEnchanted()) {
                continue;
            }
            if ((Items.book != null && stack.getItem() == Items.book) || stack.isItemEnchantable()) {
                return entry.getKey();
            }
        }
        return null;
    }

    private void stationEnchant() {
        TableStation st = station;
        ItemKey targetKey = st.item();
        if (targetKey == null) {
            sayStation("scc_processing.station.enchant.idle", 0, 0);
            return;
        }
        if (st.keep() <= 0) {
            sayStation("scc_processing.station.off", 0, 0);
            return;
        }
        ItemStack target = targetKey.toStack(1);
        if (target == null || target.getItem() == null) {
            sayStation("scc_processing.station.enchant.cannot", 2, 0);
            return;
        }
        int enchanted = countEnchanted(target);
        if (enchanted >= st.keep()) {
            sayStation("scc_processing.station.enchant.done", 1, enchanted);
            stationCooldown = 100;
            return;
        }
        ItemKey plain = findPlainKey(target);
        if (plain == null) {
            sayStation("scc_processing.station.enchant.noitem", 2, 0);
            stationCooldown = 100;
            return;
        }
        EntityPlayer player = stationPlayer();
        if (player == null) {
            sayStation("scc_processing.station.unsupported", 2, 0);
            stationCooldown = 200;
            return;
        }
        ContainerEnchantment container = new ContainerEnchantment(
            player.inventory,
            worldObj,
            targetX(),
            targetY(),
            targetZ());
        ItemStack prototype = plain.toStack(1);
        container.tableInventory.setInventorySlotContents(0, prototype.copy());
        int[] levels = container.enchantLevels.clone();
        int option = -1;
        int level = 0;
        int lapisNeed = 0;
        ItemKey lapis = lapisKey();
        int lapisHave = lapis == null ? 0 : (int) Math.min(Integer.MAX_VALUE, networkStore.count(lapis));
        long points = xpPoints();
        if (st.slotMode() > 0) {
            option = st.slotMode() - 1;
            if (levels[option] <= 0) {
                option = -1;
            }
        } else {
            for (int i = 2; i >= 0; i--) {
                if (levels[i] > 0 && lapisHave >= i + 1 && points >= StationXp.pointsForLevel(levels[i])) {
                    option = i;
                    break;
                }
            }
        }
        // The slot is left alone from here on: every change of it makes the table roll other levels.
        if (option < 0) {
            boolean anyLevel = levels[0] > 0 || levels[1] > 0 || levels[2] > 0;
            if (!anyLevel) {
                sayStation("scc_processing.station.enchant.cannot", 2, 0);
            } else {
                int chosen = 0;
                for (int i = 2; i >= 0; i--) {
                    if (levels[i] > 0) {
                        chosen = i;
                        break;
                    }
                }
                int needLapis = chosen + 1;
                if (lapisHave < needLapis) {
                    sayStation("scc_processing.station.enchant.nolapis", 2, 0);
                } else {
                    sayStation("scc_processing.station.nexp", 2, levels[chosen]);
                }
            }
            stationCooldown = 100;
            return;
        }
        level = levels[option];
        lapisNeed = option + 1;
        if (lapis == null || lapisHave < lapisNeed) {
            sayStation("scc_processing.station.enchant.nolapis", 2, 0);
            stationCooldown = 100;
            return;
        }
        long xpNeed = StationXp.pointsForLevel(level);
        if (points < xpNeed || !drainXpPoints(xpNeed, true)) {
            sayStation("scc_processing.station.nexp", 2, level);
            stationCooldown = 100;
            return;
        }
        ItemStack itemStack = extractStation(plain, 1);
        ItemStack lapisStack = extractStation(lapis, lapisNeed);
        if (itemStack == null || lapisStack == null || lapisStack.stackSize < lapisNeed) {
            giveBackStation(itemStack);
            giveBackStation(lapisStack);
            sayStation("scc_processing.station.enchant.nolapis", 2, 0);
            stationCooldown = 100;
            return;
        }
        if (!drainXpPoints(xpNeed, false)) {
            giveBackStation(itemStack);
            giveBackStation(lapisStack);
            sayStation("scc_processing.station.nexp", 2, level);
            stationCooldown = 100;
            return;
        }
        int oldLevel = player.experienceLevel;
        float oldProgress = player.experience;
        player.experienceLevel = level;
        player.experience = 0.0F;
        boolean ok;
        try {
            ok = container.enchantItem(player, option);
            ItemStack result = container.tableInventory.getStackInSlot(0);
            container.tableInventory.setInventorySlotContents(0, null);
            player.experienceLevel = oldLevel;
            player.experience = oldProgress;
            if (!ok || result == null || result.getItem() == null) {
                giveBackStation(itemStack);
                giveBackStation(lapisStack);
                refundXpPoints(xpNeed);
                sayStation("scc_processing.station.enchant.cannot", 2, 0);
                stationCooldown = 100;
            } else {
                giveBackStation(result);
                sayStation("scc_processing.station.enchant.ok", 1, 0);
                stationCooldown = 10;
            }
        } catch (Throwable error) {
            player.experienceLevel = oldLevel;
            player.experience = oldProgress;
            giveBackStation(itemStack);
            giveBackStation(lapisStack);
            refundXpPoints(xpNeed);
            throw error instanceof RuntimeException ? (RuntimeException) error : new RuntimeException(error);
        }
    }

    private static Map<Integer, Integer> apparatusEnchantments(ItemStack stack) {
        Map<Integer, Integer> map = new java.util.TreeMap<Integer, Integer>();
        if (stack == null) {
            return map;
        }
        Map<?, ?> enchants = net.minecraft.enchantment.EnchantmentHelper.getEnchantments(stack);
        for (Map.Entry<?, ?> entry : enchants.entrySet()) {
            if (entry.getKey() instanceof Integer && entry.getValue() instanceof Integer) {
                map.put((Integer) entry.getKey(), (Integer) entry.getValue());
            }
        }
        return map;
    }

    private static boolean anvilChanges(ItemStack before, ItemStack after) {
        if (before == null || after == null) {
            return false;
        }
        if (before.getItem() != after.getItem()) {
            return true;
        }
        if (after.getItemDamage() < before.getItemDamage()) {
            return true;
        }
        return !apparatusEnchantments(before).equals(apparatusEnchantments(after));
    }

    private AnvilPreview previewAnvil(EntityPlayer player, ItemStack left, ItemStack right) {
        ContainerRepair container = new ContainerRepair(
            player.inventory,
            worldObj,
            targetX(),
            targetY(),
            targetZ(),
            player);
        container.getSlot(0)
            .putStack(left.copy());
        container.getSlot(1)
            .putStack(right.copy());
        ItemStack output = container.getSlot(2)
            .getStack();
        int cost = container.maximumCost;
        container.getSlot(0)
            .putStack(null);
        container.getSlot(1)
            .putStack(null);
        container.getSlot(2)
            .putStack(null);
        return new AnvilPreview(output == null ? null : output.copy(), cost);
    }

    private AnvilProcess applyAnvil(EntityPlayer player, ItemStack left, ItemStack right, int maxLevels) {
        ContainerRepair container = new ContainerRepair(
            player.inventory,
            worldObj,
            targetX(),
            targetY(),
            targetZ(),
            player);
        container.getSlot(0)
            .putStack(left.copy());
        container.getSlot(1)
            .putStack(right.copy());
        Slot outputSlot = container.getSlot(2);
        ItemStack preview = outputSlot.getStack();
        int cost = container.maximumCost;
        if (preview == null || cost <= 0) {
            container.getSlot(0)
                .putStack(null);
            container.getSlot(1)
                .putStack(null);
            container.getSlot(2)
                .putStack(null);
            return AnvilProcess.fail("scc_processing.station.anvil.cannot", 2, 0);
        }
        if (!anvilChanges(left, preview)) {
            container.getSlot(0)
                .putStack(null);
            container.getSlot(1)
                .putStack(null);
            container.getSlot(2)
                .putStack(null);
            return AnvilProcess.fail("scc_processing.station.anvil.nofit", 0, 0);
        }
        if (cost > maxLevels) {
            container.getSlot(0)
                .putStack(null);
            container.getSlot(1)
                .putStack(null);
            container.getSlot(2)
                .putStack(null);
            return AnvilProcess.fail("scc_processing.station.anvil.expensive", 2, cost);
        }
        long points = StationXp.pointsForLevel(cost);
        if (!drainXpPoints(points, true)) {
            container.getSlot(0)
                .putStack(null);
            container.getSlot(1)
                .putStack(null);
            container.getSlot(2)
                .putStack(null);
            return AnvilProcess.fail("scc_processing.station.nexp", 2, cost);
        }
        int oldLevel = player.experienceLevel;
        float oldProgress = player.experience;
        player.experienceLevel = cost;
        player.experience = 0.0F;
        boolean canTake = outputSlot.canTakeStack(player);
        player.experienceLevel = oldLevel;
        player.experience = oldProgress;
        if (!canTake) {
            container.getSlot(0)
                .putStack(null);
            container.getSlot(1)
                .putStack(null);
            container.getSlot(2)
                .putStack(null);
            return AnvilProcess.fail("scc_processing.station.anvil.cannot", 2, 0);
        }
        if (!drainXpPoints(points, false)) {
            container.getSlot(0)
                .putStack(null);
            container.getSlot(1)
                .putStack(null);
            container.getSlot(2)
                .putStack(null);
            return AnvilProcess.fail("scc_processing.station.nexp", 2, cost);
        }
        ItemStack result = outputSlot.getStack()
            .copy();
        player.experienceLevel = cost;
        player.experience = 0.0F;
        outputSlot.onPickupFromSlot(player, result);
        player.experienceLevel = oldLevel;
        player.experience = oldProgress;
        ItemStack leftAfter = container.getSlot(0)
            .getStack();
        ItemStack rightAfter = container.getSlot(1)
            .getStack();
        ItemStack leftoverLeft = leftAfter == null ? null : leftAfter.copy();
        ItemStack leftoverRight = rightAfter == null ? null : rightAfter.copy();
        container.getSlot(0)
            .putStack(null);
        container.getSlot(1)
            .putStack(null);
        container.getSlot(2)
            .putStack(null);
        Block block = worldObj.getBlock(targetX(), targetY(), targetZ());
        if (!(block instanceof BlockAnvil)) {
            station.setAnvilLost(true);
        }
        return new AnvilProcess("", 1, cost, result, leftoverLeft, leftoverRight);
    }

    private AnvilMode anvilMode(ItemKey itemKey, ItemKey extraKey) {
        if (itemKey != null && extraKey != null && extraKey.getItem() != itemKey.getItem()) {
            ItemStack left = itemKey.toStack(1);
            ItemStack right = extraKey.toStack(1);
            if (left != null && right != null
                && left.isItemStackDamageable()
                && left.getItem()
                    .getIsRepairable(left, right)) {
                return AnvilMode.MATERIAL;
            }
            return AnvilMode.APPLY;
        }
        return AnvilMode.COMBINE;
    }

    private void stationAnvil() {
        TableStation st = station;
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        Block block = worldObj.getBlock(tx, ty, tz);
        if (!(block instanceof BlockAnvil)) {
            if (st.anvilLost() && block == Blocks.air && st.item() != null && st.extra() != null) {
                replaceAnvil(tx, ty, tz);
            } else if (st.anvilLost()) {
                sayStation("scc_processing.station.anvil.waiting", 2, 0);
            }
            return;
        }
        if (st.anvilLost()) {
            st.setAnvilLost(false);
        }
        try {
            st.setAnvilFacing(worldObj.getBlockMetadata(tx, ty, tz) & 3);
        } catch (Throwable ignored) {
            // facing remains
        }
        ItemKey itemKey = st.item();
        ItemKey extraKey = st.extra();
        if (itemKey == null || extraKey == null) {
            sayStation("scc_processing.station.anvil.idle", 0, 0);
            return;
        }
        EntityPlayer player = stationPlayer();
        if (player == null) {
            sayStation("scc_processing.station.unsupported", 2, 0);
            stationCooldown = 200;
            return;
        }
        AnvilMode mode = anvilMode(itemKey, extraKey);
        if (mode == AnvilMode.COMBINE) {
            List<ItemKey> damaged = new ArrayList<ItemKey>();
            List<Integer> damages = new ArrayList<Integer>();
            for (Map.Entry<ItemKey, Long> entry : stationItems().entrySet()) {
                if (entry.getValue() == null || entry.getValue()
                    .longValue() <= 0L) {
                    continue;
                }
                ItemStack stack = entry.getKey()
                    .toStack(1);
                if (stack == null || stack.getItem() != itemKey.getItem() || !stack.isItemDamaged()) {
                    continue;
                }
                int copies = (int) Math.min(
                    2L,
                    entry.getValue()
                        .longValue());
                for (int i = 0; i < copies; i++) {
                    damaged.add(entry.getKey());
                    damages.add(Integer.valueOf(stack.getItemDamage()));
                }
            }
            for (int i = 0; i < damaged.size(); i++) {
                for (int j = i + 1; j < damaged.size(); j++) {
                    if (damages.get(j)
                        .intValue()
                        > damages.get(i)
                            .intValue()) {
                        ItemKey key = damaged.get(i);
                        damaged.set(i, damaged.get(j));
                        damaged.set(j, key);
                        Integer damage = damages.get(i);
                        damages.set(i, damages.get(j));
                        damages.set(j, damage);
                    }
                }
            }
            if (damaged.size() < 2) {
                sayStation("scc_processing.station.anvil.nocombine", 0, 0);
                stationCooldown = 100;
                return;
            }
            ItemStack left = extractStation(damaged.get(0), 1);
            ItemStack right = extractStation(damaged.get(1), 1);
            if (left == null || right == null) {
                giveBackStation(left);
                giveBackStation(right);
                sayStation("scc_processing.station.anvil.nocombine", 0, 0);
                stationCooldown = 100;
                return;
            }
            finishAnvil(
                tryAnvil(player, left, right, st.maxLevels()),
                left,
                right,
                "scc_processing.station.anvil.repaired");
        } else if (mode == AnvilMode.MATERIAL) {
            ItemStack proto = itemKey.toStack(1);
            int quarter = Math.max(1, proto.getMaxDamage() / 4);
            ItemKey chosen = null;
            int chosenDamage = -1;
            for (Map.Entry<ItemKey, Long> entry : stationItems().entrySet()) {
                if (entry.getValue() == null || entry.getValue()
                    .longValue() <= 0L) {
                    continue;
                }
                ItemStack stack = entry.getKey()
                    .toStack(1);
                if (stack == null || stack.getItem() != itemKey.getItem()
                    || !stack.isItemDamaged()
                    || stack.getItemDamage() < quarter) {
                    continue;
                }
                if (stack.getItemDamage() > chosenDamage) {
                    chosen = entry.getKey();
                    chosenDamage = stack.getItemDamage();
                }
            }
            if (chosen == null) {
                sayStation("scc_processing.station.anvil.nodamaged", 0, 0);
                stationCooldown = 100;
                return;
            }
            int need = Math.min(64, (chosenDamage + quarter - 1) / quarter);
            long have = networkStore.count(extraKey);
            if (have <= 0L) {
                sayStation("scc_processing.station.anvil.noextra", 2, 0);
                stationCooldown = 100;
                return;
            }
            int use = (int) Math.min(need, have);
            ItemStack left = extractStation(chosen, 1);
            ItemStack right = extractStation(extraKey, use);
            if (left == null || right == null) {
                giveBackStation(left);
                giveBackStation(right);
                sayStation("scc_processing.station.anvil.noextra", 2, 0);
                stationCooldown = 100;
                return;
            }
            finishAnvil(
                tryAnvil(player, left, right, st.maxLevels()),
                left,
                right,
                "scc_processing.station.anvil.applied");
        } else {
            long have = networkStore.count(extraKey);
            if (have <= 0L) {
                sayStation("scc_processing.station.anvil.noextra", 0, 0);
                stationCooldown = 100;
                return;
            }
            ItemKey chosen = null;
            int minExpensive = -1;
            int scanned = 0;
            for (Map.Entry<ItemKey, Long> entry : stationItems().entrySet()) {
                if (entry.getValue() == null || entry.getValue()
                    .longValue() <= 0L) {
                    continue;
                }
                ItemStack stack = entry.getKey()
                    .toStack(1);
                if (stack == null || stack.getItem() != itemKey.getItem()) {
                    continue;
                }
                if (++scanned > 32) {
                    break;
                }
                AnvilPreview preview = previewAnvil(player, stack, extraKey.toStack(1));
                if (preview.output == null || !anvilChanges(stack, preview.output)) {
                    continue;
                }
                if (preview.cost <= st.maxLevels()) {
                    chosen = entry.getKey();
                    break;
                }
                minExpensive = minExpensive < 0 ? preview.cost : Math.min(minExpensive, preview.cost);
            }
            if (chosen == null) {
                if (minExpensive > 0) {
                    sayStation("scc_processing.station.anvil.expensive_min", 2, minExpensive);
                } else {
                    sayStation("scc_processing.station.anvil.nofit", 0, 0);
                }
                stationCooldown = 100;
                return;
            }
            ItemStack left = extractStation(chosen, 1);
            ItemStack right = extractStation(extraKey, 1);
            if (left == null || right == null) {
                giveBackStation(left);
                giveBackStation(right);
                sayStation("scc_processing.station.anvil.noextra", 0, 0);
                stationCooldown = 100;
                return;
            }
            finishAnvil(
                tryAnvil(player, left, right, st.maxLevels()),
                left,
                right,
                "scc_processing.station.anvil.applied");
        }
    }

    /** A mod's repair rule may fail in the middle; the items are then still in our hands. */
    private AnvilProcess tryAnvil(EntityPlayer player, ItemStack left, ItemStack right, int maxLevels) {
        try {
            return applyAnvil(player, left, right, maxLevels);
        } catch (RuntimeException e) {
            SccLog.warning(SccLog.Part.PROCESSING, "An anvil could not work on an item", e);
        } catch (LinkageError e) {
            SccLog.warning(SccLog.Part.PROCESSING, "An anvil could not work on an item", e);
        }
        return AnvilProcess.fail("scc_processing.station.error", 2, 0);
    }

    private void finishAnvil(AnvilProcess process, ItemStack inputLeft, ItemStack inputRight, String successKey) {
        if (!process.ok()) {
            giveBackStation(inputLeft);
            giveBackStation(inputRight);
            sayStation(process.statusKey, process.statusLevel, process.statusArg);
            stationCooldown = 100;
            return;
        }
        giveBackStation(process.result);
        if (process.leftoverLeft != null) {
            giveBackStation(process.leftoverLeft);
        }
        if (process.leftoverRight != null) {
            giveBackStation(process.leftoverRight);
        }
        sayStation(successKey, 1, process.statusArg);
        if (station.anvilLost()) {
            sayStation("scc_processing.station.anvil.broke", 2, 0);
        }
        stationCooldown = 20;
    }

    private void replaceAnvil(int tx, int ty, int tz) {
        try {
            if (Blocks.anvil == null) {
                sayStation("scc_processing.station.anvil.waiting", 2, 0);
                return;
            }
            net.minecraft.item.Item item = net.minecraft.item.Item.getItemFromBlock(Blocks.anvil);
            if (item == null) {
                sayStation("scc_processing.station.anvil.waiting", 2, 0);
                return;
            }
            ItemKey key = ItemKey.of(new ItemStack(item, 1, 0));
            ItemStack got = extractStation(key, 1);
            if (got == null || got.stackSize < 1) {
                giveBackStation(got);
                sayStation("scc_processing.station.anvil.waiting", 2, 0);
                stationCooldown = 100;
                return;
            }
            worldObj.setBlock(tx, ty, tz, Blocks.anvil, station.anvilFacing() & 3, 3);
            station.setAnvilLost(false);
            stationCooldown = 20;
            sayStation("scc_processing.station.anvil.replaced", 1, 0);
        } catch (Throwable error) {
            sayStation("scc_processing.station.error", 2, 0);
            stationCooldown = 200;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Time dilation with Chronon
    // ---------------------------------------------------------------------------------------------

    public int dilation() {
        return dilation;
    }

    public boolean chrononStarved() {
        return chrononStarved;
    }

    public int shownChrononCost() {
        return shownChrononCost;
    }

    public boolean cycleDilation(int direction) {
        if (tier != SccTier.SINGULARITY) {
            return false;
        }
        int next = direction >= 0 ? ProcessingDilation.next(dilation) : ProcessingDilation.previous(dilation);
        if (next == dilation) {
            return false;
        }
        dilation = next;
        chrononRetry = 0;
        chrononStarved = false;
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    private void tickDilation() {
        if (tier != SccTier.SINGULARITY || dilation <= 0) {
            chrononStarved = false;
            shownChrononCost = 0;
            return;
        }
        int factor = ProcessingDilation.factor(dilation);
        int extra = factor - 1;
        shownChrononCost = ProcessingDilation.chrononPerSecond(dilation);
        if (extra <= 0 || worldObj == null || worldObj.isRemote) {
            return;
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        if (!worldObj.blockExists(tx, ty, tz)) {
            return;
        }
        TileEntity machine = worldObj.getTileEntity(tx, ty, tz);
        // Only while there is work, as in the original: Chronon is too dear for a machine that stands still.
        if (machine == null || machine == this
            || machine instanceof TileEntityProcessingCalculator
            || !engine.isActive() && !externalActive) {
            chrononStarved = false;
            return;
        }
        String blockId = targetBlockName();
        if (blockId.startsWith("scc_unofficial:") || blockId.startsWith("scc:")) {
            chrononStarved = false;
            return;
        }
        Long last = DILATED.get(machine);
        long now = worldObj.getTotalWorldTime();
        if (last != null && last.longValue() == now || !payChronon(dilation)) {
            return;
        }
        DILATED.put(machine, Long.valueOf(now));
        for (int i = 0; i < extra; i++) {
            try {
                machine.updateEntity();
            } catch (Throwable ignored) {
                // one broken machine must never break the calculator tick
                break;
            }
        }
    }

    private boolean payChronon(int step) {
        int cost = ProcessingDilation.chrononPerSecond(step);
        if (cost <= 0) {
            chrononStarved = false;
            return true;
        }
        if (chrononCredit < cost) {
            if (chrononRetry > 0) {
                chrononRetry--;
                chrononStarved = true;
                return false;
            }
            ItemStack chronon = null;
            try {
                ItemKey key = ItemKey
                    .of(new ItemStack(io.github.miguelsilvaporto.sccport.forge.ForgeMaterials.CHRONON, 1, 0));
                if (key != null) {
                    chronon = networkStore.extract(key, cost, false);
                }
            } catch (Throwable ignored) {
                chronon = null;
            }
            if (chronon != null && chronon.stackSize > 0) {
                chrononCredit += chronon.stackSize * 20;
                markDirty();
            }
            if (chrononCredit < cost) {
                chrononRetry = 20;
                if (!chrononStarved) {
                    chrononStarved = true;
                    syncRevision++;
                }
                return false;
            }
        }
        chrononCredit -= cost;
        if (chrononStarved) {
            chrononStarved = false;
            syncRevision++;
        }
        return true;
    }

    @Override
    public int portCount() {
        return ports.size();
    }

    private TileEntity portTile(int index) {
        if (worldObj == null || index < 0 || index >= ports.size()) {
            return null;
        }
        CustomPort port = ports.get(index);
        int tx = xCoord + port.dx();
        int ty = yCoord + port.dy();
        int tz = zCoord + port.dz();
        if (!worldObj.blockExists(tx, ty, tz)) {
            return null;
        }
        return worldObj.getTileEntity(tx, ty, tz);
    }

    private static int[] accessibleSlots(IInventory inventory, int face) {
        if (inventory instanceof ISidedInventory) {
            int[] slots = ((ISidedInventory) inventory).getAccessibleSlotsFromSide(face);
            return slots == null ? new int[0] : slots;
        }
        int size = inventory.getSizeInventory();
        int[] slots = new int[size];
        for (int i = 0; i < size; i++) {
            slots[i] = i;
        }
        return slots;
    }

    private static boolean mayInsert(IInventory inventory, int face, int slot, ItemStack stack) {
        if (slot < 0 || slot >= inventory.getSizeInventory()) {
            return false;
        }
        if (!inventory.isItemValidForSlot(slot, stack)) {
            return false;
        }
        if (inventory instanceof ISidedInventory && !((ISidedInventory) inventory).canInsertItem(slot, stack, face)) {
            return false;
        }
        return true;
    }

    private static boolean mayExtract(IInventory inventory, int face, int slot, ItemStack stack) {
        return !(inventory instanceof ISidedInventory)
            || ((ISidedInventory) inventory).canExtractItem(slot, stack, face);
    }

    @Override
    public boolean portAcceptsItems(int index) {
        return index >= 0 && index < ports.size()
            && ports.get(index)
                .input();
    }

    @Override
    public boolean portEmpty(int index) {
        TileEntity tile = portTile(index);
        if (!(tile instanceof IInventory)) {
            return false;
        }
        IInventory inventory = (IInventory) tile;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int insertPortItem(int index, int slot, ItemKey key, int count, boolean simulate) {
        if (key == null || count <= 0 || index < 0 || index >= ports.size()) {
            return 0;
        }
        CustomPort port = ports.get(index);
        if (!port.input()) {
            return 0;
        }
        TileEntity tile = portTile(index);
        if (!(tile instanceof IInventory)) {
            return 0;
        }
        IInventory inventory = (IInventory) tile;
        int face = port.face();
        int[] slots = slot >= 0 ? new int[] { slot } : accessibleSlots(inventory, face);
        int left = count;
        int accepted = 0;
        for (int at : slots) {
            if (left <= 0) {
                break;
            }
            if (at < 0 || at >= inventory.getSizeInventory()) {
                continue;
            }
            ItemStack existing = inventory.getStackInSlot(at);
            int limit = Math.min(
                key.toStack(1)
                    .getMaxStackSize(),
                inventory.getInventoryStackLimit());
            if (existing != null && existing.stackSize > 0) {
                if (!key.equals(ItemKey.of(existing))) {
                    continue;
                }
                limit = Math.min(limit, existing.getMaxStackSize());
            }
            int free = limit - (existing == null ? 0 : existing.stackSize);
            if (free <= 0) {
                continue;
            }
            ItemStack probe = key.toStack(1);
            probe.stackSize = 1;
            if (!mayInsert(inventory, face, at, probe)) {
                continue;
            }
            int moved = Math.min(left, free);
            if (!simulate) {
                ItemStack put = existing == null ? key.toStack(moved) : existing.copy();
                if (existing == null) {
                    put.stackSize = moved;
                } else {
                    put.stackSize = existing.stackSize + moved;
                }
                inventory.setInventorySlotContents(at, put);
            }
            accepted += moved;
            left -= moved;
        }
        if (!simulate && accepted > 0) {
            inventory.markDirty();
        }
        return accepted;
    }

    @Override
    public ItemStackHolder extractPortItem(int index, ItemKey key, int max, boolean simulate) {
        if (key == null || max <= 0 || index < 0 || index >= ports.size()) {
            return ItemStackHolder.EMPTY;
        }
        TileEntity tile = portTile(index);
        if (!(tile instanceof IInventory)) {
            return ItemStackHolder.EMPTY;
        }
        IInventory inventory = (IInventory) tile;
        int face = ports.get(index)
            .face();
        int[] slots = accessibleSlots(inventory, face);
        int left = max;
        ItemStack taken = null;
        for (int at : slots) {
            if (left <= 0) {
                break;
            }
            if (at < 0 || at >= inventory.getSizeInventory()) {
                continue;
            }
            ItemStack existing = inventory.getStackInSlot(at);
            if (existing == null || existing.stackSize <= 0 || !key.equals(ItemKey.of(existing))) {
                continue;
            }
            if (!mayExtract(inventory, face, at, existing)) {
                continue;
            }
            int move = Math.min(left, existing.stackSize);
            if (!simulate) {
                if (move >= existing.stackSize) {
                    inventory.setInventorySlotContents(at, null);
                } else {
                    ItemStack rest = existing.copy();
                    rest.stackSize = existing.stackSize - move;
                    inventory.setInventorySlotContents(at, rest);
                }
            }
            if (taken == null) {
                taken = existing.copy();
                taken.stackSize = move;
            } else {
                taken.stackSize += move;
            }
            left -= move;
        }
        if (!simulate && taken != null) {
            inventory.markDirty();
        }
        return taken == null ? ItemStackHolder.EMPTY : new ItemStackHolder(taken);
    }

    @Override
    public int countPortItem(int index, ItemKey key) {
        if (key == null || index < 0 || index >= ports.size()) {
            return 0;
        }
        TileEntity tile = portTile(index);
        if (!(tile instanceof IInventory)) {
            return 0;
        }
        IInventory inventory = (IInventory) tile;
        int face = ports.get(index)
            .face();
        int count = 0;
        for (int at : accessibleSlots(inventory, face)) {
            if (at < 0 || at >= inventory.getSizeInventory()) {
                continue;
            }
            ItemStack existing = inventory.getStackInSlot(at);
            if (existing != null && existing.stackSize > 0 && key.equals(ItemKey.of(existing))) {
                count += existing.stackSize;
            }
        }
        return count;
    }

    @Override
    public int fillPortFluid(int index, FluidKey fluid, int amount, boolean simulate) {
        if (fluid == null || fluid.getFluid() == null || amount <= 0 || index < 0 || index >= ports.size()) {
            return 0;
        }
        TileEntity tile = portTile(index);
        if (!(tile instanceof net.minecraftforge.fluids.IFluidHandler)) {
            return 0;
        }
        net.minecraftforge.fluids.FluidStack stack = fluidStacks
            .create(io.github.miguelsilvaporto.sccport.fluid.FluidKey.of(fluid.getFluid(), fluid.getTag()), amount);
        int filled = ((net.minecraftforge.fluids.IFluidHandler) tile).fill(
            ForgeDirection.getOrientation(
                ports.get(index)
                    .face()),
            stack,
            !simulate);
        if (!simulate && filled > 0) {
            tile.markDirty();
        }
        return Math.max(0, filled);
    }

    @Override
    public int drainPortFluid(int index, FluidKey fluid, int amount, boolean simulate) {
        if (fluid == null || fluid.getFluid() == null || amount <= 0 || index < 0 || index >= ports.size()) {
            return 0;
        }
        TileEntity tile = portTile(index);
        if (!(tile instanceof net.minecraftforge.fluids.IFluidHandler)) {
            return 0;
        }
        net.minecraftforge.fluids.FluidStack request = fluidStacks
            .create(io.github.miguelsilvaporto.sccport.fluid.FluidKey.of(fluid.getFluid(), fluid.getTag()), amount);
        net.minecraftforge.fluids.FluidStack drained = ((net.minecraftforge.fluids.IFluidHandler) tile).drain(
            ForgeDirection.getOrientation(
                ports.get(index)
                    .face()),
            request,
            !simulate);
        if (!simulate && drained != null && drained.amount > 0) {
            tile.markDirty();
        }
        return drained == null ? 0 : Math.max(0, drained.amount);
    }

    @Override
    public int countPortFluid(int index, FluidKey fluid) {
        if (fluid == null || fluid.getFluid() == null || index < 0 || index >= ports.size()) {
            return 0;
        }
        TileEntity tile = portTile(index);
        if (!(tile instanceof net.minecraftforge.fluids.IFluidHandler)) {
            return 0;
        }
        net.minecraftforge.fluids.IFluidHandler handler = (net.minecraftforge.fluids.IFluidHandler) tile;
        net.minecraftforge.fluids.FluidTankInfo[] tanks = handler.getTankInfo(
            ForgeDirection.getOrientation(
                ports.get(index)
                    .face()));
        if (tanks == null) {
            return 0;
        }
        int total = 0;
        for (net.minecraftforge.fluids.FluidTankInfo tank : tanks) {
            if (tank == null || tank.fluid == null) {
                continue;
            }
            FluidKey key = FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
            if (key.equals(fluid)) {
                total += Math.max(0, tank.fluid.amount);
            }
        }
        return total;
    }

    @Override
    public long machineEnergyStored() {
        if (worldObj == null || !worldObj.blockExists(targetX(), targetY(), targetZ())) {
            return -1L;
        }
        TileEntity tile = worldObj.getTileEntity(targetX(), targetY(), targetZ());
        if (tile == null) {
            return -1L;
        }
        try {
            RfEnergyEndpoint rf = RfEnergyEndpoint.wrap(
                tile,
                ForgeDirection.getOrientation(facing())
                    .getOpposite(),
                "machine",
                io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint.Kind.MACHINE);
            if (rf != null) {
                return rf.stored();
            }
        } catch (Throwable ignored) {
            // not an RF tile
        }
        try {
            EuMachine.Reflective eu = new EuMachine.Reflective(
                tile,
                ForgeDirection.getOrientation(facing())
                    .getOpposite());
            if (eu.valid()) {
                return eu.storedEu() * GregTechPower.euToRfPer100() / 100L;
            }
        } catch (Throwable ignored) {
            // no energy capability
        }
        return -1L;
    }

    @Override
    public boolean neighborRedstone() {
        return redstonePowered();
    }

    @Override
    public long worldTime() {
        return worldObj == null ? 0L : worldObj.getTotalWorldTime();
    }

    @Override
    public void setFlowPower(int power) {
        int next = Math.max(0, Math.min(15, power));
        if (flowPower == next) {
            return;
        }
        flowPower = next;
        if (worldObj != null && !worldObj.isRemote) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block != null) {
                worldObj.notifyBlocksOfNeighborChange(xCoord, yCoord, zCoord, block);
            }
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    public SccTier tier() {
        return tier;
    }

    public void setTier(SccTier value) {
        if (value != null) {
            tier = value;
        }
    }

    public RecipeBook recipeBook() {
        return book;
    }

    public ProcessingSettings settings() {
        return settings;
    }

    public ProcessingEngine engine() {
        return engine;
    }

    public List<CustomPort> ports() {
        return Collections.unmodifiableList(ports);
    }

    /** Toggles a linked block offset; returns a message key suffix or null when changed. */
    public String togglePort(int dx, int dy, int dz) {
        if (Math.abs(dx) > 16 || Math.abs(dy) > 16 || Math.abs(dz) > 16 || dx == 0 && dy == 0 && dz == 0) {
            return "range";
        }
        for (int i = 0; i < ports.size(); i++) {
            CustomPort port = ports.get(i);
            if (port.sameOffset(dx, dy, dz)) {
                CustomPort next = port.next();
                if (next == null) {
                    ports.remove(i);
                } else {
                    ports.set(i, next);
                }
                syncRevision++;
                markDirty();
                return null;
            }
        }
        if (ports.size() >= 16) {
            return "full";
        }
        if (worldObj == null || !worldObj.blockExists(xCoord + dx, yCoord + dy, zCoord + dz)) {
            return "range";
        }
        int tx = xCoord + dx;
        int ty = yCoord + dy;
        int tz = zCoord + dz;
        Block target = worldObj.getBlock(tx, ty, tz);
        if (target == null) {
            return "noaccess";
        }
        String name = Block.blockRegistry.getNameForObject(target);
        if (name != null && (name.startsWith("scc_unofficial:") || name.startsWith("scc:"))) {
            return "own";
        }
        TileEntity tile = worldObj.getTileEntity(tx, ty, tz);
        if (tile == null) {
            return "noaccess";
        }
        int face = accessibleFace(tile);
        if (face < 0) {
            return "noaccess";
        }
        ports.add(new CustomPort(dx, dy, dz, face, CustomPort.MODE_BOTH));
        syncRevision++;
        markDirty();
        return null;
    }

    private static int accessibleFace(TileEntity tile) {
        if (tile == null) {
            return -1;
        }
        if (!(tile instanceof IInventory) && !(tile instanceof net.minecraftforge.fluids.IFluidHandler)) {
            return -1;
        }
        int[] order = { ForgeDirection.UP.ordinal(), ForgeDirection.NORTH.ordinal(), ForgeDirection.SOUTH.ordinal(),
            ForgeDirection.EAST.ordinal(), ForgeDirection.WEST.ordinal(), ForgeDirection.DOWN.ordinal() };
        for (int face : order) {
            if (tile instanceof ISidedInventory) {
                int[] slots = ((ISidedInventory) tile).getAccessibleSlotsFromSide(face);
                if (slots != null && slots.length > 0) {
                    return face;
                }
            } else if (tile instanceof IInventory) {
                if (((IInventory) tile).getSizeInventory() > 0) {
                    return face;
                }
            } else {
                return face;
            }
        }
        return -1;
    }

    /** True while a redstone signal reaches this calculator (for Lock: signal). */
    public boolean redstonePowered() {
        if (worldObj == null || worldObj.isRemote) {
            return false;
        }
        try {
            return worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public int activeSlot() {
        return activeSlot;
    }

    public int syncRevision() {
        return syncRevision;
    }

    public boolean isWorking() {
        return engine.isActive() || externalActive;
    }

    public boolean hasExternalTask() {
        return externalActive;
    }

    /** Pauses this calculator until the given world time; called by Logic Calculator calc nodes. */
    public void holdByLogic(long until) {
        logicHoldUntil = until;
    }

    /** True while a Logic Calculator keeps this calculator paused. */
    public boolean logicPaused() {
        return worldObj != null && worldObj.getTotalWorldTime() < logicHoldUntil;
    }

    /** Progress of an asynchronous order job driving the machine in front of this block. */
    public void setExternalTask(boolean working, String status, String message, long delivered, long target,
        long runsDone, long runsPlanned) {
        boolean changed = !externalActive || externalDelivered != delivered
            || externalTarget != target
            || externalRunsDone != runsDone
            || externalRunsPlanned != runsPlanned
            || !String.valueOf(status)
                .equals(externalStatus)
            || !String.valueOf(message)
                .equals(externalMessage);
        // Ownership stays true while an order job waits for a machine or works, so the window
        // shows progress and its Cancel button remains usable.
        externalActive = true;
        externalWorking = working;
        externalStatus = status == null ? "" : status;
        externalMessage = message == null ? "" : message;
        externalDelivered = delivered;
        externalTarget = target;
        externalRunsDone = runsDone;
        externalRunsPlanned = runsPlanned;
        if (changed) {
            syncRevision++;
            markDirty();
            if (working && !engine.isActive()) {
                setBlockActive(true);
            }
        }
    }

    /** Job-window detail for the active order: ETA, machine count and their names/places. */
    public void setExternalJob(long etaTicks, int stepMachines, String machineLines) {
        String lines = machineLines == null ? "" : machineLines;
        if (externalEtaTicks == etaTicks && externalStepMachines == stepMachines
            && externalMachineLines.equals(lines)) {
            return;
        }
        externalEtaTicks = etaTicks;
        externalStepMachines = Math.max(0, stepMachines);
        externalMachineLines = lines;
        syncRevision++;
        markDirty();
    }

    public void setExternalRecipe(TaughtRecipe recipe) {
        if (externalRecipe != recipe) {
            externalRecipe = recipe;
            syncRevision++;
        }
    }

    public long externalEtaTicks() {
        return externalEtaTicks;
    }

    public int externalStepMachines() {
        return externalStepMachines;
    }

    public String externalMachineLines() {
        return externalMachineLines == null ? "" : externalMachineLines;
    }

    public void clearExternalTask() {
        if (!externalActive && externalStatus.isEmpty()
            && externalMessage.isEmpty()
            && externalEtaTicks < 0L
            && externalStepMachines == 0
            && externalMachineLines.isEmpty()) {
            return;
        }
        externalActive = false;
        externalWorking = false;
        externalStatus = "";
        externalMessage = "";
        externalDelivered = 0L;
        externalTarget = 0L;
        externalRunsDone = 0L;
        externalRunsPlanned = 0L;
        externalEtaTicks = -1L;
        externalStepMachines = 0;
        externalMachineLines = "";
        externalRecipe = null;
        syncRevision++;
        markDirty();
        if (!engine.isActive()) {
            setBlockActive(false);
        }
    }

    /** True when at least one task ran since the last block-state reset. */
    public boolean worked() {
        return worked;
    }

    public int facing() {
        if (worldObj == null) {
            return ForgeDirection.NORTH.ordinal();
        }
        return BlockProcessingCalculator.facingOf(worldObj.getBlockMetadata(xCoord, yCoord, zCoord));
    }

    public int targetX() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return xCoord + direction.offsetX;
    }

    public int targetY() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return yCoord + direction.offsetY;
    }

    public int targetZ() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return zCoord + direction.offsetZ;
    }

    // ---------------------------------------------------------------------------------------------
    // Machine in front and network storage
    // ---------------------------------------------------------------------------------------------

    private final class NetworkStore implements ItemStore, FluidStore {

        private NetworkView view() {
            if (worldObj == null || worldObj.isRemote) {
                return null;
            }
            try {
                return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private NetworkView readyView() {
            NetworkView current = view();
            if (current == null) {
                return null;
            }
            current.keepFresh(TileEntityProcessingCalculator.this);
            if (current.isDiscovering() && !current.readMissing()) {
                return null;
            }
            return current;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            NetworkView current = readyView();
            if (current == null || fluid == null) {
                return 0L;
            }
            try {
                Long amount = new NetworkFluids(current, fluidStacks).list()
                    .get(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()));
                return amount == null ? 0L : amount.longValue();
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            NetworkView current = readyView();
            if (current == null || fluid == null || amount <= 0L) {
                return 0L;
            }
            try {
                return new NetworkFluids(current, fluidStacks)
                    .drain(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            NetworkView current = readyView();
            if (current == null || fluid == null || amount <= 0L) {
                return 0L;
            }
            try {
                return new NetworkFluids(current, fluidStacks)
                    .fill(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        @Override
        public Map<ItemKey, Long> list() {
            NetworkView current = readyView();
            return current == null ? Collections.<ItemKey, Long>emptyMap() : current.list();
        }

        @Override
        public long count(ItemKey key) {
            NetworkView current = readyView();
            return current == null || key == null ? 0L : current.count(key);
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            NetworkView current = readyView();
            return current == null ? input : current.insert(input, simulate);
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            NetworkView current = readyView();
            return current == null ? null : current.extract(key, amount, simulate);
        }
    }

    public String targetBlockName() {
        if (worldObj == null) {
            return "";
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        try {
            if (!worldObj.blockExists(xCoord, yCoord, zCoord) || !worldObj.blockExists(tx, ty, tz)) {
                return "";
            }
            Block block = worldObj.getBlock(tx, ty, tz);
            if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
                return "";
            }
            String name = Block.blockRegistry.getNameForObject(block);
            return name == null ? "" : name;
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Builds the adapter for the block in front, or null when there is no usable machine. */
    public MachineTarget machineInFront() {
        if (worldObj == null) {
            return null;
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        if (!worldObj.blockExists(xCoord, yCoord, zCoord) || !worldObj.blockExists(tx, ty, tz)) {
            return null;
        }
        try {
            Block block = worldObj.getBlock(tx, ty, tz);
            if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
                return null;
            }
            if (block == net.minecraft.init.Blocks.cauldron) {
                // Another look at the same calculator must see the same items.
                TileEntity here = worldObj.getTileEntity(xCoord, yCoord, zCoord);
                CauldronWash own = here instanceof TileEntityProcessingCalculator
                    ? ((TileEntityProcessingCalculator) here).wash
                    : wash;
                return new CauldronTarget(
                    own,
                    "calculator:" + xCoord + "," + yCoord + "," + zCoord + ":" + CauldronTarget.TYPE);
            }
            TileEntity tile = worldObj.getTileEntity(tx, ty, tz);
            if (tile == null) {
                return null;
            }
            String blockName = Block.blockRegistry.getNameForObject(block);
            int kind = MachineTargets.kindOf(block, worldObj.getBlockMetadata(tx, ty, tz), tile);
            if ("minecraft:lit_furnace".equals(blockName)) {
                // a furnace changes its block while it burns, but it is the same machine
                blockName = FurnaceMachineTarget.TYPE;
            }
            String id = "calculator:" + xCoord + "," + yCoord + "," + zCoord + ":" + blockName;
            MachineTarget target;
            if (tile instanceof TileEntityChest && block instanceof BlockChest) {
                IInventory inventory = chestContainer(tx, ty, tz, (TileEntityChest) tile, (BlockChest) block);
                int size = inventory.getSizeInventory();
                if (size < 2) {
                    return null;
                }
                int[] inputs = new int[size - 1];
                for (int i = 0; i < inputs.length; i++) {
                    inputs[i] = i;
                }
                String type = MachineTargets.typeFor(blockName, kind);
                target = new InventoryMachineTarget(
                    tile,
                    id,
                    type,
                    inventory,
                    inputs,
                    new int[0],
                    new int[] { size - 1 }).unrecognised();
            } else {
                ForgeDirection side = ForgeDirection.getOrientation(facing())
                    .getOpposite();
                target = MachineTargets.wrap(tile, id, blockName, kind, side);
            }
            if (target != null && manualPick()) {
                target.setTypeOverride(manualCategory() != null ? manualCategory() : manualMachine());
            }
            return applyRouting(target, tile);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private MachineTarget applyRouting(MachineTarget target, TileEntity tile) {
        if (target == null || !settings.routingModule() || !(target instanceof InventoryMachineTarget)) {
            return target;
        }
        InventoryMachineTarget routed = (InventoryMachineTarget) target;
        SideModes sides = settings.sides();
        if (sides.manual(SideModes.ITEMS)) {
            int[] inputFaces = faces(sides, SideModes.ITEMS, SideModes.IN);
            int[] outputFaces = faces(sides, SideModes.ITEMS, SideModes.OUT);
            int[] fuelFaces = new int[6];
            int fuelCount = 0;
            for (int face = 0; face < SideModes.FACES; face++) {
                if (sides.fuel(SideModes.ITEMS, face)) {
                    fuelFaces[fuelCount++] = face;
                }
            }
            int[] fuels = new int[fuelCount];
            System.arraycopy(fuelFaces, 0, fuels, 0, fuelCount);
            routed.routeItems(
                tile instanceof ISidedInventory ? (ISidedInventory) tile : null,
                inputFaces,
                outputFaces,
                fuels);
        }
        if (sides.manual(SideModes.FLUIDS)) {
            routed.routeFluids(
                faces(sides, SideModes.FLUIDS, SideModes.IN),
                faces(sides, SideModes.FLUIDS, SideModes.OUT));
        }
        return routed;
    }

    private static int[] faces(SideModes modes, int kind, int mode) {
        int[] result = new int[SideModes.FACES];
        int count = 0;
        for (int face = 0; face < SideModes.FACES; face++) {
            int current = modes.get(kind, face);
            if (mode == SideModes.IN && (current == SideModes.IN || current == SideModes.BOTH)
                || mode == SideModes.OUT && (current == SideModes.OUT || current == SideModes.BOTH)) {
                result[count++] = face;
            }
        }
        int[] trimmed = new int[count];
        System.arraycopy(result, 0, trimmed, 0, count);
        return trimmed;
    }

    private IInventory chestContainer(int tx, int ty, int tz, TileEntityChest chest, BlockChest block) {
        int type = block.field_149956_a;
        for (int[] offset : HORIZONTAL) {
            int nx = tx + offset[0];
            int nz = tz + offset[1];
            if (!worldObj.blockExists(nx, ty, nz)) {
                continue;
            }
            Block neighbour = worldObj.getBlock(nx, ty, nz);
            if (!(neighbour instanceof BlockChest) || ((BlockChest) neighbour).field_149956_a != type) {
                continue;
            }
            TileEntity otherTile = worldObj.getTileEntity(nx, ty, nz);
            if (!(otherTile instanceof TileEntityChest) || otherTile == chest) {
                continue;
            }
            TileEntityChest other = (TileEntityChest) otherTile;
            boolean otherFirst = offset[0] + offset[1] < 0;
            TileEntityChest first = otherFirst ? other : chest;
            TileEntityChest second = otherFirst ? chest : other;
            return new InventoryLargeChest("container.chestDouble", first, second);
        }
        return chest;
    }

    private List<ProcessingEngine.Offer> machinesForFront() {
        int x = targetX();
        int y = targetY();
        int z = targetZ();
        MachineTarget target = null;
        if (engine.worksElsewhere(x, y, z)) {
            // The block was turned while its task runs: the task ends where it began.
            int[] place = engine.machinePlace();
            x = place[0];
            y = place[1];
            z = place[2];
            if (worldObj != null && worldObj.blockExists(x, y, z)) {
                target = NetworkMachines.machineAt(worldObj, engine.boundMachineId(), xCoord, yCoord, zCoord, x, y, z);
            }
        } else {
            target = machineInFront();
        }
        if (target == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList(new ProcessingEngine.Offer(target, settings, redstonePowered()).at(x, y, z));
    }

    private List<MachineTarget> presentMachines() {
        List<ProcessingEngine.Offer> offers = machinesForFront();
        if (offers.isEmpty()) {
            return Collections.emptyList();
        }
        List<MachineTarget> present = new ArrayList<MachineTarget>(offers.size());
        for (ProcessingEngine.Offer offer : offers) {
            if (offer != null && offer.target != null) {
                present.add(offer.target);
            }
        }
        return present;
    }

    public String targetMachineType() {
        if (manualPick()) {
            if (manualCategory() != null) {
                return manualCategory();
            }
            if (manualMachine() != null) {
                return manualMachine();
            }
        }
        MachineTarget target = machineInFront();
        if (target == null) {
            return "";
        }
        try {
            String type = target.machineType();
            return type == null ? "" : type;
        } catch (Throwable ignored) {
            return "";
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Task control
    // ---------------------------------------------------------------------------------------------

    /**
     * Starts the recipe in {@code slot} for {@code amount} net items (amount &lt;= 0 uses the batch
     * setting). Returns true only when the engine accepted the recipe.
     */
    public boolean startRecipe(int slot, long amount) {
        if (engine.isActive() || externalActive) {
            return false;
        }
        TaughtRecipe recipe = book.get(slot);
        if (recipe == null || slot >= RecipeBook.slotsFor(tier)) {
            return false;
        }
        if (amount <= 0L) {
            amount = Math.max(1, settings.batchMultiplier());
        }
        engine.setPresentMachines(presentMachines());
        engine.reset();
        engine.applySettings(settings);
        engine.setRedstonePowered(redstonePowered());
        activeSlot = slot;
        MachineTarget target = machineInFront();
        String refusal = refusalFor(target, recipe);
        if (refusal != null) {
            engine.fail(refusal);
            engineCooldown = 0;
            worked = true;
            syncRevision++;
            markDirty();
            return false;
        }
        boolean started = engine.start(recipe, amount);
        engineCooldown = 0;
        worked = started || engine.status() != ProcessingEngine.Status.IDLE;
        if (started) {
            setBlockActive(true);
        }
        syncRevision++;
        markDirty();
        return started;
    }

    private static String refusalFor(MachineTarget target, TaughtRecipe recipe) {
        if (target == null) {
            return null;
        }
        try {
            String reason = target.refusal(recipe);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public boolean cancelTask() {
        boolean changed = engine.cancel();
        if (changed) {
            syncRevision++;
            wake();
            markDirty();
        }
        return changed;
    }

    public boolean forgetRecipe(int slot) {
        if (!book.remove(tier, slot)) {
            return false;
        }
        if (activeSlot == slot && !engine.isActive()) {
            activeSlot = -1;
        }
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public void markRecipesChanged() {
        syncRevision++;
        wake();
        markDirty();
    }

    public boolean patternModule() {
        return settings.patternModule();
    }

    public boolean installModule(int bit) {
        if (!settings.installModule(bit)) {
            return false;
        }
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public boolean removeModule(int bit) {
        if (!settings.removeModule(bit)) {
            return false;
        }
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public boolean customOnly() {
        return patternModule() && !settings.alsoJei() && book.hasUsable(tier);
    }

    /**
     * Validates and stores one own recipe from a client payload (or deletes it when the tag is
     * empty). Requires the Custom Pattern Module.
     */
    public boolean saveCustomRecipe(int slot, NBTTagCompound tag) {
        if (!patternModule() || !CustomRecipeValidator.validSlot(tier, slot)) {
            return false;
        }
        if (tag == null || tag.hasNoTags()) {
            if (!book.remove(tier, slot)) {
                return false;
            }
            syncRevision++;
            wake();
            markDirty();
            return true;
        }
        TaughtRecipe recipe = CustomRecipeValidator.sanitize(tag, tier, slot, targetMachineType());
        if (recipe == null) {
            return false;
        }
        book.set(tier, slot, recipe);
        syncRevision++;
        wake();
        markDirty();
        return true;
    }

    public void markSettingsChanged() {
        syncRevision++;
        wake();
        markDirty();
    }

    public void wake() {
        engineCooldown = 0;
        fuelCooldown = 0;
        idleCooldown = 0;
    }

    private void setBlockActive(boolean active) {
        if (worldObj != null && !worldObj.isRemote) {
            BlockProcessingCalculator.setActive(worldObj, xCoord, yCoord, zCoord, active);
        }
    }

    private int cooldownTicks() {
        if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
            return 1;
        }
        int ticks = tier.ticksPerOperation();
        double jobSpeed = JobAccelerators.jobSpeed(networkStore.view());
        return JobAccelerators.processingCooldown(ticks, jobSpeed);
    }

    /** The Supply Module works whether an order runs or not, as in the original. */
    private void tickWash() {
        if (wash.isEmpty() || !worldObj.blockExists(targetX(), targetY(), targetZ())) {
            return;
        }
        try {
            CauldronWash.Basin basin = new CauldronWash.Basin() {

                @Override
                public int level() {
                    return worldObj.getBlock(targetX(), targetY(), targetZ()) == net.minecraft.init.Blocks.cauldron
                        ? worldObj.getBlockMetadata(targetX(), targetY(), targetZ()) & 3
                        : -1;
                }

                @Override
                public void setLevel(int level) {
                    worldObj.setBlockMetadataWithNotify(targetX(), targetY(), targetZ(), level, 3);
                }

                @Override
                public boolean takeWater() {
                    FluidKey water = FluidKey.of(net.minecraftforge.fluids.FluidRegistry.WATER, null);
                    long all = CauldronWash.WATER_PER_LEVEL;
                    return networkStore.drain(water, all, true) >= all && networkStore.drain(water, all, false) > 0L;
                }
            };
            if (basin.level() < 0) {
                emptyWash();
            } else if (wash.tick(basin, MachineRecipeCatalog.taughtRecipesFor(CauldronTarget.TYPE))) {
                markDirty();
            }
        } catch (RuntimeException | LinkageError e) {
            SccLog.warning(SccLog.Part.PROCESSING, "A cauldron could not wash", e);
        }
    }

    /** The cauldron is gone: what lay in it goes home, and what the network does not take stays for now. */
    private void emptyWash() {
        for (int slot = 0; slot < wash.getSizeInventory(); slot++) {
            ItemStack there = wash.getStackInSlot(slot);
            if (there != null) {
                wash.setInventorySlotContents(slot, networkStore.insert(there.copy(), false));
                markDirty();
            }
        }
    }

    private void tickSupply() {
        if (!settings.supplyModule()) {
            supplyTarget = null;
            return;
        }
        try {
            if (settings.fuelEnergy()) {
                long rate = tier.energyPerTick();
                ProcessingFuel.topUpEnergy(machineEnergy(), networkEnergy, rate <= 0L ? Integer.MAX_VALUE : rate);
            }
            if (fuelWaiting > 0) {
                fuelWaiting--;
            }
            NetworkBuilder.tick();
            if (fuelCooldown-- > 0) {
                return;
            }
            fuelCooldown = 20;
            MachineTarget front = settings.fuelItem() == null && settings.fuelFluid() == null ? null : machineInFront();
            if (front == null) {
                return;
            }
            if (settings.fuelFluid() != null) {
                ProcessingFuel.topUpFluid(front, networkStore, settings.fuelFluid(), settings.fuelFluidKeep());
            } else {
                supplyItem(front, settings.fuelItem());
            }
        } catch (RuntimeException e) {
            SccLog.warning(SccLog.Part.PROCESSING, "The Supply Module could not supply a machine", e);
            fuelCooldown = 200;
        } catch (LinkageError e) {
            SccLog.warning(SccLog.Part.PROCESSING, "The Supply Module could not supply a machine", e);
            fuelCooldown = 200;
        }
    }

    private void supplyItem(MachineTarget front, ItemKey fuel) {
        int missing = ProcessingFuel.missing(front, fuel, settings.fuelKeep());
        NetworkView view = networkStore.view();
        if (view == null || view.isDiscovering() && !view.readMissing()) {
            return;
        }
        // What a running order has set aside is not burnt.
        Long free = missing <= 0 ? null
            : OrderReservations.stockForPlanning(worldObj, view, view.list())
                .get(fuel);
        int moved = ProcessingFuel
            .topUpItem(front, networkStore, fuel, settings.fuelKeep(), free == null ? 0L : free.longValue());
        if (moved > 0 || missing <= 0 || fuelWaiting > 0) {
            return;
        }
        fuelWaiting = 600;
        if (!ProcessingOrders.activeTargets(worldObj, WorldOrderHost.networkKeyOf(view))
            .containsKey(fuel)) {
            NetworkBuilder
                .build(worldObj, view, xCoord, yCoord, zCoord, fuel, missing, "supply", new NetworkBuilder.Built() {

                    @Override
                    public void built(boolean started) {}
                });
        }
    }

    /** Energy side of the machine in front, or null; looked up again only when the machine is another one. */
    private EnergyEndpoint machineEnergy() {
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        TileEntity tile = worldObj.blockExists(tx, ty, tz) ? worldObj.getTileEntity(tx, ty, tz) : null;
        if (tile == null || tile.isInvalid()) {
            supplyTarget = null;
            return null;
        }
        if (supplyTarget != tile || worldObj.getTotalWorldTime() % 100L == 0L) {
            supplyTarget = tile;
            DistributorEndpointFactory.Probe probe = DistributorEndpointFactory.probe(
                tile,
                Block.blockRegistry.getNameForObject(worldObj.getBlock(tx, ty, tz)),
                worldObj.getBlockMetadata(tx, ty, tz),
                "supply:" + tx + "," + ty + "," + tz);
            supplyEnergy = probe == null || !probe.info.canReceive ? null : probe.endpoint;
        }
        if (supplyEnergy instanceof TickAwareEndpoint) {
            ((TickAwareEndpoint) supplyEnergy).beginTick();
        }
        return supplyEnergy;
    }

    /** The energy of the whole network, as the Stellar Distributor uses it. */
    private final class NetworkEnergy implements EnergyEndpoint {

        @Override
        public String id() {
            return "supply:network";
        }

        @Override
        public Kind kind() {
            return Kind.BATTERY;
        }

        @Override
        public long stored() {
            return SkyPower.available(worldObj, xCoord, yCoord, zCoord);
        }

        @Override
        public long capacity() {
            return Long.MAX_VALUE;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            return simulate ? amount
                : SkyPower.giveBack(
                    worldObj,
                    xCoord,
                    yCoord,
                    zCoord,
                    amount,
                    io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
        }

        @Override
        public long extract(long amount, boolean simulate) {
            return SkyPower
                .draw(
                    worldObj,
                    xCoord,
                    yCoord,
                    zCoord,
                    amount,
                    simulate,
                    io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES)
                .drawn();
        }
    }

    private void writeSupply(NBTTagCompound tag, MachineTarget front) {
        if (!settings.supplyModule()) {
            return;
        }
        if (front != null) {
            tag.setInteger(
                "fuelInside",
                settings.fuelFluid() == null ? front.hasFuelSlot() ? front.countFuelItems() : -1
                    : front.countFluid(settings.fuelFluid()));
        }
        EnergyEndpoint energy = machineEnergy();
        if (energy != null) {
            tag.setLong("feInside", energy.stored());
            tag.setLong("feRoom", energy.capacity());
        }
    }

    private boolean isShedByNetwork() {
        io.github.miguelsilvaporto.sccport.storage.NetworkView view = io.github.miguelsilvaporto.sccport.storage.NetworkCache
            .peek(worldObj, xCoord, yCoord, zCoord);
        return view != null && view.isShed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        tickStation();
        tickSupply();
        tickWash();
        boolean shed = isShedByNetwork();
        boolean engineActive = engine.isActive();
        if (!engineActive && !externalActive) {
            chrononStarved = false;
            if (shed) {
                returnWaiting();
            } else {
                tickIdle();
            }
            return;
        }
        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (!(block instanceof BlockProcessingCalculator)) {
            return;
        }
        SccTier blockTier = ((BlockProcessingCalculator) block).tier();
        if (blockTier != null && blockTier != tier) {
            setTier(blockTier);
        }
        tickDilation();
        // A cancelled task still brings its items home.
        if (shed && !(engineActive && engine.isStopping())) {
            return;
        }
        if (!engineActive) {
            if (!externalWorking) {
                // The order may be waiting because of what lies in the machine.
                tickIdle();
            }
            return;
        }
        if (engineCooldown > 0) {
            engineCooldown--;
            return;
        }
        engineCooldown = Math.max(0, cooldownTicks() - 1);
        engine.applySettings(settings);
        engine.setRedstonePowered(redstonePowered());
        engine.setLogicPaused(logicPaused());
        try {
            // Its own chunk is loaded (the tile ticks); if the machine's chunk is unloaded,
            // leave the engine untouched and resume when that chunk comes back.
            if (!worldObj.blockExists(targetX(), targetY(), targetZ())) {
                return;
            }
            engine.tickOffers(machinesForFront());
        } catch (Throwable ignored) {
            // a foreign machine must never stop the server tick
        }
        boolean progressChanged = engine.runsDone() != lastRunsDone || engine.status() != lastStatus
            || !String.valueOf(engine.message())
                .equals(lastMessage);
        lastRunsDone = engine.runsDone();
        lastStatus = engine.status();
        lastMessage = engine.message();
        if (!engine.isActive()) {
            worked = true;
            setBlockActive(false);
            syncRevision++;
            markDirty();
            // make sure the finished/cancelled block state keeps its active flag correct
            syncActiveState();
        } else {
            setBlockActive(true);
            if (progressChanged) {
                syncRevision++;
                markDirty();
            }
        }
    }

    /** While the machines are switched off, what could not be stored still goes home as soon as there is room. */
    private void returnWaiting() {
        if (!engine.pendingReturns()) {
            return;
        }
        if (idleCooldown > 0) {
            idleCooldown--;
            return;
        }
        idleCooldown = 19;
        try {
            if (engine.flushPending()) {
                markDirty();
            }
        } catch (Throwable ignored) {
            // a foreign storage must never break the idle tick
        }
    }

    private void tickIdle() {
        boolean waiting = engine.pendingReturns();
        if (!settings.autoPull() && !settings.autoDrain() && !waiting) {
            return;
        }
        if (idleCooldown > 0) {
            idleCooldown--;
            return;
        }
        idleCooldown = 19;
        try {
            if (waiting && engine.flushPending()) {
                markDirty();
            }
            if (!worldObj.blockExists(targetX(), targetY(), targetZ())
                || heldByAnother(targetX(), targetY(), targetZ())) {
                return;
            }
            engine.applySettings(settings);
            List<ProcessingEngine.Offer> machines = machinesForFront();
            if (machines.isEmpty()) {
                return;
            }
            engine.tickOffers(machines);
        } catch (Throwable ignored) {
            // a foreign machine must never break the idle tick
        }
    }

    /**
     * True while a task or an order still has its work in the machine in front. Claims only live in memory, so
     * after a restart this looks at the saved tasks themselves. A neighbour that is not loaded may have one.
     */
    private boolean heldByAnother(int tx, int ty, int tz) {
        for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
            int x = tx + direction.offsetX;
            int y = ty + direction.offsetY;
            int z = tz + direction.offsetZ;
            if (x == xCoord && y == yCoord && z == zCoord || y < 0 || y > 255) {
                continue;
            }
            if (!worldObj.blockExists(x, y, z)) {
                return true;
            }
            TileEntity tile = worldObj.getTileEntity(x, y, z);
            if (tile instanceof TileEntityProcessingCalculator) {
                TileEntityProcessingCalculator other = (TileEntityProcessingCalculator) tile;
                if (!other.engine.reservedMachineId()
                    .isEmpty() && other.faces(tx, ty, tz)) {
                    return true;
                }
            }
        }
        return ProcessingOrders.holdsMachine(worldObj, tx, ty, tz);
    }

    public boolean faces(int x, int y, int z) {
        return targetX() == x && targetY() == y && targetZ() == z;
    }

    private void syncActiveState() {
        if (worldObj != null && !worldObj.isRemote) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockProcessingCalculator) {
                BlockProcessingCalculator.setActive(worldObj, xCoord, yCoord, zCoord, engine.isActive());
                worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            }
        }
    }

    /** Called by the block before it is removed: cancel and return what can be returned now. */
    public void onBroken() {
        for (int slot = 0; slot < wash.getSizeInventory(); slot++) {
            ItemStack there = wash.getStackInSlot(slot);
            wash.setInventorySlotContents(slot, null);
            if (there != null && worldObj != null && !worldObj.isRemote && !WrenchDrops.record(there)) {
                worldObj
                    .spawnEntityInWorld(new EntityItem(worldObj, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, there));
            }
        }
        if (!engine.isActive() && !engine.pendingReturns()) {
            return;
        }
        engine.cancel();
        List<ProcessingEngine.Offer> machines = machinesForFront();
        for (int i = 0; i < 64 && engine.isActive(); i++) {
            try {
                engine.tickOffers(machines);
            } catch (Throwable ignored) {
                break;
            }
        }
        if (engine.pendingReturns()) {
            engine.flushPending();
        }
        if (engine.pendingReturns() && worldObj != null && !worldObj.isRemote) {
            Map<ItemKey, Long> remaining = engine.pendingItems();
            for (Map.Entry<ItemKey, Long> entry : remaining.entrySet()) {
                long count = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                while (count > 0L) {
                    int chunk = (int) Math.min(64L, count);
                    ItemStack stack = entry.getKey()
                        .toStack(chunk);
                    count -= chunk;
                    if (WrenchDrops.record(stack)) {
                        continue;
                    }
                    worldObj.spawnEntityInWorld(
                        new EntityItem(worldObj, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, stack));
                }
            }
            engine.clearPendingReturns();
            flushPendingFluidsToAdjacent();
            if (engine.pendingFluidItems()
                .isEmpty()) {
                engine.clearPendingFluidReturns();
            }
        }
        syncRevision++;
    }

    private void flushPendingFluidsToAdjacent() {
        if (engine.pendingFluidItems()
            .isEmpty() || worldObj == null
            || worldObj.isRemote) {
            return;
        }
        FluidStore sink = new FluidStore() {

            @Override
            public long getAmount(FluidKey fluid) {
                return 0L;
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                return 0L;
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                if (fluid == null || amount <= 0L) {
                    return 0L;
                }
                long remaining = amount;
                for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                    if (remaining <= 0L) {
                        break;
                    }
                    int nx = xCoord + direction.offsetX;
                    int ny = yCoord + direction.offsetY;
                    int nz = zCoord + direction.offsetZ;
                    if (!worldObj.blockExists(nx, ny, nz)) {
                        continue;
                    }
                    net.minecraft.tileentity.TileEntity tile = worldObj.getTileEntity(nx, ny, nz);
                    if (!(tile instanceof net.minecraftforge.fluids.IFluidHandler)) {
                        continue;
                    }
                    net.minecraftforge.fluids.IFluidHandler handler = (net.minecraftforge.fluids.IFluidHandler) tile;
                    ForgeDirection from = direction.getOpposite();
                    while (remaining > 0L) {
                        int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
                        net.minecraftforge.fluids.FluidStack offer = fluid.toFluidStack(chunk);
                        int filled;
                        try {
                            filled = handler.fill(from, offer, !simulate);
                        } catch (Throwable ignored) {
                            filled = 0;
                        }
                        if (filled <= 0) {
                            break;
                        }
                        remaining -= Math.min(remaining, (long) filled);
                    }
                }
                return Math.max(0L, amount - remaining);
            }
        };
        engine.flushPendingFluidsTo(sink);
    }

    // ---------------------------------------------------------------------------------------------
    // NBT and window sync
    // ---------------------------------------------------------------------------------------------

    /** Writes settings and all 30 recipe slots; used for tile NBT, item drops and upgrades. */
    public NBTTagCompound captureState() {
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound settingsTag = new NBTTagCompound();
        settings.writeToNBT(settingsTag);
        tag.setTag("settings", settingsTag);
        book.writeToNBT(tag);
        NBTTagList portTags = new NBTTagList();
        for (CustomPort port : ports) {
            portTags.appendTag(port.writeToNBT());
        }
        // Left out while empty: a calculator nobody changed must stack with a new one.
        if (portTags.tagCount() > 0) {
            tag.setTag("ports", portTags);
        }
        if (dilation != 0) {
            tag.setInteger("dilation", dilation);
        }
        if (chrononCredit != 0) {
            tag.setInteger("chrononCredit", chrononCredit);
        }
        if (manualMachine != null) {
            tag.setString("manualMachine", manualMachine);
        }
        if (manualCategory != null) {
            tag.setString("manualCategory", manualCategory);
        }
        if (!station.isEmpty()) {
            tag.setTag("station", station.writeToNBT());
        }
        tag.setInteger("activeSlot", activeSlot);
        return tag;
    }

    /**
     * State of the item a broken calculator drops. Its items lie on the ground by then, so only fluid that found no
     * tank travels inside. Never used while the block still stands: an explosion asks for the drops first.
     */
    public NBTTagCompound captureDropState() {
        NBTTagCompound tag = captureState();
        Map<FluidKey, Long> fluids = engine.pendingFluidItems();
        if (!fluids.isEmpty()) {
            tag.setTag("keptFluids", RecipeNbt.writeFluidMap(fluids));
        }
        return tag;
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (settings.isDefault() && activeSlot < 0
            && book.allStored()
                .isEmpty()
            && book.pendingCount() == 0) {
            return null;
        }
        return captureState();
    }

    @Override
    public void applySettings(NBTTagCompound tag) {
        applyState(tag);
    }

    @Override
    public void writeSettingsToItem(ItemStack stack) {
        NBTTagCompound tag = captureSettings();
        stack.setTagCompound(tag == null ? null : (NBTTagCompound) tag.copy());
    }

    @Override
    public NBTTagCompound settingsFromItem(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root.hasKey("settings", 10) || root.hasKey("recipes", 9) || root.hasKey("activeSlot")) {
            return (NBTTagCompound) root.copy();
        }
        return BlockSettings.settingsOfItem(stack);
    }

    /** Reads settings and recipes from a captured state (tile NBT or item stack). */
    public void applyState(NBTTagCompound tag) {
        if (tag == null) {
            settings.reset();
            book.clear();
            activeSlot = -1;
            return;
        }
        if (tag.hasKey("settings", 10)) {
            settings.readFromNBT(tag.getCompoundTag("settings"));
        } else {
            settings.readFromNBT(null);
        }
        if (tag.hasKey("recipes", 9)) {
            book.readFromNBT(tag);
        } else {
            book.clear();
        }
        ports.clear();
        NBTTagList portTags = tag.getTagList("ports", 10);
        for (int i = 0; i < portTags.tagCount() && ports.size() < 16; i++) {
            CustomPort port = CustomPort.readFromNBT(portTags.getCompoundTagAt(i));
            if (port != null) {
                ports.add(port);
            }
        }
        dilation = ProcessingDilation.clamp(tag.getInteger("dilation"));
        chrononCredit = Math.max(0, tag.getInteger("chrononCredit"));
        chrononStarved = false;
        chrononRetry = 0;
        manualMachine = tag.hasKey("manualMachine") ? tag.getString("manualMachine") : null;
        manualCategory = tag.hasKey("manualCategory") ? tag.getString("manualCategory") : null;
        if (manualMachine != null && manualMachine.isEmpty()) {
            manualMachine = null;
        }
        if (manualCategory != null && manualCategory.isEmpty()) {
            manualCategory = null;
        }
        station = tag.hasKey("station", 10) ? TableStation.readFromNBT(tag.getCompoundTag("station"))
            : new TableStation();
        activeSlot = tag.hasKey("activeSlot") ? tag.getInteger("activeSlot") : -1;
        if (tag.hasKey("keptFluids", 10)) {
            for (Map.Entry<FluidKey, Long> kept : RecipeNbt.readFluidMap(tag.getCompoundTag("keptFluids"))
                .entrySet()) {
                engine.setPendingFluidReturn(
                    kept.getKey(),
                    kept.getValue()
                        .longValue());
            }
        }
        syncRevision++;
        markDirty();
    }

    public void readSettingsFromStack(ItemStack stack) {
        applyState(stack == null || !stack.hasTagCompound() ? null : stack.getTagCompound());
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagCompound state = captureState();
        tag.setTag("settings", state.getCompoundTag("settings"));
        if (state.hasKey("recipes", 9)) {
            tag.setTag("recipes", state.getTag("recipes"));
        }
        tag.setInteger("activeSlot", activeSlot);
        if (!wash.isEmpty()) {
            NBTTagCompound washing = new NBTTagCompound();
            wash.writeToNBT(washing);
            tag.setTag("wash", washing);
        }
        if (engine.isActive() || engine.recipe() != null
            || engine.pendingReturns()
            || engine.hasFlowState()
            || engine.foreignReport() != null && !engine.foreignReport()
                .isEmpty()) {
            tag.setTag("engine", engine.writeToNBT());
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        applyState(tag);
        if (tag != null) {
            wash.readFromNBT(tag.getCompoundTag("wash"));
        }
        if (tag != null && tag.hasKey("engine", 10)) {
            engine.readFromNBT(tag.getCompoundTag("engine"));
            if (engine.isActive()) {
                worked = true;
            }
            syncRevision++;
        }
    }

    /** Server-to-window snapshot: settings, tier, machine, visible recipes and task progress. */
    public NBTTagCompound syncTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("tier", tier.id());
        tag.setInteger("facing", facing());
        tag.setString("targetBlock", targetBlockName());
        String machineType = targetMachineType();
        tag.setString("machineType", machineType == null ? "" : machineType);
        tag.setInteger("dilation", dilation);
        tag.setBoolean("chrononStarved", chrononStarved);
        tag.setInteger("chrononCost", shownChrononCost);
        tag.setString("manualMachine", manualMachine == null ? "" : manualMachine);
        tag.setString("manualCategory", manualCategory == null ? "" : manualCategory);
        tag.setInteger("stationKind", stationKind());
        if (station != null) {
            tag.setTag("station", station.writeToNBT());
        }
        MachineTarget front = machineInFront();
        writeSupply(tag, front);
        if (front instanceof StructuredTarget) {
            StructuredTarget structured = (StructuredTarget) front;
            String structureBlock = structured.structureBlockName();
            String structureState = structured.structureStateKey();
            tag.setString("structureBlock", structureBlock == null ? "" : structureBlock);
            tag.setString("structureState", structureState == null ? "" : structureState);
            NBTTagList parts = new NBTTagList();
            List<StructuredTarget.StructureLine> lines = structured.structureLines();
            if (lines != null) {
                for (StructuredTarget.StructureLine line : lines) {
                    if (line == null || line.role == null) {
                        continue;
                    }
                    NBTTagCompound single = new NBTTagCompound();
                    single.setString("role", line.role.id());
                    single.setInteger("number", line.number);
                    single.setInteger("x", line.x);
                    single.setInteger("y", line.y);
                    single.setInteger("z", line.z);
                    single.setBoolean("usable", line.usable);
                    single.setBoolean("me", line.me);
                    single.setBoolean("voided", line.voided);
                    single.setBoolean("crafting", line.crafting);
                    parts.appendTag(single);
                }
            }
            tag.setTag("structureParts", parts);
        } else {
            tag.setString("structureBlock", "");
            tag.setString("structureState", "");
            tag.setTag("structureParts", new NBTTagList());
        }
        NBTTagCompound settingsTag = new NBTTagCompound();
        settings.writeToNBT(settingsTag);
        tag.setTag("settings", settingsTag);
        // Visible recipes only: a lower tier never shows recipes it cannot use.
        int limit = RecipeBook.slotsFor(tier);
        RecipeBook visible = new RecipeBook();
        for (int slot = 0; slot < limit; slot++) {
            TaughtRecipe recipe = book.get(slot);
            if (recipe != null) {
                visible.set(SccTier.SINGULARITY, slot, recipe);
            }
        }
        NBTTagCompound visibleTag = new NBTTagCompound();
        visible.writeToNBT(visibleTag);
        tag.setTag("recipes", visibleTag.getTagList("recipes", 10));
        NBTTagList portTags = new NBTTagList();
        for (CustomPort port : ports) {
            portTags.appendTag(port.writeToNBT());
        }
        tag.setTag("ports", portTags);
        boolean external = externalActive && !engine.isActive();
        tag.setInteger("activeSlot", external ? -1 : activeSlot);
        tag.setBoolean("working", isWorking());
        TaughtRecipe making = external ? externalRecipe : engine.isActive() ? engine.recipe() : null;
        if (making != null) {
            // Only what the window draws: the product and the first few things that go in.
            tag.setTag("making", RecipeNbt.writeKey(making.output()));
            NBTTagList going = new NBTTagList();
            for (int i = 0; i < Math.min(
                6,
                making.ingredients()
                    .size()); i++) {
                going.appendTag(
                    RecipeNbt.writeKey(
                        making.ingredients()
                            .get(i)
                            .item()));
            }
            tag.setTag("goingIn", going);
        }
        if (external) {
            tag.setString("status", externalStatus);
            tag.setString("message", externalMessage);
            tag.setLong("target", externalTarget);
            tag.setLong("delivered", externalDelivered);
            tag.setLong("runsPlanned", externalRunsPlanned);
            tag.setLong("runsDone", externalRunsDone);
            tag.setLong("etaTicks", externalEtaTicks);
            tag.setInteger("stepMachines", externalStepMachines);
            tag.setString("machineLines", externalMachineLines);
            tag.setString("recipeId", "");
            tag.setString("problemItem", "");
        } else {
            tag.setString(
                "status",
                engine.status()
                    .name());
            String message = engine.message();
            tag.setString("message", message == null ? "" : message);
            tag.setString(
                "problemItem",
                engine.problemItem() == null ? ""
                    : engine.problemItem()
                        .toString());
            tag.setLong("target", engine.targetAmount());
            tag.setLong("delivered", engine.delivered());
            tag.setLong("runsPlanned", engine.runsPlanned());
            tag.setLong("runsDone", engine.runsDone());
            tag.setString(
                "recipeId",
                engine.recipe() == null ? ""
                    : engine.recipe()
                        .id());
        }
        tag.setInteger("revision", syncRevision);
        return tag;
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        tag.setInteger("syncRevision", syncRevision);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt == null) {
            return;
        }
        NBTTagCompound tag = pkt.func_148857_g();
        if (tag != null) {
            readFromNBT(tag);
            if (worldObj != null && worldObj.isRemote) {
                worldObj.markBlockRangeForRenderUpdate(
                    xCoord - 1,
                    yCoord - 1,
                    zCoord - 1,
                    xCoord + 1,
                    yCoord + 1,
                    zCoord + 1);
            }
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj == null) {
            return;
        }
        if (!worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
        // While its chunk is loading the block may not be asked for; updateEntity learns the tier then.
        if (worldObj.blockExists(xCoord, yCoord, zCoord)) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockProcessingCalculator) {
                setTier(((BlockProcessingCalculator) block).tier());
            }
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
