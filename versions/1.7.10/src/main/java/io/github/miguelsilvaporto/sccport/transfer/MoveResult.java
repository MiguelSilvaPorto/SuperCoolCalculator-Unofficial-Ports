/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/** Number of items moved by one {@link TransferEngine#work} call and its status. */
public final class MoveResult {

    private final int moved;
    private final TransferStatus status;

    public MoveResult(int moved, TransferStatus status) {
        this.moved = moved;
        this.status = status;
    }

    public int getMoved() {
        return moved;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public boolean worked() {
        return moved > 0;
    }
}
