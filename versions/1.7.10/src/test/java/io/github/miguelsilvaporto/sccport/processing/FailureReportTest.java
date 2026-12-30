package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.diagnostics.SccReport;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeHost;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeNetwork;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

/** The report on a network with a stuck order and a broken foreign inventory. */
class FailureReportTest {

    @TempDir
    Path temp;

    @BeforeEach
    void setUp() {
        OrderShare.clear();
        SccLog.resetForTests();
        SccLog.configureForTests(
            temp.resolve("scc")
                .toFile(),
            1024 * 1024,
            5,
            128);
    }

    @AfterEach
    void tearDown() {
        OrderShare.clear();
        SccLog.resetForTests();
    }

    private static final class BrokenInventory extends TileEntity implements IInventory {

        @Override
        public int getSizeInventory() {
            throw new IllegalStateException("the foreign inventory is broken");
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            throw new IllegalStateException("the foreign inventory is broken");
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            throw new IllegalStateException("the foreign inventory is broken");
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            throw new IllegalStateException("the foreign inventory is broken");
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            throw new IllegalStateException("the foreign inventory is broken");
        }

        @Override
        public String getInventoryName() {
            return "broken";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }

    private static final class BrokenWorld implements StorageWorld {

        final TileEntityCable cable = new TileEntityCable();
        final BrokenInventory broken = new BrokenInventory();

        BrokenWorld() {
            cable.addPart(5, new ConnectorState());
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return (x == 0 || x == 1) && y == 0 && z == 0;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            if (x == 0 && y == 0 && z == 0) {
                return cable;
            }
            if (x == 1 && y == 0 && z == 0) {
                return broken;
            }
            return null;
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            return null;
        }

        @Override
        public boolean isNetworkNode(int x, int y, int z) {
            return x == 0 && y == 0 && z == 0;
        }

        @Override
        public boolean isCable(int x, int y, int z) {
            return x == 0 && y == 0 && z == 0;
        }

        @Override
        public Object worldKey() {
            return this;
        }
    }

    private ProcessingOrderJob stuckOrder(FakeNetwork network) {
        Item out = item("report_out");
        Item input = item("report_in");
        TaughtRecipe recipe = new TaughtRecipe(
            "report-recipe",
            "test:report_press",
            key(out),
            1,
            java.util.Collections.singletonList(RecipeIngredient.of(stack(input, 1), 1)));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(input), 1L);
        CraftPlan plan = OrderSafetyTest.plan(stack(out, 1), 1, stock, recipe);
        network.rawStorage.put(input, 1);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(77L, 0, 64, 0, "tester", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        job.tick(host);
        assertTrue(job.isWaitingForMachine(), "order must be stuck with no machine");
        return job;
    }

    @Test
    void reportShowsVersionsSettingsNetworksStuckOrdersEventsAndBrokenInventory() throws Exception {
        BrokenWorld world = new BrokenWorld();
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertNotNull(view);
        SccStory.record(
            view,
            SccStory.Kind.NETWORK_BUILT,
            view.nodeCount(),
            view.storages()
                .size());
        OrderSafetyWorld orderWorld = new OrderSafetyWorld();
        FakeNetwork network = orderWorld.network("report:0,64,0", 0, 64, 0);
        ProcessingOrderJob job = stuckOrder(network);
        SccStory.record(view, SccStory.Kind.ORDER_PLACED, job.id(), job.amount());

        SccReport.Data data = new SccReport.Data();
        data.networks.add(view);
        data.jobs.add(job);
        File folder = temp.resolve("report")
            .toFile();
        SccReport.Result result = SccReport.writeNowForTests(data, folder);
        assertTrue(result.ok(), String.valueOf(result.error()));
        assertNotNull(result.file());
        assertTrue(
            result.file()
                .getName()
                .startsWith("scc-report-"));
        String text = new String(
            Files.readAllBytes(
                result.file()
                    .toPath()),
            StandardCharsets.UTF_8);
        assertTrue(text.contains("mod=SCC - Super Cool Calculator (Unofficial Port) version="), text);
        assertTrue(text.contains("forge="));
        assertTrue(text.contains("gregtech="));
        assertTrue(text.contains("Settings:"));
        assertTrue(text.contains("powerFactor = "));
        assertTrue(text.contains("diagnostics.faultMessage="));
        assertTrue(text.contains("Tick times"));
        assertTrue(text.contains("Networks (1):"));
        assertTrue(text.contains("broken=1"), text);
        assertTrue(text.contains("Orders (1):"));
        assertTrue(text.contains("order=77"));
        assertTrue(text.contains("state=RUNNING"));
        assertTrue(text.contains("waiting=true"));
        assertTrue(text.contains("reason="));
        assertTrue(text.contains("Last events:"));
        assertTrue(text.contains("network built"));
        assertTrue(text.contains("step started"));
        assertTrue(text.contains("Last different faults"));
        assertTrue(text.contains("broken foreign storage") || text.contains("Left out foreign storage"), text);
        assertTrue(result.faults() >= 0L);
    }
}
