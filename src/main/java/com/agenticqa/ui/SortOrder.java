package com.agenticqa.ui;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.Collator;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How values compare when checking a grid column's sorting ({@link GridActions#verifySorted}). No browser: pure
 * functions.
 * <table>
 *   <caption>Kinds</caption>
 *   <tr><th>Kind</th><th>For</th><th>Compares</th></tr>
 *   <tr><td>NUMBER</td><td>{@code 7}, {@code 1,250.50}, {@code -3}, {@code $20}, {@code 15%}</td><td>by value</td></tr>
 *   <tr><td>DATE</td><td>{@code 2026-01-31}, {@code 31/01/2026}, {@code 31 Jan 2026}, {@code 27/05/2011 x1:06}</td>
 *       <td>by date and time (day first by default)</td></tr>
 *   <tr><td>TIME</td><td>{@code 5:22}, {@code K5:22}, {@code 14:05:30}, {@code 2:30 pm}</td><td>by time</td></tr>
 *   <tr><td>TEXT</td><td>{@code Ada}, {@code alan}, {@code Grace Hopper}</td><td>alphabetically, ignoring case and accents</td></tr>
 *   <tr><td>NATURAL</td><td>{@code A1:3}, {@code C10:75}, {@code Item 10}</td><td>text, with the numbers inside as numbers</td></tr>
 * </table>
 * A date or a time is found anywhere in a cell, whatever is around it: {@code 27/05/2011 x1:06} is 27 May 2011,
 * 1:06, and {@code K5:22} is 5:22.
 */
public final class SortOrder {

    /** How a column's values compare. */
    public enum Kind { NUMBER, DATE, TIME, TEXT, NATURAL }

    /** Which way a column is sorted: ASC (1 to 9, A to Z, oldest first) or DESC. */
    public enum Direction {
        ASC("ascending"), DESC("descending");

        private final String fullName;

        Direction(String fullName) {
            this.fullName = fullName;
        }

        /** @return "ascending" or "descending": in messages, and in a header's aria-sort */
        public String fullName() {
            return fullName;
        }
    }

    /** In {@code 03/04/2026}: day first (3 April, DMY) or month first (March 4, MDY). */
    public enum DateOrder { DMY, MDY }

    /**
     * Where a list is out of order: the first pair that is the wrong way round.
     *
     * @param position position of the first of the two, from 1, counting the values checked
     * @param first    the first value
     * @param second   the value after it
     */
    public record OutOfOrder(int position, String first, String second) {}

    private static final List<String> MONTHS =
            List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");

    private static final Collator TEXT = collator();

    private SortOrder() {}

    private static Collator collator() {
        Collator collator = Collator.getInstance(Locale.ENGLISH);
        collator.setStrength(Collator.PRIMARY);   // case and accents ignored
        return collator;
    }

    /**
     * A kind by name, for steps and tables: number, date, time, text or natural, case ignored.
     *
     * @param name the name; empty or "auto" means: work it out from the values
     * @return the kind, or null for auto
     * @throws IllegalArgumentException if the name is no kind
     */
    public static Kind kind(String name) {
        String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (n.isEmpty() || n.equals("auto")) return null;
        for (Kind kind : Kind.values()) {
            if (kind.name().toLowerCase(Locale.ROOT).equals(n)) return kind;
        }
        throw new IllegalArgumentException("'" + name + "' is not a sort kind: use number, date, time, text, natural or auto");
    }

    private static final Pattern NUMBER = Pattern.compile("^[+-]?(\\d{1,3}(,\\d{3})+|\\d+)?(\\.\\d+)?$");

    /**
     * A number shown in a cell ({@code 1,250.50}, {@code -3}, {@code $20}, {@code 15%}).
     *
     * @param value the cell's text
     * @return the number, or null if it is none
     */
    public static BigDecimal asNumber(String value) {
        String s = value.trim().replaceFirst("^[$€£¥₹]\\s*", "").replaceFirst("\\s*%$", "");
        if (!NUMBER.matcher(s).matches() || !s.matches(".*\\d.*")) return null;
        return new BigDecimal(s.replace(",", "").replaceFirst("^\\+", ""));
    }

