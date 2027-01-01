package com.invoicedesk.demo;

import com.invoicedesk.web.ApiException;
import com.invoicedesk.web.Dto.SampleView;
import java.io.IOException;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class Samples {
    private final List<SampleView> samples = List.of(
            sample("clean", "Clean invoice", "Itemised, names its PO, tax shown separately. The happy path.", "Approved", false),
            sample("split-over", "Split order goes over its total", "Third and last invoice on one order. It looks fine alone, but with the two already paid it passes the order total.", "Needs review", true),
            sample("resend", "Same charge, new invoice number", "A resent invoice with a new number and date. The order still has room, so a balance check alone would pay it twice.", "Needs review", true),
            sample("recurring", "Genuine monthly repeat", "Same vendor and same amount as last month, but for a new month. It must not be mistaken for a duplicate.", "Approved", false),
            sample("scan-no-po", "Scan with no PO number", "A crooked scan. The vendor has two open orders, so the right one has to be worked out.", "Needs review", true),
            sample("bank-change", "Changed bank account", "Everything matches except where the money should go.", "Needs review", true),
            sample("messy", "Bundled, tax included, no number", "One lump sum with tax inside it, and no invoice number.", "Needs review", false));

    private static SampleView sample(String id, String title, String tests, String expected, boolean edgeCase) {
        return new SampleView(id, title, tests, expected, id + ".pdf", edgeCase);
    }

    public List<SampleView> list() {
        return samples;
    }

    public SampleView get(String id) {
        return samples.stream().filter(s -> s.id().equals(id)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "There is no sample called " + id + "."));
    }

    public byte[] content(String id) {
        try {
            return new ClassPathResource("samples/" + get(id).fileName()).getContentAsByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Sample " + id + " is missing from the build", e);
        }
    }
}
