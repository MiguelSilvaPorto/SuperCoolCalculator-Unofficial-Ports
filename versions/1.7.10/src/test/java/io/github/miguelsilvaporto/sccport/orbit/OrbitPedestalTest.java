package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

class OrbitPedestalTest {

    private static final int X = 1;
    private static final int Y = 64;
    private static final int Z = 0;

    @AfterEach
    void clearState() {
        OrbitTicker.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    private static OrbitTestWorld pedestalWorld(int metadata) {
        OrbitTestWorld world = OrbitTestWorld.create();
        world.putTile(X, Y, Z, OrbitTestWorld.PEDESTAL, new TileEntityConstellationPedestal());
        world.setBlockMetadataWithNotify(X, Y, Z, metadata, 3);
        return world;
    }

    private static TileEntityConstellationPedestal tile(OrbitTestWorld world) {
        return (TileEntityConstellationPedestal) world.tile(X, Y, Z);
    }

    private static ContainerConstellationPedestal open(OrbitTestWorld world, OrbitTestWorld.TestPlayerMP player) {
        ContainerConstellationPedestal container = new ContainerConstellationPedestal(player, world, X, Y, Z);
        player.openContainer = container;
        return container;
    }

    private static ItemStack formation(Object... roles) {
        ItemStack stack = new ItemStack(OrbitTestWorld.FORMATION);
        List<Integer> ring = new ArrayList<Integer>();
        for (Object role : roles) {
            ring.add(
                Integer.valueOf(role instanceof OrbitRole ? ((OrbitRole) role).ordinal() : ((Number) role).intValue()));
        }
        OrbitFormationItem.setRing(stack, ring);
        return stack;
    }

    private static int playerSlotIndex(ContainerConstellationPedestal container, int inventorySlot) {
        return inventorySlot < 9 ? 34 + inventorySlot : 7 + inventorySlot - 9;
    }

    private static int findFormationInPlayer(OrbitTestWorld.TestPlayerMP player) {
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (stack != null && stack.getItem() instanceof OrbitFormationItem) {
                return i;
            }
        }
        return -1;
    }

