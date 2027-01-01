package com.invoicedesk.rules;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Normalising and comparing messy text. */
public final class Text {
    private Text() {}

    private static final Set<String> COMPANY_WORDS =
            Set.of("inc", "llc", "ltd", "limited", "co", "corp", "corporation", "company", "gmbh", "pvt", "plc", "the", "and");

    /** "INV-0042/A" and "inv 42a" share a key, so reformatting a number does not hide a duplicate. */
    public static String numberKey(String invoiceNumber) {
        if (invoiceNumber == null) return null;
        var key = invoiceNumber.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "")
                .replaceAll("(?<=^|[A-Z])0+(?=\\d)", "");
        return key.isEmpty() ? null : key;
    }

    public static String alphanumeric(String value) {
        return value == null ? "" : value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    /** 0 to 1, the share of words two texts have in common. */
    public static double similarity(String a, String b) {
        var left = words(a);
        var right = words(b);
        if (left.isEmpty() || right.isEmpty()) return 0;
        var shared = new HashSet<>(left);
        shared.retainAll(right);
        return 2.0 * shared.size() / (left.size() + right.size());
    }

    private static Set<String> words(String value) {
        if (value == null) return Set.of();
        var words = new HashSet<String>();
        Arrays.stream(value.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> w.length() > 1 && !COMPANY_WORDS.contains(w))
                .map(w -> w.length() > 3 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w)
                .forEach(words::add);
        return words;
    }

    public static String money(BigDecimal amount, String currency) {
        if (amount == null) return "not stated";
        var format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return (currency == null ? "" : currency + " ") + format.format(amount);
    }

    public static String maskAccount(String account) {
        var clean = alphanumeric(account);
        return clean.length() <= 4 ? clean : "ending " + clean.substring(clean.length() - 4);
    }
}