    /**
     * The date and time a cell shows, in ms since 1970 (UTC), found anywhere in the cell: {@code 2026-01-31},
     * {@code 31/01/2026} (also with - or .; {@code order} says which is the day), {@code 31 Jan 2026},
     * {@code Jan 31, 2026}; then a time after it, if any. {@code asDate("27/05/2011 x1:06")} is 27 May 2011, 1:06.
     *
     * @param value the cell's text
     * @param order which comes first in 03/04/2026
     * @return the time in ms, or null if the cell shows no date
     */
    public static Long asDate(String value, DateOrder order) {
        String text = joinParts(value);
        long[] found = findDate(text, order);
        if (found == null) return null;
        Integer clock = findTime(text.substring((int) found[1]));
        return clock == null ? found[0] : found[0] + clock * 1000L;
    }

    /**
     * The time a cell shows, in seconds, found anywhere in the cell: {@code 5:22}, {@code 14:05:30},
     * {@code 14:05:30.250}, {@code 2:30 pm}, also over 24 hours ({@code 27:15}). {@code asTime("K5:22")} is 19320.
     *
     * @param value the cell's text
     * @return seconds since midnight, or null if the cell shows no time
     */
    public static Integer asTime(String value) {
        return findTime(joinParts(value));
    }

    /**
     * The value with no spaces or line breaks between digits and the /, ., : or - joining them (a cell built from
     * several elements shows its date on several lines). Invisible characters are left out first, and look-alike
     * colons, slashes and dashes read as the plain ones.
     */
    private static String joinParts(String value) {
        return value
                .replaceAll("\\p{Cf}", "")
                .replaceAll("[：﹕∶꞉˸]", ":")
                .replaceAll("[／⁄∕]", "/")
                .replaceAll("[‐‑‒–—−]", "-")
                .replaceAll("(\\d)\\s*([/.:-])\\s*(?=\\d)", "$1$2");
    }

