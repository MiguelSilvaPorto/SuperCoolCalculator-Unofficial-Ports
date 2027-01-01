/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Scans a cable network for Processing Calculators, their machines, taught recipes and tools
 * already held by machines (rule 6 / report 422).
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.forge.StarForgeTarget;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Available machines of one network and the recipes/tools they provide. */
public final class NetworkMachines {

    public static final class Position {

        public final int x;
        public final int y;
        public final int z;

        Position(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** One machine standing on the network with its voltage and power state. */
    public static final class MachineUnit {

        private final String machineType;
        private final long voltage;
        private final boolean powered;

        MachineUnit(String machineType, long voltage, boolean powered) {
            this.machineType = machineType;
            this.voltage = Math.max(1L, voltage);
            this.powered = powered;
        }

        public String machineType() {
            return machineType;
        }

        public long voltage() {
            return voltage;
        }

        public boolean powered() {
            return powered;
        }
    }

    public static final class Info {

        private final List<Position> calculators = new ArrayList<Position>();
        private final Set<String> machineTypes = new LinkedHashSet<String>();
        private final Set<String> selectableCircuitTypes = new LinkedHashSet<String>();
        private final Set<ItemKey> heldTools = new LinkedHashSet<ItemKey>();
        private final List<TaughtRecipe> taught = new ArrayList<TaughtRecipe>();
        private final List<MachineUnit> machineUnits = new ArrayList<MachineUnit>();

        public List<Position> calculators() {
            return Collections.unmodifiableList(calculators);
        }

        public Set<String> machineTypes() {
            return Collections.unmodifiableSet(machineTypes);
        }

        public Set<String> selectableCircuitTypes() {
            return Collections.unmodifiableSet(selectableCircuitTypes);
        }

        public Set<ItemKey> heldTools() {
            return Collections.unmodifiableSet(heldTools);
        }

        public List<TaughtRecipe> taught() {
            return Collections.unmodifiableList(taught);
        }

        public List<MachineUnit> machineUnits() {
            return Collections.unmodifiableList(machineUnits);
        }

        public RecipeSource source(RecipeSource base) {
            return MachineRecipeSource.lazy(base, machineTypes, taught);
        }

        RecipeSource source(RecipeSource base, List<TaughtRecipe> inscriberRecipes) {
            List<TaughtRecipe> all = new ArrayList<TaughtRecipe>(taught);
            if (machineTypes.contains(FurnaceMachineTarget.TYPE)) {
                all.addAll(MachineRecipeSource.furnaceRecipes());
            }
            if (machineTypes.contains(StarForgeTarget.TYPE)) {
                all.addAll(StarForgeTarget.recipes());
            }
            if (machineTypes.contains(Ae2InscriberTarget.MACHINE_TYPE) && inscriberRecipes != null) {
                all.addAll(inscriberRecipes);
            }
            Set<String> greg = new LinkedHashSet<String>();
            for (String type : machineTypes) {
                if (type != null && type.startsWith("gregtech:")) {
                    greg.add(type);
                }
            }
            if (!greg.isEmpty()) {
                all.addAll(MachineRecipeSource.gregTechRecipes(greg));
            }
            return new MachineRecipeSource(base, all);
        }

        void addMachineType(String type) {
            if (type != null && !type.isEmpty()) {
                machineTypes.add(type);
            }
        }

        void addSelectableCircuitType(String type) {
            if (type != null && !type.isEmpty()) {
                selectableCircuitTypes.add(type);
            }
        }

        void addMachineUnit(String type, long voltage, boolean powered) {
            if (type != null && !type.isEmpty()) {
                machineUnits.add(new MachineUnit(type, voltage, powered));
            }
        }

        void addTaught(TaughtRecipe recipe) {
            if (recipe != null) {
                taught.add(recipe);
            }
        }
    }

    private NetworkMachines() {}

    /**
     * Only the calculators and their front machines, without copying taught recipes; used on
     * active order ticks.
     */
    public static List<ProcessingOrderHost.MachineSlot> machineSlots(World world, NetworkView view) {
        if (world == null || view == null) {
            return Collections.emptyList();
        }
        List<ProcessingOrderHost.MachineSlot> slots = new ArrayList<ProcessingOrderHost.MachineSlot>();
        for (NetworkView.Site site : view.sites()) {
            try {
                if (!world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                StarForgeTarget forge = StarForgeTarget.own(world, tile);
                if (forge != null) {
                    slots.add(
                        new ProcessingOrderHost.MachineSlot(
                            site.x(),
                            site.y(),
                            site.z(),
                            forge,
                            ProcessingSettings.ofNewCalculator(),
                            false,
                            SccTier.BLUE_GIANT,
                            site.x(),
                            site.y(),
                            site.z()));
                    continue;
                }
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    continue;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                MachineTarget target = calculator.machineInFront();
                if (target != null) {
                    slots.add(
                        new ProcessingOrderHost.MachineSlot(
                            site.x(),
                            site.y(),
                            site.z(),
                            target,
                            calculator.settings(),
                            calculator.redstonePowered(),
                            calculator.tier(),
                            calculator.targetX(),
                            calculator.targetY(),
                            calculator.targetZ()));
                }
            } catch (Throwable ignored) {
                // foreign tile
            }
        }
        return slots;
    }

    /**
     * The machine at this place as a calculator at the other place would see it, whether one stands there or not. Null
     * when the machine is not there any more or is another one. Both chunks must be loaded.
     */
    static MachineTarget machineAt(World world, String machineId, int calculatorX, int calculatorY, int calculatorZ,
        int machineX, int machineY, int machineZ) {
        if (calculatorX == machineX && calculatorY == machineY && calculatorZ == machineZ) {
            // A forge that took the order itself, also when a calculator was put at it since.
            TileEntity tile = world.getTileEntity(machineX, machineY, machineZ);
            return tile instanceof io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge
                && StarForgeTarget.ownId((io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge) tile)
                    .equals(machineId)
                        ? new StarForgeTarget(
                            (io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge) tile,
                            machineId)
                        : null;
        }
        for (final ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (calculatorX + side.offsetX != machineX || calculatorY + side.offsetY != machineY
                || calculatorZ + side.offsetZ != machineZ) {
                continue;
            }
            // never placed in the world, it only looks
            TileEntityProcessingCalculator stand = new TileEntityProcessingCalculator() {

                @Override
                public int facing() {
                    return side.ordinal();
                }
            };
            stand.setWorldObj(world);
            stand.xCoord = calculatorX;
            stand.yCoord = calculatorY;
            stand.zCoord = calculatorZ;
            MachineTarget target = stand.machineInFront();
            return target != null && target.id()
                .equals(machineId) ? target : null;
        }
        return null;
    }

    /** True when a block with a tile entity and the name from this machine id stands there. */
    static boolean sameBlockAt(World world, String machineId, int x, int y, int z) {
        if (world.getTileEntity(x, y, z) == null && world.getBlock(x, y, z) != net.minecraft.init.Blocks.cauldron) {
            return false;
        }
        String name = Block.blockRegistry.getNameForObject(world.getBlock(x, y, z));
        return machineId.endsWith(":" + name);
    }

    public static Info scan(World world, NetworkView view) {
        Info info = scanOwn(world, view);
        List<TaughtRecipe> outside = OutsideCrafters.recipes(OutsideCrafters.of(world, view));
        if (!outside.isEmpty()) {
            info.taught.addAll(outside);
            info.addMachineUnit(OutsideCrafter.AE2, 32L, true);
        }
        return info;
    }

    /** The machines of this network alone, without what an ME network would build for it. */
    public static Info scanOwn(World world, NetworkView view) {
        Info info = new Info();
        if (world == null || view == null) {
            return info;
        }
        for (NetworkView.Site site : view.sites()) {
            try {
                if (!world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                if (StarForgeTarget.own(world, tile) != null) {
                    info.calculators.add(new Position(site.x(), site.y(), site.z()));
                    info.machineTypes.add(StarForgeTarget.TYPE);
                    info.addMachineUnit(StarForgeTarget.TYPE, 32L, true);
                    continue;
                }
                if (!(tile instanceof TileEntityProcessingCalculator)) {
                    continue;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) tile;
                info.calculators.add(new Position(site.x(), site.y(), site.z()));
                if (calculator.patternModule()) {
                    for (TaughtRecipe recipe : calculator.recipeBook()
                        .all(calculator.tier())) {
                        if (recipe != null && recipe.usable()) {
                            info.taught.add(recipe);
                        }
                    }
                }
                MachineTarget target = calculator.machineInFront();
                if (target != null) {
                    try {
                        if (target.available()) {
                            for (String type : StructuredTarget.typesOf(target)) {
                                if (type != null && !type.isEmpty() && !calculator.customOnly()) {
                                    info.machineTypes.add(type);
                                    if (target.selectableCircuit()) {
                                        info.selectableCircuitTypes.add(type);
                                    }
                                }
                                long voltage;
                                boolean powered;
                                try {
                                    voltage = target.voltage();
                                } catch (Throwable ignored) {
                                    voltage = 32L;
                                }
                                try {
                                    powered = target.powered();
                                } catch (Throwable ignored) {
                                    powered = true;
                                }
                                info.addMachineUnit(type, voltage, powered);
                            }
                            List<ItemKey> tools = target.plannerTools();
                            if (tools != null) {
                                info.heldTools.addAll(tools);
                            }
                        }
                    } catch (Throwable ignored) {
                        // foreign machine adapter must never break the scan
                    }
                }
            } catch (Throwable ignored) {
                // foreign tile must never break the scan
            }
        }
        return info;
    }
}
