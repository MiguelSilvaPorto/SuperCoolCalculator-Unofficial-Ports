package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * Block icons of the Star Anvil and Star Forge, re-registered on every resource reload (the
 * texture atlas builds a new sheet each time, like {@code BlockIcons.register}).
 */
public final class ForgeBlockIcons {

    public static IIcon anvilBase;
    public static IIcon anvilBottom;
    public static IIcon anvilCoreLit;
    public static IIcon anvilEnd;
    public static IIcon anvilSide;
    public static IIcon anvilTop;

    public static IIcon forgeConduit;
    public static IIcon forgeCore;
    public static IIcon forgeCoreLit;
    public static IIcon forgeCrucible;
    public static IIcon forgeCrucibleLit;
    public static IIcon forgeCrystal;
    public static IIcon forgeCrystalLit;
    public static IIcon forgeHazard;
    public static IIcon forgeJoint;
    public static IIcon forgeMirror;
    public static IIcon forgeMirrorLit;
    public static IIcon forgePipe;
    public static IIcon forgePlate;
    public static IIcon forgeRing;
    public static IIcon forgeSteel;
    public static IIcon forgeTread;
    public static IIcon forgeTrim;
    public static IIcon forgeVent;
    public static IIcon forgeVentLit;
    public static IIcon forgeCableSocket;

    private ForgeBlockIcons() {}

    @SideOnly(Side.CLIENT)
    public static void register(IIconRegister register) {
        String id = SccPort.MODID + ":";
        anvilBase = register.registerIcon(id + "star_anvil_base");
        anvilBottom = register.registerIcon(id + "star_anvil_bottom");
        anvilCoreLit = register.registerIcon(id + "star_anvil_core_lit");
        anvilEnd = register.registerIcon(id + "star_anvil_end");
        anvilSide = register.registerIcon(id + "star_anvil_side");
        anvilTop = register.registerIcon(id + "star_anvil_top");

        String forge = id + "star_forge/";
        forgeConduit = register.registerIcon(forge + "conduit");
        forgeCore = register.registerIcon(forge + "core");
        forgeCoreLit = register.registerIcon(forge + "core_c");
        forgeCrucible = register.registerIcon(forge + "crucible");
        forgeCrucibleLit = register.registerIcon(forge + "crucible_c");
        forgeCrystal = register.registerIcon(forge + "crystal");
        forgeCrystalLit = register.registerIcon(forge + "crystal_c");
        forgeHazard = register.registerIcon(forge + "hazard");
        forgeJoint = register.registerIcon(forge + "joint");
        forgeMirror = register.registerIcon(forge + "mirror");
        forgeMirrorLit = register.registerIcon(forge + "mirror_c");
        forgePipe = register.registerIcon(forge + "pipe");
        forgePlate = register.registerIcon(forge + "plate");
        forgeRing = register.registerIcon(forge + "ring");
        forgeSteel = register.registerIcon(forge + "steel");
        forgeTread = register.registerIcon(forge + "tread");
        forgeTrim = register.registerIcon(forge + "trim");
        forgeVent = register.registerIcon(forge + "vent");
        forgeVentLit = register.registerIcon(forge + "vent_c");
        forgeCableSocket = register.registerIcon(id + "cable_socket");
    }
}
