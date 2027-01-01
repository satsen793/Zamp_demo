package com.invoicedesk.web;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.demo.DemoData;
import com.invoicedesk.demo.Samples;
import com.invoicedesk.domain.PostedInvoice;
import com.invoicedesk.domain.PostedInvoiceRepository;
import com.invoicedesk.domain.VendorRepository;
import com.invoicedesk.pipeline.RunPipeline;
import com.invoicedesk.pipeline.RunStore;
import com.invoicedesk.rules.Text;
import com.invoicedesk.web.Dto.*;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** The procurement side (orders and vendors), the sample invoices, and the demo reset. */
@RestController
@RequestMapping("/api")
public class ReferenceController {
    private final RunStore store;
    private final VendorRepository vendors;
    private final PostedInvoiceRepository ledger;
    private final Samples samples;
    private final DemoData demo;
    private final RunPipeline pipeline;
    private final AppProperties properties;

    public ReferenceController(RunStore store, VendorRepository vendors, PostedInvoiceRepository ledger, Samples samples,
                               DemoData demo, RunPipeline pipeline, AppProperties properties) {
        this.store = store;
        this.vendors = vendors;
        this.ledger = ledger;
        this.samples = samples;
        this.demo = demo;
        this.pipeline = pipeline;
        this.properties = properties;
    }

    @GetMapping("/config")
    ConfigView config() {
        return new ConfigView(properties.ai().enabled(), properties.ai().model(), !properties.accessCode().isBlank());
    }

    @GetMapping("/purchase-orders")
    List<OrderView> orders() {
        var invoices = ledger.findAll().stream().sorted(Comparator.comparing(PostedInvoice::getInvoiceDate))
                .collect(Collectors.groupingBy(PostedInvoice::getPurchaseOrderId));
        return store.balances().stream().map(b -> {
            var po = b.po();
            return new OrderView(po.getPoNumber(), po.getVendor().getName(), po.getDescription(), po.getCurrency(), po.getAmount(),
                    b.invoiced(), b.remaining(), po.getStatus(), po.getIssuedOn(), List.copyOf(po.getLines()),
                    invoices.getOrDefault(po.getId(), List.of()).stream()
                            .map(i -> new PostedView(i.getInvoiceNumber(), i.getInvoiceDate(), i.getServicePeriod(), i.getNetAmount(), i.getRunId())).toList());
        }).toList();
    }

    @GetMapping("/vendors")
    List<VendorView> vendors() {
        return vendors.findAll().stream()
                .map(v -> new VendorView(v.getCode(), v.getName(), v.getTaxId(), Text.maskAccount(v.getBankAccount()), v.getStatus())).toList();
    }

    @GetMapping("/samples")
    List<SampleView> samples() {
        return samples.list();
    }

    @GetMapping("/samples/{id}/file")
    ResponseEntity<byte[]> sampleFile(@PathVariable String id) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(samples.content(id));
    }

    /** Takes the same path as an upload. Nothing about a sample is known in advance. */
    @PostMapping("/samples/{id}/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Created runSample(@PathVariable String id) {
        return new Created(pipeline.submit(samples.get(id).fileName(), samples.content(id)).getId());
    }

    @PostMapping("/demo/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset() {
        demo.reset();
    }
}
