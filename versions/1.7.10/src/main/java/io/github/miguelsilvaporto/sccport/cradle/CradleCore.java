/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle state machine adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/StellarCradleBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

/**
 * Pure server logic of the Stellar Cradle: formation, inventory, ignition, star life,
 * supernova, pulsar, collapse, black hole feeding/merging/interference, Chronon, keep burning,
 * order food, NBT, automation and settings. The tile entity only connects it to the world.
 */
public final class CradleCore {

    public static final int SLOT_SEED = 0;
    public static final int SLOT_MATTER = 1;
    public static final int SLOT_OUTPUT = 2;
    public static final int SLOTS = 3;
    public static final int FILTER_SLOTS = 9;

    public static final int IGNITE_TICKS = 60;
    public static final int SUPERNOVA_TICKS = 200;
    public static final int COLLAPSE_TICKS = 72;
    public static final int PULSE_PERIOD = 40;
    public static final long CHARGE_PER_TICK = 250000L;
    public static final long BUFFER = 1000000L;

    public static final int EVENT_NONE = 0;
    public static final int EVENT_IGNITE = 1;
    public static final int EVENT_DEATH = 2;
    public static final int EVENT_NOVA_HELD = 3;
    public static final int EVENT_NOVA_LOST = 4;
    public static final int EVENT_COLLAPSE = 5;
    public static final int EVENT_EVAPORATE = 6;
    public static final int EVENT_MERGE = 7;

