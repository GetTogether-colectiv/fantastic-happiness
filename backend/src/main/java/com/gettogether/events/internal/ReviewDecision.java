package com.gettogether.events.internal;

import jakarta.validation.constraints.NotNull;

/** @param revision the revision the admin was looking at */
record ReviewDecision(@NotNull Integer revision, String reason) {
}
