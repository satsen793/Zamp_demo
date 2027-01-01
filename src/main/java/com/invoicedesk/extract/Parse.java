package com.invoicedesk.extract;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lenient text-to-value helpers shared by both readers. They return null instead of guessing. */
public final class Parse {
    private Parse() {}

    private static final List<DateTimeFormatter> DATES = List.of(
            format("uuuu-M-d"), format("d MMM uuuu"), format("d MMMM uuuu"), format("MMM d, uuuu"),
            format("MMMM d, uuuu"), format("d-MMM-uuuu"), format("M/d/uuuu"), format("d.M.uuuu"));

    private static final Pattern PERIOD = Pattern.compile(
            "(?i)\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+(20\\d{2})\\b");

    private static DateTimeFormatter format(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH);
    }

    public static String text(String value) {
        return value == null || value.isBlank() || value.equalsIgnoreCase("null") ? null : value.strip();
    }

    public static BigDecimal money(String value) {
        if (text(value) == null) return null;
        var digits = value.replaceAll("[^0-9.\\-]", "");
        try {
            return digits.isEmpty() ? null : new BigDecimal(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static LocalDate date(String value) {
        var clean = text(value);
        if (clean == null) return null;
        for (var format : DATES) {
            try {
                return LocalDate.parse(clean, format);
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        return null;
    }

    /** "Hosting, November 2026" becomes "2026-11". Null when no month is named, or when several are. */
    public static String period(String value) {
        if (value == null) return null;
        var direct = value.strip();
        if (direct.matches("20\\d{2}-(0[1-9]|1[0-2])")) return direct;
        Matcher m = PERIOD.matcher(value);
        String found = null;
        while (m.find()) {
            int month = 0;
            for (Month candidate : Month.values()) {
                if (candidate.name().startsWith(m.group(1).toUpperCase(Locale.ROOT))) month = candidate.getValue();
            }
            var period = "%s-%02d".formatted(m.group(2), month);
            if (found != null && !found.equals(period)) return null;
            found = period;
        }
        return found;
    }
}
