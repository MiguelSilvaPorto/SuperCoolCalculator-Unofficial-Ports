package io.github.miguelsilvaporto.sccport.controller;

import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.CrafterProxy;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.distributor.DistributorConfig;
import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;
import io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;

/**
 * Join points between the controller core and the rest of the port (tier blocks, upgrade
 * stones, energy storages, autocrafting). The controller compiles and runs without the tier and
 * craft packages; {@code controller-join.md} lists what the reviewer connects here.
 */
public final class ControllerHooks {

    /** How the live world knows a block's tier and how to replace it. */
    public interface TierAccess {

        /** Current tier at a position, or null when the block/part is not upgradeable. */
        ControllerTier tierAt(World world, int x, int y, int z, int side);

        /** Raises the block/part to {@code to}, keeping settings; true only if it changed. */
        boolean upgrade(World world, int x, int y, int z, int side, ControllerTier to);

        /** Upgrade group in the controller priority panel. */
        UpgradeGroup groupOf(World world, int x, int y, int z, int side);

        /** Base power cost in hundredths of FE per tick (SccPower.rawCost). */
        int rawCost(Block block);
    }

    public interface StoneAccess {

        ItemKey stoneFor(ControllerTier stepTier);
    }

    public interface BatteryProvider {

        List<BatteryPool.Entry> batteries(World world, NetworkView view);
    }

    public interface AutocraftingProvider {

        Autocrafting get(World world, NetworkView view, TileEntityCalculatorController controller);
    }

    private static volatile TierAccess tierAccess;
    private static volatile StoneAccess stoneAccess;
    private static volatile BatteryProvider batteryProvider;
    private static volatile AutocraftingProvider autocraftingProvider;
    private static volatile EnergyPolicy energyPolicy = new EnergyPolicy();

    private ControllerHooks() {}

    public static void setTierAccess(TierAccess access) {
        tierAccess = access;
    }

    public static void setStoneAccess(StoneAccess access) {
        stoneAccess = access;
    }

    public static void setBatteryProvider(BatteryProvider provider) {
        batteryProvider = provider;
    }

    public static void setAutocraftingProvider(AutocraftingProvider provider) {
        autocraftingProvider = provider;
    }

    public static void setEnergyPolicy(EnergyPolicy policy) {
        energyPolicy = policy == null ? new EnergyPolicy() : policy;
    }

    public static EnergyPolicy energyPolicy() {
        return energyPolicy;
    }

