package com.invoicedesk.demo;

import com.invoicedesk.domain.*;
import com.invoicedesk.domain.Enums.*;
import com.invoicedesk.rules.Text;
import com.invoicedesk.web.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** The made-up procurement system: approved vendors, purchase orders, and three invoices already paid. */
@Component
public class DemoData implements ApplicationRunner {
    private final VendorRepository vendors;
    private final PurchaseOrderRepository orders;
    private final PostedInvoiceRepository ledger;
    private final InvoiceRunRepository runs;
    private final RunDocumentRepository documents;
    private final RunStageRepository stages;
    private final RunCheckRepository checks;
    private final AuditEventRepository audit;
    private final TransactionTemplate transaction;

    public DemoData(VendorRepository vendors, PurchaseOrderRepository orders, PostedInvoiceRepository ledger,
                    InvoiceRunRepository runs, RunDocumentRepository documents, RunStageRepository stages,
                    RunCheckRepository checks, AuditEventRepository audit, TransactionTemplate transaction) {
        this.vendors = vendors;
        this.orders = orders;
        this.ledger = ledger;
        this.runs = runs;
        this.documents = documents;
        this.stages = stages;
        this.checks = checks;
        this.audit = audit;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        transaction.executeWithoutResult(t -> {
            if (vendors.count() == 0) seed();
        });
    }

    /** Back to the starting point, so a demo can be rehearsed any number of times. */
    public void reset() {
        transaction.executeWithoutResult(t -> {
            if (!runs.findByStatusIn(List.of(RunStatus.QUEUED, RunStatus.RUNNING)).isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "An invoice is still being processed. Try again in a few seconds.");
            }
            ledger.deleteAllInBatch();
            audit.deleteAllInBatch();
            checks.deleteAllInBatch();
            stages.deleteAllInBatch();
            documents.deleteAllInBatch();
            runs.deleteAllInBatch();
            orders.deleteAll();
            orders.flush();
            vendors.deleteAllInBatch();
            seed();
        });
    }

    private void seed() {
        var northgate = vendor("V-1001", "Northgate Office Supplies", "84-2917365", "4410 8827 1093", VendorStatus.APPROVED);
        var brightline = vendor("V-1002", "Brightline Facilities Group", "36-7719204", "7702 1145 8830", VendorStatus.APPROVED);
        var cobalt = vendor("V-1003", "Cobalt Cloud Hosting", "47-3381562", "9921 0047 3316", VendorStatus.APPROVED);
        var harbor = vendor("V-1004", "Harbor Print and Signage", "59-6620418", "3308 5521 7740", VendorStatus.APPROVED);
        var meridian = vendor("V-1005", "Meridian Freight Logistics", "22-9054871", "6150 3392 8804", VendorStatus.APPROVED);
        vendor("V-1006", "Apex Trade Partners", "71-4408823", "1184 9906 2275", VendorStatus.BLOCKED);

        order("PO-2026-0101", northgate, "Office chairs and desks", "4250.00", "2026-11-02",
                line("Ergonomic office chair", "10", "245.00"), line("Height adjustable desk", "4", "450.00"));
        var refit = order("PO-2026-0142", brightline, "Third floor refit, billed in stages", "30000.00", "2026-09-14",
                line("Electrical works", "1", "12000.00"), line("Partition walls and painting", "1", "10500.00"), line("Flooring and finishing", "1", "7500.00"));
        var hosting = order("PO-2026-0077", cobalt, "Managed cloud hosting, 12 months", "57600.00", "2026-06-20",
                line("Managed cloud hosting monthly fee", "12", "4800.00"));
        order("PO-2026-0155", harbor, "Trade show banners and stands", "3180.00", "2026-11-18",
                line("Retractable trade show banner", "12", "185.00"), line("Display stand", "4", "240.00"));
        order("PO-2026-0160", harbor, "Lobby signage", "3650.00", "2026-11-25",
                line("Illuminated lobby sign", "1", "2900.00"), line("Sign installation", "1", "750.00"));
        order("PO-2026-0163", meridian, "December freight, Chicago to Dallas", "8600.00", "2026-11-28",
                line("Full truckload freight Chicago to Dallas", "4", "2150.00"));

        paid(brightline, refit, "BFG-3307", "2026-10-09", null, "12000.00", "12960.00", "Electrical works");
        paid(brightline, refit, "BFG-3341", "2026-11-13", null, "10500.00", "11340.00", "Partition walls and painting");
        paid(cobalt, hosting, "CC-5521", "2026-12-01", "2026-11", "4800.00", "5184.00", "Managed cloud hosting, November 2026");
    }

    private Vendor vendor(String code, String name, String taxId, String account, VendorStatus status) {
        var v = new Vendor();
        v.setCode(code);
        v.setName(name);
        v.setTaxId(taxId);
        v.setBankAccount(account);
        v.setStatus(status);
        return vendors.save(v);
    }

    private PurchaseOrder order(String number, Vendor vendor, String description, String amount, String issued, PoLine... lines) {
        var po = new PurchaseOrder();
        po.setPoNumber(number);
        po.setVendor(vendor);
        po.setDescription(description);
        po.setCurrency("USD");
        po.setAmount(new BigDecimal(amount));
        po.setIssuedOn(LocalDate.parse(issued));
        po.setStatus(PoStatus.OPEN);
        po.getLines().addAll(List.of(lines));
        return orders.save(po);
    }

    private static PoLine line(String description, String quantity, String price) {
        return new PoLine(description, new BigDecimal(quantity), new BigDecimal(price));
    }

    private void paid(Vendor vendor, PurchaseOrder po, String number, String date, String period, String net, String total, String lines) {
        var i = new PostedInvoice();
        i.setVendorId(vendor.getId());
        i.setPurchaseOrderId(po.getId());
        i.setInvoiceNumber(number);
        i.setNumberKey(Text.numberKey(number));
        i.setInvoiceDate(LocalDate.parse(date));
        i.setServicePeriod(period);
        i.setCurrency("USD");
        i.setNetAmount(new BigDecimal(net));
        i.setTotalAmount(new BigDecimal(total));
        i.setLineText(lines);
        ledger.save(i);
    }
}
