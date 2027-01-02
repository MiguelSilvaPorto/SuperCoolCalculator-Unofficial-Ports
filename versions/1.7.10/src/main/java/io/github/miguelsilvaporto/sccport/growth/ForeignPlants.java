/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.Loader;

/**
 * Plants whose kind lies in the data of their item and which their mod plants in its own way. Everything goes through
 * the public interfaces of these mods by name, so that this mod runs without them too.
 */
final class ForeignPlants {

    private static final String CROPS = "com.gtnewhorizon.cropsnh.";

    private ForeignPlants() {}

    /** A sapling of Forestry, with the tree that its item describes. */
    static boolean plantTree(World garden, ItemStack seed, GameProfile owner, int x, int y, int z) {
        if (!Loader.isModLoaded("Forestry")) {
            return false;
        }
        try {
            Object root = Class.forName("forestry.api.arboriculture.TreeManager")
                .getField("treeRoot")
                .get(null);
            Class<?> roots = Class.forName("forestry.api.arboriculture.ITreeRoot");
            Class<?> trees = Class.forName("forestry.api.arboriculture.ITree");
            if (root == null || !Boolean.TRUE.equals(
                roots.getMethod("isMember", ItemStack.class)
                    .invoke(root, seed))) {
                return false;
            }
            // Pollen is a member too, only what germinates as a sapling is planted.
            Object type = roots.getMethod("getType", ItemStack.class)
                .invoke(root, seed);
            if (!"SAPLING".equals(String.valueOf(type))) {
                return false;
            }
            Object tree = null;
            for (Method method : roots.getMethods()) {
                if ("getMember".equals(method.getName()) && method.getReturnType() == trees
                    && method.getParameterTypes()[0] == ItemStack.class) {
                    tree = method.invoke(root, seed);
                }
            }
            return tree != null && Boolean.TRUE.equals(
                roots.getMethod("plantSapling", World.class, trees, GameProfile.class, int.class, int.class, int.class)
                    .invoke(root, garden, tree, owner, x, y, z));
        } catch (ReflectiveOperationException | LinkageError error) {
            return false;
        }
    }

    /** One harvest of a seed on crop sticks of CropsNH; null when it is no such seed. */
    static GrowthSimulator.Result crop(GrowthWorld garden, ItemStack seed, int y) {
        if (!Loader.isModLoaded("cropsnh")) {
            return null;
        }
        try {
            Block sticks = (Block) Class.forName(CROPS + "init.CropsNHBlocks")
                .getField("blockCropSticks")
                .get(null);
            garden.setBlock(0, y, 0, sticks, 0, 3);
            TileEntity tile = garden.getTileEntity(0, y, 0);
            Class<?> crops = Class.forName(CROPS + "api.ICropStickTile");
            if (!crops.isInstance(tile)) {
                return null;
            }
            Object planted = crops.getMethod("tryPlantSeed", ItemStack.class)
                .invoke(tile, seed);
            if (!Boolean.TRUE.equals(
                crops.getMethod("hasCrop")
                    .invoke(tile))) {
                // The pair says whether the seed or the soil was wrong.
                return String.valueOf(planted)
                    .toUpperCase(java.util.Locale.ROOT)
                    .contains("SOIL") ? GrowthSimulator.failed("soil") : null;
            }
            crops.getMethod("setGrowthProgress", int.class)
                .invoke(tile, Integer.valueOf(Integer.MAX_VALUE));
            if (!Boolean.TRUE.equals(
                crops.getMethod("canHarvest")
                    .invoke(tile))) {
                return GrowthSimulator.failed("below");
            }
            List<?> gained = (List<?>) crops.getMethod("harvest", double.class)
                .invoke(tile, Double.valueOf(1.0D));
            List<ItemStack> drops = new ArrayList<ItemStack>();
            if (gained != null) {
                for (Object drop : gained) {
                    if (drop instanceof ItemStack && ((ItemStack) drop).stackSize > 0) {
                        drops.add(((ItemStack) drop).copy());
                    }
                }
            }
            return new GrowthSimulator.Result(drops, 1, 1, drops.isEmpty() ? "nothing" : null);
        } catch (ReflectiveOperationException | LinkageError error) {
            return null;
        }
    }
}
