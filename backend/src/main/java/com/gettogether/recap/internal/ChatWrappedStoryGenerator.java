package com.gettogether.recap.internal;

import com.gettogether.ai.AiProvider;
import com.gettogether.ai.AiProviders;
import com.gettogether.ai.AiUnavailableException;
import com.gettogether.shared.ServiceUnavailableException;

import java.util.List;

class ChatWrappedStoryGenerator implements WrappedStoryGenerator {

    private static final String UNAVAILABLE_MESSAGE = "AI Wrapped could not be generated right now, try again later";
    private static final int MAX_ATTEMPTS_PER_PROVIDER = 2;

    private final AiProviders providers;

    ChatWrappedStoryGenerator(AiProviders providers) {
        this.providers = providers;
    }

    @Override
    public GeneratedStory generate(WrappedPrompt prompt, WrappedValidator validator) {
        try {
            return providers.firstAnswer("generate a wrapped",
                    provider -> new GeneratedStory(askUntilValid(provider, prompt, validator), provider.name()));
        } catch (AiUnavailableException exception) {
            throw new ServiceUnavailableException(UNAVAILABLE_MESSAGE);
        }
    }

    private WrappedStory askUntilValid(AiProvider provider, WrappedPrompt prompt, WrappedValidator validator) {
        String feedback = "";
        List<String> problems = List.of();
        for (int attempt = 0; attempt < MAX_ATTEMPTS_PER_PROVIDER; attempt++) {
            WrappedStory story = provider.creative().prompt()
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
}
