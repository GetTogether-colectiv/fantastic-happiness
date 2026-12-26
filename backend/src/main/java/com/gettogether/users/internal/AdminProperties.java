package com.gettogether.users.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** The admin account to create at startup. Without an email and a password, none is created. */
@ConfigurationProperties("app.admin")
record AdminProperties(
        @DefaultValue("") String email,
        @DefaultValue("") String password,
        @DefaultValue("Administrator") String name) {

    boolean isConfigured() {
        return !email.isBlank() && !password.isBlank();
    }

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "AdminProperties[email=" + email + ", name=" + name + "]";
    }
}
