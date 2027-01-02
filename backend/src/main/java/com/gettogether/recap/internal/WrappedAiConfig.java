package com.gettogether.recap.internal;

import com.gettogether.ai.AiProviders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(WrappedProperties.class)
class WrappedAiConfig {

    /** Without any model there is no generator, and the endpoint answers that the feature is unavailable. */
    @Bean
    @ConditionalOnExpression("'${app.ai.gemini.api-key:}' != '' or ${app.ai.ollama.enabled:false}")
    WrappedStoryGenerator wrappedStoryGenerator(AiProviders providers) {
        return new ChatWrappedStoryGenerator(providers);
    }
}
