package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;
import io.github.miguelsilvaporto.sccport.gravity.PoweredGadget;
import io.github.miguelsilvaporto.sccport.orbit.OrbitFormationItem;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;

/** Planetarium owner, redstone, hidden slots, entries, actions and Little Star controls. */
class CosmosPlanetariumTest {

    private static final class TestGadget extends Item implements PoweredGadget {
    }

    private static final class TestStar extends LittleStarEntity {

        private final String owner;
        int recalls;

        TestStar(net.minecraft.world.World world, String owner) {
            super(world);
            this.owner = owner;
        }

        @Override
        public String func_152113_b() {
            return owner;
        }

        @Override
        public void recall(net.minecraft.entity.player.EntityPlayer player) {
            recalls++;
            setPosition(player.posX, player.posY + 1.0D, player.posZ);
        }
    }

    private static boolean hasKey(CosmosTestWorld.TestPlayerMP player, String key) {
        for (IChatComponent component : player.messages) {
            if (component instanceof ChatComponentTranslation
                && key.equals(((ChatComponentTranslation) component).getKey())) {
                return true;
            }
        }
        return false;
    }

    private static ChatComponentTranslation lastTranslation(CosmosTestWorld.TestPlayerMP player) {
        for (int i = player.messages.size() - 1; i >= 0; i--) {
            if (player.messages.get(i) instanceof ChatComponentTranslation) {
                return (ChatComponentTranslation) player.messages.get(i);
            }
        }
        return null;
    }

