package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.sparks.StarBurstPayload;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;
import io.github.miguelsilvaporto.sccport.structure.StructureWorld;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Core of the Star Forge, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code star/StarForgeBlockEntity.java}. Work, matter, output and the two four-level upgrade
 * slots live in this block entity; the multiblock survey, energy draw, timed reactions, NBT
 * progress and sided automation follow the original rules.
 */
public class TileEntityStarForge extends TileEntity implements IInventory, ISidedInventory {

    public enum Phase {
        IDLE,
        CHARGE
    }

    public interface PowerSource {

        ForgePower.Draw draw(long wanted);
    }

    public static final int INVENTORY_SIZE = StarForgeRules.INVENTORY_SIZE;
    private static final int[] AUTOMATION_SLOTS = { StarForgeRules.SLOT_WORK, StarForgeRules.SLOT_MATTER,
        StarForgeRules.SLOT_OUTPUT };

    private final ItemStack[] slots = new ItemStack[INVENTORY_SIZE];
    private Phase phase = Phase.IDLE;
    private int gather;
    private long startTick;
    private int duration;
    private long energyNeeded;
    private long energyHave;
    private int sets;
    private String recipeId;
    private ForgeRecipe.Event event = ForgeRecipe.Event.NORMAL;
    private SccTier tier = SccTier.RED_DWARF;
    private long doneTick = -1000L;
    private ForgeRecipe.Event doneEvent = ForgeRecipe.Event.NORMAL;
    private SccTier doneTier = SccTier.RED_DWARF;
    private int pylons;
    private boolean formed;
    private boolean shownFormed;
    private boolean clear;
    private String status = "idle";
    private int timer;
    private int lastPermille = -1;
    private boolean soundPlayed;
    private long formedAt = -1000L;
    private boolean lastLit;
    private long clientFxTick = Long.MIN_VALUE;

    /** True once per game tick on the client, for the forge particle effects. */
    public boolean beginClientFxTick(long gameTime) {
        if (worldObj == null || !worldObj.isRemote || clientFxTick == gameTime) {
            return false;
        }
        clientFxTick = gameTime;
        return true;
    }

    public Phase phase() {
        return phase;
    }

    public long startTick() {
        return startTick;
    }

    public int duration() {
        return duration;
    }

    public ForgeRecipe.Event event() {
        return event;
    }

    public SccTier tier() {
        return tier;
    }

    public long doneTick() {
        return doneTick;
    }

    public ForgeRecipe.Event doneEvent() {
        return doneEvent;
    }

    public SccTier doneTier() {
        return doneTier;
    }

    public int pylons() {
        return pylons;
    }

    public int pylonCount() {
        return Integer.bitCount(pylons);
    }

    public String status() {
        return status;
    }

    public int sets() {
        return sets;
    }

    public int chargePermille() {
        return lastPermille < 0 ? 0 : lastPermille;
    }

    public long energyNeeded() {
        return energyNeeded;
    }

    public long energyHave() {
        return energyHave;
    }

    public String recipeId() {
        return recipeId;
    }

    public boolean isFormed() {
        return shownFormed;
    }

    public long formedAt() {
        return formedAt;
    }

    public int overclock() {
        return slots[StarForgeRules.SLOT_OVERCLOCK] == null ? 0
            : Math.min(StarForgeRules.MAX_UPGRADES, slots[StarForgeRules.SLOT_OVERCLOCK].stackSize);
    }

    public int regulator() {
        return slots[StarForgeRules.SLOT_REGULATOR] == null ? 0
            : Math.min(StarForgeRules.MAX_UPGRADES, slots[StarForgeRules.SLOT_REGULATOR].stackSize);
    }

    public int energyPercent() {
        return StarForgeRules.energyPercent(overclock(), regulator());
    }

    public int chargePercent() {
        return StarForgeRules.chargePercent(overclock());
    }

    public int durationPercent() {
        return StarForgeRules.durationPercent(overclock());
    }

    public static boolean isMatter(ItemStack stack) {
        return ForgeRecipes.isStarMatter(stack);
    }

    public boolean acceptsMatter(ItemStack stack) {
        return ForgeRecipes.acceptsMatter(stack);
    }

    public boolean forgeable(ItemStack stack) {
        return ForgeRecipes.forgeable(stack);
    }

