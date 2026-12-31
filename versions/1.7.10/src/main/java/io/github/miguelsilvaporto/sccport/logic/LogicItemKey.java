/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Logic node item/fluid keys. Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * calc/StackKey.java and network/SubstanceItem.java (readable identity text for plans), with
 * the 1.7.10 item (item, damage, NBT) and Forge fluid model instead of item data components
 * and a substance item.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.Base64;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/**
 * Identity of an item or fluid used by Logic Calculator nodes. Encoded text is readable:
 * {@code minecraft:iron_ingot}, {@code minecraft:iron_ingot|3}, item with NBT
 * {@code name|damage|base64NBT}, fluid {@code fluid:water} (optional {@code |base64NBT}).
 * Damaged/NBT variants are distinct identities, as everywhere else in the port.
 */
public final class LogicItemKey {

    public static final String FLUID_PREFIX = "fluid:";

    public enum Kind {
        ITEM,
        FLUID
    }

    private final Kind kind;
    private final ItemKey item;
    private final TerminalFluidKey fluid;
    private final String encoded;

    private LogicItemKey(Kind kind, ItemKey item, TerminalFluidKey fluid, String encoded) {
        this.kind = kind;
        this.item = item;
        this.fluid = fluid;
        this.encoded = encoded;
    }

    public static LogicItemKey ofItem(ItemKey key) {
        if (key == null) {
            return null;
        }
        String encoded = encodeItem(key);
        return encoded == null ? null : new LogicItemKey(Kind.ITEM, key, null, encoded);
    }

    public static LogicItemKey ofFluid(TerminalFluidKey key) {
        if (key == null) {
            return null;
        }
        String encoded = encodeFluid(key);
        return encoded == null ? null : new LogicItemKey(Kind.FLUID, null, key, encoded);
    }

