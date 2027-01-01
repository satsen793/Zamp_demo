package com.invoicedesk.rules;

import com.invoicedesk.domain.Enums.Outcome;
import com.invoicedesk.domain.Enums.VendorStatus;
import com.invoicedesk.domain.Vendor;
import com.invoicedesk.extract.ExtractedInvoice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** Is this a company we have agreed to pay, and is the money going to the account we know? */
@Component
public class VendorRules {
    private static final double SAME_NAME = 0.8;
    private static final double DIFFERENT_NAME = 0.3;

    public record Result(Vendor vendor, List<Check> checks) {}

    public Result check(ExtractedInvoice invoice, List<Vendor> vendors) {
        var checks = new ArrayList<Check>();
        var taxId = Text.alphanumeric(invoice.vendorTaxId());
        var byTaxId = taxId.isEmpty() ? null : vendors.stream()
                .filter(v -> Text.alphanumeric(v.getTaxId()).equals(taxId)).findFirst().orElse(null);
        var vendor = byTaxId != null ? byTaxId : byName(invoice.vendorName(), vendors);

        if (vendor == null) {
            checks.add(Check.of(Outcome.REVIEW, "VENDOR_KNOWN", "Approved vendor",
                    "\"" + (invoice.vendorName() == null ? "Unnamed vendor" : invoice.vendorName())
                            + "\" is not on the approved vendor list. Onboard the vendor before paying."));
            return new Result(null, checks);
        }
        if (vendor.getStatus() == VendorStatus.BLOCKED) {
            checks.add(Check.of(Outcome.REJECT, "VENDOR_KNOWN", "Approved vendor", vendor.getName() + " is blocked for payment."));
            return new Result(vendor, checks);
        }
        if (byTaxId != null && invoice.vendorName() != null
                && Text.similarity(invoice.vendorName(), vendor.getName()) < DIFFERENT_NAME) {
            checks.add(Check.of(Outcome.REVIEW, "VENDOR_KNOWN", "Approved vendor",
                    "The tax ID belongs to " + vendor.getName() + " but the invoice carries a different name.")
                    .comparing(vendor.getName(), invoice.vendorName()));
        } else {
            checks.add(Check.pass("VENDOR_KNOWN", "Approved vendor", "Matched to approved vendor " + vendor.getName()
                    + (byTaxId != null ? " by tax ID." : " by name.")));
        }
        checks.add(bank(invoice, vendor));
        return new Result(vendor, checks);
    }

    private static Vendor byName(String name, List<Vendor> vendors) {
        return vendors.stream()
                .filter(v -> Text.similarity(name, v.getName()) >= SAME_NAME)
                .max(Comparator.comparingDouble(v -> Text.similarity(name, v.getName())))
                .orElse(null);
    }

    private static Check bank(ExtractedInvoice invoice, Vendor vendor) {
        var title = "Bank details";
        if (invoice.bankAccount() == null) {
            return Check.pass("BANK_DETAILS", title, "No account on the invoice. Payment goes to the account on file.");
        }
        if (Text.alphanumeric(invoice.bankAccount()).equals(Text.alphanumeric(vendor.getBankAccount()))) {
            return Check.pass("BANK_DETAILS", title, "The account on the invoice is the one on file.");
        }
        return Check.of(Outcome.REVIEW, "BANK_DETAILS", title,
                "The invoice asks for payment to a different bank account. This is a common fraud pattern. "
                        + "Call the vendor on a number you already have, not one from the invoice.")
                .comparing(Text.maskAccount(vendor.getBankAccount()), Text.maskAccount(invoice.bankAccount()));
    }
}
