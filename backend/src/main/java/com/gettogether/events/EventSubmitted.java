package com.gettogether.events;

/**
 * An event was created or changed and waits to be checked. The revision tells which version is meant: a verdict on
 * an older one is ignored.
 */
public record EventSubmitted(Long eventId, int revision) {
}
