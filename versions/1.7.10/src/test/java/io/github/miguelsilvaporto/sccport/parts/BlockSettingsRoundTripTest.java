/*
 * Test that every registered block with a tile entity carries its settings and contents
 * through hand break, wrench dismantle and explosion, and restores both on placement.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.ItemStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.cosmos.BlockChronoDial;
import io.github.miguelsilvaporto.sccport.cosmos.BlockObservatory;
import io.github.miguelsilvaporto.sccport.cosmos.BlockPlanetarium;
import io.github.miguelsilvaporto.sccport.cosmos.BlockSkySensor;
import io.github.miguelsilvaporto.sccport.cosmos.SkySensorMode;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntityChronoDial;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntityObservatory;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntityPlanetarium;
import io.github.miguelsilvaporto.sccport.cosmos.TileEntitySkySensor;
import io.github.miguelsilvaporto.sccport.cradle.BlockGreatCradle;
import io.github.miguelsilvaporto.sccport.cradle.BlockMiniSun;
import io.github.miguelsilvaporto.sccport.cradle.BlockStellarCradle;
import io.github.miguelsilvaporto.sccport.cradle.TileEntityMiniSun;
import io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle;
import io.github.miguelsilvaporto.sccport.distributor.DistributorPos;
import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.facade.FacadeLook;
import io.github.miguelsilvaporto.sccport.gravity.TileEntityGravityLift;
import io.github.miguelsilvaporto.sccport.logic.TileEntityLogicCalculator;
import io.github.miguelsilvaporto.sccport.orbit.ConstellationPedestalBlock;
import io.github.miguelsilvaporto.sccport.orbit.TileEntityConstellationPedestal;
import io.github.miguelsilvaporto.sccport.processing.RecipeIngredient;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.QuarryEngine;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.github.miguelsilvaporto.sccport.terminal.ItemMonitor;
import io.github.miguelsilvaporto.sccport.terminal.ItemTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityMonitor;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.transfer.RedstoneMode;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;
import io.github.miguelsilvaporto.sccport.transfer.TransferMode;
import io.github.miguelsilvaporto.sccport.vault.TileEntityEnergyVault;
import io.github.miguelsilvaporto.sccport.vault.TileEntityFluidVault;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;
import io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage;
import io.github.miguelsilvaporto.sccport.vault.VaultFluidStore;
import io.github.miguelsilvaporto.sccport.vault.VaultItemStore;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;

class BlockSettingsRoundTripTest {

    private enum Mode {
        HAND,
        WRENCH,
        EXPLOSION
    }

    private static final class Contents {

        final Map<ItemKey, Long> items = new HashMap<ItemKey, Long>();
        final Map<String, Long> fluids = new HashMap<String, Long>();
        long energy;

        void add(ItemStack stack) {
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                return;
            }
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                return;
            }
            Long old = items.get(key);
            items.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + stack.stackSize));
        }

        void addFluid(String name, long amount) {
            if (amount <= 0L || name == null || name.isEmpty()) {
                return;
            }
            Long old = fluids.get(name);
            fluids.put(name, Long.valueOf((old == null ? 0L : old.longValue()) + amount));
        }

        void add(Contents other) {
            for (Map.Entry<ItemKey, Long> entry : other.items.entrySet()) {
                Long old = items.get(entry.getKey());
                items.put(
                    entry.getKey(),
                    Long.valueOf(
                        (old == null ? 0L : old.longValue()) + entry.getValue()
                            .longValue()));
            }
            for (Map.Entry<String, Long> entry : other.fluids.entrySet()) {
                Long old = fluids.get(entry.getKey());
                fluids.put(
                    entry.getKey(),
                    Long.valueOf(
                        (old == null ? 0L : old.longValue()) + entry.getValue()
                            .longValue()));
            }
            energy += other.energy;
        }

        @Override
        public String toString() {
            StringBuilder out = new StringBuilder();
            out.append("energy=")
                .append(energy)
                .append(", fluids=")
                .append(fluids)
                .append(", items=[");
            for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
                out.append(
                    WrenchTestSupport.itemName(
                        entry.getKey()
                            .getItem()))
                    .append('@')
                    .append(
                        entry.getKey()
                            .getDamage())
                    .append('x')
                    .append(entry.getValue())
                    .append(';');
            }
            out.append(']');
            return out.toString();
        }
    }

    private static final class Case {

        final String name;
        final java.util.function.BiConsumer<Block, TileEntity> augment;
        final java.util.function.Function<TileEntity, NBTTagCompound> settings;
        final java.util.function.Function<TileEntity, Contents> contents;
        final boolean custom;

        Case(String name, java.util.function.BiConsumer<Block, TileEntity> augment,
            java.util.function.Function<TileEntity, NBTTagCompound> settings,
            java.util.function.Function<TileEntity, Contents> contents, boolean custom) {
            this.name = name;
            this.augment = augment;
            this.settings = settings;
            this.contents = contents;
            this.custom = custom;
        }
    }

    private static final Map<Class<?>, Case> CASES = new LinkedHashMap<Class<?>, Case>();

    @BeforeAll
    static void setUp() {
        WrenchTestSupport.init();
        buildCases();
    }

    @AfterAll
    static void tearDown() {
        WrenchTestSupport.restoreStatics();
    }

    private static void buildCases() {
        CASES.clear();

        Case cable = new Case("cable", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityCable c = (TileEntityCable) tile;
                ConnectorState part = c.getPart(2);
                if (part != null) {
                    part.setExtractPriority(456);
                    part.setFilterReads(true);
                }
                TerminalPanelState storage = c.getPanel(3);
                if (storage != null && storage.monitorState() != null) {
                    storage.monitorState()
                        .setWatched(WrenchTestSupport.sampleStack(1));
                    storage.monitorState()
                        .setDisplay3d(true);
                }
                TerminalPanelState calc = c.getPanel(5);
                if (calc != null && calc.calculatorState() != null) {
                    calc.calculatorState()
                        .setReport("cable report");
                    calc.calculatorState()
                        .setSlot(2);
                    calc.calculatorState()
                        .setDisplay3d(true);
                }
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return new NBTTagCompound();
            }
        }, new java.util.function.Function<TileEntity, Contents>() {

            @Override
            public Contents apply(TileEntity tile) {
                return new Contents();
            }
        }, true);
        CASES.put(io.github.miguelsilvaporto.sccport.block.BlockCable.class, cable);
        CASES.put(io.github.miguelsilvaporto.sccport.block.BlockCableCovered.class, cable);
        CASES.put(io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal.class, plainCase());

        Case connector = new Case("storage connector", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                ConnectorState state = ((TileEntityStorageConnector) tile).state();
                state.setExtractPriority(41);
                state.setFilterReads(true);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                NBTTagCompound out = new NBTTagCompound();
                ((TileEntityStorageConnector) tile).state()
                    .save(out);
                out.removeTag("facing");
                return out;
            }
        }, null, false);
        CASES.put(BlockStorageConnector.class, connector);

        Case transfer = new Case("transfer calculator", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                io.github.miguelsilvaporto.sccport.transfer.TransferSettings s = ((TileEntityTransferCalculator) tile)
                    .settings();
                s.setMode(TransferMode.BOTH);
                s.setRedstone(RedstoneMode.HIGH);
                s.setCraftExports(true);
                s.setOrderLoud(true);
                s.sides()
                    .set(SideModes.ITEMS, 0, SideModes.IN);
                s.sides()
                    .set(SideModes.FLUIDS, 1, SideModes.OUT);
                s.sides()
                    .set(SideModes.CHEMICALS, 2, SideModes.BOTH);
                s.importList()
                    .setFilter(0, WrenchTestSupport.sampleStack(1));
                s.importList()
                    .setExact(0, true);
                s.importList()
                    .setFilter(1, new ItemStack(WrenchTestSupport.SAMPLE, 1, 1));
                s.importList()
                    .setTag(1, "ingotIron");
                s.importList()
                    .setFilter(2, new ItemStack(WrenchTestSupport.SAMPLE, 1, 2));
                s.importList()
                    .setFluid(2, true);
                s.importList()
                    .setFilter(3, new ItemStack(WrenchTestSupport.SAMPLE, 1, 3));
                s.importList()
                    .setDeny(3, true);
                s.importList()
                    .setKeep(3, 5);
                s.exportList()
                    .setFilter(0, new ItemStack(WrenchTestSupport.SAMPLE, 1, 4));
                s.exportList()
                    .setExact(0, true);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntityTransferCalculator) tile).settings()
                    .writeToNBT();
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator.class, transfer);
        CASES.put(io.github.miguelsilvaporto.sccport.block.BlockWallTransferCalculator.class, transfer);

        Case processing = new Case("processing calculator", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityProcessingCalculator p = (TileEntityProcessingCalculator) tile;
                List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
                ingredients.add(new RecipeIngredient(ItemKey.of(WrenchTestSupport.sampleStack(1)), 1, false));
                TaughtRecipe recipe = new TaughtRecipe(
                    "roundtrip",
                    TaughtRecipe.ANY_MACHINE,
                    ItemKey.of(WrenchTestSupport.sampleStack(1)),
                    1,
                    ingredients);
                p.recipeBook()
                    .set(p.tier(), 0, recipe);
                p.settings()
                    .setAutoDrain(true);
                p.settings()
                    .setLockMode(io.github.miguelsilvaporto.sccport.processing.ProcessingSettings.LockMode.REDSTONE);
                p.settings()
                    .setReverseInsert(true);
                p.settings()
                    .setFuelKeep(12);
                p.settings()
                    .setFuelFluidKeep(2000);
                p.settings()
                    .setModules(io.github.miguelsilvaporto.sccport.processing.ProcessingSettings.MODULE_ALL);
                p.settings()
                    .setAlsoJei(true);
                p.settings()
                    .setFuelEnergy(true);
                p.settings()
                    .sides()
                    .set(SideModes.ITEMS, 0, SideModes.IN);
                p.settings()
                    .sides()
                    .set(SideModes.FLUIDS, 1, SideModes.OUT);
                p.settings()
                    .sides()
                    .set(SideModes.CHEMICALS, 2, SideModes.BOTH);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntityProcessingCalculator) tile).captureState();
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator.class, processing);
        CASES.put(io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator.class, processing);

        Case breaking = new Case("breaking calculator", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityBreakingCalculator b = (TileEntityBreakingCalculator) tile;
                b.setOverdriveOn(true);
                b.setFilterEntry(1, "t:stone");
                setIntField(b, "odStep", 2);
                setIntField(b, "odCredit", 3);
                setBooleanField(b, "odStarved", true);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntityBreakingCalculator) tile).captureState();
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator.class, breaking);

        Case controller = new Case("calculator controller", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityCalculatorController c = (TileEntityCalculatorController) tile;
                String key = "i:" + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE);
                c.applyRecipeRule("pick\t" + key + "\trecipe-x", "tester");
                c.applyStandingRule(
                    "+i:" + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE)
                        + "\ti:"
                        + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE)
                        + "\t0\t1000\t2");
                c.setCompressMode(2);
                c.setOrderTimeoutSeconds(120);
                setControllerPriority(c, "fluids");
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                TileEntityCalculatorController c = (TileEntityCalculatorController) tile;
                NBTTagCompound out = new NBTTagCompound();
                out.setString(
                    "recipeRules",
                    c.recipeRules()
                        .encode());
                out.setString(
                    "standingOrders",
                    c.standingOrders()
                        .encode());
                out.setInteger("compressMode", c.compressMode());
                out.setInteger("orderTimeout", c.orderTimeoutSeconds());
                out.setString("upgradePriority", getControllerPriority(c));
                return out;
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController.class, controller);

        Case distributor = new Case("stellar distributor", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityStellarDistributor d = (TileEntityStellarDistributor) tile;
                d.setLinkedMode(true);
                d.setIncludeBatteries(true);
                d.cycleReserve();
                d.addLink(new DistributorPos(0, 5, 70, -3));
                d.toggleExcluded(new DistributorPos(0, 6, 70, -4));
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                TileEntityStellarDistributor d = (TileEntityStellarDistributor) tile;
                NBTTagCompound out = new NBTTagCompound();
                out.setBoolean("Linked", d.linkedMode());
                out.setBoolean("Batteries", d.includeBatteries());
                out.setInteger("Reserve", d.reserve());
                out.setString("Links", sortedPositions(d.links()));
                out.setString("Excluded", sortedPositions(d.excluded()));
                return out;
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor.class, distributor);

        Case skyHarvester = new Case("sky harvester", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntitySkyHarvester h = (TileEntitySkyHarvester) tile;
                h.core()
                    .setPhotonMode(true);
                h.core()
                    .setBeamsHidden(true);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                TileEntitySkyHarvester h = (TileEntitySkyHarvester) tile;
                NBTTagCompound out = new NBTTagCompound();
                out.setBoolean(
                    "Photon",
                    h.core()
                        .photonMode());
                out.setBoolean(
                    "BeamsHidden",
                    h.core()
                        .beamsHidden());
                return out;
            }
        }, null, false);
        CASES.put(BlockSkyHarvester.class, skyHarvester);
        CASES.put(io.github.miguelsilvaporto.sccport.sky.BlockGreatHarvester.class, skyHarvester);

        Case quarry = new Case("star quarry", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityStarQuarry q = (TileEntityStarQuarry) tile;
                QuarryEngine core = q.core();
                core.setField(QuarryEngine.F_WIDTH, 9);
                core.setField(QuarryEngine.F_LENGTH, 9);
                core.setField(QuarryEngine.F_DEPTH, 9);
                core.setField(QuarryEngine.F_AHEAD, 2);
                core.setField(QuarryEngine.F_SIDE, -2);
                core.setField(QuarryEngine.F_HEIGHT, 1);
                core.toggleRunning();
                core.toggleRefill();
                core.toggleReplaceFluids();
                core.receiveEnergy(1234);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                QuarryEngine core = ((TileEntityStarQuarry) tile).core();
                NBTTagCompound out = new NBTTagCompound();
                for (int i = 0; i < QuarryEngine.FIELDS; i++) {
                    out.setInteger("f" + i, core.field(i));
                }
                out.setBoolean("Running", core.running());
                out.setBoolean("Refill", core.refillPit());
                out.setBoolean("ReplaceFluids", core.replaceFluids());
                return out;
            }
        }, new java.util.function.Function<TileEntity, Contents>() {

            @Override
            public Contents apply(TileEntity tile) {
                Contents out = contentsOf(tile);
                out.energy += ((TileEntityStarQuarry) tile).core()
                    .energy();
                return out;
            }
        }, false);
        CASES.put(io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry.class, quarry);

        Case receiver = new Case(
            "wireless receiver",
            noAugment(),
            new java.util.function.Function<TileEntity, NBTTagCompound>() {

                @Override
                public NBTTagCompound apply(TileEntity tile) {
                    TileEntityWirelessReceiver r = (TileEntityWirelessReceiver) tile;
                    NBTTagCompound out = new NBTTagCompound();
                    if (r.link() != null) {
                        out.setInteger(
                            "x",
                            r.link()
                                .x());
                        out.setInteger(
                            "y",
                            r.link()
                                .y());
                        out.setInteger(
                            "z",
                            r.link()
                                .z());
                        out.setInteger(
                            "dim",
                            r.link()
                                .dimension());
                    }
                    return out;
                }
            },
            null,
            false);
        CASES.put(io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver.class, receiver);

        Case monitor = new Case("monitor", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityMonitor m = (TileEntityMonitor) tile;
                if (m.monitorKind() == MonitorKind.STORAGE) {
                    m.monitorState()
                        .setDisplay3d(true);
                } else if (m.monitorKind() == MonitorKind.CALCULATOR) {
                    m.calculatorState()
                        .setReport("test report");
                    m.calculatorState()
                        .setSlot(3);
                    m.calculatorState()
                        .setDisplay3d(true);
                }
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                TileEntityMonitor m = (TileEntityMonitor) tile;
                if (m.monitorKind() == MonitorKind.STORAGE) {
                    return m.monitorState()
                        .wallSettings();
                }
                if (m.monitorKind() == MonitorKind.CALCULATOR) {
                    NBTTagCompound out = m.calculatorState()
                        .wallSettings();
                    out.setString(
                        "Report",
                        m.calculatorState()
                            .report());
                    return out;
                }
                return new NBTTagCompound();
            }
        }, null, false);
        CASES.put(BlockMonitor.class, monitor);

        Case wirelessTransmitter = new Case(
            "wireless transmitter",
            noAugment(),
            new java.util.function.Function<TileEntity, NBTTagCompound>() {

                @Override
                public NBTTagCompound apply(TileEntity tile) {
                    return new NBTTagCompound();
                }
            },
            null,
            false);
        CASES.put(io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter.class, wirelessTransmitter);

        Case antenna = new Case(
            "network antenna",
            noAugment(),
            new java.util.function.Function<TileEntity, NBTTagCompound>() {

                @Override
                public NBTTagCompound apply(TileEntity tile) {
                    return new NBTTagCompound();
                }
            },
            null,
            false);
        CASES.put(io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna.class, antenna);

        // Parts with SettingsCardHost, and the plain storage/crafting terminals.
        CASES.put(io.github.miguelsilvaporto.sccport.parts.BlockInterface.class, settingsCardCase("interface"));
        CASES.put(io.github.miguelsilvaporto.sccport.parts.BlockRequester.class, settingsCardCase("requester"));
        CASES.put(io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter.class, settingsCardCase("emitter"));
        CASES.put(
            io.github.miguelsilvaporto.sccport.parts.BlockWallRedstoneEmitter.class,
            CASES.get(io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter.class));
        CASES.put(io.github.miguelsilvaporto.sccport.parts.BlockItemCollector.class, settingsCardCase("collector"));
        CASES.put(io.github.miguelsilvaporto.sccport.parts.BlockConstructor.class, settingsCardCase("constructor"));
        CASES.put(io.github.miguelsilvaporto.sccport.parts.BlockDestructor.class, settingsCardCase("destructor"));

        Case gravityLift = new Case("gravity lift", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityGravityLift lift = (TileEntityGravityLift) tile;
                setIntField(lift, "up", 7);
                lift.receiveEnergy(net.minecraftforge.common.util.ForgeDirection.UP, 1234, false);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                NBTTagCompound out = new NBTTagCompound();
                out.setInteger("LiftUp", ((TileEntityGravityLift) tile).up());
                return out;
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.gravity.BlockGravityLift.class, gravityLift);

        Case logicCalculator = new Case("logic calculator", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setString("plan", "SCCLOGIC1\nN 1 const 0 0 value=1\n");
                tile.readFromNBT(tag);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                NBTTagCompound out = new NBTTagCompound();
                out.setString("plan", ((TileEntityLogicCalculator) tile).planText());
                return out;
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator.class, logicCalculator);

        CASES.put(io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.parts.BlockToggleBus.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.crafter.BlockGreatCrafter.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.forge.BlockStarForge.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket.class, plainCase());
        CASES.put(io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator.class, plainCase());
        CASES.put(
            io.github.miguelsilvaporto.sccport.growth.BlockGrowthCalculator.class,
            new Case("growth calculator", (block, tile) -> {}, plainCase().settings, tile -> {
                Contents out = new Contents();
                ItemStack seed = ((io.github.miguelsilvaporto.sccport.growth.TileEntityGrowthCalculator) tile).content()
                    .getStackInSlot(0);
                if (seed != null) {
                    out.items.put(ItemKey.of(seed), Long.valueOf(seed.stackSize));
                }
                return out;
            }, false));

        Case skySensor = new Case("sky sensor", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntitySkySensor sensor = (TileEntitySkySensor) tile;
                sensor.setMode(SkySensorMode.HARVEST);
                sensor.setStar(SkyObject.BLUE_GIANT);
                sensor.setThreshold(63);
                sensor.setInvert(true);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntitySkySensor) tile).captureSettings();
            }
        }, null, false);
        CASES.put(BlockSkySensor.class, skySensor);

        Case chronoDial = new Case("chrono dial", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityChronoDial dial = (TileEntityChronoDial) tile;
                dial.setTimeMode(3);
                dial.setWeatherMode(2);
                dial.setHour(7);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntityChronoDial) tile).captureSettings();
            }
        }, null, false);
        CASES.put(BlockChronoDial.class, chronoDial);

        Case observatory = new Case("stellar observatory", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                NBTTagCompound root = new NBTTagCompound();
                root.setInteger("x", WrenchTestSupport.X);
                root.setInteger("y", WrenchTestSupport.Y);
                root.setInteger("z", WrenchTestSupport.Z);
                NBTTagCompound obs = new NBTTagCompound();
                obs.setLong("since", 4321L);
                int[] ring = new int[TileEntityObservatory.RING_SIZE[0]];
                ring[0] = 42;
                ring[3] = 9;
                obs.setIntArray("h0_0", ring);
                root.setTag("Obs", obs);
                ((TileEntityObservatory) tile).readFromNBT(root);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntityObservatory) tile).captureSettings();
            }
        }, null, false);
        CASES.put(BlockObservatory.class, observatory);

        Case planetarium = new Case("planetarium", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                ((TileEntityPlanetarium) tile).setProjection(false);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntityPlanetarium) tile).captureSettings();
            }
        }, null, false);
        CASES.put(BlockPlanetarium.class, planetarium);

        Case pedestal = new Case("constellation pedestal", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityConstellationPedestal pedestalTile = (TileEntityConstellationPedestal) tile;
                pedestalTile.setInventorySlotContents(0, WrenchTestSupport.sampleStack(1));
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return new NBTTagCompound();
            }
        }, null, false);
        CASES.put(ConstellationPedestalBlock.class, pedestal);

        Case vault = new Case("vault", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityVaultStorage v = (TileEntityVaultStorage) tile;
                v.state()
                    .setFlow(ConnectorState.Flow.EXPORT);
                v.state()
                    .setPriority(91);
                v.state()
                    .setExtractPriority(92);
                v.state()
                    .setFilterReads(true);
                v.state()
                    .filter()
                    .set(0, "i:" + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE));
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                NBTTagCompound out = new NBTTagCompound();
                ((TileEntityVaultStorage) tile).state()
                    .save(out);
                out.removeTag("facing");
                return out;
            }
        }, null, false);
        CASES.put(io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage.class, vault);

        Case wormholeGate = new Case("wormhole gate", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                ((TileEntityWormholeGate) tile).setLabel("Round Trip Gate");
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                NBTTagCompound out = new NBTTagCompound();
                String label = ((TileEntityWormholeGate) tile).label();
                if (!label.isEmpty()) {
                    out.setString("SccLabel", label);
                }
                return out;
            }
        }, null, false);
        CASES.put(BlockWormholeGate.class, wormholeGate);

        Case cradle = new Case("stellar cradle", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                TileEntityStellarCradle c = (TileEntityStellarCradle) tile;
                c.setInventorySlotContents(1, WrenchTestSupport.sampleStack(2));
                c.setFilter(0, WrenchTestSupport.SAMPLE);
                c.toggleFeeding();
                c.cycleKeep();
                c.toggleOrderFood();
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return ((TileEntityStellarCradle) tile).captureSettings();
            }
        }, null, false);
        CASES.put(BlockStellarCradle.class, cradle);
        CASES.put(BlockGreatCradle.class, cradle);

        Case miniSun = new Case("mini sun", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                ((TileEntityMiniSun) tile).setEnergy(50000);
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return new NBTTagCompound();
            }
        }, new java.util.function.Function<TileEntity, Contents>() {

            @Override
            public Contents apply(TileEntity tile) {
                Contents out = new Contents();
                out.energy = ((TileEntityMiniSun) tile).energy();
                return out;
            }
        }, false);
        CASES.put(BlockMiniSun.class, miniSun);
    }

    private static Case settingsCardCase(final String name) {
        return new Case(name, new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {
                if ("requester".equals(name)) {
                    ((TileEntityRequester) tile).toggleQuiet();
                } else if ("collector".equals(name)) {
                    ((TileEntityItemCollector) tile).setFilterBlacklist(true);
                } else if ("constructor".equals(name)) {
                    TileEntityConstructor constructor = (TileEntityConstructor) tile;
                    constructor.cycleMode();
                    constructor.cycleOrder();
                    constructor.filter()
                        .setBlacklist(true);
                } else if ("destructor".equals(name)) {
                    ((TileEntityDestructor) tile).setBlacklist(true);
                }
            }
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                if (tile instanceof SettingsCardHost) {
                    NBTTagCompound tag = ((SettingsCardHost) tile).copySettings();
                    return tag == null ? new NBTTagCompound() : tag;
                }
                return new NBTTagCompound();
            }
        }, null, false);
    }

    private static Case plainCase() {
        return new Case("plain", new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {}
        }, new java.util.function.Function<TileEntity, NBTTagCompound>() {

            @Override
            public NBTTagCompound apply(TileEntity tile) {
                return new NBTTagCompound();
            }
        }, null, false);
    }

    private static java.util.function.BiConsumer<Block, TileEntity> noAugment() {
        return new java.util.function.BiConsumer<Block, TileEntity>() {

            @Override
            public void accept(Block block, TileEntity tile) {}
        };
    }

    private static String sortedPositions(java.util.Set<DistributorPos> positions) {
        List<String> list = new ArrayList<String>();
        for (DistributorPos pos : positions) {
            list.add(pos.toString());
        }
        java.util.Collections.sort(list);
        return list.toString();
    }

    private static void setControllerPriority(TileEntityCalculatorController controller, String value) {
        setField(controller, "upgradePriority", value);
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = target.getClass()
                .getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void setIntField(Object target, String name, int value) {
        setField(target, name, Integer.valueOf(value));
    }

    private static void setBooleanField(Object target, String name, boolean value) {
        setField(target, name, Boolean.valueOf(value));
    }

    private static String getControllerPriority(TileEntityCalculatorController controller) {
        try {
            Field field = TileEntityCalculatorController.class.getDeclaredField("upgradePriority");
            field.setAccessible(true);
            return String.valueOf(field.get(controller));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean hasTile(Block block) {
        int meta = WrenchTestSupport.defaultMeta(block);
        if (block instanceof net.minecraft.block.ITileEntityProvider) {
            return true;
        }
        try {
            Method method = Block.class.getMethod("hasTileEntity", int.class);
            Object result = method.invoke(block, Integer.valueOf(meta));
            return result instanceof Boolean && ((Boolean) result).booleanValue();
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static WrenchTestSupport.Scenario prepare(Block block, Case c) {
        WrenchTestSupport.Scenario scenario = WrenchTestSupport.scenario(block);
        assertNotNull(
            scenario.tile,
            "fixture made no tile for " + block.getClass()
                .getName());
        c.augment.accept(block, scenario.tile);
        if (block instanceof io.github.miguelsilvaporto.sccport.block.BlockCableCovered
            && scenario.tile instanceof TileEntityCable) {
            if (!((TileEntityCable) scenario.tile)
                .setFacade(WrenchTestSupport.FACADE_BLOCK, WrenchTestSupport.FACADE_META)) {
                throw new AssertionError("could not set the facade on the covered cable round-trip");
            }
        }
        return scenario;
    }

    @Test
    void everyTileEntityBlockHasARoundTripCase() {
        List<String> missing = new ArrayList<String>();
        for (Block block : WrenchTestSupport.allBlocks()) {
            if (!hasTile(block)) {
                continue;
            }
            if (!CASES.containsKey(block.getClass())) {
                missing.add(
                    block.getClass()
                        .getName());
            }
        }
        assertTrue(missing.isEmpty(), "tile-entity blocks without settings/contents case: " + missing);
    }

    @Test
    void everyTileEntityBlockKeepsSettingsAndContentsAcrossHandWrenchAndExplosion() {
        int checked = 0;
        for (Block block : WrenchTestSupport.allBlocks()) {
            if (!hasTile(block)) {
                continue;
            }
            Case c = CASES.get(block.getClass());
            assertNotNull(
                c,
                "missing case for " + block.getClass()
                    .getName());
            if (c.custom) {
                for (Mode mode : Mode.values()) {
                    verifyCableRoundTrip(block, c, mode);
                }
                checked++;
                continue;
            }
            for (Mode mode : Mode.values()) {
                WrenchTestSupport.Scenario scenario = prepare(block, c);
                NBTTagCompound expectedSettings = c.settings.apply(scenario.tile);
                Contents expectedContents = c.contents == null ? contentsOf(scenario.tile)
                    : c.contents.apply(scenario.tile);
                List<ItemStack> drops = breakBlock(scenario, mode);
                assertRoundTrip(block, c, expectedSettings, expectedContents, drops, mode);
                checked++;
            }
        }
        assertTrue(checked >= Mode.values().length * 20, "too few tile-entity blocks checked: " + checked);
    }

    private static List<ItemStack> breakBlock(WrenchTestSupport.Scenario scenario, Mode mode) {
        if (mode == Mode.HAND) {
            return WrenchTestSupport.breakByHand(scenario);
        }
        if (mode == Mode.WRENCH) {
            float hitY = scenario.tile instanceof TileEntityCable ? 0.05F : 0.5F;
            boolean hadFacade = scenario.tile instanceof TileEntityCable
                && ((TileEntityCable) scenario.tile).hasFacade();
            boolean used = WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, hitY, 0.5F);
            assertTrue(
                used,
                "wrench refused " + scenario.block.getClass()
                    .getName());
            if (hadFacade) {
                assertFalse(
                    ((TileEntityCable) scenario.tile).hasFacade(),
                    "first wrench click must remove only the facade");
                assertEquals(
                    SccPort.cable,
                    scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                    "plain cable remains after removing the facade");
                assertTrue(
                    WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, hitY, 0.5F),
                    "second wrench click must dismantle the cable");
            }
            return WrenchTestSupport.received(scenario.player);
        }
        return breakByExplosion(scenario);
    }

    private static List<ItemStack> breakByExplosion(WrenchTestSupport.Scenario scenario) {
        Block block = scenario.block;
        List<ItemStack> collected = new ArrayList<ItemStack>();
        Method capture;
        try {
            capture = Block.class.getDeclaredMethod("captureDrops", boolean.class);
            capture.setAccessible(true);
            capture.invoke(block, Boolean.TRUE);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        try {
            block.dropBlockAsItemWithChance(
                scenario.world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                scenario.meta,
                1.0F,
                0);
            block.onBlockExploded(scenario.world, WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, null);
        } finally {
            try {
                @SuppressWarnings("unchecked")
                List<ItemStack> captured = (List<ItemStack>) capture.invoke(block, Boolean.FALSE);
                if (captured != null) {
                    for (ItemStack stack : captured) {
                        if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                            collected.add(stack.copy());
                        }
                    }
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        for (Entity entity : scenario.world.spawned) {
            if (entity instanceof EntityItem) {
                ItemStack stack = ((EntityItem) entity).getEntityItem();
                if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                    collected.add(stack.copy());
                }
            }
        }
        return collected;
    }

    private static void assertRoundTrip(Block block, Case c, NBTTagCompound expectedSettings, Contents expectedContents,
        List<ItemStack> drops, Mode mode) {
        Item blockItem = Item.getItemFromBlock(block);
        List<ItemStack> main = new ArrayList<ItemStack>();
        Contents actual = new Contents();
        for (ItemStack stack : drops) {
            if (stack != null && stack.getItem() == blockItem) {
                main.add(stack);
            } else {
                actual.add(stack);
            }
        }
        assertFalse(
            main.isEmpty(),
            block.getClass()
                .getName() + " ("
                + mode
                + ") dropped no block item; drops="
                + drops);
        NBTTagCompound restored = null;
        for (ItemStack stack : main) {
            WorldHolder holder = placeStack(block, stack);
            assertNotNull(
                holder.tile,
                block.getClass()
                    .getName() + " ("
                    + mode
                    + ") placed no tile");
            NBTTagCompound got = c.settings.apply(holder.tile);
            if (restored == null) {
                restored = got;
            } else {
                assertEquals(
                    restored,
                    got,
                    block.getClass()
                        .getName() + " split item settings differ");
            }
            Contents placed = c.contents == null ? contentsOf(holder.tile) : c.contents.apply(holder.tile);
            actual.add(placed);
        }
        assertEquals(
            expectedSettings,
            restored,
            block.getClass()
                .getName() + " ("
                + mode
                + ") settings after break/place");
        assertEquals(
            expectedContents.toString(),
            actual.toString(),
            block.getClass()
                .getName() + " ("
                + mode
                + ") contents after break/place");
        assertEquals(
            expectedContents.items,
            actual.items,
            block.getClass()
                .getName() + " ("
                + mode
                + ") item contents");
        assertEquals(
            expectedContents.fluids,
            actual.fluids,
            block.getClass()
                .getName() + " ("
                + mode
                + ") fluid contents");
        assertEquals(
            expectedContents.energy,
            actual.energy,
            block.getClass()
                .getName() + " ("
                + mode
                + ") energy contents");
    }

    private static final class WorldHolder {

        final WrenchTestSupport.WorldTest world;
        final WrenchTestSupport.TestPlayer player;
        final TileEntity tile;

        WorldHolder(WrenchTestSupport.WorldTest world, WrenchTestSupport.TestPlayer player, TileEntity tile) {
            this.world = world;
            this.player = player;
            this.tile = tile;
        }
    }

    private static WorldHolder placeStack(Block block, ItemStack stack) {
        WrenchTestSupport.WorldTest world = WrenchTestSupport.WorldTest.create();
        WrenchTestSupport.TestPlayer player = WrenchTestSupport.TestPlayer.create(world);
        int meta = WrenchTestSupport.defaultMeta(block);
        TileEntity tile = null;
        if (block instanceof net.minecraft.block.ITileEntityProvider) {
            tile = ((net.minecraft.block.ITileEntityProvider) block).createNewTileEntity(world, meta);
        }
        if (tile instanceof TileEntityFluidVault) {
            try {
                Field field = TileEntityFluidVault.class.getDeclaredField("stacks");
                field.setAccessible(true);
                field.set(tile, WrenchTestSupport.fluidStackFactory());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        world.putBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, block, meta, tile);
        block.onBlockPlacedBy(world, WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, player, stack);
        return new WorldHolder(
            world,
            player,
            world.getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
    }

    // ------------------------------------------------------------------------------------------
    // Cable: all parts and panels must survive on their own items, and the crafting grid drops.
    // ------------------------------------------------------------------------------------------

    private static NBTTagCompound cableSettings(TileEntityCable cable) {
        NBTTagCompound out = new NBTTagCompound();
        ConnectorState connector = cable.getPart(2);
        if (connector != null) {
            NBTTagCompound state = new NBTTagCompound();
            connector.save(state);
            state.removeTag("facing");
            out.setTag("Connector", state);
        }
        TerminalPanelState storage = cable.getPanel(3);
        if (storage != null && storage.monitorState() != null) {
            out.setTag(
                "StorageMonitor",
                storage.monitorState()
                    .wallSettings());
        }
        TerminalPanelState calc = cable.getPanel(5);
        if (calc != null && calc.calculatorState() != null) {
            NBTTagCompound tag = calc.calculatorState()
                .wallSettings();
            tag.setString(
                "Report",
                calc.calculatorState()
                    .report());
            out.setTag("CalculatorMonitor", tag);
        }
        if (cable.hasFacade()) {
            out.setString("FacadeBlock", FacadeBlocks.nameOf(cable.facadeBlock()));
            out.setInteger("FacadeMeta", cable.facadeMeta());
        }
        return out;
    }

    private static Contents cableGridContents(TileEntityCable cable) {
        Contents out = new Contents();
        TerminalPanelState crafting = cable.getPanel(1);
        if (crafting != null && crafting.gridState() != null) {
            for (int i = 0; i < CraftingGridState.SLOTS; i++) {
                out.add(
                    crafting.gridState()
                        .stack(i));
            }
        }
        return out;
    }

    private static void verifyCableRoundTrip(Block block, Case c, Mode mode) {
        WrenchTestSupport.Scenario scenario = prepare(block, c);
        TileEntityCable original = (TileEntityCable) scenario.tile;
        NBTTagCompound expectedSettings = cableSettings(original);
        Contents expectedGrid = cableGridContents(original);
        Block originalFacade = original.hasFacade() ? original.facadeBlock() : null;
        int originalFacadeMeta = original.facadeMeta();
        List<ItemStack> drops = breakBlock(scenario, mode);

        Item cableItem = Item.getItemFromBlock(
            block instanceof io.github.miguelsilvaporto.sccport.block.BlockCableCovered ? SccPort.cable : block);
        ItemStack mainCable = null;
        List<ItemStack> connector = new ArrayList<ItemStack>();
        List<ItemStack> craftingPanel = new ArrayList<ItemStack>();
        List<ItemStack> storagePanel = new ArrayList<ItemStack>();
        List<ItemStack> craftingMonitorPanel = new ArrayList<ItemStack>();
        List<ItemStack> calculatorMonitorPanel = new ArrayList<ItemStack>();
        List<ItemStack> facadeDrops = new ArrayList<ItemStack>();
        Contents gridDrops = new Contents();
        for (ItemStack stack : drops) {
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                continue;
            }
            if (stack.getItem() == cableItem && mainCable == null) {
                mainCable = stack;
            } else if (stack.getItem() == Item.getItemFromBlock(SccPort.storageConnector)) {
                connector.add(stack);
            } else if (stack.getItem() == Item.getItemFromBlock(TerminalMod.wallCraftingTerminal)) {
                craftingPanel.add(stack);
            } else if (stack.getItem() == Item.getItemFromBlock(TerminalMod.storageMonitor)) {
                storagePanel.add(stack);
            } else if (stack.getItem() == Item.getItemFromBlock(TerminalMod.craftingMonitor)) {
                craftingMonitorPanel.add(stack);
            } else if (stack.getItem() == Item.getItemFromBlock(TerminalMod.calculatorMonitor)) {
                calculatorMonitorPanel.add(stack);
            } else if (stack.getItem() == Item.getItemFromBlock(TerminalMod.wallTerminal)) {
                // not used by the fixture
            } else if (stack.getItem() instanceof FacadeItem) {
                facadeDrops.add(stack);
            } else {
                gridDrops.add(stack);
            }
        }
        assertNotNull(mainCable, "cable (" + mode + ") dropped no cable item: " + drops);
        if (originalFacade == null) {
            assertTrue(facadeDrops.isEmpty(), "cable (" + mode + ") dropped a facade that was not there");
        } else {
            assertEquals(1, facadeDrops.size(), "cable (" + mode + ") must drop its facade exactly once");
            FacadeLook look = FacadeItem.lookOf(facadeDrops.get(0));
            assertNotNull(look, "cable (" + mode + ") dropped an unreadable facade");
            assertEquals(originalFacade, look.block(), "cable (" + mode + ") facade block");
            assertEquals(originalFacadeMeta, look.meta(), "cable (" + mode + ") facade metadata");
        }
        assertFalse(connector.isEmpty(), "cable (" + mode + ") dropped no connector item");
        assertFalse(craftingPanel.isEmpty(), "cable (" + mode + ") dropped no crafting panel item");
        assertFalse(storagePanel.isEmpty(), "cable (" + mode + ") dropped no storage monitor item");
        assertFalse(craftingMonitorPanel.isEmpty(), "cable (" + mode + ") dropped no crafting monitor item");
        assertFalse(calculatorMonitorPanel.isEmpty(), "cable (" + mode + ") dropped no calculator monitor item");
        assertEquals(expectedGrid.toString(), gridDrops.toString(), "cable (" + mode + ") crafting grid drops");

        WrenchTestSupport.WorldTest world = WrenchTestSupport.WorldTest.create();
        WrenchTestSupport.TestPlayer player = WrenchTestSupport.TestPlayer.create(world);
        int meta = BlockCable.META_CABLE;
        TileEntity tile = ((net.minecraft.block.ITileEntityProvider) block).createNewTileEntity(world, meta);
        world.putBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, block, meta, tile);
        block.onBlockPlacedBy(world, WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, player, mainCable);
        // Re-attach each part on the side the fixture used.
        ItemStorageConnector connectorItem = new ItemStorageConnector(SccPort.storageConnector);
        assertTrue(
            connectorItem.onItemUse(
                connector.get(0)
                    .copy(),
                player,
                world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                2,
                0.5F,
                0.5F,
                0.5F),
            "connector item did not attach to cable (" + mode + ")");
        ItemTerminalPanel wallCraftingItem = new ItemTerminalPanel(TerminalMod.wallCraftingTerminal);
        assertTrue(
            wallCraftingItem.onItemUse(
                craftingPanel.get(0)
                    .copy(),
                player,
                world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                1,
                0.5F,
                0.5F,
                0.5F),
            "crafting panel item did not attach to cable (" + mode + ")");
        ItemMonitor storageItem = new ItemMonitor(TerminalMod.storageMonitor);
        assertTrue(
            storageItem.onItemUse(
                storagePanel.get(0)
                    .copy(),
                player,
                world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                3,
                0.5F,
                0.5F,
                0.5F),
            "storage monitor item did not attach to cable (" + mode + ")");
        ItemMonitor craftingMonitorItem = new ItemMonitor(TerminalMod.craftingMonitor);
        assertTrue(
            craftingMonitorItem.onItemUse(
                craftingMonitorPanel.get(0)
                    .copy(),
                player,
                world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                4,
                0.5F,
                0.5F,
                0.5F),
            "crafting monitor item did not attach to cable (" + mode + ")");
        ItemMonitor calculatorItem = new ItemMonitor(TerminalMod.calculatorMonitor);
        assertTrue(
            calculatorItem.onItemUse(
                calculatorMonitorPanel.get(0)
                    .copy(),
                player,
                world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                5,
                0.5F,
                0.5F,
                0.5F),
            "calculator monitor item did not attach to cable (" + mode + ")");
        TileEntityCable restored = (TileEntityCable) world
            .getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
        assertNotNull(restored, "cable (" + mode + ") was not placed");
        if (originalFacade != null) {
            assertTrue(restored.setFacade(originalFacade, originalFacadeMeta), "could not restore the facade");
        }
        assertEquals(expectedSettings, cableSettings(restored), "cable (" + mode + ") settings after reattach");
        Contents restoredGrid = cableGridContents(restored);
        restoredGrid.add(gridDrops);
        assertEquals(expectedGrid.items, restoredGrid.items, "cable (" + mode + ") grid contents conserved");
    }

    // ------------------------------------------------------------------------------------------
    // Contents snapshot (tile inventory before break; item/fluid/energy stores stay in the item)
    // ------------------------------------------------------------------------------------------

    private static Contents contentsOf(TileEntity tile) {
        Contents out = new Contents();
        if (tile == null) {
            return out;
        }
        if (tile instanceof TileEntityVaultStorage) {
            if (tile instanceof TileEntityItemVault) {
                VaultItemStore store = ((TileEntityItemVault) tile).itemStore();
                for (VaultItemStore.Entry entry : store.entries()) {
                    Long old = out.items.get(entry.key());
                    out.items.put(entry.key(), Long.valueOf((old == null ? 0L : old.longValue()) + entry.count()));
                }
            } else if (tile instanceof TileEntityFluidVault) {
                VaultFluidStore store = ((TileEntityFluidVault) tile).fluidStore();
                for (VaultFluidStore.Entry entry : store.entries()) {
                    out.addFluid(
                        entry.key()
                            .getName(),
                        entry.amount());
                }
            } else if (tile instanceof TileEntityEnergyVault) {
                out.energy += ((TileEntityEnergyVault) tile).storedExact();
            }
            return out;
        }
        if (tile instanceof TileEntityCalculatorController) {
            out.energy += ((TileEntityCalculatorController) tile).getEnergyStored();
            return out;
        }
        if (tile instanceof TileEntityGravityLift) {
            out.energy += ((TileEntityGravityLift) tile).energy();
            return out;
        }
        if (tile instanceof TileEntityStarQuarry) {
            TileEntityStarQuarry q = (TileEntityStarQuarry) tile;
            for (int i = 0; i < q.getSizeInventory(); i++) {
                out.add(q.getStackInSlot(i));
            }
            for (ItemStack stack : q.core()
                .overflow()) {
                out.add(stack);
            }
            return out;
        }
        if (tile instanceof TileEntityTerminalPanel) {
            TileEntityTerminalPanel panel = (TileEntityTerminalPanel) tile;
            if (panel.gridState() != null) {
                for (int i = 0; i < CraftingGridState.SLOTS; i++) {
                    out.add(
                        panel.gridState()
                            .stack(i));
                }
            }
            return out;
        }
        if (tile instanceof TileEntityCraftingTerminal) {
            CraftingGridState grid = ((TileEntityCraftingTerminal) tile).gridState();
            for (int i = 0; i < CraftingGridState.SLOTS; i++) {
                out.add(grid.stack(i));
            }
            return out;
        }
        if (tile instanceof TileEntityNetworkAntenna) {
            addUpgradeItems(out, ((TileEntityNetworkAntenna) tile).rangeState());
            return out;
        }
        if (tile instanceof TileEntityWirelessTransmitter) {
            addUpgradeItems(out, ((TileEntityWirelessTransmitter) tile).rangeState());
            return out;
        }
        if (tile instanceof IInventory) {
            IInventory inv = (IInventory) tile;
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                out.add(inv.getStackInSlot(i));
            }
        }
        if (tile instanceof TileEntityInterface) {
            for (ItemStack stack : ((TileEntityInterface) tile).returns()) {
                out.add(stack);
            }
        }
        return out;
    }

    private static void addUpgradeItems(Contents out, io.github.miguelsilvaporto.sccport.wireless.WirelessRange range) {
        if (range.rangeUpgrades() > 0) {
            out.add(new ItemStack(TierItems.RANGE_UPGRADE, range.rangeUpgrades()));
        }
        if (range.infinite()) {
            out.add(new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1));
        }
        if (range.dimensional()) {
            out.add(new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1));
        }
    }
}
