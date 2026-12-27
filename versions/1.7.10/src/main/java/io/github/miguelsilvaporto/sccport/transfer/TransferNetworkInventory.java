/*
 * Part of Super Cool Calculator (Unofficial Port).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/**
 * Optional mark of a network inventory wrapper whose direction is decided by its connector (for
 * example a Storage Connector set to import-only or export-only). Plain inventories can do both.
 */
public interface TransferNetworkInventory {

    /** True when the import direction may put items into this inventory. */
    boolean canImportInto();

    /** True when the export direction may take items out of this inventory. */
    boolean canExportFrom();
}
