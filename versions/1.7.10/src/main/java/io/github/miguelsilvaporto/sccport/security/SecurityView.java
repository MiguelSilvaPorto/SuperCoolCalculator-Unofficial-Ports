/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-to-client snapshot of the Security Terminal window adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/SecurityViewPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Immutable snapshot sent to the Security Terminal screen. FTB Teams does not exist in 1.7.10. */
public final class SecurityView {

    public static final int MAX_ENTRIES = 256;
    public static final int MAX_NAME = 16;
    public static final int MAX_ACTION_NAME = 64;

    private final int x;
    private final int y;
    private final int z;
    private final int side;
    private final boolean enabled;
    private final String owner;
    private final List<SccSecurity.Trusted> entries;

    public SecurityView(int x, int y, int z, int side, boolean enabled, String owner,
        List<SccSecurity.Trusted> entries) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.enabled = enabled;
        this.owner = clip(owner, MAX_NAME);
        List<SccSecurity.Trusted> copy = new ArrayList<SccSecurity.Trusted>();
        if (entries != null) {
            for (SccSecurity.Trusted entry : entries) {
                if (entry != null && entry.id() != null && copy.size() < MAX_ENTRIES) {
                    copy.add(
                        new SccSecurity.Trusted(
                            entry.id(),
                            clip(entry.name(), MAX_NAME),
                            entry.bits() & SccSecurity.Right.ALL));
                }
            }
        }
        Collections.sort(copy, new Comparator<SccSecurity.Trusted>() {

            @Override
            public int compare(SccSecurity.Trusted a, SccSecurity.Trusted b) {
                boolean emptyA = a.name()
                    .isEmpty();
                boolean emptyB = b.name()
                    .isEmpty();
                if (emptyA != emptyB) {
                    return emptyA ? 1 : -1;
                }
                return a.name()
                    .compareToIgnoreCase(b.name());
            }
        });
        this.entries = Collections.unmodifiableList(copy);
    }

    public static String clip(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public int side() {
        return side;
    }

    public boolean enabled() {
        return enabled;
    }

    public String owner() {
        return owner;
    }

    public List<SccSecurity.Trusted> entries() {
        return entries;
    }
}
