package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Common proxy of the crafter mod; nothing here touches client-only classes. */
public class CrafterProxy {

    public void preInit() {
        CrafterBlocks.registerAll();
        registerClientOnly();
    }

    public void registerClientOnly() {}

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == CrafterMod.GUI_GREAT_CRAFTER && player != null && world != null && world.blockExists(x, y, z)) {
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityGreatCrafter) {
                if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
                    return null;
                }
                return new ContainerGreatCrafter(player, (TileEntityGreatCrafter) tile, world, x, y, z);
            }
        }
        return null;
    }

    /** Total possible raw power cost of a core in hundredths of FE per tick (before block splitting). */
    public static int rawCost(BlockCalculationCrafter block, net.minecraft.tileentity.TileEntity tile) {
        SccTier tier = block.tier();
        int base = 100 * scale(tier);
        if (block instanceof BlockGreatCrafter) {
            if (!(tile instanceof TileEntityGreatCrafter) || !((TileEntityGreatCrafter) tile).isComplete()) {
                return 0;
            }
            return base * ((BlockGreatCrafter) block).units();
        }
        return base;
    }

    public static int scale(SccTier tier) {
        if (tier == null) {
            return 1;
        }
        switch (tier) {
            case RED_DWARF:
                return 3;
            case YELLOW_STAR:
                return 4;
            case BLUE_GIANT:
                return 6;
            case NEUTRON_STAR:
                return 8;
            case SINGULARITY:
                return 12;
            case BASIC:
            default:
                return 2;
        }
    }
}
