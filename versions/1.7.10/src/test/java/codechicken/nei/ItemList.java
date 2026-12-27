package codechicken.nei;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;

/** Test fake of NEI's loaded item list state. */
public final class ItemList {

    public static volatile List<ItemStack> items = new ArrayList<ItemStack>();
    public static volatile boolean loadFinished;

    private ItemList() {}

    public static void reset() {
        items = new ArrayList<ItemStack>();
        loadFinished = false;
    }
}
