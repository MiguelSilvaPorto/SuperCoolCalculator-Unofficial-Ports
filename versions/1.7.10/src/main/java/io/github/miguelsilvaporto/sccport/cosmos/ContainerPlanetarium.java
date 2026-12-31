/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Planetarium menu adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/PlanetariumMenu.java. Hidden slots keep the player inventory synced.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;
import io.github.miguelsilvaporto.sccport.gravity.PoweredGadget;
import io.github.miguelsilvaporto.sccport.orbit.OrbitFormationItem;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Inventory list and actions of the Planetarium; no visible slots. */
public class ContainerPlanetarium extends SccContainer {

    public static final int SLOTS = 41;
    public static final int ACT_FORMATION = 60;
    public static final int STAR_SIT = 5000;
    public static final int STAR_CALL = 5001;
    public static final int STAR_RANGE = 128;

    private static final IInventory DUMMY_INVENTORY = new InventoryBasic("planetarium_dummy", false, 1);

    private static final class HiddenDummySlot extends Slot {

        HiddenDummySlot(IInventory inventory) {
            super(inventory, 0, -2000, -2000);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return false;
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            return false;
        }

        @Override
        public ItemStack getStack() {
            return null;
        }

        @Override
        public void putStack(ItemStack stack) {}
    }

    private final int x;
    private final int y;
    private final int z;
    private final World world;

    public ContainerPlanetarium(InventoryPlayer inventory, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        // Hidden slots of the player inventory keep item NBT and charge bars in sync while open.
        for (int i = 0; i < 36; i++) {
            addSlotToContainer(new Slot(inventory, i, -2000, -2000));
        }
        for (int i = 0; i < 4; i++) {
            addSlotToContainer(new Slot(inventory, 36 + i, -2000, -2000));
        }
        // Original SLOTS=41: 1.7.10 has no offhand, so the 41st hidden slot is a non-interactive dummy.
        addSlotToContainer(new HiddenDummySlot(DUMMY_INVENTORY));
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public static boolean shows(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        return StellarGear.isGear(stack) || stack.getItem() instanceof OrbitFormationItem
            || stack.getItem() instanceof PoweredGadget;
    }

    /** Inventory indices: hands/armour/hotbar first, then main inventory; unique. */
    public static List<Integer> entries(EntityPlayer player) {
        List<Integer> result = new ArrayList<Integer>();
        if (player == null || player.inventory == null) {
            return result;
        }
        Set<Integer> seen = new LinkedHashSet<Integer>();
        for (int i = 0; i < 4; i++) {
            seen.add(Integer.valueOf(36 + i));
        }
        seen.add(Integer.valueOf(player.inventory.currentItem));
        for (int i = 0; i < 9; i++) {
            seen.add(Integer.valueOf(i));
        }
        for (int i = 9; i < 36; i++) {
            seen.add(Integer.valueOf(i));
        }
        for (Integer index : seen) {
            int slot = index.intValue();
            ItemStack stack = stackAt(player, slot);
            if (shows(stack)) {
                result.add(index);
            }
        }
        return result;
    }

    public static ItemStack stackAt(EntityPlayer player, int index) {
        if (player == null || player.inventory == null) {
            return null;
        }
        if (index >= 0 && index < player.inventory.mainInventory.length) {
            return player.inventory.mainInventory[index];
        }
        if (index >= 36 && index < 40) {
            return player.inventory.armorInventory[index - 36];
        }
        return null;
    }

    public static List<LittleStarEntity> stars(EntityPlayer player) {
        List<LittleStarEntity> result = new ArrayList<LittleStarEntity>();
        if (player == null || player.worldObj == null) {
            return result;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            player.posX - STAR_RANGE,
            player.posY - STAR_RANGE,
            player.posZ - STAR_RANGE,
            player.posX + STAR_RANGE,
            player.posY + STAR_RANGE,
            player.posZ + STAR_RANGE);
        for (Object object : player.worldObj.getEntitiesWithinAABB(LittleStarEntity.class, box)) {
            if (!(object instanceof LittleStarEntity)) {
                continue;
            }
            LittleStarEntity star = (LittleStarEntity) object;
            if (star.isEntityAlive() && player.getUniqueID()
                .toString()
                .equals(star.func_152113_b())) {
                result.add(star);
            }
        }
        return result;
    }

    public boolean handleAction(EntityPlayer player, int encoded) {
        if (world == null || world.isRemote || player == null) {
            return false;
        }
        if (encoded == STAR_SIT || encoded == STAR_CALL) {
            List<LittleStarEntity> stars = stars(player);
            if (stars.isEmpty()) {
                player.addChatMessage(chat("scc.planetarium.nostar", EnumChatFormatting.GRAY));
                return true;
            }
            if (encoded == STAR_CALL) {
                for (LittleStarEntity star : stars) {
                    star.recall(player);
                }
                player.addChatMessage(
                    chat("scc.planetarium.called", EnumChatFormatting.GOLD, Integer.valueOf(stars.size())));
                return true;
            }
            boolean anyFollowing = false;
            for (LittleStarEntity star : stars) {
                if (!star.sitting()) {
                    anyFollowing = true;
                }
            }
            for (LittleStarEntity star : stars) {
                star.setSitting(anyFollowing);
            }
            player.addChatMessage(
                chat(anyFollowing ? "scc.star.sit" : "scc.star.follow", EnumChatFormatting.GOLD));
            return true;
        }
        if (encoded < 0) {
            return false;
        }
        int index = encoded / 64;
        int sub = encoded % 64;
        List<Integer> list = entries(player);
        if (index < 0 || index >= list.size()) {
            return false;
        }
        ItemStack stack = stackAt(
            player,
            list.get(index)
                .intValue());
        if (stack == null) {
            return false;
        }
        boolean changed = false;
        if (stack.getItem() instanceof OrbitFormationItem) {
            if (sub == ACT_FORMATION) {
                OrbitFormationItem.toggle(stack);
                ServerSounds
                    .playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, SccSoundEvents.UI_CLICK, 0.4F, 1.6F);
                changed = true;
            }
        } else if (StellarGear.isGear(stack)) {
            changed = StellarGear.apply(stack, sub);
        }
        if (changed) {
            syncInventory(player);
        }
        return changed;
    }

    private static IChatComponent chat(String key, EnumChatFormatting colour, Object... args) {
        IChatComponent message = new ChatComponentTranslation(key, args);
        message.getChatStyle()
            .setColor(colour);
        return message;
    }

    static void syncInventory(EntityPlayer player) {
        if (player == null) {
            return;
        }
        if (player.inventory != null) {
            player.inventory.markDirty();
        }
        if (player instanceof EntityPlayerMP) {
            try {
                ((EntityPlayerMP) player).inventoryContainer.detectAndSendChanges();
            } catch (Throwable ignored) {
                // The player inventory is still synced on its next slot check.
            }
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockPlanetarium)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    public void sendAction(int encoded) {
        CosmosNetwork.sendAction(x, y, z, encoded, 0);
    }
}
