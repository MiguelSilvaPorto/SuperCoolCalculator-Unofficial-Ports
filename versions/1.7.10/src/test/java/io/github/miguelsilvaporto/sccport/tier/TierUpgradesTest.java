package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;

class TierUpgradesTest {

    /**
     * A placed SCC family with all tier targets. One class is reused for every tier, which is
     * also what {@link TierUpgrades#copyTileData} expects (same TileEntity class).
     */
    private static class TestFamilyBlock extends Block implements Upgradable, ITileEntityProvider {

        private final SccTier tier;
        private final Map<SccTier, Block> targets = new HashMap<SccTier, Block>();
        private final int cost;
        private final boolean tileEntity;

        TestFamilyBlock(SccTier tier, int cost, boolean tileEntity) {
            super(Material.rock);
            this.tier = tier;
            this.cost = cost;
            this.tileEntity = tileEntity;
        }

        TestFamilyBlock target(SccTier targetTier, Block block) {
            targets.put(targetTier, block);
            return this;
        }

        @Override
        public SccTier tier() {
            return tier;
        }

        @Override
        public Block upgradedBlock(SccTier target) {
            return targets.get(target);
        }

        @Override
        public int upgradeCost() {
            return cost;
        }

        @Override
        public TileEntity createNewTileEntity(net.minecraft.world.World world, int meta) {
            return tileEntity ? new SettingsTile() : null;
        }
    }

    private static final class NoTierBlock extends Block implements Upgradable {

        NoTierBlock() {
            super(Material.rock);
        }

        @Override
        public SccTier tier() {
            return null;
        }

        @Override
        public Block upgradedBlock(SccTier target) {
            return new NoTierBlock();
        }
    }

    /**
     * Tile entity with three kinds of settings that a real machine carries: a scalar mode, a
     * string filter and a nested pattern/whitelist tag. The key {@code #} tests the rollback-safe
     * content check with a flag that makes a broken target drop a field when read back.
     */
    public static final class SettingsTile extends TileEntity {

        int mode;
        String filter = "";
        boolean whitelist;
        NBTTagCompound pattern = new NBTTagCompound();
        boolean dropFilterWhenWriting;

        static {
            TileEntity.addMapping(SettingsTile.class, "scc_test_settings_tile");
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            mode = tag.getInteger("mode");
            filter = tag.getString("filter");
            whitelist = tag.getBoolean("whitelist");
            pattern = (NBTTagCompound) tag.getCompoundTag("pattern")
                .copy();
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("mode", mode);
            if (!dropFilterWhenWriting) {
                tag.setString("filter", filter);
            }
            tag.setBoolean("whitelist", whitelist);
            tag.setTag("pattern", pattern.copy());
        }
    }

    private TestFamilyBlock basic;
    private TestFamilyBlock red;
    private TestFamilyBlock yellow;
    private TestFamilyBlock blue;
    private TestFamilyBlock neutron;
    private TestFamilyBlock singularity;

    @BeforeEach
    void setUp() {
        basic = new TestFamilyBlock(SccTier.BASIC, 1, true);
        red = new TestFamilyBlock(SccTier.RED_DWARF, 1, true);
        yellow = new TestFamilyBlock(SccTier.YELLOW_STAR, 1, true);
        blue = new TestFamilyBlock(SccTier.BLUE_GIANT, 1, true);
        neutron = new TestFamilyBlock(SccTier.NEUTRON_STAR, 1, true);
        singularity = new TestFamilyBlock(SccTier.SINGULARITY, 1, true);
        // The original SccRegistry.sameFamily returns the family's block for every tier,
        // including the current one; mirror that so "already" is reported before "wrong tier".
        for (TestFamilyBlock block : new TestFamilyBlock[] { basic, red, yellow, blue, neutron, singularity }) {
            block.target(SccTier.BASIC, basic)
                .target(SccTier.RED_DWARF, red)
                .target(SccTier.YELLOW_STAR, yellow)
                .target(SccTier.BLUE_GIANT, blue)
                .target(SccTier.NEUTRON_STAR, neutron)
                .target(SccTier.SINGULARITY, singularity);
        }
    }

