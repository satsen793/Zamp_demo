package com.invoicedesk.rules;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.domain.Enums.Outcome;
import com.invoicedesk.domain.PostedInvoice;
import com.invoicedesk.extract.ExtractedInvoice;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Has this already been approved? An exact repeat is rejected. The harder case is the same charge under a new
 * number, which has to be told apart from a genuine monthly invoice for the same amount.
 */
@Component
public class DuplicateRules {
    private static final String CODE = "DUPLICATE";
    private static final String TITLE = "Not a duplicate";
    private static final double SAME_ITEMS = 0.75;

    private final AppProperties.Policy policy;

    public DuplicateRules(AppProperties properties) {
        this.policy = properties.policy();
    }

    /** posted must be this vendor's ledger entries. */
    public Check check(ExtractedInvoice invoice, String fileHash, List<PostedInvoice> posted) {
        var key = Text.numberKey(invoice.invoiceNumber());
        for (var p : posted) {
            if (fileHash != null && fileHash.equals(p.getFileHash())) {
                return Check.of(Outcome.REJECT, CODE, TITLE,
                        "This exact file was already approved as invoice " + p.getInvoiceNumber() + ".");
            }
            if (key != null && key.equals(p.getNumberKey())) {
                boolean sameTotal = invoice.total() != null && invoice.total().compareTo(p.getTotalAmount()) == 0;
                return sameTotal
                        ? Check.of(Outcome.REJECT, CODE, TITLE, "Invoice " + p.getInvoiceNumber() + " for the same total was already approved.")
                        : Check.of(Outcome.REVIEW, CODE, TITLE, "Invoice number " + p.getInvoiceNumber()
                                + " was already approved with a different total. It may be a corrected invoice.")
                                .comparing(Text.money(p.getTotalAmount(), p.getCurrency()), Text.money(invoice.total(), invoice.currency()));
            }
        }
        PostedInvoice recurring = null;
        for (var p : posted) {
            if (!sameAmount(invoice, p) || !closeInTime(invoice, p)) continue;
            if (invoice.servicePeriod() != null && p.getServicePeriod() != null) {
                if (invoice.servicePeriod().equals(p.getServicePeriod())) {
                    return resend(p, "the same amount and the same service period, " + p.getServicePeriod());
                }
                recurring = p;
            } else if (Text.similarity(invoice.lineText(), p.getLineText()) >= SAME_ITEMS) {
                return resend(p, "the same amount and the same items");
            }
        }
        if (recurring != null) {
            return Check.pass(CODE, TITLE, "Same amount as invoice " + recurring.getInvoiceNumber() + ", but for a different period ("
                    + invoice.servicePeriod() + ", not " + recurring.getServicePeriod() + "), so it is a regular repeat charge.");
        }
        return Check.pass(CODE, TITLE, "No approved invoice from this vendor looks like this one.");
    }

    private static Check resend(PostedInvoice p, String evidence) {
        return Check.of(Outcome.REVIEW, CODE, TITLE, "This looks like invoice " + p.getInvoiceNumber()
                + " sent again under a new number: " + evidence + ".");
    }

    private static boolean sameAmount(ExtractedInvoice invoice, PostedInvoice p) {
        return invoice.net() != null && invoice.net().compareTo(p.getNetAmount()) == 0
                && (invoice.currency() == null || invoice.currency().equalsIgnoreCase(p.getCurrency()));
    }

    private boolean closeInTime(ExtractedInvoice invoice, PostedInvoice p) {
        return invoice.invoiceDate() == null
                || Math.abs(ChronoUnit.DAYS.between(p.getInvoiceDate(), invoice.invoiceDate())) <= policy.duplicateWindowDays();
    }
}
