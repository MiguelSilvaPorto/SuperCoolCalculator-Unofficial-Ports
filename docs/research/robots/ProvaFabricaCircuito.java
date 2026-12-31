package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;
import net.minecraftforge.oredict.OreDictionary;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.ReachabilitySource;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeGraph;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.craft.ToolDetail;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.EuMachine;
import io.github.miguelsilvaporto.sccport.processing.GregTechMultiTarget;
import io.github.miguelsilvaporto.sccport.processing.GregTechRecipeReader;
import io.github.miguelsilvaporto.sccport.processing.GregTechRecipes;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipe;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeCatalog;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeIndex;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeReadResult;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipes;
import io.github.miguelsilvaporto.sccport.processing.MachineTarget;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.TileEntityEnergyVault;
import io.github.miguelsilvaporto.sccport.vault.TileEntityFluidVault;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;

/**
 * Review robot for a dedicated GTNH server: builds a real factory on a flat working area with
 * controller, power, chests, tanks, Calculation Crafter and Processing Calculators in front of
 * real GregTech machines chosen by the plan itself (single blocks, electric blast furnace and
 * vacuum freezer), orders Vacuum Tube, Integrated Logic Circuit (Electronic Circuit LV) and
 * Good Electronic Circuit through ProcessingOrders.start, follows every step, dumps the whole
 * state after 60 s without movement, counts items and fluids against the recipe deltas
 * (allowing chance extras only inside their chance bounds), checks that every machine is empty
 * and stops the server with CERTO/ERRADO and FIM falhas=n. Never run in normal play; every
 * risky reflection call is caught and named in the log.
 */
@Mod(modid = "scc_prova_fabrica", name = "SCC Prova Fabrica", version = "1", dependencies = "after:scc_unofficial;after:gregtech")
public class ProvaFabricaCircuito {

    private static final int MAX_LINE = 400;
    /**
     * Stage selector. 1 = EBF structure check, 2 = freezer structure check,
     * 3+ = cumulative machine chain from the reference circuit plan (each stage adds one machine
     * step boundary; stock is raw only, so previous outputs must be produced by proven machines).
     * Stage 999 = full factory (all three circuits).
     */
    private static final int STAGE = 3;
    private static final String STAGE_REFERENCE = "Circuit_Basic";

    private static final int BASE_Y = 10;
    private static final int CHAO = BASE_Y - 3;
    private static final int Z_MACHINE = 0;
    private static final int Z_CALC = 1;
    private static final int Z_CABLE = 2;
    private static final int START_X = 14;
    private static final long RECIPE_WAIT_NANOS = 6L * 60L * 1_000_000_000L;
    private static final long PLAN_TIMEOUT_NANOS = 300L * 1_000_000_000L;
    private static final long HARD_LIMIT_NANOS = (STAGE == 999 ? 28L : 12L) * 60L * 1_000_000_000L;
    private static final long STALL_TICKS = 20L * 60L;
    private static final long CANCEL_WAIT_TICKS = 20L * 30L;
    private static final long THIRD_ORDER_RESERVE_NANOS = 90L * 1_000_000_000L;
    private static final int MAX_HEAT = 13701;
    private static final int[] VOLTAGES = new int[] { 32, 128, 512, 2048 };
    private static final String[] TIERS = new String[] { "LV", "MV", "HV", "EV" };
    private static final Object FAILED = new Object();

    private static final String[] TYPICAL_TYPES = new String[] { "minecraft:furnace",
        "gregtech:gt.recipe.macerator", "gregtech:gt.recipe.extractor", "gregtech:gt.recipe.hammer",
        "gregtech:gt.recipe.compressor", "gregtech:gt.recipe.alloysmelter", "gregtech:gt.recipe.fluidsolidifier",
        "gregtech:gt.recipe.wiremill", "gregtech:gt.recipe.metalbender", "gregtech:gt.recipe.lathe",
        "gregtech:gt.recipe.extruder", "gregtech:gt.recipe.cuttingsaw",
        "gregtech:gt.recipe.assembler", "gregtech:gt.recipe.chemicalreactor", "gregtech:gt.recipe.mixer",
        "gregtech:gt.recipe.distillery", "gregtech:gt.recipe.fermenter", "gregtech:gt.recipe.brewer",
        "gregtech:gt.recipe.electrolyzer", "gregtech:gt.recipe.fluidextractor", "gregtech:gt.recipe.canner",
        "gregtech:gt.recipe.centrifuge", "gregtech:gt.recipe.chemicalbath", "gregtech:gt.recipe.orewasher",
        "gregtech:gt.recipe.thermalcentrifuge", "gregtech:gt.recipe.polarizer", "gregtech:gt.recipe.fluidheater",
        "gregtech:gt.recipe.packager", "gregtech:gt.recipe.unpackager", "gregtech:gt.recipe.sifter",
        "gregtech:gt.recipe.electromagneticseparator", "gregtech:gt.recipe.autoclave", "gregtech:gt.recipe.press",
        "gregtech:gt.recipe.circuitassembler", "gregtech:gt.recipe.laserengraver",
        "gregtech:gt.recipe.blastfurnace", "gregtech:gt.recipe.arcfurnace", "gregtech:gt.recipe.vacuumfreezer" };

    private static final Map<String, String> MACHINE_SUFFIX = new LinkedHashMap<String, String>();
    private static final Map<String, Field> FIELDS = new LinkedHashMap<String, Field>();
    private static final Map<String, Method> METHODS = new LinkedHashMap<String, Method>();

    static {
        MACHINE_SUFFIX.put("alloysmelter", "AlloySmelter");
        MACHINE_SUFFIX.put("arcfurnace", "ArcFurnace");
        MACHINE_SUFFIX.put("assembler", "Assembler");
        MACHINE_SUFFIX.put("autoclave", "Autoclave");
        MACHINE_SUFFIX.put("metalbender", "Bender");
        MACHINE_SUFFIX.put("brewer", "Brewery");
        MACHINE_SUFFIX.put("canner", "Canner");
        MACHINE_SUFFIX.put("centrifuge", "Centrifuge");
        MACHINE_SUFFIX.put("chemicalbath", "ChemicalBath");
        MACHINE_SUFFIX.put("chemicalreactor", "ChemicalReactor");
        MACHINE_SUFFIX.put("circuitassembler", "CircuitAssembler");
        MACHINE_SUFFIX.put("compressor", "Compressor");
        MACHINE_SUFFIX.put("cutter", "Cutter");
        MACHINE_SUFFIX.put("cuttingsaw", "Cutter");
        MACHINE_SUFFIX.put("distillery", "Distillery");
        MACHINE_SUFFIX.put("electrolyzer", "Electrolyzer");
        MACHINE_SUFFIX.put("electromagneticseparator", "ElectromagneticSeparator");
        MACHINE_SUFFIX.put("extractor", "Extractor");
        MACHINE_SUFFIX.put("extruder", "Extruder");
        MACHINE_SUFFIX.put("fermenter", "Fermenter");
        MACHINE_SUFFIX.put("fluidextractor", "FluidExtractor");
        MACHINE_SUFFIX.put("fluidsolidifier", "FluidSolidifier");
        MACHINE_SUFFIX.put("fluidcanner", "FluidCanner");
        MACHINE_SUFFIX.put("fluidheater", "FluidHeater");
        MACHINE_SUFFIX.put("hammer", "Hammer");
        MACHINE_SUFFIX.put("laserengraver", "LaserEngraver");
        MACHINE_SUFFIX.put("lathe", "Lathe");
        MACHINE_SUFFIX.put("macerator", "Macerator");
        MACHINE_SUFFIX.put("mixer", "Mixer");
        MACHINE_SUFFIX.put("orewasher", "OreWasher");
        MACHINE_SUFFIX.put("packager", "Boxinator");
        MACHINE_SUFFIX.put("polarizer", "Polarizer");
        MACHINE_SUFFIX.put("plasmaarcfurnace", "PlasmaArcFurnace");
        MACHINE_SUFFIX.put("press", "Press");
        MACHINE_SUFFIX.put("sifter", "Sifter");
        MACHINE_SUFFIX.put("thermalcentrifuge", "ThermalCentrifuge");
        MACHINE_SUFFIX.put("unpackager", "Unboxinator");
        MACHINE_SUFFIX.put("wiremill", "Wiremill");
    }

    private static boolean registered;
    private static boolean active;
    private static final long[] state = new long[1];
    private static int tick;
    private static int phase;
    private static int falhas;
    private static long startNanos;
    private static String stopReason;
    private static boolean shutdownRequested;

    private static WorldServer world;
    private static EntityPlayer fakePlayer;
    private static MinecraftServer server;
    private static int anchorX;
    private static int anchorY;
    private static int anchorZ;
    private static int chestAX;
    private static int chestAY;
    private static int chestAZ;
    private static int chestBX;
    private static int chestBY;
    private static int chestBZ;
    private static final List<int[]> tanks = new ArrayList<int[]>();
    private static final List<int[]> powerTargets = new ArrayList<int[]>();
    private static final List<PendingStructure> pendingStructures = new ArrayList<PendingStructure>();
    private static boolean generatorLogged;
    private static boolean powerDebugLogged;
    private static Boolean structureOk;
    private static String structureLast = "";
    private static boolean stageReported;

    private static RecipePreparer preparer;
    private static Map<ItemKey, Long> rawStock;
    private static Map<String, Object> gtMaps = new LinkedHashMap<String, Object>();
    private static List<String> supportedTypes = new ArrayList<String>();
    private static PlanEnvironment planEnvironment;
    private static List<MachineSpec> machineSpecs = new ArrayList<MachineSpec>();
    private static List<PlanTask> tasks = new ArrayList<PlanTask>();
    private static int taskCursor;
    private static PlanTask currentTask;
    private static int orderStartedTick;
    private static long orderStartedNanos;
    private static StageDef activeStage;
    private static List<String> stageMachines = new ArrayList<String>();
    private static long stageTicks;

    private static volatile boolean planningDone;
    private static volatile boolean planningCancel;
    private static volatile PlanResult planningResult;
    private static long planningStartedNanos;
    private static long phaseStartedNanos;
    private static int settleTicks;

    private static Map<ItemKey, Long> initialItems = new LinkedHashMap<ItemKey, Long>();
    private static Map<FluidKey, Long> initialFluids = new LinkedHashMap<FluidKey, Long>();
    private static final Set<ItemKey> completedTargets = new LinkedHashSet<ItemKey>();
    private static final Map<ItemKey, Long> expectedItems = new LinkedHashMap<ItemKey, Long>();
    private static final Map<ItemKey, Long> chanceItems = new LinkedHashMap<ItemKey, Long>();
    private static final Map<FluidKey, Long> expectedFluids = new LinkedHashMap<FluidKey, Long>();
    private static final Map<FluidKey, Long> chanceFluids = new LinkedHashMap<FluidKey, Long>();
    private static int finalStep;
    private static int finalTicks;
    private static boolean activityWarned;

    private static final class PlanResult {

        final List<PlanTask> tasks = new ArrayList<PlanTask>();
        final List<String> lines = new ArrayList<String>();
        String error;
    }

    private static final class PlanTask {

        String label;
        String constant;
        ItemStack target;
        ItemKey key;
        String stateText = "nao iniciado";
        CraftPlan plan;
        boolean ordered;
        boolean finished;
        boolean skipped;
        ProcessingOrderJob job;
        int lastStep = -1;
        String lastWorkSignature = "";
        String lastJobState = "";
        String lastPrintedLine = "";
        long lastMoveTick;
        long cancelRequestedTick = -1L;
        final Map<String, Integer> progressHigh = new LinkedHashMap<String, Integer>();
    }

    private static final class PendingStructure {

        final TileEntity controller;
        final String what;
        final int cx;
        final int cy;
        final int cz;
        int tries;
        long nextTick;

        PendingStructure(TileEntity controller, String what, int cx, int cy, int cz) {
            this.controller = controller;
            this.what = what;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
        }
    }

    private static final class MachineSpec {

        final String type;
        final String suffix;
        final int tier;
        final int x;

        MachineSpec(String type, String suffix, int tier, int x) {
            this.type = type;
            this.suffix = suffix;
            this.tier = tier;
            this.x = x;
        }
    }

    private static final class StageDef {

        final int number;
        final String name;
        final String structureType; // non-null for structure-only stage
        final String targetConstant;
        final String targetLabel;
        final int amount;
        final List<String> allowedTypes; // null means "all types needed by selected plan"

        StageDef(int number, String name, String structureType, String targetConstant, String targetLabel,
            int amount, List<String> allowedTypes) {
            this.number = number;
            this.name = name;
            this.structureType = structureType;
            this.targetConstant = targetConstant;
            this.targetLabel = targetLabel;
            this.amount = amount;
            this.allowedTypes = allowedTypes;
        }

        boolean isStructureOnly() {
            return structureType != null;
        }
    }

    private static final class CompositeSource implements ReachabilitySource {

        private final RecipeSource base;
        private final List<MachineRecipeIndex> parts = new ArrayList<MachineRecipeIndex>();
        private RecipeGraph graph;

        CompositeSource(RecipeSource base, List<MachineRecipeIndex> parts) {
            this.base = base;
            if (parts != null) {
                this.parts.addAll(parts);
            }
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            if (base != null) {
                result.addAll(base.recipesFor(output));
            }
            for (MachineRecipeIndex part : parts) {
                result.addAll(part.recipesFor(output));
            }
            return result;
        }

        @Override
        public List<CraftRecipe> recipesForFluid(FluidKey fluid) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            if (base != null) {
                result.addAll(base.recipesForFluid(fluid));
            }
            for (MachineRecipeIndex part : parts) {
                result.addAll(part.recipesForFluid(fluid));
            }
            return result;
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            if (base != null && base.isReady()) {
                result.addAll(base.recipesMatchingOutput(pattern));
            }
            for (MachineRecipeIndex part : parts) {
                result.addAll(part.recipesMatchingOutput(pattern));
            }
            return result;
        }

        @Override
        public Set<ItemKey> outputKeys() {
            Set<ItemKey> result = new LinkedHashSet<ItemKey>();
            if (base != null && base.isReady()) {
                result.addAll(base.outputKeys());
            }
            for (MachineRecipeIndex part : parts) {
                result.addAll(part.outputKeys());
            }
            return result;
        }

        @Override
        public Set<FluidKey> fluidOutputKeys() {
            Set<FluidKey> result = new LinkedHashSet<FluidKey>();
            if (base != null && base.isReady()) {
                result.addAll(base.fluidOutputKeys());
            }
            for (MachineRecipeIndex part : parts) {
                result.addAll(part.fluidOutputKeys());
            }
            return result;
        }

        @Override
        public boolean isReady() {
            return base != null && base.isReady();
        }

        @Override
        public String getNotReadyReason() {
            return base == null ? "sem receitas de mesa" : base.getNotReadyReason();
        }

        @Override
        public RecipeSource content() {
            return this;
        }

