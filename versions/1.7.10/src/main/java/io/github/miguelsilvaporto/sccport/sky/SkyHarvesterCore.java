/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sky Harvester state machine adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/SkyHarvesterBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.assembly.HarvesterAssembly;

/**
 * Pure server logic of the single Sky Harvester: formation, lens, status, power, progress,
 * delivery, photon mode and NBT. The tile entity only connects it to the world.
 */
public final class SkyHarvesterCore {

    public static final int SLOT_LENS = 0;
    public static final int SLOT_FIRST_OUTPUT = 1;
    public static final int SLOTS = 1 + 5;
    public static final double LENS_HEIGHT = 3.15D;
    public static final int MASTS = 2;

    private final ItemStack[] slots = new ItemStack[SLOTS];
    private final double[] progress = new double[SkyObject.values().length];
    private int x;
    private int y;
    private int z;
    private Object worldKey;
    private int beams;
    private String status = "nolens";
    private int timer;
    private boolean photon;
    private boolean beamsHidden;
    private long drawing;
    private long producing;
    private int share = 100;
    private double photonRaw;
    private boolean formed;
    private long formedAt = -1000L;
    private boolean mastLit;
    private int surveyTimer;
    private int size = 1;
    private boolean dirty;

    public SkyHarvesterCore() {}

    public SkyHarvesterCore(int size) {
        this.size = HarvesterAssembly.normalizedSize(size);
    }

    public int size() {
        return size;
    }

    public int masts() {
        return HarvesterAssembly.masts(size);
    }

