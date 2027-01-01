/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tool wear and tool charging rules of the Breaking Calculator (1.7.10).
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.gear.GearEnergy;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.GearNetworkEnergy;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;

/**
 * Wears the real tool once per broken block and charges energy tools from the SCC network.
 * Optional GT/CoFH helpers are loaded only after checking that their class is present.
 */
final class BreakingToolWear {

    private static volatile Boolean gtPresent;
    private static volatile Boolean cofhPresent;

    private BreakingToolWear() {}

    static boolean toolWears(BreakingGrade grade) {
        return grade != BreakingGrade.SINGULARITY;
    }

    private static boolean gtAvailable() {
        Boolean cached = gtPresent;
        if (cached == null) {
            try {
                cached = Boolean.valueOf(
                    BreakingToolWear.class.getClassLoader()
                        .getResource("gregtech/api/items/MetaGeneratedTool.class") != null);
            } catch (Throwable ignored) {
                cached = Boolean.FALSE;
            }
            gtPresent = cached;
        }
        return cached.booleanValue();
    }

    private static boolean cofhAvailable() {
        Boolean cached = cofhPresent;
        if (cached == null) {
            try {
                Class.forName("cofh.api.energy.IEnergyContainerItem", false, BreakingToolWear.class.getClassLoader());
                cached = Boolean.TRUE;
            } catch (Throwable ignored) {
                cached = Boolean.FALSE;
            }
            cofhPresent = cached;
        }
        return cached.booleanValue();
    }

    static long remainingDurability(ItemStack tool) {
        if (tool == null || tool.getItem() == null || tool.stackSize <= 0) {
            return -1L;
        }
        if (tool.getItem() instanceof StellarDrillItem) {
            return -1L;
        }
        if (BreakingTinkersTools.isTool(tool)) {
            return BreakingTinkersTools.remaining(tool);
        }
        if (BreakingIc2Tools.isElectricTool(tool)) {
            return -1L;
        }
        if (gtAvailable() && BreakingGtTools.isGtTool(tool)) {
            return BreakingGtTools.remainingDurability(tool);
        }
        if (tool.isItemStackDamageable()) {
            int max = tool.getMaxDamage();
            if (max <= 0) {
                return -1L;
            }
            return Math.max(0L, (long) max - tool.getItemDamage());
        }
        return -1L;
    }

    static boolean spent(ItemStack tool, boolean keepTool, BreakingGrade grade) {
        if (BreakingTinkersTools.isTool(tool) && BreakingTinkersTools.broken(tool)) {
            return true;
        }
        if (!keepTool || !toolWears(grade) || tool == null || tool.getItem() == null || tool.stackSize <= 0) {
            return false;
        }
        long remaining = remainingDurability(tool);
        return remaining >= 0L && remaining <= 1L;
    }

    /**
     * Charges the tool from the network before a pass. Returns true when the tool is ready
     * (or is not an energy tool); false means the pass should report "noenergy".
     */
    static boolean charge(ItemStack tool, World world, NetworkView view, int blocks, BreakingGrade grade) {
        if (tool == null || tool.getItem() == null || tool.stackSize <= 0) {
            return true;
        }
        if (!toolWears(grade)) {
            return true;
        }
        if (tool.getItem() instanceof StellarDrillItem) {
            chargeStellar(tool, world, view, blocks);
            return StellarGear.energy(tool) > 0;
        }
        if (BreakingTinkersTools.isTool(tool)) {
            if (cofhAvailable() && BreakingTinkersTools.takesEnergy(tool) && BreakingCoFhTools.isContainer(tool)) {
                BreakingCoFhTools.charge(tool, world, view);
            }
            return true;
        }
        if (BreakingIc2Tools.isElectricTool(tool)) {
            return BreakingIc2Tools.hasEnergy(tool);
        }
        if (cofhAvailable() && BreakingCoFhTools.isContainer(tool)) {
            BreakingCoFhTools.charge(tool, world, view);
            return BreakingCoFhTools.stored(tool) > 0;
        }
        return true;
    }

