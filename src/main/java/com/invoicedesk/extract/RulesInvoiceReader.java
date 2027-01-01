package com.invoicedesk.extract;

import com.invoicedesk.extract.ExtractedInvoice.Line;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Reads invoice text with patterns. It needs labels it recognises, so it is the fallback, not the main reader:
 * it keeps the process running when the AI model is off, over its limit, or down.
 */
@Component
public class RulesInvoiceReader {
    private static final String AMOUNT = "(?:USD|EUR|GBP|INR|[$€£₹])?\\s*(-?[\\d,]+\\.\\d{2})";

    private static final Pattern INVOICE_NO = Pattern.compile(
            "(?im)\\b(?:invoice|inv|bill)\\s*(?:number|no\\.?|num|#|ref\\.?)\\s*[:#]?\\s*([A-Z0-9][A-Z0-9/\\-]*\\d[A-Z0-9/\\-]*)");
    private static final Pattern PO = Pattern.compile(
            "(?im)\\b(?:p\\.?o\\.?|purchase order)\\s*(?:number|no\\.?|#|ref\\.?|reference)?\\s*[:#\\-]?\\s*((?:PO[- ]?)?\\d{4}[- ]?\\d{3,})");
    private static final Pattern TAX_ID = Pattern.compile("(?im)\\b(?:tax id|ein|vat(?: no)?|gstin)\\s*[:#]?\\s*([A-Z0-9\\-]{8,20})");
    private static final Pattern BANK = Pattern.compile("(?im)\\b(?:account|a/c|acct)\\s*(?:number|no\\.?|#)?\\s*[:#]?\\s*([\\d][\\d \\-]{6,24}\\d)");
    private static final String DATE = "(\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}[ \\-][A-Za-z]{3,9}[ \\-]\\d{4}|[A-Za-z]{3,9} \\d{1,2}, \\d{4}|\\d{1,2}/\\d{1,2}/\\d{4})";
    private static final Pattern INVOICE_DATE = Pattern.compile("(?im)\\b(?:invoice date|date of issue|issued|billed on|date)\\s*[:]?\\s*" + DATE);
    private static final Pattern PERIOD_LABEL = Pattern.compile("(?im)\\b(?:service period|billing period|period)\\s*[:]?\\s*(.+)$");

    private static final Pattern SUBTOTAL = Pattern.compile("(?im)^.*?\\b(?:sub\\s*-?total|net amount|amount before tax)\\b.*?" + AMOUNT + "\\s*$");
    private static final Pattern TAX = Pattern.compile("(?im)^.*?\\b(?:sales tax|tax|vat|gst)\\b(?!\\s*id)[^\\n]*?" + AMOUNT + "\\s*$");
    private static final Pattern TOTAL = Pattern.compile("(?im)^.*?\\b(?:grand total|total due|amount due|total payable|balance due|total)\\b.*?" + AMOUNT + "\\s*$");
    private static final Pattern TAX_INCLUDED = Pattern.compile("(?i)\\b(?:incl(?:udes|uding|usive|\\.)?|inclusive)\\b[^\\n]{0,20}?(\\d{1,2}(?:\\.\\d+)?)\\s*%");

    private static final Pattern FULL_LINE = Pattern.compile("^(.+?)\\s+(\\d+(?:\\.\\d+)?)\\s+" + AMOUNT + "\\s+" + AMOUNT + "$");
    private static final Pattern SHORT_LINE = Pattern.compile("^(.*[A-Za-z].*?)\\s+" + AMOUNT + "$");
    private static final Pattern NOT_A_LINE = Pattern.compile("(?i)\\b(?:sub\\s*-?total|total|tax|vat|gst|amount due|balance|account|discount)\\b");

    public ExtractedInvoice read(String text) {
        var subtotal = Parse.money(first(SUBTOTAL, text));
        var included = TAX_INCLUDED.matcher(text);
        boolean taxIncluded = included.find();
        var lines = lines(text);
        var period = Parse.period(first(PERIOD_LABEL, text));
        if (period == null) period = Parse.period(text(lines));
        return new ExtractedInvoice(
                vendorName(text),
                first(TAX_ID, text),
                first(INVOICE_NO, text),
                Parse.date(first(INVOICE_DATE, text)),
                poNumber(text),
                currency(text),
                subtotal,
                taxIncluded ? null : Parse.money(first(TAX, text)),
                taxIncluded ? new BigDecimal(included.group(1)) : null,
                total(text),
                taxIncluded,
                first(BANK, text),
                period,
                lines);
    }

    private static String text(List<Line> lines) {
        return String.join("; ", lines.stream().map(Line::description).toList());
    }

    /** The heading line: the first line with letters that is not the word "invoice" itself. */
    private static String vendorName(String text) {
        for (var line : text.split("\\R")) {
            var clean = line.replaceAll("(?i)\\b(?:tax\\s+)?invoice\\b.*$", "").strip();
            if (clean.matches(".*[A-Za-z]{3,}.*")) return clean;
        }
        return null;
    }

    private static String poNumber(String text) {
        var raw = first(PO, text);
        if (raw == null) return null;
        var digits = raw.replaceAll("\\D", "");
        return "PO-" + digits.substring(0, 4) + "-" + digits.substring(4);
    }

    private static String currency(String text) {
        if (text.contains("€") || text.contains("EUR")) return "EUR";
        if (text.contains("£") || text.contains("GBP")) return "GBP";
        if (text.contains("₹") || text.contains("INR")) return "INR";
        return text.contains("$") || text.contains("USD") ? "USD" : null;
    }

    /** The last line labelled total that is not a subtotal. */
    private static BigDecimal total(String text) {
        BigDecimal total = null;
        Matcher m = TOTAL.matcher(text);
        while (m.find()) {
            if (!m.group().matches("(?i).*\\bsub\\s*-?total\\b.*")) total = Parse.money(m.group(1));
        }
        return total;
    }

    private static List<Line> lines(String text) {
        var lines = new ArrayList<Line>();
        for (var raw : text.split("\\R")) {
            var row = raw.strip();
            if (NOT_A_LINE.matcher(row).find()) continue;
            Matcher full = FULL_LINE.matcher(row);
            if (full.matches()) {
                lines.add(new Line(full.group(1), new BigDecimal(full.group(2)), Parse.money(full.group(3)), Parse.money(full.group(4))));
                continue;
            }
            Matcher bundled = SHORT_LINE.matcher(row);
            if (bundled.matches()) lines.add(new Line(bundled.group(1), null, null, Parse.money(bundled.group(2))));
        }
        return lines;
    }

    private static String first(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group(1).strip() : null;
    }
}
