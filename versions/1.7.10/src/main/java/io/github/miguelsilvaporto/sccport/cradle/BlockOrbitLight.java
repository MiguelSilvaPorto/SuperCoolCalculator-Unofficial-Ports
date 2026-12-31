/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The cradle's name for the shared invisible orbit light block, adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), file gear/OrbitLightBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import io.github.miguelsilvaporto.sccport.orbit.OrbitLightBlock;

/**
 * One orbit light block for the Mini Sun and the orbit satellites. The behaviour lives in
 * {@link OrbitLightBlock}; the Mini Sun keeps its own name and the shared registration uses
 * this instance.
 */
public class BlockOrbitLight extends OrbitLightBlock {

    public BlockOrbitLight() {
        super();
    }
}
