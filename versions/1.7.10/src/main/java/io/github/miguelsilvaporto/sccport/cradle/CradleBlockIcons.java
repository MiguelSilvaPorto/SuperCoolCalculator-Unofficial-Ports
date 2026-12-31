/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle texture atlas icons registered from textures/blocks/cradle and
 * textures/blocks/stellar_cradle (copied from Super Cool Calculator 1.7.3, MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Block texture icons of the cradle parts, also used by {@link CradleModel}. */
public final class CradleBlockIcons {

    private static final Map<String, IIcon> ICONS = new HashMap<String, IIcon>();
    public static int generation;

    private static final String[] CRADLE = { "altar_bowl", "altar_brass", "altar_crystal", "altar_crystal_g",
        "altar_side", "altar_side_g", "altar_top", "altar_top_g", "face_gate", "face_gate_g", "gl_altar", "gl_altar_g",
        "gl_altar_in", "gl_altar_in_g", "gl_altar_side", "gl_altar_side_g", "gl_corner", "gl_corner_g", "gl_cross",
        "gl_cross_g", "gl_deck_groove", "gl_deck_rim", "gl_deck_rim_g", "gl_diag", "gl_diag_g", "gl_edge", "gl_edge_g",
        "gl_field_a", "gl_field_a_g", "gl_field_b", "gl_field_b_g", "gl_gate", "gl_gate_face", "gl_gate_face_g",
        "gl_gate_g", "gl_obe_vein", "gl_obe_vein_g", "obe_base", "obe_crystal", "obe_crystal_g", "obe_ring",
        "obe_shaft", "obe_top", "plain_dark", "side_deck", "side_deck_g", "top_corner", "top_corner_g", "top_cross",
        "top_cross_g", "top_diag", "top_diag_g", "top_edge", "top_edge_g", "top_field_a", "top_field_a_g",
        "top_field_b", "top_field_b_g", "top_gate", "top_gate_g" };

    private static final String[] STELLAR = { "winding", "top_c" };

    private CradleBlockIcons() {}

    @SideOnly(Side.CLIENT)
    public static void register(IIconRegister register) {
        ICONS.clear();
        String base = SccPort.MODID + ":";
        for (String name : CRADLE) {
            ICONS.put("cradle/" + name, register.registerIcon(base + "cradle/" + name));
        }
        for (String name : STELLAR) {
            ICONS.put("stellar_cradle/" + name, register.registerIcon(base + "stellar_cradle/" + name));
        }
        generation++;
    }

    /** Key must be {@code cradle/<name>} or {@code stellar_cradle/<name>}. */
    public static IIcon get(String key) {
        return key == null ? null : ICONS.get(key);
    }
}
