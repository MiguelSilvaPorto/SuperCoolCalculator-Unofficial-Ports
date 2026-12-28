package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPOutputStream;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;
import net.minecraftforge.oredict.OreDictionary;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import io.github.miguelsilvaporto.sccport.processing.GregTechRecipeReader;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipe;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeCatalog;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeIndex;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeReadResult;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeStats;
import io.github.miguelsilvaporto.sccport.real.PlanChecker;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Review robot for a dedicated GTNH 2.9.3 server. It reads the real recipe maps through this mod,
 * compares them with the pack's own RecipeMap entries, checks the circuit plans with PlanChecker
 * and stops the server with FIM falhas=n. It places nothing in the world and every wait has a
 * fixed time limit.
 */
@Mod(modid = "scc_prova_circuito_real", name = "prova circuito real", version = "1", dependencies = "after:scc_unofficial")
public class ProvaCircuitoReal {

    private static final int MAX_LINE = 400;
    private static final long RECIPE_WAIT_NANOS = 6L * 60L * 1_000_000_000L;
    private static final long HARD_LIMIT_NANOS = 8L * 60L * 1_000_000_000L;
    private static final long MAP_BUDGET_NANOS = 40_000_000L;
    private static final long SAMPLE_BUDGET_NANOS = 20_000_000L;
    private static final long RECORD_BUDGET_NANOS = 25_000_000L;
    private static final long PLAN_TIMEOUT_NANOS = 45_000_000_000L;
    private static final int SAMPLE_SIZE = 300;
    private static final int MAX_MISSING_LINES = 40;

    private static final String[] CIRCUIT_LABELS = new String[] { "Vacuum Tube (ULV)", "NAND Chip (ULV)",
        "Electronic Circuit (LV)", "Microprocessor (LV)", "Good Electronic Circuit (MV)",
        "Good Integrated Circuit (MV)", "Integrated Processor (MV)", "Advanced Circuit (HV)", "Nano Processor (HV)" };
    private static final String[] CIRCUIT_CONSTANTS = new String[] { "Circuit_Parts_Vacuum_Tube", "NandChip",
        "Circuit_Basic", "Circuit_Microprocessor", "Circuit_Good", "Circuit_Integrated_Good", "Circuit_Processor",
        "Circuit_Advanced", "Circuit_Nanoprocessor" };
    private static final String[] CIRCUIT_AGES = new String[] { "ULV", "ULV", "LV", "LV", "MV", "MV", "MV", "HV", "HV" };

    /**
     * Machines a player typically has at each age. The HV player owns the cumulative lists:
     * ULV steam/furnace basics, LV single-block processing and chemistry, MV circuit/engraving/
     * blast machines, and the HV toolbox. Voltages are the ones these circuit recipes need.
     */
    private static final String[] ULV_MACHINES = new String[] { "minecraft:furnace", "gregtech:gt.recipe.macerator",
        "gregtech:gt.recipe.extractor", "gregtech:gt.recipe.hammer", "gregtech:gt.recipe.compressor",
        "gregtech:gt.recipe.alloysmelter" };

    private static final String[] LV_ADDED_MACHINES = new String[] { "gregtech:gt.recipe.fluidsolidifier",
        "gregtech:gt.recipe.wiremill", "gregtech:gt.recipe.metalbender", "gregtech:gt.recipe.lathe",
        "gregtech:gt.recipe.extruder", "gregtech:gt.recipe.cutter", "gregtech:gt.recipe.cuttingsaw",
        "gregtech:gt.recipe.assembler", "gregtech:gt.recipe.chemicalreactor", "gregtech:gt.recipe.mixer",
        "gregtech:gt.recipe.distillery", "gregtech:gt.recipe.fermenter", "gregtech:gt.recipe.brewer",
        "gregtech:gt.recipe.electrolyzer", "gregtech:gt.recipe.fluidextractor", "gregtech:gt.recipe.canner",
        "gregtech:gt.recipe.centrifuge", "gregtech:gt.recipe.chemicalbath", "gregtech:gt.recipe.orewasher",
        "gregtech:gt.recipe.thermalcentrifuge", "gregtech:gt.recipe.polarizer", "gregtech:gt.recipe.fluidheater",
        "gregtech:gt.recipe.packager", "gregtech:gt.recipe.unpackager", "gregtech:gt.recipe.sifter",
        "gregtech:gt.recipe.electromagneticseparator", "gregtech:gt.recipe.autoclave", "gregtech:gt.recipe.press" };

    private static final String[] MV_ADDED_MACHINES = new String[] { "gregtech:gt.recipe.circuitassembler",
        "gregtech:gt.recipe.laserengraver", "gregtech:gt.recipe.blastfurnace", "gregtech:gt.recipe.arcfurnace" };

    private static final String[] HV_ADDED_MACHINES = new String[] { "gregtech:gt.recipe.vacuumfreezer",
        "gregtech:gt.recipe.implosioncompressor" };

    private static final String[] TYPICAL_MACHINES = machinesForAge("HV");

    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<String, Field>();
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<String, Method>();

    private static boolean registered;
    private static boolean active;
    private static int tick;
    private static int phase;
    private static int falhas;
    private static long startNanos;
    private static long lastProgressNanos;
    private static String stopReason;

    private static List<MapInfo> maps = new ArrayList<MapInfo>();
    private static int mapCursor;
    private static List<CircuitTarget> circuits = new ArrayList<CircuitTarget>();
    private static int circuitCursor;
    private static long totalRaw;
    private static long totalModels;

    private static List<RawRef> generalSample = new ArrayList<RawRef>();
    private static List<RawRef> fluidSample = new ArrayList<RawRef>();
    private static List<RawRef> allFluidRefs = new ArrayList<RawRef>();
    private static long sampleSeen;
    private static long fluidSeen;
    private static Random sampleRandom;
    private static int sampleCursor;
    private static int sampleMapCursor;
    private static List<RawRef> sampleToPrint;

    private static Map<ItemKey, Long> rawStock;
    private static FluidStore waterStore;
    private static PlanEnvironment typicalEnvironment;
    private static MachineRecipeSource planSource;
    private static Recording recording;
    private static int recordStep;
    private static long recordStartNanos;
    private static List<String> recordPlanLines = new ArrayList<String>();
    private static int planCursor;
    private static final AtomicReference<PlanOutcome> currentPlan = new AtomicReference<PlanOutcome>();
    private static final java.util.concurrent.atomic.AtomicInteger PLAN_GENERATION = new java.util.concurrent.atomic.AtomicInteger();
    private static long planStartedNanos;
    private static volatile int currentPlanGeneration;
    private static String currentPlanLabel = "";
    private static AtomicBoolean planCancel = new AtomicBoolean(false);

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private static long now() {
        return System.nanoTime();
    }

    private static void diz(String text) {
        String line = text == null ? "" : text;
        if (line.length() > MAX_LINE - 8) {
            line = line.substring(0, MAX_LINE - 11) + "...";
        }
        System.out.println("[PROVA] " + line);
    }

    private static void falhar(String text) {
        falhas++;
        diz("ERRADO " + text);
    }

