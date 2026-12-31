/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order result shape adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/OrderClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Result of one order request: result text key, reason key, what was ordered and the sound. */
public final class OrderResultData {

    public enum Kind {
        ORDERED,
        PLAN_FAILED,
        NOT_READY,
        EXECUTION_FAILED,
        BUSY,
        INVALID
    }

    public enum Sound {
        NONE,
        ORDER_PLACED
    }

    private final Kind kind;
    private final String textKey;
    private final String reasonKey;
    private final ItemKey target;
    private final int amount;
    private final int steps;
    private final long crafts;
    private final Sound sound;

    OrderResultData(Kind kind, String textKey, String reasonKey, ItemKey target, int amount, int steps, long crafts,
        Sound sound) {
        this.kind = kind == null ? Kind.INVALID : kind;
        this.textKey = textKey;
        this.reasonKey = reasonKey;
        this.target = target;
        this.amount = amount;
        this.steps = steps;
        this.crafts = crafts;
        this.sound = sound == null ? Sound.NONE : sound;
    }

    public static OrderResultData ordered(ItemKey target, int amount, int steps, long crafts) {
        return new OrderResultData(
            Kind.ORDERED,
            OrderKeys.MSG_ORDERED,
            null,
            target,
            amount,
            steps,
            crafts,
            Sound.ORDER_PLACED);
    }

    public static OrderResultData planFailed(ItemKey target, int amount, String reasonKey) {
        return new OrderResultData(
            Kind.PLAN_FAILED,
            OrderKeys.MSG_FAILED,
            reasonKey == null ? OrderKeys.REASON_FAILED : reasonKey,
            target,
            amount,
            0,
            0L,
            Sound.ORDER_PLACED);
    }

    public static OrderResultData notReady(ItemKey target, int amount, String stateKey) {
        return new OrderResultData(
            Kind.NOT_READY,
            OrderKeys.MSG_FAILED,
            stateKey == null ? OrderKeys.STATE_NOT_STARTED : stateKey,
            target,
            amount,
            0,
            0L,
            Sound.NONE);
    }

    public static OrderResultData executionFailed(ItemKey target, int amount) {
        return new OrderResultData(
            Kind.EXECUTION_FAILED,
            OrderKeys.MSG_FAILED,
            OrderKeys.REASON_EXECUTION,
            target,
            amount,
            0,
            0L,
            Sound.ORDER_PLACED);
    }

    public static OrderResultData busy(ItemKey target, int amount) {
        return new OrderResultData(
            Kind.BUSY,
            OrderKeys.MSG_FAILED,
            OrderKeys.REASON_BUSY,
            target,
            amount,
            0,
            0L,
            Sound.NONE);
    }

    public static OrderResultData queueFull(ItemKey target, int amount) {
        return new OrderResultData(
            Kind.BUSY,
            OrderKeys.MSG_FAILED,
            OrderKeys.REASON_QUEUE_FULL,
            target,
            amount,
            0,
            0L,
            Sound.NONE);
    }

    public Kind getKind() {
        return kind;
    }

    public String getTextKey() {
        return textKey;
    }

    public String getReasonKey() {
        return reasonKey;
    }

    public ItemKey getTarget() {
        return target;
    }

    public int getAmount() {
        return amount;
    }

    public int getSteps() {
        return steps;
    }

    public long getCrafts() {
        return crafts;
    }

    public Sound getSound() {
        return sound;
    }
}
