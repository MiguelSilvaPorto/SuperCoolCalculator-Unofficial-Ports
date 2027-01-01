package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Charges Stellar Gear from the network of a linked gear piece every five ticks, as
 * RestockTicker does for the original wireless terminal. 1.7.10 has no wireless terminal yet,
 * so the binding lives on the gear (GearLink).
 */
public class GearWirelessEvents {

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayer player = event.player;
        if (player.worldObj == null || player.worldObj.isRemote || !player.isEntityAlive()) {
            return;
        }
        if ((player.ticksExisted + player.getEntityId()) % GearWirelessCharging.PASS_EVERY != 0) {
            return;
        }
        charge(player);
    }

    static int charge(EntityPlayer player) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return 0;
        }
        final NetworkView view = linkedView(player);
        if (view == null) {
            return 0;
        }
        final World world = player.worldObj;
        List<ItemStack> gear = gearStacks(player);
        return GearWirelessCharging.chargePass(gear, new GearWirelessCharging.EnergyDraw() {

            @Override
            public long draw(long amount, boolean simulate) {
                return GearNetworkEnergy.draw(
                    world,
                    view,
                    amount,
                    simulate,
                    io.github.miguelsilvaporto.sccport.controller.PowerGroups.CHARGING);
            }

            @Override
            public void giveBack(long amount) {
                GearNetworkEnergy
                    .giveBack(world, view, amount, io.github.miguelsilvaporto.sccport.controller.PowerGroups.CHARGING);
            }
        });
    }

    private static NetworkView linkedView(EntityPlayer player) {
        ItemStack[] armor = player.inventory.armorInventory;
        for (int i = 0; i < armor.length; i++) {
            ItemStack stack = armor[i];
            if (stack != null && GearLink.linked(stack)) {
                NetworkView view = GearLink
                    .view(player, stack, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.TAKE);
                if (view != null) {
                    return view;
                }
            }
        }
        ItemStack[] main = player.inventory.mainInventory;
        for (int i = 0; i < main.length; i++) {
            ItemStack stack = main[i];
            if (stack != null && GearLink.linked(stack)) {
                NetworkView view = GearLink
                    .view(player, stack, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.TAKE);
                if (view != null) {
                    return view;
                }
            }
        }
        return null;
    }

    private static List<ItemStack> gearStacks(EntityPlayer player) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            result.add(player.inventory.armorInventory[i]);
        }
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            result.add(player.inventory.mainInventory[i]);
        }
        return result;
    }
}
