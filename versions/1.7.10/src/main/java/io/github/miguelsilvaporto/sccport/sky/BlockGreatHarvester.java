/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Big (3x3) and Huge (5x5) Sky Harvester cores adapted from Super Cool Calculator 1.7.3
 * by XxRonaldxX (MIT), file de/scc/calculator/star/GreatHarvesterBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

/** Big (size 3) or Huge (size 5) Sky Harvester core. */
public class BlockGreatHarvester extends BlockSkyHarvester {

    public BlockGreatHarvester(int size) {
        super(size, size >= 5 ? "huge_sky_harvester" : "big_sky_harvester", size >= 5 ? 9 : 7);
    }
}
