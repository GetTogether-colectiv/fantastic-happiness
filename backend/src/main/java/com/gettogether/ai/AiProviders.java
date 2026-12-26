package com.gettogether.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Asks the models in order until one answers, leaving alone for a while those that ran out of quota. */
public class AiProviders {

    private static final Logger log = LoggerFactory.getLogger(AiProviders.class);

    private final List<AiProvider> providers;
    private final Duration quotaPause;
    private final Map<String, Instant> pausedUntil = new ConcurrentHashMap<>();

    public AiProviders(List<AiProvider> providers, Duration quotaPause) {
        this.providers = List.copyOf(providers);
        this.quotaPause = quotaPause;
    }

    public boolean isEmpty() {
        return providers.isEmpty();
    }

    /**
     * The first answer any provider gives. A request that throws moves on to the next provider.
     *
     * @param task what is being asked, for the log
     */
    public <T> T firstAnswer(String task, Function<AiProvider, T> request) {
        for (AiProvider provider : providers) {
            if (isPaused(provider)) {
                continue;
            }
            try {
                return request.apply(provider);
            } catch (RuntimeException exception) {
                if (isQuotaExhausted(exception)) {
                    pausedUntil.put(provider.name(), Instant.now().plus(quotaPause));
                    log.warn("{} is out of quota, skipping it for {}: {}", provider.name(), quotaPause,
                            describe(exception));
                } else {
                    log.warn("{} could not {}: {}", provider.name(), task, describe(exception));
                }
                log.debug("Stack trace of the {} failure", provider.name(), exception);
            }
        }
        throw new AiUnavailableException();
    }

    private boolean isPaused(AiProvider provider) {
        Instant until = pausedUntil.get(provider.name());
        return until != null && until.isAfter(Instant.now());
    }

    /** The provider's real error is usually a few causes down, behind a generic "Failed to generate content". */
    private static String describe(Throwable exception) {
        List<String> messages = new ArrayList<>();
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            String message = cause.getClass().getSimpleName() + ": " + cause.getMessage();
            if (messages.isEmpty() || !messages.getLast().equals(message)) {
                messages.add(message);
            }
        }
        return String.join(" <- ", messages);
    }

    private static boolean isQuotaExhausted(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            String message = String.valueOf(cause.getMessage()).toLowerCase();
            if (message.contains("429") || message.contains("resource_exhausted") || message.contains("quota")) {
                return true;
            }
        }
        return false;
    }
}
