package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable captured ore dictionary entries: names, stacks and identity names of live lists. */
final class CapturedOres {

    final Map<String, List<StackData>> byName;
    private final IdentityHashMap<Object, List<String>> namesByIdentity;

    CapturedOres(Map<String, List<StackData>> byName, IdentityHashMap<Object, List<String>> namesByIdentity) {
        Map<String, List<StackData>> copy = new LinkedHashMap<String, List<StackData>>();
        if (byName != null) {
            for (Map.Entry<String, List<StackData>> entry : byName.entrySet()) {
                List<StackData> stacks = entry.getValue();
                copy.put(
                    entry.getKey(),
                    Collections.unmodifiableList(
                        new ArrayList<StackData>(stacks == null ? Collections.<StackData>emptyList() : stacks)));
            }
        }
        this.byName = Collections.unmodifiableMap(copy);
        this.namesByIdentity = namesByIdentity == null ? new IdentityHashMap<Object, List<String>>()
            : new IdentityHashMap<Object, List<String>>(namesByIdentity);
    }

    static CapturedOres empty() {
        return new CapturedOres(Collections.<String, List<StackData>>emptyMap(), null);
    }

    List<String> namesForIdentity(Object originalList) {
        List<String> names = namesByIdentity.get(originalList);
        if (names == null || names.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<String>(names));
    }

    List<StackData> stacksFor(String oreName) {
        if (oreName == null) {
            return Collections.emptyList();
        }
        List<StackData> stacks = byName.get(oreName);
        return stacks == null ? Collections.<StackData>emptyList() : stacks;
    }
}
