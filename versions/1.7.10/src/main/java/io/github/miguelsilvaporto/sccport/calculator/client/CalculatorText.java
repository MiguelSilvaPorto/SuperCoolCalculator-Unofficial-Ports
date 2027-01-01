/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side text, number and name helpers of the cost calculator windows.
 * Numbers follow the game language like every other window of the port.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorCopy;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** Localized texts, numbers and item/fluid/machine names for the calculator windows. */
@SideOnly(Side.CLIENT)
public final class CalculatorText {

    private CalculatorText() {}

    public static String language() {
        return ClientLanguage.code();
    }

    public static String tr(String key, Object... args) {
        if (key == null) {
            return "";
        }
        try {
            return StatCollector.translateToLocalFormatted(key, args);
        } catch (RuntimeException e) {
            try {
                return I18n.format(key, args);
            } catch (RuntimeException ignored) {
                return key;
            }
        }
    }

    public static String grouped(long value) {
        return WindowNumbers.grouped(value, language());
    }

    public static final TextSource TEXT = new TextSource() {

        @Override
        public String text(String key, Object... args) {
            return tr(key, args);
        }
    };

    public static CalculatorCopy.Names names() {
        return NAMES;
    }

    private static final CalculatorCopy.Names NAMES = new CalculatorCopy.Names() {

        @Override
        public String itemName(ItemKey key) {
            return CalculatorText.itemName(key);
        }

        @Override
        public String fluidName(FluidKey key) {
            return CalculatorText.fluidName(key);
        }

        @Override
        public String machineName(String machineType) {
            return CalculatorText.machineName(machineType);
        }
    };

    public static String itemName(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return "";
        }
        try {
            String name = key.toStack(1)
                .getDisplayName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // A broken foreign item must not break the window.
        }
        try {
            String name = key.getItem()
                .getUnlocalizedName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return "";
    }

    public static String fluidName(FluidKey key) {
        if (key == null || key.getFluid() == null) {
            return "";
        }
        Fluid fluid = key.getFluid();
        try {
            FluidStack stack = key.toFluidStack(1000);
            String name = fluid.getLocalizedName(stack);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        String name = fluid.getName();
        return name == null ? "" : name;
    }

    public static String machineName(String machineType) {
        if (machineType == null || machineType.isEmpty()) {
            return tr("tile.calculation_crafter.name");
        }
        if (machineType.startsWith("gregtech:")) {
            // GregTech names its recipe lists in its own language file.
            String key = machineType.substring("gregtech:".length());
            String name = StatCollector.translateToLocal(key);
            if (name != null && !name.isEmpty() && !name.equals(key)) {
                return name;
            }
        }
        try {
            Object block = Block.blockRegistry.getObject(machineType);
            if (block instanceof Block) {
                String name = ((Block) block).getLocalizedName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // fall through to the item registry
        }
        try {
            Object item = Item.itemRegistry.getObject(machineType);
            if (item instanceof Item) {
                String name = new ItemStack((Item) item).getDisplayName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // fall through to the raw machine type
        }
        return machineType;
    }

    public static String clippedLines(List<String> lines) {
        return lines == null || lines.isEmpty() ? "" : lines.get(0);
    }
}
