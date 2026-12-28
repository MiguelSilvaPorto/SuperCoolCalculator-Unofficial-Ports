package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Big (3×3) and Huge (5×5) Calculation Crafters, built from lattice and spire parts. */
public class BlockGreatCrafter extends BlockCalculationCrafter {

    public static final int BIG_SIZE = 3;
    public static final int HUGE_SIZE = 5;

    private final int size;

    public BlockGreatCrafter(SccTier tier, int size) {
        super(tier, size == HUGE_SIZE ? CrafterNames.huge(tier) : CrafterNames.big(tier), "star_forge/steel");
        this.size = size;
    }

    public int size() {
        return size;
    }

    /** Side length of the lattice ring (3 or 5). */
    public int latticeSide() {
        return size;
    }

    /** Number of units of the base crafter this multiblock represents: 9 (Big) or 25 (Huge). */
    public int units() {
        return size * size;
    }

    @Override
    public int upgradeCost() {
        return units();
    }

    @Override
    public int getLightValue(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return size == HUGE_SIZE ? 9 : 7;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityGreatCrafter(tier(), size);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null) {
            return false;
        }
        if (player.isSneaking()) {
            if (!world.isRemote) {
                if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                    return true;
                }
                TileEntity tile = world.getTileEntity(x, y, z);
                if (tile instanceof TileEntityGreatCrafter) {
                    announce(world, x, y, z, (TileEntityGreatCrafter) tile, player);
                }
            }
            return true;
        }
        if (!world.isRemote) {
            if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                return true;
            }
            CrafterGui.openGreat(player, world, x, y, z);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityGreatCrafter) {
                ((TileEntityGreatCrafter) tile).unformStructure();
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }
}
