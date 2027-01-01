package com.invoicedesk.rules;

import static com.invoicedesk.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.invoicedesk.Fixtures.Invoice;
import com.invoicedesk.domain.Enums.*;
import com.invoicedesk.domain.Vendor;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RulesTest {
    private static Check find(List<Check> checks, String code) {
        return checks.stream().filter(c -> c.code().equals(code)).findFirst().orElseThrow();
    }

    @Nested
    class Document {
        final DocumentRules rules = new DocumentRules(properties(), CLOCK);

        @Test
        void completeInvoicePasses() {
            assertThat(rules.check(new Invoice().build(), null)).allMatch(c -> c.outcome() == Outcome.PASS);
        }

        @Test
        void missingNumberAndDateAreNamed() {
            var i = new Invoice();
            i.number = null;
            i.date = null;
            var check = find(rules.check(i.build(), null), "REQUIRED_FIELDS");
            assertThat(check.outcome()).isEqualTo(Outcome.REVIEW);
            assertThat(check.message()).contains("invoice number", "invoice date");
        }

        @Test
        void missingTotalGoesToReviewInsteadOfCrashing() {
            var i = new Invoice();
            i.total = null;
            i.subtotal = null;
            assertThat(find(rules.check(i.build(), null), "ARITHMETIC").outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void totalThatDoesNotAddUpGoesToReview() {
            var i = new Invoice();
            i.total = "1180.00";
            assertThat(find(rules.check(i.build(), null), "ARITHMETIC").outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void linesThatDoNotAddUpGoToReview() {
            var i = new Invoice();
            i.lines = List.of(line("Steel bracket", "9", "100.00", "900.00"));
            assertThat(find(rules.check(i.build(), null), "ARITHMETIC").message()).contains("line items");
        }

        @Test
        void fiveCentsOfRoundingIsAccepted() {
            var i = new Invoice();
            i.total = "1080.05";
            assertThat(find(rules.check(i.build(), null), "ARITHMETIC").outcome()).isEqualTo(Outcome.PASS);
        }

        @Test
        void negativeTotalIsTreatedAsPossibleCreditNote() {
            var i = new Invoice();
            i.subtotal = null;
            i.tax = null;
            i.total = "-50.00";
            assertThat(find(rules.check(i.build(), null), "ARITHMETIC").message()).contains("credit note");
        }

        @Test
        void includedTaxIsTakenOutBeforeComparing() {
            var i = new Invoice();
            i.subtotal = null;
            i.tax = null;
            i.rate = "8";
            i.included = true;
            i.lines = List.of(line("Bundle", null, null, "1080.00"));
            assertThat(i.build().net()).isEqualByComparingTo("1000.00");
            assertThat(find(rules.check(i.build(), null), "ARITHMETIC").outcome()).isEqualTo(Outcome.PASS);
        }

        @ParameterizedTest
        @CsvSource({"2027-01-02,PASS", "2027-01-03,REVIEW", "2026-01-01,PASS", "2025-12-31,REVIEW"})
        void dateLimits(LocalDate date, Outcome expected) {
            var i = new Invoice();
            i.date = date;
            assertThat(find(rules.check(i.build(), null), "INVOICE_DATE").outcome()).isEqualTo(expected);
        }

        @Test
        void valuesTheAiInventedAreCaught() {
            var text = "Acme INV-100 PO-2026-0001 account 1111 2222 0001 total 1,080.00";
            assertThat(find(rules.check(new Invoice().build(), text), "READ_VERIFIED").outcome()).isEqualTo(Outcome.PASS);
            var i = new Invoice();
            i.number = "INV-999";
            assertThat(find(rules.check(i.build(), text), "READ_VERIFIED").message()).contains("invoice number");
        }
    }

    @Nested
    class Vendors {
        final VendorRules rules = new VendorRules();
        final Vendor acme = vendor(1, "Acme Supplies Inc.");

        @Test
        void matchesByTaxIdAndKnownAccount() {
            var result = rules.check(new Invoice().build(), List.of(acme));
            assertThat(result.vendor()).isSameAs(acme);
            assertThat(result.checks()).allMatch(c -> c.outcome() == Outcome.PASS);
        }

        @Test
        void matchesByNameWhenTaxIdIsMissing() {
            var i = new Invoice();
            i.taxId = null;
            i.vendor = "ACME SUPPLIES, LLC";
            assertThat(rules.check(i.build(), List.of(acme)).vendor()).isSameAs(acme);
        }

        @Test
        void unknownVendorGoesToReview() {
            var i = new Invoice();
            i.taxId = "99-9999999";
            i.vendor = "Totally Different";
            var result = rules.check(i.build(), List.of(acme));
            assertThat(result.vendor()).isNull();
            assertThat(result.checks().getFirst().outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void blockedVendorIsRejected() {
            acme.setStatus(VendorStatus.BLOCKED);
            assertThat(rules.check(new Invoice().build(), List.of(acme)).checks().getFirst().outcome()).isEqualTo(Outcome.REJECT);
        }

        @Test
        void rightTaxIdWithAnotherNameGoesToReview() {
            var i = new Invoice();
            i.vendor = "Zenith Holdings";
            assertThat(find(rules.check(i.build(), List.of(acme)).checks(), "VENDOR_KNOWN").outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void changedBankAccountGoesToReviewAndIsMasked() {
            var i = new Invoice();
            i.bank = "9999 8888 7777";
            var check = find(rules.check(i.build(), List.of(acme)).checks(), "BANK_DETAILS");
            assertThat(check.outcome()).isEqualTo(Outcome.REVIEW);
            assertThat(check.actual()).isEqualTo("ending 7777");
        }

        @Test
        void accountFormattingDoesNotMatter() {
            var i = new Invoice();
            i.bank = "1111-2222-0001";
            assertThat(find(rules.check(i.build(), List.of(acme)).checks(), "BANK_DETAILS").outcome()).isEqualTo(Outcome.PASS);
        }
    }

    @Nested
    class Orders {
        final PoRules rules = new PoRules(properties());
        final Vendor acme = vendor(1, "Acme");
        final PoBalance brackets = order(1, acme, "PO-2026-0001", "1000.00", "0", poLine("Steel bracket", "10", "100.00"));
        final PoBalance paint = order(2, acme, "PO-2026-0002", "5000.00", "0", poLine("Wall paint", "50", "100.00"));

        @Test
        void findsTheNamedOrder() {
            var i = new Invoice();
            i.po = "po 2026 0001";
            var result = rules.check(i.build(), acme, List.of(brackets, paint));
            assertThat(result.match()).isSameAs(brackets);
            assertThat(result.inferred()).isFalse();
        }

        @Test
        void infersAClearMatchButNeverApprovesIt() {
            var i = new Invoice();
            i.po = null;
            var result = rules.check(i.build(), acme, List.of(brackets, paint));
            assertThat(result.match()).isSameAs(brackets);
            assertThat(result.inferred()).isTrue();
            assertThat(result.checks().getFirst().outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void twoEqualCandidatesMeansNoGuess() {
            var twin = order(3, acme, "PO-2026-0003", "1000.00", "0", poLine("Steel bracket", "10", "100.00"));
            var i = new Invoice();
            i.po = null;
            var result = rules.check(i.build(), acme, List.of(brackets, twin));
            assertThat(result.match()).isNull();
            assertThat(result.checks().getFirst().message()).contains("PO-2026-0001", "PO-2026-0003");
        }

        @Test
        void unknownNumberFallsBackToEvidence() {
            var i = new Invoice();
            i.po = "PO-2026-9999";
            var result = rules.check(i.build(), acme, List.of(brackets, paint));
            assertThat(result.inferred()).isTrue();
            assertThat(result.checks().getFirst().message()).contains("does not exist");
        }

        @Test
        void anotherVendorsOrderIsNotUsed() {
            var theirs = order(4, vendor(2, "Other"), "PO-2026-0001", "1000.00", "0");
            var result = rules.check(new Invoice().build(), acme, List.of(theirs));
            assertThat(result.match()).isNull();
            assertThat(result.checks().getFirst().message()).contains("different vendor");
        }

        @Test
        void closedOrderAndWrongCurrencyGoToReview() {
            brackets.po().setStatus(PoStatus.CLOSED);
            var i = new Invoice();
            i.currency = "EUR";
            assertThat(rules.check(i.build(), acme, List.of(brackets)).checks()).hasSize(2).allMatch(Check::stopsApproval);
        }
    }

    @Nested
    class Duplicates {
        final DuplicateRules rules = new DuplicateRules(properties());

        @Test
        void sameNumberWrittenDifferentlyIsRejected() {
            var result = rules.check(new Invoice().build(), "h", List.of(posted("inv 0100", "1000.00", "1080.00", "2026-12-10", null, "x")));
            assertThat(result.outcome()).isEqualTo(Outcome.REJECT);
        }

        @Test
        void sameFileIsRejected() {
            var p = posted("OTHER-1", "5.00", "5.00", "2026-12-10", null, "x");
            p.setFileHash("h");
            assertThat(rules.check(new Invoice().build(), "h", List.of(p)).outcome()).isEqualTo(Outcome.REJECT);
        }

        @Test
        void sameNumberWithAnotherTotalMayBeACorrection() {
            var result = rules.check(new Invoice().build(), "h", List.of(posted("INV-100", "900.00", "972.00", "2026-12-10", null, "x")));
            assertThat(result.outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void newNumberForTheSamePeriodIsAResend() {
            var i = new Invoice();
            i.period = "2026-11";
            var result = rules.check(i.build(), "h", List.of(posted("INV-90", "1000.00", "1080.00", "2026-12-01", "2026-11", "x")));
            assertThat(result.outcome()).isEqualTo(Outcome.REVIEW);
            assertThat(result.message()).contains("INV-90");
        }

        @Test
        void newPeriodIsAGenuineRepeat() {
            var i = new Invoice();
            i.period = "2026-12";
            var result = rules.check(i.build(), "h", List.of(posted("INV-90", "1000.00", "1080.00", "2026-12-01", "2026-11", "Steel bracket")));
            assertThat(result.outcome()).isEqualTo(Outcome.PASS);
            assertThat(result.message()).contains("regular repeat");
        }

        @Test
        void aResendIsFoundEvenWhenOtherMonthsAlsoMatch() {
            var i = new Invoice();
            i.period = "2026-11";
            assertThat(rules.check(i.build(), "h", List.of(
                    posted("INV-80", "1000.00", "1080.00", "2026-11-01", "2026-10", "x"),
                    posted("INV-90", "1000.00", "1080.00", "2026-12-01", "2026-11", "x"))).outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void withoutAPeriodTheItemsDecide() {
            var same = posted("INV-90", "1000.00", "1080.00", "2026-12-01", null, "Steel brackets");
            var other = posted("INV-90", "1000.00", "1080.00", "2026-12-01", null, "Wall paint");
            assertThat(rules.check(new Invoice().build(), "h", List.of(same)).outcome()).isEqualTo(Outcome.REVIEW);
            assertThat(rules.check(new Invoice().build(), "h", List.of(other)).outcome()).isEqualTo(Outcome.PASS);
        }

        @Test
        void oldMatchesAreIgnored() {
            assertThat(rules.check(new Invoice().build(), "h", List.of(
                    posted("INV-90", "1000.00", "1080.00", "2026-05-01", null, "Steel bracket"))).outcome()).isEqualTo(Outcome.PASS);
        }
    }

    @Nested
    class Amounts {
        final AmountRules rules = new AmountRules(properties());
        final Vendor acme = vendor(1, "Acme");

        /** Tolerance is the smaller of 2% and 100: 19.62 on a 981 order, 100.00 on a 30,000 order. */
        @ParameterizedTest
        @CsvSource({
            "1000.00,0,PASS", "2000.00,0,PASS", "981.00,0,NOTE", "980.00,0,REVIEW",
            "30000.00,29000.00,PASS", "30000.00,29100.00,NOTE", "30000.00,29100.01,REVIEW"})
        void balanceLimits(String amount, String invoiced, Outcome expected) {
            var checks = rules.check(new Invoice().build(), order(1, acme, "PO-1", amount, invoiced));
            assertThat(find(checks, "PO_BALANCE").outcome()).isEqualTo(expected);
        }

        @Test
        void overrunExplainsEarlierInvoices() {
            var check = find(rules.check(new Invoice().build(), order(1, acme, "PO-1", "30000.00", "29500.00")), "PO_BALANCE");
            assertThat(check.message()).contains("over PO-1 by USD 500.00", "already used USD 29,500.00 of USD 30,000.00");
        }

        @Test
        void priceAboveTheAgreedOneGoesToReview() {
            var po = order(1, acme, "PO-1", "5000.00", "0", poLine("Steel bracket", "50", "90.00"));
            assertThat(find(rules.check(new Invoice().build(), po), "UNIT_PRICE").outcome()).isEqualTo(Outcome.REVIEW);
        }

        @Test
        void anItemThatWasNotOrderedIsNoted() {
            var po = order(1, acme, "PO-1", "5000.00", "0", poLine("Wall paint", "50", "90.00"));
            var check = find(rules.check(new Invoice().build(), po), "UNIT_PRICE");
            assertThat(check.outcome()).isEqualTo(Outcome.NOTE);
            assertThat(check.message()).contains("Steel bracket");
        }

        @Test
        void bundledInvoiceHasNoPriceCheck() {
            var i = new Invoice();
            i.lines = List.of(line("Everything", null, null, "1000.00"));
            var po = order(1, acme, "PO-1", "5000.00", "0", poLine("Steel bracket", "50", "90.00"));
            assertThat(rules.check(i.build(), po)).extracting(Check::code).containsExactly("PO_BALANCE");
        }

        @Test
        void noOrderGoesToReview() {
            assertThat(rules.check(new Invoice().build(), null).getFirst().outcome()).isEqualTo(Outcome.REVIEW);
        }
    }

    @Nested
    class Deciding {
        private Check c(Outcome o) {
            return Check.of(o, "C", "T", o.name());
        }

        @Test
        void worstOutcomeWins() {
            assertThat(Decision.from(List.of(c(Outcome.PASS))).status()).isEqualTo(RunStatus.APPROVED);
            assertThat(Decision.from(List.of(c(Outcome.PASS), c(Outcome.NOTE))).status()).isEqualTo(RunStatus.APPROVED);
            assertThat(Decision.from(List.of(c(Outcome.NOTE), c(Outcome.REVIEW))).status()).isEqualTo(RunStatus.NEEDS_REVIEW);
            assertThat(Decision.from(List.of(c(Outcome.REVIEW), c(Outcome.REJECT))).status()).isEqualTo(RunStatus.REJECTED);
        }

        @Test
        void nothingCheckedIsNeverAnApproval() {
            assertThat(Decision.from(List.of()).status()).isEqualTo(RunStatus.NEEDS_REVIEW);
        }
    }

    @ParameterizedTest
    @CsvSource({"INV-0042,INV42", "inv 42,INV42", "0042,42", "INV-420,INV420", "INV-1002,INV1002"})
    void numberKeys(String raw, String key) {
        assertThat(Text.numberKey(raw)).isEqualTo(key);
    }
}
