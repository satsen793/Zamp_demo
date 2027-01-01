package com.invoicedesk.web;

import com.invoicedesk.domain.*;
import com.invoicedesk.domain.Enums.*;
import com.invoicedesk.extract.ExtractedInvoice;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What the API sends and accepts. */
public final class Dto {
    private Dto() {}

    public record RunSummary(Long id, String fileName, RunStatus status, RunStatus autoDecision, String summary,
                             String extractor, String vendorName, String invoiceNumber, String poNumber, boolean poInferred,
                             String currency, BigDecimal netAmount, BigDecimal totalAmount, Long processingMs,
                             Instant createdAt, Instant completedAt, String reviewedBy, String reviewNote, Instant reviewedAt) {
        static RunSummary of(InvoiceRun r) {
            return new RunSummary(r.getId(), r.getFileName(), r.getStatus(), r.getAutoDecision(), r.getSummary(),
                    r.getExtractor(), r.getVendorName(), r.getInvoiceNumber(), r.getPoNumber(), r.isPoInferred(),
                    r.getCurrency(), r.getNetAmount(), r.getTotalAmount(), r.getProcessingMs(),
                    r.getCreatedAt(), r.getCompletedAt(), r.getReviewedBy(), r.getReviewNote(), r.getReviewedAt());
        }

        public boolean finished() {
            return status != RunStatus.QUEUED && status != RunStatus.RUNNING;
        }
    }

    public record StageView(StageCode code, String name, StageStatus status, String summary, Long durationMs) {}

    public record CheckView(StageCode stage, String code, String title, Outcome outcome, String message, String expected, String actual) {}

    public record AuditView(Instant at, String actor, String action, String detail) {}

    public record RunDetail(RunSummary run, List<StageView> stages, List<CheckView> checks, ExtractedInvoice invoice, List<AuditView> audit) {}

    public record RunPage(List<RunSummary> items, int page, int pages, long total) {}

    public record ReasonCount(String title, long count) {}

    public record Dashboard(long total, long approved, long needsReview, long rejected, long failed, long approvedWithoutHelp,
                            Integer straightThroughPercent, Long averageMs, List<ReasonCount> reasons) {}

    public record PostedView(String invoiceNumber, LocalDate invoiceDate, String servicePeriod, BigDecimal netAmount, Long runId) {}

    public record OrderView(String poNumber, String vendorName, String description, String currency, BigDecimal amount,
                            BigDecimal invoiced, BigDecimal remaining, PoStatus status, LocalDate issuedOn,
                            List<PoLine> lines, List<PostedView> invoices) {}

    public record VendorView(String code, String name, String taxId, String bankAccount, VendorStatus status) {}

    public record SampleView(String id, String title, String tests, String expected, String fileName, boolean edgeCase) {}

    public record ConfigView(boolean aiEnabled, String model, boolean accessCodeRequired) {}

    public record Created(Long id) {}

    public record ReviewRequest(
            @NotNull(message = "Choose approve or reject.") Action action,
            @NotBlank(message = "Enter your name.") @Size(max = 100, message = "Keep your name under 100 characters.") String reviewer,
            @NotBlank(message = "Give a reason.") @Size(max = 800, message = "Keep the reason under 800 characters.") String note,
            @Size(max = 40, message = "That PO number is too long.") String poNumber,
            @Size(max = 80, message = "That invoice number is too long.") String invoiceNumber,
            Boolean acknowledge) {
        public enum Action { APPROVE, REJECT }
    }
}