    @Test
    void cableAndConnectorAreNotUpgradableAndWrongBlockIsRefused() {
        assertFalse(new BlockCable() instanceof Upgradable);
        assertFalse(new BlockStorageConnector() instanceof Upgradable);
        assertEquals(
            TierUpgrades.Result.WRONG_BLOCK,
            TierUpgrades.check(new BlockCable(), SccTier.BASIC, SccTier.RED_DWARF, 1, false));
        assertEquals(
            TierUpgrades.Result.WRONG_BLOCK,
            TierUpgrades.check(new BlockStorageConnector(), SccTier.BASIC, SccTier.RED_DWARF, 1, false));
        assertEquals(
            TierUpgrades.Result.WRONG_BLOCK,
            TierUpgrades.check(new Block(Material.rock) {}, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
        // A family that has no block for the requested target also answers wrongblock.
        TestFamilyBlock basicOnly = new TestFamilyBlock(SccTier.BASIC, 1, false);
        assertEquals(
            TierUpgrades.Result.WRONG_BLOCK,
            TierUpgrades.check(basicOnly, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
    }

    @Test
    void checkAcceptsOnlyTheMatchingFromTierAndTarget() {
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(basic, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(basic, SccTier.BASIC, SccTier.SINGULARITY, 1, false));
        assertEquals(
            TierUpgrades.Result.WRONG_TIER,
            TierUpgrades.check(basic, SccTier.RED_DWARF, SccTier.YELLOW_STAR, 1, false));
        // A step stone for the previous step is refused on the block it already produced;
        // because its target is the current tier the original calls this "already".
        assertEquals(TierUpgrades.Result.ALREADY, TierUpgrades.check(red, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
        assertEquals(
            TierUpgrades.Result.ALREADY,
            TierUpgrades.check(yellow, SccTier.RED_DWARF, SccTier.YELLOW_STAR, 1, false));
        // The next step stone works on Red Dwarf; a Basic shortcut stone does not.
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(red, SccTier.RED_DWARF, SccTier.YELLOW_STAR, 1, false));
        assertEquals(
            TierUpgrades.Result.WRONG_TIER,
            TierUpgrades.check(red, SccTier.BASIC, SccTier.YELLOW_STAR, 1, false));
        assertEquals(
            TierUpgrades.Result.ALREADY,
            TierUpgrades.check(singularity, SccTier.NEUTRON_STAR, SccTier.SINGULARITY, 1, false));
        // A block without a tier (the original's custom/above case) is refused as above.
        assertEquals(
            TierUpgrades.Result.ABOVE,
            TierUpgrades.check(new NoTierBlock(), SccTier.BASIC, SccTier.RED_DWARF, 1, false));
    }

    @Test
    void multiblockCostNeedsEnoughStonesUnlessCreative() {
        TestFamilyBlock crafter = new TestFamilyBlock(SccTier.BASIC, 9, false);
        crafter.target(SccTier.RED_DWARF, red);
        assertEquals(
            TierUpgrades.Result.NEED_MORE,
            TierUpgrades.check(crafter, SccTier.BASIC, SccTier.RED_DWARF, 8, false));
        assertEquals(
            TierUpgrades.Result.NEED_MORE,
            TierUpgrades.check(crafter, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(crafter, SccTier.BASIC, SccTier.RED_DWARF, 9, false));
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(crafter, SccTier.BASIC, SccTier.RED_DWARF, 1, true));
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(crafter, SccTier.BASIC, SccTier.RED_DWARF, 0, true));
    }

    @Test
    void stonesChooseStepChainAndDirectShortcut() {
        Map<Item, Integer> firstStep = TierUpgrades.stones(SccTier.BASIC, SccTier.RED_DWARF, 1);
        assertEquals(1, firstStep.size());
        assertEquals(Integer.valueOf(1), firstStep.get(TierItems.UPGRADE_BASIC_TO_RED_DWARF));

        Map<Item, Integer> chain = TierUpgrades.stones(SccTier.RED_DWARF, SccTier.SINGULARITY, 3);
        assertEquals(4, chain.size());
        assertEquals(Integer.valueOf(3), chain.get(TierItems.UPGRADE_RED_DWARF_TO_YELLOW_STAR));
        assertEquals(Integer.valueOf(3), chain.get(TierItems.UPGRADE_YELLOW_STAR_TO_BLUE_GIANT));
        assertEquals(Integer.valueOf(3), chain.get(TierItems.UPGRADE_BLUE_GIANT_TO_NEUTRON_STAR));
        assertEquals(Integer.valueOf(3), chain.get(TierItems.UPGRADE_NEUTRON_STAR_TO_SINGULARITY));

        Map<Item, Integer> direct = TierUpgrades.stones(SccTier.BASIC, SccTier.BLUE_GIANT, 1);
        assertEquals(1, direct.size());
        assertEquals(Integer.valueOf(1), direct.get(TierItems.UPGRADE_BASIC_TO_BLUE_GIANT));
        assertTrue(
            TierUpgrades.stones(SccTier.BLUE_GIANT, SccTier.RED_DWARF, 1)
                .isEmpty());
        assertTrue(
            TierUpgrades.stones(SccTier.BASIC, SccTier.BASIC, 1)
                .isEmpty());
        assertTrue(
            TierUpgrades.stones(SccTier.BASIC, SccTier.SINGULARITY, 0)
                .isEmpty());

        assertSame(TierItems.UPGRADE_BASIC_TO_RED_DWARF, TierUpgrades.stepStone(SccTier.BASIC));
        assertSame(TierItems.UPGRADE_NEUTRON_STAR_TO_SINGULARITY, TierUpgrades.stepStone(SccTier.NEUTRON_STAR));
        assertEquals(null, TierUpgrades.stepStone(SccTier.SINGULARITY));
        assertSame(
            TierItems.UPGRADE_BASIC_TO_SINGULARITY,
            TierUpgrades.directStone(SccTier.BASIC, SccTier.SINGULARITY));
        assertSame(null, TierUpgrades.directStone(SccTier.RED_DWARF, SccTier.SINGULARITY));
        assertSame(null, TierUpgrades.directStone(SccTier.BASIC, SccTier.RED_DWARF));
    }

    @Test
    void directUpgradeReachesSameBlockAsApplyingEveryStep() {
        for (SccTier target : new SccTier[] { SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, SccTier.NEUTRON_STAR,
            SccTier.SINGULARITY }) {
            Item direct = TierUpgrades.directStone(SccTier.BASIC, target);
            assertNotNull(direct);
            assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(basic, SccTier.BASIC, target, 1, false));
            Block directResult = ((Upgradable) basic).upgradedBlock(target);
            assertSame(blockForTier(target), directResult);

            Map<Item, Integer> shortcutStones = TierUpgrades.stones(SccTier.BASIC, target, 1);
            Map<Item, Integer> chainStones = new LinkedHashMap<Item, Integer>();
            for (SccTier tier = SccTier.BASIC; tier.ordinal() < target.ordinal(); tier = tier.next()) {
                chainStones.put(TierUpgrades.stepStone(tier), 1);
            }
            assertEquals(1, shortcutStones.size());
            assertTrue(shortcutStones.containsKey(direct));
            assertEquals(target.ordinal() - SccTier.BASIC.ordinal(), chainStones.size());
            assertEquals(chainStones.size(), target.ordinal());
            // The recipe of the direct stone consumes exactly one of each step stone.
            SccRecipes.Definition shortcut = SccRecipes
                .byId(SccRecipes.definitions(new Item(), new Item()), "upgrade_basic_to_" + target.id());
            assertNotNull(shortcut);
            assertEquals(SccRecipes.Kind.SHAPELESS, shortcut.kind());
            assertEquals(
                chainStones.size(),
                shortcut.ingredients()
                    .size());
            for (SccRecipes.Ingredient ingredient : shortcut.ingredients()) {
                assertNotNull(ingredient.item());
                assertTrue(chainStones.containsKey(ingredient.item()));
            }
        }
    }

    private Block blockForTier(SccTier tier) {
        switch (tier) {
            case BASIC:
                return basic;
            case RED_DWARF:
                return red;
            case YELLOW_STAR:
                return yellow;
            case BLUE_GIANT:
                return blue;
            case NEUTRON_STAR:
                return neutron;
            case SINGULARITY:
                return singularity;
            default:
                throw new AssertionError(tier);
        }
    }

    @Test
    void copyTileDataKeepsSettingsFiltersAndPatterns() {
        SettingsTile source = new SettingsTile();
        source.mode = 3;
        source.filter = "i:minecraft:stone;!t:ingot*";
        source.whitelist = true;
        NBTTagCompound patternTag = new NBTTagCompound();
        patternTag.setString("pattern", "a b c");
        patternTag.setInteger("slot", 4);
        source.pattern = patternTag;

        SettingsTile target = new SettingsTile();
        assertTrue(TierUpgrades.copyTileData(source, target));
        assertEquals(3, target.mode);
        assertEquals("i:minecraft:stone;!t:ingot*", target.filter);
        assertTrue(target.whitelist);
        assertEquals("a b c", target.pattern.getString("pattern"));
        assertEquals(4, target.pattern.getInteger("slot"));

        // Also verify the check notices a target that silently dropped a key.
        SettingsTile dropping = new SettingsTile();
        dropping.dropFilterWhenWriting = true;
        NBTTagCompound sourceData = new NBTTagCompound();
        source.writeToNBT(sourceData);
        assertFalse(TierUpgrades.copyTileData(source, dropping, sourceData));
        assertFalse(TierUpgrades.contentSurvived(sourceData, dropping));
        assertTrue(TierUpgrades.contentSurvived(sourceData, target));
        assertFalse(TierUpgrades.copyTileData(source, null));
    }

    private static final class FakeSwapHost implements TierUpgrades.SwapHost {

        private Block block;
        private int meta;
        private TileEntity tile;
        private final int x;
        private final int y;
        private final int z;
        private boolean markCalled;
        private int replaceCalls;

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
            checkCoords(x, y, z);
            return block;
        }

        @Override
        public int meta(int x, int y, int z) {
            checkCoords(x, y, z);
            return meta;
        }

        @Override
        public TileEntity tile(int x, int y, int z) {
            checkCoords(x, y, z);
            return tile;
        }

        @Override
        public boolean replace(int x, int y, int z, Block block, int meta) {
            assertTrue(TierUpgrades.swapping(), "the old block must know that it is not broken");
            checkCoords(x, y, z);
            replaceCalls++;
            this.block = block;
            this.meta = meta;
            this.tile = null;
            return true;
        }

        @Override
        public void putTile(int x, int y, int z, TileEntity tile) {
            checkCoords(x, y, z);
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
            checkCoords(x, y, z);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
        }

        @Override
        public void markUpdate(int x, int y, int z) {
            checkCoords(x, y, z);
            markCalled = true;
        }

        private void checkCoords(int x, int y, int z) {
            if (x != this.x || y != this.y || z != this.z) {
                throw new AssertionError("wrong coordinates " + x + "," + y + "," + z);
            }
        }
    }

    @Test
    void swapReplacesBlockPreservesMetaAndCopiesSettings() {
        SettingsTile oldTile = new SettingsTile();
        oldTile.xCoord = 3;
        oldTile.yCoord = 64;
        oldTile.zCoord = -2;
        oldTile.mode = 7;
        oldTile.filter = "t:gem*";
        oldTile.whitelist = false;
        NBTTagCompound pattern = new NBTTagCompound();
        pattern.setString("keep", "yes");
        oldTile.pattern = pattern;
        FakeSwapHost host = new FakeSwapHost(3, 64, -2, basic, 5, oldTile);

        assertTrue(TierUpgrades.swap(host, 3, 64, -2, red));
        assertSame(red, host.block);
        assertEquals(5, host.meta);
        assertTrue(host.markCalled);
        assertNotNull(host.tile);
        assertTrue(host.tile instanceof SettingsTile);
        SettingsTile copied = (SettingsTile) host.tile;
        assertEquals(7, copied.mode);
        assertEquals("t:gem*", copied.filter);
        assertFalse(copied.whitelist);
        assertEquals("yes", copied.pattern.getString("keep"));
        assertEquals(3, copied.xCoord);
        assertEquals(-2, copied.zCoord);
        assertEquals(1, host.replaceCalls);
    }

    @Test
    void swapRollsBackOldBlockAndSettingsWhenTargetTileDropsAKey() {
        SettingsTile oldTile = new SettingsTile();
        oldTile.xCoord = 1;
        oldTile.yCoord = 70;
        oldTile.zCoord = 1;
        oldTile.mode = 2;
        oldTile.filter = "only-this-filter";
        oldTile.whitelist = true;
        FakeSwapHost host = new FakeSwapHost(1, 70, 1, basic, 2, oldTile);
        // A target of the same family whose TileEntity class drops the filter key on write.
        TestFamilyBlock brokenTarget = new TestFamilyBlock(SccTier.RED_DWARF, 1, true) {

            @Override
            public TileEntity createNewTileEntity(net.minecraft.world.World world, int meta) {
                SettingsTile dropping = new SettingsTile();
                dropping.dropFilterWhenWriting = true;
                return dropping;
            }
        };
        basic.target(SccTier.RED_DWARF, brokenTarget);

        assertFalse(TierUpgrades.swap(host, 1, 70, 1, brokenTarget));
        assertSame(basic, host.block);
        assertEquals(2, host.meta);
        assertNotNull(host.tile);
        SettingsTile restored = (SettingsTile) host.tile;
        assertEquals(2, restored.mode);
        assertEquals("only-this-filter", restored.filter);
        assertTrue(restored.whitelist);
        assertTrue(host.markCalled);
    }

    @Test
    void swapReplacesBlockWithoutTileEntity() {
        TestFamilyBlock plainOld = new TestFamilyBlock(SccTier.BASIC, 1, false);
        TestFamilyBlock plainNew = new TestFamilyBlock(SccTier.RED_DWARF, 1, false);
        FakeSwapHost host = new FakeSwapHost(0, 0, 0, plainOld, 0, null);
        assertTrue(TierUpgrades.swap(host, 0, 0, 0, plainNew));
        assertSame(plainNew, host.block);
        assertEquals(null, host.tile);
        assertTrue(host.markCalled);
        assertFalse(TierUpgrades.swap((net.minecraft.world.World) null, 0, 0, 0, plainNew));
        assertFalse(TierUpgrades.swapping());
    }

    @Test
    void upgradeItemsExposeTheirFromAndTo() {
        assertSame(SccTier.BASIC, ((TierUpgradeItem) TierItems.UPGRADE_BASIC_TO_RED_DWARF).from());
        assertSame(SccTier.RED_DWARF, ((TierUpgradeItem) TierItems.UPGRADE_BASIC_TO_RED_DWARF).to());
        assertEquals("upgrade_basic_to_red_dwarf", ((TierUpgradeItem) TierItems.UPGRADE_BASIC_TO_RED_DWARF).id());
        assertEquals(16, TierItems.UPGRADE_BASIC_TO_RED_DWARF.getItemStackLimit());
        assertEquals(64, TierItems.RANGE_UPGRADE.getItemStackLimit());
        assertEquals(1, TierItems.INFINITE_RANGE_UPGRADE.getItemStackLimit());
        assertEquals(1, TierItems.DIMENSIONAL_UPGRADE.getItemStackLimit());
        assertEquals(16, TierItems.OMNI_MINING_UPGRADE.getItemStackLimit());
        assertTrue(TierItems.OMNI_MINING_UPGRADE.hasEffect(new ItemStack(TierItems.OMNI_MINING_UPGRADE)));
        assertFalse(
            TierItems.UPGRADE_BASIC_TO_RED_DWARF.hasEffect(new ItemStack(TierItems.UPGRADE_BASIC_TO_RED_DWARF)));
    }
}
