package com.invoicedesk.pipeline;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.domain.Enums.RunStatus;
import com.invoicedesk.domain.Enums.StageCode;
import com.invoicedesk.domain.InvoiceRun;
import com.invoicedesk.domain.InvoiceRunRepository;
import com.invoicedesk.domain.PostedInvoiceRepository;
import com.invoicedesk.domain.RunDocumentRepository;
import com.invoicedesk.domain.VendorRepository;
import com.invoicedesk.extract.InvoiceReader;
import com.invoicedesk.extract.PdfDocument;
import com.invoicedesk.extract.UnreadableDocumentException;
import com.invoicedesk.rules.*;
import com.invoicedesk.web.ApiException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

/** The process itself: eight stages, in order, each saved and announced as it happens. */
@Service
public class RunPipeline {
    private static final Logger log = LoggerFactory.getLogger(RunPipeline.class);

    private record StageResult<T>(T value, String summary, List<Check> checks) {}

    private final RunStore store;
    private final InvoiceRunRepository runs;
    private final RunDocumentRepository documents;
    private final VendorRepository vendors;
    private final PostedInvoiceRepository ledger;
    private final InvoiceReader reader;
    private final DocumentRules documentRules;
    private final VendorRules vendorRules;
    private final PoRules poRules;
    private final DuplicateRules duplicateRules;
    private final AmountRules amountRules;
    private final RunEvents events;
    private final ThreadPoolTaskExecutor executor;
    private final AppProperties.Pipeline config;

    public RunPipeline(RunStore store, InvoiceRunRepository runs, RunDocumentRepository documents,
                       VendorRepository vendors, PostedInvoiceRepository ledger, InvoiceReader reader,
                       DocumentRules documentRules, VendorRules vendorRules, PoRules poRules,
                       DuplicateRules duplicateRules, AmountRules amountRules, RunEvents events,
                       ThreadPoolTaskExecutor runExecutor, AppProperties properties) {
        this.store = store;
        this.runs = runs;
        this.documents = documents;
        this.vendors = vendors;
        this.ledger = ledger;
        this.reader = reader;
        this.documentRules = documentRules;
        this.vendorRules = vendorRules;
        this.poRules = poRules;
        this.duplicateRules = duplicateRules;
        this.amountRules = amountRules;
        this.events = events;
        this.executor = runExecutor;
        this.config = properties.pipeline();
    }

    public InvoiceRun submit(String fileName, byte[] content) {
        var run = store.create(fileName, content, sha256(content));
        try {
            executor.execute(() -> process(run.getId()));
        } catch (TaskRejectedException e) {
            store.fail(run.getId(), StageCode.INTAKE, "The server is busy.", 0);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Too many invoices are being processed. Try again in a minute.");
        }
        return run;
    }

    /** A run cut off by a restart must not look as if it is still working. */
    @EventListener(ApplicationReadyEvent.class)
    public void closeInterruptedRuns() {
        for (var run : runs.findByStatusIn(List.of(RunStatus.QUEUED, RunStatus.RUNNING))) {
            store.fail(run.getId(), null, "The server restarted during this run. Upload the invoice again.", 0);
        }
    }

    void process(Long runId) {
        var current = new StageCode[] {StageCode.INTAKE};
        var spent = new long[] {0};
        try {
            var run = runs.findById(runId).orElseThrow();
            var checks = new ArrayList<Check>();

            var pdf = stage(runId, StageCode.INTAKE, current, spent, checks, () -> {
                var doc = PdfDocument.open(documents.findById(runId).orElseThrow().getContent(), config.maxPages());
                return new StageResult<>(doc, doc.pages() + (doc.pages() == 1 ? " page, " : " pages, ")
                        + (doc.scanned() ? "a scanned image with no text inside." : "with readable text."), List.of());
            });

            var reading = stage(runId, StageCode.EXTRACT, current, spent, checks, () -> {
                var r = reader.read(pdf);
                store.saveExtraction(runId, r.invoice(), r.reader());
                int lines = r.invoice().lines().size();
                return new StageResult<>(r, "Read by " + r.reader() + ". Found " + lines + (lines == 1 ? " line item." : " line items.")
                        + (r.note() == null ? "" : " " + r.note()), List.of());
            });
            var invoice = reading.invoice();

            stage(runId, StageCode.VALIDATE, current, spent, checks, () -> {
                var results = documentRules.check(invoice, reading.groundingText());
                return new StageResult<>(null, sentence(results), results);
            });

            var vendor = stage(runId, StageCode.VENDOR, current, spent, checks, () -> {
                var result = vendorRules.check(invoice, vendors.findAll());
                store.saveMatch(runId, result.vendor(), null, false);
                return new StageResult<>(result.vendor(), sentence(result.checks()), result.checks());
            });

            var match = stage(runId, StageCode.PO_MATCH, current, spent, checks, () -> {
                var result = poRules.check(invoice, vendor, store.balances());
                store.saveMatch(runId, vendor, result.match() == null ? null : result.match().po(), result.inferred());
                return new StageResult<>(result.match(), sentence(result.checks()), result.checks());
            });

            stage(runId, StageCode.DUPLICATE, current, spent, checks, () -> {
                var result = vendor == null
                        ? Check.pass("DUPLICATE", "Not a duplicate", "No history to compare, because the vendor is not known.")
                        : duplicateRules.check(invoice, run.getFileHash(), ledger.findByVendorId(vendor.getId()));
                return new StageResult<>(null, result.message(), List.of(result));
            });

            stage(runId, StageCode.AMOUNT, current, spent, checks, () -> {
                var results = amountRules.check(invoice, match);
                return new StageResult<>(null, sentence(results), results);
            });

            current[0] = StageCode.DECISION;
            store.startStage(runId, StageCode.DECISION);
            events.publish(runId);
            pause();
            store.decide(runId, invoice, checks, vendor == null ? null : vendor.getId(),
                    match == null ? null : match.po().getId(), spent[0]);
        } catch (UnreadableDocumentException e) {
            store.fail(runId, current[0], e.getMessage(), spent[0]);
        } catch (RuntimeException e) {
            log.error("Run {} failed at {}", runId, current[0], e);
            store.fail(runId, current[0], "Something went wrong on the server. Nothing was approved.", spent[0]);
        }
        events.publish(runId);
    }

    private <T> T stage(Long runId, StageCode code, StageCode[] current, long[] spent, List<Check> all, Supplier<StageResult<T>> work) {
        current[0] = code;
        store.startStage(runId, code);
        events.publish(runId);
        pause();
        long started = System.nanoTime();
        var result = work.get();
        long ms = (System.nanoTime() - started) / 1_000_000;
        spent[0] += ms;
        all.addAll(result.checks());
        store.finishStage(runId, code, result.summary(), result.checks(), ms);
        events.publish(runId);
        return result.value();
    }

    /** Lead with whatever needs attention; otherwise say what passed. */
    private static String sentence(List<Check> checks) {
        var flagged = checks.stream().filter(Check::stopsApproval).map(Check::message).toList();
        return String.join(" ", flagged.isEmpty() ? checks.stream().map(Check::message).limit(2).toList() : flagged);
    }

    private void pause() {
        if (config.stagePause().isZero()) return;
        try {
            Thread.sleep(config.stagePause().toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
