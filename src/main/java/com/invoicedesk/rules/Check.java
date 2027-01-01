package com.invoicedesk.rules;

import com.invoicedesk.domain.Enums.Outcome;

/** One answered question about the invoice, in words a finance person can read. */
public record Check(String code, String title, Outcome outcome, String message, String expected, String actual) {
    public static Check pass(String code, String title, String message) {
        return new Check(code, title, Outcome.PASS, message, null, null);
    }

    public static Check of(Outcome outcome, String code, String title, String message) {
        return new Check(code, title, outcome, message, null, null);
    }

    public Check comparing(Object expected, Object actual) {
        return new Check(code, title, outcome, message, String.valueOf(expected), String.valueOf(actual));
    }

    public boolean stopsApproval() {
        return outcome.compareTo(Outcome.REVIEW) >= 0;
    }
}
