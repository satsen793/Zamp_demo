package com.invoicedesk.rules;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.domain.Enums.Outcome;
import com.invoicedesk.extract.ExtractedInvoice;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Is the invoice complete, does it add up, and did we read it correctly? */
@Component
public class DocumentRules {
    private final AppProperties.Policy policy;
    private final Clock clock;

    public DocumentRules(AppProperties properties, Clock clock) {
        this.policy = properties.policy();
        this.clock = clock;
    }

    public List<Check> check(ExtractedInvoice invoice, String groundingText) {
        var checks = new ArrayList<Check>();
        checks.add(required(invoice));
        checks.add(addsUp(invoice));
        if (invoice.invoiceDate() != null) checks.add(date(invoice.invoiceDate()));
        if (groundingText != null) checks.add(grounded(invoice, groundingText));
        return checks;
    }

    private Check required(ExtractedInvoice i) {
        var missing = new ArrayList<String>();
        if (i.vendorName() == null) missing.add("vendor name");
        if (i.invoiceNumber() == null) missing.add("invoice number");
        if (i.invoiceDate() == null) missing.add("invoice date");
        if (i.total() == null) missing.add("total");
        if (i.currency() == null) missing.add("currency");
        return missing.isEmpty()
                ? Check.pass("REQUIRED_FIELDS", "Required details", "Vendor, number, date, currency and total are all present.")
                : Check.of(Outcome.REVIEW, "REQUIRED_FIELDS", "Required details",
                        "Missing: " + String.join(", ", missing) + ". Ask the vendor for a corrected invoice.");
    }

    private Check addsUp(ExtractedInvoice i) {
        String title = "Arithmetic";
        if (i.total() == null) return Check.of(Outcome.REVIEW, "ARITHMETIC", title, "There is no total to check.");
        if (i.total().signum() <= 0) {
            return Check.of(Outcome.REVIEW, "ARITHMETIC", title, "The total is not a positive amount. This may be a credit note.");
        }
        if (i.subtotal() != null && !i.taxIncluded()) {
            var expected = i.subtotal().add(i.taxAmount() == null ? BigDecimal.ZERO : i.taxAmount());
            if (differs(expected, i.total())) {
                return Check.of(Outcome.REVIEW, "ARITHMETIC", title, "Subtotal plus tax does not equal the total.")
                        .comparing(Text.money(expected, i.currency()), Text.money(i.total(), i.currency()));
            }
        }
        if (!i.lines().isEmpty() && i.lines().stream().allMatch(l -> l.amount() != null)) {
            var sum = i.lines().stream().map(ExtractedInvoice.Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            var target = i.taxIncluded() ? i.total() : i.net();
            if (differs(sum, target)) {
                return Check.of(Outcome.REVIEW, "ARITHMETIC", title, "The line items do not add up to the invoice amount.")
                        .comparing(Text.money(sum, i.currency()), Text.money(target, i.currency()));
            }
        }
        return Check.pass("ARITHMETIC", title, i.taxIncluded()
                ? "The lines add up. Tax is included in the price, so " + Text.money(i.net(), i.currency()) + " is the amount before tax."
                : "Lines, subtotal, tax and total agree.");
    }

    private boolean differs(BigDecimal a, BigDecimal b) {
        return a.subtract(b).abs().compareTo(policy.roundingAllowance()) > 0;
    }

    private Check date(LocalDate date) {
        var today = LocalDate.now(clock);
        // One day of slack covers vendors in time zones ahead of the server.
        if (date.isAfter(today.plusDays(1))) {
            return Check.of(Outcome.REVIEW, "INVOICE_DATE", "Invoice date", "The invoice is dated in the future: " + date + ".");
        }
        if (date.isBefore(today.minusDays(policy.maxInvoiceAgeDays()))) {
            return Check.of(Outcome.REVIEW, "INVOICE_DATE", "Invoice date",
                    "The invoice is more than " + policy.maxInvoiceAgeDays() + " days old: " + date + ".");
        }
        return Check.pass("INVOICE_DATE", "Invoice date", "Dated " + date + ", which is within the accepted range.");
    }

    /** The AI's key values must appear in the PDF's own text. This catches an invented number or amount. */
    private Check grounded(ExtractedInvoice i, String text) {
        var compact = Text.alphanumeric(text);
        var unseen = new ArrayList<String>();
        if (i.invoiceNumber() != null && !compact.contains(Text.alphanumeric(i.invoiceNumber()))) unseen.add("invoice number");
        if (i.poNumber() != null && !compact.contains(Text.alphanumeric(i.poNumber()))) unseen.add("PO number");
        if (i.bankAccount() != null && !compact.contains(Text.alphanumeric(i.bankAccount()))) unseen.add("bank account");
        if (i.total() != null && !text.replace(",", "").contains(i.total().stripTrailingZeros().toPlainString())) unseen.add("total");
        return unseen.isEmpty()
                ? Check.pass("READ_VERIFIED", "AI reading verified", "The key values the AI read all appear in the PDF's own text.")
                : Check.of(Outcome.REVIEW, "READ_VERIFIED", "AI reading verified",
                        "The AI returned values that are not in the PDF's text: " + String.join(", ", unseen) + ".");
    }
}
