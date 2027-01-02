/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.lang.reflect.Method;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.ReflectionHelper;

/**
 * The item that stands for a block in the world. The number of a block is not always the damage of its item: GregTech
 * keeps hundreds of ores in one block and adds 8000 to those that the world made itself.
 */
public final class BlockItems {

    private static final Random RANDOM = new Random();
    private static Method stacked;
    private static boolean searched;

    private BlockItems() {}

    /** Null for a block without an item. */
    public static ItemStack of(Block block, int meta) {
        Item item = block == null ? null : Item.getItemFromBlock(block);
        if (item == null) {
            return null;
        }
        boolean itself = false;
        int dropped = 0;
        try {
            itself = block.getItemDropped(meta, RANDOM, 0) == item;
            dropped = block.damageDropped(meta);
        } catch (Throwable ignored) {
            // Its own number is used then.
        }
        return new ItemStack(item, 1, damage(itself, dropped, item.getHasSubtypes(), meta));
    }

    static int damage(boolean dropsItself, int dropped, boolean subtypes, int meta) {
        return dropsItself ? dropped : subtypes ? meta : 0;
    }

    /** What silk touch gives, asked from the block itself. */
    public static ItemStack silk(Block block, int meta) {
        try {
            if (!searched) {
                searched = true;
                stacked = ReflectionHelper
                    .findMethod(Block.class, block, new String[] { "createStackedBlock", "func_149644_j" }, int.class);
            }
            if (stacked != null) {
                ItemStack made = (ItemStack) stacked.invoke(block, Integer.valueOf(meta));
                if (made != null && made.getItem() != null) {
                    return made;
                }
            }
        } catch (Throwable ignored) {
            // The plain item follows.
        }
        return of(block, meta);
    }

    /** Name of the block, with the damage of its item behind an @ when it is not 0. */
    public static String key(Block block, int meta) {
        if (block == null) {
            return "";
        }
        ItemStack stack = of(block, meta);
        int damage = stack == null ? 0 : stack.getItemDamage();
        String name = String.valueOf(Block.blockRegistry.getNameForObject(block));
        return damage == 0 ? name : name + "@" + damage;
    }

    public static String keyName(String key) {
        int at = key.lastIndexOf('@');
        return at > 0 ? key.substring(0, at) : key;
    }

    public static int keyDamage(String key) {
        int at = key.lastIndexOf('@');
        try {
            return at > 0 ? Integer.parseInt(key.substring(at + 1)) : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
