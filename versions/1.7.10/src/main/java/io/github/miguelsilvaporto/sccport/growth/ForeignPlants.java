/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.apache.commons.lang3.tuple.Pair;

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

    /** The resin that a treetap of IC2 draws from this block, by its own rule; the tree is tapped before it falls. */
    static void tap(World garden, Block block, int x, int y, int z, int meta, List<ItemStack> resin) {
        // Wet spots face one of the four sides; the numbers above them are spots that are dry.
        if (meta < 2 || meta > 5
            || !"ic2.core.block.BlockRubWood".equals(
                block.getClass()
                    .getName())) {
            return;
        }
        try {
            Class.forName("ic2.core.item.tool.ItemTreetap")
                .getMethod(
                    "attemptExtract",
                    EntityPlayer.class,
                    World.class,
                    int.class,
                    int.class,
                    int.class,
                    int.class,
                    List.class)
                .invoke(null, null, garden, x, y, z, meta, resin);
        } catch (ReflectiveOperationException | LinkageError error) {
            // Another version of IC2: the tree still gives what breaking it gives.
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
                if (!(planted instanceof Pair) || ((Pair<?, ?>) planted).getRight() == null) {
                    return null;
                }
                if (!findSoil(garden, tile, crops, seed, ((Pair<?, ?>) planted).getRight())) {
                    return GrowthSimulator.failed("soil");
                }
            }
            crops.getMethod("setGrowthProgress", int.class)
                .invoke(tile, Integer.valueOf(Integer.MAX_VALUE));
            Method met = crops.getMethod("areGrowthRequirementsMet");
            for (int light = 15; light >= 0 && !Boolean.TRUE.equals(met.invoke(tile)); light -= 5) {
                garden.light(light);
            }
            if (!Boolean.TRUE.equals(met.invoke(tile)) || !Boolean.TRUE.equals(
                crops.getMethod("canHarvest")
                    .invoke(tile))) {
                return GrowthSimulator.failed("below");
            }
            PlantLook look = look(garden, tile, crops);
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
            return new GrowthSimulator.Result(drops, 1, 1, drops.isEmpty() ? "nothing" : null).seen(look);
        } catch (RuntimeException | Error error) {
            throw error;
        } catch (Throwable error) {
            return null;
        }
    }

    /** Pictures of the crop from the seed to the full plant, which it is again afterwards. */
    private static PlantLook look(GrowthWorld garden, TileEntity tile, Class<?> crops) throws Exception {
        PlantLook look = new PlantLook();
        Method set = crops.getMethod("setGrowthProgress", int.class);
        int full = ((Number) crops.getMethod("getGrowthProgress")
            .invoke(tile)).intValue();
        for (int i = 0; i < PlantLook.MOST_FRAMES; i++) {
            set.invoke(tile, Integer.valueOf((int) ((long) full * i / (PlantLook.MOST_FRAMES - 1))));
            look.add(garden.plants());
        }
        set.invoke(tile, Integer.valueOf(full));
        return look.done();
    }

    /** Each crop names its own soils; the first one it takes is put under it. */
    private static boolean findSoil(GrowthWorld garden, TileEntity tile, Class<?> crops, ItemStack seed, Object data)
        throws Throwable {
        Object crop = Class.forName(CROPS + "api.ISeedData")
            .getMethod("getCrop")
            .invoke(data);
        Class<?> soils = Class.forName(CROPS + "api.ISoilList");
        // Listing the methods of the crop fails on a server, as some of them speak of pictures.
        Object list = MethodHandles.publicLookup()
            .findVirtual(Class.forName(CROPS + "api.ICropCard"), "getSoilTypes", MethodType.methodType(soils))
            .invoke(crop);
        if (list == null) {
            return false;
        }
        Iterator<?> all = ((Stream<?>) soils.getMethod("getNEIItemList")
            .invoke(list)).iterator();
        for (int i = 0; i < 16 && all.hasNext(); i++) {
            Object next = all.next();
            if (!(next instanceof ItemStack) || !(((ItemStack) next).getItem() instanceof ItemBlock)) {
                continue;
            }
            ItemStack soil = (ItemStack) next;
            garden.setBlock(
                0,
                GrowthWorld.GROUND,
                0,
                Block.getBlockFromItem(soil.getItem()),
                soil.getItem()
                    .getMetadata(soil.getItemDamage()),
                3);
            crops.getMethod("tryPlantSeed", ItemStack.class)
                .invoke(tile, seed);
            if (Boolean.TRUE.equals(
                crops.getMethod("hasCrop")
                    .invoke(tile))) {
                return true;
            }
        }
        return false;
    }
}
