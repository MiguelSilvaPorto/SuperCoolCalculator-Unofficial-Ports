package io.github.miguelsilvaporto.sccport.gear;

import java.util.List;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.gravity.PoweredGadget;

/**
 * Wireless charging of Stellar Gear from a linked network, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), RestockTicker.charge/ItemCharging. Each non-full gear item receives at
 * most {@link GearEnergy#wirelessPerPass(ItemStack)} per pass, six items are visited per pass,
 * and only the energy actually drawn from the network is put into the item.
 */
public final class GearWirelessCharging {

    public static final int PASS_EVERY = 5;
    public static final int ITEMS_PER_PASS = 6;

    public interface EnergyDraw {

        long draw(long amount, boolean simulate);

        default void giveBack(long amount) {}
    }

    private GearWirelessCharging() {}

    /** Returns the FE actually charged into the stacks. */
    public static int chargePass(List<ItemStack> stacks, EnergyDraw draw) {
        if (stacks == null || draw == null) {
            return 0;
        }
        int checked = 0;
        int charged = 0;
        for (ItemStack stack : stacks) {
            if (checked >= ITEMS_PER_PASS) {
                break;
            }
            if (stack == null || stack.stackSize != 1 || !(StellarGear.isGear(stack) || PoweredGadget.is(stack))) {
                continue;
            }
            int room = StellarGear.capacity(stack) - StellarGear.energy(stack);
            if (room <= 0) {
                continue;
            }
            checked++;
            int want = Math.min(GearEnergy.wirelessPerPass(stack), room);
            if (want <= 0) {
                continue;
            }
            int canReceive = GearEnergy.receiveEnergy(stack, want, true);
            if (canReceive <= 0) {
                continue;
            }
            long offered = draw.draw(canReceive, true);
            int toCharge = (int) Math.min((long) canReceive, Math.max(0L, offered));
            if (toCharge <= 0) {
                continue;
            }
            long taken = draw.draw(toCharge, false);
            if (taken <= 0L) {
                continue;
            }
            int inserted = GearEnergy.receiveEnergy(stack, (int) Math.min((long) toCharge, taken), false);
            if (inserted > 0) {
                charged += inserted;
            }
            long extra = taken - inserted;
            if (extra > 0L) {
                draw.giveBack(extra);
            }
        }
        return charged;
    }
}
