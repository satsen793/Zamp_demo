package com.invoicedesk.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.*;

/** The payables ledger: only approved invoices land here. (vendor, number) is unique in the database. */
@Entity @Table(name = "posted_invoice")
@Getter @Setter @NoArgsConstructor
public class PostedInvoice {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "vendor_id") private Long vendorId;
    @Column(name = "purchase_order_id") private Long purchaseOrderId;
    private Long runId;
    private String invoiceNumber;
    private String numberKey;
    private LocalDate invoiceDate;
    private String servicePeriod;
    private String currency;
    private BigDecimal netAmount;
    private BigDecimal totalAmount;
    private String lineText;
    private String fileHash;
}
