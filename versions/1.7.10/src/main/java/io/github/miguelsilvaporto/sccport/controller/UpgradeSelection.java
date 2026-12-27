package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the player chose to upgrade: an ordered list of groups, groups left out, single blocks
 * left out and (optionally) only a set of single blocks. Everything is only the case when no
 * group and no block is left out; the plan checks that explicitly.
 */
public final class UpgradeSelection {

    private final List<UpgradeGroup> order;
    private final Set<UpgradeGroup> off;
    private final Set<String> excludedBlocks;
    private final Set<String> onlyBlocks;

    private UpgradeSelection(List<UpgradeGroup> order, Set<UpgradeGroup> off, Set<String> excludedBlocks,
        Set<String> onlyBlocks) {
        this.order = order;
        this.off = off;
        this.excludedBlocks = excludedBlocks;
        this.onlyBlocks = onlyBlocks;
    }

    /** Every group present, none off, no single-block choice: the "everything" selection. */
    public static UpgradeSelection defaults() {
        return new UpgradeSelection(
            UpgradeGroup.defaults(),
            EnumSet.noneOf(UpgradeGroup.class),
            new LinkedHashSet<String>(),
            new LinkedHashSet<String>());
    }

    /**
     * Parses the original priority text: comma separated group ids, a leading '-' leaves that
     * group out. Missing groups are appended in default order.
     */
    public static UpgradeSelection parse(String priority) {
        List<UpgradeGroup> order = new ArrayList<UpgradeGroup>();
        Set<UpgradeGroup> off = EnumSet.noneOf(UpgradeGroup.class);
        if (priority != null && !priority.trim()
            .isEmpty()) {
            for (String part : priority.split(",")) {
                String token = part.trim();
                if (token.isEmpty()) {
                    continue;
                }
                boolean isOff = token.startsWith("-");
                UpgradeGroup group = UpgradeGroup.byId(isOff ? token.substring(1) : token);
                if (group != null && !order.contains(group)) {
                    order.add(group);
                    if (isOff) {
                        off.add(group);
                    }
                }
            }
        }
        for (UpgradeGroup group : UpgradeGroup.defaults()) {
            if (!order.contains(group)) {
                order.add(group);
            }
        }
        return new UpgradeSelection(order, off, new LinkedHashSet<String>(), new LinkedHashSet<String>());
    }

    public UpgradeSelection copy() {
        List<UpgradeGroup> copiedOrder = new ArrayList<UpgradeGroup>(order);
        Set<UpgradeGroup> copiedOff = off.isEmpty() ? EnumSet.noneOf(UpgradeGroup.class) : EnumSet.copyOf(off);
        return new UpgradeSelection(
            copiedOrder,
            copiedOff,
            new LinkedHashSet<String>(excludedBlocks),
            new LinkedHashSet<String>(onlyBlocks));
    }

    public List<UpgradeGroup> order() {
        return Collections.unmodifiableList(order);
    }

    public Set<UpgradeGroup> off() {
        return Collections.unmodifiableSet(off);
    }

    public Set<String> excludedBlocks() {
        return Collections.unmodifiableSet(excludedBlocks);
    }

    public Set<String> onlyBlocks() {
        return Collections.unmodifiableSet(onlyBlocks);
    }

    public void setOff(UpgradeGroup group, boolean value) {
        if (group == null) {
            return;
        }
        if (value) {
            off.add(group);
        } else {
            off.remove(group);
        }
    }

    public void leaveOut(String blockKey) {
        if (blockKey != null && !blockKey.isEmpty()) {
            excludedBlocks.add(blockKey);
            onlyBlocks.remove(blockKey);
        }
    }

    public void includeBack(String blockKey) {
        if (blockKey != null) {
            excludedBlocks.remove(blockKey);
        }
    }

    /** Empty means every block in the enabled groups; non-empty restricts to these keys. */
    public void setOnlyBlocks(Collection<String> keys) {
        onlyBlocks.clear();
        if (keys != null) {
            for (String key : keys) {
                if (key != null && !key.isEmpty()) {
                    onlyBlocks.add(key);
                }
            }
        }
    }

    public void clearOnlyBlocks() {
        onlyBlocks.clear();
    }

    /** Move a group one place in the priority order. Returns true when it moved. */
    public boolean move(UpgradeGroup group, int delta) {
        int index = order.indexOf(group);
        int target = index + delta;
        if (index < 0 || target < 0 || target >= order.size() || delta == 0) {
            return false;
        }
        order.add(target, order.remove(index));
        return true;
    }

    public void resetOrder() {
        List<UpgradeGroup> defaults = UpgradeGroup.defaults();
        order.clear();
        order.addAll(defaults);
        off.clear();
        excludedBlocks.clear();
        onlyBlocks.clear();
    }

    public boolean includes(UpgradeSite site) {
        if (site == null || off.contains(site.group()) || excludedBlocks.contains(site.key())) {
            return false;
        }
        return onlyBlocks.isEmpty() || onlyBlocks.contains(site.key());
    }

    /** True only when every group is enabled and no single block was left out or restricted. */
    public boolean isEverything() {
        if (!off.isEmpty() || !excludedBlocks.isEmpty() || !onlyBlocks.isEmpty()) {
            return false;
        }
        for (UpgradeGroup group : UpgradeGroup.values()) {
            if (!order.contains(group) || off.contains(group)) {
                return false;
            }
        }
        return true;
    }

    /** The original priority text, with '-' before groups that are left out. */
    public String priorityString() {
        StringBuilder out = new StringBuilder();
        for (UpgradeGroup group : order) {
            if (out.length() > 0) {
                out.append(',');
            }
            if (off.contains(group)) {
                out.append('-');
            }
            out.append(group.id());
        }
        return out.toString();
    }
}
