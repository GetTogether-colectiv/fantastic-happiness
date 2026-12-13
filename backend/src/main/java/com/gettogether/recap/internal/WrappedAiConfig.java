package com.gettogether.recap.internal;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

/** Builds the models by hand, so the app starts without any key and both providers can be used side by side. */
@Configuration
@EnableConfigurationProperties(WrappedProperties.class)
class WrappedAiConfig {

    private static final Logger log = LoggerFactory.getLogger(WrappedAiConfig.class);
    private static final double TEMPERATURE = 0.8;
    private static final String GEMINI = "gemini";
    private static final String OLLAMA = "ollama";
    private static final String JSON_FORMAT = "json";

    @Bean
    @ConditionalOnExpression("'${app.wrapped.gemini.api-key:}' != '' or ${app.wrapped.ollama.enabled:false}")
    WrappedStoryGenerator wrappedStoryGenerator(WrappedProperties properties) {
        List<ChatWrappedStoryGenerator.Provider> providers = new ArrayList<>();
        if (properties.gemini().configured()) {
            providers.add(new ChatWrappedStoryGenerator.Provider(GEMINI, gemini(properties.gemini())));
        }
        if (properties.ollama().enabled()) {
            providers.add(new ChatWrappedStoryGenerator.Provider(OLLAMA, ollama(properties.ollama())));
        }
        log.info("AI Wrapped is enabled with providers {}", providers.stream().map(
                ChatWrappedStoryGenerator.Provider::name).toList());
        return new ChatWrappedStoryGenerator(providers, properties.quotaPause());
    }

    private static ChatClient gemini(WrappedProperties.Gemini properties) {
        HttpOptions.Builder http = HttpOptions.builder().timeout((int) properties.timeout().toMillis());
        if (properties.baseUrl() != null && !properties.baseUrl().isBlank()) {
            http.baseUrl(properties.baseUrl());
        }
        Client client = Client.builder().apiKey(properties.apiKey()).httpOptions(http.build()).build();
        GoogleGenAiChatModel model = GoogleGenAiChatModel.builder()
                .genAiClient(client)
                .options(GoogleGenAiChatOptions.builder()
                        .model(properties.model())
                        .temperature(TEMPERATURE)
                        .responseMimeType("application/json")
                        .build())
                .retryTemplate(withoutRetries())
                .build();
        return ChatClient.create(model);
    }

    private static ChatClient ollama(WrappedProperties.Ollama properties) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory();
        requestFactory.setReadTimeout(properties.timeout());
        OllamaChatModel model = OllamaChatModel.builder()
                .ollamaApi(OllamaApi.builder()
                        .baseUrl(properties.baseUrl())
                        .restClientBuilder(RestClient.builder().requestFactory(requestFactory))
                        .build())
                .options(OllamaChatOptions.builder()
                        .model(properties.model())
                        .temperature(TEMPERATURE)
                        .format(JSON_FORMAT)
                        .build())
                .retryTemplate(withoutRetries())
                .build();
        return ChatClient.create(model);
    }

    private static RetryTemplate withoutRetries() {
        return new RetryTemplate(RetryPolicy.builder().maxRetries(0).build());
    }
}
