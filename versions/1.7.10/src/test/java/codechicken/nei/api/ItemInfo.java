package codechicken.nei.api;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Test fake of NEI's hidden-item registry. */
public final class ItemInfo {

    public static final List<ItemStack> hiddenItems = new ArrayList<ItemStack>();
    public static final Rules hiddenItemsRules = new Rules();
    public static final AtomicInteger calls = new AtomicInteger();
    public static volatile boolean failing;
    public static volatile boolean inverted;

    public static final class Rules {

        public final List<Object> filters = new ArrayList<Object>();
    }

    private ItemInfo() {}

    public static void reset() {
        hiddenItems.clear();
        hiddenItemsRules.filters.clear();
        calls.set(0);
        failing = false;
        inverted = false;
    }

    public static boolean isHidden(ItemStack stack) {
        calls.incrementAndGet();
        if (failing) {
            throw new IllegalStateException("fake NEI ItemInfo failure");
        }
        boolean matches = false;
        if (stack != null) {
            for (ItemStack hidden : hiddenItems) {
                if (hidden != null && matches(hidden, stack)) {
                    matches = true;
                    break;
                }
            }
        }
        return inverted ? !matches : matches;
    }

    private static boolean matches(ItemStack hidden, ItemStack stack) {
        if (hidden.getItem() != stack.getItem()) {
            return false;
        }
        int hiddenDamage = hidden.getItemDamage();
        if (hiddenDamage != Short.MAX_VALUE && hiddenDamage != stack.getItemDamage()) {
            return false;
        }
        NBTTagCompound tag = hidden.stackTagCompound;
        return tag == null || tag.equals(stack.stackTagCompound);
    }
}
