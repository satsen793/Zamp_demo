package com.invoicedesk.rules;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.domain.Enums.Outcome;
import com.invoicedesk.domain.Enums.PoStatus;
import com.invoicedesk.domain.Vendor;
import com.invoicedesk.extract.ExtractedInvoice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** Finds the purchase order: by its number when the invoice gives one, by evidence when it does not. */
@Component
public class PoRules {
    private static final String TITLE = "Purchase order";
    private final AppProperties.Policy policy;

    public PoRules(AppProperties properties) {
        this.policy = properties.policy();
    }

    public record Result(PoBalance match, boolean inferred, List<Check> checks) {}

    private record Candidate(PoBalance balance, int score, String why) {}

    public Result check(ExtractedInvoice invoice, Vendor vendor, List<PoBalance> all) {
        if (vendor == null) {
            return new Result(null, false, List.of(Check.of(Outcome.REVIEW, "PO_FOUND", TITLE,
                    "Without a known vendor there is no purchase order to match.")));
        }
        var printed = invoice.poNumber();
        if (printed != null) {
            var key = Text.alphanumeric(printed).replaceFirst("^PO", "");
            var found = all.stream()
                    .filter(b -> Text.alphanumeric(b.po().getPoNumber()).replaceFirst("^PO", "").equals(key)).findFirst();
            if (found.isPresent()) return explicit(invoice, vendor, found.get());
        }
        return infer(invoice, vendor, all, printed);
    }

    private Result explicit(ExtractedInvoice invoice, Vendor vendor, PoBalance balance) {
        var po = balance.po();
        if (!po.getVendor().getId().equals(vendor.getId())) {
            return new Result(null, false, List.of(Check.of(Outcome.REVIEW, "PO_FOUND", TITLE,
                    po.getPoNumber() + " was issued to a different vendor.")
                    .comparing(po.getVendor().getName(), vendor.getName())));
        }
        var checks = new ArrayList<Check>();
        checks.add(po.getStatus() == PoStatus.CLOSED
                ? Check.of(Outcome.REVIEW, "PO_FOUND", TITLE, po.getPoNumber() + " is closed.")
                : Check.pass("PO_FOUND", TITLE, "The invoice names " + po.getPoNumber() + ", an open order for " + po.getDescription() + "."));
        currency(invoice, balance, checks);
        return new Result(balance, false, checks);
    }

    private Result infer(ExtractedInvoice invoice, Vendor vendor, List<PoBalance> all, String printed) {
        var lead = printed == null ? "The invoice names no PO. " : "The invoice names " + printed + ", which does not exist. ";
        var ranked = all.stream()
                .filter(b -> b.po().getVendor().getId().equals(vendor.getId()) && b.po().getStatus() == PoStatus.OPEN)
                .map(b -> score(invoice, b))
                .sorted(Comparator.comparingInt(Candidate::score).reversed()).toList();
        if (ranked.isEmpty()) {
            return new Result(null, false, List.of(Check.of(Outcome.REVIEW, "PO_FOUND", TITLE,
                    lead + vendor.getName() + " has no open purchase orders.")));
        }
        var best = ranked.getFirst();
        int next = ranked.size() > 1 ? ranked.get(1).score() : 0;
        if (best.score() < policy.inferMinScore() || best.score() - next < policy.inferMinLead()) {
            var options = ranked.stream().limit(3)
                    .map(c -> c.balance().po().getPoNumber() + " (" + c.score() + "/100)").toList();
            return new Result(null, false, List.of(Check.of(Outcome.REVIEW, "PO_FOUND", TITLE,
                    lead + "No single order is a clear match. Closest: " + String.join(", ", options) + ".")));
        }
        var checks = new ArrayList<Check>();
        // Deliberate: a good guess saves a person the search, but a guess never releases money by itself.
        checks.add(Check.of(Outcome.REVIEW, "PO_FOUND", TITLE, lead + "Best match is " + best.balance().po().getPoNumber()
                + " at " + best.score() + "/100 (" + best.why() + "), next best " + next + "/100. Please confirm it."));
        currency(invoice, best.balance(), checks);
        return new Result(best.balance(), true, checks);
    }

    /** 45 for the amount, 40 for what was bought, 15 for timing. */
    private Candidate score(ExtractedInvoice invoice, PoBalance balance) {
        var po = balance.po();
        var why = new ArrayList<String>();
        int score = 0;
        var net = invoice.net();
        if (net != null) {
            var gap = net.subtract(balance.remaining()).abs();
            if (gap.compareTo(AmountRules.tolerance(po.getAmount(), policy)) <= 0) {
                score += 45;
                why.add("amount equals what is left on it");
            } else if (net.compareTo(balance.remaining()) < 0) {
                score += 15;
                why.add("amount fits what is left on it");
            }
        }
        double similar = invoice.lines().stream()
                .mapToDouble(l -> po.getLines().stream().mapToDouble(p -> Text.similarity(l.description(), p.description())).max().orElse(0))
                .average().orElse(0);
        score += (int) Math.round(40 * similar);
        if (similar >= 0.5) why.add("items match");
        if (invoice.invoiceDate() != null && !invoice.invoiceDate().isBefore(po.getIssuedOn())) {
            score += 15;
            why.add("dated after the order");
        }
        return new Candidate(balance, score, why.isEmpty() ? "weak evidence" : String.join(", ", why));
    }

    private static void currency(ExtractedInvoice invoice, PoBalance balance, List<Check> checks) {
        var expected = balance.po().getCurrency();
        if (invoice.currency() != null && !expected.equalsIgnoreCase(invoice.currency())) {
            checks.add(Check.of(Outcome.REVIEW, "CURRENCY", "Currency", "The invoice and the order use different currencies.")
                    .comparing(expected, invoice.currency()));
        }
    }
}
