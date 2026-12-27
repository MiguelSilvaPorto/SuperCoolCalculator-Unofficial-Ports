package io.github.miguelsilvaporto.sccport.distributor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;

import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import foreign.test.DistributorTestBlocks;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.parts.ItemNetworkTool;
import io.github.miguelsilvaporto.sccport.processing.RfEnergyEndpoint;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import sun.misc.Unsafe;

class DistributorIntegrationTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @AfterEach
    void resetRules() {
        DistributorConfig.resetForTests();
    }

    private static EntityPlayerMP fakePlayer(DistributorTestWorld world) {
        try {
            EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            player.worldObj = world;
            player.posX = 0.5D;
            player.posY = 64.0D;
            player.posZ = 0.5D;
            player.dimension = 0;
            player.inventory = new InventoryPlayer(player);
            player.inventoryContainer = new Container() {

                @Override
                public boolean canInteractWith(EntityPlayer ignored) {
                    return true;
                }
            };
            Field watcherField = Entity.class.getDeclaredField("dataWatcher");
            watcherField.setAccessible(true);
            DataWatcher watcher = new DataWatcher(player);
            watcher.addObject(0, Byte.valueOf((byte) 0));
            watcher.addObject(1, Byte.valueOf((byte) 0));
            watcherField.set(player, watcher);
            player.setSneaking(true);
            return player;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not allocate a fake player", e);
        }
    }

    @Test
    void networkToolBindsToDistributorAndLinksOrExcludesInTheWorld() {
        DistributorTestWorld world = DistributorTestWorld.create();
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.BASIC);
        BlockStellarDistributor block = DistributorBlocks.block(SccTier.BASIC);
        world.putTile(0, 64, 0, block, 0, tile);
        world.putTile(1, 64, 0, new BlockCable(), 0, null);
        world.putTile(3, 64, 0, DistributorTestBlocks.STONE, 0, new DistributorScanTest.TileEntityMachine());
        world.putTile(17, 64, 0, DistributorTestBlocks.STONE, 0, new DistributorScanTest.TileEntityMachine());
        EntityPlayerMP player = fakePlayer(world);
        ItemNetworkTool tool = new ItemNetworkTool();
        ItemStack stack = new ItemStack(tool, 1, 0);

        // Unbound tool does not bind by clicking a normal block.
        assertNull(tool.boundPos(stack));
        // Shift-right-click the distributor with the Network Tool binds it.
        assertTrue(tool.onItemUse(stack, player, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertArrayEquals(new int[] { 0, 0, 64, 0 }, tool.boundPos(stack));

        // Linked mode: toggle add and remove.
        tile.setLinkedMode(true);
        DistributorPos machine = new DistributorPos(0, 3, 64, 0);
        assertTrue(tool.onItemUse(stack, player, world, 3, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(tile.hasLink(machine));
        assertTrue(tool.onItemUse(stack, player, world, 3, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(tile.hasLink(machine));

        // Own block and out of range: never linked, and the tool stays bound to this distributor.
        assertTrue(tool.onItemUse(stack, player, world, 1, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(tile.hasLink(new DistributorPos(0, 1, 64, 0)));
        assertArrayEquals(new int[] { 0, 0, 64, 0 }, tool.boundPos(stack));
        assertTrue(tool.onItemUse(stack, player, world, 17, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(tile.hasLink(new DistributorPos(0, 17, 64, 0)));
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 1));
        assertTrue(tool.onItemUse(stack, player, world, 17, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(tile.hasLink(new DistributorPos(0, 17, 64, 0)));

        // Area mode: toggle exclusion and inclusion.
        tile.setLinkedMode(false);
        assertTrue(tool.onItemUse(stack, player, world, 3, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(tile.isExcluded(machine));
        assertTrue(tool.onItemUse(stack, player, world, 3, 64, 0, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(tile.isExcluded(machine));

        // A wrong preferred side falls back to the side that actually answers.
        DirectionalRf rf = new DirectionalRf();
        RfEnergyEndpoint endpoint = RfEnergyEndpoint.wrap(rf, ForgeDirection.DOWN, "rf", EnergyEndpoint.Kind.MACHINE);
        assertNotNull(endpoint);
        assertEquals(100L, endpoint.stored());
        assertEquals(500L, endpoint.capacity());
        assertEquals(100L, endpoint.insert(100L, false));

        // Shift-right-click the air unbinds.
        assertArrayEquals(new int[] { 0, 0, 64, 0 }, tool.boundPos(stack));
        tool.onItemRightClick(stack, world, player);
        assertNull(tool.boundPos(stack));
    }

    @Test
    void containerActionsDriveModesBatteriesReserveUnlinkAndRules() {
        DistributorTestWorld world = DistributorTestWorld.create();
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.BASIC);
        world.putTile(0, 64, 0, DistributorBlocks.block(SccTier.BASIC), 0, tile);
        world.putTile(3, 64, 0, DistributorTestBlocks.STONE, 0, new DistributorScanTest.TileEntityMachine());
        EntityPlayerMP player = fakePlayer(world);
        DistributorContainer container = new DistributorContainer(player.inventory, tile);
        assertTrue(container.isFor(0, 64, 0));
        assertTrue(container.canInteractWith(player));

        container.handleAction(player, DistributorContainer.ACTION_MODE, 0, 0);
        assertTrue(tile.linkedMode());
        container.handleAction(player, DistributorContainer.ACTION_BATTERIES, 0, 0);
        assertTrue(tile.includeBatteries());
        container.handleAction(player, DistributorContainer.ACTION_RESERVE, 0, 0);
        assertEquals(10, tile.reserve());
        tile.setLinkedMode(true);
        DistributorPos machine = new DistributorPos(0, 3, 64, 0);
        tile.addLink(machine);
        assertTrue(tile.hasLink(machine));
        tile.updateEntity();
        DistributorRow row = null;
        for (DistributorRow each : tile.shown()) {
            if (each.x == 3 && each.y == 64 && each.z == 0) {
                row = each;
                break;
            }
        }
        assertNotNull(row);
        int rowIndex = tile.shown()
            .indexOf(row);
        container.handleAction(player, DistributorContainer.ACTION_RULE_BLOCK, rowIndex, row.check);
        assertEquals("always machine", DistributorConfig.currentBlockRuleText("block:tile.distributor_test_block:0"));
        container.handleAction(player, DistributorContainer.ACTION_UNLINK, row.linkIndex, row.check);
        assertFalse(tile.hasLink(machine));
        container.handleAction(player, DistributorContainer.ACTION_CLEAR_LINKS, 0, 0);
        assertEquals(0, tile.linkCount());
        tile.toggleExcluded(machine);
        container.handleAction(player, DistributorContainer.ACTION_CLEAR_EXCLUDED, 0, 0);
        assertEquals(0, tile.excludedCount());
    }

    public static final class DirectionalRf {

        int energy = 100;
        final int capacity = 500;

        public boolean canConnectEnergy(ForgeDirection side) {
            return side == ForgeDirection.UP;
        }

        public int receiveEnergy(ForgeDirection side, int amount, boolean simulate) {
            if (side != ForgeDirection.UP) {
                return 0;
            }
            int accepted = Math.min(Math.max(0, amount), capacity - energy);
            if (!simulate) {
                energy += accepted;
            }
            return accepted;
        }

        public int extractEnergy(ForgeDirection side, int amount, boolean simulate) {
            if (side != ForgeDirection.UP) {
                return 0;
            }
            int taken = Math.min(Math.max(0, amount), energy);
            if (!simulate) {
                energy -= taken;
            }
            return taken;
        }

        public int getEnergyStored(ForgeDirection side) {
            return side == ForgeDirection.UP ? energy : 0;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return side == ForgeDirection.UP ? capacity : 0;
        }
    }
}