    public static final int[][] CORNERS = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };

    private static final int KEEP_WAIT = 30;
    private static final int FOOD_SECONDS = 30;
    private static final int FOOD_MAX_ORDER = 64;
    private static final int FOOD_WAIT = 10;
    private static final int CHRONON_HOLD_MAX = 4096;
    private static final int BARRIER_WARN = 12000;

    private int size;
    private final ItemStack[] slots = new ItemStack[SLOTS];
    private final Item[] filter = new Item[FILTER_SLOTS];
    private final int[] chrononRing = new int[60];
    private int x;
    private int y;
    private int z;

    private Stage stage = Stage.EMPTY;
    private Stage igniteTarget = Stage.RED_DWARF;
    private long igniteNeed;
    private long igniteHave;
    private long age;
    private long lifespan;
    private long spin;
    private long hunger;
    private long pool;
    private int merges;
    private long holeBorn;
    private long barrierHave;
    private long barrierNeed;
    private int stageTicks;
    private long stageStart;
    private long eventTick = -1000L;
    private int eventKind;
    private long speedRest;
    private long buffer;
    private boolean feeding = true;
    private Stage keepSeed;
    private String keepNote = "";
    private int keepWait;
    private long keepAskedAt = -1L;
    private boolean orderFood;
    private String foodNote = "";
    private int foodWait;
    private long shownRate;
    private int interference = 1000;
    private long remainReal;
    private int feedRate;
    private boolean dying;
    private String status = "noseed";
    private boolean formed;
    private boolean clear;
    private boolean shownFormed;
    private long formedAt = -1000L;
    private long chrononFood;
    private int chrononReady;
    private int chrononRingAt;
    private int chrononSecond;
    private int chrononPerMinute;
    private int surveyTimer;
    private int secondTimer;
    private long sumSecond;
    private long eatenSecond;
    private long netKey;
    private int missingDecks;
    private int missingPillars;
    private boolean siteBlocked;
    private int lifePermille = 1000;
    private int spinPercent = 150;
    private long now;
    private boolean dirty;

    public CradleCore(int size, int x, int y, int z) {
        this.size = normalizeSize(size);
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public CradleCore(int size) {
        this(size, 0, 0, 0);
    }

    public static int normalizeSize(int size) {
        if (size >= 7) {
            return 7;
        }
        if (size >= 5) {
            return 5;
        }
        return 3;
    }

    public int buildSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = normalizeSize(size);
    }

    public void nudgeSurvey() {
        surveyTimer = 0;
    }

    /** Network key computed on the last every-second pass; 0 when there is no controller. */
    public long networkKey() {
        return netKey;
    }

    public boolean isGreat() {
        return size > 3;
    }

    public int mult() {
        return size >= 7 ? 6 : (size >= 5 ? 3 : 1);
    }

    public int clearHeight() {
        return size >= 7 ? 4 : (size >= 5 ? 3 : 2);
    }

    public int reach() {
        return size / 2;
    }

    public void setPosition(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public long packedPos() {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    public boolean consumeDirty() {
        boolean value = dirty;
        dirty = false;
        return value;
    }

    public void markDirty() {
        dirty = true;
    }

    private void sync(CradleWorld world) {
        markDirty();
        if (world != null) {
            world.sync();
        }
    }

    // ------------------------------------------------------------------ getters used by the window and tests

    public Stage stage() {
        return stage;
    }

    public Stage igniteTarget() {
        return igniteTarget;
    }

    public int ignitePermille() {
        if (igniteNeed <= 0L) {
            return Math.min(1000, stageTicks * 1000 / IGNITE_TICKS);
        }
        return (int) Math.min(1000L, igniteHave * 1000L / igniteNeed);
    }

    public int barrierPermille() {
        if (barrierNeed <= 0L) {
            return 1000;
        }
        return (int) Math.min(1000L, barrierHave * 1000L / barrierNeed);
    }

    public long barrierNeed() {
        return barrierNeed;
    }

    public long stageStart() {
        return stageStart;
    }

    public long eventTick() {
        return eventTick;
    }

    public int eventKind() {
        return eventKind;
    }

    public long rate() {
        return shownRate;
    }

    public int interference() {
        return interference;
    }

    public long remaining() {
        return remainReal;
    }

    public int lifePermille() {
        return lifePermille;
    }

    public int spinPercent() {
        return spinPercent;
    }

    public int feedRate() {
        return feedRate;
    }

    public boolean merged() {
        return merges > 0;
    }

    public int merges() {
        return merges;
    }

    public boolean dying() {
        return dying;
    }

    public String status() {
        return status;
    }

    public boolean isFormed() {
        return shownFormed;
    }

    public long formedAt() {
        return formedAt;
    }

    public boolean feeding() {
        return feeding;
    }

    public int missingDecks() {
        return missingDecks;
    }

    public int missingPillars() {
        return missingPillars;
    }

    public boolean siteBlocked() {
        return siteBlocked;
    }

    public int chrononPerMinute() {
        return chrononPerMinute;
    }

    public int chrononReady() {
        return chrononReady;
    }

    public long chrononFood() {
        return chrononFood;
    }

    public int spawnSize() {
        return size;
    }

    public Item filter(int slot) {
        return slot >= 0 && slot < FILTER_SLOTS ? filter[slot] : null;
    }

    public static boolean filterIsFluid(Item item) {
        return CradleFluid.isFluidItem(item);
    }

    public ItemStack slot(int slot) {
        return slot >= 0 && slot < SLOTS ? slots[slot] : null;
    }

    public Stage keepSeed() {
        return keepSeed;
    }

    public String keepNote() {
        return keepNote;
    }

    public boolean awaitingKeepPlan() {
        return keepAskedAt >= 0L && now - keepAskedAt < 1200L;
    }

    public boolean orderFood() {
        return orderFood;
    }

    public String foodNote() {
        return foodNote;
    }

    /** Derived numbers the window needs, same names as the original synced Cfg tag. */
    public int shown(String key) {
        if (key == null) {
            return 0;
        }
        switch (key) {
            case "SunCore":
                return CradleBalance.YELLOW_FUEL_MINUTES * mult();
            case "Neutronium":
                return CradleBalance.PULSAR_FUEL_MINUTES * mult();
            case "DarkMatter":
                return CradleBalance.PULSAR_COLLAPSE_COUNT * mult();
            case "Barrier":
                return (int) Math.min(Integer.MAX_VALUE, CradleBalance.BLUE_BARRIER_FE * mult());
            case "PerItem":
                return (int) CradleBalance.HOLE_FE_PER_ITEM;
            case "PerBucket":
                return (int) CradleBalance.HOLE_FE_PER_BUCKET;
            case "HoleMax":
                return (int) Math.min(Integer.MAX_VALUE, CradleBalance.HOLE_MAX_FE_PER_TICK * mult());
            case "Nova":
                return CradleBalance.SUPERNOVA_YIELD * mult();
            default:
                return 0;
        }
    }

    // ------------------------------------------------------------------ actions from the window

    public void setFilter(int slot, Item item) {
        if (slot < 0 || slot >= FILTER_SLOTS) {
            return;
        }
        if (filter[slot] == item) {
            return;
        }
        filter[slot] = item;
        markDirty();
    }

    public void toggleFeeding() {
        feeding = !feeding;
        markDirty();
    }

    public void cycleKeep() {
        keepSeed = keepSeed == null ? Stage.RED_DWARF
            : (keepSeed == Stage.RED_DWARF ? Stage.YELLOW_STAR
                : (keepSeed == Stage.YELLOW_STAR ? Stage.BLUE_GIANT : null));
        keepNote = "";
        keepWait = 0;
        markDirty();
    }

    public void toggleOrderFood() {
        orderFood = !orderFood;
        foodNote = "";
        foodWait = 0;
        markDirty();
    }

    // ------------------------------------------------------------------ inventory

    public int getSizeInventory() {
        return SLOTS;
    }

    public ItemStack getStack(int slot) {
        return slot >= 0 && slot < SLOTS ? slots[slot] : null;
    }

    public void setStack(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack;
        markDirty();
    }

    public ItemStack decrStackSize(int slot, int amount) {
        if (slot < 0 || slot >= SLOTS || slots[slot] == null || amount <= 0) {
            return null;
        }
        ItemStack stack = slots[slot];
        int take = Math.min(amount, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = take;
        stack.stackSize -= take;
        if (stack.stackSize <= 0) {
            slots[slot] = null;
        }
        markDirty();
        return result;
    }

    public static boolean isFuel(ItemStack stack) {
        return CradleBalance.isFuel(stack);
    }

    private boolean wanted(ItemStack stack) {
        return CradleBalance.wanted(stage, stack);
    }

    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        if (slot == SLOT_SEED) {
            return CradleBalance.seedStage(stack) != null;
        }
        if (slot == SLOT_MATTER) {
            return isFuel(stack);
        }
        return false;
    }

    /** Sided automation: seed into 0, wanted fuel into 1, extract only from 2. */
    public boolean canInsertAutomation(int slot, ItemStack stack) {
        if (slot == SLOT_SEED) {
            return CradleBalance.seedStage(stack) != null;
        }
        if (slot == SLOT_MATTER) {
            return isFuel(stack) && wanted(stack);
        }
        return false;
    }

    public boolean canExtractAutomation(int slot) {
        return slot == SLOT_OUTPUT;
    }

    /** Stack returned while IGNITING because the seeds were consumed at ignition start. */
    public ItemStack ignitingSeed() {
        if (stage != Stage.IGNITING) {
            return null;
        }
        Item item = CradleBalance.seedOf(igniteTarget);
        return item == null ? null : new ItemStack(item, mult());
    }

    /** Slots, consumed ignition seed and stored Chronon, each returned once (block break). */
    public List<ItemStack> drainAll() {
        List<ItemStack> drops = new ArrayList<ItemStack>(SLOTS + 3);
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] != null) {
                drops.add(slots[i]);
                slots[i] = null;
            }
        }
        if (stage == Stage.IGNITING) {
            ItemStack seed = ignitingSeed();
            if (seed != null) {
                drops.add(seed);
            }
            stage = Stage.EMPTY;
            stageTicks = 0;
            igniteNeed = 0L;
            igniteHave = 0L;
        }
        while (chrononReady > 0) {
            int amount = Math.min(64, chrononReady);
            drops.add(new ItemStack(ForgeMaterials.CHRONON, amount));
            chrononReady -= amount;
        }
        if (!drops.isEmpty()) {
            markDirty();
        }
        return drops;
    }

    public List<ItemStack> takeChronons() {
        List<ItemStack> result = new ArrayList<ItemStack>();
        while (chrononReady > 0) {
            int amount = Math.min(64, chrononReady);
            result.add(new ItemStack(ForgeMaterials.CHRONON, amount));
            chrononReady -= amount;
        }
        if (!result.isEmpty()) {
            markDirty();
        }
        return result;
    }

    // ------------------------------------------------------------------ tick

    public void tick(CradleWorld world) {
        if (world == null || !world.blockLoaded(x, y, z)) {
            return;
        }
        now = world.gameTime();
        if (surveyTimer-- <= 0) {
            surveyTimer = 10;
            survey(world);
        }
        boolean active = formed && clear;
        long ticks = active ? clock() : 0L;
        long produced = 0L;
        switch (stage) {
            case EMPTY:
                tickEmpty(world);
                break;
            case IGNITING:
                if (active) {
                    tickIgnite(world);
                } else {
                    waitFor(world);
                }
                break;
            case RED_DWARF:
            case YELLOW_STAR:
            case BLUE_GIANT:
                produced = active ? tickStar(world, ticks) : waitFor(world);
                break;
            case SUPERNOVA:
                tickSupernova(world);
                break;
            case PULSAR:
                produced = active ? tickPulsar(world, ticks) : waitFor(world);
                break;
            case COLLAPSE:
                if (active) {
                    tickCollapse(world);
                } else {
                    waitFor(world);
                }
                break;
            case BLACK_HOLE:
                produced = active ? tickHole(world, ticks) : waitFor(world);
                break;
            default:
                break;
        }
        produced = produced * interference / 1000L;
        deliver(world, produced);
        if (++secondTimer >= 20) {
            secondTimer = 0;
            returnOutput(world);
            everySecond(world);
        }
    }

    private void survey(CradleWorld world) {
        CradleWorld.Formation formation = world.survey();
        if (formation == null || !formation.known()) {
            return;
        }
        boolean countsChanged = formation.missingDecks() != missingDecks || formation.missingPillars() != missingPillars
            || formation.blocked() != siteBlocked;
        missingDecks = formation.missingDecks();
        missingPillars = formation.missingPillars();
        siteBlocked = formation.blocked();
        clear = formation.clear();
        formed = formation.formed();
        if (formed != shownFormed) {
            shownFormed = formed;
            formedAt = world.gameTime();
            world.applyFormed(formed);
            world.invalidateNetwork();
            if (formed) {
                announceFormed(world);
            }
            sync(world);
        } else if (formed) {
            world.applyFormed(true);
        } else if (countsChanged) {
            sync(world);
        }
    }

    private void announceFormed(CradleWorld world) {
        world.playSound("forge_charge", x + 0.5D, y + 1.0D, z + 0.5D, 1.0F, 0.5F);
        world.playSound("forge_complete", x + 0.5D, y + 1.0D, z + 0.5D, 0.8F, 0.45F);
        world.burstAt(x + 0.5D, y + 0.6D, z + 0.5D, 1);
    }

    private long clock() {
        speedRest += CradleConfig.speed();
        long ticks = speedRest / 100L;
        speedRest %= 100L;
        return ticks;
    }

    private long waitFor(CradleWorld world) {
        setStatus(!formed ? "incomplete" : "blocked", world);
        return 0L;
    }

    private void tickEmpty(CradleWorld world) {
        if (!formed) {
            setStatus("incomplete", world);
            return;
        }
        if (!clear) {
            setStatus("blocked", world);
            return;
        }
        ItemStack seedStack = slots[SLOT_SEED];
        Stage seed = CradleBalance.seedStage(seedStack);
        int need = mult();
        if (seed != null && seedStack.stackSize >= need) {
            decrStackSize(SLOT_SEED, need);
            igniteTarget = seed;
            long cost = (long) CradleBalance.igniteFe(seed) * need;
            igniteNeed = world.powerEnabled() ? cost : 0L;
            igniteHave = 0L;
            toStage(Stage.IGNITING, world);
            world.playSound("forge_laser", x + 0.5D, y + 2.0D, z + 0.5D, 0.9F, 0.8F);
            world.playSound("forge_charge", x + 0.5D, y + 2.0D, z + 0.5D, 0.8F, 0.7F);
        } else {
            setStatus("noseed", world);
        }
    }

    private void tickIgnite(CradleWorld world) {
        stageTicks++;
        if (!world.powerEnabled()) {
            igniteHave = igniteNeed;
        }
        if (igniteHave < igniteNeed) {
            long wanted = Math.min(igniteNeed - igniteHave, CHARGE_PER_TICK * mult());
            long got = world.drawPower(wanted, false);
            igniteHave += got;
            setStatus(got <= 0L ? "nopower" : "igniting", world);
            if (stageTicks % 10 == 0) {
                markDirty();
                world.sync();
            }
        } else {
            setStatus("igniting", world);
        }
        if (igniteHave >= igniteNeed && stageTicks >= IGNITE_TICKS) {
            age = 0L;
            lifespan = (long) CradleBalance.lifetimeMinutes(igniteTarget) * 1200L;
            Stage born = igniteTarget;
            toStage(born, world);
            event(EVENT_IGNITE, world);
            world.playSound("forge_complete", x + 0.5D, y + 2.0D, z + 0.5D, 1.0F, 0.6F + born.ordinal() * 0.1F);
            burst(2, world);
            world.awardStarLog("cradle");
            world.log("cradle", "ignited a " + born.id() + " at " + x + ", " + y + ", " + z);
        }
    }

    private long baseLife() {
        return (long) CradleBalance.lifetimeMinutes(stage) * 1200L;
    }

    private long tickStar(CradleWorld world, long ticks) {
        age += ticks;
        if (stage == Stage.YELLOW_STAR) {
            long fuelTicks = (long) CradleBalance.YELLOW_FUEL_MINUTES * 1200L;
            ItemStack matter = slots[SLOT_MATTER];
            if (fuelTicks > 0L && CradleBalance.isSunCore(matter)
                && matter.stackSize >= mult()
                && lifespan - age + fuelTicks <= baseLife()) {
                decrStackSize(SLOT_MATTER, mult());
                lifespan += fuelTicks;
                sync(world);
            }
        }
        if (stage == Stage.BLUE_GIANT) {
            long fuelTicks = (long) CradleBalance.BLUE_FUEL_MINUTES * 1200L;
            ItemStack matter = slots[SLOT_MATTER];
            if (fuelTicks > 0L && age < lifespan && CradleBalance.isNeutronium(matter) && matter.stackSize >= mult()) {
                decrStackSize(SLOT_MATTER, mult());
                age = Math.min(lifespan, age + fuelTicks);
                sync(world);
            }
        }
        if (age >= lifespan) {
            if (stage == Stage.BLUE_GIANT) {
                startSupernova(world);
            } else {
                die(world);
            }
            return 0L;
        }
        setStatus("burning", world);
        long rate;
        if (stage == Stage.YELLOW_STAR) {
            rate = isDay(world) ? (long) (CradleBalance.YELLOW_FE_PER_TICK * CradleBalance.YELLOW_DAY_BONUS)
                : CradleBalance.YELLOW_FE_PER_TICK;
        } else if (stage == Stage.BLUE_GIANT) {
            rate = CradleBalance.BLUE_FE_PER_TICK;
        } else {
            rate = CradleBalance.RED_FE_PER_TICK;
        }
        return rate * mult();
    }

    private static boolean isDay(CradleWorld world) {
        long day = world.dayTime() % 24000L;
        return day < 12300L || day > 23850L;
    }

    private void die(CradleWorld world) {
        world.log("cradle", "a " + stage.id() + " burned out at " + x + ", " + y + ", " + z);
        toStage(Stage.EMPTY, world);
        event(EVENT_DEATH, world);
        world.playSound("forge_complete", x + 0.5D, y + 2.0D, z + 0.5D, 0.8F, 0.5F);
        burst(2, world);
    }

    private void startSupernova(CradleWorld world) {
        barrierNeed = world.powerEnabled() ? CradleBalance.BLUE_BARRIER_FE * mult() : 0L;
        barrierHave = 0L;
        toStage(Stage.SUPERNOVA, world);
        world.playSound("forge_charge", x + 0.5D, y + 2.0D, z + 0.5D, 1.2F, 0.6F);
        world.playSound("forge_laser", x + 0.5D, y + 2.0D, z + 0.5D, 1.0F, 0.6F);
    }

    private void tickSupernova(CradleWorld world) {
        stageTicks++;
        if (!formed) {
            loseSupernova(world);
            return;
        }
        if (!world.powerEnabled()) {
            barrierHave = barrierNeed;
        }
        if (barrierHave < barrierNeed) {
            long perTick = Math.max(1L, barrierNeed / 150L);
            long got = world.drawPower(Math.min(barrierNeed - barrierHave, perTick), false);
            barrierHave += got;
            if (stageTicks % 5 == 0) {
                markDirty();
                world.sync();
            }
        }
        setStatus(barrierHave >= barrierNeed ? "barrier" : "supernova", world);
        if (stageTicks == 186) {
            world.playSound("forge_supernova", x + 0.5D, y + 2.0D, z + 0.5D, 1.4F, 0.9F);
        }
        if (stageTicks >= SUPERNOVA_TICKS) {
            if (barrierHave >= barrierNeed) {
                holdSupernova(world);
            } else {
                loseSupernova(world);
            }
        }
    }

    private void holdSupernova(CradleWorld world) {
        int count = CradleBalance.SUPERNOVA_YIELD * mult();
        if (count > 0) {
            ItemStack yield = new ItemStack(ForgeMaterials.NEUTRONIUM, count);
            ItemStack output = slots[SLOT_OUTPUT];
            if (output == null) {
                slots[SLOT_OUTPUT] = yield;
                yield = null;
            } else if (output.getItem() == yield.getItem()) {
                int room = Math.min(64, output.getMaxStackSize()) - output.stackSize;
                int moved = Math.min(room, yield.stackSize);
                if (moved > 0) {
                    output.stackSize += moved;
                    yield.stackSize -= moved;
                }
            }
            if (yield != null && yield.stackSize > 0) {
                world.dropItem(x + 0.5D, y + 1.2D, z + 0.5D, yield);
            }
        }
        spin = 0L;
        toStage(Stage.PULSAR, world);
        event(EVENT_NOVA_HELD, world);
        burst(3, world);
        world.awardStarLog("supernova");
        world.awardStarLog("pulsar");
        world.log("cradle", "supernova contained at " + x + ", " + y + ", " + z + " - a pulsar remains");
    }

    private void loseSupernova(CradleWorld world) {
        toStage(Stage.EMPTY, world);
        event(EVENT_NOVA_LOST, world);
        burst(3, world);
        if (isGreat()) {
            int r = reach();
            for (int dx = -r; dx <= r; dx += 2 * r) {
                for (int dz = -r; dz <= r; dz += 2 * r) {
                    for (int dy = 1; dy <= pillarHeight(); dy++) {
                        world.destroyPart(dx, dy, dz);
                    }
                }
            }
        } else {
            for (int[] corner : CORNERS) {
                world.destroyPart(corner[0], 1, corner[1]);
            }
        }
        if (CradleConfig.blast()) {
            world.explode();
        }
        world.log("cradle", "supernova NOT contained at " + x + ", " + y + ", " + z + " - the coils broke");
        survey(world);
    }

    private int pillarHeight() {
        return size >= 5 ? 2 : 1;
    }

    private double spinFactor() {
        long spinDown = Math.max(1L, (long) CradleBalance.PULSAR_SPIN_DOWN_MINUTES * 1200L);
        return 1.5D - Math.min(1.0D, (double) spin / spinDown);
    }

    private long tickPulsar(CradleWorld world, long ticks) {
        long spinDown = (long) CradleBalance.PULSAR_SPIN_DOWN_MINUTES * 1200L;
        spin = Math.min(spinDown, spin + ticks);
        ItemStack matter = slots[SLOT_MATTER];
        int m = mult();
        if (CradleBalance.isDarkMatter(matter) && matter.stackSize >= CradleBalance.PULSAR_COLLAPSE_COUNT * m) {
            decrStackSize(SLOT_MATTER, CradleBalance.PULSAR_COLLAPSE_COUNT * m);
            toStage(Stage.COLLAPSE, world);
            world.playSound("forge_charge", x + 0.5D, y + 2.0D, z + 0.5D, 1.0F, 0.5F);
            return 0L;
        }
        long fuelTicks = (long) CradleBalance.PULSAR_FUEL_MINUTES * 1200L;
        if (fuelTicks > 0L && CradleBalance.isNeutronium(matter) && spin >= fuelTicks && matter.stackSize >= m) {
            decrStackSize(SLOT_MATTER, m);
            spin -= fuelTicks;
            sync(world);
        }
        setStatus("pulsing", world);
        long gameTime = world.gameTime();
        if (gameTime % PULSE_PERIOD == 0L) {
            world.playSound("harvester_pulse", x + 0.5D, y + 2.0D, z + 0.5D, 0.35F, 1.4F);
        }
        if (gameTime % PULSE_PERIOD >= 20L) {
            return 0L;
        }
        double moon = world.moonPhase() == 0 ? CradleBalance.PULSAR_FULL_MOON_BONUS : 1.0D;
        return (long) (CradleBalance.PULSAR_FE_PER_TICK * spinFactor() * moon * 2.0D) * m;
    }

    private void tickCollapse(CradleWorld world) {
        stageTicks++;
        setStatus("collapse", world);
        if (stageTicks == 40) {
            world.playSound("forge_collapse", x + 0.5D, y + 2.0D, z + 0.5D, 1.4F, 0.85F);
        }
        if (stageTicks >= COLLAPSE_TICKS) {
            hunger = 0L;
            pool = 0L;
            merges = 0;
            holeBorn = world.gameTime();
            toStage(Stage.BLACK_HOLE, world);
            event(EVENT_COLLAPSE, world);
            burst(4, world);
            world.awardStarLog("singularity");
            world.log("cradle", "a pulsar collapsed into a black hole at " + x + ", " + y + ", " + z);
        }
    }

    public long holeCap() {
        long bonus = Math.max(0, CradleConfig.holeMergeBonus());
        return (CradleBalance.HOLE_MAX_FE_PER_TICK + (long) merges * bonus) * mult();
    }

    /** FE waiting in the core buffer because neither adjacent machines nor the network took it. */
    public long buffer() {
        return buffer;
    }

    private long tickHole(CradleWorld world, long ticks) {
        long cap = holeCap();
        if (feeding && world.gameTime() % 10L == 0L) {
            feed(world, cap);
        }
        if (pool > 0L) {
            long take = Math.min(pool, cap);
            pool -= take;
            hunger = 0L;
            setStatus("feeding", world);
            double moon = world.moonPhase() == 4 ? CradleBalance.HOLE_NEW_MOON_BONUS : 1.0D;
            return (long) (take * moon);
        }
        hunger += ticks;
        setStatus(hasFilter() && feeding ? "hungry" : "nofilter", world);
        if (hunger >= (long) CradleBalance.HOLE_HAWKING_MINUTES * 1200L) {
            evaporate(world);
        }
        return 0L;
    }

    private boolean hasFilter() {
        for (Item item : filter) {
            if (item != null) {
                return true;
            }
        }
        return false;
    }

    private void feed(CradleWorld world, long cap) {
        long target = cap * 20L;
        if (pool >= target || !world.networkOnline()) {
            return;
        }
        long fePerBucket = CradleBalance.HOLE_FE_PER_BUCKET;
        for (Item item : filter) {
            if (item == null || pool >= target) {
                continue;
            }
            if (world.isFluidItem(item)) {
                if (fePerBucket > 0L) {
                    long needMb = (target - pool) * 1000L / fePerBucket + 1L;
                    long drained = world.drainFluid(item, Math.min(64000L, needMb), false);
                    if (drained > 0L) {
                        long gain = drained * fePerBucket / 1000L;
                        pool = addCapped(pool, gain);
                        addEaten(Math.max(1, (int) Math.min(Integer.MAX_VALUE, drained / 1000L)));
                        digestChronon(drained);
                    }
                }
                continue;
            }
            long value = CradleBalance.holeValue(item);
            if (value <= 0L) {
                continue;
            }
            while (pool < target) {
                long missing = target - pool;
                long need = (missing + value - 1L) / value;
                int want = (int) Math.min(64L, Math.max(1L, need));
                ItemStack got = world.extractNetwork(item, want);
                if (got == null || got.getItem() == null || got.stackSize <= 0) {
                    break;
                }
                if (got.getItem() != item) {
                    ItemStack remainder = world.insertNetwork(got);
                    if (remainder != null && remainder.stackSize > 0) {
                        world.dropItem(x + 0.5D, y + 1.2D, z + 0.5D, remainder);
                    }
                    break;
                }
                int take = Math.min(got.stackSize, want);
                if (got.stackSize > take) {
                    ItemStack extra = got.splitStack(got.stackSize - take);
                    ItemStack remainder = world.insertNetwork(extra);
                    if (remainder != null && remainder.stackSize > 0) {
                        world.dropItem(x + 0.5D, y + 1.2D, z + 0.5D, remainder);
                    }
                }
                long gain = value > 0L && take > Long.MAX_VALUE / value ? Long.MAX_VALUE : value * take;
                pool = addCapped(pool, gain);
                addEaten(take);
                digestChronon((long) take * 1000L);
                markDirty();
            }
        }
    }

    private static long addCapped(long current, long add) {
        return add > 0L && current > Long.MAX_VALUE - add ? Long.MAX_VALUE : current + add;
    }

    private void addEaten(int count) {
        eatenSecond = Math.min(Integer.MAX_VALUE, eatenSecond + Math.max(0, count));
    }

    private void digestChronon(long units) {
        int perChronon = CradleConfig.foodPerChronon();
        if (perChronon <= 0 || units <= 0L) {
            return;
        }
        chrononFood = addCapped(chrononFood, units);
        long per = (long) perChronon * 1000L;
        if (chrononFood >= per) {
            long made = chrononFood / per;
            made = Math.min(made, Math.max(0L, CHRONON_HOLD_MAX - (long) chrononReady));
            chrononFood -= made * per;
            chrononReady = (int) Math.min(CHRONON_HOLD_MAX, chrononReady + made);
            chrononSecond += (int) Math.min(Integer.MAX_VALUE, made);
            markDirty();
        }
    }

    /** What had to stay here goes into the network as soon as there is room, whatever the star is doing. */
    private void returnOutput(CradleWorld world) {
        ItemStack kept = slots[SLOT_OUTPUT];
        if (kept == null || kept.stackSize <= 0 || !world.networkOnline()) {
            return;
        }
        ItemStack rest = world.insertNetwork(kept.copy());
        int left = rest == null ? 0 : rest.stackSize;
        if (left == kept.stackSize) {
            return;
        }
        if (left <= 0) {
            slots[SLOT_OUTPUT] = null;
        } else {
            kept.stackSize = left;
        }
        markDirty();
        world.sync();
    }

    private void deliverChronon(CradleWorld world) {
        if (chrononReady <= 0) {
            return;
        }
        int before = chrononReady;
        if (world.networkOnline()) {
            while (chrononReady > 0) {
                int chunk = Math.min(64, chrononReady);
                ItemStack offer = new ItemStack(ForgeMaterials.CHRONON, chunk);
                ItemStack remainder = world.insertNetwork(offer);
                int accepted = chunk - (remainder == null ? 0 : remainder.stackSize);
                if (accepted <= 0) {
                    break;
                }
                chrononReady -= accepted;
                if (accepted < chunk) {
                    break;
                }
            }
        }
        if (chrononReady > 0) {
            ItemStack output = slots[SLOT_OUTPUT];
            if (output == null) {
                int amount = Math.min(64, chrononReady);
                slots[SLOT_OUTPUT] = new ItemStack(ForgeMaterials.CHRONON, amount);
                chrononReady -= amount;
            } else if (output.getItem() == ForgeMaterials.CHRONON
                && output.stackSize < Math.min(64, output.getMaxStackSize())) {
                    int amount = Math.min(chrononReady, Math.min(64, output.getMaxStackSize()) - output.stackSize);
                    output.stackSize += amount;
                    chrononReady -= amount;
                }
        }
        if (chrononReady != before) {
            markDirty();
            world.sync();
        }
    }

    private void evaporate(CradleWorld world) {
        world.log("cradle", "a black hole evaporated at " + x + ", " + y + ", " + z);
        toStage(Stage.EMPTY, world);
        event(EVENT_EVAPORATE, world);
        burst(4, world);
        world.playSound("forge_collapse", x + 0.5D, y + 2.0D, z + 0.5D, 0.8F, 1.4F);
    }

    private void deliver(CradleWorld world, long produced) {
        sumSecond += produced;
        long amount = produced + buffer;
        if (amount <= 0L) {
            return;
        }
        long pushed = world.pushOut(amount);
        if (pushed > 0L) {
            amount -= Math.min(amount, pushed);
            if (amount <= 0L) {
                if (buffer != 0L) {
                    buffer = 0L;
                    markDirty();
                }
                return;
            }
        }
        long accepted = world.givePower(amount);
        long left = Math.max(0L, amount - Math.max(0L, accepted));
        long nextBuffer = Math.min(BUFFER, left);
        if (nextBuffer != buffer) {
            buffer = nextBuffer;
            markDirty();
        }
    }

    // ------------------------------------------------------------------ every second

    private void everySecond(CradleWorld world) {
        netKey = world.networkKey();
        interfere(world);
        mergeHoles(world);
        shownRate = sumSecond / 20L;
        sumSecond = 0L;
        feedRate = (int) Math.min(Integer.MAX_VALUE, eatenSecond);
        eatenSecond = 0;
        int speed = CradleConfig.speed();
        switch (stage) {
            case RED_DWARF:
            case YELLOW_STAR:
            case BLUE_GIANT:
                if (stage == Stage.BLUE_GIANT) {
                    barrierNeed = world.powerEnabled() ? CradleBalance.BLUE_BARRIER_FE * mult() : 0L;
                }
                long left = Math.max(0L, lifespan - age);
                lifePermille = (int) Math.min(1000L, left * 1000L / Math.max(1L, baseLife()));
                remainReal = left * 100L / speed;
                break;
            case SUPERNOVA:
                remainReal = Math.max(0L, (long) SUPERNOVA_TICKS - stageTicks);
                lifePermille = 1000 - barrierPermille();
                break;
            case PULSAR:
                long spinDown = Math.max(1L, (long) CradleBalance.PULSAR_SPIN_DOWN_MINUTES * 1200L);
                remainReal = Math.max(0L, spinDown - spin) * 100L / speed;
                lifePermille = (int) Math.min(1000L, Math.max(0L, spinDown - spin) * 1000L / spinDown);
                break;
            case COLLAPSE:
                remainReal = Math.max(0L, (long) COLLAPSE_TICKS - stageTicks);
                lifePermille = 1000;
                break;
            case BLACK_HOLE:
                long hawking = (long) CradleBalance.HOLE_HAWKING_MINUTES * 1200L;
                long leftHunger = Math.max(0L, hawking - hunger);
                lifePermille = (int) Math.min(1000L, leftHunger * 1000L / Math.max(1L, hawking));
                remainReal = leftHunger * 100L / speed;
                break;
            default:
                remainReal = -1L;
                lifePermille = 1000;
        }
        spinPercent = (int) Math.round(spinFactor() * 100.0D);
        boolean dyingNow = stage == Stage.RED_DWARF || stage == Stage.YELLOW_STAR
            || stage == Stage.BLUE_GIANT
            || stage == Stage.BLACK_HOLE ? lifePermille < 100 : stage == Stage.SUPERNOVA;
        if (dyingNow != dying) {
            dying = dyingNow;
            world.updateRedstone(dying);
        }
        chrononRing[chrononRingAt] = chrononSecond;
        chrononRingAt = (chrononRingAt + 1) % chrononRing.length;
        chrononSecond = 0;
        int total = 0;
        for (int value : chrononRing) {
            total += value;
        }
        chrononPerMinute = total;
        deliverChronon(world);
        String oldKeep = keepNote;
        String oldFood = foodNote;
        keepBurning(world);
        orderFood(world);
        if (stage.live() || buffer > 0L || !oldKeep.equals(keepNote) || !oldFood.equals(foodNote)) {
            sync(world);
        }
    }

    private boolean near(CradleCore other) {
        if (other == this || other == null) {
            return false;
        }
        if (netKey != 0L && netKey == other.netKey) {
            return true;
        }
        long range = CradleConfig.range();
        long dx = (long) other.x - x;
        long dy = (long) other.y - y;
        long dz = (long) other.z - z;
        return dx * dx + dy * dy + dz * dz <= range * range;
    }

    private boolean ahead(CradleCore other) {
        long mine = potential();
        long theirs = other.potential();
        if (mine != theirs) {
            return theirs > mine;
        }
        return other.packedPos() < packedPos();
    }

    public long potential() {
        switch (stage) {
            case RED_DWARF:
                return CradleBalance.RED_FE_PER_TICK * mult();
            case YELLOW_STAR:
                return CradleBalance.YELLOW_FE_PER_TICK * mult();
            case BLUE_GIANT:
            case SUPERNOVA:
                return CradleBalance.BLUE_FE_PER_TICK * mult();
            case PULSAR:
                return (long) (CradleBalance.PULSAR_FE_PER_TICK * spinFactor()) * mult();
            case COLLAPSE:
            case BLACK_HOLE:
                return holeCap();
            default:
                return 0L;
        }
    }

    private void interfere(CradleWorld world) {
        int ahead = 0;
        if (potential() > 0L) {
            for (CradleCore other : world.loadedCradles()) {
                if (other != null && near(other) && other.potential() > 0L && ahead(other)) {
                    ahead++;
                }
            }
        }
        int value = (int) Math.round(1000.0D * Math.pow(0.5D, Math.min(ahead, 20)));
        if (value != interference) {
            interference = value;
            sync(world);
        }
    }

    private void mergeHoles(CradleWorld world) {
        if (stage != Stage.BLACK_HOLE) {
            return;
        }
        int allowed = CradleConfig.holeMerges();
        if (allowed <= 0) {
            return;
        }
        long range = CradleConfig.range();
        for (CradleCore other : new ArrayList<CradleCore>(world.loadedCradles())) {
            if (other == null || other == this || other.stage != Stage.BLACK_HOLE) {
                continue;
            }
            long dx = (long) other.x - x;
            long dy = (long) other.y - y;
            long dz = (long) other.z - z;
            if (dx * dx + dy * dy + dz * dz > range * range) {
                continue;
            }
            boolean selfOlder = holeBorn < other.holeBorn
                || (holeBorn == other.holeBorn && packedPos() < other.packedPos());
            CradleCore winner = selfOlder ? this : other;
            CradleCore loser = selfOlder ? other : this;
            if (winner.merges + 1 + loser.merges <= allowed) {
                winner.merges = winner.merges + 1 + loser.merges;
                loser.merges = 0;
                winner.pool = addCapped(winner.pool, loser.pool);
                winner.hunger = 0L;
                winner.event(EVENT_MERGE, world);
                loser.pool = 0L;
                loser.toStage(Stage.EMPTY, world);
                loser.event(EVENT_MERGE, world);
                world.playSound("forge_collapse", winner.x + 0.5D, winner.y + 2.0D, winner.z + 0.5D, 1.2F, 0.7F);
                world.burstAt(loser.x + 0.5D, loser.y + 2.5D, loser.z + 0.5D, 4);
                world.log(
                    "cradle",
                    "black holes merged: " + loser.x
                        + ","
                        + loser.y
                        + ","
                        + loser.z
                        + " into "
                        + winner.x
                        + ","
                        + winner.y
                        + ","
                        + winner.z);
                winner.sync(world);
                loser.sync(world);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ keep burning and order food

    private boolean lacks(int slot, Item item) {
        ItemStack stack = slots[slot];
        return stack == null || stack.stackSize <= 0 || (stack.getItem() == item && stack.stackSize < mult());
    }

    private void keepBurning(CradleWorld world) {
        if (keepSeed == null) {
            keepNote = "";
            return;
        }
        if (keepWait > 0) {
            keepWait--;
        }
        if (!world.networkOnline()) {
            keepNote = "offline";
            return;
        }
        Item need = null;
        int targetSlot = 0;
        switch (stage) {
            case EMPTY:
                if (formed && clear && lacks(SLOT_SEED, CradleBalance.seedOf(keepSeed))) {
                    need = CradleBalance.seedOf(keepSeed);
                    targetSlot = SLOT_SEED;
                }
                break;
            case YELLOW_STAR:
                long yellowFuel = (long) CradleBalance.YELLOW_FUEL_MINUTES * 1200L;
                Item yellowItem = ForgeMaterials.SUN_CORE;
                if (yellowFuel > 0L && lacks(SLOT_MATTER, yellowItem) && lifespan - age + yellowFuel <= baseLife()) {
                    need = yellowItem;
                    targetSlot = SLOT_MATTER;
                }
                break;
            case BLUE_GIANT:
                if (world.powerEnabled() && lifespan - age < BARRIER_WARN
                    && world.powerStored() < CradleBalance.BLUE_BARRIER_FE * mult()) {
                    keepNote = "barrier";
                    return;
                }
                break;
            case PULSAR:
                long pulsarFuel = (long) CradleBalance.PULSAR_FUEL_MINUTES * 1200L;
                Item pulsarItem = ForgeMaterials.NEUTRONIUM;
                if (pulsarFuel > 0L && lacks(SLOT_MATTER, pulsarItem) && spin >= pulsarFuel) {
                    need = pulsarItem;
                    targetSlot = SLOT_MATTER;
                }
                break;
            default:
                break;
        }
        if (need == null) {
            if (!keepNote.startsWith("pulled") && !keepNote.startsWith("ordered")) {
                keepNote = "ready";
            }
            return;
        }
        String id = CradleItems.id(need);
        ItemStack current = slots[targetSlot];
        int missing = Math.max(1, mult() - (current == null ? 0 : current.stackSize));
        ItemStack got = world.extractNetwork(need, missing);
        if (got != null && got.getItem() == need && got.stackSize > 0) {
            if (current == null) {
                slots[targetSlot] = got;
            } else if (current.getItem() == need) {
                current.stackSize += got.stackSize;
            } else {
                ItemStack remainder = world.insertNetwork(got);
                if (remainder != null && remainder.stackSize > 0) {
                    world.dropItem(x + 0.5D, y + 1.2D, z + 0.5D, remainder);
                }
            }
            keepNote = "pulled|" + id;
            keepAskedAt = -1L;
            markDirty();
        } else if (keepWait <= 0) {
            keepWait = KEEP_WAIT;
            boolean requested = world.orderItem(need, missing);
            keepAskedAt = requested ? world.gameTime() : -1L;
            keepNote = (requested ? "ordered|" : "missing|") + id;
        }
    }

    private void orderFood(CradleWorld world) {
        if (!orderFood) {
            foodNote = "";
            return;
        }
        if (stage != Stage.BLACK_HOLE || !feeding) {
            return;
        }
        if (foodWait > 0) {
            foodWait--;
        }
        if (!world.networkOnline() || !formed || !clear) {
            return;
        }
        long cap = holeCap();
        if (pool >= cap * 20L) {
            if (!foodNote.startsWith("ordered")) {
                foodNote = "full";
            }
            return;
        }
        Item candidate = null;
        for (Item item : filter) {
            if (item == null || world.isFluidItem(item) || CradleBalance.holeValue(item) <= 0L) {
                continue;
            }
            if (world.countNetworkItem(item) > 0L) {
                foodNote = "stocked";
                return;
            }
            if (candidate == null) {
                candidate = item;
            }
        }
        if (candidate == null) {
            return;
        }
        String id = CradleItems.id(candidate);
        if (world.orderBusy(candidate)) {
            foodNote = "busy|" + id;
            return;
        }
        if (foodWait <= 0) {
            foodWait = FOOD_WAIT;
            long value = Math.max(1L, CradleBalance.holeValue(candidate));
            long need = (cap * 20L * FOOD_SECONDS + value - 1L) / value;
            int amount = (int) Math.max(1L, Math.min(FOOD_MAX_ORDER, need));
            boolean requested = world.orderItem(candidate, amount);
            if (requested) {
                keepAskedAt = world.gameTime();
            }
            foodNote = (requested ? "ordered|" : "missing|") + id;
        }
    }

    /** Terminal dump equivalent of the original {@code devour}: returns the FE added. */
    public long devour(Item item, long count, CradleWorld world) {
        if (count <= 0L || stage != Stage.BLACK_HOLE) {
            return 0L;
        }
        long value = Math.max(0L, CradleBalance.holeValue(item));
        long gain = value > 0L && count > Long.MAX_VALUE / value ? Long.MAX_VALUE : count * value;
        pool = addCapped(pool, gain);
        addEaten((int) Math.min(Integer.MAX_VALUE, count));
        digestChronon(Math.min(count, Long.MAX_VALUE / 1000L) * 1000L);
        if (gain > 0L) {
            hunger = 0L;
        }
        markDirty();
        if (world != null) {
            world.playSound("forge_collapse", x + 0.5D, y + 2.0D, z + 0.5D, 0.35F, 1.9F);
        }
        return gain;
    }

    // ------------------------------------------------------------------ stage helpers

    private void toStage(Stage next, CradleWorld world) {
        Stage previous = stage;
        stage = next;
        if (previous != next && world != null) {
            world.log("cradle", "stage " + previous.id() + " -> " + next.id() + " at " + x + ", " + y + ", " + z);
        }
        stageTicks = 0;
        stageStart = world == null ? 0L : world.gameTime();
        if (next == Stage.EMPTY) {
            age = 0L;
            lifespan = 0L;
            spin = 0L;
            hunger = 0L;
            pool = 0L;
            merges = 0;
            barrierHave = 0L;
            barrierNeed = 0L;
        }
        sync(world);
    }

    private void event(int kind, CradleWorld world) {
        eventKind = kind;
        eventTick = world == null ? 0L : world.gameTime();
        sync(world);
    }

    private void burst(int kind, CradleWorld world) {
        world.burstAt(x + 0.5D, y + 2.5D, z + 0.5D, kind);
    }

    private void setStatus(String value, CradleWorld world) {
        if (value != null && !value.equals(status)) {
            status = value;
            sync(world);
        }
    }

    // ------------------------------------------------------------------ NBT

    public void writeNBT(NBTTagCompound tag) {
        NBTTagList inventory = new NBTTagList();
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] != null) {
                NBTTagCompound stackTag = new NBTTagCompound();
                stackTag.setByte("Slot", (byte) i);
                slots[i].writeToNBT(stackTag);
                inventory.appendTag(stackTag);
            }
        }
        tag.setTag("Inventory", inventory);
        tag.setInteger("Size", size);
        tag.setString("Stage", stage.name());
        tag.setString("Target", igniteTarget.name());
        tag.setLong("IgniteNeed", igniteNeed);
        tag.setLong("IgniteHave", igniteHave);
        tag.setLong("Age", age);
        tag.setLong("Life", lifespan);
        tag.setLong("Spin", spin);
        tag.setLong("Hunger", hunger);
        tag.setLong("Pool", pool);
        tag.setInteger("Merges", merges);
        tag.setLong("HoleBorn", holeBorn);
        tag.setLong("BarrierHave", barrierHave);
        tag.setLong("BarrierNeed", barrierNeed);
        tag.setInteger("StageTicks", stageTicks);
        tag.setLong("StageStart", stageStart);
        tag.setLong("EventTick", eventTick);
        tag.setInteger("EventKind", eventKind);
        tag.setLong("SpeedRest", speedRest);
        tag.setLong("Buffer", buffer);
        NBTTagList list = new NBTTagList();
        for (Item item : filter) {
            list.appendTag(new NBTTagString(item == null ? "" : CradleItems.id(item)));
        }
        tag.setTag("Filter", list);
        tag.setBoolean("Feeding", feeding);
        if (orderFood) {
            tag.setBoolean("OrderFood", true);
        }
        if (!foodNote.isEmpty()) {
            tag.setString("FoodNote", foodNote);
        }
        if (keepSeed != null) {
            tag.setString("KeepSeed", keepSeed.name());
        }
        if (!keepNote.isEmpty()) {
            tag.setString("KeepNote", keepNote);
        }
        tag.setLong("Rate", shownRate);
        tag.setInteger("Interference", interference);
        tag.setLong("Remain", remainReal);
        tag.setInteger("LifePermille", lifePermille);
        tag.setInteger("SpinPercent", spinPercent);
        tag.setInteger("FeedRate", feedRate);
        if (chrononFood > 0L) {
            tag.setLong("ChrononFood", chrononFood);
        }
        if (chrononReady > 0) {
            tag.setInteger("ChrononReady", chrononReady);
        }
        if (chrononPerMinute > 0) {
            tag.setInteger("ChrononMin", chrononPerMinute);
        }
        tag.setBoolean("Dying", dying);
        tag.setString("Status", status);
        if (shownFormed) {
            tag.setBoolean("Formed", true);
        }
        tag.setInteger("GcDecks", missingDecks);
        tag.setInteger("GcPillars", missingPillars);
        tag.setBoolean("GcBlocked", siteBlocked);
        tag.setLong("FormedAt", formedAt);
    }

    public void readNBT(NBTTagCompound tag) {
        for (int i = 0; i < slots.length; i++) {
            slots[i] = null;
        }
        NBTTagList inventory = tag.getTagList("Inventory", 10);
        for (int i = 0; i < inventory.tagCount(); i++) {
            NBTTagCompound stackTag = inventory.getCompoundTagAt(i);
            int slot = stackTag.getByte("Slot") & 255;
            if (slot >= 0 && slot < SLOTS) {
                slots[slot] = ItemStack.loadItemStackFromNBT(stackTag);
            }
        }
        if (tag.hasKey("Size")) {
            size = normalizeSize(tag.getInteger("Size"));
        }
        stage = Stage.byName(tag.getString("Stage"));
        Stage target = Stage.byName(tag.getString("Target"));
        igniteTarget = target == Stage.EMPTY ? Stage.RED_DWARF : target;
        igniteNeed = Math.max(0L, tag.getLong("IgniteNeed"));
        igniteHave = Math.max(0L, tag.getLong("IgniteHave"));
        age = Math.max(0L, tag.getLong("Age"));
        lifespan = Math.max(0L, tag.getLong("Life"));
        spin = Math.max(0L, tag.getLong("Spin"));
        hunger = Math.max(0L, tag.getLong("Hunger"));
        pool = Math.max(0L, tag.getLong("Pool"));
        merges = tag.hasKey("Merges") ? Math.max(0, tag.getInteger("Merges")) : (tag.getBoolean("Merged") ? 1 : 0);
        holeBorn = tag.getLong("HoleBorn");
        barrierHave = Math.max(0L, tag.getLong("BarrierHave"));
        barrierNeed = Math.max(0L, tag.getLong("BarrierNeed"));
        stageTicks = Math.max(0, tag.getInteger("StageTicks"));
        stageStart = tag.getLong("StageStart");
        eventTick = tag.hasKey("EventTick") ? tag.getLong("EventTick") : -1000L;
        eventKind = tag.getInteger("EventKind");
        speedRest = Math.floorMod(tag.getLong("SpeedRest"), 100L);
        buffer = Math.max(0L, Math.min(BUFFER, tag.getLong("Buffer")));
        NBTTagList list = tag.getTagList("Filter", 8);
        for (int i = 0; i < FILTER_SLOTS; i++) {
            String id = i < list.tagCount() ? list.getStringTagAt(i) : "";
            filter[i] = id == null || id.isEmpty() ? null : CradleItems.byId(id);
        }
        feeding = !tag.hasKey("Feeding") || tag.getBoolean("Feeding");
        keepSeed = keepStage(tag);
        keepNote = tag.hasKey("KeepNote") ? tag.getString("KeepNote") : "";
        orderFood = tag.getBoolean("OrderFood");
        foodNote = tag.hasKey("FoodNote") ? tag.getString("FoodNote") : "";
        shownRate = tag.getLong("Rate");
        interference = tag.hasKey("Interference") ? tag.getInteger("Interference") : 1000;
        remainReal = tag.getLong("Remain");
        lifePermille = tag.hasKey("LifePermille") ? tag.getInteger("LifePermille") : 1000;
        spinPercent = tag.hasKey("SpinPercent") ? tag.getInteger("SpinPercent") : 150;
        feedRate = tag.getInteger("FeedRate");
        chrononFood = Math.max(0L, tag.getLong("ChrononFood"));
        chrononReady = Math.max(0, Math.min(CHRONON_HOLD_MAX, tag.getInteger("ChrononReady")));
        chrononPerMinute = Math.max(0, tag.getInteger("ChrononMin"));
        dying = tag.getBoolean("Dying");
        String loadedStatus = tag.getString("Status");
        status = loadedStatus == null || loadedStatus.isEmpty() ? "noseed" : loadedStatus;
        shownFormed = tag.getBoolean("Formed");
        formed = shownFormed;
        clear = false;
        missingDecks = Math.max(0, tag.getInteger("GcDecks"));
        missingPillars = Math.max(0, tag.getInteger("GcPillars"));
        siteBlocked = tag.getBoolean("GcBlocked");
        formedAt = tag.hasKey("FormedAt") ? tag.getLong("FormedAt") : -1000L;
        surveyTimer = 0;
        secondTimer = 0;
        keepAskedAt = -1L;
    }

    private static Stage keepStage(NBTTagCompound tag) {
        if (!tag.hasKey("KeepSeed")) {
            return null;
        }
        Stage value = Stage.byName(tag.getString("KeepSeed"));
        return value == Stage.RED_DWARF || value == Stage.YELLOW_STAR || value == Stage.BLUE_GIANT ? value : null;
    }

    /** Settings only (diet filter, feeding, order food, keep seed), for the settings card/wrench. */
    public NBTTagCompound captureSettings() {
        boolean anyFilter = false;
        for (Item item : filter) {
            if (item != null) {
                anyFilter = true;
                break;
            }
        }
        if (!anyFilter && feeding && !orderFood && keepSeed == null) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (Item item : filter) {
            list.appendTag(new NBTTagString(item == null ? "" : CradleItems.id(item)));
        }
        tag.setTag("Filter", list);
        tag.setBoolean("Feeding", feeding);
        if (orderFood) {
            tag.setBoolean("OrderFood", true);
        }
        if (keepSeed != null) {
            tag.setString("KeepSeed", keepSeed.name());
        }
        return tag;
    }

    public void applySettings(NBTTagCompound settings) {
        if (settings == null || !settings.hasKey("Filter")) {
            return;
        }
        NBTTagList list = settings.getTagList("Filter", 8);
        for (int i = 0; i < FILTER_SLOTS; i++) {
            String id = i < list.tagCount() ? list.getStringTagAt(i) : "";
            filter[i] = id == null || id.isEmpty() ? null : CradleItems.byId(id);
        }
        feeding = !settings.hasKey("Feeding") || settings.getBoolean("Feeding");
        orderFood = settings.getBoolean("OrderFood");
        keepSeed = keepStage(settings);
        markDirty();
    }
}
