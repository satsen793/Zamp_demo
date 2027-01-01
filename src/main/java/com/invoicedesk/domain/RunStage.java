package com.invoicedesk.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity @Table(name = "run_stage")
@Getter @Setter @NoArgsConstructor
public class RunStage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private Long runId;
    private int seq;
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.StageCode code;
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.StageStatus status;
    private String summary;
    private Instant startedAt;
    private Long durationMs;
}
