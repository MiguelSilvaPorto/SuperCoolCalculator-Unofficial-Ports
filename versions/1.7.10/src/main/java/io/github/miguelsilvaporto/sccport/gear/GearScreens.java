package io.github.miguelsilvaporto.sccport.gear;

import java.util.function.IntConsumer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/**
 * Hook that opens the Stellar Gear settings window. The client proxy installs the window; the
 * server side keeps the no-op so common code never names a client class.
 */
public final class GearScreens {

    public static final int MAIN_HAND = 0;
    public static final int ARMOR_BASE = 2;
    public static final int INVENTORY_BASE = 10;

    /** Client installs the screen here. The argument is a slot id understood by the server. */
    public static IntConsumer OPEN_TOOL = new IntConsumer() {

        @Override
        public void accept(int where) {}
    };

    private GearScreens() {}

    public static void openTool(int where) {
        OPEN_TOOL.accept(where);
    }

    /** Sneak + use opens the settings window on every gear tool and Exo piece. */
    public static boolean opensSettings(boolean sneaking) {
        return sneaking;
    }

    public static boolean validWhere(int where) {
        return where == MAIN_HAND || where >= ARMOR_BASE && where <= ARMOR_BASE + 3
            || where >= INVENTORY_BASE && where < INVENTORY_BASE + 36;
    }

    public static ItemStack stack(EntityPlayer player, int where) {
        if (player == null || !validWhere(where)) {
            return null;
        }
        if (where == MAIN_HAND) {
            return player.getCurrentEquippedItem();
        }
        if (where < INVENTORY_BASE) {
            // Slot ids follow the original order: 2 helmet, 3 chestplate, 4 leggings, 5 boots.
            // 1.7.10 armorInventory is the reverse: 0 boots, 1 leggings, 2 chestplate, 3 helmet.
            int slot = 3 - (where - ARMOR_BASE);
            return slot >= 0 && slot < player.inventory.armorInventory.length ? player.inventory.armorInventory[slot]
                : null;
        }
        int slot = where - INVENTORY_BASE;
        return slot >= 0 && slot < player.inventory.mainInventory.length ? player.inventory.mainInventory[slot] : null;
    }
}
