package com.example.leaveplatform.reporting;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/**
 * One month of the attendance sheet: which month it is, which kind of leave its
 * balance columns add up, and the line for every employee the caller may see.
 *
 * <p>The letters in the cells mean the same thing on the screen, in the file and
 * in the legend, so they are stated once here rather than in three places. The
 * three balance figures name their kind of leave for the same reason they do on
 * the staff summary: a column that says "Granted" while a second kind goes
 * uncounted is a mistake a reader cannot see.
 */
public record AttendanceSheet(
        int year,
        int month,
        LocalDate firstDay,
        LocalDate lastDay,
        String balanceTypeCode,
        String balanceTypeName,
        List<AttendanceRow> rows) {

    /** Saturday or Sunday - the day nobody is expected to be at work. */
    public static final String WEEKEND = "W";

    /** A university holiday in the holiday calendar. */
    public static final String HOLIDAY = "H";

    /** A request covering the day that nobody has decided yet. */
    public static final String WAITING = "?";

    public int days() {
        return lastDay.getDayOfMonth();
    }

    /** November 2026 - what the screen and the file name call the sheet. */
    public String label() {
        return Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + year;
    }

    /** The one line that teaches the letters, so a sheet is not read by guesswork. */
    public String legend() {
        return "W: weekend. H: university holiday. A leave type's code (CL, and any other type in"
                + " use): approved leave of that kind; the same code with * was approved as"
                + " compensatory. ?: a request covering that day is still waiting for a decision. "
                + "A blank day has no approved leave recorded for it - the platform does not "
                + "record attendance, so a blank is not a mark of presence. The approved and "
                + "waiting day counts are of every kind of leave; the granted, used and left "
                + "figures are " + balanceTypeName + " only.";
    }
}
