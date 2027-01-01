/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Contract of a black hole that destroys items, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), star/StellarCradleBlockEntity.java holeFor and devour.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/**
 * A black hole connected to a network. The terminal dialog only ever hands items over after the
 * player confirmed, and only through {@link #devour}.
 */
public interface HoleTarget {

    /** Short position text shown in the dialog. */
    String where();

    /** FE gained per destroyed item; zero or negative means the item has no value. */
    long valueOf(net.minecraft.item.Item item);

    /** Destroys {@code count} of {@code item} and returns the FE added. */
    long devour(net.minecraft.item.Item item, long count);
}
