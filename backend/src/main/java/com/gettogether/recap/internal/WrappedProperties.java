package com.gettogether.recap.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * @param cacheTtl        how long a generated wrapped is served again without calling a model
 * @param refreshCooldown the minimum time between two regenerations by the same user
 * @param quotaPause      how long a provider that ran out of quota is skipped
 */
@ConfigurationProperties("app.wrapped")
record WrappedProperties(
        @DefaultValue("PT30M") Duration cacheTtl,
        @DefaultValue("PT1M") Duration refreshCooldown,
        @DefaultValue("PT1H") Duration quotaPause,
        @DefaultValue Gemini gemini,
        @DefaultValue Ollama ollama) {

    record Gemini(
            String apiKey,
            @DefaultValue("gemini-3.5-flash") String model,
            @DefaultValue("PT60S") Duration timeout) {

        boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    record Ollama(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("http://localhost:11434") String baseUrl,
            @DefaultValue("llama3.1:8b") String model,
            @DefaultValue("PT10M") Duration timeout) {
    }
}
