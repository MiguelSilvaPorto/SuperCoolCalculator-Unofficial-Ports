/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Starlight Path slab adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/Cosmos.java (STARLIGHT_PATHS) and x/assets/scc/models/block/starlight_path_*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import java.util.Random;

import net.minecraft.block.BlockSlab;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * One star kind of the Starlight Path. Vanilla 1.7.10 needs a half block and a hidden double block
 * per kind (like stone slab / double stone slab); metadata bit 8 is the top half.
 */
public class BlockStarlightPath extends BlockSlab {

    private final SccTier tier;
    private final boolean full;
    @SideOnly(Side.CLIENT)
    private IIcon sideIcon;

    public BlockStarlightPath(SccTier tier, boolean full) {
        super(full, Material.rock);
        if (tier == null) {
            throw new IllegalArgumentException("tier");
        }
        this.tier = tier;
        this.full = full;
        setHardness(1.5F);
        setResistance(10.0F); // 1.7.10 explosion resistance 6.0
        setStepSound(soundTypeStone);
        setLightLevel(1.0F);
        setHarvestLevel("pickaxe", 0);
        String name = Starlight.pathName(tier) + (full ? "_double" : "");
        setBlockName(name);
        if (!full) {
            setBlockTextureName(SccPort.MODID + ":" + Starlight.pathName(tier));
        }
    }

    public SccTier tier() {
        return tier;
    }

    public boolean isDoublePath() {
        return full;
    }

    public BlockStarlightPath halfBlock() {
        return DecoBlocks.path(tier);
    }

    public BlockStarlightPath doubleBlock() {
        return DecoBlocks.pathDouble(tier);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        blockIcon = register.registerIcon(SccPort.MODID + ":" + Starlight.pathName(tier));
        sideIcon = register.registerIcon(SccPort.MODID + ":" + Starlight.pathName(tier) + "_side");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side == 0 || side == 1 || full && (meta & 8) != 0 ? blockIcon : sideIcon;
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return Item.getItemFromBlock(DecoBlocks.path(tier));
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(DecoBlocks.path(tier)), full ? 2 : 1, 0);
    }

    @Override
    public String func_150002_b(int meta) {
        return "tile." + Starlight.pathName(tier);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    @Override
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(DecoBlocks.path(tier));
    }
}
