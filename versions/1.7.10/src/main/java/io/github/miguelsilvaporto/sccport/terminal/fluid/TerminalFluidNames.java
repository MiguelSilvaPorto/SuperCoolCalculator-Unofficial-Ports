/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid name, mod namespace and tooltip rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), files client/screen/NetworkTerminalScreen.java (fluidName and namespaceOf) and
 * client/screen/TerminalFilters.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;

/** Localized names and mod namespaces of fluids, using the same sources as the original. */
public final class TerminalFluidNames {

    public interface Localizer {

        String itemName(ItemStack stack);

        String translate(String key);
    }

    public interface ModSource {

        String modIdOf(TerminalFluidKey key, FluidContainerAccess access);
    }

    public static final Localizer DEFAULT_LOCALIZER = new Localizer() {

        @Override
        public String itemName(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return null;
            }
            try {
                return stack.getDisplayName();
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override
        public String translate(String key) {
            if (key == null || key.isEmpty()) {
                return "";
            }
            try {
                return StatCollector.translateToLocal(key);
            } catch (RuntimeException e) {
                return key;
            }
        }
    };

    public static final ModSource DEFAULT_MOD_SOURCE = new ModSource() {

        @Override
        public String modIdOf(TerminalFluidKey key, FluidContainerAccess access) {
            if (key == null || key.getFluid() == null) {
                return "";
            }
            Fluid fluid = key.getFluid();
            try {
                Block block = fluid.getBlock();
                if (block != null) {
                    String name = Block.blockRegistry.getNameForObject(block);
                    String mod = namespaceOf(name);
                    if (!mod.isEmpty()) {
                        return mod;
                    }
                }
            } catch (RuntimeException e) {
                // Fall through to the container and fluid name.
            } catch (LinkageError e) {
                // Fall through.
            }
            try {
                List<FluidContainerAccess.FixedContainer> fixed = access.fixedContainers(key);
                if (fixed != null) {
                    for (FluidContainerAccess.FixedContainer container : fixed) {
                        if (container == null || container.getFilled() == null) {
                            continue;
                        }
                        Item item = container.getFilled()
                            .getItem();
                        if (item == null) {
                            continue;
                        }
                        String name = Item.itemRegistry.getNameForObject(item);
                        String mod = namespaceOf(name);
                        if (!mod.isEmpty()) {
                            return mod;
                        }
                    }
                }
            } catch (RuntimeException e) {
                // Fall through to the fluid name.
            } catch (LinkageError e) {
                // Fall through.
            }
            String name = fluid.getName();
            if (name != null) {
                int colon = name.indexOf(':');
                if (colon > 0) {
                    return name.substring(0, colon);
                }
            }
            return "";
        }
    };

    private TerminalFluidNames() {}

    public static String nameOf(TerminalFluidKey key) {
        return nameOf(key, ForgeFluidContainerAccess.INSTANCE, DEFAULT_LOCALIZER);
    }

    public static String nameOf(TerminalFluidKey key, FluidContainerAccess access, Localizer localizer) {
        if (key == null || key.getFluid() == null) {
            return "?";
        }
        Localizer words = localizer == null ? DEFAULT_LOCALIZER : localizer;
        FluidContainerAccess containers = access == null ? ForgeFluidContainerAccess.INSTANCE : access;
        try {
            List<FluidContainerAccess.FixedContainer> fixed = containers.fixedContainers(key);
            if (fixed != null) {
                for (FluidContainerAccess.FixedContainer container : fixed) {
                    if (container == null || container.getFilled() == null) {
                        continue;
                    }
                    String name = words.itemName(container.getFilled());
                    if (name != null && !name.isEmpty()) {
                        return name;
                    }
                }
            }
        } catch (RuntimeException e) {
            // Fall through to the fluid's own name.
        } catch (LinkageError e) {
            // Fall through.
        }
        Fluid fluid = key.getFluid();
        try {
            String unlocalized = fluid.getUnlocalizedName();
            if (unlocalized != null && !unlocalized.isEmpty()) {
                String translated = words.translate(unlocalized);
                if (translated != null && !translated.isEmpty() && !translated.equals(unlocalized)) {
                    return translated;
                }
            }
        } catch (RuntimeException e) {
            // Fall through to the registry name.
        } catch (LinkageError e) {
            // Fall through.
        }
        String registry = fluid.getName();
        return registry == null || registry.isEmpty() ? "?" : registry;
    }

    public static String modIdOf(TerminalFluidKey key) {
        return modIdOf(key, ForgeFluidContainerAccess.INSTANCE, DEFAULT_MOD_SOURCE);
    }

    public static String modIdOf(TerminalFluidKey key, FluidContainerAccess access, ModSource source) {
        if (key == null || key.getFluid() == null) {
            return "";
        }
        ModSource chosen = source == null ? DEFAULT_MOD_SOURCE : source;
        try {
            String mod = chosen.modIdOf(key, access == null ? ForgeFluidContainerAccess.INSTANCE : access);
            return mod == null ? "" : mod;
        } catch (RuntimeException e) {
            return "";
        } catch (LinkageError e) {
            return "";
        }
    }

    static String namespaceOf(String registryName) {
        if (registryName == null || registryName.isEmpty()) {
            return "";
        }
        int colon = registryName.indexOf(':');
        return colon > 0 ? registryName.substring(0, colon) : registryName;
    }
}
