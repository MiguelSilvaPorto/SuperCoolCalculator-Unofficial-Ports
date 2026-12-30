/*
 * Plain default items, saved-settings tooltip and legacy scc_parts:be item restoration.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.ItemStorageConnector;
import io.github.miguelsilvaporto.sccport.block.ItemTransferCalculator;
import io.github.miguelsilvaporto.sccport.breaking.ItemBreakingCalculator;
import io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.processing.ItemProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.client.SettingsTooltipHandler;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;
import io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;

class SettingsItemBehaviorTest {

    @BeforeAll
    static void setUp() {
        WrenchTestSupport.init();
        try {
            net.minecraft.tileentity.TileEntity.addMapping(TileEntityInterface.class, "scc_test_settings_interface");
        } catch (IllegalArgumentException alreadyThere) {
            // Another test registered the same tile entity first.
        }
    }

    @AfterAll
    static void tearDown() {
        WrenchTestSupport.restoreStatics();
    }

    @Test
    void defaultSettingsArePlainItemsThatStackWithFreshOnes() {
        int checked = 0;
        for (Block block : WrenchTestSupport.allBlocks()) {
            int meta = WrenchTestSupport.defaultMeta(block);
            WrenchTestSupport.WorldTest world = WrenchTestSupport.WorldTest.create();
            TileEntity tile = null;
            if (block instanceof net.minecraft.block.ITileEntityProvider) {
                tile = ((net.minecraft.block.ITileEntityProvider) block).createNewTileEntity(world, meta);
            }
            if (tile == null) {
                continue;
            }
            world.putBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, block, meta, tile);
            List<ItemStack> drops = block
                .getDrops(world, WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, meta, 0);
            ItemStack own = null;
            Item ownItem = Item.getItemFromBlock(block);
            for (ItemStack stack : drops) {
                if (stack != null && stack.getItem() == ownItem) {
                    own = stack;
                    break;
                }
            }
            String label = block.getClass()
                .getName();
            if (block instanceof io.github.miguelsilvaporto.sccport.block.BlockCableCovered) {
                ItemStack plainCable = null;
                Item cableItem = Item.getItemFromBlock(SccPort.cable);
                for (ItemStack stack : drops) {
                    if (stack != null && stack.getItem() != null && stack.getItem() == cableItem) {
                        plainCable = stack;
                        break;
                    }
                }
                assertNotNull(plainCable, label + " must drop the plain cable item");
                assertNull(plainCable.getTagCompound(), label + " default item must be plain NBT-free");
                assertFalse(
                    BlockSettings.hasSavedSettings(plainCable),
                    label + " default item must not show saved settings");
                assertTrue(
                    plainCable.getItem()
                        .getItemStackLimit() >= 2,
                    label + " default item must stay stackable");
                checked++;
                continue;
            }
            assertNotNull(own, label + " must drop its own item");
            assertNull(own.getTagCompound(), label + " default item must be plain NBT-free");
            assertFalse(BlockSettings.hasSavedSettings(own), label + " default item must not show saved settings");
            if (!(block instanceof BlockVaultStorage)) {
                assertTrue(
                    own.getItem()
                        .getItemStackLimit() >= 2,
                    label + " default item must stay stackable");
            }
            checked++;
        }
        assertTrue(checked >= 30, "must check every tile-entity block, checked " + checked);

        // Defaults of the root-format items too.
        Item transferItem = Item.getItemFromBlock(SccPort.transferCalculator);
        assertNull(
            ItemTransferCalculator.stackFor(transferItem, new TransferSettings())
                .getTagCompound());
        Item processingItem = Item.getItemFromBlock(SccPort.processingCalculator);
        assertNull(
            ItemProcessingCalculator.stackFor(processingItem, new TileEntityProcessingCalculator().captureState())
                .getTagCompound());
        Item breakingItem = Item.getItemFromBlock(
            io.github.miguelsilvaporto.sccport.breaking.BreakingBlocks
                .block(io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC));
        assertNull(
            ItemBreakingCalculator.stackFor(breakingItem, new TileEntityBreakingCalculator().captureState())
                .getTagCompound());
        assertNull(
            ItemStorageConnector.createStack(new ConnectorState())
                .getTagCompound());
    }

    @Test
    void legacySccPartsItemRestoresSettingsAndContentsExactlyOnce() {
        BlockInterface block = (BlockInterface) PartsMod.blockInterface;
        TileEntityInterface source = new TileEntityInterface();
        source.setFilterEntry(0, "i:" + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE));
        source.setAmount(0, 42);
        source.addToBuffer(0, WrenchTestSupport.sampleStack(7));
        source.returns()
            .add(WrenchTestSupport.sampleStack(2));

        ItemStack legacy = PartBlockData.withTile(block, source);
        assertNotNull(PartBlockData.tagOf(legacy), "legacy item uses scc_parts:be");
        assertTrue(BlockSettings.hasSavedSettings(legacy), "legacy full tile item has saved settings");

        WrenchTestSupport.WorldTest world = WrenchTestSupport.WorldTest.create();
        WrenchTestSupport.TestPlayer player = WrenchTestSupport.TestPlayer.create(world);
        int meta = WrenchTestSupport.defaultMeta(block);
        TileEntityInterface placed = new TileEntityInterface();
        world.putBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, block, meta, placed);
        block.onBlockPlacedBy(world, WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z, player, legacy);

        assertEquals(source.copySettings(), placed.copySettings(), "legacy settings restored");
        int bufferCount = 0;
        for (ItemStack stack : placed.bufferSnapshot()) {
            if (stack != null && stack.getItem() == WrenchTestSupport.SAMPLE) {
                bufferCount += stack.stackSize;
            }
        }
        assertEquals(7, bufferCount, "legacy buffer restored once, never doubled");
        assertEquals(
            1,
            placed.returns()
                .size(),
            "legacy returns list restored once");
        assertEquals(
            2,
            placed.returns()
                .get(0).stackSize);
    }

    @Test
    void savedSettingsTooltipOnlyForRealSettingsAndBothLanguagesHaveIt() throws Exception {
        BlockInterface block = (BlockInterface) PartsMod.blockInterface;
        TileEntityInterface configured = new TileEntityInterface();
        configured.setFilterEntry(0, "i:" + WrenchTestSupport.itemName(WrenchTestSupport.SAMPLE));
        ItemStack settingsStack = BlockSettings.stackFor(block, configured);
        assertTrue(BlockSettings.hasSavedSettings(settingsStack));

        List<String> tooltip = new ArrayList<String>();
        new SettingsTooltipHandler().onItemTooltip(new ItemTooltipEvent(settingsStack, null, tooltip, false));
        assertEquals(1, tooltip.size());
        assertTrue(
            tooltip.get(0)
                .endsWith(StatCollector.translateToLocal("scc.tip.settings_saved")),
            "tooltip line must use the translated key");

        List<String> plainTooltip = new ArrayList<String>();
        new SettingsTooltipHandler()
            .onItemTooltip(new ItemTooltipEvent(new ItemStack(block), null, plainTooltip, false));
        assertTrue(plainTooltip.isEmpty(), "plain item must not show the saved-settings line");

        // Root-format items and receiver links count; vault store-only items do not.
        TransferSettings transfer = new TransferSettings();
        transfer.setEnergyMode(true);
        assertTrue(
            BlockSettings.hasSavedSettings(
                ItemTransferCalculator.stackFor(Item.getItemFromBlock(SccPort.transferCalculator), transfer)));
        ItemStack receiverItem = new ItemStack(
            Item.getItemFromBlock(io.github.miguelsilvaporto.sccport.terminal.TerminalMod.wirelessReceiver));
        new TileEntityWirelessReceiver().writeSettingsToItem(receiverItem);
        assertFalse(BlockSettings.hasSavedSettings(receiverItem), "unlinked receiver is plain");
        TileEntityWirelessReceiver receiver = new TileEntityWirelessReceiver();
        receiver.link(12, 70, -8, 0);
        ItemStack linked = new ItemStack(
            Item.getItemFromBlock(io.github.miguelsilvaporto.sccport.terminal.TerminalMod.wirelessReceiver));
        receiver.writeSettingsToItem(linked);
        assertTrue(BlockSettings.hasSavedSettings(linked), "linked receiver carries a saved link");

        BlockVaultStorage vault = VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC);
        ItemStack storeOnly = VaultStorage.withStore(vault, new NBTTagCompound());
        assertFalse(BlockSettings.hasSavedSettings(storeOnly), "a vault with only a store has no saved settings");
        NBTTagCompound connector = new NBTTagCompound();
        connector.setInteger("priority", 5);
        BlockSettings.putSettings(storeOnly, connector);
        assertTrue(BlockSettings.hasSavedSettings(storeOnly), "vault with saved settings shows the line");

        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        ItemStack controllerItem = BlockSettings.stackFor(SccPort.calculatorController, controller);
        assertFalse(BlockSettings.hasSavedSettings(controllerItem));
        controller.applyRecipeRule("pick\tkey\trecipe", "tester");
        controllerItem = BlockSettings.stackFor(SccPort.calculatorController, controller);
        assertTrue(BlockSettings.hasSavedSettings(controllerItem));

        // Both language files have the key and a real translation each.
        Path root = moduleRoot();
        String en = langValue(
            root.resolve("src/main/resources/assets/scc_unofficial/lang/en_US.lang"),
            "scc.tip.settings_saved");
        String pt = langValue(
            root.resolve("src/main/resources/assets/scc_unofficial/lang/pt_BR.lang"),
            "scc.tip.settings_saved");
        assertNotNull(en);
        assertNotNull(pt);
        assertFalse(en.isEmpty());
        assertFalse(pt.isEmpty());
        assertFalse(en.equals(pt), "en_US and pt_BR must both translate the key");
    }

    private static Path moduleRoot() {
        Path direct = Paths.get("")
            .toAbsolutePath();
        if (Files.isDirectory(direct.resolve("src/main/resources/assets"))) {
            return direct;
        }
        return direct.resolve("versions/1.7.10");
    }

    private static String langValue(Path file, String key) throws Exception {
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            int eq = line.indexOf('=');
            if (eq > 0 && line.substring(0, eq)
                .trim()
                .equals(key)) {
                return line.substring(eq + 1)
                    .trim();
            }
        }
        return null;
    }
}
