package com.invoicedesk.domain;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface InvoiceRunRepository extends org.springframework.data.jpa.repository.JpaRepository<InvoiceRun, Long> {
    @Query("""
            select r from InvoiceRun r
            where (:status is null or r.status = :status)
              and (:q is null or lower(r.vendorName) like :q or lower(r.invoiceNumber) like :q
                   or lower(r.poNumber) like :q or lower(r.fileName) like :q)
            order by r.id desc""")
    Page<InvoiceRun> search(Enums.RunStatus status, String q, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from InvoiceRun r where r.id = :id")
    Optional<InvoiceRun> lockById(Long id);

    List<InvoiceRun> findByStatusIn(List<Enums.RunStatus> statuses);

    long countByExtractorStartingWithAndCreatedAtAfter(String prefix, Instant after);
}
