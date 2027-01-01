package com.invoicedesk.web;

import static com.invoicedesk.Fixtures.CLOCK;
import static com.invoicedesk.Fixtures.sample;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** The whole process over HTTP, with real PDFs, the pattern reader and an in-memory database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiTest {
    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return CLOCK;
        }
    }

    @Autowired MockMvc mvc;

    @BeforeEach
    void reset() throws Exception {
        mvc.perform(post("/api/demo/reset")).andExpect(status().isNoContent());
    }

    private long start(String sample) throws Exception {
        var body = mvc.perform(post("/api/samples/" + sample + "/run")).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String finish(long id) throws Exception {
        for (int i = 0; i < 300; i++) {
            var body = mvc.perform(get("/api/runs/" + id)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            if (!List.of("QUEUED", "RUNNING").contains(JsonPath.<String>read(body, "$.run.status"))) return body;
            Thread.sleep(50);
        }
        throw new AssertionError("Run " + id + " did not finish");
    }

    private String run(String sample) throws Exception {
        return finish(start(sample));
    }

    private static String decision(String body) {
        return JsonPath.read(body, "$.run.status");
    }

    private org.springframework.test.web.servlet.ResultActions review(long id, String fields) throws Exception {
        return mvc.perform(post("/api/runs/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reviewer\":\"Asha\",\"note\":\"Checked by phone\"," + fields + "}"));
    }

    private static long id(String body) {
        return ((Number) JsonPath.read(body, "$.run.id")).longValue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "clean|APPROVED|Every check passed",
        "split-over|NEEDS_REVIEW|over PO-2026-0142 by USD 1,500.00",
        "resend|NEEDS_REVIEW|looks like invoice CC-5521 sent again",
        "recurring|APPROVED|Every check passed",
        "bank-change|NEEDS_REVIEW|different bank account",
        "messy|NEEDS_REVIEW|Missing: invoice number"})
    void everySampleGetsTheExpectedDecisionForTheExpectedReason(String sample, String expected, String reason) throws Exception {
        var body = run(sample);
        assertThat(decision(body)).isEqualTo(expected);
        assertThat(JsonPath.<String>read(body, "$.run.summary")).contains(reason).doesNotContain("reasons.");
        assertThat(JsonPath.<List<String>>read(body, "$.stages[*].status")).hasSize(8).doesNotContain("PENDING", "RUNNING");
    }

    @Test
    void theSameInvoiceTwiceIsRejected() throws Exception {
        run("clean");
        var second = run("clean");
        assertThat(decision(second)).isEqualTo("REJECTED");
        assertThat(JsonPath.<String>read(second, "$.run.summary")).contains("already approved");
    }

    /** Both copies can pass the early checks at the same moment. Only the locked decision can stop the second one. */
    @Test
    void copiesSentAtTheSameTimeAreApprovedOnlyOnce() throws Exception {
        var ids = new ArrayList<Long>();
        for (int i = 0; i < 4; i++) ids.add(start("clean"));
        var results = new ArrayList<String>();
        for (var id : ids) results.add(decision(finish(id)));
        assertThat(results).containsOnlyOnce("APPROVED").doesNotContain("FAILED");
    }

    @Test
    void approvedInvoicesUseUpTheOrder() throws Exception {
        run("clean");
        mvc.perform(get("/api/purchase-orders")).andExpect(jsonPath("$[?(@.poNumber=='PO-2026-0101')].remaining").value(0.0));
    }

    @Test
    void aPersonCanApproveWhatTheyWereShown() throws Exception {
        long id = id(run("bank-change"));
        review(id, "\"action\":\"APPROVE\"").andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("APPROVED"))
                .andExpect(jsonPath("$.run.autoDecision").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.run.reviewedBy").value("Asha"));
        review(id, "\"action\":\"REJECT\"").andExpect(status().isConflict());
    }

    @Test
    void rejectingDoesNotTouchTheOrder() throws Exception {
        review(id(run("split-over")), "\"action\":\"REJECT\"").andExpect(jsonPath("$.run.status").value("REJECTED"));
        mvc.perform(get("/api/purchase-orders")).andExpect(jsonPath("$[?(@.poNumber=='PO-2026-0142')].remaining").value(7500.0));
    }

    @Test
    void approvingNeedsTheMissingInvoiceNumber() throws Exception {
        long id = id(run("messy"));
        review(id, "\"action\":\"APPROVE\"").andExpect(status().isUnprocessableContent());
        review(id, "\"action\":\"APPROVE\",\"invoiceNumber\":\"HP-0725\"").andExpect(jsonPath("$.run.invoiceNumber").value("HP-0725"));
    }

    @Test
    void approvalStopsWhenSomethingChangedSinceTheRun() throws Exception {
        long first = id(run("split-over"));
        long second = id(run("split-over"));
        review(first, "\"action\":\"APPROVE\"").andExpect(status().isOk());
        review(second, "\"action\":\"APPROVE\"").andExpect(status().isConflict());
    }

    @Test
    void choosingAnotherOrderAsksForConfirmation() throws Exception {
        long id = id(run("messy"));
        var choice = "\"action\":\"APPROVE\",\"invoiceNumber\":\"HP-1\",\"poNumber\":\"PO-2026-0155\"";
        review(id, choice).andExpect(status().isConflict()).andExpect(jsonPath("$.canAcknowledge").value(true));
        review(id, choice + ",\"acknowledge\":true").andExpect(status().isOk());
    }

    @Test
    void reviewNeedsANameAndAReason() throws Exception {
        long id = id(run("bank-change"));
        mvc.perform(post("/api/runs/" + id + "/review").contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"APPROVE\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Enter your name. Give a reason."));
    }

    @Test
    void aFileThatIsNotAPdfFailsWithAReason() throws Exception {
        var body = mvc.perform(multipart("/api/runs").file(new MockMultipartFile("file", "../x/notes.pdf", "application/pdf", "hello".getBytes())))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        var run = finish(((Number) JsonPath.read(body, "$.id")).longValue());
        assertThat(decision(run)).isEqualTo("FAILED");
        assertThat(JsonPath.<String>read(run, "$.run.fileName")).isEqualTo("notes.pdf");
        assertThat(JsonPath.<String>read(run, "$.run.summary")).contains("not a PDF");
        assertThat(JsonPath.<String>read(run, "$.stages[1].status")).isEqualTo("SKIPPED");
    }

    @Test
    void uploadKeepsTheOriginalDocument() throws Exception {
        var body = mvc.perform(multipart("/api/runs").file(new MockMultipartFile("file", "a.pdf", "application/pdf", sample("clean"))))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();
        finish(id);
        mvc.perform(get("/api/runs/" + id + "/document")).andExpect(content().bytes(sample("clean")));
    }

    @Test
    void badRequestsAreExplained() throws Exception {
        mvc.perform(multipart("/api/runs")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/runs/999999")).andExpect(status().isNotFound());
        mvc.perform(get("/api/samples/nope/file")).andExpect(status().isNotFound());
        mvc.perform(get("/api/runs?status=WRONG")).andExpect(status().isBadRequest());
    }

    @Test
    void historyCanBeSearchedAndCounted() throws Exception {
        run("clean");
        run("bank-change");
        mvc.perform(get("/api/runs?q=meridian")).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/runs?q=%25")).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/runs?status=APPROVED")).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/dashboard")).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.straightThroughPercent").value(50))
                .andExpect(jsonPath("$.reasons[0].title").value("Bank details"));
    }
}
