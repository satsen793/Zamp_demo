package com.invoicedesk.domain;

import jakarta.persistence.*;
import lombok.*;

/** The PDF lives in its own table so that listing runs never loads file bytes. */
@Entity @Table(name = "run_document")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class RunDocument {
    @Id private Long runId;
    private byte[] content;
}
