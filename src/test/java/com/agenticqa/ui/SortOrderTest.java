package com.agenticqa.ui;

import com.agenticqa.ui.SortOrder.DateOrder;
import com.agenticqa.ui.SortOrder.Direction;
import com.agenticqa.ui.SortOrder.Kind;
import com.agenticqa.ui.SortOrder.OutOfOrder;
import org.testng.annotations.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static com.agenticqa.ui.SortOrder.asDate;
import static com.agenticqa.ui.SortOrder.asNumber;
import static com.agenticqa.ui.SortOrder.asTime;
import static com.agenticqa.ui.SortOrder.detectKind;
import static com.agenticqa.ui.SortOrder.readAs;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/** How grid values compare for sorting checks: the same cases as the TypeScript framework's SortOrder.test.ts. */
public class SortOrderTest {

    private static final Direction ASC = Direction.ASC;
    private static final Direction DESC = Direction.DESC;

    private static long utc(int year, int month, int day, int hour, int minute) {
        return LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private static long utc(int year, int month, int day) {
        return utc(year, month, day, 0, 0);
    }

    private static Long date(String value) {
        return asDate(value, DateOrder.DMY);
    }

    private static OutOfOrder wrong(Direction direction, Kind kind, String... values) {
        return SortOrder.firstOutOfOrder(List.of(values), direction, kind, DateOrder.DMY);
    }

    private static List<Integer> times(String... values) {
        return Stream.of(values).map(SortOrder::asTime).toList();
    }

    private static Kind kindOf(String... values) {
        return detectKind(List.of(values), DateOrder.DMY);
    }

    @Test
    public void numbersByValueWithCommasSignsCurrencyAndPercent() {
        assertEquals(Stream.of("7", "1,250.50", "-3", "$20", "15%").map(v -> asNumber(v).stripTrailingZeros()).toList(),
                Stream.of("7", "1250.5", "-3", "20", "15").map(v -> new BigDecimal(v).stripTrailingZeros()).toList());
        assertNull(asNumber("12a"));
        assertNull(wrong(ASC, Kind.NUMBER, "2", "10", "100"));
        assertEquals(wrong(ASC, Kind.NUMBER, "10", "2"), new OutOfOrder(1, "10", "2"));
    }

    @Test
    public void datesIsoDayFirstOrMonthFirstAndMonthNames() {
        long jan31 = utc(2026, 1, 31);
        for (String value : List.of("2026-01-31", "31/01/2026", "31.01.2026", "31 Jan 2026", "January 31, 2026")) {
            assertEquals(date(value), Long.valueOf(jan31), value);
        }
        assertEquals(date("03/04/2026"), Long.valueOf(utc(2026, 4, 3)));
        assertEquals(asDate("03/04/2026", DateOrder.MDY), Long.valueOf(utc(2026, 3, 4)));
        assertNull(date("31/02/2026"));
        assertNull(date("soon"));
        assertNull(wrong(ASC, Kind.DATE, "31/12/2025", "05/01/2026", "20/01/2026"));
        assertEquals(wrong(ASC, Kind.DATE, "05/01/2026", "31/12/2025").position(), 1);
    }

    @Test
    public void textAlphabeticalIgnoringCaseAndAccents() {
        assertNull(wrong(ASC, Kind.TEXT, "ada", "Alan", "Émile", "grace"));
        assertNull(wrong(DESC, Kind.TEXT, "grace", "Émile", "Alan", "ada"));
        assertEquals(wrong(ASC, Kind.TEXT, "Alan", "ada"), new OutOfOrder(1, "Alan", "ada"));
    }

    @Test
    public void datesWithLettersMixedIn() {
        assertEquals(date("27/05/2011 x1:06"), Long.valueOf(utc(2011, 5, 27, 1, 6)));
        assertEquals(date("Due 27/05/2011"), Long.valueOf(utc(2011, 5, 27)));
        assertNull(wrong(ASC, Kind.DATE, "27/05/2011 x1:06", "27/05/2011 x9:15", "28/05/2011 x0:30"));
        assertEquals(wrong(ASC, Kind.DATE, "27/05/2011 x9:15", "27/05/2011 x1:06").position(), 1);
    }

    @Test
    public void timesWithALetterSecondsAmPmOver24Hours() {
        assertEquals(times("K5:22", "5:22", "14:05:30", "2:30 pm", "2:30pm", "K2:30 PM", "12:15 am", "27:15"),
                List.of(19320, 19320, 50730, 52200, 52200, 52200, 900, 98100));
        assertEquals(times("5:75", "13:00 pm", "Pam", "K5"), Arrays.asList(null, null, null, null));
        assertNull(wrong(ASC, Kind.TIME, "K5:22", "B9:01", "K11:40"));
        assertEquals(wrong(ASC, Kind.TIME, "K11:40", "K5:22"), new OutOfOrder(1, "K11:40", "K5:22"));
        IllegalArgumentException e = expectThrows(IllegalArgumentException.class,
                () -> wrong(ASC, Kind.TIME, "5:22", "soon"));
        assertTrue(e.getMessage().contains("\"soon\" is not a time"), e.getMessage());
    }

    @Test
    public void whatADateOrATimeWasReadAs() {
        assertEquals(readAs(Kind.DATE, "27/05/2011 x9:15", DateOrder.DMY), "2011-05-27 09:15");
        assertEquals(readAs(Kind.DATE, "Due 27/05/2011", DateOrder.DMY), "2011-05-27");
        assertEquals(readAs(Kind.DATE, "31 Jan 2026", DateOrder.DMY), "2026-01-31");
        assertEquals(readAs(Kind.TIME, "K5:22", null), "05:22");
        assertEquals(readAs(Kind.TIME, "K14:05:30", null), "14:05:30");
        assertEquals(readAs(Kind.TIME, "2:30 pm", null), "14:30");
        assertNull(readAs(Kind.DATE, "soon", DateOrder.DMY));
        assertNull(readAs(Kind.NUMBER, "12", null));
    }

    @Test
    public void aDateOrATimeIsFoundWhateverIsAroundIt() {
        long may27 = utc(2011, 5, 27, 1, 6);
        for (String value : List.of("27/05/2011\nx1:06", "[27/05/2011] - x1:06 (UTC)", "27/05/2011, x1:06:00.000",
                "On 27-May-2011 at 1:06")) {
            assertEquals(date(value), Long.valueOf(may27), value);
        }
        assertEquals(times("(K5:22)", "K5:22\nshift", "G-5:22 pm", "05:22:00.250"), List.of(19320, 19320, 62520, 19320));
        assertEquals(date("22\n/05/2011\nx1:06"), Long.valueOf(utc(2011, 5, 22, 1, 6)));
        assertEquals(date("22 / 05 / 2011"), Long.valueOf(utc(2011, 5, 22)));
        assertEquals(times("14\n:05", "X1\n:06", "02 : 15 pm"), List.of(50700, 3960, 51300));
        assertEquals(kindOf("22\n/05/2011\nx1:06", "27\n/05/2011\nx9:15"), Kind.DATE);
        String[] shown = {"22\n\n03\n\n2023\n10\n:\n01", "01\n\n04\n\n2023\n02\n:\n00", "27\n\n10\n\n2024\nB1\n:\n10"};
        assertEquals(Stream.of(shown).map(SortOrderTest::date).toList(),
                List.of(utc(2023, 3, 22, 10, 1), utc(2023, 4, 1, 2, 0), utc(2024, 10, 27, 1, 10)));
        assertEquals(kindOf(shown), Kind.DATE);
        assertNull(wrong(ASC, Kind.DATE, shown));
        assertEquals(readAs(Kind.DATE, shown[0], DateOrder.DMY), "2023-03-22 10:01");
        assertEquals(times("14\n:\n29", "B1\n:\n40", "02\n:\n30"), List.of(52140, 6000, 9000));
        assertEquals(kindOf("14\n:\n29", "B1\n:\n40", "G1\n:\n30"), Kind.TIME);
        assertEquals(times("14\u200b\n:\n29", "14\n\uff1a\n29", "\u200e14\u200f:29"), List.of(52140, 52140, 52140));
        assertEquals(kindOf("14\u200b\n:\n29", "B1\n\uff1a\n40"), Kind.TIME);
        assertEquals(SortOrder.quoted("14\u200b\n:29"), "\"14\\u200b\\n:29\"");
        assertNull(asTime("125:221"));
        assertEquals(kindOf("27/05/2011\nx1:06", "(28/05/2011) x9:15"), Kind.DATE);
    }

    @Test
    public void naturalCodesCompareTheirNumbersAsNumbers() {
        String[] codes = {"A1:3", "A1:21", "A2:5", "C3:55", "C10:1"};
        assertNull(wrong(ASC, Kind.NATURAL, codes));
        String[] reversed = {"C10:1", "C3:55", "A2:5", "A1:21", "A1:3"};
        assertNull(wrong(DESC, Kind.NATURAL, reversed));
        assertEquals(wrong(ASC, Kind.NATURAL, "A1:21", "A1:3").first(), "A1:21");
        assertTrue(SortOrder.compare(Kind.TEXT, "C10:1", "C3:55", null) < 0);
        assertTrue(SortOrder.compare(Kind.NATURAL, "C10:1", "C3:55", null) > 0);
    }

    @Test
    public void worksOutTheKind() {
        assertEquals(kindOf("1", "20", "3.5"), Kind.NUMBER);
        assertEquals(kindOf("2026-01-31", "31/12/2025"), Kind.DATE);
        assertEquals(kindOf("27/05/2011 x1:06", "28/05/2011 x9:15"), Kind.DATE);
        assertEquals(kindOf("K5:22", "K11:40"), Kind.TIME);
        assertEquals(kindOf("A1:21", "C3:55"), Kind.TIME);
        assertEquals(kindOf("A1:3", "C10:75"), Kind.NATURAL);
        assertEquals(kindOf("Ada", "Grace"), Kind.TEXT);
        assertEquals(kindOf("1", "", "2"), Kind.NUMBER);
    }

    @Test
    public void equalAndEmptyValuesInAnyOrderAndAWrongKindFails() {
        assertNull(wrong(ASC, Kind.NUMBER, "1", "1", "", "2"));
        IllegalArgumentException e = expectThrows(IllegalArgumentException.class, () -> wrong(ASC, Kind.NUMBER, "1", "n/a"));
        assertTrue(e.getMessage().contains("\"n/a\" is not a number"), e.getMessage());
    }

    @Test
    public void kindNamesInATable() {
        assertEquals(SortOrder.kind("Number"), Kind.NUMBER);
        assertEquals(SortOrder.kind("Time"), Kind.TIME);
        assertNull(SortOrder.kind("auto"));
        assertNull(SortOrder.kind(""));
        IllegalArgumentException e = expectThrows(IllegalArgumentException.class, () -> SortOrder.kind("colour"));
        assertTrue(e.getMessage().contains("is not a sort kind"), e.getMessage());
    }
}
