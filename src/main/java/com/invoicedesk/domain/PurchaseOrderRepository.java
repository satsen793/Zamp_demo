package com.invoicedesk.domain;

import java.util.List;

public interface PurchaseOrderRepository extends org.springframework.data.jpa.repository.JpaRepository<PurchaseOrder, Long> {
    List<PurchaseOrder> findByOrderByPoNumber();
}
