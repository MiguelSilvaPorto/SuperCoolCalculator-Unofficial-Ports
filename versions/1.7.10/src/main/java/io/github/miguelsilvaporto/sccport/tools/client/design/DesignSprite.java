package io.github.miguelsilvaporto.sccport.tools.client.design;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** A block texture of this mod. While a painted block is drawn it is the painted picture. */
@SideOnly(Side.CLIENT)
public final class DesignSprite extends TextureAtlasSprite {

    private final ConcurrentMap<String, DesignBoard.Picture> painted = new ConcurrentHashMap<String, DesignBoard.Picture>();

    public DesignSprite(String name) {
        super(name);
    }

    /** True for the textures of our own blocks. */
    public static boolean wanted(String name) {
        return name != null && name.startsWith("scc") && name.indexOf(':') > 0 && !name.equals(DesignBoard.NAME);
    }

    private DesignBoard.Picture picture() {
        String design = DesignPaint.current();
        if (design == null) {
            return null;
        }
        DesignBoard.Picture picture = painted.get(design);
        if (picture == null || picture.board != DesignBoard.now()) {
            picture = DesignBoard.paint(this, design);
            painted.put(design, picture);
        }
        return picture.width == 0 ? null : picture;
    }

    @Override
    public float getMinU() {
        DesignBoard.Picture picture = picture();
        return picture == null ? super.getMinU() : picture.minU;
    }

    @Override
    public float getMaxU() {
        DesignBoard.Picture picture = picture();
        return picture == null ? super.getMaxU() : picture.maxU;
    }

    @Override
    public float getInterpolatedU(double part) {
        DesignBoard.Picture picture = picture();
        return picture == null ? super.getInterpolatedU(part)
            : picture.minU + (picture.maxU - picture.minU) * (float) part / 16.0F;
    }

    @Override
    public float getMinV() {
        DesignBoard.Picture picture = picture();
        return picture == null ? super.getMinV() : picture.minV;
    }

    @Override
    public float getMaxV() {
        DesignBoard.Picture picture = picture();
        return picture == null ? super.getMaxV() : picture.maxV;
    }

    @Override
    public float getInterpolatedV(double part) {
        DesignBoard.Picture picture = picture();
        return picture == null ? super.getInterpolatedV(part)
            : picture.minV + (picture.maxV - picture.minV) * (float) part / 16.0F;
    }
}
