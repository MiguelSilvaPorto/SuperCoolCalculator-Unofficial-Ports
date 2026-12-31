/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common model interface of the wall panels (terminal and Security Terminal), adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), wall panel block models.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.util.IIcon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** The three texture lookups and facing helpers every 12x12 wall panel shares. */
public interface PanelModel {

    int panelFacing(int metadata);

    @SideOnly(Side.CLIENT)
    IIcon panelIcon(int texture);

    int modelSide(int worldSide, int facing);

    int modelRotation(int facing);
}
