/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Structure map of one GregTech multiblock: resolves a controller or any hatch/bus to the
 * controller that lists it, keeps the part lists in GregTech's order with their numbers and
 * roles, and rebuilds itself when the formed state, a list or a tile changes.
 * Uses reflection so GregTech stays optional at compile time.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.IFluidHandler;

/** Resolved structure of one GregTech multiblock and its cached part map. */
public final class MultiblockStructure {

    public enum Role {

        INPUT_BUS("in_bus"),
        INPUT_HATCH("in_hatch"),
        OUTPUT_BUS("out_bus"),
        OUTPUT_HATCH("out_hatch"),
        ENERGY_HATCH("energy"),
        MAINTENANCE_HATCH("maintenance"),
        DATA_HATCH("data"),
        DUAL_INPUT("dual"),
        CONTROLLER("controller"),
        CONTROLLER_OUTPUT("controller_out");

        private final String id;

        Role(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public String langKey() {
            return "scc_processing.role." + id;
        }
    }

    /** One hatch or bus in a structure snapshot. */
    public static final class Part {

        public final Role role;
        public final int number;
        public final Object meta;
        public final Object tile;
        public final boolean usable;
        public final boolean me;
        public final boolean voided;
        public final boolean crafting;
        public final int x;
        public final int y;
        public final int z;

        Part(Role role, int number, Object meta, Object tile, boolean usable, boolean me, boolean voided,
            boolean crafting) {
            this.role = role;
            this.number = number;
            this.meta = meta;
            this.tile = tile;
            this.usable = usable;
            this.me = me;
            this.voided = voided;
            this.crafting = crafting;
            int[] position = coordinates(tile, meta);
            this.x = position[0];
            this.y = position[1];
            this.z = position[2];
        }

        public String id() {
            return role.id() + ":" + number;
        }
    }

    /** Result of resolving a tile to a structure. */
    public static final class Resolution {

        public static final Resolution NOT_STRUCTURE = new Resolution(null, "not_structure", null);
        public static final Resolution ORPHAN = new Resolution(null, "orphan", null);
        public static final Resolution SHARED = new Resolution(null, "shared", null);

        public final MultiblockStructure structure;
        public final String problem;
        public final String detail;

        Resolution(MultiblockStructure structure, String problem, String detail) {
            this.structure = structure;
            this.problem = problem;
            this.detail = detail;
        }
    }

    private static final Map<Object, MultiblockStructure> BY_CONTROLLER = Collections
        .synchronizedMap(new WeakHashMap<Object, MultiblockStructure>());
    private static final Map<Object, List<MultiblockStructure>> BY_PART = Collections
        .synchronizedMap(new WeakHashMap<Object, List<MultiblockStructure>>());

    private final Object controllerMeta;
    private final Object controllerTile;

    private boolean machine;
    private int update;
    private boolean structureChanged;
    private List<Object> inputBusMetas = Collections.emptyList();
    private List<Object> outputBusMetas = Collections.emptyList();
    private List<Object> inputHatchMetas = Collections.emptyList();
    private List<Object> outputHatchMetas = Collections.emptyList();
    private List<Object> energyHatchMetas = Collections.emptyList();
    private List<Object> maintenanceHatchMetas = Collections.emptyList();
    private List<Object> dataHatchMetas = Collections.emptyList();
    private List<Object> dualInputMetas = Collections.emptyList();
    private List<Part> parts = Collections.emptyList();
    private Map<Object, Part> partsByMeta = new IdentityHashMap<Object, Part>();
    private Object[] controllerTiles = new Object[0];
    private int signatureHash;
    private boolean valid = true;

    private MultiblockStructure(Object controllerMeta, Object controllerTile) {
        this.controllerMeta = controllerMeta;
        this.controllerTile = controllerTile;
        rebuild();
        registerParts();
    }

    public Object controllerMeta() {
        return controllerMeta;
    }

    public Object controllerTile() {
        return controllerTile;
    }

    public boolean formed() {
        return machine;
    }

    // ---------------------------------------------------------------------------------------------
    // Resolution and caching
    // ---------------------------------------------------------------------------------------------

