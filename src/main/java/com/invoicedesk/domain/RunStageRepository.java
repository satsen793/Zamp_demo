package com.invoicedesk.domain;

import java.util.List;

public interface RunStageRepository extends org.springframework.data.jpa.repository.JpaRepository<RunStage, Long> {
    List<RunStage> findByRunIdOrderBySeq(Long runId);
}
