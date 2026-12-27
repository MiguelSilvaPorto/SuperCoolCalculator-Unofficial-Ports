/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Big/Huge Calculation Crafter core adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * star/GreatCrafterBlockEntity.java: survey cache, structure gating of capacity, NBT and sync.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.assembly.CrafterAssembly;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

public class TileEntityGreatCrafter extends TileEntityCalculationCrafter {

    private int size;
    private boolean complete;
    private boolean blocked;
    private int latticePresent;
    private int spirePresent;
    private boolean hasMissing;
    private int missingX, missingY, missingZ;
    private transient boolean surveyed;
    private transient boolean wasComplete;
    private transient long lastSurveyMetaTick = Long.MIN_VALUE;
    private long formedAt = Long.MIN_VALUE;
    private final List<ItemStack> clientPattern = new ArrayList<ItemStack>();

    public TileEntityGreatCrafter() {
        this.size = 3;
    }

    public TileEntityGreatCrafter(int size) {
        this.size = Math.max(3, size);
    }

    public TileEntityGreatCrafter(SccTier tier, int size) {
        super(tier);
        this.size = Math.max(3, size);
    }

    public int size() {
        return size;
    }

    public int units() {
        return size * size;
    }

    public boolean isComplete() {
        return complete;
    }

    public boolean isBlocked() {
        return blocked;
    }

    /** Server total world time when the structure completed; Long.MIN_VALUE means no build pulse. */
    public long formedAt() {
        return formedAt;
    }

