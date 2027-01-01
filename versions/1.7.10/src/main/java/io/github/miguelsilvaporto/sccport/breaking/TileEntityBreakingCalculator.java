/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity of the Breaking Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/BreakingCalculatorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.crafter.CrafterPower;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The server block entity of one Breaking Calculator. */
public class TileEntityBreakingCalculator extends TileEntity implements IInventory, BlockSettingsHost {

    public static final int FILTER_SLOTS = BreakingFilters.SLOTS;
    public static final int GLOW_TICKS = 25;
    private static final int PLAN_TTL = 20;
    private static final int ENCHANT_FORTUNE = 35;

    private BreakingGrade grade;
    private final boolean constructedWithTier;

    private ItemStack tool;
    private final String[] filters = new String[FILTER_SLOTS];
    private final int[] tagTurn = new int[FILTER_SLOTS];

    private String status = "";
    private String refusal = "";
    private String refusalDetail = "";
    private int redstone;
    private boolean keepTool = true;
    private boolean overdriveOn;
    private int odStep;
    private int odTimer;
    private int odCredit;
    private boolean odStarved;
    private int odGrace;
    private int odRetry;
    private transient double odAcc;

    /** How long one tick may work; a test makes it shorter. */
    transient long workNanosBudget = 10_000_000L;
    private int cooldown;
    private int next;
    private long broken;
    private transient int carryBlocks;
    private transient long lastWorkedAt = Long.MIN_VALUE;
    private transient int glow;
    private transient boolean active;
    private int syncRevision;

    private transient List<List<ItemKey>> planCache;
    private transient long planAt = Long.MIN_VALUE;

    public TileEntityBreakingCalculator() {
        this.grade = BreakingGrade.BASIC;
        this.constructedWithTier = false;
    }

    public TileEntityBreakingCalculator(BreakingGrade grade) {
        this.grade = grade == null ? BreakingGrade.BASIC : grade;
        this.constructedWithTier = true;
    }

    public TileEntityBreakingCalculator(SccTier tier) {
        this(BreakingGrade.of(tier));
    }

    public BreakingGrade grade() {
        return grade;
    }

    public SccTier tier() {
        return grade.tier();
    }

    public int syncRevision() {
        return syncRevision;
    }

    public int bonusFortune() {
        return grade.bonusFortune();
    }

    public int blocksPerOperation() {
        return grade.configuredBlocks();
    }

    public boolean toolWears() {
        return BreakingToolWear.toolWears(grade);
    }

    public long brokenSinceLoad() {
        return broken;
    }

    /** Blocks left over from a pass that reached its time budget; they run on the next tick. */
    public int pendingBlocks() {
        return carryBlocks;
    }

    public String status() {
        return status == null ? "" : status;
    }

    public String refusal() {
        return refusal == null ? "" : refusal;
    }

    public String refusalDetail() {
        return refusalDetail == null ? "" : refusalDetail;
    }

    public int redstone() {
        return redstone;
    }

    public void setRedstone(int mode) {
        this.redstone = Math.floorMod(mode, 3);
        this.status = "";
        this.touch();
    }

    public void setRedstoneLocal(int mode) {
        this.redstone = Math.floorMod(mode, 3);
    }

    public boolean keepTool() {
        return keepTool;
    }

    public void setKeepTool(boolean value) {
        this.keepTool = value;
        this.status = "";
        this.touch();
    }

    public void setKeepToolLocal(boolean value) {
        this.keepTool = value;
    }

    public boolean overdriveOn() {
        return overdriveOn;
    }

    public void setOverdriveOn(boolean value) {
        this.overdriveOn = value;
        if (!value) {
            this.odStep = 0;
            this.odTimer = 0;
            this.odStarved = false;
        }
        this.touch();
    }

    public void setOverdriveOnLocal(boolean value) {
        this.overdriveOn = value;
        if (!value) {
            this.odStep = 0;
        }
    }

    public int overdriveStep() {
        return BreakingOverdrive.available(grade) && overdriveOn ? odStep : 0;
    }

    public boolean overdriveStarved() {
        return odStarved;
    }

    public double currentRate() {
        return BreakingOverdrive.rate(grade, overdriveStep());
    }

    public int currentChrononCost() {
        return BreakingOverdrive.cost(overdriveStep());
    }

    public boolean overdriveVisible() {
        return BreakingOverdrive.available(grade) && BreakingChronon.obtainable();
    }

    public boolean cycleRedstone() {
        setRedstone((redstone + 1) % 3);
        return true;
    }

    public boolean toggleKeepTool() {
        setKeepTool(!keepTool);
        return true;
    }

    /** Server action gate: hidden while Chronon has no obtainable source. */
    public boolean toggleOverdrive() {
        if (!overdriveVisible()) {
            return false;
        }
        setOverdriveOn(!overdriveOn);
        return true;
    }

    public ItemStack tool() {
        return tool;
    }

    // -----------------------------------------------------------------------------------------
    // IInventory (one tool slot, stack limit 1)
    // -----------------------------------------------------------------------------------------

