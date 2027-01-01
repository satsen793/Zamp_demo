package com.invoicedesk.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity @Table(name = "audit_event")
@Getter @Setter @NoArgsConstructor
public class AuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private Long runId;
    private Instant at;
    private String actor;
    private String action;
    private String detail;

    public static AuditEvent of(Long runId, Instant at, String actor, String action, String detail) {
        var e = new AuditEvent();
        e.runId = runId;
        e.at = at;
        e.actor = actor;
        e.action = action;
        e.detail = detail;
        return e;
    }
}