    public static String encodeItem(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return null;
        }
        String name;
        try {
            name = Item.itemRegistry.getNameForObject(key.getItem());
        } catch (Throwable ignored) {
            name = null;
        }
        if (name == null || name.isEmpty()) {
            return null;
        }
        if (key.getDamage() == 0 && key.getTag() == null) {
            return name;
        }
        StringBuilder text = new StringBuilder(name).append('|')
            .append(key.getDamage());
        if (key.getTag() != null) {
            String tag = encodeTag(key.getTag());
            if (tag == null) {
                return null;
            }
            text.append('|')
                .append(tag);
        }
        return text.toString();
    }

    public static String encodeFluid(TerminalFluidKey key) {
        if (key == null || key.getFluid() == null) {
            return null;
        }
        String name = key.getFluid()
            .getName();
        if (name == null || name.isEmpty()) {
            return null;
        }
        StringBuilder text = new StringBuilder(FLUID_PREFIX).append(name);
        if (key.getTag() != null) {
            String tag = encodeTag(key.getTag());
            if (tag == null) {
                return null;
            }
            text.append('|')
                .append(tag);
        }
        return text.toString();
    }

    public static LogicItemKey decode(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        String value = text.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.startsWith(FLUID_PREFIX)) {
            String rest = value.substring(FLUID_PREFIX.length());
            String[] parts = split(rest, 2);
            String name = parts[0];
            if (name.isEmpty()) {
                return null;
            }
            Fluid fluid;
            try {
                fluid = FluidRegistry.getFluid(name);
            } catch (Throwable ignored) {
                fluid = null;
            }
            if (fluid == null) {
                return null;
            }
            NBTTagCompound tag = null;
            if (parts.length > 1) {
                tag = decodeTag(parts[1]);
                if (tag == null) {
                    return null;
                }
            }
            TerminalFluidKey key = TerminalFluidKey.of(fluid, tag);
            return key == null ? null : new LogicItemKey(Kind.FLUID, null, key, value);
        }
        String[] parts = split(value, 3);
        String name = parts[0];
        if (name.isEmpty() || name.indexOf(':') <= 0) {
            return null;
        }
        Item item;
        try {
            Object object = Item.itemRegistry.getObject(name);
            item = object instanceof Item ? (Item) object : null;
        } catch (Throwable ignored) {
            item = null;
        }
        if (item == null) {
            return null;
        }
        int damage = 0;
        if (parts.length > 1) {
            try {
                damage = Integer.parseInt(parts[1]);
            } catch (NumberFormatException exception) {
                return null;
            }
            if (damage < 0) {
                return null;
            }
        }
        NBTTagCompound tag = null;
        if (parts.length > 2) {
            tag = decodeTag(parts[2]);
            if (tag == null) {
                return null;
            }
        }
        ItemStack stack = new ItemStack(item, 1, damage);
        if (tag != null) {
            stack.stackTagCompound = tag;
        }
        ItemKey key = ItemKey.of(stack);
        return key == null ? null : new LogicItemKey(Kind.ITEM, key, null, value);
    }

    private static String[] split(String value, int max) {
        String[] result = value.split("\\|", max);
        if (result.length == 0) {
            return new String[] { "" };
        }
        return result;
    }

    private static String encodeTag(NBTTagCompound tag) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            CompressedStreamTools.write(tag, new DataOutputStream(bytes));
            return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes.toByteArray());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static NBTTagCompound decodeTag(String encoded) {
        if (encoded == null || encoded.isEmpty() || encoded.length() > 65536) {
            return null;
        }
        try {
            byte[] data = Base64.getUrlDecoder()
                .decode(encoded);
            return CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(data)));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public Kind kind() {
        return kind;
    }

    public boolean isFluid() {
        return kind == Kind.FLUID;
    }

    public boolean isItem() {
        return kind == Kind.ITEM;
    }

    public ItemKey item() {
        return item;
    }

    public TerminalFluidKey fluid() {
        return fluid;
    }

    public String encode() {
        return encoded;
    }

    /** Registry name without qualifiers (used for missing-mod counting). */
    public String registryName() {
        if (kind == Kind.FLUID) {
            return fluid == null || fluid.getFluid() == null ? ""
                : fluid.getFluid()
                    .getName();
        }
        String name;
        try {
            name = item == null || item.getItem() == null ? "" : Item.itemRegistry.getNameForObject(item.getItem());
        } catch (Throwable ignored) {
            name = "";
        }
        return name == null ? "" : name;
    }

    /** Namespace before the colon, or empty. */
    public String namespace() {
        String name = registryName();
        int colon = name.indexOf(':');
        return colon > 0 ? name.substring(0, colon) : "";
    }

    /** A one-stack display copy, or null when the fluid has no usable container icon. */
    public ItemStack display() {
        if (kind == Kind.ITEM && item != null) {
            return item.toStack(1);
        }
        return fluidBucket();
    }

    private ItemStack fluidBucket() {
        if (kind != Kind.FLUID || fluid == null || fluid.getFluid() == null) {
            return null;
        }
        try {
            FluidStack stack = new FluidStack(fluid.getFluid(), 1000);
            if (fluid.getTag() != null) {
                stack.tag = fluid.getTag();
            }
            net.minecraftforge.fluids.FluidContainerRegistry.FluidContainerData[] containers = net.minecraftforge.fluids.FluidContainerRegistry
                .getRegisteredFluidContainerData();
            if (containers != null) {
                for (net.minecraftforge.fluids.FluidContainerRegistry.FluidContainerData data : containers) {
                    if (data != null && data.fluid != null
                        && data.filledContainer != null
                        && data.fluid.isFluidEqual(stack)) {
                        return data.filledContainer.copy();
                    }
                }
            }
        } catch (Throwable ignored) {
            // Fall back to a plain bucket icon when the container registry is unavailable.
        }
        try {
            return new ItemStack(net.minecraft.init.Items.bucket);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public String displayName() {
        ItemStack stack = display();
        if (stack != null && stack.getItem() != null) {
            try {
                return stack.getDisplayName();
            } catch (Throwable ignored) {
                // fall through
            }
        }
        return kind == Kind.FLUID && fluid != null && fluid.getFluid() != null ? fluid.getFluid()
            .getName() : registryName();
    }

    public String missingNamespace() {
        if (kind == Kind.FLUID) {
            try {
                return FluidRegistry.getFluid(
                    fluid == null || fluid.getFluid() == null ? ""
                        : fluid.getFluid()
                            .getName())
                    == null ? namespace() : null;
            } catch (Throwable ignored) {
                return namespace();
            }
        }
        Item present = null;
        try {
            Object object = Item.itemRegistry.getObject(registryName());
            present = object instanceof Item ? (Item) object : null;
        } catch (Throwable ignored) {
            present = null;
        }
        return present == null ? namespace() : null;
    }

    /** For tests and callers: a fresh display stack of a plain item key. */
    public static LogicItemKey ofStack(ItemStack stack) {
        return ofItem(ItemKey.of(stack));
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof LogicItemKey)) {
            return false;
        }
        LogicItemKey other = (LogicItemKey) obj;
        return encoded.equals(other.encoded);
    }

    @Override
    public int hashCode() {
        return encoded.hashCode();
    }

    @Override
    public String toString() {
        return encoded;
    }
}
