package com.invoicedesk.rules;

import com.invoicedesk.domain.PurchaseOrder;
import java.math.BigDecimal;

/** A PO with what posted invoices have already used. */
public record PoBalance(PurchaseOrder po, BigDecimal invoiced) {
    public BigDecimal remaining() {
        return po.getAmount().subtract(invoiced);
    }
}
