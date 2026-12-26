package com.gettogether.recap.internal;

import com.gettogether.shared.ServiceUnavailableException;
import com.gettogether.ai.AiProvider;
import com.gettogether.ai.AiProviders;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatWrappedStoryGeneratorTests {

    private static final String VALID = json("You were brave", 1);
    private static final WrappedPrompt PROMPT = new WrappedPrompt("system", "user", Set.of(1L), "data-1");
    private static final WrappedValidator VALIDATOR = new WrappedValidator(Set.of(1L), "data-1");

    @Test
    void returnsTheStoryOfTheFirstProvider() {
        Fake gemini = new Fake(call -> VALID);

        WrappedStoryGenerator.GeneratedStory generated = generator(gemini.provider("gemini")).generate(PROMPT, VALIDATOR);

        assertThat(generated.provider()).isEqualTo("gemini");
        assertThat(generated.story().headline()).isEqualTo("Headline");
        assertThat(gemini.calls.get()).isEqualTo(1);
    }

    @Test
    void asksAgainWhenTheAnswerIsNotTheRequestedJson() {
        Fake gemini = new Fake(call -> call == 0 ? "Sure! Here is your wrapped." : VALID);

        WrappedStoryGenerator.GeneratedStory generated = generator(gemini.provider("gemini")).generate(PROMPT, VALIDATOR);

        assertThat(generated.story().pages()).hasSize(3);
        assertThat(gemini.calls.get()).isEqualTo(2);
        assertThat(gemini.userMessages.get(1)).contains("Output JSON validation failed");
    }

    @Test
    void asksAgainWithTheProblemsWhenTheAnswerBreaksTheRules() {
        Fake gemini = new Fake(call -> call == 0 ? json("See https://evil.example", 99) : VALID);

        generator(gemini.provider("gemini")).generate(PROMPT, VALIDATOR);

        assertThat(gemini.calls.get()).isEqualTo(2);
        assertThat(gemini.userMessages.get(1)).contains("Your previous answer was rejected",
                "eventIds must only contain ids that appear in the data");
    }

    @Test
    void fallsBackToTheNextProviderAndSkipsAProviderThatRanOutOfQuota() {
        Fake gemini = new Fake(call -> {
            throw new IllegalStateException("429 RESOURCE_EXHAUSTED: quota exceeded");
        });
        Fake ollama = new Fake(call -> VALID);
        ChatWrappedStoryGenerator generator = generator(gemini.provider("gemini"), ollama.provider("ollama"));

        assertThat(generator.generate(PROMPT, VALIDATOR).provider()).isEqualTo("ollama");
        assertThat(generator.generate(PROMPT, VALIDATOR).provider()).isEqualTo("ollama");

        assertThat(gemini.calls.get()).isEqualTo(1);
        assertThat(ollama.calls.get()).isEqualTo(2);
    }

    @Test
    void failsWhenNoProviderCanAnswer() {
        Fake gemini = new Fake(call -> "not json");
        Fake ollama = new Fake(call -> {
            throw new IllegalStateException("connection refused");
        });

        assertThatThrownBy(() -> generator(gemini.provider("gemini"), ollama.provider("ollama"))
                .generate(PROMPT, VALIDATOR))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    private static ChatWrappedStoryGenerator generator(AiProvider... providers) {
        return new ChatWrappedStoryGenerator(new AiProviders(List.of(providers), Duration.ofHours(1)));
    }

    private static String json(String body, long eventId) {
        return """
                {"headline":"Headline","personality":"You are great","pages":[
                 {"kind":"MAIN_TYPE","title":"Your type","body":"%s","eventIds":[]},
                 {"kind":"NUMBERS","title":"Your numbers","body":"Three events","eventIds":[]},
                 {"kind":"MEMORIES","title":"Memories","body":"Remember it","eventIds":[%d]}]}
                """.formatted(body, eventId);
    }

    private static class Fake {
        final AtomicInteger calls = new AtomicInteger();
        final List<String> userMessages = new ArrayList<>();
        private final IntFunction<String> replies;

        Fake(IntFunction<String> replies) {
            this.replies = replies;
        }

        AiProvider provider(String name) {
            ChatModel model = prompt -> {
                userMessages.add(prompt.getUserMessage().getText());
                String reply = replies.apply(calls.getAndIncrement());
                return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
            };
            ChatClient client = ChatClient.create(model);
            return new AiProvider(name, client, client, false);
        }
    }
}
