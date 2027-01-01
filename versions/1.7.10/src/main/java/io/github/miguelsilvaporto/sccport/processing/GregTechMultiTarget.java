/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GregTech multiblock adapter. A calculator may touch the controller or any input/output hatch
 * or bus; the structure map resolves the controller, keeps GregTech's list order and numbers,
 * and all placement is structured (one bus for normal items, input bus i / hatch i for assembly
 * lines, controller slots for hatchless machines), checked first and rolled back as a whole.
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) and GT5U MTEMultiBlockBase,
 * MTEHatchInputBus, MTEHatchInput, MTEHatchOutputBus, MTEHatchOutput, MTEAssemblyLine,
 * MTEAdvAssLine, MTEHatchDataAccess and AssemblyLineUtils. Uses reflection so GregTech stays
 * optional at compile time. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** {@link MachineTarget} for a formed GregTech multiblock controller or one of its hatches. */
public class GregTechMultiTarget implements StructuredTarget {

    protected final Object tile;
    protected final Object meta;
    private final Object controllerTile;
    private final Object controllerMeta;
    private final String id;
    private final String machineType;
    private final Object recipeMap;
    private final MultiblockStructure structure;
    private final String problem;
    private final boolean orderedInputs;
    private String typeOverride;
    private List<Object> availableMapsCache;
    protected Object activeBus;

    /** Old constructor used by tests and wrappers; resolves the controller from the tile/meta. */
    protected GregTechMultiTarget(Object tile, Object meta, String id, String machineType, Object recipeMap) {
        this.tile = tile;
        this.meta = meta == null ? (tile == null ? null : GregTechRecipes.invoke(tile, "getMetaTileEntity")) : meta;
        this.id = id == null ? "" : id;
        MultiblockStructure.Resolution resolution = MultiblockStructure.resolve(tile, this.meta);
        if (resolution.structure != null) {
            this.structure = resolution.structure;
            this.controllerMeta = this.structure.controllerMeta();
            this.controllerTile = this.structure.controllerTile();
            this.problem = null;
        } else {
            this.structure = null;
            this.controllerMeta = this.meta;
            this.controllerTile = tile;
            this.problem = resolution.problem;
        }
        Object map = recipeMap;
        String type = machineType;
        if (map == null) {
            map = recipeMapOf(this.controllerMeta);
        }
        if (type == null && map != null) {
            type = GregTechRecipes.machineType(map);
        }
        this.recipeMap = map;
        this.machineType = type == null ? "" : type;
        this.orderedInputs = GregTechRecipes.isAssemblyLineType(this.machineType);
    }

    protected GregTechMultiTarget(Object touchedTile, Object touchedMeta, String id, String machineType,
        Object recipeMap, MultiblockStructure structure, String problem) {
        this.tile = touchedTile;
        this.meta = touchedMeta;
        this.id = id == null ? "" : id;
        this.structure = structure;
        this.controllerMeta = structure == null ? touchedMeta : structure.controllerMeta();
        this.controllerTile = structure == null ? touchedTile : structure.controllerTile();
        this.problem = problem;
        Object map = recipeMap == null ? recipeMapOf(controllerMeta) : recipeMap;
        String type = machineType;
        if (type == null && map != null) {
            type = GregTechRecipes.machineType(map);
        }
        this.recipeMap = map;
        this.machineType = type == null ? "" : type;
        this.orderedInputs = GregTechRecipes.isAssemblyLineType(this.machineType);
    }

    /** Returns null when the tile is not a GregTech multiblock controller or hatch/bus. */
    public static GregTechMultiTarget wrap(Object tile, String id) {
        if (tile == null) {
            return null;
        }
        Object meta = GregTechRecipes.invoke(tile, "getMetaTileEntity");
        if (meta == null) {
            return null;
        }
        if (!MultiblockStructure.isMultiBlock(meta) && !looksLikePart(meta)) {
            return null;
        }
        MultiblockStructure.Resolution resolution = MultiblockStructure.resolve(tile, meta);
        if (resolution.structure == null) {
            if ("not_structure".equals(resolution.problem)) {
                return null;
            }
            return new GregTechMultiTarget(tile, meta, id, null, null, null, resolution.problem);
        }
        MultiblockStructure structure = resolution.structure;
        Object controller = structure.controllerMeta();
        Object map = recipeMapOf(controller);
        String type = map == null ? "" : GregTechRecipes.machineType(map);
        return new GregTechMultiTarget(tile, meta, id, type, map, structure, null);
    }

    private static boolean looksLikePart(Object meta) {
        String name = meta.getClass()
            .getName()
            .toLowerCase(Locale.ROOT);
        if (name.contains("hatch") || name.contains("bus") || name.contains("craftinginput")) {
            return true;
        }
        return MultiblockStructure.hasField(meta, "watchers");
    }

    private static Object recipeMapOf(Object controller) {
        if (controller == null) {
            return null;
        }
        Object map = GregTechRecipes.invoke(controller, "getRecipeMap");
        if (map == null) {
            map = GregTechRecipes.field(controller, "mRecipes");
        }
        return map;
    }

    static boolean isMultiBlock(Object meta) {
        return MultiblockStructure.isMultiBlock(meta);
    }

    public MultiblockStructure structure() {
        return structure;
    }

    // ---------------------------------------------------------------------------------------------
    // Identity, availability, state and claiming
    // ---------------------------------------------------------------------------------------------

    @Override
    public String id() {
        return id;
    }

    @Override
    public Object machineIdentity() {
        return structure != null ? structure.controllerMeta() : meta;
    }

    @Override
    public String machineType() {
        return machineType;
    }

    @Override
    public String typeOverride() {
        return typeOverride;
    }

    @Override
    public void setTypeOverride(String value) {
        typeOverride = value == null || value.trim()
            .isEmpty() ? null : value.trim();
    }

    private Object claimHost() {
        return structure != null ? structure.controllerMeta() : meta;
    }

    @Override
    public long voltage() {
        try {
            long value = EuMachine.Reflective.wrap(tile)
                .maxVoltage();
            return value > 0L ? value : 32L;
        } catch (Throwable ignored) {
            return 32L;
        }
    }

    @Override
    public boolean powered() {
        try {
            EuMachine machine = EuMachine.Reflective.wrap(tile);
            long capacity = machine.capacityEu();
            if (capacity <= 0L) {
                return true;
            }
            return machine.storedEu() > 0L;
        } catch (Throwable ignored) {
            return true;
        }
    }

    @Override
    public boolean available() {
        if (problem != null) {
            return true;
        }
        if (structure == null) {
            return false;
        }
        if (!structure.refresh(controllerTile)) {
            return false;
        }
        if (chunkUnloaded()) {
            return true;
        }
        return controllerPresent(false);
    }

    private boolean chunkUnloaded() {
        return !LiveTiles.chunkLoaded(controllerTile);
    }

    @Override
    public boolean replaced() {
        if (structure == null || !(controllerTile instanceof TileEntity) || chunkUnloaded()) {
            return false;
        }
        TileEntity now = LiveTiles.inWorld(controllerTile);
        Object nowMeta = now == null ? null : GregTechRecipes.invoke(now, "getMetaTileEntity");
        return now != null && (now != controllerTile || nowMeta != controllerMeta)
            && MultiblockStructure.isMultiBlock(nowMeta);
    }