    private static void chargeStellar(ItemStack tool, World world, NetworkView view, int blocks) {
        if (world == null || view == null) {
            return;
        }
        int base = StellarGear.FE_BLOCK + 10 * GearModules.level(tool, StellarModule.EFFICIENCY);
        int perBlock = StellarGear.feCost(tool, base);
        long wanted = (long) perBlock * Math.max(1, blocks);
        long remaining = wanted - StellarGear.energy(tool);
        int guard = 0;
        while (remaining > 0L && guard++ < 64) {
            int request = (int) Math.min(Integer.MAX_VALUE, remaining);
            int canAccept = GearEnergy.receiveEnergy(tool, request, true);
            if (canAccept <= 0) {
                break;
            }
            long drawn = GearNetworkEnergy.draw(
                world,
                view,
                canAccept,
                false,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
            if (drawn <= 0L) {
                break;
            }
            int accepted = GearEnergy.receiveEnergy(tool, (int) Math.min(Integer.MAX_VALUE, drawn), false);
            if (accepted < drawn) {
                GearNetworkEnergy.giveBack(
                    world,
                    view,
                    drawn - accepted,
                    io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
            }
            if (accepted <= 0) {
                break;
            }
            remaining -= accepted;
        }
    }

    static boolean toolHasPower(ItemStack tool) {
        if (tool == null || tool.getItem() == null) {
            return true;
        }
        if (tool.getItem() instanceof StellarDrillItem) {
            return StellarGear.energy(tool) > 0;
        }
        if (BreakingTinkersTools.isTool(tool)) {
            return true;
        }
        if (BreakingIc2Tools.isElectricTool(tool)) {
            return BreakingIc2Tools.hasEnergy(tool);
        }
        if (cofhAvailable() && BreakingCoFhTools.isContainer(tool)) {
            return BreakingCoFhTools.stored(tool) > 0;
        }
        return true;
    }

    /**
     * Applies one block of wear to the real tool after the item transaction succeeded.
     * Returns false when the tool broke (stackSize 0); the caller clears the slot.
     */
    static boolean wear(ItemStack tool, Block block, int metadata, BreakingDropSimulator.Result simulation, Random rand,
        BreakingGrade grade) {
        if (tool == null || tool.getItem() == null || tool.stackSize <= 0) {
            return false;
        }
        if (!toolWears(grade)) {
            return true;
        }
        if (tool.getItem() instanceof StellarDrillItem) {
            World fake = BreakingDropSimulator.currentWorld();
            if (fake != null && block != null) {
                try {
                    tool.getItem()
                        .onBlockDestroyed(
                            tool,
                            fake,
                            block,
                            BreakingDropWorld.ORIGIN_X,
                            BreakingDropWorld.ORIGIN_Y,
                            BreakingDropWorld.ORIGIN_Z,
                            simulation == null ? null : simulation.player());
                } catch (Throwable ignored) {
                    StellarGear.setEnergy(tool, 0);
                }
            } else if (block != null) {
                int cost = StellarGear.FE_BLOCK + 10 * GearModules.level(tool, StellarModule.EFFICIENCY);
                if (!StellarGear.use(tool, cost, simulation == null ? null : simulation.player())) {
                    StellarGear.setEnergy(tool, 0);
                }
            }
            return tool.stackSize > 0;
        }
        if (BreakingTinkersTools.isTool(tool)) {
            BreakingTinkersTools.wear(
                tool,
                BreakingDropSimulator.currentWorld(),
                block,
                simulation == null ? null : simulation.player());
            return true;
        }
        if (BreakingIc2Tools.isElectricTool(tool)) {
            BreakingIc2Tools.wear(
                tool,
                BreakingDropSimulator.currentWorld(),
                block,
                simulation == null ? null : simulation.player());
            return tool.stackSize > 0;
        }
        if (gtAvailable() && BreakingGtTools.isGtTool(tool)) {
            BreakingGtTools.wear(tool);
            return tool.stackSize > 0;
        }
        if (tool.isItemStackDamageable()) {
            boolean broke = tool.attemptDamageItem(1, rand == null ? new Random(0L) : rand);
            if (broke) {
                tool.stackSize--;
                if (tool.stackSize > 0) {
                    tool.setItemDamage(0);
                }
            }
            return tool.stackSize > 0;
        }
        return true;
    }

    static boolean isEnergyTool(ItemStack tool) {
        if (tool == null || tool.getItem() == null) {
            return false;
        }
        if (tool.getItem() instanceof StellarDrillItem) {
            return true;
        }
        if (BreakingTinkersTools.isTool(tool)) {
            return BreakingTinkersTools.takesEnergy(tool);
        }
        if (BreakingIc2Tools.isElectricTool(tool)) {
            return true;
        }
        return cofhAvailable() && BreakingCoFhTools.isContainer(tool);
    }

    static void giveNetworkEnergyBack(World world, NetworkView view, long amount) {
        if (amount > 0L) {
            GearNetworkEnergy
                .giveBack(world, view, amount, io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
        }
    }

    @SuppressWarnings("unused")
    private static void keepPlayerReference(EntityPlayer player) {
        // Placeholder player type used by wear calls; kept in signature documentation.
    }
}
