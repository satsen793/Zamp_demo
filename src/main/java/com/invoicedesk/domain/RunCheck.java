package com.invoicedesk.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "run_check")
@Getter @Setter @NoArgsConstructor
public class RunCheck {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private Long runId;
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.StageCode stage;
    private String code;
    private String title;
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.Outcome outcome;
    private String message;
    private String expectedValue;
    private String actualValue;
}
