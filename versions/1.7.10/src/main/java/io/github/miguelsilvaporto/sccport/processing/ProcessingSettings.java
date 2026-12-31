/*
 * Processing Calculator settings, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java defaults and ranges.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;

/**
 * Every adjustable setting of the Processing Calculator window. All values are clamped to the
 * limits of the original (batch 1..4096, priority -64..64, fuel keeps 1..64 and 250..64000 mB) and
 * are written to NBT so upgrading, breaking and reloading keep them.
 */
public final class ProcessingSettings {

    public static final int BATCH_MIN = 1;
    public static final int BATCH_MAX = 4096;
    public static final int PRIORITY_MIN = -64;
    public static final int PRIORITY_MAX = 64;
    public static final int FUEL_KEEP_MIN = 1;
    public static final int FUEL_KEEP_MAX = 64;
    public static final int FUEL_FLUID_KEEP_MIN = 250;
    public static final int FUEL_FLUID_KEEP_MAX = 64000;

    /** Module bits of the original ProcessorModules: Routing 1, Supply 2, Pattern 4. */
    public static final int MODULE_ROUTING = 1;
    public static final int MODULE_SUPPLY = 2;
    public static final int MODULE_PATTERN = 4;
    public static final int MODULE_ALL = MODULE_ROUTING | MODULE_SUPPLY | MODULE_PATTERN;

    public enum LockMode {

        OFF("off"),
        RESULT("result"),
        EMPTY("empty"),
        REDSTONE("redstone");

        private final String id;

