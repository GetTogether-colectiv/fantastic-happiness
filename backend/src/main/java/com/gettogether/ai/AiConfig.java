package com.gettogether.ai;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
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
@EnableConfigurationProperties(AiProperties.class)
class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);
    private static final double CREATIVE = 0.8;
    private static final double STRICT = 0.0;
    private static final String GEMINI = "gemini";
    private static final String OLLAMA = "ollama";
    private static final String JSON_FORMAT = "json";

    @Bean
    AiProviders aiProviders(AiProperties properties) {
        List<AiProvider> providers = new ArrayList<>();
        if (properties.gemini().configured()) {
            providers.add(new AiProvider(GEMINI, ChatClient.create(gemini(properties.gemini(), CREATIVE)),
                    ChatClient.create(gemini(properties.gemini(), STRICT)), true));
        }
        if (properties.ollama().enabled()) {
            providers.add(new AiProvider(OLLAMA, ChatClient.create(ollama(properties.ollama(), CREATIVE)),
                    ChatClient.create(ollama(properties.ollama(), STRICT)), false));
        }
        log.info("AI providers: {}", providers.stream().map(AiProvider::name).toList());
        return new AiProviders(providers, properties.quotaPause());
    }

    private static ChatModel gemini(AiProperties.Gemini properties, double temperature) {
        HttpOptions.Builder http = HttpOptions.builder().timeout((int) properties.timeout().toMillis());
        if (properties.baseUrl() != null && !properties.baseUrl().isBlank()) {
            http.baseUrl(properties.baseUrl());
        }
        Client client = Client.builder().apiKey(properties.apiKey()).httpOptions(http.build()).build();
        return GoogleGenAiChatModel.builder()
                .genAiClient(client)
                .options(GoogleGenAiChatOptions.builder()
                        .model(properties.model())
                        .temperature(temperature)
                        .responseMimeType("application/json")
                        .build())
                .retryTemplate(withoutRetries())
                .build();
    }

    private static ChatModel ollama(AiProperties.Ollama properties, double temperature) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory();
        requestFactory.setReadTimeout(properties.timeout());
        return OllamaChatModel.builder()
                .ollamaApi(OllamaApi.builder()
                        .baseUrl(properties.baseUrl())
                        .restClientBuilder(RestClient.builder().requestFactory(requestFactory))
                        .build())
                .options(OllamaChatOptions.builder()
                        .model(properties.model())
                        .temperature(temperature)
                        .format(JSON_FORMAT)
                        .build())
                .retryTemplate(withoutRetries())
                .build();
    }

    private static RetryTemplate withoutRetries() {
        return new RetryTemplate(RetryPolicy.builder().maxRetries(0).build());
    }
}
