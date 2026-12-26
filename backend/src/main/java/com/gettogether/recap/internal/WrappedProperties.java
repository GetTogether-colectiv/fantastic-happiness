package com.gettogether.recap.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * @param cacheTtl        how long a generated wrapped is served again without calling a model
 * @param refreshCooldown the minimum time between two regenerations by the same user
 */
@ConfigurationProperties("app.wrapped")
record WrappedProperties(
        @DefaultValue("PT30M") Duration cacheTtl,
        @DefaultValue("PT1M") Duration refreshCooldown) {
}