    @Override
    public int getSizeInventory() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 ? tool : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (slot != 0 || tool == null || amount <= 0) {
            return null;
        }
        ItemStack taken = tool.copy();
        taken.stackSize = 1;
        tool = null;
        this.touch();
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot != 0) {
            return;
        }
        ItemStack copy = stack == null ? null : stack.copy();
        if (copy != null) {
            copy.stackSize = 1;
        }
        this.tool = copy;
        this.wake();
        this.touch();
    }

    private void setToolInternal(ItemStack stack) {
        if (stack == null) {
            this.tool = null;
        } else {
            ItemStack copy = stack.copy();
            copy.stackSize = 1;
            this.tool = copy;
        }
        this.touch();
    }

    @Override
    public String getInventoryName() {
        return "container.breaking_calculator";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == 0 && stack != null && stack.getItem() != null;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return player != null && worldObj != null
            && worldObj.blockExists(xCoord, yCoord, zCoord)
            && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    // -----------------------------------------------------------------------------------------
    // Filters and plan
    // -----------------------------------------------------------------------------------------

    public String filterEntry(int slot) {
        return slot >= 0 && slot < FILTER_SLOTS ? filters[slot] : null;
    }

    public String[] filtersCopy() {
        return filters.clone();
    }

    public boolean setFilterEntry(int slot, String raw) {
        if (slot < 0 || slot >= FILTER_SLOTS) {
            return false;
        }
        String entry = BreakingFilters.normalize(raw);
        if (entry != null) {
            int duplicate = indexOfFilter(entry);
            if (duplicate >= 0 && duplicate != slot) {
                return false;
            }
        }
        if (entry == null ? filters[slot] == null : entry.equals(filters[slot])) {
            return true;
        }
        filters[slot] = entry;
        tagTurn[slot] = 0;
        invalidatePlan();
        this.touch();
        this.wake();
        return true;
    }

    public int indexOfFilter(String entry) {
        String rule = BreakingFilters.ruleOf(entry);
        if (rule == null) {
            return -1;
        }
        for (int i = 0; i < FILTER_SLOTS; i++) {
            String other = BreakingFilters.ruleOf(filters[i]);
            if (other != null && rule.equalsIgnoreCase(other)) {
                return i;
            }
        }
        return -1;
    }

    public boolean addFilter(ItemStack stack) {
        String entry = BreakingFilters.entryForStack(stack);
        if (entry == null) {
            return false;
        }
        if (indexOfFilter(entry) >= 0) {
            return false;
        }
        for (int i = 0; i < FILTER_SLOTS; i++) {
            if (filters[i] == null) {
                return setFilterEntry(i, entry);
            }
        }
        return false;
    }

    public boolean cycleFilterTag(int slot, int direction) {
        String current = filterEntry(slot);
        if (current == null) {
            return false;
        }
        ItemStack icon = BreakingFilters.iconStack(current);
        String next = BreakingFilters.cycleTag(icon, current, direction);
        if (next == null || next.equals(current)) {
            return false;
        }
        return setFilterEntry(slot, next);
    }

    public boolean filterEntryIsBlockOrTag(String entry) {
        if (entry == null) {
            return true;
        }
        String body = ItemFilter.body(entry);
        if (body == null) {
            return false;
        }
        if (ItemFilter.tagOf(body) != null) {
            return true;
        }
        return BreakingFilters.isBlockEntry(entry);
    }

    public void invalidatePlan() {
        this.planCache = null;
        this.planAt = Long.MIN_VALUE;
    }

    private boolean vetoed(ItemStack stack) {
        for (int i = 0; i < FILTER_SLOTS; i++) {
            String entry = filters[i];
            if (entry != null && ItemFilter.denied(entry)) {
                ItemFilter matcher = new ItemFilter(1);
                matcher.set(0, ItemFilter.body(entry));
                if (matcher.accepts(stack)) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<List<ItemKey>> cachedPlan(NetworkView view) {
        long now = worldObj == null ? 0L : worldObj.getTotalWorldTime();
        if (planCache != null && now >= planAt && now - planAt < PLAN_TTL) {
            return planCache;
        }
        this.planAt = now;
        this.planCache = buildPlan(view);
        return this.planCache;
    }

    private List<List<ItemKey>> buildPlan(NetworkView view) {
        List<List<ItemKey>> plan = new ArrayList<List<ItemKey>>(FILTER_SLOTS);
        List<Integer> tagSlots = new ArrayList<Integer>();
        boolean anyDeny = false;
        for (int i = 0; i < FILTER_SLOTS; i++) {
            String entry = filters[i];
            if (entry != null && ItemFilter.denied(entry)) {
                anyDeny = true;
                break;
            }
        }
        for (int i = 0; i < FILTER_SLOTS; i++) {
            String entry = filters[i];
            if (entry == null || ItemFilter.denied(entry)) {
                plan.add(null);
                continue;
            }
            if (BreakingFilters.tagPattern(entry) != null) {
                plan.add(new ArrayList<ItemKey>());
                tagSlots.add(Integer.valueOf(i));
            } else {
                ItemStack icon = BreakingFilters.iconStack(entry);
                if (icon == null || !BreakingFilters.isBlockItem(icon) || anyDeny && vetoed(icon)) {
                    plan.add(null);
                } else {
                    ItemKey key = ItemKey.of(icon);
                    plan.add(key == null ? null : Collections.singletonList(key));
                }
            }
        }
        if (tagSlots.isEmpty() || view == null) {
            return plan;
        }
        Map<ItemKey, Long> stock;
        try {
            stock = view.list();
        } catch (Throwable ignored) {
            stock = Collections.emptyMap();
        }
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            ItemKey key = entry.getKey();
            Long count = entry.getValue();
            if (key == null || key.getItem() == null || count == null || count.longValue() <= 0L) {
                continue;
            }
            Block block = Block.getBlockFromItem(key.getItem());
            if (block == null || block == Blocks.air) {
                continue;
            }
            ItemStack stack = key.toStack(1);
            if (anyDeny && vetoed(stack)) {
                continue;
            }
            for (Integer slotBox : tagSlots) {
                int slot = slotBox.intValue();
                ItemFilter matcher = new ItemFilter(1);
                matcher.set(0, ItemFilter.body(filters[slot]));
                if (matcher.accepts(stack)) {
                    plan.get(slot)
                        .add(key);
                }
            }
        }
        for (Integer slotBox : tagSlots) {
            int slot = slotBox.intValue();
            List<ItemKey> keys = plan.get(slot);
            if (keys == null || keys.isEmpty()) {
                plan.set(slot, null);
            }
        }
        return plan;
    }

    private ItemKey turn(int slot, List<List<ItemKey>> plan) {
        if (plan == null || slot < 0 || slot >= plan.size()) {
            return null;
        }
        List<ItemKey> keys = plan.get(slot);
        if (keys == null || keys.isEmpty()) {
            return null;
        }
        int index = Math.floorMod(tagTurn[slot], keys.size());
        tagTurn[slot] = index + 1;
        return keys.get(index);
    }

    // -----------------------------------------------------------------------------------------
    // NBT and sync
    // -----------------------------------------------------------------------------------------

    /** State carried by the dropped block item (filters and settings, never the tool). */
    public NBTTagCompound captureState() {
        if (!hasItemSettings()) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(
            "tier",
            grade.tier()
                .id());
        tag.setInteger("redstone", redstone);
        tag.setBoolean("keepTool", keepTool);
        if (overdriveOn) {
            tag.setBoolean("overdrive", true);
        }
        if (odStep > 0) {
            tag.setInteger("odStep", odStep);
        }
        if (odCredit > 0) {
            tag.setInteger("odCredit", odCredit);
        }
        if (odStarved) {
            tag.setBoolean("odStarved", true);
        }
        NBTTagList list = new NBTTagList();
        for (String entry : filters) {
            list.appendTag(new NBTTagString(entry == null ? "" : entry));
        }
        tag.setTag("filterEntries", list);
        return tag;
    }

    private boolean hasItemSettings() {
        if (redstone != 0 || !keepTool || overdriveOn || odStep > 0 || odCredit > 0 || odStarved) {
            return true;
        }
        for (String entry : filters) {
            if (entry != null && !entry.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public NBTTagCompound captureSettings() {
        return captureState();
    }

    @Override
    public void applySettings(NBTTagCompound settingsTag) {
        applyState(settingsTag);
    }

    @Override
    public void writeSettingsToItem(ItemStack stack) {
        NBTTagCompound tag = captureState();
        stack.setTagCompound(tag == null ? null : (NBTTagCompound) tag.copy());
    }

    @Override
    public NBTTagCompound settingsFromItem(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = (NBTTagCompound) stack.getTagCompound()
            .copy();
        root.removeTag("display");
        return root.hasNoTags() ? null : root;
    }

    private void writeSettings(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setString(
            "tier",
            grade.tier()
                .id());
        tag.setString("state", status == null ? "" : status);
        if (refusal != null && !refusal.isEmpty()) {
            tag.setString("refusal", refusal);
        }
        tag.setInteger("redstone", redstone);
        tag.setBoolean("keepTool", keepTool);
        if (overdriveOn) {
            tag.setBoolean("overdrive", true);
        }
        if (odStep > 0) {
            tag.setInteger("odStep", odStep);
        }
        if (odCredit > 0) {
            tag.setInteger("odCredit", odCredit);
        }
        if (odStarved) {
            tag.setBoolean("odStarved", true);
        }
        NBTTagList list = new NBTTagList();
        for (String entry : filters) {
            list.appendTag(new NBTTagString(entry == null ? "" : entry));
        }
        tag.setTag("filterEntries", list);
    }

    private void readSettings(NBTTagCompound tag) {
        if (tag == null) {
            tag = new NBTTagCompound();
        }
        status = tag.hasKey("state", 8) ? tag.getString("state")
            : tag.hasKey("status", 8) ? tag.getString("status") : "";
        refusal = tag.hasKey("refusal", 8) ? tag.getString("refusal") : "";
        refusalDetail = "";
        redstone = Math.floorMod(tag.getInteger("redstone"), 3);
        keepTool = !tag.hasKey("keepTool") || tag.getBoolean("keepTool");
        overdriveOn = tag.getBoolean("overdrive");
        odStep = Math.max(0, Math.min(4, tag.getInteger("odStep")));
        odCredit = Math.max(0, tag.getInteger("odCredit"));
        odStarved = tag.getBoolean("odStarved");
        odTimer = 0;
        odGrace = 0;
        odRetry = 0;
        odAcc = 0.0D;
        for (int i = 0; i < FILTER_SLOTS; i++) {
            filters[i] = null;
            tagTurn[i] = 0;
        }
        if (!tag.hasKey("filterEntries", 9)) {
            NBTTagList legacy = tag.getTagList("filters", 10);
            for (int i = 0; i < legacy.tagCount(); i++) {
                NBTTagCompound entry = legacy.getCompoundTagAt(i);
                int slot = entry.getInteger("slot");
                if (slot < 0 || slot >= FILTER_SLOTS) {
                    continue;
                }
                String id = entry.getString("id");
                if (id.isEmpty()) {
                    continue;
                }
                if (id.startsWith("x:") || id.startsWith("t:") || id.startsWith("i:")) {
                    filters[slot] = BreakingFilters.normalize(id);
                } else {
                    Item item = ItemFilter.itemOf(id);
                    filters[slot] = item == null ? null : ItemFilter.itemEntry(item);
                }
            }
        } else {
            NBTTagList saved = tag.getTagList("filterEntries", 8);
            for (int i = 0; i < Math.min(FILTER_SLOTS, saved.tagCount()); i++) {
                String entry = saved.getStringTagAt(i);
                filters[i] = BreakingFilters.normalize(entry);
            }
        }
        invalidatePlan();
        cooldown = 0;
        next = 0;
        lastWorkedAt = Long.MIN_VALUE;
        glow = 0;
        active = false;
        syncRevision++;
    }

    /** Reads settings from a captured state (block item placement); tier is kept from the block. */
    public void applyState(NBTTagCompound tag) {
        readSettings(tag);
        markDirty();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeSettings(tag);
        if (tool != null) {
            tag.setTag("tool", tool.writeToNBT(new NBTTagCompound()));
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag == null) {
            return;
        }
        if (!constructedWithTier) {
            SccTier saved = SccTier.byId(tag.getString("tier"));
            if (saved != null) {
                grade = BreakingGrade.of(saved);
            }
        }
        readSettings(tag);
        tool = null;
        if (tag.hasKey("tool", 10)) {
            ItemStack loaded = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("tool"));
            if (loaded != null && loaded.getItem() != null) {
                if (loaded.stackSize > 1) {
                    loaded.stackSize = 1;
                }
                tool = loaded;
            }
        }
        syncRevision++;
    }

    /** Server-to-client window snapshot. */
    public NBTTagCompound syncTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(
            "tier",
            grade.tier()
                .id());
        tag.setInteger("bonusFortune", bonusFortune());
        tag.setBoolean("toolWears", toolWears());
        tag.setString("status", status == null ? "" : status);
        tag.setString("refusal", refusal == null ? "" : refusal);
        tag.setInteger("redstone", redstone);
        tag.setBoolean("keepTool", keepTool);
        tag.setBoolean("overdriveOn", overdriveOn);
        tag.setBoolean("overdriveVisible", overdriveVisible());
        tag.setInteger("odStep", overdriveStep());
        tag.setBoolean("odStarved", odStarved);
        tag.setDouble("rate", currentRate());
        tag.setDouble("baseRate", grade.blocksPerSecond());
        ControllerConfig config = ControllerConfig.get();
        tag.setInteger("overdriveMax", config.overdriveMax());
        tag.setInteger("rampSeconds", config.overdriveRampSeconds());
        tag.setInteger("cost1", config.overdriveCost(1));
        tag.setInteger("cost2", config.overdriveCost(2));
        tag.setInteger("cost3", config.overdriveCost(3));
        tag.setInteger("cost4", config.overdriveCost(4));
        NBTTagList list = new NBTTagList();
        for (String entry : filters) {
            list.appendTag(new NBTTagString(entry == null ? "" : entry));
        }
        tag.setTag("filters", list);
        tag.setInteger("revision", syncRevision);
        return tag;
    }

    // -----------------------------------------------------------------------------------------
    // Tick, overdrive and work
    // -----------------------------------------------------------------------------------------

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        try {
            long now = worldObj.getTotalWorldTime();
            overdriveTick(now);
            if (overdriveStep() > 0) {
                odAcc += currentRate() / 20.0D;
                int whole = (int) odAcc;
                odAcc -= whole;
                int budget = (int) Math.min((long) whole, Math.max(1L, (long) Math.ceil(currentRate())));
                if (budget > 0) {
                    budget += carryBlocks;
                    carryBlocks = 0;
                    NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
                    if (!CrafterPower
                        .powered(worldObj, view, io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES)) {
                        setStatus("shed");
                    } else {
                        work(view, budget);
                    }
                }
            } else {
                int delay = Math.max(0, grade.configuredTicks() - 1);
                boolean run;
                if (cooldown-- > 0) {
                    run = false;
                } else {
                    cooldown = delay;
                    run = true;
                }
                // What a full tick left over goes on between two operations; it is no operation of its own.
                if (run || carryBlocks > 0) {
                    int budget = (run ? blocksPerOperation() : 0) + carryBlocks;
                    carryBlocks = 0;
                    NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
                    if (!CrafterPower
                        .powered(worldObj, view, io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES)) {
                        setStatus("shed");
                    } else {
                        work(view, budget);
                    }
                }
            }
            boolean working = "working".equals(status);
            if (working) {
                glow = GLOW_TICKS;
            } else if (glow > 0) {
                glow--;
            }
            updateActiveState();
        } catch (Throwable ignored) {
            // A foreign block or storage must never stop the server tick.
        }
    }

    private void updateActiveState() {
        boolean want = glow > 0;
        if (want == active) {
            return;
        }
        active = want;
        if (worldObj != null && !worldObj.isRemote) {
            BlockBreakingCalculator.setActive(worldObj, xCoord, yCoord, zCoord, active);
        }
    }

    private void overdriveTick(long now) {
        if (overdriveOn && BreakingOverdrive.available(grade)) {
            boolean recentlyWorked = lastWorkedAt != Long.MIN_VALUE && now >= lastWorkedAt
                && now - lastWorkedAt <= Math.max(20, grade.configuredTicks() + 2);
            if (recentlyWorked) {
                if (odGrace > 0) {
                    odGrace--;
                } else if (odStep > 0 && !payChronon(BreakingOverdrive.cost(odStep))) {
                    odStep--;
                    odTimer = 0;
                    odGrace = 20;
                    setOdStarved(true);
                    this.touch();
                } else {
                    odTimer++;
                    if (odStep < BreakingOverdrive.STEPS && odTimer >= BreakingOverdrive.rampTicks()) {
                        if (payChronon(BreakingOverdrive.cost(odStep + 1))) {
                            odStep++;
                            odTimer = 0;
                            setOdStarved(false);
                            this.touch();
                        } else {
                            odTimer = 0;
                            setOdStarved(true);
                        }
                    } else if (odStep > 0) {
                        setOdStarved(false);
                    }
                }
            }
        } else if (odStep != 0 || odTimer != 0 || odStarved) {
            odStep = 0;
            odTimer = 0;
            odStarved = false;
            this.touch();
        }
    }

    private void setOdStarved(boolean value) {
        if (odStarved != value) {
            odStarved = value;
            this.touch();
        }
    }

    private boolean payChronon(int cost) {
        if (cost <= 0) {
            return true;
        }
        if (odCredit < cost) {
            if (odRetry > 0) {
                odRetry--;
                return false;
            }
            NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
            ItemKey chronon = BreakingChronon.key();
            ItemStack extracted = null;
            if (view != null && chronon != null) {
                try {
                    extracted = view.extract(chronon, cost, false);
                } catch (Throwable ignored) {
                    extracted = null;
                }
            }
            if (extracted != null && extracted.stackSize > 0) {
                odCredit += extracted.stackSize * 20;
                this.touch();
            }
            if (odCredit < cost) {
                odRetry = 20;
                return false;
            }
        }
        odCredit -= cost;
        this.touch();
        return true;
    }

    private void work(NetworkView view, int budget) {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (!redstoneOk()) {
            setStatus("redstone");
            return;
        }
        if (tool == null || tool.getItem() == null || tool.stackSize <= 0) {
            setStatus("notool");
            return;
        }
        if (BreakingTinkersTools.isTool(tool) && BreakingTinkersTools.broken(tool)) {
            setStatus("broken");
            return;
        }
        if (BreakingToolWear.spent(tool, keepTool, grade)) {
            setStatus("spent");
            return;
        }
        StorageAccess.Storage output = outputAbove();
        if (output == null) {
            setStatus("nooutput");
            return;
        }
        List<List<ItemKey>> plan = cachedPlan(view);
        int blocksThisPass = Math.max(1, budget);
        boolean energyOk = BreakingToolWear.charge(tool, worldObj, view, blocksThisPass, grade);
        ItemStack simTool = withBonusFortune(tool);
        int remaining = blocksThisPass;
        int done = 0;
        boolean any = false;
        long now = worldObj.getTotalWorldTime();
        long deadline = System.nanoTime() + workNanosBudget;

        while (remaining > 0) {
            if (done >= 16 && System.nanoTime() >= deadline) {
                // Never more than one operation, or a machine too fast for the server would pile up work for ever.
                carryBlocks = Math.min(remaining, Math.max(blocksPerOperation(), (int) Math.ceil(currentRate())));
                remaining = 0;
                break;
            }
            boolean broke = false;
            for (int offset = 0; offset < FILTER_SLOTS && remaining > 0; offset++) {
                int slot = Math.floorMod(next + offset, FILTER_SLOTS);
                if (filters[slot] == null) {
                    continue;
                }
                ItemKey key = turn(slot, plan);
                if (key == null) {
                    setStatus("empty");
                    continue;
                }
                BreakResult result = breakOne(view, key, simTool, output);
                if (!result.broke) {
                    continue;
                }
                next = (slot + 1) % FILTER_SLOTS;
                remaining--;
                done++;
                broken++;
                any = true;
                broke = true;
                // Wear a copy and swap it in so the open container notices the damage change.
                if (tool != null && tool.getItem() != null) {
                    ItemStack worn = tool.copy();
                    boolean alive = BreakingToolWear
                        .wear(worn, result.block, result.metadata, result.simulation, worldObj.rand, grade);
                    if (!alive || worn.getItem() == null || worn.stackSize <= 0) {
                        setToolInternal(null);
                    } else {
                        setToolInternal(worn);
                    }
                }
                // `energyOk` reflects whether the pre-pass charge succeeded. A tool that spends
                // its last accepted FE on this successful block still reports "working"; the next
                // pass reports "noenergy" if the network cannot charge it again.
                if (tool == null || tool.getItem() == null
                    || tool.stackSize <= 0
                    || BreakingToolWear.spent(tool, keepTool, grade)) {
                    remaining = 0;
                }
                break;
            }
            if (!broke) {
                break;
            }
        }

        if (!any) {
            if (!energyOk) {
                setStatus("noenergy");
            } else if (status == null || status.isEmpty()) {
                setStatus("idle");
            }
        } else {
            lastWorkedAt = now;
            if (tool == null || tool.getItem() == null || tool.stackSize <= 0) {
                setStatus("notool");
            } else if (!energyOk) {
                setStatus("noenergy");
            } else {
                setStatus("working");
            }
        }
    }

    private boolean redstoneOk() {
        if (redstone == 0) {
            return true;
        }
        if (worldObj == null) {
            return false;
        }
        boolean powered = worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
        return redstone == 1 ? powered : !powered;
    }

    private StorageAccess.Storage outputAbove() {
        if (worldObj == null || !worldObj.blockExists(xCoord, yCoord + 1, zCoord)) {
            return null;
        }
        try {
            return StorageAccess
                .at(new WorldStorageWorld(worldObj), xCoord, yCoord + 1, zCoord, ForgeDirection.DOWN.ordinal());
        } catch (Throwable ignored) {
            return null;
        }
    }

    ItemStack withBonusFortune(ItemStack base) {
        if (base == null) {
            return null;
        }
        ItemStack copy = base.copy();
        int bonus = bonusFortune();
        if (bonus <= 0 || copy.getTagCompound() == null) {
            return copy;
        }
        if (net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(ENCHANT_FORTUNE, copy) <= 0) {
            return copy;
        }
        NBTTagList ench = copy.getTagCompound()
            .getTagList("ench", 10);
        for (int i = 0; i < ench.tagCount(); i++) {
            NBTTagCompound entry = ench.getCompoundTagAt(i);
            if ((entry.getShort("id") & 0xFFFF) == ENCHANT_FORTUNE || entry.getShort("id") == ENCHANT_FORTUNE) {
                int level = entry.getShort("lvl") + bonus;
                entry.setShort("lvl", (short) Math.min(Short.MAX_VALUE, level));
                break;
            }
        }
        return copy;
    }

    // -----------------------------------------------------------------------------------------
    // Single-block transaction
    // -----------------------------------------------------------------------------------------

    private static final class BreakResult {

        private static final BreakResult FAILED = new BreakResult(false, null, 0, null);

        private final boolean broke;
        private final Block block;
        private final int metadata;
        private final BreakingDropSimulator.Result simulation;

        private BreakResult(boolean broke, Block block, int metadata, BreakingDropSimulator.Result simulation) {
            this.broke = broke;
            this.block = block;
            this.metadata = metadata;
            this.simulation = simulation;
        }
    }

    private void setRefusal(String reason, String detail) {
        this.refusal = reason == null ? "" : reason;
        this.refusalDetail = detail == null ? "" : detail;
    }

    private void clearRefusal() {
        if (!refusal.isEmpty() || !refusalDetail.isEmpty()) {
            refusal = "";
            refusalDetail = "";
        }
    }

    private BreakResult breakOne(NetworkView view, ItemKey key, ItemStack simTool, StorageAccess.Storage output) {
        if (view == null || key == null || key.getItem() == null) {
            setStatus("empty");
            return BreakResult.FAILED;
        }
        long stock;
        try {
            stock = view.count(key);
        } catch (Throwable ignored) {
            stock = 0L;
        }
        if (stock <= 0L) {
            setStatus("empty");
            return BreakResult.FAILED;
        }
        Block block = Block.getBlockFromItem(key.getItem());
        if (block == null || block == Blocks.air) {
            clearRefusal();
            setStatus("noblock");
            return BreakResult.FAILED;
        }
        BreakingDropSimulator.Result sim = BreakingDropSimulator.simulate(worldObj, key, simTool);
        if (sim.refused()) {
            setRefusal(sim.reason(), sim.detail());
            if ("noblock".equals(sim.reason())) {
                setStatus("noblock");
            } else if ("nodrops".equals(sim.reason())) {
                setStatus("nodrops");
            } else {
                setStatus("unsafe");
            }
            return BreakResult.FAILED;
        }
        List<ItemStack> drops = sim.drops();
        if (drops == null || drops.isEmpty()) {
            clearRefusal();
            setStatus("nodrops");
            return BreakResult.FAILED;
        }
        BulkStorage bulk = output.bulk();
        if (givesOnlyItself(key, drops) && isInNetwork(view, bulk)) {
            // Silk Touch into a chest of the same network: the block would go round for ever and only wear the tool.
            clearRefusal();
            setStatus("nodrops");
            return BreakResult.FAILED;
        }
        // When the output itself holds the source block (for example the only stone stack in an
        // otherwise full chest above the calculator), extracting that block is what frees the
        // slot the drops need. Break that one item out of the output before the cumulative fit
        // check; if the drops still do not fit, restore the source exactly.
        boolean outputHasSource = false;
        if (bulk != null && !BreakingTrialStorage.fits(bulk, drops)) {
            try {
                outputHasSource = StorageLogic.extractBulk(Collections.singletonList(bulk), key.toStack(1), 1L, true)
                    > 0L;
            } catch (Throwable ignored) {
                outputHasSource = false;
            }
        }
        ItemStack source = null;
        boolean sourceFromOutput = false;
        if (outputHasSource) {
            long taken = 0L;
            try {
                taken = StorageLogic.extractBulk(Collections.singletonList(bulk), key.toStack(1), 1L, false);
            } catch (Throwable ignored) {
                taken = 0L;
            }
            if (taken > 0L) {
                source = key.toStack((int) Math.min(Integer.MAX_VALUE, taken));
                sourceFromOutput = true;
            } else {
                try {
                    source = view.extract(key, 1, false);
                } catch (Throwable ignored) {
                    source = null;
                }
            }
            if (source == null || source.stackSize <= 0) {
                setStatus("empty");
                return BreakResult.FAILED;
            }
        }
        if (!BreakingTrialStorage.fits(bulk, drops)) {
            if (source != null) {
                if (sourceFromOutput) {
                    restoreOutputSource(view, bulk, source);
                } else {
                    deliver(view, source);
                }
            }
            clearRefusal();
            setStatus("full");
            return BreakResult.FAILED;
        }
        if (source == null) {
            try {
                source = view.extract(key, 1, false);
            } catch (Throwable ignored) {
                source = null;
            }
        }
        if (source == null || source.stackSize <= 0) {
            setStatus("empty");
            return BreakResult.FAILED;
        }
        List<ItemStack> notInserted = new ArrayList<ItemStack>();
        Map<ItemKey, Long> accepted = new LinkedHashMap<ItemKey, Long>();
        boolean failed = false;
        for (ItemStack drop : drops) {
            if (drop == null || drop.getItem() == null || drop.stackSize <= 0) {
                continue;
            }
            ItemStack remainder;
            try {
                remainder = StorageLogic.insert(Collections.singletonList(bulk), drop.copy(), false);
            } catch (Throwable error) {
                remainder = drop.copy();
            }
            int acceptedCount = drop.stackSize - (remainder == null ? 0 : remainder.stackSize);
            if (acceptedCount > 0) {
                ItemKey dropKey = ItemKey.of(drop);
                if (dropKey != null) {
                    Long old = accepted.get(dropKey);
                    accepted.put(dropKey, Long.valueOf((old == null ? 0L : old.longValue()) + acceptedCount));
                }
            }
            if (remainder != null && remainder.stackSize > 0) {
                notInserted.add(remainder);
                failed = true;
            }
        }
        if (failed) {
            rollbackFailure(view, bulk, source, accepted, notInserted);
            clearRefusal();
            setStatus("full");
            return BreakResult.FAILED;
        }
        clearRefusal();
        return new BreakResult(true, block, key.getDamage(), sim);
    }

    private static boolean givesOnlyItself(ItemKey key, List<ItemStack> drops) {
        return drops.size() == 1 && drops.get(0) != null
            && drops.get(0).stackSize == 1
            && key.equals(ItemKey.of(drops.get(0)));
    }

    private static boolean isInNetwork(NetworkView view, BulkStorage bulk) {
        if (bulk == null) {
            return false;
        }
        Object identity = bulk.getStorageIdentity();
        for (io.github.miguelsilvaporto.sccport.storage.ConnectorRef ref : view.storages()) {
            try {
                StorageAccess.Storage storage = ref.storage();
                if (storage != null && storage.bulk() != null
                    && storage.bulk()
                        .getStorageIdentity() == identity) {
                    return true;
                }
            } catch (Throwable ignored) {
                // A broken storage of another mod is not the output.
            }
        }
        return false;
    }

    private void restoreOutputSource(NetworkView view, BulkStorage bulk, ItemStack source) {
        if (source == null || source.getItem() == null || source.stackSize <= 0) {
            return;
        }
        ItemStack remaining = null;
        try {
            if (bulk != null) {
                remaining = StorageLogic.insert(Collections.singletonList(bulk), source.copy(), false);
            } else {
                remaining = source.copy();
            }
        } catch (Throwable ignored) {
            remaining = source.copy();
        }
        if (remaining != null && remaining.stackSize > 0) {
            deliver(view, remaining);
        }
    }

    private void rollbackFailure(NetworkView view, BulkStorage bulk, ItemStack source, Map<ItemKey, Long> accepted,
        List<ItemStack> notInserted) {
        List<ItemStack> held = new ArrayList<ItemStack>();
        for (ItemStack stack : notInserted) {
            splitInto(held, stack, stack == null ? 0 : stack.stackSize);
        }
        boolean rollbackOk = true;
        for (Map.Entry<ItemKey, Long> entry : accepted.entrySet()) {
            ItemKey key = entry.getKey();
            long remaining = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            while (remaining > 0L) {
                long chunk = Math.min(remaining, 64L * 16L);
                long got = 0L;
                try {
                    got = StorageLogic.extractBulk(Collections.singletonList(bulk), key.toStack(1), chunk, false);
                } catch (Throwable ignored) {
                    got = 0L;
                }
                if (got <= 0L) {
                    rollbackOk = false;
                    break;
                }
                remaining -= got;
                splitInto(held, key.toStack(1), got);
            }
            if (remaining > 0L) {
                rollbackOk = false;
            }
        }
        if (rollbackOk) {
            ItemStack returned = null;
            try {
                returned = view == null ? source.copy() : view.insertReadable(source.copy(), false);
            } catch (Throwable ignored) {
                returned = source.copy();
            }
            if (returned == null || returned.stackSize <= 0) {
                // Source restored to readable storage: the simulated drops never happened.
                return;
            }
        }
        // Either the output could not be rolled back or the source could not be restored:
        // deliver every item we hold, to readable network storage or the ground at the calculator.
        for (ItemStack stack : held) {
            deliver(view, stack);
        }
    }

    private void splitInto(List<ItemStack> out, ItemStack prototype, long amount) {
        if (prototype == null || prototype.getItem() == null || amount <= 0L) {
            return;
        }
        int max = prototype.getMaxStackSize();
        if (max <= 0) {
            max = 64;
        }
        long remaining = amount;
        while (remaining > 0L) {
            int size = (int) Math.min(max, remaining);
            ItemStack part = prototype.copy();
            part.stackSize = size;
            out.add(part);
            remaining -= size;
        }
    }

    private void deliver(NetworkView view, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        int max = stack.getMaxStackSize();
        if (max <= 0) {
            max = 64;
        }
        int offset = 0;
        while (offset < stack.stackSize) {
            int size = Math.min(max, stack.stackSize - offset);
            ItemStack part = stack.copy();
            part.stackSize = size;
            offset += size;
            ItemStack remaining = null;
            if (view != null) {
                try {
                    remaining = view.insertReadable(part, false);
                } catch (Throwable ignored) {
                    remaining = part;
                }
            } else {
                remaining = part;
            }
            if (remaining != null && remaining.stackSize > 0) {
                dropOnGround(remaining);
            }
        }
    }

    private void dropOnGround(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (WrenchDrops.record(stack)) {
            return;
        }
        EntityItem item = new EntityItem(worldObj, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, stack.copy());
        item.delayBeforeCanPickup = 10;
        worldObj.spawnEntityInWorld(item);
    }

    /** Drops the held tool as an item entity when the block is broken. */
    public void dropTool(World world, int x, int y, int z) {
        if (tool == null || tool.getItem() == null || tool.stackSize <= 0) {
            tool = null;
            return;
        }
        ItemStack dropped = tool.copy();
        tool = null;
        touch();
        if (world == null || world.isRemote) {
            return;
        }
        if (WrenchDrops.record(dropped)) {
            return;
        }
        EntityItem item = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, dropped);
        item.delayBeforeCanPickup = 10;
        world.spawnEntityInWorld(item);
    }

    // -----------------------------------------------------------------------------------------
    // Settings, wake and lifecycle
    // -----------------------------------------------------------------------------------------

    public void wake() {
        this.cooldown = 0;
        invalidatePlan();
        if (worldObj != null && !worldObj.isRemote) {
            markDirty();
        }
    }

    private void touch() {
        syncRevision++;
        markDirty();
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    private void setStatus(String value) {
        String nextStatus = value == null ? "" : value;
        if (nextStatus.equals(status)) {
            return;
        }
        status = nextStatus;
        touch();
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
        if (worldObj.blockExists(xCoord, yCoord, zCoord)) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockBreakingCalculator) {
                grade = ((BlockBreakingCalculator) block).grade();
                int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
                active = BlockBreakingCalculator.isActive(meta);
                glow = active ? 1 : 0;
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

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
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
