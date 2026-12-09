package com.agenticqa.healing;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * How similar a page element is to a fingerprint, 0..1: the weighted share of matching properties, text compared
 * word by word. Pure logic, unit tested.
 */
public final class HealingScorer {

    private static final double TAG = 1, ID = 3, NAME = 3, TYPE = 1, PLACEHOLDER = 2, ARIA = 2, TEXT = 2, CLASSES = 1;
    /** What getBy* locators find by. */
    private static final double TEST_ID = 3, LABEL = 2, ALT = 2, TITLE = 2, ROLE = 1;
    /** What stays when ids and names change: the name a user reads, and where the element is. */
    private static final double ACCESSIBLE_NAME = 3, CONTAINER = 2;

    /** Utility class, not instantiable. */
    private HealingScorer() {}

    /** Similarity of a candidate to the expected fingerprint, 0..1. */
    public static double score(Fingerprint expected, Fingerprint candidate) {
        double total = 0, matched = 0;
        double[] part;

        part = exact(TAG, expected.tag(), candidate.tag());                total += part[0]; matched += part[1];
        part = words(ID, expected.id(), candidate.id());                   total += part[0]; matched += part[1];
        part = words(NAME, expected.name(), candidate.name());             total += part[0]; matched += part[1];
        part = exact(TYPE, expected.type(), candidate.type());             total += part[0]; matched += part[1];
        part = words(PLACEHOLDER, expected.placeholder(), candidate.placeholder()); total += part[0]; matched += part[1];
        part = words(ARIA, expected.ariaLabel(), candidate.ariaLabel());   total += part[0]; matched += part[1];
        part = words(TEXT, expected.text(), candidate.text());             total += part[0]; matched += part[1];
        part = sets(CLASSES, expected.classes(), candidate.classes());     total += part[0]; matched += part[1];
        part = words(TEST_ID, expected.testId(), candidate.testId());      total += part[0]; matched += part[1];
        part = words(LABEL, expected.label(), candidate.label());          total += part[0]; matched += part[1];
        part = words(ALT, expected.alt(), candidate.alt());                total += part[0]; matched += part[1];
        part = words(TITLE, expected.title(), candidate.title());          total += part[0]; matched += part[1];
        part = exact(ROLE, expected.role(), candidate.role());             total += part[0]; matched += part[1];
        part = words(ACCESSIBLE_NAME, expected.accessibleName(), candidate.accessibleName());
        total += part[0]; matched += part[1];
        part = words(CONTAINER, expected.container(), candidate.container()); total += part[0]; matched += part[1];

        return total == 0 ? 0 : matched / total;
    }

    /** Exact, case-insensitive: {weight counted, weight matched}; {0, 0} if the expected value is empty. */
    private static double[] exact(double weight, String expected, String actual) {
        if (isEmpty(expected)) return new double[]{0, 0};
        return new double[]{weight, expected.equalsIgnoreCase(nullToEmpty(actual)) ? weight : 0};
    }

    /** By words (Jaccard): {weight counted, weight matched}; {0, 0} if the expected value is empty. */
    private static double[] words(double weight, String expected, String actual) {
        if (isEmpty(expected)) return new double[]{0, 0};
        if (expected.equalsIgnoreCase(nullToEmpty(actual))) return new double[]{weight, weight};
        return new double[]{weight, weight * jaccard(tokens(expected), tokens(actual))};
    }

    /** Set overlap of class lists: {weight counted, weight matched}; {0, 0} if none expected. */
    private static double[] sets(double weight, List<String> expected, List<String> actual) {
        if (expected == null || expected.isEmpty()) return new double[]{0, 0};
        Set<String> a = new HashSet<>(expected);
        Set<String> b = actual == null ? Set.of() : new HashSet<>(actual);
        return new double[]{weight, weight * jaccard(a, b)};
    }

    /** The lowercase words of a value, split at non-alphanumerics. */
    static Set<String> tokens(String value) {
        Set<String> result = new HashSet<>();
        if (value == null) return result;
        Arrays.stream(value.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(s -> !s.isEmpty()).forEach(result::add);
        return result;
    }

    /** Jaccard index: intersection size / union size; 0 when both are empty. */
    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) return 0;
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        Set<String> common = new HashSet<>(a);
        common.retainAll(b);
        return (double) common.size() / union.size();
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isBlank();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