    private static int findPlayerSatellite(OrbitTestWorld.TestPlayerMP player) {
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (stack != null && stack.getItem() instanceof OrbitSatelliteItem) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void metadataSlotsDropsAndShapeMatchTheOriginal() {
        assertEquals(4, ConstellationPedestalBlock.slots(-1));
        assertEquals(4, ConstellationPedestalBlock.slots(0));
        assertEquals(5, ConstellationPedestalBlock.slots(1));
        assertEquals(6, ConstellationPedestalBlock.slots(2));
        assertEquals(6, ConstellationPedestalBlock.slots(7));
        assertEquals(4, ConstellationPedestalBlock.slots((net.minecraft.world.IBlockAccess) null, 0, 0, 0));
        assertEquals(0, OrbitTestWorld.PEDESTAL.damageDropped(-1));
        assertEquals(1, OrbitTestWorld.PEDESTAL.damageDropped(1));
        assertEquals(2, OrbitTestWorld.PEDESTAL.damageDropped(5));
        assertEquals(2, OrbitTestWorld.PEDESTAL_ITEM.getMetadata(7));

        OrbitTestWorld world = pedestalWorld(2);
        List<ItemStack> drops = OrbitTestWorld.PEDESTAL.getDrops(world, X, Y, Z, 2, 0);
        assertEquals(1, drops.size());
        assertSame(
            OrbitTestWorld.PEDESTAL_ITEM,
            drops.get(0)
                .getItem());
        assertEquals(
            2,
            drops.get(0)
                .getItemDamage());
        ItemStack pick = OrbitTestWorld.PEDESTAL.getPickBlock(null, world, X, Y, Z, null);
        assertNotNull(pick);
        assertEquals(2, pick.getItemDamage());

        @SuppressWarnings("unchecked")
        List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
        AxisAlignedBB mask = AxisAlignedBB.getBoundingBox(X, Y, Z, X + 1, Y + 1, Z + 1);
        OrbitTestWorld.PEDESTAL.addCollisionBoxesToList(world, X, Y, Z, mask, boxes, null);
        assertEquals(3, boxes.size());
        assertEquals(
            Y + 14.0D / 16.0D,
            OrbitTestWorld.PEDESTAL.getCollisionBoundingBoxFromPool(world, X, Y, Z).maxY,
            1.0E-9);
        assertFalse(OrbitTestWorld.PEDESTAL.isOpaqueCube());
        assertFalse(OrbitTestWorld.PEDESTAL.renderAsNormalBlock());
        assertEquals(6, OrbitTestWorld.PEDESTAL.getLightValue());
    }

    @Test
    void expansionConsumesInOrderAndNotInCreativeOrOnClient() {
        OrbitTestWorld world = pedestalWorld(0);
        OrbitTestWorld.TestPlayerMP player = world.playerMP("builder", 0, 64, 0);
        ItemStack first = new ItemStack(OrbitTestWorld.EXPANSION_II, 1);
        player.hold(first);
        assertTrue(OrbitTestWorld.PEDESTAL.onBlockActivated(world, X, Y, Z, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(0, world.getBlockMetadata(X, Y, Z));
        assertEquals(1, first.stackSize);
        assertFalse(player.messages.isEmpty());

        ItemStack expansionI = new ItemStack(OrbitTestWorld.EXPANSION_I, 2);
        player.hold(expansionI);
        assertTrue(OrbitTestWorld.PEDESTAL.onBlockActivated(world, X, Y, Z, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(1, world.getBlockMetadata(X, Y, Z));
        assertEquals(1, expansionI.stackSize);
        assertTrue(OrbitTestWorld.PEDESTAL.onBlockActivated(world, X, Y, Z, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(1, world.getBlockMetadata(X, Y, Z));
        assertEquals(1, expansionI.stackSize);

        ItemStack expansionII = new ItemStack(OrbitTestWorld.EXPANSION_II, 1);
        player.hold(expansionII);
        assertTrue(OrbitTestWorld.PEDESTAL.onBlockActivated(world, X, Y, Z, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(2, world.getBlockMetadata(X, Y, Z));
        assertNull(player.inventory.mainInventory[player.inventory.currentItem]);
        assertFalse(expansionII.stackSize > 0);

        ItemStack creative = new ItemStack(OrbitTestWorld.EXPANSION_II, 1);
        player.hold(creative);
        player.capabilities.isCreativeMode = true;
        assertTrue(OrbitTestWorld.PEDESTAL.onBlockActivated(world, X, Y, Z, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(1, creative.stackSize);
        assertEquals(2, world.getBlockMetadata(X, Y, Z));

        OrbitTestWorld client = pedestalWorld(0);
        client.isRemote = true;
        OrbitTestWorld.TestPlayerMP clientPlayer = client.playerMP("client", 0, 64, 0);
        ItemStack clientItem = new ItemStack(OrbitTestWorld.EXPANSION_I, 1);
        clientPlayer.hold(clientItem);
        assertTrue(OrbitTestWorld.PEDESTAL.onBlockActivated(client, X, Y, Z, clientPlayer, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(0, client.getBlockMetadata(X, Y, Z));
        assertEquals(1, clientItem.stackSize);
    }

    @Test
    void containerProjectsTheSatellitesOfTheFormation() {
        OrbitTestWorld world = pedestalWorld(0);
        OrbitTestWorld.TestPlayerMP player = world.playerMP("sitter", 0, 64, 0);
        ItemStack form = formation(0, 1, 2, 3, 4, 5);
        tile(world).setInventorySlotContents(0, form);
        ContainerConstellationPedestal container = open(world, player);
        assertEquals(4, container.open());
        assertEquals(Arrays.asList(0, 1, 2, 3), container.slotsRing());
        assertEquals(Arrays.asList(4, 5), container.extra());
        assertEquals(Arrays.asList(0, 1, 2, 3, 4, 5), container.ring());
        assertEquals(7 + 36, container.inventorySlots.size());
        for (int i = 0; i < 4; i++) {
            Slot slot = (Slot) container.inventorySlots.get(1 + i);
            assertTrue(slot.getHasStack());
            assertEquals(
                OrbitRole.byId(i),
                ((OrbitSatelliteItem) slot.getStack()
                    .getItem()).role());
            assertEquals(1, slot.getSlotStackLimit());
            assertEquals(1, slot.getStack().stackSize);
        }
        assertFalse(((Slot) container.inventorySlots.get(5)).getHasStack());
        assertFalse(((Slot) container.inventorySlots.get(6)).getHasStack());

        Slot formationSlot = (Slot) container.inventorySlots.get(0);
        assertTrue(formationSlot.isItemValid(new ItemStack(OrbitTestWorld.FORMATION)));
        assertFalse(formationSlot.isItemValid(new ItemStack(OrbitTestWorld.SATELLITES[0])));
        assertFalse(formationSlot.isItemValid(new ItemStack(OrbitTestWorld.STONE_ITEM)));
        assertEquals(1, formationSlot.getSlotStackLimit());
        Slot ringSlot = (Slot) container.inventorySlots.get(1);
        assertFalse(ringSlot.isItemValid(new ItemStack(OrbitTestWorld.STONE_ITEM)));
        assertFalse(((Slot) container.inventorySlots.get(5)).isItemValid(new ItemStack(OrbitTestWorld.SATELLITES[5])));

        ringSlot.putStack(null);
        assertEquals(OrbitFormationItem.ring(form), Arrays.asList(-1, 1, 2, 3, 4, 5));
        ringSlot.putStack(new ItemStack(OrbitTestWorld.SATELLITES[OrbitRole.SHOOT.ordinal()]));
        assertEquals(OrbitFormationItem.ring(form), Arrays.asList(1, 1, 2, 3, 4, 5));

        formationSlot.putStack(new ItemStack(OrbitTestWorld.FORMATION));
        assertEquals(Arrays.asList(-1, -1, -1, -1), container.slotsRing());
        assertFalse(((Slot) container.inventorySlots.get(1)).getHasStack());
    }

    @Test
    void expandedPedestalShowsFiveOrSixSlotsAndForbidsEmptyFormationSatellites() {
        OrbitTestWorld world = pedestalWorld(2);
        OrbitTestWorld.TestPlayerMP player = world.playerMP("expanded", 0, 64, 0);
        ContainerConstellationPedestal container = open(world, player);
        assertEquals(6, container.open());
        assertEquals(6, container.positions().length);
        Slot ringSlot = (Slot) container.inventorySlots.get(6);
        assertFalse(ringSlot.isItemValid(new ItemStack(OrbitTestWorld.SATELLITES[0])));
        ((Slot) container.inventorySlots.get(0)).putStack(formation(0, 1, 2, 3, 4, 5));
        assertTrue(ringSlot.isItemValid(new ItemStack(OrbitTestWorld.SATELLITES[5])));
        for (int i = 0; i < 6; i++) {
            assertTrue(((Slot) container.inventorySlots.get(1 + i)).getHasStack(), "slot " + i);
        }
    }

    @Test
    void closingReturnsOnlyTheFormationWithItsRingAndClearsThePedestal() {
        OrbitTestWorld world = pedestalWorld(2);
        OrbitTestWorld.TestPlayerMP player = world.playerMP("closer", 0, 64, 0);
        TileEntityConstellationPedestal pedestal = tile(world);
        pedestal.setInventorySlotContents(0, formation(1, 3, 2, 4));
        ContainerConstellationPedestal container = open(world, player);
        container.onContainerClosed(player);
        player.openContainer = player.inventoryContainer;
        int slot = findFormationInPlayer(player);
        assertTrue(slot >= 0);
        ItemStack returned = player.inventory.mainInventory[slot];
        assertTrue(returned.getItem() instanceof OrbitFormationItem);
        assertEquals(4, OrbitFormationItem.count(returned));
        assertTrue(returned.getTagCompound() != null);
        for (int i = 0; i < TileEntityConstellationPedestal.SIZE; i++) {
            assertNull(pedestal.getStackInSlot(i), "pedestal slot " + i);
        }
        for (ItemStack stack : player.inventory.mainInventory) {
            assertFalse(stack != null && stack.getItem() instanceof OrbitSatelliteItem);
        }
        container.onContainerClosed(player);
        int formations = 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof OrbitFormationItem) {
                formations++;
            }
        }
        assertEquals(1, formations);
    }

    @Test
    void breakingDropsTheFormationOnceClosesViewersAndKeepsTheMetadataDrop() {
        OrbitTestWorld world = pedestalWorld(2);
        OrbitTestWorld.TestPlayerMP viewer = world.playerMP("viewer", 0, 64, 0);
        TileEntityConstellationPedestal pedestal = tile(world);
        pedestal.setInventorySlotContents(0, formation(0, 1, 2, 3));
        ContainerConstellationPedestal container = open(world, viewer);
        OrbitTestWorld.PEDESTAL.breakBlock(world, X, Y, Z, OrbitTestWorld.PEDESTAL, 2);
        assertEquals(1, viewer.closeScreenCalls);
        assertEquals(1, countDrops(world, OrbitTestWorld.FORMATION));
        for (OrbitRole role : OrbitRole.values()) {
            assertEquals(0, countDrops(world, OrbitTestWorld.SATELLITES[role.ordinal()]));
        }
        for (int i = 0; i < TileEntityConstellationPedestal.SIZE; i++) {
            assertNull(pedestal.getStackInSlot(i), "slot " + i);
        }
        assertTrue(pedestal.isBroken());
        assertNull(world.tile(X, Y, Z));

        OrbitTestWorld.PEDESTAL.breakBlock(world, X, Y, Z, OrbitTestWorld.PEDESTAL, 2);
        assertEquals(1, viewer.closeScreenCalls);
        assertEquals(1, countDrops(world, OrbitTestWorld.FORMATION));
    }

    private static int countDrops(OrbitTestWorld world, Item item) {
        int count = 0;
        for (EntityItem entity : world.all(EntityItem.class)) {
            if (entity.getEntityItem()
                .getItem() == item) {
                count += entity.getEntityItem().stackSize;
            }
        }
        return count;
    }

    @Test
    void rawSatellitesInABrokenPedestalAreDroppedWhenThereIsNoFormation() {
        OrbitTestWorld world = pedestalWorld(1);
        OrbitTestWorld.TestPlayerMP viewer = world.playerMP("raw", 0, 64, 0);
        TileEntityConstellationPedestal pedestal = tile(world);
        pedestal.setInventorySlotContents(1, new ItemStack(OrbitTestWorld.SATELLITES[0]));
        pedestal.setInventorySlotContents(2, new ItemStack(OrbitTestWorld.SATELLITES[3]));
        assertNotNull(viewer);
        OrbitTestWorld.PEDESTAL.breakBlock(world, X, Y, Z, OrbitTestWorld.PEDESTAL, 1);
        assertEquals(
            2,
            countDrops(world, OrbitTestWorld.SATELLITES[0]) + countDrops(world, OrbitTestWorld.SATELLITES[3]));
        for (int i = 0; i < TileEntityConstellationPedestal.SIZE; i++) {
            assertNull(pedestal.getStackInSlot(i));
        }
    }

    @Test
    void tileEntityNbtKeepsTheFormationAndItsProjections() {
        OrbitTestWorld world = pedestalWorld(1);
        TileEntityConstellationPedestal pedestal = tile(world);
        ItemStack form = formation(0, 2, 4, 6);
        StellarGear.setEnergy(form, 12345);
        pedestal.setInventorySlotContents(0, form);
        pedestal.setInventorySlotContents(1, new ItemStack(OrbitTestWorld.SATELLITES[0]));
        NBTTagCompound tag = new NBTTagCompound();
        pedestal.writeToNBT(tag);
        TileEntityConstellationPedestal loaded = new TileEntityConstellationPedestal();
        loaded.readFromNBT(tag);
        assertSame(
            pedestal.getStackInSlot(0)
                .getItem(),
            loaded.getStackInSlot(0)
                .getItem());
        assertEquals(Arrays.asList(0, 2, 4, 6), OrbitFormationItem.ring(loaded.getStackInSlot(0)));
        assertEquals(12345, StellarGear.energy(loaded.getStackInSlot(0)));
        assertEquals(
            OrbitRole.COLLECT,
            ((OrbitSatelliteItem) loaded.getStackInSlot(1)
                .getItem()).role());
        assertFalse(loaded.isBroken());
    }

    @Test
    void slotClicksRespectTheOneItemLimitAndNumberKeysNeverTruncateStacks() {
        OrbitTestWorld world = pedestalWorld(0);
        OrbitTestWorld.TestPlayerMP player = world.playerMP("clicker", 0, 64, 0);
        ContainerConstellationPedestal container = open(world, player);

        player.inventory.setItemStack(new ItemStack(OrbitTestWorld.FORMATION));
        container.slotClick(0, 0, 0, player);
        assertNull(player.inventory.getItemStack());
        assertTrue(tile(world).getStackInSlot(0) != null);

        ItemStack satellites = new ItemStack(OrbitTestWorld.SATELLITES[OrbitRole.HEAL.ordinal()], 5);
        player.inventory.setItemStack(satellites);
        container.slotClick(1, 0, 0, player);
        assertEquals(4, player.inventory.getItemStack().stackSize);
        assertEquals(1, tile(world).getStackInSlot(1).stackSize);
        assertEquals(
            OrbitRole.HEAL.ordinal(),
            OrbitFormationItem.ring(tile(world).getStackInSlot(0))
                .get(0)
                .intValue());

        player.inventory.mainInventory[5] = player.inventory.getItemStack();
        player.inventory.setItemStack(null);
        player.inventory.mainInventory[0] = new ItemStack(OrbitTestWorld.SATELLITES[OrbitRole.HEAL.ordinal()], 5);
        container.slotClick(1, 0, 2, player);
        assertEquals(5, player.inventory.mainInventory[0].stackSize);
        assertEquals(1, tile(world).getStackInSlot(1).stackSize);

        player.inventory.setItemStack(new ItemStack(OrbitTestWorld.STONE_ITEM, 3));
        container.slotClick(0, 0, 0, player);
        assertNotNull(tile(world).getStackInSlot(0));
        assertEquals(OrbitFormationItem.count(tile(world).getStackInSlot(0)), 1);
        player.inventory.setItemStack(null);
    }

    @Test
    void randomPedestalOperationsNeverLoseOrDuplicateItems() {
        Random random = new Random(90210L);
        for (int metadata = 0; metadata <= 2; metadata++) {
            for (int seed = 0; seed < 10; seed++) {
                runRandomSession(metadata, random);
            }
        }
    }

    private void runRandomSession(int metadata, Random random) {
        OrbitTestWorld world = pedestalWorld(metadata);
        OrbitTestWorld.TestPlayerMP player = world.playerMP("random" + metadata + random.nextInt(), 0, 64, 0);
        TileEntityConstellationPedestal pedestal = tile(world);
        ItemStack form = formation();
        player.inventory.mainInventory[0] = form;
        player.inventory.currentItem = 0;
        for (int i = 1; i <= 8; i++) {
            OrbitRole role = OrbitRole.byId(random.nextInt(OrbitRole.values().length));
            player.inventory.mainInventory[i] = new ItemStack(
                OrbitTestWorld.SATELLITES[role.ordinal()],
                1 + random.nextInt(3));
        }
        player.inventory.mainInventory[35] = new ItemStack(OrbitTestWorld.STONE_ITEM, 5);
        int[] initial = actualRoleCounts(player, pedestal);
        int total = 0;
        for (int value : initial) {
            total += value;
        }
        assertTrue(total > 0);
        ContainerConstellationPedestal container = open(world, player);
        for (int step = 0; step < 70; step++) {
            int operation = random.nextInt(6);
            if (operation == 0) {
                if (pedestal.getStackInSlot(0) == null || !(pedestal.getStackInSlot(0)
                    .getItem() instanceof OrbitFormationItem)) {
                    int slot = findFormationInPlayer(player);
                    if (slot >= 0) {
                        container.transferStackInSlot(player, playerSlotIndex(container, slot));
                    }
                }
            } else if (operation == 1) {
                if (pedestal.getStackInSlot(0) != null) {
                    container.transferStackInSlot(player, 0);
                }
            } else if (operation == 2) {
                if (pedestal.getStackInSlot(0) != null) {
                    int slot = findPlayerSatellite(player);
                    if (slot >= 0) {
                        container.transferStackInSlot(player, playerSlotIndex(container, slot));
                    }
                }
            } else if (operation == 3) {
                if (pedestal.getStackInSlot(0) != null) {
                    for (int i = 1; i <= container.open(); i++) {
                        if (pedestal.getStackInSlot(i) != null && random.nextInt(3) == 0) {
                            container.transferStackInSlot(player, i);
                            break;
                        }
                    }
                }
            } else if (operation == 4) {
                int stone = -1;
                for (int i = 0; i < player.inventory.mainInventory.length; i++) {
                    ItemStack stack = player.inventory.mainInventory[i];
                    if (stack != null && stack.getItem() == OrbitTestWorld.STONE_ITEM) {
                        stone = i;
                        break;
                    }
                }
                if (stone >= 0) {
                    int before = player.inventory.mainInventory[stone].stackSize;
                    container.transferStackInSlot(player, playerSlotIndex(container, stone));
                    assertEquals(before, player.inventory.mainInventory[stone].stackSize);
                }
            } else if (random.nextInt(4) == 0) {
                container.onContainerClosed(player);
                player.openContainer = player.inventoryContainer;
                assertEquals(1, countFormations(player, pedestal));
                container = open(world, player);
            }
            int[] now = actualRoleCounts(player, pedestal);
            assertEquals(initial.length, now.length);
            for (int role = 0; role < now.length; role++) {
                assertEquals(initial[role], now[role], "role " + role + " at metadata " + metadata);
            }
            assertEquals(1, countFormations(player, pedestal));
            for (int i = 1; i < TileEntityConstellationPedestal.SIZE; i++) {
                ItemStack projection = pedestal.getStackInSlot(i);
                if (projection != null) {
                    assertEquals(1, projection.stackSize);
                }
            }
        }
        container.onContainerClosed(player);
        player.openContainer = player.inventoryContainer;
        assertEquals(1, countFormations(player, pedestal));
        assertNull(pedestal.getStackInSlot(0));
        for (int i = 1; i < TileEntityConstellationPedestal.SIZE; i++) {
            assertNull(pedestal.getStackInSlot(i));
        }
        int[] end = actualRoleCounts(player, pedestal);
        for (int role = 0; role < initial.length; role++) {
            assertEquals(initial[role], end[role]);
        }
    }

    private static int countFormations(OrbitTestWorld.TestPlayerMP player, TileEntityConstellationPedestal pedestal) {
        int count = 0;
        if (pedestal.getStackInSlot(0) != null && pedestal.getStackInSlot(0)
            .getItem() instanceof OrbitFormationItem) {
            count++;
        }
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof OrbitFormationItem) {
                count++;
            }
        }
        return count;
    }

    private static int[] actualRoleCounts(OrbitTestWorld.TestPlayerMP player,
        TileEntityConstellationPedestal pedestal) {
        int[] counts = new int[OrbitRole.values().length];
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof OrbitSatelliteItem) {
                OrbitRole role = ((OrbitSatelliteItem) stack.getItem()).role();
                counts[role.ordinal()] += stack.stackSize;
            }
        }
        ItemStack form = pedestal.getStackInSlot(0);
        if (form == null || !(form.getItem() instanceof OrbitFormationItem)) {
            int slot = findFormationInPlayer(player);
            form = slot < 0 ? null : player.inventory.mainInventory[slot];
        }
        assertNotNull(form);
        for (Integer role : OrbitFormationItem.ring(form)) {
            if (role != null && role.intValue() >= 0) {
                counts[role.intValue()]++;
            }
        }
        return counts;
    }
}
