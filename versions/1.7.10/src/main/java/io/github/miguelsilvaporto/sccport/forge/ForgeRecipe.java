package io.github.miguelsilvaporto.sccport.forge;

import java.util.Locale;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * One Star Forging reaction adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code star/StarForgingRecipe.java}: input count, matter count, result, energy, tier and event.
 */
public final class ForgeRecipe {

    public enum Event {

        NORMAL,
        SUPERNOVA,
        COLLAPSE;

        public static Event byName(String name) {
            if (name != null) {
                for (Event event : values()) {
                    if (event.name()
                        .equalsIgnoreCase(name)) {
                        return event;
                    }
                }
            }
            return NORMAL;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final String id;
    private final ForgeIngredient input;
    private final int inputCount;
    private final ForgeIngredient matter;
    private final int matterCount;
    private final ItemStack result;
    private final long energy;
    private final SccTier tier;
    private final Event event;

    public ForgeRecipe(String id, ForgeIngredient input, int inputCount, ForgeIngredient matter, int matterCount,
        ItemStack result, long energy, SccTier tier, Event event) {
        if (id == null || input == null || matter == null || result == null || result.getItem() == null) {
            throw new IllegalArgumentException("incomplete forge recipe");
        }
        this.id = id;
        this.input = input;
        this.inputCount = Math.max(1, inputCount);
        this.matter = matter;
        this.matterCount = Math.max(1, matterCount);
        this.result = result.copy();
        this.energy = Math.max(0L, energy);
        this.tier = tier == null ? SccTier.RED_DWARF : tier;
        this.event = event == null ? Event.NORMAL : event;
    }

    public String id() {
        return id;
    }

    public ForgeIngredient input() {
        return input;
    }

    public int inputCount() {
        return inputCount;
    }

    public ForgeIngredient matter() {
        return matter;
    }

    public int matterCount() {
        return matterCount;
    }

    public ItemStack result() {
        return result.copy();
    }

    public long energy() {
        return energy;
    }

    public SccTier tier() {
        return tier;
    }

    public Event event() {
        return event;
    }

    public boolean matches(ItemStack work, ItemStack matterStack) {
        return work != null && matterStack != null
            && work.getItem() != null
            && matterStack.getItem() != null
            && input.matches(work)
            && matter.matches(matterStack);
    }

    /** Number of full reaction sets possible in the two stacks, capped by {@code maxSets}. */
    public int sets(ItemStack work, ItemStack matterStack, int maxSets) {
        if (maxSets <= 0 || !matches(work, matterStack)) {
            return 0;
        }
        int byWork = work.stackSize / inputCount;
        int byMatter = matterStack.stackSize / matterCount;
        return Math.max(0, Math.min(maxSets, Math.min(byWork, byMatter)));
    }

    /**
     * Builds the result stack and copies the two pieces of work-item state the original keeps:
     * the custom name and the block entity tag.
     */
    public ItemStack assemble(ItemStack work) {
        ItemStack out = result.copy();
        if (work == null) {
            return out;
        }
        NBTTagCompound workTag = work.getTagCompound();
        if (workTag == null) {
            return out;
        }
        NBTTagCompound outTag = out.getTagCompound();
        boolean changed = false;
        if (workTag.hasKey("display", 10)) {
            NBTTagCompound display = workTag.getCompoundTag("display");
            if (display.hasKey("Name", 8)) {
                if (outTag == null) {
                    outTag = new NBTTagCompound();
                }
                NBTTagCompound outDisplay = outTag.hasKey("display", 10) ? outTag.getCompoundTag("display")
                    : new NBTTagCompound();
                outDisplay.setString("Name", display.getString("Name"));
                outTag.setTag("display", outDisplay);
                changed = true;
            }
        }
        if (workTag.hasKey("BlockEntityTag", 10)) {
            if (outTag == null) {
                outTag = new NBTTagCompound();
            }
            outTag.setTag(
                "BlockEntityTag",
                workTag.getCompoundTag("BlockEntityTag")
                    .copy());
            changed = true;
        }
        if (changed) {
            out.setTagCompound(outTag);
        }
        return out;
    }

    @Override
    public String toString() {
        return id;
    }
}