        LockMode(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public int idInt() {
            return ordinal();
        }

        public LockMode next() {
            LockMode[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        public static LockMode byId(String value) {
            if (value == null) {
                return OFF;
            }
            for (LockMode mode : values()) {
                if (mode.id.equalsIgnoreCase(value) || mode.name()
                    .equalsIgnoreCase(value)) {
                    return mode;
                }
            }
            return OFF;
        }

        public static LockMode byInt(int value) {
            LockMode[] all = values();
            return value >= 0 && value < all.length ? all[value] : OFF;
        }
    }

    private boolean autoPull = true;
    private boolean autoDrain = false;
    /**
     * Pull and Drain did nothing when idle in earlier versions, and Pull was on in every calculator. Chests and
     * unknown machines are therefore only emptied after the player switched the button on himself.
     */
    private boolean pullAny = false;
    private boolean drainAny = false;
    private int batchMultiplier = 1;
    private int priority = 0;
    private LockMode lockMode = LockMode.RESULT;
    private boolean reverseInsert = false;
    private boolean repeatSame = false;
    private int fuelKeep = 8;
    private int fuelFluidKeep = 1000;
    private int modules = 0;
    private boolean alsoJei = false;
    private boolean fuelItem = true;
    private boolean fuelFluid = false;
    private ItemKey fuelItemKey;
    private FluidKey fuelFluidKey;
    private boolean fuelEnergy = false;
    private final SideModes sides = new SideModes();

    public boolean autoPull() {
        return autoPull;
    }

    public void setAutoPull(boolean value) {
        autoPull = value;
        pullAny = value;
    }

    /** True when an idle calculator also empties inventories that are no machine it knows. */
    public boolean pullsFromAny() {
        return autoPull && pullAny;
    }

    public boolean autoDrain() {
        return autoDrain;
    }

    public void setAutoDrain(boolean value) {
        autoDrain = value;
        drainAny = value;
    }

    /** The same as {@link #pullsFromAny()} for the tanks. */
    public boolean drainsFromAny() {
        return autoDrain && drainAny;
    }

    public int batchMultiplier() {
        return batchMultiplier;
    }

    public void setBatchMultiplier(int value) {
        batchMultiplier = clamp(value, BATCH_MIN, BATCH_MAX);
    }

    public int priority() {
        return priority;
    }

    public void setPriority(int value) {
        priority = clamp(value, PRIORITY_MIN, PRIORITY_MAX);
    }

    public LockMode lockMode() {
        return lockMode;
    }

    public void setLockMode(LockMode value) {
        lockMode = value == null ? LockMode.RESULT : value;
    }

    public LockMode cycleLockMode() {
        lockMode = lockMode.next();
        return lockMode;
    }

    public boolean reverseInsert() {
        return reverseInsert;
    }

    public void setReverseInsert(boolean value) {
        reverseInsert = value;
    }

    /** Repeat the same recipe up to the machine's real parallel in one round (default off). */
    public boolean repeatSame() {
        return repeatSame;
    }

    public void setRepeatSame(boolean value) {
        repeatSame = value;
    }

    public int fuelKeep() {
        return fuelKeep;
    }

    public void setFuelKeep(int value) {
        fuelKeep = clamp(value, FUEL_KEEP_MIN, FUEL_KEEP_MAX);
    }

    public int fuelFluidKeep() {
        return fuelFluidKeep;
    }

    public void setFuelFluidKeep(int value) {
        fuelFluidKeep = clamp(value, FUEL_FLUID_KEEP_MIN, FUEL_FLUID_KEEP_MAX);
    }

    public int modules() {
        return modules & MODULE_ALL;
    }

    public boolean hasModule(int bit) {
        return bit != 0 && (modules & bit) == bit;
    }

    public void setModules(int value) {
        modules = value & MODULE_ALL;
    }

    public boolean installModule(int bit) {
        if (bit == 0 || (bit & MODULE_ALL) != bit) {
            return false;
        }
        int before = modules;
        modules |= bit;
        return modules != before;
    }

    public boolean removeModule(int bit) {
        if (bit == 0 || (bit & MODULE_ALL) != bit) {
            return false;
        }
        int before = modules;
        modules &= ~bit;
        return modules != before;
    }

    public boolean patternModule() {
        return hasModule(MODULE_PATTERN);
    }

    public boolean routingModule() {
        return hasModule(MODULE_ROUTING);
    }

    public boolean supplyModule() {
        return hasModule(MODULE_SUPPLY);
    }

    public boolean alsoJei() {
        return alsoJei;
    }

    public void setAlsoJei(boolean value) {
        alsoJei = value;
    }

    public boolean fuelItem() {
        return fuelItem;
    }

    public void setFuelItem(boolean value) {
        fuelItem = value;
    }

    public boolean fuelFluid() {
        return fuelFluid;
    }

    public void setFuelFluid(boolean value) {
        fuelFluid = value;
    }

    /** The item the player chose as fuel (null = none chosen). */
    public ItemKey fuelItemKey() {
        return fuelItemKey;
    }

    public void setFuelItemKey(ItemKey value) {
        fuelItemKey = value;
    }

    public ItemStack fuelItemStack() {
        return fuelItemKey == null ? null : fuelItemKey.toStack(1);
    }

    public void setFuelItemStack(ItemStack stack) {
        setFuelItemKey(stack == null ? null : ItemKey.of(stack));
    }

    public void chooseFuel(ItemKey key) {
        setFuelItemKey(key);
    }

    public void chooseFuel(ItemStack stack) {
        setFuelItemStack(stack);
    }

    /** Alias for the chosen fuel item. */
    public ItemKey chosenFuel() {
        return fuelItemKey;
    }

    public ItemKey chosenFuelItem() {
        return fuelItemKey;
    }

    public ItemKey fuelChoice() {
        return fuelItemKey;
    }

    public ItemKey fuel() {
        return fuelItemKey;
    }

    /** The fluid the player chose as fuel (null = none chosen). */
    public FluidKey fuelFluidKey() {
        return fuelFluidKey;
    }

    public void setFuelFluidKey(FluidKey value) {
        fuelFluidKey = value;
    }

    public Fluid fuelFluidType() {
        return fuelFluidKey == null ? null : fuelFluidKey.getFluid();
    }

    public void setFuelFluid(Fluid value) {
        setFuelFluidKey(value == null ? null : FluidKey.of(value, null));
    }

    public void chooseFuelFluid(Fluid value) {
        setFuelFluid(value);
    }

    public void chooseFuelFluid(FluidKey value) {
        setFuelFluidKey(value);
    }

    public FluidKey chosenFluid() {
        return fuelFluidKey;
    }

    public FluidKey chosenFluidKey() {
        return fuelFluidKey;
    }

    /** Energy push switch (FE). */
    public boolean fuelEnergy() {
        return fuelEnergy;
    }

    public void setFuelEnergy(boolean value) {
        fuelEnergy = value;
    }

    public boolean fe() {
        return fuelEnergy;
    }

    public void setFe(boolean value) {
        setFuelEnergy(value);
    }

    public boolean pushEnergy() {
        return fuelEnergy;
    }

    public void setPushEnergy(boolean value) {
        setFuelEnergy(value);
    }

    public SideModes sides() {
        return sides;
    }

    public boolean sidesManual() {
        for (int kind = 0; kind < SideModes.TYPES; kind++) {
            if (sides.manual(kind)) {
                return true;
            }
        }
        return false;
    }

    public void reset() {
        autoPull = true;
        pullAny = false;
        autoDrain = false;
        drainAny = false;
        batchMultiplier = 1;
        priority = 0;
        lockMode = LockMode.RESULT;
        reverseInsert = false;
        repeatSame = false;
        fuelKeep = 8;
        fuelFluidKeep = 1000;
        modules = 0;
        alsoJei = false;
        fuelItem = true;
        fuelFluid = false;
        fuelItemKey = null;
        fuelFluidKey = null;
        fuelEnergy = false;
        for (int kind = 0; kind < SideModes.TYPES; kind++) {
            sides.reset(kind);
        }
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    public boolean isDefault() {
        return autoPull && !pullAny
            && !autoDrain
            && batchMultiplier == 1
            && priority == 0
            && lockMode == LockMode.RESULT
            && !reverseInsert
            && !repeatSame
            && fuelKeep == 8
            && fuelFluidKeep == 1000
            && modules == 0
            && !alsoJei
            && fuelItem
            && !fuelFluid
            && fuelItemKey == null
            && fuelFluidKey == null
            && !fuelEnergy
            && !sidesManual();
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return tag;
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setBoolean("autoPull", autoPull);
        tag.setBoolean("autoDrain", autoDrain);
        tag.setBoolean("pullAny", pullsFromAny());
        tag.setBoolean("drainAny", drainsFromAny());
        tag.setInteger("batch", batchMultiplier);
        tag.setInteger("priority", priority);
        tag.setString("lockMode", lockMode.id());
        tag.setBoolean("reverseInsert", reverseInsert);
        tag.setBoolean("repeatSame", repeatSame);
        tag.setInteger("fuelKeep", fuelKeep);
        tag.setInteger("fuelFluidKeep", fuelFluidKeep);
        tag.setInteger("modules", modules);
        tag.setBoolean("alsoJei", alsoJei);
        tag.setBoolean("fuelItem", fuelItem);
        tag.setBoolean("fuelFluid", fuelFluid);
        if (fuelItemKey != null) {
            net.minecraft.nbt.NBTTagCompound itemTag = new net.minecraft.nbt.NBTTagCompound();
            fuelItemKey.writeToNBTTag(itemTag, 1);
            tag.setTag("fuelItemKey", itemTag);
        } else {
            tag.removeTag("fuelItemKey");
        }
        if (fuelFluidKey != null) {
            tag.setString("fuelFluidName", fuelFluidKey.getName());
            if (fuelFluidKey.hasTag()) {
                tag.setTag("fuelFluidTag", fuelFluidKey.getTag());
            } else {
                tag.removeTag("fuelFluidTag");
            }
        } else {
            tag.removeTag("fuelFluidName");
            tag.removeTag("fuelFluidTag");
        }
        tag.setBoolean("fuelEnergy", fuelEnergy);
        sides.writeToNBT(tag, "sides");
    }

    public void readFromNBT(NBTTagCompound tag) {
        reset();
        if (tag == null) {
            return;
        }
        if (tag.hasKey("autoPull")) {
            autoPull = tag.getBoolean("autoPull");
        }
        if (tag.hasKey("autoDrain")) {
            autoDrain = tag.getBoolean("autoDrain");
        }
        pullAny = tag.getBoolean("pullAny");
        drainAny = tag.getBoolean("drainAny");
        if (tag.hasKey("batch")) {
            setBatchMultiplier(tag.getInteger("batch"));
        }
        if (tag.hasKey("priority")) {
            setPriority(tag.getInteger("priority"));
        }
        if (tag.hasKey("lockMode")) {
            lockMode = LockMode.byId(tag.getString("lockMode"));
        }
        if (tag.hasKey("reverseInsert")) {
            reverseInsert = tag.getBoolean("reverseInsert");
        }
        if (tag.hasKey("repeatSame")) {
            repeatSame = tag.getBoolean("repeatSame");
        }
        if (tag.hasKey("fuelKeep")) {
            setFuelKeep(tag.getInteger("fuelKeep"));
        }
        if (tag.hasKey("fuelFluidKeep")) {
            setFuelFluidKeep(tag.getInteger("fuelFluidKeep"));
        }
        if (tag.hasKey("modules")) {
            setModules(tag.getInteger("modules"));
        }
        if (tag.hasKey("alsoJei")) {
            alsoJei = tag.getBoolean("alsoJei");
        }
        if (tag.hasKey("fuelItem")) {
            fuelItem = tag.getBoolean("fuelItem");
        }
        if (tag.hasKey("fuelFluid")) {
            fuelFluid = tag.getBoolean("fuelFluid");
        }
        fuelItemKey = null;
        if (tag.hasKey("fuelItemKey")) {
            try {
                net.minecraft.item.ItemStack stack = net.minecraft.item.ItemStack
                    .loadItemStackFromNBT(tag.getCompoundTag("fuelItemKey"));
                if (stack != null) {
                    fuelItemKey = ItemKey.of(stack);
                }
            } catch (Throwable ignored) {
                fuelItemKey = null;
            }
        }
        fuelFluidKey = null;
        if (tag.hasKey("fuelFluidName")) {
            try {
                net.minecraftforge.fluids.Fluid fluid = net.minecraftforge.fluids.FluidRegistry
                    .getFluid(tag.getString("fuelFluidName"));
                net.minecraft.nbt.NBTTagCompound fluidTag = tag.hasKey("fuelFluidTag")
                    ? tag.getCompoundTag("fuelFluidTag")
                    : null;
                if (fluid != null) {
                    fuelFluidKey = FluidKey.of(fluid, fluidTag);
                }
            } catch (Throwable ignored) {
                fuelFluidKey = null;
            }
        }
        if (tag.hasKey("fuelEnergy")) {
            fuelEnergy = tag.getBoolean("fuelEnergy");
        }
        sides.readFromNBT(tag, "sides");
    }

    public ProcessingSettings copy() {
        ProcessingSettings copy = new ProcessingSettings();
        copy.readFromNBT(writeToNBT());
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ProcessingSettings)) {
            return false;
        }
        return writeToNBT().equals(((ProcessingSettings) other).writeToNBT());
    }

    @Override
    public int hashCode() {
        return writeToNBT().hashCode();
    }
}
