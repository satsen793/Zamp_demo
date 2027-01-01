package com.invoicedesk;

import com.invoicedesk.config.AppProperties;
import com.invoicedesk.domain.*;
import com.invoicedesk.extract.ExtractedInvoice;
import com.invoicedesk.extract.ExtractedInvoice.Line;
import com.invoicedesk.rules.PoBalance;
import com.invoicedesk.rules.Text;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.io.ClassPathResource;

public final class Fixtures {
    private Fixtures() {}

    public static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-01T10:00:00Z"), ZoneOffset.UTC);

    public static AppProperties properties(java.util.Map<String, String> overrides) {
        return new Binder(new MapConfigurationPropertySource(overrides)).bindOrCreate("app", AppProperties.class);
    }

    public static AppProperties properties() {
        return properties(java.util.Map.of());
    }

    public static byte[] sample(String id) {
        try {
            return new ClassPathResource("samples/" + id + ".pdf").getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Vendor vendor(long id, String name) {
        var v = new Vendor();
        v.setId(id);
        v.setName(name);
        v.setTaxId("11-000000" + id);
        v.setBankAccount("1111 2222 000" + id);
        v.setStatus(Enums.VendorStatus.APPROVED);
        return v;
    }

    public static PoBalance order(long id, Vendor vendor, String number, String amount, String invoiced, PoLine... lines) {
        var po = new PurchaseOrder();
        po.setId(id);
        po.setVendor(vendor);
        po.setPoNumber(number);
        po.setDescription("Test order");
        po.setCurrency("USD");
        po.setAmount(new BigDecimal(amount));
        po.setIssuedOn(LocalDate.parse("2026-11-01"));
        po.setStatus(Enums.PoStatus.OPEN);
        po.setLines(new ArrayList<>(List.of(lines)));
        return new PoBalance(po, new BigDecimal(invoiced));
    }

    public static PoLine poLine(String description, String quantity, String price) {
        return new PoLine(description, new BigDecimal(quantity), new BigDecimal(price));
    }

    public static PostedInvoice posted(String number, String net, String total, String date, String period, String lines) {
        var p = new PostedInvoice();
        p.setInvoiceNumber(number);
        p.setNumberKey(Text.numberKey(number));
        p.setNetAmount(new BigDecimal(net));
        p.setTotalAmount(new BigDecimal(total));
        p.setInvoiceDate(LocalDate.parse(date));
        p.setServicePeriod(period);
        p.setCurrency("USD");
        p.setLineText(lines);
        return p;
    }

    /** A valid invoice for 1,000.00 plus 80.00 tax. Tests change only the field they are about. */
    public static class Invoice {
        public String vendor = "Acme Supplies";
        public String taxId = "11-0000001";
        public String number = "INV-100";
        public LocalDate date = LocalDate.parse("2026-12-10");
        public String po = "PO-2026-0001";
        public String currency = "USD";
        public String subtotal = "1000.00";
        public String tax = "80.00";
        public String rate;
        public String total = "1080.00";
        public boolean included;
        public String bank = "1111 2222 0001";
        public String period;
        public List<Line> lines = List.of(line("Steel bracket", "10", "100.00", "1000.00"));

        public ExtractedInvoice build() {
            return new ExtractedInvoice(vendor, taxId, number, date, po, currency, dec(subtotal), dec(tax), dec(rate), dec(total),
                    included, bank, period, lines);
        }
    }

    public static Line line(String description, String quantity, String price, String amount) {
        return new Line(description, dec(quantity), dec(price), dec(amount));
    }

    private static BigDecimal dec(String v) {
        return v == null ? null : new BigDecimal(v);
    }
}