    /**
     * The value in quotes for a message, every character outside plain ASCII written as its code, so invisible
     * ones show: a value 14, a zero-width space, a line break, then :29 is {@code "14​\n:29"}.
     *
     * @param value the value
     * @return the quoted value
     */
    public static String quoted(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20 || c > 0x7e) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }

    /**
     * What a date or time cell was read as, for messages ({@code 2011-05-27 09:15}, {@code 05:22}); null for other
     * kinds, or a value that could not be read.
     *
     * @param kind  the kind compared
     * @param value the cell's text
     * @param order the date order
     * @return the reading, or null
     */
    public static String readAs(Kind kind, String value, DateOrder order) {
        if (kind == Kind.DATE) {
            Long ms = asDate(value, order);
            if (ms == null) return null;
            LocalDate day = LocalDate.ofEpochDay(Math.floorDiv(ms, 86_400_000L));
            int secs = (int) (Math.floorMod(ms, 86_400_000L) / 1000);
            return secs != 0 ? day + " " + clock(secs) : day.toString();
        }
        if (kind == Kind.TIME) {
            Integer secs = asTime(value);
            return secs == null ? null : clock(secs);
        }
        return null;
    }

    private static String clock(int total) {
        String hm = String.format("%02d:%02d", total / 3600, (total / 60) % 60);
        return total % 60 != 0 ? hm + String.format(":%02d", total % 60) : hm;
    }

    private static final Pattern TIME = Pattern.compile("(?<!\\d)(\\d{1,3}):(\\d{2})(?::(\\d{2}))?(?:\\.\\d+)?(?!\\d)");
    private static final Pattern HALF = Pattern.compile("^\\s*([ap])\\.?m\\.?(?![a-z])", Pattern.CASE_INSENSITIVE);

    /** Seconds since midnight, or null when the minutes or seconds are 60 or more. */
    private static Integer seconds(int hours, int minutes, int secs) {
        return minutes < 60 && secs < 60 ? hours * 3600 + minutes * 60 + secs : null;
    }

    /** The first time in the text, in seconds, with am or pm right after it if there is one; else null. */
    private static Integer findTime(String text) {
        Matcher m = TIME.matcher(text);
        if (!m.find()) return null;
        int hours = Integer.parseInt(m.group(1));
        int minutes = Integer.parseInt(m.group(2));
        int secs = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        Matcher half = HALF.matcher(text.substring(m.end()));
        if (!half.find()) return seconds(hours, minutes, secs);
        if (hours < 1 || hours > 12) return null;
        return seconds(hours % 12 + (half.group(1).equalsIgnoreCase("p") ? 12 : 0), minutes, secs);
    }

    /** A date pattern and how to read it into [year, month, day], or null when it is not a date. */
    private record DatePattern(Pattern pattern, java.util.function.BiFunction<Matcher, DateOrder, int[]> read) {}

    private static final List<DatePattern> DATES = List.of(
            new DatePattern(Pattern.compile("(?<!\\d)(\\d{4})-(\\d{1,2})-(\\d{1,2})(?!\\d)"),          // 2026-01-31
                    (m, o) -> new int[] {n(m, 1), n(m, 2), n(m, 3)}),
            new DatePattern(Pattern.compile("(?<!\\d)(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})(?!\\d)"),  // 31/01/2026
                    SortOrder::dayMonth),
            new DatePattern(Pattern.compile("(?<![\\d:])(\\d{1,2})\\s+(\\d{1,2})\\s+(\\d{4})(?!\\d)"), // parts on lines
                    SortOrder::dayMonth),
            new DatePattern(Pattern.compile("(?<!\\d)(\\d{1,2})[\\s-]+([a-z]{3,})\\.?,?[\\s-]+(\\d{4})(?!\\d)",
                    Pattern.CASE_INSENSITIVE),                                                         // 31 Jan 2026
                    (m, o) -> month(m.group(2)) == 0 ? null : new int[] {n(m, 3), month(m.group(2)), n(m, 1)}),
            new DatePattern(Pattern.compile("(?<![a-z])([a-z]{3,})\\.?\\s+(\\d{1,2}),?\\s+(\\d{4})(?!\\d)",
                    Pattern.CASE_INSENSITIVE),                                                         // Jan 31, 2026
                    (m, o) -> month(m.group(1)) == 0 ? null : new int[] {n(m, 3), month(m.group(1)), n(m, 2)}));

    private static int n(Matcher m, int group) {
        return Integer.parseInt(m.group(group));
    }

    private static int[] dayMonth(Matcher m, DateOrder order) {
        return order == DateOrder.MDY ? new int[] {n(m, 3), n(m, 1), n(m, 2)} : new int[] {n(m, 3), n(m, 2), n(m, 1)};
    }

    private static int month(String name) {
        return MONTHS.indexOf(name.substring(0, 3).toLowerCase(Locale.ROOT)) + 1;
    }

    /** The first valid date in the text: [ms at midnight, where it ends]; else null. */
    private static long[] findDate(String text, DateOrder order) {
        for (DatePattern date : DATES) {
            Matcher m = date.pattern().matcher(text);
            while (m.find()) {
                int[] ymd = date.read().apply(m, order == null ? DateOrder.DMY : order);
                if (ymd == null) continue;
                try {
                    long ms = LocalDate.of(ymd[0], ymd[1], ymd[2]).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
                    return new long[] {ms, m.end()};
                } catch (DateTimeException notADate) {
                    // 31/02 is not a date: look further
                }
            }
        }
        return null;
    }

    /**
     * The kind the values look like: all numbers, else all dates, else all times, else NATURAL if any mixes letters
     * and digits, else TEXT. Empty values are left out.
     *
     * @param values the column's values
     * @param order  the date order
     * @return the kind
     */
    public static Kind detectKind(List<String> values, DateOrder order) {
        List<String> shown = values.stream().map(String::trim).filter(v -> !v.isEmpty()).toList();
        if (!shown.isEmpty() && shown.stream().allMatch(v -> asNumber(v) != null)) return Kind.NUMBER;
        if (!shown.isEmpty() && shown.stream().allMatch(v -> asDate(v, order) != null)) return Kind.DATE;
        if (!shown.isEmpty() && shown.stream().allMatch(v -> asTime(v) != null)) return Kind.TIME;
        if (shown.stream().anyMatch(v -> v.matches("(?s).*\\d.*") && v.matches("(?si).*[a-z].*"))) return Kind.NATURAL;
        return Kind.TEXT;
    }

    /**
     * Compares two values of a kind: negative if {@code a} comes first in ascending order.
     *
     * @throws IllegalArgumentException if one is not of the kind (a date column with "soon")
     */
    public static int compare(Kind kind, String a, String b, DateOrder order) {
        switch (kind) {
            case NUMBER -> {
                return require(asNumber(a), a, kind).compareTo(require(asNumber(b), b, kind));
            }
            case DATE -> {
                return Long.compare(require(asDate(a, order), a, kind), require(asDate(b, order), b, kind));
            }
            case TIME -> {
                return Integer.compare(require(asTime(a), a, kind), require(asTime(b), b, kind));
            }
            case TEXT -> {
                return TEXT.compare(a.trim(), b.trim());
            }
            default -> {
                return natural(a.trim(), b.trim());
            }
        }
    }

    private static <T> T require(T parsed, String value, Kind kind) {
        if (parsed == null) {
            throw new IllegalArgumentException(quoted(value) + " is not a " + kind.name().toLowerCase(Locale.ROOT));
        }
        return parsed;
    }

    private static final Pattern CHUNK = Pattern.compile("\\d+|\\D+");

    /** Text with the numbers inside compared as numbers: Item 2 before Item 10. */
    private static int natural(String a, String b) {
        List<String> x = chunks(a);
        List<String> y = chunks(b);
        for (int i = 0; i < Math.min(x.size(), y.size()); i++) {
            String p = x.get(i);
            String q = y.get(i);
            boolean pDigits = Character.isDigit(p.charAt(0));
            boolean qDigits = Character.isDigit(q.charAt(0));
            int c = pDigits && qDigits ? new BigInteger(p).compareTo(new BigInteger(q)) : TEXT.compare(p, q);
            if (c != 0) return c;
        }
        return Integer.compare(x.size(), y.size());
    }

    private static List<String> chunks(String text) {
        List<String> chunks = new ArrayList<>();
        Matcher m = CHUNK.matcher(text);
        while (m.find()) chunks.add(m.group());
        return chunks;
    }

    /**
     * The first pair out of order, or null if the values are sorted. Equal values may be in any order; empty values
     * are skipped, as grids put them first or last.
     *
     * @param values    the column's values, top to bottom
     * @param direction the expected direction
     * @param kind      how they compare
     * @param order     the date order
     * @return the first pair the wrong way round, or null
     */
    public static OutOfOrder firstOutOfOrder(List<String> values, Direction direction, Kind kind, DateOrder order) {
        List<String> shown = values.stream().map(String::trim).filter(v -> !v.isEmpty()).toList();
        int sign = direction == Direction.ASC ? 1 : -1;
        for (int i = 0; i + 1 < shown.size(); i++) {
            if (sign * Integer.signum(compare(kind, shown.get(i), shown.get(i + 1), order)) > 0) {
                return new OutOfOrder(i + 1, shown.get(i), shown.get(i + 1));
            }
        }
        return null;
    }

    /** @return both directions, in the order a sorting check goes through them */
    public static List<Direction> directions() {
        return Arrays.asList(Direction.values());
    }
}
