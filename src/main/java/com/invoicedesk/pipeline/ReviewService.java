package com.invoicedesk.pipeline;

import com.invoicedesk.domain.*;
import com.invoicedesk.domain.Enums.RunStatus;
import com.invoicedesk.extract.ExtractedInvoice;
import com.invoicedesk.rules.*;
import com.invoicedesk.web.ApiException;
import com.invoicedesk.web.Dto.ReviewRequest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** A person settles what the rules would not. Their name and reason are kept next to the original decision. */
@Service
public class ReviewService {
    private final InvoiceRunRepository runs;
    private final RunCheckRepository checks;
    private final VendorRepository vendors;
    private final PurchaseOrderRepository orders;
    private final PostedInvoiceRepository ledger;
    private final RunStore store;
    private final VendorRules vendorRules;
    private final DuplicateRules duplicateRules;
    private final AmountRules amountRules;
    private final JsonMapper json;
    private final Clock clock;

    public ReviewService(InvoiceRunRepository runs, RunCheckRepository checks, VendorRepository vendors,
                         PurchaseOrderRepository orders, PostedInvoiceRepository ledger, RunStore store,
                         VendorRules vendorRules, DuplicateRules duplicateRules, AmountRules amountRules,
                         JsonMapper json, Clock clock) {
        this.runs = runs;
        this.checks = checks;
        this.vendors = vendors;
        this.orders = orders;
        this.ledger = ledger;
        this.store = store;
        this.vendorRules = vendorRules;
        this.duplicateRules = duplicateRules;
        this.amountRules = amountRules;
        this.json = json;
        this.clock = clock;
    }

    /** Locks the run, so two people cannot settle it at once, and then the vendor, as the pipeline does. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void review(Long runId, ReviewRequest request) {
        var first = runs.lockById(runId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "There is no run " + runId + "."));
        requireOpen(first);
        if (request.action() == ReviewRequest.Action.APPROVE) approve(first, request);
        else settle(first, RunStatus.REJECTED, request, "Rejected by " + request.reviewer() + ". " + request.note());
    }

    private void approve(InvoiceRun run, ReviewRequest request) {
        var invoice = json.readValue(run.getExtractedJson(), ExtractedInvoice.class);
        var vendor = vendorRules.check(invoice, vendors.findAll()).vendor();
        if (vendor == null) throw unprocessable("This vendor is not approved, so the invoice cannot be paid. Reject it, or onboard the vendor first.");
        if (invoice.net() == null || invoice.total() == null) throw unprocessable("No amount could be read from this invoice, so it cannot be approved.");

        vendors.lockById(vendor.getId()).orElseThrow();
        var poNumber = blank(request.poNumber()) ? run.getPoNumber() : request.poNumber().strip();
        var po = orders.findByOrderByPoNumber().stream()
                .filter(p -> p.getPoNumber().equalsIgnoreCase(poNumber) && p.getVendor().getId().equals(vendor.getId()))
                .findFirst().orElseThrow(() -> unprocessable("Choose one of this vendor's purchase orders."));
        var number = blank(request.invoiceNumber()) ? run.getInvoiceNumber() : request.invoiceNumber().strip();
        var key = Text.numberKey(number);
        if (key == null) throw unprocessable("Enter the invoice number before approving.");

        var posted = ledger.findByVendorId(vendor.getId());
        if (posted.stream().anyMatch(p -> p.getNumberKey().equals(key))) {
            throw new ApiException(HttpStatus.CONFLICT, "Invoice " + number + " from this vendor is already approved.");
        }
        // The world may have moved on since the run finished, so look again before money is committed.
        var now = new ArrayList<Check>();
        now.add(duplicateRules.check(invoice, run.getFileHash(), posted));
        now.addAll(amountRules.check(invoice, store.balance(po.getId())));
        if (now.stream().anyMatch(c -> c.outcome() == Enums.Outcome.REJECT)) {
            throw new ApiException(HttpStatus.CONFLICT, now.getFirst().message());
        }
        var seen = checks.findByRunIdOrderById(run.getId()).stream()
                .filter(c -> c.getOutcome() == Enums.Outcome.REVIEW)
                .map(c -> c.getCode() + c.getMessage()).collect(Collectors.toSet());
        var unseen = now.stream().filter(c -> c.stopsApproval() && !seen.contains(c.code() + c.message())).map(Check::message).toList();
        if (!unseen.isEmpty() && !Boolean.TRUE.equals(request.acknowledge())) {
            throw new ApiException(HttpStatus.CONFLICT, String.join(" ", unseen), true);
        }

        run.setInvoiceNumber(number);
        run.setPoNumber(po.getPoNumber());
        store.post(run, invoice, vendor.getId(), po.getId(), number,
                invoice.invoiceDate() == null ? LocalDate.now(clock) : invoice.invoiceDate());
        settle(run, RunStatus.APPROVED, request, "Approved by " + request.reviewer() + " against " + po.getPoNumber() + ". " + request.note());
    }

    private void settle(InvoiceRun run, RunStatus status, ReviewRequest request, String detail) {
        run.setStatus(status);
        run.setReviewedBy(request.reviewer().strip());
        run.setReviewNote(request.note().strip());
        run.setReviewedAt(clock.instant());
        store.log(run.getId(), request.reviewer().strip(), status == RunStatus.APPROVED ? "REVIEW_APPROVED" : "REVIEW_REJECTED", detail);
    }

    private static void requireOpen(InvoiceRun run) {
        if (run.getStatus() != RunStatus.NEEDS_REVIEW) {
            throw new ApiException(HttpStatus.CONFLICT, "This invoice is not waiting for review. Its status is " + run.getStatus() + ".");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static ApiException unprocessable(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }
}
