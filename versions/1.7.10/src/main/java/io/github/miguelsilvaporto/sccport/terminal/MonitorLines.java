package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.CrafterText;

/** Text formatting of the Crafting Monitor job list (up to six lines, original 1.7.3 format). */
public final class MonitorLines {

    public static final int MAX_LINES = 6;

    private MonitorLines() {}

    public static List<String> lines(List<CrafterJobView> jobs, int max) {
        List<String> result = new ArrayList<String>();
        if (jobs == null || max <= 0) {
            return result;
        }
        for (CrafterJobView job : jobs) {
            if (job == null) {
                continue;
            }
            result.add(line(job));
            if (result.size() >= max) {
                break;
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static String line(CrafterJobView job) {
        if (job == null) {
            return "";
        }
        String name = job.result() == null ? "?"
            : job.result()
                .getDisplayName();
        String status = statusText(job.statusKeySuffix(), job.status());
        return format(job.amount(), name, job.step(), job.stepCount(), status);
    }

    public static String format(int amount, String name, int step, int stepCount, String status) {
        return CrafterText.trf(
            "scc.craftmon.line",
            "%sx %s - step %s of %s, %s",
            Integer.valueOf(amount),
            name == null ? "?" : name,
            Integer.valueOf(step),
            Integer.valueOf(stepCount),
            status == null ? "" : status);
    }

    public static String statusText(String suffix, String fallback) {
        String key = "scc.job.status." + (suffix == null || suffix.isEmpty() ? "start" : suffix);
        String text = CrafterText.tr(key, fallback == null || fallback.isEmpty() ? "Crafting" : fallback);
        return text;
    }
}