        @Override
        public RecipeGraph recipeGraph() {
            if (graph == null) {
                synchronized (this) {
                    if (graph == null) {
                        List<CraftRecipe> all = new ArrayList<CraftRecipe>();
                        if (base != null && base.isReady()) {
                            for (ItemKey key : base.outputKeys()) {
                                all.addAll(base.recipesFor(key));
                            }
                        }
                        for (MachineRecipeIndex part : parts) {
                            all.addAll(part.allRecipes());
                        }
                        graph = RecipeGraph.of(all);
                    }
                }
            }
            return graph;
        }
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        start();
    }

    private static long now() {
        return System.nanoTime();
    }

    private static String shortText(String text) {
        String line = text == null ? "" : text;
        if (line.length() > MAX_LINE - 8) {
            line = line.substring(0, MAX_LINE - 11) + "...";
        }
        return line;
    }

    private static void diz(String text) {
        System.out.println("[PROVA] " + shortText(text));
    }

    private static void falhar(String text) {
        falhas++;
        diz("ERRADO " + text);
    }

    private static void callFail(String name, Throwable error) {
        String message = error == null ? "falha" : error.getClass()
            .getSimpleName()
            + (error.getMessage() == null ? "" : ": " + error.getMessage());
        diz("FALHA " + name + ": " + message);
    }

    private static Object callNamed(String context, Object target, String name, Object... args) {
        if (target == null) {
            diz("FALHA chamada " + context + "." + name + ": alvo nulo");
            return FAILED;
        }
        int count = args == null ? 0 : args.length;
        Class<?> type = target.getClass();
        String key = type.getName() + "#" + name + "/" + count;
        Method method = METHODS.get(key);
        if (method == null) {
            try {
                Method found = null;
                for (Method candidate : type.getMethods()) {
                    if (!candidate.getName()
                        .equals(name) || candidate.getParameterTypes().length != count) {
                        continue;
                    }
                    Class<?>[] params = candidate.getParameterTypes();
                    boolean compatible = true;
                    for (int i = 0; i < count; i++) {
                        Object arg = args[i];
                        Class<?> param = params[i];
                        if (arg == null) {
                            if (param.isPrimitive()) {
                                compatible = false;
                                break;
                            }
                        } else if (!param.isInstance(arg) && !wrapper(param)
                            .isInstance(arg)) {
                            compatible = false;
                            break;
                        }
                    }
                    if (compatible) {
                        found = candidate;
                        break;
                    }
                }
                if (found == null) {
                    diz("FALHA chamada " + context + "." + name + ": metodo nao encontrado em " + type.getName());
                    return FAILED;
                }
                method = found;
                method.setAccessible(true);
                METHODS.put(key, method);
            } catch (Throwable error) {
                callFail("busca " + context + "." + name, error);
                return FAILED;
            }
        }
        try {
            return method.invoke(target, args);
        } catch (Throwable error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            callFail("chamada " + context + "." + name, cause);
            return FAILED;
        }
    }

    private static Class<?> wrapper(Class<?> primitive) {
        if (primitive == Boolean.TYPE) {
            return Boolean.class;
        }
        if (primitive == Integer.TYPE) {
            return Integer.class;
        }
        if (primitive == Long.TYPE) {
            return Long.class;
        }
        if (primitive == Double.TYPE) {
            return Double.class;
        }
        if (primitive == Float.TYPE) {
            return Float.class;
        }
        if (primitive == Short.TYPE) {
            return Short.class;
        }
        if (primitive == Byte.TYPE) {
            return Byte.class;
        }
        if (primitive == Character.TYPE) {
            return Character.class;
        }
        return primitive;
    }

    private static Object fieldNamed(String context, Object target, String name) {
        if (target == null) {
            diz("FALHA campo " + context + "." + name + ": alvo nulo");
            return FAILED;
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
                } catch (NoSuchFieldException ignored) {
                    field = null;
                } catch (Throwable error) {
                    callFail("campo " + context + "." + name, error);
                    return FAILED;
                }
            }
            if (field != null) {
                try {
                    return field.get(target);
                } catch (Throwable error) {
                    callFail("leitura " + context + "." + name, error);
                    return FAILED;
                }
            }
            type = type.getSuperclass();
        }
        diz("FALHA campo " + context + "." + name + ": nao encontrado em " + target.getClass().getName());
        return FAILED;
    }

    private static boolean setField(String context, Object target, String name, Object value) {
        if (target == null) {
            diz("FALHA escrita " + context + "." + name + ": alvo nulo");
            return false;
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
                } catch (NoSuchFieldException ignored) {
                    field = null;
                } catch (Throwable error) {
                    callFail("campo " + context + "." + name, error);
                    return false;
                }
            }
            if (field != null) {
                try {
                    Object boxed = value;
                    if (value == null) {
                        boxed = null;
                    } else {
                        Class<?> fieldType = field.getType();
                        if (fieldType.isPrimitive()) {
                            Class<?> wrapper = wrapper(fieldType);
                            if (wrapper != fieldType && wrapper.isInstance(value)) {
                                boxed = value;
                            } else if (fieldType == Byte.TYPE && value instanceof Number) {
                                boxed = Byte.valueOf(((Number) value).byteValue());
                            } else if (fieldType == Integer.TYPE && value instanceof Number) {
                                boxed = Integer.valueOf(((Number) value).intValue());
                            } else if (fieldType == Short.TYPE && value instanceof Number) {
                                boxed = Short.valueOf(((Number) value).shortValue());
                            } else if (fieldType == Long.TYPE && value instanceof Number) {
                                boxed = Long.valueOf(((Number) value).longValue());
                            } else if (fieldType == Boolean.TYPE && value instanceof Boolean) {
                                boxed = value;
                            }
                        }
                    }
                    field.set(target, boxed);
                    return true;
                } catch (Throwable error) {
                    callFail("escrita " + context + "." + name, error);
                    return false;
                }
            }
            type = type.getSuperclass();
        }
        diz("FALHA escrita " + context + "." + name + ": nao encontrado em " + target.getClass().getName());
        return false;
    }

    private static ItemStack gt(String name, boolean quiet) {
        try {
            Class<?> itemList = Class.forName("gregtech.api.enums.ItemList");
            Object entry = itemList.getField(name)
                .get(null);
            if (entry == null) {
                return null;
            }
            Object set = callNamed("ItemList." + name, entry, "hasBeenSet");
            if (set == FAILED) {
                return null;
            }
            if (!Boolean.TRUE.equals(set)) {
                if (!quiet) {
                    diz("AVISO ItemList." + name + " nao definido");
                }
                return null;
            }
            Object stack = callNamed("ItemList." + name, entry, "get", Long.valueOf(1L), new Object[0]);
            return stack instanceof ItemStack ? ((ItemStack) stack).copy() : null;
        } catch (Throwable error) {
            callFail("ItemList." + name + (quiet ? " (opcional)" : ""), error);
            return null;
        }
    }

    private static ItemStack requireGt(String name) {
        ItemStack stack = gt(name, false);
        if (stack == null) {
            falhar("item GregTech ausente: " + name);
        }
        return stack;
    }

    private static ItemStack coilStack() {
        String[] names = new String[] { "Casing_Coil_Eternal", "Casing_Coil_CosmicNeutronium", "Casing_Coil_Infinity",
            "Casing_Coil_Hypogen", "Casing_Coil_AwakenedDraconium", "Casing_Coil_Superconductor",
            "Casing_Coil_ElectrumFlux", "Casing_Coil_NaquadahAlloy", "Casing_Coil_TungstenSteel", "Casing_Coil_HSSS",
            "Casing_Coil_HSSG", "Casing_Coil_Naquadah", "Casing_Coil_Trinium", "Casing_Coil_Nichrome",
            "Casing_Coil_Kanthal", "Casing_Coil_Cupronickel" };
        for (String name : names) {
            ItemStack stack = gt(name, true);
            if (stack != null) {
                if (!"Casing_Coil_Eternal".equals(name)) {
                    diz("AVISO bobina usada " + name + " (Eternal indisponivel); receitas quentes podem ser recusadas");
                }
                return stack;
            }
        }
        falhar("nenhuma bobina GregTech encontrada no ItemList");
        return null;
    }

    private static void setFrontFacing(Object tile, ForgeDirection direction) {
        Object result = callNamed("frente", tile, "setFrontFacing", direction);
        if (result == FAILED) {
            falhar("nao consegui definir a frente da maquina em " + direction);
        }
    }

    private static TileEntity poeGt(ItemStack stack, int x, int y, int z) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        Item item = stack.getItem();
        if (!(item instanceof ItemBlock)) {
            diz("FALHA poeGt: " + Item.itemRegistry.getNameForObject(item) + " nao e ItemBlock");
            return null;
        }
        try {
            Block placedBlock = Block.getBlockFromItem(item);
            String registryName = placedBlock == null ? ""
                : String.valueOf(Block.blockRegistry.getNameForObject(placedBlock));
            int metadata = registryName.contains("blockmachines") ? 0 : stack.getItemDamage();
            ((ItemBlock) item).placeBlockAt(
                stack.copy(),
                fakePlayer,
                world,
                x,
                y,
                z,
                1,
                0.5F,
                0.5F,
                0.5F,
                metadata);
        } catch (Throwable error) {
            callFail("placeBlockAt " + Item.itemRegistry.getNameForObject(item), error);
            return null;
        }
        return world.getTileEntity(x, y, z);
    }

    private static boolean placeGtBlock(ItemStack stack, int x, int y, int z, String what) {
        if (stack == null) {
            return false;
        }
        poeGt(stack, x, y, z);
        Block block = world.getBlock(x, y, z);
        if (block == null || block == Blocks.air) {
            falhar("nao coloquei " + what + " em " + x + "," + y + "," + z);
            return false;
        }
        return true;
    }

    private static void placeGtBlockFacing(ItemStack stack, int x, int y, int z, String what, ForgeDirection facing) {
        if (!placeGtBlock(stack, x, y, z, what)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile != null) {
            setFrontFacing(tile, facing);
        }
    }

    private static TileEntity poeGtAt(String itemName, int x, int y, int z, String what) {
        ItemStack stack = requireGt(itemName);
        if (stack == null) {
            return null;
        }
        TileEntity tile = poeGt(stack, x, y, z);
        if (tile == null) {
            Block block = world.getBlock(x, y, z);
            if (block == null || block == Blocks.air) {
                falhar("nao coloquei " + what + " (" + itemName + ") em " + x + "," + y + "," + z);
            }
        }
        return tile;
    }

    private static boolean setGenerator(int x, int y, int z, int voltage) {
        ItemStack generator = debugGenerator();
        if (generator == null) {
            falhar("gerador de teste GregTech nao encontrado");
            return false;
        }
        TileEntity tile = poeGt(generator, x, y, z);
        if (tile == null) {
            falhar("gerador nao colocado em " + x + "," + y + "," + z);
            return false;
        }
        Object meta = callNamed("meta gerador", tile, "getMetaTileEntity");
        if (meta == FAILED || meta == null) {
            falhar("gerador sem meta tile entity em " + x + "," + y + "," + z);
            return false;
        }
        int voltageTier = voltage <= 8 ? 0 : voltage <= 32 ? 1 : voltage <= 128 ? 2 : voltage <= 512 ? 3 : 4;
        boolean ok = setField("gerador voltage", meta, "voltage", Integer.valueOf(voltage));
        ok &= setField("gerador voltageTier", meta, "voltageTier", Byte.valueOf((byte) voltageTier));
        ok &= setField("gerador amperage", meta, "amperage", Integer.valueOf(64));
        ok &= setField("gerador isProducing", meta, "isProducing", Boolean.TRUE);
        Object front = callNamed("frente gerador", tile, "setFrontFacing", ForgeDirection.DOWN);
        if (front == FAILED) {
            ok = false;
        }
        if (!ok) {
            falhar("gerador mal configurado em " + x + "," + y + "," + z);
        } else if (!generatorLogged) {
            generatorLogged = true;
            diz(
                "GERADOR_CAMPOS " + selectedFields(meta) + " | tile " + selectedFields(tile) + " | saiuV="
                    + quietCall(tile, "getOutputVoltage") + " saiuA=" + quietCall(tile, "getOutputAmperage"));
        }
        return ok;
    }

    private static String selectedFields(Object target) {
        StringBuilder builder = new StringBuilder();
        if (target == null) {
            return "?";
        }
        Class<?> type = target.getClass();
        int levels = 0;
        while (type != null && type != Object.class && levels++ < 5) {
            for (Field field : type.getDeclaredFields()) {
                String lower = field.getName()
                    .toLowerCase(java.util.Locale.ROOT);
                if (!lower.contains("volt") && !lower.contains("amp") && !lower.contains("produc")
                    && !lower.contains("tier") && !lower.contains("energ") && !lower.contains("output")) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    if (builder.length() > 0) {
                        builder.append(',');
                    }
                    builder.append(field.getName())
                        .append('=')
                        .append(field.get(target));
                } catch (Throwable ignored) {
                    // private or optional field
                }
                if (builder.length() >= 240) {
                    return builder.toString();
                }
            }
            type = type.getSuperclass();
        }
        return builder.toString();
    }

    private static ItemStack debugGenerator() {
        try {
            Class<?> gt = Class.forName("gregtech.api.GregTechAPI");
            Object[] metas = (Object[]) gt.getField("METATILEENTITIES")
                .get(null);
            Block machines = (Block) gt.getField("sBlockMachines")
                .get(null);
            if (metas == null || machines == null) {
                return null;
            }
            for (int i = 0; i < metas.length; i++) {
                if (metas[i] != null && "MTEDebugPowerGenerator".equals(
                    metas[i].getClass()
                        .getSimpleName())) {
                    return new ItemStack(machines, 1, i);
                }
            }
        } catch (Throwable error) {
            callFail("gerador de teste", error);
        }
        return null;
    }

    private static void loadChunksAround() {
        if (world == null) {
            return;
        }
        try {
            ChunkProviderServer provider = (ChunkProviderServer) world.getChunkProvider();
            int minX = -4 >> 4;
            int maxX = 112 >> 4;
            int minZ = -4 >> 4;
            int maxZ = 4 >> 4;
            for (int cx = minX; cx <= maxX; cx++) {
                for (int cz = minZ; cz <= maxZ; cz++) {
                    provider.loadChunk(cx, cz);
                }
            }
        } catch (Throwable error) {
            callFail("carregar chunks", error);
        }
    }

    private static void clearArea() {
        for (int x = -4; x <= 112; x++) {
            for (int z = -4; z <= 4; z++) {
                for (int y = CHAO + 1; y <= BASE_Y + 7; y++) {
                    world.setBlock(x, y, z, Blocks.air, 0, 2);
                }
                world.setBlock(x, CHAO, z, Blocks.stone, 0, 2);
            }
        }
    }

    private static void prepareWorld() {
        try {
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.getGameRules()
                .setOrCreateGameRule("doWeatherCycle", "false");
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("mobGriefing", "false");
            world.setWorldTime(6000L);
        } catch (Throwable error) {
            callFail("regras do mundo", error);
        }
        loadChunksAround();
        clearArea();
        try {
            fakePlayer = FakePlayerFactory.getMinecraft(world);
        } catch (Throwable error) {
            callFail("jogador falso", error);
            falhar("sem jogador falso para colocar blocos");
        }
        loadChunksAround();
    }

    private static ItemKey targetKey(String itemListName) {
        ItemStack stack = gt(itemListName, false);
        if (stack == null) {
            falhar("circuito ausente no ItemList: " + itemListName);
            return null;
        }
        return ItemKey.of(stack);
    }

    private static Map<ItemKey, Long> buildRawStock() {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        try {
            for (String ore : OreDictionary.getOreNames()) {
                if (ore == null) {
                    continue;
                }
                String lower = ore.toLowerCase(java.util.Locale.ROOT);
                if (!lower.startsWith("ore") && !lower.startsWith("raw") && !lower.startsWith("dust")) {
                    continue;
                }
                List<ItemStack> stacks = OreDictionary.getOres(ore);
                if (stacks == null) {
                    continue;
                }
                for (ItemStack stack : stacks) {
                    if (stack == null || stack.getItem() == null) {
                        continue;
                    }
                    ItemStack single = stack.copy();
                    single.stackSize = 1;
                    ItemKey key = ItemKey.of(single);
                    if (key != null) {
                        stock.put(key, Long.valueOf(100000L));
                    }
                }
            }
        } catch (Throwable error) {
            callFail("estoque bruto OreDictionary", error);
            falhar("nao construi o estoque bruto");
        }
        ItemKey slime = ItemKey.of(new ItemStack(Items.slime_ball));
        if (slime != null) {
            stock.put(slime, Long.valueOf(100000L));
        }
        addPlayerTools(stock);
        return stock;
    }

    /** Tools a player who has reached these circuits owns, as concrete GT stacks with material NBT. */
    private static void addPlayerTools(Map<ItemKey, Long> stock) {
        try {
            Object instance = Class.forName("gregtech.common.items.MetaGeneratedTool01")
                .getField("INSTANCE")
                .get(null);
            Class<?> materials = Class.forName("gregtech.api.enums.Materials");
            java.lang.reflect.Method getTool = null;
            for (java.lang.reflect.Method m : instance.getClass().getMethods()) {
                if ("getToolWithStats".equals(m.getName()) && m.getParameterTypes().length == 5) {
                    getTool = m;
                    break;
                }
            }
            if (getTool == null || instance == null) {
                diz("AVISO sem MetaGeneratedTool01.getToolWithStats; estoque sem ferramentas");
                return;
            }
            int added = 0;
            int errors = 0;
            String firstError = "";
            for (String materialName : new String[] { "Steel", "Iron", "WroughtIron" }) {
                Object material;
                try {
                    material = materials.getField(materialName).get(null);
                } catch (Throwable missing) {
                    continue;
                }
                for (int id : new int[] { 10, 12, 16, 18, 20, 22, 26, 32, 34, 46 }) {
                    try {
                        Object result = getTool.invoke(
                            instance,
                            Integer.valueOf(id),
                            Integer.valueOf(1),
                            material,
                            material,
                            null);
                        if (!(result instanceof ItemStack)) {
                            errors++;
                            if (firstError.isEmpty()) {
                                firstError = "resultado nulo " + materialName + " id=" + id;
                            }
                            continue;
                        }
                        ItemStack stack = ((ItemStack) result).copy();
                        stack.stackSize = 1;
                        ItemKey key = ItemKey.of(stack);
                        if (key != null && !stock.containsKey(key)) {
                            stock.put(key, Long.valueOf(100000L));
                            added++;
                        }
                    } catch (Throwable error) {
                        errors++;
                        if (firstError.isEmpty()) {
                            firstError = error.getClass()
                                .getSimpleName() + " " + materialName + " id=" + id + " " + error.getMessage();
                        }
                    }
                }
            }
            diz(
                "FERRAMENTAS estoque adicionou=" + added
                    + (errors > 0 ? " erros=" + errors + " primeiro=" + firstError : ""));
        } catch (Throwable error) {
            callFail("ferramentas do jogador", error);
        }
    }

    private static FluidStore planningWater() {
        final Fluid water;
        try {
            water = FluidRegistry.WATER != null ? FluidRegistry.WATER : FluidRegistry.getFluid("water");
        } catch (Throwable error) {
            callFail("agua FluidRegistry", error);
            return new FluidStore() {

                @Override
                public long getAmount(FluidKey fluid) {
                    return 0L;
                }

                @Override
                public long drain(FluidKey fluid, long amount, boolean simulate) {
                    return 0L;
                }

                @Override
                public long fill(FluidKey fluid, long amount, boolean simulate) {
                    return 0L;
                }
            };
        }
        final FluidKey key = water == null ? null : FluidKey.of(water, null);
        return new FluidStore() {

            private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

            {
                if (key != null) {
                    amounts.put(key, Long.valueOf(1_000_000L));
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
                Long current = amounts.get(fluid);
                if (!simulate) {
                    amounts.put(fluid, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
                }
                return amount;
            }
        };
    }

    private static Map<String, Object> readGregTechMaps() {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        try {
            Class<?> recipeMap = Class.forName("gregtech.api.recipe.RecipeMap");
            Object all = recipeMap.getField("ALL_RECIPE_MAPS")
                .get(null);
            Collection<?> values = null;
            if (all instanceof Map) {
                values = ((Map<?, ?>) all).values();
            } else if (all instanceof Collection) {
                values = (Collection<?>) all;
            }
            if (values != null) {
                for (Object map : values) {
                    if (map == null) {
                        continue;
                    }
                    try {
                        String type = GregTechRecipes.machineType(map);
                        if (type != null && !type.isEmpty()) {
                            result.put(type, map);
                        }
                    } catch (Throwable error) {
                        callFail("tipo de mapa GT " + map.getClass()
                            .getSimpleName(), error);
                    }
                }
            }
        } catch (Throwable error) {
            callFail("RecipeMap.ALL_RECIPE_MAPS", error);
        }
        if (result.isEmpty()) {
            try {
                Class<?> maps = Class.forName("gregtech.api.recipe.RecipeMaps");
                for (Field field : maps.getFields()) {
                    try {
                        Object map = field.get(null);
                        if (map == null) {
                            continue;
                        }
                        String type = GregTechRecipes.machineType(map);
                        if (type != null && !type.isEmpty()) {
                            result.put(type, map);
                        }
                    } catch (Throwable error) {
                        callFail("campo RecipeMaps." + field.getName(), error);
                    }
                }
            } catch (Throwable error) {
                callFail("fallback RecipeMaps", error);
            }
        }
        return result;
    }

    private static String mapSuffix(String machineType) {
        if (machineType == null) {
            return null;
        }
        String prefix = "gregtech:gt.recipe.";
        if (machineType.startsWith(prefix)) {
            return machineType.substring(prefix.length());
        }
        return null;
    }

    private static String suffixFor(String machineType) {
        if ("gregtech:gt.recipe.blastfurnace".equals(machineType)
            || "gregtech:gt.recipe.vacuumfreezer".equals(machineType)) {
            return "Multi";
        }
        if ("minecraft:furnace".equals(machineType)) {
            return "Furnace";
        }
        String suffix = mapSuffix(machineType);
        return suffix == null ? null : MACHINE_SUFFIX.get(suffix);
    }

    private static boolean isStructureStage() {
        return STAGE == 1 || STAGE == 2;
    }

    private static String stageStructureType() {
        if (STAGE == 1) {
            return "gregtech:gt.recipe.blastfurnace";
        }
        if (STAGE == 2) {
            return "gregtech:gt.recipe.vacuumfreezer";
        }
        return null;
    }

    private static long stageStepAmount(CraftStep step) {
        if (step == null || step.getRecipe() == null) {
            return 0L;
        }
        return step.getTimes() * (long) step.getRecipe().getOutputCount();
    }

    private static String stageStepOutputName(CraftStep step) {
        if (step == null || step.getRecipe() == null) {
            return "?";
        }
        ItemKey key = step.getRecipe().getOutputKey();
        if (key == null) {
            return "?";
        }
        return describeKey(key);
    }

    private static List<CraftStep> collectStageBoundaries(CraftPlan plan) {
        List<CraftStep> boundaries = new ArrayList<CraftStep>();
        Set<String> seen = new LinkedHashSet<String>();
        if (plan == null || plan.getSteps() == null) {
            return boundaries;
        }
        for (CraftStep step : plan.getSteps()) {
            if (step == null || step.getRecipe() == null || !step.getRecipe().isMachineRecipe()) {
                continue;
            }
            String type = step.getRecipe().getMachineType();
            if (type == null || seen.contains(type)) {
                continue;
            }
            seen.add(type);
            boundaries.add(step);
        }
        return boundaries;
    }

    private static void printPlanSteps(String label, CraftPlan plan) {
        if (plan == null || plan.getSteps() == null) {
            diz("PASSOS " + label + " sem plano");
            return;
        }
        int index = 0;
        for (CraftStep step : plan.getSteps()) {
            if (step == null || step.getRecipe() == null) {
                continue;
            }
            CraftRecipe recipe = step.getRecipe();
            diz("PASSO " + label + " #" + index
                + " maq=" + (recipe.isMachineRecipe() ? recipe.getMachineType() : "craft")
                + " saida=" + stageStepOutputName(step)
                + " runs=" + step.getTimes()
                + " saidaTotal=" + stageStepAmount(step)
                + " insumos=" + describeItemMap(step.getItemsUsed(), 140)
                + " fluidos=" + describeFluidMap(step.getFluidUsed(), 120));
            index++;
        }
    }

    private static List<String> supportedTypesFrom(Map<String, Object> maps) {
        List<String> found = new ArrayList<String>();
        for (String type : TYPICAL_TYPES) {
            if ("minecraft:furnace".equals(type)) {
                found.add(type);
                continue;
            }
            if (suffixFor(type) == null) {
                continue;
            }
            if (maps == null || !maps.containsKey(type)) {
                diz("AVISO mapa GT ausente do servidor: " + type);
                continue;
            }
            found.add(type);
        }
        if (found.isEmpty()) {
            diz("AVISO nenhum mapa GT tipico encontrado; usando apenas fornalha");
            found.add("minecraft:furnace");
        }
        return found;
    }

    private static PlanEnvironment makeEnvironment(List<String> types) {
        PlanEnvironment.Builder builder = PlanEnvironment.builder()
            .onlyGivenMachines();
        for (String type : types) {
            builder.machine(type, 1, 2048L, true);
        }
        return builder.build();
    }

    private static void startPlanning() {
        if (rawStock == null) {
            rawStock = buildRawStock();
        }
        if (gtMaps == null || gtMaps.isEmpty()) {
            gtMaps = readGregTechMaps();
        }
        supportedTypes = supportedTypesFrom(gtMaps);
        planEnvironment = makeEnvironment(supportedTypes);
        planningCancel = false;
        planningDone = false;
        planningResult = null;
        planningStartedNanos = now();
        phaseStartedNanos = planningStartedNanos;
        final PlanResult answer = new PlanResult();
        planningResult = answer;
        final Map<ItemKey, Long> template = new LinkedHashMap<ItemKey, Long>(rawStock);
        final Map<String, Object> maps = new LinkedHashMap<String, Object>(gtMaps);
        final List<String> types = new ArrayList<String>(supportedTypes);
        final PlanEnvironment environment = planEnvironment;
        final int stage = STAGE;
        Thread worker = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    RecipePreparer current = RecipePreparer.current() != null ? RecipePreparer.current() : preparer;
                    answer.lines.add(
                        "FONTE maquinas suportadas=" + types.size() + " [" + compact(types, 260) + "] stage=" + stage);
                    List<MachineRecipeIndex> indexes = new ArrayList<MachineRecipeIndex>();
                    for (String type : types) {
                        try {
                            if ("minecraft:furnace".equals(type)) {
                                indexes.add(MachineRecipeCatalog.indexFor(type));
                            } else if ("gregtech:gt.recipe.blastfurnace".equals(type)) {
                                Object map = maps.get(type);
                                if (map == null) {
                                    answer.lines.add("AVISO mapa blastfurnace ausente; indice sem filtro de calor");
                                    indexes.add(MachineRecipeCatalog.indexFor(type));
                                } else {
                                    MachineRecipeReadResult read = GregTechRecipeReader.readMap(map);
                                    List<MachineRecipe> kept = new ArrayList<MachineRecipe>();
                                    int dropped = 0;
                                    for (MachineRecipe model : read.models()) {
                                        if (model == null) {
                                            continue;
                                        }
                                        if (model.specialValue() > MAX_HEAT) {
                                            dropped++;
                                        } else {
                                            kept.add(model);
                                        }
                                    }
                                    answer.lines.add("BLASTFURNACE modelos=" + read.models()
                                        .size() + " cortadosCalor=" + dropped + " quenteMax=" + MAX_HEAT);
                                    indexes.add(MachineRecipeIndex.ofModels(kept));
                                }
                            } else {
                                indexes.add(MachineRecipeCatalog.indexFor(type));
                            }
                        } catch (Throwable error) {
                            callFail("indice " + type, error);
                        }
                    }
                    RecipeSource source = new CompositeSource(
                        current == null ? RecipeSource.empty() : current,
                        indexes);

                    if (isStructureStage()) {
                        String stype = stageStructureType();
                        activeStage = new StageDef(stage, "estrutura " + stype, stype, null, null, 0, null);
                        stageMachines.clear();
                        stageMachines.add(stype);
                        answer.lines.add("ESTAGIO " + stage + " estrutura=" + stype + " (sem plano de receita)");
                        planningDone = true;
                        return;
                    }

                    final List<String> targetConstants = new ArrayList<String>();
                    final List<String> targetLabels = new ArrayList<String>();
                    if (stage == 999) {
                        targetConstants.add("Circuit_Parts_Vacuum_Tube");
                        targetConstants.add("Circuit_Basic");
                        targetConstants.add("Circuit_Good");
                        targetLabels.add("Vacuum Tube (ULV)");
                        targetLabels.add("Electronic Circuit (LV)");
                        targetLabels.add("Good Electronic Circuit (MV)");
                    } else {
                        targetConstants.add(STAGE_REFERENCE);
                        targetLabels.add("Referencia " + STAGE_REFERENCE);
                    }

                    Set<String> freeCircuits = new LinkedHashSet<String>(types);
                    List<PlanTask> planned = new ArrayList<PlanTask>();
                    for (int i = 0; i < targetConstants.size(); i++) {
                        if (planningCancel || now() - planningStartedNanos > PLAN_TIMEOUT_NANOS) {
                            answer.error = "tempo do planejamento esgotado";
                            break;
                        }
                        ItemStack target = gt(targetConstants.get(i), false);
                        if (target == null) {
                            answer.error = "circuito ausente: " + targetConstants.get(i);
                            break;
                        }
                        ItemKey key = ItemKey.of(target);
                        PlanTask task = new PlanTask();
                        task.label = targetLabels.get(i);
                        task.constant = targetConstants.get(i);
                        task.target = target.copy();
                        task.key = key;
                        long began = now();
                        final long beganNanos = planningStartedNanos;
                        BooleanSupplier cancel = new BooleanSupplier() {

                            @Override
                            public boolean getAsBoolean() {
                                return planningCancel || now() - beganNanos > PLAN_TIMEOUT_NANOS;
                            }
                        };
                        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(template);
                        Map<ItemKey, Long> seeds = new LinkedHashMap<ItemKey, Long>(template);
                        CraftPlan plan = CraftPlanner.plan(
                            target.copy(),
                            1L,
                            stock,
                            source,
                            planningWater(),
                            FluidOption.AUTO,
                            Collections.<ItemKey>emptyList(),
                            seeds,
                            Collections.<ItemKey>emptySet(),
                            freeCircuits,
                            RecipeChoices.NONE,
                            environment,
                            cancel);
                        task.plan = plan;
                        long millis = (now() - began) / 1_000_000L;
                        if (plan == null || !plan.isPossible()) {
                            task.stateText = "impossivel";
                            answer.lines.add(
                                "PLANO " + task.label
                                    + " impossivel ms="
                                    + millis
                                    + " passos="
                                    + (plan == null ? -1
                                        : plan.getSteps()
                                            .size())
                                    + " faltamItens="
                                    + (plan == null ? "?"
                                        : describeItemMap(plan.getMissingItems(), 160))
                                    + " faltamFluidos="
                                    + (plan == null ? "?"
                                        : describeFluidMap(plan.getMissingFluids(), 100)));
                        } else {
                            task.stateText = "planejado";
                            answer.lines.add(
                                "PLANO " + task.label + " ms=" + millis
                                    + " passos="
                                    + plan.getSteps()
                                        .size()
                                    + " maquinas="
                                    + planMachineTypes(plan, 240)
                                    + " itensTomados="
                                    + plan.getItemsTaken()
                                        .size()
                                    + " fluidosUsados="
                                    + plan.getFluidUsed()
                                        .size()
                                    + " chancesItens="
                                    + chanceOutputsOf(plan)
                                        .size()
                                    + " ferramentas="
                                    + planTools(plan, 130));
                            answer.lines.add(
                                "  FLUIDOS " + task.label + " usados=" + describeFluidMap(plan.getFluidUsed(), 200)
                                    + " faltam=" + describeFluidMap(plan.getMissingFluids(), 200));
                            printPlanSteps(task.label, plan);
                        }
                        planned.add(task);
                    }

                    if (stage == 999) {
                        answer.tasks.addAll(planned);
                    } else if (!planned.isEmpty()) {
                        PlanTask ref = planned.get(0);
                        List<CraftStep> boundaries = collectStageBoundaries(ref.plan);
                        answer.lines.add("ESTAGIO_REF " + ref.label + " fronteiras=" + boundaries.size());
                        for (int bi = 0; bi < boundaries.size(); bi++) {
                            CraftStep b = boundaries.get(bi);
                            answer.lines.add("  FRONTEIRA " + (bi + 3) + " maq=" + b.getRecipe().getMachineType()
                                + " saida=" + stageStepOutputName(b)
                                + " qtd=" + stageStepAmount(b)
                                + " runs=" + b.getTimes());
                        }
                        int boundaryIndex = stage - 3;
                        if (boundaryIndex < 0 || boundaryIndex >= boundaries.size()) {
                            answer.error = "estagio " + stage + " fora do intervalo (3.." + (2 + boundaries.size()) + ")";
                        } else {
                            CraftStep boundary = boundaries.get(boundaryIndex);
                            List<String> allowed = new ArrayList<String>();
                            for (int bi = 0; bi <= boundaryIndex; bi++) {
                                String mt = boundaries.get(bi).getRecipe().getMachineType();
                                if (mt != null && !allowed.contains(mt)) {
                                    allowed.add(mt);
                                }
                            }
                            ItemStack targetOut = boundary.getRecipe().getOutput();
                            long amount = stageStepAmount(boundary);
                            if (targetOut == null || amount <= 0L) {
                                answer.error = "fronteira do estagio " + stage + " sem saida valida";
                            } else {
                                ItemStack stageTarget = targetOut.copy();
                                stageTarget.stackSize = 1;
                                PlanEnvironment stageEnv = makeEnvironment(allowed);
                                Set<String> stageFree = new LinkedHashSet<String>(allowed);
                                final long beganNanos = planningStartedNanos;
                                BooleanSupplier cancel = new BooleanSupplier() {

                                    @Override
                                    public boolean getAsBoolean() {
                                        return planningCancel || now() - beganNanos > PLAN_TIMEOUT_NANOS;
                                    }
                                };
                                CraftPlan stagePlan = CraftPlanner.plan(
                                    stageTarget.copy(),
                                    amount,
                                    new LinkedHashMap<ItemKey, Long>(template),
                                    source,
                                    planningWater(),
                                    FluidOption.AUTO,
                                    Collections.<ItemKey>emptyList(),
                                    new LinkedHashMap<ItemKey, Long>(template),
                                    Collections.<ItemKey>emptySet(),
                                    stageFree,
                                    RecipeChoices.NONE,
                                    stageEnv,
                                    cancel);
                                PlanTask st = new PlanTask();
                                st.label = "Stage " + stage + " " + describeKey(ItemKey.of(stageTarget)) + " x" + amount;
                                st.constant = "STAGE_" + stage;
                                st.target = stageTarget;
                                st.key = ItemKey.of(stageTarget);
                                st.plan = stagePlan;
                                activeStage = new StageDef(stage, st.label, null, null, st.label, (int) Math.min((long) Integer.MAX_VALUE, amount), allowed);
                                stageMachines.clear();
                                stageMachines.addAll(allowed);
                                if (stagePlan == null || !stagePlan.isPossible()) {
                                    st.stateText = "impossivel";
                                    answer.lines.add("ESTAGIO " + stage + " impossivel alvo=" + st.label
                                        + " maquinas=" + compact(allowed, 200)
                                        + " faltamItens=" + (stagePlan == null ? "?" : describeItemMap(stagePlan.getMissingItems(), 160))
                                        + " faltamFluidos=" + (stagePlan == null ? "?" : describeFluidMap(stagePlan.getMissingFluids(), 120)));
                                } else {
                                    st.stateText = "planejado";
                                    answer.lines.add("ESTAGIO " + stage + " planejado alvo=" + st.label
                                        + " maquinas=" + compact(allowed, 200)
                                        + " passos=" + stagePlan.getSteps().size()
                                        + " fluidosUsados=" + describeFluidMap(stagePlan.getFluidUsed(), 200));
                                    printPlanSteps(st.label, stagePlan);
                                }
                                answer.tasks.add(st);
                            }
                        }
                    }

                    if (answer.error == null && !planningCancel) {
                        Set<String> warm = new LinkedHashSet<String>();
                        for (PlanTask task : answer.tasks) {
                            if (task.plan == null || !task.plan.isPossible()) {
                                continue;
                            }
                            for (CraftStep step : task.plan.getSteps()) {
                                if (step.getRecipe()
                                    .isMachineRecipe()) {
                                    warm.add(
                                        step.getRecipe()
                                            .getMachineType());
                                }
                            }
                        }
                        for (String type : warm) {
                            try {
                                MachineRecipeCatalog.taughtRecipesFor(type);
                            } catch (Throwable error) {
                                callFail("preaquecer " + type, error);
                            }
                        }
                        answer.lines.add("PREAQUECIDO receitas ensinadas=" + warm.size());
                    }
                } catch (Throwable error) {
                    answer.error = error.getClass()
                        .getSimpleName() + ": " + error.getMessage();
                    callFail("thread de planejamento", error);
                } finally {
                    planningDone = true;
                }
            }
        }, "SccProvaFabricaPlanner");
        worker.setDaemon(true);
        worker.start();
    }

    private static String compact(Collection<?> values, int limit) {
        StringBuilder builder = new StringBuilder();
        if (values != null) {
            for (Object value : values) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(String.valueOf(value));
                if (builder.length() >= limit) {
                    builder.append("...");
                    break;
                }
            }
        }
        return builder.toString();
    }

    private static String planTools(CraftPlan plan, int limit) {
        StringBuilder builder = new StringBuilder();
        if (plan != null) {
            for (ToolDetail detail : plan.getToolDetails()) {
                if (detail == null || detail.getTool() == null) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(detail.getToolsCrafted() > 0L ? "feita " : "estoque ")
                    .append(describeKey(detail.getTool()))
                    .append(" ")
                    .append(detail.getUsesNeeded())
                    .append("u");
                if (builder.length() >= limit) {
                    builder.append("...");
                    break;
                }
            }
        }
        return builder.toString();
    }

    private static String planMachineTypes(CraftPlan plan, int limit) {
        Set<String> types = new LinkedHashSet<String>();
        if (plan != null) {
            for (CraftStep step : plan.getSteps()) {
                if (step.getRecipe()
                    .isMachineRecipe()) {
                    types.add(
                        step.getRecipe()
                            .getMachineType());
                }
            }
        }
        return compact(types, limit);
    }

    private static Map<ItemKey, Long> chanceOutputsOf(CraftPlan plan) {
        Map<ItemKey, Long> max = new LinkedHashMap<ItemKey, Long>();
        if (plan == null) {
            return max;
        }
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
                if (output == null || output.getItem() == null || output.getChance() >= 10000) {
                    continue;
                }
                long add = (long) output.getCount() * step.getTimes();
                addCount(max, output.getItem(), add);
            }
        }
        return max;
    }

    private static String describeItemMap(Map<ItemKey, Long> map, int limit) {
        StringBuilder builder = new StringBuilder();
        if (map != null) {
            for (Map.Entry<ItemKey, Long> entry : map.entrySet()) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(entry.getValue())
                    .append("x ")
                    .append(describeKey(entry.getKey()));
                if (builder.length() >= limit) {
                    builder.append("...");
                    break;
                }
            }
        }
        return builder.toString();
    }

    private static String describeFluidMap(Map<FluidKey, Long> map, int limit) {
        StringBuilder builder = new StringBuilder();
        if (map != null) {
            for (Map.Entry<FluidKey, Long> entry : map.entrySet()) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(entry.getValue())
                    .append("mB ")
                    .append(describeFluid(entry.getKey()));
                if (builder.length() >= limit) {
                    builder.append("...");
                    break;
                }
            }
        }
        return builder.toString();
    }

    private static String describeKey(ItemKey key) {
        if (key == null) {
            return "?";
        }
        try {
            ItemStack stack = key.toStack(1);
            if (stack != null && stack.getItem() != null) {
                return String.valueOf(stack.getDisplayName()) + "[" + key.getDamage() + "]";
            }
        } catch (Throwable error) {
            callFail("nome do item", error);
        }
        return key.getItem() == null ? "?" : Item.itemRegistry.getNameForObject(key.getItem()) + "[" + key.getDamage() + "]";
    }

    private static String describeFluid(FluidKey key) {
        if (key == null) {
            return "?";
        }
        try {
            return key.getName();
        } catch (Throwable error) {
            callFail("nome do fluido", error);
            return "?";
        }
    }

    private static void addCount(Map<ItemKey, Long> map, ItemKey key, long amount) {
        if (map == null || key == null || amount <= 0L) {
            return;
        }
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
    }

    private static void addFluidCount(Map<FluidKey, Long> map, FluidKey key, long amount) {
        if (map == null || key == null || amount <= 0L) {
            return;
        }
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
    }

    private static int tierFor(String type, List<PlanTask> all) {
        long maxEut = 0L;
        for (PlanTask task : all) {
            if (task.plan == null || !task.plan.isPossible()) {
                continue;
            }
            for (CraftStep step : task.plan.getSteps()) {
                if (!step.getRecipe()
                    .isMachineRecipe()) {
                    continue;
                }
                if (type.equals(
                    step.getRecipe()
                        .getMachineType())
                    && step.getRecipe()
                        .getGtEut() > maxEut) {
                    maxEut = step.getRecipe()
                        .getGtEut();
                }
            }
        }
        if (maxEut <= 32L) {
            return 0;
        }
        if (maxEut <= 128L) {
            return 1;
        }
        if (maxEut <= 512L) {
            return 2;
        }
        if (maxEut <= 2048L) {
            return 3;
        }
        falhar("receita acima de EV para " + type + " eut=" + maxEut);
        return 3;
    }

    private static void buildMachineSpecs() {
        machineSpecs.clear();
        Set<String> needed = new LinkedHashSet<String>();
        for (PlanTask task : tasks) {
            if (task.plan == null || !task.plan.isPossible()) {
                continue;
            }
            for (CraftStep step : task.plan.getSteps()) {
                if (step.getRecipe()
                    .isMachineRecipe()) {
                    needed.add(
                        step.getRecipe()
                            .getMachineType());
                }
            }
        }
        powerTargets.clear();
        int x = START_X;
        for (String type : needed) {
            String suffix = suffixFor(type);
            if (suffix == null) {
                falhar("maquina sem ItemList conhecido: " + type);
                continue;
            }
            int tier = "gregtech:gt.recipe.blastfurnace".equals(type)
                || "gregtech:gt.recipe.vacuumfreezer".equals(type) ? 3 : tierFor(type, tasks);
            MachineSpec spec = new MachineSpec(type, suffix, tier, x);
            machineSpecs.add(spec);
            x += "Multi".equals(suffix) ? 5 : 3;
        }
        stageMachines.clear();
        for (MachineSpec spec : machineSpecs) {
            stageMachines.add(spec.type);
        }
    }

    private static void buildStructureStageSpecs() {
        machineSpecs.clear();
        powerTargets.clear();
        stageMachines.clear();
        String type = stageStructureType();
        if (type == null) {
            falhar("estagio de estrutura sem tipo");
            return;
        }
        String suffix = suffixFor(type);
        if (suffix == null) {
            falhar("estrutura sem sufixo: " + type);
            return;
        }
        machineSpecs.add(new MachineSpec(type, suffix, 3, START_X));
        stageMachines.add(type);
    }

    private static int maxStationX() {
        int max = 10;
        for (MachineSpec spec : machineSpecs) {
            if (spec.x > max) {
                max = spec.x;
            }
        }
        return max;
    }

    private static void buildNetwork() {
        if (fakePlayer == null || world == null) {
            falhar("mundo ou jogador falso ausente para construir a rede");
            return;
        }
        int lastX = maxStationX() + 1;
        for (int x = -1; x <= lastX; x++) {
            world.setBlock(x, BASE_Y, Z_CABLE, SccPort.cable, 1, 3);
        }
        world.setBlock(0, BASE_Y + 1, Z_CABLE, SccPort.storageTerminal, 2, 3);
        world.setBlock(1, BASE_Y + 1, Z_CABLE, TerminalMod.craftingTerminal, 2, 3);
        world.setBlock(
            2,
            BASE_Y + 1,
            Z_CABLE,
            VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY),
            0,
            3);
        world.setBlock(
            3,
            BASE_Y + 1,
            Z_CABLE,
            VaultStorage.block(VaultKind.FLUID, StorageTier.SINGULARITY),
            0,
            3);
        world.setBlock(
            4,
            BASE_Y + 1,
            Z_CABLE,
            VaultStorage.block(VaultKind.ENERGY, StorageTier.SINGULARITY),
            0,
            3);
        world.setBlock(5, BASE_Y + 1, Z_CABLE, SccPort.calculatorController, 0, 3);
        anchorX = 0;
        anchorY = BASE_Y + 1;
        anchorZ = Z_CABLE;
        world.setBlock(6, BASE_Y + 1, Z_CABLE, Blocks.chest, 0, 3);
        chestAX = 6;
        chestAY = BASE_Y + 1;
        chestAZ = Z_CABLE;
        chestBX = 10;
        chestBY = BASE_Y + 1;
        chestBZ = Z_CABLE;
        world.setBlock(10, BASE_Y + 1, Z_CABLE, Blocks.chest, 0, 3);
        poeGtAt("Super_Tank_LV", 7, BASE_Y + 1, Z_CABLE, "tanque super LV");
        poeGtAt("Quantum_Tank_LV", 8, BASE_Y + 1, Z_CABLE, "tanque quantum LV");
        tanks.add(new int[] { 7, BASE_Y + 1, Z_CABLE });
        tanks.add(new int[] { 8, BASE_Y + 1, Z_CABLE });
        Block crafter = CrafterBlocks.CALCULATION.get(SccTier.SINGULARITY);
        if (crafter == null) {
            falhar("bloco Calculation Crafter ausente");
        } else {
            world.setBlock(9, BASE_Y + 1, Z_CABLE, crafter, 0, 3);
        }
        connectStorage(6, "bau A");
        connectStorage(7, "tanque Super LV");
        connectStorage(8, "tanque Quantum LV");
        connectStorage(10, "bau B");
        buildStations();
        powerNetwork();
        try {
            NetworkCache.invalidate(world);
        } catch (Throwable error) {
            callFail("invalidar cache da rede", error);
        }
    }

    private static void connectStorage(int cableX, String what) {
        try {
            ItemStack connector = new ItemStack(SccPort.storageConnector, 1, 0);
            if (connector.getItem() == null) {
                falhar("item Storage Connector ausente");
                return;
            }
            boolean placed = connector.getItem()
                .onItemUse(connector, fakePlayer, world, cableX, BASE_Y, Z_CABLE, 1, 0.5F, 0.5F, 0.5F);
            if (!placed) {
                falhar("nao conectei " + what + " ao cabo em x=" + cableX);
            }
        } catch (Throwable error) {
            callFail("conector " + what, error);
            falhar("excecao ao conectar " + what);
        }
    }

    private static void placeCalculator(int x) {
        Block block = SccPort.processingCalculators[SccTier.SINGULARITY.ordinal()];
        if (block == null) {
            falhar("Processing Calculator ausente");
            return;
        }
        world.setBlock(x, BASE_Y, Z_CALC, block, BlockProcessingCalculator.metadata(2, false), 3);
    }

    private static void buildStations() {
        ItemStack heatCasing = requireGt("Casing_HeatProof");
        ItemStack frostCasing = requireGt("Casing_FrostProof");
        ItemStack coils = coilStack();
        for (MachineSpec spec : machineSpecs) {
            int x = spec.x;
            placeCalculator(x);
            if ("minecraft:furnace".equals(spec.type)) {
                world.setBlock(x, BASE_Y, Z_MACHINE, Blocks.furnace, 0, 3);
                TileEntity furnace = world.getTileEntity(x, BASE_Y, Z_MACHINE);
                if (furnace instanceof TileEntityFurnace) {
                    ((TileEntityFurnace) furnace).setInventorySlotContents(1, new ItemStack(Items.coal, 64));
                } else {
                    falhar("fornalha sem TileEntityFurnace em x=" + x);
                }
            } else if ("gregtech:gt.recipe.blastfurnace".equals(spec.type)) {
                buildBlastFurnace(x, spec.type, heatCasing, coils);
            } else if ("gregtech:gt.recipe.vacuumfreezer".equals(spec.type)) {
                buildVacuumFreezer(x, spec.type, frostCasing);
            } else {
                buildSingleBlock(x, spec);
            }
        }
    }

    private static void buildSingleBlock(int x, MachineSpec spec) {
        String itemName = "Machine_" + TIERS[spec.tier] + "_" + spec.suffix;
        ItemStack machine = gt(itemName, true);
        if (machine == null) {
            for (int t = spec.tier; t < TIERS.length && machine == null; t++) {
                machine = gt("Machine_" + TIERS[t] + "_" + spec.suffix, true);
                if (machine != null) {
                    spec = new MachineSpec(spec.type, spec.suffix, t, spec.x);
                }
            }
        }
        if (machine == null) {
            falhar("maquina GregTech ausente: " + itemName + " (" + spec.type + ")");
            return;
        }
        int tier = spec.tier;
        TileEntity tile = poeGt(machine, x, BASE_Y, Z_MACHINE);
        if (tile == null) {
            falhar("nao coloquei maquina " + itemName + " em x=" + x);
            return;
        }
        setFrontFacing(tile, ForgeDirection.NORTH);
        powerTargets.add(new int[] { x, BASE_Y, Z_MACHINE });
        setGenerator(x, BASE_Y - 1, Z_MACHINE, VOLTAGES[tier]);
    }

    private static void buildBlastFurnace(int cx, String type, ItemStack heatCasing, ItemStack coils) {
        if (heatCasing == null || coils == null) {
            falhar("materiais do alto-forno ausentes");
            return;
        }
        // Structure pools local A = x column, B = layer top-down, C = row front-back.
        // Controller is local (A=1,B=3,C=0), facing SOUTH: world x=cx+A-1, y=cy+Bctl-B, z=cz-C.
        int cy = BASE_Y;
        int cz = Z_MACHINE;
        for (int a = 0; a < 3; a++) {
            for (int c = 0; c < 3; c++) {
                int wx = cx + (a - 1);
                int wz = cz - c;
                // top layer (b=0): heat-proof casings + muffler center
                int wyTop = cy + 3;
                if (a == 1 && c == 1) {
                    placeGtBlockFacing(requireGt("Hatch_Muffler_EV"), wx, wyTop, wz, "muffler", ForgeDirection.UP);
                } else {
                    placeGtBlock(heatCasing, wx, wyTop, wz, "casing calor topo");
                }
                // middle layers (b=1,2): heating coils, hollow center
                for (int b = 1; b <= 2; b++) {
                    if (a == 1 && c == 1) {
                        continue;
                    }
                    placeGtBlock(coils, wx, cy + 3 - b, wz, "bobina");
                }
            }
        }
        placeGtBlock(heatCasing, cx - 1, cy, cz - 1, "casing calor");
        placeGtBlock(heatCasing, cx, cy, cz - 1, "casing calor");
        placeGtBlockFacing(requireGt("Hatch_Input_Bus_EV"), cx - 1, cy, cz, "barramento entrada", ForgeDirection.WEST);
        placeGtBlockFacing(requireGt("Hatch_Output_Bus_EV"), cx + 1, cy, cz, "barramento saida", ForgeDirection.EAST);
        placeGtBlockFacing(requireGt("Hatch_Input_EV"), cx - 1, cy, cz - 1, "entrada fluido", ForgeDirection.WEST);
        placeGtBlockFacing(requireGt("Hatch_Output_EV"), cx + 1, cy, cz - 1, "saida fluido", ForgeDirection.EAST);
        ItemStack maintenance = gt("Hatch_Maintenance_Auto", true);
        if (maintenance == null) {
            maintenance = requireGt("Hatch_Maintenance");
        }
        placeGtBlockFacing(maintenance, cx - 1, cy, cz - 2, "manutencao", ForgeDirection.NORTH);
        placeGtBlock(heatCasing, cx + 1, cy, cz - 2, "casing calor");
        placeGtBlockFacing(requireGt("Hatch_Energy_EV"), cx, cy, cz - 2, "energia", ForgeDirection.NORTH);
        TileEntity controller = poeGtAt("Machine_Multi_BlastFurnace", cx, cy, cz, "controlador alto-forno");
        if (controller != null) {
            setFrontFacing(controller, ForgeDirection.SOUTH);
            forceStructure(controller, "alto-forno", cx, cy, cz);
        }
        powerTargets.add(new int[] { cx, cy, cz - 2 });
        setGenerator(cx, cy - 1, cz - 2, VOLTAGES[3]);
    }

    private static void buildVacuumFreezer(int cx, String type, ItemStack frostCasing) {
        if (frostCasing == null) {
            falhar("casing FrostProof ausente");
            return;
        }
        int cy = BASE_Y;
        int cz = Z_MACHINE;
        for (int b = 0; b < 3; b++) {
            for (int a = 0; a < 3; a++) {
                for (int c = 0; c < 3; c++) {
                    int wy = cy + 1 - b;
                    int wx = cx + (a - 1);
                    int wz = cz - c;
                    boolean controllerPos = a == 1 && b == 1 && c == 0;
                    boolean inner = a == 1 && b == 1 && c == 1;
                    if (controllerPos || inner) {
                        continue;
                    }
                    if (a == 0 && b == 1 && c == 0) {
                        placeGtBlockFacing(requireGt("Hatch_Input_Bus_EV"), wx, wy, wz, "barramento entrada", ForgeDirection.WEST);
                    } else if (a == 2 && b == 1 && c == 0) {
                        placeGtBlockFacing(requireGt("Hatch_Output_Bus_EV"), wx, wy, wz, "barramento saida", ForgeDirection.EAST);
                    } else if (a == 1 && b == 2 && c == 0) {
                        placeGtBlockFacing(requireGt("Hatch_Input_EV"), wx, wy, wz, "entrada fluido", ForgeDirection.SOUTH);
                    } else if (a == 2 && b == 2 && c == 1) {
                        placeGtBlockFacing(requireGt("Hatch_Output_EV"), wx, wy, wz, "saida fluido", ForgeDirection.EAST);
                    } else if (a == 1 && b == 2 && c == 2) {
                        placeGtBlockFacing(requireGt("Hatch_Energy_EV"), wx, wy, wz, "energia", ForgeDirection.NORTH);
                    } else if (a == 0 && b == 2 && c == 2) {
                        placeGtBlockFacing(requireGt("Hatch_Maintenance"), wx, wy, wz, "manutencao", ForgeDirection.NORTH);
                    } else {
                        placeGtBlock(frostCasing, wx, wy, wz, "casing frio");
                    }
                }
            }
        }
        TileEntity controller = poeGtAt("Machine_Multi_VacuumFreezer", cx, cy, cz, "controlador freezer");
        if (controller != null) {
            setFrontFacing(controller, ForgeDirection.SOUTH);
            forceStructure(controller, "freezer", cx, cy, cz);
        }
        powerTargets.add(new int[] { cx, cy - 1, cz - 2 });
        setGenerator(cx, cy - 2, cz - 2, VOLTAGES[3]);
    }

    private static void forceStructure(TileEntity controller, String what, int cx, int cy, int cz) {
        Object meta = callNamed("meta " + what, controller, "getMetaTileEntity");
        if (meta == FAILED || meta == null) {
            diz("AVISO " + what + " sem meta para conferir estrutura");
            structureLast = "sem meta para " + what;
            structureOk = Boolean.FALSE;
            return;
        }
        Object result = callNamed("estrutura " + what, meta, "checkStructure", Boolean.TRUE, controller);
        if (result == FAILED) {
            structureLast = "nao consegui chamar checkStructure do " + what;
            structureOk = Boolean.FALSE;
            diz("AVISO " + structureLast + " em " + cx + "," + cy + "," + cz);
            return;
        }
        if (Boolean.TRUE.equals(result)) {
            structureOk = Boolean.TRUE;
            structureLast = what + " formada em " + cx + "," + cy + "," + cz;
            diz("CERTO estrutura " + structureLast);
        } else {
            structureOk = null;
            structureLast = what + " ainda nao formada em " + cx + "," + cy + "," + cz;
            PendingStructure pending = new PendingStructure(controller, what, cx, cy, cz);
            pending.nextTick = tick + 20L;
            pendingStructures.add(pending);
            diz(
                "AVISO estrutura " + structureLast
                    + "; esperando para conferir de novo");
        }
    }

    private static void tickStructureStage() {
        stageTicks++;
        if (structureOk == null && !pendingStructures.isEmpty()) {
            if ((tick % 40) == 0) {
                diz("ESTAGIO " + STAGE + " aguardando estrutura ... pendentes=" + pendingStructures.size()
                    + " ultimo=" + structureLast);
            }
            if (now() - phaseStartedNanos > 90L * 1_000_000_000L) {
                falhar("ESTAGIO " + STAGE + " timeout esperando estrutura: " + structureLast);
                reportStage(false, "timeout estrutura: " + structureLast);
                finish("estrutura");
            }
            return;
        }
        if (structureOk == null) {
            // No pending but also no result: structure was never checked? wait a bit
            if (stageTicks < 40) {
                return;
            }
            falhar("ESTAGIO " + STAGE + " sem resultado de estrutura: " + structureLast);
            reportStage(false, "sem resultado de estrutura: " + structureLast);
            finish("estrutura");
            return;
        }
        if (Boolean.TRUE.equals(structureOk)) {
            reportStage(true, structureLast);
            finish("ok");
        } else {
            falhar("ESTAGIO " + STAGE + " estrutura falhou: " + structureLast);
            reportStage(false, structureLast);
            finish("estrutura");
        }
    }

    private static void reportStage(boolean passed, String reason) {
        if (stageReported) {
            return;
        }
        stageReported = true;
        StringBuilder sb = new StringBuilder();
        sb.append("STAGE ").append(STAGE).append(passed ? " PASSED" : " FAILED");
        sb.append(" maquinas=").append(compact(stageMachines, 300));
        if (currentTask != null && currentTask.plan != null) {
            sb.append(" alvo=").append(currentTask.label);
            sb.append(" querido=").append(planWantedSummary(currentTask.plan, 200));
            sb.append(" feito=").append(planMadeSummary(currentTask, 200));
        } else if (activeStage != null) {
            sb.append(" alvo=").append(activeStage.name);
        } else {
            sb.append(" alvo=?");
        }
        sb.append(" ticks=").append(tick);
        if (!passed) {
            sb.append(" motivo=").append(reason == null ? "?" : reason);
        } else if (reason != null && !reason.isEmpty()) {
            sb.append(" detalhe=").append(reason);
        }
        diz(sb.toString());
    }

    private static String planWantedSummary(CraftPlan plan, int limit) {
        if (plan == null || plan.getSteps() == null) {
            return "?";
        }
        StringBuilder b = new StringBuilder();
        for (CraftStep step : plan.getSteps()) {
            if (step == null || step.getRecipe() == null) continue;
            if (b.length() > 0) b.append("; ");
            b.append(step.getRecipe().isMachineRecipe() ? step.getRecipe().getMachineType() : "craft");
            b.append("->").append(stageStepOutputName(step)).append("x").append(stageStepAmount(step));
            if (b.length() >= limit) { b.append("..."); break; }
        }
        return b.toString();
    }

    private static String planMadeSummary(PlanTask task, int limit) {
        if (task == null || task.plan == null || task.plan.getSteps() == null) {
            return "?";
        }
        StringBuilder b = new StringBuilder();
        int idx = 0;
        for (CraftStep step : task.plan.getSteps()) {
            if (step == null || step.getRecipe() == null) { idx++; continue; }
            if (b.length() > 0) b.append("; ");
            b.append("#").append(idx);
            b.append(" ").append(step.getRecipe().isMachineRecipe() ? step.getRecipe().getMachineType() : "craft");
            int runs = runsDoneForTask(task, idx);
            b.append(" feito=").append(runs).append("/").append(step.getTimes());
            if (b.length() >= limit) { b.append("..."); break; }
            idx++;
        }
        long delivered = task.job == null ? -1L : task.job.delivered();
        b.append(" | entregue=").append(delivered);
        return b.toString();
    }

    private static int runsDoneForTask(PlanTask task, int stepIndex) {
        if (task == null || task.job == null) {
            return 0;
        }
        try {
            List<ProcessingOrderJob.MachineUseView> uses = task.job.stepMachineUses(stepIndex);
            int max = 0;
            if (uses != null) {
                for (ProcessingOrderJob.MachineUseView use : uses) {
                    if (use != null && use.runsDone > max) {
                        max = (int) use.runsDone;
                    }
                }
            }
            return max;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void tickStructures() {
        if (pendingStructures.isEmpty() || world == null) {
            return;
        }
        for (int i = pendingStructures.size() - 1; i >= 0; i--) {
            PendingStructure pending = pendingStructures.get(i);
            if (tick < pending.nextTick) {
                continue;
            }
            Object meta = quietCall(pending.controller, "getMetaTileEntity");
            Object result = meta == null ? null : quietCall(meta, "checkStructure", Boolean.TRUE, pending.controller);
            if (Boolean.TRUE.equals(result)) {
                structureOk = Boolean.TRUE;
                structureLast = pending.what + " formada em " + pending.cx + "," + pending.cy + "," + pending.cz
                    + " apos " + pending.tries + " conferencias";
                diz("CERTO estrutura " + structureLast);
                pendingStructures.remove(i);
                continue;
            }
            pending.tries++;
            if (pending.tries >= 10) {
                structureOk = Boolean.FALSE;
                structureLast = pending.what + " ainda nao formada em " + pending.cx + "," + pending.cy + ","
                    + pending.cz + " motivo=" + structureReason(pending) + " check=" + result;
                diz("AVISO estrutura " + structureLast);
                dumpStructureBlocks(pending);
                pendingStructures.remove(i);
            } else {
                pending.nextTick = tick + 20L;
            }
        }
    }

    private static String structureReason(PendingStructure pending) {
        StringBuilder builder = new StringBuilder();
        try {
            GregTechMultiTarget target = GregTechMultiTarget.wrap(pending.controller, "estrutura");
            if (target != null) {
                builder.append("mod=")
                    .append(Localized.translate(target.structureStateKey()));
                String stall = target.stallReason(null);
                if (stall != null && !stall.isEmpty()) {
                    builder.append(" parada=")
                        .append(Localized.translate(stall));
                }
            }
        } catch (Throwable error) {
            callFail("motivo da estrutura", error);
        }
        Object meta = quietCall(pending.controller, "getMetaTileEntity");
        if (meta != null) {
            builder.append(" mMachine=")
                .append(quietField(meta, "mMachine"))
                .append(" mUpdate=")
                .append(quietField(meta, "mUpdate"))
                .append(" changed=")
                .append(quietField(meta, "mStructureChanged"))
                .append(" busses=")
                .append(collectionSize(quietField(meta, "mInputBusses")))
                .append("/")
                .append(collectionSize(quietField(meta, "mOutputBusses")))
                .append(" hatches=")
                .append(collectionSize(quietField(meta, "mInputHatches")))
                .append("/")
                .append(collectionSize(quietField(meta, "mOutputHatches")))
                .append("/")
                .append(collectionSize(quietField(meta, "mEnergyHatches")))
                .append("/")
                .append(collectionSize(quietField(meta, "mMaintenanceHatches")))
                .append("/")
                .append(collectionSize(quietField(meta, "mMufflerHatches")));
            try {
                for (Method method : meta.getClass()
                    .getMethods()) {
                    if (method.getParameterTypes().length != 0) {
                        continue;
                    }
                    String name = method.getName()
                        .toLowerCase(java.util.Locale.ROOT);
                    if (!name.contains("error") && !name.contains("reason") && !name.contains("problem")
                        && !name.contains("structure")) {
                        continue;
                    }
                    Class<?> type = method.getReturnType();
                    if (type != String.class && type != Boolean.TYPE && type != Integer.TYPE) {
                        continue;
                    }
                    try {
                        method.setAccessible(true);
                        Object value = method.invoke(meta);
                        if (value != null && !String.valueOf(value)
                            .isEmpty()) {
                            builder.append(' ')
                                .append(method.getName())
                                .append('=')
                                .append(value);
                        }
                    } catch (Throwable ignored) {
                        // optional method
                    }
                }
            } catch (Throwable ignored) {
                // optional method list
            }
        }
        return builder.toString();
    }

    private static void dumpStructureBlocks(PendingStructure pending) {
        try {
            for (int y = pending.cy; y <= pending.cy + 3; y++) {
                StringBuilder builder = new StringBuilder("  ESTRUTURA y=" + y + ":");
                for (int z = pending.cz - 2; z <= pending.cz; z++) {
                    for (int x = pending.cx - 1; x <= pending.cx + 1; x++) {
                        Block block = world.getBlock(x, y, z);
                        String name = block == null ? "?"
                            : String.valueOf(Block.blockRegistry.getNameForObject(block));
                        int colon = name.indexOf(':');
                        if (colon >= 0 && colon + 1 < name.length()) {
                            name = name.substring(colon + 1);
                        }
                        builder.append(' ')
                            .append(x - pending.cx)
                            .append(',')
                            .append(z - pending.cz)
                            .append('=')
                            .append(name)
                            .append('#')
                            .append(world.getBlockMetadata(x, y, z));
                    }
                }
                diz(builder.toString());
            }
        } catch (Throwable error) {
            callFail("blocos da estrutura", error);
        }
    }

    private static int collectionSize(Object value) {
        return value instanceof java.util.Collection ? ((java.util.Collection<?>) value).size() : -1;
    }

    private static Object quietField(Object target, String name) {
        Field field = quietFieldObject(target, name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field quietFieldObject(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Object quietCall(Object target, String name, Object... args) {
        if (target == null) {
            return null;
        }
        int count = args == null ? 0 : args.length;
        try {
            for (Method method : target.getClass()
                .getMethods()) {
                if (!method.getName()
                    .equals(name) || method.getParameterTypes().length != count) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                boolean compatible = true;
                for (int i = 0; i < count; i++) {
                    Object arg = args[i];
                    Class<?> param = params[i];
                    if (arg == null) {
                        if (param.isPrimitive()) {
                            compatible = false;
                            break;
                        }
                    } else if (!param.isInstance(arg) && !wrapper(param)
                        .isInstance(arg)) {
                        compatible = false;
                        break;
                    }
                }
                if (!compatible) {
                    continue;
                }
                method.setAccessible(true);
                return method.invoke(target, args);
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private static void powerMachines() {
        if (world == null || powerTargets.isEmpty()) {
            return;
        }
        for (int i = 0; i < powerTargets.size(); i++) {
            int[] position = powerTargets.get(i);
            TileEntity tile = world.getTileEntity(position[0], position[1], position[2]);
            if (tile == null) {
                continue;
            }
            try {
                EuMachine machine = EuMachine.Reflective.wrap(tile);
                long voltage = machine.maxVoltage();
                long amperage = machine.maxAmperage();
                if (voltage <= 0L || amperage <= 0L) {
                    continue;
                }
                long taken = machine.injectAmperes(voltage, amperage);
                if (taken <= 0L) {
                    for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                        taken = new EuMachine.Reflective(tile, direction).injectAmperes(voltage, amperage);
                        if (taken > 0L) {
                            break;
                        }
                    }
                }
                if (!powerDebugLogged) {
                    powerDebugLogged = true;
                    diz(
                        "POWER_DEBUG pos=" + position[0] + "," + position[1] + "," + position[2] + " V=" + voltage
                            + " A=" + amperage + " taken=" + taken + " valid="
                            + EuMachine.Reflective.matches(tile));
                }
            } catch (Throwable error) {
                if (!activityWarned) {
                    activityWarned = true;
                    callFail("alimentar maquina", error);
                }
            }
        }
    }

    private static void powerNetwork() {
        try {
            TileEntity controller = world.getTileEntity(5, BASE_Y + 1, Z_CABLE);
            TileEntity vault = world.getTileEntity(4, BASE_Y + 1, Z_CABLE);
            for (int i = 0; i < 400; i++) {
                if (controller instanceof TileEntityCalculatorController) {
                    ((TileEntityCalculatorController) controller).receiveEnergy(10000000, false);
                }
                if (vault instanceof TileEntityEnergyVault) {
                    ((TileEntityEnergyVault) vault).receiveEnergy(100000000, false);
                }
            }
        } catch (Throwable error) {
            callFail("energia da rede", error);
            falhar("nao enchi a energia da rede");
        }
    }

    private static Map<ItemKey, Long> buildStockToPlace() {
        Map<ItemKey, Long> rawNeed = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> tools = new LinkedHashMap<ItemKey, Long>();
        for (PlanTask task : tasks) {
            if (task.plan == null || !task.plan.isPossible()) {
                continue;
            }
            for (Map.Entry<ItemKey, Long> entry : task.plan.getItemsTaken()
                .entrySet()) {
                addCount(rawNeed, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
            }
            for (Map.Entry<ItemKey, Long> entry : task.plan.getMissingItems()
                .entrySet()) {
                addCount(rawNeed, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
            }
            for (ToolDetail detail : task.plan.getToolDetails()) {
                if (detail != null && detail.getTool() != null) {
                    addCount(tools, detail.getTool(), 4L);
                }
            }
        }
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : rawNeed.entrySet()) {
            long need = entry.getValue() == null ? 0L : entry.getValue().longValue();
            if (need > 0L) {
                int limit = 64;
                try {
                    ItemStack sample = entry.getKey()
                        .toStack(1);
                    if (sample != null && sample.getItem() != null) {
                        limit = Math.max(1, Math.min(64, sample.getItem()
                            .getItemStackLimit(sample)));
                    }
                } catch (Throwable ignored) {
                    // keep the default stack limit
                }
                long withMargin = limit <= 1 ? Math.min(Long.MAX_VALUE, need + 16L)
                    : need <= (Long.MAX_VALUE - 1024L) / 4L ? need * 4L + 1024L : Long.MAX_VALUE;
                addCount(stock, entry.getKey(), withMargin);
            }
        }
        for (Map.Entry<ItemKey, Long> entry : tools.entrySet()) {
            if (entry.getValue() != null && entry.getValue().longValue() > 0L) {
                addCount(stock, entry.getKey(), entry.getValue().longValue());
            }
        }
        return stock;
    }

    private static Map<FluidKey, Long> buildFluidsToPlace() {
        Map<FluidKey, Long> used = new LinkedHashMap<FluidKey, Long>();
        for (PlanTask task : tasks) {
            if (task.plan == null || !task.plan.isPossible()) {
                continue;
            }
            for (Map.Entry<FluidKey, Long> entry : task.plan.getFluidUsed()
                .entrySet()) {
                addFluidCount(used, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
            }
            for (Map.Entry<FluidKey, Long> entry : task.plan.getMissingFluids()
                .entrySet()) {
                addFluidCount(used, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
            }
        }
        Map<FluidKey, Long> result = new LinkedHashMap<FluidKey, Long>();
        for (Map.Entry<FluidKey, Long> entry : used.entrySet()) {
            long need = entry.getValue() == null ? 0L : entry.getValue().longValue();
            long withMargin = need <= (Long.MAX_VALUE - 100000L) / 4L ? need * 4L + 100000L : Long.MAX_VALUE;
            if (withMargin > 0L) {
                result.put(entry.getKey(), Long.valueOf(withMargin));
            }
        }
        try {
            Fluid water = FluidRegistry.WATER != null ? FluidRegistry.WATER : FluidRegistry.getFluid("water");
            FluidKey waterKey = water == null ? null : FluidKey.of(water, null);
            if (waterKey != null) {
                Long current = result.get(waterKey);
                long amount = Math.max(1000000L, current == null ? 0L : current.longValue());
                result.put(waterKey, Long.valueOf(amount));
            }
        } catch (Throwable error) {
            callFail("agua do estoque", error);
        }
        try {
            String[] commonGases = new String[] { "oxygen", "liquidoxygen", "nitrogen", "liquidnitrogen", "hydrogen" };
            for (String name : commonGases) {
                Fluid gas = FluidRegistry.getFluid(name);
                if (gas == null) {
                    continue;
                }
                FluidKey key = FluidKey.of(gas, null);
                Long current = result.get(key);
                long amount = Math.max(1000000L, current == null ? 0L : current.longValue());
                result.put(key, Long.valueOf(amount));
            }
        } catch (Throwable error) {
            callFail("gases do estoque", error);
        }
        return result;
    }

    private static void placeStockAndFluids() {
        Map<ItemKey, Long> stock = buildStockToPlace();
        Map<FluidKey, Long> fluids = buildFluidsToPlace();
        initialItems = new LinkedHashMap<ItemKey, Long>();
        initialFluids = new LinkedHashMap<FluidKey, Long>();
        NetworkView view = NetworkCache.view(world, anchorX, anchorY, anchorZ);
        if (view == null) {
            falhar("rede nao encontrada ao abastecer");
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
            ItemKey key = entry.getKey();
            long remaining = entry.getValue() == null ? 0L : entry.getValue().longValue();
            if (key == null || remaining <= 0L) {
                continue;
            }
            long placed = 0L;
            int guard = 0;
            while (remaining > 0L && guard++ < 10000) {
                int max = 64;
                try {
                    ItemStack stack = key.toStack(1);
                    if (stack != null && stack.getItem() != null) {
                        max = Math.max(1, Math.min(64, stack.getItem()
                            .getItemStackLimit(stack)));
                    }
                } catch (Throwable error) {
                    callFail("pilha " + describeKey(key), error);
                }
                int size = (int) Math.min(remaining, max);
                ItemStack offer = key.toStack(size);
                if (offer == null) {
                    diz("FALHA toStack nulo para " + describeKey(key));
                    break;
                }
                offer.stackSize = size;
                ItemStack left;
                try {
                    left = view.insert(offer, false);
                } catch (Throwable error) {
                    callFail("inserir " + describeKey(key), error);
                    break;
                }
                int moved = size - (left == null ? 0 : Math.max(0, left.stackSize));
                if (moved <= 0) {
                    falhar(
                        "estoque nao aceitou " + describeKey(key) + " restam=" + remaining + " (rede/depositos?)");
                    break;
                }
                placed += moved;
                remaining -= moved;
            }
            if (placed > 0L) {
                initialItems.put(key, Long.valueOf(placed));
            }
        }
        placeFluids(fluids);
        diz(
            "ESTOQUE colocado itens=" + initialItems.size()
                + " tipos="
                + stock.size()
                + " fluidos="
                + describeFluidMap(initialFluids, 160));
    }

    private static void placeFluids(Map<FluidKey, Long> fluids) {
        if (fluids == null || fluids.isEmpty()) {
            return;
        }
        TileEntity fluidVault = world.getTileEntity(3, BASE_Y + 1, Z_CABLE);
        if (!(fluidVault instanceof IFluidHandler)) {
            falhar("cofre de fluidos ausente em 3," + (BASE_Y + 1) + "," + Z_CABLE);
            return;
        }
        for (Map.Entry<FluidKey, Long> entry : fluids.entrySet()) {
            FluidKey key = entry.getKey();
            long amount = entry.getValue() == null ? 0L : entry.getValue().longValue();
            if (key == null || amount <= 0L || key.getFluid() == null) {
                continue;
            }
            long filled = fillHandler((IFluidHandler) fluidVault, key, amount);
            if (filled < amount) {
                diz("AVISO cofre de fluidos aceitou " + filled + "/" + amount + " de " + describeFluid(key));
            }
            if (filled > 0L) {
                addFluidCount(initialFluids, key, filled);
            }
        }
        try {
            Fluid water = FluidRegistry.WATER != null ? FluidRegistry.WATER : FluidRegistry.getFluid("water");
            FluidKey waterKey = water == null ? null : FluidKey.of(water, null);
            if (waterKey != null) {
                for (int[] tank : tanks) {
                    TileEntity tile = world.getTileEntity(tank[0], tank[1], tank[2]);
                    if (tile instanceof IFluidHandler) {
                        long filled = fillHandler((IFluidHandler) tile, waterKey, 1000000L);
                        if (filled > 0L) {
                            addFluidCount(initialFluids, waterKey, filled);
                        }
                    }
                }
            }
        } catch (Throwable error) {
            callFail("agua nos tanques", error);
        }
    }

    private static long fillHandler(IFluidHandler handler, FluidKey key, long amount) {
        long remaining = amount;
        long moved = 0L;
        int guard = 0;
        while (remaining > 0L && guard++ < 1000) {
            int chunk = (int) Math.min(remaining, 2_000_000_000L);
            FluidStack stack = new FluidStack(key.getFluid(), chunk);
            stack.tag = key.getTag();
            int accepted;
            try {
                accepted = handler.fill(ForgeDirection.UP, stack, true);
            } catch (Throwable error) {
                callFail("encher tanque " + describeFluid(key), error);
                break;
            }
            if (accepted <= 0) {
                break;
            }
            moved += accepted;
            remaining -= accepted;
        }
        return moved;
    }

    private static void printPlanResult(PlanResult result) {
        for (String line : result.lines) {
            diz(line);
        }
        if (result.error != null) {
            falhar("planejamento: " + result.error);
        }
        for (PlanTask task : result.tasks) {
            if (task.plan == null || !task.plan.isPossible()) {
                falhar("circuito " + task.label + " sem plano possivel");
            } else if (!task.plan.getMissingItems()
                .isEmpty()
                || !task.plan.getMissingFluids()
                    .isEmpty()) {
                falhar("plano " + task.label + " marcado possivel mas com faltas");
            }
        }
    }

    private static void startOrders() {
        if (tasks == null || tasks.isEmpty()) {
            falhar("nenhum pedido para executar");
            return;
        }
        final long elapsed = now() - startNanos;
        boolean havePossible = false;
        for (PlanTask task : tasks) {
            if (task.plan != null && task.plan.isPossible()) {
                havePossible = true;
                break;
            }
        }
        if (!havePossible) {
            diz("AVISO nenhum plano possivel; vou encerrar a fabrica");
        }
        // First make sure the network snapshot reflects the stock placed.
        try {
            NetworkView view = NetworkCache.view(world, anchorX, anchorY, anchorZ);
            if (view != null) {
                view.keepFresh(ProvaFabricaCircuito.class);
                view.list();
                view.readMissing();
            }
        } catch (Throwable error) {
            callFail("atualizar rede antes dos pedidos", error);
        }
        taskCursor = 0;
        currentTask = null;
        diz("INICIO_PEDIDOS tempo=" + (elapsed / 1_000_000_000L) + "s");
    }

    private static void nextOrder() {
        currentTask = null;
        orderStartedNanos = 0L;
        while (taskCursor < tasks.size()) {
            PlanTask task = tasks.get(taskCursor++);
            if (task == null || task.plan == null || !task.plan.isPossible() || task.finished || task.skipped) {
                continue;
            }
            if (taskCursor == 3 && now() - startNanos > HARD_LIMIT_NANOS - THIRD_ORDER_RESERVE_NANOS) {
                task.skipped = true;
                task.stateText = "pulado por tempo";
                diz("PEDIDO " + task.label + " pulado: falta menos de 90 s para o limite duro");
                continue;
            }
            currentTask = task;
            task.ordered = true;
            orderStartedNanos = now();
            orderStartedTick = tick;
            try {
                NetworkView view = NetworkCache.view(world, anchorX, anchorY, anchorZ);
                if (view != null) {
                    view.keepFresh(ProvaFabricaCircuito.class);
                    view.list();
                    view.readMissing();
                }
                task.job = ProcessingOrders.start(world, anchorX, anchorY, anchorZ, null, task.plan);
            } catch (Throwable error) {
                callFail("iniciar pedido " + task.label, error);
                task.job = null;
            }
            if (task.job == null) {
                task.finished = true;
                task.stateText = "falhou ao iniciar";
                falhar("pedido " + task.label + " nao iniciou (ProcessingOrders.start retornou nulo)");
                continue;
            }
            task.stateText = "executando";
            task.lastStep = -1;
            task.lastMoveTick = tick;
            task.lastWorkSignature = "";
            task.lastJobState = "";
            task.lastPrintedLine = "";
            task.progressHigh.clear();
            task.cancelRequestedTick = -1L;
            diz(
                "PEDIDO " + task.label + " iniciado id=" + task.job.id()
                    + " passos="
                    + task.plan.getSteps()
                        .size()
                    + " tempoRestante="
                    + remainingSeconds()
                    + "s");
            logStep(task, true);
            return;
        }
    }

    private static long remainingSeconds() {
        long left = HARD_LIMIT_NANOS - (now() - startNanos);
        return Math.max(0L, left / 1_000_000_000L);
    }

    private static void logStep(PlanTask task, boolean force) {
        if (task == null || task.plan == null || task.job == null) {
            return;
        }
        int index = task.job.stepIndex();
        List<CraftStep> steps = task.plan.getSteps();
        String line;
        if (index < 0 || index >= steps.size()) {
            if (!force) {
                return;
            }
            line = "PASSO " + task.label + " indice=" + index + "/" + steps.size() + " concluido="
                + task.job.isFinished();
        } else {
            CraftStep step = steps.get(index);
            String what = step.getRecipe()
                .isMachineRecipe() ? step.getRecipe()
                    .getMachineType() : "mesa";
            String output = describeKey(
                step.getRecipe()
                    .getOutputKey());
            List<ProcessingOrderJob.MachineUseView> uses = task.job.stepMachineUses(index);
            StringBuilder useText = new StringBuilder();
            for (ProcessingOrderJob.MachineUseView use : uses) {
                if (useText.length() > 0) {
                    useText.append(" | ");
                }
                useText.append(use.machineName)
                    .append(" ")
                    .append(use.recipeId)
                    .append(" ")
                    .append(use.runsDone)
                    .append("/")
                    .append(use.runsPlanned)
                    .append(" ")
                    .append(use.status)
                    .append(" calc=")
                    .append(use.place);
            }
            line = "PASSO " + task.label + " " + (index + 1) + "/" + steps.size()
                + " vezes="
                + step.getTimes()
                + " saida="
                + output
                + " maquina="
                + what
                + " estado="
                + task.job.state()
                + " entregue="
                + task.job.delivered()
                + "/"
                + task.job.currentTarget()
                + " execucoes="
                + useText
                + " feitas="
                + stepDone(task.job, index)
                + "/"
                + step.getTimes()
                + " esperaMaquina="
                + task.job.isWaitingForMachine()
                + " msg="
                + task.job.message();
        }
        if (!force && line.equals(task.lastPrintedLine)) {
            return;
        }
        task.lastPrintedLine = line;
        diz(line);
    }

    private static String workSignature(ProcessingOrderJob job) {
        if (job == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        builder.append(job.stepIndex())
            .append('|')
            .append(job.delivered())
            .append('|');
        Object progress = fieldNamed("progresso do pedido", job, "stepRunsDone");
        if (progress instanceof long[]) {
            long[] done = (long[]) progress;
            for (int i = 0; i < done.length; i++) {
                builder.append(done[i])
                    .append(',');
            }
        }
        builder.append('|');
        for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
            builder.append(use.stepIndex)
                .append('@')
                .append(use.calculatorX)
                .append(',')
                .append(use.calculatorY)
                .append(',')
                .append(use.calculatorZ)
                .append(':')
                .append(use.machineName)
                .append(':')
                .append(use.runsDone)
                .append('/')
                .append(use.runsPlanned)
                .append(';');
        }
        return builder.toString();
    }

    private static long stepDone(ProcessingOrderJob job, int index) {
        if (job == null || index < 0) {
            return 0L;
        }
        Object progress = fieldNamed("progresso do pedido", job, "stepRunsDone");
        if (progress instanceof long[]) {
            long[] done = (long[]) progress;
            return index < done.length ? done[index] : 0L;
        }
        return 0L;
    }

    private static boolean machineProgressMoved(PlanTask task, ProcessingOrderJob job) {
        if (world == null || task == null || job == null) {
            return false;
        }
        boolean moved = false;
        for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
            if (use.calculatorX == Integer.MIN_VALUE || use.calculatorY == Integer.MIN_VALUE
                || use.calculatorZ == Integer.MIN_VALUE) {
                continue;
            }
            TileEntity tile = world.getTileEntity(use.calculatorX, use.calculatorY, use.calculatorZ);
            if (!(tile instanceof TileEntityProcessingCalculator)) {
                continue;
            }
            MachineTarget target;
            try {
                target = ((TileEntityProcessingCalculator) tile).machineInFront();
            } catch (Throwable ignored) {
                continue;
            }
            if (target == null) {
                continue;
            }
            int progress;
            try {
                progress = target.progress();
            } catch (Throwable ignored) {
                continue;
            }
            if (progress <= 0) {
                continue;
            }
            String key = use.calculatorX + "," + use.calculatorY + "," + use.calculatorZ;
            Integer high = task.progressHigh.get(key);
            if (high == null || progress > high.intValue()) {
                task.progressHigh.put(key, Integer.valueOf(progress));
                moved = true;
            }
        }
        return moved;
    }


    private static void tickTasks() {
        if (currentTask == null) {
            nextOrder();
            return;
        }
        PlanTask task = currentTask;
        ProcessingOrderJob job = task.job;
        if (job == null) {
            task.finished = true;
            nextOrder();
            return;
        }
        try {
            int stepIndex = job.stepIndex();
            String work = workSignature(job);
            if (stepIndex != task.lastStep || !work.equals(task.lastWorkSignature)) {
                task.lastStep = stepIndex;
                task.lastWorkSignature = work;
                task.progressHigh.clear();
                task.lastMoveTick = tick;
                logStep(task, false);
            }
            if (machineProgressMoved(task, job)) {
                task.lastMoveTick = tick;
            }
            if ((tick % 200) == 0) {
                debugTick(task, job);
            }
            String jobState = job.state()
                .name();
            if (!jobState.equals(task.lastJobState)) {
                boolean hadState = !task.lastJobState.isEmpty();
                task.lastJobState = jobState;
                if (hadState && !"RUNNING".equals(jobState)) {
                    logStep(task, false);
                }
            }
            if (job.isFinished()) {
                task.finished = true;
                task.stateText = job.state()
                    .name();
                long seconds = orderStartedNanos <= 0L ? 0L : (now() - orderStartedNanos) / 1_000_000_000L;
                diz(
                    "PEDIDO " + task.label + " terminou estado=" + task.stateText + " entregue=" + job.delivered()
                        + " alvo=" + job.currentTarget() + " tempo=" + seconds + "s msg=" + job.message());
                if (job.state() == ProcessingOrderJob.State.DONE) {
                    completedTargets.add(task.key);
                    diz("CERTO pedido " + task.label + " concluido");
                } else if (!task.skipped) {
                    if (job.state() == ProcessingOrderJob.State.CANCELLED && task.cancelRequestedTick >= 0L) {
                        diz("AVISO pedido " + task.label + " cancelado por falta de movimento");
                    } else {
                        falhar("pedido " + task.label + " terminou " + task.stateText + " msg=" + job.message());
                    }
                }
                if (!job.stock()
                    .isEmpty() || job.pendingReturnCount() > 0L) {
                    diz(
                        "AVISO sobras no pedido " + task.label + " stock=" + job.stock()
                            .list()
                            .size() + " pendentes=" + job.pendingReturnCount());
                }
                currentTask = null;
                nextOrder();
                return;
            }
            if (task.cancelRequestedTick >= 0L) {
                if (tick - task.cancelRequestedTick >= CANCEL_WAIT_TICKS) {
                    falhar("pedido " + task.label + " nao terminou de devolver itens apos cancelamento");
                    task.stateText = "cancelamento pendente";
                    task.finished = true;
                    currentTask = null;
                    nextOrder();
                }
                return;
            }
            if (tick - task.lastMoveTick >= STALL_TICKS) {
                diagnostics(task);
                String reason = firstStuckReason(task);
                falhar("pedido " + task.label + " sem movimento por 60s: " + reason);
                try {
                    ProcessingOrders.cancelAll(world);
                } catch (Throwable error) {
                    callFail("cancelar pedido parado", error);
                }
                task.cancelRequestedTick = tick;
                task.lastMoveTick = tick;
                diz("AVISO pedido " + task.label + " parado 60s; cancelado motivo=" + reason);
            }
        } catch (Throwable error) {
            callFail("acompanhar pedido " + task.label, error);
            falhar("excecao acompanhando " + task.label);
            try {
                ProcessingOrders.cancelAll(world);
            } catch (Throwable ignored) {
                // already named above
            }
            task.finished = true;
            currentTask = null;
            nextOrder();
        }
    }

    private static void debugTick(PlanTask task, ProcessingOrderJob job) {
        try {
            StringBuilder builder = new StringBuilder();
            builder.append("DEBUG tick=")
                .append(tick)
                .append(" lastMove=")
                .append(tick - task.lastMoveTick)
                .append(" step=")
                .append(job.stepIndex() + 1)
                .append(" del=")
                .append(job.delivered())
                .append('/')
                .append(job.currentTarget())
                .append(" state=")
                .append(job.state())
                .append(" msg=")
                .append(job.message());
            for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
                builder.append(" | ")
                    .append(use.machineName)
                    .append(" ")
                    .append(use.runsDone)
                    .append('/')
                    .append(use.runsPlanned)
                    .append(' ')
                    .append(use.status)
                    .append(' ')
                    .append(use.place);
            }
            diz(builder.toString());
            for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
                if (use.calculatorX == Integer.MIN_VALUE) {
                    continue;
                }
                TileEntity calcTile = world.getTileEntity(use.calculatorX, use.calculatorY, use.calculatorZ);
                if (!(calcTile instanceof TileEntityProcessingCalculator)) {
                    continue;
                }
                MachineTarget target = ((TileEntityProcessingCalculator) calcTile).machineInFront();
                if (target == null) {
                    continue;
                }
                TileEntity machineTile = world.getTileEntity(
                    use.calculatorX,
                    use.calculatorY,
                    use.calculatorZ - 1);
                TileEntity generatorTile = world.getTileEntity(
                    use.calculatorX,
                    use.calculatorY - 1,
                    use.calculatorZ - 1);
                Object generatorMeta = generatorTile == null ? null : quietCall(generatorTile, "getMetaTileEntity");
                diz(
                    "  DEBUG_MAQ tipo=" + target.machineType() + " prog=" + target.progress() + "/" + target.maxProgress()
                        + " busy=" + target.busy() + " running=" + target.running() + " stall="
                        + Localized.translate(String.valueOf(target.stallReason(null))) + " EU="
                        + (machineTile == null ? "?" : quietCall(machineTile, "getStoredEU")) + "/"
                        + (machineTile == null ? "?" : quietCall(machineTile, "getEUCapacity")) + " V="
                        + (machineTile == null ? "?" : quietCall(machineTile, "getInputVoltage")) + " A="
                        + (machineTile == null ? "?" : quietCall(machineTile, "getInputAmperage")) + " gerV="
                        + (generatorMeta == null ? "?" : quietField(generatorMeta, "voltage")) + " gerTier="
                        + (generatorMeta == null ? "?" : quietField(generatorMeta, "voltageTier")) + " gerA="
                        + (generatorMeta == null ? "?" : quietField(generatorMeta, "amperage")) + " gerOut="
                        + (generatorTile == null ? "?" : quietCall(generatorTile, "getOutputVoltage")) + "/"
                        + (generatorTile == null ? "?" : quietCall(generatorTile, "getOutputAmperage")));
            }
        } catch (Throwable error) {
            if (!activityWarned) {
                activityWarned = true;
                callFail("depuracao periodica", error);
            }
        }
    }

    private static List<Object> snapshotTiles() {
        if (world == null) {
            return new ArrayList<Object>();
        }
        for (int attempt = 0; attempt < 10; attempt++) {
            try {
                return new ArrayList<Object>(world.loadedTileEntityList);
            } catch (ConcurrentModificationException ignored) {
                // the world list changed while it was copied; try again
            } catch (RuntimeException ignored) {
                // same, keep the diagnostics alive
            }
        }
        return new ArrayList<Object>();
    }

    private static String firstStuckReason(PlanTask task) {
        if (task == null || task.job == null || task.plan == null) {
            return "sem tarefa/job/plano";
        }
        ProcessingOrderJob job = task.job;
        try {
            List<CraftStep> steps = task.plan.getSteps();
            for (int i = 0; i < steps.size(); i++) {
                CraftStep step = steps.get(i);
                if (step == null || step.getRecipe() == null) {
                    continue;
                }
                int done = runsDoneForTask(task, i);
                long planned = step.getTimes();
                if (done >= planned) {
                    continue;
                }
                StringBuilder sb = new StringBuilder();
                sb.append("passo ").append(i)
                    .append(" maq=").append(step.getRecipe().isMachineRecipe() ? step.getRecipe().getMachineType() : "craft")
                    .append(" saida=").append(stageStepOutputName(step))
                    .append(" feito=").append(done).append("/").append(planned);
                List<ProcessingOrderJob.MachineUseView> uses = job.stepMachineUses(i);
                if (uses == null || uses.isEmpty()) {
                    sb.append(" sem uso/maquina atribuida");
                } else {
                    for (ProcessingOrderJob.MachineUseView use : uses) {
                        if (use == null) continue;
                        sb.append(" | uso calc=").append(use.place);
                        sb.append(" runs=").append(use.runsDone).append("/").append(use.runsPlanned);
                        sb.append(" status=").append(use.status);
                        sb.append(" maquina=").append(use.machineName);
                        try {
                            if (world != null && use.calculatorX != Integer.MIN_VALUE) {
                                TileEntity te = world.getTileEntity(use.calculatorX, use.calculatorY, use.calculatorZ);
                                if (te instanceof TileEntityProcessingCalculator) {
                                    TileEntityProcessingCalculator calc = (TileEntityProcessingCalculator) te;
                                    MachineTarget target = calc.machineInFront();
                                    if (target != null) {
                                        sb.append(" motivoMaquina=").append(String.valueOf(target.stallReason(null)));
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                            // best effort
                        }
                    }
                }
                sb.append(" jobMsg=").append(job.message());
                return sb.toString();
            }
        } catch (Throwable error) {
            return "erro ao explicar passo parado: " + error.getClass().getSimpleName();
        }
        return "nenhum passo incompleto encontrado; job=" + job.state().name() + " msg=" + job.message();
    }

    private static void diagnostics(PlanTask task) {
        ProcessingOrderJob job = task.job;
        diz(
            "SEM_MOVIMENTO pedido=" + task.label + " ticks=" + (tick - task.lastMoveTick) + " estado="
                + (job == null ? "sem job" : job.state()
                    .name()));
        if (job != null) {
            logStep(task, true);
            StringBuilder pending = new StringBuilder();
            for (Map.Entry<ItemKey, Long> entry : job.pendingItems()
                .entrySet()) {
                if (pending.length() > 0) {
                    pending.append(", ");
                }
                pending.append(entry.getValue())
                    .append("x ")
                    .append(describeKey(entry.getKey()));
            }
            diz(
                "  PEDIDO msg=" + job.message()
                    + " esperaMaquina="
                    + job.isWaitingForMachine()
                    + " pendentesItens={"
                    + pending
                    + "} pendentesFluidos="
                    + describeFluidMap(job.pendingFluids(), 120));
            try {
                diz(
                    "  MOTOR estado=" + job.engine()
                        .status() + " msg=" + job.engine()
                            .message()
                        + " entregue=" + job.engine()
                            .delivered());
            } catch (Throwable error) {
                callFail("explicacao do motor", error);
            }
        }
        dumpMachines(job);
        dumpChest(chestAX, chestAY, chestAZ, "bau A");
        dumpChest(chestBX, chestBY, chestBZ, "bau B");
        for (int[] tank : tanks) {
            dumpTank(tank[0], tank[1], tank[2]);
        }
        dumpTank(3, BASE_Y + 1, Z_CABLE);
        dumpNetwork();
        dumpPower();
    }

    private static void dumpNetwork() {
        try {
            NetworkCache.invalidate(world);
            NetworkView view = NetworkCache.view(world, anchorX, anchorY, anchorZ);
            if (view == null) {
                diz("  REDE ausente");
                return;
            }
            view.keepFresh(ProvaFabricaCircuito.class);
            view.readMissing();
            Map<ItemKey, Long> items = view.list();
            StringBuilder builder = new StringBuilder();
            for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(entry.getValue())
                    .append("x ")
                    .append(describeKey(entry.getKey()));
                if (builder.length() >= 280) {
                    builder.append("...");
                    break;
                }
            }
            diz("  REDE itens tipos=" + items.size() + " {" + builder + "}");
            NetworkFluids fluids = new NetworkFluids(view);
            StringBuilder fluidText = new StringBuilder();
            for (Map.Entry<TerminalFluidKey, Long> entry : fluids.list()
                .entrySet()) {
                if (fluidText.length() > 0) {
                    fluidText.append(", ");
                }
                fluidText.append(entry.getValue())
                    .append("mB ")
                    .append(
                        entry.getKey()
                            .getFluid() == null ? "?"
                                : entry.getKey()
                                    .getFluid()
                                    .getName());
                if (fluidText.length() >= 200) {
                    fluidText.append("...");
                    break;
                }
            }
            diz("  REDE fluidos {" + fluidText + "}");
        } catch (Throwable error) {
            callFail("conteudo da rede no diagnostico", error);
        }
    }

    private static void dumpMachines(ProcessingOrderJob job) {
        if (world == null) {
            return;
        }
        int shown = 0;
        try {
            for (Object object : snapshotTiles()) {
                if (!(object instanceof TileEntityProcessingCalculator)) {
                    continue;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) object;
                MachineTarget target;
                try {
                    target = calculator.machineInFront();
                } catch (Throwable error) {
                    callFail("maquina na frente da calculadora", error);
                    continue;
                }
                if (target == null) {
                    diz(
                        "  CALCULADORA " + calculator.xCoord + "," + calculator.yCoord + "," + calculator.zCoord
                            + " sem maquina na frente ("
                            + calculator.targetBlockName()
                            + ")");
                    continue;
                }
                TaughtRecipe recipe = null;
                if (job != null) {
                    int stepIndex = job.stepIndex();
                    List<CraftStep> steps = currentTask != null && currentTask.plan != null
                        ? currentTask.plan.getSteps()
                        : Collections.<CraftStep>emptyList();
                    if (stepIndex >= 0 && stepIndex < steps.size()) {
                        try {
                            recipe = MachineRecipes.fromCraftRecipe(
                                steps.get(stepIndex)
                                    .getRecipe());
                        } catch (Throwable error) {
                            callFail("receita ativa no diagnostico", error);
                        }
                    }
                }
                StringBuilder line = new StringBuilder();
                line.append(
                    "  MAQUINA calc=" + calculator.xCoord + "," + calculator.yCoord + "," + calculator.zCoord
                        + " id="
                        + target.id()
                        + " tipo="
                        + target.machineType()
                        + " volt="
                        + target.voltage()
                        + " ligada="
                        + target.powered()
                        + " disp="
                        + target.available()
                        + " ocupada="
                        + target.busy()
                        + " rodando="
                        + target.running()
                        + " progresso="
                        + target.progress()
                        + "/"
                        + target.maxProgress());
                diz(line.toString());
                diz(
                    "    CONTEUDO entrada=" + describeItemIntMap(target.storedItemContents()) + " saida="
                        + describeItemIntMap(target.outputContents()) + " ferramentas=" + compact(target.heldTools(), 120));
                diz(
                    "    FLUIDOS entrada=" + describeFluidIntMap(target.inputFluids()) + " saida="
                        + describeFluidIntMap(target.outputFluids()));
                TileEntity machineTile = world.getTileEntity(
                    calculator.xCoord,
                    calculator.yCoord,
                    calculator.zCoord - 1);
                if (machineTile != null) {
                    Object meta = quietCall(machineTile, "getMetaTileEntity");
                    Object map = meta == null ? null : quietCall(meta, "getRecipeMap");
                    diz(
                        "    MAQUINA_ESTADO " + machineTile.getClass()
                            .getSimpleName() + " meta="
                            + (meta == null ? "?"
                                : meta.getClass()
                                    .getSimpleName())
                            + " V=" + quietCall(machineTile, "getInputVoltage") + " A="
                            + quietCall(machineTile, "getInputAmperage") + " EU="
                            + quietCall(machineTile, "getStoredEU") + "/"
                            + quietCall(machineTile, "getEUCapacity") + " mapaAmp="
                            + (map == null ? "?" : quietCall(map, "getAmperage")) + " progTime="
                            + (meta == null ? "?" : quietField(meta, "mProgresstime")) + " maxProg="
                            + (meta == null ? "?" : quietField(meta, "mMaxProgresstime")) + " mEUt="
                            + (meta == null ? "?" : quietField(meta, "mEUt")) + " outputBlocked="
                            + (meta == null ? "?" : quietField(meta, "mOutputBlocked")));
                }
                TileEntity generatorTile = world.getTileEntity(
                    calculator.xCoord,
                    calculator.yCoord - 1,
                    calculator.zCoord - 1);
                if (generatorTile != null) {
                    Object generatorMeta = quietCall(generatorTile, "getMetaTileEntity");
                    String generatorName = generatorMeta == null ? ""
                        : generatorMeta.getClass()
                            .getSimpleName();
                    if (generatorName.contains("Generator")) {
                        diz(
                            "    GERADOR " + generatorName + " V="
                                + (generatorMeta == null ? "?" : quietField(generatorMeta, "voltage")) + " A="
                                + (generatorMeta == null ? "?" : quietField(generatorMeta, "amperage")) + " produzindo="
                                + (generatorMeta == null ? "?" : quietField(generatorMeta, "isProducing")) + " saiuV="
                                + quietCall(generatorTile, "getOutputVoltage") + " saiuA="
                                + quietCall(generatorTile, "getOutputAmperage"));
                    }
                }
                if (recipe != null) {
                    String refusal = target.refusal(recipe);
                    String stall = target.stallReason(recipe);
                    diz(
                        "    RECUSA=" + Localized.translate(refusal == null ? "" : refusal) + " PARADA="
                            + Localized.translate(stall == null ? "" : stall));
                }
                shown++;
                if (shown >= 40) {
                    break;
                }
            }
        } catch (Throwable error) {
            callFail("listar maquinas para diagnostico", error);
        }
        if (shown == 0) {
            diz("  MAQUINAS nenhuma calculadora carregada encontrada");
        }
    }

    private static String describeItemIntMap(Map<ItemKey, Integer> map) {
        StringBuilder builder = new StringBuilder();
        if (map != null) {
            for (Map.Entry<ItemKey, Integer> entry : map.entrySet()) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(entry.getValue())
                    .append("x ")
                    .append(describeKey(entry.getKey()));
                if (builder.length() > 140) {
                    builder.append("...");
                    break;
                }
            }
        }
        return builder.toString();
    }

    private static String describeFluidIntMap(Map<FluidKey, Integer> map) {
        StringBuilder builder = new StringBuilder();
        if (map != null) {
            for (Map.Entry<FluidKey, Integer> entry : map.entrySet()) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(entry.getValue())
                    .append("mB ")
                    .append(describeFluid(entry.getKey()));
                if (builder.length() > 120) {
                    builder.append("...");
                    break;
                }
            }
        }
        return builder.toString();
    }

    private static void dumpChest(int x, int y, int z, String what) {
        try {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof IInventory)) {
                diz("  " + what + " " + x + "," + y + "," + z + " sem inventario");
                return;
            }
            IInventory inventory = (IInventory) tile;
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < inventory.getSizeInventory(); i++) {
                ItemStack stack = inventory.getStackInSlot(i);
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(stack.stackSize)
                    .append("x ")
                    .append(describeKey(ItemKey.of(stack)));
                if (builder.length() >= 260) {
                    builder.append("...");
                    break;
                }
            }
            diz("  " + what + " " + x + "," + y + "," + z + " conteudo={" + builder + "}");
        } catch (Throwable error) {
            callFail("conteudo " + what, error);
        }
    }

    private static void dumpTank(int x, int y, int z) {
        try {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof IFluidHandler)) {
                diz("  TANQUE " + x + "," + y + "," + z + " sem IFluidHandler");
                return;
            }
            FluidTankInfo[] infos = ((IFluidHandler) tile).getTankInfo(ForgeDirection.UP);
            StringBuilder builder = new StringBuilder();
            if (infos != null) {
                for (FluidTankInfo info : infos) {
                    if (info == null || info.fluid == null) {
                        continue;
                    }
                    if (builder.length() > 0) {
                        builder.append(", ");
                    }
                    builder.append(info.fluid.getFluid() == null ? "?" : info.fluid.getFluid()
                        .getName())
                        .append("=")
                        .append(info.fluid.amount)
                        .append("mB/cap=")
                        .append(info.capacity);
                }
            }
            diz("  TANQUE " + x + "," + y + "," + z + " {" + builder + "}");
        } catch (Throwable error) {
            callFail("conteudo do tanque", error);
        }
    }

    private static void dumpPower() {
        try {
            TileEntity controller = world.getTileEntity(5, BASE_Y + 1, Z_CABLE);
            TileEntity vault = world.getTileEntity(4, BASE_Y + 1, Z_CABLE);
            long controllerEu = controller instanceof TileEntityCalculatorController
                ? ((TileEntityCalculatorController) controller).getEnergyStored()
                : -1L;
            long controllerMax = controller instanceof TileEntityCalculatorController
                ? ((TileEntityCalculatorController) controller).getMaxEnergyStored()
                : -1L;
            long vaultEu = vault instanceof TileEntityEnergyVault ? ((TileEntityEnergyVault) vault).getEnergyStored() : -1L;
            diz(
                "  ENERGIA controlador=" + controllerEu + "/" + controllerMax + " cofre=" + vaultEu);
        } catch (Throwable error) {
            callFail("energia no diagnostico", error);
        }
    }

    private static void tickPlanning() {
        if (planningDone) {
            planningCancel = true;
            PlanResult result = planningResult;
            if (result == null) {
                failFast("planejamento terminou sem resultado");
                return;
            }
            printPlanResult(result);
            tasks = result.tasks == null ? new ArrayList<PlanTask>() : result.tasks;
            if (isStructureStage()) {
                buildStructureStageSpecs();
            } else {
                buildMachineSpecs();
            }
            phase = 30;
            phaseStartedNanos = now();
            settleTicks = 0;
            return;
        }
        if (now() - planningStartedNanos > PLAN_TIMEOUT_NANOS + 60L * 1_000_000_000L) {
            planningCancel = true;
            failFast("tempo maximo do planejamento esgotado");
        }
    }

    /** Removes the robot-provided furnace fuel before the final emptiness check. */
    private static void clearFurnaceFuel() {
        for (MachineSpec spec : machineSpecs) {
            if (!"minecraft:furnace".equals(spec.type)) {
                continue;
            }
            try {
                TileEntity tile = world.getTileEntity(spec.x, BASE_Y, Z_MACHINE);
                if (tile instanceof TileEntityFurnace) {
                    ((TileEntityFurnace) tile).setInventorySlotContents(1, null);
                }
            } catch (Throwable error) {
                callFail("limpar combustivel da fornalha", error);
            }
        }
    }

    private static void collectExpected() {
        expectedItems.clear();
        expectedItems.putAll(initialItems);
        chanceItems.clear();
        expectedFluids.clear();
        expectedFluids.putAll(initialFluids);
        chanceFluids.clear();
        for (PlanTask task : tasks) {
            if (!task.finished || task.plan == null || !task.plan.isPossible()) {
                continue;
            }
            if (!completedTargets.contains(task.key)) {
                continue;
            }
            for (Map.Entry<ItemKey, Long> entry : task.plan.getItemsTaken()
                .entrySet()) {
                long amount = entry.getValue() == null ? 0L : entry.getValue().longValue();
                long left = expectedItems.get(entry.getKey()) == null ? 0L
                    : expectedItems.get(entry.getKey())
                        .longValue();
                expectedItems.put(entry.getKey(), Long.valueOf(Math.max(0L, left - amount)));
            }
            for (Map.Entry<ItemKey, Long> entry : task.plan.getItemsLeft()
                .entrySet()) {
                addCount(expectedItems, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
            }
            for (Map.Entry<FluidKey, Long> entry : task.plan.getFluidUsed()
                .entrySet()) {
                long amount = entry.getValue() == null ? 0L : entry.getValue().longValue();
                long left = expectedFluids.get(entry.getKey()) == null ? 0L
                    : expectedFluids.get(entry.getKey())
                        .longValue();
                expectedFluids.put(entry.getKey(), Long.valueOf(Math.max(0L, left - amount)));
            }
            for (Map.Entry<FluidKey, Long> entry : task.plan.getFluidsLeft()
                .entrySet()) {
                addFluidCount(
                    expectedFluids,
                    entry.getKey(),
                    entry.getValue() == null ? 0L : entry.getValue().longValue());
            }
            for (CraftStep step : task.plan.getSteps()) {
                CraftRecipe recipe = step.getRecipe();
                for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
                    if (output == null || output.getItem() == null || output.getChance() >= 10000) {
                        continue;
                    }
                    addCount(
                        chanceItems,
                        output.getItem(),
                        (long) output.getCount() * step.getTimes());
                }
                for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
                    if (output == null || output.getFluid() == null || output.getChance() >= 10000) {
                        continue;
                    }
                    addFluidCount(
                        chanceFluids,
                        output.getFluid(),
                        output.getAmount() * step.getTimes());
                }
            }
        }
    }

    private static void countAndReport() {
        Map<ItemKey, Long> actualItems = new LinkedHashMap<ItemKey, Long>();
        Map<FluidKey, Long> actualFluids = new LinkedHashMap<FluidKey, Long>();
        NetworkView view = null;
        try {
            NetworkCache.invalidate(world);
            view = NetworkCache.view(world, anchorX, anchorY, anchorZ);
            if (view != null) {
                view.keepFresh(ProvaFabricaCircuito.class);
                view.readMissing();
                for (Map.Entry<ItemKey, Long> entry : view.list()
                    .entrySet()) {
                    addCount(actualItems, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
                }
                NetworkFluids fluids = new NetworkFluids(view);
                for (Map.Entry<TerminalFluidKey, Long> entry : fluids.list()
                    .entrySet()) {
                    FluidKey key = FluidKey.of(
                        entry.getKey()
                            .getFluid(),
                        entry.getKey()
                            .getTag());
                    addFluidCount(actualFluids, key, entry.getValue() == null ? 0L : entry.getValue().longValue());
                }
            } else {
                falhar("rede sumiu na contagem final");
            }
        } catch (Throwable error) {
            callFail("contagem da rede", error);
            falhar("nao li a rede na contagem final");
        }
        // Items and fluids still inside machines are part of the accounting and must be empty.
        int nonEmptyMachines = 0;
        try {
            for (Object object : snapshotTiles()) {
                if (!(object instanceof TileEntityProcessingCalculator)) {
                    continue;
                }
                TileEntityProcessingCalculator calculator = (TileEntityProcessingCalculator) object;
                MachineTarget target = calculator.machineInFront();
                if (target == null) {
                    continue;
                }
                Map<ItemKey, Integer> stored = target.storedItemContents();
                Map<ItemKey, Integer> output = target.outputContents();
                Map<FluidKey, Integer> fluidIn = target.inputFluids();
                Map<FluidKey, Integer> fluidOut = target.outputFluids();
                boolean dirty = false;
                if (stored != null) {
                    for (Map.Entry<ItemKey, Integer> entry : stored.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                            addCount(actualItems, entry.getKey(), entry.getValue().longValue());
                            dirty = true;
                        }
                    }
                }
                if (output != null) {
                    for (Map.Entry<ItemKey, Integer> entry : output.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                            addCount(actualItems, entry.getKey(), entry.getValue().longValue());
                            dirty = true;
                        }
                    }
                }
                if (target.specialSlotItem() != null) {
                    addCount(actualItems, target.specialSlotItem(), 1L);
                    dirty = true;
                }
                if (fluidIn != null) {
                    for (Map.Entry<FluidKey, Integer> entry : fluidIn.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                            addFluidCount(actualFluids, entry.getKey(), entry.getValue().longValue());
                            dirty = true;
                        }
                    }
                }
                if (fluidOut != null) {
                    for (Map.Entry<FluidKey, Integer> entry : fluidOut.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                            addFluidCount(actualFluids, entry.getKey(), entry.getValue().longValue());
                            dirty = true;
                        }
                    }
                }
                if (dirty) {
                    nonEmptyMachines++;
                    diz(
                        "ERRADO maquina nao vazia em calc=" + calculator.xCoord + "," + calculator.yCoord + ","
                            + calculator.zCoord + " id=" + target.id() + " entrada=" + describeItemIntMap(stored)
                            + " saida=" + describeItemIntMap(output) + " fluidosIn=" + describeFluidIntMap(fluidIn)
                            + " fluidosOut=" + describeFluidIntMap(fluidOut));
                }
            }
        } catch (Throwable error) {
            callFail("maquinas vazias", error);
            falhar("nao conferi maquinas vazias");
        }
        if (nonEmptyMachines > 0) {
            falhas++;
        } else if (world != null) {
            diz("CERTO todas as maquinas estao vazias");
        }
        // Pending jobs / stock / pending items are also still material.
        try {
            List<ProcessingOrderJob> jobs = ProcessingOrders.jobs(world);
            if (jobs != null && !jobs.isEmpty()) {
                falhar("ainda ha pedidos ativos na contagem final: " + jobs.size());
                for (ProcessingOrderJob job : jobs) {
                    for (Map.Entry<ItemKey, Long> entry : job.stock()
                        .list()
                        .entrySet()) {
                        addCount(actualItems, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
                    }
                    for (Map.Entry<ItemKey, Long> entry : job.pendingItems()
                        .entrySet()) {
                        addCount(actualItems, entry.getKey(), entry.getValue() == null ? 0L : entry.getValue().longValue());
                    }
                    for (Map.Entry<FluidKey, Long> entry : job.pendingFluids()
                        .entrySet()) {
                        addFluidCount(
                            actualFluids,
                            entry.getKey(),
                            entry.getValue() == null ? 0L : entry.getValue().longValue());
                    }
                }
            }
        } catch (Throwable error) {
            callFail("pedidos ativos na contagem", error);
        }
        // Target circuits are there for every completed order.
        for (PlanTask task : tasks) {
            if (task.skipped) {
                diz("AVISO circuito " + task.label + " pulado por tempo (terceiro pedido)");
                continue;
            }
            if (!task.finished) {
                falhar("circuito " + task.label + " nao terminou");
                continue;
            }
            if (!completedTargets.contains(task.key)) {
                falhar("circuito " + task.label + " nao concluido ou ausente (estado " + task.stateText + ")");
                continue;
            }
            long count = actualItems.get(task.key) == null ? 0L : actualItems.get(task.key)
                .longValue();
            if (count >= 1L) {
                diz("CERTO circuito " + task.label + " presente na rede quantidade=" + count);
            } else {
                falhar("circuito " + task.label + " ausente na contagem final");
            }
        }
        // Compare everything to the plan deltas, allowing chance outputs only inside their bounds.
        int itemErrors = 0;
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
        keys.addAll(actualItems.keySet());
        keys.addAll(expectedItems.keySet());
        keys.addAll(chanceItems.keySet());
        for (ItemKey key : keys) {
            long expected = expectedItems.get(key) == null ? 0L : expectedItems.get(key)
                .longValue();
            long actual = actualItems.get(key) == null ? 0L : actualItems.get(key)
                .longValue();
            long allowed = chanceItems.get(key) == null ? 0L : chanceItems.get(key)
                .longValue();
            if (actual < expected || actual > expected + allowed) {
                if (itemErrors < 30) {
                    diz(
                        "ERRADO contagem item " + describeKey(key) + " esperado=" + expected + " encontrado=" + actual
                            + " chanceMax=" + allowed);
                }
                itemErrors++;
            }
        }
        if (itemErrors > 0) {
            falhas++;
            if (itemErrors > 30) {
                diz("ERRADO contagem itens com mais " + (itemErrors - 30) + " divergencias");
            }
        } else {
            diz("CERTO contagem de itens sem perda nem duplicacao");
        }
        int fluidErrors = 0;
        Set<FluidKey> fluidKeys = new LinkedHashSet<FluidKey>();
        fluidKeys.addAll(actualFluids.keySet());
        fluidKeys.addAll(expectedFluids.keySet());
        fluidKeys.addAll(chanceFluids.keySet());
        for (FluidKey key : fluidKeys) {
            long expected = expectedFluids.get(key) == null ? 0L : expectedFluids.get(key)
                .longValue();
            long actual = actualFluids.get(key) == null ? 0L : actualFluids.get(key)
                .longValue();
            long allowed = chanceFluids.get(key) == null ? 0L : chanceFluids.get(key)
                .longValue();
            if (actual < expected || actual > expected + allowed) {
                if (fluidErrors < 30) {
                    diz(
                        "ERRADO contagem fluido " + describeFluid(key) + " esperado=" + expected + " encontrado="
                            + actual + " chanceMax=" + allowed);
                }
                fluidErrors++;
            }
        }
        if (fluidErrors > 0) {
            falhas++;
            if (fluidErrors > 30) {
                diz("ERRADO contagem fluidos com mais " + (fluidErrors - 30) + " divergencias");
            }
        } else {
            diz("CERTO contagem de fluidos sem perda nem duplicacao");
        }
    }

    private static void finish(String reason) {
        if (active && phase == 99) {
            return;
        }
        active = false;
        phase = 99;
        stopReason = reason;
        if (STAGE != 999) {
            reportStage(falhas == 0, falhas == 0 ? reason : ("falhas=" + falhas + " motivo=" + reason));
        } else {
            // stage 999: also emit a summary line
            reportStage(falhas == 0, falhas == 0 ? reason : ("falhas=" + falhas + " motivo=" + reason));
        }
        diz("ENCERRANDO motivo=" + reason + " tempo=" + ((now() - startNanos) / 1_000_000_000L) + "s");
        diz("FIM falhas=" + falhas);
        if (!shutdownRequested && server != null) {
            shutdownRequested = true;
            try {
                server.initiateShutdown();
            } catch (Throwable error) {
                callFail("desligar servidor", error);
            }
        }
    }

    private static void failFast(String reason) {
        falhar(reason);
        finish(reason);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !active || phase == 99) {
            return;
        }
        try {
            tick++;
            powerMachines();
            tickStructures();
            if (phase == 0) {
                if (server == null) {
                    server = MinecraftServer.getServer();
                }
                if (world == null) {
                    world = server == null ? null : server.worldServerForDimension(0);
                }
                if (now() - startNanos > HARD_LIMIT_NANOS) {
                    falhar("limite duro de " + (HARD_LIMIT_NANOS / 60_000_000_000L) + " minutos atingido antes de comecar");
                    finish("limite");
                    return;
                }
                preparer = RecipePreparer.current();
                if (preparer == null) {
                    if ((tick % 40) == 1) {
                        diz("aguardando RecipePreparer aparecer");
                    }
                    return;
                }
                RecipePreparer.State stateNow = preparer.getState();
                if (stateNow == RecipePreparer.State.READY) {
                    diz(
                        "RECEITAS prontas relatorio=" + shortText(preparer.getReport()));
                    phase = 5;
                    phaseStartedNanos = now();
                    return;
                }
                if (stateNow == RecipePreparer.State.FAILED) {
                    failFast("RecipePreparer falhou: " + preparer.getReport());
                    return;
                }
                if (now() - startNanos > RECIPE_WAIT_NANOS) {
                    failFast("tempo de espera das receitas esgotado");
                    return;
                }
                if ((tick % 40) == 1) {
                    diz("aguardando RecipePreparer: " + preparer.getStatusMessage());
                }
                return;
            }
            if (now() - startNanos > HARD_LIMIT_NANOS) {
                if (planningThreadActive()) {
                    planningCancel = true;
                }
                if (world != null) {
                    try {
                        ProcessingOrders.cancelAll(world);
                    } catch (Throwable error) {
                        callFail("cancelar no limite duro", error);
                    }
                }
                falhar("limite duro de " + (HARD_LIMIT_NANOS / 60_000_000_000L) + " minutos atingido");
                finish("limite");
                return;
            }
            if (phase == 5) {
                prepareWorld();
                phase = 6;
                return;
            }
            if (phase == 6) {
                startPlanning();
                phase = 10;
                diz("PLANEJANDO circuitos com estoque bruto e maquinas suportadas");
                return;
            }
            if (phase == 10) {
                if ((tick % 20) == 0) {
                    loadChunksAround();
                }
                tickPlanning();
                return;
            }
            if (phase == 20) {
                // reserved for future setup
                phase = 30;
                return;
            }
            if (phase == 30) {
                if (world == null || fakePlayer == null) {
                    falhar("mundo ou jogador falso ausente na construcao");
                    finish("erro");
                    return;
                }
                buildNetwork();
                phase = 35;
                phaseStartedNanos = now();
                settleTicks = 0;
                diz("REDE construida estacoes=" + machineSpecs.size());
                return;
            }
            if (phase == 35) {
                settleTicks++;
                if (settleTicks < 20) {
                    return;
                }
                if (isStructureStage()) {
                    phase = 45;
                    phaseStartedNanos = now();
                    return;
                }
                placeStockAndFluids();
                phase = 40;
                phaseStartedNanos = now();
                return;
            }
            if (phase == 40) {
                startOrders();
                phase = 45;
                return;
            }
            if (phase == 45) {
                if ((tick % 40) == 0) {
                    loadChunksAround();
                }
                if (isStructureStage()) {
                    tickStructureStage();
                    return;
                }
                if (currentTask == null) {
                    nextOrder();
                } else {
                    tickTasks();
                }
                boolean allDone = true;
                for (PlanTask task : tasks) {
                    if (task.plan != null && task.plan.isPossible() && !task.finished && !task.skipped) {
                        allDone = false;
                        break;
                    }
                }
                if (currentTask == null && allDone) {
                    diz("TODOS_PEDIDOS terminados");
                    phase = 80;
                    finalStep = 0;
                    finalTicks = 0;
                }
                return;
            }
            if (phase == 80) {
                if (finalStep == 0) {
                    finalTicks++;
                    try {
                        List<ProcessingOrderJob> jobs = ProcessingOrders.jobs(world);
                        if (jobs != null && !jobs.isEmpty()) {
                            ProcessingOrders.cancelAll(world);
                            if (finalTicks < 80) {
                                return;
                            }
                        }
                    } catch (Throwable error) {
                        callFail("pedidos no encerramento", error);
                    }
                    if (finalTicks < 20) {
                        return;
                    }
                    clearFurnaceFuel();
                    collectExpected();
                    finalStep = 1;
                    finalTicks = 0;
                    return;
                }
                if (finalStep == 1) {
                    countAndReport();
                    finalStep = 2;
                    finish("fim");
                    return;
                }
                return;
            }
        } catch (Throwable error) {
            callFail("tick principal fase=" + phase, error);
            failFast("excecao no robo: " + error.getClass()
                .getSimpleName());
        }
    }

    private static boolean planningThreadActive() {
        return phase == 10 && !planningDone;
    }

    private static void start() {
        active = true;
        tick = 0;
        phase = 0;
        falhas = 0;
        startNanos = now();
        phaseStartedNanos = startNanos;
        stopReason = null;
        shutdownRequested = false;
        world = null;
        fakePlayer = null;
        server = MinecraftServer.getServer();
        preparer = null;
        rawStock = null;
        gtMaps = new LinkedHashMap<String, Object>();
        supportedTypes = new ArrayList<String>();
        tasks = new ArrayList<PlanTask>();
        machineSpecs = new ArrayList<MachineSpec>();
        tanks.clear();
        powerTargets.clear();
        pendingStructures.clear();
        generatorLogged = false;
        powerDebugLogged = false;
        currentTask = null;
        planningDone = false;
        planningCancel = false;
        planningResult = null;
        initialItems = new LinkedHashMap<ItemKey, Long>();
        initialFluids = new LinkedHashMap<FluidKey, Long>();
        completedTargets.clear();
        expectedItems.clear();
        chanceItems.clear();
        expectedFluids.clear();
        chanceFluids.clear();
        FIELDS.clear();
        METHODS.clear();
    }
}
