/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.iface;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * One template rule of the Interface. Mirrors the item kinds of SCC 1.7.3
 * {@code ItemFilter}: a loose item rule ({@code i:}), an exact item/damage/NBT rule ({@code x:})
 * and an Ore Dictionary name or glob (the 1.7.10 form of {@code t:}).
 */
final class InterfaceTemplate {

    private static final int MAX_PATTERN_LENGTH = 8000;

    private final TemplateKind kind;
    private final ItemStack icon;
    private final ItemKey exactKey;
    private final String orePattern;
    private final String fluidName;

    private InterfaceTemplate(TemplateKind kind, ItemStack icon, ItemKey exactKey, String orePattern,
        String fluidName) {
        this.kind = kind;
        this.icon = icon;
        this.exactKey = exactKey;
        this.orePattern = orePattern;
        this.fluidName = fluidName;
    }

    static InterfaceTemplate item(ItemStack stack) {
        ItemStack one = one(stack);
        return one == null ? null : new InterfaceTemplate(TemplateKind.ITEM, one, null, null, null);
    }

    static InterfaceTemplate exact(ItemStack stack) {
        ItemStack one = one(stack);
        ItemKey key = ItemKey.of(one);
        return one == null || key == null ? null : new InterfaceTemplate(TemplateKind.EXACT, one, key, null, null);
    }

    static InterfaceTemplate ore(String pattern, ItemStack icon) {
        if (pattern == null || pattern.trim()
            .isEmpty() || pattern.length() > MAX_PATTERN_LENGTH) {
            return null;
        }
        return new InterfaceTemplate(TemplateKind.ORE_DICT, one(icon), null, pattern, null);
    }

    static InterfaceTemplate fluid(String name) {
        if (name == null || name.trim()
            .isEmpty() || name.length() > MAX_PATTERN_LENGTH) {
            return null;
        }
        return new InterfaceTemplate(TemplateKind.FLUID, null, null, null, name);
    }

    static ItemStack one(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    TemplateKind kind() {
        return kind;
    }

    ItemStack icon() {
        return icon == null ? null : icon.copy();
    }

    String orePattern() {
        return orePattern;
    }

    String fluidName() {
        return fluidName;
    }

    int defaultStackSize() {
        if (icon != null) {
            int max = icon.getMaxStackSize();
            if (max > 0) {
                return max;
            }
        }
        return 64;
    }

    /** Exact key for an exact template, or null for loose/ore templates. */
    ItemKey exactKey() {
        return kind == TemplateKind.EXACT ? exactKey : null;
    }

    /** Same as {@link #matches(ItemStack, OreLookup)} without building an ItemStack for item rules. */
    boolean matchesKey(ItemKey key, OreLookup oreLookup) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        if (kind == TemplateKind.ITEM) {
            return icon != null && key.getItem() == icon.getItem();
        }
        if (kind == TemplateKind.EXACT) {
            return exactKey != null && exactKey.equals(key);
        }
        if (kind == TemplateKind.ORE_DICT) {
            if (orePattern == null || oreLookup == null) {
                return false;
            }
            List<String> names = oreLookup.namesOf(key.toStack(1));
            if (names == null) {
                return false;
            }
            for (String name : names) {
                if (globMatches(orePattern, name)) {
                    return true;
                }
            }
        }
        return false;
    }

    boolean matches(ItemStack stack, OreLookup oreLookup) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return false;
        }
        if (kind == TemplateKind.ITEM) {
            return icon != null && stack.getItem() == icon.getItem();
        }
        if (kind == TemplateKind.EXACT) {
            return exactKey != null && exactKey.equals(ItemKey.of(stack));
        }
        if (kind == TemplateKind.ORE_DICT) {
            if (orePattern == null || oreLookup == null) {
                return false;
            }
            List<String> names = oreLookup.namesOf(stack);
            if (names == null) {
                return false;
            }
            for (String name : names) {
                if (globMatches(orePattern, name)) {
                    return true;
                }
            }
        }
        return false;
    }

    String registeredName() {
        if (icon == null || icon.getItem() == null) {
            return null;
        }
        try {
            return Item.itemRegistry.getNameForObject(icon.getItem());
        } catch (Throwable ignored) {
            return null;
        }
    }

    String encode() {
        String name = registeredName();
        if (kind == TemplateKind.ITEM) {
            return name == null ? null : "i:" + name;
        }
        if (kind == TemplateKind.EXACT) {
            return name == null ? null : "x:" + name + "|" + icon.getItemDamage();
        }
        if (kind == TemplateKind.ORE_DICT) {
            return "t:" + orePattern + (name == null ? "" : "@" + name);
        }
        if (kind == TemplateKind.FLUID) {
            return fluidName == null ? null : "f:" + fluidName;
        }
        return null;
    }

    /** Same wildcard rule as SCC 1.7.3 {@code ItemFilter.glob()}: only '*' and case-insensitive. */
    static boolean globMatches(String pattern, String value) {
        if (pattern == null || value == null) {
            return false;
        }
        if (pattern.indexOf('*') < 0) {
            return pattern.equalsIgnoreCase(value);
        }
        String[] parts = pattern.split("\\*", -1);
        StringBuilder regex = new StringBuilder();
        if (!parts[0].isEmpty()) {
            regex.append(Pattern.quote(parts[0]));
        }
        for (int i = 1; i < parts.length - 1; i++) {
            if (!parts[i].isEmpty()) {
                regex.append("(?>.*?")
                    .append(Pattern.quote(parts[i]))
                    .append(')');
            }
        }
        regex.append(".*");
        String last = parts[parts.length - 1];
        if (!last.isEmpty()) {
            regex.append(Pattern.quote(last));
        }
        try {
            return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                .matcher(value)
                .matches();
        } catch (PatternSyntaxException ignored) {
            return false;
        }
    }
}