    /**
     * Resolves a touched tile: either a multiblock controller itself or a hatch/bus that one
     * controller lists. Never scans the world; uses the hatch watcher list and our registered
     * structure maps. Returns a problem resolution for an orphan or shared hatch.
     */
    public static Resolution resolve(Object touchedTile, Object touchedMeta) {
        if (touchedTile == null || touchedMeta == null) {
            return Resolution.NOT_STRUCTURE;
        }
        if (isMultiBlock(touchedMeta)) {
            MultiblockStructure structure = forController(touchedTile, touchedMeta);
            return structure == null ? Resolution.NOT_STRUCTURE : new Resolution(structure, null, null);
        }
        if (!looksLikeHatch(touchedMeta)) {
            return Resolution.NOT_STRUCTURE;
        }
        List<Object> candidates = new ArrayList<Object>(2);
        List<MultiblockStructure> fromWatchers = watchersOf(touchedMeta);
        for (MultiblockStructure structure : fromWatchers) {
            if (!contains(candidates, structure.controllerMeta) && structure.containsPart(touchedMeta)) {
                candidates.add(structure.controllerMeta);
            }
        }
        List<MultiblockStructure> registered;
        synchronized (BY_PART) {
            registered = BY_PART.get(touchedMeta);
            if (registered != null) {
                registered = new ArrayList<MultiblockStructure>(registered);
            }
        }
        if (registered != null) {
            for (MultiblockStructure structure : registered) {
                if (!structure.containsPart(touchedMeta)) {
                    continue;
                }
                if (!contains(candidates, structure.controllerMeta)) {
                    candidates.add(structure.controllerMeta);
                }
            }
        }
        // Also look through watchers for controllers that list the part but were not registered
        // yet. The watcher list is tiny and is maintained by GregTech itself.
        for (Object candidate : rawWatchers(touchedMeta)) {
            if (candidate == null || !isMultiBlock(candidate) || contains(candidates, candidate)) {
                continue;
            }
            if (listsPart(candidate, touchedMeta)) {
                candidates.add(candidate);
            }
        }
        if (candidates.isEmpty()) {
            return Resolution.ORPHAN;
        }
        if (candidates.size() > 1) {
            return Resolution.SHARED;
        }
        Object controller = candidates.get(0);
        MultiblockStructure structure = forController(tileOf(controller), controller);
        if (structure == null) {
            return Resolution.ORPHAN;
        }
        if (!structure.containsPart(touchedMeta)) {
            return Resolution.ORPHAN;
        }
        return new Resolution(structure, null, null);
    }

    private static MultiblockStructure forController(Object controllerTile, Object controllerMeta) {
        MultiblockStructure existing = BY_CONTROLLER.get(controllerMeta);
        if (existing != null) {
            existing.refresh(controllerTile);
            if (existing.valid && existing.containsController(controllerTile, controllerMeta)) {
                return existing;
            }
            existing.unregisterParts();
            BY_CONTROLLER.remove(controllerMeta);
        }
        MultiblockStructure built = new MultiblockStructure(controllerMeta, controllerTile);
        BY_CONTROLLER.put(controllerMeta, built);
        return built;
    }

    private boolean containsController(Object tile, Object meta) {
        if (meta != controllerMeta) {
            return false;
        }
        Object current = invoke(tile, "getMetaTileEntity");
        if (current != null && current != controllerMeta && current != meta) {
            return false;
        }
        if (tile instanceof TileEntity) {
            try {
                if (((TileEntity) tile).isInvalid() && chunkLoaded(tile)) {
                    return false;
                }
            } catch (Throwable ignored) {
                // foreign fake tile
            }
        }
        return true;
    }

    private static boolean contains(List<Object> list, Object value) {
        for (Object each : list) {
            if (each == value) {
                return true;
            }
        }
        return false;
    }

    private static List<MultiblockStructure> watchersOf(Object meta) {
        List<MultiblockStructure> result = new ArrayList<MultiblockStructure>(1);
        for (Object watcher : rawWatchers(meta)) {
            if (watcher == null || !isMultiBlock(watcher)) {
                continue;
            }
            MultiblockStructure structure = BY_CONTROLLER.get(watcher);
            if (structure != null && structure.containsPart(meta)) {
                result.add(structure);
            }
        }
        return result;
    }

    private static List<?> rawWatchers(Object meta) {
        Object value = GregTechRecipes.field(meta, "watchers");
        if (value instanceof Collection) {
            return new ArrayList<Object>((Collection<?>) value);
        }
        return Collections.emptyList();
    }

    public boolean containsPart(Object meta) {
        if (meta == null) {
            return false;
        }
        return partsByMeta.containsKey(meta);
    }

