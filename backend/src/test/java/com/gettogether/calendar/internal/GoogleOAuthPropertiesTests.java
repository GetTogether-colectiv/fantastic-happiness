package com.gettogether.calendar.internal;

import java.net.URI;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

class GoogleOAuthPropertiesTests {

    @Test
    void bindsEmptyCredentialsWhenEnvironmentVariablesAreMissing() {
        contextWithEnvironment(Map.of()).run(context -> {
            assertThat(context).hasSingleBean(GoogleOAuthProperties.class);
            GoogleOAuthProperties properties = context.getBean(GoogleOAuthProperties.class);
            assertThat(properties.getClientId()).isEmpty();
            assertThat(properties.getClientSecret()).isEmpty();
        });
    }

    @Test
    void bindsConfiguredCredentialsFromEnvironmentVariables() {
        contextWithEnvironment(Map.of(
                "GOOGLE_CLIENT_ID", "dummy-client-id",
                "GOOGLE_CLIENT_SECRET", "dummy-client-secret"
        )).run(context -> {
            GoogleOAuthProperties properties = context.getBean(GoogleOAuthProperties.class);
            assertThat(properties.getClientId()).isEqualTo("dummy-client-id");
            assertThat(properties.getClientSecret()).isEqualTo("dummy-client-secret");
        });
    }

    @Test
    void resolvesDefaultRedirectUri() {
        contextWithEnvironment(Map.of()).run(context ->
                assertThat(context.getBean(GoogleOAuthProperties.class).getRedirectUri())
                        .isEqualTo(URI.create("http://localhost:8080/api/calendar/oauth/callback")));
    }

    @Test
    void derivesLocalRedirectUriFromServerConfiguration() {
        contextWithEnvironment(Map.of(
                "SERVER_PORT", "8081",
                "SERVER_SERVLET_CONTEXT_PATH", "/test-api"
        )).run(context ->
                assertThat(context.getBean(GoogleOAuthProperties.class).getRedirectUri())
                        .isEqualTo(URI.create("http://localhost:8081/test-api/calendar/oauth/callback")));
    }

    @Test
    void overridesRedirectUriFromEnvironment() {
        String redirectUri = "https://example.test/api/calendar/oauth/callback";
        contextWithEnvironment(Map.of("GOOGLE_REDIRECT_URI", redirectUri)).run(context ->
                assertThat(context.getBean(GoogleOAuthProperties.class).getRedirectUri())
                        .isEqualTo(URI.create(redirectUri)));
    }

    private ApplicationContextRunner contextWithEnvironment(Map<String, Object> variables) {
        return new ApplicationContextRunner()
                .withInitializer(context -> {
                    String sourceName = StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;
                    context.getEnvironment().getPropertySources()
                            .replace(sourceName, new SystemEnvironmentPropertySource(sourceName, variables));
                })
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(BindingConfiguration.class, GoogleOAuthProperties.class);
    }

    @EnableConfigurationProperties
    static class BindingConfiguration {
    }
}
