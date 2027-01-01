package com.invoicedesk.domain;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

@Embeddable
public record PoLine(String description, BigDecimal quantity, BigDecimal unitPrice) {}