    public Part partOf(Object meta) {
        return meta == null ? null : partsByMeta.get(meta);
    }

    private void registerParts() {
        synchronized (BY_PART) {
            for (Part part : parts) {
                List<MultiblockStructure> owners = BY_PART.get(part.meta);
                if (owners == null) {
                    owners = new ArrayList<MultiblockStructure>(2);
                    BY_PART.put(part.meta, owners);
                }
                if (!owners.contains(this)) {
                    owners.add(this);
                }
            }
        }
    }

    private void unregisterParts() {
        synchronized (BY_PART) {
            for (Part part : parts) {
                List<MultiblockStructure> owners = BY_PART.get(part.meta);
                if (owners != null) {
                    owners.remove(this);
                    if (owners.isEmpty()) {
                        BY_PART.remove(part.meta);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Refresh and rebuild
    // ---------------------------------------------------------------------------------------------

    /** Rebuilds the snapshot when the formed flag, the lists or a tile changed. */
    public boolean refresh(Object currentTile) {
        if (!valid) {
            return false;
        }
        if (currentTile != null && !containsController(currentTile, controllerMeta)) {
            valid = false;
            unregisterParts();
            return false;
        }
        boolean nowMachine = boolField(controllerMeta, "mMachine");
        int nowUpdate = GregTechRecipes.intField(controllerMeta, "mUpdate", 0);
        boolean nowChanged = boolField(controllerMeta, "mStructureChanged");
        List<List<Object>> lists = readLists(controllerMeta);
        boolean same = nowMachine == machine && nowUpdate == update && nowChanged == structureChanged
            && sameLists(lists) && samePartTiles();
        if (!same) {
            unregisterParts();
            rebuild();
            registerParts();
        }
        return true;
    }

    private boolean samePartTiles() {
        if (controllerTiles.length != parts.size()) {
            return false;
        }
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            Object meta = part.meta;
            Object tile = tileOf(meta);
            if (tile != controllerTiles[i]) {
                return false;
            }
            if (tile instanceof TileEntity && ((TileEntity) tile).isInvalid() && chunkLoaded(tile)) {
                return false;
            }
            Object currentMeta = tile == null ? null : invoke(tile, "getMetaTileEntity");
            if (currentMeta != null && currentMeta != meta) {
                return false;
            }
        }
        return true;
    }

    private boolean sameLists(List<List<Object>> lists) {
        return listEquals(lists.get(0), inputBusMetas) && listEquals(lists.get(1), outputBusMetas)
            && listEquals(lists.get(2), inputHatchMetas)
            && listEquals(lists.get(3), outputHatchMetas)
            && listEquals(lists.get(4), energyHatchMetas)
            && listEquals(lists.get(5), maintenanceHatchMetas)
            && listEquals(lists.get(6), dataHatchMetas)
            && listEquals(lists.get(7), dualInputMetas);
    }

    private static boolean listEquals(List<Object> first, List<Object> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (first.get(i) != second.get(i)) {
                return false;
            }
        }
        return true;
    }

    private void rebuild() {
        machine = boolField(controllerMeta, "mMachine");
        update = GregTechRecipes.intField(controllerMeta, "mUpdate", 0);
        structureChanged = boolField(controllerMeta, "mStructureChanged");
        List<List<Object>> lists = readLists(controllerMeta);
        inputBusMetas = lists.get(0);
        outputBusMetas = lists.get(1);
        inputHatchMetas = lists.get(2);
        outputHatchMetas = lists.get(3);
        energyHatchMetas = lists.get(4);
        maintenanceHatchMetas = lists.get(5);
        dataHatchMetas = lists.get(6);
        dualInputMetas = lists.get(7);
        List<Part> builtParts = new ArrayList<Part>();
        IdentityHashMap<Object, Part> byMeta = new IdentityHashMap<Object, Part>();
        addParts(builtParts, byMeta, Role.INPUT_BUS, inputBusMetas);
        addParts(builtParts, byMeta, Role.INPUT_HATCH, inputHatchMetas);
        addParts(builtParts, byMeta, Role.OUTPUT_BUS, outputBusMetas);
        addParts(builtParts, byMeta, Role.OUTPUT_HATCH, outputHatchMetas);
        addParts(builtParts, byMeta, Role.ENERGY_HATCH, energyHatchMetas);
        addParts(builtParts, byMeta, Role.MAINTENANCE_HATCH, maintenanceHatchMetas);
        addParts(builtParts, byMeta, Role.DATA_HATCH, dataHatchMetas);
        addParts(builtParts, byMeta, Role.DUAL_INPUT, dualInputMetas);
        parts = Collections.unmodifiableList(builtParts);
        partsByMeta = byMeta;
        Object[] tiles = new Object[parts.size()];
        int hash = 1;
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            tiles[i] = tileOf(part.meta);
            hash = 31 * hash + System.identityHashCode(part.meta);
            hash = 31 * hash + System.identityHashCode(tiles[i]);
        }
        controllerTiles = tiles;
        signatureHash = hash;
        valid = true;
    }

    private void addParts(List<Part> target, IdentityHashMap<Object, Part> byMeta, Role role, List<Object> metas) {
        int number = 1;
        for (Object meta : metas) {
            if (meta == null || byMeta.containsKey(meta)) {
                continue;
            }
            boolean me = isMe(meta);
            boolean voided = isVoid(meta);
            boolean crafting = role == Role.DUAL_INPUT || isCraftingInput(meta);
            boolean usable = usable(role, meta, me, voided, crafting);
            Part part = new Part(role, number++, meta, tileOf(meta), usable, me, voided, crafting);
            target.add(part);
            byMeta.put(meta, part);
        }
    }

    private static boolean usable(Role role, Object meta, boolean me, boolean voided, boolean crafting) {
        if (me || voided || crafting) {
            return false;
        }
        if (role == Role.INPUT_BUS) {
            if (!(meta instanceof IInventory)) {
                return false;
            }
            int slots = size((IInventory) meta);
            int circuit = circuitSlot(meta);
            return (circuit >= 0 ? Math.max(0, slots - 1) : slots) > 0;
        }
        if (role == Role.INPUT_HATCH || role == Role.OUTPUT_HATCH) {
            return meta instanceof IFluidHandler;
        }
        if (role == Role.OUTPUT_BUS) {
            return meta instanceof IInventory && size((IInventory) meta) > 0;
        }
        return true;
    }

    private static List<List<Object>> readLists(Object meta) {
        List<List<Object>> lists = new ArrayList<List<Object>>(8);
        lists.add(list(meta, "mInputBusses"));
        lists.add(list(meta, "mOutputBusses"));
        lists.add(list(meta, "mInputHatches"));
        lists.add(list(meta, "mOutputHatches"));
        List<Object> energy = new ArrayList<Object>(list(meta, "mEnergyHatches"));
        Object exotic = GregTechRecipes.field(meta, "mExoticEnergyHatches");
        if (exotic instanceof Collection) {
            for (Object hatch : (Collection<?>) exotic) {
                if (hatch != null && !contains(energy, hatch)) {
                    energy.add(hatch);
                }
            }
        }
        lists.add(Collections.unmodifiableList(energy));
        lists.add(list(meta, "mMaintenanceHatches"));
        lists.add(list(meta, "mDataAccessHatches"));
        lists.add(list(meta, "mDualInputHatches"));
        return lists;
    }

    private static List<Object> list(Object meta, String name) {
        Object value = GregTechRecipes.field(meta, name);
        if (value instanceof List) {
            List<Object> result = new ArrayList<Object>();
            for (Object each : (List<?>) value) {
                if (each != null) {
                    result.add(each);
                }
            }
            return Collections.unmodifiableList(result);
        }
        if (value instanceof Collection) {
            List<Object> result = new ArrayList<Object>();
            for (Object each : (Collection<?>) value) {
                if (each != null) {
                    result.add(each);
                }
            }
            return Collections.unmodifiableList(result);
        }
        return Collections.emptyList();
    }

    // ---------------------------------------------------------------------------------------------
    // Classification and helpers
    // ---------------------------------------------------------------------------------------------

    static boolean isMultiBlock(Object meta) {
        if (meta == null) {
            return false;
        }
        return hasField(meta, "mMachine") && hasField(meta, "mInputBusses") && hasField(meta, "mOutputBusses")
            && hasField(meta, "mInputHatches")
            && hasField(meta, "mOutputHatches");
    }

    static boolean hasField(Object target, String name) {
        if (target == null) {
            return false;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                type.getDeclaredField(name);
                return true;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    private static boolean looksLikeHatch(Object meta) {
        if (meta == null) {
            return false;
        }
        String name = className(meta);
        if (name.contains("hatch") || name.contains("bus") || name.contains("craftinginput")) {
            return true;
        }
        return hasField(meta, "watchers");
    }

    private static String className(Object meta) {
        String name = meta.getClass()
            .getName()
            .toLowerCase();
        Class<?> type = meta.getClass();
        while (type != null && type != Object.class) {
            String simple = type.getSimpleName()
                .toLowerCase();
            if (simple.contains("hatch") || simple.contains("bus")) {
                return name + " " + simple;
            }
            type = type.getSuperclass();
        }
        return name;
    }

    static boolean isMe(Object meta) {
        if (meta == null) {
            return false;
        }
        String name = className(meta);
        String compact = name.replace("_", "");
        if (compact.contains("inputbusme") || compact.contains("hatchinputbusme")
            || compact.contains("inputhatchme") || compact.contains("hatchinputme")
            || compact.contains("outputbusme") || compact.contains("hatchoutputbusme")
            || compact.contains("outputhatchme") || compact.contains("hatchoutputme")
            || compact.contains("outputhatchme") || compact.contains("mehatch")) {
            return true;
        }
        if (compact.contains("craftinginput") || compact.contains("craftingbuffer")) {
            return true;
        }
        Object busType = GregTechRecipes.invoke(meta, "getBusType");
        if (busType != null && String.valueOf(busType)
            .toUpperCase()
            .contains("ME")) {
            return true;
        }
        Object hatchType = GregTechRecipes.invoke(meta, "getHatchType");
        if (hatchType != null && String.valueOf(hatchType)
            .toUpperCase()
            .contains("ME")) {
            return true;
        }
        return false;
    }

    static boolean isVoid(Object meta) {
        if (meta == null) {
            return false;
        }
        String name = className(meta);
        if (name.contains("void")) {
            return true;
        }
        Object busType = GregTechRecipes.invoke(meta, "getBusType");
        if (busType != null && String.valueOf(busType)
            .equalsIgnoreCase("Void")) {
            return true;
        }
        Object hatchType = GregTechRecipes.invoke(meta, "getHatchType");
        return hatchType != null && String.valueOf(hatchType)
            .equalsIgnoreCase("Void");
    }

    static boolean isCraftingInput(Object meta) {
        if (meta == null) {
            return false;
        }
        String compact = className(meta).replace("_", "");
        return compact.contains("craftinginput") || compact.contains("craftingbuffer")
            || compact.contains("dualinputhatch");
    }

    private static boolean boolField(Object target, String name) {
        Object value = GregTechRecipes.field(target, name);
        return value instanceof Boolean && ((Boolean) value).booleanValue();
    }

    private static int size(IInventory inventory) {
        try {
            return Math.max(0, inventory.getSizeInventory());
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int circuitSlot(Object meta) {
        Object allow = GregTechRecipes.invoke(meta, "allowSelectCircuit");
        if (allow instanceof Boolean && !((Boolean) allow).booleanValue()) {
            return -1;
        }
        Object value = GregTechRecipes.invoke(meta, "getCircuitSlot");
        if (!(value instanceof Number)) {
            return -1;
        }
        int slot = ((Number) value).intValue();
        if (meta instanceof IInventory) {
            int slots = size((IInventory) meta);
            if (slot < 0 || slot >= slots) {
                return -1;
            }
        }
        return slot;
    }

    private static Object tileOf(Object meta) {
        if (meta == null) {
            return null;
        }
        if (meta instanceof TileEntity) {
            return meta;
        }
        Object base = null;
        try {
            base = meta.getClass()
                .getMethod("getBaseMetaTileEntity")
                .invoke(meta);
        } catch (Throwable ignored) {
            base = null;
        }
        if (base != null) {
            return base;
        }
        Object tile = GregTechRecipes.field(meta, "tile");
        return tile;
    }

    private static int[] coordinates(Object tile, Object meta) {
        Object target = tile;
        if (target instanceof TileEntity) {
            TileEntity entity = (TileEntity) target;
            return new int[] { entity.xCoord, entity.yCoord, entity.zCoord };
        }
        if (target != null) {
            Object x = invoke(target, "getXCoord");
            Object y = invoke(target, "getYCoord");
            Object z = invoke(target, "getZCoord");
            if (x instanceof Number && y instanceof Number && z instanceof Number) {
                return new int[] { ((Number) x).intValue(), ((Number) y).intValue(), ((Number) z).intValue() };
            }
        }
        Object x = invoke(meta, "getXCoord");
        Object y = invoke(meta, "getYCoord");
        Object z = invoke(meta, "getZCoord");
        if (x instanceof Number && y instanceof Number && z instanceof Number) {
            return new int[] { ((Number) x).intValue(), ((Number) y).intValue(), ((Number) z).intValue() };
        }
        return new int[] { -1, -1, -1 };
    }

    private static Object invoke(Object target, String name) {
        if (target == null) {
            return null;
        }
        return GregTechRecipes.invoke(target, name);
    }

    private static boolean chunkLoaded(Object tile) {
        if (!(tile instanceof TileEntity)) {
            return true;
        }
        TileEntity entity = (TileEntity) tile;
        if (entity.getWorldObj() == null) {
            return true;
        }
        try {
            return entity.getWorldObj()
                .blockExists(entity.xCoord, entity.yCoord, entity.zCoord);
        } catch (Throwable ignored) {
            return true;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Accessors used by the adapter and the window
    // ---------------------------------------------------------------------------------------------

    public List<Part> parts() {
        return parts;
    }

    public List<Object> inputBusses() {
        return inputBusMetas;
    }

    public List<Object> outputBusses() {
        return outputBusMetas;
    }

    public List<Object> inputHatches() {
        return inputHatchMetas;
    }

    public List<Object> outputHatches() {
        return outputHatchMetas;
    }

    public List<Object> energyHatches() {
        return energyHatchMetas;
    }

    public List<Object> maintenanceHatches() {
        return maintenanceHatchMetas;
    }

    public List<Object> dataHatches() {
        return dataHatchMetas;
    }

    public List<Object> dualInputs() {
        return dualInputMetas;
    }

    /** Usable input buses in GregTech order (never ME/crafting). */
    public List<Part> usableInputBusses() {
        return usable(Role.INPUT_BUS);
    }

    public List<Part> usableInputHatches() {
        return usable(Role.INPUT_HATCH);
    }

    public List<Part> usableOutputBusses() {
        return usable(Role.OUTPUT_BUS);
    }

    public List<Part> usableOutputHatches() {
        return usable(Role.OUTPUT_HATCH);
    }

    private List<Part> usable(Role role) {
        List<Part> result = new ArrayList<Part>();
        for (Part part : parts) {
            if (part.role == role && part.usable) {
                result.add(part);
            }
        }
        return result;
    }

    /** One-based part number in its GT list, 0 when absent. */
    public int numberOf(Role role, Object meta) {
        if (meta == null) {
            return 0;
        }
        for (Part part : parts) {
            if (part.role == role && part.meta == meta) {
                return part.number;
            }
        }
        return 0;
    }

    public Part find(Role role, int number) {
        for (Part part : parts) {
            if (part.role == role && part.number == number) {
                return part;
            }
        }
        return null;
    }

    public boolean inList(Object meta) {
        return partsByMeta.containsKey(meta);
    }

    public int signatureHash() {
        return signatureHash;
    }

    /** Remembered structure for tests and diagnostics: drops every cached structure map. */
    public static void clearCache() {
        synchronized (BY_CONTROLLER) {
            BY_CONTROLLER.clear();
        }
        synchronized (BY_PART) {
            BY_PART.clear();
        }
    }

    /** A small immutable description for the window and tooltips. */
    public static final class Entry {

        public final String role;
        public final int number;
        public final int x;
        public final int y;
        public final int z;
        public final boolean usable;
        public final boolean me;
        public final boolean voided;

        Entry(Part part) {
            this.role = part.role.id();
            this.number = part.number;
            this.x = part.x;
            this.y = part.y;
            this.z = part.z;
            this.usable = part.usable;
            this.me = part.me;
            this.voided = part.voided;
        }
    }

    public List<Entry> entries() {
        List<Entry> result = new ArrayList<Entry>(parts.size());
        for (Part part : parts) {
            result.add(new Entry(part));
        }
        return result;
    }

    /** Lookup of a role/number in the current map for messages. */
    public static Map<String, Object> emptyMap() {
        return new LinkedHashMap<String, Object>();
    }

    private static boolean listsPart(Object controllerMeta, Object partMeta) {
        for (List<Object> list : readLists(controllerMeta)) {
            for (Object each : list) {
                if (each == partMeta) {
                    return true;
                }
            }
        }
        return false;
    }
}
