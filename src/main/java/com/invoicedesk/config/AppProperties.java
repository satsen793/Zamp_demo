package com.invoicedesk.config;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Every tunable in one place, so a policy change is a config change. */
@ConfigurationProperties("app")
public record AppProperties(
        @DefaultValue("") String accessCode,
        @DefaultValue Pipeline pipeline,
        @DefaultValue Policy policy,
        @DefaultValue Ai ai,
        @DefaultValue Ocr ocr) {

    /** stagePause only slows the live view down so people can follow it; it is never counted in timings. */
    public record Pipeline(@DefaultValue("0ms") Duration stagePause, @DefaultValue("5") int maxPages) {}

    public record Policy(
            @DefaultValue("2.0") BigDecimal tolerancePercent,
            @DefaultValue("100.00") BigDecimal toleranceCap,
            @DefaultValue("0.05") BigDecimal roundingAllowance,
            @DefaultValue("90") int duplicateWindowDays,
            @DefaultValue("365") int maxInvoiceAgeDays,
            @DefaultValue("70") int inferMinScore,
            @DefaultValue("20") int inferMinLead) {}

    /** Any host that speaks the OpenAI chat-completions format: Groq, OpenRouter, Ollama, vLLM. */
    public record Ai(
            @DefaultValue("https://api.groq.com/openai/v1") String baseUrl,
            @DefaultValue("qwen/qwen3.8-27b") String model,
            @DefaultValue("") String apiKey,
            @DefaultValue("none") String reasoningEffort,
            @DefaultValue("json_schema") String responseFormat,
            @DefaultValue("45s") Duration timeout,
            @DefaultValue("80") int dailyLimit) {
        public boolean enabled() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record Ocr(@DefaultValue("tesseract") String command, @DefaultValue("60s") Duration timeout) {}
}
