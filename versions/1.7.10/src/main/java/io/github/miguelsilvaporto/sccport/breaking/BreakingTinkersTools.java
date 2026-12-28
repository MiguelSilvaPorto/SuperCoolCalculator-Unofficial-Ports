package io.github.miguelsilvaporto.sccport.breaking;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/**
 * Tools of Tinkers' Construct, recognised by their data alone. Every one of them has the energy interface, but only
 * those with a flux modifier hold energy; and they never vanish when worn out, they are marked as broken.
 */
final class BreakingTinkersTools {

    private static final String DATA = "InfiTool";

    private BreakingTinkersTools() {}

    static boolean isTool(ItemStack stack) {
        return stack != null && stack.getItem() != null
            && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey(DATA, 10);
    }

    private static NBTTagCompound data(ItemStack stack) {
        return stack.getTagCompound()
            .getCompoundTag(DATA);
    }

    static boolean broken(ItemStack stack) {
        return data(stack).getBoolean("Broken");
    }

    /** True for a tool with a flux modifier; the key is there even when it is empty. */
    static boolean takesEnergy(ItemStack stack) {
        return stack.getTagCompound()
            .hasKey("Energy");
    }

    /** Uses left, or -1 when the tool does not wear now (it runs on energy, or is fully reinforced). */
    static long remaining(ItemStack stack) {
        NBTTagCompound data = data(stack);
        if (data.getBoolean("Broken")) {
            return 0L;
        }
        if (stack.getTagCompound()
            .getInteger("Energy") > 0 || data.getInteger("Unbreaking") >= 10
            || !data.hasKey("TotalDurability")) {
            return -1L;
        }
        return Math.max(0L, (long) data.getInteger("TotalDurability") - data.getInteger("Damage"));
    }

    /** The tool's own rule decides: reinforced, energy, levels. It is never taken away. */
    static void wear(ItemStack stack, World world, Block block, EntityPlayer player) {
        if (world != null && block != null) {
            try {
                stack.getItem()
                    .onBlockDestroyed(
                        stack,
                        world,
                        block,
                        BreakingDropWorld.ORIGIN_X,
                        BreakingDropWorld.ORIGIN_Y,
                        BreakingDropWorld.ORIGIN_Z,
                        player);
                return;
            } catch (Throwable ignored) {
                // Wear it by its data instead.
            }
        }
        NBTTagCompound data = data(stack);
        if (remaining(stack) < 0L) {
            return;
        }
        int damage = data.getInteger("Damage") + 1;
        if (damage > data.getInteger("TotalDurability")) {
            data.setInteger("Damage", 0);
            data.setBoolean("Broken", true);
        } else {
            data.setInteger("Damage", damage);
        }
    }
}
