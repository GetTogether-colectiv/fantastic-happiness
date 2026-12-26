package com.gettogether.moderation.internal;

/** The model's answer. There is no rejection: only an admin can reject. */
record Verdict(Decision decision, String reason) {

    enum Decision {
        OK,
        SUSPICIOUS
    }
}
