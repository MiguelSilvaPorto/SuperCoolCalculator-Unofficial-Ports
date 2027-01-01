/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteorite block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/MeteoriteBlock.java and cosmos/MeteorLoot.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/** Meteorite: hot for 60 seconds, glows, steps hurt; silk touch keeps the block. */
public class BlockMeteorite extends Block implements CosmosTooltip {

    public static final int COOL_TICKS = 1200;
    public static final int META_HOT = 1;

    private IIcon iconCold;
    private IIcon iconHot;

    public BlockMeteorite() {
        super(Material.rock);
        setHardness(4.0F);
        // 1.7.10 scales resistance by 3/5, so 15 gives the original 9.0.
        setResistance(15.0F);
        setStepSound(soundTypeStone);
        setBlockName("meteorite");
        setBlockTextureName(CosmosMod.MODID + ":meteorite");
        setHarvestLevel("pickaxe", 0);
        setLightOpacity(0);
    }

    public static boolean isHot(int metadata) {
        return (metadata & META_HOT) != 0;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return isHot(world.getBlockMetadata(x, y, z)) ? 12 : 3;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!world.isRemote && isHot(world.getBlockMetadata(x, y, z))) {
            world.scheduleBlockUpdate(x, y, z, this, COOL_TICKS);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if (isHot(meta)) {
            world.setBlockMetadataWithNotify(x, y, z, meta & ~META_HOT, 3);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 0.6F, 0.7F);
            Sparks.burst(world, SparkKind.LARGE_SMOKE, x + 0.5D, y + 1.0D, z + 0.5D, 12, 0.3D, 0.2D, 0.3D, 0.02D);
        }
    }

    @Override
    public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
        if (isHot(world.getBlockMetadata(x, y, z)) && !entity.isSneaking() && entity instanceof EntityLivingBase) {
            entity.attackEntityFrom(DamageSource.inFire, 1.0F);
        }
        super.onEntityWalking(world, x, y, z, entity);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (isHot(world.getBlockMetadata(x, y, z))) {
            double cx = x + 0.5D;
            double cy = y + 1.0D;
            double cz = z + 0.5D;
            if (random.nextInt(2) == 0) {
                world.spawnParticle(
                    "largesmoke",
                    cx + random.nextDouble() * 0.4D - 0.2D,
                    cy,
                    cz + random.nextDouble() * 0.4D - 0.2D,
                    0.0D,
                    0.06D,
                    0.0D);
            }
            if (random.nextInt(4) == 0) {
                world.spawnParticle("lava", cx, cy, cz, 0.0D, 0.0D, 0.0D);
            }
            if (random.nextInt(3) == 0) {
                world.spawnParticle(
                    "flame",
                    cx + random.nextDouble() - 0.5D,
                    cy + 0.05D,
                    cz + random.nextDouble() - 0.5D,
                    0.0D,
                    0.01D,
                    0.0D);
            }
        } else if (random.nextInt(6) == 0) {
            world.spawnParticle(
                "magicCrit",
                x + random.nextDouble(),
                y + 1.05D,
                z + random.nextDouble(),
                0.0D,
                0.01D,
                0.0D);
        }
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int metadata) {
        if (world == null || world.isRemote) {
            return;
        }
        if (player != null) {
            player.addStat(net.minecraft.stats.StatList.mineBlockStatArray[Block.getIdFromBlock(this)], 1);
            player.addExhaustion(0.025F);
        }
        ItemStack held = player == null ? null : player.getCurrentEquippedItem();
        boolean silk = held != null && EnchantmentHelper.getEnchantmentLevel(Enchantment.silkTouch.effectId, held) > 0;
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.addAll(MeteorLoot.meteoriteDrops(world, silk, world.rand, Item.getItemFromBlock(this)));
        for (ItemStack drop : drops) {
            if (drop != null && drop.stackSize > 0) {
                dropBlockAsItem(world, x, y, z, drop);
            }
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        Random random = world == null ? new Random() : world.rand;
        drops.addAll(MeteorLoot.meteoriteDrops(world, false, random, Item.getItemFromBlock(this)));
        return drops;
    }

    @Override
    public int damageDropped(int metadata) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        iconCold = register.registerIcon(CosmosMod.MODID + ":meteorite");
        iconHot = register.registerIcon(CosmosMod.MODID + ":meteorite_hot");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        return isHot(metadata) ? iconHot : iconCold;
    }

    @Override
    public String[] tooltipKeys() {
        return new String[] { "scc.meteorite.tip" };
    }
}
