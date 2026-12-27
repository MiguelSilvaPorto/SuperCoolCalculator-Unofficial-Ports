package io.github.miguelsilvaporto.sccport.forge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * One ingredient of a Star Forge recipe: one of the port's items, a vanilla 1.7.10 item, or a
 * modern item looked up through the Ore Dictionary / item registry with the session's documented
 * fallback. Matching and registration share this single rule.
 */
public final class ForgeIngredient {

    private final String label;
    private final Item fixed;
    private final String oreName;
    private final String[] registryNames;
    private final Item fallback;

    private ForgeIngredient(String label, Item fixed, String oreName, String[] registryNames, Item fallback) {
        this.label = label;
        this.fixed = fixed;
        this.oreName = oreName;
        this.registryNames = registryNames == null ? new String[0] : registryNames.clone();
        this.fallback = fallback;
    }

    public static ForgeIngredient item(String label, Item item) {
        if (item == null) {
            throw new IllegalArgumentException("item ingredient " + label);
        }
        return new ForgeIngredient(label, item, null, null, null);
    }

    /** A 1.7.10 vanilla item/block item (may be null while unit tests run without Bootstrap). */
    public static ForgeIngredient vanilla(String label, Item item) {
        if (label == null || label.isEmpty()) {
            throw new IllegalArgumentException("ingredient label");
        }
        return new ForgeIngredient(label, null, null, null, item);
    }

    public static ForgeIngredient vanillaBlock(String label, net.minecraft.block.Block block) {
        return vanilla(label, block == null ? null : Item.getItemFromBlock(block));
    }

    /**
     * A modern item with documented substitution order: Ore Dictionary name first, then a
     * registry item id if a mod provides it, then the 1.7.10 fallback item.
     */
    public static ForgeIngredient compat(String label, String oreName, Item fallback, String... registryNames) {
        if (label == null || label.isEmpty()) {
            throw new IllegalArgumentException("ingredient label");
        }
        return new ForgeIngredient(label, null, oreName, registryNames, fallback);
    }

    public String label() {
        return label;
    }

    public boolean isFixed() {
        return fixed != null;
    }

    public Item fixedItem() {
        return fixed;
    }

    public Item sampleItem() {
        if (fixed != null) {
            return fixed;
        }
        Item resolved = registryItem();
        return resolved != null ? resolved : fallback;
    }

    public boolean matches(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return false;
        }
        Item item = stack.getItem();
        if (fixed != null) {
            return item == fixed;
        }
        boolean primary = false;
        if (oreName != null) {
            List<ItemStack> ores = ores(oreName);
            if (!ores.isEmpty()) {
                primary = true;
                for (ItemStack ore : ores) {
                    if (ore != null && ore.getItem() != null
                        && ore.getItem() == item
                        && (ore.getItemDamage() == OreDictionary.WILDCARD_VALUE
                            || ore.getItemDamage() == stack.getItemDamage())) {
                        return true;
                    }
                }
            }
        }
        for (String name : registryNames) {
            Item resolved = resolve(name);
            if (resolved != null) {
                primary = true;
                if (resolved == item) {
                    return true;
                }
            }
        }
        if (primary) {
            return false;
        }
        return fallback != null && fallback == item;
    }

    /** Value accepted by Forge's ShapedOreRecipe / ShapelessOreRecipe. */
    public Object forgeValue() {
        if (fixed != null) {
            return fixed;
        }
        if (oreName != null && !ores(oreName).isEmpty()) {
            return oreName;
        }
        Item resolved = registryItem();
        if (resolved != null) {
            return resolved;
        }
        return fallback;
    }

    /**
     * Candidate stacks for recipe viewers: the same order and acceptance as
     * {@link #matches(ItemStack)}, with the requested stack count. The first stack is the
     * preferred display stack; ore entries and registry alternatives follow. Wildcard damage is
     * normalised to 0 only for display.
     */
    public List<ItemStack> displayStacks(int count) {
        int amount = Math.max(1, Math.min(64, count));
        List<ItemStack> result = new ArrayList<ItemStack>();
        if (fixed != null) {
            addStack(result, fixed, amount, 0);
        } else {
            boolean primary = false;
            if (oreName != null) {
                List<ItemStack> entries = ores(oreName);
                if (!entries.isEmpty()) {
                    primary = true;
                    for (ItemStack entry : entries) {
                        if (entry == null || entry.getItem() == null) {
                            continue;
                        }
                        int damage = entry.getItemDamage() == OreDictionary.WILDCARD_VALUE ? 0 : entry.getItemDamage();
                        addStack(result, entry.getItem(), amount, damage);
                    }
                }
            }
            for (String name : registryNames) {
                Item resolved = resolve(name);
                if (resolved != null) {
                    primary = true;
                    addStack(result, resolved, amount, 0);
                }
            }
            if (!primary && fallback != null) {
                addStack(result, fallback, amount, 0);
            }
        }
        if (result.isEmpty() && sampleItem() != null) {
            addStack(result, sampleItem(), amount, 0);
        }
        return Collections.unmodifiableList(result);
    }

    private static void addStack(List<ItemStack> list, Item item, int count, int damage) {
        for (ItemStack existing : list) {
            if (existing.getItem() == item && existing.getItemDamage() == damage) {
                return;
            }
        }
        list.add(new ItemStack(item, count, damage));
    }

    private Item registryItem() {
        for (String name : registryNames) {
            Item resolved = resolve(name);
            if (resolved != null) {
                return resolved;
            }
        }
        return null;
    }

    private static Item resolve(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            Object object = Item.itemRegistry.getObject(name);
            return object instanceof Item ? (Item) object : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static List<ItemStack> ores(String name) {
        if (name == null || name.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            List<ItemStack> list = OreDictionary.getOres(name);
            return list == null ? Collections.<ItemStack>emptyList() : list;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
