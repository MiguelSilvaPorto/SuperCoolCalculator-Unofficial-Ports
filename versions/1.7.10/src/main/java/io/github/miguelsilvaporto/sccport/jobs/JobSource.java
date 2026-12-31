/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common source families of jobs in the unified job list.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

/** The engine that owns a job; every order source is shown through one of these. */
public enum JobSource {

    /** A persistent order with machine or table steps ({@code ProcessingOrderJob}). */
    PROCESSING(0),
    /** A crafting-grid order held by a Calculation Crafter ({@code CrafterJob}). */
    CRAFTER(1),
    /** A short-lived planner/order activity (requester, transfer, terminal planning). */
    ACTIVITY(2);

    private final int code;

    JobSource(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static JobSource byCode(int code) {
        for (JobSource source : values()) {
            if (source.code == code) {
                return source;
            }
        }
        return null;
    }
}
