/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Orbit Formation item and its ring,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitFormationItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import cofh.api.energy.IEnergyContainerItem;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.gear.GearEnergy;
import io.github.miguelsilvaporto.sccport.gear.GearLink;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gravity.PoweredGadget;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** The formation that carries up to six satellites in its own NBT. */
@Optional.Interface(iface = "cofh.api.energy.IEnergyContainerItem", modid = "CoFHAPI|energy", striprefs = true)
public class OrbitFormationItem extends Item implements PoweredGadget, IEnergyContainerItem {

    public static final int OFF_BIT = 1;
    public static final int SLOTS = 4;
    public static final int SLOTS_MAX = 6;
    public static final String TAG_ORBIT = "orbit";

    public OrbitFormationItem() {
        setUnlocalizedName("orbit_formation");
        setTextureName(OrbitMod.MODID + ":orbit_formation");
        setMaxStackSize(1);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    /** Always four entries (padded with -1), at most six; invalid roles become -1. */
    public static List<Integer> ring(ItemStack stack) {
        int[] raw = raw(stack);
        int size = Math.max(SLOTS, Math.min(SLOTS_MAX, raw == null ? 0 : raw.length));
        List<Integer> result = new ArrayList<Integer>(size);
        for (int i = 0; i < size; i++) {
            int value = raw != null && i < raw.length ? raw[i] : -1;
            result.add(OrbitRole.byId(value) == null ? Integer.valueOf(-1) : Integer.valueOf(value));
        }
        return result;
    }

    private static int[] raw(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        NBTTagCompound tag = StellarGear.tag(stack, false);
        if (tag == null || !tag.hasKey(TAG_ORBIT)) {
            return null;
        }
        return tag.getIntArray(TAG_ORBIT);
    }

    /** Stores a ring of four to six roles, padded and cleaned like {@link #ring(ItemStack)}. */
    public static void setRing(ItemStack stack, List<Integer> ring) {
        if (stack == null) {
            return;
        }
        int size = Math.max(SLOTS, Math.min(SLOTS_MAX, ring == null ? 0 : ring.size()));
        int[] values = new int[size];
        for (int i = 0; i < size; i++) {
            Integer value = ring != null && i < ring.size() ? ring.get(i) : null;
            int role = value == null ? -1 : value.intValue();
            values[i] = OrbitRole.byId(role) == null ? -1 : role;
        }
        StellarGear.tag(stack, true)
            .setIntArray(TAG_ORBIT, values);
    }

    public static boolean on(ItemStack stack) {
        return (StellarGear.off(stack) & OFF_BIT) == 0;
    }

    /** Flips the off bit without sound or message; returns the new state. */
    public static boolean toggle(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        StellarGear.setOff(stack, StellarGear.off(stack) ^ OFF_BIT);
        return on(stack);
    }

    public static int count(ItemStack stack) {
        int count = 0;
        for (Integer role : ring(stack)) {
            if (role != null && role.intValue() >= 0) {
                count++;
            }
        }
        return count;
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player == null || world == null || player.isSneaking()) {
            return false;
        }
        return OrbitLink.tryLink(stack, world, x, y, z, player);
    }

