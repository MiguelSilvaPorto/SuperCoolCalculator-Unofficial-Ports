/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Orbit Formation item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/OrbitFormationItem.java. NBT keys keep the original names (orbit_satellites, off).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.gear.GearLink;

/** Stackable formation ring: [role ordinals] in orbit_satellites, off bit and its own 250k FE. */
public class ItemOrbitFormation extends Item {

    public static final String TAG_RING = "orbit_satellites";
    public static final String TAG_OFF = "off";
    public static final String TAG_ENERGY = "energy";
    public static final int CAPACITY = 250000;
    public static final int MAX_SLOTS = 6;

    public ItemOrbitFormation() {
        setMaxStackSize(1);
        setUnlocalizedName("orbit_formation");
        setTextureName(CosmosMod.MODID + ":orbit_formation");
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    private static NBTTagCompound tag(ItemStack stack) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        return stack.stackTagCompound;
    }

    /** Always 4..6 entries; -1 means an empty slot. */
    public static int[] ring(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return new int[] { -1, -1, -1, -1 };
        }
        int[] saved = stack.hasTagCompound() ? stack.stackTagCompound.getIntArray(TAG_RING) : new int[0];
        int length = saved.length == 0 ? 4 : Math.max(4, Math.min(MAX_SLOTS, saved.length));
        while (length > 4 && saved[length - 1] < 0) {
            length--;
        }
        int[] ring = new int[length];
        for (int i = 0; i < length; i++) {
            int value = i < saved.length ? saved[i] : -1;
            ring[i] = value >= 0 && value < OrbitRole.values().length ? value : -1;
        }
        return ring;
    }

    public static void setRing(ItemStack stack, int[] values) {
        if (stack == null) {
            return;
        }
        int length = values == null ? 4 : Math.max(4, Math.min(MAX_SLOTS, values.length));
        int[] saved = new int[length];
        for (int i = 0; i < length; i++) {
            int value = values != null && i < values.length ? values[i] : -1;
            saved[i] = value >= 0 && value < OrbitRole.values().length ? value : -1;
        }
        tag(stack).setIntArray(TAG_RING, saved);
    }

    public static boolean isOn(ItemStack stack) {
        return stack != null && (!stack.hasTagCompound() || (stack.stackTagCompound.getByte(TAG_OFF) & 1) == 0);
    }

    public static void setOn(ItemStack stack, boolean on) {
        if (stack == null) {
            return;
        }
        NBTTagCompound compound = tag(stack);
        if (on) {
            compound.setByte(TAG_OFF, (byte) (compound.getByte(TAG_OFF) & ~1));
        } else {
            compound.setByte(TAG_OFF, (byte) (compound.getByte(TAG_OFF) | 1));
        }
    }

    public static boolean toggle(ItemStack stack) {
        boolean next = !isOn(stack);
        setOn(stack, next);
        return next;
    }

    public static int count(ItemStack stack) {
        int count = 0;
        for (int role : ring(stack)) {
            if (role >= 0) {
                count++;
            }
        }
        return count;
    }

    public static int energy(ItemStack stack) {
        if (stack == null) {
            return 0;
        }
        if (!stack.hasTagCompound() || !stack.stackTagCompound.hasKey(TAG_ENERGY)) {
            return CAPACITY;
        }
        return Math.max(0, Math.min(CAPACITY, stack.stackTagCompound.getInteger(TAG_ENERGY)));
    }

    public static void setEnergy(ItemStack stack, int value) {
        if (stack != null) {
            tag(stack).setInteger(TAG_ENERGY, Math.max(0, Math.min(CAPACITY, value)));
        }
    }

    public static boolean pay(ItemStack stack, int cost) {
        if (stack == null || cost <= 0) {
            return true;
        }
        int have = energy(stack);
        if (have < cost) {
            return false;
        }
        setEnergy(stack, have - cost);
        return true;
    }

    public static boolean addSatellite(ItemStack stack, int roleOrdinal, int openSlots) {
        if (stack == null || roleOrdinal < 0 || roleOrdinal >= OrbitRole.values().length) {
            return false;
        }
        int[] current = ring(stack);
        int limit = Math.max(4, Math.min(MAX_SLOTS, openSlots));
        for (int i = 0; i < limit; i++) {
            if (i >= current.length || current[i] < 0) {
                int[] next = new int[Math.max(Math.min(limit, MAX_SLOTS), current.length)];
                java.util.Arrays.fill(next, -1);
                System.arraycopy(current, 0, next, 0, Math.min(current.length, next.length));
                next[i] = roleOrdinal;
                setRing(stack, next);
                return true;
            }
        }
        return false;
    }

    public static boolean removeSatellite(ItemStack stack, int slot, int openSlots) {
        if (stack == null) {
            return false;
        }
        int[] current = ring(stack);
        if (slot < 0 || slot >= Math.min(openSlots, current.length) || current[slot] < 0) {
            return false;
        }
        current[slot] = -1;
        setRing(stack, current);
        return true;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player == null || world == null) {
            return false;
        }
        if (player.isSneaking()) {
            Block block = world.getBlock(x, y, z);
            if (GearLink.isLinkBlock(block)) {
                if (!world.isRemote) {
                    GearLink.tryLink(stack, world, x, y, z, player);
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world != null && world.isRemote) {
            return stack;
        }
        boolean on = toggle(stack);
        if (world != null && player != null) {
            world.playSoundAtEntity(player, "random.orb", 0.4F, on ? 1.6F : 0.8F);
            player.addChatMessage(
                Chat.line(
                    CosmosText
                        .tr(on ? "scc.orbit.on" : "scc.orbit.off", on ? "Orbit Formation on" : "Orbit Formation off"),
                    on ? EnumChatFormatting.GREEN : EnumChatFormatting.YELLOW));
        }
        return stack;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        boolean on = isOn(stack);
        lines.add(
            (on ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY) + CosmosText
                .tr(on ? "scc.orbit.on" : "scc.orbit.off", on ? "Orbit Formation on" : "Orbit Formation off"));
        lines.add(
            EnumChatFormatting.AQUA + CosmosText
                .trf("scc.orbit.energy", "%s / %s FE", Integer.valueOf(energy(stack)), Integer.valueOf(CAPACITY)));
        int[] ring = ring(stack);
        List<String> details = new ArrayList<String>();
        for (OrbitRole role : OrbitRole.values()) {
            String detail = OrbitRole.detail(ring, role);
            if (!detail.isEmpty()) {
                details.add(EnumChatFormatting.AQUA + detail);
            }
        }
        if (details.isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + CosmosText.tr("scc.orbit.empty", "No satellites yet"));
        } else {
            lines.addAll(details);
        }
        if (OrbitRole.full(ring)) {
            lines.add(
                EnumChatFormatting.GOLD
                    + CosmosText.trf("scc.orbit.full", "Full formation: every role +%s%%", Integer.valueOf(20)));
        }
        if (OrbitRole.combo(ring, OrbitRole.SHOOT, OrbitRole.LIGHT)) {
            lines.add(EnumChatFormatting.LIGHT_PURPLE + CosmosText.tr("scc.orbit.combo.shoot_light", ""));
        }
        if (OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD)) {
            lines.add(EnumChatFormatting.LIGHT_PURPLE + CosmosText.tr("scc.orbit.combo.heal_shield", ""));
        }
        GearLink.Link link = GearLink.link(stack);
        if (link != null) {
            lines.add(
                EnumChatFormatting.GREEN + CosmosText.trf(
                    "scc.orbit.linked",
                    "Linked to the network at %s, %s, %s - collected items go into storage",
                    Integer.valueOf(link.x),
                    Integer.valueOf(link.y),
                    Integer.valueOf(link.z)));
        }
        for (int i = 1; i <= 3; i++) {
            lines.add(EnumChatFormatting.GRAY + CosmosText.tr("scc.gadget.orbit_formation.tip" + i, ""));
        }
    }

    /** Tiny local chat helper to avoid client-only classes in common code. */
    static final class Chat {

        static net.minecraft.util.IChatComponent line(String text, EnumChatFormatting color) {
            net.minecraft.util.ChatComponentText component = new net.minecraft.util.ChatComponentText(text);
            component.getChatStyle()
                .setColor(color);
            return component;
        }
    }
}
