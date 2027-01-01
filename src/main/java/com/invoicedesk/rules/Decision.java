package com.invoicedesk.rules;

import com.invoicedesk.domain.Enums.Outcome;
import com.invoicedesk.domain.Enums.RunStatus;
import java.util.Comparator;
import java.util.List;

/** The worst check decides. No scores and no model opinion, so every decision can be traced to a sentence. */
public record Decision(RunStatus status, String summary) {
    public static Decision from(List<Check> checks) {
        var worst = checks.stream().map(Check::outcome).max(Comparator.naturalOrder()).orElse(Outcome.REVIEW);
        var reasons = checks.stream().filter(c -> c.outcome() == worst).map(Check::message).toList();
        return switch (worst) {
            case REJECT -> new Decision(RunStatus.REJECTED, "Rejected. " + reasons.getFirst());
            case REVIEW -> new Decision(RunStatus.NEEDS_REVIEW, reasons.size() == 1
                    ? "Needs a person. " + reasons.getFirst()
                    : "Needs a person for " + reasons.size() + " reasons. " + String.join(" ", reasons));
            case NOTE -> new Decision(RunStatus.APPROVED, "Approved with a note. " + String.join(" ", reasons));
            case PASS -> new Decision(RunStatus.APPROVED, "Approved. Every check passed.");
        };
    }
}
