package io.github.miguelsilvaporto.sccport.order;

import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;

/** Translation keys used by the order server and its packets. */
public final class OrderKeys {

    public static final String STATE_NOT_STARTED = "scc_order.state.not_started";
    public static final String STATE_PREPARING = "scc_order.state.preparing";
    public static final String STATE_FAILED = "scc_order.state.failed";

    public static final String REASON_MISSING = "scc_order.reason.missing";
    public static final String REASON_NO_RECIPE = "scc_order.reason.norecipe";
    public static final String REASON_TOO_COMPLEX = "scc_order.reason.toocomplex";
    public static final String REASON_FAILED = "scc_order.reason.failed";
    public static final String REASON_BUSY = "scc_order.reason.busy";
    public static final String REASON_QUEUE_FULL = "scc_order.reason.queuefull";
    public static final String REASON_EXECUTION = "scc_order.reason.execution";
    public static final String REASON_NO_CRAFTER = "scc_order.reason.nocrafter";
    public static final String REASON_FLUID_STORAGE = "scc_order.reason.fluidstorage";

    public static final String MSG_ORDERED = "scc_order.msg.ordered";
    public static final String MSG_FAILED = "scc_order.msg.failed";
    public static final String CHOICE_DROPPED = "scc_order.choice.dropped";

    public static final String SUBTITLE_ORDER_PLACED = "subtitles.scc_order.order_placed";

    private OrderKeys() {}

    /** Text key describing the current recipe preparation state, as required by plan answers. */
    public static String stateKey(RecipePreparer preparer) {
        if (preparer == null) {
            return STATE_NOT_STARTED;
        }
        RecipePreparer.State state = preparer.getState();
        if (state == RecipePreparer.State.READY) {
            return null;
        }
        if (state == RecipePreparer.State.PREPARING) {
            return STATE_PREPARING;
        }
        if (state == RecipePreparer.State.FAILED) {
            return STATE_FAILED;
        }
        return STATE_NOT_STARTED;
    }

    public static String reasonKey(PlanProblem problem) {
        if (problem == null) {
            return REASON_FAILED;
        }
        switch (problem) {
            case DEPTH_LIMIT:
            case STEP_LIMIT:
            case VISITED_LIMIT:
            case ARITHMETIC_OVERFLOW:
                return REASON_TOO_COMPLEX;
            case RECIPE_LOOP:
                return REASON_NO_RECIPE;
            case RECIPES_NOT_READY:
                return STATE_PREPARING;
            case NONE:
            default:
                return REASON_FAILED;
        }
    }
}
