/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Seam for a block entity that gives a Storage Connector a subnet view of another network,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/SubnetPort.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.storage;

/**
 * Implemented by a block entity (the Interface) that a Storage Connector of another network
 * sees as the remote network's whole stock instead of as its own inventory. Ordinary pipes
 * and machines still read the block entity's inventory directly through {@code IInventory}.
 */
public interface SubnetStorage {

    /** A fresh view of the remote network stock for one connector lookup. */
    BulkStorage subnetStorage();
}
