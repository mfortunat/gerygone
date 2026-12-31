package io.github.mfortunat.gerygone.engine;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** What the annotations of one class say, keyed by JSON property name. */
public final class TypePlan {

    private final Class<?> type;
    private final Policy own;
    private final Map<String, Policy> overrides;
    private final Set<String> knownNames;
    private final int propertyCount;
    private final String unsupported;

    /**
     * @param own             policy of the class annotation, or null to inherit
     * @param overrides       policies of annotated properties
     * @param knownNames      every JSON name the class declares; these are not data, so they are not checked as keys
     * @param propertyCount   number of properties, ignoring aliases
     * @param caseInsensitive whether Jackson matches property names without regard to case
     * @param unsupported     why the class cannot be covered, or null
     */
    public TypePlan(
            Class<?> type,
            Policy own,
            Map<String, Policy> overrides,
            Set<String> knownNames,
            int propertyCount,
            boolean caseInsensitive,
            String unsupported) {
        this.type = type;
        this.own = own;
        this.propertyCount = propertyCount;
        this.unsupported = unsupported;
        if (caseInsensitive) {
            this.overrides = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            this.overrides.putAll(overrides);
            this.knownNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            this.knownNames.addAll(knownNames);
        } else {
            this.overrides = Map.copyOf(overrides);
            this.knownNames = Set.copyOf(knownNames);
        }
    }

    public Class<?> type() {
        return type;
    }

    /** Whether the class carries any Gerygone annotation. */
    public boolean isAnnotated() {
        return own != null || !overrides.isEmpty();
    }

    public String unsupported() {
        return unsupported;
    }

    Policy own() {
        return own;
    }

    /** Whether any property has a policy of its own. */
    public boolean hasOverrides() {
        return !overrides.isEmpty();
    }

    Policy override(String name) {
        return overrides.get(name);
    }

    boolean knows(String name) {
        return knownNames.contains(name);
    }

    /** The policy when the whole class is read from one string, or null when it is ambiguous. */
    Policy overrideForScalar() {
        return propertyCount == 1 ? overrides.values().iterator().next() : null;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "TypePlan[%s]", type.getName());
    }
}