    @Test
    void ownerRedstoneProjectionAndNbtRules() {
        CosmosTestWorld world = CosmosTestWorld.create();
        TileEntityPlanetarium tile = world.placePlanetarium(0, 64, 0);
        CosmosTestWorld.TestPlayerMP owner = world.playerMP("Placer", 0.5D, 65.0D, 0.5D);
        CosmosTestWorld.TestPlayerMP other = world.playerMP("Other", 1.5D, 65.0D, 0.5D);
        CosmosTestWorld.TestPlayerMP op = world.playerMP("Op", 1.5D, 65.0D, 0.5D);
        op.operator = true;

        assertTrue(tile.projection());
        assertFalse(tile.powered());
        assertTrue(tile.projecting());
        assertTrue(tile.mayUse(owner), "no owner yet allows use");
        assertFalse(tile.mayUse(null));

        CosmosContent.PLANETARIUM.onBlockPlacedBy(world, 0, 64, 0, owner, new ItemStack(CosmosContent.PLANETARIUM));
        assertEquals(owner.getUniqueID(), tile.owner());
        assertEquals("Placer", tile.ownerName());
        assertEquals("Placer", tile.ownerText());
        assertTrue(tile.mayUse(owner));
        assertFalse(tile.mayUse(other));
        assertTrue(tile.mayUse(op), "OP permission 2 may use another player's planetarium");

        // Non-owner right click: message, no projection toggle.
        assertTrue(CosmosContent.PLANETARIUM.onBlockActivated(world, 0, 64, 0, other, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(hasKey(other, "scc.planetarium.notyours"));
        ChatComponentTranslation notYours = lastTranslation(other);
        assertEquals("scc.planetarium.notyours", notYours.getKey());
        assertEquals("Placer", notYours.getFormatArgs()[0]);
        assertTrue(tile.projection());

        // Owner sneak click toggles projection off, then on.
        owner.sneaking = true;
        assertTrue(CosmosContent.PLANETARIUM.onBlockActivated(world, 0, 64, 0, owner, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(tile.projection());
        assertTrue(hasKey(owner, "scc.planetarium.projection.off"));
        assertTrue(world.sounds.contains(SccSoundEvents.AMETHYST_RESONATE));
        assertTrue(CosmosContent.PLANETARIUM.onBlockActivated(world, 0, 64, 0, owner, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(tile.projection());
        assertTrue(hasKey(owner, "scc.planetarium.projection.on"));
        owner.sneaking = false;

        // Redstone polls every 10 ticks and disables projection without changing the toggle.
        world.setPoweredAt(0, 64, 0, true);
        for (int i = 0; i < 9; i++) {
            tile.updateEntity();
        }
        assertFalse(tile.powered());
        tile.updateEntity();
        assertTrue(tile.powered());
        assertFalse(tile.projecting());
        assertFalse(TileEntityPlanetarium.projected(world, 0, 64, 0));
        world.setPoweredAt(0, 64, 0, false);
        for (int i = 0; i < 10; i++) {
            tile.updateEntity();
        }
        assertFalse(tile.powered());
        assertTrue(tile.projecting());
        assertTrue(TileEntityPlanetarium.projected(world, 0, 64, 0));
        assertFalse(TileEntityPlanetarium.projected(null, 0, 64, 0));
        assertFalse(TileEntityPlanetarium.projected(world, 200, 64, 200));

        // NBT roundtrip and settings.
        UUID id = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
        tile.setOwner(id, "NbtOwner");
        tile.setProjection(false);
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        TileEntityPlanetarium loaded = new TileEntityPlanetarium();
        loaded.readFromNBT(tag);
        assertEquals(id, loaded.owner());
        assertEquals("NbtOwner", loaded.ownerName());
        assertFalse(loaded.projection());
        assertFalse(loaded.projecting());
        NBTTagCompound settings = tile.captureSettings();
        assertTrue(settings.hasKey("projection"));
        assertFalse(settings.getBoolean("projection"));
        TileEntityPlanetarium applied = new TileEntityPlanetarium();
        applied.setProjection(false);
        applied.applySettings(new NBTTagCompound());
        assertTrue(applied.projection());
        applied.applySettings(settings);
        assertFalse(applied.projection());
        assertTrue(
            new TileEntityPlanetarium().captureSettings()
                .hasNoTags());
        NBTTagCompound malformed = new NBTTagCompound();
        malformed.setString("PlanetOwner", "not-a-uuid");
        loaded.readFromNBT(malformed);
        assertNull(loaded.owner());
        assertTrue(loaded.projection(), "missing projection key defaults to true");
        assertFalse(loaded.powered());

        tile.setProjection(true);
        AxisAlignedBB on = tile.getRenderBoundingBox();
        assertEquals(-12.5D, on.minX);
        assertEquals(13.5D, on.maxX);
        assertEquals(78.5D, on.maxY);
        tile.setProjection(false);
        AxisAlignedBB off = tile.getRenderBoundingBox();
        assertEquals(-0.25D, off.minX);
        assertEquals(1.25D, off.maxX);
        assertEquals(65.25D, off.maxY);
    }

    @Test
    void hiddenSlotsCoverOriginalCountAndPlayerInventorySync() {
        CosmosTestWorld world = CosmosTestWorld.create();
        world.placePlanetarium(0, 64, 0);
        CosmosTestWorld.TestPlayerMP player = world.playerMP("Menu", 0.5D, 65.0D, 0.5D);
        ContainerPlanetarium menu = new ContainerPlanetarium(player.inventory, world, 0, 64, 0);
        assertEquals(ContainerPlanetarium.SLOTS, menu.inventorySlots.size());
        assertEquals(41, ContainerPlanetarium.SLOTS);
        int realSlots = 0;
        for (int i = 0; i < menu.inventorySlots.size(); i++) {
            net.minecraft.inventory.Slot slot = menu.inventorySlots.get(i);
            assertEquals(-2000, slot.xDisplayPosition);
            assertEquals(-2000, slot.yDisplayPosition);
            if (slot.inventory == player.inventory) {
                realSlots++;
            }
        }
        assertEquals(40, realSlots, "36 main + 4 armour slots sync the whole 1.7.10 inventory");
        assertEquals(41, menu.inventorySlots.size(), "41 hidden slots like the original");
        assertNull(menu.transferStackInSlot(player, 0));
        assertTrue(menu.canInteractWith(player));
        assertEquals(0, menu.x());
        assertEquals(64, menu.y());
        assertEquals(0, menu.z());
        assertFalse(menu.canInteractWith(null));
        assertFalse(menu.canInteractWith(world.playerMP("Far", 50.0D, 65.0D, 50.0D)));
        world.putBlock(0, 64, 0, net.minecraft.init.Blocks.stone, 0);
        assertFalse(menu.canInteractWith(player));

        // Clicking a hidden slot cannot duplicate or lose the player's item.
        CosmosTestWorld world2 = CosmosTestWorld.create();
        world2.placePlanetarium(0, 64, 0);
        CosmosTestWorld.TestPlayerMP p2 = world2.playerMP("Click", 0.5D, 65.0D, 0.5D);
        ContainerPlanetarium menu2 = new ContainerPlanetarium(p2.inventory, world2, 0, 64, 0);
        ItemStack stack = new ItemStack(new Item(), 5);
        p2.inventory.mainInventory[0] = stack;
        p2.inventory.setItemStack(new ItemStack(new Item(), 3));
        menu2.slotClick(40, 0, 0, p2);
        assertSame(stack, p2.inventory.mainInventory[0]);
        assertEquals(5, stack.stackSize);
        assertNotNull(p2.inventory.getItemStack());
        assertEquals(3, p2.inventory.getItemStack().stackSize);
    }

    @Test
    void entriesShowsAndGearFormationActions() {
        CosmosTestWorld world = CosmosTestWorld.create();
        world.placePlanetarium(0, 64, 0);
        CosmosTestWorld.TestPlayerMP player = world.playerMP("Actions", 0.5D, 65.0D, 0.5D);
        ItemStack formation = new ItemStack(new OrbitFormationItem());
        ItemStack drill = new ItemStack(new StellarDrillItem());
        StellarGear.setTier(drill, 1);
        ItemStack gadget = new ItemStack(new TestGadget());
        ItemStack plain = new ItemStack(new Item());

        assertFalse(ContainerPlanetarium.shows(null));
        assertFalse(ContainerPlanetarium.shows(plain));
        assertTrue(ContainerPlanetarium.shows(formation));
        assertTrue(ContainerPlanetarium.shows(drill));
        assertTrue(ContainerPlanetarium.shows(gadget));

        player.inventory.armorInventory[3] = new ItemStack(new StellarDrillItem());
        StellarGear.setTier(player.inventory.armorInventory[3], 2);
        player.inventory.currentItem = 5;
        player.inventory.mainInventory[5] = drill;
        player.inventory.mainInventory[0] = formation;
        player.inventory.mainInventory[3] = gadget;
        player.inventory.mainInventory[9] = new ItemStack(new StellarDrillItem());
        player.inventory.mainInventory[10] = plain;
        List<Integer> entries = ContainerPlanetarium.entries(player);
        assertEquals(java.util.Arrays.asList(39, 5, 0, 3, 9), entries);
        assertSame(player.inventory.armorInventory[3], ContainerPlanetarium.stackAt(player, 39));
        assertNull(ContainerPlanetarium.stackAt(player, 40));
        assertNull(ContainerPlanetarium.stackAt(player, -1));

        ContainerPlanetarium menu = new ContainerPlanetarium(player.inventory, world, 0, 64, 0);
        // Formation is entries index 2; action 60 toggles its on/off bit.
        assertTrue(OrbitFormationItem.on(formation));
        assertTrue(menu.handleAction(player, 2 * 64 + ContainerPlanetarium.ACT_FORMATION));
        assertFalse(OrbitFormationItem.on(formation));
        assertTrue(menu.handleAction(player, 2 * 64 + ContainerPlanetarium.ACT_FORMATION));
        assertTrue(OrbitFormationItem.on(formation));
        assertTrue(world.sounds.contains(SccSoundEvents.UI_CLICK));
        assertFalse(menu.handleAction(player, 2 * 64 + 61), "unknown formation action must fail");
        assertFalse(menu.handleAction(player, 3 * 64 + 0), "plain gadget has no switch");
        assertFalse(menu.handleAction(player, 99 * 64), "out-of-range entry must fail");
        assertFalse(menu.handleAction(player, -1));

        // Gear switch uses StellarGear.apply; EMBER is toggleable at tier 1.
        int beforeOff = StellarGear.off(drill);
        assertTrue(menu.handleAction(player, 1 * 64 + GearEffect.EMBER.ordinal()));
        assertTrue(StellarGear.off(drill) != beforeOff);
        assertTrue(menu.handleAction(player, 1 * 64 + GearEffect.EMBER.ordinal()));
        assertEquals(beforeOff, StellarGear.off(drill));
        assertFalse(menu.handleAction(player, 1 * 64 + 99));
        assertFalse(menu.handleAction(null, 0));
    }

    @Test
    void littleStarSitFollowCallAndMessages() {
        CosmosTestWorld world = CosmosTestWorld.create();
        world.placePlanetarium(0, 64, 0);
        CosmosTestWorld.TestPlayerMP owner = world.playerMP("StarOwner", 0.5D, 65.0D, 0.5D);
        CosmosTestWorld.TestPlayerMP other = world.playerMP("StarOther", 0.5D, 65.0D, 0.5D);
        ContainerPlanetarium menu = new ContainerPlanetarium(owner.inventory, world, 0, 64, 0);
        assertTrue(
            ContainerPlanetarium.stars(owner)
                .isEmpty());
        assertTrue(menu.handleAction(owner, ContainerPlanetarium.STAR_SIT));
        assertTrue(hasKey(owner, "scc.planetarium.nostar"));

        TestStar a = new TestStar(
            world,
            owner.getUniqueID()
                .toString());
        a.setPosition(5.0D, 65.0D, 5.0D);
        world.addEntity(a);
        TestStar b = new TestStar(
            world,
            owner.getUniqueID()
                .toString());
        b.setPosition(-5.0D, 65.0D, 5.0D);
        world.addEntity(b);
        TestStar foreign = new TestStar(
            world,
            other.getUniqueID()
                .toString());
        foreign.setPosition(1.0D, 65.0D, 1.0D);
        world.addEntity(foreign);
        TestStar dead = new TestStar(
            world,
            owner.getUniqueID()
                .toString());
        dead.setPosition(1.0D, 65.0D, 1.0D);
        dead.setDead();
        world.addEntity(dead);
        TestStar far = new TestStar(
            world,
            owner.getUniqueID()
                .toString());
        far.setPosition(200.0D, 65.0D, 200.0D);
        world.addEntity(far);

        List<LittleStarEntity> stars = ContainerPlanetarium.stars(owner);
        assertEquals(2, stars.size());
        assertTrue(stars.contains(a) && stars.contains(b));

        assertTrue(menu.handleAction(owner, ContainerPlanetarium.STAR_SIT));
        assertTrue(a.sitting() && b.sitting());
        assertTrue(hasKey(owner, "scc.star.sit"));
        assertTrue(menu.handleAction(owner, ContainerPlanetarium.STAR_SIT));
        assertFalse(a.sitting() || b.sitting());
        assertTrue(hasKey(owner, "scc.star.follow"));

        assertTrue(menu.handleAction(owner, ContainerPlanetarium.STAR_CALL));
        assertEquals(1, a.recalls);
        assertEquals(1, b.recalls);
        assertEquals(owner.posY + 1.0D, a.posY, 1.0E-6D);
        ChatComponentTranslation called = lastTranslation(owner);
        assertEquals("scc.planetarium.called", called.getKey());
        assertEquals(2, ((Number) called.getFormatArgs()[0]).intValue());
        assertEquals(0, foreign.recalls);
        assertEquals(0, far.recalls);
    }
}
