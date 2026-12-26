package com.gettogether.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** @param quotaPause how long a provider that ran out of quota is skipped */
@ConfigurationProperties("app.ai")
record AiProperties(
        @DefaultValue("PT1H") Duration quotaPause,
        @DefaultValue Gemini gemini,
        @DefaultValue Ollama ollama) {

    record Gemini(
            String apiKey,
            String baseUrl,
            String model,
            @DefaultValue("PT60S") Duration timeout) {

        boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    record Ollama(
            @DefaultValue("false") boolean enabled,
            String baseUrl,
            String model,
            @DefaultValue("PT10M") Duration timeout) {
    }
}