    /**
     * Up to nine ingredient stacks of the first job's plan, used for the orbiting pattern.
     * The original keyed by its recipe grid; the port's job stores the plan's taken items.
     */
    public List<ItemStack> patternStacks() {
        if (worldObj != null && worldObj.isRemote) {
            return clientPattern;
        }
        List<ItemStack> result = new ArrayList<ItemStack>();
        if (!jobs.isEmpty()) {
            for (ItemKey key : jobs.get(0)
                .taken()
                .keySet()) {
                if (key == null) {
                    continue;
                }
                ItemStack stack = key.toStack(1);
                if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                    result.add(stack);
                    if (result.size() >= 9) {
                        break;
                    }
                }
            }
        }
        return result;
    }

    public int latticePresent() {
        return latticePresent;
    }

    public int spirePresent() {
        return spirePresent;
    }

    public int latticeMissing() {
        return Math.max(0, size * size - 1 - latticePresent);
    }

    public int spireMissing() {
        return Math.max(0, 4 * Multiblock.pillarHeight(size) - spirePresent);
    }

    public int fullCapacity() {
        return Math.max(1, tier().parallelJobs()) * units();
    }

    @Override
    public int capacity() {
        return complete ? fullCapacity() : 0;
    }

    public boolean hasMissing() {
        return hasMissing;
    }

    public int missingX() {
        return missingX;
    }

    public int missingY() {
        return missingY;
    }

    public int missingZ() {
        return missingZ;
    }

    public String missingText() {
        return hasMissing ? missingX + ", " + missingY + ", " + missingZ : "";
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            super.updateEntity();
            return;
        }
        long time = worldObj.getTotalWorldTime();
        long hash = ((long) xCoord * 73856093L) ^ ((long) yCoord * 19349663L) ^ ((long) zCoord * 83492791L);
        if (!surveyed || Math.floorMod(time + hash, 10L) == 0L) {
            surveyNow();
            surveyed = true;
        }
        super.updateEntity();
        // While formed re-apply FORMED every 40 ticks in case a chunk or blockstate was reloaded.
        if (complete && Math.floorMod(time + hash, 40L) == 0L && lastSurveyMetaTick != time) {
            lastSurveyMetaTick = time;
            Multiblock.applyFormed(worldObj, xCoord, yCoord, zCoord, size, true);
        }
    }

    public void surveyNow() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        Multiblock.Survey result = Multiblock.survey(Multiblock.worldView(worldObj), xCoord, yCoord, zCoord, size);
        if (result == null) {
            return;
        }
        boolean changed = result.complete() != complete || result.blocked() != blocked
            || result.latticePresent() != latticePresent
            || result.spirePresent() != spirePresent
            || result.hasMissing() != hasMissing
            || result.missingX() != missingX
            || result.missingY() != missingY
            || result.missingZ() != missingZ;
        if (!changed) {
            return;
        }
        boolean before = complete;
        complete = result.complete();
        blocked = result.blocked();
        latticePresent = result.latticePresent();
        spirePresent = result.spirePresent();
        hasMissing = result.hasMissing();
        missingX = result.missingX();
        missingY = result.missingY();
        missingZ = result.missingZ();
        applyCoreFormedMeta(complete);
        if (complete && !before) {
            formedAt = worldObj.getTotalWorldTime();
            Multiblock.applyFormed(worldObj, xCoord, yCoord, zCoord, size, true);
            Multiblock.soundFormed(worldObj, xCoord, yCoord, zCoord, true);
        } else if (!complete && before) {
            formedAt = Long.MIN_VALUE;
            Multiblock.applyFormed(worldObj, xCoord, yCoord, zCoord, size, false);
            Multiblock.soundFormed(worldObj, xCoord, yCoord, zCoord, false);
            setActive(false);
        } else if (complete) {
            Multiblock.applyFormed(worldObj, xCoord, yCoord, zCoord, size, true);
        }
        sync();
    }

    private void applyCoreFormedMeta(boolean formed) {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        int next = formed ? meta | CrafterMeta.FORMED : meta & ~CrafterMeta.FORMED;
        if (next != meta) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, next, 2);
        }
    }

    /** Clears FORMED on every part and on the core without removing any block. */
    public void unformStructure() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        complete = false;
        blocked = false;
        latticePresent = 0;
        spirePresent = 0;
        hasMissing = true;
        formedAt = Long.MIN_VALUE;
        Multiblock.applyFormed(worldObj, xCoord, yCoord, zCoord, size, false);
        applyCoreFormedMeta(false);
        Multiblock.soundFormed(worldObj, xCoord, yCoord, zCoord, false);
        setActive(false);
        sync();
    }

    // ---------------------------------------------------------------------------------------------
    // Save/load. Tier is read first by the base class before any job content.
    // ---------------------------------------------------------------------------------------------

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("gcSize", size);
        tag.setBoolean("gcComplete", complete);
        tag.setBoolean("gcBlocked", blocked);
        tag.setInteger("gcDecks", latticePresent);
        tag.setInteger("gcPillars", spirePresent);
        tag.setInteger("gcHasMissing", hasMissing ? 1 : 0);
        tag.setInteger("gcFirstX", missingX);
        tag.setInteger("gcFirstY", missingY);
        tag.setInteger("gcFirstZ", missingZ);
        tag.setLong("gcFormedAt", formedAt);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag == null) {
            return;
        }
        if (tag.hasKey("gcSize")) {
            int savedSize = tag.getInteger("gcSize");
            if (savedSize == 5 || savedSize == 3) {
                size = savedSize;
            }
        }
        complete = tag.getBoolean("gcComplete");
        blocked = tag.getBoolean("gcBlocked");
        latticePresent = Math.max(0, tag.getInteger("gcDecks"));
        spirePresent = Math.max(0, tag.getInteger("gcPillars"));
        hasMissing = tag.getInteger("gcHasMissing") != 0;
        missingX = tag.getInteger("gcFirstX");
        missingY = tag.getInteger("gcFirstY");
        missingZ = tag.getInteger("gcFirstZ");
        formedAt = tag.hasKey("gcFormedAt") ? tag.getLong("gcFormedAt") : Long.MIN_VALUE;
        wasComplete = complete;
    }

    @Override
    public void writeSync(NBTTagCompound tag) {
        super.writeSync(tag);
        tag.setInteger("gcSize", size);
        tag.setBoolean("gcComplete", complete);
        tag.setBoolean("gcBlocked", blocked);
        tag.setInteger("gcDecks", latticePresent);
        tag.setInteger("gcPillars", spirePresent);
        tag.setInteger("gcHasMissing", hasMissing ? 1 : 0);
        tag.setInteger("gcFirstX", missingX);
        tag.setInteger("gcFirstY", missingY);
        tag.setInteger("gcFirstZ", missingZ);
        tag.setLong("gcFormedAt", formedAt);
        NBTTagList pattern = new NBTTagList();
        if (worldObj == null || !worldObj.isRemote) {
            for (ItemStack stack : patternStacks()) {
                NBTTagCompound row = new NBTTagCompound();
                stack.writeToNBT(row);
                pattern.appendTag(row);
            }
        }
        tag.setTag("gcPattern", pattern);
    }

    @Override
    public void readSync(NBTTagCompound tag) {
        super.readSync(tag);
        if (tag == null) {
            return;
        }
        if (tag.hasKey("gcSize")) {
            int savedSize = tag.getInteger("gcSize");
            if (savedSize == 5 || savedSize == 3) {
                size = savedSize;
            }
        }
        complete = tag.getBoolean("gcComplete");
        blocked = tag.getBoolean("gcBlocked");
        latticePresent = Math.max(0, tag.getInteger("gcDecks"));
        spirePresent = Math.max(0, tag.getInteger("gcPillars"));
        hasMissing = tag.getInteger("gcHasMissing") != 0;
        missingX = tag.getInteger("gcFirstX");
        missingY = tag.getInteger("gcFirstY");
        missingZ = tag.getInteger("gcFirstZ");
        formedAt = tag.hasKey("gcFormedAt") ? tag.getLong("gcFormedAt") : Long.MIN_VALUE;
        clientPattern.clear();
        NBTTagList pattern = tag.getTagList("gcPattern", 10);
        for (int i = 0; i < pattern.tagCount() && clientPattern.size() < 9; i++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(pattern.getCompoundTagAt(i));
            if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                clientPattern.add(stack);
            }
        }
    }

    @Override
    public net.minecraft.util.AxisAlignedBB getRenderBoundingBox() {
        double reach = CrafterAssembly.reach(size);
        double inflate = reach + 0.5D;
        return net.minecraft.util.AxisAlignedBB.getBoundingBox(
            xCoord - inflate,
            yCoord,
            zCoord - inflate,
            xCoord + 1.0D + inflate,
            yCoord + 6.0D + reach,
            zCoord + 1.0D + inflate);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 96.0D * 96.0D;
    }
}
