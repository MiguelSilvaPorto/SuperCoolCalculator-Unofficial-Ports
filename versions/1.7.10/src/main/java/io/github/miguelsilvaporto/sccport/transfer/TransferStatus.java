/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/** Outcome of one engine work call, using the status names of the original where they apply. */
public enum TransferStatus {
    IDLE,
    WORKING,
    REDSTONE,
    TARGET_FULL,
    STORAGE_FULL,
    NO_CONTAINER,
    NO_STORAGE,
    ERROR
}