    public static void flip(EntityPlayer player, ItemStack stack) {
        if (player == null || stack == null) {
            return;
        }
        StellarGear.setOff(stack, StellarGear.off(stack) ^ OFF_BIT);
        boolean on = on(stack);
        OrbitText.message(
            player,
            on ? EnumChatFormatting.GOLD : EnumChatFormatting.GRAY,
            on ? "scc.orbit.on" : "scc.orbit.off");
        ServerSounds.playAt(
            player.worldObj,
            player.posX,
            player.posY,
            player.posZ,
            on ? SccSoundEvents.BEACON_ACTIVATE : SccSoundEvents.BEACON_DEACTIVATE,
            0.4F,
            1.6F);
        PlayerItems.changed(player);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player != null && world != null && !world.isRemote) {
            flip(player, stack);
        }
        return stack;
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return on(stack) && count(stack) > 0;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        int capacity = StellarGear.capacity(stack);
        return capacity <= 0 ? 0.0D : 1.0D - (double) StellarGear.energy(stack) / (double) capacity;
    }

    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item));
        ItemStack full = new ItemStack(item);
        StellarGear.setEnergy(full, StellarGear.capacity(full));
        List<Integer> starter = new ArrayList<Integer>();
        starter.add(Integer.valueOf(OrbitRole.COLLECT.ordinal()));
        starter.add(Integer.valueOf(OrbitRole.SHOOT.ordinal()));
        starter.add(Integer.valueOf(OrbitRole.HEAL.ordinal()));
        starter.add(Integer.valueOf(OrbitRole.LIGHT.ordinal()));
        setRing(full, starter);
        list.add(full);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        if (lines == null) {
            return;
        }
        boolean on = on(stack);
        OrbitText.add(
            lines,
            on ? EnumChatFormatting.GOLD : EnumChatFormatting.GRAY,
            OrbitText.tr(on ? "scc.orbit.state.on" : "scc.orbit.state.off"));
        int energy = StellarGear.energy(stack);
        OrbitText.add(
            lines,
            energy > 0 ? EnumChatFormatting.AQUA : EnumChatFormatting.RED,
            OrbitText.tr("scc.gear.tip.energy", StellarGear.fe(energy), StellarGear.fe(StellarGear.capacity(stack))));
        List<Integer> ring = ring(stack);
        if (count(stack) == 0) {
            OrbitText.add(lines, EnumChatFormatting.DARK_GRAY, OrbitText.tr("scc.orbit.empty"));
        } else {
            for (int i = 0; i < ring.size(); i++) {
                OrbitRole role = OrbitRole.byId(
                    ring.get(i)
                        .intValue());
                if (role == null) {
                    continue;
                }
                int same = OrbitRole.sameNeighbours(ring, i);
                StringBuilder line = new StringBuilder();
                line.append(OrbitText.chatColor(role.color))
                    .append(" \u25cf ")
                    .append(EnumChatFormatting.GRAY)
                    .append(role.title());
                if (same > 0) {
                    line.append(EnumChatFormatting.GREEN)
                        .append(" +")
                        .append(Math.round(same * 0.35F * 100.0F))
                        .append("%");
                }
                if (OrbitRole.inCombo(ring, i)) {
                    line.append(' ')
                        .append(EnumChatFormatting.LIGHT_PURPLE)
                        .append(OrbitText.tr("scc.orbit.combo.tag"));
                }
                OrbitText.add(lines, line.toString());
            }
            if (OrbitRole.fullFormation(ring)) {
                OrbitText.add(
                    lines,
                    EnumChatFormatting.GOLD,
                    OrbitText.tr("scc.orbit.full", Integer.valueOf(Math.round(20.0F))));
            }
            if (OrbitRole.combo(ring, OrbitRole.SHOOT, OrbitRole.LIGHT)) {
                OrbitText.add(lines, EnumChatFormatting.LIGHT_PURPLE, OrbitText.tr("scc.orbit.combo.shoot_light"));
            }
            if (OrbitRole.combo(ring, OrbitRole.HEAL, OrbitRole.SHIELD)) {
                OrbitText.add(lines, EnumChatFormatting.LIGHT_PURPLE, OrbitText.tr("scc.orbit.combo.heal_shield"));
            }
        }
        GearLink.Link link = GearLink.link(stack);
        if (link != null) {
            OrbitText.add(
                lines,
                EnumChatFormatting.DARK_AQUA,
                OrbitText
                    .tr("scc.orbit.linked", Integer.valueOf(link.x), Integer.valueOf(link.y), Integer.valueOf(link.z)));
        }
        OrbitText.tipLines("orbit_formation", lines);
    }

    public static List<Integer> emptyRing() {
        return Collections.unmodifiableList(new ArrayList<Integer>(Collections.<Integer>nCopies(SLOTS, -1)));
    }

    @Override
    public int receiveEnergy(ItemStack stack, int amount, boolean simulate) {
        return GearEnergy.receiveEnergy(stack, amount, simulate);
    }

    @Override
    public int extractEnergy(ItemStack stack, int amount, boolean simulate) {
        return 0;
    }

    @Override
    public int getEnergyStored(ItemStack stack) {
        return StellarGear.energy(stack);
    }

    @Override
    public int getMaxEnergyStored(ItemStack stack) {
        return StellarGear.capacity(stack);
    }

    /** Kept for callers that want the translated state line without a tooltip. */
    public static String stateName(boolean on) {
        return StatCollector.translateToLocal(on ? "scc.orbit.state.on" : "scc.orbit.state.off");
    }
}
