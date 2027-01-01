package com.invoicedesk.web;

import com.invoicedesk.domain.*;
import com.invoicedesk.domain.Enums.RunStatus;
import com.invoicedesk.extract.ExtractedInvoice;
import com.invoicedesk.web.Dto.*;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(readOnly = true)
public class RunQueries {
    private final InvoiceRunRepository runs;
    private final RunStageRepository stages;
    private final RunCheckRepository checks;
    private final AuditEventRepository audit;
    private final JsonMapper json;

    public RunQueries(InvoiceRunRepository runs, RunStageRepository stages, RunCheckRepository checks,
                      AuditEventRepository audit, JsonMapper json) {
        this.runs = runs;
        this.stages = stages;
        this.checks = checks;
        this.audit = audit;
        this.json = json;
    }

    public RunDetail detail(Long id) {
        var run = runs.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "There is no run " + id + "."));
        return new RunDetail(RunSummary.of(run),
                stages.findByRunIdOrderBySeq(id).stream()
                        .map(s -> new StageView(s.getCode(), s.getCode().label(), s.getStatus(), s.getSummary(), s.getDurationMs())).toList(),
                checks.findByRunIdOrderById(id).stream()
                        .map(c -> new CheckView(c.getStage(), c.getCode(), c.getTitle(), c.getOutcome(), c.getMessage(), c.getExpectedValue(), c.getActualValue())).toList(),
                run.getExtractedJson() == null ? null : json.readValue(run.getExtractedJson(), ExtractedInvoice.class),
                audit.findByRunIdOrderById(id).stream()
                        .map(a -> new AuditView(a.getAt(), a.getActor(), a.getAction(), a.getDetail())).toList());
    }

    public RunPage search(RunStatus status, String q, int page, int size) {
        var like = q == null || q.isBlank() ? null
                : "%" + q.strip().toLowerCase(Locale.ROOT).replaceAll("([\\\\%_])", "\\\\$1") + "%";
        var result = runs.search(status, like, PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100)));
        return new RunPage(result.map(RunSummary::of).getContent(), result.getNumber(), result.getTotalPages(), result.getTotalElements());
    }

    public Dashboard dashboard() {
        var all = runs.findAll();
        long approved = count(all, RunStatus.APPROVED);
        long review = count(all, RunStatus.NEEDS_REVIEW);
        long rejected = count(all, RunStatus.REJECTED);
        long alone = all.stream().filter(r -> r.getAutoDecision() == RunStatus.APPROVED).count();
        long decided = all.stream().filter(r -> r.getAutoDecision() != null).count();
        var average = all.stream().filter(r -> r.getAutoDecision() != null).map(InvoiceRun::getProcessingMs)
                .filter(Objects::nonNull).mapToLong(Long::longValue).average();
        return new Dashboard(all.size(), approved, review, rejected, count(all, RunStatus.FAILED), alone,
                decided == 0 ? null : (int) Math.round(100.0 * alone / decided),
                average.isPresent() ? Math.round(average.getAsDouble()) : null,
                checks.topReasons().stream().limit(5).map(r -> new ReasonCount((String) r[0], ((Number) r[1]).longValue())).toList());
    }

    private static long count(List<InvoiceRun> runs, RunStatus status) {
        return runs.stream().filter(r -> r.getStatus() == status).count();
    }
}
