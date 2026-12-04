package com.gettogether.calendar.internal;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("app.google")
class GoogleOAuthProperties {

    private String clientId;
    private String clientSecret;
    private URI redirectUri;
    private URI frontendOrigin;

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public URI getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(URI redirectUri) {
        this.redirectUri = redirectUri;
    }

    public URI getFrontendOrigin() {
        return frontendOrigin;
    }

    public void setFrontendOrigin(URI frontendOrigin) {
        this.frontendOrigin = frontendOrigin;
    }

    boolean isConfigured() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }
}
