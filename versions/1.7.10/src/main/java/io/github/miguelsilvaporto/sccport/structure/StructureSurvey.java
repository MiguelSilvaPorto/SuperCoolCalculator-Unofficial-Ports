/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Structure survey result shared by server recognition and the client ghost preview,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

import java.util.Collections;
import java.util.List;

/** Result of checking a multiblock definition against a world view. */
public final class StructureSurvey {

    private final List<StructureRequirement> requirements;
    private final List<StructureRequirement> missing;
    private final boolean[] present;
    private final int requiredMissing;
    private final boolean hasUnloaded;

    StructureSurvey(List<StructureRequirement> requirements, boolean[] present, List<StructureRequirement> missing,
        int requiredMissing, boolean hasUnloaded) {
        this.requirements = requirements;
        this.present = present;
        this.missing = Collections.unmodifiableList(missing);
        this.requiredMissing = requiredMissing;
        this.hasUnloaded = hasUnloaded;
    }

    public List<StructureRequirement> requirements() {
        return requirements;
    }

    /** Every missing expected part in definition order, including optional pylons. */
    public List<StructureRequirement> missing() {
        return missing;
    }

    /** True when every required part is present in a loaded chunk. Optional pylons do not block it. */
    public boolean complete() {
        return requiredMissing == 0;
    }

    /** True when any expected part position was in an unloaded chunk. */
    public boolean hasUnloaded() {
        return hasUnloaded;
    }

    public StructureRequirement firstMissing() {
        return missing.isEmpty() ? null : missing.get(0);
    }

    public int missingCount(StructurePartKind kind) {
        int count = 0;
        for (StructureRequirement requirement : missing) {
            if (requirement.kind() == kind) {
                count++;
            }
        }
        return count;
    }

    public int presentCount(StructurePartKind kind) {
        int count = 0;
        for (StructureRequirement requirement : requirements) {
            if (requirement.kind() == kind && present[requirement.index()]) {
                count++;
            }
        }
        return count;
    }

    public int totalCount(StructurePartKind kind) {
        int count = 0;
        for (StructureRequirement requirement : requirements) {
            if (requirement.kind() == kind) {
                count++;
            }
        }
        return count;
    }

    public boolean present(int index) {
        return index >= 0 && index < present.length && present[index];
    }

    public boolean present(StructurePartKind kind, int dx, int dy, int dz) {
        for (StructureRequirement requirement : requirements) {
            if (requirement.kind() == kind && requirement.dx() == dx
                && requirement.dy() == dy
                && requirement.dz() == dz) {
                return present[requirement.index()];
            }
        }
        return false;
    }

    /** Support rule of the original preview (for example a pylon needs its frame below). */
    public boolean supports(StructureRequirement requirement) {
        int support = requirement.supportIndex();
        return support < 0 || present(support);
    }
}
