package io.github.miguelsilvaporto.sccport.client.itemmodel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.IIcon;

import org.junit.jupiter.api.Test;

/** A block without a complete, safe set of face icons must leave the facade frame alone. */
class FacadeIconTest {

    private static IIcon icon(final int side) {
        return new IIcon() {

            @Override
            public int getIconWidth() {
                return 16;
            }

            @Override
            public int getIconHeight() {
                return 16;
            }

            @Override
            public float getMinU() {
                return 0.0F;
            }

            @Override
            public float getMaxU() {
                return 1.0F;
            }

            @Override
            public float getInterpolatedU(double value) {
                return (float) value / 16.0F;
            }

            @Override
            public float getMinV() {
                return 0.0F;
            }

            @Override
            public float getMaxV() {
                return 1.0F;
            }

            @Override
            public float getInterpolatedV(double value) {
                return (float) value / 16.0F;
            }

            @Override
            public String getIconName() {
                return "side-" + side;
            }
        };
    }

    private static final IIcon[] SIDE_ICONS = { icon(0), icon(1), icon(2), icon(3), icon(4), icon(5) };

    private static final class IconBlock extends Block {

        private final int missingSide;
        private final int throwingSide;

        IconBlock(int missingSide, int throwingSide) {
            super(Material.rock);
            this.missingSide = missingSide;
            this.throwingSide = throwingSide;
        }

        @Override
        public IIcon getIcon(int side, int meta) {
            if (side == throwingSide) {
                throw new IllegalStateException("broken block icon");
            }
            if (side == missingSide) {
                return null;
            }
            return SIDE_ICONS[side];
        }
    }

    @Test
    void sixAvailableIconsAreAccepted() {
        IIcon[] out = new IIcon[6];
        assertTrue(ItemModelRenderer.resolveFacadeIcons(new IconBlock(-1, -1), 0, out));
        for (int side = 0; side < 6; side++) {
            assertTrue(out[side] == SIDE_ICONS[side], "side " + side + " must keep its own face icon");
        }
    }

    @Test
    void missingIconDropsTheCube() {
        IIcon[] out = new IIcon[6];
        assertFalse(ItemModelRenderer.resolveFacadeIcons(new IconBlock(3, -1), 0, out));
    }

    @Test
    void throwingIconDropsTheCube() {
        IIcon[] out = new IIcon[6];
        assertFalse(ItemModelRenderer.resolveFacadeIcons(new IconBlock(-1, 2), 0, out));
        assertFalse(ItemModelRenderer.resolveFacadeIcons(null, 0, out));
    }
}
