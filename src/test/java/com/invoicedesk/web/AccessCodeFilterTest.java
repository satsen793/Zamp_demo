package com.invoicedesk.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicedesk.Fixtures;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.*;

class AccessCodeFilterTest {
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"GET,-,200", "POST,-,401", "POST,wrong,401", "POST,secret,200", "DELETE,-,401"})
    void writingNeedsTheCode(String method, String given, int expected) throws Exception {
        var request = new MockHttpServletRequest(method, "/api/runs");
        if (given != null) request.addHeader("X-Access-Code", given);
        var response = new MockHttpServletResponse();
        new AccessCodeFilter(Fixtures.properties(Map.of("app.access-code", "secret"))).doFilter(request, response, new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(expected);
    }
}
