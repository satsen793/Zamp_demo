package com.invoicedesk.domain;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VendorRepository extends org.springframework.data.jpa.repository.JpaRepository<Vendor, Long> {
    /** Serialises decisions per vendor: duplicates and PO balances are always per vendor. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vendor v where v.id = :id")
    Optional<Vendor> lockById(Long id);
}
