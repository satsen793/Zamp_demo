package com.invoicedesk.domain;

import java.util.List;
import org.springframework.data.jpa.repository.Query;

public interface RunCheckRepository extends org.springframework.data.jpa.repository.JpaRepository<RunCheck, Long> {
    List<RunCheck> findByRunIdOrderById(Long runId);

    /** [title, count] for every check that stopped an automatic approval. */
    @Query("select c.title, count(distinct c.runId) from RunCheck c where c.outcome in (com.invoicedesk.domain.Enums.Outcome.REVIEW, com.invoicedesk.domain.Enums.Outcome.REJECT) group by c.title order by count(distinct c.runId) desc")
    List<Object[]> topReasons();
}