    private static <T> T fieldGet(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            String key = type.getName() + "#" + name;
            Field field = FIELDS.get(key);
            if (field == null) {
                try {
                    field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    FIELDS.put(key, field);
                } catch (Throwable ignored) {
                    field = null;
                }
            }
            if (field != null) {
                try {
                    @SuppressWarnings("unchecked")
                    T value = (T) field.get(target);
                    return value;
                } catch (Throwable ignored) {
                    return null;
                }
            }
            type = type.getSuperclass();
        }
        return null;
    }

    private static Object invokeNoArgs(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        String key = type.getName() + "#" + name;
        Method method = METHODS.get(key);
        if (method == null) {
            try {
                method = type.getMethod(name);
                method.setAccessible(true);
                METHODS.put(key, method);
            } catch (Throwable ignored) {
                return null;
            }
        }
        try {
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void start() {
        active = true;
        startNanos = now();
        lastProgressNanos = startNanos;
        tick = 0;
        phase = 0;
        falhas = 0;
        stopReason = null;
        maps.clear();
        circuits.clear();
        generalSample.clear();
        fluidSample.clear();
        allFluidRefs.clear();
        sampleToPrint = null;
        sampleSeen = 0L;
        fluidSeen = 0L;
        sampleRandom = new Random(20261228L);
        totalRaw = 0L;
        totalModels = 0L;
        rawStock = null;
        waterStore = null;
        typicalEnvironment = null;
        planSource = null;
        recording = null;
        recordStep = 0;
        recordStartNanos = 0L;
        recordPlanLines = new ArrayList<String>();
        planCursor = 0;
        currentPlan.set(null);
        planCancel = new AtomicBoolean(false);
        currentPlanGeneration = 0;
        currentPlanLabel = "";
        diz("inicio: esperando receitas de mesa (limite 6 min)");
    }

    private static void finish() {
        if (!active) {
            return;
        }
        active = false;
        phase = 8;
        if (recording != null) {
            recording.close();
            try {
                recording.writePlanResults(recordPlanLines);
            } catch (Throwable error) {
                falhar("gravacao planos: " + error.getClass().getSimpleName() + ": " + safeMessage(error));
            }
        }
        diz("FIM falhas=" + falhas + (stopReason == null ? "" : " motivo=" + stopReason));
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server != null) {
                server.initiateShutdown();
            }
        } catch (Throwable ignored) {
            // server already stopping
        }
    }

    private static void failHard(String reason) {
        stopReason = reason;
        falhar(reason);
        finish();
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tick++;
        if (tick < 20) {
            return;
        }
        if (phase == 0 && !active) {
            start();
        }
        if (!active) {
            return;
        }
        try {
            if (now() - startNanos > HARD_LIMIT_NANOS) {
                failHard("limite de 8 minutos excedido");
                return;
            }
            step();
        } catch (Throwable error) {
            failHard("excecao: " + error.getClass().getSimpleName() + ": " + safeMessage(error));
        }
    }

    private static String safeMessage(Throwable error) {
        String message = error == null ? null : error.getMessage();
        if (message == null) {
            return "";
        }
        return message.replace('\n', ' ')
            .replace('\r', ' ');
    }

    private static void step() {
        if (phase == 0) {
            waitRecipes();
        } else if (phase == 1) {
            discoverMaps();
        } else if (phase == 2) {
            readMaps();
        } else if (phase == 3) {
            recordRecipes();
        } else if (phase == 4) {
            checkCircuits();
        } else if (phase == 5) {
            sampleRecipes();
        } else if (phase == 6) {
            startPlans();
        } else if (phase == 7) {
            tickPlans();
        } else {
            finish();
        }
    }

    private static void waitRecipes() {
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null) {
            if (now() - startNanos > RECIPE_WAIT_NANOS) {
                failHard("receitas de mesa nao iniciaram em 6 minutos");
            } else if (now() - lastProgressNanos > 30_000_000_000L) {
                lastProgressNanos = now();
                diz("aguardando RecipePreparer aparecer");
            }
            return;
        }
        RecipePreparer.State state = preparer.getState();
        if (state == RecipePreparer.State.READY) {
            diz("receitas de mesa prontas: relatorio=" + compact(preparer.getReport(), 260));
            phase = 1;
            return;
        }
        if (state == RecipePreparer.State.FAILED) {
            failHard("receitas de mesa falharam: " + compact(preparer.getNotReadyReason(), 300));
            return;
        }
        if (now() - startNanos > RECIPE_WAIT_NANOS) {
            failHard("limite de 6 minutos aguardando receitas de mesa (estado=" + state + ")");
        } else if (now() - lastProgressNanos > 30_000_000_000L) {
            lastProgressNanos = now();
            diz("aguardando receitas de mesa: estado=" + state);
        }
    }

    private static void discoverMaps() {
        Map<String, Object> found = new LinkedHashMap<String, Object>();
        try {
            Class<?> recipeMap = Class.forName("gregtech.api.recipe.RecipeMap");
            Object all = recipeMap.getField("ALL_RECIPE_MAPS")
                .get(null);
            if (all instanceof Map) {
                List<Map.Entry<?, ?>> entries = new ArrayList<Map.Entry<?, ?>>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) all).entrySet()) {
                    entries.add(entry);
                }
                Collections.sort(entries, new java.util.Comparator<Map.Entry<?, ?>>() {

                    @Override
                    public int compare(Map.Entry<?, ?> first, Map.Entry<?, ?> second) {
                        return String.valueOf(first.getKey())
                            .compareTo(String.valueOf(second.getKey()));
                    }
                });
                for (Map.Entry<?, ?> entry : entries) {
                    Object map = entry.getValue();
                    if (map == null) {
                        continue;
                    }
                    String name = mapName(map);
                    String type = name.isEmpty() ? "gregtech:" + entry.getKey() : "gregtech:" + name;
                    if (!found.containsKey(type)) {
                        found.put(type, map);
                    }
                }
            }
        } catch (Throwable ignored) {
            found.clear();
        }
        if (found.isEmpty()) {
            try {
                Class<?> recipeMaps = Class.forName("gregtech.api.recipe.RecipeMaps");
                for (Field field : recipeMaps.getFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (field.getType() == null || !field.getType()
                        .getName()
                        .equals("gregtech.api.recipe.RecipeMap")) {
                        continue;
                    }
                    Object map = field.get(null);
                    if (map == null) {
                        continue;
                    }
                    String name = mapName(map);
                    if (!name.isEmpty()) {
                        found.put("gregtech:" + name, map);
                    }
                }
            } catch (Throwable ignored) {
                found.clear();
            }
        }
        if (found.isEmpty()) {
            failHard("nenhum RecipeMap do GregTech encontrado");
            return;
        }
        for (Map.Entry<String, Object> entry : found.entrySet()) {
            maps.add(new MapInfo(entry.getKey(), entry.getValue()));
        }
        mapCursor = 0;
        diz("mapas encontrados: " + maps.size() + " (GregTech RecipeMap)");
        buildCircuitTargets();
        if (!active) {
            return;
        }
        phase = 2;
    }

    private static String mapName(Object map) {
        Object name = fieldGet(map, "unlocalizedName");
        if (name == null) {
            name = invokeNoArgs(map, "getUnlocalizedName");
        }
        return name == null ? "" : String.valueOf(name);
    }

    private static List<Object> rawRecipes(Object map) {
        Object all = invokeNoArgs(map, "getAllRecipes");
        if (!(all instanceof Collection)) {
            return new ArrayList<Object>();
        }
        return new ArrayList<Object>((Collection<?>) all);
    }

    private static void readMaps() {
        long deadline = now() + MAP_BUDGET_NANOS;
        while (mapCursor < maps.size() && (mapCursor == 0 || now() < deadline)) {
            MapInfo info = maps.get(mapCursor++);
            try {
                info.raw = rawRecipes(info.map);
                MachineRecipeIndex index = MachineRecipeCatalog.indexFor(info.type);
                if (index == null) {
                    index = MachineRecipeIndex.empty();
                }
                info.index = index;
                info.accepted = new boolean[info.raw.size()];
                for (int i = 0; i < index.models()
                    .size(); i++) {
                    int ordinal = index.models()
                        .get(i)
                        .ordinal();
                    if (ordinal >= 0 && ordinal < info.accepted.length) {
                        info.accepted[ordinal] = true;
                    }
                }
                MachineRecipeStats.ListStats stats = MachineRecipeCatalog.listStats(info.type);
                int models = index.models()
                    .size();
                totalRaw += info.raw.size();
                totalModels += models;
                StringBuilder line = new StringBuilder();
                line.append("MAPA ")
                    .append(info.type)
                    .append(" brutas=")
                    .append(info.raw.size())
                    .append(" modelos=")
                    .append(models);
                if (stats != null) {
                    line.append(" itens=")
                        .append(stats.itemRecipes())
                        .append(" fluidos=")
                        .append(stats.fluidOnly())
                        .append(" chance=")
                        .append(stats.chanceOnly())
                        .append(" recusadas=")
                        .append(stats.refusedTotal());
                    String reasons = refusalCounts(stats);
                    if (!reasons.isEmpty()) {
                        line.append(" [")
                            .append(reasons)
                            .append(']');
                    }
                    if (stats.raw() != info.raw.size()) {
                        falhar(
                            "mapa " + info.type + " mudou entre a leitura do robô (" + info.raw.size()
                                + ") e a do mod (" + stats.raw() + ")");
                    }
                }
                diz(line.toString());
                collectCircuitRaw(info);
            } catch (Throwable error) {
                falhar("mapa " + info.type + " falhou: " + error.getClass().getSimpleName() + ": " + safeMessage(error));
            }
        }
        if (mapCursor >= maps.size()) {
            diz(
                "TOTAL mapas=" + maps.size() + " brutas=" + totalRaw + " modelos=" + totalModels + " recusadas="
                    + (totalRaw - totalModels));
            phase = 3;
        }
    }

    private static String refusalCounts(MachineRecipeStats.ListStats stats) {
        StringBuilder result = new StringBuilder();
        for (MachineRecipeStats.Refusal reason : MachineRecipeStats.Refusal.values()) {
            long count = stats.refused(reason);
            if (count <= 0L) {
                continue;
            }
            if (result.length() > 0) {
                result.append(", ");
            }
            result.append(
                reason.name()
                    .toLowerCase(java.util.Locale.ROOT))
                .append('=')
                .append(count);
        }
        return result.toString();
    }

    private static void buildCircuitTargets() {
        circuits.clear();
        Class<?> itemList;
        try {
            itemList = Class.forName("gregtech.api.enums.ItemList");
        } catch (Throwable error) {
            failHard("ItemList do GregTech ausente: " + safeMessage(error));
            return;
        }
        for (int i = 0; i < CIRCUIT_LABELS.length; i++) {
            ItemStack stack = null;
            try {
                Object value = Enum.valueOf(itemList.asSubclass(Enum.class), CIRCUIT_CONSTANTS[i]);
                Method get = itemList.getMethod("get", long.class, Object[].class);
                Object result = get.invoke(value, Long.valueOf(1L), new Object[0]);
                if (result instanceof ItemStack) {
                    stack = (ItemStack) result;
                }
            } catch (Throwable ignored) {
                stack = null;
            }
            if (stack == null || stack.getItem() == null) {
                falhar("circuito nao encontrado no ItemList: " + CIRCUIT_LABELS[i] + " (" + CIRCUIT_CONSTANTS[i] + ")");
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                falhar("circuito sem chave: " + CIRCUIT_LABELS[i]);
                continue;
            }
            circuits.add(new CircuitTarget(CIRCUIT_LABELS[i], CIRCUIT_CONSTANTS[i], stack, key));
        }
        circuitCursor = 0;
        phase = 3;
    }

    private static boolean isUsableRaw(Object recipe) {
        Object fake = fieldGet(recipe, "mFakeRecipe");
        if (Boolean.TRUE.equals(fake)) {
            return false;
        }
        Object enabled = fieldGet(recipe, "mEnabled");
        return !Boolean.FALSE.equals(enabled);
    }

    private static void collectCircuitRaw(MapInfo info) {
        if (circuits.isEmpty()) {
            return;
        }
        for (int i = 0; i < info.raw.size(); i++) {
            Object recipe = info.raw.get(i);
            if (!isUsableRaw(recipe)) {
                continue;
            }
            Object outputs = fieldGet(recipe, "mOutputs");
            if (!(outputs instanceof ItemStack[])) {
                continue;
            }
            ItemStack[] stacks = (ItemStack[]) outputs;
            Object chances = fieldGet(recipe, "mOutputChances");
            for (int o = 0; o < stacks.length; o++) {
                ItemStack stack = stacks[o];
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    continue;
                }
                if (chanceOf(chances, o) < 10000) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                if (key == null) {
                    continue;
                }
                for (CircuitTarget circuit : circuits) {
                    if (circuit.key.equals(key)) {
                        circuit.rawRefs.add(new RawRef(info, i, recipe));
                        break;
                    }
                }
            }
        }
    }

    private static int chanceOf(Object array, int index) {
        if (!(array instanceof int[]) || index < 0 || index >= ((int[]) array).length) {
            return 10000;
        }
        return ((int[]) array)[index];
    }

    private static void checkCircuits() {
        long deadline = now() + MAP_BUDGET_NANOS;
        while (circuitCursor < circuits.size() && (circuitCursor == 0 || now() < deadline)) {
            CircuitTarget circuit = circuits.get(circuitCursor++);
            Set<String> machines = new LinkedHashSet<String>();
            int known = 0;
            List<String> missingLines = new ArrayList<String>();
            for (RawRef ref : circuit.rawRefs) {
                boolean accepted = ref.info.accepted != null && ref.index < ref.info.accepted.length
                    && ref.info.accepted[ref.index];
                if (accepted) {
                    known++;
                    machines.add(shortMachine(ref.info.type));
                } else {
                    String reason = unknownReason(ref);
                    if (missingLines.size() < MAX_MISSING_LINES) {
                        missingLines.add(
                            shortMachine(ref.info.type) + "#" + ref.index + ":" + reason);
                    }
                }
            }
            StringBuilder line = new StringBuilder();
            line.append("CIRCUITO ")
                .append(circuit.label)
                .append(" item=")
                .append(stackId(circuit.stack))
                .append(" brutas=")
                .append(circuit.rawRefs.size())
                .append(" mod=")
                .append(known)
                .append(" maquinas=[")
                .append(limitJoin(machines, 8, 150))
                .append(']');
            diz(line.toString());
            for (String missing : missingLines) {
                falhar("circuito " + circuit.label + " receita do mapa desconhecida pelo mod: " + missing);
            }
            if (circuit.rawRefs.size() > MAX_MISSING_LINES && missingLines.size() >= MAX_MISSING_LINES) {
                diz(
                    "  circuito " + circuit.label + " tem " + (circuit.rawRefs.size() - MAX_MISSING_LINES)
                        + " outras receitas desconhecidas");
            }
        }
        if (circuitCursor >= circuits.size()) {
            phase = 5;
            sampleMapCursor = 0;
            sampleCursor = 0;
        }
    }

    private static String shortMachine(String type) {
        if (type == null) {
            return "?";
        }
        return type.startsWith("gregtech:") ? type.substring("gregtech:".length()) : type;
    }

    private static String stackId(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "nada";
        }
        String registry;
        try {
            registry = Item.itemRegistry.getNameForObject(stack.getItem());
        } catch (Throwable ignored) {
            registry = null;
        }
        return (registry == null ? stack.getItem()
            .getUnlocalizedName() : registry) + "@" + stack.getItemDamage();
    }

    private static String unknownReason(RawRef ref) {
        MachineRecipeReadResult read = GregTechRecipeReader.readRecipes(
            Collections.singletonList(ref.recipe),
            ref.info.type,
            mapName(ref.info.map));
        if (!read.models()
            .isEmpty()) {
            return "nao_indexada";
        }
        MachineRecipeStats.ListStats stats = read.stats();
        if (stats != null) {
            for (MachineRecipeStats.Refusal reason : MachineRecipeStats.Refusal.values()) {
                if (stats.refused(reason) > 0L) {
                    return reason.name()
                        .toLowerCase(java.util.Locale.ROOT);
                }
            }
        }
        return "sem_modelo";
    }

    private static void sampleRecipes() {
        if (sampleToPrint == null) {
            collectSample();
            if (sampleToPrint == null) {
                return;
            }
        }
        long deadline = now() + SAMPLE_BUDGET_NANOS;
        int printed = 0;
        while (sampleCursor < sampleToPrint.size() && (printed == 0 || now() < deadline)) {
            RawRef ref = sampleToPrint.get(sampleCursor++);
            printed++;
            boolean accepted = ref.info.accepted != null && ref.index < ref.info.accepted.length
                && ref.info.accepted[ref.index];
            String state;
            if (accepted) {
                state = "conhecida";
            } else {
                state = "desconhecida motivo=" + unknownReason(ref);
            }
            diz(
                "RECEITA " + sampleCursor + "/" + sampleToPrint.size() + " mapa=" + shortMachine(ref.info.type)
                    + " #" + ref.index + " " + describeRaw(ref.recipe) + " -> " + state);
        }
        if (sampleCursor >= sampleToPrint.size()) {
            diz("AMOSTRA total=" + sampleToPrint.size() + " fluidos_incluidos=" + countFluidIn(sampleToPrint));
            phase = 6;
        }
    }

    private static void collectSample() {
        if (sampleMapCursor < maps.size()) {
            long deadline = now() + SAMPLE_BUDGET_NANOS;
            while (sampleMapCursor < maps.size() && now() < deadline) {
                MapInfo info = maps.get(sampleMapCursor++);
                for (int i = 0; i < info.raw.size(); i++) {
                    Object recipe = info.raw.get(i);
                    RawRef ref = new RawRef(info, i, recipe);
                    sampleSeen++;
                    if (generalSample.size() < SAMPLE_SIZE) {
                        generalSample.add(ref);
                    } else {
                        int pick = sampleRandom.nextInt((int) Math.min(Integer.MAX_VALUE, sampleSeen));
                        if (pick < SAMPLE_SIZE) {
                            generalSample.set(pick, ref);
                        }
                    }
                    if (fluidOnly(recipe)) {
                        fluidSeen++;
                        allFluidRefs.add(ref);
                        if (fluidSample.size() < 30) {
                            fluidSample.add(ref);
                        } else {
                            int pick = sampleRandom.nextInt((int) Math.min(Integer.MAX_VALUE, fluidSeen));
                            if (pick < 30) {
                                fluidSample.set(pick, ref);
                            }
                        }
                    }
                }
            }
            return;
        }
        buildSamplePrint();
    }

    private static boolean fluidOnly(Object recipe) {
        if (validItemOutputs(recipe)) {
            return false;
        }
        Object outputs = fieldGet(recipe, "mFluidOutputs");
        if (!(outputs instanceof FluidStack[])) {
            return false;
        }
        Object chances = fieldGet(recipe, "mFluidOutputChances");
        FluidStack[] fluids = (FluidStack[]) outputs;
        for (int i = 0; i < fluids.length; i++) {
            FluidStack stack = fluids[i];
            if (stack != null && stack.getFluid() != null && stack.amount > 0 && chanceOf(chances, i) > 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean validItemOutputs(Object recipe) {
        Object outputs = fieldGet(recipe, "mOutputs");
        if (!(outputs instanceof ItemStack[])) {
            return false;
        }
        Object chances = fieldGet(recipe, "mOutputChances");
        ItemStack[] stacks = (ItemStack[]) outputs;
        for (int i = 0; i < stacks.length; i++) {
            ItemStack stack = stacks[i];
            if (stack != null && stack.getItem() != null && stack.stackSize > 0 && chanceOf(chances, i) > 0) {
                return true;
            }
        }
        return false;
    }

    private static void buildSamplePrint() {
        List<RawRef> result = new ArrayList<RawRef>(SAMPLE_SIZE);
        IdentityHashMap<Object, Boolean> chosen = new IdentityHashMap<Object, Boolean>();
        Random random = new Random(20261229L);
        List<RawRef> fluid = new ArrayList<RawRef>(allFluidRefs);
        Collections.shuffle(fluid, random);
        int wantFluid = Math.min(30, fluid.size());
        for (int i = 0; i < wantFluid && result.size() < SAMPLE_SIZE; i++) {
            RawRef ref = fluid.get(i);
            if (chosen.put(ref.recipe, Boolean.TRUE) == null) {
                result.add(ref);
            }
        }
        List<RawRef> general = new ArrayList<RawRef>(generalSample);
        Collections.shuffle(general, random);
        for (RawRef ref : general) {
            if (result.size() >= SAMPLE_SIZE) {
                break;
            }
            if (chosen.put(ref.recipe, Boolean.TRUE) == null) {
                result.add(ref);
            }
        }
        for (RawRef ref : fluid) {
            if (result.size() >= SAMPLE_SIZE) {
                break;
            }
            if (chosen.put(ref.recipe, Boolean.TRUE) == null) {
                result.add(ref);
            }
        }
        sampleToPrint = result;
        sampleCursor = 0;
    }

    private static int countFluidIn(List<RawRef> refs) {
        int count = 0;
        for (RawRef ref : refs) {
            if (fluidOnly(ref.recipe)) {
                count++;
            }
        }
        return count;
    }

    private static String describeRaw(Object recipe) {
        StringBuilder builder = new StringBuilder();
        Object inputs = fieldGet(recipe, "mInputs");
        int itemIn = inputs instanceof ItemStack[] ? ((ItemStack[]) inputs).length : 0;
        Object fluidIn = fieldGet(recipe, "mFluidInputs");
        int fluidInCount = fluidIn instanceof FluidStack[] ? ((FluidStack[]) fluidIn).length : 0;
        builder.append("in=")
            .append(itemIn)
            .append("i/")
            .append(fluidInCount)
            .append("f");
        Object outputs = fieldGet(recipe, "mOutputs");
        if (outputs instanceof ItemStack[]) {
            ItemStack[] stacks = (ItemStack[]) outputs;
            int shown = 0;
            for (ItemStack stack : stacks) {
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    continue;
                }
                if (shown++ >= 2) {
                    break;
                }
                builder.append(" out=")
                    .append(stack.stackSize)
                    .append("x")
                    .append(itemName(stack));
            }
        }
        Object fluidOut = fieldGet(recipe, "mFluidOutputs");
        if (fluidOut instanceof FluidStack[]) {
            FluidStack[] stacks = (FluidStack[]) fluidOut;
            int shown = 0;
            for (FluidStack stack : stacks) {
                if (stack == null || stack.getFluid() == null || stack.amount <= 0) {
                    continue;
                }
                if (shown++ >= 1) {
                    break;
                }
                builder.append(" fluido=")
                    .append(stack.amount)
                    .append("mB ")
                    .append(stack.getFluid()
                        .getName());
            }
        }
        return compact(builder.toString(), 170);
    }

    private static String itemName(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "?";
        }
        String name;
        try {
            name = stack.getDisplayName();
        } catch (Throwable ignored) {
            name = null;
        }
        if (name == null || name.trim()
            .isEmpty()) {
            name = stack.getItem()
                .getUnlocalizedName();
        }
        return compact(String.valueOf(name), 60);
    }

    private static String compact(String text, int max) {
        if (text == null) {
            return "";
        }
        String value = text.replace('\n', ' ')
            .replace('\r', ' ');
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 3)) + "...";
    }

    private static String limitJoin(Collection<String> values, int maxCount, int maxChars) {
        StringBuilder builder = new StringBuilder();
        int count = 0;
        for (String value : values) {
            if (count >= maxCount) {
                builder.append(", +")
                    .append(values.size() - maxCount);
                break;
            }
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(value);
            count++;
            if (builder.length() >= maxChars) {
                builder.append("...");
                break;
            }
        }
        return builder.length() <= maxChars ? builder.toString()
            : builder.substring(0, Math.max(0, maxChars - 3)) + "...";
    }

    private static void startPlans() {
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null || preparer.getCache() == null) {
            failHard("receitas de mesa sumiram antes dos planos");
            return;
        }
        if (rawStock == null) {
            rawStock = buildRawStock();
        }
        if (waterStore == null) {
            waterStore = waterStore();
        }
        if (typicalEnvironment == null) {
            typicalEnvironment = buildEnvironment("HV");
        }
        if (planSource == null) {
            planSource = buildPlanSource(preparer.getCache());
        }
        diz("PLANOS estoqueItens=" + rawStock.size() + " maquinas=" + TYPICAL_MACHINES.length + " ambiente=HV");
        planCursor = 0;
        phase = 7;
        nextPlan();
    }

    private static Map<ItemKey, Long> buildRawStock() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        try {
            for (String ore : OreDictionary.getOreNames()) {
                if (!isRawOreName(ore)) {
                    continue;
                }
                List<ItemStack> stacks = OreDictionary.getOres(ore);
                if (stacks == null) {
                    continue;
                }
                for (ItemStack stack : stacks) {
                    addStock(stock, stack);
                }
            }
        } catch (Throwable ignored) {
            // ore dictionary not available; the stock is empty as a player without resources
        }
        // Sticky Resin (needed for the Coated Circuit Board) has no ore or dust source; the
        // pack's guaranteed raw source is a slimeball smelted in the furnace. Everything else
        // is raw ore/dust only (no ingots, gems, planks, logs, crops or processed parts).
        addStock(stock, new ItemStack(Items.slime_ball));
        return stock;
    }

    private static boolean isRawOreName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("ore") || lower.startsWith("raw") || lower.startsWith("dust");
    }

    private static void addStock(Map<ItemKey, Long> stock, ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        ItemStack single = stack.copy();
        single.stackSize = 1;
        ItemKey key = ItemKey.of(single);
        if (key != null) {
            stock.put(key, Long.valueOf(100000L));
        }
    }

    private static FluidStore waterStore() {
        Fluid water = null;
        try {
            water = FluidRegistry.WATER;
            if (water == null) {
                water = FluidRegistry.getFluid("water");
            }
        } catch (Throwable ignored) {
            water = null;
        }
        final FluidKey waterKey = water == null ? null : FluidKey.of(water, null);
        return new FluidStore() {

            private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

            {
                if (waterKey != null) {
                    amounts.put(waterKey, Long.valueOf(1_000_000L));
                }
            }

            @Override
            public long getAmount(FluidKey fluid) {
                Long value = fluid == null ? null : amounts.get(fluid);
                return value == null ? 0L : value.longValue();
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                if (fluid == null || amount <= 0L) {
                    return 0L;
                }
                Long value = amounts.get(fluid);
                if (value == null) {
                    return 0L;
                }
                long taken = Math.min(amount, value.longValue());
                if (!simulate) {
                    amounts.put(fluid, Long.valueOf(value.longValue() - taken));
                }
                return taken;
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                if (fluid == null || amount <= 0L) {
                    return 0L;
                }
                long given = Math.min(amount, 1_000_000L - getAmount(fluid));
                if (!simulate && given > 0L) {
                    amounts.put(fluid, Long.valueOf(getAmount(fluid) + given));
                }
                return given;
            }
        };
    }

    private static String[] machinesForAge(String age) {
        LinkedHashSet<String> machines = new LinkedHashSet<String>();
        Collections.addAll(machines, ULV_MACHINES);
        if ("LV".equals(age) || "MV".equals(age) || "HV".equals(age)) {
            Collections.addAll(machines, LV_ADDED_MACHINES);
        }
        if ("MV".equals(age) || "HV".equals(age)) {
            Collections.addAll(machines, MV_ADDED_MACHINES);
        }
        if ("HV".equals(age)) {
            Collections.addAll(machines, HV_ADDED_MACHINES);
        }
        return machines.toArray(new String[machines.size()]);
    }

    private static long machineVoltage(String machine, String age) {
        if ("gregtech:gt.recipe.circuitassembler".equals(machine)
            || "gregtech:gt.recipe.chemicalreactor".equals(machine)) {
            return 2048L;
        }
        if ("gregtech:gt.recipe.laserengraver".equals(machine)
            || "gregtech:gt.recipe.blastfurnace".equals(machine)) {
            return 128L;
        }
        if ("ULV".equals(age) || "LV".equals(age)) {
            return 32L;
        }
        if ("MV".equals(age)) {
            return 128L;
        }
        return 512L;
    }

    private static PlanEnvironment buildEnvironment(String age) {
        PlanEnvironment.Builder builder = PlanEnvironment.builder()
            .onlyGivenMachines();
        for (String machine : machinesForAge(age)) {
            builder.machine(machine, 1, machineVoltage(machine, age), true);
        }
        return builder.build();
    }

    private static void recordRecipes() {
        try {
            if (recording == null) {
                RecipePreparer preparer = RecipePreparer.current();
                if (preparer == null || preparer.getCache() == null) {
                    failHard("receitas de mesa sumiram antes da gravacao");
                    return;
                }
                if (rawStock == null) {
                    rawStock = buildRawStock();
                }
                if (waterStore == null) {
                    waterStore = waterStore();
                }
                if (typicalEnvironment == null) {
                    typicalEnvironment = buildEnvironment("HV");
                }
                if (planSource == null) {
                    planSource = buildPlanSource(preparer.getCache());
                }
                MinecraftServer server = MinecraftServer.getServer();
                File folder = server == null ? new File("scc-gravacao") : server.getFile("scc-gravacao");
                recording = new Recording(folder, preparer.getCache());
                recordStartNanos = now();
                diz("GRAVACAO inicio pasta=" + folder.getAbsolutePath());
            }
            boolean done = recording.step(now() + RECORD_BUDGET_NANOS);
            if (done) {
                diz(
                    "GRAVACAO pronta tabela=" + recording.tableCount + " modelos=" + recording.modelCount + " itens="
                        + recording.itemCount + " oredict=" + recording.oreCount + " estoque=" + recording.stockCount
                        + " pasta=" + recording.dir.getAbsolutePath());
                phase = 4;
            } else if (now() - recordStartNanos > 20_000_000_000L) {
                recordStartNanos = now();
                diz(
                    "GRAVACAO progresso fase=" + recording.stageName() + " tabela=" + recording.tableCursor + "/"
                        + recording.tableCount + " modelos=" + recording.modelCursor + "/" + recording.modelCount
                        + " itens=" + recording.itemCursor + "/" + recording.itemRows.size() + " oredict="
                        + recording.oreCursor + "/" + recording.oreCount);
            }
        } catch (Throwable error) {
            failHard("gravacao: " + error.getClass().getSimpleName() + ": " + safeMessage(error));
        }
    }

    private static MachineRecipeSource buildPlanSource(RecipeSource table) {
        List<MachineRecipe> models = new ArrayList<MachineRecipe>();
        for (String machine : TYPICAL_MACHINES) {
            models.addAll(machineModelsFor(machine));
        }
        MachineRecipeIndex merged = MachineRecipeIndex.ofModels(models);
        return new MachineRecipeSource(table, merged);
    }

    /**
     * All machine recipes of one machine type as models. Most readers already produce compact
     * {@link MachineRecipe} models. The furnace and AE2 inscriber indexes contain CraftRecipe
     * views instead (their readers return TaughtRecipes), so convert those views to the same
     * model shape; otherwise the robot would plan without furnace recipes and the recording
     * could not repeat its plans.
     */
    private static List<MachineRecipe> machineModelsFor(String machineType) {
        MachineRecipeIndex index = MachineRecipeCatalog.indexFor(machineType);
        if (index == null) {
            return Collections.emptyList();
        }
        List<MachineRecipe> models = index.models();
        if (!models.isEmpty()) {
            return models;
        }
        List<CraftRecipe> recipes = index.allRecipes();
        List<MachineRecipe> converted = new ArrayList<MachineRecipe>(recipes.size());
        int ordinal = 0;
        for (CraftRecipe recipe : recipes) {
            MachineRecipe model = modelFromCraft(machineType, ordinal, recipe);
            if (model != null) {
                converted.add(model);
                ordinal++;
            }
        }
        return converted;
    }

    private static MachineRecipe modelFromCraft(String machineType, int ordinal, CraftRecipe recipe) {
        if (recipe == null || !recipe.isMachineRecipe()) {
            return null;
        }
        List<MachineRecipe.ItemInput> itemInputs = new ArrayList<MachineRecipe.ItemInput>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            MachineRecipe.ItemInput input = itemInputForIngredient(ingredient, false);
            if (input != null) {
                itemInputs.add(input);
            }
        }
        for (Ingredient tool : recipe.getTools()) {
            MachineRecipe.ItemInput input = itemInputForIngredient(tool, true);
            if (input != null) {
                itemInputs.add(input);
            }
        }
        ItemStack circuit = recipe.getCircuit();
        ItemKey circuitKey = circuit == null ? null : ItemKey.of(circuit);
        if (circuitKey != null) {
            boolean present = false;
            for (MachineRecipe.ItemInput input : itemInputs) {
                if (!input.tool()) {
                    continue;
                }
                for (int i = 0; i < input.choiceCount(); i++) {
                    if (circuitKey.equals(input.item(i))) {
                        present = true;
                        break;
                    }
                }
                if (present) {
                    break;
                }
            }
            if (!present) {
                itemInputs.add(
                    new MachineRecipe.ItemInput(
                        new ItemKey[] { circuitKey },
                        new int[] { 1 },
                        true,
                        -1));
            }
        }
        List<MachineRecipe.FluidInput> fluidInputs = new ArrayList<MachineRecipe.FluidInput>();
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidInputs()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue()
                .longValue() <= 0L) {
                continue;
            }
            int amount = (int) Math.min(Integer.MAX_VALUE, entry.getValue()
                .longValue());
            fluidInputs.add(new MachineRecipe.FluidInput(new FluidKey[] { entry.getKey() }, new int[] { amount }, -1));
        }
        List<MachineRecipe.ItemOutput> itemOutputs = new ArrayList<MachineRecipe.ItemOutput>();
        ItemStack primary = recipe.getOutput();
        if (primary != null && primary.getItem() != null && primary.stackSize > 0) {
            ItemKey primaryKey = ItemKey.of(primary);
            if (primaryKey != null) {
                itemOutputs.add(new MachineRecipe.ItemOutput(primaryKey, primary.stackSize, 10000));
            }
        }
        for (CraftRecipe.ItemOutput extra : recipe.getChanceOutputs()) {
            if (extra == null || extra.getItem() == null || extra.getCount() <= 0 || extra.getChance() <= 0) {
                continue;
            }
            itemOutputs.add(
                new MachineRecipe.ItemOutput(
                    extra.getItem(),
                    extra.getCount(),
                    Math.min(10000, extra.getChance())));
        }
        List<MachineRecipe.FluidOutput> fluidOutputs = new ArrayList<MachineRecipe.FluidOutput>();
        LinkedHashSet<FluidKey> seenFluids = new LinkedHashSet<FluidKey>();
        for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
            if (output == null || output.getFluid() == null || output.getAmount() <= 0L || output.getChance() <= 0) {
                continue;
            }
            seenFluids.add(output.getFluid());
            fluidOutputs.add(
                new MachineRecipe.FluidOutput(
                    output.getFluid(),
                    (int) Math.min(Integer.MAX_VALUE, output.getAmount()),
                    Math.min(10000, output.getChance())));
        }
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidOutputs()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue()
                .longValue() <= 0L || seenFluids.contains(entry.getKey())) {
                continue;
            }
            seenFluids.add(entry.getKey());
            fluidOutputs.add(
                new MachineRecipe.FluidOutput(
                    entry.getKey(),
                    (int) Math.min(Integer.MAX_VALUE, entry.getValue()
                        .longValue()),
                    10000));
        }
        ItemKey special = recipe.getSpecialItem() == null ? null : ItemKey.of(recipe.getSpecialItem());
        return new MachineRecipe(
            machineType,
            machineType,
            ordinal,
            itemInputs.toArray(new MachineRecipe.ItemInput[itemInputs.size()]),
            fluidInputs.toArray(new MachineRecipe.FluidInput[fluidInputs.size()]),
            itemOutputs.toArray(new MachineRecipe.ItemOutput[itemOutputs.size()]),
            fluidOutputs.toArray(new MachineRecipe.FluidOutput[fluidOutputs.size()]),
            false,
            recipe.getGtDuration(),
            recipe.getGtEut(),
            0,
            special);
    }

    private static MachineRecipe.ItemInput itemInputForIngredient(Ingredient ingredient, boolean tool) {
        if (ingredient == null || ingredient.getAccepted()
            .isEmpty()) {
            return null;
        }
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (ItemStack stack : ingredient.getAccepted()) {
            if (stack == null || stack.getItem() == null) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            if (key != null && !keys.contains(key)) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            return null;
        }
        int[] counts = new int[keys.size()];
        Arrays.fill(counts, 1);
        return new MachineRecipe.ItemInput(keys.toArray(new ItemKey[keys.size()]), counts, tool, -1);
    }

    private static void tickPlans() {
        PlanOutcome outcome = currentPlan.getAndSet(null);
        if (outcome != null) {
            diz(outcome.line);
            if (outcome.record != null) {
                recordPlanLines.add(outcome.record);
            }
            if (outcome.failure != null) {
                falhar(outcome.failure);
            }
            nextPlan();
            return;
        }
        if (currentPlan.get() == null && planStartedNanos > 0L) {
            if (now() - planStartedNanos > PLAN_TIMEOUT_NANOS) {
                planCancel.set(true);
                diz("PLANO " + currentPlanLabel + " tempo_limite=45s (cancelado)");
                falhar("plano do circuito " + currentPlanLabel + " excedeu 45s");
                nextPlan();
            }
        }
    }

    private static void nextPlan() {
        planStartedNanos = 0L;
        if (planCursor >= circuits.size()) {
            diz("PLANOS terminados");
            phase = 8;
            return;
        }
        final CircuitTarget circuit = circuits.get(planCursor++);
        final long started = now();
        final int generation = PLAN_GENERATION.incrementAndGet();
        currentPlanGeneration = generation;
        currentPlanLabel = circuit.label;
        planStartedNanos = started;
        planCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = planCancel;
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(rawStock);
        final Map<ItemKey, Long> seeds = new LinkedHashMap<ItemKey, Long>(rawStock);
        final Set<String> freeCircuits = new LinkedHashSet<String>(Arrays.asList(TYPICAL_MACHINES));
        final FluidStore plannerWater = waterStore();
        final BooleanSupplier cancel = new BooleanSupplier() {

            @Override
            public boolean getAsBoolean() {
                return cancelFlag.get() || now() - started > PLAN_TIMEOUT_NANOS;
            }
        };
        Thread worker = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    CraftPlan plan = CraftPlanner.plan(
                        circuit.stack.copy(),
                        1L,
                        stock,
                        planSource,
                        plannerWater,
                        FluidOption.AUTO,
                        Collections.<ItemKey>emptyList(),
                        seeds,
                        Collections.<ItemKey>emptySet(),
                        freeCircuits,
                        RecipeChoices.NONE,
                        typicalEnvironment,
                        cancel);
                    if (cancelFlag.get() || generation != currentPlanGeneration) {
                        return;
                    }
                    long elapsed = now() - started;
                    String checker = "nao";
                    if (plan.isPossible()) {
                        String problem = PlanChecker.check(
                            plan,
                            1L,
                            rawStock,
                            waterStore(),
                            typicalEnvironment);
                        checker = problem == null ? "ok" : "erro:" + problem;
                    }
                    String line = describePlan(circuit, plan, elapsed, checker);
                    if (!cancelFlag.get() && generation == currentPlanGeneration) {
                        String failure = null;
                        if (!plan.isPossible()) {
                            failure = "plano " + circuit.label + " impossivel: faltam itens=["
                                + describeMissingItems(plan.getMissingItems()) + "] fluidos=["
                                + describeMissingFluids(plan.getMissingFluids()) + "]";
                        } else if (!"ok".equals(checker)) {
                            failure = "plan checker: " + checker;
                        }
                        currentPlan.set(new PlanOutcome(line, failure, describePlanRecord(circuit, plan)));
                    }
                } catch (Throwable error) {
                    if (!cancelFlag.get() && generation == currentPlanGeneration) {
                        currentPlan.set(
                            new PlanOutcome(
                                "PLANO " + circuit.label + " erro=" + error.getClass().getSimpleName() + ": "
                                    + compact(safeMessage(error), 240),
                                "plano " + circuit.label + " falhou: " + error.getClass().getSimpleName(),
                                null));
                    }
                }
            }
        }, "scc-prova-plano");
        worker.setDaemon(true);
        worker.start();
    }

    private static String describePlan(CircuitTarget circuit, CraftPlan plan, long elapsed, String checker) {
        StringBuilder builder = new StringBuilder();
        builder.append("PLANO ")
            .append(circuit.label)
            .append(" possivel=")
            .append(plan.isPossible())
            .append(" ms=")
            .append(String.format(java.util.Locale.ROOT, "%.1f", elapsed / 1_000_000.0D))
            .append(" passos=")
            .append(plan.getSteps()
                .size())
            .append(" ferramentas=[");
        List<String> tools = new ArrayList<String>();
        for (ToolDetail detail : plan.getToolDetails()) {
            String made = detail.getToolsCrafted() > 0L ? "feita" : "estoque";
            tools.add(itemName(detail.getTool()
                .toStack(1)) + "(" + made + ")");
        }
        builder.append(limitJoin(tools, 8, 150))
            .append("] faltamItens=[")
            .append(describeMissingItems(plan.getMissingItems()))
            .append("] faltamFluidos=[")
            .append(describeMissingFluids(plan.getMissingFluids()))
            .append("] checker=")
            .append(compact(checker, 120));
        return builder.toString();
    }

    private static String describeMissingItems(Map<ItemKey, Long> missing) {
        List<String> values = new ArrayList<String>();
        for (Map.Entry<ItemKey, Long> entry : missing.entrySet()) {
            values.add(
                entry.getValue() + "x " + itemName(entry.getKey()
                    .toStack(1)));
        }
        return limitJoin(values, 8, 140);
    }

    private static String describeMissingFluids(Map<FluidKey, Long> missing) {
        List<String> values = new ArrayList<String>();
        for (Map.Entry<FluidKey, Long> entry : missing.entrySet()) {
            values.add(entry.getValue() + "mB " + entry.getKey()
                .getName());
        }
        return limitJoin(values, 6, 120);
    }

    private static String describePlanRecord(CircuitTarget circuit, CraftPlan plan) {
        StringBuilder builder = new StringBuilder();
        builder.append("resultado\t")
            .append(cleanText(circuit.label))
            .append("\tpossivel\t")
            .append(plan.isPossible() ? 1 : 0)
            .append("\tpassos\t")
            .append(plan.getSteps()
                .size())
            .append('\n');
        List<CraftStep> steps = plan.getSteps();
        for (int i = 0; i < steps.size(); i++) {
            CraftStep step = steps.get(i);
            CraftRecipe recipe = step.getRecipe();
            ItemStack output = recipe.getOutput();
            int outputNumber = output == null ? -1 : recording.numberIfPresent(output);
            String machine = recipe.isMachineRecipe() ? recipe.getMachineType() : "mesa";
            builder.append("passo\t")
                .append(cleanText(circuit.label))
                .append('\t')
                .append(i)
                .append('\t')
                .append(step.getTimes())
                .append('\t')
                .append(outputNumber)
                .append('\t')
                .append(recipe.getOutputCount())
                .append('\t')
                .append(cleanText(machine == null ? "" : machine))
                .append('\t')
                .append(cleanText(recipe.getId() == null ? "" : recipe.getId()))
                .append('\n');
        }
        return builder.toString();
    }

    private static String cleanText(String text) {
        return text == null ? "" : text.replace('\t', ' ')
            .replace('\n', ' ')
            .replace('\r', ' ');
    }

    /**
     * Writes everything the tests need into {@code scc-gravacao}: table recipes as the mod has
     * them, every machine recipe model, the item table with container/fluid behaviour, the ore
     * dictionary, the raw stock and the machine environment. Work is split into short server-tick
     * slices so the server is never held for a whole recording.
     */
    private static final class Recording {

        final File dir;
        final RecipeSource tableSource;
        final Map<ItemKey, Integer> nums = new LinkedHashMap<ItemKey, Integer>();
        final List<String> itemRows = new ArrayList<String>();
        final List<CraftRecipe> tableRecipes = new ArrayList<CraftRecipe>();
        final List<MachineRecipe> models = new ArrayList<MachineRecipe>();
        final String[] oreNames;
        final List<ItemKey> tableOutputs;
        final List<String> modelSourceTypes = new ArrayList<String>();
        final List<Map.Entry<ItemKey, Long>> stockEntries;
        final Map<String, List<MachineRecipe>> modelsByType = new LinkedHashMap<String, List<MachineRecipe>>();
        final Set<String> loadedModelTypes = new LinkedHashSet<String>();
        final Set<CraftRecipe> seenTable = Collections.newSetFromMap(new IdentityHashMap<CraftRecipe, Boolean>());
        int tableCount;
        int modelCount;
        final int oreCount;
        final int stockCount;
        int itemCount;
        int stage;
        int tableOutputCursor;
        int tableCursor;
        int modelSourceCursor;
        List<MachineRecipe> currentModelSource;
        String currentModelSourceType;
        int currentModelSourceOffset;
        int modelCursor;
        int oreCursor;
        int stockCursor;
        int itemCursor;
        BufferedWriter stockWriter;
        final BufferedWriter tableWriter;
        final BufferedWriter modelWriter;
        final BufferedWriter oreWriter;
        final BufferedWriter itemWriter;

        Recording(File dir, RecipeSource tableSource) throws IOException {
            this.dir = dir;
            this.tableSource = tableSource;
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("nao foi possivel criar " + dir.getAbsolutePath());
            }
            File oldPlans = new File(dir, "planos.tsv");
            if (oldPlans.exists()) {
                oldPlans.delete();
            }
            writeSmallFile(new File(dir, "formato.tsv"), "versao\t2\n");

            List<ItemKey> outputs = tableSource.outputKeys() == null ? Collections.<ItemKey>emptyList()
                : new ArrayList<ItemKey>(tableSource.outputKeys());
            this.tableOutputs = outputs;
            for (MapInfo info : maps) {
                if (info.index != null && info.type != null && !info.type.isEmpty()) {
                    modelSourceTypes.add(info.type);
                }
            }
            for (String type : MachineRecipeCatalog.knownListNames()) {
                if (type != null && !type.isEmpty()) {
                    modelSourceTypes.add(type);
                }
            }
            String[] extra = new String[] { "minecraft:furnace", "ae2:inscriber", "enderio:alloy_smelter",
                "enderio:sag_mill", "enderio:vat", "railcraft:coke_oven", "railcraft:blast_furnace" };
            for (String type : extra) {
                modelSourceTypes.add(type);
            }
            this.stockEntries = new ArrayList<Map.Entry<ItemKey, Long>>(rawStock.entrySet());
            this.stockCount = stockEntries.size();

            StringBuilder machinesText = new StringBuilder();
            for (String age : new String[] { "ULV", "LV", "MV", "HV" }) {
                for (String machine : machinesForAge(age)) {
                    machinesText.append(age)
                        .append('\t')
                        .append(machine)
                        .append('\t')
                        .append(machineVoltage(machine, age))
                        .append("\t1\n");
                }
            }
            writeSmallFile(new File(dir, "maquinas.tsv"), machinesText.toString());

            StringBuilder circuitsText = new StringBuilder();
            for (int i = 0; i < circuits.size(); i++) {
                CircuitTarget circuit = circuits.get(i);
                String tier = i < CIRCUIT_AGES.length ? CIRCUIT_AGES[i] : "HV";
                circuitsText.append("circuito\t")
                    .append(cleanText(circuit.label))
                    .append('\t')
                    .append(num(circuit.stack))
                    .append("\t1\tHV\t")
                    .append(tier)
                    .append('\n');
            }
            writeSmallFile(new File(dir, "circuitos.tsv"), circuitsText.toString());

            String[] names = OreDictionary.getOreNames();
            names = names == null ? new String[0] : names.clone();
            Arrays.sort(names);
            this.oreNames = names;
            this.oreCount = names.length;

            this.tableWriter = openWriter(new File(dir, "receitas.tsv.gz"), true);
            this.modelWriter = openWriter(new File(dir, "modelos.tsv.gz"), true);
            this.oreWriter = openWriter(new File(dir, "oredict.tsv"), false);
            this.itemWriter = openWriter(new File(dir, "itens.tsv"), false);
        }

        String stageName() {
            if (stage == 0) {
                return "tabela-coleta";
            }
            if (stage == 1) {
                return "tabela";
            }
            if (stage == 2) {
                return "modelos-coleta";
            }
            if (stage == 3) {
                return "modelos";
            }
            if (stage == 4) {
                return "oredict";
            }
            if (stage == 5) {
                return "estoque";
            }
            if (stage == 6) {
                return "itens";
            }
            return "fim";
        }

        boolean step(long deadline) throws IOException {
            if (stage == 0) {
                int progressed = 0;
                while (tableOutputCursor < tableOutputs.size() && (progressed == 0 || now() < deadline)) {
                    ItemKey key = tableOutputs.get(tableOutputCursor++);
                    List<CraftRecipe> recipes = tableSource.recipesFor(key);
                    if (recipes != null) {
                        for (CraftRecipe recipe : recipes) {
                            if (recipe != null && !recipe.isMachineRecipe() && seenTable.add(recipe)) {
                                tableRecipes.add(recipe);
                            }
                        }
                    }
                    progressed++;
                }
                if (tableOutputCursor >= tableOutputs.size()) {
                    tableCount = tableRecipes.size();
                    tableOutputs.clear();
                    seenTable.clear();
                    tableCursor = 0;
                    stage = 1;
                }
                return false;
            }
            if (stage == 1) {
                int wrote = 0;
                while (tableCursor < tableCount && (wrote == 0 || now() < deadline)) {
                    writeTable(tableRecipes.get(tableCursor++));
                    wrote++;
                }
                if (tableCursor >= tableCount) {
                    tableRecipes.clear();
                    stage = 2;
                }
                return false;
            }
            if (stage == 2) {
                int progressed = 0;
                while (now() < deadline || progressed == 0) {
                    if (currentModelSource != null) {
                        while (currentModelSourceOffset < currentModelSource.size()
                            && (progressed == 0 || now() < deadline)) {
                            MachineRecipe model = currentModelSource.get(currentModelSourceOffset++);
                            if (model != null) {
                                String actualType = model.machineType();
                                List<MachineRecipe> bucket = modelsByType.get(actualType);
                                if (bucket == null) {
                                    bucket = new ArrayList<MachineRecipe>();
                                    modelsByType.put(actualType, bucket);
                                }
                                bucket.add(model);
                                loadedModelTypes.add(actualType);
                            }
                            progressed++;
                        }
                        if (currentModelSourceOffset >= currentModelSource.size()) {
                            if (currentModelSourceType != null) {
                                loadedModelTypes.add(currentModelSourceType);
                            }
                            currentModelSource = null;
                            currentModelSourceType = null;
                            currentModelSourceOffset = 0;
                        }
                        if (progressed > 0 && now() >= deadline) {
                            break;
                        }
                        if (currentModelSource != null) {
                            continue;
                        }
                    }
                    boolean found = false;
                    while (modelSourceCursor < modelSourceTypes.size()) {
                        String type = modelSourceTypes.get(modelSourceCursor++);
                        if (type == null || loadedModelTypes.contains(type)) {
                            continue;
                        }
                        currentModelSourceType = type;
                        currentModelSource = machineModelsFor(type);
                        currentModelSourceOffset = 0;
                        found = true;
                        break;
                    }
                    if (!found) {
                        break;
                    }
                    if (progressed == 0 && now() >= deadline) {
                        continue;
                    }
                }
                if (currentModelSource == null && modelSourceCursor >= modelSourceTypes.size()) {
                    LinkedHashSet<String> orderedTypes = new LinkedHashSet<String>(Arrays.asList(TYPICAL_MACHINES));
                    orderedTypes.addAll(modelsByType.keySet());
                    models.clear();
                    for (String type : orderedTypes) {
                        List<MachineRecipe> list = modelsByType.get(type);
                        if (list != null) {
                            models.addAll(list);
                        }
                    }
                    modelsByType.clear();
                    modelCount = models.size();
                    modelCursor = 0;
                    stage = 3;
                }
                return false;
            }
            if (stage == 3) {
                int wrote = 0;
                while (modelCursor < modelCount && (wrote == 0 || now() < deadline)) {
                    writeModel(models.get(modelCursor++));
                    wrote++;
                }
                if (modelCursor >= modelCount) {
                    models.clear();
                    stage = 4;
                }
                return false;
            }
            if (stage == 4) {
                int wrote = 0;
                while (oreCursor < oreCount && (wrote == 0 || now() < deadline)) {
                    writeOre(oreNames[oreCursor++]);
                    wrote++;
                }
                if (oreCursor >= oreCount) {
                    stage = 5;
                }
                return false;
            }
            if (stage == 5) {
                if (stockWriter == null) {
                    stockWriter = openWriter(new File(dir, "estoque.tsv"), false);
                }
                int wrote = 0;
                while (stockCursor < stockEntries.size() && (wrote == 0 || now() < deadline)) {
                    Map.Entry<ItemKey, Long> entry = stockEntries.get(stockCursor++);
                    stockWriter.write(
                        num(entry.getKey()
                            .toStack(1)) + "\t" + entry.getValue() + "\n");
                    wrote++;
                }
                if (stockCursor >= stockEntries.size()) {
                    closeQuietly(stockWriter);
                    stockWriter = null;
                    stage = 6;
                }
                return false;
            }
            if (stage == 6) {
                int wrote = 0;
                while (itemCursor < itemRows.size() && (wrote == 0 || now() < deadline)) {
                    itemWriter.write(itemRows.get(itemCursor++));
                    itemWriter.write('\n');
                    wrote++;
                }
                if (itemCursor >= itemRows.size()) {
                    this.itemCount = itemRows.size();
                    stage = 7;
                }
                return false;
            }
            closeQuietly(tableWriter);
            closeQuietly(modelWriter);
            closeQuietly(oreWriter);
            closeQuietly(itemWriter);
            stage = 8;
            return true;
        }

        void close() {
            closeQuietly(tableWriter);
            closeQuietly(modelWriter);
            closeQuietly(oreWriter);
            closeQuietly(itemWriter);
            closeQuietly(stockWriter);
            stockWriter = null;
        }

        void writePlanResults(List<String> lines) throws IOException {
            StringBuilder builder = new StringBuilder();
            if (lines != null) {
                for (String line : lines) {
                    if (line == null) {
                        continue;
                    }
                    builder.append(line);
                    if (!line.endsWith("\n")) {
                        builder.append('\n');
                    }
                }
            }
            writeSmallFile(new File(dir, "planos.tsv"), builder.toString());
        }

        int numberIfPresent(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return -1;
            }
            try {
                ItemStack single = stack.copy();
                single.stackSize = 1;
                Integer value = nums.get(ItemKey.of(single));
                return value == null ? -1 : value.intValue();
            } catch (Throwable ignored) {
                return -1;
            }
        }

        int num(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                throw new IllegalArgumentException("item vazio na gravacao");
            }
            ItemStack single = stack.copy();
            single.stackSize = 1;
            ItemKey key = ItemKey.of(single);
            if (key == null) {
                throw new IllegalArgumentException("item sem chave: " + stackId(stack));
            }
            Integer existing = nums.get(key);
            if (existing != null) {
                return existing.intValue();
            }
            int number = nums.size();
            nums.put(key, Integer.valueOf(number));
            itemRows.add(null);
            itemRows.set(number, captureItem(number, single));
            return number;
        }

        private String captureItem(int number, ItemStack stack) {
            String registry = registryName(stack);
            String nbt = stack.stackTagCompound == null ? "null" : cleanText(String.valueOf(stack.stackTagCompound));
            String name;
            try {
                name = cleanText(String.valueOf(stack.getDisplayName()));
            } catch (Throwable ignored) {
                name = "?";
            }
            int maxDamage = 0;
            boolean damageable = false;
            int maxStack = 64;
            try {
                maxDamage = stack.getMaxDamage();
                damageable = stack.isItemStackDamageable();
                maxStack = Math.max(1, stack.getMaxStackSize());
            } catch (Throwable ignored) {
                // keep defaults
            }
            boolean hasContainer = false;
            String containerSpec = "";
            try {
                hasContainer = stack.getItem()
                    .hasContainerItem(stack);
                if (hasContainer) {
                    ItemStack result = stack.getItem()
                        .getContainerItem(stack.copy());
                    if (result != null && result.getItem() != null) {
                        containerSpec = registryName(result) + "/" + result.getItemDamage() + " "
                            + (result.stackTagCompound == null ? "null"
                                : cleanText(String.valueOf(result.stackTagCompound)));
                    }
                }
            } catch (Throwable ignored) {
                // no container callback
            }
            boolean ifluid = false;
            int capacity = 0;
            try {
                ifluid = stack.getItem() instanceof IFluidContainerItem;
                if (ifluid) {
                    capacity = ((IFluidContainerItem) stack.getItem()).getCapacity(stack.copy());
                }
            } catch (Throwable ignored) {
                // no fluid interface
            }
            String fluidSpec = "-";
            try {
                FluidContainerInfo info = FluidContainerInfo.of(stack);
                if (info != null && info.getFluid() != null && info.getAmount() > 0L) {
                    ItemStack empty = info.getEmptyContainer();
                    int emptyNumber = empty == null || empty.getItem() == null ? -1 : num(empty);
                    fluidSpec = cleanText(info.getFluid()
                        .getName()) + "*" + info.getAmount() + "*" + emptyNumber + "*"
                        + (info.recipeReturnsEmpty() ? 1 : 0);
                }
            } catch (Throwable ignored) {
                // not a filled fluid container
            }
            StringBuilder builder = new StringBuilder(192);
            builder.append(number)
                .append('\t')
                .append(registry)
                .append('\t')
                .append(stack.getItemDamage())
                .append('\t')
                .append(nbt)
                .append('\t')
                .append(name)
                .append('\t')
                .append(maxDamage)
                .append('/')
                .append(damageable)
                .append('/')
                .append(maxStack)
                .append('\t')
                .append(containerSpec)
                .append('\t')
                .append(stack.getItem()
                    .getClass()
                    .getName())
                .append('\t')
                .append(ifluid ? 1 : 0)
                .append('\t')
                .append(capacity)
                .append('\t')
                .append(fluidSpec)
                .append('\t')
                .append(hasContainer ? 1 : 0);
            return builder.toString();
        }

        private static String registryName(ItemStack stack) {
            try {
                Object name = Item.itemRegistry.getNameForObject(stack.getItem());
                return name == null ? stack.getItem()
                    .getClass()
                    .getName() : cleanText(String.valueOf(name));
            } catch (Throwable ignored) {
                return stack.getItem()
                    .getClass()
                    .getName();
            }
        }

        private void writeTable(CraftRecipe recipe) throws IOException {
            StringBuilder builder = new StringBuilder(256);
            builder.append("mesa\t")
                .append(num(recipe.getOutput()))
                .append('*')
                .append(recipe.getOutputCount())
                .append('\t');
            appendIngredients(builder, recipe.getIngredients());
            builder.append('\t');
            appendIngredients(builder, recipe.getTools());
            builder.append('\t');
            appendFluids(builder, recipe.getFluidInputs());
            builder.append('\t');
            appendFluids(builder, recipe.getFluidOutputs());
            builder.append('\t')
                .append(cleanText(recipe.getId() == null ? "" : recipe.getId()))
                .append('\t');
            boolean first = true;
            for (ItemStack leftover : recipe.getLeftovers()) {
                if (leftover == null || leftover.getItem() == null) {
                    continue;
                }
                if (!first) {
                    builder.append(';');
                }
                first = false;
                builder.append(num(leftover))
                    .append('*')
                    .append(leftover.stackSize);
            }
            builder.append('\n');
            tableWriter.write(builder.toString());
        }

        private void appendIngredients(StringBuilder builder, List<Ingredient> ingredients) {
            boolean firstSlot = true;
            for (Ingredient ingredient : ingredients) {
                if (!firstSlot) {
                    builder.append(';');
                }
                firstSlot = false;
                boolean firstChoice = true;
                for (ItemStack stack : ingredient.getAccepted()) {
                    if (stack == null || stack.getItem() == null) {
                        continue;
                    }
                    if (!firstChoice) {
                        builder.append('|');
                    }
                    firstChoice = false;
                    builder.append(num(stack))
                        .append('*')
                        .append(stack.stackSize);
                }
            }
        }

        private static void appendFluids(StringBuilder builder, Map<FluidKey, Long> fluids) {
            boolean first = true;
            for (Map.Entry<FluidKey, Long> entry : fluids.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                if (!first) {
                    builder.append(';');
                }
                first = false;
                builder.append(cleanText(entry.getKey()
                    .getName()))
                    .append('*')
                    .append(entry.getValue());
            }
        }

        private void writeModel(MachineRecipe model) throws IOException {
            StringBuilder builder = new StringBuilder(256);
            builder.append(cleanText(model.machineType()))
                .append('\t')
                .append(cleanText(model.mapName()))
                .append('\t')
                .append(model.ordinal())
                .append('\t')
                .append(model.hidden() ? 1 : 0)
                .append('\t')
                .append(model.duration())
                .append('\t')
                .append(model.euT())
                .append('\t')
                .append(model.specialValue())
                .append('\t');
            if (model.specialItem() == null) {
                builder.append('-');
            } else {
                builder.append(num(model.specialItem()
                    .toStack(1)));
            }
            builder.append('\t');
            boolean first = true;
            for (int i = 0; i < model.itemOutputCount(); i++) {
                MachineRecipe.ItemOutput output = model.itemOutput(i);
                if (!first) {
                    builder.append(';');
                }
                first = false;
                builder.append(num(output.item()
                    .toStack(1)))
                    .append('*')
                    .append(output.count())
                    .append('*')
                    .append(output.chance());
            }
            builder.append('\t');
            first = true;
            for (int i = 0; i < model.fluidOutputCount(); i++) {
                MachineRecipe.FluidOutput output = model.fluidOutput(i);
                if (!first) {
                    builder.append(';');
                }
                first = false;
                builder.append(cleanText(output.fluid()
                    .getName()))
                    .append('*')
                    .append(output.amount())
                    .append('*')
                    .append(output.chance());
            }
            builder.append('\t');
            first = true;
            for (int i = 0; i < model.itemInputCount(); i++) {
                MachineRecipe.ItemInput input = model.itemInput(i);
                if (!first) {
                    builder.append(';');
                }
                first = false;
                builder.append(input.tool() ? 'T' : 'I')
                    .append(':')
                    .append(input.slot())
                    .append(':');
                for (int j = 0; j < input.choiceCount(); j++) {
                    if (j > 0) {
                        builder.append('|');
                    }
                    builder.append(num(input.item(j)
                        .toStack(1)))
                        .append('*')
                        .append(input.count(j));
                }
            }
            builder.append('\t');
            first = true;
            for (int i = 0; i < model.fluidInputCount(); i++) {
                MachineRecipe.FluidInput input = model.fluidInput(i);
                if (!first) {
                    builder.append(';');
                }
                first = false;
                builder.append(input.slot())
                    .append(':');
                for (int j = 0; j < input.choiceCount(); j++) {
                    if (j > 0) {
                        builder.append('|');
                    }
                    builder.append(cleanText(input.fluid(j)
                        .getName()))
                        .append('*')
                        .append(input.amount(j));
                }
            }
            builder.append('\n');
            modelWriter.write(builder.toString());
        }

        private void writeOre(String name) throws IOException {
            StringBuilder builder = new StringBuilder(name);
            builder.append('\t');
            boolean first = true;
            List<ItemStack> stacks = OreDictionary.getOres(name);
            if (stacks != null) {
                for (ItemStack stack : stacks) {
                    if (stack == null || stack.getItem() == null) {
                        continue;
                    }
                    if (!first) {
                        builder.append(';');
                    }
                    first = false;
                    builder.append(num(stack))
                        .append('*')
                        .append(stack.stackSize);
                }
            }
            builder.append('\n');
            oreWriter.write(builder.toString());
        }

        private static void closeQuietly(BufferedWriter writer) {
            if (writer == null) {
                return;
            }
            try {
                writer.close();
            } catch (IOException ignored) {
                // server shutting down
            }
        }
    }

    private static BufferedWriter openWriter(File file, boolean gzip) throws IOException {
        java.io.OutputStream out = new FileOutputStream(file);
        if (gzip) {
            out = new GZIPOutputStream(out, 1 << 16);
        }
        return new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 1 << 16);
    }

    private static void writeSmallFile(File file, String text) throws IOException {
        BufferedWriter writer = openWriter(file, false);
        try {
            writer.write(text);
        } finally {
            writer.close();
        }
    }

    private static final class MapInfo {

        final String type;
        final Object map;
        List<Object> raw = new ArrayList<Object>();
        MachineRecipeIndex index = MachineRecipeIndex.empty();
        boolean[] accepted = new boolean[0];

        MapInfo(String type, Object map) {
            this.type = type;
            this.map = map;
        }
    }

    private static final class RawRef {

        final MapInfo info;
        final int index;
        final Object recipe;

        RawRef(MapInfo info, int index, Object recipe) {
            this.info = info;
            this.index = index;
            this.recipe = recipe;
        }
    }

    private static final class CircuitTarget {

        final String label;
        final String constant;
        final ItemStack stack;
        final ItemKey key;
        final List<RawRef> rawRefs = new ArrayList<RawRef>();

        CircuitTarget(String label, String constant, ItemStack stack, ItemKey key) {
            this.label = label;
            this.constant = constant;
            this.stack = stack;
            this.key = key;
        }
    }

    private static final class PlanOutcome {

        final String line;
        final String failure;
        final String record;

        PlanOutcome(String line, String failure, String record) {
            this.line = line;
            this.failure = failure;
            this.record = record;
        }
    }
}
