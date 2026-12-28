package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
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
    private static final long PLAN_TIMEOUT_NANOS = 45_000_000_000L;
    private static final int SAMPLE_SIZE = 300;
    private static final int MAX_MISSING_LINES = 40;

    private static final String[] CIRCUIT_LABELS = new String[] { "Vacuum Tube (ULV)", "NAND Chip (ULV)",
        "Electronic Circuit (LV)", "Microprocessor (LV)", "Good Electronic Circuit (MV)",
        "Good Integrated Circuit (MV)", "Integrated Processor (MV)", "Advanced Circuit (HV)", "Nano Processor (HV)" };
    private static final String[] CIRCUIT_CONSTANTS = new String[] { "Circuit_Parts_Vacuum_Tube", "NandChip",
        "Circuit_Basic", "Circuit_Microprocessor", "Circuit_Good", "Circuit_Integrated_Good", "Circuit_Processor",
        "Circuit_Advanced", "Circuit_Nanoprocessor" };

    private static final String[] TYPICAL_MACHINES = new String[] { "gregtech:gt.recipe.assembler",
        "gregtech:gt.recipe.circuitassembler", "gregtech:gt.recipe.cuttingsaw", "gregtech:gt.recipe.cutter",
        "gregtech:gt.recipe.laserengraver", "gregtech:gt.recipe.metalbender", "gregtech:gt.recipe.wiremill",
        "gregtech:gt.recipe.lathe", "gregtech:gt.recipe.extruder", "gregtech:gt.recipe.compressor",
        "gregtech:gt.recipe.macerator", "gregtech:gt.recipe.chemicalreactor", "gregtech:gt.recipe.fluidsolidifier",
        "gregtech:gt.recipe.alloysmelter", "gregtech:gt.recipe.extractor", "gregtech:gt.recipe.blastfurnace",
        "gregtech:gt.recipe.furnace", "gregtech:gt.recipe.hammer" };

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
        phase = 7;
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
            checkCircuits();
        } else if (phase == 4) {
            sampleRecipes();
        } else if (phase == 5) {
            startPlans();
        } else if (phase == 6) {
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
            phase = 4;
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
            phase = 5;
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
        rawStock = buildRawStock();
        waterStore = waterStore();
        typicalEnvironment = buildEnvironment();
        planSource = buildPlanSource(preparer.getCache());
        diz("PLANOS estoqueItens=" + rawStock.size() + " maquinas=" + TYPICAL_MACHINES.length);
        planCursor = 0;
        phase = 6;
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
            // ore dictionary not available: the registry pass below still adds what it sees
        }
        addStock(stock, new ItemStack(Items.diamond));
        addStock(stock, new ItemStack(Items.emerald));
        addStock(stock, new ItemStack(Items.redstone));
        addStock(stock, new ItemStack(Items.coal));
        addStock(stock, new ItemStack(Items.clay_ball));
        addStock(stock, new ItemStack(Items.flint));
        addStock(stock, new ItemStack(Items.slime_ball));
        addStock(stock, new ItemStack(Blocks.sand));
        addStock(stock, new ItemStack(Blocks.gravel));
        addStock(stock, new ItemStack(Blocks.cobblestone));
        addStock(stock, new ItemStack(Blocks.log));
        addStock(stock, new ItemStack(Blocks.log2));
        addStock(stock, new ItemStack(Blocks.obsidian));
        try {
            for (Object object : Item.itemRegistry) {
                if (!(object instanceof Item)) {
                    continue;
                }
                Item item = (Item) object;
                ItemStack stack = new ItemStack(item, 1, 0);
                if (isRawStack(stack)) {
                    addStock(stock, stack);
                }
            }
        } catch (Throwable ignored) {
            // keep the ore-dictionary stock
        }
        return stock;
    }

    private static boolean isRawOreName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("craftinglens")) {
            return true;
        }
        return lower.startsWith("ingot") || lower.startsWith("dust") || lower.startsWith("ore")
            || lower.startsWith("raw") || lower.startsWith("gem") || lower.startsWith("log")
            || lower.startsWith("nugget") || lower.startsWith("crop") || lower.startsWith("sand")
            || lower.startsWith("gravel") || lower.startsWith("cobblestone") || lower.startsWith("stone");
    }

    private static boolean isRawStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        String name;
        try {
            name = stack.getDisplayName();
        } catch (Throwable ignored) {
            name = null;
        }
        if (name == null) {
            name = "";
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("sticky resin") || lower.contains("raw carbon") || lower.contains("carbon fibre")
            || lower.contains("silicon solar grade") || lower.contains("gallium")
            || lower.contains("soldering alloy") || lower.contains("polyethylene") || lower.contains("epoxid")
            || lower.contains("silicone rubber") || lower.contains("lens")) {
            return true;
        }
        if (lower.startsWith("small pile") || lower.startsWith("tiny pile")) {
            return false;
        }
        return lower.endsWith("ingot") || lower.endsWith("dust") || lower.endsWith("ore")
            || lower.endsWith("wood") || lower.endsWith("sand") || lower.endsWith("gravel")
            || lower.endsWith("cobblestone") || lower.endsWith("diamond") || lower.endsWith("emerald")
            || lower.endsWith("redstone");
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

    private static PlanEnvironment buildEnvironment() {
        PlanEnvironment.Builder builder = PlanEnvironment.builder()
            .onlyGivenMachines();
        for (String machine : TYPICAL_MACHINES) {
            long voltage = 512L;
            if ("gregtech:gt.recipe.circuitassembler".equals(machine)
                || "gregtech:gt.recipe.chemicalreactor".equals(machine)) {
                voltage = 2048L;
            } else if ("gregtech:gt.recipe.laserengraver".equals(machine)
                || "gregtech:gt.recipe.blastfurnace".equals(machine)) {
                    voltage = 128L;
                }
            builder.machine(machine, 1, voltage, true);
        }
        return builder.build();
    }

    private static MachineRecipeSource buildPlanSource(RecipeSource table) {
        List<MachineRecipe> models = new ArrayList<MachineRecipe>();
        for (String machine : TYPICAL_MACHINES) {
            MachineRecipeIndex index = MachineRecipeCatalog.indexFor(machine);
            if (index != null) {
                models.addAll(index.models());
            }
        }
        MachineRecipeIndex merged = MachineRecipeIndex.ofModels(models);
        return new MachineRecipeSource(table, merged);
    }

    private static void tickPlans() {
        PlanOutcome outcome = currentPlan.getAndSet(null);
        if (outcome != null) {
            diz(outcome.line);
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
            phase = 7;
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
                        currentPlan.set(
                            new PlanOutcome(
                                line,
                                plan.isPossible() && !"ok".equals(checker) ? "plan checker: " + checker : null));
                    }
                } catch (Throwable error) {
                    if (!cancelFlag.get() && generation == currentPlanGeneration) {
                        currentPlan.set(
                            new PlanOutcome(
                                "PLANO " + circuit.label + " erro=" + error.getClass().getSimpleName() + ": "
                                    + compact(safeMessage(error), 240),
                                "plano " + circuit.label + " falhou: " + error.getClass().getSimpleName()));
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

        PlanOutcome(String line, String failure) {
            this.line = line;
            this.failure = failure;
        }
    }
}
