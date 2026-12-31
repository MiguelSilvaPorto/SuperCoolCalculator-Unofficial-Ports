/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Great (size 5) and Huge (size 7) Stellar Cradle cores, adapted from Super Cool Calculator
 * 1.7.3 by XxRonaldxX (MIT), file star/GreatCradleBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

/** Great (5x5) or Huge (7x7) Stellar Cradle core block. */
public class BlockGreatCradle extends BlockStellarCradle {

    public BlockGreatCradle(int size) {
        super(size, size >= 7 ? "huge_stellar_cradle" : "big_stellar_cradle");
    }
}
