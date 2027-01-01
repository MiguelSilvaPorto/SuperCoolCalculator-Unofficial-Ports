package io.github.miguelsilvaporto.sccport.craft;

import java.util.List;
import java.util.Objects;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Tool and ingredient matching helpers. Tool wear is always obtained from the item itself. */
public final class ToolLogic {

    /** How many container requests we try before declaring the wear impossible to compare. */
    static final int MAX_WEAR_COMPARE_USES = 100000;

    private ToolLogic() {}

    static boolean isValid(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }

    static boolean isValidFluid(FluidStack stack) {
        return stack != null && stack.getFluid() != null && stack.amount > 0;
    }

    static ItemStack copySingle(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    static boolean sameStack(ItemStack first, ItemStack second) {
        if (first == null || second == null) {
            return first == second;
        }
        if (first.getItem() != second.getItem() || first.getItemDamage() != second.getItemDamage()) {
            return false;
        }
        NBTTagCompound firstTag = first.stackTagCompound;
        NBTTagCompound secondTag = second.stackTagCompound;
        return Objects.equals(firstTag, secondTag);
    }

    static boolean exactMatch(ItemStack template, ItemStack candidate) {
        return isValid(template) && isValid(candidate) && sameStack(template, candidate);
    }

    static boolean isFilledFluidContainer(ItemStack stack) {
        if (!isValid(stack) || !(stack.getItem() instanceof IFluidContainerItem)) {
            return false;
        }
        try {
            FluidStack fluid = ((IFluidContainerItem) stack.getItem()).getFluid(copySingle(stack));
            return isValidFluid(fluid);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * A real fluid container either holds fluid or has room to hold some. GregTech tools extend
     * MetaBaseItem, which implements IFluidContainerItem with capacity 0 and no fluid: they are
     * tools, not containers.
     */
    static boolean isFluidContainer(ItemStack stack) {
        if (!isValid(stack) || !(stack.getItem() instanceof IFluidContainerItem)) {
            return false;
        }
        if (isFilledFluidContainer(stack)) {
            return true;
        }
        try {
            return ((IFluidContainerItem) stack.getItem()).getCapacity(copySingle(stack)) > 0;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * An item its owner would miss: enchanted, renamed or with other items inside. A recipe that does not name such
     * data itself never gets one out of the storage.
     */
    public static boolean precious(ItemStack template, NBTTagCompound tag) {
        if (tag == null || template != null && template.stackTagCompound != null) {
            return false;
        }
        return tag.hasKey("ench") || tag.hasKey("StoredEnchantments")
            || tag.getCompoundTag("display")
                .hasKey("Name")
            || tag.getTagList("Items", 10)
                .tagCount() > 0;
    }

    /** True when nothing but its enchantments makes this item special. */
    static boolean onlyEnchanted(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("ench") && !tag.hasKey("StoredEnchantments")) {
            return false;
        }
        NBTTagCompound rest = (NBTTagCompound) tag.copy();
        rest.removeTag("ench");
        rest.removeTag("StoredEnchantments");
        return !precious(null, rest);
    }

    static boolean regularMatch(ItemStack template, ItemStack candidate) {
        if (!isValid(template) || !isValid(candidate)) {
            return false;
        }
        if (template.getItem() != candidate.getItem()) {
            return false;
        }
        int templateDamage = template.getItemDamage();
        if (templateDamage != OreDictionary.WILDCARD_VALUE && templateDamage != candidate.getItemDamage()) {
            return false;
        }
        NBTTagCompound templateTag = template.stackTagCompound;
        if (templateTag != null && !templateTag.equals(candidate.stackTagCompound)) {
            return false;
        }
        return true;
    }

    /** Asks the item once for its container item, on a copy, and returns a normalized copy or null. */
    public static ItemStack containerItem(ItemStack stack) {
        if (!isValid(stack)) {
            return null;
        }
        ItemStack probe = copySingle(stack);
        Item item = probe.getItem();
        if (!item.hasContainerItem(probe)) {
            return null;
        }
        ItemStack result = item.getContainerItem(probe);
        if (!isValid(result)) {
            return null;
        }
        return copySingle(result);
    }

    /**
     * Key of a tool without its wear, keeping material NBT and the tool type. Used to name a
     * tool once in a plan even when its wear changed between steps.
     */
    public static ItemKey normalizedToolKey(ItemStack stack, ToolKind kind) {
        if (!isValid(stack)) {
            return null;
        }
        if (kind == null) {
            kind = describeKnown(stack);
        }
        ItemStack copy = copySingle(stack);
        if (kind != null) {
            if (kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR) {
                copy.setItemDamage(0);
            } else if (kind.getMode() == ToolKind.WearMode.NBT_WEAR) {
                copy.stackTagCompound = withoutToolWear(copy.stackTagCompound);
            }
        }
        return ItemKey.of(copy);
    }

    private static NBTTagCompound withoutToolWear(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        NBTTagCompound copy = (NBTTagCompound) tag.copy();
        if (copy.hasKey("GT.ToolStats", 10)) {
            NBTTagCompound stats = (NBTTagCompound) copy.getCompoundTag("GT.ToolStats")
                .copy();
            stats.removeTag("Damage");
            if (stats.hasNoTags()) {
                copy.removeTag("GT.ToolStats");
            } else {
                copy.setTag("GT.ToolStats", stats);
            }
        }
        copy.removeTag("wear");
        copy.removeTag("Damage");
        return copy.hasNoTags() ? null : copy;
    }

    /** Material named by a tool's own NBT, or null when it does not name one. */
    static String materialName(ItemStack stack) {
        if (!isValid(stack) || stack.stackTagCompound == null) {
            return null;
        }
        NBTTagCompound tag = stack.stackTagCompound;
        if (tag.hasKey("GT.ToolStats", 10)) {
            NBTTagCompound stats = tag.getCompoundTag("GT.ToolStats");
            if (stats.hasKey("PrimaryMaterial", 8)) {
                String name = stats.getString("PrimaryMaterial");
                if (name != null && !name.trim()
                    .isEmpty()) {
                    return name.trim();
                }
            }
        }
        if (tag.hasKey("PrimaryMaterial", 8)) {
            String name = tag.getString("PrimaryMaterial");
            if (name != null && !name.trim()
                .isEmpty()) {
                return name.trim();
            }
        }
        return null;
    }

    public static boolean isToolStack(ItemStack stack) {
        if (!isValid(stack) || isFluidContainer(stack)) {
            return false;
        }
        // The callback works on a copy, so the caller's stack stays untouched.
        ItemStack probe = copySingle(stack);
        Item item = probe.getItem();
        if (!item.hasContainerItem(probe)) {
            return false;
        }
        ItemStack result = item.getContainerItem(probe);
        if (!isValid(result)) {
            return true;
        }
        return result.getItem() == item;
    }

    /**
     * Describes a concrete stack that is known to be held by a player or produced by a
     * recipe. A container callback returning nothing is then a real one-use tool.
     */
    public static ToolKind describeKnown(ItemStack template) {
        return describe(template, true);
    }

    /**
     * Describes an ingredient template. A template that only exists in a recipe and whose
     * container callback returns nothing is not called a one-use tool: an oredict saw without
     * material NBT is a placeholder, not something a player can hold or break.
     */
    static ToolKind describe(ItemStack template) {
        return describe(template, false);
    }

    private static ToolKind describe(ItemStack template, boolean trusted) {
        if (!isValid(template) || template.getItemDamage() == OreDictionary.WILDCARD_VALUE
            || isFluidContainer(template)) {
            return null;
        }
        // The callback works on a copy, so the recipe template stays untouched.
        ItemStack probe = copySingle(template);
        Item item = probe.getItem();
        if (!item.hasContainerItem(probe)) {
            return null;
        }
        ItemStack result = item.getContainerItem(probe);
        int damage = template.getItemDamage();
        if (!isValid(result)) {
            if (!trusted) {
                return null;
            }
            return new ToolKind(item, damage, ToolKind.WearMode.ONE_USE, template);
        }
        if (result.getItem() != item) {
            return null;
        }
        if (sameStack(template, result)) {
            // Reusable kept tool: its container call reports no wear (for example an electric
            // tool whose charge is not part of the crafting callback).
            return new ToolKind(item, damage, ToolKind.WearMode.REUSABLE, template);
        }
        if (result.getItemDamage() != damage) {
            return new ToolKind(item, -1, ToolKind.WearMode.DAMAGE_WEAR, template);
        }
        return new ToolKind(item, damage, ToolKind.WearMode.NBT_WEAR, template);
    }

    static boolean compatible(ToolKind kind, ItemStack stack) {
        if (kind == null || !isValid(stack) || stack.getItem() != kind.getItem()) {
            return false;
        }
        if (!isToolStack(stack)) {
            return false;
        }
        switch (kind.getMode()) {
            case DAMAGE_WEAR:
                return true;
            case NBT_WEAR:
            case ONE_USE:
            case REUSABLE:
                return stack.getItemDamage() == kind.getTypeDamage();
            default:
                return false;
        }
    }

    /** Whether a stack can take the place of one shown in a recipe; a tool in any state of wear can. */
    public static boolean fits(ItemStack shown, ItemStack offered) {
        return templateMatches(shown, offered);
    }

    static boolean templateMatches(ItemStack template, ItemStack candidate) {
        if (regularMatch(template, candidate)) {
            return true;
        }
        ToolKind kind = describe(template);
        return kind != null && compatible(kind, candidate);
    }

    /** Calls the item once on a copy for one use and returns the next state, or null when broken. */
    public static ItemStack useTool(ItemStack current, ToolKind kind) {
        if (!isValid(current) || current.getItem() != kind.getItem()) {
            return null;
        }
        if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
            return copySingle(current);
        }
        ItemStack next = containerItem(current);
        if (next == null || next.getItem() != kind.getItem()) {
            return null;
        }
        return next;
    }

    /**
     * Simulates uses until the tool breaks. Returns the number of uses including the breaking use,
     * or -1 when the wear cannot be compared within the probe limit.
     */
    public static long remainingUses(ItemStack stack, ToolKind kind) {
        if (kind == null) {
            return -1L;
        }
        if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
            return Long.MAX_VALUE;
        }
        ItemStack current = copySingle(stack);
        for (long uses = 1; uses <= MAX_WEAR_COMPARE_USES; uses++) {
            ItemStack next = useTool(current, kind);
            if (next == null) {
                return uses;
            }
            current = next;
        }
        return -1L;
    }

    static boolean isPristine(ItemStack candidate, List<ItemStack> templates) {
        for (ItemStack template : templates) {
            if (template == null) {
                continue;
            }
            if (template.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                continue;
            }
            if (sameStack(template, candidate)) {
                return true;
            }
        }
        return false;
    }
}
