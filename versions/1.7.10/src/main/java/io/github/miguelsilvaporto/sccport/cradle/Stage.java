/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Cradle stages and colours adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/StellarCradleBlockEntity.java (Stage enum).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.Locale;

/** The nine life stages of a star in the Stellar Cradle. */
public enum Stage {

    EMPTY(6539504),
    IGNITING(16777215),
    RED_DWARF(13781050),
    YELLOW_STAR(15777324),
    BLUE_GIANT(4161010),
    SUPERNOVA(15135999),
    PULSAR(14215926),
    COLLAPSE(16756312),
    BLACK_HOLE(16756312);

    private final int colour;

    Stage(int colour) {
        this.colour = colour;
    }

    public int colour() {
        return colour;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean live() {
        return this != EMPTY;
    }

    public static Stage byName(String name) {
        if (name != null) {
            for (Stage stage : values()) {
                if (stage.name()
                    .equals(name)) {
                    return stage;
                }
            }
        }
        return EMPTY;
    }
}