    public double lensHeight() {
        return HarvesterAssembly.lensHeight(size);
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

    public void setWorldKey(Object worldKey) {
        this.worldKey = worldKey;
    }

    public Object worldKey() {
        return worldKey;
    }

    public long packedPos() {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    public void nudgeSurvey() {
        surveyTimer = 0;
    }

    private boolean surveyFormed(SkyHarvesterWorld world) {
        if (size > 1 && (world.gameTime() + packedPos()) % 5L != 0L) {
            return formed;
        }
        return world.isFormed(x, y, z);
    }

    public boolean formed() {
        return formed;
    }

    public long formedAt() {
        return formedAt;
    }

    public int beams() {
        return beams;
    }

    public String status() {
        return status;
    }

    public long drawing() {
        return drawing;
    }

    public long producing() {
        return producing;
    }

    public int share() {
        return share;
    }

    public double photonRaw() {
        return photonRaw;
    }

    public boolean photonMode() {
        return photon;
    }

    public boolean beamsHidden() {
        return beamsHidden;
    }

    public double progress(SkyObject object) {
        return object == null ? 0.0D : progress[object.ordinal()];
    }

    public boolean consumeDirty() {
        boolean value = dirty;
        dirty = false;
        return value;
    }

    public void markDirty() {
        dirty = true;
    }

    public LensItem lens() {
        ItemStack stack = slots[SLOT_LENS];
        return stack != null && stack.getItem() instanceof LensItem ? (LensItem) stack.getItem() : null;
    }

    public static net.minecraft.item.Item matterFor(SkyObject object) {
        return object == null ? null : object.matterItem();
    }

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

    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        if (slot == SLOT_LENS) {
            return stack.getItem() instanceof LensItem;
        }
        if (slot >= SLOT_FIRST_OUTPUT && slot < SLOTS) {
            return stack.getItem() == matterFor(SkyObject.values()[slot - SLOT_FIRST_OUTPUT]);
        }
        return false;
    }

    public List<ItemStack> drain() {
        List<ItemStack> drops = new ArrayList<ItemStack>(SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] != null) {
                drops.add(slots[i]);
                slots[i] = null;
            }
        }
        if (!drops.isEmpty()) {
            markDirty();
        }
        return drops;
    }

    public void setBeamsHidden(boolean hidden) {
        if (hidden != beamsHidden) {
            beamsHidden = hidden;
            markDirty();
        }
    }

    public boolean setPhotonMode(boolean value) {
        if (value == photon) {
            return true;
        }
        if (value && !Photons.allowed()) {
            return false;
        }
        photon = value;
        producing = 0L;
        drawing = 0L;
        share = 100;
        photonRaw = 0.0D;
        if (!value) {
            SkyPhotonTrack.track(this, false);
        }
        markDirty();
        return true;
    }

    public void remove() {
        SkyPhotonTrack.track(this, false);
    }

    // ------------------------------------------------------------------ tick

    public void tick(SkyHarvesterWorld world) {
        if (world == null || !world.blockLoaded(x, y, z)) {
            return;
        }
        surveyTimer = 0;
        boolean nowFormed = surveyFormed(world);
        if (nowFormed != formed) {
            formed = nowFormed;
            formedAt = world.gameTime();
            world.setFormed(x, y, z, formed);
            if (formed) {
                float pitch = size > 1 ? 0.55F : 0.8F;
                world.playSound("forge_charge", x + 0.5D, y + 1.5D, z + 0.5D, 0.8F, pitch);
                if (size > 1) {
                    world.playSound("forge_complete", x + 0.5D, y + 1.5D, z + 0.5D, 0.7F, 0.5F);
                }
                world.burst(x, y, z, 0);
                if (size > 1) {
                    world.burst(x, y, z, 1);
                    world.awardStarLog("great_harvester");
                }
            }
            world.sync();
            markDirty();
        } else if (formed && world.gameTime() % 20L == 0L) {
            world.setFormed(x, y, z, true);
        }
        if (++timer >= 20) {
            timer = 0;
            returnStored(world);
            if (photon) {
                photonTick(world);
            } else {
                photonRaw = 0.0D;
                SkyPhotonTrack.track(this, false);
                matterTick(world);
            }
            updateMastLit(world);
        }
    }

    private void updateMastLit(SkyHarvesterWorld world) {
        boolean lit = formed && beams != 0;
        if (lit != mastLit) {
            mastLit = lit;
            world.setMastLit(x, y + masts(), z, lit);
        }
    }

    private void matterTick(SkyHarvesterWorld world) {
        int beamsNow = 0;
        LensItem lens = lens();
        int skyY = y + masts() + 1;
        boolean blind = SkyConfig.noSkyAllowed() && (!world.isSkyWorld() || !world.canSeeSky(x, skyY, z));
        String next;
        // Great harvesters report incomplete before looking at the lens; the single harvester
        // checks the lens first, exactly like the original.
        if (size > 1 && !formed) {
            next = "incomplete";
        } else if (lens == null) {
            next = "nolens";
        } else if (!formed) {
            next = "incomplete";
        } else if (!blind && !world.isSkyWorld()) {
            next = "nodim";
        } else if (!blind && !world.canSeeSky(x, skyY, z)) {
            next = "nosky";
        } else if (world.isRainingAt(x, skyY, z)) {
            next = "rain";
        } else if (world.powerEnabled() && !world.hasPowerSource()) {
            next = "nopower";
        } else if (world.shed()) {
            next = "shed";
        } else {
            next = blind ? "blind" : "harvesting";
        }

        boolean active = "harvesting".equals(next) || "blind".equals(next);
        long costPerTick = active && lens != null && world.powerEnabled()
            ? Math.round(lens.energyPerTickScaled() * GreatHarvester.energyFactor(size))
            : 0L;
        if (costPerTick > 0L && blind) {
            costPerTick = costPerTick * SkyConfig.noSkyCost() / 100L;
        }
        if (costPerTick > 0L) {
            long wanted = costPerTick * 20L;
            if (world.drawPower(wanted, true) >= wanted) {
                world.drawPower(wanted, false);
            } else {
                next = "lowpower";
                active = false;
                costPerTick = 0L;
            }
        }
        if (costPerTick != drawing) {
            drawing = costPerTick;
            markDirty();
        }

        if (active) {
            double turn = SkyObject.turn(world.dayTime(), 0.0F);
            double speed = lens.speed() * SkyConfig.harvestSpeed() / 100.0D * GreatHarvester.matterFactor(size);
            boolean pulseTick = world.gameTime() / 20L % 2L == 0L;
            boolean full = false;
            for (SkyObject object : SkyObject.values()) {
                if (!lens.reaches(object)) {
                    continue;
                }
                beamsNow |= 1 << object.ordinal();
                double gain = 20.0D * speed
                    * object.heightFactor(turn)
                    * object.bonus(world.dayTime())
                    * Conjunctions.factor(object, world.dayTime())
                    / Math.max(1, object.ticksPerItem());
                if (object.pulsing()) {
                    if (!pulseTick) {
                        continue;
                    }
                    gain *= 2.0D;
                    world.playSound("harvester_pulse", x + 0.5D, y + masts() + 1.5D, z + 0.5D, 0.35F, 1.0F);
                }
                int ordinal = object.ordinal();
                progress[ordinal] += gain;
                while (progress[ordinal] >= 1.0D) {
                    if (!deliver(world, object)) {
                        progress[ordinal] = 1.0D;
                        full = true;
                        break;
                    }
                    progress[ordinal] -= 1.0D;
                    if (!announced) {
                        announced = true;
                        world.awardStarLog("sky_harvester");
                    }
                    world.awardStarLog("matter_" + object.id());
                    world.playSound(
                        "harvester_collect",
                        x + 0.5D,
                        y + masts() + 1.5D,
                        z + 0.5D,
                        0.5F,
                        0.8F + object.ordinal() * 0.12F);
                    markDirty();
                }
            }
            if (full) {
                next = "full";
            }
            markDirty();
        }

        boolean changed = beamsNow != beams || !next.equals(status);
        if (changed) {
            beams = beamsNow;
            status = next;
            markDirty();
            world.sync();
        } else if (active && world.watched()) {
            world.sync();
        }
    }

    /**
     * What was kept here while the storage was full goes out as soon as there is room again, also at night, without
     * a lens or as a power source. The original never tries again.
     */
    private void returnStored(SkyHarvesterWorld world) {
        for (int slot = SLOT_FIRST_OUTPUT; slot < SLOTS; slot++) {
            ItemStack kept = slots[slot];
            if (kept == null || kept.stackSize <= 0) {
                continue;
            }
            ItemStack rest = world.insertNetwork(kept.copy());
            if (rest != null && rest.stackSize > 0) {
                rest = world.insertAdjacent(rest);
            }
            int left = rest == null ? 0 : rest.stackSize;
            if (left == kept.stackSize) {
                continue;
            }
            if (left <= 0) {
                slots[slot] = null;
            } else {
                kept.stackSize = left;
            }
            markDirty();
        }
    }

    private boolean deliver(SkyHarvesterWorld world, SkyObject object) {
        net.minecraft.item.Item item = matterFor(object);
        if (item == null) {
            return false;
        }
        ItemStack stack = new ItemStack(item, 1);
        ItemStack remainder = world.insertNetwork(stack.copy());
        if (remainder == null || remainder.stackSize <= 0) {
            return true;
        }
        remainder = world.insertAdjacent(remainder);
        if (remainder == null || remainder.stackSize <= 0) {
            return true;
        }
        int slot = SLOT_FIRST_OUTPUT + object.ordinal();
        ItemStack existing = slots[slot];
        if (existing == null) {
            slots[slot] = remainder.copy();
            return true;
        }
        if (existing.getItem() != remainder.getItem() || existing.getItemDamage() != remainder.getItemDamage()) {
            return false;
        }
        if (existing.stackSize + remainder.stackSize > Math.min(64, existing.getMaxStackSize())) {
            return false;
        }
        existing.stackSize += remainder.stackSize;
        return true;
    }

    private void photonTick(SkyHarvesterWorld world) {
        LensItem lens = lens();
        int skyY = y + masts() + 1;
        String next;
        if (size > 1 && !formed) {
            next = "incomplete";
        } else if (lens == null) {
            next = "nolens";
        } else if (!formed) {
            next = "incomplete";
        } else if (!world.isSkyWorld()) {
            next = "nodim";
        } else if (!Photons.allowed()) {
            next = "photonoff";
        } else if (!world.canSeeSky(x, skyY, z)) {
            next = "nosky";
        } else if (world.isRainingAt(x, skyY, z)) {
            next = "rain";
        } else {
            next = "photons";
        }

        long produced = 0L;
        int shareNow = 100;
        int beamsNow = 0;
        double raw = 0.0D;
        if ("photons".equals(next)) {
            raw = Photons.rate(lens.photonPerTick(), lens.objects(), world.dayTime())
                * GreatHarvester.photonFactor(size);
            double shareFactor = SkyPhotonTrack.share(this, raw, SkyConfig.photonRange());
            shareNow = (int) Math.round(shareFactor * 100.0D);
            long wanted = Math.round(raw * shareFactor * 20.0D);
            long accepted = wanted > 0L ? world.givePower(wanted) : 0L;
            produced = accepted / 20L;
            if (accepted > 0L && !photonsAnnounced) {
                photonsAnnounced = true;
                world.awardStarLog("photons");
            }
            if (wanted > 0L && accepted <= 0L) {
                next = world.hasPowerTarget() ? "powerfull" : "nonetwork";
            }
            for (SkyObject object : SkyObject.values()) {
                if (lens.reaches(object)) {
                    beamsNow |= 1 << object.ordinal();
                }
            }
            if (!"photons".equals(next)) {
                beamsNow = 0;
            }
        }
        photonRaw = raw;
        SkyPhotonTrack.track(this, raw > 0.0D && "photons".equals(next));
        if (produced != producing || shareNow != share || beamsNow != beams || !next.equals(status) || drawing != 0L) {
            producing = produced;
            share = shareNow;
            beams = beamsNow;
            status = next;
            drawing = 0L;
            world.sync();
            markDirty();
        } else if ("photons".equals(next) && world.watched()) {
            world.sync();
        }
    }

    // ------------------------------------------------------------------ NBT

    /** Said once after loading, not for every piece. */
    private boolean announced;
    private boolean photonsAnnounced;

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
        for (int i = 0; i < progress.length; i++) {
            tag.setDouble("P" + i, progress[i]);
        }
        tag.setInteger("Beams", beams);
        tag.setString("Status", status);
        tag.setLong("Drawing", drawing);
        tag.setBoolean("Photon", photon);
        tag.setBoolean("HideBeams", beamsHidden);
        tag.setLong("Producing", producing);
        tag.setInteger("Share", share);
        tag.setBoolean("Formed", formed);
        tag.setLong("FormedAt", formedAt);
        tag.setBoolean("MastLit", mastLit);
        tag.setInteger("Timer", timer);
        tag.setInteger("Size", size);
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
        for (int i = 0; i < progress.length; i++) {
            progress[i] = tag.getDouble("P" + i);
        }
        beams = tag.getInteger("Beams");
        String loadedStatus = tag.getString("Status");
        status = loadedStatus == null || loadedStatus.isEmpty() ? "nolens" : loadedStatus;
        drawing = tag.getLong("Drawing");
        photon = tag.getBoolean("Photon");
        beamsHidden = tag.getBoolean("HideBeams");
        producing = tag.getLong("Producing");
        share = tag.hasKey("Share") ? tag.getInteger("Share") : 100;
        formed = tag.getBoolean("Formed");
        formedAt = tag.hasKey("FormedAt") ? tag.getLong("FormedAt") : -1000L;
        mastLit = tag.getBoolean("MastLit");
        timer = tag.hasKey("Timer") ? tag.getInteger("Timer") : 0;
        size = tag.hasKey("Size") ? HarvesterAssembly.normalizedSize(tag.getInteger("Size")) : size;
        surveyTimer = 0;
    }
}
