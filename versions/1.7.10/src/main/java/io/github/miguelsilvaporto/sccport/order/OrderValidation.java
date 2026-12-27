package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/** Server side validation shared by plan and order requests. */
public final class OrderValidation {

    private OrderValidation() {}

    public static boolean validAmount(int amount) {
        return amount >= 1 && amount <= OrderLimits.MAX_AMOUNT;
    }

    public static ItemStack validTarget(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        if (ItemKey.of(stack) == null) {
            return null;
        }
        return stack;
    }

    /**
     * The player must currently have this terminal open with the same coordinates; the container
     * resolves and checks the storage terminal block and interaction distance.
     */
    public static ContainerTerminal openTerminal(EntityPlayerMP player, int x, int y, int z) {
        if (player == null || player.playerNetServerHandler == null
            || !(player.openContainer instanceof ContainerTerminal)) {
            return null;
        }
        ContainerTerminal container = (ContainerTerminal) player.openContainer;
        if (!container.isServerSide()) {
            return null;
        }
        if (container.getX() != x || container.getY() != y || container.getZ() != z) {
            return null;
        }
        if (!container.canInteractWith(player)) {
            return null;
        }
        return container;
    }
}
