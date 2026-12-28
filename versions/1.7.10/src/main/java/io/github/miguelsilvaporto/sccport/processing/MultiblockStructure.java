/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Structure map of one GregTech multiblock: resolves a controller or any hatch/bus to the
 * controller that lists it, keeps the part lists in GregTech's order with their numbers and
 * roles, and rebuilds itself when the formed state, a list or a tile changes.
 * Uses reflection so GregTech stays optional at compile time.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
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
        public final int circuitSlot;
        final Collection<?> watchers;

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
            this.circuitSlot = role == Role.INPUT_BUS ? circuitSlot(meta) : -1;
            this.watchers = rawWatchers(meta);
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

    /**
     * Known maps by controller. The map holds its controller strongly, so it is only kept behind a
     * weak reference: a strong value would keep every unloaded machine and its world in memory.
     */
    private static final Map<Object, WeakReference<MultiblockStructure>> BY_CONTROLLER = Collections
        .synchronizedMap(new WeakHashMap<Object, WeakReference<MultiblockStructure>>());
    /** The controllers that list a part, updated when a structure is built. */
    private static final Map<Object, List<WeakReference<Object>>> BY_PART = Collections
        .synchronizedMap(new WeakHashMap<Object, List<WeakReference<Object>>>());
    /** Controllers seen without a structure (for example refused as shared); scanned rarely. */
    private static final java.util.Set<Object> UNSTRUCTURED = Collections
        .synchronizedSet(Collections.newSetFromMap(new WeakHashMap<Object, Boolean>()));

    private final Object controllerMeta;
    private final Object controllerTile;
    private final Field machineField;
    private final Field updateField;
    private final Field changedField;
    private final Field[] listFields;
    private long listSignature;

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
    private List<Part> usableInputBuses = Collections.emptyList();
    private List<Part> usableInputHatches = Collections.emptyList();
    private List<Part> usableOutputBuses = Collections.emptyList();
    private List<Part> usableOutputHatches = Collections.emptyList();
    private int signatureHash;
    private int controllerSlot = -1;
    private boolean valid = true;

    private MultiblockStructure(Object controllerMeta, Object controllerTile) {
        this.controllerMeta = controllerMeta;
        this.controllerTile = controllerTile;
        this.machineField = GregTechRecipes.findField(controllerMeta, "mMachine");
        this.updateField = GregTechRecipes.findField(controllerMeta, "mUpdate");
        this.changedField = GregTechRecipes.findField(controllerMeta, "mStructureChanged");
        this.listFields = listFields(controllerMeta);
        rebuild(
            readBool(machineField),
            readInt(updateField, 0),
            readBool(changedField),
            readLists(controllerMeta));
    }

    private static Field[] listFields(Object meta) {
        String[] names = { "mInputBusses", "mSteamInputs", "mOutputBusses", "mSteamOutputs", "mInputHatches",
            "mOutputHatches", "mEnergyHatches", "mExoticEnergyHatches", "mSteamInputFluids", "mMaintenanceHatches",
            "mDataAccessHatches", "mDualInputHatches" };
        Field[] fields = new Field[names.length];
        int count = 0;
        for (String name : names) {
            Field field = GregTechRecipes.findField(meta, name);
            if (field != null) {
                fields[count++] = field;
            }
        }
        if (count == 0) {
            return new Field[0];
        }
        Field[] trimmed = new Field[count];
        System.arraycopy(fields, 0, trimmed, 0, count);
        return trimmed;
    }

    /** Order-sensitive identity signature of the raw lists, without copying them. */
    private long rawListSignature() {
        long signature = 1L;
        for (Field field : listFields) {
            try {
                Object value = field.get(controllerMeta);
                if (value instanceof Collection) {
                    for (Object each : (Collection<?>) value) {
                        signature = 31L * signature + (each == null ? 0 : System.identityHashCode(each));
                    }
                }
                signature = 31L * signature + 7L;
            } catch (Throwable ignored) {
                signature = 31L * signature + 11L;
            }
        }
        return signature;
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
            if (sharesPartWithAnotherController(touchedMeta)) {
                UNSTRUCTURED.add(touchedMeta);
                return Resolution.SHARED;
            }
            MultiblockStructure structure = forController(touchedTile, touchedMeta);
            return structure == null ? Resolution.NOT_STRUCTURE : new Resolution(structure, null, null);
        }
        if (!looksLikeHatch(touchedMeta)) {
            return Resolution.NOT_STRUCTURE;
        }
        // GregTech registers the controller as watcher of every input/output bus and hatch it
        // lists. The other kinds (energy, maintenance, data) are only known through the map of
        // structures we have seen, so only fall back to it when the watchers know none.
        Object found = null;
        MultiblockStructure foundStructure = null;
        for (Object watcher : rawWatchers(touchedMeta)) {
            MultiblockStructure structure = structureForPart(watcher, touchedMeta);
            if (structure != null) {
                if (found == null) {
                    found = watcher;
                    foundStructure = structure;
                } else if (found != watcher) {
                    return Resolution.SHARED;
                }
            }
        }
        Object indexed = null;
        List<WeakReference<Object>> manyIndexed = null;
        synchronized (BY_PART) {
            List<WeakReference<Object>> indexedList = BY_PART.get(touchedMeta);
            if (indexedList != null && !indexedList.isEmpty()) {
                if (indexedList.size() == 1) {
                    WeakReference<Object> reference = indexedList.get(0);
                    indexed = reference == null ? null : reference.get();
                } else {
                    manyIndexed = new ArrayList<WeakReference<Object>>(indexedList);
                }
            }
        }
        if (indexed != null && indexed != found) {
            MultiblockStructure structure = structureForPart(indexed, touchedMeta);
            if (structure != null) {
                if (found == null) {
                    found = indexed;
                    foundStructure = structure;
                } else {
                    return Resolution.SHARED;
                }
            }
        }
        if (manyIndexed != null) {
            for (WeakReference<Object> reference : manyIndexed) {
                Object controller = reference == null ? null : reference.get();
                if (controller == null || controller == found) {
                    continue;
                }
                MultiblockStructure structure = structureForPart(controller, touchedMeta);
                if (structure == null) {
                    continue;
                }
                if (found == null) {
                    found = controller;
                    foundStructure = structure;
                } else {
                    return Resolution.SHARED;
                }
            }
        }
        synchronized (UNSTRUCTURED) {
            if (!UNSTRUCTURED.isEmpty()) {
                for (Object controller : new ArrayList<Object>(UNSTRUCTURED)) {
                    if (controller == null || controller == found) {
                        continue;
                    }
                    MultiblockStructure structure = structureForPart(controller, touchedMeta);
                    if (structure == null) {
                        continue;
                    }
                    if (found == null) {
                        found = controller;
                        foundStructure = structure;
                    } else {
                        return Resolution.SHARED;
                    }
                }
            }
        }
        if (found == null || foundStructure == null) {
            return Resolution.ORPHAN;
        }
        return new Resolution(foundStructure, null, null);
    }

    private static MultiblockStructure structureForPart(Object controller, Object part) {
        if (controller == null) {
            return null;
        }
        MultiblockStructure cached = cachedStructure(controller);
        if (cached != null) {
            Object tile = cached.controllerTile();
            return cached.refresh(tile) && cached.containsPart(part) && LiveTiles.current(tile) ? cached : null;
        }
        if (!isMultiBlock(controller) || !listsPart(controller, part) || !LiveTiles.current(tileOf(controller))) {
            return null;
        }
        MultiblockStructure built = forController(tileOf(controller), controller);
        return built.containsPart(part) ? built : null;
    }

    /** True when another live controller also lists one of this controller's parts. */
    private static boolean sharesPartWithAnotherController(Object controllerMeta) {
        MultiblockStructure cached = cachedStructure(controllerMeta);
        if (cached != null) {
            for (Part part : cached.parts) {
                if (partHasAnotherLiveController(part, controllerMeta)) {
                    return true;
                }
            }
            return false;
        }
        for (List<Object> list : readLists(controllerMeta)) {
            for (Object part : list) {
                if (partHasAnotherLiveController(part, controllerMeta)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean partHasAnotherLiveController(Part part, Object controllerMeta) {
        if (watchersOnlySelfOrNone(part.watchers, controllerMeta)) {
            return false;
        }
        for (Object watcher : part.watchers) {
            if (watcher == controllerMeta) {
                continue;
            }
            if (isMultiBlock(watcher) && LiveTiles.current(tileOf(watcher))
                && listsPartCached(watcher, part.meta)) {
                return true;
            }
        }
        return false;
    }

    private static boolean partHasAnotherLiveController(Object part, Object controllerMeta) {
        Collection<?> watchers = rawWatchers(part);
        return !watchersOnlySelfOrNone(watchers, controllerMeta) && anyOtherLiveController(watchers, part, controllerMeta);
    }

    private static boolean watchersOnlySelfOrNone(Collection<?> watchers, Object controllerMeta) {
        int size = watchers.size();
        if (size == 0) {
            return true;
        }
        if (size == 1) {
            Object only;
            if (watchers instanceof List) {
                only = ((List<?>) watchers).get(0);
            } else {
                only = watchers.iterator().next();
            }
            return only == controllerMeta;
        }
        return false;
    }

    private static boolean anyOtherLiveController(Collection<?> watchers, Object part, Object controllerMeta) {
        for (Object watcher : watchers) {
            if (watcher == controllerMeta) {
                continue;
            }
            if (isMultiBlock(watcher) && LiveTiles.current(tileOf(watcher)) && listsPartCached(watcher, part)) {
                return true;
            }
        }
        return false;
    }

    private static boolean listsPartCached(Object controller, Object part) {
        MultiblockStructure cached = cachedStructure(controller);
        if (cached != null) {
            return cached.containsPart(part);
        }
        return listsPart(controller, part);
    }

    private static MultiblockStructure cachedStructure(Object controllerMeta) {
        WeakReference<MultiblockStructure> reference = BY_CONTROLLER.get(controllerMeta);
        return reference == null ? null : reference.get();
    }

    /** True when a controller that lists or listed this part is in an unloaded chunk. */
    static boolean controllerChunkUnloaded(Object partMeta) {
        if (partMeta == null) {
            return false;
        }
        for (Object watcher : rawWatchers(partMeta)) {
            if (isMultiBlock(watcher)) {
                Object tile = tileOf(watcher);
                if (tile != null && !LiveTiles.chunkLoaded(tile)) {
                    return true;
                }
            }
        }
        synchronized (BY_CONTROLLER) {
            for (Map.Entry<Object, WeakReference<MultiblockStructure>> entry : BY_CONTROLLER.entrySet()) {
                Object controller = entry.getKey();
                if (controller == null) {
                    continue;
                }
                Object tile = tileOf(controller);
                if (tile == null || LiveTiles.chunkLoaded(tile)) {
                    continue;
                }
                WeakReference<MultiblockStructure> reference = entry.getValue();
                MultiblockStructure cached = reference == null ? null : reference.get();
                boolean lists = cached != null ? cached.containsPart(partMeta) : listsPart(controller, partMeta);
                if (lists) {
                    return true;
                }
            }
        }
        return false;
    }

    private static MultiblockStructure forController(Object controllerTile, Object controllerMeta) {
        MultiblockStructure existing = cachedStructure(controllerMeta);
        if (existing != null && existing.refresh(controllerTile)) {
            return existing;
        }
        MultiblockStructure built = new MultiblockStructure(controllerMeta, controllerTile);
        BY_CONTROLLER.put(controllerMeta, new WeakReference<MultiblockStructure>(built));
        return built;
    }

    private boolean containsController(Object tile, Object meta) {
        if (meta != controllerMeta) {
            return false;
        }
        Object current = LiveTiles.metaOf(tile);
        if (current != null && current != controllerMeta && current != meta) {
            return false;
        }
        if (tile instanceof TileEntity) {
            try {
                if (((TileEntity) tile).isInvalid() && LiveTiles.chunkLoaded(tile)) {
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

    private static final ClassValue<Optional<Field>> WATCHERS_FIELDS = new ClassValue<Optional<Field>>() {

        @Override
        protected Optional<Field> computeValue(Class<?> type) {
            Field field = GregTechRecipes.findField(type, "watchers");
            if (field != null) {
                field.setAccessible(true);
            }
            return Optional.ofNullable(field);
        }
    };

    private static Collection<?> rawWatchers(Object meta) {
        if (meta == null) {
            return Collections.emptyList();
        }
        Optional<Field> field = WATCHERS_FIELDS.get(meta.getClass());
        if (!field.isPresent()) {
            return Collections.emptyList();
        }
        try {
            Object value = field.get()
                .get(meta);
            if (value instanceof Collection) {
                return (Collection<?>) value;
            }
        } catch (Throwable ignored) {
            // foreign object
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

    // ---------------------------------------------------------------------------------------------
    // Refresh and rebuild
    // ---------------------------------------------------------------------------------------------

    /**
     * Rebuilds the snapshot when the formed flag, the update counter or the structure-changed
     * flag moved. GregTech bumps them on every structure or list change; while they stay the
     * same there is nothing to copy, allocate or probe.
     */
    public boolean refresh(Object currentTile) {
        if (!valid) {
            return false;
        }
        for (Part part : parts) {
            if (partHasAnotherLiveController(part, controllerMeta)) {
                valid = false;
                return false;
            }
        }
        boolean nowMachine = readBool(machineField);
        int nowUpdate = readInt(updateField, 0);
        boolean nowChanged = readBool(changedField);
        if (nowMachine == machine && nowUpdate == update && nowChanged == structureChanged
            && rawListSignature() == listSignature) {
            return true;
        }
        if (currentTile != null && !containsController(currentTile, controllerMeta)) {
            valid = false;
            return false;
        }
        rebuild(nowMachine, nowUpdate, nowChanged, readLists(controllerMeta));
        return true;
    }

    private boolean readBool(Field field) {
        if (field == null) {
            return false;
        }
        try {
            Object value = field.get(controllerMeta);
            return value instanceof Boolean && ((Boolean) value).booleanValue();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private int readInt(Field field, int fallback) {
        if (field == null) {
            return fallback;
        }
        try {
            Object value = field.get(controllerMeta);
            return value instanceof Number ? ((Number) value).intValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private void rebuild(boolean machineValue, int updateValue, boolean changedValue, List<List<Object>> lists) {
        machine = machineValue;
        update = updateValue;
        structureChanged = changedValue;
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
        registerParts();
        List<Part> busesIn = new ArrayList<Part>();
        List<Part> hatchesIn = new ArrayList<Part>();
        List<Part> busesOut = new ArrayList<Part>();
        List<Part> hatchesOut = new ArrayList<Part>();
        for (Part part : parts) {
            if (!part.usable) {
                continue;
            }
            if (part.role == Role.INPUT_BUS) {
                busesIn.add(part);
            } else if (part.role == Role.INPUT_HATCH) {
                hatchesIn.add(part);
            } else if (part.role == Role.OUTPUT_BUS) {
                busesOut.add(part);
            } else if (part.role == Role.OUTPUT_HATCH) {
                hatchesOut.add(part);
            }
        }
        usableInputBuses = Collections.unmodifiableList(busesIn);
        usableInputHatches = Collections.unmodifiableList(hatchesIn);
        usableOutputBuses = Collections.unmodifiableList(busesOut);
        usableOutputHatches = Collections.unmodifiableList(hatchesOut);
        controllerSlot = -1;
        if (controllerMeta instanceof IInventory) {
            Object value = GregTechRecipes.invoke(controllerMeta, "getControllerSlotIndex");
            int index = value instanceof Number ? ((Number) value).intValue() : 1;
            int slots = size((IInventory) controllerMeta);
            if (index >= 0 && index < slots) {
                controllerSlot = index;
            }
        }
        int hash = 1;
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            hash = 31 * hash + System.identityHashCode(part.meta);
            hash = 31 * hash + System.identityHashCode(part.tile);
        }
        signatureHash = hash;
        listSignature = rawListSignature();
        valid = true;
    }

    private void registerParts() {
        synchronized (BY_PART) {
            for (Part part : parts) {
                List<WeakReference<Object>> list = BY_PART.get(part.meta);
                if (list == null) {
                    list = new ArrayList<WeakReference<Object>>(2);
                    BY_PART.put(part.meta, list);
                }
                boolean present = false;
                for (int i = list.size() - 1; i >= 0; i--) {
                    WeakReference<Object> reference = list.get(i);
                    Object controller = reference == null ? null : reference.get();
                    if (controller == null) {
                        list.remove(i);
                    } else if (controller == controllerMeta) {
                        present = true;
                    }
                }
                if (!present) {
                    list.add(new WeakReference<Object>(controllerMeta));
                }
            }
        }
        UNSTRUCTURED.remove(controllerMeta);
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

    /** True when a block found at the place of a bus or hatch can still hold what we put there. */
    static boolean isUsableInput(Role role, Object meta) {
        return meta != null && (role == Role.INPUT_BUS || role == Role.INPUT_HATCH)
            && looksLikeHatch(meta)
            && usable(role, meta, isMe(meta), isVoid(meta), isCraftingInput(meta));
    }

    private static List<List<Object>> readLists(Object meta) {
        List<List<Object>> lists = new ArrayList<List<Object>>(8);
        // MTESteamMultiBlockBase keeps its buses and its steam hatches in lists of its own.
        lists.add(joined(meta, "mInputBusses", "mSteamInputs"));
        lists.add(joined(meta, "mOutputBusses", "mSteamOutputs"));
        lists.add(list(meta, "mInputHatches"));
        lists.add(list(meta, "mOutputHatches"));
        lists.add(joined(meta, "mEnergyHatches", "mExoticEnergyHatches", "mSteamInputFluids"));
        lists.add(list(meta, "mMaintenanceHatches"));
        lists.add(list(meta, "mDataAccessHatches"));
        lists.add(list(meta, "mDualInputHatches"));
        return lists;
    }

    private static List<Object> joined(Object meta, String... names) {
        List<Object> result = new ArrayList<Object>();
        for (String name : names) {
            for (Object each : list(meta, name)) {
                if (!contains(result, each)) {
                    result.add(each);
                }
            }
        }
        return Collections.unmodifiableList(result);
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

    private static final ClassValue<Boolean> MULTIBLOCKS = new ClassValue<Boolean>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            return Boolean.valueOf(
                GregTechRecipes.findField(type, "mMachine") != null
                    && GregTechRecipes.findField(type, "mInputBusses") != null
                    && GregTechRecipes.findField(type, "mOutputBusses") != null
                    && GregTechRecipes.findField(type, "mInputHatches") != null
                    && GregTechRecipes.findField(type, "mOutputHatches") != null);
        }
    };

    static boolean isMultiBlock(Object meta) {
        return meta != null && MULTIBLOCKS.get(meta.getClass())
            .booleanValue();
    }

    static boolean hasField(Object target, String name) {
        return GregTechRecipes.findField(target, name) != null;
    }

    private static final ClassValue<Boolean> HATCHES = new ClassValue<Boolean>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            String name = type.getName()
                .toLowerCase(Locale.ROOT);
            Class<?> current = type;
            while (current != null && current != Object.class) {
                String simple = current.getSimpleName()
                    .toLowerCase(Locale.ROOT);
                if (simple.contains("hatch") || simple.contains("bus")) {
                    return Boolean.TRUE;
                }
                current = current.getSuperclass();
            }
            if (name.contains("hatch") || name.contains("bus") || name.contains("craftinginput")) {
                return Boolean.TRUE;
            }
            return Boolean.valueOf(GregTechRecipes.findField(type, "watchers") != null);
        }
    };

    private static boolean looksLikeHatch(Object meta) {
        return meta != null && HATCHES.get(meta.getClass())
            .booleanValue();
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
            || compact.contains("inputbuscompressed")
            || compact.contains("inputhatchme")
            || compact.contains("hatchinputme")
            || compact.contains("outputbusme")
            || compact.contains("hatchoutputbusme")
            || compact.contains("outputhatchme")
            || compact.contains("hatchoutputme")
            || compact.contains("outputhatchme")
            || compact.contains("mehatch")) {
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
        Object base = GregTechRecipes.invoke(meta, "getBaseMetaTileEntity");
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
        return usableInputBuses;
    }

    public List<Part> usableInputHatches() {
        return usableInputHatches;
    }

    public List<Part> usableOutputBusses() {
        return usableOutputBuses;
    }

    public List<Part> usableOutputHatches() {
        return usableOutputHatches;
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

    public int controllerSlot() {
        return controllerSlot;
    }

    /** Remembered structure for tests and diagnostics: drops every cached structure map. */
    public static void clearCache() {
        BY_CONTROLLER.clear();
        BY_PART.clear();
        UNSTRUCTURED.clear();
        LiveTiles.clearMetaCache();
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
