package com.gettogether.recap.internal;

/** What the client sees of a user's wrapped: still being written, done, failed, or never asked for. */
record WrappedStatus(State status, WrappedResponse wrapped, String message) {

    enum State {
        NONE,
        GENERATING,
        READY,
        FAILED
    }

    static WrappedStatus none() {
        return new WrappedStatus(State.NONE, null, null);
    }

    static WrappedStatus generating() {
        return new WrappedStatus(State.GENERATING, null, null);
    }

    static WrappedStatus ready(WrappedResponse wrapped) {
        return new WrappedStatus(State.READY, wrapped, null);
    }

    static WrappedStatus failed(String message) {
        return new WrappedStatus(State.FAILED, null, message);
    }
}
