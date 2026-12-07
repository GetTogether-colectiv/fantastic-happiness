package com.gettogether.events;

public record RankedEvent(EventSummary event, int score, boolean forYou) {
}