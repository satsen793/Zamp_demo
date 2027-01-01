package com.invoicedesk.domain;

import java.util.List;

public interface PostedInvoiceRepository extends org.springframework.data.jpa.repository.JpaRepository<PostedInvoice, Long> {
    List<PostedInvoice> findByVendorId(Long vendorId);
}