    public static ControllerTier tierAt(World world, int x, int y, int z, int side) {
        TierAccess access = tierAccess;
        if (access != null) {
            try {
                return access.tierAt(world, x, y, z, side);
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    public static boolean upgrade(World world, int x, int y, int z, int side, ControllerTier to) {
        TierAccess access = tierAccess;
        if (access != null) {
            try {
                return access.upgrade(world, x, y, z, side, to);
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    public static UpgradeGroup groupOf(World world, int x, int y, int z, int side) {
        TierAccess access = tierAccess;
        if (access != null) {
            try {
                UpgradeGroup group = access.groupOf(world, x, y, z, side);
                if (group != null) {
                    return group;
                }
            } catch (Throwable ignored) {
                // fall through to the default groups
            }
        }
        Block block = world == null ? null : world.getBlock(x, y, z);
        if (block instanceof BlockCable) {
            return UpgradeGroup.OTHER;
        }
        if (block instanceof BlockStorageConnector) {
            return UpgradeGroup.OTHER_STORAGE;
        }
        return UpgradeGroup.OTHER;
    }

    public static int rawCost(Block block) {
        TierAccess access = tierAccess;
        if (access != null) {
            try {
                int cost = access.rawCost(block);
                if (cost > 0) {
                    return cost;
                }
            } catch (Throwable ignored) {
                // fall through
            }
        }
        if (block instanceof BlockCalculatorController) {
            return 0;
        }
        if (block instanceof BlockCable) {
            return 10;
        }
        if (block instanceof BlockStorageConnector) {
            return 50;
        }
        if (block instanceof BlockCraftingTerminal) {
            return 150;
        }
        if (block instanceof BlockTerminalPanel) {
            return ((BlockTerminalPanel) block).crafting() ? 150 : 100;
        }
        if (block instanceof BlockMonitor) {
            return 50;
        }
        if (block instanceof BlockNetworkAntenna || block instanceof BlockWirelessTransmitter
            || block instanceof BlockWirelessReceiver) {
            return 200;
        }
        if (block instanceof BlockStorageTerminal) {
            return 100;
        }
        if (block instanceof BlockStellarDistributor) {
            return DistributorConfig.baseCost();
        }
        if (block instanceof BlockBreakingCalculator) {
            return ((BlockBreakingCalculator) block).rawPowerCostHundredths();
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator) {
            return ((io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator) block)
                .rawPowerCostHundredths();
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester
            || block instanceof io.github.miguelsilvaporto.sccport.sky.BlockGreatHarvester) {
            return 200;
        }
        if (block instanceof BlockLogicCalculator) {
            return 100;
        }
        if (block instanceof BlockJobAccelerator) {
            return JobAccelerators.RAW_COST_HUNDREDTHS;
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate) {
            return 300;
        }
        return 0;
    }

    /**
     * Raw cost with the tile entity-aware upgrades of the wireless parts; the Network Antenna
     * and Wireless Transmitter add their reach cost, matching SccPower.rawCost.
     */
    public static int rawCost(Block block, TileEntity tile) {
        if (block instanceof BlockCalculationCrafter) {
            return CrafterProxy.rawCost((BlockCalculationCrafter) block, tile);
        }
        if (block instanceof BlockStellarDistributor) {
            return tile instanceof TileEntityStellarDistributor ? ((TileEntityStellarDistributor) tile).powerCost()
                : DistributorConfig.baseCost();
        }
        if (block instanceof BlockNetworkAntenna && tile instanceof TileEntityNetworkAntenna) {
            return ((TileEntityNetworkAntenna) tile).powerCostHundredths();
        }
        if (block instanceof BlockWirelessTransmitter && tile instanceof TileEntityWirelessTransmitter) {
            return ((TileEntityWirelessTransmitter) tile).powerCostHundredths();
        }
        return rawCost(block);
    }

    public static ItemKey stoneFor(ControllerTier stepTier) {
        StoneAccess access = stoneAccess;
        if (access != null) {
            try {
                ItemKey key = access.stoneFor(stepTier);
                if (key != null) {
                    return key;
                }
            } catch (Throwable ignored) {
                // fall through to the registry name lookup
            }
        }
        if (stepTier == null) {
            return null;
        }
        String name;
        switch (stepTier) {
            case BASIC:
                name = "upgrade_basic_to_red_dwarf";
                break;
            case RED_DWARF:
                name = "upgrade_red_dwarf_to_yellow_star";
                break;
            case YELLOW_STAR:
                name = "upgrade_yellow_star_to_blue_giant";
                break;
            case BLUE_GIANT:
                name = "upgrade_blue_giant_to_neutron_star";
                break;
            case NEUTRON_STAR:
                name = "upgrade_neutron_star_to_singularity";
                break;
            default:
                return null;
        }
        Item item = null;
        try {
            item = (Item) Item.itemRegistry.getObject(SccPort.MODID + ":" + name);
        } catch (Throwable ignored) {
            item = null;
        }
        return item == null ? null : ItemKey.of(new ItemStack(item, 1, 0));
    }

    public static TierStones stones() {
        return new TierStones() {

            @Override
            public ItemKey stoneFor(ControllerTier stepTier) {
                return ControllerHooks.stoneFor(stepTier);
            }
        };
    }

    public static List<BatteryPool.Entry> batteries(World world, NetworkView view) {
        BatteryProvider provider = batteryProvider;
        if (provider != null) {
            try {
                List<BatteryPool.Entry> entries = provider.batteries(world, view);
                if (entries != null) {
                    return entries;
                }
            } catch (Throwable ignored) {
                // no batteries
            }
        }
        return Collections.emptyList();
    }

    public static Autocrafting autocrafting(World world, NetworkView view, TileEntityCalculatorController controller) {
        AutocraftingProvider provider = autocraftingProvider;
        if (provider != null) {
            try {
                Autocrafting value = provider.get(world, view, controller);
                if (value != null) {
                    return value;
                }
            } catch (Throwable ignored) {
                // fall through to no planner
            }
        }
        return NO_AUTOCRAFTING;
    }

    public static final Autocrafting NO_AUTOCRAFTING = new Autocrafting() {

        @Override
        public boolean hasPlanner() {
            return false;
        }

        @Override
        public CraftProbe plan(ItemKey item, long amount, java.util.Map<ItemKey, Long> stock) {
            return CraftProbe.cannot("no autocrafting");
        }

        @Override
        public boolean order(ItemKey item, long amount) {
            return false;
        }

        @Override
        public OrderState state(ItemKey item) {
            return OrderState.NONE;
        }
    };
}