    @Override
    public boolean fullyLoaded() {
        if (structure == null) {
            return !MultiblockStructure.controllerChunkUnloaded(meta);
        }
        if (chunkUnloaded()) {
            return false;
        }
        for (MultiblockStructure.Part part : structure.parts()) {
            if (!LiveTiles.chunkLoaded(part.tile)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean hasController() {
        return structure != null;
    }

    @Override
    public boolean chunkLoadedAt(int x, int y, int z) {
        if (!positioned(y)) {
            return true;
        }
        World world = LiveTiles.worldOf(controllerTile != null ? controllerTile : tile);
        if (world == null) {
            world = LiveTiles.worldOf(tile);
        }
        return world == null || world.blockExists(x, y, z);
    }

    private boolean controllerPresent() {
        if (structure == null || controllerMeta == null) {
            return false;
        }
        return controllerPresent(controllerTile != null && chunkUnloaded());
    }

    private boolean controllerPresent(boolean unloaded) {
        if (structure == null || controllerMeta == null) {
            return false;
        }
        if (controllerTile instanceof TileEntity) {
            TileEntity entity = (TileEntity) controllerTile;
            try {
                if (entity.isInvalid() && !unloaded) {
                    return false;
                }
            } catch (Throwable ignored) {
                // foreign fake tile
            }
            if (LiveTiles.worldOf(controllerTile) != null && !unloaded && !LiveTiles.current(controllerTile)) {
                return false;
            }
        }
        Object current = controllerTile == null ? controllerMeta : LiveTiles.metaOf(controllerTile);
        if (current != null && current != controllerMeta && current != meta) {
            return false;
        }
        return true;
    }

    @Override
    public boolean salvageAfterGone() {
        Object host = controllerTile != null ? controllerTile : tile;
        if (host instanceof TileEntity) {
            try {
                return !((TileEntity) host).isInvalid();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean busy() {
        return running();
    }

    @Override
    public boolean running() {
        if (structure == null || !structure.refresh(controllerTile)) {
            return false;
        }
        boolean unloaded = chunkUnloaded();
        if (unloaded || !controllerPresent(false)) {
            return false;
        }
        return progress() > 0 || maxProgress() > 0;
    }

    @Override
    public Object machineObject() {
        return tile;
    }

    @Override
    public Object owner() {
        return MachineClaims.owner(claimHost());
    }

    @Override
    public boolean claim(Object owner) {
        return MachineClaims.claim(claimHost(), owner);
    }

    @Override
    public void release(Object owner) {
        MachineClaims.release(claimHost(), owner);
    }

    @Override
    public int progress() {
        if (controllerMeta == null) {
            return -1;
        }
        int value = GregTechRecipes.intField(controllerMeta, "mProgresstime", Integer.MIN_VALUE);
        return value != Integer.MIN_VALUE ? Math.max(0, value)
            : Math.max(0, invokeInt(controllerMeta, "getProgresstime", 0));
    }

    @Override
    public int maxProgress() {
        if (controllerMeta == null) {
            return -1;
        }
        int value = GregTechRecipes.intField(controllerMeta, "mMaxProgresstime", Integer.MIN_VALUE);
        return value != Integer.MIN_VALUE ? Math.max(0, value)
            : Math.max(0, invokeInt(controllerMeta, "maxProgresstime", 0));
    }

    private boolean formed() {
        return structure != null && structure.refresh(controllerTile) && structure.formed();
    }

    private boolean allowedToWork() {
        if (controllerMeta == null) {
            return true;
        }
        Object value = invokeCached(ALLOWED_TO_WORK, controllerMeta);
        return !(value instanceof Boolean) || ((Boolean) value).booleanValue();
    }

    private boolean maintenanceIncomplete() {
        Object checks = fieldCached(MAINTENANCE_FIELD, controllerMeta);
        if (!(checks instanceof Boolean) || !((Boolean) checks).booleanValue()) {
            return false;
        }
        int have = invokeInt(controllerMeta, "getRepairStatus", 0);
        int ideal = invokeInt(controllerMeta, "getIdealStatus", 6);
        return have < ideal;
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        if (problem != null) {
            return problemReason();
        }
        if (structure == null || !structure.refresh(controllerTile)) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        if (chunkUnloaded()) {
            return Localized.key("scc_processing.refusal.chunk_unloaded");
        }
        if (!controllerPresent(false)) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        if (!structure.formed()) {
            return Localized.key("scc_processing.refusal.not_formed");
        }
        if (!allowedToWork()) {
            return Localized.key("scc_processing.refusal.disabled");
        }
        if (maintenanceIncomplete()) {
            return Localized.key("scc_processing.refusal.maintenance");
        }
        String energy = energyMissing(recipe);
        if (energy != null) {
            return energy;
        }
        if (recipe != null) {
            String precheck = stallPrecheck(recipe);
            if (precheck != null) {
                return precheck;
            }
        }
        long stored = storedEnergy();
        if (stored == 0 && (progress() > 0 || maxProgress() > 0)) {
            return Localized.key("scc_processing.refusal.no_power");
        }
        return null;
    }

    private String problemReason() {
        if ("shared".equals(problem)) {
            return Localized.key("scc_processing.refusal.shared_hatch");
        }
        if ("orphan".equals(problem)) {
            return Localized.key("scc_processing.refusal.hatch_not_attached");
        }
        return Localized.key("scc_processing.refusal.not_multiblock_tile");
    }

    private boolean steamPowered() {
        return controllerMeta != null && STEAM_TYPES.get(controllerMeta.getClass())
            .booleanValue();
    }

    private boolean needsEnergy(TaughtRecipe recipe) {
        return recipe == null || recipe.gtEut() != 0;
    }

    /** Refusal text when the machine has no source of energy or steam at all. */
    private String energyMissing(TaughtRecipe recipe) {
        if (!needsEnergy(recipe) || !energyHatchMetas().isEmpty()) {
            return null;
        }
        return Localized
            .key(steamPowered() ? "scc_processing.refusal.no_steam_hatch" : "scc_processing.refusal.no_energy_hatch");
    }

    private long storedEnergy() {
        if (steamPowered()) {
            return methodLong(controllerMeta, "getTotalSteamStored");
        }
        Object stored = fieldCached(STORED_EU_FIELD, controllerMeta);
        if (stored instanceof Number) {
            return ((Number) stored).longValue();
        }
        long total = -1L;
        for (Object hatch : energyHatchMetas()) {
            long value = methodLong(hatch, "getStoredEU");
            if (value < 0) {
                value = methodLong(hatch, "getEUVar");
            }
            if (value < 0) {
                value = methodLong(hatch, "getEnergyStored");
            }
            Object base = GregTechRecipes.invoke(hatch, "getBaseMetaTileEntity");
            if (value < 0 && base != null) {
                value = methodLong(base, "getStoredEU");
                if (value < 0) {
                    value = methodLong(base, "getEUVar");
                }
                if (value < 0) {
                    value = methodLong(base, "getEnergyStored");
                }
            }
            if (value < 0) {
                Object field = GregTechRecipes.field(hatch, "storedEu");
                if (!(field instanceof Number)) {
                    field = GregTechRecipes.field(hatch, "mEUStore");
                }
                if (field instanceof Number) {
                    value = ((Number) field).longValue();
                }
            }
            if (value >= 0) {
                total = total < 0 ? value : total + value;
            }
        }
        return total;
    }

    private static long methodLong(Object target, String name) {
        if (target == null) {
            return -1L;
        }
        Object value = GregTechRecipes.invoke(target, name);
        return value instanceof Number ? ((Number) value).longValue() : -1L;
    }

    private long queryVoltage() {
        long value = methodLong(controllerMeta, "getMaxInputVoltage");
        if (value > 0) {
            return value;
        }
        value = methodLong(controllerMeta, "getAverageInputVoltage");
        if (value > 0) {
            return value;
        }
        value = methodLong(controllerMeta, "getInputVoltage");
        return value > 0 ? value : -1L;
    }

    /** EU/t of all energy hatches, or -1 when unknown. The controller only counts the normal kind. */
    private long maxPower() {
        if (steamPowered()) {
            long tier = methodLong(controllerMeta, "getTierRecipes");
            return tier < 0 || tier > 14 ? -1L : 8L << (2 * tier);
        }
        long value = Math.max(methodLong(controllerMeta, "getMaxInputEu"), hatchPower());
        if (value > 0) {
            return value;
        }
        long voltage = queryVoltage();
        return voltage <= 0 ? -1L : times(voltage, methodLong(controllerMeta, "getMaxInputAmps"));
    }

    /** Laser, multi-amp and wireless hatches tell voltage and amps themselves. */
    private long hatchPower() {
        long total = 0L;
        for (Object hatch : energyHatchMetas()) {
            long voltage = methodLong(hatch, "maxEUInput");
            if (voltage > 0) {
                long power = times(voltage, methodLong(hatch, "maxAmperesIn"));
                total = total > Long.MAX_VALUE - power ? Long.MAX_VALUE : total + power;
            }
        }
        return total;
    }

    private static long times(long voltage, long amps) {
        long factor = Math.max(1L, amps);
        return voltage > Long.MAX_VALUE / factor ? Long.MAX_VALUE : voltage * factor;
    }

    private List<Object> inputBusMetas() {
        return structure == null ? Collections.emptyList() : structure.inputBusses();
    }

    private List<Object> outputBusMetas() {
        return structure == null ? Collections.emptyList() : structure.outputBusses();
    }

    private List<Object> inputHatchMetas() {
        return structure == null ? Collections.emptyList() : structure.inputHatches();
    }

    private List<Object> outputHatchMetas() {
        return structure == null ? Collections.emptyList() : structure.outputHatches();
    }

    private List<Object> energyHatchMetas() {
        return structure == null ? Collections.emptyList() : structure.energyHatches();
    }

    // ---------------------------------------------------------------------------------------------
    // Refusal and pre-checks
    // ---------------------------------------------------------------------------------------------

    /**
     * Leaves out parts whose chunk was unloaded or reloaded: GregTech may still list the old
     * object, and its content exists a second time in the object the world uses now.
     */
    private static List<MultiblockStructure.Part> inUse(List<MultiblockStructure.Part> parts) {
        boolean all = true;
        for (MultiblockStructure.Part part : parts) {
            if (!LiveTiles.current(part.tile)) {
                all = false;
                break;
            }
        }
        if (all) {
            return parts;
        }
        List<MultiblockStructure.Part> result = new ArrayList<MultiblockStructure.Part>(parts.size());
        for (MultiblockStructure.Part part : parts) {
            if (LiveTiles.current(part.tile)) {
                result.add(part);
            }
        }
        return result;
    }

    private List<MultiblockStructure.Part> usableInputBusParts() {
        return structure == null ? Collections.<MultiblockStructure.Part>emptyList()
            : inUse(structure.usableInputBusses());
    }

    private List<MultiblockStructure.Part> usableInputHatchParts() {
        return structure == null ? Collections.<MultiblockStructure.Part>emptyList()
            : inUse(structure.usableInputHatches());
    }

    private List<MultiblockStructure.Part> usableOutputBusParts() {
        return structure == null ? Collections.<MultiblockStructure.Part>emptyList()
            : inUse(structure.usableOutputBusses());
    }

    private List<MultiblockStructure.Part> usableOutputHatchParts() {
        return structure == null ? Collections.<MultiblockStructure.Part>emptyList()
            : inUse(structure.usableOutputHatches());
    }

    @Override
    public String refusal(TaughtRecipe recipe) {
        if (recipe == null) {
            return Localized.key("scc_processing.refusal.no_recipe");
        }
        if (problem != null) {
            return problemReason();
        }
        if (structure == null || !structure.refresh(controllerTile)) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        boolean unloaded = chunkUnloaded();
        if (!unloaded && !controllerPresent(false)) {
            return Localized.key("scc_processing.refusal.no_controller");
        }
        if (unloaded) {
            return null;
        }
        if (!structure.formed()) {
            return Localized.key("scc_processing.refusal.not_formed");
        }
        if (!allowedToWork()) {
            return Localized.key("scc_processing.refusal.disabled");
        }
        if (maintenanceIncomplete()) {
            return Localized.key("scc_processing.refusal.maintenance");
        }
        boolean ghost = recipe.circuitGhostable() && recipe.circuit() != null && selectableCircuit();
        String pre = recipePrecheck(recipe, 1, ghost);
        if (pre != null) {
            return pre;
        }
        String energy = energyMissing(recipe);
        if (energy != null) {
            return energy;
        }
        if (orderedInputs()) {
            return null;
        }
        Object validationMap = mapForRecipe(recipe);
        if (!GregTechValidation.supports(validationMap)) {
            return null;
        }
        return GregTechValidation.validate(validationMap, recipe, queryVoltage(), maxPower(), ghost, true);
    }

    private Object mapForRecipe(TaughtRecipe recipe) {
        int required = requiredMachineMode(recipe);
        if (required >= 0) {
            List<Object> maps = availableRecipeMaps();
            if (required < maps.size()) {
                return maps.get(required);
            }
        }
        return recipeMap;
    }

    /**
     * Checks applied while a round is already running or loaded: no input capacity recheck,
     * because our own inputs are still sitting in the buses/hatches until GregTech consumes them.
     */
    private String stallPrecheck(TaughtRecipe recipe) {
        String conditions = conditions(recipe);
        return conditions != null ? conditions : outputPrecheck(recipe, 1);
    }

    /** Mode, cleanroom, coil heat and voltage: what the machine itself must bring. */
    private String conditions(TaughtRecipe recipe) {
        String mode = modeRefusal(recipe);
        if (mode != null) {
            return mode;
        }
        if (recipe.needsCleanroom() && !cleanroomValid()) {
            return Localized.key("scc_processing.refusal.needs_cleanroom");
        }
        if (recipe.needsCoilHeat()) {
            int heat = heatingCapacity();
            if (heat != Integer.MIN_VALUE && heat < recipe.gtSpecialValue()) {
                return Localized.key(
                    "scc_processing.refusal.needs_heat",
                    Integer.valueOf(recipe.gtSpecialValue()),
                    Integer.valueOf(heat));
            }
        }
        if (recipe.gtEut() > 0) {
            long max = maxPower();
            if (max > 0 && recipe.gtEut() > max) {
                return Localized.key("scc_processing.refusal.needs_voltage", Integer.valueOf(recipe.gtEut()));
            }
        }
        return null;
    }

    /** Structural and capacity checks that do not depend on network stock. */
    private String recipePrecheck(TaughtRecipe recipe, int runs, boolean ghostCircuit) {
        String conditions = conditions(recipe);
        if (conditions != null) {
            return conditions;
        }
        if (wrongMap(recipe)) {
            // Buses still filter for the present mode; they are looked at after the change.
            return outputPrecheck(recipe, runs);
        }
        if (orderedInputs()) {
            return orderedPrecheck(recipe, runs, ghostCircuit);
        }
        return normalPrecheck(recipe, runs, ghostCircuit);
    }

    private String normalPrecheck(TaughtRecipe recipe, int runs, boolean ghostCircuit) {
        boolean needsItems = !recipe.consumedPerRun()
            .isEmpty()
            || !recipe.toolKeys()
                .isEmpty()
            || recipe.circuit() != null
            || recipe.specialItem() != null;
        List<MultiblockStructure.Part> buses = usableInputBusParts();
        if (needsItems && buses.isEmpty()) {
            String firstItem = firstRequiredItem(recipe);
            if (hasOnlyMeInputs()) {
                return Localized.key("scc_processing.refusal.no_input_bus_only_me", firstItem);
            }
            return Localized.key("scc_processing.refusal.no_input_bus_for", firstItem);
        }
        if (needsItems) {
            boolean separated = inputSeparationEnabled();
            MultiblockStructure.Part bus = fittingBus(recipe, runs, ghostCircuit, separated, buses);
            if (bus == null) {
                return Localized.key("scc_processing.refusal.input_bus_full_for", firstRequiredItem(recipe));
            }
            String circuit = foreignCircuit(recipe, bus, separated, buses);
            if (circuit != null) {
                return circuit;
            }
            String separatedTool = separatedToolElsewhere(recipe, ghostCircuit, bus, separated, buses);
            if (separatedTool != null) {
                return separatedTool;
            }
        }
        List<RecipeFluid> fluidInputs = recipe.fluidIngredients();
        if (!fluidInputs.isEmpty()) {
            List<MultiblockStructure.Part> hatches = usableInputHatchParts();
            if (hatches.isEmpty()) {
                if (hasOnlyMeHatches(inputHatchMetas())) {
                    return Localized.key(
                        "scc_processing.refusal.no_input_hatch_only_me",
                        describeFluid(
                            fluidInputs.get(0)
                                .fluid()));
                }
                return Localized.key(
                    "scc_processing.refusal.no_input_hatch_for",
                    describeFluid(
                        fluidInputs.get(0)
                            .fluid()));
            }
            if (hatches.size() < fluidInputs.size()) {
                RecipeFluid missing = fluidInputs.get(hatches.size());
                return Localized.key(
                    "scc_processing.refusal.input_hatch_missing",
                    Integer.valueOf(hatches.size() + 1),
                    describeFluid(missing.fluid()));
            }
            if (fluidInputs.size() == 1) {
                RecipeFluid fluid = fluidInputs.get(0);
                boolean found = false;
                for (MultiblockStructure.Part part : hatches) {
                    if (hatchCanTake(part.meta, fluid.fluid(), multiply(fluid.amount(), runs), false)) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    return Localized.key(
                        "scc_processing.refusal.input_hatch_full",
                        describeFluid(fluid.fluid()),
                        Integer.valueOf(multiply(fluid.amount(), runs)));
                }
            } else {
                List<Object> assigned = new ArrayList<Object>();
                for (RecipeFluid fluid : fluidInputs) {
                    boolean found = false;
                    for (MultiblockStructure.Part part : hatches) {
                        if (assigned.contains(part.meta)) {
                            continue;
                        }
                        if (hatchCanTake(part.meta, fluid.fluid(), multiply(fluid.amount(), runs), false)) {
                            assigned.add(part.meta);
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        return Localized.key(
                            "scc_processing.refusal.input_hatch_full",
                            describeFluid(fluid.fluid()),
                            Integer.valueOf(multiply(fluid.amount(), runs)));
                    }
                }
            }
        }
        return outputPrecheck(recipe, runs);
    }

    private String orderedPrecheck(TaughtRecipe recipe, int runs, boolean ghostCircuit) {
        for (ItemKey tool : recipe.toolKeys()) {
            if (tool != null) {
                return Localized.key("scc_processing.refusal.ordered_tools", describeItem(tool));
            }
        }
        if (recipe.circuit() != null || recipe.specialItem() != null) {
            return Localized.key(
                "scc_processing.refusal.ordered_tools",
                describeItem(recipe.circuit() != null ? recipe.circuit() : recipe.specialItem()));
        }
        List<RecipeIngredient> slots = recipe.consumedIngredients();
        List<TaughtRecipe> held = heldSequenceRecipes();
        if (held.isEmpty()) {
            return Localized.key("scc_processing.refusal.data_stick_missing");
        }
        boolean found = false;
        for (TaughtRecipe candidate : held) {
            if (GregTechRecipes.sameAssemblyLineRecipe(candidate, recipe)) {
                found = true;
                break;
            }
        }
        if (!found) {
            return Localized.key("scc_processing.refusal.recipe_not_held");
        }
        List<Object> buses = inputBusMetas();
        for (int i = 0; i < slots.size(); i++) {
            RecipeIngredient slot = slots.get(i);
            if (i >= buses.size()) {
                return Localized
                    .key("scc_processing.refusal.bus_missing", Integer.valueOf(i + 1), describeItem(slot.item()));
            }
            Object bus = buses.get(i);
            MultiblockStructure.Part part = structure.partOf(bus);
            if (part == null || !part.usable) {
                return Localized
                    .key("scc_processing.refusal.bus_unusable", Integer.valueOf(i + 1), describeItem(slot.item()));
            }
            if (!busAcceptsAny(bus, slot)) {
                return Localized
                    .key("scc_processing.refusal.bus_filtered", Integer.valueOf(i + 1), describeItem(slot.item()));
            }
            boolean fits = false;
            for (ItemKey candidate : acceptableKeys(slot)) {
                int limit = Math.min(stackLimit(inventory(bus)), maxStack(candidate));
                int need = slot.countFor(candidate) * runs;
                if (limit > 0 && need <= limit) {
                    fits = true;
                    break;
                }
            }
            if (!fits) {
                return Localized
                    .key("scc_processing.refusal.bus_full", Integer.valueOf(i + 1), describeItem(slot.item()));
            }
        }
        List<RecipeFluid> fluids = recipe.fluidIngredients();
        List<Object> hatches = inputHatchMetas();
        for (int i = 0; i < fluids.size(); i++) {
            RecipeFluid fluid = fluids.get(i);
            if (i >= hatches.size()) {
                return Localized.key(
                    "scc_processing.refusal.input_hatch_missing",
                    Integer.valueOf(i + 1),
                    describeFluid(fluid.fluid()));
            }
            Object hatch = hatches.get(i);
            MultiblockStructure.Part part = structure.partOf(hatch);
            if (part == null || !part.usable) {
                return Localized.key(
                    "scc_processing.refusal.input_hatch_unusable",
                    Integer.valueOf(i + 1),
                    describeFluid(fluid.fluid()));
            }
            if (!hatchCanTake(hatch, fluid.fluid(), multiply(fluid.amount(), runs), false)) {
                return Localized.key(
                    "scc_processing.refusal.input_hatch_full",
                    describeFluid(fluid.fluid()),
                    Integer.valueOf(multiply(fluid.amount(), runs)));
            }
        }
        return outputPrecheck(recipe, runs);
    }

    private String outputPrecheck(TaughtRecipe recipe, int runs) {
        if (recipe.byproducts()
            .isEmpty()) {
            ItemKey key = recipe.output();
            int count = multiply(recipe.outputCount(), runs);
            List<MultiblockStructure.Part> outputs = usableOutputBusParts();
            if (outputs.isEmpty()) {
                if (hasOnlyMeOutputs(outputBusMetas())) {
                    return Localized.key("scc_processing.refusal.no_output_bus_only_me", describeItem(key));
                }
                return Localized.key("scc_processing.refusal.no_output_bus_for", describeItem(key));
            }
            if (outputBusFullFor(outputs, key, count)) {
                return Localized.key("scc_processing.refusal.output_bus_full_for", describeItem(key));
            }
        } else {
            Map<ItemKey, Integer> items = outputItemCounts(recipe, runs);
            if (!items.isEmpty()) {
                List<MultiblockStructure.Part> outputs = usableOutputBusParts();
                if (outputs.isEmpty()) {
                    ItemKey first = items.keySet()
                        .iterator()
                        .next();
                    if (hasOnlyMeOutputs(outputBusMetas())) {
                        return Localized.key("scc_processing.refusal.no_output_bus_only_me", describeItem(first));
                    }
                    return Localized.key("scc_processing.refusal.no_output_bus_for", describeItem(first));
                }
                ItemKey full = outputBusRoomFailure(items);
                if (full != null) {
                    return Localized.key("scc_processing.refusal.output_bus_full_for", describeItem(full));
                }
            }
        }
        if (!recipe.fluidOutputs()
            .isEmpty()) {
            Map<FluidKey, Integer> fluids = outputFluidCounts(recipe, runs);
            if (!fluids.isEmpty()) {
                List<MultiblockStructure.Part> outputs = usableOutputHatchParts();
                if (outputs.isEmpty()) {
                    FluidKey first = fluids.keySet()
                        .iterator()
                        .next();
                    if (hasOnlyMeOutputs(outputHatchMetas())) {
                        return Localized.key("scc_processing.refusal.no_output_hatch_only_me", describeFluid(first));
                    }
                    return Localized.key("scc_processing.refusal.no_output_hatch_for", describeFluid(first));
                }
                FluidKey full = outputFluidRoomFailure(fluids);
                if (full != null) {
                    return Localized.key("scc_processing.refusal.output_hatch_full_for", describeFluid(full));
                }
            }
        }
        return null;
    }

    private boolean outputBusFullFor(List<MultiblockStructure.Part> buses, ItemKey key, int remaining) {
        if (key == null || remaining <= 0) {
            return false;
        }
        for (MultiblockStructure.Part part : buses) {
            if (remaining <= 0) {
                return false;
            }
            Object bus = part.meta;
            if (!outputBusAccepting(bus, key)) {
                continue;
            }
            IInventory inventory = inventory(bus);
            int slots = size(inventory);
            ItemStack probe = key.toStack(1);
            int limit = Math.min(stackLimit(inventory), maxStack(probe));
            for (int slot = 0; slot < slots && remaining > 0; slot++) {
                ItemStack current = stack(inventory, slot);
                if (valid(current) && !key.matches(current)) {
                    continue;
                }
                int have = valid(current) ? current.stackSize : 0;
                int put = Math.min(remaining, Math.max(0, limit - have));
                if (put > 0) {
                    remaining -= put;
                }
            }
        }
        return remaining > 0;
    }

    private static boolean hasOnlyMeInputs(List<Object> list) {
        boolean sawUnusable = false;
        for (Object each : list) {
            if (each == null) {
                continue;
            }
            if (MultiblockStructure.isMe(each) || MultiblockStructure.isCraftingInput(each)
                || MultiblockStructure.isVoid(each)) {
                sawUnusable = true;
            } else {
                return false;
            }
        }
        return sawUnusable;
    }

    private boolean hasOnlyMeInputs() {
        return hasOnlyMeInputs(inputBusMetas()) || hasOnlyMeInputs(inputHatchMetas())
            || hasOnlyMeInputs(structure == null ? Collections.emptyList() : structure.dualInputs());
    }

    private static boolean hasOnlyMeHatches(List<Object> list) {
        return hasOnlyMeInputs(list);
    }

    private static boolean hasOnlyMeOutputs(List<Object> list) {
        return hasOnlyMeInputs(list);
    }

    private static String firstRequiredItem(TaughtRecipe recipe) {
        for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                return describeItem(entry.getKey());
            }
        }
        if (!recipe.toolKeys()
            .isEmpty()) {
            return describeItem(
                recipe.toolKeys()
                    .get(0));
        }
        if (recipe.circuit() != null) {
            return describeItem(recipe.circuit());
        }
        if (recipe.specialItem() != null) {
            return describeItem(recipe.specialItem());
        }
        if (!recipe.fluidIngredients()
            .isEmpty()) {
            return describeFluid(
                recipe.fluidIngredients()
                    .get(0)
                    .fluid());
        }
        return "";
    }

    private static ItemKey primaryKey(RecipeIngredient ingredient) {
        return ingredient.item();
    }

    /** Tools, real circuit and special item this bus still lacks, one of each. */
    private List<ItemKey> missingTools(TaughtRecipe recipe, Object bus, boolean ghostCircuit) {
        return missingTools(recipe, bus, ghostCircuit, inputSeparationEnabled());
    }

    private List<ItemKey> missingTools(TaughtRecipe recipe, Object bus, boolean ghostCircuit, boolean separated) {
        Set<ItemKey> wanted = wantedTools(recipe, ghostCircuit);
        if (wanted.isEmpty()) {
            return Collections.emptyList();
        }
        boolean pooled = !separated;
        List<ItemKey> missing = new ArrayList<ItemKey>(wanted.size());
        for (ItemKey tool : wanted) {
            // GregTech reads a programmed circuit in the controller slot for every bus.
            boolean inController = tool.equals(recipe.circuit()) && tool.equals(controllerItem());
            if (countInBus(bus, tool) <= 0 && !inController && !(pooled && countInBuses(tool) > 0)) {
                missing.add(tool);
            }
        }
        return missing;
    }

    private Set<ItemKey> wantedTools(TaughtRecipe recipe, boolean ghostCircuit) {
        boolean circuit = recipe.circuit() != null && !ghostCircuit;
        boolean special = recipe.specialItem() != null && !hasSpecialSlot();
        if (recipe.toolKeys()
            .isEmpty() && !circuit
            && !special) {
            return Collections.emptySet();
        }
        Set<ItemKey> wanted = new LinkedHashSet<ItemKey>(recipe.toolKeys());
        if (circuit) {
            wanted.add(recipe.circuit());
        }
        if (special) {
            wanted.add(recipe.specialItem());
        }
        return wanted;
    }

    private boolean inputSeparationEnabled() {
        Object separated = GregTechRecipes.invoke(controllerMeta, "isInputSeparationEnabled");
        return Boolean.TRUE.equals(separated);
    }

    private int countInBuses(ItemKey key) {
        int count = 0;
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            count += countInBus(part.meta, key);
        }
        return count;
    }

    /** With input separation another bus's tool is not visible; say so instead of duplicating it. */
    private String separatedToolElsewhere(TaughtRecipe recipe, boolean ghostCircuit, MultiblockStructure.Part chosen) {
        return separatedToolElsewhere(recipe, ghostCircuit, chosen, inputSeparationEnabled());
    }

    private String separatedToolElsewhere(TaughtRecipe recipe, boolean ghostCircuit, MultiblockStructure.Part chosen,
        boolean separated) {
        return separatedToolElsewhere(recipe, ghostCircuit, chosen, separated, usableInputBusParts());
    }

    private String separatedToolElsewhere(TaughtRecipe recipe, boolean ghostCircuit, MultiblockStructure.Part chosen,
        boolean separated, List<MultiblockStructure.Part> buses) {
        if (!separated || chosen == null) {
            return null;
        }
        for (ItemKey tool : wantedTools(recipe, ghostCircuit)) {
            if (tool.equals(recipe.circuit()) && tool.equals(controllerItem())) {
                continue;
            }
            if (countInBus(chosen.meta, tool) > 0) {
                continue;
            }
            for (MultiblockStructure.Part part : buses) {
                if (part == chosen) {
                    continue;
                }
                if (countInBus(part.meta, tool) > 0) {
                    return Localized
                        .key("scc_processing.refusal.tool_other_bus", describeItem(tool), Integer.valueOf(part.number));
                }
            }
        }
        return null;
    }

    private static Map<ItemKey, Integer> consumedItems(TaughtRecipe recipe) {
        Map<ItemKey, Integer> consumed = new LinkedHashMap<ItemKey, Integer>();
        for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
            .entrySet()) {
            long count = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (entry.getKey() != null && count > 0L) {
                addCount(consumed, entry.getKey(), (int) Math.min(Integer.MAX_VALUE, count));
            }
        }
        return consumed;
    }

    /** Everything that has to fit into this one bus together: tools first, then the ingredients. */
    private Map<ItemKey, Integer> neededIn(Object bus, TaughtRecipe recipe, int runs, boolean ghostCircuit) {
        return neededIn(bus, recipe, runs, ghostCircuit, missingTools(recipe, bus, ghostCircuit));
    }

    private Map<ItemKey, Integer> neededIn(Object bus, TaughtRecipe recipe, int runs, boolean ghostCircuit,
        List<ItemKey> missing) {
        Map<ItemKey, Long> consumed = recipe.consumedPerRun();
        if (missing.isEmpty() && consumed.size() == 1) {
            Map.Entry<ItemKey, Long> only = consumed.entrySet()
                .iterator()
                .next();
            long count = only.getValue() == null ? 0L
                : only.getValue()
                    .longValue();
            int need = multiply((int) Math.min(Integer.MAX_VALUE, count), runs);
            return Collections.singletonMap(only.getKey(), Integer.valueOf(need));
        }
        Map<ItemKey, Integer> needed = new LinkedHashMap<ItemKey, Integer>();
        for (ItemKey tool : missing) {
            addCount(needed, tool, 1);
        }
        for (Map.Entry<ItemKey, Long> entry : consumed.entrySet()) {
            long count = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (entry.getKey() != null && count > 0L) {
                addCount(needed, entry.getKey(), multiply((int) Math.min(Integer.MAX_VALUE, count), runs));
            }
        }
        return needed;
    }

    private MultiblockStructure.Part fittingBus(TaughtRecipe recipe, int runs, boolean ghostCircuit) {
        return fittingBus(recipe, runs, ghostCircuit, inputSeparationEnabled(), usableInputBusParts());
    }

    /**
     * The bus that takes the whole round, or null. The one that already holds the tools comes
     * first: after a repair GregTech may list the buses in another order.
     */
    private MultiblockStructure.Part fittingBus(TaughtRecipe recipe, int runs, boolean ghostCircuit, boolean separated,
        List<MultiblockStructure.Part> buses) {
        Set<ItemKey> wanted = wantedTools(recipe, ghostCircuit);
        if (wanted.isEmpty()) {
            Map<ItemKey, Long> consumed = recipe.consumedPerRun();
            if (consumed.size() == 1) {
                Map.Entry<ItemKey, Long> only = consumed.entrySet()
                    .iterator()
                    .next();
                long count = only.getValue() == null ? 0L
                    : only.getValue()
                        .longValue();
                if (only.getKey() != null && count > 0L) {
                    int need = multiply((int) Math.min(Integer.MAX_VALUE, count), runs);
                    for (MultiblockStructure.Part part : buses) {
                        if ((!ghostCircuit || part.circuitSlot >= 0) && busHasRoom(part.meta, only.getKey(), need)) {
                            return part;
                        }
                    }
                }
                return null;
            }
            Map<ItemKey, Integer> needed = neededIn(null, recipe, runs, ghostCircuit, Collections.emptyList());
            for (MultiblockStructure.Part part : buses) {
                if ((!ghostCircuit || part.circuitSlot >= 0) && busFits(part.meta, needed)) {
                    return part;
                }
            }
            return null;
        }
        MultiblockStructure.Part best = null;
        int bestScore = Integer.MAX_VALUE;
        for (MultiblockStructure.Part part : buses) {
            List<ItemKey> missing = missingTools(recipe, part.meta, ghostCircuit, separated);
            int score = toolPresenceScore(recipe, part.meta, ghostCircuit);
            if (score < bestScore && (!ghostCircuit || part.circuitSlot >= 0)
                && busFits(part.meta, neededIn(part.meta, recipe, runs, ghostCircuit, missing))) {
                best = part;
                bestScore = score;
            }
        }
        return best;
    }

    /** Prefer the bus that already physically holds the wanted tools, even when buses are pooled. */
    private int toolPresenceScore(TaughtRecipe recipe, Object bus, boolean ghostCircuit) {
        int score = 0;
        for (ItemKey tool : wantedTools(recipe, ghostCircuit)) {
            boolean inController = tool.equals(recipe.circuit()) && tool.equals(controllerItem());
            if (!inController && countInBus(bus, tool) <= 0) {
                score++;
            }
        }
        return score;
    }

    /**
     * Without input separation GregTech mixes all buses, so a circuit selected in another bus
     * belongs to this recipe too and could turn the items into something else.
     */
    private String foreignCircuit(TaughtRecipe recipe, MultiblockStructure.Part chosen) {
        return foreignCircuit(recipe, chosen, inputSeparationEnabled(), usableInputBusParts());
    }

    private String foreignCircuit(TaughtRecipe recipe, MultiblockStructure.Part chosen, boolean separated) {
        return foreignCircuit(recipe, chosen, separated, usableInputBusParts());
    }

    private String foreignCircuit(TaughtRecipe recipe, MultiblockStructure.Part chosen, boolean separated,
        List<MultiblockStructure.Part> buses) {
        ItemKey inController = controllerItem();
        if (inController != null && GregTechRecipes.isCircuitStack(inController.toStack(1))
            && !inController.equals(recipe.circuit())) {
            return Localized.key("scc_processing.refusal.controller_circuit", describeItem(inController));
        }
        if (separated) {
            return null;
        }
        for (MultiblockStructure.Part part : buses) {
            ItemKey selected = part == chosen || part.circuitSlot < 0 ? null
                : circuitInSlot(part.meta, part.circuitSlot);
            if (selected != null && !selected.equals(recipe.circuit())) {
                return Localized
                    .key("scc_processing.refusal.other_circuit", Integer.valueOf(part.number), describeItem(selected));
            }
        }
        return null;
    }

    private static int multiply(int count, int runs) {
        long value = (long) count * (long) Math.max(1, runs);
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, value));
    }

    private static void addCount(Map<ItemKey, Integer> map, ItemKey key, int count) {
        if (key == null || count <= 0) {
            return;
        }
        Integer current = map.get(key);
        map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + count));
    }

    private String modeRefusal(TaughtRecipe recipe) {
        int required = requiredMachineMode(recipe);
        if (required < 0) {
            return null;
        }
        int current = currentMachineMode();
        if (current == required) {
            return null;
        }
        if (!supportsMachineModeSwitch()) {
            return Localized.key("scc_processing.refusal.needs_mode", machineModeName(required));
        }
        return null;
    }

    private int heatingCapacity() {
        Object value = GregTechRecipes.invoke(controllerMeta, "getHeatingCapacity");
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        Object field = GregTechRecipes.field(controllerMeta, "mHeatingCapacity");
        if (field instanceof Number) {
            return ((Number) field).intValue();
        }
        return Integer.MIN_VALUE;
    }

    private boolean cleanroomValid() {
        Object reference = GregTechRecipes.field(controllerMeta, "cleanroomReference");
        if (reference == null) {
            Object getter = GregTechRecipes.invoke(controllerMeta, "getCleanroom");
            if (getter != null) {
                reference = getter;
            }
        }
        if (reference == null) {
            return false;
        }
        Object room = GregTechRecipes.invoke(reference, "getCleanroom");
        if (room == null) {
            room = GregTechRecipes.invoke(controllerMeta, "getCleanroom");
        }
        if (room == null) {
            return false;
        }
        Object valid = GregTechRecipes.invoke(room, "isValidCleanroom");
        if (!(valid instanceof Boolean) || !((Boolean) valid).booleanValue()) {
            return false;
        }
        Object cleanness = GregTechRecipes.invoke(room, "getCleanness");
        return !(cleanness instanceof Number) || ((Number) cleanness).intValue() != 0;
    }

    // ---------------------------------------------------------------------------------------------
    // Item buses, tools and circuit slots
    // ---------------------------------------------------------------------------------------------

    private static IInventory inventory(Object object) {
        return object instanceof IInventory ? (IInventory) object : null;
    }

    private static int size(IInventory inventory) {
        if (inventory == null) {
            return 0;
        }
        try {
            return Math.max(0, inventory.getSizeInventory());
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static ItemStack stack(IInventory inventory, int slot) {
        if (inventory == null || slot < 0 || slot >= size(inventory)) {
            return null;
        }
        try {
            return inventory.getStackInSlot(slot);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean set(IInventory inventory, int slot, ItemStack stack) {
        if (inventory == null || slot < 0 || slot >= size(inventory)) {
            return false;
        }
        try {
            inventory.setInventorySlotContents(slot, stack);
            inventory.markDirty();
            ItemStack now = inventory.getStackInSlot(slot);
            if (stack == null || now == null) {
                return stack == now;
            }
            return now.getItem() == stack.getItem() && now.stackSize == stack.stackSize;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean valid(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }

    private static int stackLimit(IInventory inventory) {
        if (inventory == null) {
            return 64;
        }
        try {
            int limit = inventory.getInventoryStackLimit();
            return limit > 0 ? Math.min(limit, 64) : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    private static int maxStack(ItemKey key) {
        if (key == null) {
            return 64;
        }
        try {
            int limit = key.toStack(1)
                .getMaxStackSize();
            return limit > 0 ? limit : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    private int busCircuitSlot(Object bus) {
        if (structure != null) {
            MultiblockStructure.Part part = structure.partOf(bus);
            if (part != null) {
                return part.circuitSlot;
            }
        }
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return -1;
        }
        Object allow = GregTechRecipes.invoke(bus, "allowSelectCircuit");
        if (allow instanceof Boolean && !((Boolean) allow).booleanValue()) {
            return -1;
        }
        Object value = GregTechRecipes.invoke(bus, "getCircuitSlot");
        if (!(value instanceof Number)) {
            return -1;
        }
        int slot = ((Number) value).intValue();
        return slot >= 0 && slot < size(inventory) ? slot : -1;
    }

    private boolean busAcceptsAny(Object bus, RecipeIngredient slot) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return false;
        }
        int circuit = busCircuitSlot(bus);
        for (int i = 0; i < size(inventory); i++) {
            if (i == circuit) {
                continue;
            }
            for (ItemKey key : acceptableKeys(slot)) {
                ItemStack probe = key.toStack(1);
                if (probe != null && canPutStack(bus, i, probe)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<ItemKey> acceptableKeys(RecipeIngredient ingredient) {
        List<ItemKey> keys = new ArrayList<ItemKey>();
        if (ingredient.item() != null) {
            keys.add(ingredient.item());
        }
        for (RecipeIngredient alternative : ingredient.alternatives()) {
            if (alternative.item() != null && !keys.contains(alternative.item())) {
                keys.add(alternative.item());
            }
        }
        return keys;
    }

    private static final Object NO_ALLOW_PUT_STACK = new Object();
    private static final ClassValue<Object> ALLOW_PUT_STACKS = new ClassValue<Object>() {

        @Override
        protected Object computeValue(Class<?> type) {
            for (java.lang.reflect.Method candidate : type.getMethods()) {
                if (candidate.getName()
                    .equals("allowPutStack") && candidate.getParameterTypes().length == 4) {
                    candidate.setAccessible(true);
                    return candidate;
                }
            }
            return NO_ALLOW_PUT_STACK;
        }
    };

    private boolean canPutStack(Object bus, int slot, ItemStack probe) {
        try {
            Object cached = ALLOW_PUT_STACKS.get(bus.getClass());
            if (!(cached instanceof java.lang.reflect.Method)) {
                return true;
            }
            java.lang.reflect.Method method = (java.lang.reflect.Method) cached;
            Object base = GregTechRecipes.invoke(bus, "getBaseMetaTileEntity");
            Object facing = base == null ? ForgeDirection.UNKNOWN : GregTechRecipes.invoke(base, "getFrontFacing");
            if (!(facing instanceof ForgeDirection)) {
                facing = ForgeDirection.UNKNOWN;
            }
            Object result = method.invoke(bus, base, Integer.valueOf(slot), facing, probe);
            return !(result instanceof Boolean) || ((Boolean) result).booleanValue();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private int busRoom(Object bus, ItemKey key) {
        IInventory inventory = inventory(bus);
        if (inventory == null || key == null) {
            return 0;
        }
        int circuit = busCircuitSlot(bus);
        int limit = Math.min(stackLimit(inventory), maxStack(key));
        ItemStack probe = key.toStack(1);
        int room = 0;
        for (int slot = 0; slot < size(inventory); slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current) && !key.matches(current)) {
                continue;
            }
            if (!canPutStack(bus, slot, probe)) {
                continue;
            }
            int have = valid(current) ? current.stackSize : 0;
            room += Math.max(0, limit - have);
        }
        return room;
    }

    private boolean busHasRoom(Object bus, ItemKey key, int need) {
        IInventory inventory = inventory(bus);
        if (inventory == null || key == null) {
            return false;
        }
        if (need <= 0) {
            return true;
        }
        int circuit = busCircuitSlot(bus);
        ItemStack probe = key.toStack(1);
        int limit = Math.min(stackLimit(inventory), maxStack(probe));
        int room = 0;
        for (int slot = 0; slot < size(inventory); slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current) && !key.matches(current)) {
                continue;
            }
            if (!canPutStack(bus, slot, probe)) {
                continue;
            }
            int have = valid(current) ? current.stackSize : 0;
            room += Math.max(0, limit - have);
            if (room >= need) {
                return true;
            }
        }
        return false;
    }

    private static int maxStack(ItemStack probe) {
        if (probe == null) {
            return 64;
        }
        try {
            int limit = probe.getMaxStackSize();
            return limit > 0 ? limit : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    private boolean busFits(Object bus, Map<ItemKey, Integer> counts) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return false;
        }
        if (counts.size() == 1) {
            Map.Entry<ItemKey, Integer> only = counts.entrySet()
                .iterator()
                .next();
            int need = only.getValue() == null ? 0
                : only.getValue()
                    .intValue();
            return need <= 0 || busHasRoom(bus, only.getKey(), need);
        }
        int circuit = busCircuitSlot(bus);
        int slots = size(inventory);
        ItemStack[] simulated = new ItemStack[slots];
        for (int i = 0; i < slots; i++) {
            ItemStack existing = stack(inventory, i);
            simulated[i] = valid(existing) ? existing.copy() : null;
        }
        for (Map.Entry<ItemKey, Integer> entry : counts.entrySet()) {
            ItemKey key = entry.getKey();
            int remaining = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            if (key == null || remaining <= 0) {
                continue;
            }
            int limit = Math.min(stackLimit(inventory), maxStack(key));
            for (int slot = 0; slot < slots && remaining > 0; slot++) {
                if (slot == circuit) {
                    continue;
                }
                ItemStack current = simulated[slot];
                if (valid(current) && !key.matches(current)) {
                    continue;
                }
                if (!canPutStack(bus, slot, key.toStack(1))) {
                    continue;
                }
                int have = valid(current) ? current.stackSize : 0;
                int put = Math.min(remaining, Math.max(0, limit - have));
                if (put <= 0) {
                    continue;
                }
                if (have == 0) {
                    simulated[slot] = key.toStack(put);
                } else {
                    current.stackSize = have + put;
                }
                remaining -= put;
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    private int countInBus(Object bus, ItemKey key) {
        IInventory inventory = inventory(bus);
        if (inventory == null || key == null) {
            return 0;
        }
        int circuit = busCircuitSlot(bus);
        int count = 0;
        for (int slot = 0; slot < size(inventory); slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current) && key.matches(current)) {
                count += current.stackSize;
            }
        }
        return count;
    }

    private int controllerSlot() {
        if (structure != null) {
            return structure.controllerSlot();
        }
        if (!(controllerMeta instanceof IInventory)) {
            return -1;
        }
        int index = invokeInt(controllerMeta, "getControllerSlotIndex", 1);
        return index >= 0 && index < size((IInventory) controllerMeta) ? index : -1;
    }

    private ItemKey controllerItem() {
        int slot = controllerSlot();
        ItemStack current = slot < 0 ? null : stack((IInventory) controllerMeta, slot);
        return valid(current) ? ItemKey.of(current) : null;
    }

    private int countToolAnywhere(ItemKey key) {
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            count += countInBus(part.meta, key);
        }
        int controller = controllerSlot();
        if (controller >= 0 && controllerMeta instanceof IInventory) {
            ItemStack current = stack((IInventory) controllerMeta, controller);
            if (valid(current) && key.matches(current)) {
                count += current.stackSize;
            }
        }
        return count;
    }

    @Override
    public List<ItemKey> heldTools() {
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            addContents(keys, part.meta);
        }
        int controller = controllerSlot();
        if (controller >= 0 && controllerMeta instanceof IInventory) {
            ItemStack current = stack((IInventory) controllerMeta, controller);
            if (valid(current)) {
                ItemKey key = ItemKey.of(current);
                if (key != null) {
                    keys.add(key);
                }
            }
        }
        return new ArrayList<ItemKey>(keys);
    }

    private void addContents(Set<ItemKey> keys, Object bus) {
        IInventory inventory = inventory(bus);
        if (inventory == null) {
            return;
        }
        int circuit = busCircuitSlot(bus);
        for (int slot = 0; slot < size(inventory); slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current)) {
                ItemKey key = ItemKey.of(current);
                if (key != null) {
                    keys.add(key);
                }
            }
        }
    }

    @Override
    public int countTool(ItemKey key) {
        return countToolAnywhere(key);
    }

    @Override
    public int insertTool(ItemKey key, int count) {
        return insertIngredient(key, count);
    }

    @Override
    public int takeTool(ItemKey key, int count) {
        return takeFromInputs(key, count);
    }

    @Override
    public int countIngredient(ItemKey key) {
        return countToolAnywhere(key);
    }

    @Override
    public int insertIngredient(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        List<Object> candidates = new ArrayList<Object>();
        if (activeBus != null) {
            candidates.add(activeBus);
        }
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            if (!candidates.contains(part.meta)) {
                candidates.add(part.meta);
            }
        }
        int remaining = count;
        int accepted = 0;
        for (Object bus : candidates) {
            int got = insertIntoBus(bus, key, remaining);
            accepted += got;
            remaining -= got;
            if (remaining <= 0) {
                break;
            }
        }
        return accepted;
    }

    private int insertIntoBus(Object bus, ItemKey key, int count) {
        IInventory inventory = inventory(bus);
        if (inventory == null || key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int accepted = 0;
        int circuit = busCircuitSlot(bus);
        int limit = Math.min(stackLimit(inventory), maxStack(key));
        for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current) && !key.matches(current)) {
                continue;
            }
            if (!canPutStack(bus, slot, key.toStack(1))) {
                continue;
            }
            int have = valid(current) ? current.stackSize : 0;
            int room = limit - have;
            if (room <= 0) {
                continue;
            }
            int put = Math.min(remaining, room);
            ItemStack offered = valid(current) ? current.copy() : key.toStack(put);
            if (valid(current)) {
                offered.stackSize = have + put;
            }
            if (set(inventory, slot, offered)) {
                accepted += put;
                remaining -= put;
            }
        }
        return accepted;
    }

    @Override
    public int takeIngredient(ItemKey key, int count) {
        return takeFromInputs(key, count);
    }

    private int takeFromInputs(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            Object bus = part.meta;
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int circuit = busCircuitSlot(bus);
            for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
                if (slot == circuit) {
                    continue;
                }
                int took = takeFromSlot(inventory, slot, key, remaining);
                removed += took;
                remaining -= took;
            }
            if (remaining <= 0) {
                break;
            }
        }
        return removed;
    }

    private static int takeFromSlot(IInventory inventory, int slot, ItemKey key, int count) {
        ItemStack current = stack(inventory, slot);
        if (current == null || key == null || count <= 0 || !key.matches(current)) {
            return 0;
        }
        int take = Math.min(count, current.stackSize);
        if (take >= current.stackSize) {
            return set(inventory, slot, null) ? take : 0;
        }
        ItemStack left = current.copy();
        left.stackSize = current.stackSize - take;
        return set(inventory, slot, left) ? take : 0;
    }

    /** The controller slot is not listed: a data stick, imprint or turbine there belongs to the player. */
    @Override
    public Map<ItemKey, Integer> inputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            Object bus = part.meta;
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int circuit = busCircuitSlot(bus);
            for (int slot = 0; slot < size(inventory); slot++) {
                if (slot == circuit) {
                    continue;
                }
                ItemStack current = stack(inventory, slot);
                if (!valid(current)) {
                    continue;
                }
                ItemKey key = ItemKey.of(current);
                if (key == null) {
                    continue;
                }
                MachineTarget.addContent(result, key, current.stackSize);
            }
        }
        return result;
    }

    @Override
    public Map<ItemKey, Integer> storedItemContents() {
        return inputContents();
    }

    @Override
    public boolean hasStoredItemContents() {
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            Object bus = part.meta;
            IInventory inventory = inventory(bus);
            if (inventory == null) {
                continue;
            }
            int circuit = busCircuitSlot(bus);
            for (int slot = 0; slot < size(inventory); slot++) {
                if (slot != circuit && valid(stack(inventory, slot))) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean clearsLeftovers() {
        return true;
    }

    @Override
    public boolean clearsInputFluids() {
        return true;
    }

    @Override
    public String beginRecipe(TaughtRecipe recipe) {
        activeBus = null;
        if (recipe == null) {
            return "No recipe selected";
        }
        if (structure == null || !structure.refresh(controllerTile)) {
            return null;
        }
        if (chunkUnloaded() || !controllerPresent(false)) {
            return null;
        }
        if (orderedInputs()) {
            return null;
        }
        MultiblockStructure.Part bus = fittingBus(recipe, 1, false);
        if (bus == null) {
            return Localized.key("scc_processing.refusal.no_input_bus_room");
        }
        activeBus = bus.meta;
        return null;
    }

    @Override
    public boolean selectableCircuit() {
        Object active = liveMetaOf(activeBus);
        if (active != null && busCircuitSlot(active) >= 0) {
            return true;
        }
        for (MultiblockStructure.Part part : usableInputBusParts()) {
            Object live = liveMetaOf(part.meta);
            if (live != null && busCircuitSlot(live) >= 0) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemKey selectedCircuit() {
        Object bus = ghostBus();
        if (bus == null) {
            return null;
        }
        int slot = busCircuitSlot(bus);
        ItemStack current = stack(inventory(bus), slot);
        return current == null || current.getItem() == null ? null : ItemKey.of(current);
    }

    @Override
    public boolean acceptsGhostCircuit(ItemKey key) {
        return key != null && GregTechRecipes.isGhostCircuitKey(key) && ghostBus() != null;
    }

    @Override
    public boolean selectGhostCircuit(ItemKey key) {
        Object bus = ghostBus();
        if (bus == null) {
            return false;
        }
        IInventory inventory = inventory(bus);
        int slot = busCircuitSlot(bus);
        if (inventory == null || slot < 0) {
            return false;
        }
        if (key == null) {
            return set(inventory, slot, null);
        }
        if (!GregTechRecipes.isGhostCircuitKey(key)) {
            return false;
        }
        return set(inventory, slot, key.toStack(0));
    }

    private Object ghostBus() {
        Object active = liveMetaOf(activeBus);
        if (active != null && busCircuitSlot(active) >= 0) {
            return active;
        }
        if (structure != null) {
            List<MultiblockStructure.Part> parts = structure.usableInputBusses();
            for (MultiblockStructure.Part part : parts) {
                Object live = liveMetaOf(part.meta);
                if (live != null && busCircuitSlot(live) >= 0 && selectedCircuitOf(live) != null) {
                    return live;
                }
            }
            for (MultiblockStructure.Part part : parts) {
                Object live = liveMetaOf(part.meta);
                if (live != null && busCircuitSlot(live) >= 0) {
                    return live;
                }
            }
        }
        return null;
    }

    /**
     * The meta object the loaded world uses at the place of this part. A chunk reload gives a
     * bus a new object while GregTech keeps listing the old one; reading or writing the old
     * object would lose the player's circuit selection and leave ours behind.
     */
    private Object liveMetaOf(Object meta) {
        if (meta == null) {
            return null;
        }
        if (structure == null) {
            return meta;
        }
        MultiblockStructure.Part part = structure.partOf(meta);
        if (part == null) {
            return meta;
        }
        if (!positioned(part.y) || LiveTiles.current(part.tile)) {
            return part.meta;
        }
        World world = LiveTiles.worldOf(part.tile);
        if (world == null) {
            world = LiveTiles.worldOf(controllerTile);
        }
        if (world == null) {
            return part.meta;
        }
        if (!world.blockExists(part.x, part.y, part.z)) {
            return null;
        }
        Object fresh = LiveTiles.metaOf(world.getTileEntity(part.x, part.y, part.z));
        if (fresh != null && MultiblockStructure.isUsableInput(part.role, fresh)) {
            return fresh;
        }
        return null;
    }

    private ItemKey selectedCircuitOf(Object bus) {
        Object live = liveMetaOf(bus);
        int slot = busCircuitSlot(live);
        if (slot < 0) {
            return null;
        }
        return circuitInSlot(live, slot);
    }

    private static ItemKey circuitInSlot(Object bus, int slot) {
        ItemStack current = stack(inventory(bus), slot);
        return current == null || current.getItem() == null ? null : ItemKey.of(current);
    }

    // ---------------------------------------------------------------------------------------------
    // Outputs
    // ---------------------------------------------------------------------------------------------

    private static ClassValue<Object> methodByName(final String name) {
        return new ClassValue<Object>() {

            @Override
            protected Object computeValue(Class<?> type) {
                try {
                    java.lang.reflect.Method method = type.getMethod(name);
                    method.setAccessible(true);
                    return method;
                } catch (Throwable ignored) {
                    return NO_ALLOW_PUT_STACK;
                }
            }
        };
    }

    private static ClassValue<Optional<Field>> fieldByName(final String name) {
        return new ClassValue<Optional<Field>>() {

            @Override
            protected Optional<Field> computeValue(Class<?> type) {
                Field field = GregTechRecipes.findField(type, name);
                if (field != null) {
                    field.setAccessible(true);
                }
                return Optional.ofNullable(field);
            }
        };
    }

    private static final ClassValue<Object> FILTER_METHOD = methodByName("getFilter");
    private static final ClassValue<Object> LOCKED_METHOD = methodByName("getLockedItem");
    private static final ClassValue<Object> ALLOWED_TO_WORK = methodByName("isAllowedToWork");
    private static final ClassValue<Optional<Field>> LOCKED_FIELD = fieldByName("lockedItem");
    private static final ClassValue<Optional<Field>> MAINTENANCE_FIELD = fieldByName("hasMaintenanceChecks");
    private static final ClassValue<Optional<Field>> STORED_EU_FIELD = fieldByName("storedEu");
    private static final ClassValue<Boolean> STEAM_TYPES = new ClassValue<Boolean>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            return Boolean.valueOf(GregTechRecipes.findField(type, "mSteamInputFluids") != null);
        }
    };

    private static Object invokeCached(ClassValue<Object> cache, Object target) {
        Object method = cache.get(target.getClass());
        if (!(method instanceof Method)) {
            return null;
        }
        try {
            return ((Method) method).invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object fieldCached(ClassValue<Optional<Field>> cache, Object target) {
        Optional<Field> field = cache.get(target.getClass());
        if (!field.isPresent()) {
            return null;
        }
        try {
            return field.get()
                .get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean outputBusAccepting(Object bus, ItemKey key) {
        if (bus == null || key == null) {
            return false;
        }
        Object filter = invokeCached(FILTER_METHOD, bus);
        if (filter instanceof ItemStack && valid((ItemStack) filter)) {
            if (!key.matches((ItemStack) filter)) {
                return false;
            }
        }
        Object locked = invokeCached(LOCKED_METHOD, bus);
        if (locked instanceof ItemStack && valid((ItemStack) locked)) {
            if (!key.matches((ItemStack) locked)) {
                return false;
            }
        }
        Object field = fieldCached(LOCKED_FIELD, bus);
        if (field instanceof ItemStack && valid((ItemStack) field)) {
            if (!key.matches((ItemStack) field)) {
                return false;
            }
        }
        return true;
    }

    private boolean outputHatchAccepting(Object hatch, FluidKey key) {
        if (hatch == null || key == null) {
            return false;
        }
        Object filter = GregTechRecipes.invoke(hatch, "getFilter");
        if (filter instanceof FluidStack && ((FluidStack) filter).getFluid() != null) {
            if (!sameFluidStack((FluidStack) filter, key)) {
                return false;
            }
        }
        Object locked = GregTechRecipes.invoke(hatch, "getLockedFluid");
        if (locked instanceof net.minecraftforge.fluids.Fluid) {
            if (locked != key.getFluid()) {
                return false;
            }
        }
        Object canStore = null;
        try {
            java.lang.reflect.Method method = hatch.getClass()
                .getMethod("canStoreFluid", FluidStack.class);
            canStore = method.invoke(hatch, fluidStack(key, 1));
        } catch (Throwable ignored) {
            // no filter method
        }
        if (canStore instanceof Boolean && !((Boolean) canStore).booleanValue()) {
            return false;
        }
        return true;
    }

    private boolean sameFluidStack(FluidStack stack, FluidKey key) {
        return stack != null && stack.getFluid() != null
            && key != null
            && stack.getFluid() == key.getFluid()
            && Objects.equals(stack.tag, key.getTag());
    }

    private Map<ItemKey, Integer> outputItemCounts(TaughtRecipe recipe, int runs) {
        if (recipe == null) {
            return Collections.emptyMap();
        }
        if (recipe.byproducts()
            .isEmpty()) {
            return Collections.singletonMap(recipe.output(), Integer.valueOf(multiply(recipe.outputCount(), runs)));
        }
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        addCount(result, recipe.output(), multiply(recipe.outputCount(), runs));
        for (RecipeByproduct byproduct : recipe.byproducts()) {
            if (byproduct != null) {
                addCount(result, byproduct.item(), multiply(byproduct.count(), runs));
            }
        }
        return result;
    }

    private Map<FluidKey, Integer> outputFluidCounts(TaughtRecipe recipe, int runs) {
        if (recipe == null || recipe.fluidOutputs()
            .isEmpty()) {
            return Collections.emptyMap();
        }
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            if (fluid == null) {
                continue;
            }
            int count = multiply(fluid.amount(), runs);
            Integer current = result.get(fluid.fluid());
            result.put(fluid.fluid(), Integer.valueOf((current == null ? 0 : current.intValue()) + count));
        }
        return result;
    }

    private ItemKey outputBusRoomFailure(Map<ItemKey, Integer> counts) {
        List<MultiblockStructure.Part> buses = usableOutputBusParts();
        if (counts.size() == 1) {
            Map.Entry<ItemKey, Integer> only = counts.entrySet()
                .iterator()
                .next();
            ItemKey key = only.getKey();
            int remaining = only.getValue() == null ? 0
                : only.getValue()
                    .intValue();
            return outputBusFullFor(buses, key, remaining) ? key : null;
        }
        List<ItemStack[]> simulated = new ArrayList<ItemStack[]>(buses.size());
        List<Integer> limits = new ArrayList<Integer>(buses.size());
        for (MultiblockStructure.Part part : buses) {
            IInventory inventory = inventory(part.meta);
            int size = size(inventory);
            ItemStack[] slots = new ItemStack[size];
            for (int i = 0; i < size; i++) {
                ItemStack existing = stack(inventory, i);
                slots[i] = valid(existing) ? existing.copy() : null;
            }
            simulated.add(slots);
            limits.add(Integer.valueOf(stackLimit(inventory)));
        }
        for (Map.Entry<ItemKey, Integer> entry : counts.entrySet()) {
            ItemKey key = entry.getKey();
            int remaining = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            if (key == null || remaining <= 0) {
                continue;
            }
            for (int b = 0; b < buses.size() && remaining > 0; b++) {
                Object bus = buses.get(b).meta;
                if (!outputBusAccepting(bus, key)) {
                    continue;
                }
                ItemStack[] slots = simulated.get(b);
                int limit = Math.min(
                    limits.get(b)
                        .intValue(),
                    maxStack(key));
                for (int slot = 0; slot < slots.length && remaining > 0; slot++) {
                    ItemStack current = slots[slot];
                    if (valid(current) && !key.matches(current)) {
                        continue;
                    }
                    int have = valid(current) ? current.stackSize : 0;
                    int put = Math.min(remaining, Math.max(0, limit - have));
                    if (put <= 0) {
                        continue;
                    }
                    if (have == 0) {
                        slots[slot] = key.toStack(put);
                    } else {
                        current.stackSize = have + put;
                    }
                    remaining -= put;
                }
            }
            if (remaining > 0) {
                return key;
            }
        }
        return null;
    }

    private FluidKey outputFluidRoomFailure(Map<FluidKey, Integer> counts) {
        List<MultiblockStructure.Part> hatches = usableOutputHatchParts();
        List<Object[]> tanks = new ArrayList<Object[]>();
        for (MultiblockStructure.Part part : hatches) {
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            FluidTankInfo[] info;
            try {
                info = handler.getTankInfo(ForgeDirection.UNKNOWN);
            } catch (Throwable ignored) {
                info = null;
            }
            if (info == null || info.length == 0) {
                continue;
            }
            for (FluidTankInfo tank : info) {
                if (tank == null) {
                    continue;
                }
                FluidKey current = tank.fluid == null || tank.fluid.getFluid() == null ? null
                    : FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
                int amount = tank.fluid == null ? 0 : Math.max(0, tank.fluid.amount);
                tanks.add(new Object[] { part.meta, current, Integer.valueOf(amount), Integer.valueOf(tank.capacity) });
            }
        }
        for (Map.Entry<FluidKey, Integer> entry : counts.entrySet()) {
            FluidKey key = entry.getKey();
            int remaining = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            if (key == null || remaining <= 0) {
                continue;
            }
            for (Object[] tank : tanks) {
                if (remaining <= 0) {
                    break;
                }
                Object hatch = tank[0];
                if (!outputHatchAccepting(hatch, key)) {
                    continue;
                }
                FluidKey current = (FluidKey) tank[1];
                if (current != null && !current.equals(key)) {
                    continue;
                }
                int amount = ((Integer) tank[2]).intValue();
                int capacity = ((Integer) tank[3]).intValue();
                int put = Math.min(remaining, Math.max(0, capacity - amount));
                if (put <= 0) {
                    continue;
                }
                tank[1] = key;
                tank[2] = Integer.valueOf(amount + put);
                remaining -= put;
            }
            if (remaining > 0) {
                return key;
            }
        }
        return null;
    }

    @Override
    public Map<ItemKey, Integer> outputContents() {
        Map<ItemKey, Integer> result = new LinkedHashMap<ItemKey, Integer>();
        for (MultiblockStructure.Part part : usableOutputBusParts()) {
            IInventory inventory = inventory(part.meta);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < size(inventory); slot++) {
                ItemStack current = stack(inventory, slot);
                if (!valid(current)) {
                    continue;
                }
                ItemKey key = ItemKey.of(current);
                if (key == null) {
                    continue;
                }
                MachineTarget.addContent(result, key, current.stackSize);
            }
        }
        return result;
    }

    @Override
    public boolean hasOutputItemContents() {
        for (MultiblockStructure.Part part : usableOutputBusParts()) {
            IInventory inventory = inventory(part.meta);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < size(inventory); slot++) {
                if (valid(stack(inventory, slot))) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public int takeOutput(ItemKey key, int count) {
        if (key == null || count <= 0) {
            return 0;
        }
        int remaining = count;
        int removed = 0;
        for (MultiblockStructure.Part part : usableOutputBusParts()) {
            IInventory inventory = inventory(part.meta);
            if (inventory == null) {
                continue;
            }
            if (!outputBusAccepting(part.meta, key)) {
                continue;
            }
            for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
                int took = takeFromSlot(inventory, slot, key, remaining);
                removed += took;
                remaining -= took;
            }
            if (remaining <= 0) {
                break;
            }
        }
        return removed;
    }

    // ---------------------------------------------------------------------------------------------
    // Fluids
    // ---------------------------------------------------------------------------------------------

    private static IFluidHandler fluidHandler(Object object) {
        return object instanceof IFluidHandler ? (IFluidHandler) object : null;
    }

    protected FluidStack fluidStack(FluidKey key, int amount) {
        return FluidStacks.create(key, amount);
    }

    private static boolean sameFluid(FluidStack stack, FluidKey key) {
        if (stack == null || stack.getFluid() == null || key == null) {
            return false;
        }
        return stack.getFluid() == key.getFluid() && Objects.equals(stack.tag, key.getTag());
    }

    @Override
    public boolean acceptsFluids() {
        return !usableInputHatchParts().isEmpty();
    }

    @Override
    public Map<FluidKey, Integer> inputFluids() {
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        for (MultiblockStructure.Part part : usableInputHatchParts()) {
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank == null || tank.fluid == null || tank.fluid.getFluid() == null || tank.fluid.amount <= 0) {
                        continue;
                    }
                    FluidKey key = FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
                    if (key == null) {
                        continue;
                    }
                    Integer current = result.get(key);
                    result.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + tank.fluid.amount));
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return result;
    }

    @Override
    public boolean hasInputFluidContents() {
        for (MultiblockStructure.Part part : usableInputHatchParts()) {
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank != null && tank.fluid != null && tank.fluid.amount > 0) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return false;
    }

    @Override
    public int countFluid(FluidKey key) {
        if (key == null) {
            return 0;
        }
        int count = 0;
        for (MultiblockStructure.Part part : usableInputHatchParts()) {
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank != null && tank.fluid != null && sameFluid(tank.fluid, key)) {
                        count += Math.max(0, tank.fluid.amount);
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return count;
    }

    private boolean hatchCanTake(Object hatch, FluidKey key, int amount, boolean exactHatch) {
        IFluidHandler handler = fluidHandler(hatch);
        if (handler == null || key == null || amount <= 0) {
            return false;
        }
        Object allowed = GregTechRecipes.invoke(hatch, "isFluidInputAllowed");
        if (allowed instanceof Boolean && !((Boolean) allowed).booleanValue()) {
            return false;
        }
        try {
            int got = handler.fill(ForgeDirection.UNKNOWN, fluidStack(key, amount), false);
            return got >= amount;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public int insertFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        int accepted = 0;
        for (MultiblockStructure.Part part : usableInputHatchParts()) {
            if (remaining <= 0) {
                break;
            }
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                int got = handler.fill(ForgeDirection.UNKNOWN, fluidStack(key, remaining), true);
                int took = Math.max(0, Math.min(remaining, got));
                accepted += took;
                remaining -= took;
            } catch (Throwable ignored) {
                // try the next hatch
            }
        }
        return Math.min(amount, accepted);
    }

    @Override
    public int takeFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        int removed = 0;
        for (MultiblockStructure.Part part : usableInputHatchParts()) {
            if (remaining <= 0) {
                break;
            }
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                FluidStack drained = handler.drain(ForgeDirection.UNKNOWN, fluidStack(key, remaining), true);
                if (drained != null) {
                    int took = Math.max(0, Math.min(remaining, drained.amount));
                    removed += took;
                    remaining -= took;
                }
            } catch (Throwable ignored) {
                // try the next hatch
            }
        }
        return Math.min(amount, removed);
    }

    @Override
    public Map<FluidKey, Integer> outputFluids() {
        Map<FluidKey, Integer> result = new LinkedHashMap<FluidKey, Integer>();
        for (MultiblockStructure.Part part : usableOutputHatchParts()) {
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank == null || tank.fluid == null || tank.fluid.getFluid() == null || tank.fluid.amount <= 0) {
                        continue;
                    }
                    FluidKey key = FluidKey.of(tank.fluid.getFluid(), tank.fluid.tag);
                    if (key == null) {
                        continue;
                    }
                    Integer current = result.get(key);
                    result.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + tank.fluid.amount));
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return result;
    }

    @Override
    public boolean hasOutputFluidContents() {
        for (MultiblockStructure.Part part : usableOutputHatchParts()) {
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
                if (tanks == null) {
                    continue;
                }
                for (FluidTankInfo tank : tanks) {
                    if (tank != null && tank.fluid != null && tank.fluid.amount > 0) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // foreign tank
            }
        }
        return false;
    }

    @Override
    public int takeOutputFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        int removed = 0;
        for (MultiblockStructure.Part part : usableOutputHatchParts()) {
            if (remaining <= 0) {
                break;
            }
            if (!outputHatchAccepting(part.meta, key)) {
                continue;
            }
            IFluidHandler handler = fluidHandler(part.meta);
            if (handler == null) {
                continue;
            }
            try {
                FluidStack drained = handler.drain(ForgeDirection.UNKNOWN, fluidStack(key, remaining), true);
                if (drained != null) {
                    int took = Math.max(0, Math.min(remaining, drained.amount));
                    removed += took;
                    remaining -= took;
                }
            } catch (Throwable ignored) {
                // try the next hatch
            }
        }
        return Math.min(amount, removed);
    }

    // ---------------------------------------------------------------------------------------------
    // Structured target: plan, place, ledger and mode
    // ---------------------------------------------------------------------------------------------

    @Override
    public int estimatedTicks(TaughtRecipe recipe) {
        int progressMax = maxProgress();
        if (progressMax > 0) {
            return progressMax;
        }
        if (recipe != null && recipe.gtDuration() > 0) {
            return recipe.gtDuration();
        }
        return 20;
    }

    @Override
    public boolean orderedInputs() {
        // Only these two read GTRecipe$RecipeAssemblyLine. The component and circuit assembly
        // lines and the precise assembler use an ordinary recipe map in any order.
        return orderedInputs;
    }

    @Override
    public int structuredParallel(TaughtRecipe recipe) {
        Object value = GregTechRecipes.invoke(controllerMeta, "getTrueParallel");
        if (!(value instanceof Number)) {
            value = GregTechRecipes.invoke(controllerMeta, "getMaxParallelRecipes");
        }
        if (!(value instanceof Number)) {
            return 1;
        }
        int parsed = ((Number) value).intValue();
        return Math.max(1, Math.min(4096, parsed));
    }

    @Override
    public RoundPlan planStructured(TaughtRecipe recipe, int requestedRuns, boolean ghostCircuit,
        Set<ItemKey> requiredTools) {
        if (recipe == null) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.no_recipe"), true);
        }
        if (problem != null) {
            return RoundPlan.refused(problemReason(), true);
        }
        if (structure == null || !structure.refresh(controllerTile)) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.no_controller"), true);
        }
        if (chunkUnloaded()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.chunk_unloaded"), false);
        }
        if (!controllerPresent(false)) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.no_controller"), true);
        }
        if (!structure.formed()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.not_formed"), true);
        }
        if (!allowedToWork()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.disabled"), true);
        }
        if (maintenanceIncomplete()) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.maintenance"), true);
        }
        if (wrongMap(recipe)) {
            // The mode was set before; a machine whose mode numbers mean something else stays here.
            return RoundPlan.refused(Localized.key("scc_processing.refusal.needs_mode", recipe.machineType()), true);
        }
        refreshFilters();
        String structural = recipePrecheck(recipe, 1, ghostCircuit);
        if (structural != null) {
            return RoundPlan.refused(structural, true);
        }
        String energy = energyMissing(recipe);
        if (energy != null) {
            return RoundPlan.refused(energy, true);
        }
        if (needsEnergy(recipe) && storedEnergy() == 0L) {
            // GregTech would take the items and stop at once; the energy may still come.
            return RoundPlan.refused(Localized.key("scc_processing.refusal.no_power"), false);
        }
        int maxRuns = Math.min(Math.max(1, requestedRuns), structuredParallel(recipe));
        RoundPlan first = attemptPlan(recipe, 1, ghostCircuit, requiredTools);
        if (first.refusal != null) {
            return first;
        }
        if (maxRuns <= 1) {
            return first;
        }
        RoundPlan full = attemptPlan(recipe, maxRuns, ghostCircuit, requiredTools);
        if (full.refusal == null) {
            return full;
        }
        int low = 1;
        int high = maxRuns;
        RoundPlan best = first;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            RoundPlan candidate = attemptPlan(recipe, mid, ghostCircuit, requiredTools);
            if (candidate.refusal == null) {
                best = candidate;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return best;
    }

    private RoundPlan attemptPlan(TaughtRecipe recipe, int runs, boolean ghostCircuit, Set<ItemKey> requiredTools) {
        if (orderedInputs()) {
            return attemptOrderedPlan(recipe, runs, requiredTools);
        }
        return attemptNormalPlan(recipe, runs, ghostCircuit, requiredTools);
    }

    private RoundPlan attemptNormalPlan(TaughtRecipe recipe, int runs, boolean ghostCircuit,
        Set<ItemKey> requiredTools) {
        String pre = recipePrecheck(recipe, runs, ghostCircuit);
        if (pre != null) {
            return RoundPlan.refused(pre, true);
        }
        boolean needsBus = !recipe.consumedPerRun()
            .isEmpty()
            || !recipe.toolKeys()
                .isEmpty()
            || recipe.circuit() != null
            || recipe.specialItem() != null;
        MultiblockStructure.Part chosen = needsBus ? fittingBus(recipe, runs, ghostCircuit) : null;
        if (needsBus && chosen == null) {
            return RoundPlan.refused(Localized.key("scc_processing.refusal.no_input_bus_room"), true);
        }
        List<ItemRequest> itemRequests = new ArrayList<ItemRequest>();
        if (chosen != null) {
            PartRef ref = PartRef.of(chosen);
            for (ItemKey tool : missingTools(recipe, chosen.meta, ghostCircuit)) {
                itemRequests.add(request(ref, true, tool, 1));
            }
            for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
                .entrySet()) {
                long count = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (entry.getKey() != null && count > 0L) {
                    itemRequests.add(request(ref, false, entry.getKey(), (int) Math.min(Integer.MAX_VALUE, count)));
                }
            }
        }
        List<FluidRequest> fluidRequests = new ArrayList<FluidRequest>();
        List<Object> usedHatches = new ArrayList<Object>();
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            MultiblockStructure.Part chosenHatch = null;
            for (MultiblockStructure.Part part : usableInputHatchParts()) {
                if (usedHatches.contains(part.meta)) {
                    continue;
                }
                if (hatchCanTake(part.meta, fluid.fluid(), multiply(fluid.amount(), runs), true)) {
                    chosenHatch = part;
                    break;
                }
            }
            if (chosenHatch == null) {
                return RoundPlan.refused(
                    Localized.key(
                        "scc_processing.refusal.input_hatch_full",
                        describeFluid(fluid.fluid()),
                        Integer.valueOf(multiply(fluid.amount(), runs))),
                    true);
            }
            usedHatches.add(chosenHatch.meta);
            fluidRequests.add(new FluidRequest(PartRef.of(chosenHatch), fluid.fluid(), multiply(fluid.amount(), runs)));
        }
        activeBus = chosen == null ? null : chosen.meta;
        return new RoundPlan(
            runs,
            null,
            false,
            false,
            ghostCircuit,
            chosen == null ? -1 : chosen.number,
            itemRequests,
            fluidRequests);
    }

    private static ItemRequest request(PartRef part, boolean tool, ItemKey key, int perRun) {
        return new ItemRequest(
            part,
            false,
            tool,
            Collections.singletonList(key),
            Collections.singletonMap(key, Integer.valueOf(perRun)));
    }

    private RoundPlan attemptOrderedPlan(TaughtRecipe recipe, int runs, Set<ItemKey> requiredTools) {
        String pre = orderedPrecheck(recipe, runs, false);
        if (pre != null) {
            return RoundPlan.refused(pre, true);
        }
        List<RecipeIngredient> slots = recipe.consumedIngredients();
        List<ItemRequest> items = new ArrayList<ItemRequest>();
        List<Object> rawBuses = inputBusMetas();
        for (int i = 0; i < slots.size(); i++) {
            RecipeIngredient slot = slots.get(i);
            MultiblockStructure.Part part = structure.partOf(rawBuses.get(i));
            List<ItemKey> acceptable = acceptableKeys(slot);
            Map<ItemKey, Integer> perRun = new LinkedHashMap<ItemKey, Integer>();
            for (ItemKey key : acceptable) {
                perRun.put(key, Integer.valueOf(slot.countFor(key)));
            }
            items.add(new ItemRequest(PartRef.of(part), true, false, acceptable, perRun));
        }
        List<FluidRequest> fluids = new ArrayList<FluidRequest>();
        List<Object> rawHatches = inputHatchMetas();
        for (int i = 0; i < recipe.fluidIngredients()
            .size(); i++) {
            RecipeFluid fluid = recipe.fluidIngredients()
                .get(i);
            MultiblockStructure.Part part = structure.partOf(rawHatches.get(i));
            fluids.add(new FluidRequest(PartRef.of(part), fluid.fluid(), multiply(fluid.amount(), runs)));
        }
        int busNumber = items.isEmpty() ? -1 : items.get(0).part.number;
        activeBus = null;
        return new RoundPlan(runs, null, false, true, false, busNumber, items, fluids);
    }

    @Override
    public String placeStructured(RoundPlan plan, List<ItemPlacement> items, List<FluidPlacement> fluids,
        StructuredLedger ledger) {
        if (plan == null || ledger == null) {
            return Localized.key("scc_processing.refusal.no_recipe");
        }
        List<LedgerEntry> placed = new ArrayList<LedgerEntry>();
        if (items != null) {
            for (ItemPlacement placement : items) {
                if (placement == null || placement.request == null || placement.key == null || placement.amount <= 0) {
                    continue;
                }
                PartRef part = placement.request.part;
                int accepted;
                if (placement.request.firstStack) {
                    accepted = placeFirstStack(part, placement.key, placement.amount);
                } else {
                    accepted = placeInPart(part, placement.key, placement.amount);
                }
                if (accepted < placement.amount) {
                    placed.add(entry(part, placement.key, null, placement.request.tool, accepted));
                    rollback(placed, ledger);
                    return Localized.key("scc_processing.refusal.no_input_bus_room");
                }
                placed.add(entry(part, placement.key, null, placement.request.tool, accepted));
            }
        }
        if (fluids != null) {
            for (FluidPlacement placement : fluids) {
                if (placement == null || placement.request == null || placement.key == null || placement.amount <= 0) {
                    continue;
                }
                PartRef part = placement.request.part;
                int accepted = placeFluidInPart(part, placement.key, placement.amount);
                if (accepted < placement.amount) {
                    placed.add(entry(part, null, placement.key, false, accepted));
                    rollback(placed, ledger);
                    return Localized.key(
                        "scc_processing.refusal.input_hatch_full",
                        describeFluid(placement.key),
                        Integer.valueOf(placement.amount));
                }
                placed.add(entry(part, null, placement.key, false, accepted));
            }
        }
        ledger.entries.addAll(placed);
        return null;
    }

    private LedgerEntry entry(PartRef part, ItemKey item, FluidKey fluid, boolean tool, long amount) {
        return new LedgerEntry(part.role, part.number, part.x, part.y, part.z, item, fluid, tool, amount);
    }

    private void rollback(List<LedgerEntry> placed, StructuredLedger ledger) {
        for (int i = placed.size() - 1; i >= 0; i--) {
            LedgerEntry entry = placed.get(i);
            entry.amount -= takeFromLedgerEntry(entry, entry.amount);
            if (entry.amount > 0) {
                ledger.entries.add(entry);
            }
        }
    }

    private static boolean positioned(int y) {
        return y >= 0;
    }

    /**
     * Finds the bus or hatch of an entry by its place in the world. GregTech empties its lists
     * whenever the structure breaks and may number them differently afterwards, so role and
     * number alone would lose our items or point to a wrong bus.
     */
    private Object locate(LedgerEntry entry, Presence[] presence) {
        presence[0] = Presence.UNKNOWN;
        if (entry == null) {
            return null;
        }
        World world = LiveTiles.worldOf(controllerTile != null ? controllerTile : tile);
        if (world == null || !positioned(entry.y)) {
            if (structure == null) {
                return null;
            }
            MultiblockStructure.Part part = structure.find(entry.role, entry.number);
            if (part == null) {
                return null;
            }
            if (!LiveTiles.current(controllerTile)) {
                presence[0] = Presence.GONE;
                return null;
            }
            if (!LiveTiles.current(part.tile)) {
                return null;
            }
            presence[0] = Presence.HERE;
            return part.meta;
        }
        if (!world.blockExists(entry.x, entry.y, entry.z)) {
            return null;
        }
        Object meta = LiveTiles.metaOf(world.getTileEntity(entry.x, entry.y, entry.z));
        if (!MultiblockStructure.isUsableInput(entry.role, meta)) {
            presence[0] = Presence.GONE;
            return null;
        }
        presence[0] = Presence.HERE;
        return meta;
    }

    @Override
    public Presence ledgerPresence(LedgerEntry entry) {
        Presence[] presence = new Presence[1];
        locate(entry, presence);
        return presence[0];
    }

    private Object findPartMeta(LedgerEntry entry) {
        return locate(entry, new Presence[1]);
    }

    /** The part of a plan made in this very tick, or null when it is no longer in use. */
    private Object findPartMeta(PartRef part) {
        if (part == null || structure == null) {
            return null;
        }
        MultiblockStructure.Part found = structure.partOf(part.meta);
        return found != null && LiveTiles.current(found.tile) ? found.meta : null;
    }

    private int placeInPart(PartRef part, ItemKey key, int amount) {
        if (part == null || part.role != MultiblockStructure.Role.INPUT_BUS) {
            return 0;
        }
        Object bus = findPartMeta(part);
        return insertIntoBus(bus, key, amount);
    }

    private int placeFirstStack(PartRef part, ItemKey key, int amount) {
        if (part == null || part.role != MultiblockStructure.Role.INPUT_BUS) {
            return 0;
        }
        Object bus = findPartMeta(part);
        IInventory inventory = inventory(bus);
        if (inventory == null || key == null || amount <= 0) {
            return 0;
        }
        int circuit = busCircuitSlot(bus);
        int limit = Math.min(stackLimit(inventory), maxStack(key));
        if (amount > limit) {
            return 0;
        }
        int firstOccupied = -1;
        int firstEmpty = -1;
        for (int slot = 0; slot < size(inventory); slot++) {
            if (slot == circuit) {
                continue;
            }
            ItemStack current = stack(inventory, slot);
            if (valid(current)) {
                if (firstOccupied < 0) {
                    firstOccupied = slot;
                }
            } else if (firstEmpty < 0) {
                firstEmpty = slot;
            }
        }
        if (firstOccupied >= 0) {
            ItemStack current = stack(inventory, firstOccupied);
            if (current == null || !key.matches(current) || current.stackSize + amount > limit) {
                return 0;
            }
            if (!canPutStack(bus, firstOccupied, key.toStack(1))) {
                return 0;
            }
            ItemStack updated = current.copy();
            updated.stackSize = current.stackSize + amount;
            return set(inventory, firstOccupied, updated) ? amount : 0;
        }
        if (firstEmpty < 0) {
            return 0;
        }
        if (!canPutStack(bus, firstEmpty, key.toStack(1))) {
            return 0;
        }
        return set(inventory, firstEmpty, key.toStack(amount)) ? amount : 0;
    }

    private int placeFluidInPart(PartRef part, FluidKey key, int amount) {
        if (part == null || part.role != MultiblockStructure.Role.INPUT_HATCH) {
            return 0;
        }
        Object hatch = findPartMeta(part);
        IFluidHandler handler = fluidHandler(hatch);
        if (handler == null || key == null || amount <= 0) {
            return 0;
        }
        try {
            int got = handler.fill(ForgeDirection.UNKNOWN, fluidStack(key, amount), true);
            return Math.max(0, Math.min(amount, got));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @Override
    public int ledgerItemPresent(LedgerEntry entry) {
        if (entry == null || entry.item == null || entry.isFluid()) {
            return 0;
        }
        Object meta = findPartMeta(entry);
        if (entry.role == MultiblockStructure.Role.INPUT_BUS) {
            int count = countInBus(meta, entry.item);
            return (int) Math.min(Integer.MAX_VALUE, Math.min(count, entry.amount));
        }
        return 0;
    }

    @Override
    public int ledgerFluidPresent(LedgerEntry entry) {
        if (entry == null || entry.fluid == null || !entry.isFluid()) {
            return 0;
        }
        Object meta = findPartMeta(entry);
        IFluidHandler handler = fluidHandler(meta);
        if (handler == null) {
            return 0;
        }
        int count = 0;
        try {
            FluidTankInfo[] tanks = handler.getTankInfo(ForgeDirection.UNKNOWN);
            if (tanks != null) {
                for (FluidTankInfo tank : tanks) {
                    if (tank != null && tank.fluid != null && sameFluid(tank.fluid, entry.fluid)) {
                        count += Math.max(0, tank.fluid.amount);
                    }
                }
            }
        } catch (Throwable ignored) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.min(count, entry.amount));
    }

    @Override
    public int takeLedgerItem(LedgerEntry entry, int max) {
        if (entry == null || entry.item == null || max <= 0) {
            return 0;
        }
        long wantLong = Math.min(entry.amount, max);
        int want = (int) Math.min(Integer.MAX_VALUE, wantLong);
        Object meta = findPartMeta(entry);
        if (entry.role != MultiblockStructure.Role.INPUT_BUS) {
            return 0;
        }
        IInventory inventory = inventory(meta);
        if (inventory == null) {
            return 0;
        }
        int circuit = busCircuitSlot(meta);
        int remaining = want;
        int removed = 0;
        for (int slot = 0; slot < size(inventory) && remaining > 0; slot++) {
            if (slot == circuit) {
                continue;
            }
            int took = takeFromSlot(inventory, slot, entry.item, remaining);
            removed += took;
            remaining -= took;
        }
        return removed;
    }

    @Override
    public int takeLedgerFluid(LedgerEntry entry, int max) {
        if (entry == null || entry.fluid == null || max <= 0) {
            return 0;
        }
        int want = (int) Math.min(Integer.MAX_VALUE, Math.min(entry.amount, max));
        Object meta = findPartMeta(entry);
        IFluidHandler handler = fluidHandler(meta);
        if (handler == null) {
            return 0;
        }
        try {
            FluidStack drained = handler.drain(ForgeDirection.UNKNOWN, fluidStack(entry.fluid, want), true);
            return drained == null ? 0 : Math.max(0, Math.min(want, drained.amount));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int takeFromLedgerEntry(LedgerEntry entry, long limit) {
        if (entry == null || limit <= 0) {
            return 0;
        }
        if (entry.isFluid()) {
            return takeLedgerFluid(entry, (int) Math.min(Integer.MAX_VALUE, limit));
        }
        return takeLedgerItem(entry, (int) Math.min(Integer.MAX_VALUE, limit));
    }

    @Override
    public int currentMachineMode() {
        Object value = GregTechRecipes.invoke(controllerMeta, "getMachineMode");
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        Object field = GregTechRecipes.field(controllerMeta, "machineMode");
        return field instanceof Number ? ((Number) field).intValue() : 0;
    }

    @Override
    public boolean supportsMachineModeSwitch() {
        Object value = GregTechRecipes.invoke(controllerMeta, "supportsMachineModeSwitch");
        return value instanceof Boolean && ((Boolean) value).booleanValue();
    }

    @Override
    public boolean applyMachineMode(int mode) {
        if (!supportsMachineModeSwitch()) {
            return false;
        }
        try {
            java.lang.reflect.Method setter = controllerMeta.getClass()
                .getMethod("setMachineMode", Integer.TYPE);
            setter.setAccessible(true);
            setter.invoke(controllerMeta, Integer.valueOf(mode));
        } catch (Throwable ignored) {
            return false;
        }
        return currentMachineMode() == mode;
    }

    @Override
    public String machineModeName(int mode) {
        try {
            java.lang.reflect.Method method = controllerMeta.getClass()
                .getMethod("getMachineModeName", Integer.TYPE);
            Object value = method.invoke(controllerMeta, Integer.valueOf(mode));
            if (value != null) {
                return String.valueOf(value);
            }
        } catch (Throwable ignored) {
            // fall through
        }
        List<Object> maps = availableRecipeMaps();
        if (mode >= 0 && mode < maps.size()) {
            String type = GregTechRecipes.machineType(maps.get(mode));
            if (!type.isEmpty()) {
                return type;
            }
        }
        return "mode " + mode;
    }

    private List<Object> availableRecipeMaps() {
        if (availableMapsCache != null) {
            return availableMapsCache;
        }
        List<Object> maps = Collections.emptyList();
        Object value = GregTechRecipes.invoke(controllerMeta, "getAvailableRecipeMaps");
        if (value instanceof Collection) {
            List<Object> copied = new ArrayList<Object>();
            for (Object each : (Collection<?>) value) {
                if (each != null) {
                    copied.add(each);
                }
            }
            if (!copied.isEmpty()) {
                maps = copied;
            }
        }
        if (maps.isEmpty() && recipeMap != null) {
            maps = Collections.singletonList(recipeMap);
        }
        availableMapsCache = maps;
        return maps;
    }

    private String liveMachineType() {
        return GregTechRecipes.machineType(recipeMapOf(controllerMeta));
    }

    @Override
    public List<String> machineTypes() {
        Set<String> types = new LinkedHashSet<String>();
        types.add(machineType);
        if (structure != null && supportsMachineModeSwitch()) {
            for (Object map : availableRecipeMaps()) {
                String type = GregTechRecipes.machineType(map);
                if (!type.isEmpty()) {
                    types.add(type);
                }
            }
        }
        return new ArrayList<String>(types);
    }

    @Override
    public int requiredMachineMode(TaughtRecipe recipe) {
        List<Object> maps = availableRecipeMaps();
        if (recipe == null || maps.size() <= 1) {
            return -1;
        }
        String wanted = recipe.machineType();
        if (wanted.equals(liveMachineType())) {
            return currentMachineMode();
        }
        for (int i = 0; i < maps.size(); i++) {
            if (wanted.equals(GregTechRecipes.machineType(maps.get(i)))) {
                return i;
            }
        }
        return -1;
    }

    /** True when the machine reads another recipe map than the one of this recipe. */
    private boolean wrongMap(TaughtRecipe recipe) {
        int required = requiredMachineMode(recipe);
        return required >= 0 && !recipe.machineType()
            .equals(liveMachineType());
    }

    /** GregTech renews the filter of its buses only at the next recipe check, after our items. */
    private void refreshFilters() {
        Object map = recipeMapOf(controllerMeta);
        List<MultiblockStructure.Part> parts = new ArrayList<MultiblockStructure.Part>(usableInputBusParts());
        parts.addAll(usableInputHatchParts());
        for (MultiblockStructure.Part part : parts) {
            Object old = GregTechRecipes.field(part.meta, "mRecipeMap");
            if (map != null && old != null && old != map) {
                GregTechRecipes.setField(part.meta, "mRecipeMap", map);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Assembly line data stick / data access hatch recipes
    // ---------------------------------------------------------------------------------------------

    protected boolean isDataStickStack(ItemStack stack) {
        return GregTechRecipes.isDataStick(stack);
    }

    protected List<Object> dataStickRecipeObjects(ItemStack stack) {
        return GregTechRecipes.dataStickRecipes(stack);
    }

    protected List<Object> dataAccessRecipeObjects(Object hatch) {
        Object value = GregTechRecipes.invoke(hatch, "getAssemblyLineRecipes");
        if (value instanceof Collection) {
            return new ArrayList<Object>((Collection<?>) value);
        }
        return Collections.emptyList();
    }

    protected List<TaughtRecipe> convertHeldRecipes(Collection<?> objects) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        if (objects == null) {
            return result;
        }
        for (Object object : objects) {
            if (object instanceof TaughtRecipe) {
                result.add((TaughtRecipe) object);
                continue;
            }
            TaughtRecipe taught = GregTechRecipes.convertAssemblyLine(object, machineType, "assemblyline");
            if (taught != null) {
                result.add(taught);
            }
        }
        return result;
    }

    protected List<TaughtRecipe> heldSequenceRecipes() {
        List<Object> objects = new ArrayList<Object>();
        if (controllerMeta instanceof IInventory) {
            int slot = controllerSlot();
            int index = slot >= 0 ? slot : 1;
            ItemStack stick = stack((IInventory) controllerMeta, index);
            if (stick != null && stick.getItem() != null && isDataStickStack(stick)) {
                objects.addAll(dataStickRecipeObjects(stick));
            }
        }
        if (structure != null) {
            for (Object hatch : structure.dataHatches()) {
                objects.addAll(dataAccessRecipeObjects(hatch));
            }
        }
        return convertHeldRecipes(objects);
    }

    /** True when a data stick or data access hatch holds this recipe (for pre-check messages). */
    public boolean holdsSequenceRecipe(TaughtRecipe recipe) {
        for (TaughtRecipe held : heldSequenceRecipes()) {
            if (GregTechRecipes.sameAssemblyLineRecipe(held, recipe)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String structureBlockName() {
        if (controllerTile instanceof TileEntity) {
            TileEntity tile = (TileEntity) controllerTile;
            if (tile.getWorldObj() != null) {
                try {
                    net.minecraft.block.Block block = tile.getWorldObj()
                        .getBlock(tile.xCoord, tile.yCoord, tile.zCoord);
                    if (block != null) {
                        String name = net.minecraft.block.Block.blockRegistry.getNameForObject(block);
                        if (name != null) {
                            return name;
                        }
                    }
                } catch (Throwable ignored) {
                    // fall through
                }
            }
        }
        return "";
    }

    @Override
    public String structureStateKey() {
        if ("shared".equals(problem)) {
            return "scc_processing.refusal.shared_hatch";
        }
        if ("orphan".equals(problem)) {
            return "scc_processing.refusal.hatch_not_attached";
        }
        if (structure == null || !structure.refresh(controllerTile)) {
            return "scc_processing.refusal.no_controller";
        }
        if (chunkUnloaded()) {
            return "scc_processing.refusal.chunk_unloaded";
        }
        if (!controllerPresent(false)) {
            return "scc_processing.refusal.no_controller";
        }
        if (!structure.formed()) {
            return "scc_processing.refusal.not_formed";
        }
        if (!allowedToWork()) {
            return "scc_processing.refusal.disabled";
        }
        if (maintenanceIncomplete()) {
            return "scc_processing.refusal.maintenance";
        }
        return "scc_processing.structure.formed";
    }

    @Override
    public List<StructureLine> structureLines() {
        List<StructureLine> result = new ArrayList<StructureLine>();
        if (structure == null || !structure.refresh(controllerTile)) {
            return result;
        }
        for (MultiblockStructure.Part part : structure.parts()) {
            StructureLine line = StructureLine.of(part);
            if (line != null) {
                result.add(line);
            }
        }
        return result;
    }

    @Override
    public String toString() {
        return "GregTechMultiTarget{" + id + ", " + machineType + ", problem=" + problem + "}";
    }

    private static String describeItem(ItemKey key) {
        return GregTechValidation.describe(key);
    }

    private static String describeFluid(FluidKey key) {
        return key == null ? Localized.key("scc_processing.msg.unknown_fluid") : key.getName();
    }

    private static int invokeInt(Object target, String name, int fallback) {
        Object value = GregTechRecipes.invoke(target, name);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }
}
