package com.invoicedesk.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity @Table(name = "invoice_run")
@Getter @Setter @NoArgsConstructor
public class InvoiceRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private String fileName;
    private String fileHash;
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.RunStatus status;
    /** What the rules said, kept even after a person overrides it. */
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.RunStatus autoDecision;
    private String summary;
    private String extractor;
    private String extractedJson;
    private String vendorName;
    private String invoiceNumber;
    private String poNumber;
    private boolean poInferred;
    private String currency;
    private BigDecimal netAmount;
    private BigDecimal totalAmount;
    private Long processingMs;
    private Instant createdAt;
    private Instant completedAt;
    private String reviewedBy;
    private String reviewNote;
    private Instant reviewedAt;
}
