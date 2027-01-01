package com.invoicedesk.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.*;

/** PO amounts are net of tax. What has been used is always derived from posted invoices, never stored. */
@Entity @Table(name = "purchase_order")
@Getter @Setter @NoArgsConstructor
public class PurchaseOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private String poNumber;
    @ManyToOne(fetch = FetchType.EAGER) @JoinColumn(name = "vendor_id") private Vendor vendor;
    private String description;
    private String currency;
    private BigDecimal amount;
    private LocalDate issuedOn;
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.PoStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "purchase_order_line", joinColumns = @JoinColumn(name = "purchase_order_id"))
    @OrderColumn(name = "line_no")
    private List<PoLine> lines = new ArrayList<>();
}
