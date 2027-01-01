package com.invoicedesk.domain;

import java.util.List;

public interface AuditEventRepository extends org.springframework.data.jpa.repository.JpaRepository<AuditEvent, Long> {
    List<AuditEvent> findByRunIdOrderById(Long runId);
}
