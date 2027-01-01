package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure helper for machine module slots: given the installed module id (or {@code null} when empty)
 * and whether a replacement is on order, reports the slot state used by the upgrade-style tab.
 */
public final class ModuleSlotPlan {

    public enum State {
        EMPTY,
        INSERTED,
        ORDERED
    }

    private ModuleSlotPlan() {}

    public static State stateOf(String installedModuleId, boolean ordered) {
        if (installedModuleId != null && !installedModuleId.trim()
            .isEmpty()) {
            return State.INSERTED;
        }
        if (ordered) {
            return State.ORDERED;
        }
        return State.EMPTY;
    }

    public static boolean canInstallFromNetwork(String installedModuleId, int networkCount) {
        return (installedModuleId == null || installedModuleId.trim()
            .isEmpty()) && networkCount > 0;
    }

    public static int maxInstallable(int slotCapacity, int haveNetwork, int requested) {
        int want = requested <= 0 ? 1 : requested;
        int can = Math.min(want, Math.max(0, slotCapacity));
        can = Math.min(can, Math.max(0, haveNetwork));
        return Math.max(0, can);
    }

    public static List<String> missingModules(List<String> required, List<String> available) {
        List<String> result = new ArrayList<String>();
        if (required == null) {
            return result;
        }
        for (String id : required) {
            if (id == null || id.trim()
                .isEmpty()) {
                continue;
            }
            if (available == null || !available.contains(id)) {
                result.add(id);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
