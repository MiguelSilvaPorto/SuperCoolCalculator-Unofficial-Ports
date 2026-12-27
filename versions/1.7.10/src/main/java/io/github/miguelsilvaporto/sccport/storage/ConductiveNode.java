/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Seam for a network node that can disconnect its neighbours, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/NetworkBlockEntity.conducts().
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.storage;

/** A network node that may stop conducting (the Toggle Bus). */
public interface ConductiveNode {

    boolean conducts();
}
