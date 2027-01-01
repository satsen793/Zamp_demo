package com.invoicedesk.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "vendor")
@Getter @Setter @NoArgsConstructor
public class Vendor {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private String code;
    private String name;
    private String taxId;
    private String bankAccount;
    private String email;
    @Enumerated(EnumType.STRING) @Column(length = 20) private Enums.VendorStatus status;
}