    public boolean takesAsMatter(ItemStack stack) {
        return slotFor(stack) == StarForgeRules.SLOT_MATTER;
    }

    /** Same routing rule as the original: work to 0, matter to 1, ambiguous paired or fallback. */
    public int slotFor(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return -1;
        }
        boolean matter = acceptsMatter(stack);
        boolean forge = forgeable(stack);
        if (matter && !forge) {
            return StarForgeRules.SLOT_MATTER;
        }
        if (!matter) {
            return forge ? StarForgeRules.SLOT_WORK : -1;
        }
        ItemStack work = slots[StarForgeRules.SLOT_WORK];
        ItemStack starMatter = slots[StarForgeRules.SLOT_MATTER];
        if (!isEmpty(work) && StarForgeRules.sameStack(work, stack)) {
            return StarForgeRules.SLOT_WORK;
        }
        if (!isEmpty(starMatter) && StarForgeRules.sameStack(starMatter, stack)) {
            return StarForgeRules.SLOT_MATTER;
        }
        if (!isEmpty(work) && isEmpty(starMatter) && pairs(work, stack)) {
            return StarForgeRules.SLOT_MATTER;
        }
        if (!isEmpty(starMatter) && isEmpty(work) && pairs(stack, starMatter)) {
            return StarForgeRules.SLOT_WORK;
        }
        return !isEmpty(work) ? StarForgeRules.SLOT_MATTER : StarForgeRules.SLOT_WORK;
    }

    private static boolean pairs(ItemStack work, ItemStack matter) {
        return ForgeRecipes.pairs(work, matter);
    }

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null;
    }

    // ------------------------------------------------------------------ tile entity tick

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        io.github.miguelsilvaporto.sccport.storage.NetworkView shedView = io.github.miguelsilvaporto.sccport.storage.NetworkCache
            .peek(worldObj, xCoord, yCoord, zCoord);
        if (shedView != null && shedView.isShed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.FORGE)) {
            return;
        }
        long now = worldObj.getTotalWorldTime();
        if (timer-- <= 0) {
            timer = 10;
            survey();
        }
        if (phase == Phase.IDLE) {
            tickIdle(now);
        } else {
            tickCharge(now, null);
        }
        boolean charging = phase == Phase.CHARGE;
        if (charging != lastLit) {
            lastLit = charging;
            updateLit();
        }
    }

    private void updateLit() {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        if (worldObj.getBlock(xCoord, yCoord, zCoord) != ForgeBlocks.STAR_FORGE) {
            return;
        }
        int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        boolean charging = phase == Phase.CHARGE;
        int next = charging ? meta | BlockStarForge.META_LIT : meta & ~BlockStarForge.META_LIT;
        if (next != meta) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, next, 2);
        }
    }

    void survey() {
        if (worldObj == null) {
            return;
        }
        StructureSurvey survey = StructureKind.STAR_FORGE
            .survey(StructureWorld.of(worldObj), xCoord, yCoord, zCoord, 0);
        boolean ringComplete = survey.complete();
        int mask = 0;
        for (int i = 0; i < StarForgeRules.CORNERS.length; i++) {
            if (survey.present(
                StructurePartKind.FOCUS_PYLON,
                StarForgeRules.CORNERS[i][0],
                1,
                StarForgeRules.CORNERS[i][1])) {
                mask |= 1 << i;
            }
        }
        boolean clearAbove = false;
        if (worldObj.blockExists(xCoord, yCoord + 1, zCoord)) {
            Block above = worldObj.getBlock(xCoord, yCoord + 1, zCoord);
            clearAbove = above == null
                || above.getCollisionBoundingBoxFromPool(worldObj, xCoord, yCoord + 1, zCoord) == null;
        }
        this.formed = ringComplete;
        this.clear = clearAbove;
        if (ringComplete != shownFormed) {
            shownFormed = ringComplete;
            formedAt = worldObj.getTotalWorldTime();
            pylons = mask;
            applyFormed(ringComplete, mask);
            if (ringComplete) {
                announceFormed();
            }
            sync();
        } else if (mask != pylons) {
            pylons = mask;
            if (ringComplete) {
                applyFormed(true, mask);
            }
            sync();
        } else if (ringComplete) {
            applyFormed(true, mask);
        }
    }

    /** Test and survey hook: records the structure result without touching neighboring blocks. */
    void setStructureState(boolean formed, int pylons, boolean clear) {
        this.formed = formed;
        this.shownFormed = formed;
        this.pylons = pylons;
        this.clear = clear;
    }

    private void applyFormed(boolean value, int mask) {
        setFormed(worldObj, xCoord, yCoord, zCoord, value);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                setFormed(worldObj, xCoord + dx, yCoord, zCoord + dz, value);
            }
        }
        for (int i = 0; i < StarForgeRules.CORNERS.length; i++) {
            setFormed(
                worldObj,
                xCoord + StarForgeRules.CORNERS[i][0],
                yCoord + 1,
                zCoord + StarForgeRules.CORNERS[i][1],
                value && (mask & 1 << i) != 0);
        }
    }

    private static void setFormed(World world, int x, int y, int z, boolean formed) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockStarForgeFrame) && !(block instanceof BlockFocusPylon)
            && !(block instanceof BlockStarForge)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = formed ? meta | BlockStarForge.META_FORMED : meta & ~BlockStarForge.META_FORMED;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
            io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(world);
        }
    }

    /** Clears the formed bit of the eight frames and four pylons when the core is removed. */
    public static void unform(World world, int x, int y, int z) {
        if (world == null) {
            return;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                clearPart(world, x + dx, y, z + dz);
            }
        }
        for (int i = 0; i < StarForgeRules.CORNERS.length; i++) {
            clearPart(world, x + StarForgeRules.CORNERS[i][0], y + 1, z + StarForgeRules.CORNERS[i][1]);
        }
    }

    private static void clearPart(World world, int x, int y, int z) {
        if (!world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (block instanceof BlockStarForgeFrame || block instanceof BlockFocusPylon) {
            int meta = world.getBlockMetadata(x, y, z);
            if ((meta & BlockStarForge.META_FORMED) != 0) {
                world.setBlockMetadataWithNotify(x, y, z, meta & ~BlockStarForge.META_FORMED, 2);
                io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(world);
            }
        }
    }

    /** Finds a nearby core when a frame or pylon changes and asks it to survey on the next tick. */
    public static void notifyCore(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = x + dx;
                    int cy = y + dy;
                    int cz = z + dz;
                    if (!world.blockExists(cx, cy, cz)) {
                        continue;
                    }
                    if (world.getBlock(cx, cy, cz) == ForgeBlocks.STAR_FORGE) {
                        TileEntity tile = world.getTileEntity(cx, cy, cz);
                        if (tile instanceof TileEntityStarForge) {
                            ((TileEntityStarForge) tile).nudgeSurvey();
                            return;
                        }
                    }
                }
            }
        }
    }

    void nudgeSurvey() {
        timer = 0;
    }

    private void announceFormed() {
        ForgeSounds.play(worldObj, xCoord + 0.5D, yCoord + 1.0D, zCoord + 0.5D, ForgeSounds.CHARGE, 1.0F, 0.6F);
        ForgeSounds.play(worldObj, xCoord + 0.5D, yCoord + 1.0D, zCoord + 0.5D, ForgeSounds.COMPLETE, 0.8F, 0.55F);
        StarBurstPayload.send(worldObj, xCoord + 0.5D, yCoord + 0.6D, zCoord + 0.5D, StarBurstPayload.FORGE_FORMED);
    }

    // ------------------------------------------------------------------ reaction state machine

    private void tickIdle(long now) {
        ItemStack work = slots[StarForgeRules.SLOT_WORK];
        if (isEmpty(work)) {
            setStatus("idle");
            return;
        }
        if (gather++ < StarForgeRules.GATHER_TICKS) {
            return;
        }
        gather = 0;
        if (!formed) {
            setStatus("incomplete");
            return;
        }
        if (pylons == 0) {
            setStatus("nopylon");
            return;
        }
        if (!clear) {
            setStatus("blocked");
            return;
        }
        ItemStack matter = slots[StarForgeRules.SLOT_MATTER];
        ForgeRecipe recipe = ForgeRecipes.find(work, matter);
        if (recipe == null) {
            setStatus("nomatter");
            return;
        }
        int room = StarForgeRules.outputRoom(slots[StarForgeRules.SLOT_OUTPUT], recipe.result());
        int sets = recipe.sets(work, matter, Math.min(StarForgeRules.MAX_SETS, room));
        if (sets <= 0) {
            setStatus(room <= 0 ? "full" : "nomatter");
            return;
        }
        begin(recipe, sets, now);
    }

    void begin(ForgeRecipe recipe, int sets, long now) {
        if (recipe == null || sets <= 0) {
            return;
        }
        this.recipeId = recipe.id();
        this.sets = sets;
        this.event = recipe.event();
        this.tier = recipe.tier();
        boolean powerEnabled = ControllerConfig.get()
            .power();
        this.energyNeeded = StarForgeRules
            .energyNeeded(recipe.energy(), ForgeConfig.forgeEnergy(), sets, overclock(), regulator(), powerEnabled);
        this.energyHave = 0L;
        this.startTick = now;
        boolean quick = now - doneTick < 200L;
        this.duration = StarForgeRules.duration(recipe.event(), quick, overclock());
        this.phase = Phase.CHARGE;
        this.soundPlayed = false;
        this.lastPermille = 0;
        this.gather = 0;
        setStatus("charging");
        ForgeSounds.play(
            worldObj,
            xCoord + 0.5D,
            yCoord + 1.0D,
            zCoord + 0.5D,
            ForgeSounds.LASER,
            0.8F,
            0.9F + tier.step() * 0.3F);
        ForgeSounds.play(
            worldObj,
            xCoord + 0.5D,
            yCoord + 1.0D,
            zCoord + 0.5D,
            ForgeSounds.CHARGE,
            0.7F,
            0.85F + tier.step() * 0.3F);
        sync();
    }

    private PowerSource defaultPower() {
        return new PowerSource() {

            @Override
            public ForgePower.Draw draw(long wanted) {
                return ForgePower.draw(worldObj, xCoord, yCoord, zCoord, wanted, false);
            }
        };
    }

    void tickCharge(long now, PowerSource source) {
        ForgeRecipe recipe = ForgeRecipes.byId(recipeId);
        ItemStack work = slots[StarForgeRules.SLOT_WORK];
        ItemStack matter = slots[StarForgeRules.SLOT_MATTER];
        if (recipe == null || recipe.sets(work, matter, StarForgeRules.MAX_SETS) < sets
            || !shownFormed
            || pylons == 0) {
            abort();
            return;
        }
        if (!ControllerConfig.get()
            .power()) {
            energyHave = energyNeeded;
        }
        if (energyHave < energyNeeded) {
            long wanted = Math.min(energyNeeded - energyHave, StarForgeRules.chargePerTick(pylonCount(), overclock()));
            PowerSource active = source == null ? defaultPower() : source;
            ForgePower.Draw draw = active.draw(wanted);
            energyHave += draw.drawn();
            if (draw.drawn() > 0L) {
                setStatus("charging");
            } else {
                setStatus(draw.hasController() ? "nopower" : "nonetwork");
            }
        } else {
            setStatus("charging");
        }

        long elapsed = now - startTick;
        if (elapsed < 0L || elapsed > duration + 1200L) {
            startTick = now;
            elapsed = 0L;
            sync();
        }

        boolean charged = energyHave >= energyNeeded;
        if (charged && !soundPlayed) {
            int lead = event == ForgeRecipe.Event.SUPERNOVA ? 14 : (event == ForgeRecipe.Event.COLLAPSE ? 32 : 0);
            if (elapsed >= duration - lead) {
                soundPlayed = true;
                if (event == ForgeRecipe.Event.SUPERNOVA) {
                    ForgeSounds
                        .play(worldObj, xCoord + 0.5D, yCoord + 1.0D, zCoord + 0.5D, ForgeSounds.SUPERNOVA, 1.2F, 1.0F);
                } else if (event == ForgeRecipe.Event.COLLAPSE) {
                    ForgeSounds
                        .play(worldObj, xCoord + 0.5D, yCoord + 1.0D, zCoord + 0.5D, ForgeSounds.COLLAPSE, 1.2F, 1.0F);
                }
            }
        }

        int permille = StarForgeRules.permille(energyHave, energyNeeded, elapsed, duration);
        if (permille / 50 != lastPermille / 50) {
            lastPermille = permille;
            sync();
        }
        lastPermille = permille;

        if (charged && elapsed >= duration) {
            finish(recipe, now);
        }
    }

    private boolean finish(ForgeRecipe recipe, long now) {
        ItemStack work = slots[StarForgeRules.SLOT_WORK];
        ItemStack matter = slots[StarForgeRules.SLOT_MATTER];
        if (work == null || matter == null) {
            abort();
            return false;
        }
        int needWork = recipe.inputCount() * sets;
        int needMatter = recipe.matterCount() * sets;
        if (work.stackSize < needWork || matter.stackSize < needMatter) {
            abort();
            return false;
        }
        ItemStack result = recipe.assemble(work);
        int produced = result.stackSize * sets;
        ItemStack output = slots[StarForgeRules.SLOT_OUTPUT];
        if (isEmpty(output)) {
            result.stackSize = produced;
            slots[StarForgeRules.SLOT_OUTPUT] = result;
        } else
            if (StarForgeRules.sameStack(output, result) && output.stackSize + produced <= output.getMaxStackSize()) {
                output.stackSize += produced;
            } else {
                setStatus("full");
                return false;
            }

        work.stackSize -= needWork;
        if (work.stackSize <= 0) {
            slots[StarForgeRules.SLOT_WORK] = null;
        }
        matter.stackSize -= needMatter;
        if (matter.stackSize <= 0) {
            slots[StarForgeRules.SLOT_MATTER] = null;
        }
        doneTick = now;
        doneEvent = event;
        doneTier = tier;
        if (worldObj != null && !worldObj.isRemote) {
            io.github.miguelsilvaporto.sccport.cosmos.StarLog
                .awardNear(worldObj, xCoord, yCoord, zCoord, 32.0D, "forge");
            io.github.miguelsilvaporto.sccport.cosmos.StarStats.addNear(
                worldObj,
                xCoord,
                yCoord,
                zCoord,
                32.0D,
                io.github.miguelsilvaporto.sccport.cosmos.StarStats.FORGED,
                sets);
            String resultName = String.valueOf(Item.itemRegistry.getNameForObject(result.getItem()));
            if ("scc_unofficial:blue_giant_seed".equals(resultName)) {
                io.github.miguelsilvaporto.sccport.cosmos.StarLog
                    .awardNear(worldObj, xCoord, yCoord, zCoord, 32.0D, "supernova");
            } else if ("scc_unofficial:pulsar_prism".equals(resultName)) {
                io.github.miguelsilvaporto.sccport.cosmos.StarLog
                    .awardNear(worldObj, xCoord, yCoord, zCoord, 32.0D, "pulsar");
            } else if ("scc_unofficial:star_core_singularity".equals(resultName)) {
                io.github.miguelsilvaporto.sccport.cosmos.StarLog
                    .awardNear(worldObj, xCoord, yCoord, zCoord, 32.0D, "singularity");
            }
        }
        if (event == ForgeRecipe.Event.NORMAL) {
            ForgeSounds.play(
                worldObj,
                xCoord + 0.5D,
                yCoord + 1.0D,
                zCoord + 0.5D,
                ForgeSounds.COMPLETE,
                0.9F,
                0.9F + tier.step() * 0.3F);
        }
        StarBurstPayload.send(worldObj, xCoord + 0.5D, yCoord + 1.6D, zCoord + 0.5D, ForgeSounds.burstKind(event));
        if (SccPort.LOG != null) {
            SccPort.LOG.debug(
                "Star Forge at {}, {}, {} forged {}x {} ({})",
                xCoord,
                yCoord,
                zCoord,
                sets,
                recipeId,
                tier.id());
        }
        phase = Phase.IDLE;
        sets = 0;
        recipeId = null;
        energyHave = 0L;
        energyNeeded = 0L;
        lastPermille = -1;
        gather = StarForgeRules.GATHER_TICKS;
        setStatus("idle");
        markDirty();
        sync();
        return true;
    }

    void abort() {
        phase = Phase.IDLE;
        sets = 0;
        recipeId = null;
        energyHave = 0L;
        energyNeeded = 0L;
        lastPermille = -1;
        soundPlayed = false;
        setStatus("idle");
        markDirty();
        sync();
    }

    private void setStatus(String value) {
        if (value != null && !value.equals(status)) {
            status = value;
            sync();
        }
    }

    void sync() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
        markDirty();
    }

    // ------------------------------------------------------------------ inventory

    @Override
    public int getSizeInventory() {
        return INVENTORY_SIZE;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < slots.length ? slots[index] : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int amount) {
        if (index < 0 || index >= slots.length || slots[index] == null || amount <= 0) {
            return null;
        }
        ItemStack stack = slots[index];
        int take = Math.min(amount, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = take;
        stack.stackSize -= take;
        if (stack.stackSize <= 0) {
            slots[index] = null;
        }
        if (index == StarForgeRules.SLOT_WORK || index == StarForgeRules.SLOT_MATTER) {
            gather = 0;
        }
        markDirty();
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        if (index < 0 || index >= slots.length) {
            return null;
        }
        ItemStack stack = slots[index];
        slots[index] = null;
        if (stack != null) {
            markDirty();
        }
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= slots.length) {
            return;
        }
        slots[index] = stack == null || stack.stackSize <= 0 ? null : stack;
        if (index == StarForgeRules.SLOT_WORK || index == StarForgeRules.SLOT_MATTER) {
            gather = 0;
        }
        markDirty();
        if (index == StarForgeRules.SLOT_WORK || index == StarForgeRules.SLOT_OVERCLOCK
            || index == StarForgeRules.SLOT_REGULATOR) {
            sync();
        }
    }

    @Override
    public String getInventoryName() {
        return "container.star_forge";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        if (index == StarForgeRules.SLOT_WORK) {
            return slotFor(stack) == StarForgeRules.SLOT_WORK;
        }
        if (index == StarForgeRules.SLOT_MATTER) {
            return acceptsMatter(stack);
        }
        if (index == StarForgeRules.SLOT_OUTPUT) {
            return false;
        }
        if (index == StarForgeRules.SLOT_OVERCLOCK) {
            return stack.getItem() == ForgeMaterials.FORGE_OVERCLOCK;
        }
        if (index == StarForgeRules.SLOT_REGULATOR) {
            return stack.getItem() == ForgeMaterials.FORGE_REGULATOR;
        }
        return false;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (worldObj == null || player == null) {
            return false;
        }
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
            && worldObj.getBlock(xCoord, yCoord, zCoord) == ForgeBlocks.STAR_FORGE
            && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return AUTOMATION_SLOTS;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return slot >= StarForgeRules.SLOT_WORK && slot < StarForgeRules.SLOT_OUTPUT
            && slotFor(stack) == slot
            && isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return slot == StarForgeRules.SLOT_OUTPUT;
    }

    /** Empties all five slots and returns the stacks once (block break). */
    public java.util.List<ItemStack> drain() {
        java.util.List<ItemStack> result = new java.util.ArrayList<ItemStack>(INVENTORY_SIZE);
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                result.add(slots[i]);
                slots[i] = null;
            }
        }
        if (!result.isEmpty()) {
            markDirty();
        }
        return result;
    }

    // ------------------------------------------------------------------ NBT and sync

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    public void writeState(NBTTagCompound tag) {
        NBTTagList inventory = new NBTTagList();
        for (int i = 0; i < 3; i++) {
            if (slots[i] != null) {
                NBTTagCompound stackTag = new NBTTagCompound();
                stackTag.setByte("Slot", (byte) i);
                slots[i].writeToNBT(stackTag);
                inventory.appendTag(stackTag);
            }
        }
        tag.setTag("Inventory", inventory);
        NBTTagList upgrades = new NBTTagList();
        for (int i = 3; i < 5; i++) {
            if (slots[i] != null) {
                NBTTagCompound stackTag = new NBTTagCompound();
                stackTag.setByte("Slot", (byte) (i - 3));
                slots[i].writeToNBT(stackTag);
                upgrades.appendTag(stackTag);
            }
        }
        tag.setTag("Upgrades", upgrades);
        writeProgress(tag);
    }

    public void readState(NBTTagCompound tag) {
        for (int i = 0; i < slots.length; i++) {
            slots[i] = null;
        }
        NBTTagList inventory = tag.getTagList("Inventory", 10);
        for (int i = 0; i < inventory.tagCount(); i++) {
            NBTTagCompound stackTag = inventory.getCompoundTagAt(i);
            int slot = stackTag.getByte("Slot") & 255;
            if (slot >= 0 && slot < 3) {
                slots[slot] = ItemStack.loadItemStackFromNBT(stackTag);
            }
        }
        NBTTagList upgrades = tag.getTagList("Upgrades", 10);
        for (int i = 0; i < upgrades.tagCount(); i++) {
            NBTTagCompound stackTag = upgrades.getCompoundTagAt(i);
            int slot = stackTag.getByte("Slot") & 255;
            if (slot >= 0 && slot < 2) {
                slots[slot + 3] = ItemStack.loadItemStackFromNBT(stackTag);
            }
        }
        readProgress(tag);
        timer = 0;
        gather = 0;
        soundPlayed = false;
        clear = false;
    }

    private void writeProgress(NBTTagCompound tag) {
        tag.setString("Phase", phase.name());
        tag.setLong("Start", startTick);
        tag.setInteger("Duration", duration);
        tag.setLong("Need", energyNeeded);
        tag.setLong("Have", energyHave);
        tag.setInteger("Sets", sets);
        if (recipeId != null) {
            tag.setString("Recipe", recipeId);
        }
        tag.setString("Event", event.name());
        tag.setString("Tier", tier.id());
        tag.setLong("Done", doneTick);
        tag.setString("DoneEvent", doneEvent.name());
        tag.setString("DoneTier", doneTier.id());
        tag.setInteger("Pylons", pylons);
        if (shownFormed) {
            tag.setBoolean("Formed", true);
        }
        tag.setLong("FormedAt", formedAt);
        tag.setString("Status", status);
        tag.setInteger("Permille", lastPermille);
    }

    private void readProgress(NBTTagCompound tag) {
        this.phase = "CHARGE".equals(tag.getString("Phase")) ? Phase.CHARGE : Phase.IDLE;
        this.startTick = tag.getLong("Start");
        this.duration = tag.getInteger("Duration");
        this.energyNeeded = tag.getLong("Need");
        this.energyHave = tag.getLong("Have");
        this.sets = tag.getInteger("Sets");
        String recipe = tag.getString("Recipe");
        this.recipeId = recipe == null || recipe.isEmpty() ? null : recipe;
        this.event = ForgeRecipe.Event.byName(tag.getString("Event"));
        SccTier loadedTier = SccTier.byId(tag.getString("Tier"));
        this.tier = loadedTier == null ? SccTier.RED_DWARF : loadedTier;
        this.doneTick = tag.hasKey("Done") ? tag.getLong("Done") : -1000L;
        this.doneEvent = ForgeRecipe.Event.byName(tag.getString("DoneEvent"));
        SccTier loadedDoneTier = SccTier.byId(tag.getString("DoneTier"));
        this.doneTier = loadedDoneTier == null ? SccTier.RED_DWARF : loadedDoneTier;
        this.pylons = tag.getInteger("Pylons");
        this.shownFormed = tag.getBoolean("Formed");
        this.formed = this.shownFormed;
        this.formedAt = tag.hasKey("FormedAt") ? tag.getLong("FormedAt") : -1000L;
        String loadedStatus = tag.getString("Status");
        this.status = loadedStatus == null || loadedStatus.isEmpty() ? "idle" : loadedStatus;
        this.lastPermille = tag.hasKey("Permille") ? tag.getInteger("Permille") : -1;
        // Force the lit block metadata to be refreshed once on the first tick after loading.
        this.lastLit = phase != Phase.CHARGE;
    }

    private void writeSyncState(NBTTagCompound tag) {
        writeProgress(tag);
    }

    private void readSyncState(NBTTagCompound tag) {
        readProgress(tag);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeSyncState(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        readSyncState(pkt.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord);
        }
    }

    /** Exposed for the client screen and tests; no client classes are referenced here. */
    public boolean isCharging() {
        return phase == Phase.CHARGE;
    }

    @Override
    public net.minecraft.util.AxisAlignedBB getRenderBoundingBox() {
        return net.minecraft.util.AxisAlignedBB
            .getBoundingBox(xCoord - 8.0D, yCoord - 2.0D, zCoord - 8.0D, xCoord + 9.0D, yCoord + 6.0D, zCoord + 9.0D);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 96.0D * 96.0D;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
