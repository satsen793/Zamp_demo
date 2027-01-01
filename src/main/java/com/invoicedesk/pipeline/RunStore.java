package com.invoicedesk.pipeline;

import com.invoicedesk.domain.*;
import com.invoicedesk.domain.Enums.*;
import com.invoicedesk.extract.ExtractedInvoice;
import com.invoicedesk.rules.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Every database write for a run. Each stage commits on its own so the live view can show it at once. */
@Service
public class RunStore {
    private final InvoiceRunRepository runs;
    private final RunDocumentRepository documents;
    private final RunStageRepository stages;
    private final RunCheckRepository checks;
    private final AuditEventRepository audit;
    private final VendorRepository vendors;
    private final PurchaseOrderRepository orders;
    private final PostedInvoiceRepository ledger;
    private final DuplicateRules duplicateRules;
    private final AmountRules amountRules;
    private final JsonMapper json;
    private final Clock clock;

    public RunStore(InvoiceRunRepository runs, RunDocumentRepository documents, RunStageRepository stages,
                    RunCheckRepository checks, AuditEventRepository audit, VendorRepository vendors,
                    PurchaseOrderRepository orders, PostedInvoiceRepository ledger, DuplicateRules duplicateRules,
                    AmountRules amountRules, JsonMapper json, Clock clock) {
        this.runs = runs;
        this.documents = documents;
        this.stages = stages;
        this.checks = checks;
        this.audit = audit;
        this.vendors = vendors;
        this.orders = orders;
        this.ledger = ledger;
        this.duplicateRules = duplicateRules;
        this.amountRules = amountRules;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public InvoiceRun create(String fileName, byte[] content, String hash) {
        var run = new InvoiceRun();
        run.setFileName(fileName);
        run.setFileHash(hash);
        run.setStatus(RunStatus.QUEUED);
        run.setCreatedAt(clock.instant());
        runs.save(run);
        documents.save(new RunDocument(run.getId(), content));
        for (var code : StageCode.values()) {
            var stage = new RunStage();
            stage.setRunId(run.getId());
            stage.setSeq(code.ordinal() + 1);
            stage.setCode(code);
            stage.setStatus(StageStatus.PENDING);
            stages.save(stage);
        }
        log(run.getId(), "system", "RECEIVED", fileName);
        return run;
    }

    @Transactional
    public void startStage(Long runId, StageCode code) {
        runs.findById(runId).orElseThrow().setStatus(RunStatus.RUNNING);
        var stage = stage(runId, code);
        stage.setStatus(StageStatus.RUNNING);
        stage.setStartedAt(clock.instant());
    }

    @Transactional
    public void finishStage(Long runId, StageCode code, String summary, List<Check> results, long durationMs) {
        var stage = stage(runId, code);
        stage.setStatus(results.stream().anyMatch(Check::stopsApproval) ? StageStatus.FLAGGED : StageStatus.PASSED);
        stage.setSummary(cut(summary, 1000));
        stage.setDurationMs(durationMs);
        saveChecks(runId, code, results);
    }

    @Transactional
    public void saveExtraction(Long runId, ExtractedInvoice invoice, String reader) {
        var run = runs.findById(runId).orElseThrow();
        run.setExtractor(cut(reader, 120));
        run.setExtractedJson(json.writeValueAsString(invoice));
        run.setVendorName(cut(invoice.vendorName(), 200));
        run.setInvoiceNumber(cut(invoice.invoiceNumber(), 80));
        run.setPoNumber(cut(invoice.poNumber(), 40));
        run.setCurrency(cut(invoice.currency(), 3));
        run.setNetAmount(invoice.net());
        run.setTotalAmount(invoice.total());
    }

    @Transactional
    public void saveMatch(Long runId, Vendor vendor, PurchaseOrder po, boolean inferred) {
        var run = runs.findById(runId).orElseThrow();
        if (vendor != null) run.setVendorName(vendor.getName());
        if (po != null) run.setPoNumber(po.getPoNumber());
        run.setPoInferred(inferred);
    }

    /** Stops the run: the remaining stages are marked as skipped and the reason is kept. */
    @Transactional
    public void fail(Long runId, StageCode at, String reason, long processingMs) {
        for (var stage : stages.findByRunIdOrderBySeq(runId)) {
            if (stage.getCode() == at) {
                stage.setStatus(StageStatus.FAILED);
                stage.setSummary(cut(reason, 1000));
            } else if (stage.getStatus() == StageStatus.PENDING || stage.getStatus() == StageStatus.RUNNING) {
                stage.setStatus(StageStatus.SKIPPED);
            }
        }
        var run = runs.findById(runId).orElseThrow();
        run.setStatus(RunStatus.FAILED);
        run.setSummary(cut("Could not finish. " + reason, 1000));
        run.setProcessingMs(processingMs);
        run.setCompletedAt(clock.instant());
        log(runId, "system", "FAILED", reason);
    }

    /**
     * Decides and posts in one transaction that holds the vendor's row lock. Two invoices can both fit a PO when
     * checked side by side, so the duplicate and balance checks are run again here, one vendor at a time.
     * READ_COMMITTED matters: under MySQL's default, reads after the lock could still see the ledger as it was before.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Decision decide(Long runId, ExtractedInvoice invoice, List<Check> earlier, Long vendorId, Long poId, long durationSoFar) {
        long started = System.nanoTime();
        var all = new ArrayList<>(earlier);
        if (vendorId != null) {
            vendors.lockById(vendorId).orElseThrow();
            var run = runs.findById(runId).orElseThrow();
            var fresh = new ArrayList<Check>();
            fresh.add(duplicateRules.check(invoice, run.getFileHash(), ledger.findByVendorId(vendorId)));
            fresh.addAll(amountRules.check(invoice, poId == null ? null : balance(poId)));
            var codes = fresh.stream().map(Check::code).collect(Collectors.toSet());
            var changed = fresh.stream().filter(f -> f.stopsApproval()
                    && earlier.stream().noneMatch(e -> e.code().equals(f.code()) && e.stopsApproval())).toList();
            saveChecks(runId, StageCode.DECISION, changed);
            all.removeIf(c -> codes.contains(c.code()));
            all.addAll(fresh);
        }
        var decision = Decision.from(all);
        var run = runs.findById(runId).orElseThrow();
        run.setStatus(decision.status());
        run.setAutoDecision(decision.status());
        run.setSummary(cut(decision.summary(), 1000));
        run.setCompletedAt(clock.instant());
        if (decision.status() == RunStatus.APPROVED) {
            post(run, invoice, vendorId, poId, invoice.invoiceNumber(), invoice.invoiceDate());
        }
        long duration = (System.nanoTime() - started) / 1_000_000;
        var stage = stage(runId, StageCode.DECISION);
        stage.setStatus(decision.status() == RunStatus.APPROVED ? StageStatus.PASSED : StageStatus.FLAGGED);
        stage.setSummary(run.getSummary());
        stage.setDurationMs(duration);
        run.setProcessingMs(durationSoFar + duration);
        log(runId, "system", decision.status().name(), decision.summary());
        return decision;
    }

    @Transactional(readOnly = true)
    public List<PoBalance> balances() {
        var used = ledger.findAll().stream().collect(Collectors.groupingBy(PostedInvoice::getPurchaseOrderId,
                Collectors.reducing(BigDecimal.ZERO, PostedInvoice::getNetAmount, BigDecimal::add)));
        return orders.findByOrderByPoNumber().stream()
                .map(po -> new PoBalance(po, used.getOrDefault(po.getId(), BigDecimal.ZERO))).toList();
    }

    PoBalance balance(Long poId) {
        return balances().stream().filter(b -> b.po().getId().equals(poId)).findFirst().orElseThrow();
    }

    void post(InvoiceRun run, ExtractedInvoice invoice, Long vendorId, Long poId, String number, LocalDate date) {
        var entry = new PostedInvoice();
        entry.setVendorId(vendorId);
        entry.setPurchaseOrderId(poId);
        entry.setRunId(run.getId());
        entry.setInvoiceNumber(number);
        entry.setNumberKey(Text.numberKey(number));
        entry.setInvoiceDate(date);
        entry.setServicePeriod(invoice.servicePeriod());
        entry.setCurrency(invoice.currency() == null ? balance(poId).po().getCurrency() : invoice.currency());
        entry.setNetAmount(invoice.net());
        entry.setTotalAmount(invoice.total());
        entry.setLineText(cut(invoice.lineText(), 2000));
        entry.setFileHash(run.getFileHash());
        ledger.saveAndFlush(entry);
    }

    void log(Long runId, String actor, String action, String detail) {
        audit.save(AuditEvent.of(runId, clock.instant(), actor, action, cut(detail, 1000)));
    }

    private void saveChecks(Long runId, StageCode code, List<Check> results) {
        for (var c : results) {
            var row = new RunCheck();
            row.setRunId(runId);
            row.setStage(code);
            row.setCode(c.code());
            row.setTitle(c.title());
            row.setOutcome(c.outcome());
            row.setMessage(cut(c.message(), 1000));
            row.setExpectedValue(cut(c.expected(), 300));
            row.setActualValue(cut(c.actual(), 300));
            checks.save(row);
        }
    }

    private RunStage stage(Long runId, StageCode code) {
        return stages.findByRunIdOrderBySeq(runId).stream().filter(s -> s.getCode() == code).findFirst().orElseThrow();
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}
