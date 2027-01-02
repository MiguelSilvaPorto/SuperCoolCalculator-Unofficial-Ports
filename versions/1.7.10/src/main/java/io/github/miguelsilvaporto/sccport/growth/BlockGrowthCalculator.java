/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.ArrayList;
import java.util.EnumMap;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.parts.PartMachineLogic;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/** Growth Calculator: grows one seed or sapling for the network. Metadata 1 is the working look. */
public class BlockGrowthCalculator extends SettingsBlockContainer implements Upgradable {

    private static final EnumMap<SccTier, BlockGrowthCalculator> FAMILY = new EnumMap<SccTier, BlockGrowthCalculator>(
        SccTier.class);

    private final SccTier tier;
    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    public BlockGrowthCalculator(SccTier tier) {
        super(Material.iron);
        this.tier = tier;
        FAMILY.put(tier, this);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setBlockName(blockName(tier));
        setBlockTextureName(SccPort.MODID + ":growth_calculator_" + tier.id() + "_side");
        setLightOpacity(0);
    }

    public static String blockName(SccTier tier) {
        return tier == null || tier == SccTier.BASIC ? "growth_calculator" : "growth_calculator_" + tier.id();
    }

    public static BlockGrowthCalculator forTier(SccTier tier) {
        return tier == null ? null : FAMILY.get(tier);
    }

    @Override
    public SccTier tier() {
        return tier;
    }

    @Override
    public Block upgradedBlock(SccTier target) {
        return forTier(target);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityGrowthCalculator();
    }

    @Override
    public int damageDropped(int metadata) {
        return 0;
    }

    @Override
    public int getRenderType() {
        return 0;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this && world.getBlockMetadata(x, y, z) == 1 ? 7 : 0;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":growth_calculator_" + tier.id() + "_";
        icons = new IIcon[] { register.registerIcon(prefix + "side"), register.registerIcon(prefix + "side_active"),
            register.registerIcon(prefix + "top"), register.registerIcon(prefix + "top_active"),
            register.registerIcon(prefix + "bottom") };
        blockIcon = icons[0];
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        if (icons == null) {
            return blockIcon;
        }
        int active = metadata == 1 ? 1 : 0;
        return side == 0 ? icons[4] : side == 1 ? icons[2 + active] : icons[active];
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (!world.isRemote && !TierUpgrades.swapping()) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityGrowthCalculator) {
                for (ItemStack stack : ((TileEntityGrowthCalculator) tile).takeAll()) {
                    while (stack.stackSize > 0) {
                        ItemStack part = stack.splitStack(Math.min(stack.stackSize, stack.getMaxStackSize()));
                        PartMachineLogic.spawnDropped(world, x + 0.5D, y + 0.5D, z + 0.5D, part, false);
                    }
                }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(new ItemStack(this, 1, 0));
        return drops;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || player.isSneaking() || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (!world.isRemote) {
            player.openGui(GrowthMod.instance, 0, world, x, y, z);
        }
        return true;
    }
}
