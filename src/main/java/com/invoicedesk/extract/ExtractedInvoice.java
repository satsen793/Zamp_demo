package com.invoicedesk.extract;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/** What the document says, nothing more. Any field can be null: missing is an answer, a guess is not. */
public record ExtractedInvoice(
        String vendorName,
        String vendorTaxId,
        String invoiceNumber,
        LocalDate invoiceDate,
        String poNumber,
        String currency,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal taxRatePercent,
        BigDecimal total,
        boolean taxIncluded,
        String bankAccount,
        String servicePeriod,
        List<Line> lines) {

    public record Line(String description, BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount) {}

    public ExtractedInvoice {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    /** Tax as printed, or worked out from the rate when the price already includes it. */
    public BigDecimal tax() {
        if (taxAmount != null) return taxAmount;
        if (total != null && taxIncluded && taxRatePercent != null) {
            var divisor = BigDecimal.ONE.add(taxRatePercent.movePointLeft(2));
            return total.subtract(total.divide(divisor, 2, RoundingMode.HALF_UP));
        }
        return null;
    }

    /** Amount before tax, which is what a PO is measured in. */
    public BigDecimal net() {
        if (subtotal != null && !taxIncluded) return subtotal;
        if (total == null) return null;
        var tax = tax();
        return tax == null ? total : total.subtract(tax);
    }

    public String lineText() {
        return lines.stream().map(Line::description).collect(Collectors.joining("; "));
    }
}
