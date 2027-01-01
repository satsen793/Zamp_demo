package com.invoicedesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class InvoiceDeskApplication {
    public static void main(String[] args) {
        SpringApplication.run(InvoiceDeskApplication.class, args);
    }
}
