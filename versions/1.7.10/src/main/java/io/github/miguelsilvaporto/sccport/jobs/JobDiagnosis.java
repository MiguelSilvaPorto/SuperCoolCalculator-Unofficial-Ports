/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Translation keys describing why a job waits, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX) network/Diagnosis.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Pure state-to-text-key mapping used by JobReport and the job list. */
public final class JobDiagnosis {

    private static final Set<String> HARD = new HashSet<String>(
        Arrays.asList(
            "missing",
            "nomachine",
            "recipe",
            "nomatch",
            "notrader",
            "novillager",
            "traderspent",
            "empty",
            "stalled",
            "nofuel",
            "failed",
            "nocrafter",
            "machinefull",
            "storagefull",
            "nocpu",
            "locked",
            "soldout"));

    private static final Set<String> WAITS = new HashSet<String>(
        Arrays.asList(
            "machinefull",
            "noaccess",
            "locked",
            "nocrafter",
            "storagefull",
            "redstonewait",
            "flowwait",
            "soldout",
            "nocpu"));

    private JobDiagnosis() {}

    public static String cleanState(String state) {
        if (state == null || state.isEmpty()) {
            return "start";
        }
        return state;
    }

    public static String reasonKey(String state) {
        return "scc.msg.job.reason." + cleanState(state);
    }

    public static String headKey(String state) {
        String clean = cleanState(state);
        return HARD.contains(clean) || WAITS.contains(clean) ? "scc.diag.job." + clean + ".head" : reasonKey(clean);
    }

    public static String fixKey(String state) {
        String clean = cleanState(state);
        return HARD.contains(clean) || WAITS.contains(clean) ? "scc.diag.job." + clean + ".fix" : null;
    }

    public static boolean blocked(String state) {
        String clean = cleanState(state);
        return HARD.contains(clean) || WAITS.contains(clean);
    }
}
