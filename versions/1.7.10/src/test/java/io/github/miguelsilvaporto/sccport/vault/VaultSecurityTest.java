package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgradeItem;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

/** Vault window, drain, placement and upgrade ask for network rights when security is on. */
class VaultSecurityTest {

    private static final UUID OWNER = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID STRANGER = UUID.fromString("40000000-0000-0000-0000-000000000002");

    private ControllerConfig oldConfig;

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @BeforeEach
    void setUp() {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(oldConfig);
        NetworkCache.clear();
    }

    private static TileEntityCalculatorController controller() {
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        return controller;
    }

    private static void putVault(FakeWorld world, int x, int y, int z, VaultKind kind, StorageTier tier) {
        BlockVaultStorage block = VaultStorage.block(kind, tier);
        TileEntityVaultStorage tile = kind == VaultKind.ITEM ? new TileEntityItemVault(tier)
            : kind == VaultKind.FLUID ? new TileEntityFluidVault(tier) : new TileEntityEnergyVault(tier);
        world.put(x, y, z, block, 0, tile);
        tile.blockType = block;
        tile.validate();
    }

    @Test
    void openingAVaultWindowAsksForBuild() {
        FakeWorld world = FakeWorld.create();
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC);
        putVault(world, 0, 64, 0, VaultKind.ITEM, StorageTier.BASIC);
        world.put(1, 64, 0, new BlockCalculatorController(), 0, controller());
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(0.5D, 65.0D, 0.5D);
        assertTrue(block.onBlockActivated(world, 0, 64, 0, stranger, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertTrue(stranger.messages.isEmpty());
    }

    @Test
    void drainingAVaultAsksForBuildAndMovesNothingWhenRefused() {
        FakeWorld world = FakeWorld.create();
        putVault(world, 0, 64, 0, VaultKind.ITEM, StorageTier.BASIC);
        putVault(world, 1, 64, 0, VaultKind.ITEM, StorageTier.BASIC);
        world.put(2, 64, 0, new BlockCalculatorController(), 0, controller());
        TileEntityItemVault source = (TileEntityItemVault) world.getTileEntity(0, 64, 0);
        Item item = VaultTestSupport.item(64);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(item, 1));
        source.itemStore()
            .insertKey(key, 3L, false);
        ConnectorRef ref = ConnectorLookup.find(world, 0, 64, 0, ConnectorLookup.STANDALONE);
        assertNotNull(ref, "vault connector was not found");
        NetworkCache.clear();
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(0.5D, 65.0D, 0.5D);
        assertEquals(0L, VaultDrain.drain(stranger, ref));
        assertEquals(
            3L,
            source.itemStore()
                .stored(),
            "a refused drain moved items");
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        ((TileEntityCalculatorController) world.getTileEntity(2, 64, 0))
            .trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        stranger.actionBars.clear();
        assertTrue(VaultDrain.drain(stranger, ref) > 0L, "trusted builder could not drain the vault");
        assertFalse(stranger.actionBars.contains("scc.msg.security.denied"));
    }

    @Test
    void placingAVaultItemNextToASecuredNetworkAsksForBuild() {
        FakeWorld world = FakeWorld.create();
        world.put(1, 64, 0, new BlockCalculatorController(), 0, controller());
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC);
        ItemVaultStorage item = new ItemVaultStorage(block);
        ItemStack stack = new ItemStack(item, 1, 0);
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(0.5D, 65.0D, 0.5D);
        assertFalse(item.placeBlockAt(stack, stranger, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertEquals(world.air, world.getBlock(0, 64, 0), "a refused vault place still changed the world");
        ((TileEntityCalculatorController) world.getTileEntity(1, 64, 0))
            .trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(item.placeBlockAt(stack, stranger, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertEquals(block, world.getBlock(0, 64, 0));
    }

    @Test
    void upgradingAVaultAsksForBuildAndKeepsTheStackWhenRefused() {
        FakeWorld world = FakeWorld.create();
        putVault(world, 0, 64, 0, VaultKind.ITEM, StorageTier.BASIC);
        world.put(1, 64, 0, new BlockCalculatorController(), 0, controller());
        TierUpgradeItem item = new TierUpgradeItem(SccTier.BASIC, SccTier.RED_DWARF);
        ItemStack stack = new ItemStack(item, 1, 0);
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(0.5D, 65.0D, 0.5D);
        assertTrue(TierUpgrades.useOn(item, stack, stranger, world, 0, 64, 0));
        assertEquals(VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC), world.getBlock(0, 64, 0));
        assertEquals(1, stack.stackSize, "refused upgrade ate the stone");
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        ((TileEntityCalculatorController) world.getTileEntity(1, 64, 0))
            .trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        stranger.actionBars.clear();
        assertTrue(TierUpgrades.useOn(item, stack, stranger, world, 0, 64, 0));
        assertEquals(VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF), world.getBlock(0, 64, 0));
        assertEquals(0, stack.stackSize);
    }
}
