/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-side lookup for the look-at multiblock number HUD. Keeps the answer to one touched
 * controller/hatch/bus without loading chunks or running anything while nobody looks.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.parts.PartsMod;

/** Resolves one looked-at multiblock part to its role and number. Common code only. */
public final class MultiblockProbe {

    public static final class Result {

        public final String roleId;
        public final int number;
        public final String stateKey;

        public Result(String roleId, int number, String stateKey) {
            this.roleId = roleId == null ? "" : roleId;
            this.number = number;
            this.stateKey = stateKey == null ? "" : stateKey;
        }
    }

    private MultiblockProbe() {}

    /** True for the Processing Calculator block item and the Network Tool. */
    public static boolean isProbeTool(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        Item item = stack.getItem();
        if (item == PartsMod.itemNetworkTool) {
            return true;
        }
        if (item instanceof ItemBlock) {
            try {
                Block block = ((ItemBlock) item).field_150939_a;
                return block instanceof BlockProcessingCalculator;
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    /** Returns the part role/number for a touched block, or null when it is not a multiblock. */
    public static Result resolve(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
            return null;
        }
        if (tile == null) {
            return null;
        }
        String blockName = "";
        try {
            Block block = world.getBlock(x, y, z);
            if (block != null) {
                String name = Block.blockRegistry.getNameForObject(block);
                blockName = name == null ? "" : name;
            }
        } catch (Throwable ignored) {
            // empty name
        }
        MachineTarget target;
        try {
            target = MachineTargets.wrap(tile, "probe", blockName);
        } catch (Throwable ignored) {
            return null;
        }
        if (target instanceof GregTechMultiTarget) {
            GregTechMultiTarget multi = (GregTechMultiTarget) target;
            MultiblockStructure structure = multi.structure();
            if (structure == null) {
                String state = multi.structureStateKey();
                if (state == null || state.isEmpty() || "scc_processing.refusal.not_multiblock_tile".equals(state)) {
                    return null;
                }
                return new Result("", 0, state);
            }
            structure.refresh(structure.controllerTile());
            Object meta = GregTechRecipes.invoke(tile, "getMetaTileEntity");
            String state = structure.formed() ? "" : multi.structureStateKey();
            if (meta != null && meta == structure.controllerMeta()) {
                return new Result("controller", 0, state);
            }
            MultiblockStructure.Part part = structure.partOf(meta);
            if (part != null) {
                return new Result(part.role.id(), part.number, state);
            }
            return null;
        }
        if (target instanceof HatchlessMultiblockTarget) {
            HatchlessMultiblockTarget hatchless = (HatchlessMultiblockTarget) target;
            String state = hatchless.structureStateKey();
            if (state == null || state.isEmpty()) {
                return null;
            }
            return new Result("controller", 0, "scc_processing.structure.formed".equals(state) ? "" : state);
        }
        return null;
    }
}
