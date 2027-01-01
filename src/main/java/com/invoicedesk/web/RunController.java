package com.invoicedesk.web;

import com.invoicedesk.domain.Enums.RunStatus;
import com.invoicedesk.domain.RunDocumentRepository;
import com.invoicedesk.pipeline.ReviewService;
import com.invoicedesk.pipeline.RunEvents;
import com.invoicedesk.pipeline.RunPipeline;
import com.invoicedesk.web.Dto.*;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
public class RunController {
    private final RunPipeline pipeline;
    private final RunQueries queries;
    private final RunEvents events;
    private final ReviewService reviews;
    private final RunDocumentRepository documents;

    public RunController(RunPipeline pipeline, RunQueries queries, RunEvents events, ReviewService reviews, RunDocumentRepository documents) {
        this.pipeline = pipeline;
        this.queries = queries;
        this.events = events;
        this.reviews = reviews;
        this.documents = documents;
    }

    /** 202: the invoice is accepted and the work carries on in the background. */
    @PostMapping("/runs")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Created upload(@RequestParam(required = false) MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a PDF to upload.");
        return new Created(pipeline.submit(safeName(file.getOriginalFilename()), file.getBytes()).getId());
    }

    @GetMapping("/runs")
    RunPage list(@RequestParam(required = false) RunStatus status, @RequestParam(required = false) String q,
                 @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return queries.search(status, q, page, size);
    }

    @GetMapping("/runs/{id}")
    RunDetail get(@PathVariable Long id) {
        return queries.detail(id);
    }

    @GetMapping(path = "/runs/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter live(@PathVariable Long id) {
        return events.subscribe(id);
    }

    @GetMapping("/runs/{id}/document")
    ResponseEntity<byte[]> document(@PathVariable Long id) {
        var name = queries.detail(id).run().fileName();
        var content = documents.findById(id).orElseThrow().getContent();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(name).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(content);
    }

    @PostMapping("/runs/{id}/review")
    RunDetail review(@PathVariable Long id, @Valid @RequestBody ReviewRequest request) {
        reviews.review(id, request);
        return queries.detail(id);
    }

    @GetMapping("/dashboard")
    Dashboard dashboard() {
        return queries.dashboard();
    }

    private static String safeName(String original) {
        var name = original == null ? "" : original.replaceAll("^.*[/\\\\]", "").replaceAll("[^\\w .()\\-]", "_").strip();
        if (name.isEmpty()) return "invoice.pdf";
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }
}
