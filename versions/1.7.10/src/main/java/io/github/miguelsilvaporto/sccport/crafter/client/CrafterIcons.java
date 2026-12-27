package io.github.miguelsilvaporto.sccport.crafter.client;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Icons used by the crafter block renderer and the client mod; all textures live in scc_unofficial. */
@SideOnly(Side.CLIENT)
public final class CrafterIcons {

    public static final Map<SccTier, IIcon> SIDE = new EnumMap<SccTier, IIcon>(SccTier.class);
    public static final Map<SccTier, IIcon> SIDE_ACTIVE = new EnumMap<SccTier, IIcon>(SccTier.class);
    public static final Map<SccTier, IIcon> TOP = new EnumMap<SccTier, IIcon>(SccTier.class);
    public static final Map<SccTier, IIcon> TOP_ACTIVE = new EnumMap<SccTier, IIcon>(SccTier.class);

    public static IIcon STEEL;
    public static IIcon PLATE;
    public static IIcon TRIM;
    public static IIcon TREAD;
    public static IIcon VENT;
    public static IIcon CRYSTAL;
    public static IIcon GRID;

    private CrafterIcons() {}

    public static void register(IIconRegister register) {
        SIDE.clear();
        SIDE_ACTIVE.clear();
        TOP.clear();
        TOP_ACTIVE.clear();
        for (SccTier tier : SccTier.values()) {
            String id = tier.id();
            SIDE.put(tier, register.registerIcon(SccPort.MODID + ":calculation_crafter_" + id));
            SIDE_ACTIVE.put(tier, register.registerIcon(SccPort.MODID + ":calculation_crafter_" + id + "_active"));
            TOP.put(tier, register.registerIcon(SccPort.MODID + ":calculation_crafter_" + id + "_top"));
            TOP_ACTIVE.put(tier, register.registerIcon(SccPort.MODID + ":calculation_crafter_" + id + "_top_active"));
        }
        STEEL = register.registerIcon(SccPort.MODID + ":star_forge/steel");
        PLATE = register.registerIcon(SccPort.MODID + ":star_forge/plate");
        TRIM = register.registerIcon(SccPort.MODID + ":star_forge/trim");
        TREAD = register.registerIcon(SccPort.MODID + ":star_forge/tread");
        VENT = register.registerIcon(SccPort.MODID + ":star_forge/vent");
        CRYSTAL = register.registerIcon(SccPort.MODID + ":star_forge/crystal");
        GRID = TOP.get(SccTier.BASIC);
    }

    public static IIcon side(SccTier tier, boolean active) {
        IIcon icon = active ? SIDE_ACTIVE.get(tier) : SIDE.get(tier);
        return icon != null ? icon : SIDE.get(tier);
    }

    public static IIcon top(SccTier tier, boolean active) {
        IIcon icon = active ? TOP_ACTIVE.get(tier) : TOP.get(tier);
        return icon != null ? icon : TOP.get(tier);
    }
}
