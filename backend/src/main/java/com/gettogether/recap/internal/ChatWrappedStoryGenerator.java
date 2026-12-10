package com.gettogether.recap.internal;

import com.gettogether.shared.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Asks the providers one after the other. A provider that runs out of quota is skipped for a while, so the next
 * requests go straight to the fallback instead of failing first.
 */
class ChatWrappedStoryGenerator implements WrappedStoryGenerator {

    private static final Logger log = LoggerFactory.getLogger(ChatWrappedStoryGenerator.class);
    private static final String UNAVAILABLE_MESSAGE = "AI Wrapped could not be generated right now, try again later";
    private static final int MAX_ATTEMPTS_PER_PROVIDER = 2;

    private final List<Provider> providers;
    private final Duration quotaPause;
    private final Map<String, Instant> pausedUntil = new ConcurrentHashMap<>();

    ChatWrappedStoryGenerator(List<Provider> providers, Duration quotaPause) {
        this.providers = providers;
        this.quotaPause = quotaPause;
    }

    record Provider(String name, ChatClient client) {
    }

    @Override
    public GeneratedStory generate(WrappedPrompt prompt, WrappedValidator validator) {
        for (Provider provider : providers) {
            if (isPaused(provider)) {
                continue;
            }
            try {
                return new GeneratedStory(askUntilValid(provider, prompt, validator), provider.name());
            } catch (RuntimeException exception) {
                if (isQuotaExhausted(exception)) {
                    pausedUntil.put(provider.name(), Instant.now().plus(quotaPause));
                    log.warn("{} is out of quota, skipping it for {}: {}", provider.name(), quotaPause,
                            describe(exception));
                } else {
                    log.warn("{} could not generate a wrapped: {}", provider.name(), describe(exception));
                }
                log.debug("Stack trace of the {} failure", provider.name(), exception);
            }
        }
        throw new ServiceUnavailableException(UNAVAILABLE_MESSAGE);
    }

    private WrappedStory askUntilValid(Provider provider, WrappedPrompt prompt, WrappedValidator validator) {
        String feedback = "";
        List<String> problems = List.of();
        for (int attempt = 0; attempt < MAX_ATTEMPTS_PER_PROVIDER; attempt++) {
            WrappedStory story = provider.client().prompt()
                    .system(prompt.system())
                    .user(prompt.user() + feedback)
                    .call()
                    .entity(WrappedStory.class, spec -> spec.validateSchema());
            problems = validator.problems(story);
            if (problems.isEmpty()) {
                return story;
            }
            feedback = "\n\nYour previous answer was rejected: " + String.join("; ", problems)
                    + ". Answer again and fix these problems.";
        }
        throw new IllegalStateException("The answer kept breaking the rules: " + problems);
    }

    private boolean isPaused(Provider provider) {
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
