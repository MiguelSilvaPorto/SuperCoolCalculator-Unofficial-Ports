package io.github.miguelsilvaporto.sccport.transfer;

import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.stackable;
import static io.github.miguelsilvaporto.sccport.transfer.TransferTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.ItemTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class TileEntityTransferCalculatorTest {

    static {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityTransferCalculator.class, "scc_test_transfer_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the same test mapping first.
        }
    }

    @Test
    void metadataCarriesFacingAndActiveForAllSixDirections() {
        for (int facing = 0; facing < 6; facing++) {
            int inactive = BlockTransferCalculator.metadata(facing, false);
            int active = BlockTransferCalculator.metadata(facing, true);
            assertEquals(facing, BlockTransferCalculator.facingOf(inactive));
            assertEquals(facing, BlockTransferCalculator.facingOf(active));
            assertFalse(BlockTransferCalculator.isActive(inactive));
            assertTrue(BlockTransferCalculator.isActive(active));
        }
        assertEquals(2, BlockTransferCalculator.facingOf(10));
        assertEquals(
            net.minecraftforge.common.util.ForgeDirection.NORTH.ordinal(),
            BlockTransferCalculator.facingOf(7));
        assertEquals(
            net.minecraftforge.common.util.ForgeDirection.NORTH.ordinal(),
            BlockTransferCalculator.facingOf(15));
        assertEquals(
            net.minecraftforge.common.util.ForgeDirection.NORTH.ordinal(),
            BlockTransferCalculator.metadata(-1, false));
        assertEquals(BlockTransferCalculator.metadata(5, true), 5 | BlockTransferCalculator.META_ACTIVE);
    }

    @Test
    void sixTiersFormOneUpgradableFamilyWithScaledPowerCosts() {
        BlockTransferCalculator[] blocks = new BlockTransferCalculator[SccTier.values().length];
        int[] expectedCost = { 100, 150, 200, 300, 400, 600 };
        for (SccTier tier : SccTier.values()) {
            BlockTransferCalculator block = new BlockTransferCalculator(tier);
            blocks[tier.ordinal()] = block;
            assertEquals(tier, block.tier());
            assertEquals(expectedCost[tier.ordinal()], block.rawPowerCostHundredths());
        }
        Block basic = blocks[SccTier.BASIC.ordinal()];
        assertTrue(basic instanceof io.github.miguelsilvaporto.sccport.tier.Upgradable);
        for (SccTier tier : SccTier.values()) {
            assertSame(blocks[tier.ordinal()], ((BlockTransferCalculator) basic).upgradedBlock(tier));
            assertSame(blocks[tier.ordinal()], BlockTransferCalculator.forTier(tier));
        }
        assertNull(((BlockTransferCalculator) basic).upgradedBlock(null));
        assertEquals("transfer_calculator", BlockTransferCalculator.blockName(SccTier.BASIC));
        assertEquals("transfer_calculator_red_dwarf", BlockTransferCalculator.blockName(SccTier.RED_DWARF));
    }

    @Test
    void tileEntitySavesAndLoadsEverySettingUnderTheOriginalKeys() {
        Item item = stackable();
        Item second = stackable();
        TileEntityTransferCalculator tile = new TileEntityTransferCalculator(SccTier.BASIC);
        TransferSettings settings = tile.settings();
        settings.setMode(TransferMode.BOTH);
        settings.setRedstone(RedstoneMode.LOW);
        settings.setImportBlacklist(true);
        settings.setCraftExports(true);
        settings.setOrderLoud(true);
        settings.setEnergyMode(true);
        settings.sides()
            .set(SideModes.ITEMS, 2, SideModes.OUT);
        settings.sides()
            .set(SideModes.FLUIDS, 1, SideModes.BOTH);
        settings.importList()
            .setFilter(0, stack(item, 1));
        settings.importList()
            .setTag(0, "ingot*");
        settings.importList()
            .setFilter(1, tagged(stack(second, 1, 2), "kind", "x"));
        settings.importList()
            .setExact(1, true);
        settings.importList()
            .setFilter(2, stack(second, 1, 1));
        settings.importList()
            .setDeny(2, true);
        settings.importList()
            .setKeep(2, 4321);
        settings.exportList()
            .setFilter(5, stack(item, 1));
        settings.exportList()
            .setKeep(5, 9999);

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        assertEquals(2, tag.getInteger("mode"));
        assertEquals(2, tag.getInteger("redstone"));
        assertTrue(tag.getBoolean("blacklist"));
        assertTrue(tag.getBoolean("craftExports"));
        assertTrue(tag.getBoolean("orderLoud"));
        assertTrue(tag.getBoolean("energy"));
        assertEquals(
            4,
            tag.getTagList("filters", 10)
                .tagCount());
        tag.setString("state", "working");

        TileEntityTransferCalculator loaded = new TileEntityTransferCalculator(SccTier.YELLOW_STAR);
        loaded.readFromNBT(tag);
        TransferSettings out = loaded.settings();
        assertEquals(SccTier.YELLOW_STAR, loaded.tier());
        assertEquals(
            TransferTier.YELLOW_STAR,
            loaded.worker()
                .tier());
        assertEquals(128, loaded.batch());
        assertEquals("working", loaded.status());
        assertEquals(TransferMode.BOTH, out.mode());
        assertEquals(RedstoneMode.LOW, out.redstone());
        assertTrue(out.importBlacklist());
        assertTrue(out.craftExports());
        assertTrue(out.orderLoud());
        assertTrue(out.energyMode());
        assertEquals(
            SideModes.OUT,
            out.sides()
                .get(SideModes.ITEMS, 2));
        assertEquals(
            SideModes.BOTH,
            out.sides()
                .get(SideModes.FLUIDS, 1));
        assertEquals(
            ItemKey.of(stack(item, 1)),
            ItemKey.of(
                out.importList()
                    .getFilter(0)));
        assertEquals(
            "ingot*",
            out.importList()
                .getTag(0));
        assertEquals(
            ItemKey.of(tagged(stack(second, 1, 2), "kind", "x")),
            ItemKey.of(
                out.importList()
                    .getFilter(1)));
        assertTrue(
            out.importList()
                .isExact(1));
        assertTrue(
            out.importList()
                .isDenied(2));
        assertEquals(
            4321,
            out.importList()
                .getKeep(2));
        assertEquals(
            9999,
            out.exportList()
                .getKeep(5));

        // readFromNBT replaces all settings, including removed filters and sides.
        TileEntityTransferCalculator fresh = new TileEntityTransferCalculator(SccTier.BASIC);
        fresh.readFromNBT(new NBTTagCompound());
        assertEquals(
            TransferMode.IMPORT,
            fresh.settings()
                .mode());
        assertNull(
            fresh.settings()
                .exportList()
                .getFilter(5));
        assertFalse(
            fresh.settings()
                .sides()
                .manual(SideModes.ITEMS));
        assertEquals("", fresh.status());
    }

    @Test
    void blockItemCarriesOnlyChangedSettingsAndRestoresThem() {
        Item item = stackable();
        ItemBlockHolder holder = new ItemBlockHolder();
        TransferSettings defaults = new TransferSettings();
        ItemStack fresh = ItemTransferCalculator.stackFor(holder.item, defaults);
        assertEquals(1, fresh.stackSize);
        assertFalse(fresh.hasTagCompound(), "a fresh calculator item stacks with a crafted one");

        TransferSettings changed = new TransferSettings();
        changed.setMode(TransferMode.EXPORT);
        changed.exportList()
            .setFilter(3, stack(item, 1));
        changed.exportList()
            .setKeep(3, 10);
        ItemStack dropped = ItemTransferCalculator.stackFor(holder.item, changed);
        assertTrue(dropped.hasTagCompound());
        TransferSettings loaded = new TransferSettings();
        ItemTransferCalculator.readSettings(dropped, loaded);
        assertEquals(TransferMode.EXPORT, loaded.mode());
        assertEquals(
            10,
            loaded.exportList()
                .getKeep(3));
        assertNotNull(
            loaded.exportList()
                .getFilter(3));
        // Placing a fresh item resets old settings.
        ItemTransferCalculator.readSettings(new ItemStack(holder.item), changed);
        assertEquals(TransferMode.IMPORT, changed.mode());
        assertNull(
            changed.exportList()
                .getFilter(3));
    }

    private static final class ItemBlockHolder {

        final Item item = new ItemTransferCalculator(new BlockTransferCalculator(SccTier.BASIC));
    }

    @Test
    void addFilterUsesFirstEmptySlotAndRefusesDuplicates() {
        Item item = stackable();
        TileEntityTransferCalculator tile = new TileEntityTransferCalculator(SccTier.BASIC);
        assertTrue(tile.addFilter(0, stack(item, 5)));
        assertNotNull(
            tile.settings()
                .importList()
                .getFilter(0));
        assertEquals(
            1,
            tile.settings()
                .importList()
                .getFilter(0).stackSize);
        assertFalse(tile.addFilter(0, stack(item, 1)), "duplicate filter is refused");
        assertNull(
            tile.settings()
                .importList()
                .getFilter(1));
        assertFalse(tile.addFilter(0, null));
        Item other = stackable();
        assertTrue(tile.addFilter(1, stack(other, 1)));
        assertNotNull(
            tile.settings()
                .exportList()
                .getFilter(0));
    }

    @Test
    void listUsedFollowsModeAndManualSides() {
        TransferSettings settings = new TransferSettings();
        assertTrue(TileEntityTransferCalculator.listUsed(settings, 0));
        assertFalse(TileEntityTransferCalculator.listUsed(settings, 1));

        settings.setMode(TransferMode.EXPORT);
        assertFalse(TileEntityTransferCalculator.listUsed(settings, 0));
        assertTrue(TileEntityTransferCalculator.listUsed(settings, 1));

        settings.setMode(TransferMode.BOTH);
        assertTrue(TileEntityTransferCalculator.listUsed(settings, 0));
        assertTrue(TileEntityTransferCalculator.listUsed(settings, 1));

        // With Export mode, a manual side that outputs items makes the import list used again.
        settings.setMode(TransferMode.EXPORT);
        settings.sides()
            .set(SideModes.ITEMS, 2, SideModes.OUT);
        assertTrue(TileEntityTransferCalculator.listUsed(settings, 0));
        assertNull(
            settings.importList()
                .getFilter(3));
    }
}
