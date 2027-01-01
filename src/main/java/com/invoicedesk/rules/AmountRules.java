package com.invoicedesk.rules;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.domain.Enums.Outcome;
import com.invoicedesk.domain.PoLine;
import com.invoicedesk.extract.ExtractedInvoice;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Does the amount fit what is left on the order, and are the prices the ones we agreed? */
@Component
public class AmountRules {
    private static final double SAME_ITEM = 0.5;
    private final AppProperties.Policy policy;

    public AmountRules(AppProperties properties) {
        this.policy = properties.policy();
    }

    /** A percentage for small orders, a fixed cap so that 2% of a large order is never waved through. */
    static BigDecimal tolerance(BigDecimal poAmount, AppProperties.Policy policy) {
        return poAmount.multiply(policy.tolerancePercent()).movePointLeft(2)
                .setScale(2, RoundingMode.HALF_UP).min(policy.toleranceCap());
    }

    public List<Check> check(ExtractedInvoice invoice, PoBalance balance) {
        if (balance == null) {
            return List.of(Check.of(Outcome.REVIEW, "PO_BALANCE", "Order balance", "There is no order to compare the amount with."));
        }
        var checks = new ArrayList<Check>();
        checks.add(balance(invoice, balance));
        var price = prices(invoice, balance);
        if (price != null) checks.add(price);
        return checks;
    }

    private Check balance(ExtractedInvoice invoice, PoBalance balance) {
        var title = "Order balance";
        var po = balance.po();
        var net = invoice.net();
        if (net == null) return Check.of(Outcome.REVIEW, "PO_BALANCE", title, "The invoice has no amount to compare.");
        var remaining = balance.remaining();
        var over = net.subtract(remaining);
        var expected = Text.money(remaining, po.getCurrency()) + " left";
        var actual = Text.money(net, invoice.currency()) + " before tax";
        var tolerance = tolerance(po.getAmount(), policy);
        if (over.signum() <= 0) {
            var after = remaining.subtract(net);
            return Check.pass("PO_BALANCE", title, after.signum() == 0
                    ? "This uses exactly what is left on " + po.getPoNumber() + "."
                    : "This fits. " + Text.money(after, po.getCurrency()) + " will be left on " + po.getPoNumber() + ".")
                    .comparing(expected, actual);
        }
        if (over.compareTo(tolerance) <= 0) {
            return Check.of(Outcome.NOTE, "PO_BALANCE", title, "Over by " + Text.money(over, po.getCurrency())
                    + ", within the allowed " + Text.money(tolerance, po.getCurrency()) + ".").comparing(expected, actual);
        }
        var history = balance.invoiced().signum() > 0
                ? " Earlier invoices already used " + Text.money(balance.invoiced(), po.getCurrency()) + " of "
                        + Text.money(po.getAmount(), po.getCurrency()) + "."
                : "";
        return Check.of(Outcome.REVIEW, "PO_BALANCE", title, "This goes over " + po.getPoNumber() + " by "
                + Text.money(over, po.getCurrency()) + "." + history).comparing(expected, actual);
    }

    /** Only itemised lines can be compared. A bundled invoice is covered by the balance check alone. */
    private Check prices(ExtractedInvoice invoice, PoBalance balance) {
        int compared = 0;
        var notOrdered = new ArrayList<String>();
        for (var line : invoice.lines()) {
            if (line.unitPrice() == null) continue;
            PoLine match = null;
            double best = SAME_ITEM;
            for (var candidate : balance.po().getLines()) {
                double similar = Text.similarity(line.description(), candidate.description());
                if (similar >= best) {
                    best = similar;
                    match = candidate;
                }
            }
            if (match == null) {
                notOrdered.add("\"" + line.description() + "\"");
                continue;
            }
            compared++;
            var agreed = invoice.taxIncluded() && invoice.taxRatePercent() != null
                    ? match.unitPrice().multiply(BigDecimal.ONE.add(invoice.taxRatePercent().movePointLeft(2)))
                    : match.unitPrice();
            var limit = agreed.multiply(BigDecimal.ONE.add(policy.tolerancePercent().movePointLeft(2)));
            if (line.unitPrice().compareTo(limit) > 0) {
                return Check.of(Outcome.REVIEW, "UNIT_PRICE", "Agreed prices", "\"" + line.description() + "\" is billed above the agreed price.")
                        .comparing(Text.money(agreed.setScale(2, RoundingMode.HALF_UP), balance.po().getCurrency()), Text.money(line.unitPrice(), invoice.currency()));
            }
        }
        // A note, not a stop: vendors word things differently, and the balance check still guards the money.
        if (!notOrdered.isEmpty()) {
            return Check.of(Outcome.NOTE, "UNIT_PRICE", "Agreed prices", "Not found on the order: " + String.join(", ", notOrdered) + ".");
        }
        return compared == 0 ? null
                : Check.pass("UNIT_PRICE", "Agreed prices", compared + (compared == 1 ? " line matches" : " lines match") + " the prices on the order.");
    }
}
