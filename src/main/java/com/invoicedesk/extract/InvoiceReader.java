package com.invoicedesk.extract;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.domain.InvoiceRunRepository;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Chooses how to read a document: the AI model first, patterns (with OCR for scans) when it is unavailable. */
@Service
public class InvoiceReader {
    public static final String AI_PREFIX = "AI: ";
    private static final Logger log = LoggerFactory.getLogger(InvoiceReader.class);

    /** groundingText is the PDF's own text layer, used to double check what the AI says; null for scans. */
    public record Reading(ExtractedInvoice invoice, String reader, String note, String groundingText) {}

    private final AiInvoiceReader ai;
    private final RulesInvoiceReader rules;
    private final OcrService ocr;
    private final InvoiceRunRepository runs;
    private final Clock clock;
    private final int dailyLimit;

    public InvoiceReader(AiInvoiceReader ai, RulesInvoiceReader rules, OcrService ocr, InvoiceRunRepository runs,
                         Clock clock, AppProperties properties) {
        this.ai = ai;
        this.rules = rules;
        this.ocr = ocr;
        this.runs = runs;
        this.clock = clock;
        this.dailyLimit = properties.ai().dailyLimit();
    }

    public Reading read(PdfDocument pdf) {
        String note = null;
        if (ai.enabled()) {
            if (usedToday() >= dailyLimit) {
                note = "The daily AI limit is reached, so the fallback reader was used.";
            } else {
                try {
                    return new Reading(ai.read(pdf), AI_PREFIX + ai.model(), null, pdf.scanned() ? null : pdf.text());
                } catch (AiUnavailableException e) {
                    log.warn("AI reader unavailable: {}", e.getMessage());
                    note = "AI reading failed (" + e.getMessage() + "), so the fallback reader was used.";
                }
            }
        }
        var text = pdf.scanned() ? ocr.read(pdf) : pdf.text();
        return new Reading(rules.read(text), pdf.scanned() ? "the pattern reader with OCR, no AI" : "the pattern reader, no AI", note, null);
    }

    private long usedToday() {
        return runs.countByExtractorStartingWithAndCreatedAtAfter(AI_PREFIX, clock.instant().minus(Duration.ofDays(1)));
    }
}
