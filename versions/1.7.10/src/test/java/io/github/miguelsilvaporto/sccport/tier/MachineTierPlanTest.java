package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

class MachineTierPlanTest {

    @Test
    void readyWhenStockHasAllStones() {
        SccTier now = SccTier.BASIC;
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.RED_DWARF);
        Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        assertNotNull(stone);
        Map<Item, Integer> stock = new HashMap<Item, Integer>();
        stock.put(stone, 1);
        List<MachineTierPlan.Target> result = MachineTierPlan
            .evaluate(now, targets, 1, MachineTierPlan.ofMap(stock), null);
        assertEquals(1, result.size());
        assertEquals(MachineTierPlan.State.READY, result.get(0).state);
        assertEquals(SccTier.RED_DWARF, result.get(0).tier);
    }

    @Test
    void missingWhenStockLacksStoneAndCannotCraft() {
        SccTier now = SccTier.BASIC;
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.RED_DWARF);
        List<MachineTierPlan.Target> result = MachineTierPlan.evaluate(
            now,
            targets,
            1,
            MachineTierPlan.ofMap(new HashMap<Item, Integer>()),
            null,
            new MachineTierPlan.Craftable() {

                @Override
                public boolean canCraft(Item item, int amount) {
                    return false;
                }
            });
        assertEquals(1, result.size());
        assertEquals(MachineTierPlan.State.MISSING, result.get(0).state);
    }

    @Test
    void craftableWhenStoneMissingButNetworkCanCraft() {
        SccTier now = SccTier.BASIC;
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.RED_DWARF);
        final Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        List<MachineTierPlan.Target> result = MachineTierPlan.evaluate(
            now,
            targets,
            1,
            MachineTierPlan.ofMap(new HashMap<Item, Integer>()),
            null,
            new MachineTierPlan.Craftable() {

                @Override
                public boolean canCraft(Item item, int amount) {
                    return item == stone && amount == 1;
                }
            });
        assertEquals(1, result.size());
        assertEquals(MachineTierPlan.State.CRAFT, result.get(0).state);
    }

    @Test
    void orderedWhenTierOnOrder() {
        SccTier now = SccTier.BASIC;
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.RED_DWARF);
        List<MachineTierPlan.Target> result = MachineTierPlan
            .evaluate(now, targets, 1, MachineTierPlan.ofMap(new HashMap<Item, Integer>()), SccTier.RED_DWARF);
        assertEquals(1, result.size());
        assertEquals(MachineTierPlan.State.ORDERED, result.get(0).state);
    }

    @Test
    void listsHigherTiersOnly() {
        List<SccTier> targets = new ArrayList<SccTier>();
        targets.add(SccTier.BLUE_GIANT);
        targets.add(SccTier.NEUTRON_STAR);
        targets.add(SccTier.SINGULARITY);
        List<MachineTierPlan.Target> result = MachineTierPlan
            .evaluate(SccTier.BLUE_GIANT, targets, 1, MachineTierPlan.ofMap(new HashMap<Item, Integer>()), null);
        assertEquals(2, result.size());
        assertEquals(SccTier.NEUTRON_STAR, result.get(0).tier);
        assertEquals(SccTier.SINGULARITY, result.get(1).tier);
    }

    @Test
    void noTargetsForTopTier() {
        List<SccTier> targets = new ArrayList<SccTier>();
        List<MachineTierPlan.Target> result = MachineTierPlan
            .evaluate(SccTier.SINGULARITY, targets, 1, MachineTierPlan.ofMap(new HashMap<Item, Integer>()), null);
        assertTrue(result.isEmpty());
    }

    @Test
    void upgradingInPlaceKeepsSettingsContentsAndEnergy() {
        SettingsTile source = new SettingsTile();
        source.mode = 7;
        source.filter = "ore:iron";
        source.whitelist = true;
        source.energy = 12345L;
        source.pattern.setString("id", "minecraft:stone");
        source.pattern.setInteger("count", 3);

        NBTTagCompound before = new NBTTagCompound();
        source.writeToNBT(before);

        TestFamilyBlock from = block(SccTier.BASIC);
        TestFamilyBlock to = block(SccTier.RED_DWARF);
        FakeSwapHost host = new FakeSwapHost(10, 64, -3, from, 2, source);
        assertTrue(TierUpgrades.swap(host, 10, 64, -3, to));

        TileEntity replaced = host.tile;
        assertTrue(replaced instanceof SettingsTile);
        SettingsTile after = (SettingsTile) replaced;
        assertEquals(7, after.mode);
        assertEquals("ore:iron", after.filter);
        assertTrue(after.whitelist);
        assertEquals(12345L, after.energy);
        assertEquals("minecraft:stone", after.pattern.getString("id"));
        assertEquals(3, after.pattern.getInteger("count"));
        assertTrue(TierUpgrades.contentSurvived(before, after));
        assertEquals(to, host.block);
        assertEquals(2, host.meta);
        assertTrue(host.markCalled);
    }

    private static TestFamilyBlock block(SccTier tier) {
        TestFamilyBlock block = new TestFamilyBlock(tier);
        // wire target to self and next tiers minimally (not needed for swap itself)
        return block;
    }

    private static final class TestFamilyBlock extends Block implements Upgradable, ITileEntityProvider {

        private final SccTier tier;

        TestFamilyBlock(SccTier tier) {
            super(Material.rock);
            this.tier = tier;
        }

        @Override
        public SccTier tier() {
            return tier;
        }

        @Override
        public Block upgradedBlock(SccTier target) {
            return new TestFamilyBlock(target);
        }

        @Override
        public TileEntity createNewTileEntity(net.minecraft.world.World world, int meta) {
            return new SettingsTile();
        }
    }

    public static final class SettingsTile extends TileEntity {

        int mode;
        String filter = "";
        boolean whitelist;
        long energy;
        NBTTagCompound pattern = new NBTTagCompound();

        static {
            TileEntity.addMapping(SettingsTile.class, "scc_test_mt_settings_tile");
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            mode = tag.getInteger("mode");
            filter = tag.getString("filter");
            whitelist = tag.getBoolean("whitelist");
            energy = tag.getLong("energy");
            pattern = (NBTTagCompound) tag.getCompoundTag("pattern")
                .copy();
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("mode", mode);
            tag.setString("filter", filter);
            tag.setBoolean("whitelist", whitelist);
            tag.setLong("energy", energy);
            tag.setTag("pattern", pattern.copy());
        }
    }

    private static final class FakeSwapHost implements TierUpgrades.SwapHost {

        Block block;
        int meta;
        TileEntity tile;
        final int x;
        final int y;
        final int z;
        boolean markCalled;

        FakeSwapHost(int x, int y, int z, Block block, int meta, TileEntity tile) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.block = block;
            this.meta = meta;
            this.tile = tile;
        }

        @Override
        public Block block(int x, int y, int z) {
            check(x, y, z);
            return block;
        }

        @Override
        public int meta(int x, int y, int z) {
            check(x, y, z);
            return meta;
        }

        @Override
        public TileEntity tile(int x, int y, int z) {
            check(x, y, z);
            return tile;
        }

        @Override
        public boolean replace(int x, int y, int z, Block block, int meta) {
            check(x, y, z);
            this.block = block;
            this.meta = meta;
            this.tile = null;
            return true;
        }

        @Override
        public void putTile(int x, int y, int z, TileEntity tile) {
            check(x, y, z);
            this.tile = tile;
        }

        @Override
        public TileEntity newTile(Block block, int meta) {
            if (block instanceof ITileEntityProvider) {
                return ((ITileEntityProvider) block).createNewTileEntity(null, meta);
            }
            return null;
        }

        @Override
        public void attach(TileEntity tile, int x, int y, int z) {
            check(x, y, z);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
        }

        @Override
        public void markUpdate(int x, int y, int z) {
            check(x, y, z);
            markCalled = true;
        }

        private void check(int x, int y, int z) {
            if (x != this.x || y != this.y || z != this.z) {
                throw new AssertionError("wrong coords");
            }
        }
    }
}
