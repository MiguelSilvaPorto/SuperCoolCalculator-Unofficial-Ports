/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tooltip keys attached to cosmos blocks (1.7.10 keeps addInformation on the ItemBlock).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

/** Implemented by blocks whose ItemBlock adds translated tooltip lines. */
public interface CosmosTooltip {

    String[] tooltipKeys();
}
