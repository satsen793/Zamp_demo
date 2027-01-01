package com.invoicedesk.extract;

import static com.invoicedesk.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class ReadersTest {
    private static PdfDocument pdf(String sample) {
        return PdfDocument.open(sample(sample), 5);
    }

    @Nested
    class Patterns {
        final RulesInvoiceReader reader = new RulesInvoiceReader();

        @Test
        void readsAnItemisedInvoice() {
            var i = reader.read(pdf("clean").text());
            assertThat(i.vendorName()).isEqualTo("Northgate Office Supplies");
            assertThat(i.vendorTaxId()).isEqualTo("84-2917365");
            assertThat(i.invoiceNumber()).isEqualTo("NGS-20881");
            assertThat(i.invoiceDate()).isEqualTo(LocalDate.parse("2026-12-08"));
            assertThat(i.poNumber()).isEqualTo("PO-2026-0101");
            assertThat(i.currency()).isEqualTo("USD");
            assertThat(i.subtotal()).isEqualByComparingTo("4250");
            assertThat(i.taxAmount()).isEqualByComparingTo("340");
            assertThat(i.total()).isEqualByComparingTo("4590");
            assertThat(i.bankAccount()).isEqualTo("4410 8827 1093");
            assertThat(i.lines()).hasSize(2);
            assertThat(i.lines().getFirst().unitPrice()).isEqualByComparingTo("245");
        }

        @Test
        void readsABundledInvoiceWithTaxInsideAndReportsTheMissingNumber() {
            var i = reader.read(pdf("messy").text());
            assertThat(i.invoiceNumber()).isNull();
            assertThat(i.poNumber()).isEqualTo("PO-2026-0160");
            assertThat(i.taxIncluded()).isTrue();
            assertThat(i.total()).isEqualByComparingTo("3942");
            assertThat(i.net()).isEqualByComparingTo("3650");
            assertThat(i.lines()).hasSize(1);
        }

        @Test
        void readsTheServicePeriod() {
            assertThat(reader.read(pdf("resend").text()).servicePeriod()).isEqualTo("2026-11");
            assertThat(reader.read(pdf("recurring").text()).servicePeriod()).isEqualTo("2026-12");
        }

        @Test
        void emptyTextGivesAnEmptyInvoice() {
            var i = reader.read("");
            assertThat(i.total()).isNull();
            assertThat(i.lines()).isEmpty();
        }

        @Test
        void readsAScanWithOcr() {
            assumeTrue(installed("tesseract"), "tesseract is not installed here");
            var scan = pdf("scan-no-po");
            assertThat(scan.scanned()).isTrue();
            var i = reader.read(new OcrService(properties()).read(scan));
            assertThat(i.invoiceNumber()).isEqualTo("HP-0719");
            assertThat(i.poNumber()).isNull();
            assertThat(i.total()).isEqualByComparingTo("3434.40");
            assertThat(i.lines()).hasSize(2);
        }

        private boolean installed(String command) {
            try {
                return new ProcessBuilder(command, "--version").redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() == 0;
            } catch (Exception e) {
                return false;
            }
        }
    }

    /** The AI host is replaced by a local server, so these tests cost nothing and never touch the network. */
    @Nested
    class Ai {
        HttpServer server;
        final List<String> requests = new ArrayList<>();
        final Deque<Map.Entry<Integer, String>> replies = new ArrayDeque<>();

        @BeforeEach
        void start() throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/chat/completions", exchange -> {
                requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                var reply = replies.size() > 1 ? replies.poll() : replies.peek();
                var body = reply.getValue().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(reply.getKey(), body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
        }

        @AfterEach
        void stop() {
            server.stop(0);
        }

        private AiInvoiceReader reader() {
            return new AiInvoiceReader(properties(Map.of("app.ai.api-key", "test-key",
                    "app.ai.base-url", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1")), new JsonMapper());
        }

        private void reply(int status, String content, String finish) {
            replies.add(Map.entry(status, new JsonMapper().writeValueAsString(Map.of("choices",
                    List.of(Map.of("finish_reason", finish, "message", Map.of("content", content)))))));
        }

        private static final String ANSWER = """
                {"vendorName":"Acme","vendorTaxId":null,"invoiceNumber":"A-1","invoiceDate":"2026-12-10","poNumber":"null",
                "currency":"USD","subtotal":"1,000.00","taxAmount":"80.00","taxRatePercent":null,"total":"$1080.00",
                "taxIncluded":false,"bankAccount":null,"servicePeriod":"2026-12",
                "lines":[{"description":"Bracket","quantity":"10","unitPrice":"100.00","amount":"1000.00"}]}""";

        @Test
        void sendsTextForReadablePdfsAndParsesTheAnswer() {
            reply(200, ANSWER, "stop");
            var i = reader().read(pdf("clean"));
            assertThat(i.invoiceNumber()).isEqualTo("A-1");
            assertThat(i.poNumber()).isNull();
            assertThat(i.total()).isEqualByComparingTo("1080");
            assertThat(i.servicePeriod()).isEqualTo("2026-12");
            assertThat(i.lines()).hasSize(1);
            assertThat(requests.getFirst()).contains("NGS-20881", "qwen/qwen3.8-27b", "json_schema").doesNotContain("image_url");
        }

        @Test
        void sendsAnImageForScans() {
            reply(200, ANSWER, "stop");
            reader().read(pdf("scan-no-po"));
            assertThat(requests.getFirst()).contains("data:image/jpeg;base64,");
        }

        @Test
        void toleratesThinkingAndCodeFences() {
            reply(200, "<think>hmm {</think>```json\n" + ANSWER + "\n```", "stop");
            assertThat(reader().read(pdf("clean")).invoiceNumber()).isEqualTo("A-1");
        }

        @Test
        void retriesOnceWhenTheHostIsBusy() {
            reply(429, "", "stop");
            reply(200, ANSWER, "stop");
            assertThat(reader().read(pdf("clean")).invoiceNumber()).isEqualTo("A-1");
            assertThat(requests).hasSize(2);
        }

        @Test
        void aWrongKeyFailsAtOnce() {
            reply(401, "", "stop");
            assertThatThrownBy(() -> reader().read(pdf("clean"))).isInstanceOf(AiUnavailableException.class).hasMessageContaining("401");
            assertThat(requests).hasSize(1);
        }

        @Test
        void aCutOffAnswerIsNotTrusted() {
            reply(200, ANSWER, "length");
            assertThatThrownBy(() -> reader().read(pdf("clean"))).hasMessageContaining("cut off");
        }

        @Test
        void nonsenseIsNotTrusted() {
            reply(200, "I could not read it", "stop");
            assertThatThrownBy(() -> reader().read(pdf("clean"))).isInstanceOf(AiUnavailableException.class);
        }
    }

    @Nested
    class Documents {
        @Test
        void refusesFilesThatAreNotPdfs() {
            assertThatThrownBy(() -> PdfDocument.open("hello world".getBytes(), 5)).hasMessageContaining("not a PDF");
            assertThatThrownBy(() -> PdfDocument.open(new byte[0], 5)).hasMessageContaining("not a PDF");
            assertThatThrownBy(() -> PdfDocument.open("%PDF-1.7 broken".getBytes(), 5)).isInstanceOf(UnreadableDocumentException.class);
        }
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", delimiter = '|', value = {
        "2026-12-08|2026-12-08", "14 Dec 2026|2026-12-14", "Dec 19, 2026|2026-12-19", "December 12, 2026|2026-12-12",
        "12/8/2026|2026-12-08", "soon|-", "2026-13-45|-"})
    void dates(String raw, LocalDate expected) {
        assertThat(Parse.date(raw)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", delimiter = '|', value = {
        "November 2026|2026-11", "2026-11|2026-11", "Hosting, Nov 2026|2026-11", "Nov 2026 to Dec 2026|-", "last month|-"})
    void periods(String raw, String expected) {
        assertThat(Parse.period(raw)).isEqualTo(expected);
    }
}
